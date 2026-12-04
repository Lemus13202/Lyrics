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

    private static float anchorYaw = Float.NaN;
    private static float anchorPitch = Float.NaN;

    /** Puts the sky lyrics back in front of where you are currently looking. */
    public static void recenter() { anchorYaw = Float.NaN; anchorPitch = Float.NaN; }

    static float wrap(float a) {
        a %= 360f;
        if (a >= 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Config c = Config.get();
        if (!c.enabled || mc.player == null) return;
        Media.Track t = Media.track();
        if (t == null) return;

        long now = System.currentTimeMillis();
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
        if (c.motion == 1) {
            double sp = Math.max(0.1, c.motionSpeed);
            cx += (float) (Math.cos(now / (900.0 / sp)) * 5.0 * c.motionAmount);
            y += (float) (Math.sin(now / (700.0 / sp)) * 3.0 * c.motionAmount);
        }

        if (c.showTitle) {
            int tcol = c.titleColorMode == 1 ? 0xFFFFFF : rgb(c, 0);
            draw(g, styled("\u266A " + t.title() + " - " + t.artist(), c), cx, y, sc0 * c.titleScale, tcol, 220);
            y += (mc.font.lineHeight + c.lineSpacing) * sc0 * Math.max(0.5f, c.titleScale * 1.2f);
        }

        List<Lyrics.Line> ls = Lyrics.lines();
        if (ls.isEmpty()) {
            String st = Lyrics.status();
            if (!st.isEmpty()) draw(g, styled(st, c), cx, y, sc0 * 0.8f, 0xAAAAAA, 200);
            return;
        }

        long pos = t.position(c.syncOffsetMs);
        int cur = -1;
        for (int i = 0; i < ls.size(); i++) { if (ls.get(i).timeMs() <= pos) cur = i; else break; }

        int half = c.lines / 2;
        for (int d = -half; d <= half; d++) {
            int i = cur + d;
            if (i < 0 || i >= ls.size()) continue;
            String s = ls.get(i).text();
            if (s.isEmpty()) continue;
            boolean current = d == 0;
            float sc = sc0 * (current ? c.currentScale : c.otherScale);
            int alpha = current ? 255 : Math.max(70, 160 - Math.abs(d) * 30);
            draw(g, styled(s, c), cx, y + (d + half) * (mc.font.lineHeight + c.lineSpacing) * sc0, sc, rgb(c, d), alpha);
        }
    }
}
