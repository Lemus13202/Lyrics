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

    public static Track track() { return track; }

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
            }
        } catch (Exception ignored) { }
    }
}
