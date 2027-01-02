package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Chuyển đổi dữ liệu từ Waze Mod Data API (com.wazemod.api, V14+) sang {@link RoadSource.Snapshot}.
 * Thuần Java (không import Android) để unit test trực tiếp qua test/WazeModParserTest.java.
 */
public final class WazeModParser {
    public static final String SOURCE_NAME = "Waze Mod";
    public static final String ACTION_BIND = "com.wazemod.api.action.BIND";
    public static final String ACTION_REQUEST_ACCESS = "com.wazemod.api.action.REQUEST_ACCESS";
    public static final String EXTRA_BACKGROUND_SESSION = "com.wazemod.api.extra.BACKGROUND_SESSION";
    public static final String DATA_DESCRIPTOR = "com.wazemod.api.IWazeModData";
    public static final String LISTENER_DESCRIPTOR = "com.wazemod.api.IWazeModListener";

    /** Các gói Waze Mod VN hỗ trợ com.wazemod.api (theo thứ tự ưu tiên chuẩn). */
    public static final String[] WAZE_MOD_PACKAGES = {
            "com.waze",
            "com.chisadin.wazemod",
            "com.chisadin.linhtinh",
            "com.chisadin.rewzmap"
    };

    /** Tầm hiển thị tối đa cho cảnh báo từ Waze Mod (2 km, khớp WazeData.LIST_HORIZON_METERS). */
    public static final int MAX_ALERT_DIST_M = 2000;
    /** Khoảng cách kích hoạt cờ đang trong đoạn cấm vượt / khu dân cư (m). */
    public static final int ACTIVE_ZONE_DIST_M = 80;

    // Mã loại cảnh báo HLP/1 từ Waze Mod Data API (HudAlertCodec)
    public static final int TYPE_POLICE = 1;
    public static final int TYPE_CAMERA_SPEED = 2;
    public static final int TYPE_CAMERA_REDLIGHT = 3;
    public static final int TYPE_HAZARD = 4;
    public static final int TYPE_ACCIDENT = 5;
    public static final int TYPE_TRAFFIC_JAM = 6;
    public static final int TYPE_ROAD_CLOSED = 7;
    public static final int TYPE_SPEED_DROP = 8;
    public static final int TYPE_NO_PASSING = 9;
    public static final int TYPE_END_NO_PASSING = 10;
    public static final int TYPE_RAILWAY = 11;
    public static final int TYPE_TOLL_BOOTH = 12;
    public static final int TYPE_STOPPED_VEHICLE = 13;
    public static final int TYPE_CONSTRUCTION = 14;
    public static final int TYPE_POTHOLE = 15;
    public static final int TYPE_WEATHER = 16;
    public static final int TYPE_BLOCKED_LANE = 17;
    public static final int TYPE_DANGEROUS_ROAD = 18;
    public static final int TYPE_EXPRESSWAY_REST_STOP = 20;
    public static final int TYPE_REST_STOP = 21;
    public static final int TYPE_RESIDENTIAL_START = 23;
    public static final int TYPE_RESIDENTIAL_END = 24;
    public static final int TYPE_NO_CAR = 26;
    public static final int TYPE_NO_LEFT_TURN = 28;
    public static final int TYPE_NO_RIGHT_TURN = 29;
    public static final int TYPE_NO_U_TURN = 30;
    public static final int TYPE_MANDATORY_STRAIGHT = 32;
    public static final int TYPE_MANDATORY_RIGHT = 33;
    public static final int TYPE_MANDATORY_LEFT = 34;
    public static final int TYPE_PROHIBITED_ROAD = 38;
    public static final int TYPE_CAMERA_PHONE = 40;
    public static final int TYPE_CAMERA_DUMMY = 41;
    public static final int TYPE_CAMERA_SEATBELT = 42;
    public static final int TYPE_CAMERA_DISTANCE = 43;
    public static final int TYPE_CAMERA_BUS_LANE = 44;
    public static final int TYPE_CAMERA_NOISE = 45;
    public static final int TYPE_CAMERA_STOP_SIGN = 46;
    public static final int TYPE_SCHOOL_ZONE = 57;
    public static final int TYPE_NO_STRAIGHT_AND_RIGHT = 65;
    public static final int TYPE_NO_LEFT_AND_U_TURN = 66;
    public static final int TYPE_NO_STRAIGHT_AND_LEFT = 67;
    public static final int TYPE_NO_LEFT_AND_RIGHT = 68;
    public static final int TYPE_CAR_NO_LEFT_AND_U_TURN = 69;
    public static final int TYPE_CAR_NO_RIGHT_AND_U_TURN = 70;
    public static final int TYPE_NO_RIGHT_AND_U_TURN = 71;
    public static final int TYPE_CAR_NO_LEFT_TURN = 72;
    public static final int TYPE_CAR_NO_RIGHT_TURN = 73;
    public static final int TYPE_CAR_NO_U_TURN = 74;
    public static final int TYPE_TRAFFIC_LIGHT = 75;

    /** Bản ghi cảnh báo thô rút ra từ mảng Bundle "alerts" của Waze Mod. */
    public static final class RawAlert {
        public final int type;
        public final int distanceM;
        public final int value;

        public RawAlert(int type, int distanceM, int value) {
            this.type = type;
            this.distanceM = distanceM;
            this.value = value;
        }
    }

    private WazeModParser() { }

    public static boolean isKnownWazeModPackage(String pkg) {
        if (pkg == null) return false;
        for (String p : WAZE_MOD_PACKAGES) {
            if (p.equals(pkg)) return true;
        }
        return false;
    }

    /** Chuẩn hoá tốc độ giới hạn từ Waze Mod (10..160 km/h; ngoài khoảng coi như 0). */
    public static int sanitizeLimit(int rawLimit) {
        return rawLimit >= 10 && rawLimit <= 160 ? rawLimit : 0;
    }

    /** Ánh xạ mã cảnh báo HLP/1 của Waze Mod sang mã biển báo {@link RoadAlerts}. */
    public static int mapAlertType(int wazeType) {
        switch (wazeType) {
            case TYPE_CAMERA_SPEED:
                return RoadAlerts.CAM_SPEED;
            case TYPE_CAMERA_REDLIGHT:
                return RoadAlerts.CAM_TRAFFIC;
            case TYPE_CAMERA_DUMMY:
                return RoadAlerts.CAM_PENALTY;
            case TYPE_CAMERA_PHONE:
            case TYPE_CAMERA_SEATBELT:
            case TYPE_CAMERA_DISTANCE:
            case TYPE_CAMERA_BUS_LANE:
            case TYPE_CAMERA_NOISE:
            case TYPE_CAMERA_STOP_SIGN:
                return RoadAlerts.CAM_AI;
            case TYPE_POLICE:
                return RoadAlerts.CHECKPOINT;
            case TYPE_SPEED_DROP:
                return RoadAlerts.SPEED;
            case TYPE_NO_PASSING:
                return RoadAlerts.NO_PASS;
            case TYPE_END_NO_PASSING:
                return RoadAlerts.END_NO_PASS;
            case TYPE_RAILWAY:
                return RoadAlerts.RAILWAY;
            case TYPE_TOLL_BOOTH:
                return RoadAlerts.TOLL;
            case TYPE_EXPRESSWAY_REST_STOP:
            case TYPE_REST_STOP:
                return RoadAlerts.REST_AREA;
            case TYPE_RESIDENTIAL_START:
                return RoadAlerts.RES_IN;
            case TYPE_RESIDENTIAL_END:
                return RoadAlerts.RES_OUT;
            case TYPE_NO_CAR:
            case TYPE_PROHIBITED_ROAD:
                return RoadAlerts.NO_ENTRY;
            case TYPE_NO_LEFT_TURN:
            case TYPE_CAR_NO_LEFT_TURN:
            case TYPE_NO_LEFT_AND_U_TURN:
            case TYPE_NO_STRAIGHT_AND_LEFT:
            case TYPE_CAR_NO_LEFT_AND_U_TURN:
                return RoadAlerts.NO_LEFT;
            case TYPE_NO_RIGHT_TURN:
            case TYPE_CAR_NO_RIGHT_TURN:
            case TYPE_NO_STRAIGHT_AND_RIGHT:
            case TYPE_CAR_NO_RIGHT_AND_U_TURN:
            case TYPE_NO_RIGHT_AND_U_TURN:
                return RoadAlerts.NO_RIGHT;
            case TYPE_NO_U_TURN:
            case TYPE_CAR_NO_U_TURN:
                return RoadAlerts.NO_UTURN;
            case TYPE_NO_LEFT_AND_RIGHT:
                return RoadAlerts.NO_LEFT_RIGHT;
            case TYPE_MANDATORY_STRAIGHT:
                return RoadAlerts.ONLY_STRAIGHT;
            case TYPE_MANDATORY_RIGHT:
                return RoadAlerts.ONLY_RIGHT;
            case TYPE_MANDATORY_LEFT:
                return RoadAlerts.ONLY_LEFT;
            case TYPE_TRAFFIC_LIGHT:
                return RoadAlerts.LIGHT;
            case TYPE_HAZARD:
            case TYPE_ACCIDENT:
            case TYPE_TRAFFIC_JAM:
            case TYPE_ROAD_CLOSED:
            case TYPE_STOPPED_VEHICLE:
            case TYPE_CONSTRUCTION:
            case TYPE_POTHOLE:
            case TYPE_WEATHER:
            case TYPE_BLOCKED_LANE:
            case TYPE_DANGEROUS_ROAD:
            case TYPE_SCHOOL_ZONE:
                return RoadAlerts.SLOW;
            default:
                if (wazeType >= 47 && wazeType <= 81) return RoadAlerts.SLOW;
                return RoadAlerts.UNKNOWN;
        }
    }

    /**
     * Dựng {@link RoadSource.Snapshot} từ dữ liệu đã giải mã của Waze Mod Data API.
     * Luôn trả về Snapshot hợp lệ (không null); dùng {@link #hasActionableData(RoadSource.Snapshot)} để kiểm tra có biển/tốc độ hay không.
     */
    public static RoadSource.Snapshot buildSnapshot(int rawSpeedLimit, String currentStreet,
                                                    List<RawAlert> rawAlerts, boolean averageZone, long nowMs) {
        int lim = sanitizeLimit(rawSpeedLimit);
        String road = currentStreet == null ? "" : currentStreet.trim();
        boolean noPass = false;
        boolean resIn = false;

        List<RoadAlerts.Alert> mapped = new ArrayList<RoadAlerts.Alert>();
        if (rawAlerts != null) {
            for (RawAlert r : rawAlerts) {
                if (r == null || r.type <= 0 || r.distanceM < 0 || r.distanceM > MAX_ALERT_DIST_M) continue;
                int roadType = mapAlertType(r.type);
                if (roadType == RoadAlerts.UNKNOWN) continue;
                int val = 0;
                if (r.type == TYPE_SPEED_DROP) {
                    val = sanitizeLimit(r.value);
                    if (val <= 0 || val == lim) continue;
                }
                if (r.type == TYPE_NO_PASSING && r.distanceM <= ACTIVE_ZONE_DIST_M) noPass = true;
                if (r.type == TYPE_RESIDENTIAL_START && r.distanceM <= ACTIVE_ZONE_DIST_M) resIn = true;
                mapped.add(new RoadAlerts.Alert(roadType, r.distanceM, val));
            }
        }
        // Khu vực đo tốc độ trung bình: nếu chưa có camera tốc độ trong danh sách, thêm nhắc nhẹ
        if (averageZone) {
            boolean hasSpeedCam = false;
            for (RoadAlerts.Alert a : mapped) {
                if (a.type == RoadAlerts.CAM_SPEED) { hasSpeedCam = true; break; }
            }
            if (!hasSpeedCam) {
                mapped.add(new RoadAlerts.Alert(RoadAlerts.CAM_SPEED, 0, lim));
            }
        }

        Collections.sort(mapped, new Comparator<RoadAlerts.Alert>() {
            @Override public int compare(RoadAlerts.Alert a, RoadAlerts.Alert b) {
                return a.dist - b.dist;
            }
        });

        List<RoadAlerts.Alert> dedup = new ArrayList<RoadAlerts.Alert>();
        for (RoadAlerts.Alert a : mapped) {
            boolean dup = false;
            for (RoadAlerts.Alert b : dedup) {
                if (b.type == a.type && b.limit == a.limit) { dup = true; break; }
            }
            if (!dup) dedup.add(a);
        }

        return new RoadSource.Snapshot(lim, road, dedup, null, noPass, resIn, nowMs);
    }

    /** Ảnh chụp Waze Mod có ít nhất tốc độ giới hạn, tên đường hoặc cảnh báo sắp tới hay không. */
    public static boolean hasActionableData(RoadSource.Snapshot snap) {
        if (snap == null) return false;
        return snap.speedLimit > 0 || !snap.upcoming.isEmpty() || snap.noPass || snap.resIn
                || (snap.roadName != null && snap.roadName.length() > 0);
    }

    /** Chuyển mã trạng thái BackgroundSession v2 sang nhãn tiếng Việt dễ hiểu cho người lái. */
    public static String startupStateLabel(String state) {
        if (state == null || state.length() == 0) return "";
        if ("running".equals(state)) return "Đang chạy ngầm";
        if ("starting".equals(state)) return "Đang khởi động nền...";
        if ("consent_required".equals(state)) return "Cần cấp quyền chạy ngầm";
        if ("start_blocked".equals(state)) return "Hệ thống chặn chạy ngầm (mở Waze Mod 1 lần)";
        if ("stopped".equals(state)) return "Đang chờ chạy ngầm";
        if ("unsupported".equals(state)) return "Waze Mod đang mở (không hỗ trợ tự chạy ngầm)";
        if ("incompatible".equals(state)) return "Phiên bản Data API không tương thích";
        if ("error".equals(state)) return "Lỗi khởi chạy ngầm";
        return state;
    }
}
