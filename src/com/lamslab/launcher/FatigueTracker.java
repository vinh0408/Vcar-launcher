package com.lamslab.launcher;

/**
 * Bộ đếm thời gian lái xe liên tục thông minh (3 trạng thái dừng):
 *  - Dừng siêu ngắn (< 3 phút: đèn đỏ, kẹt xe) → giữ nguyên đồng hồ phiên lái.
 *  - Dừng ngắn (3 – 15 phút: mua nước, nghe điện thoại) → tạm dừng đếm nhưng nối tiếp phiên khi chạy lại.
 *  - Nghỉ đủ / Chuyến mới (>= 15 phút hoặc đổi tài xế) → tự reset phiên lái về 0.
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class FatigueTracker {
    public static final float MOVING_KMH = 5.0f;
    public static final long ULTRA_SHORT_STOP_MS = 3L * 60_000L;    // < 3 phút
    public static final long NEW_TRIP_STOP_MS = 15L * 60_000L;      // >= 15 phút

    public static final int STOP_MOVING = 0;
    public static final int STOP_ULTRA_SHORT = 1;   // đèn đỏ / kẹt xe
    public static final int STOP_SHORT = 2;         // dừng mua nước / nghe máy (tạm ngưng đếm)
    public static final int STOP_RESTED = 3;        // đã nghỉ đủ → chuyến mới

    public static final int ALERT_NONE = 0;
    public static final int ALERT_90M = 1;
    public static final int ALERT_120M = 2;
    public static final int ALERT_180M = 3;

    private long drivingMs;
    private long lastTickMs = -1L;
    private long stoppedSinceMs = -1L;
    private int stopState = STOP_RESTED;
    private int lastAlertLevel = ALERT_NONE;

    public static final class Tick {
        public final long drivingMs;
        public final int stopState;
        public final int newAlertLevel;   // ALERT_* chỉ khác 0 đúng 1 lần khi vừa vượt mốc

        public Tick(long drivingMs, int stopState, int newAlertLevel) {
            this.drivingMs = drivingMs;
            this.stopState = stopState;
            this.newAlertLevel = newAlertLevel;
        }
    }

    /** Khôi phục phiên lái nếu thời gian tắt/ngủ máy ngắn hơn ngưỡng nghỉ đủ. */
    public void restore(long savedDrivingMs, long savedLastAtMs, long nowMs) {
        if (savedDrivingMs <= 0 || savedLastAtMs <= 0 || nowMs <= savedLastAtMs) return;
        long gap = nowMs - savedLastAtMs;
        if (gap < NEW_TRIP_STOP_MS) {
            drivingMs = savedDrivingMs;
            lastTickMs = nowMs;
            stoppedSinceMs = savedLastAtMs;
            stopState = gap < ULTRA_SHORT_STOP_MS ? STOP_ULTRA_SHORT : STOP_SHORT;
            lastAlertLevel = levelFor(drivingMs);
        } else {
            reset(nowMs);
        }
    }

    /** Đổi tài xế hoặc bắt đầu chuyến đi mới thủ công. */
    public void reset(long nowMs) {
        drivingMs = 0L;
        lastTickMs = nowMs;
        stoppedSinceMs = -1L;
        stopState = STOP_RESTED;
        lastAlertLevel = ALERT_NONE;
    }

    /** Cập nhật định kỳ mỗi giây (hoặc mỗi lần có mẫu tốc độ mới). */
    public Tick update(float speedKmh, long nowMs) {
        if (lastTickMs < 0 || nowMs < lastTickMs) {
            lastTickMs = nowMs;
            if (speedKmh >= MOVING_KMH) {
                stopState = STOP_MOVING;
                stoppedSinceMs = -1L;
            }
            return new Tick(drivingMs, stopState, ALERT_NONE);
        }

        long dt = nowMs - lastTickMs;
        lastTickMs = nowMs;
        // Bảo vệ trước bước nhảy thời gian quá lớn (vd thiết bị sleep > 15 phút)
        if (dt >= NEW_TRIP_STOP_MS) {
            reset(nowMs);
            if (speedKmh >= MOVING_KMH) stopState = STOP_MOVING;
            return new Tick(drivingMs, stopState, ALERT_NONE);
        }

        boolean moving = speedKmh >= MOVING_KMH;
        if (moving) {
            // Nếu trước đó chỉ dừng siêu ngắn (<3p) thì tính luôn như chạy liên tục (kẹt xe / đèn đỏ)
            if (stopState == STOP_MOVING || stopState == STOP_ULTRA_SHORT) {
                drivingMs += dt;
            } else if (stopState == STOP_RESTED) {
                drivingMs += dt;
            }
            // Nếu stopState == STOP_SHORT (3-15p): nối tiếp drivingMs trước đó, không cộng khoảng dừng
            stoppedSinceMs = -1L;
            stopState = STOP_MOVING;
        } else {
            if (drivingMs == 0L) {
                stopState = STOP_RESTED;
                stoppedSinceMs = -1L;
            } else {
                if (stoppedSinceMs < 0) stoppedSinceMs = nowMs - dt;
                long stoppedDur = nowMs - stoppedSinceMs;
                if (stoppedDur >= NEW_TRIP_STOP_MS) {
                    reset(nowMs);
                    return new Tick(0L, STOP_RESTED, ALERT_NONE);
                } else if (stoppedDur >= ULTRA_SHORT_STOP_MS) {
                    stopState = STOP_SHORT;
                } else {
                    // Dừng siêu ngắn (< 3 phút): vẫn tính vào phiên lái liên tục
                    drivingMs += dt;
                    stopState = STOP_ULTRA_SHORT;
                }
            }
        }

        int curLevel = levelFor(drivingMs);
        int fired = ALERT_NONE;
        if (curLevel > lastAlertLevel && moving) {
            lastAlertLevel = curLevel;
            fired = curLevel;
        }
        return new Tick(drivingMs, stopState, fired);
    }

    public long drivingMs() { return drivingMs; }
    public int stopState() { return stopState; }
    public int alertLevel() { return levelFor(drivingMs); }

    public static int levelFor(long ms) {
        long min = ms / 60_000L;
        if (min >= 180) return ALERT_180M;
        if (min >= 120) return ALERT_120M;
        if (min >= 90) return ALERT_90M;
        return ALERT_NONE;
    }

    /** Định dạng gọn cho chip (vd "0p", "42p", "1h25"). */
    public static String formatDuration(long ms) {
        long totalMin = Math.max(0L, ms / 60_000L);
        long h = totalMin / 60L;
        long m = totalMin % 60L;
        if (h == 0) return m + "p";
        return h + "h" + (m < 10 ? "0" : "") + m;
    }

    /** Mô tả trạng thái dừng hiện tại bằng tiếng Việt. */
    public static String stateLabel(int state) {
        switch (state) {
            case STOP_MOVING: return "Đang chạy";
            case STOP_ULTRA_SHORT: return "Dừng đèn đỏ / kẹt xe";
            case STOP_SHORT: return "Tạm dừng ngắn (nối tiếp phiên)";
            default: return "Sẵn sàng chuyến mới";
        }
    }

    /** Câu nhắc bằng giọng nói khi vừa chạm mốc mệt mỏi. */
    public static String alertSpeech(int level) {
        switch (level) {
            case ALERT_90M: return "Bác tài đã lái liên tục 1 tiếng rưỡi rồi, để ý giữ tỉnh táo nhé.";
            case ALERT_120M: return "Đã lái liên tục 2 tiếng rồi bác tài ơi, nên ghé trạm dừng nghỉ 15 phút cho khỏe.";
            case ALERT_180M: return "Cảnh báo mệt mỏi: bác tài đã lái 3 tiếng liên tục, hãy dừng nghỉ hoặc đổi tài xế ngay khi an toàn.";
            default: return "";
        }
    }
}
