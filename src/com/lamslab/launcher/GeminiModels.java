package com.lamslab.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Danh sách model Gemini gợi ý (chọn 1 chạm, không cần gõ tay trên màn xe)
 * và bộ lọc/phân tích JSON trả về từ Google AI Studio {@code GET /v1beta/models}.
 * Thuần Java (dùng MiniJson) để chạy unit test trực tiếp không cần Android SDK.
 */
public final class GeminiModels {
    public static final String DEFAULT_MODEL = "gemini-flash-latest";

    public static final class Option {
        public final String id;
        public final String label;
        public final String note;

        public Option(String id, String label, String note) {
            this.id = id;
            this.label = label;
            this.note = note;
        }
    }

    /** Danh sách model phổ biến sẵn sàng chọn 1 chạm trên màn hình ô tô. */
    public static final Option[] PRESETS = new Option[]{
            new Option("gemini-flash-latest", "Gemini Flash (Mới nhất)", "Mặc định · Free / Trả phí · Tự cập nhật bản Flash mới"),
            new Option("gemini-helium", "Gemini Helium", "Free / Trả phí · Thông minh & phản hồi nhanh"),
            new Option("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Free / Trả phí · Dòng Gemini 4 mới, tốc độ cao"),
            new Option("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Hạn mức Free rộng · Siêu nhanh, nhẹ"),
            new Option("gemini-3.8-flash", "Gemini 3.8 Flash", "Free / Trả phí · Cân bằng tốc độ & hiểu biết"),
            new Option("gemini-4-neon", "Gemini 4 Neon", "Trả phí / Credit AI Pro · Thông minh cao cấp"),
            new Option("gemini-4-carbon", "Gemini 4 Carbon", "Trả phí / Credit AI Pro · Suy luận mạnh nhất"),
            new Option("gemini-3.1-flash-lite", "Gemini 3.1 Flash-Lite", "Siêu nhẹ · Chi phí thấp nhất")
    };

    private GeminiModels() { }

    /** Trả về danh sách mặc định để hiển thị ngay khi mở hộp chọn. */
    public static List<Option> defaultList() {
        ArrayList<Option> out = new ArrayList<Option>(PRESETS.length);
        for (int i = 0; i < PRESETS.length; i++) out.add(PRESETS[i]);
        return out;
    }

    /** Tìm preset tương ứng theo mã model (null nếu là model khác). */
    public static Option findPreset(String modelId) {
        if (modelId == null) return null;
        String id = modelId.trim();
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i].id.equals(id)) return PRESETS[i];
        }
        return null;
    }

    /** Dòng mô tả gọn cho mục "Model Gemini" trong Cài đặt. */
    public static String summaryFor(String modelId) {
        String id = modelId == null || modelId.trim().length() == 0 ? DEFAULT_MODEL : modelId.trim();
        Option p = findPreset(id);
        return p != null ? p.label + " · " + p.id : id;
    }

    /** Có phải model hội thoại văn bản phù hợp cho Trợ lý AI trên xe không. */
    public static boolean isChatModel(String id) {
        if (id == null) return false;
        String s = id.trim().toLowerCase();
        if (!s.startsWith("gemini-")) return false;
        // Bỏ model chuyên biệt không dùng cho hội thoại chữ (ảnh, TTS, live audio, embedding, cũ đã ngừng)
        if (s.startsWith("gemini-1.") || s.startsWith("gemini-2.0")) return false;
        if (s.contains("-tts") || s.contains("-image") || s.contains("nano-banana")
                || s.contains("embedding") || s.contains("-aqa") || s.contains("-live")
                || s.contains("transcribe") || s.contains("computer-use") || s.contains("robotics")
                || s.contains("deep-research") || s.contains("vision") || s.contains("customtools")
                || s.contains("omni-")) return false;
        return true;
    }

    /**
     * Phân tích JSON từ {@code GET /v1beta/models} thành danh sách model chat khả dụng cho API key.
     * Model khớp PRESETS giữ nguyên ghi chú tiếng Việt và ưu tiên xếp lên đầu; luôn đảm bảo
     * {@code gemini-flash-latest} đứng đầu nếu có trong kết quả hoặc bổ sung làm lựa chọn an toàn.
     */
    @SuppressWarnings("unchecked")
    public static List<Option> parseModelsJson(String json) {
        ArrayList<Option> out = new ArrayList<Option>();
        if (json == null || json.trim().length() == 0) return out;
        Object rootObj;
        try {
            rootObj = MiniJson.parse(json);
        } catch (Throwable t) {
            return out;
        }
        if (!(rootObj instanceof Map)) return out;
        Object arrObj = ((Map<String, Object>) rootObj).get("models");
        if (!(arrObj instanceof List)) return out;

        LinkedHashMap<String, Option> byId = new LinkedHashMap<String, Option>();
        List<Object> arr = (List<Object>) arrObj;
        for (int i = 0; i < arr.size(); i++) {
            Object item = arr.get(i);
            if (!(item instanceof Map)) continue;
            Map<String, Object> m = (Map<String, Object>) item;
            String rawName = str(m.get("name"));
            if (rawName.length() == 0) continue;
            String id = rawName.startsWith("models/") ? rawName.substring("models/".length()) : rawName;
            if (!isChatModel(id)) continue;
            if (!supportsGenerateContent(m.get("supportedGenerationMethods"))) continue;

            Option preset = findPreset(id);
            if (preset != null) {
                byId.put(id, preset);
            } else {
                String disp = str(m.get("displayName"));
                if (disp.length() == 0) disp = id;
                String desc = str(m.get("description"));
                if (desc.length() > 88) desc = desc.substring(0, 85) + "...";
                byId.put(id, new Option(id, disp, desc.length() > 0 ? desc : "Model từ tài khoản Google AI Studio"));
            }
        }
        if (byId.isEmpty()) return out;

        // Ưu tiên xếp các model quen thuộc (PRESETS) theo thứ tự rõ ràng, sau đó tới các model mới khác
        for (int i = 0; i < PRESETS.length; i++) {
            Option hit = byId.remove(PRESETS[i].id);
            if (hit != null) out.add(hit);
        }
        ArrayList<Option> extras = new ArrayList<Option>(byId.values());
        Collections.sort(extras, new Comparator<Option>() {
            public int compare(Option a, Option b) {
                return b.id.compareTo(a.id);   // bản mới hơn (số lớn hơn) lên trên
            }
        });
        out.addAll(extras);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static boolean supportsGenerateContent(Object methodsObj) {
        if (!(methodsObj instanceof List)) return false;
        List<Object> methods = (List<Object>) methodsObj;
        for (int i = 0; i < methods.size(); i++) {
            if ("generateContent".equals(methods.get(i))) return true;
        }
        return false;
    }

    private static String str(Object o) {
        return o instanceof String ? ((String) o).trim() : "";
    }
}
