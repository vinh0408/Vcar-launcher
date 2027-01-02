package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Kho giao diện (Theme Presets) trực quan cho Vcar Launcher (thuần Java để test độc lập).
 * Mỗi preset kết hợp đồng bộ chế độ Ngày/Đêm, tông màu nền, màu nhấn, kiểu bo góc và hình nền
 * để người dùng đổi toàn bộ diện mạo buồng lái chỉ bằng 1 chạm.
 */
public final class ThemePresets {
    public static final String PREF_PRESET_ID = "theme_preset_id";

    public static final int FILTER_ALL = 0;
    public static final int FILTER_DARK = 1;
    public static final int FILTER_LIGHT = 2;
    public static final int FILTER_AUTO = 3;
    public static final String[] FILTER_LABELS = {"Tất cả", "Tối", "Sáng", "Tự động"};

    public static final class Preset {
        public final String id;
        public final String name;
        public final String subtitle;
        public final String badge;
        public final String themeMode;   // "night", "day", "auto"
        public final int dayTone;
        public final int nightTone;
        public final int accent;
        public final boolean flat;
        public final boolean compact;
        public final int bgSrc;          // index trong HomeActivity.BG_NAMES
        public final int bgDim;          // 0..90
        public final int bgBlur;         // 0..25
        public final boolean previewDay;

        public Preset(String id, String name, String subtitle, String badge,
                      String themeMode, int dayTone, int nightTone, int accent,
                      boolean flat, boolean compact, int bgSrc, int bgDim, int bgBlur,
                      boolean previewDay) {
            this.id = id;
            this.name = name;
            this.subtitle = subtitle;
            this.badge = badge;
            this.themeMode = themeMode;
            this.dayTone = dayTone;
            this.nightTone = nightTone;
            this.accent = accent;
            this.flat = flat;
            this.compact = compact;
            this.bgSrc = bgSrc;
            this.bgDim = bgDim;
            this.bgBlur = bgBlur;
            this.previewDay = previewDay;
        }

        /** Bảng màu dùng để vẽ thẻ xem trước mini trên Kho giao diện. */
        public Palette previewPalette() {
            return new Palette(previewDay, accent, dayTone, nightTone);
        }

        public boolean matchesFilter(int filter) {
            if (filter == FILTER_DARK) return "night".equals(themeMode);
            if (filter == FILTER_LIGHT) return "day".equals(themeMode);
            if (filter == FILTER_AUTO) return "auto".equals(themeMode);
            return true;
        }
    }

    private static final Preset[] ALL = {
        new Preset("ford_sync", "Ford SYNC Đêm", "Xanh buồng lái · sang trọng dễ nhìn", "Đêm",
                "night", 4, 1, 0, false, false, 1, 78, 12, false),
        new Preset("amoled_stealth", "Đen tuyền AMOLED", "Nền đen sâu chống chói khi đi đêm", "AMOLED",
                "night", 5, 2, 1, false, false, 12, 90, 6, false),
        new Preset("sport_ruby", "Thể thao Ruby", "Góc vuông sắc sảo · điểm nhấn đỏ", "Đêm",
                "night", 3, 8, 4, true, false, 12, 72, 8, false),
        new Preset("luxury_champagne", "Luxury Vàng đồng", "Tông gỗ ấm · thanh lịch cao cấp", "Đêm",
                "night", 1, 9, 2, false, false, 13, 76, 10, false),
        new Preset("cyber_aurora", "Cyber Cực quang", "Tím neon hiện đại · đường nét phẳng", "Đêm",
                "night", 6, 4, 3, true, false, 5, 68, 10, false),
        new Preset("emerald_drive", "Ngọc lục đường dài", "Xanh dịu mắt cho hành trình xa", "Đêm",
                "night", 2, 6, 5, false, false, 8, 76, 12, false),
        new Preset("carplay_day", "CarPlay Sáng tinh khôi", "Rõ nét dưới nắng · bo góc mềm", "Ngày",
                "day", 0, 0, 0, false, false, 25, 60, 10, true),
        new Preset("warm_cream", "Kem ấm Thanh lịch", "Nền kem dịu nhẹ không chói mắt", "Ngày",
                "day", 1, 9, 2, false, false, 22, 55, 10, true),
        new Preset("mint_fresh", "Bạc hà Tươi mát", "Tông xanh mát mẻ ban ngày", "Ngày",
                "day", 2, 3, 1, false, false, 21, 55, 10, true),
        new Preset("auto_smart", "Tự động Ngày / Đêm", "Ban ngày trời xanh · ban đêm dịu mắt", "Tự động",
                "auto", 4, 1, 0, false, false, 3, 70, 12, false)
    };

    private ThemePresets() { }

    public static List<Preset> all() {
        List<Preset> out = new ArrayList<Preset>(ALL.length);
        for (Preset p : ALL) out.add(p);
        return out;
    }

    public static List<Preset> filter(int filter) {
        List<Preset> out = new ArrayList<Preset>();
        for (Preset p : ALL) {
            if (p.matchesFilter(filter)) out.add(p);
        }
        return out;
    }

    public static Preset findById(String id) {
        if (id == null || id.length() == 0) return null;
        for (Preset p : ALL) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    /**
     * Tìm preset đang khớp với cấu hình hiện tại (ưu tiên savedId nếu thông số chính vẫn khớp,
     * nếu người dùng tự chỉnh tay khác đi thì trả về null để hiện "Tuỳ chỉnh").
     */
    public static Preset matchActive(String savedId, String themeMode, int dayTone, int nightTone,
                                     int accent, boolean flat) {
        Preset byId = findById(savedId);
        if (byId != null && matchesState(byId, themeMode, dayTone, nightTone, accent, flat)) {
            return byId;
        }
        for (Preset p : ALL) {
            if (matchesState(p, themeMode, dayTone, nightTone, accent, flat)) return p;
        }
        return null;
    }

    private static boolean matchesState(Preset p, String themeMode, int dayTone, int nightTone,
                                        int accent, boolean flat) {
        if (!p.themeMode.equals(themeMode)) return false;
        if (p.accent != accent || p.flat != flat) return false;
        if ("day".equals(p.themeMode)) return p.dayTone == dayTone;
        if ("night".equals(p.themeMode)) return p.nightTone == nightTone;
        return p.dayTone == dayTone && p.nightTone == nightTone;
    }
}
