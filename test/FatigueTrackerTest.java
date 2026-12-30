import com.lamslab.launcher.FatigueTracker;

/** Unit test cho FatigueTracker (3 trạng thái dừng: siêu ngắn / ngắn / nghỉ đủ & mốc cảnh báo). */
public class FatigueTrackerTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        FatigueTracker f = new FatigueTracker();
        long t = 1_000_000L;
        f.update(0f, t);
        ok(f.drivingMs() == 0 && f.stopState() == FatigueTracker.STOP_RESTED, "ban đầu đứng yên");

        // 1. Chạy 30 phút (1800s)
        for (int i = 0; i < 30; i++) { t += 60_000L; f.update(60f, t); }
        ok(f.drivingMs() == 30L * 60_000L, "chạy 30 phút");
        ok(f.stopState() == FatigueTracker.STOP_MOVING, "đang chạy");

        // 2. Dừng đèn đỏ 2 phút (< 3p): vẫn giữ phiên & cộng tiếp
        t += 60_000L; f.update(0f, t);
        t += 60_000L; f.update(0f, t);
        ok(f.stopState() == FatigueTracker.STOP_ULTRA_SHORT, "dừng 2 phút là siêu ngắn");
        ok(f.drivingMs() == 32L * 60_000L, "dừng siêu ngắn vẫn giữ đồng hồ");

        // 3. Dừng mua nước 5 phút (tổng dừng 7 phút, 3..15p): tạm ngưng đếm, nối tiếp khi chạy lại
        for (int i = 0; i < 5; i++) { t += 60_000L; f.update(0f, t); }
        ok(f.stopState() == FatigueTracker.STOP_SHORT, "dừng 7 phút là dừng ngắn");
        long savedBeforeMove = f.drivingMs();
        t += 60_000L; f.update(50f, t);
        ok(f.stopState() == FatigueTracker.STOP_MOVING, "chạy lại nối tiếp phiên");
        ok(f.drivingMs() == savedBeforeMove, "không cộng khoảng dừng ngắn vào thời gian lái");

        // 4. Chạy tiếp tới mốc 90 phút & 120 phút → bắn cảnh báo đúng 1 lần
        int fired90 = 0, fired120 = 0;
        for (int i = 0; i < 100; i++) {
            t += 60_000L;
            FatigueTracker.Tick tk = f.update(70f, t);
            if (tk.newAlertLevel == FatigueTracker.ALERT_90M) fired90++;
            if (tk.newAlertLevel == FatigueTracker.ALERT_120M) fired120++;
        }
        ok(fired90 == 1 && fired120 == 1, "cảnh báo 90p & 120p mỗi mốc chỉ bắn 1 lần");
        ok("2h12".equals(FatigueTracker.formatDuration(132L * 60_000L)), "định dạng 2h12");

        // 5. Nghỉ 15 phút → tự reset chuyến mới
        for (int i = 0; i < 16; i++) { t += 60_000L; f.update(0f, t); }
        ok(f.drivingMs() == 0L && f.stopState() == FatigueTracker.STOP_RESTED, "nghỉ >= 15 phút tự reset");

        // 6. Đổi tài xế reset thủ công
        t += 60_000L; f.update(60f, t);
        f.reset(t);
        ok(f.drivingMs() == 0L, "đổi tài xế reset về 0");

        System.out.println("FatigueTrackerTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
