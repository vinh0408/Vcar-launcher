import com.lamslab.launcher.DriveLayout;

/** Unit test cho DriveLayout (5 bố cục chia màn hình + khe kéo tỷ lệ). */
public class DriveLayoutTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        check(DriveLayout.NAMES.length == DriveLayout.COUNT, "layout names count");
        check(DriveLayout.clampLayout(-1) == DriveLayout.LAYOUT_THREE, "clamp negative layout");
        check(DriveLayout.clampLayout(99) == DriveLayout.LAYOUT_THREE, "clamp large layout");
        check(DriveLayout.clampSplitPct(10) == DriveLayout.MIN_SPLIT_PCT, "clamp min split");
        check(DriveLayout.clampSplitPct(95) == DriveLayout.MAX_SPLIT_PCT, "clamp max split");

        // 1920x720 wide screen (Carlinkit Tbox Ultra 2), rail hidden
        for (int id = 0; id < DriveLayout.COUNT; id++) {
            DriveLayout.Bounds b = DriveLayout.compute(1920, 124, 20, 16, 104, true, id, DriveLayout.defaultSplitPct(id));
            check(b.mapW >= 240, "layout " + id + " mapW >= 240");
            check(b.splitterX >= b.splitMinX && b.splitterX <= b.splitMaxX, "layout " + id + " splitter in range");
            if (b.showCar) check(b.carW >= 240, "layout " + id + " carW >= 240");
            if (b.showYt) check(b.ytW >= 240, "layout " + id + " ytW >= 240");
        }

        // Verify 2/3 + 1/3 layout has map wider than right app
        DriveLayout.Bounds b21 = DriveLayout.compute(1920, 124, 20, 16, 104, true, DriveLayout.LAYOUT_2_1, 65);
        check(!b21.showCar && b21.showYt && b21.mapW > b21.ytW, "2/3+1/3 map wider than yt");

        // Verify 1/3 + 2/3 layout puts car on left, map on right
        DriveLayout.Bounds b12 = DriveLayout.compute(1920, 124, 20, 16, 104, false, DriveLayout.LAYOUT_1_2, 34);
        check(b12.showCar && !b12.showYt && b12.carX < b12.mapX && b12.mapW > b12.carW, "1/3+2/3 car left map right");

        // Verify pctFromX round-trip
        check(DriveLayout.pctFromX(520, 20, 1000) == 50, "pctFromX midpoint 50%");
        check(DriveLayout.pctFromX(0, 20, 1000) == DriveLayout.MIN_SPLIT_PCT, "pctFromX clamps low");

        // Portrait vertical stacking (Ford Everest 1080x1296 virtual canvas)
        for (int id = 0; id < DriveLayout.COUNT; id++) {
            DriveLayout.Bounds bp = DriveLayout.compute(1080, 1296, 18, 18, 16, 108, false, true, id, DriveLayout.defaultSplitPct(id));
            check(bp.vertical, "portrait layout " + id + " vertical=true");
            check(bp.mapW == 1080 - 36 && bp.mapH >= 210, "portrait layout " + id + " full width & mapH >= 210");
            check(bp.splitterY >= bp.splitMinY && bp.splitterY <= bp.splitMaxY, "portrait layout " + id + " splitterY in range");
            if (bp.showCar) check(bp.carW == bp.mapW && bp.carH >= 190, "portrait layout " + id + " car full width");
            if (bp.showYt) check(bp.ytW == bp.mapW && bp.ytH >= 210, "portrait layout " + id + " yt full width");
        }

        System.out.println("DriveLayoutTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
