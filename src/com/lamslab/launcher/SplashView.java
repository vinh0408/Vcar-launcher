package com.lamslab.launcher;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.io.InputStream;

/**
 * Màn chào khởi động – hiển thị ảnh tĩnh res/raw/loader.jpg và mờ dần khi xong.
 */
public class SplashView extends View {
    private static final String TAG = "VcarSplash";
    private static final int BG_COLOR = 0xFF051322;
    private static final long HOLD_MS = 1_800L;
    private static final long FADE_MS = 400L;
    private static final long SKIP_FADE_MS = 300L;
    private static final long TIMEOUT_MS = 8_000L;

    /** QA: am start --ef splash_t 1.6 → đứng hình tại giây đó (không tự tắt). -1 = chạy thường. */
    static float freezeT = -1;

    private final Paint bgPaint = new Paint();
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect dstRect = new Rect();
    private Bitmap bitmap;
    private long start = -1, showStart = -1, skipAt = -1;
    private boolean started, done;

    private final Runnable timeoutTask = new Runnable() {
        @Override public void run() {
            if (!done && freezeT < 0) finish("timeout");
        }
    };

    public SplashView(Context c) {
        super(c);
        bgPaint.setColor(BG_COLOR);
        setClickable(true);
    }

    /** Gắn lên decor view (không bị build() của HomeActivity xoá). */
    public static void show(ViewGroup host, Typeface bold) {
        SplashView v = new SplashView(host.getContext());
        host.addView(v, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (done || started) return;
        started = true;
        start = SystemClock.uptimeMillis();
        if (freezeT < 0) postDelayed(timeoutTask, TIMEOUT_MS);
        startDecode();
    }

    private void startDecode() {
        final Resources res = getResources();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                InputStream in = null;
                try {
                    in = res.openRawResource(R.raw.loader);
                    b = BitmapFactory.decodeStream(in);
                } catch (Throwable e) {
                    Log.w(TAG, "decode loader failed", e);
                } finally {
                    if (in != null) try { in.close(); } catch (Throwable ignored) { }
                }
                final Bitmap decoded = b;
                post(new Runnable() {
                    @Override public void run() {
                        onDecoded(decoded);
                    }
                });
            }
        }, "SplashDecode");
        t.start();
    }

    private void onDecoded(Bitmap bmp) {
        if (done) {
            if (bmp != null) bmp.recycle();
            return;
        }
        if (bmp == null) {
            finish("decode_error");
            return;
        }
        bitmap = bmp;
        updateBounds(getWidth(), getHeight());
        showStart = SystemClock.uptimeMillis();
        invalidate();
    }

    private void updateBounds(int w, int h) {
        Bitmap b = bitmap;
        if (b == null || w <= 0 || h <= 0) return;
        int dw = Math.max(1, b.getWidth());
        int dh = Math.max(1, b.getHeight());
        float viewAspect = w / (float) h;
        // Trên màn hình dọc / gần vuông (vd Ford Everest): căn vùng logo trung tâm (~780px) vừa khung để không cắt chữ
        float scale;
        if (viewAspect < 1.35f) {
            float safeLogoW = Math.min(dw, dh * 1.18f);
            scale = Math.min(w / safeLogoW, h / (float) dh);
        } else {
            scale = Math.max(w / (float) dw, h / (float) dh);
        }
        int bw = Math.round(dw * scale);
        int bh = Math.round(dh * scale);
        int left = (w - bw) / 2;
        int top = (h - bh) / 2;
        dstRect.set(left, top, left + bw, top + bh);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        updateBounds(w, h);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN && skipAt < 0) {
            skipAt = SystemClock.uptimeMillis();
            invalidate();
        }
        return true;
    }

    private static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    @Override protected void onDraw(Canvas c) {
        if (done) return;
        long now = SystemClock.uptimeMillis();
        if (start < 0) start = now;
        if (freezeT < 0 && now - start > TIMEOUT_MS) {
            finish("timeout");
            return;
        }

        float fade = 1f;
        if (skipAt >= 0) {
            fade = 1f - clamp((now - skipAt) / (float) SKIP_FADE_MS);
            if (fade <= 0f) {
                finish("skip");
                return;
            }
        } else if (freezeT < 0 && showStart >= 0) {
            long played = now - showStart;
            if (played > HOLD_MS) {
                fade = 1f - clamp((played - HOLD_MS) / (float) FADE_MS);
                if (fade <= 0f) {
                    finish("end");
                    return;
                }
            }
        }

        int w = getWidth(), h = getHeight();
        int alpha = Math.round(255 * fade);
        bgPaint.setAlpha(alpha);
        c.drawRect(0, 0, w, h, bgPaint);

        if (bitmap != null && !bitmap.isRecycled()) {
            bmpPaint.setAlpha(alpha);
            c.drawBitmap(bitmap, null, dstRect, bmpPaint);
        }

        if (freezeT < 0 || skipAt >= 0) {
            postInvalidateOnAnimation();
        }
    }

    private void finish(String why) {
        if (done) return;
        done = true;
        removeCallbacks(timeoutTask);
        long elapsed = start < 0 ? 0 : SystemClock.uptimeMillis() - start;
        Log.i(TAG, "finish " + why + " elapsed=" + elapsed);
        Bitmap b = bitmap;
        bitmap = null;
        if (b != null) b.recycle();
        post(new Runnable() {
            @Override public void run() {
                ViewGroup g = (ViewGroup) getParent();
                if (g != null) g.removeView(SplashView.this);
            }
        });
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(timeoutTask);
        Bitmap b = bitmap;
        bitmap = null;
        if (b != null) b.recycle();
        if (!done) {
            done = true;
            long elapsed = start < 0 ? 0 : SystemClock.uptimeMillis() - start;
            Log.i(TAG, "detached early elapsed=" + elapsed);
        }
    }
}
