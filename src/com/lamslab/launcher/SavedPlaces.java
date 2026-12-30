package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Sổ địa điểm quen thuộc mở rộng (Nhà, Công ty, Trường con, Cơ quan vợ/chồng,
 * Nhà nội, Nhà ngoại, Điểm đi xa) kèm gợi ý theo khung giờ & ngày trong tuần.
 * Giữ tương thích hoàn toàn khóa "home_addr" & "work_addr" cũ của Vcar Launcher.
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class SavedPlaces {
    public static final String ID_HOME = "home";
    public static final String ID_WORK = "work";
    public static final String ID_SCHOOL = "school";
    public static final String ID_SPOUSE = "spouse";
    public static final String ID_PATERNAL = "paternal";
    public static final String ID_MATERNAL = "maternal";
    public static final String ID_LONGTRIP = "longtrip";

    public static final class Place {
        public final String id;
        public final String prefKey;
        public final String label;
        public final String emoji;
        public final String address;

        public Place(String id, String prefKey, String label, String emoji, String address) {
            this.id = id;
            this.prefKey = prefKey;
            this.label = label;
            this.emoji = emoji;
            this.address = address == null ? "" : address.trim();
        }

        public boolean hasAddress() { return address.length() > 0; }
    }

    public static final String[][] SLOTS = {
            {ID_HOME, "addr_home", "Về nhà", "🏠"},
            {ID_WORK, "addr_work", "Đến công ty", "💼"},
            {ID_SCHOOL, "place_school_addr", "Trường của con", "🎒"},
            {ID_SPOUSE, "place_spouse_addr", "Cơ quan vợ/chồng", "🏢"},
            {ID_PATERNAL, "place_paternal_addr", "Nhà nội", "🏡"},
            {ID_MATERNAL, "place_maternal_addr", "Nhà ngoại", "🌿"},
            {ID_LONGTRIP, "place_longtrip_addr", "Điểm đi xa", "🛣️"}
    };

    private SavedPlaces() { }

    /** Trả về prefKey tương ứng 1 id địa điểm. */
    public static String prefKeyFor(String id) {
        for (int i = 0; i < SLOTS.length; i++) if (SLOTS[i][0].equals(id)) return SLOTS[i][1];
        return "place_" + id + "_addr";
    }

    /** Xây danh sách 7 địa điểm từ mảng địa chỉ tương ứng SLOTS. */
    public static List<Place> buildList(String[] addresses) {
        ArrayList<Place> out = new ArrayList<Place>(SLOTS.length);
        for (int i = 0; i < SLOTS.length; i++) {
            String addr = (addresses != null && i < addresses.length) ? addresses[i] : "";
            out.add(new Place(SLOTS[i][0], SLOTS[i][1], SLOTS[i][2], SLOTS[i][3], addr));
        }
        return out;
    }

    /** Tìm địa điểm theo id. */
    public static Place findById(List<Place> list, String id) {
        if (list == null || id == null) return null;
        for (int i = 0; i < list.size(); i++) if (id.equals(list.get(i).id)) return list.get(i);
        return null;
    }

    /**
     * Gợi ý điểm đến thông minh theo giờ trong ngày (0..23) & ngày trong tuần (Calendar.SUNDAY..SATURDAY):
     * - Sáng T2–T6 (6h–8h): ưu tiên Trường của con (nếu có) → Công ty.
     * - Giờ hành chính sáng T2–T6 (8h–11h): Công ty → Cơ quan vợ/chồng.
     * - Cuối giờ chiều T2–T6 (16h–18h): Trường của con (đón con) hoặc Về nhà.
     * - Tối (18h–23h) / sáng sớm (<6h): Về nhà.
     * - Cuối tuần (T7/CN, 7h–16h): ưu tiên Điểm đi xa → Nhà nội → Nhà ngoại → Về nhà.
     */
    public static Place suggest(List<Place> list, int hourOfDay, int dayOfWeek) {
        if (list == null || list.isEmpty()) return null;
        boolean weekend = (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY);
        String[] order;
        if (weekend) {
            if (hourOfDay >= 7 && hourOfDay < 17) {
                order = new String[]{ID_LONGTRIP, ID_PATERNAL, ID_MATERNAL, ID_HOME, ID_WORK};
            } else {
                order = new String[]{ID_HOME, ID_PATERNAL, ID_MATERNAL, ID_LONGTRIP};
            }
        } else {
            if (hourOfDay >= 6 && hourOfDay < 8) {
                order = new String[]{ID_SCHOOL, ID_WORK, ID_SPOUSE, ID_HOME};
            } else if (hourOfDay >= 8 && hourOfDay < 12) {
                order = new String[]{ID_WORK, ID_SPOUSE, ID_SCHOOL, ID_HOME};
            } else if (hourOfDay >= 16 && hourOfDay < 18) {
                order = new String[]{ID_SCHOOL, ID_HOME, ID_SPOUSE, ID_WORK};
            } else {
                order = new String[]{ID_HOME, ID_WORK, ID_SCHOOL, ID_PATERNAL, ID_MATERNAL};
            }
        }
        // Ưu tiên mục ĐÃ LƯU địa chỉ theo thứ tự thông minh
        for (int i = 0; i < order.length; i++) {
            Place p = findById(list, order[i]);
            if (p != null && p.hasAddress()) return p;
        }
        // Nếu chưa lưu địa chỉ nào → trả về gợi ý mặc định đầu tiên (Nhà hoặc Công ty)
        Place fallback = findById(list, (!weekend && hourOfDay >= 6 && hourOfDay < 12) ? ID_WORK : ID_HOME);
        return fallback != null ? fallback : list.get(0);
    }

    /** Nhận diện câu giọng nói có gọi địa điểm quen thuộc không (trả về ID_* hoặc null). */
    public static String matchVoiceId(String normalizedLower) {
        if (normalizedLower == null) return null;
        String s = normalizedLower.trim();
        if (s.contains("nha noi") || s.contains("nhà nội") || s.contains("ong ba noi") || s.contains("ông bà nội")) return ID_PATERNAL;
        if (s.contains("nha ngoai") || s.contains("nhà ngoại") || s.contains("ong ba ngoai") || s.contains("ông bà ngoại")) return ID_MATERNAL;
        if (s.contains("truong con") || s.contains("trường con") || s.contains("truong cua con") || s.contains("trường của con")
                || s.contains("don con") || s.contains("đón con") || s.contains("dua con di hoc") || s.contains("đưa con đi học")) return ID_SCHOOL;
        if (s.contains("co quan vo") || s.contains("cơ quan vợ") || s.contains("co quan chong") || s.contains("cơ quan chồng")
                || s.contains("don vo") || s.contains("đón vợ")) return ID_SPOUSE;
        if (s.contains("di xa") || s.contains("đi xa") || s.contains("chuyen di xa") || s.contains("chuyến đi xa")) return ID_LONGTRIP;
        return null;
    }

    /** Đếm số địa điểm đã lưu địa chỉ. */
    public static int countSaved(List<Place> list) {
        if (list == null) return 0;
        int c = 0;
        for (int i = 0; i < list.size(); i++) if (list.get(i).hasAddress()) c++;
        return c;
    }
}
