package com.example.lyrics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/** Settings screen: a dark panel with a tab sidebar, rows of controls and a "now playing" card. */
public class SettingsScreen extends Screen {
    private static final String[] TABS = {"Playing", "Lyrics", "Style", "Colors", "Accent", "Sky", "Display", "Motion", "Advanced"};
    private static final String[] SUBTITLES = {
            "What shows up on screen", "Sizes and spacing", "Fonts and text look", "Colors of the lyrics",
            "Highlight and top bar colors", "Where the lyrics float in the world", "Screen position and top bar",
            "Movement and beat", "Timing, profiles and reset"};

    private static final int PANEL = 0xF2151522, ROWS = 0xFF1C1C2C, ACCENT = 0xFF8B5CF6;
    private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFF9A9AB0, DIM = 0xFF6E6E86;

    private final Screen parent;
    private final int page;

    // layout, worked out in init()
    private int pw, ph, px, py, mainX, mainW, cardW, sideW, contentX, ctlRight, rowsTop, rowH;
    private boolean card;

    // rows, collected while a page is built
    private static final class Row { String label, desc; int y; }
    private final ArrayList<Row> rows = new ArrayList<>();
    private boolean dry;
    private int rowCount, rowIdx;

    public SettingsScreen(Screen parent) { this(parent, 0); }

    public SettingsScreen(Screen parent, int page) {
        super(Component.literal("Lyrics Overlay Settings"));
        this.parent = parent;
        this.page = page;
    }

    // ------------------------------------------------------------------ widgets

    /** Draws the panels, header, row labels and the now-playing card behind the controls. */
    private class Backdrop extends AbstractWidget {
        Backdrop(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty());
            this.active = false;
        }

        public boolean isMouseOver(double mx, double my) { return false; }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) { }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            Minecraft mc = Minecraft.getInstance();
            Config c = Config.get();
            if (card) drawCard(g, mc, px, py, cardW, ph);
            LyricsHud.roundRect(g, mainX, py, mainX + mainW, py + ph, PANEL, 14);
            g.fill(mainX + sideW + 2, py + 14, mainX + sideW + 3, py + ph - 14, 0x22FFFFFF);
            g.text(mc.font, "v1.0", mainX + 12, py + ph - 16, DIM, false);

            big(g, mc, TABS[page], contentX, py + 12, 1.6f, WHITE);
            g.text(mc.font, SUBTITLES[page], contentX, py + 32, GRAY, false);

            if (!rows.isEmpty()) {
                int top = rows.get(0).y - 3, bottom = rows.get(rows.size() - 1).y + rowH + 1;
                LyricsHud.roundRect(g, contentX - 8, top, ctlRight + 8, bottom, ROWS, 10);
                for (int i = 0; i < rows.size(); i++) {
                    Row r = rows.get(i);
                    boolean two = r.desc != null && !r.desc.isEmpty() && rowH >= 28;
                    int ty = r.y + (two ? rowH / 2 - 10 : (rowH - 8) / 2);
                    g.text(mc.font, r.label, contentX, ty, WHITE, false);
                    if (two) g.text(mc.font, fit(mc, r.desc, ctlRight - contentX - 190), contentX, ty + 11, DIM, false);
                    if (i > 0) g.fill(contentX, r.y - 1, ctlRight, r.y, 0x14FFFFFF);
                }
            }
        }
    }

    private static void big(GuiGraphicsExtractor g, Minecraft mc, String s, int x, int y, float sc, int color) {
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().scale(sc, sc);
        g.text(mc.font, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private static String fit(Minecraft mc, String s, int maxW) {
        if (maxW < 20 || mc.font.width(s) <= maxW) return s;
        while (s.length() > 1 && mc.font.width(s + "...") > maxW) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    /** Draws the album cover as a grid of colored blocks, with rounded corners. */
    private static void drawCover(GuiGraphicsExtractor g, int[] px, int ax, int ay, int size, int radius) {
        int n = Media.ART_N;
        for (int j = 0; j < n; j++) {
            int y1 = ay + j * size / n, y2 = ay + (j + 1) * size / n;
            if (y2 <= y1) continue;
            double dy = (y1 + y2) / 2.0 - ay;
            double edge = Math.min(dy, size - dy);
            int inset = 0;
            if (edge < radius) {
                double d = radius - edge;
                inset = radius - (int) Math.round(Math.sqrt(Math.max(0.0, radius * radius - d * d)));
            }
            int i = 0;
            while (i < n) {
                int color = px[j * n + i];
                int k = i + 1;
                while (k < n && px[j * n + k] == color) k++;
                int x1 = Math.max(ax + i * size / n, ax + inset);
                int x2 = Math.min(ax + k * size / n, ax + size - inset);
                if (x2 > x1) g.fill(x1, y1, x2, y2, color);
                i = k;
            }
        }
    }

    private void drawCard(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h) {
        LyricsHud.roundRect(g, x, y, x + w, y + h, PANEL, 14);
        int cx = x + 12, cw = w - 24;
        Media.Track t = Media.track();
        String app = t == null ? "Nothing playing" : t.app().replace(".exe", "").replace(".EXE", "");
        if (app.isBlank()) app = "Player";
        LyricsHud.roundRect(g, cx, y + 14, cx + 8, y + 22, t != null && t.playing() ? 0xFF1DB954 : DIM, 4);
        g.text(mc.font, fit(mc, app, cw - 14), cx + 13, y + 11, WHITE, false);
        g.text(mc.font, t == null ? "Start a song" : (t.playing() ? "Now playing" : "Paused"), cx + 13, y + 21, GRAY, false);

        int art = Math.max(40, Math.min(cw, h - 170));
        int ax = cx + (cw - art) / 2, ay = y + 38;
        LyricsHud.roundRect(g, ax, ay, ax + art, ay + art, 0xFF2A1F4A, 10);
        int[] cover = Media.art();
        if (cover != null) {
            drawCover(g, cover, ax, ay, art, 10);
        } else {
            big(g, mc, "\u266A", ax + art / 2 - (int) (mc.font.width("\u266A") * 1.5f), ay + art / 2 - 12, 3f, 0xFF6F55B8);
        }

        int ty = ay + art + 10;
        if (t != null) {
            g.text(mc.font, fit(mc, t.title(), cw), cx, ty, WHITE, false);
            g.text(mc.font, fit(mc, t.artist(), cw), cx, ty + 12, GRAY, false);
            long pos = t.position(0), dur = Math.max(1, t.durMs());
            double f = Math.max(0.0, Math.min(1.0, pos / (double) dur));
            int by = ty + 30;
            LyricsHud.roundRect(g, cx, by, cx + cw, by + 3, 0xFF3A3A52, 1);
            LyricsHud.roundRect(g, cx, by, cx + Math.max(3, (int) (cw * f)), by + 3, WHITE, 1);
            g.text(mc.font, time(pos), cx, by + 7, DIM, false);
            String d = t.durMs() > 0 ? time(t.durMs()) : "--:--";
            g.text(mc.font, d, cx + cw - mc.font.width(d), by + 7, DIM, false);
            String status = Lyrics.lines().isEmpty() ? (Lyrics.status().isEmpty() ? "Looking for lyrics" : Lyrics.status()) : "Synced lyrics";
            g.text(mc.font, fit(mc, status, cw), cx, by + 20, Lyrics.lines().isEmpty() ? GRAY : 0xFF55E08A, false);
            if (Bpm.found > 0f) g.text(mc.font, "BPM " + Math.round(Bpm.found), cx, by + 31, DIM, false);
            if (Media.art() == null && !Media.artNote().isEmpty()) {
                String note = "Cover: " + Media.artNote();
                int line = 0;
                while (!note.isEmpty() && line < 3) {
                    int cut = note.length();
                    while (cut > 1 && mc.font.width(note.substring(0, cut)) > cw) cut--;
                    g.text(mc.font, note.substring(0, cut), cx, by + 42 + line * 10, DIM, false);
                    note = note.substring(cut);
                    line++;
                }
            }
        } else {
            g.text(mc.font, "Open Spotify or YouTube", cx, ty, GRAY, false);
        }
    }

    /** A pill-shaped button. */
    private static class Pill extends Button {
        private final boolean accent;

        Pill(int x, int y, int w, int h, Component msg, Button.OnPress press, boolean accent) {
            super(x, y, w, h, msg, press, Button.DEFAULT_NARRATION);
            this.accent = accent;
        }

        @Override
        public void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            Minecraft mc = Minecraft.getInstance();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int bg = accent ? ACCENT : (isHovered() ? 0xFF3A3A52 : 0xFF2A2A3C);
            LyricsHud.roundRect(g, x, y, x + w, y + h, bg, h / 2);
            String s = fit(mc, getMessage().getString(), w - 8);
            g.text(mc.font, s, x + (w - mc.font.width(s)) / 2, y + (h - 8) / 2, WHITE, false);
        }
    }

    /** On/off switch. */
    private static class Toggle extends Button {
        private final BooleanSupplier state;

        Toggle(int x, int y, int w, int h, BooleanSupplier state, Button.OnPress press) {
            super(x, y, w, h, Component.empty(), press, Button.DEFAULT_NARRATION);
            this.state = state;
        }

        @Override
        public void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean on = state.getAsBoolean();
            LyricsHud.roundRect(g, x, y, x + w, y + h, on ? ACCENT : 0xFF3A3A52, h / 2);
            int k = h - 4;
            int kx = on ? x + w - k - 2 : x + 2;
            LyricsHud.roundRect(g, kx, y + 2, kx + k, y + 2 + k, WHITE, k / 2);
        }
    }

    /** Sidebar entry. */
    private static class Tab extends Button {
        private final boolean current;

        Tab(int x, int y, int w, int h, String name, boolean current, Button.OnPress press) {
            super(x, y, w, h, Component.literal(name), press, Button.DEFAULT_NARRATION);
            this.current = current;
        }

        @Override
        public void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            Minecraft mc = Minecraft.getInstance();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            if (current) LyricsHud.roundRect(g, x, y, x + w, y + h, 0xFFF2F2F7, 8);
            else if (isHovered()) LyricsHud.roundRect(g, x, y, x + w, y + h, 0xFF26263A, 8);
            g.text(mc.font, getMessage().getString(), x + 8, y + (h - 8) / 2, current ? 0xFF14141F : (isHovered() ? WHITE : GRAY), false);
        }
    }

    /** Normal / World switch in the header. */
    private static class Seg extends Button {
        Seg(int x, int y, int w, int h, Button.OnPress press) {
            super(x, y, w, h, Component.empty(), press, Button.DEFAULT_NARRATION);
        }

        @Override
        public void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            Minecraft mc = Minecraft.getInstance();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean world = Config.get().placement != 0;
            LyricsHud.roundRect(g, x, y, x + w, y + h, 0xFF2A2A3C, h / 2);
            int half = w / 2;
            int sx = world ? x + half : x;
            LyricsHud.roundRect(g, sx + 1, y + 1, sx + half - 1, y + h - 1, 0xFFF2F2F7, (h - 2) / 2);
            String a = "Normal", b = "World";
            g.text(mc.font, a, x + (half - mc.font.width(a)) / 2, y + (h - 8) / 2, world ? GRAY : 0xFF14141F, false);
            g.text(mc.font, b, x + half + (half - mc.font.width(b)) / 2, y + (h - 8) / 2, world ? 0xFF14141F : GRAY, false);
        }
    }

    private static class Slider extends AbstractSliderButton {
        private final String fmt;
        private final double min, max;
        private final DoubleConsumer set;

        Slider(int x, int y, int w, int h, String fmt, double min, double max, double cur, DoubleConsumer set) {
            super(x, y, w, h, Component.empty(), Math.max(0.0, Math.min(1.0, (cur - min) / (max - min))));
            this.fmt = fmt; this.min = min; this.max = max; this.set = set;
            updateMessage();
        }

        @Override protected void updateMessage() {
            setMessage(Component.literal(String.format(fmt, min + value * (max - min))));
        }

        @Override protected void applyValue() { set.accept(min + value * (max - min)); }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            Minecraft mc = Minecraft.getInstance();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int cy = y + h / 2;
            LyricsHud.roundRect(g, x, cy - 2, x + w, cy + 2, 0xFF3A3A52, 2);
            int kx = x + (int) (value * (w - 10));
            LyricsHud.roundRect(g, x, cy - 2, kx + 5, cy + 2, ACCENT, 2);
            LyricsHud.roundRect(g, kx, cy - 5, kx + 10, cy + 5, WHITE, 5);
            String s = getMessage().getString();
            g.text(mc.font, s, x - 8 - mc.font.width(s), y + (h - 8) / 2, 0xFFCFCFE0, false);
        }
    }

    // ------------------------------------------------------------------ row helpers

    private int nextRow(String label, String desc) {
        if (dry) { rowCount++; return 0; }
        Row r = new Row();
        r.label = label;
        r.desc = desc;
        r.y = rowsTop + rowIdx * rowH;
        rows.add(r);
        rowIdx++;
        return r.y;
    }

    private void toggle(String label, String desc, BooleanSupplier get, Runnable flip) {
        int y = nextRow(label, desc);
        if (dry) return;
        addRenderableWidget(new Toggle(ctlRight - 30, y + (rowH - 16) / 2, 30, 16, get, b -> flip.run()));
    }

    private void choice(String label, String desc, Supplier<String> text, Runnable next) {
        int y = nextRow(label, desc);
        if (dry) return;
        addRenderableWidget(new Pill(ctlRight - 120, y + (rowH - 18) / 2, 120, 18, Component.literal(text.get()), b -> {
            next.run();
            b.setMessage(Component.literal(text.get()));
        }, false));
    }

    private void action(String label, String desc, String button, boolean accent, Runnable run) {
        int y = nextRow(label, desc);
        if (dry) return;
        addRenderableWidget(new Pill(ctlRight - 90, y + (rowH - 18) / 2, 90, 18, Component.literal(button), b -> run.run(), accent));
    }

    private void actions2(String label, String a, Runnable ra, String b2, Runnable rb) {
        int y = nextRow(label, "");
        if (dry) return;
        addRenderableWidget(new Pill(ctlRight - 130, y + (rowH - 18) / 2, 60, 18, Component.literal(a), b -> ra.run(), false));
        addRenderableWidget(new Pill(ctlRight - 66, y + (rowH - 18) / 2, 66, 18, Component.literal(b2), b -> rb.run(), false));
    }

    private void slider(String label, String desc, String fmt, double min, double max, double cur, DoubleConsumer set) {
        int y = nextRow(label, desc);
        if (dry) return;
        addRenderableWidget(new Slider(ctlRight - 130, y + (rowH - 18) / 2, 130, 18, fmt, min, max, cur, set));
    }

    private void open(int p) {
        Config.save();
        if (minecraft != null) minecraft.setScreenAndShow(new SettingsScreen(parent, p));
    }

    // ------------------------------------------------------------------ tap tempo

    private static final ArrayList<Long> TAPS = new ArrayList<>();

    private void tap(Config c) {
        long now = System.nanoTime();
        if (!TAPS.isEmpty() && now - TAPS.get(TAPS.size() - 1) > 2_500_000_000L) TAPS.clear();
        TAPS.add(now);
        while (TAPS.size() > 8) TAPS.remove(0);
        if (TAPS.size() >= 3) {
            Bpm.aligned = true;
            double avgMs = (TAPS.get(TAPS.size() - 1) - TAPS.get(0)) / 1_000_000.0 / (TAPS.size() - 1);
            c.bpm = (float) Math.max(40.0, Math.min(240.0, 60000.0 / avgMs));
            Media.Track tr = Media.track();
            if (tr != null) {
                double period = 60000.0 / c.bpm;
                long pos = tr.position(c.syncOffsetMs);
                c.beatOffsetMs = (int) (((pos % period) + period) % period);
            }
            open(page);
        }
    }

    // ------------------------------------------------------------------ pages

    private void build() {
        Config c = Config.get();
        String[] styles = {"Classic lines", "Wave words"};
        String[] fonts = {"Default", "Uniform", "Enchanting", "Illager"};
        String[] modes = {"Static", "Rainbow", "Pulse", "Gradient"};
        String[] places = {"Screen", "Sky (fixed)", "Sky (follows you)"};
        String[] aligns = {"Center", "Left", "Right"};
        String[] titleColors = {"Same as lyrics", "White"};
        String[] motions = {"Still", "Floating", "Ripple", "Bounce", "Sway", "Orbit", "Beat", "Shake"};

        switch (page) {
            case 0 -> {
                toggle("Overlay", "Show the lyrics at all", () -> c.enabled, () -> c.enabled = !c.enabled);
                toggle("Song title", "Title and artist above the lyrics", () -> c.showTitle, () -> c.showTitle = !c.showTitle);
                toggle("Top bar", "The bar at the top with the highlighted word", () -> c.showPill, () -> c.showPill = !c.showPill);
                toggle("Hide when paused", "Lyrics go away while the song is paused", () -> c.hidePaused, () -> c.hidePaused = !c.hidePaused);
                toggle("Instrumental dots", "Pulsing dots between lines", () -> c.dots, () -> c.dots = !c.dots);
                toggle("Line fade-in", "Each new line fades in", () -> c.fadeIn, () -> c.fadeIn = !c.fadeIn);
                choice("Lyrics style", "Wave words or plain lines", () -> styles[c.style], () -> c.style = (c.style + 1) % 2);
                slider("Lines each side", "Classic style only", "%.0f", 0, 4, c.lines / 2, v -> c.lines = 2 * (int) Math.round(v) + 1);
                slider("Wave width", "How wide a row of words gets", "%.0f", 80, 400, c.waveWidth, v -> c.waveWidth = (int) Math.round(v));
            }
            case 1 -> {
                slider("Text size", "Overall size", "%.1f", 0.5, 3.0, c.scale, v -> c.scale = (float) v);
                slider("Current line", "Size of the line being sung", "%.1fx", 0.5, 2.0, c.currentScale, v -> c.currentScale = (float) v);
                slider("Other lines", "Size of the lines around it", "%.1fx", 0.3, 1.5, c.otherScale, v -> c.otherScale = (float) v);
                slider("Title size", "Song title and artist", "%.1fx", 0.3, 2.0, c.titleScale, v -> c.titleScale = (float) v);
                slider("Line spacing", "Gap between lines", "%.0f", 0, 20, c.lineSpacing, v -> c.lineSpacing = (int) Math.round(v));
                slider("Bar text size", "Text in the top bar", "%.1fx", 0.7, 1.6, c.pillScale, v -> c.pillScale = (float) v);
            }
            case 2 -> {
                choice("Font", "Which Minecraft font", () -> fonts[c.font], () -> c.font = (c.font + 1) % 4);
                toggle("Uppercase", "ALL CAPS lyrics", () -> c.uppercase, () -> c.uppercase = !c.uppercase);
                toggle("Bold", "Thicker letters", () -> c.bold, () -> c.bold = !c.bold);
                toggle("Text shadow", "Shadow behind letters", () -> c.shadow, () -> c.shadow = !c.shadow);
                toggle("Dim upcoming words", "Words not sung yet are fainter", () -> c.dimUpcoming, () -> c.dimUpcoming = !c.dimUpcoming);
                slider("Opacity", "See-through amount", "%.0f%%", 20, 100, c.opacity, v -> c.opacity = (int) Math.round(v));
            }
            case 3 -> {
                choice("Color mode", "How the color behaves", () -> modes[c.colorMode], () -> c.colorMode = (c.colorMode + 1) % modes.length);
                choice("Color", "Preset or custom", () -> c.colorPreset < Config.PRESETS.length ? Config.PRESET_NAMES[c.colorPreset] : "Custom", () -> {
                    int next = (c.colorPreset + 1) % (Config.PRESETS.length + 1);
                    if (next == Config.PRESETS.length) c.customColor = Config.base(c);
                    c.colorPreset = next;
                    open(3);
                });
                slider("Red", "Custom color", "%.0f", 0, 255, (Config.base(c) >> 16) & 255, v -> { c.customColor = (Config.base(c) & 0x00FFFF) | ((int) Math.round(v) << 16); c.colorPreset = Config.PRESETS.length; });
                slider("Green", "Custom color", "%.0f", 0, 255, (Config.base(c) >> 8) & 255, v -> { c.customColor = (Config.base(c) & 0xFF00FF) | ((int) Math.round(v) << 8); c.colorPreset = Config.PRESETS.length; });
                slider("Blue", "Custom color", "%.0f", 0, 255, Config.base(c) & 255, v -> { c.customColor = (Config.base(c) & 0xFFFF00) | (int) Math.round(v); c.colorPreset = Config.PRESETS.length; });
                slider("Rainbow speed", "Seconds per cycle", "%.1f s", 1, 20, c.rainbowSpeed, v -> c.rainbowSpeed = (float) v);
                slider("Pulse speed", "Pulse and gradient mode", "%.1fx", 0.2, 4, c.pulseSpeed, v -> c.pulseSpeed = (float) v);
                choice("Title color", "Song title and artist", () -> titleColors[c.titleColorMode], () -> c.titleColorMode = (c.titleColorMode + 1) % 2);
            }
            case 4 -> {
                choice("Highlight", "Word being sung", () -> c.highlight >= 0 && c.highlight < Config.HIGHLIGHTS.length ? Config.HIGHLIGHT_NAMES[c.highlight] : "Custom", () -> {
                    int next = (c.highlight + 1) % (Config.HIGHLIGHTS.length + 1);
                    if (next == Config.HIGHLIGHTS.length) c.highlightCustom = Config.hl(c);
                    c.highlight = next;
                    open(4);
                });
                slider("Highlight red", "Custom highlight", "%.0f", 0, 255, (Config.hl(c) >> 16) & 255, v -> { c.highlightCustom = (Config.hl(c) & 0x00FFFF) | ((int) Math.round(v) << 16); c.highlight = Config.HIGHLIGHTS.length; });
                slider("Highlight green", "Custom highlight", "%.0f", 0, 255, (Config.hl(c) >> 8) & 255, v -> { c.highlightCustom = (Config.hl(c) & 0xFF00FF) | ((int) Math.round(v) << 8); c.highlight = Config.HIGHLIGHTS.length; });
                slider("Highlight blue", "Custom highlight", "%.0f", 0, 255, Config.hl(c) & 255, v -> { c.highlightCustom = (Config.hl(c) & 0xFFFF00) | (int) Math.round(v); c.highlight = Config.HIGHLIGHTS.length; });
                choice("Gradient color 2", "Second color for gradient mode", () -> Config.PRESET_NAMES[Math.floorMod(c.color2, Config.PRESETS.length)], () -> c.color2 = (c.color2 + 1) % Config.PRESETS.length);
                choice("Top bar color", "Background of the top bar", () -> Config.BAR_NAMES[Math.floorMod(c.barColor, Config.BAR_COLORS.length)], () -> c.barColor = (c.barColor + 1) % Config.BAR_COLORS.length);
            }
            case 5 -> {
                choice("Placement", "Screen or in the world (\\ key switches)", () -> places[c.placement], () -> c.placement = (c.placement + 1) % 3);
                slider("Distance", "Farther looks smaller", "%.0f", 3, 40, c.skyDistance, v -> c.skyDistance = (float) v);
                slider("Sky height", "Degrees above the horizon", "%.0f", 0, 80, -c.skyPitch, v -> c.skyPitch = (float) -v);
                slider("Sky left/right", "Shift sideways", "%.0f", -90, 90, c.skyYaw, v -> c.skyYaw = (float) v);
                toggle("Follow up/down", "Lyrics follow when you look up or down", () -> c.followPitch, () -> c.followPitch = !c.followPitch);
                slider("Follow speed", "How fast they catch up", "%.0f%%", 1, 20, c.followSpeed * 100, v -> c.followSpeed = (float) (v / 100));
                action("Recenter", "Put the lyrics in front of you", "Recenter", false, LyricsHud::recenter);
            }
            case 6 -> {
                slider("Screen left/right", "Normal placement", "%.0f%%", 0, 100, c.posX * 100, v -> c.posX = (float) (v / 100));
                slider("Screen height", "Normal placement", "%.0f%%", 0, 100, c.posY * 100, v -> c.posY = (float) (v / 100));
                choice("Align", "Text alignment", () -> aligns[c.align], () -> c.align = (c.align + 1) % 3);
                slider("Bar from top", "Gap above the top bar", "%.0f", 0, 80, c.pillY, v -> c.pillY = (int) Math.round(v));
                slider("Bar width", "Width of the top bar", "%.0f", 160, 500, c.pillWidth, v -> c.pillWidth = (int) Math.round(v));
            }
            case 7 -> {
                choice("Motion", "How the lyrics move", () -> motions[c.motion], () -> c.motion = (c.motion + 1) % motions.length);
                slider("Motion amount", "How far they move", "%.1fx", 0, 3, c.motionAmount, v -> c.motionAmount = (float) v);
                slider("Motion speed", "Also sets beat rate", "%.1fx", 0.2, 4, c.motionSpeed, v -> c.motionSpeed = (float) v);
                toggle("Auto BPM", Bpm.found > 0f ? "Found " + Math.round(Bpm.found) + " BPM" : "Looks up the tempo", () -> c.autoBpm, () -> {
                    c.autoBpm = !c.autoBpm;
                    if (c.autoBpm) {
                        Media.Track tr = Media.track();
                        if (tr != null) Bpm.lookup(tr.title(), tr.artist(), tr.durMs());
                    }
                });
                slider("Beat BPM", "Tempo for Bounce and Beat", "%.0f", 60, 200, c.bpm, v -> c.bpm = (float) v);
                action("Tap tempo", "Tap along (" + Math.round(c.bpm) + " BPM now)", "Tap", true, () -> tap(c));
                slider("Beat nudge", "Fine-tune the beat", "%.0f ms", -250, 250, c.beatNudgeMs, v -> c.beatNudgeMs = (int) Math.round(v));
                action("Re-align beat", "Redo the automatic beat guess", "Re-align", false, () -> Bpm.aligned = false);
            }
            default -> {
                slider("Lyrics timing", "All songs (+ is earlier, - is later)", "%.0f ms", -3000, 3000, c.syncOffsetMs, v -> c.syncOffsetMs = (int) Math.round(v));
                action("Reset lyrics timing", "Back to 0 ms, nothing else changes", "Reset", false, () -> { c.syncOffsetMs = 0; Config.save(); open(8); });
                Media.Track cur = Media.track();
                int fix = Config.songOffset(cur);
                action("This song's timing", (fix == 0 ? "No fix yet" : (fix > 0 ? fix + " ms earlier" : (-fix) + " ms later")) + "  ([ earlier, ] later)", "Reset", false, () -> { Config.clearSongFix(Media.track()); open(8); });
                action("Song timing fixes", "Fixes made with [ and ] for single songs", "Clear (" + c.songOffsets.size() + ")", false, () -> { Config.clearAllSongFixes(); open(8); });
                action("Find lyrics again", "Searches the current song once more", "Retry", false, () -> {
                    Media.Track tr = Media.track();
                    if (tr != null) Lyrics.load(tr.title(), tr.artist(), tr.durMs());
                });
                action("Save current settings", "Keeps this exact look as a profile", "Save", true, () -> { Config.saveProfile(); open(8); });
                int shown = 0;
                for (String name : new ArrayList<>(c.profiles.keySet())) {
                    if (shown++ >= 2) break;
                    actions2(name, "Load", () -> { Config.loadProfile(name); open(8); }, "Delete", () -> { Config.deleteProfile(name); open(8); });
                }
                action("Reset everything", "Everything back to the start", "Reset", false, () -> { Config.reset(); open(8); });
            }
        }
    }

    // ------------------------------------------------------------------ screen

    @Override
    protected void init() {
        pw = Math.min(width - 16, 560);
        ph = Math.min(height - 16, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        card = pw >= 480;
        cardW = card ? 132 : 0;
        mainX = px + (card ? cardW + 8 : 0);
        mainW = pw - (card ? cardW + 8 : 0);
        sideW = 86;
        contentX = mainX + sideW + 14;
        ctlRight = mainX + mainW - 14;
        rowsTop = py + 54;

        addRenderableWidget(new Backdrop(0, 0, width, height));

        int tabH = Math.min(24, (ph - 34) / TABS.length);
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            addRenderableWidget(new Tab(mainX + 8, py + 12 + i * tabH, sideW - 6, tabH - 2, TABS[i], i == page, b -> open(idx)));
        }
        addRenderableWidget(new Seg(ctlRight - 24 - 112, py + 14, 110, 18, b -> {
            Config cfg = Config.get();
            cfg.placement = cfg.placement == 0 ? 1 : 0;
        }));
        addRenderableWidget(new Pill(ctlRight - 18, py + 14, 18, 18, Component.literal("X"), b -> onClose(), false));

        int avail = py + ph - 14 - rowsTop;
        dry = true;
        rowCount = 0;
        build();
        dry = false;
        rowH = Math.max(20, Math.min(30, avail / Math.max(1, rowCount)));
        rowIdx = 0;
        rows.clear();
        build();
    }

    @Override
    public void onClose() {
        Config.save();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
