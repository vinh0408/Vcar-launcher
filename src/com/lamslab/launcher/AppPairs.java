package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Cụm ứng dụng (App Pairs) mở song song thẳng vào Chế độ Lái chỉ với 1 chạm (thuần Java để test).
 */
public final class AppPairs {
    public static final int MAX_PAIRS = 8;

    public static final class Pair {
        public final String name;
        public final String leftPkg;
        public final String rightPkg;
        public final int layoutId;

        public Pair(String name, String leftPkg, String rightPkg, int layoutId) {
            this.name = name != null ? name.trim() : "";
            this.leftPkg = leftPkg != null ? leftPkg.trim() : "";
            this.rightPkg = rightPkg != null ? rightPkg.trim() : "";
            this.layoutId = DriveLayout.clampLayout(layoutId);
        }

        public boolean valid() {
            return name.length() > 0 && TaskProto.validPkg(leftPkg) && TaskProto.validPkg(rightPkg)
                    && !leftPkg.equals(rightPkg);
        }
    }

    private AppPairs() { }

    /** Danh sách cụm mặc định gợi ý khi người dùng chưa tùy biến. */
    public static List<Pair> defaults() {
        List<Pair> out = new ArrayList<Pair>();
        out.add(new Pair("Cốc Cốc + YouTube", HomeMapConfig.PKG_COCCOC_MAPS, "com.google.android.youtube", DriveLayout.LAYOUT_2_1));
        out.add(new Pair("Maps + VETC", "com.google.android.apps.maps", "com.vetc.customer", DriveLayout.LAYOUT_HALF));
        out.add(new Pair("Waze + VETC", "com.waze", "com.vetc.customer", DriveLayout.LAYOUT_HALF));
        out.add(new Pair("Vietmap + YouTube", "vn.vietmap.live", "com.google.android.youtube", DriveLayout.LAYOUT_2_1));
        out.add(new Pair("Maps + YouTube", "com.google.android.apps.maps", "com.google.android.youtube", DriveLayout.LAYOUT_THREE));
        out.add(new Pair("Maps + YT Music", "com.google.android.apps.maps", "com.google.android.apps.youtube.music", DriveLayout.LAYOUT_2_1));
        out.add(new Pair("Maps + Spotify", "com.google.android.apps.maps", "com.spotify.music", DriveLayout.LAYOUT_2_1));
        out.add(new Pair("Waze + YouTube", "com.waze", "com.google.android.youtube", DriveLayout.LAYOUT_HALF));
        return out;
    }

    @SuppressWarnings("unchecked")
    public static List<Pair> fromJson(String json) {
        List<Pair> out = new ArrayList<Pair>();
        if (json == null || json.trim().length() == 0) return out;
        try {
            Object o = MiniJson.parse(json);
            if (!(o instanceof List)) return out;
            for (Object item : (List<Object>) o) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> m = (Map<String, Object>) item;
                String n = str(m.get("n"));
                String l = str(m.get("l"));
                String r = str(m.get("r"));
                int lay = m.get("lay") instanceof Number ? ((Number) m.get("lay")).intValue() : DriveLayout.LAYOUT_2_1;
                Pair p = new Pair(n, l, r, lay);
                if (p.valid()) {
                    out.add(p);
                    if (out.size() >= MAX_PAIRS) break;
                }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    public static String toJson(List<Pair> pairs) {
        StringBuilder sb = new StringBuilder("[");
        if (pairs != null) {
            int added = 0;
            for (Pair p : pairs) {
                if (p == null || !p.valid()) continue;
                if (added > 0) sb.append(',');
                sb.append("{\"n\":\"").append(esc(p.name))
                  .append("\",\"l\":\"").append(esc(p.leftPkg))
                  .append("\",\"r\":\"").append(esc(p.rightPkg))
                  .append("\",\"lay\":").append(p.layoutId).append('}');
                added++;
                if (added >= MAX_PAIRS) break;
            }
        }
        sb.append(']');
        return sb.toString();
    }

    public static List<Pair> addPair(List<Pair> current, Pair p) {
        List<Pair> out = new ArrayList<Pair>();
        if (current != null) out.addAll(current);
        if (p == null || !p.valid()) return out;
        for (int i = out.size() - 1; i >= 0; i--) {
            Pair e = out.get(i);
            if (e.leftPkg.equals(p.leftPkg) && e.rightPkg.equals(p.rightPkg)) out.remove(i);
        }
        if (out.size() >= MAX_PAIRS) out.remove(out.size() - 1);
        out.add(0, p);
        return out;
    }

    private static String str(Object o) { return o instanceof String ? (String) o : ""; }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", "");
    }
}
