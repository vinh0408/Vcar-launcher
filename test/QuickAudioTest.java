import com.lamslab.launcher.QuickAudio;

/** Unit test cho QuickAudio (độ trễ chào, chế độ đi xe, thông báo nhanh & playlist phát nhanh). */
public class QuickAudioTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        ok(QuickAudio.delayIndex(0) == 0, "delay 0 -> idx 0");
        ok(QuickAudio.delayIndex(10) == 2, "delay 10 -> idx 2");
        ok(QuickAudio.normalizeDelaySec(99) == 5, "delay lạ rơi về mặc định 5 giây");

        ok(QuickAudio.normalizeRideMode(-1) == QuickAudio.RIDE_FAMILY, "rideMode âm về gia đình");
        ok(QuickAudio.rideModeSuffix(QuickAudio.RIDE_SOLO).length() == 0, "đi 1 mình không thêm câu gia đình");
        ok(QuickAudio.rideModeSuffix(QuickAudio.RIDE_FAMILY).contains("cả nhà"), "đi gia đình chúc cả nhà");
        ok(QuickAudio.rideModeSuffix(QuickAudio.RIDE_PASSENGER).contains("dây an toàn"), "chở khách nhắc dây an toàn");
        ok(QuickAudio.arriveReminder(QuickAudio.RIDE_FAMILY).contains("ghế sau"), "gia đình nhắc kiểm tra ghế sau");

        ok(QuickAudio.ANNOUNCEMENTS.length == 3, "có 3 nút thông báo nhanh");
        ok(QuickAudio.PLAYLISTS.length >= 5, "có ít nhất 5 playlist phát nhanh");
        ok(QuickAudio.PLAYLISTS[0].isRadio, "mục đầu phát nhanh là VOV Radio");

        System.out.println("QuickAudioTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
