import com.lamslab.launcher.VoiceRouter;

/** Unit test cho VoiceRouter (bộ lệnh giọng nói tiếng Việt tức thì không cần API key). */
public class VoiceRouterTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        check("tang am luong".equals(VoiceRouter.normalize("Tăng âm lượng!")), "normalize strips accents");
        check("che do lai".equals(VoiceRouter.normalize("Chế độ Lái")), "normalize handles đ");

        VoiceRouter.Match m = VoiceRouter.route("Tăng âm lượng lên giúp anh");
        check(m != null && m.action == VoiceRouter.ACT_VOL_UP, "volume up");

        m = VoiceRouter.route("Giảm âm lượng nhỏ xuống");
        check(m != null && m.action == VoiceRouter.ACT_VOL_DOWN, "volume down");

        m = VoiceRouter.route("Tắt tiếng");
        check(m != null && m.action == VoiceRouter.ACT_VOL_MUTE, "mute");

        m = VoiceRouter.route("Mở kênh VTV3");
        check(m != null && m.action == VoiceRouter.ACT_TV_CHANNEL && "VTV3".equals(m.arg), "open VTV3");

        m = VoiceRouter.route("Mở VOV giao thông Hà Nội");
        check(m != null && m.action == VoiceRouter.ACT_RADIO && "hanoi".equals(m.arg), "open VOV Hanoi");

        m = VoiceRouter.route("Bật chế độ lái");
        check(m != null && m.action == VoiceRouter.ACT_DRIVE_MODE, "drive mode");

        m = VoiceRouter.route("Về trang chủ");
        check(m != null && m.action == VoiceRouter.ACT_HOME_MODE, "home mode");

        m = VoiceRouter.route("Mở camera hành trình 70mai");
        check(m != null && m.action == VoiceRouter.ACT_CAMERA, "open dashcam");

        m = VoiceRouter.route("Xem thông số xe OBD");
        check(m != null && m.action == VoiceRouter.ACT_CAR_INFO, "open car OBD info");

        m = VoiceRouter.route("Mở trung tâm điều khiển");
        check(m != null && m.action == VoiceRouter.ACT_CONTROL_CENTER, "open control center");

        m = VoiceRouter.route("Chuyển sang giao diện tối");
        check(m != null && m.action == VoiceRouter.ACT_THEME_DARK, "dark theme");

        m = VoiceRouter.route("Chuyển sang chế độ ngày");
        check(m != null && m.action == VoiceRouter.ACT_THEME_LIGHT, "light theme");

        m = VoiceRouter.route("Mở cụm ứng dụng");
        check(m != null && m.action == VoiceRouter.ACT_APP_PAIRS, "open app pairs");

        // v2.7.0 Lạc Việt integration commands
        m = VoiceRouter.route("Kiểm tra số dư VETC");
        check(m != null && m.action == VoiceRouter.ACT_ETC_STATUS, "vetc status");

        m = VoiceRouter.route("Đổi tài xế giúp anh");
        check(m != null && m.action == VoiceRouter.ACT_SWAP_DRIVER, "swap driver");

        m = VoiceRouter.route("Tìm trạm dừng nghỉ gần nhất");
        check(m != null && m.action == VoiceRouter.ACT_FIND_REST, "find rest stop");

        m = VoiceRouter.route("Tìm cây xăng");
        check(m != null && m.action == VoiceRouter.ACT_FIND_GAS, "find gas station");

        m = VoiceRouter.route("Bật chế độ tập trung ban đêm");
        check(m != null && m.action == VoiceRouter.ACT_FOCUS_MODE, "focus mode");

        m = VoiceRouter.route("Dẫn đường về nhà ngoại");
        check(m != null && m.action == VoiceRouter.ACT_SAVED_PLACE && "maternal".equals(m.arg), "saved place maternal");

        m = VoiceRouter.route("Mở nhạc thiếu nhi cho bé");
        check(m != null && m.action == VoiceRouter.ACT_QUICK_PLAY && "kids".equals(m.arg), "quick playlist kids");

        m = VoiceRouter.route("Bật cảnh báo tốc độ VETC");
        check(m != null && m.action == VoiceRouter.ACT_VETC_SPEED, "vetc speed alert");

        m = VoiceRouter.route("Mở Cốc Cốc Maps");
        check(m != null && m.action == VoiceRouter.ACT_COCCOC_MAPS, "open coc coc maps");

        m = VoiceRouter.route("Bật bản đồ cốc cốc");
        check(m != null && m.action == VoiceRouter.ACT_COCCOC_MAPS, "open ban do coc coc");

        m = VoiceRouter.route("Mở kho giao diện");
        check(m != null && m.action == VoiceRouter.ACT_THEME_GALLERY, "open theme gallery");

        m = VoiceRouter.route("Đổi theme giúp anh");
        check(m != null && m.action == VoiceRouter.ACT_THEME_GALLERY, "switch theme gallery");

        // Open-ended question should return null to fall through to Gemini
        check(VoiceRouter.route("Thời tiết Đà Lạt cuối tuần này thế nào?") == null, "open question falls through");

        System.out.println("VoiceRouterTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
