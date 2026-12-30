package com.lamslab.launcher;

/**
 * Cấu hình Chào xe thông minh (độ trễ tránh camera lùi + chế độ đi xe),
 * nút nhắc nhanh bằng giọng nói / MP3 (Chào khách, Dặn dò, Đến nơi)
 * và danh sách Phát nhanh nhạc 1 chạm theo thể loại yêu thích.
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class QuickAudio {
    public static final String PREF_GREET_DELAY_SEC = "greet_delay_sec";   // 0, 5, 10, 15 giây
    public static final String PREF_RIDE_MODE = "ride_mode";               // 0=Đi 1 mình, 1=Cùng gia đình, 2=Chở khách
    public static final String PREF_MP3_GREET = "mp3_greet_path";
    public static final String PREF_MP3_REMIND = "mp3_remind_path";
    public static final String PREF_MP3_ARRIVE = "mp3_arrive_path";

    public static final int[] DELAY_OPTIONS = {0, 5, 10, 15};
    public static final String[] DELAY_LABELS = {"Tắt", "5 giây", "10 giây", "15 giây"};

    public static final int RIDE_SOLO = 0;
    public static final int RIDE_FAMILY = 1;
    public static final int RIDE_PASSENGER = 2;
    public static final String[] RIDE_MODE_LABELS = {"Đi 1 mình", "Cùng gia đình", "Chở khách"};

    public static final class Announcement {
        public final String id;
        public final String prefKey;
        public final String title;
        public final String emoji;
        public final String defaultTts;

        public Announcement(String id, String prefKey, String title, String emoji, String defaultTts) {
            this.id = id;
            this.prefKey = prefKey;
            this.title = title;
            this.emoji = emoji;
            this.defaultTts = defaultTts;
        }
    }

    public static final Announcement[] ANNOUNCEMENTS = {
            new Announcement("greet", PREF_MP3_GREET, "Chào lên xe", "👋",
                    "Chào mừng mọi người lên xe! Chúc cả nhà có một chuyến đi thật an toàn và vui vẻ nhé."),
            new Announcement("remind", PREF_MP3_REMIND, "Dặn dò an toàn", "🦺",
                    "Mọi người nhớ cài dây an toàn và kiểm tra đóng kín cửa trước khi xe lăn bánh nhé."),
            new Announcement("arrive", PREF_MP3_ARRIVE, "Đến nơi · Kiểm tra đồ", "🧳",
                    "Xe đã đến nơi rồi. Mọi người nhớ kiểm tra điện thoại, ví tiền, hành lý và ghế sau trước khi mở cửa xuống xe nhé.")
    };

    public static final class QuickPlaylist {
        public final String id;
        public final String title;
        public final String emoji;
        public final String query;      // từ khoá phát nhạc (hoặc "radio:vov_gt" cho VOV tích hợp)
        public final boolean isRadio;

        public QuickPlaylist(String id, String title, String emoji, String query, boolean isRadio) {
            this.id = id;
            this.title = title;
            this.emoji = emoji;
            this.query = query;
            this.isRadio = isRadio;
        }
    }

    public static final QuickPlaylist[] PLAYLISTS = {
            new QuickPlaylist("vov_gt", "VOV Giao thông", "📻", "vov", true),
            new QuickPlaylist("kids", "Nhạc thiếu nhi cho bé", "🧸", "nhạc thiếu nhi vui nhộn cho bé", false),
            new QuickPlaylist("lofi", "Lofi lái xe ban đêm", "🌙", "nhạc lofi chill lái xe ban đêm", false),
            new QuickPlaylist("bolero", "Bolero / Trữ tình", "🎸", "nhạc bolero trữ tình hay nhất", false),
            new QuickPlaylist("vpop", "V-Pop thịnh hành", "🎧", "nhạc trẻ vpop remix hay nhất", false),
            new QuickPlaylist("highway", "Nhạc đường dài tỉnh táo", "⚡", "nhạc remix sôi động lái xe đường dài", false)
    };

    private QuickAudio() { }

    /** Chuẩn hoá độ trễ chào sang 1 trong các mốc DELAY_OPTIONS. */
    public static int delayIndex(int sec) {
        for (int i = 0; i < DELAY_OPTIONS.length; i++) if (DELAY_OPTIONS[i] == sec) return i;
        return 1;   // mặc định 5 giây tránh camera lùi
    }

    public static int normalizeDelaySec(int sec) {
        return DELAY_OPTIONS[delayIndex(sec)];
    }

    public static int normalizeRideMode(int mode) {
        return mode >= 0 && mode < RIDE_MODE_LABELS.length ? mode : RIDE_FAMILY;
    }

    /** Câu nhắc bổ sung theo chế độ đi xe (khi bắt đầu chào). */
    public static String rideModeSuffix(int rideMode) {
        int m = normalizeRideMode(rideMode);
        if (m == RIDE_FAMILY) return " Chúc cả nhà một chuyến đi vui vẻ và an toàn.";
        if (m == RIDE_PASSENGER) return " Quý khách vui lòng cài dây an toàn trước khi xe khởi hành.";
        return "";
    }

    /** Câu nhắc kiểm tra ghế sau / hành lý khi đến nơi theo chế độ đi xe. */
    public static String arriveReminder(int rideMode) {
        int m = normalizeRideMode(rideMode);
        if (m == RIDE_FAMILY) return "Đã tới nơi rồi, nhớ kiểm tra bé và đồ đạc ở ghế sau nhé.";
        if (m == RIDE_PASSENGER) return "Xe đã đến nơi, quý khách nhớ kiểm tra điện thoại, ví tiền và hành lý trước khi xuống xe ạ.";
        return "Đã đến nơi, nhớ kiểm tra điện thoại và đồ cá nhân trước khi xuống xe nhé.";
    }
}
