import com.lamslab.launcher.HomeMapConfig;
import java.util.ArrayList;
import java.util.List;

/** Unit test cho HomeMapConfig (nhận diện OpenStreetMap, Cốc Cốc Maps, Waze Mod, Vietmap Live/S2, Google Maps). */
public class HomeMapConfigTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    private static HomeMapConfig.InstalledApp app(String pkg, String label) {
        return new HomeMapConfig.InstalledApp(pkg, label);
    }

    public static void main(String[] args) {
        // 1. Không cài app bản đồ nào → chỉ hiện OpenStreetMap mặc định
        List<HomeMapConfig.InstalledApp> empty = new ArrayList<HomeMapConfig.InstalledApp>();
        List<HomeMapConfig.Option> onlyOsm = HomeMapConfig.availableOptions(empty);
        ok(onlyOsm.size() == 1, "không cài app ngoài → chỉ có 1 lựa chọn");
        ok(HomeMapConfig.PROVIDER_OSM.equals(onlyOsm.get(0).provider), "mặc định là OpenStreetMap");
        ok(!onlyOsm.get(0).isExternalApp(), "OSM không phải app ngoài");

        // 2. Nhận diện Cốc Cốc Maps / Waze / Vietmap Live & S2; loại trừ trình duyệt Cốc Cốc, Vietmap S1 & app phụ trợ
        ok(HomeMapConfig.isCocCocMapsApp("vn.tasco.app_tasco_maps", "Cốc Cốc Maps"), "nhận Cốc Cốc Maps (vn.tasco.app_tasco_maps)");
        ok(!HomeMapConfig.isCocCocMapsApp("com.coccoc.trinhduyet", "Trình duyệt Cốc Cốc"), "loại trừ trình duyệt Cốc Cốc");
        ok(HomeMapConfig.isWazeApp("com.waze", "Waze"), "nhận com.waze");
        ok(HomeMapConfig.isWazeApp("com.waze.mod", "Waze Mod"), "nhận bản Waze Mod đổi package");
        ok(!HomeMapConfig.isWazeApp("com.quangdo.wazehud", "WazeHUD"), "loại WazeHUD");
        ok(HomeMapConfig.isVietmapNavApp("vn.vietmap.live", "VIETMAP LIVE"), "nhận Vietmap Live");
        ok(HomeMapConfig.isVietmapNavApp("vn.vietmap.s2", "Vietmap S2"), "nhận Vietmap S2");
        ok(!HomeMapConfig.isVietmapNavApp("vn.vietmap.s1", "Vietmap S1"), "đã bỏ hỗ trợ Vietmap S1 (vn.vietmap.s1)");
        ok(!HomeMapConfig.isVietmapNavApp("com.vietmap.vietmaps1", "Vietmap S1"), "đã bỏ hỗ trợ Vietmap S1 (com.vietmap.vietmaps1)");
        ok(!HomeMapConfig.isVietmapNavApp("com.vietmap.mobilegpstracking", "Vietmap Tracking"), "loại Vietmap Tracking");
        ok(!HomeMapConfig.isVietmapNavApp("vn.vietmap.rec", "Vietmap REC"), "loại Vietmap REC camera");

        // 3. Máy cài đủ Cốc Cốc Maps + Waze Mod + Vietmap Live + Vietmap S2 + Google Maps + app phụ trợ / S1 bị bỏ
        List<HomeMapConfig.InstalledApp> full = new ArrayList<HomeMapConfig.InstalledApp>();
        full.add(app("com.coccoc.trinhduyet", "Trình duyệt Cốc Cốc"));
        full.add(app("vn.vietmap.s1", "Vietmap S1"));
        full.add(app("com.quangdo.wazehud", "WazeHUD"));
        full.add(app("com.vietmap.mobilegpstracking", "Vietmap Tracking"));
        full.add(app("com.google.android.apps.maps", "Maps"));
        full.add(app("vn.vietmap.s2", "Vietmap S2"));
        full.add(app("com.waze", "Waze"));
        full.add(app("vn.vietmap.live", "VIETMAP LIVE"));
        full.add(app("vn.tasco.app_tasco_maps", "Cốc Cốc Maps"));

        List<HomeMapConfig.Option> opts = HomeMapConfig.availableOptions(full);
        ok(opts.size() == 6, "đủ 6 mục (OSM + Cốc Cốc Maps + Waze Mod + Vietmap Live + Vietmap S2 + Maps), got " + opts.size());
        ok(HomeMapConfig.PROVIDER_OSM.equals(opts.get(0).provider), "mục 0 là OSM");
        ok(HomeMapConfig.PROVIDER_COCCOC.equals(opts.get(1).provider) && HomeMapConfig.PKG_COCCOC_MAPS.equals(opts.get(1).pkg), "mục 1 là Cốc Cốc Maps");
        ok(HomeMapConfig.PROVIDER_WAZE.equals(opts.get(2).provider) && "com.waze".equals(opts.get(2).pkg), "mục 2 là Waze Mod");
        ok(HomeMapConfig.PROVIDER_VIETMAP.equals(opts.get(3).provider) && "vn.vietmap.live".equals(opts.get(3).pkg), "mục 3 ưu tiên Vietmap Live trước S2");
        ok(HomeMapConfig.PROVIDER_VIETMAP.equals(opts.get(4).provider) && "vn.vietmap.s2".equals(opts.get(4).pkg), "mục 4 là Vietmap S2");
        ok(HomeMapConfig.PROVIDER_GMAPS.equals(opts.get(5).provider), "mục 5 là Google Maps");

        // 4. Chọn & khôi phục lựa chọn
        HomeMapConfig.Option selCc = HomeMapConfig.resolveSelected(HomeMapConfig.PROVIDER_COCCOC, "", full);
        ok(HomeMapConfig.PKG_COCCOC_MAPS.equals(selCc.pkg), "khôi phục đúng Cốc Cốc Maps");

        HomeMapConfig.Option selVmS2 = HomeMapConfig.resolveSelected(HomeMapConfig.PROVIDER_VIETMAP, "vn.vietmap.s2", full);
        ok("vn.vietmap.s2".equals(selVmS2.pkg), "khôi phục đúng Vietmap S2 theo pkg đã lưu");

        HomeMapConfig.Option selVmDefault = HomeMapConfig.resolveSelected(HomeMapConfig.PROVIDER_VIETMAP, "", full);
        ok("vn.vietmap.live".equals(selVmDefault.pkg), "khôi phục Vietmap mặc định ưu tiên Live");

        // 5. Fallback về OSM nếu app đã chọn bị gỡ cài đặt
        HomeMapConfig.Option fallback = HomeMapConfig.resolveSelected(HomeMapConfig.PROVIDER_COCCOC, HomeMapConfig.PKG_COCCOC_MAPS, empty);
        ok(HomeMapConfig.PROVIDER_OSM.equals(fallback.provider), "app bị gỡ → rơi về OpenStreetMap");

        // 6. externalMapApps loại bỏ OSM
        List<HomeMapConfig.Option> ext = HomeMapConfig.externalMapApps(full);
        ok(ext.size() == 5, "externalMapApps có 5 app ngoài");
        ok(HomeMapConfig.PROVIDER_COCCOC.equals(ext.get(0).provider), "Cốc Cốc Maps đứng đầu app ngoài");

        System.out.println("HomeMapConfigTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
