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
 * Quan trọng trên Android 12–14 (Carlinkit Tbox Ultra 2…):
 *  - Chỉ truyền {@code WINDOWING_MODE_FREEFORM} khi hệ thống đã bật cờ Freeform
 *    ({@code enable_freeform_support} / {@code force_resizable_activities}).
 *  - Nếu hệ thống chưa bật Freeform, mở app trực tiếp theo luồng chuẩn để tránh bị Android 13
 *    âm thầm nuốt lệnh khởi chạy (đặc biệt khi app như Waze đang chạy sẵn dưới nền).
 */
final class FreeformLauncher {
    private static final String TAG = "FreeformMap";
    private static final int WINDOWING_MODE_FREEFORM = 5;   // android.app.WindowConfiguration.WINDOWING_MODE_FREEFORM

    static final int RESULT_FAILED = 0;
    static final int RESULT_FREEFORM = 1;
    static final int RESULT_NORMAL = 2;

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

    static boolean isFreeformReady(Context c) {
        return isSupported() && (isSystemFreeformEnabled(c) || isForceResizableEnabled(c));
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
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        return i;
    }

    /**
     * Mở app ở chế độ Freeform nếu hệ thống đã bật Freeform; nếu chưa bật Freeform thì mở thẳng app bình thường
     * để không bao giờ bị Android 12/13 nuốt lệnh mở cửa sổ.
     */
    static int launchWithResult(Context c, String pkg, View targetView, float stageScaleX, float stageScaleY) {
        Intent intent = buildLaunchIntent(c, pkg);
        if (intent == null) return RESULT_FAILED;

        boolean ready = isFreeformReady(c);
        Rect bounds = ready ? boundsForView(c, targetView, stageScaleX, stageScaleY) : null;
        if (!ready || bounds == null || Build.VERSION.SDK_INT < 24) {
            try {
                c.startActivity(intent);
                Log.i(TAG, "Mở bản đồ bình thường (hệ thống chưa bật Freeform): " + pkg);
                return RESULT_NORMAL;
            } catch (Throwable t) {
                Log.w(TAG, "startActivity thường thất bại: " + pkg, t);
                return RESULT_FAILED;
            }
        }

        Intent ffIntent = new Intent(intent);
        ffIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);

        ActivityOptions opts = ActivityOptions.makeBasic();
        opts.setLaunchBounds(bounds);
        // Android 9–15: vừa gọi reflection vừa ghi trực tiếp khóa Bundle "android.activity.windowingMode" = 5
        // để tránh bị chính sách Hidden API của Android 12–15 chặn âm thầm.
        try {
            Method m = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            m.invoke(opts, WINDOWING_MODE_FREEFORM);
        } catch (Throwable ignored) { }
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Method md = ActivityOptions.class.getMethod("setLaunchDisplayId", int.class);
                md.invoke(opts, 0);
            } catch (Throwable ignored) { }
        }

        Bundle bundle = opts.toBundle();
        if (bundle != null) {
            bundle.putInt("android.activity.windowingMode", WINDOWING_MODE_FREEFORM);
            if (Build.VERSION.SDK_INT >= 26) {
                bundle.putInt("android.activity.launchDisplayId", 0);
            }
        }
        try {
            c.startActivity(ffIntent, bundle);
            Log.i(TAG, "Đã mở Freeform " + pkg + " tại " + bounds.toShortString());
            return RESULT_FREEFORM;
        } catch (Throwable t) {
            Log.w(TAG, "Mở Freeform lỗi (" + t.getClass().getSimpleName() + "), mở bình thường: " + pkg);
            try {
                c.startActivity(intent);
                return RESULT_NORMAL;
            } catch (Throwable t2) {
                Log.w(TAG, "Mở thường cũng thất bại: " + pkg, t2);
                return RESULT_FAILED;
            }
        }
    }

    static boolean launchInViewBounds(Context c, String pkg, View targetView, float stageScaleX, float stageScaleY) {
        return launchWithResult(c, pkg, targetView, stageScaleX, stageScaleY) != RESULT_FAILED;
    }
}
