package com.example.lyrics;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

public class SettingsScreen extends Screen {
    private final Screen parent;
    private final int page;

    private static final String[] TABS = {"Layout", "Colors", "Text", "Motion", "Style", "Accent"};

    public SettingsScreen(Screen parent) { this(parent, 0); }

    public SettingsScreen(Screen parent, int page) {
        super(Component.literal("Lyrics Overlay Settings"));
        this.parent = parent;
        this.page = page;
    }

    private static class Slider extends AbstractSliderButton {
        private final String label, fmt;
        private final double min, max;
        private final DoubleConsumer set;

        Slider(int x, int y, int w, String label, String fmt, double min, double max, double cur, DoubleConsumer set) {
            super(x, y, w, 20, Component.empty(), Math.max(0.0, Math.min(1.0, (cur - min) / (max - min))));
            this.label = label; this.fmt = fmt; this.min = min; this.max = max; this.set = set;
            updateMessage();
        }

        @Override protected void updateMessage() {
            setMessage(Component.literal(label + ": " + String.format(fmt, min + value * (max - min))));
        }

        @Override protected void applyValue() { set.accept(min + value * (max - min)); }
    }

    private Button cycle(int x, int y, Runnable action, Supplier<String> label) {
        return Button.builder(Component.literal(label.get()), b -> {
            action.run();
            b.setMessage(Component.literal(label.get()));
        }).bounds(x, y, 150, 20).build();
    }

    private void slider(int x, int y, String label, String fmt, double min, double max, double cur, DoubleConsumer set) {
        addRenderableWidget(new Slider(x, y, 150, label, fmt, min, max, cur, set));
    }

    private static final java.util.ArrayList<Long> TAPS = new java.util.ArrayList<>();

    /** Tap along to the song: sets the BPM and lines the beat up with the song position. */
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
            open(3);
        }
    }

    private void open(int p) {
        Config.save();
        if (minecraft != null) minecraft.setScreenAndShow(new SettingsScreen(parent, p));
    }

    @Override
    protected void init() {
        Config c = Config.get();
        int lx = width / 2 - 155, rx = width / 2 + 5, s = 22;
        int top = Math.max(6, height / 2 - 105);
        int y0 = top + 28;

        // tabs
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            addRenderableWidget(Button.builder(Component.literal((i == page ? "> " : "") + TABS[i]), b -> open(idx))
                    .bounds(lx + i * 52, top, 50, 20).build());
        }

        String[] modes = {"Static", "Rainbow", "Pulse", "Gradient"};
        String[] fonts = {"Default", "Uniform", "Enchanting", "Illager"};
        String[] motions = {"Still", "Floating", "Ripple", "Bounce", "Sway", "Orbit", "Beat", "Shake"};
        String[] places = {"Screen", "Sky (fixed)", "Sky (follows you)"};
        String[] titleColors = {"Same as lyrics", "White"};
        String[] aligns = {"Center", "Left", "Right"};

        if (page == 0) {
            addRenderableWidget(cycle(lx, y0, () -> c.enabled = !c.enabled, () -> "Overlay: " + (c.enabled ? "ON" : "OFF")));
            addRenderableWidget(cycle(rx, y0, () -> c.showTitle = !c.showTitle, () -> "Song title: " + (c.showTitle ? "ON" : "OFF")));
            addRenderableWidget(cycle(lx, y0 + s, () -> c.placement = (c.placement + 1) % 3, () -> "Placement: " + places[c.placement]));
            addRenderableWidget(Button.builder(Component.literal("Recenter sky lyrics"), b -> LyricsHud.recenter()).bounds(rx, y0 + s, 150, 20).build());
            slider(lx, y0 + 2 * s, "Distance", "%.0f", 3, 40, c.skyDistance, v -> c.skyDistance = (float) v);
            slider(rx, y0 + 2 * s, "Sky height", "%.0f deg", 0, 80, -c.skyPitch, v -> c.skyPitch = (float) -v);
            slider(lx, y0 + 3 * s, "Sky left/right", "%.0f deg", -90, 90, c.skyYaw, v -> c.skyYaw = (float) v);
            slider(rx, y0 + 3 * s, "Screen left/right", "%.0f%%", 0, 100, c.posX * 100, v -> c.posX = (float) (v / 100));
            slider(lx, y0 + 4 * s, "Screen height", "%.0f%%", 0, 100, c.posY * 100, v -> c.posY = (float) (v / 100));
            addRenderableWidget(cycle(rx, y0 + 4 * s, () -> c.align = (c.align + 1) % 3, () -> "Align: " + aligns[c.align]));
            slider(lx, y0 + 5 * s, "Lines each side", "%.0f", 0, 4, c.lines / 2, v -> c.lines = 2 * (int) Math.round(v) + 1);
            slider(rx, y0 + 5 * s, "Line spacing", "%.0f", 0, 20, c.lineSpacing, v -> c.lineSpacing = (int) Math.round(v));
        } else if (page == 1) {
            addRenderableWidget(cycle(lx, y0, () -> c.colorMode = (c.colorMode + 1) % modes.length, () -> "Color mode: " + modes[c.colorMode]));
            addRenderableWidget(Button.builder(Component.literal("Color: " + (c.colorPreset < Config.PRESETS.length ? Config.PRESET_NAMES[c.colorPreset] : "Custom")), b -> {
                int next = (c.colorPreset + 1) % (Config.PRESETS.length + 1);
                if (next == Config.PRESETS.length) c.customColor = Config.base(c);
                c.colorPreset = next;
                open(1);
            }).bounds(rx, y0, 150, 20).build());
            slider(lx, y0 + s, "Red", "%.0f", 0, 255, (Config.base(c) >> 16) & 255, v -> { c.customColor = (Config.base(c) & 0x00FFFF) | ((int) Math.round(v) << 16); c.colorPreset = Config.PRESETS.length; });
            slider(rx, y0 + s, "Green", "%.0f", 0, 255, (Config.base(c) >> 8) & 255, v -> { c.customColor = (Config.base(c) & 0xFF00FF) | ((int) Math.round(v) << 8); c.colorPreset = Config.PRESETS.length; });
            slider(lx, y0 + 2 * s, "Blue", "%.0f", 0, 255, Config.base(c) & 255, v -> { c.customColor = (Config.base(c) & 0xFFFF00) | (int) Math.round(v); c.colorPreset = Config.PRESETS.length; });
            slider(rx, y0 + 2 * s, "Opacity", "%.0f%%", 20, 100, c.opacity, v -> c.opacity = (int) Math.round(v));
            slider(lx, y0 + 3 * s, "Rainbow speed", "%.1f s", 1, 20, c.rainbowSpeed, v -> c.rainbowSpeed = (float) v);
            slider(rx, y0 + 3 * s, "Pulse speed", "%.1fx", 0.2, 4, c.pulseSpeed, v -> c.pulseSpeed = (float) v);
            addRenderableWidget(cycle(lx, y0 + 4 * s, () -> c.titleColorMode = (c.titleColorMode + 1) % 2, () -> "Title color: " + titleColors[c.titleColorMode]));
            addRenderableWidget(cycle(rx, y0 + 4 * s, () -> c.shadow = !c.shadow, () -> "Text shadow: " + (c.shadow ? "ON" : "OFF")));
        } else if (page == 2) {
            addRenderableWidget(cycle(lx, y0, () -> c.font = (c.font + 1) % 4, () -> "Font: " + fonts[c.font]));
            slider(rx, y0, "Text size", "%.1f", 0.5, 3.0, c.scale, v -> c.scale = (float) v);
            slider(lx, y0 + s, "Current line size", "%.1fx", 0.5, 2.0, c.currentScale, v -> c.currentScale = (float) v);
            slider(rx, y0 + s, "Other lines size", "%.1fx", 0.3, 1.5, c.otherScale, v -> c.otherScale = (float) v);
            slider(lx, y0 + 2 * s, "Title size", "%.1fx", 0.3, 2.0, c.titleScale, v -> c.titleScale = (float) v);
        } else if (page == 5) {
            String hlName = (c.highlight >= 0 && c.highlight < Config.HIGHLIGHTS.length) ? Config.HIGHLIGHT_NAMES[c.highlight] : "Custom";
            addRenderableWidget(Button.builder(Component.literal("Highlight: " + hlName), b -> {
                int next = (c.highlight + 1) % (Config.HIGHLIGHTS.length + 1);
                if (next == Config.HIGHLIGHTS.length) c.highlightCustom = Config.hl(c);
                c.highlight = next;
                open(5);
            }).bounds(lx, y0, 150, 20).build());
            addRenderableWidget(cycle(rx, y0, () -> c.color2 = (c.color2 + 1) % Config.PRESETS.length, () -> "Gradient 2: " + Config.PRESET_NAMES[Math.floorMod(c.color2, Config.PRESETS.length)]));
            slider(lx, y0 + s, "Highlight red", "%.0f", 0, 255, (Config.hl(c) >> 16) & 255, v -> { c.highlightCustom = (Config.hl(c) & 0x00FFFF) | ((int) Math.round(v) << 16); c.highlight = Config.HIGHLIGHTS.length; });
            slider(rx, y0 + s, "Highlight green", "%.0f", 0, 255, (Config.hl(c) >> 8) & 255, v -> { c.highlightCustom = (Config.hl(c) & 0xFF00FF) | ((int) Math.round(v) << 8); c.highlight = Config.HIGHLIGHTS.length; });
            slider(lx, y0 + 2 * s, "Highlight blue", "%.0f", 0, 255, Config.hl(c) & 255, v -> { c.highlightCustom = (Config.hl(c) & 0xFFFF00) | (int) Math.round(v); c.highlight = Config.HIGHLIGHTS.length; });
            addRenderableWidget(cycle(rx, y0 + 2 * s, () -> c.barColor = (c.barColor + 1) % Config.BAR_COLORS.length, () -> "Top bar: " + Config.BAR_NAMES[Math.floorMod(c.barColor, Config.BAR_COLORS.length)]));
        } else if (page == 4) {
            String[] styles = {"Classic lines", "Wave words"};
            addRenderableWidget(cycle(lx, y0, () -> c.style = (c.style + 1) % 2, () -> "Lyrics: " + styles[c.style]));
            addRenderableWidget(cycle(rx, y0, () -> c.showPill = !c.showPill, () -> "Top bar: " + (c.showPill ? "ON" : "OFF")));
            slider(lx, y0 + s, "Bar from top", "%.0f", 0, 80, c.pillY, v -> c.pillY = (int) Math.round(v));
            slider(rx, y0 + s, "Bar width", "%.0f", 160, 500, c.pillWidth, v -> c.pillWidth = (int) Math.round(v));
            slider(lx, y0 + 2 * s, "Bar text size", "%.1fx", 0.7, 1.6, c.pillScale, v -> c.pillScale = (float) v);
            slider(rx, y0 + 2 * s, "Wave width", "%.0f", 80, 400, c.waveWidth, v -> c.waveWidth = (int) Math.round(v));
            addRenderableWidget(cycle(lx, y0 + 3 * s, () -> c.uppercase = !c.uppercase, () -> "Uppercase: " + (c.uppercase ? "ON" : "OFF")));
            addRenderableWidget(cycle(rx, y0 + 3 * s, () -> c.bold = !c.bold, () -> "Bold: " + (c.bold ? "ON" : "OFF")));
            addRenderableWidget(cycle(lx, y0 + 4 * s, () -> { int n = (c.highlight + 1) % (Config.HIGHLIGHTS.length + 1); if (n == Config.HIGHLIGHTS.length) c.highlightCustom = Config.hl(c); c.highlight = n; }, () -> "Highlight: " + (c.highlight >= 0 && c.highlight < Config.HIGHLIGHTS.length ? Config.HIGHLIGHT_NAMES[c.highlight] : "Custom")));
            addRenderableWidget(cycle(rx, y0 + 4 * s, () -> c.dimUpcoming = !c.dimUpcoming, () -> "Dim upcoming: " + (c.dimUpcoming ? "ON" : "OFF")));
        } else {
            addRenderableWidget(cycle(lx, y0, () -> c.motion = (c.motion + 1) % motions.length, () -> "Motion: " + motions[c.motion]));
            slider(rx, y0, "Motion amount", "%.1fx", 0, 3, c.motionAmount, v -> c.motionAmount = (float) v);
            slider(lx, y0 + s, "Motion speed", "%.1fx", 0.2, 4, c.motionSpeed, v -> c.motionSpeed = (float) v);
            slider(rx, y0 + s, "Follow speed", "%.0f%%", 1, 20, c.followSpeed * 100, v -> c.followSpeed = (float) (v / 100));
            addRenderableWidget(cycle(lx, y0 + 2 * s, () -> c.followPitch = !c.followPitch, () -> "Follow up/down: " + (c.followPitch ? "ON" : "OFF")));
            slider(rx, y0 + 2 * s, "Sync offset", "%.0f ms", -3000, 3000, c.syncOffsetMs, v -> c.syncOffsetMs = (int) Math.round(v));
            slider(lx, y0 + 3 * s, "Beat BPM", "%.0f", 60, 200, c.bpm, v -> c.bpm = (float) v);
            addRenderableWidget(Button.builder(Component.literal("Tap tempo (" + Math.round(c.bpm) + ")"), b -> tap(c)).bounds(rx, y0 + 3 * s, 150, 20).build());
            slider(lx, y0 + 4 * s, "Beat nudge", "%.0f ms", -250, 250, c.beatNudgeMs, v -> c.beatNudgeMs = (int) Math.round(v));
            addRenderableWidget(Button.builder(Component.literal("Re-align beat"), b -> Bpm.aligned = false).bounds(rx, y0 + 4 * s, 150, 20).build());
            addRenderableWidget(cycle(lx, y0 + 5 * s, () -> {
                c.autoBpm = !c.autoBpm;
                if (c.autoBpm) {
                    Media.Track tr = Media.track();
                    if (tr != null) Bpm.lookup(tr.title(), tr.artist(), tr.durMs());
                }
            }, () -> "Auto BPM: " + (c.autoBpm ? "ON" + (Bpm.found > 0f ? " (" + Math.round(Bpm.found) + ")" : "") : "OFF")));
        }

        addRenderableWidget(Button.builder(Component.literal("Reset all"), b -> { Config.reset(); open(page); }).bounds(lx, y0 + 6 * s, 150, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(rx, y0 + 6 * s, 150, 20).build());
    }

    @Override
    public void onClose() {
        Config.save();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
