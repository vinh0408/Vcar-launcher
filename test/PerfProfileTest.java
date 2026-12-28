import com.lamslab.launcher.PerfProfile;

/** Unit test cho PerfProfile (tự động điều chỉnh hiệu năng theo RAM thiết bị). */
public class PerfProfileTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        // Carlinkit Tbox Ultra 2 (8 GB RAM) -> FULL
        int ultra2 = PerfProfile.resolveTier(PerfProfile.MODE_AUTO, 8192L, false);
        check(ultra2 == PerfProfile.TIER_FULL, "8GB RAM -> FULL");
        check(PerfProfile.allowBlur(ultra2) && PerfProfile.allowHolidayFx(ultra2) && PerfProfile.maxTaskViews(ultra2) == 2, "FULL allows blur/fx/2 tiles");

        // 2 GB RAM head unit -> BALANCED
        int mid = PerfProfile.resolveTier(PerfProfile.MODE_AUTO, 2048L, false);
        check(mid == PerfProfile.TIER_BALANCED, "2GB RAM -> BALANCED");
        check(!PerfProfile.allowBlur(mid) && PerfProfile.allowHolidayFx(mid) && PerfProfile.maxTaskViews(mid) == 2, "BALANCED disables blur, keeps 2 tiles");

        // 1 GB RAM or lowRam flag -> LITE
        int low = PerfProfile.resolveTier(PerfProfile.MODE_AUTO, 1024L, false);
        check(low == PerfProfile.TIER_LITE, "1GB RAM -> LITE");
        check(!PerfProfile.allowBlur(low) && !PerfProfile.allowHolidayFx(low) && PerfProfile.maxTaskViews(low) == 1, "LITE caps at 1 tile and disables fx");
        check(PerfProfile.resolveTier(PerfProfile.MODE_AUTO, 4096L, true) == PerfProfile.TIER_LITE, "lowRam flag forces LITE");

        // Manual overrides
        check(PerfProfile.resolveTier(PerfProfile.MODE_LITE, 8192L, false) == PerfProfile.TIER_LITE, "manual LITE override");
        check(PerfProfile.resolveTier(PerfProfile.MODE_FULL, 1024L, true) == PerfProfile.TIER_FULL, "manual FULL override");

        System.out.println("PerfProfileTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
