package com.lamslab.launcher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Unit test cho VetcRoadParser và CompositeRoadSource (nguồn tốc độ & biển báo ưu tiên VETC -> OSM). */
public class VetcRoadTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    /** RoadSource giả lập cho OSM fallback. */
    private static final class StubRoadSource implements RoadSource {
        boolean enabled = true;
        boolean active = true;
        Snapshot snap = new Snapshot(50, "Đường Láng",
                Collections.singletonList(new RoadAlerts.Alert(RoadAlerts.RAILWAY, 400, 0)),
                null, false, false, 1000L);
        Runnable listener;

        @Override public String name() { return "OSM"; }
        @Override public boolean isEnabled() { return enabled; }
        @Override public void setEnabled(boolean e) { enabled = e; }
        @Override public boolean isActive(long nowMs) { return enabled && active; }
        @Override public Snapshot current() { return snap; }
        @Override public void onLocation(double lat, double lon, float bearing, float speedKmh, long nowMs) { }
        @Override public void setListener(Runnable onChange) { listener = onChange; }
        @Override public String statusText(long nowMs) { return "OSM OK"; }
        @Override public void close() { }
    }

    public static void main(String[] args) {
        // 1. Nhận diện package VETC
        ok(VetcRoadParser.isVetcPackage("com.vetc.customer"), "nhận diện com.vetc.customer");
        ok(VetcRoadParser.isVetcPackage("vn.vetc.app"), "nhận diện vn.vetc.app");
        ok(!VetcRoadParser.isVetcPackage("com.google.android.apps.maps"), "không nhận nhầm Google Maps");

        // 2. Bỏ qua thông báo trừ tiền / số dư ETC (không nhầm sang biển tốc độ)
        RoadSource.Snapshot moneySnap = VetcRoadParser.parseNotification(
                "com.vetc.customer", "VETC thông báo", "Quý khách vừa trừ 50.000đ tại trạm Pháp Vân. Số dư còn 250.000đ", "", 1000L);
        ok(moneySnap == null, "bỏ qua thông báo giao dịch tiền VETC");

        // 3. Đọc thông báo cảnh báo tốc độ + camera + khu dân cư từ VETC
        RoadSource.Snapshot n1 = VetcRoadParser.parseNotification(
                "com.vetc.customer", "Cảnh báo tốc độ VETC",
                "Giới hạn 80 km/h · Phía trước có camera phạt nguội 300m · Khu đông dân cư", "", 2000L);
        ok(n1 != null && n1.speedLimit == 80, "đọc đúng giới hạn 80 km/h từ thông báo");
        ok(n1 != null && n1.resIn, "nhận diện khu đông dân cư");
        ok(n1 != null && n1.upcoming.size() >= 2, "trích xuất camera + khu dân cư từ thông báo");
        boolean hasCam = false;
        if (n1 != null) for (RoadAlerts.Alert a : n1.upcoming) if (a.type == RoadAlerts.CAM_PENALTY && a.dist == 300) hasCam = true;
        ok(hasCam, "nhận đúng camera phạt nguội cách 300m");

        // 4. Đọc giao diện màn hình Cảnh báo tốc độ VETC (đúng theo ảnh thực tế của VETC)
        List<String> vetcScreenTokens = Arrays.asList(
                "Cảnh báo tốc độ",
                "Giới hạn", "80",
                "Tốc độ hiện tại", "89", "km/h",
                "Bạn đang vượt quá tốc độ. Vui lòng giảm tốc độ, tốc độ tối đa 80km/h",
                "100", "100m",
                "60", "150m",
                "Cấm vượt", "200m",
                "Trạm thu phí", "1,4km"
        );
        RoadSource.Snapshot w1 = VetcRoadParser.parseWindowTokens(vetcScreenTokens, 3000L);
        ok(w1 != null && w1.speedLimit == 80, "đọc đúng giới hạn 80 (không nhầm tốc độ hiện tại 89)");
        ok(w1 != null && w1.noPass, "nhận diện đoạn cấm vượt");
        ok(w1 != null && w1.upcoming.size() == 4, "trích xuất đủ 4 biển phía trước (100@100m, 60@150m, cấm vượt@200m, trạm thu phí@1400m)");
        boolean has100 = false, has60 = false, hasToll = false;
        if (w1 != null) {
            for (RoadAlerts.Alert a : w1.upcoming) {
                if (a.type == RoadAlerts.SPEED && a.limit == 100 && a.dist == 100) has100 = true;
                if (a.type == RoadAlerts.SPEED && a.limit == 60 && a.dist == 150) has60 = true;
                if (a.type == RoadAlerts.TOLL && a.dist == 1400) hasToll = true;
            }
        }
        ok(has100 && has60 && hasToll, "đúng loại biển và khoảng cách (100m, 150m, 1,4km)");

        // 5. Đọc bong bóng nổi thu gọn của VETC (chỉ 2-3 token)
        RoadSource.Snapshot bubble = VetcRoadParser.parseWindowTokens(Arrays.asList("60", "km/h"), 4000L);
        ok(bubble != null && bubble.speedLimit == 60, "đọc đúng bong bóng nổi thu gọn 60 km/h");

        // 6. Không nhận nhầm màn hình ví VETC (số dư / nạp tiền)
        RoadSource.Snapshot wallet = VetcRoadParser.parseWindowTokens(Arrays.asList("Ví VETC", "Số dư", "500.000 đ", "Nạp tiền"), 4500L);
        ok(wallet == null, "không đọc nhầm màn hình ví VETC");

        // 7. CompositeRoadSource: ưu tiên VETC + giữ tên đường OSM + hết hạn tự rơi về OSM
        StubRoadSource osm = new StubRoadSource();
        CompositeRoadSource comp = new CompositeRoadSource(osm, true);
        ok("OSM".equals(comp.name()), "khi VETC chưa có dữ liệu trả về tên OSM");
        ok(comp.current().speedLimit == 50 && "Đường Láng".equals(comp.current().roadName), "fallback dùng dữ liệu OSM");

        comp.pushVetcSnapshot(w1, "Bong bóng nổi", 10000L);
        ok(comp.isVetcActive(15000L), "VETC đang tươi trong vòng 30 giây");
        ok("VETC".equals(comp.name()), "đổi nhãn nguồn sang VETC khi VETC đang hoạt động");
        RoadSource.Snapshot merged = comp.currentAt(15000L);
        ok(merged.speedLimit == 80, "ưu tiên tốc độ giới hạn 80 của VETC thay cho 50 của OSM");
        ok("Đường Láng".equals(merged.roadName), "vẫn giữ tên đường từ OSM khi VETC không có tên đường");
        ok(merged.upcoming.size() == 4, "dùng danh sách biển sắp tới từ VETC");

        // Quá 30 giây -> hết hạn VETC, tự rơi về OSM
        ok(!comp.isVetcActive(45000L), "sau 30 giây không cập nhật thì VETC hết hạn");
        comp.onLocation(21.0, 105.8, 0f, 40f, 45000L);
        ok("OSM".equals(comp.name()), "sau khi VETC hết hạn tự quay lại nhãn OSM");
        ok(comp.currentAt(45000L).speedLimit == 50, "sau khi VETC hết hạn tự dùng lại tốc độ OSM");

        // Tắt chế độ VETC
        comp.pushVetcSnapshot(w1, "Thông báo", 50000L);
        comp.setVetcEnabled(false);
        ok(!comp.isVetcActive(51000L) && "OSM".equals(comp.name()), "tắt VETC trả ngay về OSM");

        // 8. Hỗ trợ Vietmap (Live / S2) dạng tuỳ chọn (mặc định tắt), bỏ Vietmap S1
        ok(VetcRoadParser.isVietmapPackage("vn.vietmap.live"), "nhận diện Vietmap Live");
        ok(VetcRoadParser.isVietmapPackage("com.vietmap.s2"), "nhận diện Vietmap S2");
        ok(!VetcRoadParser.isVietmapPackage("vn.vietmap.s1"), "không nhận Vietmap S1");
        ok(!VetcRoadParser.isVietmapPackage("com.vietmap.vietmaps1"), "không nhận com.vietmap.vietmaps1");
        ok("Vietmap".equals(VetcRoadParser.sourceLabelForPackage("vn.vietmap.live")), "nhãn nguồn Vietmap");
        ok("VETC".equals(VetcRoadParser.sourceLabelForPackage("com.vetc.customer")), "nhãn nguồn VETC");

        RoadSource.Snapshot vmNotif = VetcRoadParser.parseNotification(
                "vn.vietmap.live", "VIETMAP Live", "Tốc độ tối đa 60 km/h · Camera đèn đỏ phía trước 250m", "", 60000L);
        ok(vmNotif != null && vmNotif.speedLimit == 60, "đọc giới hạn 60 km/h từ Vietmap Live");
        ok(vmNotif != null && !vmNotif.upcoming.isEmpty() && vmNotif.upcoming.get(0).dist == 250, "đọc camera đèn đỏ 250m từ Vietmap Live");

        // Mặc định vietmapAllowed=false -> bỏ qua tín hiệu Vietmap dù nguồn tổng đang bật
        comp.configureExternal(true, true, false, false);
        comp.pushExternalSnapshot("Vietmap", vmNotif, "Bong bóng nổi", 61000L);
        ok(!comp.isExternalActive(62000L) && "OSM".equals(comp.name()), "mặc định tắt Vietmap sẽ bỏ qua tín hiệu Vietmap");

        // Khi người dùng chủ động bật tuỳ chọn Vietmap -> nhận tín hiệu và đổi nhãn thành Vietmap
        comp.configureExternal(true, true, true, false);
        comp.pushExternalSnapshot("Vietmap", vmNotif, "Bong bóng nổi", 63000L);
        ok(comp.isExternalActive(64000L) && "Vietmap".equals(comp.name()), "khi bật tuỳ chọn Vietmap sẽ đổi nhãn nguồn sang Vietmap");
        ok(comp.currentAt(64000L).speedLimit == 60 && "Đường Láng".equals(comp.currentAt(64000L).roadName), "Vietmap ưu tiên tốc độ 60 và giữ tên đường OSM");

        // 9. Hỗ trợ Cốc Cốc Maps (vn.tasco.app_tasco_maps) dạng tuỳ chọn (mặc định tắt)
        ok(VetcRoadParser.isCocCocMapsPackage("vn.tasco.app_tasco_maps"), "nhận diện Cốc Cốc Maps");
        ok(!VetcRoadParser.isCocCocMapsPackage("com.coccoc.trinhduyet"), "không nhận nhầm trình duyệt Cốc Cốc");
        ok(VetcRoadParser.isSupportedExternalPackage("vn.tasco.app_tasco_maps"), "Cốc Cốc Maps là nguồn ngoài hợp lệ");
        ok("Cốc Cốc Maps".equals(VetcRoadParser.sourceLabelForPackage("vn.tasco.app_tasco_maps")), "nhãn nguồn Cốc Cốc Maps");

        RoadSource.Snapshot ccNotif = VetcRoadParser.parseNotification(
                "vn.tasco.app_tasco_maps", "Cốc Cốc Maps", "Giới hạn 70 km/h · Phía trước có camera phạt nguội 350m", "", 70000L);
        ok(ccNotif != null && ccNotif.speedLimit == 70, "đọc giới hạn 70 km/h từ Cốc Cốc Maps");
        ok(ccNotif != null && !ccNotif.upcoming.isEmpty() && ccNotif.upcoming.get(0).dist == 350, "đọc camera phạt nguội 350m từ Cốc Cốc Maps");

        comp.configureExternal(true, true, false, false);
        comp.pushExternalSnapshot("Cốc Cốc Maps", ccNotif, "Thông báo", 71000L);
        ok(!comp.isExternalActive(72000L) && "OSM".equals(comp.name()), "mặc định tắt Cốc Cốc Maps sẽ bỏ qua tín hiệu");

        comp.configureExternal(true, true, false, true);
        comp.pushExternalSnapshot("Cốc Cốc Maps", ccNotif, "Thông báo", 73000L);
        ok(comp.isExternalActive(74000L) && "Cốc Cốc Maps".equals(comp.name()), "khi bật tuỳ chọn Cốc Cốc Maps sẽ đổi nhãn nguồn sang Cốc Cốc Maps");
        ok(comp.currentAt(74000L).speedLimit == 70 && "Đường Láng".equals(comp.currentAt(74000L).roadName), "Cốc Cốc Maps ưu tiên tốc độ 70 và giữ tên đường OSM");

        // 9b. Bong bóng nổi thực tế của Vietmap Live: [0, km/h, 50] và [40, km/h, 50] (không nhầm tốc độ xe 40 thành giới hạn 50)
        RoadSource.Snapshot vmBub1 = VetcRoadParser.parseWindowTokens(Arrays.asList("0", "km/h", "50"), 75000L);
        ok(vmBub1 != null && vmBub1.speedLimit == 50, "đọc bong bóng Vietmap Live [0, km/h, 50] -> 50");
        RoadSource.Snapshot vmBub2 = VetcRoadParser.parseWindowTokens(Arrays.asList("40", "km/h", "50"), 75500L);
        ok(vmBub2 != null && vmBub2.speedLimit == 50, "đọc bong bóng Vietmap Live [40, km/h, 50] -> ưu tiên giới hạn 50 thay vì tốc độ xe 40");
        RoadSource.Snapshot vmBub3 = VetcRoadParser.parseWindowTokens(Arrays.asList("VIETMAP", "0 km/h", "50", "Đường số 14", "Camera", "300m"), 76000L);
        ok(vmBub3 != null && vmBub3.speedLimit == 50 && !vmBub3.upcoming.isEmpty(), "đọc bong bóng Vietmap Live nhiều token (6 mục)");

        // Chuẩn hoá tuỳ chọn tự chạy ngầm khi nổ máy
        ok(CompositeRoadSource.normalizeAutostart(99) == CompositeRoadSource.AUTOSTART_OFF, "giá trị lạ về Tắt");
        ok(CompositeRoadSource.normalizeAutostart(CompositeRoadSource.AUTOSTART_VIETMAP) == CompositeRoadSource.AUTOSTART_VIETMAP, "giữ tuỳ chọn Vietmap");
        ok(CompositeRoadSource.normalizeAutostart(CompositeRoadSource.AUTOSTART_COCCOC) == CompositeRoadSource.AUTOSTART_COCCOC, "giữ tuỳ chọn Cốc Cốc Maps");
        ok(CompositeRoadSource.normalizeAutostart(CompositeRoadSource.AUTOSTART_WAZE) == CompositeRoadSource.AUTOSTART_WAZE, "giữ tuỳ chọn Waze Mod");
        ok(CompositeRoadSource.AUTOSTART_LABELS.length == 5 && "Waze Mod".equals(CompositeRoadSource.AUTOSTART_LABELS[4]), "nhãn thứ 5 là Waze Mod");

        System.out.println("VetcRoadTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
