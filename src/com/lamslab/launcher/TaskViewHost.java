package com.lamslab.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ô nhúng app thật (kiểu TaskView / ActivityView của Android Automotive).
 *
 * SurfaceView hiển thị một VirtualDisplay do launcher sở hữu; app chạy trên màn ảo đó nhờ TaskServer (root)
 * (am start --display), chạm được chuyển sang TaskServer để tiêm vào đúng màn ảo.
 * Chuyển ô ↔ toàn màn hình = gỡ host khỏi cha cũ, gắn vào cha mới: SurfaceView tạo lại, VirtualDisplay giữ nguyên
 * (setSurface + resize) nên app không khởi động lại. Khi surface mất (ô bị ẩn / launcher ra nền) màn ảo được
 * nối sang ImageReader 2 khung để vẫn "bật" (YouTube vẫn phát tiếng, Maps vẫn dẫn đường).
 *
 * Mọi socket/IO chạy trên luồng nền riêng; hàm public gọi từ luồng UI.
 */
public class TaskViewHost extends FrameLayout implements SurfaceHolder.Callback {
    private static final String TAG = "TaskView";
    // VIRTUAL_DISPLAY_FLAG_PUBLIC(1) | OWN_CONTENT_ONLY(8) | SUPPORTS_TOUCH(64, ẩn) | DESTROY_CONTENT_ON_REMOVAL(256, ẩn)
    private static final int VD_FLAGS = 1 | 8 | 64 | 256;

    public interface Listener {
        /** Không nhúng được → HomeActivity mở app bình thường + Toast. Gọi trên luồng UI; host đã tự đóng. */
        void onFallback(String pkg, String why);
    }

    /** 2.3.49: báo về luồng UI khi TaskServer trả START OK (để màn ẩn trả tiêu điểm về launcher). */
    public interface StartedListener {
        void onStarted(String pkg);
    }

    private final SurfaceView sv;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final boolean sysDirect;
    private StartedListener startedListener;
    private final AtomicInteger pending = new AtomicInteger();
    private final ExecutorService io = Executors.newSingleThreadExecutor(new ThreadFactory() {
        public Thread newThread(Runnable r) { Thread t = new Thread(r, "taskview-io"); t.setDaemon(true); return t; }
    });

    private VirtualDisplay vd;
    private volatile int displayId;
    private int dispW, dispH;
    private int dpi;
    private int dpiPct;
    private float pxScale = 1f;
    private Surface surface;
    private String pkg, pendingPkg;
    private volatile String pendingUri;
    private boolean hidden;
    private ImageReader sink;
    private HandlerThread sinkThread;
    private Handler sinkHandler;

    // kết nối tới TaskServer (chỉ đụng trên luồng io)
    private LocalSocket sock;
    private OutputStream out;
    private final BlockingQueue<String> replies = new LinkedBlockingQueue<String>();
    private static final Object SERVER_LOCK = new Object();
    private static Process suProc;

    /** Kiểm tra APK đang chạy ở chế độ Hệ thống AOSP-PiP (uid 1000 / chữ ký platform) hay không. */
    public static boolean isSystemPrivileged(Context c) {
        return SystemTaskEngine.isSystemPrivileged(c);
    }

    public TaskViewHost(Context c, Listener l) {
        super(c);
        listener = l;
        sysDirect = SystemTaskEngine.isSystemPrivileged(c);
        // Màn ảo mật độ thấp hơn → chữ/nút/biển rẽ của app nhỏ lại, thấy nhiều bản đồ hơn
        int pct = c.getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("taskview_dpi_pct", 70);
        if (pct < 50 || pct > 110) pct = 70;
        dpiPct = pct;
        dpi = Math.max(120, c.getResources().getDisplayMetrics().densityDpi * pct / 100);
        setBackgroundColor(Color.BLACK);
        sv = new SurfaceView(c);
        sv.getHolder().addCallback(this);
        addView(sv, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private VirtualDisplay createVd(DisplayManager dm, String name, int w, int h, int density, Surface surf) {
        if (sysDirect) {
            try {
                VirtualDisplay v = dm.createVirtualDisplay(name, w, h, density, surf, SystemTaskEngine.VD_FLAGS_SYSTEM);
                if (v != null) return v;
            } catch (Throwable e) {
                Log.w(TAG, "VD_FLAGS_SYSTEM không hỗ trợ, rơi về VD_FLAGS thường: " + e);
            }
        }
        return dm.createVirtualDisplay(name, w, h, density, surf, VD_FLAGS);
    }

    /** Trả phần trăm DPI hiện tại của ô nhúng (50..110). */
    public int getDpiPct() { return dpiPct; }

    /** Đổi mật độ chữ/nút của ô nhúng ngay lập tức (không cần khởi động lại app). */
    public void setDpiPct(int pct) {
        if (pct < 50) pct = 50;
        if (pct > 110) pct = 110;
        dpiPct = pct;
        dpi = Math.max(120, getContext().getResources().getDisplayMetrics().densityDpi * pct / 100);
        if (vd != null && dispW > 0 && dispH > 0) {
            try { vd.resize(dispW, dispH, dpi); } catch (Throwable e) { Log.w(TAG, "setDpiPct resize lỗi: " + e); }
        }
    }

    // ───────────────────────── API cho HomeActivity ─────────────────────────

    /** Còn màn ảo đang chạy (kể cả khi đang gỡ khỏi cây view). */
    public boolean isActive() { return vd != null || pendingPkg != null; }

    public String pkg() { return pkg; }

    public void setOnStarted(StartedListener l) { startedListener = l; }

    /** 2.3.49: chạy app trên VirtualDisplay ẩn (ImageReader sink, không gắn SurfaceView). */
    public void launchHidden(String p, int w, int h) {
        if (!TaskProto.validPkg(p)) { fallback(p, "tên gói không hợp lệ"); return; }
        hidden = true;
        if (vd != null) {
            if (sink == null) {
                startSink();
                if (sink == null) { fallback(p, "không tạo lại được ImageReader"); return; }
            }
            if (!p.equals(pkg)) {
                pkg = p;
                final int d = displayId;
                io.execute(new Runnable() { public void run() { closeTasks(d); } });
            }
            startAsync(p, displayId);
            return;
        }
        if (w <= 0 || h <= 0) { fallback(p, "kích thước màn ẩn không hợp lệ"); return; }
        dispW = w;
        dispH = h;
        pkg = p;
        pendingPkg = null;
        ImageReader r = null;
        try {
            r = createSink();
            if (r == null) throw new IllegalStateException("không tạo được ImageReader");
            DisplayManager dm = (DisplayManager) getContext().getSystemService(Context.DISPLAY_SERVICE);
            vd = createVd(dm, "lams-taskview-hid", dispW, dispH, dpi, r.getSurface());
            if (vd == null || vd.getDisplay() == null) throw new IllegalStateException("không tạo được màn ảo");
            displayId = vd.getDisplay().getDisplayId();
            sink = r;
            r = null;
        } catch (Throwable e) {
            Log.w(TAG, "createVirtualDisplay (ẩn) lỗi: " + e);
            if (r != null) { try { r.close(); } catch (Throwable ignored) { } }
            vd = null;
            displayId = 0;
            fallback(p, "không tạo được màn ảo");
            return;
        }
        if (displayId <= 0) { fallback(p, "displayId không hợp lệ"); return; }
        startAsync(p, displayId);
    }

    /** 2.3.49: cho màn ẩn đi ngủ (tắt surface + đóng ImageReader để khỏi tốn GPU; app ra nền). */
    public void sleepHidden() {
        if (!hidden || vd == null) return;
        try { vd.setSurface(null); } catch (Throwable e) { Log.w(TAG, "sleepHidden lỗi: " + e); }
        stopSink();
    }

    /** 2.1.45: ẩn/hiện chính SurfaceView – SurfaceView không tự ẩn theo cha (mặt thẻ GONE) nên vẽ đè lên mặt khác.
     *  Ẩn → surface bị huỷ, màn ảo chuyển sang ImageReader (app vẫn chạy). */
    public void setShown(boolean v) {
        int want = v ? VISIBLE : INVISIBLE;
        if (sv.getVisibility() != want) sv.setVisibility(want);
    }

    /** Hệ số co giãn của cha (stage co giãn → buffer phải đúng số điểm ảnh thật). Toàn màn hình = 1. */
    public void setPxScale(float s) {
        if (s <= 0.05f) s = 1f;
        pxScale = s;
        applyFixedSize();
    }

    /** Chạy app trong ô. Đã chạy đúng app này rồi thì chỉ giữ nguyên. */
    public void launch(String p) {
        if (!TaskProto.validPkg(p)) { fallback(p, "tên gói không hợp lệ"); return; }
        if (vd != null) {
            if (p.equals(pkg)) return;
            pkg = p;
            final int d = displayId;
            io.execute(new Runnable() { public void run() { closeTasks(d); } });   // 2.1.44: đóng app cũ trong ô trước
            startAsync(p, d);
            return;
        }
        pkg = p;
        pendingPkg = p;
        createIfReady();
    }

    /** 2.1.46: mở đường dẫn dẫn đường bằng app trong ô (màn ảo phải đang có). */
    /** onFail chạy trên UI khi VIEW không thành (để nơi gọi rơi về mở dẫn đường kiểu thường). */
    private volatile Runnable viewFail;

    public void view(final String p, final String uri, Runnable onFail) {
        viewFail = onFail;
        if (!TaskProto.validPkg(p) || !TaskProto.validNavUri(uri)) { failView("uri"); return; }
        final int d = displayId;
        if (vd == null || d <= 0) { pendingUri = uri; launch(p); return; }   // chưa có màn ảo: tạo + START rồi VIEW
        if (!p.equals(pkg)) io.execute(new Runnable() { public void run() { closeTasks(d); } });
        pkg = p;
        io.execute(new Runnable() { public void run() {
            if (sysDirect) {
                String err = SystemTaskEngine.viewUriOnDisplay(getContext(), p, uri, d);
                if (err != null) failView(err);
                return;
            }
            if (!ensureConn()) return;
            replies.clear();
            if (!sendLine(TaskProto.encView(d, p, uri))) { failView("gửi"); return; }
            String r = waitReply(25000);
            if (r == null || !r.startsWith(TaskProto.OK)) failView(String.valueOf(r));
        } });
    }

    /** 2.1.46: app trong ô lỡ bị bật ra màn chính (vd mở từ thông báo) → gửi lại START để TaskServer kéo task về màn ảo. */
    public void reclaim() {
        if (vd != null && pkg != null && displayId > 0 && pendingPkg == null) startAsync(pkg, displayId);
    }

    /** Phím Back vào app trong ô. */
    public void back() { key(TaskProto.KEY_BACK); }

    /** 2.1.53: YouTube trong ô bật/tắt video đầy khung. */
    public void ytFull(final boolean on) {
        final int d = displayId;
        if (d <= 0) return;
        if (sysDirect) {
            if (!on) key(TaskProto.KEY_BACK);
            return;
        }
        io.execute(new Runnable() { public void run() {
            if (!ensureConn()) return;
            replies.clear();
            if (!sendLine(TaskProto.encYtFull(d, on))) return;
            String r = waitReply(15000);
            if (r == null || !r.startsWith(TaskProto.OK)) Log.w(TAG, "YTFULL: " + r);
        } });
    }

    /** Gửi phím được phép (Back / F) vào app trong ô. */
    public void key(final int code) {
        final int d = displayId;
        if (d <= 0) return;
        io.execute(new Runnable() { public void run() {
            if (sysDirect) {
                SystemTaskEngine.injectKey(d, code);
                return;
            }
            if (!ensureConn()) return;
            sendLine(TaskProto.encKey(d, code));
        } });
    }

    /** Kết thúc phiên: huỷ màn ảo (app trên đó bị đóng), ngắt TaskServer. */
    public void close() {
        pendingPkg = null;
        pkg = null;
        final VirtualDisplay v = vd;
        final int d = displayId;
        vd = null;
        displayId = 0;
        if (v == null) {
            stopSink();
            if (hidden && sinkThread != null) { try { sinkThread.quitSafely(); } catch (Throwable ignored) { } sinkThread = null; sinkHandler = null; }
            return;
        }
        // 2.1.44: Android đẩy task của màn ảo bị huỷ về màn chính (cờ DESTROY_CONTENT không có hiệu lực trên box)
        // → nhờ TaskServer xoá task trên màn ảo TRƯỚC, rồi mới huỷ màn ảo. Không giết TaskServer (host khác còn dùng; tự thoát khi rảnh 60 s).
        io.execute(new Runnable() { public void run() {
            closeTasks(d);
            ui.post(new Runnable() { public void run() {
                try { v.release(); } catch (Throwable ignored) { }
                stopSink();
                if (hidden && sinkThread != null) { try { sinkThread.quitSafely(); } catch (Throwable ignored) { } sinkThread = null; sinkHandler = null; }
            } });
        } });
    }

    /** Chạy trên luồng io: xoá mọi task trên màn ảo d (chờ tối đa 6 s). */
    private void closeTasks(int d) {
        if (d <= 0) return;
        if (sysDirect) {
            SystemTaskEngine.closeTasksOnDisplay(d);
            return;
        }
        if (!ensureConn()) return;
        replies.clear();
        if (!sendLine(TaskProto.encClose(d))) return;
        String r = waitReply(6000);
        if (r == null || !r.startsWith(TaskProto.OK)) Log.w(TAG, "CLOSE " + d + ": " + r);
    }

    // ───────────────────────── SurfaceHolder.Callback ─────────────────────────

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        applyFixedSize();
    }

    private void applyFixedSize() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int dw = Math.max(64, Math.round(w * pxScale)), dh = Math.max(64, Math.round(h * pxScale));
        sv.getHolder().setFixedSize(dw, dh);
    }

    public void surfaceCreated(SurfaceHolder holder) {
        surface = holder.getSurface();
    }

    public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        if (hidden) return;
        surface = holder.getSurface();
        if (w <= 0 || h <= 0) return;
        boolean sizeChanged = w != dispW || h != dispH;
        dispW = w;
        dispH = h;
        if (vd == null) {
            createIfReady();
            return;
        }
        try {
            if (sizeChanged) vd.resize(w, h, dpi);
            vd.setSurface(surface);
        } catch (Throwable e) {
            Log.w(TAG, "setSurface/resize lỗi: " + e);
        }
        stopSink();
    }

    public void surfaceDestroyed(SurfaceHolder holder) {
        if (hidden) return;
        surface = null;
        if (vd != null) startSink();   // giữ màn ảo ON bằng ImageReader
    }

    // ───────────────────────── màn ảo ─────────────────────────

    private void createIfReady() {
        if (hidden || vd != null || pendingPkg == null || surface == null || !surface.isValid() || dispW <= 0 || dispH <= 0) return;
        final String p = pendingPkg;
        try {
            DisplayManager dm = (DisplayManager) getContext().getSystemService(Context.DISPLAY_SERVICE);
            vd = createVd(dm, "lams-taskview", dispW, dispH, dpi, surface);
            if (vd == null || vd.getDisplay() == null) throw new IllegalStateException("không tạo được màn ảo");
            displayId = vd.getDisplay().getDisplayId();
        } catch (Throwable e) {
            Log.w(TAG, "createVirtualDisplay lỗi: " + e);
            vd = null;
            displayId = 0;
            fallback(p, "không tạo được màn ảo");
            return;
        }
        if (displayId <= 0) { fallback(p, "displayId không hợp lệ"); return; }
        pendingPkg = null;
        startAsync(p, displayId);
    }

    private void startAsync(final String p, final int d) {
        io.execute(new Runnable() { public void run() {
            if (sysDirect) {
                String err = SystemTaskEngine.startPackageOnDisplay(getContext(), p, d);
                if (err != null) {
                    if (pendingUri != null) { pendingUri = null; failView("start"); }
                    postFallback(p, err);
                    return;
                }
                final StartedListener sl = startedListener;
                if (sl != null) ui.post(new Runnable() { public void run() {
                    if (vd != null && p.equals(pkg)) sl.onStarted(p);
                } });
                String u = pendingUri;
                pendingUri = null;
                if (u != null) {
                    String verr = SystemTaskEngine.viewUriOnDisplay(getContext(), p, u, d);
                    if (verr != null) failView(verr);
                }
                return;
            }
            if (!ensureConn()) { postFallback(p, "không có quyền root / TaskServer không lên"); return; }
            replies.clear();
            if (!sendLine(TaskProto.encStart(d, p))) { postFallback(p, "mất kết nối TaskServer"); return; }
            String r = waitReply(25000);
            if (r == null) { postFallback(p, "TaskServer không trả lời"); return; }
            if (!r.startsWith(TaskProto.OK)) { if (pendingUri != null) { pendingUri = null; failView("start"); } postFallback(p, r); return; }
            final StartedListener sl = startedListener;
            if (sl != null) ui.post(new Runnable() { public void run() {
                if (vd != null && p.equals(pkg)) sl.onStarted(p);
            } });
            String u = pendingUri;
            pendingUri = null;
            if (u != null) {   // 2.1.46: lệnh dẫn đường chờ màn ảo
                replies.clear();
                if (!sendLine(TaskProto.encView(d, p, u))) failView("gửi");
                else { String v = waitReply(25000); if (v == null || !v.startsWith(TaskProto.OK)) failView(String.valueOf(v)); }
            }
        } });
    }

    private void failView(String why) {
        Log.w(TAG, "VIEW lỗi: " + why);
        final Runnable f = viewFail;
        viewFail = null;
        if (f != null) ui.post(f);
    }

    private void postFallback(final String p, final String why) {
        ui.post(new Runnable() { public void run() {
            if (hidden && vd == null) return;
            fallback(p, why);
        } });
    }

    private void fallback(String p, String why) {
        Log.w(TAG, "dự phòng: " + why);
        close();
        if (listener != null) listener.onFallback(p, why);
    }

    // ───────────────────────── ImageReader dự phòng ─────────────────────────

    private ImageReader createSink() {
        if (dispW <= 0 || dispH <= 0) return null;
        if (sinkThread == null) {
            sinkThread = new HandlerThread("taskview-sink");
            sinkThread.start();
            sinkHandler = new Handler(sinkThread.getLooper());
        }
        ImageReader r = ImageReader.newInstance(dispW, dispH, PixelFormat.RGBA_8888, 2);
        r.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
            public void onImageAvailable(ImageReader rd) {
                try { Image im = rd.acquireLatestImage(); if (im != null) im.close(); } catch (Throwable ignored) { }
            }
        }, sinkHandler);
        return r;
    }

    private void startSink() {
        if (vd == null || dispW <= 0 || dispH <= 0) return;
        try {
            ImageReader old = sink;
            ImageReader r = createSink();
            if (r == null) return;
            sink = r;
            vd.setSurface(r.getSurface());
            if (old != null) { try { old.close(); } catch (Throwable ignored) { } }
        } catch (Throwable e) {
            Log.w(TAG, "ImageReader lỗi: " + e);
        }
    }

    private void stopSink() {
        ImageReader r = sink;
        sink = null;
        if (r != null) { try { r.close(); } catch (Throwable ignored) { } }
    }

    // ───────────────────────── chạm ─────────────────────────

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        final int d = displayId;
        if (d <= 0 || vd == null || dispW <= 0 || getWidth() <= 0 || getHeight() <= 0) return true;
        int am = e.getActionMasked();
        if (am == MotionEvent.ACTION_MOVE && pending.get() > 24) return true;   // nghẽn → bỏ bớt MOVE
        final int n = Math.min(e.getPointerCount(), TaskProto.MAX_POINTERS);
        int act = e.getAction();
        if (am == MotionEvent.ACTION_POINTER_DOWN || am == MotionEvent.ACTION_POINTER_UP) {
            if (e.getActionIndex() >= n) return true;
        } else {
            act = am;
        }
        final int action = act;
        final long downTime = e.getDownTime();
        final long eventTime = e.getEventTime();
        final int[] ids = new int[n];
        final float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            ids[i] = e.getPointerId(i);
            xs[i] = TaskProto.scale(e.getX(i), getWidth(), dispW);
            ys[i] = TaskProto.scale(e.getY(i), getHeight(), dispH);
        }
        if (sysDirect) {
            pending.incrementAndGet();
            io.execute(new Runnable() { public void run() {
                try {
                    SystemTaskEngine.injectTouch(d, action, downTime, eventTime, n, ids, xs, ys);
                } finally { pending.decrementAndGet(); }
            } });
            return true;
        }
        final String line = TaskProto.encTouch(d, action, downTime, eventTime, n, ids, xs, ys);
        pending.incrementAndGet();
        io.execute(new Runnable() { public void run() {
            try {
                if (sock == null) return;   // không tự dựng server vì một cú chạm
                sendLine(line);
            } finally { pending.decrementAndGet(); }
        } });
        return true;
    }

    // ───────────────────────── kết nối TaskServer (luồng io) ─────────────────────────

    private boolean ensureConn() {
        if (sock != null) return true;
        if (tryConnect()) return true;
        launchServer();
        long end = System.currentTimeMillis() + 9000;
        while (System.currentTimeMillis() < end) {
            try { Thread.sleep(150); } catch (InterruptedException ignored) { }
            if (tryConnect()) return true;
        }
        return false;
    }

    private boolean tryConnect() {
        LocalSocket s = new LocalSocket();
        try {
            s.connect(new LocalSocketAddress(TaskProto.SOCKET, LocalSocketAddress.Namespace.ABSTRACT));
        } catch (Throwable e) {
            try { s.close(); } catch (Throwable ignored) { }
            return false;
        }
        try {
            sock = s;
            out = s.getOutputStream();
            replies.clear();
            startReader(s);
            sendLine(TaskProto.PING);
            String r = waitReply(1500);
            if (TaskProto.PONG.equals(r)) return true;
            Log.w(TAG, "PING trả lời: " + r);
        } catch (Throwable e) { Log.w(TAG, "PING lỗi: " + e); }
        closeConn();
        return false;
    }

    private void startReader(final LocalSocket s) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                    String ln;
                    while ((ln = in.readLine()) != null) replies.offer(ln);
                } catch (Throwable ignored) { }
                replies.offer("ERR mất kết nối");
                io.execute(new Runnable() { public void run() { if (sock == s) closeConn(); } });
            }
        }, "taskview-read");
        t.setDaemon(true);
        t.start();
    }

    private String waitReply(long ms) {
        try { return replies.poll(ms, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { return null; }
    }

    private boolean sendLine(String line) {
        try {
            OutputStream o = out;
            if (o == null) return false;
            o.write((line + "\n").getBytes("UTF-8"));
            o.flush();
            return true;
        } catch (Throwable e) {
            closeConn();
            return false;
        }
    }

    private void closeConn() {
        LocalSocket s = sock;
        sock = null;
        out = null;
        if (s != null) { try { s.close(); } catch (Throwable ignored) { } }
    }

    /** Kiểm tra nhanh (<2 ms) xem TaskServer (Root hoặc ADB) có đang chạy không. */
    public static boolean isServerReachable() {
        LocalSocket s = new LocalSocket();
        try {
            s.connect(new LocalSocketAddress(TaskProto.SOCKET, LocalSocketAddress.Namespace.ABSTRACT));
            s.close();
            return true;
        } catch (Throwable ignored) {
            try { s.close(); } catch (Throwable ignored2) { }
            return false;
        }
    }

    /** Thử khởi chạy TaskServer qua ADB nội bộ (127.0.0.1:5555) cho máy chưa root (vd Carlinkit Tbox Ultra 2). Trả về null nếu thành công. */
    public static String tryStartViaAdb(Context c) {
        if (c == null) return "Thiếu Context";
        String apk = c.getApplicationInfo().sourceDir;
        String cmd = AdbLocalClient.buildTaskServerShellCmd(apk, android.os.Process.myUid());
        if (cmd.length() == 0) return "Đường dẫn APK không hợp lệ";
        if (!AdbLocalClient.isPortOpen(AdbLocalClient.DEFAULT_PORT, 400)) {
            return "Cổng ADB nội bộ 5555 chưa mở (hãy chạy 'adb tcpip 5555' hoặc bật Gỡ lỗi ADB qua mạng)";
        }
        return AdbLocalClient.runShell(c.getFilesDir(), AdbLocalClient.DEFAULT_PORT, cmd, 4000);
    }

    /** Chạy TaskServer dưới root; nếu máy chưa root thì tự thử dự phòng qua ADB nội bộ (127.0.0.1:5555). */
    private void launchServer() {
        synchronized (SERVER_LOCK) {
            boolean suOk = false;
            try {
                String apk = getContext().getApplicationInfo().sourceDir;
                // 2.1.44: đường dẫn Android 11+ có "~~" (/data/app/~~xxx==/pkg-yyy==/base.apk) – trước đây bị chặn nên su không bao giờ được gọi
                if (apk == null || !apk.matches("^[A-Za-z0-9_./=+~\\-]+$")) { Log.w(TAG, "đường dẫn APK lạ: " + apk); return; }
                // 2.1.44: ghi log ra /data/local/tmp/lams_taskserver.log (chẩn đoán qua adb); không giết bản đang khởi động
                if (suProc != null) {
                    try { suProc.exitValue(); } catch (IllegalThreadStateException alive) { Log.i(TAG, "TaskServer đang khởi động – chờ"); return; }
                }
                // dừng TaskServer phiên bản cũ; tên lớp ghép qua $C để chính lệnh su này không khớp mẫu pkill
                String cmd = "pkill -f 'carlauncher[.]TaskServer'; C=com.lamslab.launcher; CLASSPATH='" + apk + "' exec app_process /system/bin $C.TaskServer "
                        + android.os.Process.myUid() + " >>/data/local/tmp/lams_taskserver.log 2>&1";
                ProcessBuilder pb = new ProcessBuilder("su", "-c", cmd);
                pb.redirectErrorStream(true);
                suProc = pb.start();
                try { Thread.sleep(200); } catch (InterruptedException ignored) { }
                try {
                    int code = suProc.exitValue();
                    Log.w(TAG, "su thoát sớm với mã " + code);
                } catch (IllegalThreadStateException alive) {
                    suOk = true;
                    Log.i(TAG, "đã gọi su để chạy TaskServer");
                }
            } catch (Throwable e) {
                Log.w(TAG, "không chạy được su: " + e);
            }
            if (!suOk) {
                String adbErr = tryStartViaAdb(getContext());
                if (adbErr == null) {
                    Log.i(TAG, "đã khởi chạy TaskServer qua ADB TCP 127.0.0.1:5555 (không cần root)");
                } else {
                    Log.w(TAG, "ADB dự phòng không khả dụng: " + adbErr);
                    RootWatch.suFailed();
                }
            }
        }
    }

    // ───────────────────────── biểu tượng vẽ tay (không thêm tài nguyên) ─────────────────────────

    public static final int G_BACK = 0, G_EXPAND = 1, G_SHRINK = 2, G_FRAME = 3, G_SCREEN = 4;

    public static View glyph(Context c, final int kind, final int color) {
        return new View(c) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override
            protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                p.setStyle(Paint.Style.STROKE);
                p.setColor(color);
                p.setStrokeWidth(Math.max(2f, w * 0.09f));
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                Path a = new Path();
                if (kind == G_BACK) {
                    a.moveTo(0.60f * w, 0.24f * h); a.lineTo(0.32f * w, 0.50f * h); a.lineTo(0.60f * w, 0.76f * h);
                    a.moveTo(0.32f * w, 0.50f * h); a.lineTo(0.76f * w, 0.50f * h);
                } else if (kind == G_EXPAND) {
                    a.moveTo(0.55f * w, 0.20f * h); a.lineTo(0.80f * w, 0.20f * h); a.lineTo(0.80f * w, 0.45f * h);
                    a.moveTo(0.80f * w, 0.20f * h); a.lineTo(0.52f * w, 0.48f * h);
                    a.moveTo(0.45f * w, 0.80f * h); a.lineTo(0.20f * w, 0.80f * h); a.lineTo(0.20f * w, 0.55f * h);
                    a.moveTo(0.20f * w, 0.80f * h); a.lineTo(0.48f * w, 0.52f * h);
                } else if (kind == G_FRAME) {
                    // 2.1.54: video đầy khung – 4 góc ngoặc + nút play đặc ở giữa
                    float k = 0.22f;
                    a.moveTo(0.14f * w, (0.18f + k) * h); a.lineTo(0.14f * w, 0.18f * h); a.lineTo((0.14f + k) * w, 0.18f * h);
                    a.moveTo((0.86f - k) * w, 0.18f * h); a.lineTo(0.86f * w, 0.18f * h); a.lineTo(0.86f * w, (0.18f + k) * h);
                    a.moveTo(0.86f * w, (0.82f - k) * h); a.lineTo(0.86f * w, 0.82f * h); a.lineTo((0.86f - k) * w, 0.82f * h);
                    a.moveTo((0.14f + k) * w, 0.82f * h); a.lineTo(0.14f * w, 0.82f * h); a.lineTo(0.14f * w, (0.82f - k) * h);
                    cv.drawPath(a, p);
                    Path t = new Path();
                    t.moveTo(0.42f * w, 0.36f * h); t.lineTo(0.64f * w, 0.50f * h); t.lineTo(0.42f * w, 0.64f * h); t.close();
                    p.setStyle(Paint.Style.FILL);
                    cv.drawPath(t, p);
                    return;
                } else if (kind == G_SCREEN) {
                    // 2.1.54: toàn màn hình xe – khung màn hình bo góc + 2 mũi tên chéo bung ra
                    android.graphics.RectF r = new android.graphics.RectF(0.12f * w, 0.24f * h, 0.88f * w, 0.76f * h);
                    p.setStrokeWidth(Math.max(2f, w * 0.07f));
                    cv.drawRoundRect(r, w * 0.08f, w * 0.08f, p);
                    p.setStrokeWidth(Math.max(2f, w * 0.08f));
                    a.moveTo(0.52f * w, 0.36f * h); a.lineTo(0.72f * w, 0.36f * h); a.lineTo(0.72f * w, 0.50f * h);
                    a.moveTo(0.72f * w, 0.36f * h); a.lineTo(0.56f * w, 0.50f * h);
                    a.moveTo(0.48f * w, 0.64f * h); a.lineTo(0.28f * w, 0.64f * h); a.lineTo(0.28f * w, 0.50f * h);
                    a.moveTo(0.28f * w, 0.64f * h); a.lineTo(0.44f * w, 0.50f * h);
                } else {
                    a.moveTo(0.80f * w, 0.45f * h); a.lineTo(0.55f * w, 0.45f * h); a.lineTo(0.55f * w, 0.20f * h);
                    a.moveTo(0.55f * w, 0.45f * h); a.lineTo(0.82f * w, 0.18f * h);
                    a.moveTo(0.20f * w, 0.55f * h); a.lineTo(0.45f * w, 0.55f * h); a.lineTo(0.45f * w, 0.80f * h);
                    a.moveTo(0.45f * w, 0.55f * h); a.lineTo(0.18f * w, 0.82f * h);
                }
                cv.drawPath(a, p);
            }
        };
    }
}
