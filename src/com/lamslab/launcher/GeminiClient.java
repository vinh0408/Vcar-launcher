package com.lamslab.launcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

/**
 * Gọi Gemini (Google AI Studio) qua REST generateContent. Không thư viện ngoài, chạy ở luồng nền.
 * Mọi lỗi trả về Reply có `error`, không ném ra ngoài.
 */
final class GeminiClient {
    static final String DEFAULT_MODEL = GeminiModels.DEFAULT_MODEL;
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String LIST_URL = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100";

    static final class Turn {
        final String role, text;   // role: "user" | "model"
        Turn(String role, String text) { this.role = role; this.text = text; }
    }

    static final class Reply {
        String text, error;
        int httpCode;
    }

    static final class ModelsResult {
        List<GeminiModels.Option> models = new java.util.ArrayList<GeminiModels.Option>();
        String error;
        int httpCode;
    }

    /** Lấy danh sách model khả dụng theo API key (chạy ở luồng nền). */
    static ModelsResult listModels(String key) {
        ModelsResult r = new ModelsResult();
        if (key == null || key.trim().length() == 0) {
            r.error = "Chưa nhập Gemini API key";
            return r;
        }
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(LIST_URL).openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            c.setRequestProperty("x-goog-api-key", key.trim());
            r.httpCode = c.getResponseCode();
            InputStream in = r.httpCode >= 400 ? c.getErrorStream() : c.getInputStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
                br.close();
            }
            if (r.httpCode >= 400) {
                JSONObject res = sb.length() > 0 ? new JSONObject(sb.toString()) : new JSONObject();
                JSONObject e = res.optJSONObject("error");
                String msg = e != null ? e.optString("message", "") : "";
                r.error = r.httpCode == 400 && msg.toLowerCase().contains("api key") ? "Gemini API key không hợp lệ"
                        : r.httpCode == 403 ? "Key không có quyền truy cập (403)"
                        : "Không tải được danh sách (" + r.httpCode + ")";
                return r;
            }
            r.models = GeminiModels.parseModelsJson(sb.toString());
            if (r.models.isEmpty()) r.error = "Không tìm thấy model phù hợp cho key này";
        } catch (Throwable t) {
            r.error = t instanceof java.net.UnknownHostException || t instanceof java.net.SocketTimeoutException
                    || t instanceof java.net.ConnectException ? "Không có mạng hoặc mạng chậm" : "Lỗi: " + t.getClass().getSimpleName();
        } finally {
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
        }
        return r;
    }

    static Reply ask(String key, String model, String system, List<Turn> history) {
        Reply r = new Reply();
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            body.put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system))));
            JSONArray contents = new JSONArray();
            for (Turn t : history) {
                contents.put(new JSONObject().put("role", t.role)
                        .put("parts", new JSONArray().put(new JSONObject().put("text", t.text))));
            }
            body.put("contents", contents);
            body.put("generationConfig", new JSONObject().put("temperature", 0.7).put("maxOutputTokens", 1024));

            String m = model == null || model.trim().length() == 0 ? DEFAULT_MODEL : model.trim();
            c = (HttpURLConnection) new URL(BASE + m + ":generateContent").openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(10000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("x-goog-api-key", key);
            OutputStream out = c.getOutputStream();
            out.write(body.toString().getBytes("UTF-8"));
            out.close();

            r.httpCode = c.getResponseCode();
            InputStream in = r.httpCode >= 400 ? c.getErrorStream() : c.getInputStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
                br.close();
            }
            JSONObject res = sb.length() > 0 ? new JSONObject(sb.toString()) : new JSONObject();
            if (r.httpCode >= 400) {
                JSONObject e = res.optJSONObject("error");
                String msg = e != null ? e.optString("message", "") : "";
                r.error = r.httpCode == 400 && msg.toLowerCase().contains("api key") ? "Gemini API key không hợp lệ"
                        : r.httpCode == 403 ? "Key không có quyền dùng Gemini (403)"
                        : r.httpCode == 404 ? "Không tìm thấy model \"" + m + "\""
                        : r.httpCode == 429 ? "Đã hết lượt gọi Gemini, thử lại sau ít phút"
                        : "Gemini lỗi " + r.httpCode + (msg.length() > 0 ? ": " + msg : "");
                return r;
            }
            StringBuilder text = new StringBuilder();
            JSONArray cands = res.optJSONArray("candidates");
            if (cands != null && cands.length() > 0) {
                JSONObject content = cands.getJSONObject(0).optJSONObject("content");
                JSONArray parts = content != null ? content.optJSONArray("parts") : null;
                if (parts != null) {
                    for (int i = 0; i < parts.length(); i++) {
                        JSONObject p = parts.getJSONObject(i);
                        if (p.optBoolean("thought", false)) continue;
                        text.append(p.optString("text", ""));
                    }
                }
            }
            r.text = text.toString().trim();
            if (r.text.length() == 0) r.error = "Gemini không trả lời (có thể câu hỏi bị chặn)";
        } catch (Throwable t) {
            r.error = t instanceof java.net.UnknownHostException || t instanceof java.net.SocketTimeoutException
                    || t instanceof java.net.ConnectException ? "Không có mạng hoặc mạng chậm" : "Lỗi: " + t.getClass().getSimpleName();
        } finally {
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
        }
        return r;
    }
}
