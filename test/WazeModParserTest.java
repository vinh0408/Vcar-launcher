package com.lamslab.launcher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Unit test cho WazeModParser và tích hợp nguồn Waze Mod Data API trong CompositeRoadSource. */
public class WazeModParserTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    private static final class StubOsm implements RoadSource {
        Snapshot snap = new Snapshot(50, "Đường Láng",
                Collections.<RoadAlerts.Alert>emptyList(), null, false, false, 1000L);
        @Override public String name() { return "OSM"; }
        @Override public boolean isEnabled() { return true; }
        @Override public void setEnabled(boolean e) { }
        @Override public boolean isActive(long nowMs) { return true; }
        @Override public Snapshot current() { return snap; }
        @Override public void onLocation(double lat, double lon, float bearing, float speedKmh, long nowMs) { }
        @Override public void setListener(Runnable onChange) { }
        @Override public String statusText(long nowMs) { return "OSM OK"; }
        @Override public void close() { }
    }

    public static void main(String[] args) {
        // 1. Nhận diện các gói Waze Mod VN
        ok(WazeModParser.isKnownWazeModPackage("com.waze"), "nhận diện com.waze");
        ok(WazeModParser.isKnownWazeModPackage("com.chisadin.wazemod"), "nhận diện com.chisadin.wazemod");
        ok(WazeModParser.isKnownWazeModPackage("com.chisadin.linhtinh"), "nhận diện com.chisadin.linhtinh");
        ok(WazeModParser.isKnownWazeModPackage("com.chisadin.rewzmap"), "nhận diện com.chisadin.rewzmap");
        ok(!WazeModParser.isKnownWazeModPackage("com.google.android.apps.maps"), "không nhận nhầm Google Maps");

        // 2. Chuẩn hoá giới hạn tốc độ
        ok(WazeModParser.sanitizeLimit(80) == 80, "giữ giới hạn 80 km/h");
        ok(WazeModParser.sanitizeLimit(5) == 0, "loại giá trị < 10");
        ok(WazeModParser.sanitizeLimit(220) == 0, "loại giá trị > 160");

        // 3. Ánh xạ đầy đủ các mã cảnh báo HLP/1 -> RoadAlerts
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_CAMERA_SPEED) == RoadAlerts.CAM_SPEED, "camera tốc độ");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_CAMERA_REDLIGHT) == RoadAlerts.CAM_TRAFFIC, "camera đèn đỏ");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_CAMERA_PHONE) == RoadAlerts.CAM_AI, "camera AI điện thoại");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_CAMERA_SEATBELT) == RoadAlerts.CAM_AI, "camera AI dây an toàn");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_POLICE) == RoadAlerts.CHECKPOINT, "công an / điểm kiểm tra");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_SPEED_DROP) == RoadAlerts.SPEED, "biển giới hạn sắp tới");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_NO_PASSING) == RoadAlerts.NO_PASS, "cấm vượt");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_END_NO_PASSING) == RoadAlerts.END_NO_PASS, "hết cấm vượt");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_RAILWAY) == RoadAlerts.RAILWAY, "đường sắt");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_TOLL_BOOTH) == RoadAlerts.TOLL, "trạm thu phí");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_RESIDENTIAL_START) == RoadAlerts.RES_IN, "vào khu dân cư");
        ok(WazeModParser.mapAlertType(WazeModParser.TYPE_RESIDENTIAL_END) == RoadAlerts.RES_OUT, "ra khu dân cư");

        // 4. Dựng Snapshot từ Waze Mod: lọc biển trùng giới hạn hiện tại, lọc quá 2km, kích hoạt cờ noPass/resIn khi <= 80m
        List<WazeModParser.RawAlert> raw = Arrays.asList(
                new WazeModParser.RawAlert(WazeModParser.TYPE_TOLL_BOOTH, 1200, 0),
                new WazeModParser.RawAlert(WazeModParser.TYPE_CAMERA_SPEED, 350, 0),
                new WazeModParser.RawAlert(WazeModParser.TYPE_SPEED_DROP, 200, 60),
                new WazeModParser.RawAlert(WazeModParser.TYPE_SPEED_DROP, 180, 80), // trùng giới hạn 80 hiện tại -> bỏ
                new WazeModParser.RawAlert(WazeModParser.TYPE_NO_PASSING, 50, 0),   // <= 80m -> bật noPass
                new WazeModParser.RawAlert(WazeModParser.TYPE_RESIDENTIAL_START, 60, 0), // <= 80m -> bật resIn
                new WazeModParser.RawAlert(WazeModParser.TYPE_RAILWAY, 2500, 0)     // > 2000m -> bỏ
        );
        RoadSource.Snapshot s1 = WazeModParser.buildSnapshot(80, "Cao tốc Pháp Vân - Cầu Giẽ", raw, false, 10000L);
        ok(s1.speedLimit == 80, "tốc độ giới hạn 80");
        ok("Cao tốc Pháp Vân - Cầu Giẽ".equals(s1.roadName), "lấy đúng tên đường từ Waze Mod");
        ok(s1.noPass, "kích hoạt cờ cấm vượt khi khoảng cách <= 80m");
        ok(s1.resIn, "kích hoạt cờ khu đông dân cư khi khoảng cách <= 80m");
        ok(s1.upcoming.size() == 5, "lọc bỏ biển quá 2km và biển trùng 80 -> còn 5 biển");
        ok(s1.upcoming.get(0).type == RoadAlerts.NO_PASS && s1.upcoming.get(0).dist == 50, "sắp xếp gần nhất trước");
        ok(s1.upcoming.get(2).type == RoadAlerts.SPEED && s1.upcoming.get(2).limit == 60, "biển giảm tốc sắp tới 60@200m");
        ok(s1.upcoming.get(3).type == RoadAlerts.CAM_SPEED && s1.upcoming.get(3).dist == 350, "camera tốc độ 350m");

        // 5. Khu vực đo tốc độ trung bình (avg_zone=true) tự thêm nhắc camera tốc độ khi chưa có camera
        RoadSource.Snapshot sAvg = WazeModParser.buildSnapshot(100, "", Collections.<WazeModParser.RawAlert>emptyList(), true, 11000L);
        ok(sAvg.upcoming.size() == 1 && sAvg.upcoming.get(0).type == RoadAlerts.CAM_SPEED && sAvg.upcoming.get(0).limit == 100,
                "avg_zone thêm nhắc camera tốc độ trung bình 100 km/h");

        // 6. CompositeRoadSource tích hợp Waze Mod dạng authoritative (qua camera rồi là xoá ngay cảnh báo cũ)
        StubOsm osm = new StubOsm();
        CompositeRoadSource comp = new CompositeRoadSource(osm, true);

        // Mặc định wazeAllowed = false -> bỏ qua
        comp.pushExternalSnapshot(WazeModParser.SOURCE_NAME, s1, "Data API · chạy ngầm", 12000L);
        ok(!comp.isExternalActive(12500L) && "OSM".equals(comp.name()), "mặc định tắt Waze Mod sẽ bỏ qua tín hiệu");

        // Bật Waze Mod -> nhận ngay tốc độ + tên đường + cảnh báo
        comp.configureExternal(true, true, false, false, true);
        ok(comp.isWazeEnabled(), "isWazeEnabled() = true sau khi bật");
        comp.pushExternalSnapshot(WazeModParser.SOURCE_NAME, s1, "Data API · chạy ngầm", 13000L);
        ok(comp.isExternalActive(13500L) && "Waze Mod".equals(comp.name()), "nhãn nguồn chuyển thành Waze Mod");
        RoadSource.Snapshot cur = comp.currentAt(13500L);
        ok(cur.speedLimit == 80 && "Cao tốc Pháp Vân - Cầu Giẽ".equals(cur.roadName), "ưu tiên giới hạn & tên đường Waze Mod");
        ok(cur.upcoming.size() == 5, "hiện 5 biển báo sắp tới từ Waze Mod");

        // Đi qua hết camera: Waze Mod bắn snapshot mới với alerts rỗng -> xoá ngay cảnh báo cũ (không kẹt 30s!)
        RoadSource.Snapshot sPassed = WazeModParser.buildSnapshot(80, "", Collections.<WazeModParser.RawAlert>emptyList(), false, 15000L);
        comp.pushExternalSnapshot(WazeModParser.SOURCE_NAME, sPassed, "Data API · chạy ngầm", 15000L);
        RoadSource.Snapshot cur2 = comp.currentAt(15500L);
        ok(cur2.speedLimit == 80 && cur2.upcoming.isEmpty(), "qua camera rồi xoá ngay cảnh báo cũ trên Waze Mod");
        ok("Đường Láng".equals(cur2.roadName), "khi Waze Mod không gửi tên đường thì giữ tên đường OSM");

        // Waze Mod gửi snapshot hoàn toàn trống (mất dữ liệu đường) -> rơi về OSM ngay
        RoadSource.Snapshot sEmpty = WazeModParser.buildSnapshot(0, "", Collections.<WazeModParser.RawAlert>emptyList(), false, 16000L);
        ok(!WazeModParser.hasActionableData(sEmpty), "snapshot trống không có actionable data");
        comp.pushExternalSnapshot(WazeModParser.SOURCE_NAME, sEmpty, "Data API", 16000L);
        ok(!comp.isExternalActive(16500L) && "OSM".equals(comp.name()), "snapshot trống từ Waze Mod tự rơi về OSM");

        // 7. Nhãn trạng thái BackgroundSession v2
        ok("Đang chạy ngầm".equals(WazeModParser.startupStateLabel("running")), "nhãn running");
        ok("Cần cấp quyền chạy ngầm".equals(WazeModParser.startupStateLabel("consent_required")), "nhãn consent_required");

        System.out.println("WazeModParserTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
