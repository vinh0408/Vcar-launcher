package com.lamslab.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Thẻ chỉ đường thu nhỏ nổi toàn hệ thống (Floating Turn-by-Turn Overlay).
 * Tự hiện ở góc trên khi Google Maps / Waze đang dẫn đường và người lái chuyển sang app khác;
 * tự ẩn khi quay lại launcher hoặc khi kết thúc dẫn đường.
 */
final class NavOverlay {
    private final Context ctx;
    private final WindowManager wm;
    private View root;
    private ImageView iv;
    private TextView titleTv, subTv;
    private boolean attached;

    NavOverlay(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.wm = (WindowManager) this.ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    static boolean canDraw(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try { return Settings.canDrawOverlays(c); } catch (Throwable t) { return false; }
    }

    void showOrUpdate(final MediaListener.NavInfo info, Palette pal, int cornerRadius) {
        if (info == null || wm == null || !canDraw(ctx)) { hide(); return; }
        if (root == null) buildView(pal, cornerRadius);
        if (iv != null) {
            if (info.icon != null) { iv.setImageBitmap(info.icon); iv.setVisibility(View.VISIBLE); }
            else iv.setVisibility(View.GONE);
        }
        String mainTxt = info.title != null && info.title.length() > 0 ? info.title : info.text;
        String detailTxt = (info.title != null && info.title.length() > 0) ? info.text : info.sub;
        if (titleTv != null) titleTv.setText(mainTxt);
        if (subTv != null) {
            subTv.setText(detailTxt != null ? detailTxt : "");
            subTv.setVisibility(detailTxt != null && detailTxt.length() > 0 ? View.VISIBLE : View.GONE);
        }
        root.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (info.open != null) { info.open.send(); return; }
                } catch (Throwable ignored) { }
                try {
                    Intent it = new Intent(ctx, HomeActivity.class);
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    ctx.startActivity(it);
                } catch (Throwable ignored) { }
            }
        });
        if (!attached) {
            int type = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = dp(18);
            try {
                wm.addView(root, lp);
                attached = true;
            } catch (Throwable ignored) { }
        }
    }

    void hide() {
        if (attached && wm != null && root != null) {
            try { wm.removeView(root); } catch (Throwable ignored) { }
        }
        attached = false;
        root = null;
        iv = null;
        titleTv = null;
        subTv = null;
    }

    private void buildView(Palette pal, int cornerRadius) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(pal != null && pal.day ? 0xF5FFFFFF : 0xF5121822);
        bg.setCornerRadius(dp(Math.max(8, cornerRadius)));
        bg.setStroke(dp(2), pal != null ? pal.accent : 0xFF3DA9FC);
        card.setBackground(bg);
        card.setElevation(dp(10));

        iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(40), dp(40));
        ilp.rightMargin = dp(12);
        card.addView(iv, ilp);

        LinearLayout txt = new LinearLayout(ctx);
        txt.setOrientation(LinearLayout.VERTICAL);
        titleTv = new TextView(ctx);
        titleTv.setTextSize(18);
        titleTv.setTextColor(pal != null ? pal.text : 0xFFFFFFFF);
        titleTv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        titleTv.setSingleLine(true);
        titleTv.setMaxWidth(dp(340));
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        txt.addView(titleTv);

        subTv = new TextView(ctx);
        subTv.setTextSize(14);
        subTv.setTextColor(pal != null ? pal.muted : 0xFFA9B4C2);
        subTv.setSingleLine(true);
        subTv.setMaxWidth(dp(340));
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        txt.addView(subTv);
        card.addView(txt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView close = new TextView(ctx);
        close.setText("✕");
        close.setTextSize(16);
        close.setTextColor(pal != null ? pal.muted : 0xFFA9B4C2);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { hide(); } });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(36), dp(36));
        clp.leftMargin = dp(10);
        card.addView(close, clp);

        root = card;
    }

    private int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
