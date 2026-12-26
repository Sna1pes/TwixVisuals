package com.twix.visuals;

import javazoom.jl.player.Player;

import java.io.BufferedInputStream;
import java.net.URI;

public class MusicPlayer {
private static volatile Player player;
private static volatile long startMs;
public static volatile boolean playing = false;
public static volatile String nowPlaying = "";

public static void play(String url, String title) {
    stop();
    nowPlaying = title;
    TwixState.timerStart = 0; // синхронизация идёт от плеера
    new Thread(() -> {
        try (BufferedInputStream in = new BufferedInputStream(
                URI.create(url).toURL().openStream(), 1 << 16)) {
            Player p = new Player(in);
            player = p;
            startMs = System.currentTimeMillis();
            playing = true;
            p.play();
        } catch (Exception ignored) {}
        playing = false;
    }, "TwixMusic").start();
}

public static void stop() {
    Player p = player;
    if (p != null) {
        player = null;
        p.close();
    }
    playing = false;
    nowPlaying = "";
}

public static double elapsed() {
    return playing ? (System.currentTimeMillis() - startMs) / 1000.0 : -1;
}
}
