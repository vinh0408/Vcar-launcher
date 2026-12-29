import com.lamslab.launcher.GeminiModels;
import java.util.List;

/** Unit test cho GeminiModels (preset + lọc/phân tích JSON /v1beta/models). */
public class GeminiModelsTest {
    private static int pass, fail;

    private static void ok(boolean cond, String name) {
        if (cond) pass++;
        else { fail++; System.err.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        // 1. Preset mặc định
        List<GeminiModels.Option> def = GeminiModels.defaultList();
        ok(def.size() >= 6, "preset có ít nhất 6 model");
        ok(GeminiModels.DEFAULT_MODEL.equals(def.get(0).id), "mặc định đứng đầu danh sách");
        ok(GeminiModels.summaryFor("").contains(GeminiModels.DEFAULT_MODEL), "summaryFor rỗng dùng mặc định");
        ok(GeminiModels.summaryFor("gemini-4-neon").contains("Gemini 4 Neon"), "summaryFor hiển thị tên đẹp");
        ok("gemini-custom-x".equals(GeminiModels.summaryFor("gemini-custom-x")), "summaryFor giữ nguyên tên tùy chỉnh");

        // 2. Bộ lọc model chat
        ok(GeminiModels.isChatModel("gemini-flash-latest"), "flash-latest hợp lệ");
        ok(GeminiModels.isChatModel("gemini-helium"), "helium hợp lệ");
        ok(GeminiModels.isChatModel("gemini-4-neon"), "4-neon hợp lệ");
        ok(GeminiModels.isChatModel("gemini-3.5-flash-lite"), "3.5-flash-lite hợp lệ");
        ok(!GeminiModels.isChatModel("gemini-3.8-flash-tts"), "loại TTS");
        ok(!GeminiModels.isChatModel("gemini-3.1-flash-image"), "loại image");
        ok(!GeminiModels.isChatModel("gemini-nano-banana-3"), "loại nano-banana");
        ok(!GeminiModels.isChatModel("gemini-live-1"), "loại live audio");
        ok(!GeminiModels.isChatModel("gemini-2.0-flash"), "loại 2.0 đã ngừng");
        ok(!GeminiModels.isChatModel("text-embedding-004"), "loại embedding không phải gemini-");

        // 3. Parse JSON /v1beta/models
        String sample = "{"
                + "\"models\":["
                + "{\"name\":\"models/gemini-3.8-flash-tts\",\"displayName\":\"TTS\",\"supportedGenerationMethods\":[\"generateContent\"]},"
                + "{\"name\":\"models/gemini-4-neon\",\"displayName\":\"Gemini 4 Neon\",\"description\":\"Pro model\",\"supportedGenerationMethods\":[\"generateContent\"]},"
                + "{\"name\":\"models/gemini-5-future\",\"displayName\":\"Gemini 5 Future\",\"description\":\"Next gen model\",\"supportedGenerationMethods\":[\"generateContent\",\"countTokens\"]},"
                + "{\"name\":\"models/gemini-no-gen\",\"displayName\":\"NoGen\",\"supportedGenerationMethods\":[\"embedContent\"]},"
                + "{\"name\":\"models/gemini-flash-latest\",\"displayName\":\"Flash Latest\",\"supportedGenerationMethods\":[\"generateContent\"]}"
                + "]}";
        List<GeminiModels.Option> parsed = GeminiModels.parseModelsJson(sample);
        ok(parsed.size() == 3, "chỉ giữ 3 model chat generateContent, got " + parsed.size());
        ok("gemini-flash-latest".equals(parsed.get(0).id), "preset flash-latest lên đầu");
        ok("gemini-4-neon".equals(parsed.get(1).id), "preset 4-neon thứ hai kèm mô tả tiếng Việt");
        ok(parsed.get(1).note.contains("AI Pro"), "giữ ghi chú tiếng Việt cho preset");
        ok("gemini-5-future".equals(parsed.get(2).id), "giữ model mới phát hành từ API");
        ok("Gemini 5 Future".equals(parsed.get(2).label), "giữ displayName của model mới");

        // 4. JSON lỗi / rỗng không ném ngoại lệ
        ok(GeminiModels.parseModelsJson(null).isEmpty(), "null an toàn");
        ok(GeminiModels.parseModelsJson("{bad").isEmpty(), "JSON lỗi an toàn");

        System.out.println("GeminiModelsTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
