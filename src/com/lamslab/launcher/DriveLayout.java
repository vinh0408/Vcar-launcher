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
        public boolean showCar;
        public boolean showYt;
        public int mapX, mapW;
        public int carX, carW;
        public int ytX, ytW;
        /** Vị trí X của khe kéo (<= 0 nếu không có khe kéo). */
        public int splitterX;
        /** Ranh giới kéo hợp lệ [splitMinX, splitMaxX]. */
        public int splitMinX, splitMaxX;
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

    /** Chuyển vị trí ngón tay X khi kéo khe về splitPct (30..75). */
    public static int pctFromX(int x, int areaX, int areaW) {
        if (areaW <= 0) return 50;
        int pct = Math.round((x - areaX) * 100f / areaW);
        return clampSplitPct(pct);
    }

    public static Bounds compute(int designW, int contentX, int margin, int gap, int railW,
                                 boolean railOff, int layoutId, int splitPct) {
        Bounds b = new Bounds();
        int id = clampLayout(layoutId);
        int pct = clampSplitPct(splitPct);
        b.layoutId = id;
        b.splitPct = pct;

        int areaX = railOff ? margin : contentX;
        int areaW = Math.max(600, designW - margin - areaX);

        if (id == LAYOUT_THREE) {
            b.showCar = true;
            b.showYt = true;
            int carW = 300;
            int rem = areaW - carW - 2 * gap;
            int mapW = Math.max(MIN_TILE_W, Math.min(rem - MIN_TILE_W, Math.round(rem * pct / 100f)));
            int ytW = Math.max(MIN_TILE_W, rem - mapW);
            b.mapX = areaX;
            b.mapW = mapW;
            b.carX = b.mapX + b.mapW + gap;
            b.carW = carW;
            b.ytX = b.carX + b.carW + gap;
            b.ytW = ytW;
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
            b.carX = areaX;
            b.carW = carW;
            b.mapX = b.carX + b.carW + gap;
            b.mapW = mapW;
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
            b.mapX = areaX;
            b.mapW = mapW;
            b.carX = b.mapX + b.mapW + gap;
            b.carW = carW;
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
        b.mapX = areaX;
        b.mapW = mapW;
        b.ytX = b.mapX + b.mapW + gap;
        b.ytW = ytW;
        b.splitterX = b.mapX + b.mapW + gap / 2;
        b.splitMinX = areaX + MIN_TILE_W;
        b.splitMaxX = areaX + avail - MIN_TILE_W;
        return b;
    }
}
