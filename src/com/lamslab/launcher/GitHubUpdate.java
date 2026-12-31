package com.lamslab.launcher;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kiểm tra và tải bản cập nhật APK từ GitHub Releases (thuần Java, không cần thư viện ngoài).
 * Dùng chung với cơ chế tự cập nhật an toàn trong {@link SysFeatures.AutoUpdate} và {@link CloudClient}.
 */
public final class GitHubUpdate {
    public static final String DEFAULT_LATEST_URL =
            "https://api.github.com/repos/vinh0408/Vcar-launcher/releases/latest";
    private static final String USER_AGENT = "VcarLauncher-OTA";
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;
    private static final int MAX_REDIRECTS = 5;
    private static final Pattern VC_PATTERN = Pattern.compile("versionCode[^0-9]{1,8}([0-9]{1,9})");
    private static final Pattern SHA_PATTERN = Pattern.compile("\\b([0-9a-fA-F]{64})\\b");

    public interface Progress {
        void on(long done, long total);
    }

    public static final class Info {
        public boolean available;
        public int versionCode;
        public String versionName = "";
        public String notes = "";
        public String downloadUrl = "";
        public String sha256 = "";
        public long size;
        public String error;
    }

    private GitHubUpdate() { }

    /** Kiểm tra bản mới nhất từ GitHub Releases API (bản thường). */
    public static Info checkLatest(int currentVc, String currentVersionName) {
        return checkUrl(DEFAULT_LATEST_URL, currentVc, currentVersionName, false);
    }

    /** Kiểm tra bản mới nhất từ GitHub Releases API, tự khớp đúng biến thể thường hoặc AOSP-PiP. */
    public static Info checkLatest(int currentVc, String currentVersionName, boolean wantAospPip) {
        return checkUrl(DEFAULT_LATEST_URL, currentVc, currentVersionName, wantAospPip);
    }

    public static Info checkUrl(String apiUrl, int currentVc, String currentVersionName) {
        return checkUrl(apiUrl, currentVc, currentVersionName, false);
    }

    public static Info checkUrl(String apiUrl, int currentVc, String currentVersionName, boolean wantAospPip) {
        Info out = new Info();
        HttpURLConnection conn = null;
        try {
            conn = openGet(apiUrl, "application/vnd.github+json");
            int code = conn.getResponseCode();
            if (code == 404) {
                out.available = false;
                return out;
            }
            if (code < 200 || code >= 300) {
                out.error = "GitHub HTTP " + code;
                return out;
            }
            String body = readUtf8(conn.getInputStream(), 512 * 1024);
            return parseReleaseJson(body, currentVc, currentVersionName, wantAospPip);
        } catch (Throwable t) {
            out.error = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            return out;
        } finally {
            if (conn != null) try { conn.disconnect(); } catch (Throwable ignored) { }
        }
    }

    /** Phân tích JSON của GitHub Release (thuần Java để chạy unit test không cần mạng/Android). */
    public static Info parseReleaseJson(String json, int currentVc, String currentVersionName) {
        return parseReleaseJson(json, currentVc, currentVersionName, false);
    }

    @SuppressWarnings("unchecked")
    public static Info parseReleaseJson(String json, int currentVc, String currentVersionName, boolean wantAospPip) {
        Info info = new Info();
        if (json == null || json.trim().length() == 0) {
            info.error = "Phản hồi rỗng";
            return info;
        }
        Object rootObj;
        try {
            rootObj = MiniJson.parse(json);
        } catch (Throwable t) {
            info.error = "JSON không hợp lệ";
            return info;
        }
        if (!(rootObj instanceof Map)) {
            info.error = "JSON không phải object";
            return info;
        }
        Map<String, Object> root = (Map<String, Object>) rootObj;
        if (Boolean.TRUE.equals(root.get("draft")) || Boolean.TRUE.equals(root.get("prerelease"))) {
            info.available = false;
            return info;
        }

        String tag = str(root.get("tag_name"));
        String ver = normalizeVersion(tag);
        String body = str(root.get("body"));
        info.versionName = ver;
        info.notes = body;

        String apkUrl = "", sha256 = "";
        long apkSize = 0L;
        Object assetsObj = root.get("assets");
        if (assetsObj instanceof List) {
            List<Object> assets = (List<Object>) assetsObj;
            for (int pass = 0; pass < 3 && apkUrl.length() == 0; pass++) {
                for (Object ao : assets) {
                    if (!(ao instanceof Map)) continue;
                    Map<String, Object> a = (Map<String, Object>) ao;
                    String name = str(a.get("name"));
                    String low = name.toLowerCase(Locale.ROOT);
                    if (!low.endsWith(".apk")) continue;
                    boolean isAosp = low.contains("aosp-pip") || low.contains("aosp_pip");
                    if (pass == 0 && (!low.startsWith("vcarlauncher") || isAosp != wantAospPip)) continue;
                    if (pass == 1 && isAosp != wantAospPip) continue;
                    if (pass == 2 && wantAospPip) continue;   // bản AOSP-PiP không rơi về bản thường sai chữ ký
                    String dl = str(a.get("browser_download_url"));
                    if (!dl.startsWith("https://")) continue;
                    apkUrl = dl;
                    apkSize = numLong(a.get("size"));
                    sha256 = extractSha256(str(a.get("digest")));
                    break;
                }
            }
        }
        if (sha256.length() == 0) sha256 = extractSha256(body);

        info.downloadUrl = apkUrl;
        info.size = apkSize;
        info.sha256 = sha256;

        int parsedVc = extractVersionCode(body);
        boolean semverNewer = compareSemver(ver, currentVersionName) > 0;
        if (parsedVc > 0) {
            info.versionCode = parsedVc;
            info.available = apkUrl.length() > 0 && (parsedVc > currentVc || (parsedVc == currentVc && semverNewer));
        } else {
            info.available = apkUrl.length() > 0 && semverNewer;
            info.versionCode = info.available ? Math.max(currentVc + 1, 1) : currentVc;
        }
        return info;
    }

    /** Tải file APK với tiến độ + kiểm tra SHA-256 (trả về null nếu thành công). */
    public static String downloadApk(String url, File dest, String expectedSha256, Progress pg) {
        if (url == null || !url.startsWith("https://")) return "Thiếu đường dẫn tải bản cập nhật";
        if (dest == null) return "Đích lưu tệp không hợp lệ";
        HttpURLConnection conn = null;
        InputStream in = null;
        FileOutputStream fos = null;
        try {
            conn = openGet(url, "application/octet-stream");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return "Tải thất bại (HTTP " + code + ")";
            long total = conn.getContentLength();
            in = conn.getInputStream();
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            fos = new FileOutputStream(dest);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[16384];
            long done = 0L;
            int n;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                md.update(buf, 0, n);
                done += n;
                if (pg != null) pg.on(done, total);
            }
            fos.flush();
            fos.close();
            fos = null;
            String actualSha = hex(md.digest());
            String want = extractSha256(expectedSha256);
            if (want.length() == 64 && !want.equalsIgnoreCase(actualSha)) {
                dest.delete();
                return "Tệp cập nhật không khớp SHA-256";
            }
            return null;
        } catch (Throwable t) {
            try { dest.delete(); } catch (Throwable ignored) { }
            return "Lỗi tải cập nhật: " + (t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
        } finally {
            if (fos != null) try { fos.close(); } catch (Throwable ignored) { }
            if (in != null) try { in.close(); } catch (Throwable ignored) { }
            if (conn != null) try { conn.disconnect(); } catch (Throwable ignored) { }
        }
    }

    public static String normalizeVersion(String tag) {
        if (tag == null) return "";
        String t = tag.trim();
        if (t.length() > 0 && (t.charAt(0) == 'v' || t.charAt(0) == 'V')) t = t.substring(1);
        return t.trim();
    }

    /** So sánh 2 chuỗi phiên bản dạng x.y.z (trả >0 nếu a > b, <0 nếu a < b, 0 nếu bằng). */
    public static int compareSemver(String a, String b) {
        int[] pa = parseSemver(normalizeVersion(a));
        int[] pb = parseSemver(normalizeVersion(b));
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? pa[i] : 0;
            int vb = i < pb.length ? pb[i] : 0;
            if (va != vb) return va > vb ? 1 : -1;
        }
        return 0;
    }

    public static int extractVersionCode(String text) {
        if (text == null || text.length() == 0) return 0;
        Matcher m = VC_PATTERN.matcher(text);
        if (!m.find()) return 0;
        try { return Integer.parseInt(m.group(1)); } catch (Throwable ignored) { return 0; }
    }

    public static String extractSha256(String text) {
        if (text == null || text.length() == 0) return "";
        Matcher m = SHA_PATTERN.matcher(text);
        return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
    }

    private static int[] parseSemver(String s) {
        if (s == null || s.length() == 0) return new int[0];
        String core = s.split("[-+]")[0];
        String[] parts = core.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String digits = parts[i].replaceAll("[^0-9]", "");
            if (digits.length() > 0) {
                try { out[i] = Integer.parseInt(digits); } catch (Throwable ignored) { }
            }
        }
        return out;
    }

    private static HttpURLConnection openGet(String urlStr, String accept) throws Exception {
        String cur = urlStr;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            c.setRequestMethod("GET");
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(CONNECT_TIMEOUT_MS);
            c.setReadTimeout(READ_TIMEOUT_MS);
            c.setRequestProperty("User-Agent", USER_AGENT);
            if (accept != null) c.setRequestProperty("Accept", accept);
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || !loc.startsWith("https://")) throw new IllegalStateException("Chuyển hướng không an toàn");
                cur = loc;
                continue;
            }
            return c;
        }
        throw new IllegalStateException("Quá nhiều chuyển hướng HTTP");
    }

    private static String readUtf8(InputStream in, int maxBytes) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > maxBytes) throw new IllegalStateException("Phản hồi quá lớn");
            bos.write(buf, 0, n);
        }
        return new String(bos.toByteArray(), "UTF-8");
    }

    private static String hex(byte[] b) {
        char[] h = "0123456789abcdef".toCharArray();
        char[] out = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            int v = b[i] & 0xFF;
            out[i * 2] = h[v >>> 4];
            out[i * 2 + 1] = h[v & 0x0F];
        }
        return new String(out);
    }

    private static String str(Object o) { return o instanceof String ? ((String) o).trim() : ""; }

    private static long numLong(Object o) { return o instanceof Number ? ((Number) o).longValue() : 0L; }
}
