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
 *  2. Tuỳ chọn đọc tốc độ giới hạn / biển báo từ bong bóng nổi hoặc cửa sổ của RIÊNG app VETC
 *     (bỏ qua hoàn toàn mọi ứng dụng khác, chỉ chạy khi người dùng bật trong Cài đặt).
 */
public class KeyService extends AccessibilityService {

    interface KeyHook {
        boolean onGlobalKey(KeyEvent ev);
    }

    interface VetcWindowHook {
        void onVetcWindow(RoadSource.Snapshot snap);
    }

    static volatile KeyHook hook;
    static volatile VetcWindowHook vetcHook;
    static volatile boolean vetcReadEnabled;

    private long lastVetcScanAt;
    private static final long VETC_SCAN_INTERVAL_MS = 400L;
    private static final int MAX_TOKENS = 40;
    private static final int MAX_DEPTH = 10;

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
        if (!vetcReadEnabled || event == null) return;
        VetcWindowHook vh = vetcHook;
        if (vh == null) return;

        long now = SystemClock.elapsedRealtime();
        if (now - lastVetcScanAt < VETC_SCAN_INTERVAL_MS) return;

        CharSequence evPkgCs = event.getPackageName();
        String evPkg = evPkgCs != null ? evPkgCs.toString() : "";
        boolean evIsVetc = VetcRoadParser.isVetcPackage(evPkg);

        // Nếu sự kiện không đến từ VETC, chỉ quét nhẹ cửa sổ nổi của VETC mỗi 1,2 giây (để bắt bong bóng nổi VETC đè lên launcher)
        if (!evIsVetc && now - lastVetcScanAt < 1200L) return;
        lastVetcScanAt = now;

        List<String> tokens = new ArrayList<String>();
        try {
            if (evIsVetc) {
                AccessibilityNodeInfo src = event.getSource();
                if (src != null) {
                    collectTokens(src, tokens, 0);
                    safeRecycle(src);
                }
            }
            if (tokens.isEmpty() && Build.VERSION.SDK_INT >= 21) {
                List<AccessibilityWindowInfo> wins = getWindows();
                if (wins != null) {
                    for (int i = 0; i < wins.size(); i++) {
                        AccessibilityWindowInfo w = wins.get(i);
                        if (w == null) continue;
                        AccessibilityNodeInfo root = null;
                        try {
                            root = w.getRoot();
                            if (root == null) continue;
                            CharSequence rPkg = root.getPackageName();
                            if (rPkg == null || !VetcRoadParser.isVetcPackage(rPkg.toString())) continue;
                            collectTokens(root, tokens, 0);
                            if (!tokens.isEmpty()) break;
                        } finally {
                            safeRecycle(root);
                        }
                    }
                }
            }
        } catch (Throwable ignored) { }

        if (tokens.isEmpty()) return;
        RoadSource.Snapshot snap = VetcRoadParser.parseWindowTokens(tokens, now);
        if (snap != null) {
            try { vh.onVetcWindow(snap); } catch (Throwable ignored) { }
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
