import com.lamslab.launcher.SavedPlaces;
import java.util.Calendar;
import java.util.List;

/** Unit test cho SavedPlaces (7 địa điểm quen thuộc + gợi ý theo khung giờ/cuối tuần + giọng nói). */
public class SavedPlacesTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        String[] addrs = {
                "123 Nguyễn Trãi",      // home
                "Keangnam Phạm Hùng",   // work
                "Tiểu học Thực Nghiệm", // school
                "Lotte Liễu Giai",      // spouse
                "Đông Anh, Hà Nội",     // paternal
                "Hải Phòng",            // maternal
                "Hạ Long, Quảng Ninh"   // longtrip
        };
        List<SavedPlaces.Place> list = SavedPlaces.buildList(addrs);
        ok(list.size() == 7 && SavedPlaces.countSaved(list) == 7, "đủ 7 địa điểm đã lưu");

        // Sáng T2 7h → gợi ý đưa con đi học
        SavedPlaces.Place p1 = SavedPlaces.suggest(list, 7, Calendar.MONDAY);
        ok(SavedPlaces.ID_SCHOOL.equals(p1.id), "7h sáng T2 gợi ý Trường của con");

        // 9h sáng T3 → gợi ý Công ty
        SavedPlaces.Place p2 = SavedPlaces.suggest(list, 9, Calendar.TUESDAY);
        ok(SavedPlaces.ID_WORK.equals(p2.id), "9h sáng T3 gợi ý Công ty");

        // 19h tối T4 → gợi ý Về nhà
        SavedPlaces.Place p3 = SavedPlaces.suggest(list, 19, Calendar.WEDNESDAY);
        ok(SavedPlaces.ID_HOME.equals(p3.id), "19h tối T4 gợi ý Về nhà");

        // 9h sáng T7 (cuối tuần) → gợi ý Điểm đi xa
        SavedPlaces.Place p4 = SavedPlaces.suggest(list, 9, Calendar.SATURDAY);
        ok(SavedPlaces.ID_LONGTRIP.equals(p4.id), "9h sáng T7 gợi ý Điểm đi xa");

        // Cuối tuần không có Điểm đi xa → gợi ý Nhà nội
        addrs[6] = "";
        List<SavedPlaces.Place> listNoLong = SavedPlaces.buildList(addrs);
        SavedPlaces.Place p5 = SavedPlaces.suggest(listNoLong, 10, Calendar.SUNDAY);
        ok(SavedPlaces.ID_PATERNAL.equals(p5.id), "CN không có điểm đi xa gợi ý Nhà nội");

        // Nhận diện giọng nói
        ok(SavedPlaces.ID_PATERNAL.equals(SavedPlaces.matchVoiceId("dẫn đường về nhà nội")), "voice nhà nội");
        ok(SavedPlaces.ID_MATERNAL.equals(SavedPlaces.matchVoiceId("đi nhà ngoại")), "voice nhà ngoại");
        ok(SavedPlaces.ID_SCHOOL.equals(SavedPlaces.matchVoiceId("đi đón con")), "voice trường con");
        ok(SavedPlaces.ID_SPOUSE.equals(SavedPlaces.matchVoiceId("đến cơ quan vợ")), "voice cơ quan vợ");
        ok(SavedPlaces.ID_LONGTRIP.equals(SavedPlaces.matchVoiceId("mở điểm đi xa")), "voice đi xa");
        ok(SavedPlaces.matchVoiceId("mở nhạc") == null, "không nhận nhầm lệnh nhạc");

        System.out.println("SavedPlacesTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
