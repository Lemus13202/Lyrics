package com.example.lyrics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    public int cfgVersion;              // 0 = saved by an older version
    public java.util.LinkedHashMap<String, String> profiles = new java.util.LinkedHashMap<>();   // saved looks
    public java.util.LinkedHashMap<String, Integer> songOffsets = new java.util.LinkedHashMap<>();   // timing fix per song

    // --- general ---
    public boolean enabled = true;
    public boolean showTitle = true;
    public boolean hidePaused = true;   // hide the lyrics a moment after the song is paused
    public boolean dots = true;         // show pulsing dots during instrumental parts
    public boolean fadeIn = true;       // each new line fades in
    public int placement = 1;           // 0 screen, 1 sky fixed, 2 sky follows you

    // --- layout ---
    public float posX = 0.50f;          // screen mode: 0..1 of screen width (0 = left edge)
    public float posY = 0.80f;          // screen mode: 0..1 of screen height
    public int align = 0;               // text alignment: 0 center, 1 left, 2 right
    public float skyPitch = -30f;       // sky mode: degrees, negative = above the horizon
    public float skyYaw = 0f;           // sky mode: degrees left/right of where it was placed
    public float skyDistance = 10f;     // bigger = farther = smaller text
    public int lines = 3;               // odd number of lyric lines shown (1, 3, 5, 7, 9)
    public int lineSpacing = 4;

    // --- lyric style / top bar ---
    public int style = 1;               // 0 classic lines, 1 wave (words scattered and tilted)
    public boolean showPill = true;     // the bar at the top of the screen
    public int pillY = 8;               // distance from the top of the screen
    public int pillWidth = 300;
    public float pillScale = 1.0f;
    public int highlight = 0;           // index into HIGHLIGHTS; HIGHLIGHTS.length means custom
    public int highlightCustom = 0xB57BFF;
    public int barColor = 0;            // index into BAR_COLORS
    public boolean uppercase = true;
    public boolean bold = true;
    public boolean dimUpcoming = true;  // words not sung yet are dimmer
    public int waveWidth = 200;         // how wide a row of wave words can get

    // --- text ---
    public int font = 0;                // 0 default, 1 uniform, 2 alt, 3 illager
    public float scale = 1.2f;          // overall text size
    public float currentScale = 1.0f;   // multiplier for the line being sung
    public float otherScale = 0.8f;     // multiplier for the other lines
    public float titleScale = 0.75f;    // multiplier for the song title
    public boolean shadow = true;
    public int opacity = 100;           // percent

    // --- color ---
    public int colorMode = 1;           // 0 static, 1 rainbow, 2 pulse, 3 gradient
    public int color2 = 3;              // gradient mode: second color (index into PRESETS)
    public int colorPreset = 0;         // index into PRESETS; PRESETS.length means "Custom"
    public int customColor = 0xFF8800;  // used when colorPreset is "Custom"
    public int titleColorMode = 0;      // 0 same as lyrics, 1 white
    public float rainbowSpeed = 4f;     // seconds for one full rainbow cycle
    public float pulseSpeed = 1f;       // multiplier

    // --- motion ---
    public int motion = 1;              // 0 still, 1 floating
    public float motionAmount = 1f;     // multiplier
    public float motionSpeed = 1f;      // multiplier
    public boolean autoBpm = true;      // look up the tempo and line up the beat by itself
    public float bpm = 120f;            // beat-synced motions (Bounce, Beat) follow this tempo
    public int beatOffsetMs = 0;        // set by Tap tempo so the beat lines up with the song
    public int beatNudgeMs = 0;         // manual fine-tune
    public float followSpeed = 0.03f;   // how fast "follows you" mode drifts
    public boolean followPitch = true;  // sky modes: lyrics follow you when you look up/down

    // --- sync ---
    public int syncOffsetMs = 0;

    public static final String[] PRESET_NAMES = {"White", "Green", "Cyan", "Pink", "Gold", "Red",
            "Orange", "Purple", "Blue", "Lime", "Teal", "Magenta", "Sky", "Peach", "Mint", "Silver"};
    public static final int[] PRESETS = {0xFFFFFF, 0x55FF55, 0x55FFFF, 0xFF77CC, 0xFFD700, 0xFF5555,
            0xFF9933, 0xB57BFF, 0x5588FF, 0xBBFF33, 0x33CCAA, 0xFF33FF, 0x88CCFF, 0xFFB38A, 0x99FFCC, 0xCCCCCC};

    public static final String[] HIGHLIGHT_NAMES = {"Purple", "Cyan", "Pink", "Gold", "Green", "White",
            "Orange", "Blue", "Red", "Lime", "Teal", "Magenta"};
    public static final int[] HIGHLIGHTS = {0xB57BFF, 0x55FFFF, 0xFF77CC, 0xFFD700, 0x55FF55, 0xFFFFFF,
            0xFF9933, 0x5588FF, 0xFF5555, 0xBBFF33, 0x33CCAA, 0xFF33FF};

    public static final String[] BAR_NAMES = {"Dark", "Black", "Purple", "Navy", "Wine", "Forest", "Gray"};
    public static final int[] BAR_COLORS = {0x14101C, 0x000000, 0x2A1A4F, 0x10224A, 0x4A1020, 0x12361F, 0x3A3A3A};

    /** Color of the word being sung; an index past the presets means the custom color. */
    public static int hl(Config c) {
        if (c.highlight < 0 || c.highlight >= HIGHLIGHTS.length) return c.highlightCustom & 0xFFFFFF;
        return HIGHLIGHTS[c.highlight];
    }

    public static int barRgb(Config c) { return BAR_COLORS[Math.floorMod(c.barColor, BAR_COLORS.length)]; }

    public static int base(Config c) {
        if (c.colorPreset < 0 || c.colorPreset >= PRESETS.length) return c.customColor & 0xFFFFFF;
        return PRESETS[c.colorPreset];
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config INSTANCE = new Config();
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("lyricsoverlay.json"); }

    public static Config get() { return INSTANCE; }

    /** Saves the current look as a profile ("Profile 1", "Profile 2", ...). */
    public static void saveProfile() {
        Config copy = GSON.fromJson(GSON.toJson(INSTANCE), Config.class);
        copy.profiles = null;
        copy.songOffsets = null;
        String name = "Profile " + (INSTANCE.profiles.size() + 1);
        while (INSTANCE.profiles.containsKey(name)) name += "+";
        INSTANCE.profiles.put(name, GSON.toJson(copy));
        save();
    }

    public static void loadProfile(String name) {
        String js = INSTANCE.profiles.get(name);
        if (js == null) return;
        Config p = GSON.fromJson(js, Config.class);
        if (p == null) return;
        p.profiles = INSTANCE.profiles;
        p.songOffsets = INSTANCE.songOffsets;
        p.cfgVersion = 2;
        INSTANCE = p;
        save();
    }

    public static String songKey(Media.Track t) { return t.title() + "|" + t.artist(); }

    /** Timing fix for this song in ms (positive = lyrics earlier), set with the [ and ] keys. */
    public static int songOffset(Media.Track t) {
        if (t == null) return 0;
        Integer v = INSTANCE.songOffsets.get(songKey(t));
        return v == null ? 0 : v;
    }

    public static int nudgeSong(Media.Track t, int delta) {
        int v = Math.max(-5000, Math.min(5000, songOffset(t) + delta));
        if (v == 0) INSTANCE.songOffsets.remove(songKey(t));
        else INSTANCE.songOffsets.put(songKey(t), v);
        save();
        return v;
    }

    public static void clearSongFix(Media.Track t) {
        if (t != null) INSTANCE.songOffsets.remove(songKey(t));
        save();
    }

    public static void clearAllSongFixes() {
        INSTANCE.songOffsets.clear();
        save();
    }

    public static void deleteProfile(String name) {
        INSTANCE.profiles.remove(name);
        save();
    }

    public static void reset() { INSTANCE = new Config(); INSTANCE.cfgVersion = 2; save(); }

    public static void load() {
        try {
            if (Files.exists(path())) {
                Config c = GSON.fromJson(Files.readString(path()), Config.class);
                if (c != null) {
                    INSTANCE = c;
                    if (c.cfgVersion < 2) {
                        // older saves used index 6 for "Custom"; the preset list grew, so move it to the new slot
                        if (c.colorPreset == 6) c.colorPreset = PRESETS.length;
                        c.cfgVersion = 2;
                        save();
                    }
                }
            } else { INSTANCE.cfgVersion = 2; save(); }
        } catch (Exception ignored) { }
    }

    public static void save() {
        try { Files.writeString(path(), GSON.toJson(INSTANCE)); } catch (Exception ignored) { }
    }
}
