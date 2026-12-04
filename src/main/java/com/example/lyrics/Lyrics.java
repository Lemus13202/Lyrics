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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fetches time-synced lyrics from the free LRCLIB service and parses them. */
public class Lyrics {
    public record Line(long timeMs, String text) { }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final Pattern STAMP = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)]");
    private static volatile List<Line> lines = List.of();
    private static volatile String status = "";
    private static volatile long requestId = 0;

    public static List<Line> lines() { return lines; }
    public static String status() { return status; }

    private static String clean(String s) {
        return s.replaceAll("(?i)\\s*[(\\[][^)\\]]*(official|lyrics?|video|audio|visualizer|hd|4k|mv)[^)\\]]*[)\\]]", "")
                .replaceAll("(?i)\\s*-\\s*topic$", "").trim();
    }

    private static final Pattern STARRED = Pattern.compile("\\p{L}\\*+\\p{L}|\\p{L}\\*{2,}");

    private static boolean censored(String lyrics) { return STARRED.matcher(lyrics).find(); }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static String get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                .header("User-Agent", "LyricsOverlayMod/1.0").GET().build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        return res.statusCode() == 200 ? res.body() : null;
    }

    public static void load(String title, String artist, long durMs) {
        final long id = ++requestId;
        lines = List.of();
        status = "Searching lyrics...";
        CompletableFuture.runAsync(() -> {
            try {
                String t = clean(title), a = clean(artist);
                String synced = null;
                String body = get("https://lrclib.net/api/get?track_name=" + enc(t) + "&artist_name=" + enc(a)
                        + (durMs > 0 ? "&duration=" + (durMs / 1000) : ""));
                if (body != null) synced = syncedOf(JsonParser.parseString(body));
                // Some community-submitted lyrics have words starred out (f**k). If so, look for another version.
                if (synced == null || censored(synced)) {
                    body = get("https://lrclib.net/api/search?track_name=" + enc(t) + "&artist_name=" + enc(a));
                    if (body != null) {
                        JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
                        for (JsonElement e : arr) {
                            String cand = syncedOf(e);
                            if (cand == null) continue;
                            if (!censored(cand)) { synced = cand; break; }
                            if (synced == null) synced = cand;
                        }
                    }
                }
                if (id != requestId) return;
                if (synced == null) { status = "No synced lyrics found"; return; }
                lines = parse(synced);
                status = lines.isEmpty() ? "No synced lyrics found" : "";
            } catch (Exception e) {
                if (id == requestId) status = "Lyrics unavailable";
            }
        });
    }

    private static String syncedOf(JsonElement e) {
        if (!e.isJsonObject()) return null;
        JsonObject o = e.getAsJsonObject();
        if (!o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) return null;
        String s = o.get("syncedLyrics").getAsString();
        return s.isBlank() ? null : s;
    }

    static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher m = STAMP.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find()) {
                times.add((long) (Long.parseLong(m.group(1)) * 60_000 + Double.parseDouble(m.group(2)) * 1000));
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = raw.substring(end).trim();
            for (long t : times) out.add(new Line(t, text));
        }
        out.sort((x, y) -> Long.compare(x.timeMs(), y.timeMs()));
        return out;
    }
}
