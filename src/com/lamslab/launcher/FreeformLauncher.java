package com.lamslab.launcher;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Mở ứng dụng bản đồ (Waze Mod / Vietmap / Google Maps) ở chế độ cửa sổ nổi Freeform
 * đặt khớp đúng khung tọa độ của ô Bản đồ trên màn hình chính — KHÔNG cần Root hay ADB.
 *
 * Hoạt động tốt nhất trên Android Box / Android 10–14 có hỗ trợ Freeform (Carlinkit Tbox Ultra 2…).
 * Tự động rơi về mở app bình thường nếu ROM chặn Freeform.
 */
final class FreeformLauncher {
    private static final String TAG = "FreeformMap";
    private static final int WINDOWING_MODE_FREEFORM = 5;   // android.app.WindowConfiguration.WINDOWING_MODE_FREEFORM

    private FreeformLauncher() { }

    static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 24;
    }

    /** Kiểm tra cờ hệ thống enable_freeform_support (Tùy chọn nhà phát triển). */
    static boolean isSystemFreeformEnabled(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), "enable_freeform_support", 0) != 0
                    || c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Kiểm tra cờ hệ thống force_resizable_activities (buộc mọi app đổi kích thước cửa sổ). */
    static boolean isForceResizableEnabled(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), "force_resizable_activities", 0) != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Tính Rect vật lý trên màn hình khớp với targetView (tính cả stageScale của HomeActivity). */
    static Rect boundsForView(Context c, View targetView, float stageScaleX, float stageScaleY) {
        if (targetView == null) return null;
        int vw = targetView.getWidth();
        int vh = targetView.getHeight();
        if (vw <= 0 || vh <= 0) return null;
        int[] loc = new int[2];
        targetView.getLocationOnScreen(loc);
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int sw = dm != null && dm.widthPixels > 0 ? dm.widthPixels : 1920;
        int sh = dm != null && dm.heightPixels > 0 ? dm.heightPixels : 1080;
        FreeformBounds.Box box = FreeformBounds.compute(loc[0], loc[1], vw, vh, stageScaleX, stageScaleY, sw, sh, 4);
        if (!box.valid()) return null;
        return new Rect(box.left, box.top, box.right, box.bottom);
    }

    /** Tìm Intent khởi chạy cho package (hỗ trợ cả app không khai báo standard launchIntent). */
    static Intent buildLaunchIntent(Context c, String pkg) {
        if (c == null || pkg == null || pkg.trim().length() == 0) return null;
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLaunchIntentForPackage(pkg);
        if (i == null) {
            Intent q = new Intent(Intent.ACTION_MAIN);
            q.addCategory(Intent.CATEGORY_LAUNCHER);
            q.setPackage(pkg);
            List<ResolveInfo> ris = pm.queryIntentActivities(q, 0);
            if (ris != null && !ris.isEmpty() && ris.get(0).activityInfo != null) {
                i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_LAUNCHER);
                i.setClassName(ris.get(0).activityInfo.packageName, ris.get(0).activityInfo.name);
            }
        }
        if (i == null) return null;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        return i;
    }

    /**
     * Mở app ở chế độ Freeform khớp khung targetView.
     * @return true nếu đã gửi lệnh khởi chạy thành công (kể cả khi ROM mở full-screen do chặn Freeform).
     */
    static boolean launchInViewBounds(Context c, String pkg, View targetView, float stageScaleX, float stageScaleY) {
        Intent intent = buildLaunchIntent(c, pkg);
        if (intent == null) return false;
        Rect bounds = isSupported() ? boundsForView(c, targetView, stageScaleX, stageScaleY) : null;
        if (bounds == null || Build.VERSION.SDK_INT < 24) {
            try {
                c.startActivity(intent);
                return true;
            } catch (Throwable t) {
                Log.w(TAG, "startActivity thường thất bại: " + pkg, t);
                return false;
            }
        }

        ActivityOptions opts = ActivityOptions.makeBasic();
        opts.setLaunchBounds(bounds);
        // Android 9–14: đặt rõ WINDOWING_MODE_FREEFORM = 5 (dùng reflection an toàn để không crash trên ROM khoá hidden API)
        try {
            Method m = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            m.invoke(opts, WINDOWING_MODE_FREEFORM);
        } catch (Throwable ignored) { }
        // Bảo đảm mở trên màn hình chính (display 0)
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Method md = ActivityOptions.class.getMethod("setLaunchDisplayId", int.class);
                md.invoke(opts, 0);
            } catch (Throwable ignored) { }
        }

        Bundle bundle = opts.toBundle();
        try {
            c.startActivity(intent, bundle);
            Log.i(TAG, "Đã mở Freeform " + pkg + " tại " + bounds.toShortString());
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Mở Freeform lỗi (" + t.getClass().getSimpleName() + "), thử mở bình thường: " + pkg);
            try {
                c.startActivity(intent);
                return true;
            } catch (Throwable t2) {
                Log.w(TAG, "Mở thường cũng thất bại: " + pkg, t2);
                return false;
            }
        }
    }
}
