package com.maktabati.app;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * جسر MCP بين «Claude للحاسوب» (Claude Desktop) و«مكتبتي»: يشغّله Claude (MaktabatiMcp.exe)،
 * فيقرأ رسائل JSON-RPC سطرًا سطرًا من الإدخال، ويرسلها إلى مكتبتي المفتوحة (/api/mcp-server)، ويكتب جوابها.
 * إن لم تكن مكتبتي مفتوحة يفتحها وينتظرها.
 */
public final class McpStdio {
    static final String BASE = "http://127.0.0.1:" + System.getProperty("maktabati.port", "47813");

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8");
        System.setOut(new PrintStream(new OutputStream() { public void write(int b) { } })); // لا شيء غير JSON-RPC على المخرج
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String res;
            try { res = post(line); }
            catch (Exception e) { res = error(line, "مكتبتي غير مفتوحة ولم أستطع فتحها: افتح «مكتبتي الشاملة» على الحاسوب ثم أعد المحاولة. (" + e.getMessage() + ")"); }
            if (res != null && !res.trim().isEmpty() && !res.trim().equals("{}")) {
                out.print(res.replace("\r", "").replace("\n", " ").trim());
                out.print("\n");
                out.flush();
            }
        }
    }

    private static boolean launched;

    static String post(String json) throws Exception {
        try { return send(json); }
        catch (java.net.ConnectException e) {
            if (!launched) { launched = true; launch(); }
            for (int i = 0; i < 40; i++) {
                Thread.sleep(1000);
                try { return send(json); } catch (java.net.ConnectException ignored) { }
            }
            throw e;
        }
    }

    static String send(String json) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + "/api/mcp-server").openConnection();
        c.setConnectTimeout(3000);
        c.setReadTimeout(120000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        try (OutputStream os = c.getOutputStream()) { os.write(json.getBytes(StandardCharsets.UTF_8)); }
        int code = c.getResponseCode();
        if (code == 202 || code == 204) return null;
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (is == null) return null;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) b.write(buf, 0, n);
        return b.toString("UTF-8");
    }

    /** يفتح مكتبتي (MaktabatiShamela.exe بجانب هذا البرنامج) */
    static void launch() {
        try {
            String app = System.getProperty("jpackage.app-path", "");
            File dir = app.isEmpty() ? null : new File(app).getParentFile();
            File exe = dir == null ? null : new File(dir, "MaktabatiShamela.exe");
            if (exe != null && exe.exists()) new ProcessBuilder(exe.getAbsolutePath()).directory(dir).start();
        } catch (Exception ignored) { }
    }

    static String error(String req, String msg) {
        String id = "null";
        int i = req.indexOf("\"id\"");
        if (i >= 0) {
            int c = req.indexOf(':', i), e = c;
            while (e + 1 < req.length() && ",}".indexOf(req.charAt(e + 1)) < 0) e++;
            if (c > 0) id = req.substring(c + 1, e + 1).trim();
        }
        if (!req.contains("\"id\"")) return null; // إشعار: لا جواب
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"error\":{\"code\":-32000,\"message\":\"" + msg.replace("\\", "\\\\").replace("\"", "'") + "\"}}";
    }
}
