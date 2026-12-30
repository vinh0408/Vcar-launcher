package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Theo dõi số dư & lịch sử qua trạm VETC / ePass hoàn toàn an toàn (không cần mật khẩu):
 * tự động đọc thông báo giao dịch từ app VETC hoặc ePass (qua NotificationListener),
 * hỗ trợ chỉnh số dư thủ công, lưu 10 giao dịch gần nhất và cảnh báo khi số dư thấp.
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class EtcTracker {
    public static final String PREF_PROVIDER = "etc_provider";       // "VETC" | "ePass" | ""
    public static final String PREF_BALANCE = "etc_balance_vnd";     // long (-1 = chưa có)
    public static final String PREF_THRESHOLD = "etc_low_vnd";       // long (mặc định 200_000)
    public static final String PREF_UPDATED_AT = "etc_updated_at";   // long ms
    public static final String PREF_HISTORY = "etc_history_lines";   // tối đa 10 dòng "ts|prov|delta|bal|note"

    public static final long DEFAULT_LOW_THRESHOLD = 200000L;
    public static final int MAX_HISTORY = 10;

    public static final String[] VETC_PKGS = {
            "com.vetc.customer", "vn.vetc.customer", "com.vetc.app", "vn.vetc.app", "com.vetc"
    };
    public static final String[] EPASS_PKGS = {
            "com.viettel.etc.epass", "vn.epass.customer", "com.epass.customer", "com.viettel.epass"
    };

    public static final class Event {
        public final String provider;    // "VETC" hoặc "ePass"
        public final long balanceVnd;    // -1 nếu không tìm thấy số dư
        public final long deltaVnd;      // âm = trừ phí BOT, dương = nạp tiền, 0 = không rõ
        public final String note;        // mô tả ngắn (tên trạm / nội dung)
        public final long timeMs;

        public Event(String provider, long balanceVnd, long deltaVnd, String note, long timeMs) {
            this.provider = provider == null ? "" : provider;
            this.balanceVnd = balanceVnd;
            this.deltaVnd = deltaVnd;
            this.note = note == null ? "" : note;
            this.timeMs = timeMs;
        }
    }

    // Số tiền VN: 125.000, 1,250,000, 500000 (kèm đ/d/vnd/vnđ)
    private static final Pattern BAL_PATTERN = Pattern.compile(
            "(?:so\\s*du|số\\s*dư|con\\s*lai|còn\\s*lại|balance|sd)\\s*[:\\-]?\\s*([0-9][0-9.,]{2,14})\\s*(?:vnd|vnđ|đ|d\\b)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SIGN_AMT_PATTERN = Pattern.compile(
            "([+\\-])\\s*([0-9][0-9.,]{2,14})\\s*(?:vnd|vnđ|đ|d\\b)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern FEE_PATTERN = Pattern.compile(
            "(?:tru|trừ|phi|phí|giao\\s*dich|giao\\s*dịch|nap|nạp|cong|cộng)\\s*[:\\-]?\\s*([0-9][0-9.,]{2,14})\\s*(?:vnd|vnđ|đ|d\\b)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern STATION_PATTERN = Pattern.compile(
            "(?:tram|trạm|bot)\\s+([^,.;\\n]{2,36})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private EtcTracker() { }

    /** Nhận diện nguồn thông báo có phải VETC hoặc ePass không ("VETC", "ePass" hoặc null). */
    public static String detectProvider(String pkg, String title, String text) {
        String p = pkg == null ? "" : pkg.trim().toLowerCase(Locale.ROOT);
        String t = ((title == null ? "" : title) + " " + (text == null ? "" : text)).toLowerCase(Locale.ROOT);
        if (p.contains("vetc")) return "VETC";
        if (p.contains("epass") || p.contains("viettel.etc")) return "ePass";
        // Một số ngân hàng / tin nhắn SMS báo trừ tiền VETC / ePass
        if ((t.contains("vetc") || t.contains("thu phi khong dung vetc")) && hasMoneyHint(t)) return "VETC";
        if ((t.contains("epass") || t.contains("thu phi khong dung epass")) && hasMoneyHint(t)) return "ePass";
        return null;
    }

    private static boolean hasMoneyHint(String low) {
        return low.contains("số dư") || low.contains("so du") || low.contains("trạm")
                || low.contains("tram") || low.contains("vnd") || low.contains("đ") || low.contains("nạp") || low.contains("nap");
    }

    /** Phân tích 1 thông báo VETC / ePass thành Event (trả null nếu không phải thông báo giao dịch/số dư). */
    public static Event parseNotification(String pkg, String title, String text, long nowMs) {
        String prov = detectProvider(pkg, title, text);
        if (prov == null) return null;
        String full = ((title == null ? "" : title.trim()) + " " + (text == null ? "" : text.trim())).trim();
        if (full.length() == 0) return null;

        long balance = -1L;
        Matcher mb = BAL_PATTERN.matcher(full);
        if (mb.find()) {
            balance = parseVnd(mb.group(1));
        }

        long delta = 0L;
        Matcher ms = SIGN_AMT_PATTERN.matcher(full);
        if (ms.find()) {
            long amt = parseVnd(ms.group(2));
            if (amt > 0) delta = "-".equals(ms.group(1)) ? -amt : amt;
        } else {
            Matcher mf = FEE_PATTERN.matcher(full);
            if (mf.find()) {
                long amt = parseVnd(mf.group(1));
                if (amt > 0) {
                    String low = full.toLowerCase(Locale.ROOT);
                    boolean topup = low.contains("nạp") || low.contains("nap") || low.contains("cộng") || low.contains("cong");
                    delta = topup ? amt : -amt;
                }
            }
        }

        if (balance < 0 && delta == 0) return null;

        String note = "";
        Matcher mst = STATION_PATTERN.matcher(full);
        if (mst.find()) {
            note = "Trạm " + mst.group(1).trim();
        } else if (delta > 0) {
            note = "Nạp tiền " + prov;
        } else if (delta < 0) {
            note = "Qua trạm BOT";
        } else {
            note = "Cập nhật số dư";
        }
        return new Event(prov, balance, delta, note, nowMs);
    }

    /** Chuyển chuỗi số tiền VN ("1.250.000", "35,000", "250000") thành long VNĐ (-1 nếu không hợp lệ). */
    public static long parseVnd(String raw) {
        if (raw == null) return -1L;
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.length() == 0 || digits.length() > 11) return -1L;
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** Định dạng gọn cho chip trên màn chính (vd "350k", "1,25tr", "45k"). */
    public static String formatCompact(long vnd) {
        if (vnd < 0) return "Chưa có";
        if (vnd >= 1000000L) {
            long tr = vnd / 1000000L;
            long rem = (vnd % 1000000L) / 10000L;   // 2 chữ số thập phân
            if (rem == 0) return tr + "tr";
            if (rem % 10 == 0) return tr + "," + (rem / 10) + "tr";
            return tr + "," + String.format(Locale.US, "%02d", rem) + "tr";
        }
        if (vnd >= 1000L) return (vnd / 1000L) + "k";
        return vnd + "đ";
    }

    /** Định dạng đầy đủ có dấu chấm ngăn cách hàng nghìn (vd "250.000đ"). */
    public static String formatFull(long vnd) {
        if (vnd < 0) return "Chưa có dữ liệu";
        String s = Long.toString(Math.abs(vnd));
        StringBuilder b = new StringBuilder();
        int n = s.length();
        for (int i = 0; i < n; i++) {
            if (i > 0 && (n - i) % 3 == 0) b.append('.');
            b.append(s.charAt(i));
        }
        return (vnd < 0 ? "-" : "") + b.toString() + "đ";
    }

    /** Có cần cảnh báo số dư thấp không. */
    public static boolean isLow(long balanceVnd, long thresholdVnd) {
        return balanceVnd >= 0 && thresholdVnd > 0 && balanceVnd < thresholdVnd;
    }

    /** Tính số dư mới khi nhận Event mới (ưu tiên số dư ghi rõ trong thông báo, nếu không thì cộng/trừ delta). */
    public static long nextBalance(long currentBalance, Event ev) {
        if (ev == null) return currentBalance;
        if (ev.balanceVnd >= 0) return ev.balanceVnd;
        if (currentBalance >= 0 && ev.deltaVnd != 0) return Math.max(0L, currentBalance + ev.deltaVnd);
        return currentBalance;
    }

    /** Chèn 1 giao dịch vào chuỗi lịch sử (mới nhất lên đầu, tối đa MAX_HISTORY). */
    public static String appendHistory(String existing, Event ev) {
        if (ev == null) return existing == null ? "" : existing;
        String safeNote = ev.note.replace('|', ' ').replace('\n', ' ').trim();
        String line = ev.timeMs + "|" + ev.provider + "|" + ev.deltaVnd + "|" + ev.balanceVnd + "|" + safeNote;
        ArrayList<String> lines = new ArrayList<String>();
        lines.add(line);
        if (existing != null && existing.length() > 0) {
            String[] old = existing.split("\n");
            for (int i = 0; i < old.length && lines.size() < MAX_HISTORY; i++) {
                String t = old[i].trim();
                if (t.length() > 0) lines.add(t);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines.get(i));
        }
        return sb.toString();
    }

    /** Đọc danh sách lịch sử giao dịch từ chuỗi đã lưu. */
    public static List<Event> parseHistory(String raw) {
        ArrayList<Event> out = new ArrayList<Event>();
        if (raw == null || raw.trim().length() == 0) return out;
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String[] p = lines[i].split("\\|", 5);
            if (p.length < 5) continue;
            try {
                out.add(new Event(p[1], Long.parseLong(p[3]), Long.parseLong(p[2]), p[4], Long.parseLong(p[0])));
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }
}
