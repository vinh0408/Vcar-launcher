package com.lamslab.launcher;

import android.content.SharedPreferences;

import java.io.File;
import java.util.Collections;
import java.util.List;

/**
 * Điểm mở rộng kết nối máy chủ tuỳ chọn.
 * Bản công khai mặc định hoạt động hoàn toàn cục bộ: không có URL máy chủ, không endpoint,
 * không thực hiện lời gọi mạng nào và {@link #connected()} luôn trả về {@code false}.
 *
 * Người dùng hoặc tổ chức muốn tích hợp máy chủ riêng (AI proxy, OTA, đồng bộ ảnh/OBD/cảnh báo đỗ xe)
 * có thể hiện thực lại các phương thức trong lớp này.
 */
final class CloudClient {
    static final String PREF_TOKEN = "cloud_token";
    static final String PREF_NAME = "cloud_name";
    private static final String PREF_OTA_URL = "gh_ota_url";
    private static final String PREF_OTA_SHA = "gh_ota_sha256";
    private static SharedPreferences prefs;
    private static volatile String currentVersionName = "";
    private static volatile String lastDownloadUrl = "";
    private static volatile String lastSha256 = "";

    static void init(SharedPreferences p) {
        prefs = p;
        if (p != null) {
            lastDownloadUrl = p.getString(PREF_OTA_URL, "");
            lastSha256 = p.getString(PREF_OTA_SHA, "");
        }
    }

    static void setVersionName(String v) {
        currentVersionName = v != null ? v : "";
    }

    static boolean connected() { return false; }

    static String deviceName() { return ""; }

    static void clearToken() { }

    interface Progress { void on(long done, long total); }

    static final class Pair {
        String pairId = "", userCode = "", approveUrl = "", qrUrl = "", error = "Chưa cấu hình máy chủ";
        int interval = 3, expiresIn = 600;
    }

    static Pair pairStart(String deviceName, int versionCode) { return new Pair(); }

    static final class Poll {
        String status = "error", token = "", name = "", error = "Chưa cấu hình máy chủ";
    }

    static Poll pairPoll(String pairId) { return new Poll(); }

    static byte[] fetchBytes(String url) { return null; }

    static GeminiClient.Reply ai(String system, List<GeminiClient.Turn> history, String model) {
        GeminiClient.Reply r = new GeminiClient.Reply();
        r.error = "Chưa cấu hình máy chủ";
        return r;
    }

    static final class Update {
        boolean available;
        int versionCode;
        String versionName = "", notes = "", sha256 = "", error = null;
        long size;
        String carProfile;
        boolean carProfileClear;
    }

    static Update checkUpdate(int vc) {
        boolean wantAosp = android.os.Process.myUid() == android.os.Process.SYSTEM_UID;
        GitHubUpdate.Info gh = GitHubUpdate.checkLatest(vc, currentVersionName, wantAosp);
        Update u = new Update();
        u.error = gh.error;
        u.available = gh.available;
        u.versionCode = gh.versionCode;
        u.versionName = gh.versionName;
        u.notes = gh.notes;
        u.sha256 = gh.sha256;
        u.size = gh.size;
        if (gh.error == null) {
            lastDownloadUrl = gh.available ? gh.downloadUrl : "";
            lastSha256 = gh.available ? gh.sha256 : "";
            SharedPreferences p = prefs;
            if (p != null) {
                p.edit().putString(PREF_OTA_URL, lastDownloadUrl).putString(PREF_OTA_SHA, lastSha256).apply();
            }
        }
        return u;
    }

    static String downloadApk(File dest, final Progress pg) {
        String url = lastDownloadUrl;
        String sha = lastSha256;
        if (url == null || url.length() == 0) {
            boolean wantAosp = android.os.Process.myUid() == android.os.Process.SYSTEM_UID;
            GitHubUpdate.Info gh = GitHubUpdate.checkLatest(0, currentVersionName, wantAosp);
            if (gh.error != null) return gh.error;
            url = gh.downloadUrl;
            sha = gh.sha256;
            lastDownloadUrl = url;
            lastSha256 = sha;
        }
        return GitHubUpdate.downloadApk(url, dest, sha, pg == null ? null : new GitHubUpdate.Progress() {
            public void on(long done, long total) { pg.on(done, total); }
        });
    }

    static int uploadObd(String json) { return 0; }

    static final class Addon {
        String pkg = "", title = "", versionName = "", notes = "", sha256 = "";
        int versionCode;
        long size;
    }

    static List<Addon> addons() { return Collections.emptyList(); }

    static String downloadAddon(Addon a, File dest) { return "Chưa cấu hình máy chủ"; }

    static int postAlert(String json) { return 0; }

    static CaptureUpload.Transport captureTransport() {
        return new CaptureUpload.TransportV2() {
            @Override public CaptureUpload.InitResult init(String kind, String mime, long bytes, int durationS, int w, int h, String note) {
                CaptureUpload.InitResult r = new CaptureUpload.InitResult();
                r.error = "Chưa cấu hình máy chủ";
                return r;
            }
            @Override public CaptureUpload.InitResult init(String kind, String mime, long bytes, int durationS, int w, int h, String note, String name, String sha1) {
                CaptureUpload.InitResult r = new CaptureUpload.InitResult();
                r.error = "Chưa cấu hình máy chủ";
                return r;
            }
            @Override public CaptureUpload.PartResult uploadPart(String id, int partNumber, byte[] data, int offset, int length) {
                CaptureUpload.PartResult r = new CaptureUpload.PartResult();
                r.error = "Chưa cấu hình máy chủ";
                return r;
            }
            @Override public CaptureUpload.CompleteResult complete(String id) {
                CaptureUpload.CompleteResult r = new CaptureUpload.CompleteResult();
                r.error = "Chưa cấu hình máy chủ";
                return r;
            }
        };
    }

    static final class PhotoItem { String sha1 = "", url = ""; int bytes; }

    static final class PhotoList {
        List<PhotoItem> items = Collections.emptyList();
        String error = "Chưa cấu hình máy chủ";
    }

    static PhotoList photos() { return new PhotoList(); }

    static String downloadPhoto(PhotoItem it, File dest) { return "Chưa cấu hình máy chủ"; }

    private CloudClient() { }
}
