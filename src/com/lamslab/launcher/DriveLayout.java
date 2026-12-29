package com.lamslab.launcher;

/**
 * Bộ tính toán bố cục chia màn hình cho Chế độ Lái (thuần Java để test ngoài Android).
 * Hỗ trợ 5 bố cục dựng sẵn và kéo khe giữa (splitPct 30..75) theo tỷ lệ màn hình xe.
 */
public final class DriveLayout {
    public static final int LAYOUT_THREE = 0;      // 3 vùng: Bản đồ · Xe/OBD · Video/App
    public static final int LAYOUT_2_1 = 1;        // 2 vùng 2/3 + 1/3: Bản đồ lớn · Video/App
    public static final int LAYOUT_1_2 = 2;        // 2 vùng 1/3 + 2/3: Xe/OBD · Bản đồ lớn
    public static final int LAYOUT_HALF = 3;       // 2 vùng 50/50: Bản đồ · App song song
    public static final int LAYOUT_MAP_FOCUS = 4;  // 2 vùng 75/25: Bản đồ rộng · Xe/OBD gọn
    public static final int COUNT = 5;

    public static final String[] NAMES = {
        "3 vùng (Bản đồ · Xe · Video)",
        "2 vùng 2/3 + 1/3 (Bản đồ · App)",
        "2 vùng 1/3 + 2/3 (Xe · Bản đồ)",
        "2 vùng 50 / 50 (Bản đồ · App)",
        "Bản đồ rộng + Xe gọn"
    };

    public static final int MIN_SPLIT_PCT = 30;
    public static final int MAX_SPLIT_PCT = 75;
    private static final int MIN_TILE_W = 240;

    public static final class Bounds {
        public int layoutId;
        public int splitPct;
        public boolean vertical;
        public boolean showCar;
        public boolean showYt;
        public int mapX, mapY, mapW, mapH;
        public int carX, carY, carW, carH;
        public int ytX, ytY, ytW, ytH;
        /** Vị trí X của khe kéo (màn ngang) hoặc Y (màn dọc). */
        public int splitterX, splitterY;
        /** Ranh giới kéo hợp lệ theo trục kéo. */
        public int splitMinX, splitMaxX;
        public int splitMinY, splitMaxY;
    }

    private DriveLayout() { }

    public static int clampLayout(int id) {
        return (id >= 0 && id < COUNT) ? id : LAYOUT_THREE;
    }

    public static int clampSplitPct(int pct) {
        if (pct < MIN_SPLIT_PCT) return MIN_SPLIT_PCT;
        if (pct > MAX_SPLIT_PCT) return MAX_SPLIT_PCT;
        return pct;
    }

    public static int defaultSplitPct(int layoutId) {
        switch (clampLayout(layoutId)) {
            case LAYOUT_2_1: return 65;
            case LAYOUT_1_2: return 34;
            case LAYOUT_HALF: return 50;
            case LAYOUT_MAP_FOCUS: return 74;
            default: return 36;
        }
    }

    /** Chuyển vị trí ngón tay (X trên màn ngang, Y trên màn dọc) khi kéo khe về splitPct (30..75). */
    public static int pctFromX(int pos, int areaStart, int areaSpan) {
        if (areaSpan <= 0) return 50;
        int pct = Math.round((pos - areaStart) * 100f / areaSpan);
        return clampSplitPct(pct);
    }

    /** Overload giữ tương thích cho màn ngang (designH mặc định 720). */
    public static Bounds compute(int designW, int contentX, int margin, int gap, int railW,
                                 boolean railOff, int layoutId, int splitPct) {
        return compute(designW, 720, contentX, margin, gap, railW, railOff, false, layoutId, splitPct);
    }

    public static Bounds compute(int designW, int designH, int contentX, int margin, int gap, int railSize,
                                 boolean railOff, boolean portrait, int layoutId, int splitPct) {
        Bounds b = new Bounds();
        int id = clampLayout(layoutId);
        int pct = clampSplitPct(splitPct);
        b.layoutId = id;
        b.splitPct = pct;
        b.vertical = portrait;

        if (portrait) {
            int areaX = margin;
            int areaY = margin;
            int areaW = Math.max(400, designW - 2 * margin);
            int areaH = Math.max(600, designH - (railOff ? 0 : railSize) - 2 * margin);
            int minH = 210;

            if (id == LAYOUT_THREE) {
                b.showCar = true;
                b.showYt = true;
                int carH = Math.max(190, Math.min(240, Math.round(areaH * 0.20f)));
                int rem = areaH - carH - 2 * gap;
                int mapH = Math.max(minH, Math.min(rem - minH, Math.round(rem * pct / 100f)));
                int ytH = Math.max(minH, rem - mapH);
                b.mapX = areaX; b.mapY = areaY; b.mapW = areaW; b.mapH = mapH;
                b.carX = areaX; b.carY = b.mapY + b.mapH + gap; b.carW = areaW; b.carH = carH;
                b.ytX = areaX; b.ytY = b.carY + b.carH + gap; b.ytW = areaW; b.ytH = ytH;
                b.splitterY = b.mapY + b.mapH + gap / 2;
                b.splitMinY = areaY + minH;
                b.splitMaxY = areaY + rem - minH;
                return b;
            }

            if (id == LAYOUT_1_2) {
                b.showCar = true;
                b.showYt = false;
                int avail = areaH - gap;
                int carH = Math.max(minH, Math.min(avail - minH, Math.round(avail * pct / 100f)));
                int mapH = Math.max(minH, avail - carH);
                b.carX = areaX; b.carY = areaY; b.carW = areaW; b.carH = carH;
                b.mapX = areaX; b.mapY = b.carY + b.carH + gap; b.mapW = areaW; b.mapH = mapH;
                b.splitterY = b.carY + b.carH + gap / 2;
                b.splitMinY = areaY + minH;
                b.splitMaxY = areaY + avail - minH;
                return b;
            }

            if (id == LAYOUT_MAP_FOCUS) {
                b.showCar = true;
                b.showYt = false;
                int avail = areaH - gap;
                int mapH = Math.max(minH, Math.min(avail - minH, Math.round(avail * pct / 100f)));
                int carH = Math.max(minH, avail - mapH);
                b.mapX = areaX; b.mapY = areaY; b.mapW = areaW; b.mapH = mapH;
                b.carX = areaX; b.carY = b.mapY + b.mapH + gap; b.carW = areaW; b.carH = carH;
                b.splitterY = b.mapY + b.mapH + gap / 2;
                b.splitMinY = areaY + minH;
                b.splitMaxY = areaY + avail - minH;
                return b;
            }

            // LAYOUT_2_1 và LAYOUT_HALF: 2 ô app xếp trên-dưới (Bản đồ trên + Video/App dưới)
            b.showCar = false;
            b.showYt = true;
            int avail = areaH - gap;
            int mapH = Math.max(minH, Math.min(avail - minH, Math.round(avail * pct / 100f)));
            int ytH = Math.max(minH, avail - mapH);
            b.mapX = areaX; b.mapY = areaY; b.mapW = areaW; b.mapH = mapH;
            b.ytX = areaX; b.ytY = b.mapY + b.mapH + gap; b.ytW = areaW; b.ytH = ytH;
            b.splitterY = b.mapY + b.mapH + gap / 2;
            b.splitMinY = areaY + minH;
            b.splitMaxY = areaY + avail - minH;
            return b;
        }

        // Bố cục màn hình ngang (xếp trái-phải)
        int areaX = railOff ? margin : contentX;
        int areaY = margin;
        int areaW = Math.max(600, designW - margin - areaX);
        int areaH = Math.max(400, designH - 2 * margin);

        if (id == LAYOUT_THREE) {
            b.showCar = true;
            b.showYt = true;
            int carW = 300;
            int rem = areaW - carW - 2 * gap;
            int mapW = Math.max(MIN_TILE_W, Math.min(rem - MIN_TILE_W, Math.round(rem * pct / 100f)));
            int ytW = Math.max(MIN_TILE_W, rem - mapW);
            b.mapX = areaX; b.mapY = areaY; b.mapW = mapW; b.mapH = areaH;
            b.carX = b.mapX + b.mapW + gap; b.carY = areaY; b.carW = carW; b.carH = areaH;
            b.ytX = b.carX + b.carW + gap; b.ytY = areaY; b.ytW = ytW; b.ytH = areaH;
            b.splitterX = b.mapX + b.mapW + gap / 2;
            b.splitMinX = areaX + MIN_TILE_W;
            b.splitMaxX = areaX + rem - MIN_TILE_W;
            return b;
        }

        if (id == LAYOUT_1_2) {
            // Cột trái = Xe/OBD, cột phải = Bản đồ lớn
            b.showCar = true;
            b.showYt = false;
            int avail = areaW - gap;
            int carW = Math.max(MIN_TILE_W, Math.min(avail - MIN_TILE_W, Math.round(avail * pct / 100f)));
            int mapW = Math.max(MIN_TILE_W, avail - carW);
            b.carX = areaX; b.carY = areaY; b.carW = carW; b.carH = areaH;
            b.mapX = b.carX + b.carW + gap; b.mapY = areaY; b.mapW = mapW; b.mapH = areaH;
            b.splitterX = b.carX + b.carW + gap / 2;
            b.splitMinX = areaX + MIN_TILE_W;
            b.splitMaxX = areaX + avail - MIN_TILE_W;
            return b;
        }

        if (id == LAYOUT_MAP_FOCUS) {
            // Cột trái = Bản đồ rộng, cột phải = Xe/OBD gọn
            b.showCar = true;
            b.showYt = false;
            int avail = areaW - gap;
            int mapW = Math.max(MIN_TILE_W, Math.min(avail - MIN_TILE_W, Math.round(avail * pct / 100f)));
            int carW = Math.max(MIN_TILE_W, avail - mapW);
            b.mapX = areaX; b.mapY = areaY; b.mapW = mapW; b.mapH = areaH;
            b.carX = b.mapX + b.mapW + gap; b.carY = areaY; b.carW = carW; b.carH = areaH;
            b.splitterX = b.mapX + b.mapW + gap / 2;
            b.splitMinX = areaX + MIN_TILE_W;
            b.splitMaxX = areaX + avail - MIN_TILE_W;
            return b;
        }

        // LAYOUT_2_1 và LAYOUT_HALF: 2 ô app song song (Bản đồ bên trái + Video/App bên phải)
        b.showCar = false;
        b.showYt = true;
        int avail = areaW - gap;
        int mapW = Math.max(MIN_TILE_W, Math.min(avail - MIN_TILE_W, Math.round(avail * pct / 100f)));
        int ytW = Math.max(MIN_TILE_W, avail - mapW);
        b.mapX = areaX; b.mapY = areaY; b.mapW = mapW; b.mapH = areaH;
        b.ytX = b.mapX + b.mapW + gap; b.ytY = areaY; b.ytW = ytW; b.ytH = areaH;
        b.splitterX = b.mapX + b.mapW + gap / 2;
        b.splitMinX = areaX + MIN_TILE_W;
        b.splitMaxX = areaX + avail - MIN_TILE_W;
        return b;
    }
}
