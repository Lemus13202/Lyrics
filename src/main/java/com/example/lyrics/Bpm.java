package com.example.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Looks up a song's tempo (Deezer's public API, no key needed) and lines the beat up using the lyric timings. */
public class Bpm {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static volatile long requestId = 0;

    /** Tempo found for the current song, or 0 if none. */
    public static volatile float found = 0f;
    /** True once the beat has been lined up (automatically or by Tap tempo) for the current song. */
    public static volatile boolean aligned = false;

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static String get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                .header("User-Agent", "LyricsOverlayMod/1.0").GET().build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        return res.statusCode() == 200 ? res.body() : null;
    }

    public static void lookup(String title, String artist, long durMs) {
        final long id = ++requestId;
        found = 0f;
        aligned = false;
        if (!Config.get().autoBpm) return;
        CompletableFuture.runAsync(() -> {
            try {
                String t = Lyrics.clean(title), a = Lyrics.clean(artist);
                String[] queries = { "artist:\"" + a + "\" track:\"" + t + "\"", t + " " + a };
                double bpm = 0;
                for (String q : queries) {
                    String body = get("https://api.deezer.com/search?q=" + enc(q));
                    if (body == null) continue;
                    JsonElement de = JsonParser.parseString(body).getAsJsonObject().get("data");
                    if (de == null || !de.isJsonArray()) continue;
                    JsonArray data = de.getAsJsonArray();
                    int tried = 0;
                    for (JsonElement e : data) {
                        if (tried >= 3) break;
                        JsonObject o = e.getAsJsonObject();
                        int dur = o.has("duration") ? o.get("duration").getAsInt() : 0;
                        if (durMs > 0 && dur > 0 && Math.abs(dur - durMs / 1000) > 4) continue;
                        tried++;
                        String tb = get("https://api.deezer.com/track/" + o.get("id").getAsLong());
                        if (tb == null) continue;
                        JsonObject tr = JsonParser.parseString(tb).getAsJsonObject();
                        if (tr.has("bpm") && !tr.get("bpm").isJsonNull()) bpm = tr.get("bpm").getAsDouble();
                        if (bpm > 0) break;
                    }
                    if (bpm > 0) break;
                }
                if (id != requestId || bpm <= 0) return;
                found = (float) bpm;
                if (Config.get().autoBpm) Config.get().bpm = (float) bpm;
            } catch (Exception ignored) { }
        });
    }

    /**
     * Lyric lines usually start on a beat, so find the point in the beat cycle where most lines start
     * and treat that as the beat. Falls back to the start of the song if the lines don't agree.
     */
    public static void align(List<Lyrics.Line> lines, Config c) {
        aligned = true;
        double period = 60000.0 / Math.max(30.0, c.bpm);
        double sx = 0, sy = 0;
        int n = 0;
        for (Lyrics.Line l : lines) {
            if (l.text().isBlank()) continue;
            double ang = 2 * Math.PI * ((l.timeMs() % period) / period);
            sx += Math.cos(ang);
            sy += Math.sin(ang);
            n++;
        }
        if (n < 4 || Math.hypot(sx, sy) / n < 0.25) { c.beatOffsetMs = 0; return; }
        double ang = Math.atan2(sy, sx);
        if (ang < 0) ang += 2 * Math.PI;
        c.beatOffsetMs = (int) Math.round(ang / (2 * Math.PI) * period);
    }
}
