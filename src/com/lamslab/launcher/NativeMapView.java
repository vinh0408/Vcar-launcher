package com.lamslab.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bản đồ thuần Android Canvas (KHÔNG dùng WebView) — chạy ổn định tuyệt đối trên cả bản
 * AOSP-PiP hệ thống (uid 1000, nơi Android cấm khởi tạo WebView) lẫn bản chuẩn.
 * Hỗ trợ:
 *  - Gạch bản đồ thật (ban đêm: CartoDB Dark Matter @2x; ban ngày: Google Road tiếng Việt) + cache RAM & đĩa
 *  - Xoay theo hướng xe chạy (Heading-up) mượt, mũi tên xe phát sáng
 *  - Kéo tay xem bản đồ, chụm 2 ngón phóng/thu, bấm nút + / − / 🧭 / ◎
 */
public final class NativeMapView extends View {
    private static final int TILE_PX = 256;
    private static final String UA = "VcarLauncher/3.4 (Android; +https://github.com/vinh0408/Vcar-launcher)";

    private static final LruCache<String, Bitmap> MEM_CACHE = new LruCache<String, Bitmap>(72);
    private static final Set<String> IN_FLIGHT = Collections.synchronizedSet(new HashSet<String>());
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);

    private final File diskDir;
    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint darkInvertPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint puckPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final ScaleGestureDetector scaleDetector;

    private double centerLat = NativeMapTiles.DEFAULT_LAT;
    private double centerLon = NativeMapTiles.DEFAULT_LON;
    private double gpsLat = Double.NaN;
    private double gpsLon = Double.NaN;
    private float gpsBearing = 0f;
    private float displayBearing = 0f;
    private int zoom = NativeMapTiles.DEFAULT_ZOOM;
    private float pinchScale = 1f;
    private boolean isDay = false;
    private int accentColor = 0xFF3DA9FC;
    private boolean follow = true;
    private boolean headingUp = true;
    private boolean tileFailed = false;

    private float lastX, lastY;
    private boolean dragging;
    private long lastTapMs;

    private Runnable stateListener;

    public NativeMapView(Context ctx) {
        super(ctx);
        diskDir = new File(ctx.getCacheDir(), "vcar_map_tiles");
        if (!diskDir.exists()) diskDir.mkdirs();

        // Bộ lọc làm tối nhẹ khi fallback sang Google Road vào ban đêm
        ColorMatrix cm = new ColorMatrix(new float[]{
                -0.82f, 0, 0, 0, 232,
                0, -0.82f, 0, 0, 236,
                0, 0, -0.78f, 0, 245,
                0, 0, 0, 1f, 0
        });
        darkInvertPaint.setColorFilter(new ColorMatrixColorFilter(cm));

        gridPaint.setStrokeWidth(1f);
        haloPaint.setStyle(Paint.Style.FILL);
        puckPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(4.5f);
        strokePaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(22f);
        textPaint.setTextAlign(Paint.Align.CENTER);

        scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                pinchScale *= d.getScaleFactor();
                if (pinchScale >= 1.45f) {
                    zoomBy(1);
                    pinchScale = 1f;
                } else if (pinchScale <= 0.68f) {
                    zoomBy(-1);
                    pinchScale = 1f;
                }
                invalidate();
                return true;
            }
        });
    }

    public void setStateListener(Runnable r) {
        this.stateListener = r;
    }

    public void setTheme(boolean day, int accent) {
        boolean changed = (this.isDay != day) || (this.accentColor != accent);
        this.isDay = day;
        this.accentColor = accent;
        if (changed) invalidate();
    }

    public void updatePosition(double lat, double lon, float bearing, float speedKmh) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return;
        gpsLat = NativeMapTiles.clampLat(lat);
        gpsLon = NativeMapTiles.normalizeLon(lon);
        if (speedKmh >= 2.5f && bearing >= 0f) {
            gpsBearing = bearing;
            float diff = ((gpsBearing - displayBearing + 540f) % 360f) - 180f;
            displayBearing = (displayBearing + diff * 0.45f + 360f) % 360f;
        }
        if (follow) {
            centerLat = gpsLat;
            centerLon = gpsLon;
        }
        invalidate();
    }

    public void zoomBy(int delta) {
        int nz = NativeMapTiles.clampZoom(zoom + delta);
        if (nz != zoom) {
            zoom = nz;
            invalidate();
        }
    }

    public void toggleHeadingUp() {
        headingUp = !headingUp;
        if (headingUp) recenter();
        else invalidate();
        if (stateListener != null) stateListener.run();
    }

    public boolean isHeadingUp() { return headingUp; }

    public boolean isFollowing() { return follow; }

    public void recenter() {
        follow = true;
        if (!Double.isNaN(gpsLat) && !Double.isNaN(gpsLon)) {
            centerLat = gpsLat;
            centerLon = gpsLon;
        }
        invalidate();
        if (stateListener != null) stateListener.run();
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        scaleDetector.onTouchEvent(ev);
        if (scaleDetector.isInProgress()) {
            dragging = false;
            return true;
        }
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            lastX = ev.getX();
            lastY = ev.getY();
            dragging = true;
            long now = System.currentTimeMillis();
            if (now - lastTapMs < 280L) {
                zoomBy(1);
                lastTapMs = 0L;
            } else {
                lastTapMs = now;
            }
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        } else if (action == MotionEvent.ACTION_MOVE && dragging) {
            float dx = ev.getX() - lastX;
            float dy = ev.getY() - lastY;
            if (Math.abs(dx) > 1.5f || Math.abs(dy) > 1.5f) {
                lastX = ev.getX();
                lastY = ev.getY();
                if (follow) {
                    follow = false;
                    if (stateListener != null) stateListener.run();
                }
                // Chuyển độ dời màn hình (có xét góc xoay) sang độ dời gạch bản đồ
                double rad = headingUp ? Math.toRadians(displayBearing) : 0.0;
                double rdx = dx * Math.cos(rad) - dy * Math.sin(rad);
                double rdy = dx * Math.sin(rad) + dy * Math.cos(rad);
                double tx = NativeMapTiles.lonToTileX(centerLon, zoom) - rdx / TILE_PX;
                double ty = NativeMapTiles.latToTileY(centerLat, zoom) - rdy / TILE_PX;
                int maxT = 1 << zoom;
                ty = Math.max(0.1, Math.min(maxT - 0.1, ty));
                centerLon = NativeMapTiles.tileXToLon(tx, zoom);
                centerLat = NativeMapTiles.tileYToLat(ty, zoom);
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            dragging = false;
            return true;
        }
        return super.onTouchEvent(ev);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Nền chờ gọn đẹp khớp ngày/đêm
        canvas.drawColor(isDay ? 0xFFE6EEF6 : 0xFF0E1624);

        float pivotX = w * 0.5f;
        float pivotY = (follow && headingUp) ? (h * 0.62f) : (h * 0.5f);

        double cTileX = NativeMapTiles.lonToTileX(centerLon, zoom);
        double cTileY = NativeMapTiles.latToTileY(centerLat, zoom);
        int maxT = 1 << zoom;

        // Khi xoay bản đồ cần vẽ rộng thêm theo đường chéo màn hình để không hở góc
        float diag = (float) Math.hypot(w, h) * 0.56f;
        int minTx = (int) Math.floor(cTileX - diag / TILE_PX) - 1;
        int maxTx = (int) Math.floor(cTileX + diag / TILE_PX) + 1;
        int minTy = Math.max(0, (int) Math.floor(cTileY - diag / TILE_PX) - 1);
        int maxTy = Math.min(maxT - 1, (int) Math.floor(cTileY + diag / TILE_PX) + 1);

        canvas.save();
        if (headingUp && displayBearing != 0f) {
            canvas.rotate(-displayBearing, pivotX, pivotY);
        }

        gridPaint.setColor(isDay ? 0x1A0F1722 : 0x14FFFFFF);
        int drawnTiles = 0;
        for (int ty = minTy; ty <= maxTy; ty++) {
            for (int tx = minTx; tx <= maxTx; tx++) {
                float left = pivotX + (float) ((tx - cTileX) * TILE_PX);
                float top = pivotY + (float) ((ty - cTileY) * TILE_PX);
                dstRect.set(left, top, left + TILE_PX + 0.5f, top + TILE_PX + 0.5f);

                String key = NativeMapTiles.cacheKey(isDay, zoom, tx, ty);
                Bitmap bmp = MEM_CACHE.get(key);
                if (bmp != null && !bmp.isRecycled()) {
                    srcRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
                    // Nếu ban đêm phải fallback sang gạch Google sáng (đánh dấu qua key phụ) thì dùng bộ lọc tối
                    boolean useDarkFilter = !isDay && MEM_CACHE.get(key + "_fb") != null;
                    canvas.drawBitmap(bmp, srcRect, dstRect, useDarkFilter ? darkInvertPaint : tilePaint);
                    drawnTiles++;
                } else {
                    canvas.drawRect(dstRect, gridPaint);
                    requestTile(isDay, zoom, tx, ty, key);
                }
            }
        }

        // Vẽ mũi tên vị trí xe (theo GPS thật, hoặc tại tâm mặc định nếu chưa có fix)
        double carLat = !Double.isNaN(gpsLat) ? gpsLat : centerLat;
        double carLon = !Double.isNaN(gpsLon) ? gpsLon : centerLon;
        float carX = pivotX + (float) ((NativeMapTiles.lonToTileX(carLon, zoom) - cTileX) * TILE_PX);
        float carY = pivotY + (float) ((NativeMapTiles.latToTileY(carLat, zoom) - cTileY) * TILE_PX);

        canvas.save();
        canvas.translate(carX, carY);
        canvas.rotate(displayBearing);

        haloPaint.setColor((accentColor & 0x00FFFFFF) | 0x3D000000);
        canvas.drawCircle(0, 0, 34f, haloPaint);
        haloPaint.setColor((accentColor & 0x00FFFFFF) | 0x66000000);
        canvas.drawCircle(0, 0, 22f, haloPaint);

        arrowPath.reset();
        arrowPath.moveTo(0f, -20f);
        arrowPath.lineTo(15f, 15f);
        arrowPath.lineTo(0f, 8f);
        arrowPath.lineTo(-15f, 15f);
        arrowPath.close();

        puckPaint.setColor(accentColor);
        canvas.drawPath(arrowPath, puckPaint);
        canvas.drawPath(arrowPath, strokePaint);
        canvas.restore();

        canvas.restore();

        if (drawnTiles == 0 && tileFailed) {
            textPaint.setColor(isDay ? 0xFF4A5868 : 0xFFA9B4C2);
            canvas.drawText("Đang tải bản đồ (cần kết nối mạng)…", w * 0.5f, h * 0.42f, textPaint);
        }
    }

    private void requestTile(final boolean day, final int z, final int tx, final int ty, final String key) {
        if (!IN_FLIGHT.add(key)) return;
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    File diskFile = new File(diskDir, key + ".png");
                    Bitmap bmp = null;
                    boolean usedFallback = false;
                    if (diskFile.exists() && diskFile.length() > 128) {
                        bmp = BitmapFactory.decodeFile(diskFile.getAbsolutePath());
                    }
                    if (bmp == null) {
                        byte[] data = download(NativeMapTiles.primaryUrl(day, z, tx, ty));
                        if (data == null || data.length < 128) {
                            data = download(NativeMapTiles.fallbackUrl(day, z, tx, ty));
                            usedFallback = (data != null && data.length >= 128);
                        }
                        if (data != null && data.length >= 128) {
                            bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                            if (bmp != null) {
                                saveDisk(diskFile, data);
                            }
                        }
                    }
                    if (bmp != null) {
                        MEM_CACHE.put(key, bmp);
                        if (usedFallback) {
                            // Ghi nhận nhẹ bằng bitmap 1x1 trong cache nếu cần filter tối cho fallback ban đêm
                            MEM_CACHE.put(key + "_fb", bmp);
                        }
                        tileFailed = false;
                        postInvalidate();
                    } else {
                        tileFailed = true;
                        postInvalidate();
                    }
                } catch (Throwable ignored) {
                    tileFailed = true;
                } finally {
                    IN_FLIGHT.remove(key);
                }
            }
        });
    }

    private static byte[] download(String urlStr) {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", UA);
            if (conn.getResponseCode() != 200) return null;
            in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } catch (Throwable ignored) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
            if (conn != null) conn.disconnect();
        }
    }

    private static void saveDisk(File f, byte[] data) {
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(f);
            fos.write(data);
        } catch (Throwable ignored) {
        } finally {
            try { if (fos != null) fos.close(); } catch (Throwable ignored) { }
        }
    }
}
