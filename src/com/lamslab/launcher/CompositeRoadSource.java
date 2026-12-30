package com.lamslab.launcher;

import java.util.List;

/**
 * Nguồn thông tin đoạn đường kết hợp (VETC ưu tiên -> tự rơi về OpenStreetMap):
 *  - Khi ứng dụng VETC đang bật "Cảnh báo tốc độ" (chạy nền hoặc bong bóng nổi) và gửi dữ liệu mới
 *    trong vòng {@link #VETC_TTL_MS}, ưu tiên hiển thị tốc độ giới hạn & biển báo từ VETC,
 *    đồng thời vẫn giữ tên đường từ OpenStreetMap để giao diện đầy đủ nhất.
 *  - Khi VETC không chạy hoặc hết hạn dữ liệu, tự động rơi về OpenStreetMap liền mạch.
 *
 * Thuần Java để chạy unit test trực tiếp.
 */
public final class CompositeRoadSource implements RoadSource {
    public static final String PREF_VETC_SPEED_MODE = "vetc_speed_mode";     // 0=Ưu tiên VETC + OSM, 1=Chỉ OSM
    public static final String PREF_VETC_READ_WINDOW = "vetc_read_window";   // đọc bong bóng nổi VETC qua Trợ năng
    public static final String PREF_VETC_MUTE_DUP_VOICE = "vetc_mute_dup_voice"; // tắt giọng báo tốc độ trùng khi VETC đang chạy

    public static final int MODE_VETC_FIRST = 0;
    public static final int MODE_OSM_ONLY = 1;
    public static final String[] MODE_LABELS = {"VETC + OSM", "Chỉ OSM"};

    /** Thời gian giữ hiệu lực dữ liệu VETC sau lần cập nhật gần nhất (30 giây). */
    public static final long VETC_TTL_MS = 30000L;

    private final RoadSource fallback;
    private volatile boolean vetcEnabled;
    private volatile Snapshot vetcSnap = Snapshot.EMPTY;
    private volatile long vetcUpdatedAtMs;
    private volatile String vetcChannel = "";   // "Thông báo" hoặc "Bong bóng nổi"
    private volatile Runnable listener;

    public CompositeRoadSource(RoadSource fallback, boolean vetcEnabled) {
        this.fallback = fallback;
        this.vetcEnabled = vetcEnabled;
        if (this.fallback != null) {
            this.fallback.setListener(new Runnable() {
                @Override public void run() { notifyListener(); }
            });
        }
    }

    public void setVetcEnabled(boolean enabled) {
        this.vetcEnabled = enabled;
        if (!enabled) {
            vetcSnap = Snapshot.EMPTY;
            vetcUpdatedAtMs = 0L;
            vetcChannel = "";
        }
        notifyListener();
    }

    public boolean isVetcEnabled() {
        return vetcEnabled;
    }

    /** Đẩy dữ liệu tốc độ / biển báo mới đọc từ VETC (từ luồng chính hoặc dịch vụ). */
    public void pushVetcSnapshot(Snapshot snap, String channel, long nowMs) {
        if (!vetcEnabled || snap == null) return;
        boolean hasData = snap.speedLimit > 0 || !snap.upcoming.isEmpty() || snap.noPass || snap.resIn;
        if (!hasData) return;

        // Giữ tốc độ giới hạn gần nhất nếu sự kiện chỉ chứa biển báo phụ (vd vừa báo camera/khu dân cư)
        Snapshot prev = vetcSnap;
        boolean prevFresh = vetcUpdatedAtMs > 0 && nowMs - vetcUpdatedAtMs <= VETC_TTL_MS;
        int lim = snap.speedLimit > 0 ? snap.speedLimit : (prevFresh ? prev.speedLimit : 0);
        List<RoadAlerts.Alert> up = !snap.upcoming.isEmpty() ? snap.upcoming : (prevFresh ? prev.upcoming : snap.upcoming);
        boolean noPass = snap.noPass || (prevFresh && prev.noPass && snap.speedLimit <= 0);
        boolean resIn = snap.resIn || (prevFresh && prev.resIn && snap.speedLimit <= 0);

        vetcSnap = new Snapshot(lim, snap.roadName, up, snap.sticky, noPass, resIn, nowMs);
        vetcUpdatedAtMs = nowMs;
        vetcChannel = channel != null ? channel : "";
        notifyListener();
    }

    /** Xoá trạng thái VETC ngay (vd khi thông báo VETC bị đóng). */
    public void clearVetc() {
        if (vetcUpdatedAtMs == 0L) return;
        vetcSnap = Snapshot.EMPTY;
        vetcUpdatedAtMs = 0L;
        vetcChannel = "";
        notifyListener();
    }

    /** VETC đang còn dữ liệu tươi hay không. */
    public boolean isVetcActive(long nowMs) {
        return vetcEnabled && vetcUpdatedAtMs > 0 && nowMs >= vetcUpdatedAtMs && (nowMs - vetcUpdatedAtMs) <= VETC_TTL_MS;
    }

    @Override
    public String name() {
        // Khi VETC đang có dữ liệu (chưa quá hạn) thì gắn nhãn "VETC", ngược lại dùng tên fallback ("OSM")
        if (vetcEnabled && vetcUpdatedAtMs > 0 && vetcSnap.speedLimit > 0) return "VETC";
        return fallback != null ? fallback.name() : "OSM";
    }

    public String activeName(long nowMs) {
        if (isVetcActive(nowMs)) return "VETC";
        return fallback != null ? fallback.name() : "OSM";
    }

    @Override
    public boolean isEnabled() {
        return vetcEnabled || (fallback != null && fallback.isEnabled());
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (fallback != null) fallback.setEnabled(enabled);
    }

    @Override
    public boolean isActive(long nowMs) {
        return isVetcActive(nowMs) || (fallback != null && fallback.isActive(nowMs));
    }

    @Override
    public Snapshot current() {
        return currentAt(vetcUpdatedAtMs > 0 ? vetcUpdatedAtMs : 0L, false);
    }

    /** Lấy ảnh chụp ưu tiên VETC tại thời điểm nowMs (nếu VETC quá hạn -> fallback OSM). */
    public Snapshot currentAt(long nowMs) {
        return currentAt(nowMs, true);
    }

    private Snapshot currentAt(long nowMs, boolean checkExpiry) {
        Snapshot fb = fallback != null ? fallback.current() : Snapshot.EMPTY;
        boolean useVetc = vetcEnabled && vetcUpdatedAtMs > 0
                && (!checkExpiry || (nowMs >= vetcUpdatedAtMs && (nowMs - vetcUpdatedAtMs) <= VETC_TTL_MS));
        if (!useVetc) return fb;

        Snapshot v = vetcSnap;
        int lim = v.speedLimit > 0 ? v.speedLimit : fb.speedLimit;
        String roadName = (v.roadName != null && v.roadName.length() > 0) ? v.roadName : fb.roadName;
        List<RoadAlerts.Alert> upcoming = !v.upcoming.isEmpty() ? v.upcoming : fb.upcoming;
        List<RoadAlerts.Alert> sticky = !v.sticky.isEmpty() ? v.sticky : fb.sticky;
        boolean noPass = v.noPass || fb.noPass;
        boolean resIn = v.resIn || fb.resIn;
        long updatedAt = Math.max(v.updatedAtMs, fb.updatedAtMs);
        return new Snapshot(lim, roadName, upcoming, sticky, noPass, resIn, updatedAt);
    }

    @Override
    public void onLocation(double lat, double lon, float bearing, float speedKmh, long nowMs) {
        // Nếu VETC đã hết hạn quá lâu -> xoá để trả nhãn name() về OSM
        if (vetcUpdatedAtMs > 0 && nowMs - vetcUpdatedAtMs > VETC_TTL_MS) {
            vetcSnap = Snapshot.EMPTY;
            vetcUpdatedAtMs = 0L;
            vetcChannel = "";
            notifyListener();
        }
        if (fallback != null) fallback.onLocation(lat, lon, bearing, speedKmh, nowMs);
    }

    @Override
    public void setListener(Runnable onChange) {
        this.listener = onChange;
    }

    @Override
    public String statusText(long nowMs) {
        StringBuilder sb = new StringBuilder();
        if (isVetcActive(nowMs)) {
            sb.append("VETC đang hoạt động");
            if (vetcChannel.length() > 0) sb.append(" (").append(vetcChannel).append(")");
            if (vetcSnap.speedLimit > 0) sb.append(" · ").append(vetcSnap.speedLimit).append(" km/h");
            if (!vetcSnap.upcoming.isEmpty()) sb.append(" · ").append(vetcSnap.upcoming.size()).append(" biển sắp tới");
        } else if (vetcEnabled) {
            sb.append("VETC đang chờ (mở VETC → Cảnh báo tốc độ → Bắt đầu, rồi bấm Home)");
        } else {
            sb.append("VETC tắt");
        }
        if (fallback != null) {
            sb.append("\nDự phòng: ").append(fallback.statusText(nowMs));
        }
        return sb.toString();
    }

    @Override
    public void close() {
        if (fallback != null) fallback.close();
    }

    private void notifyListener() {
        Runnable r = listener;
        if (r != null) r.run();
    }
}
