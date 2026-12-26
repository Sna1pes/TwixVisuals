package com.twix.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Lyrics {
public record LrcLine(double time, String text) {}
public record Track(String artist, String title, String synced) {}

private static final HttpClient HTTP = HttpClient.newHttpClient();
private static final Pattern TIME = Pattern.compile("\\[(\\d+):(\\d+)(?:\\.(\\d+))?](.*)");

public static List<Track> search(String query) throws Exception {
    String url = "https://lrclib.net/api/search?q=" +
            URLEncoder.encode(query, StandardCharsets.UTF_8);
    HttpRequest req = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", "TwixVisuals/1.0 (https://github.com/)").build();
    String body = HTTP.send(req, HttpResponse.BodyHandlers.ofString()).body();
    List<Track> out = new ArrayList<>();
    JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
    for (int i = 0; i < Math.min(10, arr.size()); i++) {
        JsonObject o = arr.get(i).getAsJsonObject();
        out.add(new Track(
                o.get("artistName").getAsString(),
                o.get("trackName").getAsString(),
                o.has("syncedLyrics") && !o.get("syncedLyrics").isJsonNull()
                        ? o.get("syncedLyrics").getAsString() : ""));
    }
    return out;
}

public static List<LrcLine> parse(String synced) {
    List<LrcLine> lines = new ArrayList<>();
    for (String raw : synced.split("\n")) {
        Matcher m = TIME.matcher(raw);
        if (m.find()) {
            double t = Integer.parseInt(m.group(1)) * 60
                    + Integer.parseInt(m.group(2))
                    + (m.group(3) != null ? Integer.parseInt(m.group(3)) / 100.0 : 0);
            String text = m.group(4).trim();
            if (!text.isEmpty()) lines.add(new LrcLine(t, text));
        }
    }
    lines.sort(Comparator.comparingDouble(LrcLine::time));
    return lines;
}

public static void tick() {
    double t = TwixState.now();
    if (t < 0 || TwixState.lyrics.isEmpty()) return;
    String cur = "", next = "";
    for (int i = 0; i < TwixState.lyrics.size(); i++) {
        LrcLine l = TwixState.lyrics.get(i);
        if (l.time() <= t) {
            cur = l.text();
            next = i + 1 < TwixState.lyrics.size()
                    ? TwixState.lyrics.get(i + 1).text() : "";
        } else break;
    }
    TwixState.currentLine = cur;
    TwixState.nextLine = next;
}
}
