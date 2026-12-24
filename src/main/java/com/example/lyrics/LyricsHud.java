package com.example.lyrics;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import java.awt.Color;
import java.util.List;
import java.util.Locale;

public class LyricsHud {

    static Component styled(String s, Config c) {
        Style st = Style.EMPTY;
        Identifier f = switch (c.font) {
            case 1 -> Identifier.withDefaultNamespace("uniform");
            case 2 -> Identifier.withDefaultNamespace("alt");
            case 3 -> Identifier.withDefaultNamespace("illageralt");
            default -> null;
        };
        if (f != null) st = st.withFont(new FontDescription.Resource(f));
        if (c.bold) st = st.withBold(true);
        return Component.literal(s).setStyle(st);
    }

    static int rgb(Config c, double lineShift) {
        long now = System.currentTimeMillis();
        int base = Config.base(c);
        return switch (c.colorMode) {
            case 1 -> {
                double period = Math.max(0.5, c.rainbowSpeed) * 1000.0;
                yield Color.HSBtoRGB((float) (((now / period) + lineShift * 0.08) % 1.0), 0.65f, 1f) & 0xFFFFFF;
            }
            case 2 -> {
                double speed = Math.max(0.1, c.pulseSpeed);
                double k = 0.7 + 0.3 * Math.sin(now / (500.0 / speed) + lineShift);
                int r = (int) (((base >> 16) & 255) * k), g = (int) (((base >> 8) & 255) * k), b = (int) ((base & 255) * k);
                yield (r << 16) | (g << 8) | b;
            }
            case 3 -> {
                int b2 = Config.PRESETS[Math.floorMod(c.color2, Config.PRESETS.length)];
                double k = 0.5 + 0.5 * Math.sin(now * 2.0 * Math.PI / (Math.max(0.5, c.rainbowSpeed) * 1000.0) + lineShift * 0.5);
                int r = (int) (((base >> 16) & 255) * (1 - k) + ((b2 >> 16) & 255) * k);
                int g = (int) (((base >> 8) & 255) * (1 - k) + ((b2 >> 8) & 255) * k);
                int b = (int) ((base & 255) * (1 - k) + (b2 & 255) * k);
                yield (r << 16) | (g << 8) | b;
            }
            default -> base;
        };
    }

    static void draw(GuiGraphicsExtractor g, Component text, float cx, float y, float scale, int rgb, int alpha) {
        Minecraft mc = Minecraft.getInstance();
        Config c = Config.get();
        int a = Math.max(1, Math.min(255, alpha * c.opacity / 100));
        int w = mc.font.width(text);
        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(scale, scale);
        int ox = c.align == 1 ? 0 : c.align == 2 ? -w : -w / 2;
        g.text(mc.font, text, ox, 0, (a << 24) | rgb, c.shadow);
        g.pose().popMatrix();
    }

    /** Filled rectangle with rounded ends, drawn one pixel row at a time. */
    static void roundRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color, int r) {
        int h = y2 - y1;
        r = Math.max(0, Math.min(r, Math.min(h / 2, (x2 - x1) / 2)));
        for (int i = 0; i < h; i++) {
            int inset = 0;
            int j = -1;
            if (i < r) j = i;
            else if (i >= h - r) j = h - 1 - i;
            if (j >= 0) {
                double d = r - j - 0.5;
                inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - d * d)));
            }
            g.fill(x1 + inset, y1 + i, x2 - inset, y1 + i + 1, color);
        }
    }

    private static float anchorYaw = Float.NaN;
    private static float anchorPitch = Float.NaN;
    private static float pillShift = 0f;
    private static String toast = "";
    private static long toastUntil = 0L;
    private static long pausedSince = 0L;
    private static int lastLine = -9;
    private static long lineStart = 0L;
    private static float lineFade = 1f;
    private static double curBeats = 0.0;   // beats since the start of the song, from the song position and BPM
    private static int lastPillCur = -9;

    /** Shows a short message under the top bar. */
    public static void toast(String s) { toast = s; toastUntil = System.currentTimeMillis() + 1800L; }

    static void drawDots(GuiGraphicsExtractor g, Minecraft mc, Config c, float cx, float y, float sc0, long now) {
        Component dot = styled("\u2022", c);
        for (int i = 0; i < 3; i++) {
            double p = 0.5 + 0.5 * Math.sin(now / 350.0 - i * 0.9);
            draw(g, dot, cx + (i - 1) * 14f * sc0, y, sc0 * (1.1f + 0.5f * (float) p), Config.hl(c), (int) (90 + 165 * p));
        }
    }

    /** Puts the sky lyrics back in front of where you are currently looking. */
    public static void recenter() { anchorYaw = Float.NaN; anchorPitch = Float.NaN; }

    static float wrap(float a) {
        a %= 360f;
        if (a >= 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    static double frac(double v) { return v - Math.floor(v); }

    static String[] words(String s, Config c) {
        String x = c.uppercase ? s.toUpperCase(Locale.ROOT) : s;
        return x.trim().split("\\s+");
    }

    /** Which word is being sung, guessed by spreading the line's time over its words by length. */
    static int activeWord(String[] w, double progress) {
        double total = 0;
        for (String x : w) total += x.length() + 1;
        double acc = 0;
        for (int i = 0; i < w.length; i++) {
            acc += (x(w[i]) + 1.0) / total;
            if (progress < acc) return i;
        }
        return w.length - 1;
    }

    private static int x(String s) { return s.length(); }

    // ---------------------------------------------------------------- top bar
    static void drawPill(GuiGraphicsExtractor g, Minecraft mc, Config c, String[] ws, int active, int curIdx, boolean playing, long now) {
        int sw = g.guiWidth();
        int pw = Math.min(sw - 16, c.pillWidth);
        int ph = 24;
        int x1 = (sw - pw) / 2, y1 = c.pillY, x2 = x1 + pw, y2 = y1 + ph;
        int bgA = Math.max(1, Math.min(255, 0xD8 * c.opacity / 100));
        roundRect(g, x1, y1, x2, y2, (bgA << 24) | Config.barRgb(c), ph / 2);
        roundRect(g, x1 + 3, y1 + 3, x1 + ph - 3, y2 - 3, 0xFF3A2F4F, (ph - 6) / 2);
        Component note = Component.literal("\u266A");
        g.text(mc.font, note, x1 + ph / 2 - mc.font.width(note) / 2, y1 + (ph - mc.font.lineHeight) / 2, 0xFFFFFFFF, false);

        int tx1 = x1 + ph + 4, tx2 = x2 - 32;
        float ps = Math.max(0.5f, c.pillScale);
        float availW = (tx2 - tx1) / ps;
        int n = ws.length;
        Component[] comp = new Component[n];
        int[] w = new int[n];
        float[] xs = new float[n];
        int space = mc.font.width(" ");
        float acc = 0;
        for (int i = 0; i < n; i++) {
            comp[i] = styled(ws[i], c);
            w[i] = mc.font.width(comp[i]);
            xs[i] = acc;
            acc += w[i] + space;
        }
        float total = acc - space;
        float target = 0f;
        if (active >= 0 && total > availW) {
            target = xs[active] + w[active] - availW * 0.88f;
            target = Math.max(0f, Math.min(total - availW, target));
        }
        if (curIdx != lastPillCur) { lastPillCur = curIdx; pillShift = 0f; }
        pillShift += (target - pillShift) * 0.25f;

        g.enableScissor(tx1, y1, tx2, y2);
        g.pose().pushMatrix();
        g.pose().translate(tx1, y1 + (ph - mc.font.lineHeight * ps) / 2f);
        g.pose().scale(ps, ps);
        for (int i = 0; i < n; i++) {
            float xx = xs[i] - pillShift;
            if (xx + w[i] < -4 || xx > availW + 4) continue;
            boolean act = i == active;
            if (act) roundRect(g, (int) xx - 3, -2, (int) xx + w[i] + 3, mc.font.lineHeight + 1, 0xFF000000 | Config.hl(c), 4);
            int col = act ? 0xFFFFFFFF : (active >= 0 && i > active && c.dimUpcoming ? 0xB0FFFFFF : 0xFFFFFFFF);
            g.text(mc.font, comp[i], (int) xx, 0, col, false);
        }
        g.pose().popMatrix();
        g.disableScissor();

        int bx = x2 - 26, base = y1 + ph / 2 + 6;
        for (int k = 0; k < 4; k++) {
            int hgt = playing ? 3 + (int) (Math.abs(Math.sin(now / 220.0 + k * 1.6)) * 9) : 3;
            g.fill(bx + k * 5, base - hgt, bx + k * 5 + 3, base, 0xFF000000 | Config.hl(c));
        }
    }

    // ---------------------------------------------------------------- wave words
    static void drawWave(GuiGraphicsExtractor g, Minecraft mc, Config c, String[] ws, int active, int cur,
                         float cx, float y, float sc0, long now) {
        int n = ws.length;
        Component[] comp = new Component[n];
        int[] w = new int[n];
        float[] m = new float[n];
        float[] ww = new float[n];
        for (int i = 0; i < n; i++) {
            comp[i] = styled(ws[i], c);
            w[i] = mc.font.width(comp[i]);
            m[i] = 0.75f + (((cur * 31 + i * 17 + ws[i].length() * 7) & 0x7fffffff) % 7) * 0.12f;
            if (i == active) m[i] *= 1.25f;
            ww[i] = w[i] * m[i];
        }
        float space = mc.font.width(" ") * 0.9f;

        int[] rowStart = new int[n + 1];
        float[] rowW = new float[n + 1];
        int rc = 0, i = 0;
        while (i < n) {
            int start = i;
            float rw = 0;
            while (i < n) {
                float add = ww[i] + (i > start ? space : 0);
                if (i > start && rw + add > c.waveWidth) break;
                rw += add;
                i++;
            }
            rowStart[rc] = start;
            rowW[rc] = rw;
            rc++;
        }
        rowStart[rc] = n;

        float lineH = mc.font.lineHeight;
        float rowH = lineH * 1.6f + c.lineSpacing;
        double amp = c.motionAmount;
        double sp = Math.max(0.1, c.motionSpeed);

        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(sc0, sc0);
        for (int r = 0; r < rc; r++) {
            float x0 = c.align == 1 ? 0f : c.align == 2 ? -rowW[r] : -rowW[r] / 2f;
            float acc = 0;
            for (int k = rowStart[r]; k < rowStart[r + 1]; k++) {
                float xc = x0 + acc + ww[k] / 2f;
                acc += ww[k] + space;
                double ph = now / (700.0 / sp);
                float yo = 0f, ang = 0f;
                switch (c.motion) {
                    case 0 -> { }
                    case 1 -> {   // floating
                        yo = (float) (Math.sin(ph + k * 0.9 + r) * 3.0 * amp);
                        ang = (float) (Math.sin(ph * 0.8 + k * 1.3) * 0.10 * amp);
                    }
                    case 2 -> {   // ripple: a wave travels across the words
                        yo = (float) (Math.sin(ph * 1.6 - xc * 0.05) * 6.0 * amp);
                        ang = (float) (Math.cos(ph * 1.6 - xc * 0.05) * 0.12 * amp);
                    }
                    case 3 -> {   // bounce: words hop and land on every beat
                        double p = frac(curBeats * sp - k * 0.07);
                        yo = (float) (-Math.abs(Math.sin(Math.PI * p)) * 8.0 * amp);
                    }
                    default -> ang = (float) (Math.sin(k * 1.3) * 0.07);   // block motions: just a slight scatter
                }
                int color;
                int alpha;
                if (k == active) { color = Config.hl(c); alpha = 255; }
                else { color = rgb(c, k * 0.3); alpha = (c.dimUpcoming && k > active) ? 110 : 255; }
                int a = Math.max(1, Math.min(255, (int) (alpha * c.opacity / 100 * lineFade)));
                g.pose().pushMatrix();
                g.pose().translate(xc, r * rowH + rowH / 2f + yo);
                g.pose().rotate(ang);
                g.pose().scale(m[k], m[k]);
                g.text(mc.font, comp[k], -w[k] / 2, -(int) (lineH / 2f), (a << 24) | color, c.shadow);
                g.pose().popMatrix();
            }
        }
        g.pose().popMatrix();
    }

    /** Whole-block motions (sway, orbit, beat, shake). Call blockEnd afterwards when this returns true. */
    static boolean blockStart(GuiGraphicsExtractor g, Config c, float px, float py, long now) {
        if (c.motion < 4) return false;
        double sp = Math.max(0.1, c.motionSpeed), amp = c.motionAmount, ph = now / (700.0 / sp);
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        switch (c.motion) {
            case 4 -> g.pose().rotate((float) (Math.sin(ph) * 0.08 * amp));
            case 5 -> g.pose().translate((float) (Math.cos(ph) * 8.0 * amp), (float) (Math.sin(ph) * 5.0 * amp));
            case 6 -> {
                float s = (float) (1.0 + 0.08 * amp * Math.pow(1.0 - frac(curBeats * sp), 3));
                g.pose().scale(s, s);
            }
            default -> g.pose().translate((float) (Math.sin(now * 0.09 * sp) * 1.5 * amp), (float) (Math.cos(now * 0.11 * sp) * 1.5 * amp));
        }
        g.pose().translate(-px, -py);
        return true;
    }

    static void blockEnd(GuiGraphicsExtractor g) { g.pose().popMatrix(); }

    // ---------------------------------------------------------------- main
    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Config c = Config.get();
        if (!c.enabled || mc.player == null) return;
        Media.Track t = Media.track();
        if (t == null) return;

        long now = System.currentTimeMillis();
        List<Lyrics.Line> ls = Lyrics.lines();
        long pos = t.position(c.syncOffsetMs + Config.songOffset(t));
        if (c.autoBpm && Bpm.found > 0f && !Bpm.aligned && !ls.isEmpty()) Bpm.align(ls, c);
        curBeats = (pos - c.beatOffsetMs - c.beatNudgeMs) * Math.max(30.0, c.bpm) / 60000.0;
        int cur = -1;
        for (int i = 0; i < ls.size(); i++) { if (ls.get(i).timeMs() <= pos) cur = i; else break; }

        if (cur != lastLine) { lastLine = cur; lineStart = now; }
        lineFade = c.fadeIn ? (float) Math.min(1.0, (now - lineStart) / 250.0) : 1f;
        if (t.playing()) pausedSince = 0L;
        else if (pausedSince == 0L) pausedSince = now;
        boolean hideBody = c.hidePaused && pausedSince != 0L && now - pausedSince > 2500L;

        String[] ws = null;
        int active = -1;
        if (cur >= 0 && !ls.get(cur).text().isBlank()) {
            ws = words(ls.get(cur).text(), c);
            long start = ls.get(cur).timeMs();
            long end = cur + 1 < ls.size() ? ls.get(cur + 1).timeMs() : start + 4000;
            double dur = Math.max(600.0, Math.min(end - start, 6000L)) * 0.9;
            double progress = Math.max(0.0, Math.min(1.0, (pos - start) / dur));
            active = activeWord(ws, progress);
        }

        if (c.showPill) {
            if (ws != null) drawPill(g, mc, c, ws, active, cur, t.playing(), now);
            else drawPill(g, mc, c, words(t.title() + " - " + t.artist(), c), -1, -2, t.playing(), now);
        }

        if (now < toastUntil) {
            Component tc = Component.literal(toast);
            g.text(mc.font, tc, (g.guiWidth() - mc.font.width(tc)) / 2, c.pillY + (c.showPill ? 30 : 4), 0xFFFFFFFF, true);
        }
        if (hideBody) return;

        float cx = g.guiWidth() * c.posX;
        float y = g.guiHeight() * c.posY;
        float sc0 = c.scale;

        if (c.placement != 0) {
            // "Sky": the lyrics are pinned to a direction in the world and projected onto your screen,
            // so they stay up in the sky while you turn. Mode 2 slowly drifts after you.
            float camYaw = mc.player.getYRot(), camPitch = mc.player.getXRot();
            if (Float.isNaN(anchorYaw)) anchorYaw = camYaw;
            if (c.placement == 2) anchorYaw += wrap(camYaw - anchorYaw) * c.followSpeed;
            float dyaw = wrap(anchorYaw + c.skyYaw - camYaw);
            if (Float.isNaN(anchorPitch)) anchorPitch = c.skyPitch;
            if (c.followPitch) anchorPitch += (camPitch + c.skyPitch - anchorPitch) * Math.max(0.02f, c.followSpeed);
            else anchorPitch = c.skyPitch;
            float dpitch = anchorPitch - camPitch;
            if (Math.abs(dyaw) > 80f || Math.abs(dpitch) > 80f) return;
            double fov = Math.toRadians(mc.options.fov().get());
            float f = (float) (g.guiHeight() / 2.0 / Math.tan(fov / 2.0));
            cx = g.guiWidth() / 2f + f * (float) Math.tan(Math.toRadians(dyaw));
            y = g.guiHeight() / 2f + f * (float) Math.tan(Math.toRadians(dpitch));
            sc0 = c.scale * 10f / Math.max(2f, c.skyDistance);
        }
        boolean blk = blockStart(g, c, cx, y, now);
        drawBody(g, mc, c, t, ls, ws, active, cur, cx, y, sc0, now);
        if (blk) blockEnd(g);
    }

    static void drawBody(GuiGraphicsExtractor g, Minecraft mc, Config c, Media.Track t, List<Lyrics.Line> ls,
                         String[] ws, int active, int cur, float cx, float y, float sc0, long now) {
        if (c.motion == 1 && c.style == 0) {
            double sp = Math.max(0.1, c.motionSpeed);
            cx += (float) (Math.cos(now / (900.0 / sp)) * 5.0 * c.motionAmount);
            y += (float) (Math.sin(now / (700.0 / sp)) * 3.0 * c.motionAmount);
        }

        if (c.showTitle) {
            int tcol = c.titleColorMode == 1 ? 0xFFFFFF : rgb(c, 0);
            draw(g, styled("\u266A " + t.title() + " - " + t.artist(), c), cx, y, sc0 * c.titleScale, tcol, 220);
            y += (mc.font.lineHeight + c.lineSpacing) * sc0 * Math.max(0.5f, c.titleScale * 1.2f);
        }

        if (ls.isEmpty()) {
            String st = Lyrics.status();
            if (!st.isEmpty()) draw(g, styled(st, c), cx, y, sc0 * 0.8f, 0xAAAAAA, 200);
            return;
        }

        if (c.style == 1) {
            if (ws != null) drawWave(g, mc, c, ws, active, cur, cx, y, sc0, now);
            else if (c.dots && (cur < 0 || cur + 1 < ls.size())) drawDots(g, mc, c, cx, y + mc.font.lineHeight * sc0, sc0, now);
            return;
        }

        int half = c.lines / 2;
        for (int d = -half; d <= half; d++) {
            int i = cur + d;
            if (i < 0 || i >= ls.size()) continue;
            String s = ls.get(i).text();
            if (s.isEmpty()) continue;
            boolean current = d == 0;
            float sc = sc0 * (current ? c.currentScale : c.otherScale);
            int alpha = current ? 255 : Math.max(70, 160 - Math.abs(d) * 30);
            double ph = now / (700.0 / Math.max(0.1, c.motionSpeed));
            float lyo = 0f;
            if (c.motion == 2) lyo = (float) (Math.sin(ph * 1.6 - d * 0.8) * 3.0 * c.motionAmount);
            else if (c.motion == 3) lyo = (float) (-Math.abs(Math.sin(Math.PI * frac(curBeats * Math.max(0.1, c.motionSpeed) - d * 0.07))) * 4.0 * c.motionAmount);
            draw(g, styled(s, c), cx, y + lyo + (d + half) * (mc.font.lineHeight + c.lineSpacing) * sc0, sc, rgb(c, d), alpha);
        }
        if (ws == null && c.dots && (cur < 0 || cur + 1 < ls.size())) drawDots(g, mc, c, cx, y + half * (mc.font.lineHeight + c.lineSpacing) * sc0, sc0, now);
    }
}
