import com.lamslab.launcher.OsmMapHtml;

/** Unit test cho OsmMapHtml (3D MapLibre GL + OpenFreeMap miễn phí không API key + dự phòng 2D Canvas). */
public class OsmMapHtmlTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        String dayHtml = OsmMapHtml.build(21.0285, 105.8542, true, 0xFF3DA9FC);
        ok(dayHtml.contains(OsmMapHtml.MAPLIBRE_JS), "nhúng MapLibre GL JS 4.7.1");
        ok(dayHtml.contains(OsmMapHtml.STYLE_DAY), "bản ngày dùng OpenFreeMap liberty 3D");
        ok(dayHtml.contains("initPitch=58"), "có góc nghiêng buồng lái 3D 58 độ khi có GPS");
        ok(dayHtml.contains(OsmMapHtml.TILE_PRIMARY), "có dự phòng 2D OpenStreetMap tile miễn phí");
        ok(dayHtml.contains(OsmMapHtml.TILE_FALLBACK), "có dự phòng 2D Google Road VN không cần API key");
        ok(!dayHtml.contains("cartocdn.com"), "không còn dùng CARTO đòi API key");
        ok(dayHtml.contains("vcarSetPos"), "có hàm JS vcarSetPos");
        ok(dayHtml.contains("OpenFreeMap"), "có ghi công OpenFreeMap");
        ok(dayHtml.contains("#3DA9FC"), "nhận đúng màu nhấn");

        String nightHtml = OsmMapHtml.build(Double.NaN, Double.NaN, false, 0xFF22C55E);
        ok(nightHtml.contains(OsmMapHtml.STYLE_DARK), "bản đêm dùng OpenFreeMap dark vector");
        ok(nightHtml.contains("DARK=true"), "bản đêm bật chế độ tối cho 2D dự phòng");
        ok(nightHtml.contains(",z=6,"), "chưa có GPS dùng zoom tổng quan 6");
        ok(nightHtml.contains("initPitch=0"), "chưa có GPS dùng góc nhìn phẳng tổng quan");

        String js = OsmMapHtml.jsUpdatePos(10.776889, 106.700806, 135.4f, 52.3f);
        ok(js.contains("10.776889") && js.contains("106.700806") && js.contains("135.4"), "sinh đúng JS cập nhật vị trí");
        ok("".equals(OsmMapHtml.jsUpdatePos(Double.NaN, 106.0, 0f, 0f)), "NaN trả về chuỗi rỗng an toàn");

        System.out.println("OsmMapHtmlTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
