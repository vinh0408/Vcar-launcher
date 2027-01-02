package com.lamslab.launcher;

import java.util.List;

/**
 * Nguồn thông tin đoạn đường kết hợp (tuỳ chọn ưu tiên VETC / Vietmap -> tự rơi về OpenStreetMap):
 *  - Mỗi nguồn ngoài (VETC, Vietmap) có công tắc bật/tắt riêng trong Cài đặt.
 *  - Khi ứng dụng ngoài đang chạy nền hoặc hiện bong bóng nổi và gửi dữ liệu mới trong vòng
 *    {@link #VETC_TTL_MS}, ưu tiên hiển thị tốc độ giới hạn & biển báo từ app ngoài,
 *    đồng thời vẫn giữ tên đường từ OpenStreetMap.
 *  - Khi tắt app ngoài hoặc hết hạn dữ liệu, tự động rơi về OpenStreetMap liền mạch.
 *
 * Thuần Java để chạy unit test trực tiếp.
 */
public final class CompositeRoadSource implements RoadSource {
    public static final String PREF_VETC_SPEED_MODE = "vetc_speed_mode";         // 0=Ưu tiên ngoài + OSM, 1=Chỉ OSM
    public static final String PREF_VETC_SPEED_ON = "vetc_speed_on";             // bật đọc từ VETC (mặc định true)
    public static final String PREF_VIETMAP_SPEED_ON = "vietmap_speed_on";       // bật đọc từ Vietmap (mặc định false - tuỳ chọn)
    public static final String PREF_COCCOC_SPEED_ON = "coccoc_speed_on";         // bật đọc từ Cốc Cốc Maps (mặc định false - tuỳ chọn)
    public static final String PREF_WAZE_SPEED_ON = "waze_speed_on";             // bật đọc từ Waze Mod Data API (mặc định false - tuỳ chọn)
    public static final String PREF_WAZE_BG_AUTO = "waze_bg_auto";               // tự chạy ngầm Waze Mod qua BackgroundSession v2 (mặc định true)
    public static final String PREF_VETC_READ_WINDOW = "vetc_read_window";       // đọc bong bóng nổi qua Trợ năng
    public static final String PREF_VETC_MUTE_DUP_VOICE = "vetc_mute_dup_voice"; // tắt giọng báo tốc độ trùng khi app ngoài đang chạy
    public static final String PREF_EXT_AUTOSTART = "ext_speed_autostart";       // 0=Tắt (mặc định), 1=Vietmap, 2=VETC, 3=Cốc Cốc, 4=Waze Mod

    public static final int MODE_VETC_FIRST = 0;
    public static final int MODE_OSM_ONLY = 1;
    public static final String[] MODE_LABELS = {"App ngoài + OSM", "Chỉ OSM"};

    public static final int AUTOSTART_OFF = 0;
    public static final int AUTOSTART_VIETMAP = 1;
    public static final int AUTOSTART_VETC = 2;
    public static final int AUTOSTART_COCCOC = 3;
    public static final int AUTOSTART_WAZE = 4;
    public static final String[] AUTOSTART_LABELS = {"Tắt", "Vietmap", "VETC", "Cốc Cốc", "Waze Mod"};

    /** Thời gian giữ hiệu lực dữ liệu ngoài sau lần cập nhật gần nhất (30 giây). */
    public static final long VETC_TTL_MS = 30000L;

    private final RoadSource fallback;
    private volatile boolean externalMasterEnabled;
    private volatile boolean vetcAllowed = true;
    private volatile boolean vietmapAllowed = false;
    private volatile boolean coccocAllowed = false;
    private volatile boolean wazeAllowed = false;

    private volatile Snapshot extSnap = Snapshot.EMPTY;
    private volatile long extUpdatedAtMs;
    private volatile String extSourceName = "";   // "Waze Mod", "Cốc Cốc Maps", "Vietmap" hoặc "VETC"
    private volatile String extChannel = "";      // "Data API", "Thông báo" hoặc "Bong bóng nổi"
    private volatile Runnable listener;

    public CompositeRoadSource(RoadSource fallback, boolean externalEnabled) {
        this.fallback = fallback;
        this.externalMasterEnabled = externalEnabled;
        if (this.fallback != null) {
            this.fallback.setListener(new Runnable() {
                @Override public void run() { notifyListener(); }
            });
        }
    }

    public static int normalizeAutostart(int v) {
        return v >= AUTOSTART_OFF && v <= AUTOSTART_WAZE ? v : AUTOSTART_OFF;
    }

    /** Tương thích ngược 3 tham số: cấu hình công tắc tổng + VETC + Vietmap. */
    public void configureExternal(boolean masterEnabled, boolean allowVetc, boolean allowVietmap) {
        configureExternal(masterEnabled, allowVetc, allowVietmap, coccocAllowed, wazeAllowed);
    }

    /** Tương thích ngược 4 tham số: cấu hình công tắc tổng + VETC + Vietmap + Cốc Cốc Maps. */
    public void configureExternal(boolean masterEnabled, boolean allowVetc, boolean allowVietmap, boolean allowCocCoc) {
        configureExternal(masterEnabled, allowVetc, allowVietmap, allowCocCoc, wazeAllowed);
    }

    /** Cấu hình công tắc tổng + công tắc riêng cho VETC, Vietmap, Cốc Cốc Maps và Waze Mod (Data API). */
    public void configureExternal(boolean masterEnabled, boolean allowVetc, boolean allowVietmap,
                                  boolean allowCocCoc, boolean allowWaze) {
        this.externalMasterEnabled = masterEnabled;
        this.vetcAllowed = allowVetc;
        this.vietmapAllowed = allowVietmap;
        this.coccocAllowed = allowCocCoc;
        this.wazeAllowed = allowWaze;
        if (!masterEnabled
                || ("VETC".equals(extSourceName) && !allowVetc)
                || ("Vietmap".equals(extSourceName) && !allowVietmap)
                || ("Cốc Cốc Maps".equals(extSourceName) && !allowCocCoc)
                || (WazeModParser.SOURCE_NAME.equals(extSourceName) && !allowWaze)) {
            clearExternal();
        } else {
            notifyListener();
        }
    }

    /** Tương thích ngược với v2.8.0: bật/tắt công tắc tổng nguồn ngoài. */
    public void setVetcEnabled(boolean enabled) {
        configureExternal(enabled, vetcAllowed, vietmapAllowed, coccocAllowed, wazeAllowed);
    }

    public boolean isVetcEnabled() {
        return externalMasterEnabled && vetcAllowed;
    }

    public boolean isVietmapEnabled() {
        return externalMasterEnabled && vietmapAllowed;
    }

    public boolean isCocCocEnabled() {
        return externalMasterEnabled && coccocAllowed;
    }

    public boolean isWazeEnabled() {
        return externalMasterEnabled && wazeAllowed;
    }

    public boolean isSourceAllowed(String sourceName) {
        if (!externalMasterEnabled) return false;
        if (WazeModParser.SOURCE_NAME.equals(sourceName)) return wazeAllowed;
        if ("Cốc Cốc Maps".equals(sourceName)) return coccocAllowed;
        if ("Vietmap".equals(sourceName)) return vietmapAllowed;
        if ("VETC".equals(sourceName)) return vetcAllowed;
        return false;
    }

    /** Tương thích ngược: đẩy dữ liệu từ VETC. */
    public void pushVetcSnapshot(Snapshot snap, String channel, long nowMs) {
        pushExternalSnapshot("VETC", snap, channel, nowMs);
    }

    /** Đẩy dữ liệu tốc độ / biển báo mới đọc từ nguồn ngoài ("Waze Mod", "Cốc Cốc Maps", "Vietmap" hoặc "VETC"). */
    public void pushExternalSnapshot(String sourceName, Snapshot snap, String channel, long nowMs) {
        if (snap == null || !isSourceAllowed(sourceName)) return;
        boolean authoritative = WazeModParser.SOURCE_NAME.equals(sourceName);
        boolean hasData = snap.speedLimit > 0 || !snap.upcoming.isEmpty() || snap.noPass || snap.resIn
                || (authoritative && snap.roadName != null && snap.roadName.length() > 0);
        if (!hasData) {
            if (authoritative) clearExternal(sourceName);
            return;
        }

        Snapshot prev = extSnap;
        boolean sameSourceFresh = !authoritative && sourceName.equals(extSourceName)
                && extUpdatedAtMs > 0 && nowMs >= extUpdatedAtMs && (nowMs - extUpdatedAtMs) <= VETC_TTL_MS;
        int lim = snap.speedLimit > 0 ? snap.speedLimit : (sameSourceFresh ? prev.speedLimit : 0);
        List<RoadAlerts.Alert> up = !snap.upcoming.isEmpty() ? snap.upcoming : (sameSourceFresh ? prev.upcoming : snap.upcoming);
        boolean noPass = snap.noPass || (sameSourceFresh && prev.noPass && snap.speedLimit <= 0);
        boolean resIn = snap.resIn || (sameSourceFresh && prev.resIn && snap.speedLimit <= 0);

        extSnap = new Snapshot(lim, snap.roadName, up, snap.sticky, noPass, resIn, nowMs);
        extUpdatedAtMs = nowMs;
        extSourceName = sourceName;
        extChannel = channel != null ? channel : "";
        notifyListener();
    }

    /** Xoá trạng thái nguồn ngoài ngay (hoặc chỉ xoá nếu khớp nguồn). */
    public void clearExternal(String sourceName) {
        if (extUpdatedAtMs == 0L) return;
        if (sourceName != null && sourceName.length() > 0 && !sourceName.equals(extSourceName)) return;
        clearExternal();
    }

    public void clearExternal() {
        if (extUpdatedAtMs == 0L && extSourceName.length() == 0) return;
        extSnap = Snapshot.EMPTY;
        extUpdatedAtMs = 0L;
        extSourceName = "";
        extChannel = "";
        notifyListener();
    }

    public void clearVetc() {
        clearExternal("VETC");
    }

    /** Có bất kỳ nguồn ngoài (Waze Mod / Cốc Cốc / Vietmap / VETC) nào đang còn dữ liệu tươi hay không. */
    public boolean isExternalActive(long nowMs) {
        return externalMasterEnabled && extUpdatedAtMs > 0 && extSourceName.length() > 0
                && isSourceAllowed(extSourceName)
                && nowMs >= extUpdatedAtMs && (nowMs - extUpdatedAtMs) <= VETC_TTL_MS;
    }

    public boolean isVetcActive(long nowMs) {
        return isExternalActive(nowMs);
    }

    public String activeExternalName(long nowMs) {
        return isExternalActive(nowMs) ? extSourceName : "";
    }

    @Override
    public String name() {
        if (externalMasterEnabled && extUpdatedAtMs > 0 && extSourceName.length() > 0
                && (extSnap.speedLimit > 0 || !extSnap.upcoming.isEmpty())) {
            return extSourceName;
        }
        return fallback != null ? fallback.name() : "OSM";
    }

    public String activeName(long nowMs) {
        if (isExternalActive(nowMs)) return extSourceName;
        return fallback != null ? fallback.name() : "OSM";
    }

    @Override
    public boolean isEnabled() {
        return (externalMasterEnabled && (vetcAllowed || vietmapAllowed || coccocAllowed || wazeAllowed))
                || (fallback != null && fallback.isEnabled());
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (fallback != null) fallback.setEnabled(enabled);
    }

    @Override
    public boolean isActive(long nowMs) {
        return isExternalActive(nowMs) || (fallback != null && fallback.isActive(nowMs));
    }

    @Override
    public Snapshot current() {
        return currentAt(extUpdatedAtMs > 0 ? extUpdatedAtMs : 0L, false);
    }

    /** Lấy ảnh chụp ưu tiên app ngoài tại thời điểm nowMs (nếu quá hạn -> fallback OSM). */
    public Snapshot currentAt(long nowMs) {
        return currentAt(nowMs, true);
    }

    private Snapshot currentAt(long nowMs, boolean checkExpiry) {
        Snapshot fb = fallback != null ? fallback.current() : Snapshot.EMPTY;
        boolean useExt = externalMasterEnabled && extUpdatedAtMs > 0 && isSourceAllowed(extSourceName)
                && (!checkExpiry || (nowMs >= extUpdatedAtMs && (nowMs - extUpdatedAtMs) <= VETC_TTL_MS));
        if (!useExt) return fb;

        Snapshot v = extSnap;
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
        if (extUpdatedAtMs > 0 && nowMs - extUpdatedAtMs > VETC_TTL_MS) {
            clearExternal();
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
        if (isExternalActive(nowMs)) {
            sb.append(extSourceName).append(" đang hoạt động");
            if (extChannel.length() > 0) sb.append(" (").append(extChannel).append(")");
            if (extSnap.speedLimit > 0) sb.append(" · ").append(extSnap.speedLimit).append(" km/h");
            if (!extSnap.upcoming.isEmpty()) sb.append(" · ").append(extSnap.upcoming.size()).append(" biển sắp tới");
        } else if (externalMasterEnabled && (vetcAllowed || vietmapAllowed || coccocAllowed || wazeAllowed)) {
            StringBuilder activeList = new StringBuilder();
            if (wazeAllowed) activeList.append("Waze Mod");
            if (coccocAllowed) { if (activeList.length() > 0) activeList.append(" / "); activeList.append("Cốc Cốc Maps"); }
            if (vietmapAllowed) { if (activeList.length() > 0) activeList.append(" / "); activeList.append("Vietmap"); }
            if (vetcAllowed) { if (activeList.length() > 0) activeList.append(" / "); activeList.append("VETC"); }
            sb.append("Đang chờ tín hiệu từ ").append(activeList);
        } else {
            sb.append("Nguồn app ngoài đang tắt");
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
