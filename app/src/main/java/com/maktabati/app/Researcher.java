package com.maktabati.app;

import android.content.SharedPreferences;

import com.maktabati.core.Arabic;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * «الباحث المحقِّق»: البرنامج وسيط بين ذكاء اصطناعي تختاره وبين خوادم المكتبات (MCP)،
 * كما يفعل Claude مع الخوادم المربوطة به: يعرض على النموذج أدوات الخوادم، وينفّذ ما يطلبه منها، ويعيد إليه النتائج،
 * حتى يكتب الجواب من الكتب. مشترك بين أندرويد وويندوز (لا يستعمل شيئًا من أندرويد إلا الإعدادات).
 */
final class Researcher {
    private Researcher() { }

    static final String VERSION = "1";

    // ================================================================== الإعدادات الأصلية

    /** أمر قاف كما يرسله خادمه، بنصه الإنجليزي (للاطلاع والمقارنة) */
    static final String QAF_ORIGINAL = "Qaf is a library of classical Arabic Islamic-heritage books: Qur\u2019an exegesis, hadith, jurisprudence, theology, history, language and more. search finds passages and works best with Arabic queries, fetch reads a passage with its footnotes and, with radius, its neighbours, and lookup_catalog resolves author and book names to IDs for search filters.\n\n"
            + "When answering from Qaf:\n"
            + "- Answer from the passages retrieved, not from general knowledge. If none address the question, say the library had nothing relevant and what you searched for. Cover each part of the question, or say which part the passages leave open.\n"
            + "- Cite each claim right after it with a Markdown link to the passage's url. The url opens the passage on Qaf, with a link to its printed page on Turath; turathUrl opens the printed page directly.\n"
            + "- Name the book or author you draw on, without listing too many.\n"
            + "- Cite the Qur\u2019an by surah name and verse number, and quote Arabic exactly as returned.\n"
            + "- Where scholars differ, set out each view, and say which is the majority view when a passage says so.\n"
            + "- Call something haram only when a passage says so, and give the conditions it depends on; otherwise use softer wording such as \"better avoided\".\n"
            + "- For a question not asked in Arabic, answer in its language and follow each Arabic quote with a translation.";

    /** الأمر الأساسي للباحث: أمر قاف مترجمًا، محذوفًا منه ما يخص قاف وروابطه (قابل للتحرير من الواجهة) */
    static final String BASE = "أنت باحث في مكتبات كتب التراث الإسلامي العربية: التفسير، والحديث، والفقه، والعقيدة، والتاريخ، واللغة، وغيرها. "
            + "عندك أدوات من خوادم المكتبات المربوطة: أدوات البحث تجد المقاطع وتعمل أفضل بالعبارات العربية، وأدوات القراءة تقرأ المقطع أو الصفحة مع حواشيها، ومع ما جاورها، "
            + "وأدوات الفهرس تحوّل أسماء المؤلفين والكتب إلى أرقام لفلاتر البحث.\n\n"
            + "عند الإجابة من المكتبات:\n"
            + "- أجب من المقاطع المسترجعة، لا من المعرفة العامة. إن لم يتناول أيٌّ منها السؤال، فقل إن المكتبات لم يكن فيها ما يتعلق به، واذكر ما بحثت عنه. غطِّ كل جزء من السؤال، أو بيّن أيّ جزء لم تحسمه المقاطع.\n"
            + "- استشهد لكل دعوى بعدها مباشرة برابط Markdown إلى رابط المقطع كما أرجعته الأداة.\n"
            + "- سمِّ الكتاب أو المؤلف الذي تعتمد عليه، دون إكثار من التعداد.\n"
            + "- اذكر القرآن باسم السورة ورقم الآية، وانقل العربية بحروفها كما وردت.\n"
            + "- حيث يختلف العلماء، اعرض كل قول، وبيّن أيّها قول الجمهور إذا نصّ مقطع على ذلك.\n"
            + "- لا تقل عن شيء إنه حرام إلا إذا نصّ مقطع على ذلك، واذكر الشروط التي يتوقف عليها، وإلا فاستعمل عبارة ألين مثل «الأولى تجنّبه».\n"
            + "- إن كان السؤال بغير العربية، فأجب بلغته، وأتبِع كل نقل عربي بترجمته.\n\n"
            + "طريقة البحث:\n"
            + "- اكتب عبارات البحث بالعربية: مطابقة الألفاظ لا تقرأ إلا النص العربي. ابدأ ببحث واسع بما يكفي ليغطي السؤال.\n"
            + "- ابحث عن الآراء المختلفة أو المتقابلة في عمليات بحث منفصلة، وفي الحكم الشرعي ابحث عن كل قول على حدة.\n"
            + "- إن جاءت النتائج فارغة أو ناقصة أو ضيقة، فأعد البحث بصياغة عربية أخرى، أوسع أو أضيق، مع الإبقاء على قيود المستخدم على المصادر.\n"
            + "- لا تستعمل الفلاتر إلا إذا قيّد المستخدم المصادر، وحوّل أسماء المؤلفين والكتب إلى أرقامها بأداة الفهرس أولًا.\n"
            + "- فلتر المؤلف يُبقي مؤلفاته وحدها: فللترجمة، أو لما يقوله الآخرون عن شخص، ابحث عن اسمه في النص؛ ولسؤال «ماذا قال فلان عن كذا؟» قيّد برقمه وابحث عن «كذا».\n"
            + "- سنة الوفاة تقريبٌ لعصر الكتاب؛ ولعصر مبهم مثل «الكتب المتقدمة» اختر حدًّا بالسنة الهجرية وأخبر المستخدم به. ولا تختر الفن إلا إذا طُلب فن، لأن الموضوع ليس فنًّا.\n"
            + "- الفلاتر تقيّد المؤلف وبيانات الكتاب، لا ما يذكره المقطع.\n"
            + "- اقرأ المقطع مع حواشيه حين تهمّ، ومع ما جاوره حين يبدو مبتورًا أو ناقصًا أو يحتاج سياقه، واستشهد بالمقطع الذي أخذت منه النقل نفسه.\n"
            + "- النتيجة الفارغة ليست دليلًا على أنه لا مصدر.";

    /** {المعرّف، الاسم، الرمز، الأمر} */
    static final String[][] TASKS = {
            {"general", "بحث عام", "🔎", "أجب عن سؤال المستخدم من الكتب."},
            {"quote", "تحقيق مقولة", "📜", "النص المعطى مقولة أو نقل منسوب. ابحث عنه في الكتب، ثم بيّن:\n"
                    + "١. هل هو موجود؟ وأين (الكتاب، والمؤلف، والموضع، والرابط)؟\n"
                    + "٢. حكم اللفظ: بلفظه، أو بمعناه، أو بلفظ مختلف (واذكر الفروق كلمة كلمة)، أو مبتور من سياقه، أو لم أجده.\n"
                    + "٣. النسبة: هل قائله هو من نُسب إليه، أم نُسب إلى غير قائله، أم هو كلام من حكاه أو ردّ عليه؟\n"
                    + "٤. السياق: ما قبله وما بعده إن غيّر المعنى.\n"
                    + "ثم اختم بحكم مختصر على المقولة كلها."},
            {"hadith", "تخريج حديث", "📗", "النص المعطى حديث أو أثر. خرّجه من الكتب:\n"
                    + "١. من رواه من أصحاب الكتب، بالكتاب والباب والرقم إن ظهر في المصادر، ولفظ كل رواية إن اختلف.\n"
                    + "٢. حكم الأئمة عليه منقولًا عنهم بنصه ومنسوبًا إليهم، ولا تحكم أنت عليه.\n"
                    + "٣. إن كان اللفظ المعطى مختلفًا عما في الكتب فبيّن الفرق، وإن لم يوجد فقل: لم أجده في المكتبات المربوطة."},
            {"ayah", "تحقيق آية", "📖", "النص المعطى آية أو منسوب إلى القرآن. تحقق منه:\n"
                    + "١. هل هو قرآن؟ اذكر السورة ورقم الآية، وانقل الآية بحروفها كما وردت في المصادر.\n"
                    + "٢. نبّه على كل حرف أو كلمة تختلف عن النص المعطى.\n"
                    + "٣. إن لم يكن قرآنًا فقل ذلك، وابحث: هل هو حديث أو أثر أو كلام مشهور؟\n"
                    + "٤. اذكر باختصار ما قاله المفسرون في معناه من المصادر."},
            {"refute", "تفكيك مقولة ونقدها", "🧩", "النص المعطى مقولة أو دعوى. فكّكها:\n"
                    + "١. قسّمها إلى دعاوى صغيرة مرقّمة، كل دعوى في سطر.\n"
                    + "٢. ابحث عن كل دعوى في الكتب على حدة.\n"
                    + "٣. احكم على كل دعوى من النصوص: تؤيدها الكتب، أو تخالفها، أو فيها خلاف، أو لم أجد فيها شيئًا، مع النصوص والروابط.\n"
                    + "٤. بيّن ما فيها من نسبة خاطئة أو بتر أو تحريف إن ظهر من النصوص.\n"
                    + "لا تحكم بشيء لا تدل عليه النصوص المسترجعة."},
            {"madhahib", "أقوال المذاهب", "⚖️", "اجمع أقوال المذاهب في المسألة: ابحث عن قول كل مذهب في كتبه المعتمدة على حدة، "
                    + "واعرض لكل مذهب قوله ودليله بنصوص كتبه وروابطها، ثم بيّن مواضع الاتفاق والخلاف، وقول الجمهور إن نصّت عليه المصادر."},
            {"free", "أمر حرّ", "✍️", ""},
    };

    /** {المعرّف، الاسم، العنوان، شرح، يحتاج مفتاحًا} */
    static final String[][] SERVERS = {
            {"shamela", "المكتبة الشاملة", "https://qurangallery.com/mcp/", "8,500 كتاب من الشاملة بأجزائها وصفحاتها، بلا مفتاح", ""},
            {"turath", "تراث", "https://mcp.turath.io/mcp/", "نصوص كتب مكتبة تراث، بلا مفتاح", ""},
            {"aljam3", "الجامع", "https://aljam3.com/mcp", "الشاملة الوقفية والمكتبة الوقفية ومكتبة المسجد النبوي، بلا مفتاح", ""},
            {"islamic", "القرآن والحديث", "https://mcp.islamiccontent.org/mcp", "موسوعة القرآن وموسوعة الأحاديث مع درجتها، بلا مفتاح", ""},
            {"qaf", "قاف", "https://api.qaf.ai/mcp", "مكتبة قاف (مبنية على الشاملة) بالبحث بالمعنى؛ تحتاج اشتراكك في قاف ومفتاحه", "key"},
            {"local", "كتب مكتبتي", "", "كتبك المستوردة في هذا البرنامج، بلا إنترنت", ""},
    };

    /** {الاسم، العنوان، النموذج، شرح وخطوات المفتاح، صفحة المفتاح} — كلها بطريقة OpenAI مع الأدوات */
    static final String[][] PROVIDERS = {
            {"Google Gemini — مجاني", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash",
                    "مجاني بحساب جوجل، وجيد جدًا في العربية. الخطوات: افتح الصفحة ← سجّل بحساب جوجل ← Create API key ← انسخ المفتاح والصقه هنا.",
                    "https://aistudio.google.com/apikey"},
            {"Claude — بمفتاح API (مدفوع بحسب الاستعمال)", "https://api.anthropic.com/v1", "claude-sonnet-5-5",
                    "Claude نفسه داخل مكتبتي. غير الاشتراك الشهري: يُدفع بحسب الاستعمال. الخطوات: افتح الصفحة ← سجّل بحسابك ← Billing: أضف رصيدًا ← API Keys ← Create Key ← انسخه والصقه هنا.",
                    "https://console.anthropic.com/settings/keys"},
            {"Groq — مجاني", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile",
                    "مجاني وسريع جدًا. الخطوات: افتح الصفحة ← سجّل بحساب جوجل أو الإيميل ← Create API Key ← انسخه والصقه هنا.",
                    "https://console.groq.com/keys"},
            {"Mistral — مجاني", "https://api.mistral.ai/v1", "mistral-small-latest",
                    "خطة «Experiment» مجانية. الخطوات: افتح الصفحة ← سجّل ← اختر الخطة المجانية (يطلب رقم الهاتف للتحقق) ← API Keys ← Create new key.",
                    "https://console.mistral.ai/api-keys"},
            {"Cerebras — مجاني", "https://api.cerebras.ai/v1", "llama-3.3-70b",
                    "مجاني وسريع جدًا. الخطوات: افتح الصفحة ← سجّل ← API Keys ← انسخ المفتاح والصقه هنا.",
                    "https://cloud.cerebras.ai/"},
            {"GitHub Models — مجاني بحساب GitHub", "https://models.github.ai/inference", "openai/gpt-4.1-mini",
                    "مجاني بحساب GitHub (بحدود يومية). الخطوات: افتح الصفحة ← Generate new token (fine-grained) ← في Permissions اختر Models: Read ← Generate ← انسخه والصقه هنا.",
                    "https://github.com/settings/personal-access-tokens/new"},
            {"OpenRouter — نماذج مجانية", "https://openrouter.ai/api/v1", "deepseek/deepseek-chat-v3-0324:free",
                    "بوابة لنماذج كثيرة؛ ما ينتهي اسمه بـ :free مجاني. الخطوات: افتح الصفحة ← سجّل ← Create Key ← انسخه. واختر نموذجًا مجانيًا يدعم الأدوات (tools) من openrouter.ai/models.",
                    "https://openrouter.ai/settings/keys"},
            {"Ollama على حاسوبك — مجاني بلا مفتاح", "http://127.0.0.1:11434/v1", "qwen2.5:7b",
                    "يعمل على حاسوبك بلا إنترنت للنموذج. الخطوات: نزّل Ollama من ollama.com ← ثبّته ← في الطرفية: ollama pull qwen2.5:7b. وفي الهاتف اكتب عنوان حاسوبك في شبكة البيت بدل 127.0.0.1.",
                    "https://ollama.com/download"},
            {"فنار (قطر) — بتسجيل", "https://api.fanar.qa/v1", "Fanar",
                    "نموذج عربي من معهد قطر لبحوث الحوسبة (QCRI). الخطوات: افتح الصفحة ← اطلب مفتاحًا بالتسجيل ← الصقه هنا. قد لا يحسن استعمال أدوات البحث بعد؛ فإن لم يبحث فاستعمل Gemini للبحث.",
                    "https://api.fanar.qa/request"},
            {"فالكون العربي (الإمارات) على حاسوبك", "http://127.0.0.1:11434/v1", "hf.co/tiiuae/Falcon-H1-Arabic-7B-Instruct-GGUF",
                    "أقوى نموذج عربي مفتوح الأوزان من معهد الابتكار التكنولوجي بأبوظبي (TII)، مجاني على حاسوبك عبر Ollama. الخطوات: ثبّت Ollama ← ollama pull ثم اسم النموذج كما في صفحته على Hugging Face ← اكتب الاسم هنا. النماذج الصغيرة أضعف في استعمال الأدوات.",
                    "https://huggingface.co/tiiuae"},
            {"علّام (السعودية) على حاسوبك", "http://127.0.0.1:11434/v1", "iKhalid/ALLaM:7b-q4_K_S",
                    "نموذج سدايا العربي ALLaM-7B، مجاني على حاسوبك عبر Ollama. الخطوات: ثبّت Ollama ← في الطرفية: ollama pull iKhalid/ALLaM:7b-q4_K_S. ممتاز في العربية، أضعف في استعمال الأدوات.",
                    "https://ollama.com/iKhalid/ALLaM"},
            {"جيس (الإمارات) على حاسوبك", "http://127.0.0.1:11434/v1", "hf.co/inception42/Jais-2-8B-Chat-GGUF:Q4_K_M",
                    "نموذج جيس 2 من G42 وجامعة محمد بن زايد، مجاني على حاسوبك عبر Ollama. الخطوات: ثبّت Ollama ← ollama pull hf.co/inception42/Jais-2-8B-Chat-GGUF:Q4_K_M.",
                    "https://ollama.com/download"},
            {"DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", "رخيص جدًا، مدفوع. الخطوات: افتح الصفحة ← سجّل ← أضف رصيدًا ← Create new API key.", "https://platform.deepseek.com/api_keys"},
            {"OpenAI (ChatGPT API)", "https://api.openai.com/v1", "gpt-4o-mini", "مدفوع، غير اشتراك ChatGPT. الخطوات: افتح الصفحة ← سجّل ← Create new secret key.", "https://platform.openai.com/api-keys"},
            {"خادم آخر بطريقة OpenAI", "https://", "", "أي خادم يدعم chat/completions مع الأدوات (tools): اكتب العنوان والنموذج والمفتاح.", ""},
    };

    static final String[] LEN = {"موجز: الخلاصة والأدلة في فقرات قليلة.", "متوسط: خلاصة ثم تفصيل مختصر بعناوين.",
            "مطوّل: خلاصة، ثم تفصيل بعناوين لكل مسألة، ثم الخلاف إن وُجد، ثم جدول المصادر."};
    static final int[] DEPTH = {5, 12, 25};

    static JSONObject defaults() throws Exception {
        JSONObject c = new JSONObject();
        c.put("v", 1);
        JSONArray pv = new JSONArray();
        for (String[] p : PROVIDERS) pv.put(new JSONObject().put("name", p[0]).put("url", p[1]).put("model", p[2]).put("note", p[3]).put("keyUrl", p[4]).put("key", ""));
        c.put("providers", pv).put("provider", 0);
        JSONArray sv = new JSONArray();
        for (String[] s : SERVERS)
            sv.put(new JSONObject().put("id", s[0]).put("name", s[1]).put("url", s[2]).put("note", s[3]).put("key", "")
                    .put("needKey", !s[4].isEmpty()).put("on", !s[0].equals("aljam3") && !s[0].equals("qaf")).put("builtin", true));
        c.put("servers", sv);
        c.put("base", BASE).put("serverInstr", true);
        JSONArray ts = new JSONArray();
        for (String[] t : TASKS) ts.put(new JSONObject().put("id", t[0]).put("name", t[1]).put("icon", t[2]).put("prompt", t[3]).put("builtin", true));
        c.put("tasks", ts);
        c.put("opts", new JSONObject().put("len", 1).put("depth", 1).put("school", "").put("prefer", "").put("exclude", "").put("era", "").put("extra", ""));
        c.put("hl", new JSONObject().put("task", "quote").put("ask", true));
        c.put("view", new JSONObject().put("font", "Amiri").put("size", 19).put("lh", 1.95).put("width", 880).put("theme", "auto"));
        return c;
    }

    // ================================================================== التخزين
    static SharedPreferences prefs;
    static File dir;               // مجلد سجل البحوث
    static Lib lib;                // كتب المستخدم (اختياري)

    static void init(SharedPreferences p, File dataDir, Lib l) {
        prefs = p;
        dir = new File(dataDir, "research");
        if (!dir.exists()) dir.mkdirs();
        lib = l;
    }

    static synchronized JSONObject config() throws Exception {
        JSONObject d = defaults();
        String s = prefs == null ? "" : prefs.getString("rs_cfg", "");
        if (s.isEmpty()) {
            // مفتاح Gemini الموجود في إعدادات البرنامج (التعرف الضوئي أو الذكاء الاصطناعي) يُستعمل هنا أيضًا
            String k = prefs == null ? "" : prefs.getString("ocr_key", "");
            if (k.isEmpty() && prefs != null && prefs.getString("ai_url", "").contains("generativelanguage")) k = prefs.getString("ai_key", "");
            if (!k.isEmpty()) d.getJSONArray("providers").getJSONObject(0).put("key", k);
            return d;
        }
        JSONObject c = new JSONObject(s);
        for (Iterator<String> it = d.keys(); it.hasNext(); ) { String k = it.next(); if (!c.has(k)) c.put(k, d.get(k)); }
        // مزوّدون ومكتبات أضيفت في نسخة أحدث تظهر في الإعدادات المحفوظة
        merge(c.getJSONArray("providers"), d.getJSONArray("providers"), "name");
        merge(c.getJSONArray("servers"), d.getJSONArray("servers"), "id");
        for (String o : new String[]{"opts", "hl", "view"}) {
            JSONObject a = c.getJSONObject(o), b = d.getJSONObject(o);
            for (Iterator<String> it = b.keys(); it.hasNext(); ) { String k = it.next(); if (!a.has(k)) a.put(k, b.get(k)); }
        }
        return c;
    }

    private static void merge(JSONArray have, JSONArray def, String key) throws Exception {
        for (int i = 0; i < def.length(); i++) {
            JSONObject x = def.getJSONObject(i);
            boolean found = false;
            for (int j = 0; j < have.length(); j++) {
                JSONObject h = have.getJSONObject(j);
                if (h.optString(key).equals(x.optString(key))) { found = true; if (!h.has("keyUrl") && x.has("keyUrl")) h.put("keyUrl", x.get("keyUrl")); }
            }
            if (!found) have.put(x);
        }
    }

    static synchronized void save(JSONObject c) { prefs.edit().putString("rs_cfg", c.toString()).apply(); }

    // ================================================================== كتب المستخدم
    interface Lib {
        /** صفوف {رقم الصف، الكتاب، ترتيب الصفحة} */
        List<long[]> search(String fts, int limit);
        /** {المتن، الحاشية، الجزء، الصفحة} */
        String[] pageById(long rowId);
        /** {العنوان، المؤلف} */
        String[] book(long id);
        /** {المتن، الحاشية، الجزء، الصفحة} */
        String[] page(long book, int pno);
    }

    static JSONArray localTools() throws Exception {
        JSONArray a = new JSONArray();
        a.put(new JSONObject().put("name", "search_my_books")
                .put("description", "ابحث في كتب المستخدم المستوردة في برنامجه (بحث بالألفاظ العربية، كل الكلمات). يرجع مقاطع مع الكتاب والمؤلف والجزء والصفحة ورقمًا للقراءة.")
                .put("inputSchema", new JSONObject().put("type", "object")
                        .put("properties", new JSONObject().put("query", new JSONObject().put("type", "string").put("description", "كلمات عربية")))
                        .put("required", new JSONArray().put("query"))));
        a.put(new JSONObject().put("name", "read_my_book_page")
                .put("description", "اقرأ صفحة كاملة مع حاشيتها من كتب المستخدم بالرقم الذي أرجعه البحث (book و pno)، ومع radius صفحات قبلها وبعدها.")
                .put("inputSchema", new JSONObject().put("type", "object")
                        .put("properties", new JSONObject().put("book", new JSONObject().put("type", "integer")).put("pno", new JSONObject().put("type", "integer"))
                                .put("radius", new JSONObject().put("type", "integer").put("description", "0 إلى 2")))
                        .put("required", new JSONArray().put("book").put("pno"))));
        return a;
    }

    static String localCall(String tool, JSONObject args) throws Exception {
        if (lib == null) return "كتب المستخدم غير متاحة هنا.";
        if (tool.equals("search_my_books")) {
            StringBuilder fts = new StringBuilder();
            for (String w : args.optString("query").split("\\s+")) {
                String n = Arabic.indexForm(w).replace("\"", "");
                if (n.length() > 1) fts.append(fts.length() > 0 ? " " : "").append(n).append('*');
            }
            if (fts.length() == 0) return "اكتب كلمات عربية للبحث.";
            List<long[]> rows = lib.search(fts.toString(), 25);
            if (rows.isEmpty()) return "لا نتائج في كتب المستخدم لهذه الكلمات.";
            StringBuilder b = new StringBuilder();
            int i = 0;
            for (long[] r : rows) {
                String[] pg = lib.pageById(r[0]);
                String[] bk = lib.book(r[1]);
                if (pg == null || bk == null) continue;
                b.append(++i).append(". «").append(bk[0]).append("»").append(bk[1].isEmpty() ? "" : " — " + bk[1])
                        .append(" | ").append(pg[2].isEmpty() ? "" : "ج" + pg[2] + " ").append("ص").append(pg[3])
                        .append(" | book=").append(r[1]).append(" pno=").append(r[2]).append("\n")
                        .append(Tahqiq.window(pg[0] + " " + pg[1], args.optString("query"), 420)).append("\n\n");
            }
            return b.toString();
        }
        if (tool.equals("read_my_book_page")) {
            long book = args.optLong("book");
            int pno = args.optInt("pno"), rad = Math.max(0, Math.min(2, args.optInt("radius", 0)));
            String[] bk = lib.book(book);
            if (bk == null) return "لا كتاب بهذا الرقم.";
            StringBuilder b = new StringBuilder("«" + bk[0] + "»" + (bk[1].isEmpty() ? "" : " — " + bk[1]) + "\n");
            for (int p = pno - rad; p <= pno + rad; p++) {
                if (p < 0) continue;
                String[] pg;
                try { pg = lib.page(book, p); } catch (Exception e) { continue; }
                if (pg == null) continue;
                b.append("\n— ").append(pg[2].isEmpty() ? "" : "ج" + pg[2] + " ").append("ص").append(pg[3]).append(" (pno=").append(p).append(") —\n").append(pg[0]);
                if (!pg[1].trim().isEmpty()) b.append("\n__________\n").append(pg[1]);
                b.append('\n');
            }
            return b.toString();
        }
        return "أداة غير معروفة";
    }

    // ================================================================== عميل MCP بجلسة
    static final class Conn {
        final String id, name, url, key;
        String session, instructions = "";
        JSONArray tools;
        Conn(String id, String name, String url, String key) { this.id = id; this.name = name; this.url = url; this.key = key; }
    }

    private static final Map<String, Conn> CONNS = new ConcurrentHashMap<>();
    private static int rpcId = 1;

    static Conn conn(JSONObject s) throws Exception {
        String k = s.optString("url") + "|" + s.optString("key");
        Conn c = CONNS.get(k);
        if (c != null && c.tools != null) return c;
        c = new Conn(s.optString("id"), s.optString("name"), s.optString("url"), s.optString("key"));
        if (c.id.equals("local")) { c.tools = localTools(); CONNS.put(k, c); return c; }
        init(c);
        JSONArray all = new JSONArray();
        String cursor = null;
        for (int i = 0; i < 5; i++) {
            JSONObject params = new JSONObject();
            if (cursor != null) params.put("cursor", cursor);
            JSONObject r = rpc(c, "tools/list", params);
            JSONArray t = r.optJSONArray("tools");
            if (t != null) for (int j = 0; j < t.length(); j++) all.put(t.get(j));
            cursor = r.optString("nextCursor", "");
            if (cursor.isEmpty() || r.isNull("nextCursor")) break;
        }
        c.tools = all;
        CONNS.put(k, c);
        return c;
    }

    static void forget() { CONNS.clear(); }

    /**
     * البحث في فهرس الشاملة الكامل (shamela.ws) عبر خادمها المفتوح، احتياطًا لما يغيب عن فهرس تراث المحلي
     * (مثل «سبيل الرشاد» للهلالي رقم 30197). byAuthor: يطابق اسم المؤلف وبيانات الكتاب. يعيد {book_id، book_name، author_name، category}.
     */
    static volatile String lastShamela = "";
    static JSONArray shamelaFind(String q, boolean byAuthor) throws Exception {
        // أولًا فهرس موقع الشاملة الرسمي (أكمل من فهرس تراث ومن خادم MCP العام)
        JSONArray ws = new JSONArray();
        java.util.List<ShamelaWs.Book> wb = ShamelaWs.await(25000) == null ? new java.util.ArrayList<>() : ShamelaWs.find(q, byAuthor, 0, byAuthor ? 300 : 100);
        for (ShamelaWs.Book b : wb) ws.put(new JSONObject().put("book_id", b.id).put("book_name", b.name).put("author_name", b.author).put("author_id", b.authorId).put("category", b.catName).put("cat_id", b.cat));
        if (ws.length() > 0) return ws;
        JSONObject srv = new JSONObject().put("id", "shamela").put("name", "المكتبة الشاملة").put("url", "https://qurangallery.com/mcp/").put("key", "");
        Conn c = conn(srv);
        JSONObject findSchema = toolProps(c, "shamela_find");
        JSONArray out = new JSONArray();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        if (findSchema.has("kind")) { // إصدار الخادم العام: kind=book يطابق العنوان والمؤلف والبطاقة، kind=name يطابق الأسماء
            try { addBooks(out, seen, shCall(c, "shamela_find", new JSONObject().put("query", q).put("kind", "book").put("limit", byAuthor ? 100 : 50), findSchema)); } catch (Exception e) { System.err.println("shamela kind=book: " + e.getMessage()); }
            if (!byAuthor && out.length() < 3) addBooks(out, seen, shCall(c, "shamela_find", new JSONObject().put("query", q).put("kind", "name").put("type", "book").put("limit", 20), findSchema));
            if (out.length() > 0 || !byAuthor) return out;
        }
        if (!byAuthor) {
            addBooks(out, seen, shFind(c, findSchema, q, "book", "name", 20));
            if (out.length() < 3 && findSchema.has("match")) addBooks(out, seen, shFind(c, findSchema, q, "book", "text", 40));
            return out;
        }
        if (findSchema.has("match")) { addBooks(out, seen, shFind(c, findSchema, q, "book", "text", 100)); if (out.length() > 0) return out; }
        // الخادم لا يعرف المطابقة النصية: نجد المؤلف أولًا ثم نسرد كتبه
        JSONObject ar = shFind(c, findSchema, q, "author", "name", 5);
        JSONArray auths = ar.optJSONArray("authors");
        if (auths == null) auths = ar.optJSONArray("results");
        JSONObject lb = toolProps(c, "shamela_list_books");
        if (auths != null) for (int k = 0; k < Math.min(2, auths.length()); k++) {
            JSONObject a = auths.optJSONObject(k);
            if (a == null) continue;
            int aid = a.optInt("author_id", a.optInt("id"));
            if (aid <= 0) continue;
            if (findSchema.has("scope")) addBooks(out, seen, shCall(c, "shamela_find", new JSONObject().put("query", q).put("kind", "book")
                    .put("scope", new JSONObject().put("author_ids", new JSONArray().put(aid))).put("limit", 100), findSchema));
            if (out.length() == 0 && lb.length() > 0) {
                JSONObject la = new JSONObject();
                if (lb.has("author_id")) la.put("author_id", aid);
                else if (lb.has("author_ids")) la.put("author_ids", new JSONArray().put(aid));
                else if (lb.has("author")) la.put("author", aid);
                else continue;
                la.put("limit", 100);
                addBooks(out, seen, shCall(c, "shamela_list_books", la, lb));
            }
        }
        return out;
    }

    /** خصائص مدخلات أداة كما يصفها الخادم، لنرسل ما يقبله فقط (تختلف إصدارات الخادم) */
    private static JSONObject toolProps(Conn c, String tool) {
        if (c.tools != null) for (int i = 0; i < c.tools.length(); i++) {
            JSONObject t = c.tools.optJSONObject(i);
            if (t != null && tool.equals(t.optString("name"))) {
                JSONObject sc = t.optJSONObject("inputSchema");
                JSONObject pr = sc == null ? null : sc.optJSONObject("properties");
                return pr == null ? new JSONObject() : pr;
            }
        }
        return new JSONObject();
    }

    private static JSONObject shFind(Conn c, JSONObject props, String q, String type, String match, int limit) throws Exception {
        JSONObject a = new JSONObject().put("query", q).put("type", type).put("match", match).put("limit", limit);
        return shCall(c, "shamela_find", a, props);
    }

    private static JSONObject shCall(Conn c, String tool, JSONObject args, JSONObject props) throws Exception {
        JSONObject a = new JSONObject();
        java.util.Iterator<String> it = args.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (props.length() > 0 && !props.has(k)) continue; // مفتاح لا يعرفه هذا الإصدار
            Object v = args.get(k);
            JSONObject p = props.optJSONObject(k);
            if (p != null && v instanceof Integer && p.has("maximum")) v = Math.min((Integer) v, p.optInt("maximum", (Integer) v));
            if (p != null && p.optJSONArray("enum") != null && v instanceof String) {
                JSONArray en = p.optJSONArray("enum"); boolean ok = false;
                for (int i = 0; i < en.length(); i++) if (v.equals(en.opt(i))) ok = true;
                if (!ok) continue;
            }
            a.put(k, v);
        }
        if (props.length() == 0 || props.has("response_format")) a.put("response_format", "json");
        String t = resultText(callTool(c, tool, a));
        lastShamela = t.length() > 600 ? t.substring(0, 600) : t;
        int i = t.indexOf('{');
        if (i < 0 || t.startsWith("خطأ")) throw new Exception(lastShamela);
        return new JSONObject(t.substring(i));
    }

    private static void addBooks(JSONArray out, java.util.Set<Integer> seen, JSONObject r) {
        JSONArray b = r.optJSONArray("books");
        if (b == null) b = r.optJSONArray("results");
        if (b == null) return;
        for (int i = 0; i < b.length(); i++) {
            JSONObject x = b.optJSONObject(i);
            if (x == null) continue;
            int id = x.optInt("book_id", x.optInt("id"));
            if (id > 0 && seen.add(id)) out.put(x);
        }
    }

    private static void init(Conn c) throws Exception {
        JSONObject p = new JSONObject().put("protocolVersion", "2025-03-26")
                .put("capabilities", new JSONObject())
                .put("clientInfo", new JSONObject().put("name", "maktabati").put("version", VERSION));
        try {
            JSONObject r = rpc(c, "initialize", p);
            c.instructions = r.optString("instructions", "");
            if (r.isNull("instructions")) c.instructions = "";
            notify(c, "notifications/initialized");
        } catch (Exception e) {
            // بعض الخوادم البسيطة لا تحتاج تهيئة: نتابع
            if (String.valueOf(e.getMessage()).contains("401") || String.valueOf(e.getMessage()).contains("403")) throw e;
        }
    }

    static JSONObject callTool(Conn c, String tool, JSONObject args) throws Exception {
        JSONObject p = new JSONObject().put("name", tool).put("arguments", args);
        try { return rpc(c, "tools/call", p); }
        catch (Exception e) {
            if (c.session != null && String.valueOf(e.getMessage()).matches("(?s).*(40[04]|session|Session).*")) { c.session = null; init(c); return rpc(c, "tools/call", p); }
            throw e;
        }
    }

    private static void notify(Conn c, String method) {
        try {
            JSONObject req = new JSONObject().put("jsonrpc", "2.0").put("method", method);
            http(c, req.toString());
        } catch (Exception ignored) { }
    }

    private static JSONObject rpc(Conn c, String method, JSONObject params) throws Exception {
        JSONObject req = new JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params);
        synchronized (Researcher.class) { req.put("id", rpcId++); }
        String body = http(c, req.toString());
        JSONObject res = parseRpc(body);
        if (res.has("error") && !res.isNull("error")) {
            JSONObject e = res.optJSONObject("error");
            throw new Exception("الخادم «" + c.name + "»: " + (e == null ? res.opt("error") : e.optString("message")));
        }
        JSONObject r = res.optJSONObject("result");
        if (r == null) throw new Exception("جواب غير مفهوم من «" + c.name + "»");
        return r;
    }

    private static JSONObject parseRpc(String body) throws Exception {
        String t = body.trim();
        if (t.startsWith("{")) return new JSONObject(t);
        JSONObject last = null;
        StringBuilder data = new StringBuilder();
        for (String line : t.split("\n")) {
            line = line.trim();
            if (line.startsWith("data:")) data.append(line.substring(5).trim());
            else if (line.isEmpty() && data.length() > 0) {
                String d = data.toString(); data.setLength(0);
                if (d.startsWith("{")) { JSONObject o = new JSONObject(d); if (o.has("result") || o.has("error")) last = o; }
            }
        }
        if (data.length() > 0 && data.toString().startsWith("{")) { JSONObject o = new JSONObject(data.toString()); if (o.has("result") || o.has("error")) last = o; }
        if (last == null) throw new Exception("جواب غير مفهوم من الخادم");
        return last;
    }

    private static String http(Conn c, String json) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(c.url).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(90000);
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json");
        h.setRequestProperty("Accept", "application/json, text/event-stream");
        h.setRequestProperty("User-Agent", "Maktabati/" + VERSION);
        if (!c.key.isEmpty()) h.setRequestProperty("Authorization", c.key.contains(" ") ? c.key : "Bearer " + c.key);
        if (c.session != null) h.setRequestProperty("Mcp-Session-Id", c.session);
        try (OutputStream os = h.getOutputStream()) { os.write(json.getBytes(StandardCharsets.UTF_8)); }
        int code = h.getResponseCode();
        String sid = h.getHeaderField("Mcp-Session-Id");
        if (sid != null && !sid.isEmpty()) c.session = sid;
        InputStream is = code >= 400 ? h.getErrorStream() : h.getInputStream();
        String s = is == null ? "" : new String(Mcp.readAll(is), StandardCharsets.UTF_8);
        if (code == 202 || code == 204) return "{}";
        if (code == 401 || code == 403) throw new Exception("الخادم «" + c.name + "» يطلب مفتاحًا أو رفض المفتاح (" + code + ")");
        if (code == 429) throw new Exception("الخادم «" + c.name + "» مشغول: طلبات كثيرة، انتظر قليلًا");
        if (code >= 400) throw new Exception("الخادم «" + c.name + "» أجاب بالرمز " + code + (s.isEmpty() ? "" : ": " + s.substring(0, Math.min(200, s.length()))));
        return s;
    }

    /** نص جواب الأداة كما يقرؤه النموذج */
    static String resultText(JSONObject r) {
        StringBuilder b = new StringBuilder();
        JSONArray content = r.optJSONArray("content");
        if (content != null)
            for (int i = 0; i < content.length(); i++) {
                JSONObject o = content.optJSONObject(i);
                if (o == null) continue;
                if (o.optString("type").equals("text")) b.append(o.optString("text")).append('\n');
                else if (o.optString("type").equals("resource") && o.optJSONObject("resource") != null) b.append(o.optJSONObject("resource").optString("text")).append('\n');
            }
        if (b.length() == 0 && r.optJSONObject("structuredContent") != null) b.append(r.optJSONObject("structuredContent").toString());
        String s = b.toString().trim();
        if (r.optBoolean("isError")) s = "خطأ من الخادم: " + s;
        return s;
    }

    /** يبسّط مخطط المعطيات حتى تقبله كل النماذج (Gemini خاصة) */
    static Object schema(Object o) throws Exception {
        if (!(o instanceof JSONObject)) return new JSONObject().put("type", "string");
        JSONObject s = (JSONObject) o, out = new JSONObject();
        if (s.has("anyOf") || s.has("oneOf")) {
            JSONArray a = s.has("anyOf") ? s.getJSONArray("anyOf") : s.getJSONArray("oneOf");
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x != null && !"null".equals(x.optString("type"))) { JSONObject r = (JSONObject) schema(x); if (s.has("description")) r.put("description", s.optString("description")); return r; }
            }
        }
        Object t = s.opt("type");
        String type;
        if (t instanceof JSONArray) {
            type = "string";
            JSONArray ta = (JSONArray) t;
            for (int i = 0; i < ta.length(); i++) if (!"null".equals(ta.optString(i))) { type = ta.optString(i); break; }
        } else type = t == null ? (s.has("properties") ? "object" : s.has("items") ? "array" : "string") : String.valueOf(t);
        out.put("type", type);
        StringBuilder d = new StringBuilder(s.optString("description", ""));
        for (String lim : new String[]{"minimum", "maximum", "maxItems", "maxLength", "default"})
            if (s.has(lim)) d.append(d.length() > 0 ? " " : "").append("(").append(lim).append(": ").append(s.opt(lim)).append(")");
        if (d.length() > 0) out.put("description", d.toString());
        if (type.equals("object")) {
            JSONObject props = s.optJSONObject("properties"), np = new JSONObject();
            if (props != null) for (Iterator<String> it = props.keys(); it.hasNext(); ) { String k = it.next(); np.put(k, schema(props.get(k))); }
            out.put("properties", np);
            JSONArray req = s.optJSONArray("required");
            if (req != null && req.length() > 0) {
                JSONArray r2 = new JSONArray();
                for (int i = 0; i < req.length(); i++) if (np.has(req.optString(i))) r2.put(req.optString(i));
                if (r2.length() > 0) out.put("required", r2);
            }
        } else if (type.equals("array")) {
            out.put("items", schema(s.opt("items")));
        } else if (type.equals("string") && s.optJSONArray("enum") != null) {
            JSONArray e = s.getJSONArray("enum"), e2 = new JSONArray();
            for (int i = 0; i < e.length(); i++) e2.put(String.valueOf(e.get(i)));
            out.put("enum", e2);
        }
        return out;
    }

    // ================================================================== الذكاء الاصطناعي
    static JSONObject provider(JSONObject cfg) throws Exception {
        JSONArray a = cfg.getJSONArray("providers");
        int i = Math.max(0, Math.min(a.length() - 1, cfg.optInt("provider", 0)));
        return a.getJSONObject(i);
    }

    private static final Map<String, Long> LAST_CALL = new ConcurrentHashMap<>();

    static JSONObject chat(JSONObject pv, JSONArray messages, JSONArray tools, Run run) throws Exception {
        String base = pv.optString("url").trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String url = base.endsWith("/chat/completions") ? base : base + "/chat/completions";
        JSONObject req = new JSONObject().put("model", pv.optString("model")).put("messages", messages);
        if (tools != null && tools.length() > 0) req.put("tools", tools);
        if (url.contains("anthropic.com")) req.put("max_tokens", 8000);
        String key = pv.optString("key").trim();
        for (int attempt = 0; ; attempt++) {
            if (run != null && run.stop) throw new Exception("أوقفته");
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(300000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            if (!key.isEmpty()) {
                c.setRequestProperty("Authorization", "Bearer " + key);
                if (url.contains("anthropic.com")) c.setRequestProperty("x-api-key", key);
            }
            try (OutputStream os = c.getOutputStream()) { os.write(req.toString().getBytes(StandardCharsets.UTF_8)); }
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String s = is == null ? "" : new String(Mcp.readAll(is), StandardCharsets.UTF_8);
            if ((code == 429 || code == 500 || code == 502 || code == 503) && attempt < 3) {
                if (run != null) run.event("note", "الخادم مشغول (" + code + ")، أنتظر ثم أعيد المحاولة…");
                Thread.sleep(code == 429 ? 20000L * (attempt + 1) : 4000);
                continue;
            }
            if (code == 401 || code == 403) throw new Exception("مفتاح الذكاء الاصطناعي غير صحيح أو لم يُكتب: اكتبه في الإعدادات ← الذكاء الاصطناعي");
            if (code == 404) throw new Exception("عنوان المزوّد أو اسم النموذج غير صحيح");
            if (code >= 400) throw new Exception("الذكاء الاصطناعي أجاب بالرمز " + code + (s.isEmpty() ? "" : ": " + s.substring(0, Math.min(300, s.length()))));
            JSONObject r = new JSONObject(s);
            JSONArray ch = r.optJSONArray("choices");
            if (ch == null || ch.length() == 0) throw new Exception("لا جواب من النموذج");
            return ch.getJSONObject(0).getJSONObject("message");
        }
    }

    static String text(JSONObject msg) {
        if (msg == null || msg.isNull("content")) return "";
        Object c = msg.opt("content");
        if (c instanceof JSONArray) {
            StringBuilder b = new StringBuilder();
            JSONArray a = (JSONArray) c;
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null) b.append(o.optString("text")); }
            return b.toString();
        }
        return String.valueOf(c).replaceAll("(?s)<think>.*?</think>", "").trim();
    }

    // ================================================================== الأمر الكامل
    static JSONObject task(JSONObject cfg, String id) throws Exception {
        JSONArray ts = cfg.getJSONArray("tasks");
        for (int i = 0; i < ts.length(); i++) if (ts.getJSONObject(i).optString("id").equals(id)) return ts.getJSONObject(i);
        return ts.getJSONObject(0);
    }

    /** الأمر الخلفي (system) كاملًا: الأساسي + المهمة + الإعدادات + تعليمات الخوادم */
    static String system(JSONObject cfg, JSONObject req, List<Conn> conns) throws Exception {
        StringBuilder b = new StringBuilder(cfg.optString("base", BASE).trim());
        JSONObject t = task(cfg, req.optString("task", "general"));
        String tp = req.has("taskPrompt") ? req.optString("taskPrompt") : t.optString("prompt");
        if (!tp.trim().isEmpty()) b.append("\n\nالمهمة: ").append(t.optString("name")).append("\n").append(tp.trim());
        JSONObject o = cfg.getJSONObject("opts");
        if (req.has("opts")) { JSONObject ro = req.getJSONObject("opts"); for (Iterator<String> it = ro.keys(); it.hasNext(); ) { String k = it.next(); o.put(k, ro.get(k)); } }
        int len = Math.max(0, Math.min(2, o.optInt("len", 1))), dp = Math.max(0, Math.min(2, o.optInt("depth", 1)));
        b.append("\n\nإعدادات المستخدم:\n- طول الجواب: ").append(LEN[len]);
        b.append("\n- عدد عمليات البحث والقراءة: ").append(DEPTH[dp]).append(" على الأكثر، فاجعلها فيما يغطي السؤال.");
        if (!o.optString("school").trim().isEmpty()) b.append("\n- المنهج: ").append(o.optString("school").trim());
        if (!o.optString("prefer").trim().isEmpty()) b.append("\n- كتب أو مؤلفون يقدّمهم المستخدم ويثق بهم، فابحث فيهم أولًا: ").append(o.optString("prefer").trim());
        if (!o.optString("exclude").trim().isEmpty()) b.append("\n- كتب أو مؤلفون مستبعدون، فلا تعتمدهم: ").append(o.optString("exclude").trim());
        if (!o.optString("era").trim().isEmpty()) b.append("\n- الحقبة: ").append(o.optString("era").trim());
        if (!o.optString("extra").trim().isEmpty()) b.append("\n- توجيهات أخرى: ").append(o.optString("extra").trim());
        b.append("\n- اكتب بالعربية.");
        if (conns != null) {
            StringBuilder names = new StringBuilder();
            for (Conn c : conns) names.append(names.length() > 0 ? "، " : "").append(c.name);
            b.append("\n\nالمكتبات المربوطة الآن: ").append(names).append(". أسماء أدواتها تبدأ برمز المكتبة.");
            if (cfg.optBoolean("serverInstr", true))
                for (Conn c : conns) if (!c.instructions.trim().isEmpty()) b.append("\n\nتعليمات خادم «").append(c.name).append("»:\n").append(c.instructions.trim());
        }
        return b.toString();
    }

    /** الأمر كاملًا لإرساله إلى تطبيق Claude (بخوادمك المربوطة فيه) */
    static String forClaude(JSONObject cfg, JSONObject req) throws Exception {
        String sys = system(cfg, req, null);
        JSONArray ids = req.optJSONArray("servers");
        StringBuilder libs = new StringBuilder();
        JSONArray sv = cfg.getJSONArray("servers");
        if (ids != null) for (int i = 0; i < ids.length(); i++) for (int j = 0; j < sv.length(); j++)
            if (sv.getJSONObject(j).optString("id").equals(ids.optString(i)) && !ids.optString(i).equals("local")) libs.append(libs.length() > 0 ? "، " : "").append(sv.getJSONObject(j).optString("name"));
        return sys + (libs.length() > 0 ? "\n\nابحث في المكتبات المربوطة بك، وخاصة: " + libs + "." : "")
                + "\n\n— النص أو السؤال —\n" + req.optString("question").trim();
    }

    // ================================================================== التشغيل
    static final class Run {
        final long id;
        final JSONArray events = new JSONArray();
        volatile String status = "run"; // run | done | error | stopped
        volatile boolean stop;
        String answer = "";
        JSONObject session;
        Run(long id) { this.id = id; }

        synchronized void event(String k, String t) {
            try { events.put(new JSONObject().put("k", k).put("t", t).put("at", System.currentTimeMillis())); } catch (Exception ignored) { }
        }
        synchronized void event(JSONObject e) { events.put(e); }
        synchronized JSONObject poll(int from) throws Exception {
            JSONArray a = new JSONArray();
            for (int i = Math.max(0, from); i < events.length(); i++) a.put(events.get(i));
            JSONObject r = new JSONObject().put("events", a).put("next", events.length()).put("status", status);
            if (!status.equals("run")) r.put("answer", answer).put("session", session == null ? JSONObject.NULL : session.optString("id"));
            return r;
        }
    }

    static final Map<Long, Run> RUNS = new ConcurrentHashMap<>();
    private static long nextRun = System.currentTimeMillis();
    private static final ExecutorService POOL = Executors.newCachedThreadPool();

    static long start(JSONObject req) throws Exception {
        final Run run;
        synchronized (Researcher.class) { run = new Run(++nextRun); }
        RUNS.put(run.id, run);
        if (RUNS.size() > 30) { long min = Long.MAX_VALUE; for (long k : RUNS.keySet()) if (k < min) min = k; RUNS.remove(min); }
        POOL.submit(() -> {
            try { work(run, req); if (run.status.equals("run")) run.status = "done"; }
            catch (Throwable e) {
                run.status = run.stop ? "stopped" : "error";
                run.event("err", run.stop ? "أوقفتَ البحث." : String.valueOf(e.getMessage() == null ? e : e.getMessage()));
            }
            try { saveTurn(run, req); } catch (Exception ignored) { }
        });
        return run.id;
    }

    private static final class ToolRef { Conn conn; String tool; }

    private static void work(Run run, JSONObject req) throws Exception {
        JSONObject cfg = config();
        JSONObject pv = provider(cfg);
        if (pv.optString("key").trim().isEmpty() && !pv.optString("url").contains("localhost") && !pv.optString("url").matches(".*://(192\\.168|10\\.|127\\.).*"))
            throw new Exception("اكتب مفتاح «" + pv.optString("name") + "» في الإعدادات ← الذكاء الاصطناعي، أو اضغط «افتح في Claude» لتستعمل اشتراكك.");
        // الخوادم المختارة
        JSONArray ids = req.optJSONArray("servers");
        List<String> want = new ArrayList<>();
        if (ids != null) for (int i = 0; i < ids.length(); i++) want.add(ids.optString(i));
        JSONArray sv = cfg.getJSONArray("servers");
        List<Conn> conns = new ArrayList<>();
        Map<String, ToolRef> refs = new LinkedHashMap<>();
        JSONArray tools = new JSONArray();
        for (int i = 0; i < sv.length(); i++) {
            JSONObject s = sv.getJSONObject(i);
            if (!(want.isEmpty() ? s.optBoolean("on") : want.contains(s.optString("id")))) continue;
            if (s.optString("id").equals("local") && lib == null) continue;
            run.event("note", "أتصل بـ«" + s.optString("name") + "»…");
            try {
                Conn c = conn(s);
                conns.add(c);
                for (int j = 0; j < c.tools.length(); j++) {
                    JSONObject t = c.tools.getJSONObject(j);
                    String name = (c.id + "__" + t.optString("name")).replaceAll("[^a-zA-Z0-9_-]", "_");
                    if (name.length() > 64) name = name.substring(0, 64);
                    ToolRef r = new ToolRef(); r.conn = c; r.tool = t.optString("name");
                    refs.put(name, r);
                    String desc = "[" + c.name + "] " + t.optString("description", "");
                    if (desc.length() > 1500) desc = desc.substring(0, 1500);
                    tools.put(new JSONObject().put("type", "function").put("function", new JSONObject().put("name", name)
                            .put("description", desc).put("parameters", schema(t.optJSONObject("inputSchema")))));
                }
            } catch (Exception e) {
                run.event("warn", "تعذّر الاتصال بـ«" + s.optString("name") + "»: " + e.getMessage());
            }
        }
        if (conns.isEmpty()) throw new Exception("لم يتصل أي خادم. اختر مكتبة واحدة على الأقل، وتحقق من الإنترنت.");
        // الرسائل: الأمر الخلفي، ثم المحادثة السابقة، ثم السؤال
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "system").put("content", system(cfg, req, conns)));
        JSONObject prev = req.optString("session").isEmpty() ? null : load(req.optString("session"));
        if (prev != null) {
            JSONArray turns = prev.optJSONArray("turns");
            for (int i = 0; turns != null && i < turns.length(); i++) {
                JSONObject t = turns.getJSONObject(i);
                if (t.optString("answer").isEmpty()) continue;
                msgs.put(new JSONObject().put("role", "user").put("content", t.optString("q")));
                msgs.put(new JSONObject().put("role", "assistant").put("content", t.optString("answer")));
            }
        }
        msgs.put(new JSONObject().put("role", "user").put("content", req.optString("question")));
        int budget = DEPTH[Math.max(0, Math.min(2, cfg.getJSONObject("opts").optInt("depth", 1)))];
        if (req.has("opts")) budget = DEPTH[Math.max(0, Math.min(2, req.getJSONObject("opts").optInt("depth", cfg.getJSONObject("opts").optInt("depth", 1))))];
        int used = 0;
        run.event("note", "يفكّر " + pv.optString("model") + "…");
        ExecutorService ex = Executors.newFixedThreadPool(4);
        try {
            for (int round = 0; round < budget + 4; round++) {
                if (run.stop) throw new Exception("أوقفته");
                boolean last = used >= budget;
                if (last) msgs.put(new JSONObject().put("role", "user").put("content", "انتهى عدد عمليات البحث المسموح به. اكتب الجواب الآن مما جمعتَه فقط، وبيّن ما بقي دون جواب."));
                trim(msgs);
                JSONObject m = chat(pv, msgs, last ? null : tools, run);
                JSONArray calls = m.optJSONArray("tool_calls");
                String said = text(m);
                if (calls == null || calls.length() == 0) {
                    run.answer = said.isEmpty() ? "لم يكتب النموذج جوابًا." : said;
                    run.event("answer", run.answer);
                    return;
                }
                // الرسالة كما أرجعها النموذج (مع توقيعات التفكير إن وُجدت)
                JSONObject am = new JSONObject().put("role", "assistant").put("content", said.isEmpty() ? JSONObject.NULL : said);
                JSONArray tc = new JSONArray();
                for (int i = 0; i < calls.length(); i++) {
                    JSONObject c = calls.getJSONObject(i);
                    if (c.optString("id").isEmpty()) c.put("id", "call_" + run.id + "_" + round + "_" + i);
                    if (!c.has("type")) c.put("type", "function");
                    tc.put(c);
                }
                am.put("tool_calls", tc);
                if (m.has("extra_content")) am.put("extra_content", m.get("extra_content"));
                msgs.put(am);
                if (!said.isEmpty()) run.event("think", said);
                List<Future<String>> fs = new ArrayList<>();
                for (int i = 0; i < tc.length(); i++) {
                    JSONObject c = tc.getJSONObject(i);
                    JSONObject fn = c.getJSONObject("function");
                    String name = fn.optString("name");
                    JSONObject args;
                    try { String a = fn.optString("arguments", "{}"); args = a.trim().isEmpty() ? new JSONObject() : new JSONObject(a); }
                    catch (Exception e) { args = new JSONObject(); }
                    ToolRef r = refs.get(name);
                    final JSONObject fa = args;
                    final String cid = c.optString("id");
                    run.event(new JSONObject().put("k", "call").put("id", cid).put("srv", r == null ? "?" : r.conn.name).put("tool", r == null ? name : r.tool)
                            .put("args", args).put("at", System.currentTimeMillis()));
                    used++;
                    fs.add(ex.submit(() -> {
                        String out;
                        boolean ok = true;
                        long t0 = System.currentTimeMillis();
                        try {
                            if (r == null) { out = "لا توجد أداة بهذا الاسم."; ok = false; }
                            else if (r.conn.id.equals("local")) out = localCall(r.tool, fa);
                            else out = resultText(callTool(r.conn, r.tool, fa));
                        } catch (Exception e) { out = "خطأ: " + e.getMessage(); ok = false; }
                        if (out.isEmpty()) out = "(لا نتائج)";
                        run.event(new JSONObject().put("k", "res").put("id", cid).put("ok", ok).put("n", out.length())
                                .put("ms", System.currentTimeMillis() - t0).put("t", out.length() > 4000 ? out.substring(0, 4000) + "…" : out).put("at", System.currentTimeMillis()));
                        return out.length() > 12000 ? out.substring(0, 12000) + "\n…(اختُصر)" : out;
                    }));
                }
                for (int i = 0; i < tc.length(); i++) {
                    String out;
                    try { out = fs.get(i).get(); } catch (Exception e) { out = "خطأ: " + e.getMessage(); }
                    JSONObject c = tc.getJSONObject(i);
                    msgs.put(new JSONObject().put("role", "tool").put("tool_call_id", c.optString("id"))
                            .put("name", c.getJSONObject("function").optString("name")).put("content", out));
                }
                run.event("note", "يقرأ النتائج (" + used + " من " + budget + ")…");
            }
            run.answer = "توقف الباحث قبل أن يكتب الجواب.";
            run.event("answer", run.answer);
        } finally { ex.shutdownNow(); }
    }

    /** يقصّر نتائج الأدوات القديمة حين تطول المحادثة كثيرًا (حدود النموذج المجاني) */
    private static void trim(JSONArray msgs) throws Exception {
        long total = 0;
        for (int i = 0; i < msgs.length(); i++) total += msgs.getJSONObject(i).optString("content").length();
        if (total < 180000) return;
        int keep = 0;
        for (int i = msgs.length() - 1; i >= 0; i--) {
            JSONObject m = msgs.getJSONObject(i);
            if (!m.optString("role").equals("tool")) continue;
            if (++keep <= 4) continue;
            String c = m.optString("content");
            if (c.length() > 1500) m.put("content", c.substring(0, 1500) + "\n…(اختُصر لطول البحث)");
        }
    }

    // ================================================================== السجل
    private static File file(String id) { return new File(dir, id.replaceAll("[^0-9a-z]", "") + ".json"); }

    static JSONObject load(String id) {
        try {
            File f = file(id);
            if (!f.exists()) return null;
            try (InputStream in = new java.io.FileInputStream(f)) { return new JSONObject(new String(Mcp.readAll(in), StandardCharsets.UTF_8)); }
        } catch (Exception e) { return null; }
    }

    private static void write(JSONObject s) throws Exception {
        File f = file(s.getString("id")), tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(s.toString().getBytes(StandardCharsets.UTF_8)); }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }

    private static synchronized void saveTurn(Run run, JSONObject req) throws Exception {
        if (dir == null) return;
        JSONObject cfg = config();
        String sid = req.optString("session");
        JSONObject s = sid.isEmpty() ? null : load(sid);
        if (s == null) {
            s = new JSONObject().put("id", Long.toString(run.id, 36)).put("created", System.currentTimeMillis()).put("turns", new JSONArray());
            String q = req.optString("question").replaceAll("\\s+", " ").trim();
            s.put("title", q.length() > 70 ? q.substring(0, 70) + "…" : q);
            s.put("task", req.optString("task", "general"));
        }
        JSONArray trail = new JSONArray();
        synchronized (run) { for (int i = 0; i < run.events.length(); i++) { JSONObject e = run.events.getJSONObject(i); if (!e.optString("k").equals("note")) trail.put(e); } }
        s.getJSONArray("turns").put(new JSONObject().put("q", req.optString("question")).put("task", req.optString("task", "general"))
                .put("taskName", task(cfg, req.optString("task", "general")).optString("name"))
                .put("answer", run.answer).put("status", run.status).put("at", System.currentTimeMillis())
                .put("model", provider(cfg).optString("model")).put("servers", req.optJSONArray("servers") == null ? new JSONArray() : req.optJSONArray("servers"))
                .put("trail", trail));
        s.put("updated", System.currentTimeMillis());
        write(s);
        run.session = s;
    }

    /** جواب جاء من خارج البرنامج (Claude) يُحفظ في فهرس البحوث */
    static synchronized String importAnswer(String title, String q, String task, String taskName, String answer, String folder) throws Exception {
        String id = Long.toString(System.currentTimeMillis(), 36);
        title = title == null || title.trim().isEmpty() ? (q == null ? "" : q) : title.trim();
        title = title.replaceAll("\\s+", " ");
        JSONObject s = new JSONObject().put("id", id).put("created", System.currentTimeMillis()).put("updated", System.currentTimeMillis())
                .put("title", title.length() > 70 ? title.substring(0, 70) + "…" : title).put("task", task).put("folder", folder)
                .put("turns", new JSONArray().put(new JSONObject().put("q", q == null || q.isEmpty() ? title : q).put("task", task).put("taskName", taskName)
                        .put("answer", answer).put("status", "done").put("at", System.currentTimeMillis()).put("trail", new JSONArray())));
        write(s);
        return id;
    }

    static JSONArray history() throws Exception {
        List<JSONObject> l = new ArrayList<>();
        File[] fs = dir == null ? null : dir.listFiles((d, n) -> n.endsWith(".json"));
        if (fs != null) for (File f : fs) {
            JSONObject s = load(f.getName().replace(".json", ""));
            if (s == null) continue;
            JSONArray t = s.optJSONArray("turns");
            l.add(new JSONObject().put("id", s.optString("id")).put("title", s.optString("title")).put("task", s.optString("task"))
                    .put("folder", s.optString("folder")).put("pin", s.optBoolean("pin"))
                    .put("updated", s.optLong("updated")).put("n", t == null ? 0 : t.length()));
        }
        java.util.Collections.sort(l, (a, b) -> Long.compare(b.optLong("updated"), a.optLong("updated")));
        JSONArray a = new JSONArray();
        for (JSONObject o : l) a.put(o);
        return a;
    }

    // ================================================================== الواجهة: كل الطلبات من مكان واحد
    static JSONObject ok() throws Exception { return new JSONObject().put("ok", true); }

    static JSONObject handle(String m, JSONObject b) throws Exception {
        switch (m) {
            case "cfg": return new JSONObject().put("cfg", config()).put("defaults", defaults()).put("qaf", QAF_ORIGINAL).put("local", lib != null);
            case "cfg/set": { save(b.getJSONObject("cfg")); forget(); return ok(); }
            case "cfg/reset": {
                JSONObject c = config(), d = defaults();
                String part = b.optString("part");
                if (part.equals("all")) {
                    // المفاتيح تبقى
                    JSONArray ps = c.getJSONArray("providers"), dps = d.getJSONArray("providers");
                    for (int i = 0; i < Math.min(ps.length(), dps.length()); i++) dps.getJSONObject(i).put("key", ps.getJSONObject(i).optString("key"));
                    c = d;
                } else if (part.equals("base")) c.put("base", d.get("base"));
                else if (part.equals("tasks")) c.put("tasks", d.get("tasks"));
                else if (part.equals("servers")) c.put("servers", d.get("servers"));
                else if (part.equals("opts")) c.put("opts", d.get("opts"));
                save(c); forget();
                return ok().put("cfg", c);
            }
            case "server/test": {
                JSONObject s = b.getJSONObject("server");
                CONNS.remove(s.optString("url") + "|" + s.optString("key"));
                long t0 = System.currentTimeMillis();
                Conn c = conn(s);
                JSONArray ts = new JSONArray();
                for (int i = 0; i < c.tools.length(); i++) {
                    JSONObject t = c.tools.getJSONObject(i);
                    ts.put(new JSONObject().put("name", t.optString("name")).put("description", t.optString("description")));
                }
                return ok().put("tools", ts).put("instructions", c.instructions).put("ms", System.currentTimeMillis() - t0);
            }
            case "ai/test": {
                JSONObject pv = b.has("provider") ? b.getJSONObject("provider") : provider(config());
                JSONArray msgs = new JSONArray().put(new JSONObject().put("role", "user").put("content", "قل بالعربية في سطر واحد: الاتصال يعمل، واذكر اسمك."));
                return ok().put("text", text(chat(pv, msgs, null, null)));
            }
            case "prompt": {
                JSONObject cfg = config();
                return ok().put("system", system(cfg, b, null)).put("claude", forClaude(cfg, b));
            }
            case "run": return ok().put("id", start(b));
            case "poll": { Run r = RUNS.get(b.getLong("id")); if (r == null) throw new Exception("انتهت هذه العملية"); return r.poll(b.optInt("from")); }
            case "stop": { Run r = RUNS.get(b.getLong("id")); if (r != null) r.stop = true; return ok(); }
            case "hist": return ok().put("list", history());
            case "hist/get": { JSONObject s = load(b.getString("id")); if (s == null) throw new Exception("لم يوجد"); return ok().put("s", s); }
            case "hist/import": // جواب من Claude أُرسل بالمشاركة
                return ok().put("id", importAnswer(b.optString("title"), b.optString("title"), "general", "من Claude", b.optString("answer"), "من Claude"));
            case "hist/del": { file(b.getString("id")).delete(); return ok(); }
            case "hist/update": {
                JSONObject s = load(b.getString("id"));
                if (s == null) throw new Exception("لم يوجد");
                for (String k : new String[]{"title", "folder", "pin", "note"}) if (b.has(k)) s.put(k, b.get(k));
                if (b.has("delTurn")) {
                    JSONArray t = s.getJSONArray("turns"), n = new JSONArray();
                    for (int i = 0; i < t.length(); i++) if (i != b.getInt("delTurn")) n.put(t.get(i));
                    s.put("turns", n);
                }
                write(s);
                return ok();
            }
            default: throw new Exception("طلب غير معروف: " + m);
        }
    }

    static String lower(String s) { return s.toLowerCase(Locale.ROOT); }
    static List<String> list(String... a) { return Arrays.asList(a); }
}
