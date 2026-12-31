package com.lamslab.launcher;

/**
 * Bộ tính toán tỷ lệ co giãn và bố cục thích ứng theo độ phân giải màn hình (thuần Java để unit test).
 * Tự nhận diện 3 nhóm màn hình ô tô:
 *  - Màn hình dọc / gần vuông (vd Ford Everest SYNC 4, Tesla; aspect < 1.25):
 *      dời thanh menu xuống cạnh dưới, tăng hệ số phóng chữ/icon, xếp các thẻ theo chiều dọc.
 *  - Màn hình ngang chuẩn 16:9 / 16:10 (vd 1280×720, 1024×600; 1.25 <= aspect < 2.0):
 *      phóng nhẹ chữ/icon cho dễ nhìn trên màn nhỏ, bố cục 2 cột gọn gàng.
 *  - Màn hình siêu rộng (vd 1920×720, 2560×1080; aspect >= 2.0):
 *      giữ nguyên bố cục chuẩn 1920×720 thanh menu trái.
 */
public final class ScreenLayout {
    public static final int FORM_PORTRAIT = 0;
    public static final int FORM_LANDSCAPE = 1;
    public static final int FORM_ULTRAWIDE = 2;

    public static final class RectI {
        public final int x, y, w, h;
        public RectI(int x, int y, int w, int h) {
            this.x = x; this.y = y; this.w = w; this.h = h;
        }
    }

    public static final class Metrics {
        public int formFactor;
        public boolean portrait;
        public boolean railBottom;
        public float scale;
        public int designW, designH;
        public int margin, gap;
        public int railSize;
        public int contentX, contentY, contentW, contentH;
        public float autoTextBoost;
        public int railIconSize;
        public int quickIconSize;
        public int heroClockPx;
        public int heroAvatarMax;
        public int settingsCols;
        public int overlayX, overlayY, overlayW, overlayH;
    }

    public static final class HomeBoxes {
        public RectI hero;
        public RectI music;
        public RectI apps;
        public RectI speed;
        public RectI album;   // null nếu tắt khung ảnh
        public int aiPanelX;
    }

    private ScreenLayout() { }

    public static Metrics compute(int pxW, int pxH, boolean compact) {
        int w = Math.max(320, pxW);
        int h = Math.max(320, pxH);
        float aspect = w / (float) h;

        Metrics m = new Metrics();
        if (aspect < 1.25f) {
            m.formFactor = FORM_PORTRAIT;
            m.portrait = true;
            m.railBottom = true;
            m.scale = Math.max(0.25f, Math.min(w / 1080f, h / 1140f));
            m.margin = compact ? 14 : 18;
            m.gap = compact ? 12 : 16;
            m.railSize = compact ? 92 : 108;
            m.autoTextBoost = 1.16f;
            m.railIconSize = 48;
            m.quickIconSize = compact ? 48 : 54;
            m.heroClockPx = 128;
            m.heroAvatarMax = 188;
            m.settingsCols = 1;
        } else if (aspect < 2.0f) {
            m.formFactor = FORM_LANDSCAPE;
            m.portrait = false;
            m.railBottom = false;
            m.scale = Math.max(0.25f, Math.min(w / 1560f, h / 760f));
            m.margin = compact ? 12 : 18;
            m.gap = compact ? 10 : 14;
            m.railSize = compact ? 84 : 98;
            m.autoTextBoost = 1.08f;
            m.railIconSize = 42;
            m.quickIconSize = compact ? 42 : 48;
            m.heroClockPx = 136;
            m.heroAvatarMax = 216;
            m.settingsCols = 2;
        } else {
            m.formFactor = FORM_ULTRAWIDE;
            m.portrait = false;
            m.railBottom = false;
            m.scale = Math.max(0.25f, Math.min(w / 1920f, h / 720f));
            m.margin = compact ? 12 : 20;
            m.gap = compact ? 10 : 16;
            m.railSize = compact ? 84 : 104;
            m.autoTextBoost = 1.0f;
            m.railIconSize = 40;
            m.quickIconSize = compact ? 40 : 46;
            m.heroClockPx = 158;
            m.heroAvatarMax = 250;
            m.settingsCols = 3;
        }

        m.designW = Math.round(w / m.scale);
        m.designH = Math.round(h / m.scale);

        if (m.railBottom) {
            m.contentX = m.margin;
            m.contentY = m.margin;
            m.contentW = m.designW - 2 * m.margin;
            m.contentH = m.designH - m.railSize - 2 * m.margin;
            m.overlayX = 0;
            m.overlayY = 0;
            m.overlayW = m.designW;
            m.overlayH = m.designH - m.railSize;
        } else {
            m.contentX = m.railSize + m.margin;
            m.contentY = m.margin;
            m.contentW = m.designW - m.contentX - m.margin;
            m.contentH = m.designH - 2 * m.margin;
            m.overlayX = m.railSize;
            m.overlayY = 0;
            m.overlayW = m.designW - m.railSize;
            m.overlayH = m.designH;
        }
        return m;
    }

    /** Tính vị trí từng thẻ trên Trang chủ cho cả màn dọc (xếp tầng) lẫn màn ngang (2 cột). */
    public static HomeBoxes computeHome(Metrics m, boolean showAlbum, boolean compact) {
        return computeHome(m, showAlbum, compact, false);
    }

    /**
     * Tính vị trí từng thẻ trên Trang chủ.
     * Khi {@code portraitSplit = true} trên màn dọc (vd Ford Everest SYNC 4):
     *  - Cột phải (55% rộng, cao trọn phần trên thanh ứng dụng): Bản đồ 3D / Nhạc buồng lái
     *  - Cột trái (45% rộng): Thẻ Đồng hồ/Ngày/Âm lịch ở trên + Tốc độ/OBD (+ Album nếu bật) ở dưới
     *  - Thanh dưới rộng toàn màn hình: Ứng dụng nhanh + chuyển mặt (Nhạc / Bản đồ / YouTube / Lịch / Radio).
     */
    public static HomeBoxes computeHome(Metrics m, boolean showAlbum, boolean compact, boolean portraitSplit) {
        HomeBoxes hb = new HomeBoxes();
        int G = m.gap;

        if (m.portrait && portraitSplit) {
            int x = m.contentX, y = m.contentY, w = m.contentW, ch = m.contentH;
            int appsH = compact ? 78 : 90;
            int topH = Math.max(420, ch - appsH - G);
            int leftW = clamp(Math.round((w - G) * 0.45f), 410, 500);
            int rightW = w - G - leftW;

            hb.music = new RectI(x + leftW + G, y, rightW, topH);
            if (showAlbum) {
                int heroH = clamp(Math.round(topH * 0.39f), 320, 420);
                int albH = clamp(Math.round(topH * 0.24f), 190, 260);
                int spdH = Math.max(220, topH - heroH - albH - 2 * G);
                int ov = (heroH + spdH + albH + 2 * G) - topH;
                if (ov > 0) {
                    int cutA = Math.min(ov / 2, Math.max(0, albH - 160));
                    albH -= cutA;
                    int cutH = Math.min(ov - cutA, Math.max(0, heroH - 280));
                    heroH -= cutH;
                    spdH = Math.max(180, topH - heroH - albH - 2 * G);
                }
                hb.hero = new RectI(x, y, leftW, heroH);
                hb.speed = new RectI(x, y + heroH + G, leftW, spdH);
                hb.album = new RectI(x, y + heroH + G + spdH + G, leftW, albH);
            } else {
                int heroH = clamp(Math.round(topH * 0.44f), 340, 460);
                int spdH = Math.max(240, topH - heroH - G);
                hb.hero = new RectI(x, y, leftW, heroH);
                hb.speed = new RectI(x, y + heroH + G, leftW, spdH);
                hb.album = null;
            }
            hb.apps = new RectI(x, y + topH + G, w, appsH);
            hb.aiPanelX = x;
            return hb;
        }

        if (m.portrait) {
            int x = m.contentX, w = m.contentW, ch = m.contentH;
            int appsH = compact ? 78 : 90;
            int heroH = clamp(Math.round(ch * 0.25f), 248, 308);
            int botH = clamp(Math.round(ch * 0.26f), 252, 336);
            int musicH = Math.max(260, ch - heroH - botH - appsH - 3 * G);
            // Điều chỉnh lại botH nếu tổng vượt ch (trên màn vuông thấp)
            int overflow = (heroH + musicH + appsH + botH + 3 * G) - ch;
            if (overflow > 0) {
                int cutBot = Math.min(overflow / 2, Math.max(0, botH - 210));
                botH -= cutBot;
                int cutHero = Math.min(overflow - cutBot, Math.max(0, heroH - 220));
                heroH -= cutHero;
                musicH = Math.max(200, ch - heroH - botH - appsH - 3 * G);
            }

            int y0 = m.contentY;
            int y1 = y0 + heroH + G;
            int y2 = y1 + musicH + G;
            int y3 = y2 + appsH + G;

            hb.hero = new RectI(x, y0, w, heroH);
            hb.music = new RectI(x, y1, w, musicH);
            hb.apps = new RectI(x, y2, w, appsH);
            if (showAlbum) {
                int albW = clamp(Math.round(w * 0.35f), 260, 380);
                int spdW = w - G - albW;
                hb.speed = new RectI(x, y3, spdW, botH);
                hb.album = new RectI(x + spdW + G, y3, albW, botH);
            } else {
                hb.speed = new RectI(x, y3, w, botH);
                hb.album = null;
            }
            hb.aiPanelX = x;
            return hb;
        }

        // Bố cục màn hình ngang (chuẩn & siêu rộng)
        int cy = m.contentY;
        int ch = m.contentH;
        int topH = Math.round(342 + Math.max(0, ch - 656) * 0.5f);
        int botH = ch - G - topH;
        int heroW = Math.round(m.contentW * 1032f / 1752f);
        int musicW = m.contentW - G - heroW;
        int appsH = compact ? 72 : 84;

        hb.hero = new RectI(m.contentX, cy, heroW, topH);
        hb.music = new RectI(m.contentX + heroW + G, cy, musicW, ch - G - appsH);
        hb.apps = new RectI(m.contentX + heroW + G, cy + ch - appsH, musicW, appsH);

        int by = cy + topH + G;
        int colW = Math.round(heroW * 300f / 1032f);
        int calW = Math.round(heroW * 330f / 1032f);
        int frameW = heroW - colW - calW - 2 * G;
        int leftW = showAlbum ? (colW + G + frameW) : (colW + G + frameW + G + calW);
        hb.speed = new RectI(m.contentX, by, leftW, botH);
        hb.aiPanelX = m.contentX + leftW + G;
        hb.album = showAlbum ? new RectI(hb.aiPanelX, by, calW, botH) : null;
        return hb;
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
