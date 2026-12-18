package com.maktabati.app;

import android.graphics.Bitmap;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * التعرّف الضوئي على صفحة عربية بنموذج Gemini (بمفتاح مجاني من aistudio.google.com) عبر واجهته المتوافقة مع OpenAI.
 * يُرجع {المتن، الحاشية}. يعيد المحاولة عند «طلبات كثيرة» لأن الحد المجاني بالدقيقة.
 */
final class GeminiOcr {
    private GeminiOcr() { }

    static final String URL_ = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
    static final String PROMPT = "انسخ النص المكتوب في صورة هذه الصفحة حرفيًا كما هو، بالعربية، دون أي زيادة أو شرح أو تلخيص أو تصحيح. "
            + "احفظ التشكيل وعلامات الترقيم كما في الصورة، وكل سطر في الصورة سطرًا مستقلًا، والفقرات كما هي. "
            + "لا تكتب رقم الصفحة ولا رأس الصفحة المكرر. إن كان في أسفل الصفحة حواشٍ (هوامش) فاكتب قبلها سطرًا فيه __________ وحده ثم الحواشي بأرقامها. "
            + "إن لم يكن في الصورة نص فاكتب: (لا نص). لا تستعمل تنسيق Markdown.";

    static String[] page(String key, Bitmap bm) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.JPEG, 85, bo);
        String b64 = Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        JSONObject req = new JSONObject();
        req.put("model", "gemini-2.5-flash");
        req.put("temperature", 0);
        JSONArray content = new JSONArray();
        content.put(new JSONObject().put("type", "text").put("text", PROMPT));
        content.put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + b64)));
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "user").put("content", content));
        req.put("messages", msgs);
        byte[] body = req.toString().getBytes(StandardCharsets.UTF_8);
        Exception last = null;
        for (int attempt = 0; attempt < 6; attempt++) {
            HttpURLConnection c = (HttpURLConnection) new URL(URL_).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(180000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + key);
            try (OutputStream os = c.getOutputStream()) { os.write(body); }
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String s = is == null ? "" : new String(Mcp.readAll(is), StandardCharsets.UTF_8);
            if (code == 429 || code == 503 || code == 500) { // الحد المجاني بالدقيقة أو ازدحام: انتظر ثم أعد
                last = new Exception(code == 429 ? "بلغت الحد المجاني لـ Gemini (في الدقيقة أو اليوم)؛ أكمل لاحقًا" : "خادم Gemini مشغول (" + code + ")");
                Thread.sleep(Math.min(65000, 12000L * (attempt + 1)));
                continue;
            }
            if (code == 400 && s.contains("API key")) throw new Exception("مفتاح Gemini غير صحيح");
            if (code == 401 || code == 403) throw new Exception("مفتاح Gemini غير صحيح أو غير مفعّل");
            if (code >= 400) throw new Exception("Gemini أجاب بالرمز " + code + (s.isEmpty() ? "" : ": " + s.substring(0, Math.min(160, s.length()))));
            JSONArray ch = new JSONObject(s).optJSONArray("choices");
            if (ch == null || ch.length() == 0) return new String[]{"", ""};
            String t = ch.getJSONObject(0).getJSONObject("message").optString("content").trim();
            t = t.replaceAll("(?m)^```\\w*\\s*$", "").trim();
            if (t.equals("(لا نص)")) t = "";
            int k = t.indexOf("__________");
            if (k < 0) return new String[]{t, ""};
            String foot = t.substring(k).replaceFirst("^_{5,}\\s*", "").trim();
            return new String[]{t.substring(0, k).trim(), foot};
        }
        throw last == null ? new Exception("تعذّر التعرّف") : last;
    }
}
