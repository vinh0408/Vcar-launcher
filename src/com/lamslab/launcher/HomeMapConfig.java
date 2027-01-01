package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * Cấu hình & tự động dò ứng dụng bản đồ cho ô Bản đồ ở màn hình chính:
 * - Bản đồ 3D (mặc định, bản đồ tích hợp sẵn trong launcher)
 * - Cốc Cốc Maps (nếu máy có cài vn.tasco.app_tasco_maps — hệ sinh thái Tasco / VETC)
 * - Waze Mod (nếu máy có cài Waze / Waze Mod)
 * - Vietmap (nếu máy có cài Vietmap Live / Vietmap S2)
 * - Google Maps (tùy chọn thêm nếu có cài)
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class HomeMapConfig {
    public static final String PREF_PROVIDER = "home_map_provider";
    public static final String PREF_PKG = "home_map_pkg";

    public static final String PROVIDER_OSM = "osm";
    public static final String PROVIDER_COCCOC = "coccoc";
    public static final String PROVIDER_WAZE = "waze";
    public static final String PROVIDER_VIETMAP = "vietmap";
    public static final String PROVIDER_GMAPS = "gmaps";

    public static final String PKG_GMAPS = "com.google.android.apps.maps";
    public static final String PKG_WAZE = "com.waze";
    public static final String PKG_COCCOC_MAPS = "vn.tasco.app_tasco_maps";
    public static final String[] COCCOC_KNOWN_PKGS = {
            PKG_COCCOC_MAPS
    };
    public static final String[] VIETMAP_KNOWN_PKGS = {
            "vn.vietmap.live",
            "vn.vietmap.s2",
            "com.vietmap.s2",
            "vn.vietmap.car"
    };

    /** Thông tin gọn của 1 ứng dụng đã cài trên thiết bị. */
    public static final class InstalledApp {
        public final String pkg;
        public final String label;

        public InstalledApp(String pkg, String label) {
            this.pkg = pkg == null ? "" : pkg.trim();
            this.label = label == null ? "" : label.trim();
        }
    }

    /** Một lựa chọn bản đồ hiển thị trong Cài đặt & chip trên thẻ Bản đồ. */
    public static final class Option {
        public final String provider;   // PROVIDER_*
        public final String pkg;        // "" cho Bản đồ 3D mặc định
        public final String title;      // Tên hiển thị ngắn (ví dụ "Bản đồ 3D", "Cốc Cốc Maps", "Waze Mod", "Vietmap Live")
        public final String note;       // Mô tả phụ trong hộp chọn

        public Option(String provider, String pkg, String title, String note) {
            this.provider = provider;
            this.pkg = pkg == null ? "" : pkg;
            this.title = title;
            this.note = note;
        }

        public boolean isExternalApp() { return pkg.length() > 0; }
    }

    private HomeMapConfig() { }

    /** Chuẩn hoá mã provider lưu trong SharedPreferences. */
    public static String normalizeProvider(String raw) {
        if (PROVIDER_COCCOC.equals(raw)) return PROVIDER_COCCOC;
        if (PROVIDER_WAZE.equals(raw)) return PROVIDER_WAZE;
        if (PROVIDER_VIETMAP.equals(raw)) return PROVIDER_VIETMAP;
        if (PROVIDER_GMAPS.equals(raw)) return PROVIDER_GMAPS;
        return PROVIDER_OSM;
    }

    /** Xác định provider tương ứng với 1 package app bản đồ (null nếu không thuộc nhóm hỗ trợ). */
    public static String providerForPackage(String pkg, String label) {
        if (isCocCocMapsApp(pkg, label)) return PROVIDER_COCCOC;
        if (isWazeApp(pkg, label)) return PROVIDER_WAZE;
        if (isVietmapNavApp(pkg, label)) return PROVIDER_VIETMAP;
        if (PKG_GMAPS.equals(pkg)) return PROVIDER_GMAPS;
        return null;
    }

    /** Nhận diện Cốc Cốc Maps (vn.tasco.app_tasco_maps), loại trừ trình duyệt Cốc Cốc. */
    public static boolean isCocCocMapsApp(String pkg, String label) {
        String p = pkg == null ? "" : pkg.trim().toLowerCase(Locale.ROOT);
        String l = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        if (p.length() == 0) return false;
        for (int i = 0; i < COCCOC_KNOWN_PKGS.length; i++) {
            if (COCCOC_KNOWN_PKGS[i].equals(p)) return true;
        }
        if (p.contains("trinhduyet") || p.contains("browser")) return false;
        if (p.contains("coccoc") && p.contains("map")) return true;
        return (l.contains("cốc cốc map") || l.contains("coc coc map")) && !p.contains("trinhduyet");
    }

    /** Nhận diện Waze / Waze Mod (kể cả bản mod/clone đổi package name). */
    public static boolean isWazeApp(String pkg, String label) {
        String p = pkg == null ? "" : pkg.trim().toLowerCase(Locale.ROOT);
        String l = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        if (p.length() == 0) return false;
        if (PKG_WAZE.equals(p)) return true;
        // Loại trừ các app phụ trợ HUD / công cụ patch không phải app bản đồ Waze
        if (p.contains("wazehud") || l.contains("wazehud") || p.contains("hud")
                || p.contains("patch") || p.contains("flasher")) return false;
        return p.contains("waze") || l.contains("waze");
    }

    /** Nhận diện app dẫn đường Vietmap (Vietmap Live / S2), loại trừ Vietmap S1 cũ và app cam hành trình / định vị. */
    public static boolean isVietmapNavApp(String pkg, String label) {
        String p = pkg == null ? "" : pkg.trim().toLowerCase(Locale.ROOT);
        String l = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        if (p.length() == 0) return false;
        // Bỏ hỗ trợ Vietmap S1 cũ để giao diện gọn nhẹ
        if (p.endsWith(".s1") || p.contains("vietmaps1") || l.contains("vietmap s1")) return false;
        for (int i = 0; i < VIETMAP_KNOWN_PKGS.length; i++) {
            if (VIETMAP_KNOWN_PKGS[i].equals(p)) return true;
        }
        // Loại trừ app định vị GPS tracking / camera hành trình Vietmap
        if (p.contains("tracking") || p.contains("dash") || p.contains("cam")
                || p.contains("rec") || p.contains("mototracking")
                || l.contains("tracking") || l.contains("camera") || l.contains("rec")) return false;
        return p.contains("vietmap") || l.contains("vietmap");
    }

    /**
     * Xây danh sách lựa chọn "Bản đồ màn hình chính" dựa trên các ứng dụng thực sự đang cài trên máy:
     * luôn có Bản đồ 3D đầu tiên; chỉ thêm Cốc Cốc Maps, Waze Mod, Vietmap (Live/S2), Google Maps nếu đã cài.
     */
    public static List<Option> availableOptions(List<InstalledApp> installed) {
        ArrayList<Option> out = new ArrayList<Option>();
        out.add(new Option(PROVIDER_OSM, "", "Bản đồ 3D (Mặc định)",
                "Bản đồ vector 3D góc nghiêng tích hợp sẵn · Không cần Root/ADB"));

        if (installed == null || installed.isEmpty()) return out;

        // 1. Cốc Cốc Maps (hệ sinh thái Tasco / VETC)
        LinkedHashMap<String, InstalledApp> ccByPkg = new LinkedHashMap<String, InstalledApp>();
        for (int i = 0; i < installed.size(); i++) {
            InstalledApp a = installed.get(i);
            if (isCocCocMapsApp(a.pkg, a.label) && !ccByPkg.containsKey(a.pkg)) {
                ccByPkg.put(a.pkg, a);
            }
        }
        for (InstalledApp a : ccByPkg.values()) {
            out.add(new Option(PROVIDER_COCCOC, a.pkg, "Cốc Cốc Maps",
                    "Bản đồ Việt 3D + cảnh báo giao thông Tasco/VETC (" + a.pkg + ")"));
        }

        // 2. Waze Mod (ưu tiên com.waze trước, sau đó tới bản clone/mod khác nếu có)
        InstalledApp wazeExact = null;
        ArrayList<InstalledApp> wazeOthers = new ArrayList<InstalledApp>();
        for (int i = 0; i < installed.size(); i++) {
            InstalledApp a = installed.get(i);
            if (!isWazeApp(a.pkg, a.label)) continue;
            if (PKG_WAZE.equals(a.pkg)) wazeExact = a;
            else wazeOthers.add(a);
        }
        if (wazeExact != null) {
            out.add(new Option(PROVIDER_WAZE, wazeExact.pkg, "Waze Mod",
                    "Nhúng Waze / Waze Mod vào ô Bản đồ (" + wazeExact.pkg + ")"));
        }
        for (int i = 0; i < wazeOthers.size(); i++) {
            InstalledApp a = wazeOthers.get(i);
            String t = a.label.length() > 0 ? a.label : "Waze Mod";
            out.add(new Option(PROVIDER_WAZE, a.pkg, t,
                    "Nhúng Waze Mod vào ô Bản đồ (" + a.pkg + ")"));
        }

        // 3. Vietmap (ưu tiên Live → S2 → bản Vietmap dẫn đường khác, tránh trùng package)
        LinkedHashMap<String, InstalledApp> vmByPkg = new LinkedHashMap<String, InstalledApp>();
        for (int k = 0; k < VIETMAP_KNOWN_PKGS.length; k++) {
            String target = VIETMAP_KNOWN_PKGS[k];
            for (int i = 0; i < installed.size(); i++) {
                InstalledApp a = installed.get(i);
                if (target.equals(a.pkg)) vmByPkg.put(a.pkg, a);
            }
        }
        for (int i = 0; i < installed.size(); i++) {
            InstalledApp a = installed.get(i);
            if (isVietmapNavApp(a.pkg, a.label) && !vmByPkg.containsKey(a.pkg)) {
                vmByPkg.put(a.pkg, a);
            }
        }
        for (InstalledApp a : vmByPkg.values()) {
            String title = vietmapTitle(a);
            out.add(new Option(PROVIDER_VIETMAP, a.pkg, title,
                    "Nhúng " + title + " vào ô Bản đồ (" + a.pkg + ")"));
        }

        // 4. Google Maps (nếu đã cài)
        for (int i = 0; i < installed.size(); i++) {
            InstalledApp a = installed.get(i);
            if (PKG_GMAPS.equals(a.pkg)) {
                out.add(new Option(PROVIDER_GMAPS, a.pkg, "Google Maps",
                        "Nhúng Google Maps vào ô Bản đồ (" + a.pkg + ")"));
                break;
            }
        }

        return out;
    }

    /** Chỉ trả về các app bản đồ ngoài đã cài (dùng cho hàng chip trên mặt Bản đồ & nút đổi ⇄). */
    public static List<Option> externalMapApps(List<InstalledApp> installed) {
        List<Option> all = availableOptions(installed);
        ArrayList<Option> out = new ArrayList<Option>();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).isExternalApp()) out.add(all.get(i));
        }
        return out;
    }

    /**
     * Tìm lựa chọn đang hoạt động từ cấu hình đã lưu (provider + pkg).
     * Nếu app đã chọn bị gỡ khỏi máy → tự rơi về Bản đồ 3D mặc định.
     */
    public static Option resolveSelected(String savedProvider, String savedPkg, List<InstalledApp> installed) {
        List<Option> opts = availableOptions(installed);
        String prov = normalizeProvider(savedProvider);
        if (PROVIDER_OSM.equals(prov)) return opts.get(0);

        // Khớp chính xác cả provider + package nếu người dùng cài nhiều bản Vietmap/Waze
        if (savedPkg != null && savedPkg.trim().length() > 0) {
            String sp = savedPkg.trim();
            for (int i = 1; i < opts.size(); i++) {
                Option o = opts.get(i);
                if (prov.equals(o.provider) && sp.equals(o.pkg)) return o;
            }
        }
        // Khớp theo provider (lấy bản ưu tiên đầu tiên đang cài)
        for (int i = 1; i < opts.size(); i++) {
            Option o = opts.get(i);
            if (prov.equals(o.provider)) return o;
        }
        return opts.get(0);
    }

    /** Kiểm tra 1 option có đang được chọn không. */
    public static boolean isOptionSelected(Option opt, Option active) {
        if (opt == null || active == null) return false;
        return opt.provider.equals(active.provider) && opt.pkg.equals(active.pkg);
    }

    private static String vietmapTitle(InstalledApp a) {
        if (a.label.length() > 0 && a.label.toLowerCase(Locale.ROOT).contains("vietmap")) return a.label;
        if ("vn.vietmap.live".equals(a.pkg)) return "Vietmap Live";
        if (a.pkg.endsWith(".s2")) return "Vietmap S2";
        return "Vietmap";
    }
}
