package com.lamslab.launcher;

/** Unit test cho NativeMapTiles (toán học Mercator, wrap gạch bản đồ và URL ngày/đêm). */
public class NativeMapTilesTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        ok(NativeMapTiles.clampZoom(5) == NativeMapTiles.MIN_ZOOM, "clampZoom dưới biên");
        ok(NativeMapTiles.clampZoom(25) == NativeMapTiles.MAX_ZOOM, "clampZoom trên biên");
        ok(NativeMapTiles.clampZoom(16) == 16, "clampZoom giữ nguyên trong khoảng");

        // Round-trip TP.HCM ở zoom 16
        double lat = 10.7769, lon = 106.7009;
        double tx = NativeMapTiles.lonToTileX(lon, 16);
        double ty = NativeMapTiles.latToTileY(lat, 16);
        double lon2 = NativeMapTiles.tileXToLon(tx, 16);
        double lat2 = NativeMapTiles.tileYToLat(ty, 16);
        ok(Math.abs(lon2 - lon) < 1e-5, "round-trip kinh độ TP.HCM chính xác");
        ok(Math.abs(lat2 - lat) < 1e-5, "round-trip vĩ độ TP.HCM chính xác");

        ok(NativeMapTiles.wrapTileX(-1, 16) == (1 << 16) - 1, "wrapTileX âm quay vòng");
        ok(NativeMapTiles.wrapTileX(1 << 16, 16) == 0, "wrapTileX tràn quay về 0");

        String dayUrl = NativeMapTiles.primaryUrl(true, 16, (int) tx, (int) ty);
        String nightUrl = NativeMapTiles.primaryUrl(false, 16, (int) tx, (int) ty);
        ok(dayUrl.startsWith("https://") && dayUrl.contains("google.com") && dayUrl.contains("hl=vi"), "URL ban ngày dùng Google Road tiếng Việt");
        ok(nightUrl.startsWith("https://") && nightUrl.contains("google.com") && !nightUrl.contains("carto"), "URL ban đêm không dùng CartoDB đòi API key");

        String fbDay = NativeMapTiles.fallbackUrl(true, 16, (int) tx, (int) ty);
        String fbNight = NativeMapTiles.fallbackUrl(false, 16, (int) tx, (int) ty);
        ok(fbDay.contains("openstreetmap.org"), "fallback ban ngày dùng OpenStreetMap");
        ok(fbNight.contains("openstreetmap.org"), "fallback ban đêm dùng OpenStreetMap");

        String kDay = NativeMapTiles.cacheKey(true, 16, 100, 200);
        String kNight = NativeMapTiles.cacheKey(false, 16, 100, 200);
        ok(kDay.equals("g2_16_100_200") && kNight.equals("g2_16_100_200"), "cacheKey dùng tiền tố g2 bỏ cache cũ");

        System.out.println("NativeMapTilesTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
