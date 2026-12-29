import com.lamslab.launcher.FreeformBounds;

/** Unit test cho FreeformBounds (tính tọa độ cửa sổ nổi Freeform trên màn dọc & màn ngang). */
public class FreeformBoundsTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        // 1. Màn dọc Ford Everest SYNC 4 (~960x1152, stage scale ~0.8889)
        FreeformBounds.Box everest = FreeformBounds.compute(20, 260, 1036, 460, 0.8889f, 0.8889f, 960, 1152, 4);
        ok(everest.valid(), "khung Everest hợp lệ");
        ok(everest.left == 24 && everest.top == 264, "tọa độ trái/trên có lề trong 4px");
        ok(everest.right == 937, "cạnh phải đúng theo scale: got " + everest.right);
        ok(everest.bottom == 665, "cạnh dưới đúng theo scale: got " + everest.bottom);
        ok(everest.right <= 960 && everest.bottom <= 1152, "nằm gọn trong màn hình dọc");

        // 2. Màn siêu rộng 1920x720 (scale = 1.0)
        FreeformBounds.Box wide = FreeformBounds.compute(124, 24, 1120, 672, 1.0f, 1.0f, 1920, 720, 4);
        ok(wide.valid(), "khung ultrawide hợp lệ");
        ok(wide.left == 128 && wide.top == 28 && wide.right == 1240 && wide.bottom == 692, "tọa độ ultrawide chuẩn");

        // 3. Kẹp biên khi tọa độ âm hoặc tràn màn hình
        FreeformBounds.Box clamped = FreeformBounds.compute(-20, -10, 1400, 900, 1.0f, 1.0f, 1280, 720, 4);
        ok(clamped.valid(), "khung kẹp biên vẫn hợp lệ");
        ok(clamped.left == 0 && clamped.top == 0 && clamped.right == 1280 && clamped.bottom == 720, "kẹp đúng 0..1280 x 0..720");

        // 4. Kích thước 0 / chưa layout → không hợp lệ
        FreeformBounds.Box zero = FreeformBounds.compute(0, 0, 0, 0, 1.0f, 1.0f, 960, 1152, 4);
        ok(!zero.valid(), "view chưa đo (0x0) trả về invalid");

        // 5. Chuỗi trạng thái Cài đặt
        ok(FreeformBounds.statusSummary(true, true, false, 33).contains("sẵn sàng"), "trạng thái đã bật Freeform");
        ok(FreeformBounds.statusSummary(true, false, false, 33).contains("Tùy chọn nhà phát triển"), "gợi ý bật Freeform hệ thống");
        ok(FreeformBounds.statusSummary(false, true, true, 33).contains("Đang tắt"), "trạng thái khi người dùng tắt");
        ok(FreeformBounds.statusSummary(true, true, true, 22).contains("Android 7.0+"), "chặn dưới API 24");

        System.out.println("FreeformBoundsTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
