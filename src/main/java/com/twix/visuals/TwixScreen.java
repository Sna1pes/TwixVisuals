package com.twix.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class TwixScreen extends Screen {
private static final HttpClient HTTP = HttpClient.newHttpClient();
// Получи бесплатный client_id на developer.jamendo.com и вставь сюда:
private static final String JAMENDO_ID = "ВСТАВЬ_СВОЙ_CLIENT_ID";

private TextFieldWidget searchBox;
private int tab = 0; // 0 — текст, 1 — музыка
private final List<String> lyricRows = new ArrayList<>();
private final List<Lyrics.Track> lyricTracks = new ArrayList<>();
private final List<String> musicRows = new ArrayList<>();
private final List<String[]> musicTracks = new ArrayList<>(); // {название, ссылка, длительность}
private volatile boolean loading = false;

public TwixScreen() {
    super(Text.literal("TwixVisuals"));
}

@Override
protected void init() {
    searchBox = new TextFieldWidget(textRenderer, width / 2 - 110, 40, 160, 20, Text.literal("Поиск"));
    searchBox.setMaxLength(64);
    addSelectableChild(searchBox);
    setFocused(searchBox);
    addDrawableChild(ButtonWidget.builder(Text.literal("Найти"), b -> search())
            .dimensions(width / 2 + 55, 40, 55, 20).build());
    addDrawableChild(ButtonWidget.builder(Text.literal("Текст"), b -> tab = 0)
            .dimensions(width / 2 - 110, 66, 70, 20).build());
    addDrawableChild(ButtonWidget.builder(Text.literal("Музыка"), b -> tab = 1)
            .dimensions(width / 2 - 36, 66, 70, 20).build());
    addDrawableChild(ButtonWidget.builder(Text.literal("Стоп"), b -> {
        MusicPlayer.stop();
        TwixState.currentLine = "";
        TwixState.nextLine = "";
        TwixState.lyrics = List.of();
        TwixState.timerStart = 0;
    }).dimensions(width / 2 + 38, 66, 72, 20).build());
    addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
            .dimensions(width / 2 - 110, height - 28, 220, 20).build());
}

private void search() {
    String q = searchBox.getText().trim();
    if (q.isEmpty() || loading) return;
    loading = true;
    boolean lyricsTab = tab == 0;
    new Thread(() -> {
        try {
            if (lyricsTab) {
                List<Lyrics.Track> found = Lyrics.search(q);
                lyricTracks.clear();
                lyricRows.clear();
                for (Lyrics.Track t : found) {
                    lyricTracks.add(t);
                    lyricRows.add(t.artist() + " — " + t.title());
                }
            } else {
                String url = "https://api.jamendo.com/v3.0/tracks/?client_id=" + JAMENDO_ID
                        + "&format=json&limit=10&search=" + URLEncoder.encode(q, StandardCharsets.UTF_8);
                String body = HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(),
                        HttpResponse.BodyHandlers.ofString()).body();
                JsonArray arr = JsonParser.parseString(body).getAsJsonArray().get(0)
                        .getAsJsonObject().getAsJsonArray("results");
                musicTracks.clear();
                musicRows.clear();
                for (JsonElement e : arr) {
                    JsonObject o = e.getAsJsonObject();
                    String name = o.get("artist_name").getAsString() + " — " + o.get("name").getAsString();
                    musicTracks.add(new String[]{
                            name,
                            o.get("audio").getAsString(),
                            o.get("duration").getAsString()});
                    musicRows.add(name);
                }
            }
        } catch (Exception ignored) {}
        loading = false;
    }, "TwixSearch").start();
}

private void pick(int index) {
    if (tab == 0 && index < lyricTracks.size()) {
        Lyrics.Track t = lyricTracks.get(index);
        if (!t.synced().isEmpty()) {
            TwixState.lyrics = Lyrics.parse(t.synced());
            MusicPlayer.stop();
            TwixState.timerStart = System.currentTimeMillis(); // караоке по таймеру
        }
    } else if (tab == 1 && index < musicTracks.size()) {
        String[] m = musicTracks.get(index);
        String[] parts = m[0].split(" — ", 2);
        final String artist = parts[0];
        final String title = parts.length > 1 ? parts[1] : m[0];
        new Thread(() -> {
            try { // синхронный текст под этот трек, по длительности
                String url = "https://lrclib.net/api/get?artist_name="
                        + URLEncoder.encode(artist, StandardCharsets.UTF_8)
                        + "&track_name=" + URLEncoder.encode(title, StandardCharsets.UTF_8)
                        + "&album_name=&duration=" + m[2];
                String body = HTTP.send(HttpRequest.newBuilder(URI.create(url))
                        .header("User-Agent", "TwixVisuals/1.0").build(),
                        HttpResponse.BodyHandlers.ofString()).body();
                JsonObject o = JsonParser.parseString(body).getAsJsonObject();
                if (o.has("syncedLyrics") && !o.get("syncedLyrics").isJsonNull()) {
                    TwixState.lyrics = Lyrics.parse(o.get("syncedLyrics").getAsString());
                    TwixState.timerStart = 0;
                }
            } catch (Exception ignored) {}
        }, "TwixLyrics").start();
        MusicPlayer.play(m[1], m[0]);
    }
}

@Override
public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
    renderBackground(ctx, mouseX, mouseY, delta);
    ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("TwixVisuals"), width / 2, 20, 0x8F6FE0);
    searchBox.render(ctx, mouseX, mouseY, delta);
    List<String> rows = tab == 0 ? lyricRows : musicRows;
    for (int i = 0; i < Math.min(8, rows.size()); i++) {
        int y = 95 + i * 17;
        boolean hover = mouseX >= width / 2 - 110 && mouseX <= width / 2 + 110
                && mouseY >= y && mouseY <= y + 16;
        if (hover) ctx.fill(width / 2 - 110, y, width / 2 + 110, y + 16, 0x508F6FE0);
        ctx.drawTextWithShadow(textRenderer, Text.literal(rows.get(i)), width / 2 - 104, y + 4, 0xFFFFFF);
    }
    if (loading) {
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Ищу..."), width / 2, height / 2, 0x60FFFFFF);
    }
    if (!MusicPlayer.nowPlaying.isEmpty()) {
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("▶ " + MusicPlayer.nowPlaying), width / 2, height - 45, 0xFFD700);
    }
    super.render(ctx, mouseX, mouseY, delta);
}

@Override
public boolean mouseClicked(double mouseX, double mouseY, int button) {
    List<String> rows = tab == 0 ? lyricRows : musicRows;
    for (int i = 0; i < Math.min(8, rows.size()); i++) {
        int y = 95 + i * 17;
        if (mouseX >= width / 2 - 110 && mouseX <= width / 2 + 110
                && mouseY >= y && mouseY <= y + 16) {
            pick(i);
            return true;
        }
    }
    return super.mouseClicked(mouseX, mouseY, button);
}

@Override
public void close() {
    if (client != null) client.setScreen(null);
}

@Override
public boolean shouldPause() {
    return false;
}
}
