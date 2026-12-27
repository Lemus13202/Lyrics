package com.example.lyrics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Reads the current song from the Windows media session (Spotify app, YouTube in browser, etc.). */
public class Media {
    public record Track(String title, String artist, String app, long posMs, long durMs, boolean playing, long receivedNanos) {
        public long position(int offset) {
            long p = posMs + offset;
            if (playing) p += (System.nanoTime() - receivedNanos) / 1_000_000L;
            return Math.max(0, p);
        }
    }

    private static volatile Track track;
    private static volatile String lastKey = "";
    private static Process proc;

    /** Album art of the current song as a small square grid of colors (ART_N x ART_N), or null. */
    public static final int ART_N = 48;
    private static volatile int[] art;
    private static volatile String artNote = "";

    public static Track track() { return track; }
    public static int[] art() { return art; }
    /** Why there is no cover (shown in the menu card), or an empty string. */
    public static String artNote() { return artNote; }

    private static void decodeArt(String b64) {
        try { decodeBytes(java.util.Base64.getDecoder().decode(b64)); } catch (Exception ignored) { }
    }

    /** Cover found on the web instead of through Windows; only used when Windows gave none. */
    static void coverFromWeb(String key, byte[] bytes) {
        if (art != null || !key.equals(lastKey)) return;
        decodeBytes(bytes);
        if (art != null) artNote = "";
    }

    private static void decodeBytes(byte[] bytes) {
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            if (img == null) return;
            int n = ART_N, side = Math.min(img.getWidth(), img.getHeight());
            int ox = (img.getWidth() - side) / 2, oy = (img.getHeight() - side) / 2;
            int[] px = new int[n * n];
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    int x0 = ox + i * side / n, x1 = Math.max(x0 + 1, ox + (i + 1) * side / n);
                    int y0 = oy + j * side / n, y1 = Math.max(y0 + 1, oy + (j + 1) * side / n);
                    long r = 0, g = 0, b = 0;
                    int cnt = 0;
                    for (int y = y0; y < y1; y++) {
                        for (int x = x0; x < x1; x++) {
                            int c = img.getRGB(x, y);
                            r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255;
                            cnt++;
                        }
                    }
                    // drop the lowest bits so neighbouring cells with almost the same color merge into one rectangle
                    px[j * n + i] = 0xFF000000 | ((((int) (r / cnt)) & 0xF8) << 16) | ((((int) (g / cnt)) & 0xF8) << 8) | (((int) (b / cnt)) & 0xF8);
                }
            }
            art = px;
        } catch (Exception ignored) { }
    }

    public static void start() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        Thread t = new Thread(Media::run, "LyricsOverlay-Media");
        t.setDaemon(true);
        t.start();
    }

    private static void run() {
        try {
            Path script = Files.createTempFile("lyricsoverlay-media", ".ps1");
            try (InputStream in = Media.class.getResourceAsStream("/assets/lyricsoverlay/media.ps1")) {
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }
            script.toFile().deleteOnExit();
            proc = new ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString())
                    .redirectErrorStream(true).start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> { if (proc != null) proc.destroy(); }));
            try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) handle(line);
            }
        } catch (Exception ignored) { }
    }

    private static void handle(String line) {
        try {
            JsonObject o = JsonParser.parseString(line.trim()).getAsJsonObject();
            if (o.has("none")) { track = null; return; }
            String title = o.get("title").getAsString();
            String artist = o.get("artist").getAsString();
            String app = o.get("app").getAsString();
            long dur = o.get("dur").getAsLong();
            if (!app.toLowerCase().contains("spotify") && title.contains(" - ")) {   // YouTube style "Artist - Song"
                int i = title.indexOf(" - ");
                artist = title.substring(0, i);
                title = title.substring(i + 3);
            }
            Track t = new Track(title, artist, app, o.get("pos").getAsLong(), dur, o.get("playing").getAsBoolean(), System.nanoTime());
            track = t;
            String key = t.title() + "|" + t.artist();
            if (!key.equals(lastKey)) {
                lastKey = key;
                Lyrics.load(t.title(), t.artist(), dur);
                Bpm.lookup(t.title(), t.artist(), dur);
                art = null;
                artNote = "loading";
                Cover.fetch(t.title(), t.artist(), dur);
            }
            if (o.has("arterr")) artNote = o.get("arterr").getAsString();
            if (o.has("art")) { decodeArt(o.get("art").getAsString()); artNote = art == null ? "could not read the image" : ""; }
        } catch (Exception ignored) { }
    }
}
