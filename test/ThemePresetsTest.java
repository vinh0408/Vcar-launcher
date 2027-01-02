package com.lamslab.launcher;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Unit test cho ThemePresets (kho 10 bộ giao diện trực quan, bộ lọc và khớp trạng thái đang dùng). */
public class ThemePresetsTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        List<ThemePresets.Preset> all = ThemePresets.all();
        ok(all.size() == 10, "có đủ 10 bộ giao diện preset");

        Set<String> ids = new HashSet<String>();
        for (ThemePresets.Preset p : all) {
            ok(p.id != null && p.id.length() > 0 && ids.add(p.id), "id duy nhất: " + p.id);
            ok(p.dayTone >= 0 && p.dayTone < Palette.DAY_TONES.length, "dayTone hợp lệ: " + p.id);
            ok(p.nightTone >= 0 && p.nightTone < Palette.NIGHT_TONES.length, "nightTone hợp lệ: " + p.id);
            ok(p.accent >= 0 && p.accent < Palette.ACCENT_NAMES.length, "accent hợp lệ: " + p.id);
            ok(p.bgDim >= 0 && p.bgDim <= 90, "bgDim hợp lệ: " + p.id);
            Palette pp = p.previewPalette();
            ok(pp != null && pp.bg != 0 && pp.accent != 0, "previewPalette hợp lệ: " + p.id);
        }

        List<ThemePresets.Preset> dark = ThemePresets.filter(ThemePresets.FILTER_DARK);
        List<ThemePresets.Preset> light = ThemePresets.filter(ThemePresets.FILTER_LIGHT);
        List<ThemePresets.Preset> auto = ThemePresets.filter(ThemePresets.FILTER_AUTO);
        ok(dark.size() >= 5, "có ít nhất 5 theme tối");
        ok(light.size() >= 3, "có ít nhất 3 theme sáng");
        ok(auto.size() >= 1, "có ít nhất 1 theme tự động");
        ok(dark.size() + light.size() + auto.size() == all.size(), "tổng các bộ lọc khớp danh sách gốc");

        ThemePresets.Preset ford = ThemePresets.findById("ford_sync");
        ok(ford != null && "night".equals(ford.themeMode), "tìm đúng ford_sync");
        ok(ThemePresets.matchActive("ford_sync", ford.themeMode, ford.dayTone, ford.nightTone, ford.accent, ford.flat) == ford,
                "khớp đúng preset đang hoạt động");
        ok(ThemePresets.matchActive("ford_sync", ford.themeMode, ford.dayTone, ford.nightTone, (ford.accent + 1) % 6, ford.flat) == null,
                "đổi màu nhấn tay -> trả null (Tuỳ chỉnh)");

        ThemePresets.Preset ruby = ThemePresets.findById("sport_ruby");
        ok(ruby != null && ruby.flat, "Thể thao Ruby dùng kiểu phẳng");
        ok(ThemePresets.matchActive("", ruby.themeMode, 0, ruby.nightTone, ruby.accent, ruby.flat) == ruby,
                "tự khớp preset theo cấu hình kể cả khi savedId rỗng");

        System.out.println("ThemePresetsTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
