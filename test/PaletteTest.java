package com.lamslab.launcher;

/** Unit test cho Palette (19 phong cách ngày/đêm + 6 màu nhấn + kẹp chỉ số an toàn). */
public class PaletteTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        check(Palette.DAY_TONES.length == Palette.DAY_TONE_NAMES.length, "day tones match names");
        check(Palette.NIGHT_TONES.length == Palette.NIGHT_TONE_NAMES.length, "night tones match names");
        check(Palette.DAY_TONES.length + Palette.NIGHT_TONES.length == 19, "19 total day+night themes");
        check(Palette.DAY_ACCENTS.length == Palette.NIGHT_ACCENTS.length
                && Palette.DAY_ACCENTS.length == Palette.ACCENT_NAMES.length, "accents arrays aligned");

        for (int i = 0; i < Palette.DAY_TONES.length; i++) {
            Palette p = new Palette(true, i, i, 0);
            check(p.day && p.bg == Palette.DAY_TONES[i][0] && p.card == Palette.DAY_TONES[i][1], "day tone " + i);
        }
        for (int i = 0; i < Palette.NIGHT_TONES.length; i++) {
            Palette p = new Palette(false, i, 0, i);
            check(!p.day && p.bg == Palette.NIGHT_TONES[i][0] && p.card == Palette.NIGHT_TONES[i][1], "night tone " + i);
        }
        // Out-of-bounds clamping
        Palette low = new Palette(false, -5, -1, -3);
        check(low.bg == Palette.NIGHT_TONES[0][0] && low.accent == Palette.NIGHT_ACCENTS[0], "negative index clamped");
        Palette hi = new Palette(true, 99, 99, 99);
        check(hi.bg == Palette.DAY_TONES[Palette.DAY_TONES.length - 1][0]
                && hi.accent == Palette.DAY_ACCENTS[Palette.DAY_ACCENTS.length - 1], "high index clamped");

        Palette overridden = low.withAccent(0xFF123456, 0xFFFFFFFF);
        check(overridden.accent == 0xFF123456 && overridden.bg == low.bg, "withAccent keeps bg");

        System.out.println("PaletteTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
