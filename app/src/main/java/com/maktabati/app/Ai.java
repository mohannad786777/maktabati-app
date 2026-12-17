package com.maktabati.app;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * طبقة الذكاء الاصطناعي الاختيارية: أي خادم بطريقة OpenAI (chat/completions):
 * Ollama على حاسوبك، أو LM Studio، أو DeepSeek، أو غيرها بمفتاح.
 * يعطى النموذج النقل ونصوص المصادر التي رجعت من الخوادم، فيحكم بناءً عليها لا من ذاكرته.
 */
final class Ai {
    private Ai() { }

    /** {الاسم، العنوان الافتراضي، النموذج الافتراضي، هل يحتاج مفتاحًا، شرح} */
    static final String[][] PROVIDERS = {
            {"مجاني بلا مفتاح — يعمل من الهاتف مباشرة (Pollinations)", "https://text.pollinations.ai/openai", "openai", "",
                    "مشروع مفتوح المصدر، بلا تسجيل ولا مفتاح. أبطأ قليلًا: طلب كل 15 ثانية تقريبًا، فيُفحص نقل بعد نقل."},
            {"Groq — مجاني بمفتاح، سريع جدًا", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "key",
                    "نماذج مفتوحة (Llama وQwen) على خوادم سريعة جدًا. المفتاح مجاني من console.groq.com."},
            {"Google Gemini — مجاني بمفتاح", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "key",
                    "جيد جدًا في العربية. المفتاح مجاني من aistudio.google.com."},
            {"OpenRouter — نماذج مفتوحة مجانية بمفتاح مجاني", "https://openrouter.ai/api/v1", "google/gemma-4-31b-it:free", "key",
                    "بوابة لنماذج مفتوحة كثيرة؛ ما ينتهي اسمه بـ :free مجاني. المفتاح من openrouter.ai."},
            {"DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", "key", "سريع ورخيص، بمفتاح مدفوع من platform.deepseek.com."},
            {"Ollama (على حاسوبك)", "http://192.168.1.10:11434/v1", "qwen2.5:7b", "", "مجاني ومحلي: ثبّت Ollama على الحاسوب، ونزّل نموذجًا، واكتب هنا عنوان حاسوبك في شبكة البيت."},
            {"Jais 2 من الإمارات (على حاسوبك عبر Ollama)", "http://192.168.1.10:11434/v1", "hf.co/inception42/Jais-2-8B-Chat-GGUF:Q4_K_M", "",
                    "أقوى نموذج عربي مفتوح الأوزان (G42 وجامعة محمد بن زايد). على الحاسوب: ollama pull hf.co/inception42/Jais-2-8B-Chat-GGUF:Q4_K_M ثم اكتب عنوان حاسوبك هنا."},
            {"LM Studio / Jan / llama.cpp (على حاسوبك)", "http://192.168.1.10:1234/v1", "local-model", "", "أي برنامج على حاسوبك يقدّم خادمًا بطريقة OpenAI."},
            {"خادم آخر بطريقة OpenAI", "https://", "", "key", "اكتب العنوان والنموذج والمفتاح."},
    };

    /** يملأ إعدادات المزوّد المجاني بلا مفتاح إن لم يُضبط شيء */
    static void ensureDefault(SharedPreferences p) {
        if (p.getString("ai_url", "").isEmpty())
            p.edit().putInt("ai_prov", 0).putString("ai_url", PROVIDERS[0][1]).putString("ai_model", PROVIDERS[0][2]).apply();
    }

    private static long last;

    static boolean enabled(SharedPreferences p) { return p.getBoolean("ai_on", false) && !p.getString("ai_url", "").isEmpty(); }

    static boolean slow(SharedPreferences p) { return p.getString("ai_url", "").contains("pollinations") && p.getString("ai_key", "").isEmpty(); }

    static String label(SharedPreferences p) {
        int i = Math.max(0, Math.min(PROVIDERS.length - 1, p.getInt("ai_prov", 0)));
        return PROVIDERS[i][0] + " — " + p.getString("ai_model", PROVIDERS[i][2]);
    }

    static String chat(SharedPreferences p, String system, String user, int maxTokens) throws Exception {
        String base = p.getString("ai_url", "").trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String url = base.endsWith("/chat/completions") || base.endsWith("/openai") ? base : base + "/chat/completions";
        if (slow(p)) { // المجاني بلا مفتاح: طلب كل 15 ثانية تقريبًا
            synchronized (Ai.class) {
                long wait = last + 15500 - System.currentTimeMillis();
                if (wait > 0) Thread.sleep(wait);
                last = System.currentTimeMillis();
            }
        }
        JSONObject req = new JSONObject();
        req.put("model", p.getString("ai_model", ""));
        req.put("temperature", 0.1);
        req.put("max_tokens", maxTokens);
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "system").put("content", system));
        msgs.put(new JSONObject().put("role", "user").put("content", user));
        req.put("messages", msgs);
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(240000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        String key = p.getString("ai_key", "");
        if (!key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
        try (OutputStream os = c.getOutputStream()) { os.write(req.toString().getBytes(StandardCharsets.UTF_8)); }
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String s = is == null ? "" : new String(Mcp.readAll(is), StandardCharsets.UTF_8);
        if (code == 401 || code == 403) throw new Exception("المفتاح غير صحيح أو لم يُكتب: اكتبه في «إعدادات الذكاء الاصطناعي»، أو اختر المزوّد المجاني بلا مفتاح");
        if (code == 429) throw new Exception("طلبات كثيرة في وقت قصير؛ أعد المحاولة بعد دقيقة");
        if (code == 404) throw new Exception("العنوان أو اسم النموذج غير صحيح");
        if (code >= 400) throw new Exception("النموذج أجاب بالرمز " + code + (s.isEmpty() ? "" : ": " + s.substring(0, Math.min(200, s.length()))));
        JSONObject r = new JSONObject(s);
        JSONArray ch = r.optJSONArray("choices");
        if (ch == null || ch.length() == 0) throw new Exception("لا جواب من النموذج");
        String out = ch.getJSONObject(0).getJSONObject("message").optString("content");
        return out.replaceAll("(?s)<think>.*?</think>", "").trim(); // نماذج «التفكير» تكتب تفكيرها بين وسمين
    }

    static final String SYSTEM = "أنت محقق في النصوص الإسلامية والعربية. تحكم على النقل فقط بناءً على نصوص المصادر المعطاة لك، "
            + "ولا تذكر من ذاكرتك نصًّا أو كتابًا أو صفحة أو درجة حديث لم ترد في المصادر المعطاة. "
            + "إن لم تكفِ المصادر فقل ذلك صراحة. اكتب بالعربية.";

    static String lengthRule(int len) {
        return len == 0 ? "اكتب الحكم في سطر واحد."
                : len == 1 ? "اكتب الحكم ثم الدليل في سطرين أو ثلاثة، مع اسم الكتاب والموضع."
                : "اكتب تحقيقًا موسعًا: الحكم، ثم نص المصدر، ثم الفروق بين اللفظين إن وُجدت، ثم ما يترتب عليها (تحريف أو زيادة أو نسبة خاطئة)، ثم المصادر كلها.";
    }
}
