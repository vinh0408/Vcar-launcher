package com.lamslab.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Dịch vụ Trợ năng:
 *  1. Lọc phím vô lăng toàn cục khi launcher không có tiêu điểm.
 *  2. Tuỳ chọn đọc tốc độ giới hạn / biển báo từ bong bóng nổi hoặc cửa sổ của RIÊNG app VETC / Vietmap
 *     (bỏ qua hoàn toàn mọi ứng dụng khác, chỉ chạy khi người dùng bật từng tuỳ chọn trong Cài đặt).
 */
public class KeyService extends AccessibilityService {

    interface KeyHook {
        boolean onGlobalKey(KeyEvent ev);
    }

    interface VetcWindowHook {
        void onVetcWindow(String sourceName, RoadSource.Snapshot snap);
    }

    static volatile KeyHook hook;
    static volatile VetcWindowHook vetcHook;
    static volatile boolean vetcReadEnabled;
    static volatile boolean vietmapReadEnabled;
    static volatile boolean coccocReadEnabled;
    static volatile String lastScanDebug = "";

    private long lastVetcScanAt;
    private static final long VETC_SCAN_INTERVAL_MS = 400L;
    private static final long PERIODIC_SCAN_MS = 1500L;
    private static final int MAX_TOKENS = 48;
    private static final int MAX_DEPTH = 12;

    private final android.os.Handler scanHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable periodicScan = new Runnable() {
        @Override public void run() {
            if (anyWindowReadEnabled() && vetcHook != null) {
                scanExternalWindows(null, "");
            }
            scanHandler.postDelayed(this, PERIODIC_SCAN_MS);
        }
    };

    private static boolean anyWindowReadEnabled() {
        return vetcReadEnabled || vietmapReadEnabled || coccocReadEnabled;
    }

    private static boolean isPackageAllowedForWindowRead(String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        if (coccocReadEnabled && VetcRoadParser.isCocCocMapsPackage(pkg)) return true;
        if (vietmapReadEnabled && VetcRoadParser.isVietmapPackage(pkg)) return true;
        if (vetcReadEnabled && VetcRoadParser.isVetcPackage(pkg)) return true;
        return false;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        scanHandler.removeCallbacks(periodicScan);
        scanHandler.postDelayed(periodicScan, 1000L);
    }

    @Override
    public void onDestroy() {
        scanHandler.removeCallbacks(periodicScan);
        super.onDestroy();
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        KeyHook h = hook;
        if (h != null && event != null) {
            try {
                return h.onGlobalKey(event);
            } catch (Throwable ignored) { }
        }
        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!anyWindowReadEnabled() || event == null || vetcHook == null) return;

        long now = SystemClock.elapsedRealtime();
        if (now - lastVetcScanAt < VETC_SCAN_INTERVAL_MS) return;

        CharSequence evPkgCs = event.getPackageName();
        String evPkg = evPkgCs != null ? evPkgCs.toString() : "";
        boolean evAllowed = isPackageAllowedForWindowRead(evPkg);

        // Nếu sự kiện không đến từ VETC/Vietmap/Cốc Cốc, chỉ quét cửa sổ nổi mỗi 1,2 giây
        if (!evAllowed && now - lastVetcScanAt < 1200L) return;
        scanExternalWindows(evAllowed ? event : null, evPkg);
    }

    private void scanExternalWindows(AccessibilityEvent ev, String evPkg) {
        VetcWindowHook vh = vetcHook;
        if (vh == null || !anyWindowReadEnabled()) return;
        long now = SystemClock.elapsedRealtime();
        lastVetcScanAt = now;

        List<String> tokens = new ArrayList<String>();
        String matchedPkg = "";
        try {
            // Ưu tiên quét toàn bộ cây gốc của cửa sổ nổi (getWindows) để không bị thiếu node anh em
            // (vd bong bóng Vietmap Live: chỉ node "0" đổi chữ nhưng biển giới hạn "50" nằm ở node bên cạnh).
            if (Build.VERSION.SDK_INT >= 21) {
                List<AccessibilityWindowInfo> wins = getWindows();
                if (wins != null) {
                    for (int i = 0; i < wins.size(); i++) {
                        AccessibilityWindowInfo w = wins.get(i);
                        if (w == null) continue;
                        AccessibilityNodeInfo root = null;
                        try {
                            root = w.getRoot();
                            if (root == null) continue;
                            CharSequence rPkgCs = root.getPackageName();
                            String rPkg = rPkgCs != null ? rPkgCs.toString() : "";
                            if (!isPackageAllowedForWindowRead(rPkg)) continue;
                            List<String> wTokens = new ArrayList<String>();
                            collectTokens(root, wTokens, 0);
                            if (wTokens.isEmpty()) continue;
                            RoadSource.Snapshot testSnap = VetcRoadParser.parseWindowTokens(wTokens, now);
                            if (testSnap != null) {
                                tokens = wTokens;
                                matchedPkg = rPkg;
                                break;
                            }
                            if (tokens.isEmpty()) {
                                tokens = wTokens;
                                matchedPkg = rPkg;
                            }
                        } finally {
                            safeRecycle(root);
                        }
                    }
                }
            }
            // Dự phòng đọc từ node nguồn của sự kiện nếu getWindows không trả về cửa sổ khớp
            if (tokens.isEmpty() && ev != null && isPackageAllowedForWindowRead(evPkg)) {
                AccessibilityNodeInfo src = ev.getSource();
                if (src != null) {
                    AccessibilityNodeInfo walk = src;
                    try {
                        for (int up = 0; up < 6; up++) {
                            AccessibilityNodeInfo parent = walk.getParent();
                            if (parent == null) break;
                            if (walk != src) safeRecycle(walk);
                            walk = parent;
                        }
                        collectTokens(walk, tokens, 0);
                        if (!tokens.isEmpty()) matchedPkg = evPkg;
                    } finally {
                        if (walk != src) safeRecycle(walk);
                        safeRecycle(src);
                    }
                }
            }
        } catch (Throwable ignored) { }

        if (tokens.isEmpty() || matchedPkg.length() == 0) return;
        RoadSource.Snapshot snap = VetcRoadParser.parseWindowTokens(tokens, now);
        lastScanDebug = matchedPkg + " · " + tokens.size() + " mục" + (snap != null && snap.speedLimit > 0 ? (" → " + snap.speedLimit + " km/h") : " (chưa thấy biển tốc độ)");
        if (snap != null) {
            String srcName = VetcRoadParser.sourceLabelForPackage(matchedPkg);
            if (srcName.length() > 0) {
                try { vh.onVetcWindow(srcName, snap); } catch (Throwable ignored) { }
            }
        }
    }

    private static void collectTokens(AccessibilityNodeInfo node, List<String> out, int depth) {
        if (node == null || depth > MAX_DEPTH || out.size() >= MAX_TOKENS) return;
        CharSequence t = node.getText();
        if (t != null && t.length() > 0) {
            String s = t.toString().trim();
            if (s.length() > 0) out.add(s);
        } else {
            CharSequence cd = node.getContentDescription();
            if (cd != null && cd.length() > 0) {
                String s = cd.toString().trim();
                if (s.length() > 0) out.add(s);
            }
        }
        int count = node.getChildCount();
        for (int i = 0; i < count && out.size() < MAX_TOKENS; i++) {
            AccessibilityNodeInfo child = null;
            try {
                child = node.getChild(i);
                if (child != null) collectTokens(child, out, depth + 1);
            } finally {
                safeRecycle(child);
            }
        }
    }

    private static void safeRecycle(AccessibilityNodeInfo n) {
        if (n != null) {
            try { n.recycle(); } catch (Throwable ignored) { }
        }
    }

    @Override
    public void onInterrupt() { }

    static boolean enabled(Context c) {
        if (c == null) return false;
        try {
            String cur = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (cur == null) return false;
            String pkg = c.getPackageName();
            String full = pkg + "/" + KeyService.class.getName();
            String shortName = pkg + "/." + KeyService.class.getSimpleName();
            for (String item : cur.split(":")) {
                if (full.equals(item) || shortName.equals(item)) return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    /** Tự bật nếu có quyền WRITE_SECURE_SETTINGS (priv-app / ADB); không có quyền thì trả false. */
    static boolean tryEnable(Context c) {
        if (c == null) return false;
        if (enabled(c)) return true;
        try {
            String cur = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String full = c.getPackageName() + "/" + KeyService.class.getName();
            String next = (cur == null || cur.trim().length() == 0) ? full : (cur + ":" + full);
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
            Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            return enabled(c);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
