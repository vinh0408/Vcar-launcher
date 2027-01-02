import com.lamslab.launcher.ScreenLayout;

/** Unit test cho ScreenLayout (tự động co giãn & đổi bố cục cho màn dọc Ford Everest, 16:9, 1920x720). */
public class ScreenLayoutTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        // 1. Ford Everest SYNC 4 portrait (~960x1152)
        ScreenLayout.Metrics ev = ScreenLayout.compute(960, 1152, false);
        check(ev.portrait && ev.railBottom, "Ford Everest triggers portrait + bottom menu");
        check(ev.scale > 0.85f, "Ford Everest scale boosted (>0.85 vs old 0.50)");
        check(ev.autoTextBoost > 1.10f && ev.railIconSize >= 48 && ev.quickIconSize >= 52, "portrait boosts text & icons");
        check(ev.settingsCols == 1, "portrait settings uses 1 wide column");
        check(ev.overlayX == 0 && ev.overlayH == ev.designH - ev.railSize, "portrait overlays sit above bottom bar");

        ScreenLayout.HomeBoxes hbEv = ScreenLayout.computeHome(ev, true, false);
        check(hbEv.apps == null, "portrait collapses second apps bar into single bottom rail");
        check(hbEv.hero.w == ev.contentW && hbEv.music.w == ev.contentW, "portrait cards span full width");
        check(hbEv.hero.y < hbEv.music.y && hbEv.music.y < hbEv.speed.y, "portrait cards stack top-to-bottom");
        check(hbEv.album != null && hbEv.speed.y == hbEv.album.y, "portrait speed & album sit side-by-side at bottom");
        check(hbEv.speed.y + hbEv.speed.h <= ev.designH - ev.railSize, "portrait bottom cards do not overlap bottom rail");

        // Portrait with album hidden
        ScreenLayout.HomeBoxes hbNoAlb = ScreenLayout.computeHome(ev, false, false);
        check(hbNoAlb.album == null && hbNoAlb.speed.w == ev.contentW, "portrait speed expands full width when album hidden");

        // 1b. Ford Everest Portrait 2-Column Cockpit layout (single bottom bar + full-height right map)
        ScreenLayout.HomeBoxes hbSplit = ScreenLayout.computeHome(ev, true, false, true);
        check(hbSplit.apps == null, "portrait 2-col uses single bottom rail without extra apps bar");
        check(hbSplit.music.x > hbSplit.hero.x + hbSplit.hero.w, "portrait 2-col puts map in right column");
        check(hbSplit.music.h > 1000 && hbSplit.music.w > hbSplit.hero.w, "portrait 2-col right map uses reclaimed full height");
        check(hbSplit.album != null && hbSplit.album.y + hbSplit.album.h <= ev.designH - ev.railSize, "portrait 2-col left column fits cleanly above bottom rail");
        check(hbSplit.music.y + hbSplit.music.h <= ev.designH - ev.railSize, "portrait 2-col map fits cleanly above bottom rail");

        ScreenLayout.HomeBoxes hbSplitNoAlb = ScreenLayout.computeHome(ev, false, false, true);
        check(hbSplitNoAlb.album == null && hbSplitNoAlb.speed.y + hbSplitNoAlb.speed.h <= ev.designH - ev.railSize, "portrait 2-col without album expands speed cleanly");

        // 2. Narrow vertical (720x1280)
        ScreenLayout.Metrics v916 = ScreenLayout.compute(720, 1280, false);
        check(v916.portrait && v916.railBottom && v916.designW == 1080, "720x1280 portrait metrics");

        // 3. Standard landscape (1280x720)
        ScreenLayout.Metrics hd = ScreenLayout.compute(1280, 720, false);
        check(!hd.portrait && !hd.railBottom && hd.formFactor == ScreenLayout.FORM_LANDSCAPE, "1280x720 landscape + left rail");
        check(hd.scale > 0.80f && hd.settingsCols == 2, "1280x720 boosted scale & 2 settings cols");

        // 4. Ultra-wide landscape (1920x720)
        ScreenLayout.Metrics uw = ScreenLayout.compute(1920, 720, false);
        check(!uw.portrait && !uw.railBottom && uw.formFactor == ScreenLayout.FORM_ULTRAWIDE, "1920x720 ultrawide");
        check(uw.designW == 1920 && uw.designH == 720 && uw.settingsCols == 3 && uw.autoTextBoost == 1.0f, "1920x720 preserves classic layout");

        ScreenLayout.HomeBoxes hbUw = ScreenLayout.computeHome(uw, true, false);
        check(hbUw.hero.x == uw.contentX && hbUw.music.x > hbUw.hero.x, "ultrawide 2-column layout preserved");

        System.out.println("ScreenLayoutTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
