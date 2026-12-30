import com.lamslab.launcher.EtcTracker;
import java.util.List;

/** Unit test cho EtcTracker (phân tích thông báo VETC / ePass, định dạng tiền & lịch sử). */
public class EtcTrackerTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        // 1. Parse thông báo trừ tiền qua trạm VETC
        EtcTracker.Event e1 = EtcTracker.parseNotification("com.vetc.customer",
                "VETC thông báo", "Xe 30A-12345 qua trạm Pháp Vân -35.000đ. Số dư còn lại: 465.000đ", 1000L);
        ok(e1 != null, "parse thông báo VETC thành công");
        ok("VETC".equals(e1.provider), "nhận đúng VETC");
        ok(e1.deltaVnd == -35000L, "trừ phí -35000, got " + e1.deltaVnd);
        ok(e1.balanceVnd == 465000L, "số dư 465000, got " + e1.balanceVnd);
        ok(e1.note.contains("Pháp Vân"), "trích tên trạm: " + e1.note);

        // 2. Parse thông báo nạp tiền ePass
        EtcTracker.Event e2 = EtcTracker.parseNotification("com.viettel.etc.epass",
                "ePass", "Nạp tiền thành công +500.000 VND. So du: 620.000 VND", 2000L);
        ok(e2 != null && "ePass".equals(e2.provider), "nhận đúng ePass");
        ok(e2.deltaVnd == 500000L, "nạp tiền +500000, got " + e2.deltaVnd);
        ok(e2.balanceVnd == 620000L, "số dư 620000");

        // 3. Bỏ qua thông báo không liên quan
        ok(EtcTracker.parseNotification("com.zing.zalo", "Tin nhắn", "Chào bạn", 3000L) == null, "bỏ qua Zalo");
        ok(EtcTracker.parseNotification("com.vetc.customer", "Khuyến mãi", "Chúc mừng năm mới", 3000L) == null, "bỏ qua thông báo không có số tiền");

        // 4. Định dạng tiền & cảnh báo số dư thấp
        ok("350k".equals(EtcTracker.formatCompact(350000L)), "350k");
        ok("1,25tr".equals(EtcTracker.formatCompact(1250000L)), "1,25tr");
        ok("2tr".equals(EtcTracker.formatCompact(2000000L)), "2tr");
        ok("465.000đ".equals(EtcTracker.formatFull(465000L)), "465.000đ");
        ok(EtcTracker.isLow(150000L, 200000L), "150k < 200k là thấp");
        ok(!EtcTracker.isLow(250000L, 200000L), "250k >= 200k không thấp");
        ok(!EtcTracker.isLow(-1L, 200000L), "chưa có dữ liệu không báo thấp");

        // 5. Lịch sử tối đa MAX_HISTORY & nextBalance fallback delta
        String hist = EtcTracker.appendHistory("", e1);
        hist = EtcTracker.appendHistory(hist, e2);
        List<EtcTracker.Event> list = EtcTracker.parseHistory(hist);
        ok(list.size() == 2 && "ePass".equals(list.get(0).provider) && "VETC".equals(list.get(1).provider), "lịch sử mới nhất lên đầu");

        EtcTracker.Event onlyDelta = new EtcTracker.Event("VETC", -1L, -45000L, "Qua trạm", 4000L);
        ok(EtcTracker.nextBalance(500000L, onlyDelta) == 455000L, "trừ delta khi thông báo không ghi số dư");

        System.out.println("EtcTrackerTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
