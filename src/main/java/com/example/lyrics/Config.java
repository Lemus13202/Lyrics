package com.example.lyrics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    public boolean enabled = true;
    public float scale = 1.2f;
    public float posY = 0.80f;          // 0..1 of screen height
    public int lineSpacing = 4;
    public int colorMode = 1;           // 0 static, 1 rainbow, 2 pulse
    public int colorPreset = 0;
    public int font = 0;                // 0 default, 1 uniform, 2 alt, 3 illager
    public int motion = 1;              // 0 still, 1 floating
    public int lines = 3;               // 1, 3, 5
    public boolean showTitle = true;
    public int syncOffsetMs = 0;
    public int placement = 1;           // 0 screen, 1 sky fixed, 2 sky follows you
    public float skyPitch = -30f;       // degrees; negative = above the horizon
    public float skyDistance = 10f;     // bigger = farther = smaller text

    public static final String[] PRESET_NAMES = {"White", "Green", "Cyan", "Pink", "Gold", "Red"};
    public static final int[] PRESETS = {0xFFFFFF, 0x55FF55, 0x55FFFF, 0xFF77CC, 0xFFD700, 0xFF5555};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config INSTANCE = new Config();
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("lyricsoverlay.json"); }

    public static Config get() { return INSTANCE; }

    public static void load() {
        try {
            if (Files.exists(path())) {
                Config c = GSON.fromJson(Files.readString(path()), Config.class);
                if (c != null) INSTANCE = c;
            } else save();
        } catch (Exception ignored) { }
    }

    public static void save() {
        try { Files.writeString(path(), GSON.toJson(INSTANCE)); } catch (Exception ignored) { }
    }
}
