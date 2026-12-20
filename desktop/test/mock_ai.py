# نموذج ذكاء اصطناعي وهمي بطريقة OpenAI (chat/completions مع الأدوات) لاختبار «الباحث المحقِّق» دون مفتاح:
# في الجولة الأولى يطلب أداة بحث من كل مكتبة، وفي الثانية يكتب جوابًا من نتائجها.
import json, sys, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 47900
LOG = sys.argv[2] if len(sys.argv) > 2 else "/tmp/mock_ai.log"
lock = threading.Lock()

def fill(params, query):
    args = {}
    props = (params or {}).get("properties", {}) or {}
    req = (params or {}).get("required", []) or []
    for k, p in props.items():
        t = p.get("type", "string")
        if t == "string" and (k in req or k.lower() in ("query", "q", "text", "phrase", "keyword", "search")):
            args[k] = p["enum"][0] if p.get("enum") else query
        elif k in req and t == "integer":
            args[k] = 1
        elif k in req and t == "array":
            args[k] = [query]
    return args

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))).decode())
        msgs = body.get("messages", [])
        tools = body.get("tools") or []
        tool_msgs = [m for m in msgs if m.get("role") == "tool"]
        q = next((m["content"] for m in reversed(msgs) if m.get("role") == "user"), "")
        with lock:
            open(LOG, "a", encoding="utf-8").write(json.dumps({"n": len(msgs), "tools": [t["function"]["name"] for t in tools],
                "system": msgs[0].get("content", "")[:4000] if msgs else "", "q": q[:200], "toolmsgs": len(tool_msgs)}, ensure_ascii=False) + "\n")
        if tools and not tool_msgs:
            calls, seen = [], set()
            for t in tools:
                f = t["function"]; name = f["name"]; pre = name.split("__")[0]
                if pre in seen or not any(w in name.lower() for w in ("search", "find")): continue
                seen.add(pre)
                calls.append({"id": "call_%d" % len(calls), "type": "function",
                              "function": {"name": name, "arguments": json.dumps(fill(f.get("parameters"), "طلب العلم فريضة"), ensure_ascii=False)}})
                if len(calls) >= 4: break
            msg = {"role": "assistant", "content": "سأبحث في المكتبات.", "tool_calls": calls}
        else:
            parts = []
            for m in tool_msgs:
                c = str(m.get("content", ""))
                parts.append("- **%s**: %s" % (m.get("name", "?"), c[:300].replace("\n", " ")))
            msg = {"role": "assistant", "content": "## الخلاصة\nعلامة-الاختبار: جواب من %d نتيجة.\n\n%s" % (len(tool_msgs), "\n".join(parts) or "لا أدوات")}
        out = json.dumps({"id": "x", "object": "chat.completion", "choices": [{"index": 0, "message": msg, "finish_reason": "stop"}]}, ensure_ascii=False).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json"); self.send_header("Content-Length", str(len(out))); self.end_headers()
        self.wfile.write(out)

ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
