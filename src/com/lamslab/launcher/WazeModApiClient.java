package com.lamslab.launcher;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Kết nối trực tiếp tới Waze Mod Data API (com.wazemod.api, V14+) bằng Binder thuần (không cần AIDL compiler):
 *  - Hỗ trợ cả gói gốc {@code com.waze} và các bản Waze Mod VN đổi tên gói ({@code com.chisadin.*}).
 *  - Mở màn hình cấp quyền chính chủ của Waze Mod ({@code com.wazemod.api.action.REQUEST_ACCESS}) 1 lần duy nhất.
 *  - Tự đồng bộ phiên chạy ngầm ({@code syncBackgroundSession} v2) bằng PendingIntent để không cần mở bong bóng nổi.
 *  - Gửi nhịp 10 giây làm mới snapshot để giữ dữ liệu tươi cả khi xe dừng đèn đỏ hoặc chạy ga tự động.
 */
final class WazeModApiClient implements ServiceConnection {
    private static final String TAG = "VcarWazeApi";

    // Khớp tuyệt đối với WazeModDataService.java (com.wazemod.api.IWazeModData / IWazeModListener)
    private static final int TX_GET_API_VERSION = IBinder.FIRST_CALL_TRANSACTION + 1;
    private static final int TX_GET_SNAPSHOT = IBinder.FIRST_CALL_TRANSACTION + 2;
    private static final int TX_REGISTER_LISTENER = IBinder.FIRST_CALL_TRANSACTION + 3;
    private static final int TX_UNREGISTER_LISTENER = IBinder.FIRST_CALL_TRANSACTION + 4;
    private static final int TX_SYNC_BACKGROUND_SESSION = IBinder.FIRST_CALL_TRANSACTION + 5;

    private static final int TX_ON_UPDATE = IBinder.FIRST_CALL_TRANSACTION + 1;
    private static final int TX_ON_REVOKED = IBinder.FIRST_CALL_TRANSACTION + 2;

    private static final long HEARTBEAT_MS = 10000L;
    private static final long STARTING_POLL_MS = 2000L;
    private static final long STARTING_TIMEOUT_MS = 30000L;

    interface Callback {
        /** Ảnh chụp mới từ Waze Mod (hoặc null khi mất kết nối / bị thu hồi quyền). Gọi từ luồng nền. */
        void onSnapshot(RoadSource.Snapshot snap, String pkg, String channel);
        /** Trạng thái kết nối / cấp quyền / chạy ngầm thay đổi. Gọi từ luồng nền. */
        void onStateChanged();
        /** Waze Mod chưa cấp quyền truy cập: caller mở intent này bằng startActivityForResult. Gọi từ luồng nền. */
        void onAccessRequired(Intent consentIntent, boolean userInitiated);
    }

    private final Context app;
    private final Callback callback;
    private final HandlerThread thread = new HandlerThread("VcarWazeApi");
    private final Handler worker;

    private boolean enabled;
    private boolean autoStartBg = true;
    private boolean muteBg = false;
    private boolean closed;

    private volatile String hostPkg;
    private volatile boolean bound;
    private volatile boolean connected;
    private volatile boolean accessNeeded;
    private volatile String startupState = "";
    private volatile boolean startupUnsupported;

    private IBinder remote;
    private ListenerBinder listenerBinder;
    private boolean pendingUserPrompt;
    private long nextStartAttemptAt;
    private long startedAt = -1L;
    private int startFailures;
    private PendingIntent lastSentStart;

    private final Runnable heartbeatTask = new Runnable() {
        @Override public void run() { onHeartbeat(); }
    };

    private final class ListenerBinder extends Binder {
        ListenerBinder() {
            attachInterface(null, WazeModParser.LISTENER_DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == TX_ON_UPDATE) {
                data.enforceInterface(WazeModParser.LISTENER_DESCRIPTOR);
                final Bundle snap = data.readInt() != 0 ? Bundle.CREATOR.createFromParcel(data) : null;
                if (snap != null) {
                    worker.post(new Runnable() {
                        @Override public void run() {
                            if (listenerBinder == ListenerBinder.this && !closed && enabled) {
                                publishBundle(snap);
                            }
                        }
                    });
                }
                return true;
            }
            if (code == TX_ON_REVOKED) {
                data.enforceInterface(WazeModParser.LISTENER_DESCRIPTOR);
                worker.post(new Runnable() {
                    @Override public void run() {
                        if (listenerBinder != ListenerBinder.this || closed) return;
                        Log.i(TAG, "Waze Mod revoked Data API access");
                        releaseBinding();
                        accessNeeded = true;
                        startupState = "";
                        callback.onSnapshot(null, hostPkg, "Data API");
                        callback.onStateChanged();
                    }
                });
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }

    WazeModApiClient(Context context, Callback callback) {
        this.app = context.getApplicationContext();
        this.callback = callback;
        thread.start();
        this.worker = new Handler(thread.getLooper());
    }

    /** Tìm gói Waze Mod có cung cấp Data API (com.wazemod.api.action.BIND) trên máy. */
    static String findHostPackage(Context ctx) {
        if (ctx == null) return null;
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : WazeModParser.WAZE_MOD_PACKAGES) {
            if (offersDataApi(pm, pkg)) return pkg;
        }
        try {
            List<ResolveInfo> list = pm.queryIntentServices(new Intent(WazeModParser.ACTION_BIND), 0);
            if (list != null) {
                for (ResolveInfo ri : list) {
                    if (ri != null && ri.serviceInfo != null && ri.serviceInfo.packageName != null) {
                        return ri.serviceInfo.packageName;
                    }
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private static boolean offersDataApi(PackageManager pm, String pkg) {
        try {
            List<ResolveInfo> list = pm.queryIntentServices(
                    new Intent(WazeModParser.ACTION_BIND).setPackage(pkg), 0);
            return list != null && !list.isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Tạo Intent mở màn hình cấp quyền chính chủ của Waze Mod (kèm yêu cầu chạy ngầm v2). */
    static Intent buildAccessIntent(String pkg) {
        if (pkg == null || pkg.length() == 0) return null;
        return new Intent(WazeModParser.ACTION_REQUEST_ACCESS)
                .setPackage(pkg)
                .putExtra(WazeModParser.EXTRA_BACKGROUND_SESSION, true);
    }

    void setConfig(final boolean enable, final boolean autoBg, final boolean mute) {
        worker.post(new Runnable() {
            @Override public void run() {
                if (closed) return;
                boolean wasEnabled = enabled;
                enabled = enable;
                autoStartBg = autoBg;
                muteBg = mute;
                if (!enabled) {
                    if (wasEnabled || bound || connected) {
                        disconnectInternal(true);
                    } else {
                        hostPkg = findHostPackage(app);
                        callback.onStateChanged();
                    }
                    return;
                }
                if (bound && remote != null) {
                    syncBackgroundSession();
                    callback.onStateChanged();
                } else {
                    connectInternal(false);
                }
            }
        });
    }

    /** Chủ động kết nối lại (ví dụ ngay sau khi người dùng bấm Cho phép trên màn hình Waze Mod). */
    void reconnect(final boolean promptAccessIfNeeded) {
        worker.post(new Runnable() {
            @Override public void run() {
                if (closed || !enabled) return;
                if (bound && remote != null) {
                    pendingUserPrompt = promptAccessIfNeeded;
                    syncBackgroundSession();
                    if ("consent_required".equals(startupState) && promptAccessIfNeeded && hostPkg != null) {
                        callback.onAccessRequired(buildAccessIntent(hostPkg), true);
                    }
                    return;
                }
                disconnectInternal(false);
                connectInternal(promptAccessIfNeeded);
            }
        });
    }

    /** Đóng client hoàn toàn khi thoát Activity. */
    void close() {
        worker.post(new Runnable() {
            @Override public void run() {
                closed = true;
                disconnectInternal(false);
            }
        });
        thread.quitSafely();
    }

    boolean isHostInstalled() {
        String h = hostPkg;
        if (h != null && h.length() > 0) return true;
        return findHostPackage(app) != null;
    }

    String hostPackage() {
        String h = hostPkg;
        return (h != null && h.length() > 0) ? h : findHostPackage(app);
    }

    boolean isConnected() { return connected; }
    boolean isAccessNeeded() { return accessNeeded || "consent_required".equals(startupState); }
    String startupState() { return startupState; }
    boolean isBackgroundRunning() { return connected && "running".equals(startupState); }

    Intent getAccessIntent() {
        String pkg = hostPackage();
        return pkg != null ? buildAccessIntent(pkg) : null;
    }

    /** Mô tả ngắn gọn trạng thái hiện tại cho màn hình Cài đặt & hộp thoại trạng thái nguồn. */
    String statusSummary() {
        String pkg = hostPackage();
        if (pkg == null) {
            return "Chưa thấy Waze Mod có Data API (cần Waze Mod VN V14+)";
        }
        if (!enabled) {
            return "Đã phát hiện " + pkg + " · đang tắt";
        }
        if (accessNeeded) {
            return "Cần cấp quyền trên Waze Mod (" + pkg + ") · chạm để Cho phép";
        }
        if (connected) {
            String bg = WazeModParser.startupStateLabel(startupState);
            if ("consent_required".equals(startupState)) {
                return "Đã kết nối " + pkg + " · cần cấp quyền chạy ngầm (chạm để mở)";
            }
            return "Đã kết nối " + pkg + (bg.length() > 0 ? " · " + bg : "");
        }
        if (bound) {
            return "Đang kết nối tới " + pkg + "...";
        }
        return "Đang chờ Waze Mod (" + pkg + ")";
    }

    private void connectInternal(boolean promptAccess) {
        pendingUserPrompt = promptAccess;
        String pkg = findHostPackage(app);
        hostPkg = pkg;
        resetStartupState();
        if (pkg == null) {
            accessNeeded = false;
            connected = false;
            callback.onStateChanged();
            return;
        }
        Intent bindIntent = new Intent(WazeModParser.ACTION_BIND).setPackage(pkg);
        try {
            bound = app.bindService(bindIntent, this, Context.BIND_AUTO_CREATE);
            if (!bound) {
                Log.w(TAG, "bindService returned false for " + pkg);
            }
        } catch (SecurityException se) {
            bound = false;
            accessNeeded = true;
            callback.onStateChanged();
            callback.onAccessRequired(buildAccessIntent(pkg), promptAccess);
            return;
        } catch (Throwable t) {
            bound = false;
            Log.w(TAG, "bindService failed for " + pkg, t);
        }
        callback.onStateChanged();
    }

    private void disconnectInternal(boolean clearSnapshot) {
        worker.removeCallbacks(heartbeatTask);
        if (remote != null && listenerBinder != null) {
            try {
                transactListener(remote, TX_UNREGISTER_LISTENER, listenerBinder);
            } catch (Throwable ignored) { }
        }
        releaseBinding();
        resetStartupState();
        if (clearSnapshot) {
            callback.onSnapshot(null, hostPkg, "Data API");
        }
        callback.onStateChanged();
    }

    private void releaseBinding() {
        worker.removeCallbacks(heartbeatTask);
        remote = null;
        listenerBinder = null;
        connected = false;
        if (bound) {
            bound = false;
            try { app.unbindService(this); } catch (Throwable ignored) { }
        }
    }

    private void resetStartupState() {
        startupState = "";
        startupUnsupported = false;
        nextStartAttemptAt = 0L;
        startedAt = -1L;
        startFailures = 0;
        lastSentStart = null;
    }

    @Override
    public void onServiceConnected(final ComponentName name, final IBinder service) {
        worker.post(new Runnable() {
            @Override public void run() {
                if (closed || !enabled) return;
                if (name == null || hostPkg == null || !hostPkg.equals(name.getPackageName())) return;
                try {
                    int apiVer = transactGetApiVersion(service);
                    if (apiVer < 1) {
                        Log.w(TAG, "Unsupported Waze Mod Data API version: " + apiVer);
                        releaseBinding();
                        callback.onStateChanged();
                        return;
                    }
                    ListenerBinder lb = new ListenerBinder();
                    transactListener(service, TX_REGISTER_LISTENER, lb);
                    remote = service;
                    listenerBinder = lb;
                    connected = true;
                    accessNeeded = false;

                    Bundle snap = transactGetSnapshot(service);
                    startupUnsupported = snap == null || !snap.containsKey("background_allowed");
                    if (snap != null) publishBundle(snap);
                    Log.i(TAG, "Connected to Waze Mod Data API: " + hostPkg + " (v" + apiVer + ")");
                    syncBackgroundSession();
                    callback.onStateChanged();
                } catch (SecurityException se) {
                    Log.i(TAG, "Waze Mod Data API access not granted yet");
                    boolean prompt = pendingUserPrompt;
                    pendingUserPrompt = false;
                    releaseBinding();
                    accessNeeded = true;
                    callback.onSnapshot(null, hostPkg, "Data API");
                    callback.onStateChanged();
                    callback.onAccessRequired(buildAccessIntent(hostPkg), prompt);
                } catch (Throwable t) {
                    Log.w(TAG, "Failed connecting Waze Mod Data API", t);
                    releaseBinding();
                    callback.onStateChanged();
                }
            }
        });
    }

    @Override
    public void onServiceDisconnected(final ComponentName name) {
        worker.post(new Runnable() {
            @Override public void run() {
                if (name == null || hostPkg == null || !hostPkg.equals(name.getPackageName())) return;
                worker.removeCallbacks(heartbeatTask);
                remote = null;
                listenerBinder = null;
                connected = false;
                startupState = "";
                callback.onSnapshot(null, hostPkg, "Data API");
                callback.onStateChanged();
            }
        });
    }

    // API 26+ callback (không dùng @Override để biên dịch sạch với android-23.jar)
    public void onBindingDied(final ComponentName name) {
        worker.post(new Runnable() {
            @Override public void run() {
                if (closed || !enabled) return;
                if (name == null || hostPkg == null || !hostPkg.equals(name.getPackageName())) return;
                releaseBinding();
                callback.onSnapshot(null, hostPkg, "Data API");
                connectInternal(false);
            }
        });
    }

    // API 28+ callback
    public void onNullBinding(final ComponentName name) {
        worker.post(new Runnable() {
            @Override public void run() {
                if (name == null || hostPkg == null || !hostPkg.equals(name.getPackageName())) return;
                releaseBinding();
                callback.onStateChanged();
            }
        });
    }

    private void onHeartbeat() {
        if (closed || !enabled || remote == null) return;
        try {
            // Làm mới snapshot định kỳ mỗi 10 giây để giữ TTL tươi cả khi xe dừng yên
            Bundle snap = transactGetSnapshot(remote);
            if (snap != null) publishBundle(snap);
        } catch (SecurityException se) {
            releaseBinding();
            accessNeeded = true;
            callback.onSnapshot(null, hostPkg, "Data API");
            callback.onStateChanged();
            return;
        } catch (Throwable ignored) { }
        syncBackgroundSession();
    }

    private void syncBackgroundSession() {
        worker.removeCallbacks(heartbeatTask);
        if (closed || !enabled || remote == null) return;

        if (startupUnsupported) {
            startupState = "unsupported";
            worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
            callback.onStateChanged();
            return;
        }

        if (!autoStartBg) {
            try {
                Bundle r = transactSyncBackgroundSession(remote, muteBg, false);
                startupState = r != null ? safeString(r.getString("state"), "") : "";
            } catch (SecurityException se) {
                releaseBinding();
                accessNeeded = true;
                callback.onSnapshot(null, hostPkg, "Data API");
                callback.onStateChanged();
                return;
            } catch (Throwable ignored) { }
            worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
            callback.onStateChanged();
            return;
        }

        Bundle response;
        try {
            response = transactSyncBackgroundSession(remote, muteBg, true);
        } catch (SecurityException se) {
            boolean prompt = pendingUserPrompt;
            pendingUserPrompt = false;
            releaseBinding();
            accessNeeded = true;
            callback.onSnapshot(null, hostPkg, "Data API");
            callback.onStateChanged();
            callback.onAccessRequired(buildAccessIntent(hostPkg), prompt);
            return;
        }

        if (response == null) {
            startupUnsupported = true;
            startupState = "unsupported";
            worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
            callback.onStateChanged();
            return;
        }

        if (response.getInt("version", 0) != 2) {
            startupState = "incompatible";
            worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
            callback.onStateChanged();
            return;
        }

        String state = safeString(response.getString("state"), "unsupported");
        if ("stopped".equals(state) && startFailures >= 2) {
            startupState = "start_blocked";
        } else {
            startupState = state;
        }

        if ("consent_required".equals(state)) {
            boolean prompt = pendingUserPrompt;
            pendingUserPrompt = false;
            callback.onStateChanged();
            if (prompt && hostPkg != null) {
                callback.onAccessRequired(buildAccessIntent(hostPkg), true);
            }
            worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
            return;
        }

        if ("running".equals(state)) {
            startFailures = 0;
            nextStartAttemptAt = 0L;
            startedAt = -1L;
            pendingUserPrompt = false;
            callback.onStateChanged();
            worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
            return;
        }

        if ("starting".equals(state)) {
            if (startedAt >= 0L && SystemClock.elapsedRealtime() - startedAt >= STARTING_TIMEOUT_MS) {
                startupState = "start_blocked";
            }
            callback.onStateChanged();
            worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
            return;
        }

        if ("stopped".equals(state) || "error".equals(state) || "start_blocked".equals(state)) {
            long now = SystemClock.elapsedRealtime();
            if (now >= nextStartAttemptAt && response.containsKey("start")) {
                response.setClassLoader(PendingIntent.class.getClassLoader());
                @SuppressWarnings("deprecation")
                PendingIntent start = response.getParcelable("start");
                if (isTrustedStartIntent(start)) {
                    startedAt = now;
                    nextStartAttemptAt = now + Math.min(60000L, 5000L << Math.min(startFailures++, 4));
                    try {
                        if (!start.equals(lastSentStart)) {
                            start.send();
                            lastSentStart = start;
                        }
                        startupState = "starting";
                        callback.onStateChanged();
                        worker.postDelayed(heartbeatTask, STARTING_POLL_MS);
                        return;
                    } catch (Throwable denied) {
                        Log.w(TAG, "Background Waze Mod startup blocked", denied);
                        startupState = "start_blocked";
                    }
                } else {
                    startupState = "incompatible";
                }
            }
        }
        callback.onStateChanged();
        worker.postDelayed(heartbeatTask, HEARTBEAT_MS);
    }

    private boolean isTrustedStartIntent(PendingIntent start) {
        if (start == null || hostPkg == null || !hostPkg.equals(start.getCreatorPackage())) return false;
        try {
            int hostUid = app.getPackageManager().getApplicationInfo(hostPkg, 0).uid;
            if (start.getCreatorUid() != hostUid) return false;
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    Method m = PendingIntent.class.getMethod("isForegroundService");
                    Object res = m.invoke(start);
                    if (res instanceof Boolean && !((Boolean) res).booleanValue()) return false;
                } catch (Throwable ignored) { }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void publishBundle(Bundle b) {
        if (b == null) return;
        try {
            b.setClassLoader(Bundle.class.getClassLoader());
            int limit = b.getInt("speed_limit", 0);
            String street = b.getString("current_street", "");
            boolean avgZone = b.getBoolean("avg_zone", false);
            List<WazeModParser.RawAlert> rawAlerts = new ArrayList<WazeModParser.RawAlert>();
            Parcelable[] arr = b.getParcelableArray("alerts");
            if (arr != null) {
                for (Parcelable p : arr) {
                    if (!(p instanceof Bundle)) continue;
                    Bundle ab = (Bundle) p;
                    int type = ab.getInt("type", 0);
                    int dist = ab.getInt("distance_m", -1);
                    int val = ab.getInt("value", 0);
                    if (type > 0 && dist >= 0) {
                        rawAlerts.add(new WazeModParser.RawAlert(type, dist, val));
                    }
                }
            }
            RoadSource.Snapshot snap = WazeModParser.buildSnapshot(
                    limit, street, rawAlerts, avgZone, SystemClock.elapsedRealtime());
            String ch = "running".equals(startupState) ? "Data API · chạy ngầm" : "Data API";
            callback.onSnapshot(snap, hostPkg, ch);
        } catch (Throwable t) {
            Log.w(TAG, "Failed parsing Waze Mod snapshot", t);
        }
    }

    // ── Giao tiếp Binder thuần (khớp IWazeModData.aidl / WazeModDataService.java) ──

    private static int transactGetApiVersion(IBinder binder) throws RemoteException {
        Parcel in = Parcel.obtain();
        Parcel out = Parcel.obtain();
        try {
            in.writeInterfaceToken(WazeModParser.DATA_DESCRIPTOR);
            if (!binder.transact(TX_GET_API_VERSION, in, out, 0)) return 0;
            out.readException();
            return out.readInt();
        } finally {
            in.recycle();
            out.recycle();
        }
    }

    private static Bundle transactGetSnapshot(IBinder binder) throws RemoteException {
        Parcel in = Parcel.obtain();
        Parcel out = Parcel.obtain();
        try {
            in.writeInterfaceToken(WazeModParser.DATA_DESCRIPTOR);
            if (!binder.transact(TX_GET_SNAPSHOT, in, out, 0)) return null;
            out.readException();
            if (out.readInt() == 0) return null;
            return out.readBundle(Bundle.class.getClassLoader());
        } finally {
            in.recycle();
            out.recycle();
        }
    }

    private static void transactListener(IBinder binder, int txCode, IBinder listener) throws RemoteException {
        Parcel in = Parcel.obtain();
        Parcel out = Parcel.obtain();
        try {
            in.writeInterfaceToken(WazeModParser.DATA_DESCRIPTOR);
            in.writeStrongBinder(listener);
            binder.transact(txCode, in, out, 0);
            out.readException();
        } finally {
            in.recycle();
            out.recycle();
        }
    }

    private static Bundle transactSyncBackgroundSession(IBinder binder, boolean mute, boolean requestStart) {
        Parcel in = Parcel.obtain();
        Parcel out = Parcel.obtain();
        try {
            in.writeInterfaceToken(WazeModParser.DATA_DESCRIPTOR);
            in.writeInt(2);
            in.writeInt(mute ? 1 : 0);
            in.writeInt(requestStart ? 1 : 0);
            if (!binder.transact(TX_SYNC_BACKGROUND_SESSION, in, out, 0)) return null;
            out.readException();
            if (out.readInt() == 0) return null;
            return out.readBundle(PendingIntent.class.getClassLoader());
        } catch (SecurityException se) {
            throw se;
        } catch (Throwable t) {
            Log.w(TAG, "syncBackgroundSession error", t);
            return null;
        } finally {
            in.recycle();
            out.recycle();
        }
    }

    private static String safeString(String s, String def) {
        return s != null ? s : def;
    }
}
