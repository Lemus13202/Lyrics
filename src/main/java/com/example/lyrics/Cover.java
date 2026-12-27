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
import java.util.concurrent.CompletableFuture;

/** Backup album cover: finds the song on Deezer (public API, no key) and downloads its cover image. */
public class Cover {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private static volatile long requestId = 0;

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static HttpRequest req(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                .header("User-Agent", "LyricsOverlayMod/1.0").GET().build();
    }

    private static String get(String url) throws Exception {
        HttpResponse<String> res = HTTP.send(req(url), HttpResponse.BodyHandlers.ofString());
        return res.statusCode() == 200 ? res.body() : null;
    }

    private static byte[] getBytes(String url) throws Exception {
        HttpResponse<byte[]> res = HTTP.send(req(url), HttpResponse.BodyHandlers.ofByteArray());
        return res.statusCode() == 200 ? res.body() : null;
    }

    public static void fetch(String title, String artist, long durMs) {
        final long id = ++requestId;
        final String key = title + "|" + artist;
        CompletableFuture.runAsync(() -> {
            try {
                String t = Lyrics.clean(title), a = Lyrics.clean(artist);
                String[] queries = { "artist:\"" + a + "\" track:\"" + t + "\"", t + " " + a };
                for (String q : queries) {
                    String body = get("https://api.deezer.com/search?q=" + enc(q));
                    if (body == null) continue;
                    JsonElement de = JsonParser.parseString(body).getAsJsonObject().get("data");
                    if (de == null || !de.isJsonArray()) continue;
                    JsonArray data = de.getAsJsonArray();
                    int tried = 0;
                    for (JsonElement e : data) {
                        if (tried >= 4) break;
                        JsonObject o = e.getAsJsonObject();
                        int dur = o.has("duration") ? o.get("duration").getAsInt() : 0;
                        if (durMs > 0 && dur > 0 && Math.abs(dur - durMs / 1000) > 6) continue;
                        tried++;
                        if (!o.has("album") || !o.get("album").isJsonObject()) continue;
                        JsonObject al = o.getAsJsonObject("album");
                        String url = null;
                        if (al.has("cover_big")) url = al.get("cover_big").getAsString();
                        else if (al.has("cover_medium")) url = al.get("cover_medium").getAsString();
                        if (url == null || url.isBlank()) continue;
                        byte[] img = getBytes(url);
                        if (img == null) continue;
                        if (id != requestId) return;
                        Media.coverFromWeb(key, img);
                        return;
                    }
                }
            } catch (Exception ignored) { }
        });
    }
}
