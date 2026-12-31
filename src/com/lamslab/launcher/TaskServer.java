package com.lamslab.launcher;

import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Method;

/**
 * Tiến trình root của TaskView – KHÔNG phải component Android, chạy bằng:
 *   su -c "CLASSPATH=<apk> app_process /system/bin com.lamslab.launcher.TaskServer <launcherUid>"
 *
 * - Lắng nghe socket abstract "lams_taskview"; chỉ nhận kết nối có peer uid == launcherUid.
 * - Lệnh: PING / START / KEY / TOUCH (xem TaskProto). Không có lệnh shell tự do; mọi tiến trình con chạy
 *   bằng mảng tham số (ProcessBuilder), KHÔNG qua sh -c; pkg đã validate.
 * - Không bao giờ thao tác display 0; display phải do launcher sở hữu (nếu đọc được ownerUid).
 * - Tự thoát khi không còn kết nối nào trong 60 s.
 *
 * Chọn Activity khởi chạy: `cmd package resolve-activity --brief -a MAIN -c LAUNCHER -p <pkg>`, lấy dòng cuối;
 * không phân giải được thì `am start --display d -a MAIN -c LAUNCHER -p <pkg>` (để hệ thống tự chọn).
 */
public final class TaskServer {
    private static final long IDLE_MS = 60000L;
    private static final int FLAG_NEW_TASK = 0x10000000;

    private static int launcherUid;
    private static volatile int active;
    private static volatile long lastActive = System.currentTimeMillis();

    // phần tiêm sự kiện (reflection)
    private static Object injTarget;
    private static Method injMethod;
    private static Method setDisplayId;

    private TaskServer() { }

    public static void main(String[] args) {
        try {
            launcherUid = Integer.parseInt(args[0]);
        } catch (Exception e) {
            System.err.println("TaskServer: thiếu launcherUid");
            System.exit(2);
            return;
        }
        final LocalServerSocket ss;
        try {
            ss = new LocalServerSocket(TaskProto.SOCKET);
        } catch (Exception e) {
            // đã có bản khác đang chạy → thoát, bản kia phục vụ
            System.err.println("TaskServer: không mở được socket (đã có bản đang chạy?) " + e);
            System.exit(3);
            return;
        }
        Thread dog = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    try { Thread.sleep(2000); } catch (InterruptedException ignored) { }
                    if (active == 0 && System.currentTimeMillis() - lastActive > IDLE_MS) {
                        System.err.println("TaskServer: nhàn rỗi 60 s → thoát");
                        System.exit(0);
                    }
                }
            }
        }, "taskserver-watchdog");
        dog.setDaemon(true);
        dog.start();
        while (true) {
            final LocalSocket s;
            try {
                s = ss.accept();
            } catch (Exception e) {
                System.exit(4);
                return;
            }
            try {
                int uid = s.getPeerCredentials().getUid();
                if (uid != launcherUid) {
                    System.err.println("TaskServer: từ chối uid " + uid);
                    try { s.close(); } catch (Exception ignored) { }
                    continue;
                }
            } catch (Exception e) {
                try { s.close(); } catch (Exception ignored) { }
                continue;
            }
            synchronized (TaskServer.class) { active++; }
            Thread t = new Thread(new Runnable() {
                public void run() {
                    try { serve(s); }
                    finally {
                        synchronized (TaskServer.class) { active--; }
                        lastActive = System.currentTimeMillis();
                        try { s.close(); } catch (Exception ignored) { }
                    }
                }
            }, "taskserver-conn");
            t.setDaemon(true);
            t.start();
        }
    }

    private static void serve(LocalSocket s) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"), 4096);
            OutputStream out = s.getOutputStream();
            String line;
            while ((line = in.readLine()) != null) {
                lastActive = System.currentTimeMillis();
                String reply;
                try {
                    reply = handle(line);
                } catch (Throwable e) {
                    reply = "ERR " + clean(String.valueOf(e));
                }
                if (reply != null) {
                    out.write((reply + "\n").getBytes("UTF-8"));
                    out.flush();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static String clean(String s) {
        if (s == null) return "";
        s = s.replace('\n', ' ').replace('\r', ' ');
        return s.length() > 160 ? s.substring(0, 160) : s;
    }

    /** Trả về dòng trả lời, hoặc null nếu không trả lời (TOUCH thành công / lỗi chỉ ghi log). */
    private static String handle(String line) throws Exception {
        TaskProto.Cmd c = TaskProto.parse(line);
        if (c.error != null) {
            if (line != null && line.startsWith("TOUCH")) { System.err.println("TOUCH bỏ: " + c.error); return null; }
            return "ERR " + c.error;
        }
        switch (c.type) {
            case TaskProto.T_PING:
                return TaskProto.PONG;
            case TaskProto.T_YTFULL:
                return ytFull(c);
            case TaskProto.T_VIEW:
                return view(c);
            case TaskProto.T_START:
                return start(c);
            case TaskProto.T_KEY: {
                String why = checkDisplay(c.display);
                if (why != null) return "ERR " + why;
                injectKey(c.display, c.code);
                return TaskProto.OK;
            }
            case TaskProto.T_CLOSE: {
                String why = checkDisplay(c.display);
                if (why != null) return "ERR " + why;
                java.util.List<Integer> ids = TaskProto.rootTasksOnDisplay(run(new String[]{"am", "stack", "list"}, 8000), c.display);
                for (Integer id : ids) {
                    String r = run(new String[]{"am", "stack", "remove", String.valueOf(id)}, 8000);
                    System.err.println("CLOSE d=" + c.display + " rootTask=" + id + " " + clean(r));
                }
                return TaskProto.OK;
            }
            case TaskProto.T_TOUCH: {
                String why = checkDisplay(c.display);
                if (why != null) { System.err.println("TOUCH bỏ: " + why); return null; }
                injectTouch(c);
                return null;
            }
            default:
                return "ERR lệnh lạ";
        }
    }

    // ───────────────────────── display ─────────────────────────

    /** null = được phép. Từ chối display 0; nếu đọc được ownerUid thì phải bằng launcherUid. */
    private static String checkDisplay(int d) {
        if (!TaskProto.validDisplay(d)) return "display không hợp lệ";
        try {
            Class<?> g = Class.forName("android.hardware.display.DisplayManagerGlobal");
            Object inst = g.getMethod("getInstance").invoke(null);
            Object info = g.getMethod("getDisplayInfo", int.class).invoke(inst, d);
            if (info == null) return "display " + d + " không tồn tại";
            int owner = info.getClass().getField("ownerUid").getInt(info);
            if (owner != launcherUid) return "display " + d + " không thuộc launcher";
        } catch (NoSuchFieldException e) {
            // không đọc được chủ sở hữu → chỉ chặn display 0 (đã chặn ở trên)
        } catch (Throwable e) {
            // idem
        }
        return null;
    }

    // ───────────────────────── START ─────────────────────────

    private static String start(TaskProto.Cmd c) throws Exception {
        String why = checkDisplay(c.display);
        if (why != null) return "ERR " + why;
        String d = String.valueOf(c.display);
        String feat = run(new String[]{"pm", "has-feature", "android.software.activities_on_secondary_displays"}, 6000);
        if (feat.contains("false")) System.err.println("DIAG: thiếu feature activities_on_secondary_displays");

        String comp = TaskProto.parseResolve(run(new String[]{"cmd", "package", "resolve-activity", "--brief",
                "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-p", c.pkg}, 8000), c.pkg);
        String res;
        if (comp != null) {
            res = run(new String[]{"am", "start", "--display", d, "-f", String.valueOf(FLAG_NEW_TASK), "-n", comp}, 10000);
        } else {
            res = run(new String[]{"am", "start", "--display", d, "-f", String.valueOf(FLAG_NEW_TASK),
                    "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-p", c.pkg}, 10000);
        }
        System.err.println("START d=" + d + " " + c.pkg + " comp=" + comp + " → " + clean(res));
        if (res.contains("Error") || res.contains("Exception") || res.contains("not found")) {
            return "ERR am start: " + clean(res);
        }
        Thread.sleep(700);
        int[] st = TaskProto.parseStackList(run(new String[]{"am", "stack", "list"}, 8000), c.pkg);
        if (st != null && st[1] != c.display) {
            String mv = run(new String[]{"am", "display", "move-stack", String.valueOf(st[0]), d}, 8000);
            System.err.println("move-stack " + st[0] + " " + st[1] + "→" + d + " " + clean(mv));
            if (mv.contains("Error") || mv.contains("Exception")) return "ERR move-stack: " + clean(mv);
        }
        return TaskProto.OK;
    }

    /** 2.1.46: mở google.navigation:/geo: bằng pkg trên màn ảo d, rồi kéo task về d nếu hệ thống đặt nó ở màn khác. */
    private static String view(TaskProto.Cmd c) throws Exception {
        String why = checkDisplay(c.display);
        if (why != null) return "ERR " + why;
        String d = String.valueOf(c.display);
        // Maps đang chạy bỏ qua lệnh dẫn đường mới nếu không thoát dẫn đường cũ trước
        // → xoá task cũ trên màn ảo rồi mở mới với điểm đến
        for (Integer id : TaskProto.rootTasksOnDisplay(run(new String[]{"am", "stack", "list"}, 8000), c.display)) {
            run(new String[]{"am", "stack", "remove", String.valueOf(id)}, 8000);
            System.err.println("VIEW xoá task cũ " + id + " d=" + d);
        }
        Thread.sleep(400);
        String res = run(new String[]{"am", "start", "--display", d, "-f", String.valueOf(FLAG_NEW_TASK),
                "-a", "android.intent.action.VIEW", "-d", c.uri, "-p", c.pkg}, 10000);
        System.err.println("VIEW d=" + d + " " + c.pkg + " → " + clean(res));
        if (res.contains("Error") || res.contains("Exception")) return "ERR am start: " + clean(res);
        Thread.sleep(700);
        int[] st = TaskProto.parseStackList(run(new String[]{"am", "stack", "list"}, 8000), c.pkg);
        if (st != null && st[1] != c.display) {
            String mv = run(new String[]{"am", "display", "move-stack", String.valueOf(st[0]), d}, 8000);
            System.err.println("move-stack " + st[0] + " " + st[1] + "→" + d + " " + clean(mv));
        }
        return TaskProto.OK;
    }

    /** Chạy lệnh bằng mảng tham số (không qua shell), gộp stdout+stderr, tối đa timeoutMs. */
    private static String run(String[] cmd, long timeoutMs) {
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            p = pb.start();
            final InputStream is = p.getInputStream();
            final ByteArrayOutputStream bo = new ByteArrayOutputStream();
            Thread rd = new Thread(new Runnable() {
                public void run() {
                    byte[] b = new byte[2048];
                    int n;
                    try { while ((n = is.read(b)) > 0) { if (bo.size() < 262144) bo.write(b, 0, n); } } catch (Exception ignored) { }
                }
            });
            rd.setDaemon(true);
            rd.start();
            rd.join(timeoutMs);
            if (rd.isAlive()) p.destroy();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable e) {
            return "Exception: " + e;
        } finally {
            if (p != null) try { p.destroy(); } catch (Throwable ignored) { }
        }
    }

    // ───────────────────────── tiêm sự kiện ─────────────────────────

    private static synchronized void ensureInjector() throws Exception {
        if (injMethod != null) return;
        Method sd = InputEvent.class.getMethod("setDisplayId", int.class);
        Object target = null;
        Method m = null;
        try {
            Class<?> img = Class.forName("android.hardware.input.InputManagerGlobal");
            target = img.getMethod("getInstance").invoke(null);
            if (target != null) m = target.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
        } catch (Throwable ignored) { target = null; m = null; }
        if (target == null) {
            try {
                Class<?> im = Class.forName("android.hardware.input.InputManager");
                target = im.getMethod("getInstance").invoke(null);
                if (target != null) m = target.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
            } catch (Throwable ignored) { target = null; m = null; }
        }
        if (target == null) {   // dự phòng: gọi thẳng dịch vụ "input" qua binder
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Object binder = sm.getMethod("getService", String.class).invoke(null, "input");
            Class<?> stub = Class.forName("android.hardware.input.IInputManager$Stub");
            target = stub.getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, binder);
            m = target.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
        }
        setDisplayId = sd;
        injTarget = target;
        injMethod = m;
    }

    private static void inject(InputEvent ev, int display) throws Exception {
        ensureInjector();
        setDisplayId.invoke(ev, display);
        injMethod.invoke(injTarget, ev, 0);   // 0 = INJECT_INPUT_EVENT_MODE_ASYNC
    }

    /** Chạm 1 cái (xuống + lên) tại x,y trên màn ảo d. */
    private static void tap(int d, float x, float y) throws Exception {
        TaskProto.Cmd c = new TaskProto.Cmd();
        c.display = d; c.n = 1; c.ids = new int[]{0}; c.xs = new float[]{x}; c.ys = new float[]{y};
        long t = android.os.SystemClock.uptimeMillis();
        c.downTime = t; c.eventTime = t; c.action = 0;
        injectTouch(c);
        Thread.sleep(60);
        c.eventTime = android.os.SystemClock.uptimeMillis(); c.action = 1;
        injectTouch(c);
    }

    static final String YT = "com.google.android.youtube";

    /**
     * Mở rộng video YouTube đầy khung nhúng.
     * Bật: đọc cây view (dumpsys activity top) → chạm giữa video cho hiện điều khiển → chạm nút phóng to của YouTube.
     * Tắt: phím Back (YouTube thoát chế độ toàn khung).
     */
    private static String ytFull(TaskProto.Cmd c) throws Exception {
        String why = checkDisplay(c.display);
        if (why != null) return "ERR " + why;
        int d = c.display;
        String dump = run(new String[]{"dumpsys", "activity", "top"}, 8000);
        int[] p = TaskProto.findView(dump, YT, "app:id/watch_player");
        int[] root = TaskProto.findView(dump, YT, "android:id/content");
        boolean full = p != null && root != null && (p[2] - p[0]) >= (root[2] - root[0]) * 0.9 && (p[3] - p[1]) >= (root[3] - root[1]) * 0.85;
        if (c.code == 0) { if (full) injectKey(d, TaskProto.KEY_BACK); return TaskProto.OK; }   // chỉ Back khi đang đầy – tránh thoát trang video
        if (p == null) { System.err.println("YTFULL: không thấy khung video"); return "ERR chưa mở video"; }
        if (full) return TaskProto.OK;
        tap(d, (p[0] + p[2]) / 2f, (p[1] + p[3]) / 2f);
        Thread.sleep(450);
        int[] b = TaskProto.findView(run(new String[]{"dumpsys", "activity", "top"}, 8000), YT, "app:id/fullscreen_button");
        float x = b != null ? (b[0] + b[2]) / 2f : p[2] - 31, y = b != null ? (b[1] + b[3]) / 2f : p[3] - 25;
        tap(d, x, y);
        System.err.println("YTFULL d=" + d + " player=" + p[0] + "," + p[1] + "-" + p[2] + "," + p[3] + " nút=" + (b != null) + " @" + x + "," + y);
        return TaskProto.OK;
    }

    private static void injectTouch(TaskProto.Cmd c) throws Exception {
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[c.n];
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[c.n];
        for (int i = 0; i < c.n; i++) {
            pp[i] = new MotionEvent.PointerProperties();
            pp[i].id = c.ids[i];
            pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            pc[i] = new MotionEvent.PointerCoords();
            pc[i].x = c.xs[i];
            pc[i].y = c.ys[i];
            pc[i].pressure = 1f;
            pc[i].size = 1f;
        }
        MotionEvent ev = MotionEvent.obtain(c.downTime, c.eventTime, c.action, c.n, pp, pc,
                0, 0, 1f, 1f, 0, 0, 0x1002 /* SOURCE_TOUCHSCREEN */, 0);
        try { inject(ev, c.display); } finally { ev.recycle(); }
    }

    private static void injectKey(int display, int code) throws Exception {
        long now = android.os.SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0, -1, 0, 0, 0x101 /* SOURCE_KEYBOARD */);
        KeyEvent up = new KeyEvent(now, now + 20, KeyEvent.ACTION_UP, code, 0, 0, -1, 0, 0, 0x101);
        inject(down, display);
        inject(up, display);
    }
}
