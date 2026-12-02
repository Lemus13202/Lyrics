package com.example.lyrics;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

public class SettingsScreen extends Screen {
    private final Screen parent;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Lyrics Overlay Settings"));
        this.parent = parent;
    }

    private static class Slider extends AbstractSliderButton {
        private final String label, fmt;
        private final double min, max;
        private final DoubleConsumer set;

        Slider(int x, int y, int w, String label, String fmt, double min, double max, double cur, DoubleConsumer set) {
            super(x, y, w, 20, Component.empty(), (cur - min) / (max - min));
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

    @Override
    protected void init() {
        Config c = Config.get();
        int lx = width / 2 - 155, rx = width / 2 + 5, y = Math.max(8, height / 2 - 100), s = 24;
        String[] modes = {"Static", "Rainbow", "Pulse"};
        String[] fonts = {"Default", "Uniform", "Enchanting", "Illager"};
        String[] motions = {"Still", "Floating"};
        String[] places = {"Screen", "Sky (fixed)", "Sky (follows you)"};

        addRenderableWidget(cycle(lx, y, () -> c.enabled = !c.enabled, () -> "Overlay: " + (c.enabled ? "ON" : "OFF")));
        addRenderableWidget(cycle(rx, y, () -> c.showTitle = !c.showTitle, () -> "Song title: " + (c.showTitle ? "ON" : "OFF")));
        addRenderableWidget(cycle(lx, y + s, () -> c.placement = (c.placement + 1) % 3, () -> "Placement: " + places[c.placement]));
        addRenderableWidget(Button.builder(Component.literal("Recenter sky lyrics"), b -> LyricsHud.recenter()).bounds(rx, y + s, 150, 20).build());
        addRenderableWidget(new Slider(lx, y + 2 * s, 150, "Distance", "%.0f", 3, 40, c.skyDistance, v -> c.skyDistance = (float) v));
        addRenderableWidget(new Slider(rx, y + 2 * s, 150, "Sky height", "%.0f deg", 0, 80, -c.skyPitch, v -> c.skyPitch = (float) -v));
        addRenderableWidget(new Slider(lx, y + 3 * s, 150, "Text size", "%.1f", 0.5, 3.0, c.scale, v -> c.scale = (float) v));
        addRenderableWidget(new Slider(rx, y + 3 * s, 150, "Screen height", "%.0f%%", 0, 100, c.posY * 100, v -> c.posY = (float) (v / 100)));
        addRenderableWidget(new Slider(lx, y + 4 * s, 150, "Line spacing", "%.0f", 0, 20, c.lineSpacing, v -> c.lineSpacing = (int) Math.round(v)));
        addRenderableWidget(new Slider(rx, y + 4 * s, 150, "Sync offset", "%.0f ms", -2000, 2000, c.syncOffsetMs, v -> c.syncOffsetMs = (int) Math.round(v)));
        addRenderableWidget(cycle(lx, y + 5 * s, () -> c.colorMode = (c.colorMode + 1) % 3, () -> "Color mode: " + modes[c.colorMode]));
        addRenderableWidget(cycle(rx, y + 5 * s, () -> c.colorPreset = (c.colorPreset + 1) % Config.PRESETS.length, () -> "Color: " + Config.PRESET_NAMES[c.colorPreset]));
        addRenderableWidget(cycle(lx, y + 6 * s, () -> c.font = (c.font + 1) % 4, () -> "Font: " + fonts[c.font]));
        addRenderableWidget(cycle(rx, y + 6 * s, () -> c.motion = (c.motion + 1) % 2, () -> "Motion: " + motions[c.motion]));
        addRenderableWidget(cycle(lx, y + 7 * s, () -> c.lines = c.lines == 1 ? 3 : c.lines == 3 ? 5 : 1, () -> "Lines shown: " + c.lines));
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(rx, y + 7 * s, 150, 20).build());
    }

    @Override
    public void onClose() {
        Config.save();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
