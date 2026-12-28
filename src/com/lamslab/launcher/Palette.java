package com.lamslab.launcher;

/** Bảng màu ngày / đêm, khớp với bản thiết kế trên canvas. */
public final class Palette {
    public final boolean day;
    public final int bg, text, muted, muted2, card, rail, border, btn, track, overlay;
    public final int onAccent, amber, heart, playBg, playFg, accent;
    public final int navTileBg, navTileFg, outline;

    static final int[] NIGHT_ACCENTS = {0xFF3DA9FC, 0xFF2DD4BF, 0xFFF5A524, 0xFFA78BFA, 0xFFFB7185, 0xFF4ADE80};
    static final int[] DAY_ACCENTS = {0xFF0A6CD6, 0xFF0F7B6C, 0xFFB45309, 0xFF6D4AD6, 0xFFBE123C, 0xFF15803D};
    static final String[] ACCENT_NAMES = {"Xanh dương", "Xanh ngọc", "Cam", "Tím", "Đỏ ruby", "Xanh lá"};

    /** Tông nền ban ngày (8 phong cách): {bg, card, rail, btn, track, overlay} */
    static final String[] DAY_TONE_NAMES = {
        "Trắng sáng", "Kem ấm", "Bạc hà", "Hồng phấn",
        "Trời xanh", "Xám dịu", "Oải hương", "Ngọc trai"
    };
    static final int[][] DAY_TONES = {
        {0xFFEEF3F8, 0xCCFFFFFF, 0xB8FFFFFF, 0xFFE3E9F0, 0xFFDCE3EA, 0x80F4F8FC},
        {0xFFF5EEE3, 0xD9FFFBF4, 0xC8FFF8EE, 0xFFEFE5D6, 0xFFE4D8C6, 0x8CF8F1E6},
        {0xFFE5F3EE, 0xD6FAFFFD, 0xC4F2FBF8, 0xFFDAECE5, 0xFFCBE2D9, 0x8CEDF8F3},
        {0xFFF8EBEE, 0xD9FFF9FA, 0xC4FFF4F6, 0xFFF2DFE4, 0xFFE9D0D7, 0x8CFAF0F2},
        {0xFFE3EEFA, 0xD6F7FBFF, 0xC4F0F6FE, 0xFFD8E6F5, 0xFFC9DBEE, 0x8CECF3FB},
        {0xFFD6DCE3, 0xE6EEF1F4, 0xD4E5E9EE, 0xFFD2D9E1, 0xFFC3CBD5, 0xA6D3D9E0},
        {0xFFEDE8F8, 0xD9FAF8FF, 0xC4F3EEFD, 0xFFE2DAF3, 0xFFD5CAE9, 0x8CF4F0FB},
        {0xFFF2F0EC, 0xE0FCFBF9, 0xCCF7F5F0, 0xFFE8E4DC, 0xFFDDD8CE, 0x90F7F5F0},
    };

    /** Tông nền ban đêm (11 phong cách): {bg, card, rail, btn, track, overlay} */
    static final String[] NIGHT_TONE_NAMES = {
        "Mặc định", "Đêm xanh", "Đen tuyền", "Đại dương",
        "Cực quang", "Hoàng hôn", "Ngọc lục", "Hoàng gia",
        "Ruby đỏ", "Champagne", "Ánh sao"
    };
    static final int[][] NIGHT_TONES = {
        {0xFF0A0C10, 0xD9151A22, 0xE012151B, 0xFF1E2530, 0xFF262E3A, 0xBF080B10}, // Mặc định
        {0xFF071122, 0xD90E1D36, 0xE00B172B, 0xFF172A47, 0xFF203657, 0xBF050D1A}, // Đêm xanh
        {0xFF000000, 0xE00C0D10, 0xEB08090B, 0xFF17191F, 0xFF23262F, 0xCC000000}, // Đen tuyền (AMOLED)
        {0xFF06161C, 0xD90D242E, 0xE00A1D25, 0xFF153340, 0xFF1E4252, 0xBF041015}, // Đại dương
        {0xFF0D0B1E, 0xD9181533, 0xE0131029, 0xFF242048, 0xFF2F2B5A, 0xBF090716}, // Cực quang
        {0xFF180E12, 0xD927171D, 0xE0201318, 0xFF362129, 0xFF452B34, 0xBF120A0D}, // Hoàng hôn
        {0xFF071712, 0xD90E2720, 0xE00B201A, 0xFF16382E, 0xFF1F493C, 0xBF05110D}, // Ngọc lục
        {0xFF130B20, 0xD9211436, 0xE01B102C, 0xFF2E1E4A, 0xFF3B285C, 0xBF0E0818}, // Hoàng gia
        {0xFF1A080C, 0xD92B1117, 0xE0230D12, 0xFF3B1A22, 0xFF4C232D, 0xBF130609}, // Ruby đỏ
        {0xFF16130D, 0xD9252016, 0xE01E1A12, 0xFF332D1F, 0xFF423A29, 0xBF110E09}, // Champagne
        {0xFF10151E, 0xD91B2330, 0xE0161D28, 0xFF263142, 0xFF313F54, 0xBF0C1018}, // Ánh sao
    };

    Palette(boolean day, int accentIndex) { this(day, accentIndex, 0, 0); }

    Palette(boolean day, int accentIndex, int dayTone) { this(day, accentIndex, dayTone, 0); }

    Palette(boolean day, int accentIndex, int dayTone, int nightTone) {
        this.day = day;
        int a = Math.max(0, Math.min(NIGHT_ACCENTS.length - 1, accentIndex));
        if (day) {
            int[] t = DAY_TONES[Math.max(0, Math.min(DAY_TONES.length - 1, dayTone))];
            bg = t[0]; text = 0xFF0F1722; muted = 0xFF4A5868; muted2 = 0xFF334155;
            card = t[1]; rail = t[2]; border = 0x1A0F1722; btn = t[3];   // viền mảnh, hơi rõ hơn trên nền sáng
            track = t[4]; overlay = t[5]; onAccent = 0xFFFFFFFF; amber = 0xFFD97706;
            heart = 0xFFE5484D; playBg = 0xFF0F1722; playFg = 0xFFEEF3F8; accent = DAY_ACCENTS[a];
            navTileBg = 0xFFDCEEFF; navTileFg = 0xFF0B5CAD; outline = 0x330F1722;
        } else {
            int[] t = NIGHT_TONES[Math.max(0, Math.min(NIGHT_TONES.length - 1, nightTone))];
            bg = t[0]; text = 0xFFF2F5F8; muted = 0xFFA9B4C2; muted2 = 0xFFC9D3DE;
            card = t[1]; rail = t[2]; border = 0x14FFFFFF; btn = t[3];
            track = t[4]; overlay = t[5]; onAccent = 0xFF06121C; amber = 0xFFF5A524;
            heart = 0xFFFF8A9A; playBg = 0xFFF2F5F8; playFg = 0xFF0A0C10; accent = NIGHT_ACCENTS[a];
            navTileBg = 0xFF12324A; navTileFg = 0xFF7CC4FF; outline = 0x24FFFFFF;
        }
    }

    private Palette(Palette src, int newAccent, int newOnAccent) {
        day = src.day;
        bg = src.bg; text = src.text; muted = src.muted; muted2 = src.muted2;
        card = src.card; rail = src.rail; border = src.border; btn = src.btn;
        track = src.track; overlay = src.overlay; amber = src.amber; heart = src.heart;
        playBg = src.playBg; playFg = src.playFg;
        navTileBg = src.navTileBg; navTileFg = src.navTileFg; outline = src.outline;
        accent = newAccent;
        onAccent = newOnAccent;
    }

    /** Trả bảng màu mới chỉ ghi đè màu nhấn / chữ trên màu nhấn trong bộ nhớ (không đổi các màu khác). */
    public Palette withAccent(int newAccent, int newOnAccent) {
        return new Palette(this, newAccent, newOnAccent);
    }
}
