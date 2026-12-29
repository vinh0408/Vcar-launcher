package com.lamslab.launcher;

/**
 * Tính toán khung tọa độ vật lý (pixel màn hình) để mở ứng dụng bản đồ ở chế độ
 * cửa sổ nổi Freeform (ActivityOptions.setLaunchBounds) khớp đúng ô Bản đồ của launcher,
 * tính cả hệ số phóng/thu (stage.scaleX / stage.scaleY) trên màn dọc lẫn màn ngang.
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class FreeformBounds {
    public static final int MIN_WIDTH_PX = 240;
    public static final int MIN_HEIGHT_PX = 200;

    public static final class Box {
        public final int left;
        public final int top;
        public final int right;
        public final int bottom;

        public Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public int width() { return Math.max(0, right - left); }
        public int height() { return Math.max(0, bottom - top); }
        public boolean valid() { return width() >= MIN_WIDTH_PX && height() >= MIN_HEIGHT_PX; }
    }

    private FreeformBounds() { }

    /**
     * Tính khung chữ nhật vật lý trên màn hình từ tọa độ góc trên-trái của View
     * (đã qua getLocationOnScreen) + kích thước chưa scale (viewW, viewH) + hệ số scale của stage.
     *
     * @param locX    tọa độ X vật lý trên màn hình (từ getLocationOnScreen[0])
     * @param locY    tọa độ Y vật lý trên màn hình (từ getLocationOnScreen[1])
     * @param viewW   chiều rộng View trong hệ tọa độ thiết kế (v.getWidth())
     * @param viewH   chiều cao View trong hệ tọa độ thiết kế (v.getHeight())
     * @param scaleX  tỉ lệ scale ngang của stage (<= 0 xem như 1f)
     * @param scaleY  tỉ lệ scale dọc của stage (<= 0 xem như 1f)
     * @param screenW chiều rộng màn hình vật lý (DisplayMetrics.widthPixels)
     * @param screenH chiều cao màn hình vật lý (DisplayMetrics.heightPixels)
     * @param insetPx lề trong nhỏ (px) để cửa sổ nằm gọn trong bo góc của thẻ
     */
    public static Box compute(int locX, int locY, int viewW, int viewH,
                              float scaleX, float scaleY,
                              int screenW, int screenH, int insetPx) {
        if (viewW <= 0 || viewH <= 0 || screenW <= 0 || screenH <= 0) {
            return new Box(0, 0, 0, 0);
        }
        float sx = scaleX > 0.05f ? scaleX : 1f;
        float sy = scaleY > 0.05f ? scaleY : 1f;
        int inset = Math.max(0, insetPx);

        int rawW = Math.round(viewW * sx);
        int rawH = Math.round(viewH * sy);
        int l = clamp(locX + inset, 0, Math.max(0, screenW - 1));
        int t = clamp(locY + inset, 0, Math.max(0, screenH - 1));
        int r = clamp(locX + rawW - inset, l, screenW);
        int b = clamp(locY + rawH - inset, t, screenH);

        // Nếu lề trong làm khung nhỏ hơn kích thước tối thiểu thì nới lại trong giới hạn màn hình
        if (r - l < MIN_WIDTH_PX) {
            l = clamp(locX, 0, Math.max(0, screenW - MIN_WIDTH_PX));
            r = Math.min(screenW, l + Math.max(MIN_WIDTH_PX, rawW));
        }
        if (b - t < MIN_HEIGHT_PX) {
            t = clamp(locY, 0, Math.max(0, screenH - MIN_HEIGHT_PX));
            b = Math.min(screenH, t + Math.max(MIN_HEIGHT_PX, rawH));
        }
        return new Box(l, t, r, b);
    }

    /** Chuỗi mô tả trạng thái hỗ trợ Freeform trên hệ thống cho mục Cài đặt. */
    public static String statusSummary(boolean prefEnabled, boolean sysFreeform, boolean sysResizable, int sdkInt) {
        if (sdkInt < 24) return "Cần Android 7.0+";
        if (!prefEnabled) return "Đang tắt · chạm để bật (nhúng không cần Root/ADB)";
        if (sysFreeform || sysResizable) {
            return "Đang bật · Hệ thống đã bật Freeform · sẵn sàng không cần Root";
        }
        return "Đang bật · Chưa bật Freeform hệ thống (vẫn thử mở, hoặc bật trong Tùy chọn nhà phát triển)";
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
