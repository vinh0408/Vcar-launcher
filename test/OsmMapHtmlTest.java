import com.lamslab.launcher.OsmMapHtml;

/** Unit test cho OsmMapHtml (HTML5 Canvas OSM/CARTO Sáng/Tối + xoay hướng xe). */
public class OsmMapHtmlTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        String dayHtml = OsmMapHtml.build(21.0285, 105.8542, true, 0xFF3DA9FC);
        ok(dayHtml.contains(OsmMapHtml.TILE_LIGHT), "bản ngày dùng CARTO Voyager");
        ok(dayHtml.contains("vcarSetPos"), "có hàm JS vcarSetPos");
        ok(dayHtml.contains("© OpenStreetMap"), "có ghi công OpenStreetMap");
        ok(dayHtml.contains("#3DA9FC"), "nhận đúng màu nhấn");

        String nightHtml = OsmMapHtml.build(Double.NaN, Double.NaN, false, 0xFF22C55E);
        ok(nightHtml.contains(OsmMapHtml.TILE_DARK), "bản đêm dùng CARTO Dark Matter thật");
        ok(nightHtml.contains(",z=6;"), "chưa có GPS dùng zoom tổng quan 6");

        String js = OsmMapHtml.jsUpdatePos(10.776889, 106.700806, 135.4f, 52.3f);
        ok(js.contains("10.776889") && js.contains("106.700806") && js.contains("135.4"), "sinh đúng JS cập nhật vị trí");
        ok("".equals(OsmMapHtml.jsUpdatePos(Double.NaN, 106.0, 0f, 0f)), "NaN trả về chuỗi rỗng an toàn");

        System.out.println("OsmMapHtmlTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
