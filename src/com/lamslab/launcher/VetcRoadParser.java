package com.lamslab.launcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bộ phân tích tốc độ giới hạn và biển báo giao thông sắp tới từ tính năng
 * "Cảnh báo tốc độ" miễn phí trên ứng dụng VETC (qua thông báo chạy nền hoặc
 * bong bóng nổi / cửa sổ hiển thị của riêng gói ứng dụng VETC).
 *
 * Thuần Java (không Android) để chạy unit test trực tiếp.
 */
public final class VetcRoadParser {
    private static final int[] VALID_LIMITS = {20, 30, 40, 50, 60, 70, 80, 90, 100, 120};

    private static final Pattern LIMIT_KEYWORD_PAT = Pattern.compile(
            "(?:gioi han(?: toc do)?|toc do toi da|toi da|cho phep|speed limit)\\s*[:\\-]?\\s*(\\d{2,3})\\b");
    private static final Pattern DIST_PAT = Pattern.compile(
            "\\b(\\d+(?:[.,]\\d+)?)\\s*(km(?!\\s*/)|m(?!\\s*/))\\b");
    private static final Pattern PURE_NUM_PAT = Pattern.compile("^\\s*(\\d{2,3})\\s*(?:km/h)?\\s*$");
    private static final Pattern SIGN_SPEED_DIST_PAT = Pattern.compile(
            "(?:phia truoc|sap toi|bien)\\s*(?:gioi han\\s*)?(?:toc do\\s*)?(\\d{2,3})\\s*(?:km/h)?[^\\d]{0,16}(\\d+(?:[.,]\\d+)?)\\s*(km|m)\\b");

    private VetcRoadParser() { }

    /** Kiểm tra package có thuộc ứng dụng VETC hay không. */
    public static boolean isVetcPackage(String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        String low = pkg.toLowerCase(Locale.ROOT);
        for (String p : EtcTracker.VETC_PKGS) {
            if (p.equals(low)) return true;
        }
        return low.contains("vetc");
    }

    /** Kiểm tra package có thuộc ứng dụng Cốc Cốc Maps (Tasco / VETC) hay không. */
    public static boolean isCocCocMapsPackage(String pkg) {
        return HomeMapConfig.isCocCocMapsApp(pkg, "");
    }

    /** Kiểm tra package có thuộc ứng dụng Vietmap (Live / S2) hay không (không gồm S1 cũ). */
    public static boolean isVietmapPackage(String pkg) {
        return HomeMapConfig.isVietmapNavApp(pkg, "");
    }

    /** Kiểm tra package có nằm trong danh sách app cảnh báo tốc độ được hỗ trợ (VETC, Cốc Cốc Maps hoặc Vietmap). */
    public static boolean isSupportedExternalPackage(String pkg) {
        return isVetcPackage(pkg) || isCocCocMapsPackage(pkg) || isVietmapPackage(pkg);
    }

    /** Tên hiển thị ngắn cho nhãn nguồn tốc độ ("Cốc Cốc Maps" / "Vietmap" / "VETC" / ""). */
    public static String sourceLabelForPackage(String pkg) {
        if (isCocCocMapsPackage(pkg)) return "Cốc Cốc Maps";
        if (isVietmapPackage(pkg)) return "Vietmap";
        if (isVetcPackage(pkg)) return "VETC";
        return "";
    }

    /** Kiểm tra số km/h có nằm trong bộ biển giới hạn tốc độ hợp lệ tại Việt Nam hay không. */
    public static boolean isValidSpeedLimit(int kmh) {
        for (int v : VALID_LIMITS) if (v == kmh) return true;
        return false;
    }

    /** Chuẩn hoá chữ thường không dấu để khớp ổn định tiếng Việt. */
    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.toLowerCase(Locale.ROOT).replace('đ', 'd');
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return s.replaceAll("\\s+", " ").trim();
    }

    /** Phân tích thông báo chạy nền / cảnh báo tốc độ từ VETC hoặc Vietmap. Trả null nếu không chứa tốc độ/biển báo. */
    public static RoadSource.Snapshot parseNotification(String pkg, String title, String text, String sub, long nowMs) {
        if (!isSupportedExternalPackage(pkg)) return null;
        String combined = joinNonEmpty(" · ", title, text, sub);
        String norm = normalize(combined);
        if (norm.length() == 0) return null;
        // Bỏ qua thông báo thu phí / nạp tiền / số dư tài khoản ETC
        if (looksLikeMoneyNotice(norm)) return null;

        int speedLimit = extractExplicitLimit(norm);
        List<RoadAlerts.Alert> upcoming = new ArrayList<RoadAlerts.Alert>();
        boolean noPass = false;
        boolean resIn = false;

        // Kiểm tra biển giới hạn tốc độ sắp tới kèm khoảng cách
        Matcher sm = SIGN_SPEED_DIST_PAT.matcher(norm);
        while (sm.find()) {
            int lim = parseIntSafe(sm.group(1));
            int dist = parseDistanceMeters(sm.group(2), sm.group(3));
            if (isValidSpeedLimit(lim) && dist >= 0) {
                upcoming.add(new RoadAlerts.Alert(RoadAlerts.SPEED, dist, lim));
            }
        }

        // Các biển báo giao thông phổ biến trên VETC và Vietmap
        int baseDist = extractFirstDist(norm, 300);
        if (containsAny(norm, "camera phat nguoi", "camera toc do", "camera giao thong", "camera phia truoc", "co camera", "camera den do")) {
            int camType = norm.contains("camera phat nguoi") || norm.contains("camera den do") ? RoadAlerts.CAM_PENALTY
                    : (norm.contains("camera toc do") ? RoadAlerts.CAM_SPEED : RoadAlerts.CAM_PENALTY);
            upcoming.add(new RoadAlerts.Alert(camType, baseDist, speedLimit));
        }
        if (containsAny(norm, "het khu dong dan cu", "ra khoi khu dan cu", "ra khoi khu dong dan cu", "het khu dan cu")) {
            upcoming.add(new RoadAlerts.Alert(RoadAlerts.RES_OUT, baseDist, 0));
        } else if (containsAny(norm, "khu dong dan cu", "khu dan cu")) {
            resIn = true;
            upcoming.add(new RoadAlerts.Alert(RoadAlerts.RES_IN, baseDist, 0));
        }
        if (containsAny(norm, "het cam vuot")) {
            upcoming.add(new RoadAlerts.Alert(RoadAlerts.END_NO_PASS, baseDist, 0));
        } else if (containsAny(norm, "cam vuot")) {
            noPass = true;
            upcoming.add(new RoadAlerts.Alert(RoadAlerts.NO_PASS, baseDist, 0));
        }
        if (containsAny(norm, "tram thu phi", "tram bot")) {
            upcoming.add(new RoadAlerts.Alert(RoadAlerts.TOLL, baseDist, 0));
        }

        if (speedLimit <= 0 && upcoming.isEmpty() && !noPass && !resIn) return null;
        return new RoadSource.Snapshot(speedLimit, "", upcoming, null, noPass, resIn, nowMs);
    }

    /**
     * Phân tích danh sách chuỗi chữ thu được từ cửa sổ / bong bóng nổi của app VETC.
     * Được thiết kế khớp trực tiếp bố cục giao diện "Cảnh báo tốc độ" VETC:
     *   - Nhãn "Giới hạn" + số (vd "80")
     *   - Nhãn "Tốc độ hiện tại" + số (bỏ qua để không nhầm với tốc độ giới hạn)
     *   - Thanh nhắc "tốc độ tối đa 80km/h"
     *   - Danh sách biển báo phía trước: "100" + "100m", "60" + "150m", camera, khu dân cư, cấm vượt, trạm thu phí.
     */
    public static RoadSource.Snapshot parseWindowTokens(List<String> rawTokens, long nowMs) {
        if (rawTokens == null || rawTokens.isEmpty()) return null;

        List<String> normTokens = new ArrayList<String>(rawTokens.size());
        StringBuilder allSb = new StringBuilder();
        boolean hasSpeedUiHint = false;

        for (String raw : rawTokens) {
            String n = normalize(raw);
            if (n.length() == 0) continue;
            normTokens.add(n);
            if (allSb.length() > 0) allSb.append(" | ");
            allSb.append(n);
            if (containsAny(n, "gioi han", "canh bao toc do", "toc do toi da", "toc do hien tai",
                    "bien bao", "vuot qua toc do", "khu dong dan cu", "cam vuot")) {
                hasSpeedUiHint = true;
            }
        }
        if (normTokens.isEmpty()) return null;

        String full = allSb.toString();
        if (looksLikeMoneyNotice(full) && !hasSpeedUiHint) return null;

        int speedLimit = extractExplicitLimit(full);
        List<RoadAlerts.Alert> upcoming = new ArrayList<RoadAlerts.Alert>();
        boolean noPass = false;
        boolean resIn = false;

        for (int i = 0; i < normTokens.size(); i++) {
            String tok = normTokens.get(i);
            String next = (i + 1 < normTokens.size()) ? normTokens.get(i + 1) : "";
            String prev = (i > 0) ? normTokens.get(i - 1) : "";

            // 1. Cặp "Giới hạn" -> "80" (hoặc "80" -> "Giới hạn")
            if (speedLimit <= 0 && (tok.equals("gioi han") || tok.equals("toc do gioi han") || tok.equals("toi da"))) {
                int v = parsePureSpeed(next);
                if (isValidSpeedLimit(v)) speedLimit = v;
            }
            if (speedLimit <= 0 && tok.equals("gioi han") && prev.length() > 0) {
                int v = parsePureSpeed(prev);
                if (isValidSpeedLimit(v)) speedLimit = v;
            }

            // 2. Bỏ qua số đứng ngay sau nhãn "Tốc độ hiện tại" (tránh nhầm tốc độ xe đang chạy thành giới hạn)
            if (containsAny(prev, "toc do hien tai", "hien tai")) {
                continue;
            }

            // 3. Cặp biển tốc độ phía trước: "100" theo sau bởi "100m" / "150m" / "1,4km"
            int pureNum = parsePureSpeed(tok);
            if (isValidSpeedLimit(pureNum) && next.length() > 0) {
                int dNext = parseExactDistance(next);
                if (dNext >= 0) {
                    upcoming.add(new RoadAlerts.Alert(RoadAlerts.SPEED, dNext, pureNum));
                    continue;
                }
            }

            // 4. Các biển báo bằng chữ hoặc mô tả (contentDescription)
            int dNearby = parseExactDistance(next);
            int dUse = dNearby >= 0 ? dNearby : extractFirstDist(tok, 300);
            if (containsAny(tok, "camera phat nguoi", "camera toc do", "camera giao thong", "camera")) {
                int camType = tok.contains("camera phat nguoi") ? RoadAlerts.CAM_PENALTY
                        : (tok.contains("camera toc do") ? RoadAlerts.CAM_SPEED : RoadAlerts.CAM_PENALTY);
                upcoming.add(new RoadAlerts.Alert(camType, dUse, speedLimit));
            } else if (containsAny(tok, "het khu dong dan cu", "ra khu dan cu")) {
                upcoming.add(new RoadAlerts.Alert(RoadAlerts.RES_OUT, dUse, 0));
            } else if (containsAny(tok, "khu dong dan cu", "khu dan cu")) {
                resIn = true;
                upcoming.add(new RoadAlerts.Alert(RoadAlerts.RES_IN, dUse, 0));
            } else if (containsAny(tok, "het cam vuot")) {
                upcoming.add(new RoadAlerts.Alert(RoadAlerts.END_NO_PASS, dUse, 0));
            } else if (containsAny(tok, "cam vuot")) {
                noPass = true;
                upcoming.add(new RoadAlerts.Alert(RoadAlerts.NO_PASS, dUse, 0));
            } else if (containsAny(tok, "tram thu phi", "tram bot")) {
                upcoming.add(new RoadAlerts.Alert(RoadAlerts.TOLL, dUse, 0));
            }
        }

        // 5. Hỗ trợ bong bóng nổi thu gọn của Vietmap Live / VETC / Cốc Cốc Maps
        // Ví dụ thực tế Vietmap Live: ["0", "km/h", "50"], ["40", "km/h", "50"], ["0 km/h", "50"], ["VIETMAP", "0", "km/h", "50"]
        // Hoặc bong bóng VETC thu gọn: ["60", "km/h"].
        // Ưu tiên số biển giới hạn ĐỨNG ĐỘC LẬP (không gắn trực tiếp "km/h", không đứng trước khoảng cách "m"/"km")
        // để tránh lấy nhầm tốc độ hiện tại của xe (vd xe chạy 40 km/h trên đường giới hạn 50).
        if (speedLimit <= 0 && normTokens.size() <= 12 && !looksLikeMoneyNotice(full)) {
            boolean hasKmUnit = full.contains("km/h") || full.contains("kmh") || hasSpeedUiHint;
            int standaloneLimit = 0;
            int fallbackSpeed = 0;
            for (int i = 0; i < normTokens.size(); i++) {
                String tok = normTokens.get(i);
                String next = (i + 1 < normTokens.size()) ? normTokens.get(i + 1) : "";
                String prev = (i > 0) ? normTokens.get(i - 1) : "";
                if (containsAny(prev, "toc do hien tai", "hien tai")) continue;
                if (next.length() > 0 && parseExactDistance(next) >= 0) continue; // biển phía trước kèm khoảng cách
                int v = parsePureSpeed(tok);
                if (!isValidSpeedLimit(v)) continue;
                boolean pairedWithKmUnit = tok.contains("km/h") || tok.contains("kmh")
                        || next.equals("km/h") || next.equals("kmh");
                if (!pairedWithKmUnit) {
                    standaloneLimit = v;
                } else if (fallbackSpeed <= 0) {
                    fallbackSpeed = v;
                }
            }
            if (standaloneLimit > 0 && (hasKmUnit || normTokens.size() <= 3)) {
                speedLimit = standaloneLimit;
            } else if (fallbackSpeed > 0 && (hasKmUnit || normTokens.size() <= 2)) {
                speedLimit = fallbackSpeed;
            }
        }

        if (speedLimit <= 0 && upcoming.isEmpty() && !noPass && !resIn) return null;
        return new RoadSource.Snapshot(speedLimit, "", upcoming, null, noPass, resIn, nowMs);
    }

    private static int extractExplicitLimit(String norm) {
        Matcher m = LIMIT_KEYWORD_PAT.matcher(norm);
        while (m.find()) {
            int v = parseIntSafe(m.group(1));
            if (isValidSpeedLimit(v)) return v;
        }
        return 0;
    }

    private static int parsePureSpeed(String token) {
        if (token == null || token.length() == 0) return -1;
        Matcher m = PURE_NUM_PAT.matcher(token);
        if (!m.matches()) return -1;
        return parseIntSafe(m.group(1));
    }

    private static int parseExactDistance(String token) {
        if (token == null || token.length() == 0) return -1;
        String t = token.trim();
        Matcher m = DIST_PAT.matcher(t);
        if (m.matches()) {
            return parseDistanceMeters(m.group(1), m.group(2));
        }
        return -1;
    }

    private static int extractFirstDist(String norm, int fallbackMeters) {
        Matcher m = DIST_PAT.matcher(norm);
        if (m.find()) {
            int d = parseDistanceMeters(m.group(1), m.group(2));
            if (d >= 0) return d;
        }
        return fallbackMeters;
    }

    static int parseDistanceMeters(String numStr, String unit) {
        if (numStr == null || unit == null) return -1;
        try {
            double val = Double.parseDouble(numStr.replace(',', '.'));
            if (val < 0) return -1;
            if ("km".equals(unit)) return (int) Math.round(val * 1000.0);
            return (int) Math.round(val);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean looksLikeMoneyNotice(String norm) {
        return containsAny(norm, "so du", "nap tien", "giao dich", "tru tien", "vnd", "000d", "000 d", "000 dong", "hoa don", "thanh toan");
    }

    private static boolean containsAny(String hay, String... needles) {
        for (String n : needles) if (hay.contains(n)) return true;
        return false;
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return -1; }
    }

    private static String joinNonEmpty(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && p.trim().length() > 0) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }
}
