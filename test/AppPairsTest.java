import com.lamslab.launcher.AppPairs;
import com.lamslab.launcher.DriveLayout;
import java.util.List;

/** Unit test cho AppPairs (mặc định, serialize/deserialize JSON, chống trùng & kiểm tra tên gói). */
public class AppPairsTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        List<AppPairs.Pair> defs = AppPairs.defaults();
        check(defs.size() >= 3, "defaults non-empty");
        boolean hasCocCocPair = false;
        for (AppPairs.Pair p : defs) {
            check(p.valid(), "default pair valid: " + p.name);
            if ("vn.tasco.app_tasco_maps".equals(p.leftPkg)) hasCocCocPair = true;
        }
        check(hasCocCocPair, "defaults include Coc Coc Maps pair");

        String json = AppPairs.toJson(defs);
        List<AppPairs.Pair> rt = AppPairs.fromJson(json);
        check(rt.size() == defs.size(), "round-trip count matches");
        check(rt.get(0).leftPkg.equals(defs.get(0).leftPkg) && rt.get(0).rightPkg.equals(defs.get(0).rightPkg), "round-trip pkgs match");

        AppPairs.Pair samePkg = new AppPairs.Pair("Bad", "com.a.b", "com.a.b", DriveLayout.LAYOUT_HALF);
        check(!samePkg.valid(), "reject identical left/right pkg");

        AppPairs.Pair badPkg = new AppPairs.Pair("Bad2", "com.a;rm -rf /", "com.b.c", DriveLayout.LAYOUT_HALF);
        check(!badPkg.valid(), "reject invalid package characters");

        AppPairs.Pair dup = new AppPairs.Pair("Maps + YT Custom", "com.google.android.apps.maps", "com.google.android.youtube", DriveLayout.LAYOUT_HALF);
        List<AppPairs.Pair> updated = AppPairs.addPair(defs, dup);
        check(updated.size() == defs.size(), "deduplicate same package pair");
        check("Maps + YT Custom".equals(updated.get(0).name) && updated.get(0).layoutId == DriveLayout.LAYOUT_HALF, "updated pair promoted to front");

        System.out.println("AppPairsTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
