package com.lamslab.launcher;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/**
 * Được cấp quyền "Truy cập thông báo" để:
 *  - đọc bài nhạc đang phát (MediaSessionManager cần dịch vụ này),
 *  - đọc thông báo dẫn đường của ứng dụng bản đồ (Google Maps, Waze…) để hiện hướng rẽ trên màn chính,
 *  - hiển thị nhanh các thông báo mới nhất trong Trung tâm điều khiển.
 */
public class MediaListener extends NotificationListenerService {

    /** Thông tin dẫn đường đang hiện (null nếu không dẫn đường). Chỉ đọc/ghi trên luồng chính. */
    static NavInfo current;
    /** Màn chính đăng ký để được báo khi thông tin dẫn đường thay đổi. */
    static Runnable onChange;
    /** Danh sách thông báo gần nhất (tối đa 6 mục, mới nhất ở đầu). Chỉ đọc/ghi trên luồng chính. */
    static final List<NotifItem> recentNotifs = new ArrayList<NotifItem>();
    /** Màn chính / Trung tâm điều khiển đăng ký để cập nhật khi có thông báo mới hoặc bị xoá. */
    static Runnable onNotifsChange;
    private static volatile MediaListener instance;
    private static final int MAX_RECENT_NOTIFS = 6;

    static final class NavInfo {
        String key, pkg, title, text, sub;
        Bitmap icon;
        PendingIntent open;
    }

    static final class NotifItem {
        String key, pkg, appName, title, text;
        long when;
        PendingIntent open;
    }

    /** Sự kiện giao dịch / số dư VETC hoặc ePass đọc từ thông báo. */
    interface EtcListener { void onEtc(EtcTracker.Event ev); }
    static EtcListener onEtcEvent;
    static EtcTracker.Event lastEtc;

    /** Sự kiện tốc độ giới hạn / biển báo giao thông đọc từ thông báo chạy nền VETC / Vietmap. */
    interface VetcRoadListener {
        void onVetcRoad(String sourceName, RoadSource.Snapshot snap, String channel);
        void onVetcRoadCleared(String sourceName);
    }
    static VetcRoadListener onVetcRoad;
    static volatile String activeExtRoadNotifKey;
    static volatile String activeExtRoadSource;

    private static final String[] NAV_APPS = {
            "com.google.android.apps.maps", "com.waze", "vn.vietmap.live", "vn.tasco.app_tasco_maps", "com.navitel", "com.here.app.maps"};

    private final Handler main = new Handler(Looper.getMainLooper());

    private static boolean isNavApp(String pkg) {
        for (String p : NAV_APPS) if (p.equals(pkg)) return true;
        return false;
    }

    private static boolean isSystemNoise(String pkg) {
        return pkg == null || pkg.length() == 0
                || "android".equals(pkg)
                || "com.android.systemui".equals(pkg)
                || "com.android.providers.downloads".equals(pkg);
    }

    static void dismissNotif(final String key) {
        if (key == null || key.length() == 0) return;
        MediaListener svc = instance;
        if (svc != null) {
            try { svc.cancelNotification(key); } catch (Throwable ignored) { }
        }
        for (int i = recentNotifs.size() - 1; i >= 0; i--) {
            if (key.equals(recentNotifs.get(i).key)) recentNotifs.remove(i);
        }
        if (onNotifsChange != null) onNotifsChange.run();
    }

    static boolean isConnected() { return instance != null; }

    @Override
    public void onListenerConnected() {
        instance = this;
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) for (StatusBarNotification s : all) onNotificationPosted(s);
        } catch (Exception ignored) { }
    }

    @Override
    public void onListenerDisconnected() {
        if (instance == this) instance = null;
        super.onListenerDisconnected();
    }

    private void tryEmitExternalRoad(StatusBarNotification sbn, String pkg, Bundle ex) {
        if (!VetcRoadParser.isSupportedExternalPackage(pkg)) return;
        String vTitle = str(ex.getCharSequence(Notification.EXTRA_TITLE));
        String vText = str(ex.getCharSequence(Notification.EXTRA_TEXT));
        String vBig = str(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
        String vSub = str(ex.getCharSequence(Notification.EXTRA_SUB_TEXT));
        String body = vBig.length() > vText.length() ? vBig : vText;
        final RoadSource.Snapshot vSnap = VetcRoadParser.parseNotification(
                pkg, vTitle, body, vSub, android.os.SystemClock.elapsedRealtime());
        if (vSnap != null) {
            final String srcName = VetcRoadParser.sourceLabelForPackage(pkg);
            activeExtRoadNotifKey = sbn.getKey();
            activeExtRoadSource = srcName;
            main.post(new Runnable() {
                public void run() {
                    VetcRoadListener l = onVetcRoad;
                    if (l != null) l.onVetcRoad(srcName, vSnap, "Thông báo");
                }
            });
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        Bundle ex = n.extras;
        String pkg = sbn.getPackageName();

        // Đọc thông báo tốc độ / biển báo từ VETC hoặc Vietmap (kể cả khi đang chạy nền isOngoing)
        tryEmitExternalRoad(sbn, pkg, ex);

        if (isNavApp(pkg) && sbn.isOngoing()) {
            String navT = str(ex.getCharSequence(Notification.EXTRA_TITLE));
            String navB = str(ex.getCharSequence(Notification.EXTRA_TEXT));
            String navS = str(ex.getCharSequence(Notification.EXTRA_SUB_TEXT));
            if (navT.length() == 0 && navB.length() == 0) return;
            // Bỏ qua thông báo chạy nền tĩnh (Vietmap Live / Waze Mod BackgroundEngineService)
            // để không đè khung chỉ đường lên bản đồ khi chưa thực sự dẫn đường.
            String lowNav = VetcRoadParser.normalize(navT + " " + navB);
            if (lowNav.contains("tro ly lai xe") || lowNav.contains("ung dung vietmap")
                    || lowNav.contains("dang chay nen") || lowNav.contains("chay ngam")
                    || lowNav.contains("dich vu dinh vi") || lowNav.contains("hoat dong duoi nen")
                    || lowNav.contains("running in background") || lowNav.contains("location service")) {
                return;
            }
            final NavInfo info = new NavInfo();
            info.key = sbn.getKey();
            info.pkg = pkg;
            info.title = navT;
            info.text = navB;
            info.sub = navS;
            info.open = n.contentIntent;
            info.icon = largeIcon(n, ex);
            main.post(new Runnable() {
                public void run() {
                    current = info;
                    if (onChange != null) onChange.run();
                }
            });
            return;
        }

        if (sbn.isOngoing() || isSystemNoise(pkg) || getPackageName().equals(pkg)) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        String title = str(ex.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(ex.getCharSequence(Notification.EXTRA_TEXT));
        if (title.length() == 0 && text.length() == 0) return;

        final EtcTracker.Event etcEv = EtcTracker.parseNotification(pkg, title, text, sbn.getPostTime());
        if (etcEv != null) {
            main.post(new Runnable() {
                public void run() {
                    lastEtc = etcEv;
                    if (onEtcEvent != null) onEtcEvent.onEtc(etcEv);
                }
            });
        }

        final NotifItem item = new NotifItem();
        item.key = sbn.getKey();
        item.pkg = pkg;
        item.appName = resolveAppName(pkg);
        item.title = title;
        item.text = text;
        item.when = sbn.getPostTime();
        item.open = n.contentIntent;
        main.post(new Runnable() {
            public void run() {
                for (int i = recentNotifs.size() - 1; i >= 0; i--) {
                    if (item.key.equals(recentNotifs.get(i).key)) recentNotifs.remove(i);
                }
                recentNotifs.add(0, item);
                while (recentNotifs.size() > MAX_RECENT_NOTIFS) recentNotifs.remove(recentNotifs.size() - 1);
                if (onNotifsChange != null) onNotifsChange.run();
            }
        });
    }

    @Override
    public void onNotificationRemoved(final StatusBarNotification sbn) {
        if (sbn == null) return;
        final String key = sbn.getKey();
        main.post(new Runnable() {
            public void run() {
                if (key.equals(activeExtRoadNotifKey)) {
                    String clearedSrc = activeExtRoadSource;
                    activeExtRoadNotifKey = null;
                    activeExtRoadSource = null;
                    VetcRoadListener l = onVetcRoad;
                    if (l != null) l.onVetcRoadCleared(clearedSrc);
                }
                if (current != null && current.key.equals(key)) {
                    current = null;
                    if (onChange != null) onChange.run();
                }
                boolean removed = false;
                for (int i = recentNotifs.size() - 1; i >= 0; i--) {
                    if (key.equals(recentNotifs.get(i).key)) {
                        recentNotifs.remove(i);
                        removed = true;
                    }
                }
                if (removed && onNotifsChange != null) onNotifsChange.run();
            }
        });
    }

    private String resolveAppName(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            if (l != null && l.length() > 0) return l.toString();
        } catch (Throwable ignored) { }
        return pkg;
    }

    private Bitmap largeIcon(Notification n, Bundle ex) {
        try {
            if (Build.VERSION.SDK_INT >= 23 && n.getLargeIcon() != null) {
                Drawable d = n.getLargeIcon().loadDrawable(this);
                if (d instanceof BitmapDrawable) return ((BitmapDrawable) d).getBitmap();
                if (d != null) {
                    int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
                    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(b);
                    d.setBounds(0, 0, w, h);
                    d.draw(c);
                    return b;
                }
            }
            Object o = ex.get(Notification.EXTRA_LARGE_ICON);
            if (o instanceof Bitmap) return (Bitmap) o;
        } catch (Exception ignored) { }
        return null;
    }

    private static String str(CharSequence cs) { return cs == null ? "" : cs.toString().trim(); }
}
