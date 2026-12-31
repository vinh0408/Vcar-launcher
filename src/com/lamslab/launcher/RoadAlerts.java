package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Danh mục loại biển báo / cảnh báo giao thông sắp tới, ưu tiên hiển thị, mức vượt tốc và định dạng khoảng cách.
 * Java thuần (không Android) để test trên Mac: test/RoadAlertsTest.java.
 */
final class RoadAlerts {
    // Loại biển (khớp TrafficSign.draw)
    static final int UNKNOWN = 0, SPEED = 1, CAM_SPEED = 2, CAM_PENALTY = 3, CAM_AI = 4, CAM_TRAFFIC = 5,
            NO_PASS = 6, END_NO_PASS = 7, RES_IN = 8, RES_OUT = 9, NO_ENTRY = 10, NO_LEFT = 11, NO_RIGHT = 12,
            NO_UTURN = 13, NO_LEFT_RIGHT = 14, ONLY_STRAIGHT = 15, ONLY_LEFT = 16, ONLY_RIGHT = 17,
            RAILWAY = 18, TUNNEL = 19, TOLL = 20, SLOW = 21, LIGHT = 22, NO_PARK = 23, NO_STOP_PARK = 24,
            REST_AREA = 25, CHECKPOINT = 26, NO_PARK_ODD = 27, NO_PARK_EVEN = 28;

    static final class Alert {
        final int type, dist, limit;
        Alert(int type, int dist, int limit) {
            this.type = type;
            this.dist = dist;
            this.limit = limit;
        }
        boolean camera() { return type >= CAM_SPEED && type <= CAM_TRAFFIC; }
        @Override public String toString() { return type + "@" + dist + (limit > 0 ? "/" + limit : ""); }
    }

    /** Ưu tiên hiện / đọc (nhỏ = quan trọng hơn). */
    static int priority(int t) {
        switch (t) {
            case CAM_SPEED: return 0;
            case CAM_PENALTY: return 1;
            case CAM_AI: return 2;
            case CAM_TRAFFIC: return 3;
            case SPEED: case CHECKPOINT: return 4;
            case NO_PASS: case END_NO_PASS: case RES_IN: case RES_OUT: return 5;
            case RAILWAY: case TUNNEL: case SLOW: return 6;
            case TOLL: case REST_AREA: case LIGHT: return 7;
            default: return 8;   // cấm rẽ / chỉ hướng / đỗ dừng
        }
    }

    /** Tối đa n mục để hiện: trong tầm (≤ maxDist), camera trước, rồi gần trước; mỗi loại 1 mục. */
    static List<Alert> pick(List<Alert> all, int n, int maxDist, boolean navigating) {
        List<Alert> c = new ArrayList<Alert>();
        if (all != null) {
            for (Alert a : all) {
                if (a == null || a.type == UNKNOWN || a.dist < 0 || a.dist > maxDist) continue;
                if (priority(a.type) >= 8 && !navigating) continue;   // cấm rẽ / đỗ dừng: chỉ khi dẫn đường
                c.add(a);
            }
        }
        Collections.sort(c, new Comparator<Alert>() {
            public int compare(Alert x, Alert y) {
                int p = priority(x.type) - priority(y.type);
                return p != 0 ? p : x.dist - y.dist;
            }
        });
        List<Alert> out = new ArrayList<Alert>();
        for (Alert a : c) {
            boolean dup = false;
            for (Alert b : out) if (b.type == a.type) dup = true;
            if (!dup) out.add(a);
            if (out.size() >= n) break;
        }
        return out;
    }

    /** Mức vượt tốc độ. 0 = chưa vượt; 1 = VÀNG (giới hạn < 50 và tốc độ còn < 50: nhắc nhẹ, không âm thanh); 2 = ĐỎ. */
    static int overLevel(int speed, int lim, int tol) {
        if (lim <= 0 || speed <= lim + tol) return 0;
        return lim < 50 && speed < 50 ? 1 : 2;
    }

    static String distText(int m) {
        if (m < 1000) return (m < 100 ? m : Math.round(m / 50f) * 50) + " m";
        return String.format(Locale.US, "%.1f km", m / 1000f).replace('.', ',');
    }

    /** Tên ngắn gọn tiếng Việt cho thanh cảnh báo nổi trên bản đồ 3D. */
    static String labelOf(int type, int limit) {
        switch (type) {
            case CAM_SPEED: return limit > 0 ? "Camera tốc độ " + limit + " km/h" : "Camera bắn tốc độ";
            case CAM_PENALTY: return "Camera phạt nguội";
            case CAM_AI: return "Camera AI giám sát";
            case CAM_TRAFFIC: return "Camera đèn đỏ";
            case SPEED: return limit > 0 ? "Giới hạn " + limit + " km/h" : "Biển tốc độ";
            case CHECKPOINT: return limit > 0 ? "Điểm kiểm tra " + limit + " km/h" : "Trạm kiểm tra";
            case NO_PASS: return "Cấm vượt";
            case END_NO_PASS: return "Hết cấm vượt";
            case RES_IN: return "Khu đông dân cư";
            case RES_OUT: return "Ra khu đông dân cư";
            case NO_ENTRY: return "Cấm đi ngược chiều";
            case NO_LEFT: return "Cấm rẽ trái";
            case NO_RIGHT: return "Cấm rẽ phải";
            case NO_UTURN: return "Cấm quay đầu";
            case NO_LEFT_RIGHT: return "Cấm rẽ trái / phải";
            case ONLY_STRAIGHT: return "Chỉ đi thẳng";
            case ONLY_LEFT: return "Chỉ rẽ trái";
            case ONLY_RIGHT: return "Chỉ rẽ phải";
            case RAILWAY: return "Giao nhau đường sắt";
            case TUNNEL: return "Sắp vào hầm";
            case TOLL: return "Trạm thu phí";
            case SLOW: return "Đi chậm";
            case LIGHT: return "Đèn giao thông";
            case NO_PARK: case NO_PARK_ODD: case NO_PARK_EVEN: return "Cấm đỗ xe";
            case NO_STOP_PARK: return "Cấm dừng và đỗ";
            case REST_AREA: return "Trạm dừng nghỉ";
            default: return "Cảnh báo giao thông";
        }
    }

    private RoadAlerts() { }
}
