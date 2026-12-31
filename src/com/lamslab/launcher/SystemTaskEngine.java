package com.lamslab.launcher;

import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Động cơ nhúng app thật TRỰC TIẾP trong tiến trình (Direct System TaskView / AOSP-PiP)
 * khi Vcar Launcher chạy với chữ ký hệ thống AOSP ({@code android.uid.system} / uid 1000)
 * trên các Android Box dùng AOSP platform key (Carlinkit Tbox Ultra 2, FYT, TS10…).
 *
 * Hoạt động KHÔNG cần Root (su), KHÔNG cần ADB (tcpip 5555), KHÔNG cần Freeform:
 *  - Tạo VirtualDisplay với cờ {@code VIRTUAL_DISPLAY_FLAG_TRUSTED}
 *  - Khởi chạy / kéo task đang chạy (vd Waze Mod đang có vạch xanh dẫn đường trên màn 0)
 *    thẳng vào màn ảo {@code displayId} mà KHÔNG khởi động lại app
 *  - Tiêm trực tiếp chạm & phím qua {@code InputManagerGlobal / InputManager / IInputManager} (độ trễ ~0 ms).
 */
final class SystemTaskEngine {
    private static final String TAG = "SystemTaskView";
    private static final int WINDOWING_MODE_FULLSCREEN = 1;

    // PUBLIC(1) | OWN_CONTENT_ONLY(8) | SUPPORTS_TOUCH(64) | DESTROY_CONTENT_ON_REMOVAL(256)
    static final int VD_FLAGS_NORMAL = 1 | 8 | 64 | 256;
    // + VIRTUAL_DISPLAY_FLAG_TRUSTED(1024) cho màn ảo hệ thống trên Android 10–15
    static final int VD_FLAGS_SYSTEM = VD_FLAGS_NORMAL | 1024;

    private static Object injTarget;
    private static Method injMethod;
    private static Method setDisplayIdMethod;

    private SystemTaskEngine() { }

    /** Kiểm tra tiến trình hiện tại có quyền hệ thống AOSP (uid 1000 hoặc chữ ký platform) hay không. */
    static boolean isSystemPrivileged(Context c) {
        int uid = Process.myUid();
        if (uid == Process.SYSTEM_UID || uid == 0) return true;
        if (c == null) return false;
        try {
            return c.checkCallingOrSelfPermission("android.permission.INTERNAL_SYSTEM_WINDOW") == PackageManager.PERMISSION_GRANTED
                    && c.checkCallingOrSelfPermission("android.permission.INJECT_EVENTS") == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Tạo Bundle ActivityOptions ép mở app ở chế độ toàn khung trên đúng màn ảo {@code displayId}. */
    static Bundle buildDisplayOptions(int displayId) {
        ActivityOptions opts = ActivityOptions.makeBasic();
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Method m = ActivityOptions.class.getMethod("setLaunchDisplayId", int.class);
                m.invoke(opts, displayId);
            } catch (Throwable ignored) { }
        }
        try {
            Method wm = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            wm.invoke(opts, WINDOWING_MODE_FULLSCREEN);
        } catch (Throwable ignored) { }
        Bundle b = opts.toBundle();
        if (b == null) b = new Bundle();
        b.putInt("android.activity.launchDisplayId", displayId);
        b.putInt("android.activity.windowingMode", WINDOWING_MODE_FULLSCREEN);
        return b;
    }

    /**
     * Mở hoặc kéo app {@code pkg} lên màn ảo {@code displayId}.
     * Nếu app đang chạy sẵn trên màn chính (vd Waze đang vẽ vạch xanh dẫn đường), kéo nguyên task
     * sang màn ảo để KHÔNG mất tuyến đường. Trả về {@code null} nếu thành công.
     */
    static String startPackageOnDisplay(Context c, String pkg, int displayId) {
        if (c == null || !TaskProto.validPkg(pkg) || !TaskProto.validDisplay(displayId)) {
            return "tham số không hợp lệ";
        }
        // Nếu app đã có task đang chạy trên màn khác (vd Display 0), kéo sang màn ảo trước để giữ nguyên tuyến dẫn đường
        boolean movedBefore = moveExistingTaskToDisplay(pkg, displayId);
        Intent intent = FreeformLauncher.buildLaunchIntent(c, pkg);
        if (intent == null) {
            return movedBefore ? null : "không tìm thấy Activity cho " + pkg;
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            c.startActivity(intent, buildDisplayOptions(displayId));
            Log.i(TAG, "Direct START d=" + displayId + " " + pkg + " (movedBefore=" + movedBefore + ")");
        } catch (Throwable t) {
            Log.w(TAG, "Direct startActivity lỗi: " + pkg, t);
            if (!movedBefore) return "startActivity: " + t.getClass().getSimpleName();
        }
        try { Thread.sleep(450); } catch (InterruptedException ignored) { }
        // Kéo lại một lần nữa nếu ROM đặt singleTask của app lên màn 0
        moveExistingTaskToDisplay(pkg, displayId);
        return null;
    }

    /** Mở URI dẫn đường (google.navigation:/geo:/https://waze.com/ul...) bằng {@code pkg} ngay trên màn ảo. */
    static String viewUriOnDisplay(Context c, String pkg, String uri, int displayId) {
        if (c == null || !TaskProto.validPkg(pkg) || !TaskProto.validNavUri(uri) || !TaskProto.validDisplay(displayId)) {
            return "tham số VIEW không hợp lệ";
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        intent.setPackage(pkg);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(intent, buildDisplayOptions(displayId));
            Log.i(TAG, "Direct VIEW d=" + displayId + " " + pkg);
        } catch (Throwable t) {
            Log.w(TAG, "Direct VIEW lỗi: " + pkg, t);
            return "VIEW: " + t.getClass().getSimpleName();
        }
        try { Thread.sleep(450); } catch (InterruptedException ignored) { }
        moveExistingTaskToDisplay(pkg, displayId);
        return null;
    }

    /** Xoá toàn bộ task đang nằm trên màn ảo {@code displayId} (KHÔNG bao giờ đụng display 0). */
    static void closeTasksOnDisplay(int displayId) {
        if (!TaskProto.validDisplay(displayId)) return;
        Object atm = getAtmService();
        if (atm == null) return;
        List<Integer> ids = findTaskIdsOnDisplay(atm, displayId);
        for (int i = 0; i < ids.size(); i++) {
            int tid = ids.get(i).intValue();
            try {
                Method rm = atm.getClass().getMethod("removeTask", int.class);
                rm.invoke(atm, tid);
                Log.i(TAG, "Direct CLOSE d=" + displayId + " task=" + tid);
            } catch (Throwable t) {
                Log.w(TAG, "removeTask(" + tid + ") lỗi: " + t);
            }
        }
    }

    /** Tìm task đang chạy của {@code pkg} trên màn khác và kéo sang {@code targetDisplay}. */
    static boolean moveExistingTaskToDisplay(String pkg, int targetDisplay) {
        if (!TaskProto.validDisplay(targetDisplay) || pkg == null || pkg.length() == 0) return false;
        Object atm = getAtmService();
        if (atm == null) return false;

        // 1. Android 11–15: getAllRootTaskInfos()
        try {
            Method m = atm.getClass().getMethod("getAllRootTaskInfos");
            Object res = m.invoke(atm);
            if (res instanceof List) {
                List<?> list = (List<?>) res;
                for (int i = 0; i < list.size(); i++) {
                    Object info = list.get(i);
                    if (info == null) continue;
                    int disp = readIntField(info, "displayId", -1);
                    if (disp == targetDisplay) continue;
                    if (!taskInfoMatchesPkg(info, pkg)) continue;
                    int tid = readIntField(info, "taskId", readIntField(info, "stackId", -1));
                    if (tid > 0 && moveTaskOnAtm(atm, tid, targetDisplay)) {
                        Log.i(TAG, "Moved rootTask " + tid + " (" + pkg + ") d=" + disp + " -> " + targetDisplay);
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) { }

        // 2. Android 9–15 dự phòng: getTasks(30)
        try {
            Method m = atm.getClass().getMethod("getTasks", int.class);
            Object res = m.invoke(atm, 30);
            if (res instanceof List) {
                List<?> list = (List<?>) res;
                for (int i = 0; i < list.size(); i++) {
                    Object info = list.get(i);
                    if (info == null) continue;
                    int disp = readIntField(info, "displayId", 0);
                    if (disp == targetDisplay) continue;
                    if (!taskInfoMatchesPkg(info, pkg)) continue;
                    int tid = readIntField(info, "taskId", readIntField(info, "id", -1));
                    if (tid > 0 && moveTaskOnAtm(atm, tid, targetDisplay)) {
                        Log.i(TAG, "Moved task " + tid + " (" + pkg + ") d=" + disp + " -> " + targetDisplay);
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) { }

        return false;
    }

    private static List<Integer> findTaskIdsOnDisplay(Object atm, int displayId) {
        ArrayList<Integer> out = new ArrayList<Integer>();
        try {
            Method m = atm.getClass().getMethod("getAllRootTaskInfosOnDisplay", int.class);
            Object res = m.invoke(atm, displayId);
            if (res instanceof List) {
                List<?> list = (List<?>) res;
                for (int i = 0; i < list.size(); i++) {
                    Object info = list.get(i);
                    int tid = readIntField(info, "taskId", readIntField(info, "stackId", -1));
                    if (tid > 0 && !out.contains(tid)) out.add(tid);
                }
            }
        } catch (Throwable ignored) { }
        if (!out.isEmpty()) return out;

        try {
            Method m = atm.getClass().getMethod("getTasks", int.class);
            Object res = m.invoke(atm, 30);
            if (res instanceof List) {
                List<?> list = (List<?>) res;
                for (int i = 0; i < list.size(); i++) {
                    Object info = list.get(i);
                    int disp = readIntField(info, "displayId", -1);
                    if (disp != displayId) continue;
                    int tid = readIntField(info, "taskId", readIntField(info, "id", -1));
                    if (tid > 0 && !out.contains(tid)) out.add(tid);
                }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    private static boolean moveTaskOnAtm(Object atm, int taskId, int targetDisplay) {
        try {
            Method m = atm.getClass().getMethod("moveRootTaskToDisplay", int.class, int.class);
            m.invoke(atm, taskId, targetDisplay);
            return true;
        } catch (Throwable ignored) { }
        try {
            Method m = atm.getClass().getMethod("moveStackToDisplay", int.class, int.class);
            m.invoke(atm, taskId, targetDisplay);
            return true;
        } catch (Throwable ignored) { }
        return false;
    }

    private static Object getAtmService() {
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object svc = atm.getMethod("getService").invoke(null);
            if (svc != null) return svc;
        } catch (Throwable ignored) { }
        try {
            Object svc = ActivityManager.class.getMethod("getService").invoke(null);
            if (svc != null) return svc;
        } catch (Throwable ignored) { }
        return null;
    }

    private static boolean taskInfoMatchesPkg(Object info, String pkg) {
        if (info == null || pkg == null) return false;
        ComponentName top = readComponentField(info, "topActivity");
        if (top != null && pkg.equals(top.getPackageName())) return true;
        ComponentName base = readComponentField(info, "baseActivity");
        if (base != null && pkg.equals(base.getPackageName())) return true;
        ComponentName orig = readComponentField(info, "origActivity");
        if (orig != null && pkg.equals(orig.getPackageName())) return true;
        try {
            Field f = info.getClass().getField("childTaskNames");
            Object arr = f.get(info);
            if (arr instanceof String[]) {
                String[] names = (String[]) arr;
                for (int i = 0; i < names.length; i++) {
                    if (names[i] != null && names[i].startsWith(pkg + "/")) return true;
                }
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private static ComponentName readComponentField(Object obj, String field) {
        try {
            Object v = obj.getClass().getField(field).get(obj);
            return v instanceof ComponentName ? (ComponentName) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int readIntField(Object obj, String field, int def) {
        if (obj == null) return def;
        try {
            return obj.getClass().getField(field).getInt(obj);
        } catch (Throwable ignored) {
            return def;
        }
    }

    // ───────────────────────── tiêm chạm & phím trực tiếp (0 ms) ─────────────────────────

    private static synchronized void ensureInjector() throws Exception {
        if (injMethod != null) return;
        Method sd = InputEvent.class.getMethod("setDisplayId", int.class);
        Object target = null;
        Method m = null;

        // 1. Android 14–15: InputManagerGlobal.getInstance()
        try {
            Class<?> img = Class.forName("android.hardware.input.InputManagerGlobal");
            Object inst = img.getMethod("getInstance").invoke(null);
            if (inst != null) {
                Method im = inst.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
                target = inst;
                m = im;
            }
        } catch (Throwable ignored) { }

        // 2. Android 9–13: InputManager.getInstance()
        if (target == null) {
            try {
                Class<?> im = Class.forName("android.hardware.input.InputManager");
                Object inst = im.getMethod("getInstance").invoke(null);
                if (inst != null) {
                    Method mm = inst.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
                    target = inst;
                    m = mm;
                }
            } catch (Throwable ignored) { }
        }

        // 3. Dự phòng chung mọi Android: ServiceManager.getService("input") -> IInputManager
        if (target == null) {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Object binder = sm.getMethod("getService", String.class).invoke(null, "input");
            Class<?> stub = Class.forName("android.hardware.input.IInputManager$Stub");
            target = stub.getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, binder);
            m = target.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
        }

        setDisplayIdMethod = sd;
        injTarget = target;
        injMethod = m;
    }

    private static void injectEvent(InputEvent ev, int displayId) throws Exception {
        ensureInjector();
        setDisplayIdMethod.invoke(ev, displayId);
        injMethod.invoke(injTarget, ev, 0);   // 0 = INJECT_INPUT_EVENT_MODE_ASYNC
    }

    static boolean injectTouch(int displayId, int action, long downTime, long eventTime,
                               int n, int[] ids, float[] xs, float[] ys) {
        if (!TaskProto.validDisplay(displayId) || n <= 0) return false;
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            pp[i] = new MotionEvent.PointerProperties();
            pp[i].id = ids[i];
            pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            pc[i] = new MotionEvent.PointerCoords();
            pc[i].x = xs[i];
            pc[i].y = ys[i];
            pc[i].pressure = 1f;
            pc[i].size = 1f;
        }
        MotionEvent ev = MotionEvent.obtain(downTime, eventTime, action, n, pp, pc,
                0, 0, 1f, 1f, 0, 0, 0x1002 /* SOURCE_TOUCHSCREEN */, 0);
        try {
            injectEvent(ev, displayId);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Direct injectTouch lỗi: " + t);
            return false;
        } finally {
            ev.recycle();
        }
    }

    static boolean injectKey(int displayId, int code) {
        if (!TaskProto.validDisplay(displayId)) return false;
        try {
            long now = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0, -1, 0, 0, 0x101);
            KeyEvent up = new KeyEvent(now, now + 20, KeyEvent.ACTION_UP, code, 0, 0, -1, 0, 0, 0x101);
            injectEvent(down, displayId);
            injectEvent(up, displayId);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Direct injectKey lỗi: " + t);
            return false;
        }
    }
}
