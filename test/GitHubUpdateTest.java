import com.lamslab.launcher.GitHubUpdate;

/** Unit test thuần Java cho GitHubUpdate (parse JSON release, semver, versionCode, SHA-256). */
public class GitHubUpdateTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        check(GitHubUpdate.compareSemver("v2.4.0", "2.3.70") > 0, "semver v2.4.0 > 2.3.70");
        check(GitHubUpdate.compareSemver("2.3.70", "v2.3.70") == 0, "semver equal with v prefix");
        check(GitHubUpdate.compareSemver("2.3.69", "2.3.70") < 0, "semver 2.3.69 < 2.3.70");
        check(GitHubUpdate.compareSemver("2.4", "2.3.99") > 0, "semver 2.4 > 2.3.99");

        check(GitHubUpdate.extractVersionCode("Version: `2.4.0` (versionCode `197`)") == 197, "extract versionCode backticks");
        check(GitHubUpdate.extractVersionCode("no version code here") == 0, "extract versionCode missing");

        String sha = "846954d687265eb92084471b20e1ef35d93f571661ccde5f631e7416e38c86b1";
        check(sha.equals(GitHubUpdate.extractSha256("sha256:" + sha)), "extract sha256 from digest");
        check("".equals(GitHubUpdate.extractSha256("short")), "ignore invalid sha256");

        String relJson = "{"
                + "\"tag_name\":\"v2.4.0\","
                + "\"draft\":false,"
                + "\"prerelease\":false,"
                + "\"body\":\"## Vcar Launcher v2.4.0\\n- **Version:** `2.4.0` (versionCode `197`)\","
                + "\"assets\":["
                + "{\"name\":\"VcarLauncher-v2.4.0-release.apk.sha256\",\"size\":99,\"browser_download_url\":\"https://github.com/vinh0408/Vcar-launcher/releases/download/v2.4.0/VcarLauncher-v2.4.0-release.apk.sha256\"},"
                + "{\"name\":\"VcarLauncher-v2.4.0-release.apk\",\"size\":4628717,\"digest\":\"sha256:" + sha + "\",\"browser_download_url\":\"https://github.com/vinh0408/Vcar-launcher/releases/download/v2.4.0/VcarLauncher-v2.4.0-release.apk\"}"
                + "]}";

        GitHubUpdate.Info newer = GitHubUpdate.parseReleaseJson(relJson, 196, "2.3.70");
        check(newer.error == null, "newer release has no error");
        check(newer.available, "newer release is available");
        check(newer.versionCode == 197, "parsed versionCode 197");
        check("2.4.0".equals(newer.versionName), "parsed versionName 2.4.0");
        check(newer.downloadUrl.endsWith("VcarLauncher-v2.4.0-release.apk"), "picked VcarLauncher apk asset");
        check(sha.equals(newer.sha256), "parsed asset sha256");
        check(newer.size == 4628717L, "parsed asset size");

        GitHubUpdate.Info same = GitHubUpdate.parseReleaseJson(relJson, 197, "2.4.0");
        check(!same.available, "same versionCode+semver is not available");

        String preJson = relJson.replace("\"prerelease\":false", "\"prerelease\":true");
        GitHubUpdate.Info pre = GitHubUpdate.parseReleaseJson(preJson, 196, "2.3.70");
        check(!pre.available && pre.error == null, "prerelease is skipped");

        String noVcJson = "{\"tag_name\":\"v2.5.0\",\"draft\":false,\"prerelease\":false,\"body\":\"Release notes\","
                + "\"assets\":[{\"name\":\"app.apk\",\"size\":1024,\"browser_download_url\":\"https://example.com/app.apk\"}]}";
        GitHubUpdate.Info fallbackVc = GitHubUpdate.parseReleaseJson(noVcJson, 196, "2.4.0");
        check(fallbackVc.available && fallbackVc.versionCode == 197, "semver newer without versionCode synthesizes vc+1");

        GitHubUpdate.Info bad = GitHubUpdate.parseReleaseJson("{bad json", 196, "2.3.70");
        check(bad.error != null && !bad.available, "invalid json returns error");

        // Dual-APK release: AOSP-PiP listed alphabetically first, standard second
        String dualJson = "{"
                + "\"tag_name\":\"v3.1.0\","
                + "\"draft\":false,"
                + "\"prerelease\":false,"
                + "\"body\":\"## Vcar Launcher v3.1.0\\n- **Version:** `3.1.0` (versionCode `209`)\","
                + "\"assets\":["
                + "{\"name\":\"VcarLauncher-v3.1.0-AOSP-PiP-release.apk\",\"size\":5200000,\"browser_download_url\":\"https://github.com/vinh0408/Vcar-launcher/releases/download/v3.1.0/VcarLauncher-v3.1.0-AOSP-PiP-release.apk\"},"
                + "{\"name\":\"VcarLauncher-v3.1.0-release.apk\",\"size\":5100000,\"browser_download_url\":\"https://github.com/vinh0408/Vcar-launcher/releases/download/v3.1.0/VcarLauncher-v3.1.0-release.apk\"}"
                + "]}";
        GitHubUpdate.Info stdPick = GitHubUpdate.parseReleaseJson(dualJson, 208, "3.0.0", false);
        check(stdPick.available && stdPick.downloadUrl.endsWith("VcarLauncher-v3.1.0-release.apk"), "standard build skips AOSP-PiP APK");
        GitHubUpdate.Info aospPick = GitHubUpdate.parseReleaseJson(dualJson, 208, "3.0.0", true);
        check(aospPick.available && aospPick.downloadUrl.endsWith("VcarLauncher-v3.1.0-AOSP-PiP-release.apk"), "AOSP-PiP build picks AOSP-PiP APK");

        System.out.println("GitHubUpdateTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
