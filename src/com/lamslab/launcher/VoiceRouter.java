package com.lamslab.launcher;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bộ phân tích lệnh giọng nói tiếng Việt tức thì (0 ms mạng, không cần API key Gemini).
 * Bổ sung các nhóm lệnh điều khiển xe, âm lượng, Radio/VOV, giao diện và chế độ lái
 * trước khi chuyển câu hỏi mở xuống Gemini.
 */
public final class VoiceRouter {
    public static final int ACT_NONE = 0;
    public static final int ACT_VOL_UP = 1;
    public static final int ACT_VOL_DOWN = 2;
    public static final int ACT_VOL_MUTE = 3;
    public static final int ACT_RADIO = 4;          // arg = tên kênh/từ khoá (có thể rỗng)
    public static final int ACT_DRIVE_MODE = 5;
    public static final int ACT_HOME_MODE = 6;
    public static final int ACT_CAMERA = 7;
    public static final int ACT_CAR_INFO = 8;
    public static final int ACT_CONTROL_CENTER = 9;
    public static final int ACT_THEME_DARK = 10;
    public static final int ACT_THEME_LIGHT = 11;
    public static final int ACT_APP_PAIRS = 12;
    public static final int ACT_TV_CHANNEL = 13;    // arg = tên kênh (vd VTV3, VTV1)

    public static final class Match {
        public final int action;
        public final String arg;
        public final String reply;

        public Match(int action, String arg, String reply) {
            this.action = action;
            this.arg = arg != null ? arg : "";
            this.reply = reply != null ? reply : "";
        }
    }

    private static final Pattern TV_PAT = Pattern.compile("\\b(vtv\\s*[1-9]|htv\\s*[1-9]|vtc\\s*[1-9][0-4]?)\\b");

    private VoiceRouter() { }

    /** Chuẩn hoá chữ thường, bỏ dấu tiếng Việt & dấu câu để khớp ổn định với giọng nói STT. */
    public static String normalize(String text) {
        if (text == null) return "";
        String s = text.toLowerCase(Locale.ROOT).replace('đ', 'd');
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        s = s.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
        return s;
    }

    /** Phân tích câu lệnh; trả về null nếu không thuộc nhóm lệnh nhanh (để rơi sang localCommand/Gemini). */
    public static Match route(String raw) {
        String n = normalize(raw);
        if (n.length() == 0) return null;
        String padded = " " + n + " ";

        // 1. Âm lượng
        if (hasAny(padded, " tang am luong ", " to len ", " mo to len ", " bat to len ", " volume up ", " loa to ")) {
            return new Match(ACT_VOL_UP, "", "Dạ, đã tăng âm lượng.");
        }
        if (hasAny(padded, " giam am luong ", " nho xuong ", " nho lai ", " ha am luong ", " volume down ", " loa nho ")) {
            return new Match(ACT_VOL_DOWN, "", "Dạ, đã giảm âm lượng.");
        }
        if (hasAny(padded, " tat tieng ", " tat am ", " im lang ", " mute ")) {
            return new Match(ACT_VOL_MUTE, "", "Dạ, đã tắt tiếng.");
        }

        // 2. Kênh truyền hình (VTV1..9, HTV, VTC)
        Matcher tv = TV_PAT.matcher(n);
        if (tv.find() && hasAny(padded, " mo ", " bat ", " xem ", " kenh ", " tivi ", " tv ")) {
            String ch = tv.group(1).replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
            return new Match(ACT_TV_CHANNEL, ch, "Dạ, mở kênh " + ch + ".");
        }

        // 3. Đài phát thanh / VOV
        if (hasAny(padded, " mo radio ", " bat radio ", " nghe radio ", " dai phat thanh ",
                " vov ", " vov1 ", " vov2 ", " vov3 ", " giao thong ")) {
            String arg = "";
            if (padded.contains(" ha noi ")) arg = "hanoi";
            else if (padded.contains(" ho chi minh ") || padded.contains(" hcm ") || padded.contains(" sai gon ")) arg = "hcm";
            else if (padded.contains(" me kong ") || padded.contains(" mekong ")) arg = "mekong";
            else if (padded.contains(" vov1 ") || padded.contains(" vov 1 ")) arg = "vov1";
            else if (padded.contains(" vov2 ") || padded.contains(" vov 2 ")) arg = "vov2";
            else if (padded.contains(" vov3 ") || padded.contains(" vov 3 ")) arg = "vov3";
            return new Match(ACT_RADIO, arg, "Dạ, mở đài phát thanh.");
        }

        // 4. Chế độ Lái / Trang chủ / Cụm ứng dụng
        if (hasAny(padded, " che do lai ", " chia man hinh ", " chia doi man hinh ", " drive mode ")) {
            return new Match(ACT_DRIVE_MODE, "", "Dạ, chuyển sang Chế độ Lái.");
        }
        if (hasAny(padded, " ve trang chu ", " mo trang chu ", " man hinh chinh ", " go home ")) {
            return new Match(ACT_HOME_MODE, "", "Dạ, về trang chủ.");
        }
        if (hasAny(padded, " cum ung dung ", " cap ung dung ", " app pair ")) {
            return new Match(ACT_APP_PAIRS, "", "Dạ, mở danh sách cụm ứng dụng.");
        }

        // 5. Camera hành trình, Thông số xe, Trung tâm điều khiển
        if (hasAny(padded, " mo camera ", " cam hanh trinh ", " camera hanh trinh ", " 70mai ", " xem camera ")) {
            return new Match(ACT_CAMERA, "", "Dạ, mở camera hành trình.");
        }
        if (hasAny(padded, " thong so xe ", " tinh trang xe ", " xem obd ", " mo obd ", " tinh trang obd ")) {
            return new Match(ACT_CAR_INFO, "", "Dạ, mở tình trạng xe.");
        }
        if (hasAny(padded, " trung tam dieu khien ", " bang dieu khien ", " control center ", " cai dat nhanh ")) {
            return new Match(ACT_CONTROL_CENTER, "", "Dạ, mở Trung tâm điều khiển.");
        }

        // 6. Giao diện Sáng / Tối
        if (hasAny(padded, " giao dien toi ", " che do toi ", " che do dem ", " nen toi ", " dark mode ")) {
            return new Match(ACT_THEME_DARK, "", "Dạ, đã chuyển sang giao diện tối.");
        }
        if (hasAny(padded, " giao dien sang ", " che do sang ", " che do ngay ", " nen sang ", " light mode ")) {
            return new Match(ACT_THEME_LIGHT, "", "Dạ, đã chuyển sang giao diện sáng.");
        }

        return null;
    }

    private static boolean hasAny(String padded, String... needles) {
        for (String s : needles) if (padded.contains(s)) return true;
        return false;
    }
}
