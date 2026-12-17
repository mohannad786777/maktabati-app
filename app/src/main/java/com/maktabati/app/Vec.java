package com.maktabati.app;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import java.util.HashMap;
import java.util.Map;

/** رسم متجه أصلي: أيقونات خطية وزخارف عربية تُرسم بأي حجم دون صور، فتبقى حادة وخفيفة. */
final class Vec {
    private Vec() { }

    // ------------------------------------------------------------------ قارئ مسارات SVG مختصر (M L H V C Q Z)
    static Path parse(String d) {
        Path p = new Path();
        if (d == null || d.isEmpty()) return p;
        int n = d.length();
        int[] pos = {0};
        char cmd = 0;
        float cx = 0, cy = 0, sx = 0, sy = 0;
        while (pos[0] < n) {
            char ch = d.charAt(pos[0]);
            if (Character.isLetter(ch) && ch != 'e' && ch != 'E') {
                cmd = ch;
                pos[0]++;
                if (ch == 'Z' || ch == 'z') { p.close(); cx = sx; cy = sy; }
                continue;
            }
            if (ch == ' ' || ch == ',' || ch == '\n' || ch == '\t') { pos[0]++; continue; }
            boolean rel = Character.isLowerCase(cmd);
            float ox = rel ? cx : 0, oy = rel ? cy : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M': {
                    float x = num(d, pos) + ox, y = num(d, pos) + oy;
                    p.moveTo(x, y); cx = sx = x; cy = sy = y;
                    cmd = rel ? 'l' : 'L';
                    break;
                }
                case 'L': { float x = num(d, pos) + ox, y = num(d, pos) + oy; p.lineTo(x, y); cx = x; cy = y; break; }
                case 'H': { float x = num(d, pos) + ox; p.lineTo(x, cy); cx = x; break; }
                case 'V': { float y = num(d, pos) + oy; p.lineTo(cx, y); cy = y; break; }
                case 'C': {
                    float x1 = num(d, pos) + ox, y1 = num(d, pos) + oy, x2 = num(d, pos) + ox, y2 = num(d, pos) + oy,
                            x = num(d, pos) + ox, y = num(d, pos) + oy;
                    p.cubicTo(x1, y1, x2, y2, x, y); cx = x; cy = y; break;
                }
                case 'Q': {
                    float x1 = num(d, pos) + ox, y1 = num(d, pos) + oy, x = num(d, pos) + ox, y = num(d, pos) + oy;
                    p.quadTo(x1, y1, x, y); cx = x; cy = y; break;
                }
                default: pos[0]++; break;
            }
        }
        return p;
    }

    private static float num(String d, int[] pos) {
        int n = d.length(), i = pos[0];
        while (i < n && (d.charAt(i) == ' ' || d.charAt(i) == ',')) i++;
        int st = i;
        if (i < n && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
        boolean dot = false;
        while (i < n) {
            char c = d.charAt(i);
            if (c >= '0' && c <= '9') i++;
            else if (c == '.' && !dot) { dot = true; i++; }
            else if ((c == 'e' || c == 'E') && i + 1 < n && (Character.isDigit(d.charAt(i + 1)) || d.charAt(i + 1) == '-')) {
                i += 2;
                while (i < n && Character.isDigit(d.charAt(i))) i++;
                break;
            } else break;
        }
        pos[0] = i;
        try { return Float.parseFloat(d.substring(st, i)); } catch (Exception e) { return 0; }
    }

    // ------------------------------------------------------------------ الأيقونات
    private static final Map<String, Path[]> ICONS = new HashMap<>();

    static Path[] icon(String name) {
        Path[] p = ICONS.get(name);
        if (p != null) return p;
        for (String[] ic : VecData.ICONS) {
            if (ic[0].equals(name)) {
                p = new Path[]{parse(ic[1]), parse(ic[2])};
                ICONS.put(name, p);
                return p;
            }
        }
        p = new Path[]{new Path(), new Path()};
        ICONS.put(name, p);
        return p;
    }

    /** أيقونة خطية بلون واحد؛ «Aa» تُكتب نصًّا */
    static final class Icon extends Drawable {
        final String name;
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float strokeW;
        boolean mirror;

        Icon(String name, int color, float strokeUnits) {
            this.name = name;
            this.strokeW = strokeUnits;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setColor(color);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(color);
        }

        Icon mirrored() { mirror = true; return this; }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height()) / 24f;
            c.save();
            c.translate(b.centerX() - 12 * s, b.centerY() - 12 * s);
            if (mirror) { c.translate(24 * s, 0); c.scale(-1, 1); }
            c.scale(s, s);
            if (name.equals("Aa")) {
                fill.setTextAlign(Paint.Align.CENTER);
                fill.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
                fill.setTextSize(15.5f);
                c.drawText("Aa", 12, 17.5f, fill);
            } else {
                Path[] p = icon(name);
                stroke.setStrokeWidth(strokeW);
                c.drawPath(p[0], stroke);
                c.drawPath(p[1], fill);
            }
            c.restore();
        }

        @Override public void setAlpha(int a) { stroke.setAlpha(a); fill.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { stroke.setColorFilter(cf); fill.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return -1; }
        @Override public int getIntrinsicHeight() { return -1; }
    }

    // ------------------------------------------------------------------ الزخارف
    private static Path flS, flF, coS, coF;

    private static void ensure() {
        if (flS != null) return;
        flS = parse(VecData.FLOURISH_S);
        flF = parse(VecData.FLOURISH_F);
        coS = parse(VecData.CORNER_S);
        coF = parse(VecData.CORNER_F);
    }

    /**
     * شريط زخرفة العنوان: الزخرفة في الوسط فوق خط أفقي بعرض lineW.
     * h = ارتفاع الزخرفة بالبكسل (44 وحدة). lineY = موضع الخط. flip: تحت العنوان (مقلوبة).
     */
    static void flourish(Canvas c, float cx, float lineY, float lineW, float h, int color, boolean flip, float strokePx) {
        ensure();
        float s = h / 44f;
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeCap(Paint.Cap.ROUND);
        st.setColor(color);
        Paint fi = new Paint(Paint.ANTI_ALIAS_FLAG);
        fi.setColor(color);
        c.save();
        c.translate(cx, lineY);
        if (flip) c.scale(1, -1);
        // الخط
        st.setStrokeWidth(strokePx * 0.7f);
        c.drawLine(-lineW / 2, 0, lineW / 2, 0, st);
        c.scale(s, s);
        c.translate(-100, -35);
        st.setStrokeWidth(strokePx / s);
        c.drawPath(flS, st);
        c.drawPath(flF, fi);
        c.restore();
    }

    /** ركن مزخرف: (x,y) رأس الركن، sx/sy اتجاه الداخل (+1 أو -1)، size بالبكسل لـ100 وحدة */
    static void corner(Canvas c, float x, float y, int sx, int sy, float size, int color, float strokePx) {
        ensure();
        float s = size / 100f;
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeCap(Paint.Cap.ROUND);
        st.setStrokeJoin(Paint.Join.ROUND);
        st.setColor(color);
        st.setStrokeWidth(strokePx / s);
        Paint fi = new Paint(Paint.ANTI_ALIAS_FLAG);
        fi.setColor(color);
        c.save();
        c.translate(x, y);
        c.scale(sx * s, sy * s);
        c.drawPath(coS, st);
        c.drawPath(coF, fi);
        c.restore();
    }

    /** ركن هندسي: نجمة ثمانية وخطان مزدوجان على الحافتين ومعيّنات صغيرة */
    static void cornerStar(Canvas c, float x, float y, int sx, int sy, float size, int color, float strokePx) {
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeCap(Paint.Cap.ROUND);
        st.setStrokeJoin(Paint.Join.ROUND);
        st.setColor(color);
        st.setStrokeWidth(strokePx);
        Paint fi = new Paint(Paint.ANTI_ALIAS_FLAG);
        fi.setColor(color);
        c.save();
        c.translate(x, y);
        c.scale(sx, sy);
        float r = size * 0.16f, cx = size * 0.2f, cy = size * 0.2f;
        // نجمة ثمانية من مربعين متراكبين
        Path star = new Path();
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16 - Math.PI / 2;
            float rr = i % 2 == 0 ? r : r * 0.58f;
            float px = cx + (float) Math.cos(a) * rr, py = cy + (float) Math.sin(a) * rr;
            if (i == 0) star.moveTo(px, py); else star.lineTo(px, py);
        }
        star.close();
        c.drawPath(star, st);
        c.drawCircle(cx, cy, r * 0.28f, fi);
        // خطان على كل حافة
        float l0 = cx + r + size * 0.06f, l1 = size;
        c.drawLine(l0, size * 0.04f, l1, size * 0.04f, st);
        c.drawLine(size * 0.04f, l0, size * 0.04f, l1, st);
        st.setStrokeWidth(strokePx * 0.6f);
        c.drawLine(l0, size * 0.1f, l1 * 0.82f, size * 0.1f, st);
        c.drawLine(size * 0.1f, l0, size * 0.1f, l1 * 0.82f, st);
        diamond(c, fi, l1, size * 0.04f, size * 0.035f);
        diamond(c, fi, size * 0.04f, l1, size * 0.035f);
        diamond(c, fi, l1 * 0.82f + size * 0.04f, size * 0.1f, size * 0.022f);
        diamond(c, fi, size * 0.1f, l1 * 0.82f + size * 0.04f, size * 0.022f);
        c.restore();
    }

    /** إطار «خرطوشة» حول عنوان: مستطيل بأركان مقعّرة، خطان، وزخرفة صغيرة فوقه وتحته */
    static void cartouche(Canvas c, RectF r, int color, float d, int fillColor) {
        float notch = Math.min(r.height() * 0.32f, 9 * d);
        Paint fi = new Paint(Paint.ANTI_ALIAS_FLAG);
        fi.setColor(fillColor);
        Path outer = notched(r, notch);
        c.drawPath(outer, fi);
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setColor(color);
        st.setStrokeWidth(1.5f * d);
        c.drawPath(outer, st);
        st.setStrokeWidth(0.7f * d);
        RectF in = new RectF(r.left + 3.5f * d, r.top + 3.5f * d, r.right - 3.5f * d, r.bottom - 3.5f * d);
        c.drawPath(notched(in, Math.max(2, notch - 3.5f * d)), st);
        // زخرفتان على الطرفين
        Paint f2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        f2.setColor(color);
        float my = r.centerY();
        diamond(c, f2, r.left - 5 * d, my, 3.2f * d);
        diamond(c, f2, r.right + 5 * d, my, 3.2f * d);
        st.setStrokeWidth(1f * d);
        c.drawLine(r.left - 16 * d, my, r.left - 9 * d, my, st);
        c.drawLine(r.right + 9 * d, my, r.right + 16 * d, my, st);
        // تاج صغير فوق وتحت
        float h = Math.min(26 * d, r.height() * 0.75f);
        flourishCrest(c, r.centerX(), r.top, h, color, false, 1.1f * d);
        flourishCrest(c, r.centerX(), r.bottom, h, color, true, 1.1f * d);
    }

    /** الزخرفة وحدها بلا الخط الطويل، تجلس على النقطة (cx,y) */
    static void flourishCrest(Canvas c, float cx, float y, float h, int color, boolean flip, float strokePx) {
        ensure();
        float s = h / 44f;
        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeCap(Paint.Cap.ROUND);
        st.setColor(color);
        st.setStrokeWidth(strokePx / s);
        Paint fi = new Paint(Paint.ANTI_ALIAS_FLAG);
        fi.setColor(color);
        c.save();
        c.translate(cx, y);
        if (flip) c.scale(1, -1);
        c.scale(s, s);
        c.translate(-100, -35);
        c.clipRect(38, 0, 162, 35);
        c.drawPath(flS, st);
        c.drawPath(flF, fi);
        c.restore();
    }

    static Path notched(RectF r, float n) {
        Path p = new Path();
        p.moveTo(r.left + n, r.top);
        p.lineTo(r.right - n, r.top);
        p.quadTo(r.right - n, r.top + n, r.right, r.top + n);
        p.lineTo(r.right, r.bottom - n);
        p.quadTo(r.right - n, r.bottom - n, r.right - n, r.bottom);
        p.lineTo(r.left + n, r.bottom);
        p.quadTo(r.left + n, r.bottom - n, r.left, r.bottom - n);
        p.lineTo(r.left, r.top + n);
        p.quadTo(r.left + n, r.top + n, r.left + n, r.top);
        p.close();
        return p;
    }

    static void diamond(Canvas c, Paint p, float x, float y, float s) {
        Path path = new Path();
        path.moveTo(x, y - s); path.lineTo(x + s, y); path.lineTo(x, y + s); path.lineTo(x - s, y); path.close();
        c.drawPath(path, p);
    }

    /** شارة معيّنة ذهبية فيها رقم (للفهرس) */
    static final class DiamondBadge extends Drawable {
        final String label; final int color, textColor;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        DiamondBadge(String label, int color, int textColor) { this.label = label; this.color = color; this.textColor = textColor; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height()) / 2f;
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            Path path = new Path();
            float r = s * 0.95f;
            path.moveTo(cx, cy - r); path.lineTo(cx + r, cy); path.lineTo(cx, cy + r); path.lineTo(cx - r, cy); path.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s * 0.07f);
            p.setColor(Color.argb(150, 255, 255, 255));
            Path in = new Path();
            float r2 = r * 0.78f;
            in.moveTo(cx, cy - r2); in.lineTo(cx + r2, cy); in.lineTo(cx, cy + r2); in.lineTo(cx - r2, cy); in.close();
            c.drawPath(in, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(textColor);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(s * (label.length() > 2 ? 0.6f : 0.78f));
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** أيقونة ملف ملوّنة بحسب الصيغة (EPUB، DOCX…) */
    static final class FileBadge extends Drawable {
        final String label; final int color;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        FileBadge(String label, int color) { this.label = label; this.color = color; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float h = b.height(), w = h * 0.78f;
            float l = b.exactCenterX() - w / 2, t = b.top;
            float fold = w * 0.3f, rr = w * 0.08f;
            Path doc = new Path();
            doc.moveTo(l + rr, t);
            doc.lineTo(l + w - fold, t);
            doc.lineTo(l + w, t + fold);
            doc.lineTo(l + w, t + h - rr);
            doc.quadTo(l + w, t + h, l + w - rr, t + h);
            doc.lineTo(l + rr, t + h);
            doc.quadTo(l, t + h, l, t + h - rr);
            doc.lineTo(l, t + rr);
            doc.quadTo(l, t, l + rr, t);
            doc.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            c.drawPath(doc, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(h * 0.045f);
            p.setColor(color);
            c.drawPath(doc, p);
            Path f = new Path();
            f.moveTo(l + w - fold, t); f.lineTo(l + w - fold, t + fold); f.lineTo(l + w, t + fold);
            c.drawPath(f, p);
            // شريط الاسم
            p.setStyle(Paint.Style.FILL);
            RectF band = new RectF(l - w * 0.12f, t + h * 0.5f, l + w * 0.88f, t + h * 0.8f);
            c.drawRoundRect(band, h * 0.05f, h * 0.05f, p);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(band.height() * (label.length() > 3 ? 0.62f : 0.72f));
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(label, band.centerX(), band.centerY() - (fm.ascent + fm.descent) / 2, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
