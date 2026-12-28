package com.lamslab.launcher;

/**
 * Hồ sơ hiệu năng thích ứng theo RAM thiết bị (thuần Java để unit test).
 * - FULL (>= 3 GB RAM): đủ hiệu ứng blur, lễ hội, nhạc, 2 ô chia màn hình.
 * - BALANCED (~2 GB RAM): tắt blur nền nặng, giữ hiệu ứng vừa phải, tối đa 2 ô.
 * - LITE (<= 1.5 GB RAM hoặc bật tay): giảm tối đa hiệu ứng Canvas, tối đa 1 ô app nhúng.
 */
public final class PerfProfile {
    public static final int TIER_LITE = 0;
    public static final int TIER_BALANCED = 1;
    public static final int TIER_FULL = 2;

    public static final String MODE_AUTO = "auto";
    public static final String MODE_FULL = "full";
    public static final String MODE_LITE = "lite";
    public static final String[] MODES = {MODE_AUTO, MODE_FULL, MODE_LITE};
    public static final String[] MODE_LABELS = {"Tự động", "Đầy đủ", "Nhẹ"};

    private PerfProfile() { }

    public static int resolveTier(String modePref, long totalRamMb, boolean lowRamFlag) {
        if (MODE_LITE.equals(modePref)) return TIER_LITE;
        if (MODE_FULL.equals(modePref)) return TIER_FULL;
        if (lowRamFlag || (totalRamMb > 0 && totalRamMb <= 1600L)) return TIER_LITE;
        if (totalRamMb > 0 && totalRamMb <= 2600L) return TIER_BALANCED;
        return TIER_FULL;
    }

    public static boolean allowBlur(int tier) { return tier >= TIER_FULL; }

    public static boolean allowHolidayFx(int tier) { return tier >= TIER_BALANCED; }

    public static boolean allowSideFx(int tier) { return tier >= TIER_BALANCED; }

    public static int maxTaskViews(int tier) { return tier <= TIER_LITE ? 1 : 2; }

    public static String tierLabel(int tier) {
        if (tier <= TIER_LITE) return "Nhẹ (tối ưu RAM thấp)";
        if (tier == TIER_BALANCED) return "Cân bằng";
        return "Đầy đủ";
    }
}
