package com.lamslab.launcher;

/**
 * Toán học bản đồ Web Mercator (Slippy Map Tiles) và chọn URL gạch bản đồ (thuần Java để test độc lập).
 * Dùng cho {@link NativeMapView} — hoàn toàn không cần Android WebView nên chạy mượt cả ở bản AOSP-PiP (uid 1000).
 */
public final class NativeMapTiles {
    public static final int MIN_ZOOM = 11;
    public static final int MAX_ZOOM = 18;
    public static final int DEFAULT_ZOOM = 16;

    public static final double DEFAULT_LAT = 10.7769;   // TP.HCM
    public static final double DEFAULT_LON = 106.7009;

    private NativeMapTiles() { }

    public static int clampZoom(int z) {
        return z < MIN_ZOOM ? MIN_ZOOM : (z > MAX_ZOOM ? MAX_ZOOM : z);
    }

    public static double clampLat(double lat) {
        if (Double.isNaN(lat) || Double.isInfinite(lat)) return DEFAULT_LAT;
        return Math.max(-85.05112878, Math.min(85.05112878, lat));
    }

    public static double normalizeLon(double lon) {
        if (Double.isNaN(lon) || Double.isInfinite(lon)) return DEFAULT_LON;
        double v = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
        return v;
    }

    /** Chuyển kinh độ sang toạ độ gạch liên tục X tại mức zoom z. */
    public static double lonToTileX(double lon, int z) {
        int n = 1 << clampZoom(z);
        return (normalizeLon(lon) + 180.0) / 360.0 * n;
    }

    /** Chuyển vĩ độ sang toạ độ gạch liên tục Y tại mức zoom z. */
    public static double latToTileY(double lat, int z) {
        int n = 1 << clampZoom(z);
        double rad = Math.toRadians(clampLat(lat));
        double y = (1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI) / 2.0 * n;
        return y;
    }

    /** Chuyển toạ độ gạch X ngược về kinh độ. */
    public static double tileXToLon(double tx, int z) {
        int n = 1 << clampZoom(z);
        return normalizeLon(tx / n * 360.0 - 180.0);
    }

    /** Chuyển toạ độ gạch Y ngược về vĩ độ. */
    public static double tileYToLat(double ty, int z) {
        int n = 1 << clampZoom(z);
        double a = Math.PI - 2.0 * Math.PI * ty / n;
        return clampLat(Math.toDegrees(Math.atan(0.5 * (Math.exp(a) - Math.exp(-a)))));
    }

    /** Cuộn chỉ số gạch X theo chu kỳ [0, 2^z - 1]. */
    public static int wrapTileX(int tx, int z) {
        int n = 1 << clampZoom(z);
        int r = tx % n;
        return r < 0 ? r + n : r;
    }

    /**
     * URL gạch bản đồ chính:
     * - Ban ngày: Google Road tiếng Việt (nhanh, tên đường Việt Nam rõ nét, 0 API key).
     * - Ban đêm: CartoDB Dark Matter @2x (nền tối sắc nét kiểu buồng lái ô tô, 0 API key).
     */
    public static String primaryUrl(boolean day, int z, int x, int y) {
        int cz = clampZoom(z);
        int wx = wrapTileX(x, cz);
        int sub = Math.abs(wx + y) & 3;
        if (day) {
            return "https://mt" + sub + ".google.com/vt/lyrs=m&hl=vi&x=" + wx + "&y=" + y + "&z=" + cz;
        }
        String host = new String[]{"a", "b", "c", "d"}[sub];
        return "https://" + host + ".basemaps.cartocdn.com/dark_all/" + cz + "/" + wx + "/" + y + "@2x.png";
    }

    /** URL dự phòng nếu nguồn chính chậm hoặc bị chặn. */
    public static String fallbackUrl(boolean day, int z, int x, int y) {
        int cz = clampZoom(z);
        int wx = wrapTileX(x, cz);
        int sub = Math.abs(wx + y) & 3;
        if (day) {
            String host = new String[]{"a", "b", "c", "d"}[sub];
            return "https://" + host + ".basemaps.cartocdn.com/rastertiles/voyager/" + cz + "/" + wx + "/" + y + "@2x.png";
        }
        return "https://mt" + sub + ".google.com/vt/lyrs=m&hl=vi&x=" + wx + "&y=" + y + "&z=" + cz;
    }

    /** Khoá bộ nhớ đệm (RAM + đĩa) duy nhất cho từng ô gạch theo chế độ ngày/đêm. */
    public static String cacheKey(boolean day, int z, int x, int y) {
        return (day ? "d_" : "n_") + clampZoom(z) + "_" + wrapTileX(x, z) + "_" + y;
    }
}
