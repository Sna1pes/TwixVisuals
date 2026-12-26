package com.twix.visuals;

import java.util.List;

public class TwixState {
public static List<Lyrics.LrcLine> lyrics = List.of();
public static String currentLine = "";
public static String nextLine = "";
public static long timerStart = 0;   // караоке-режим без музыки

public static double now() {
    if (MusicPlayer.playing) return MusicPlayer.elapsed();
    if (timerStart > 0) return (System.currentTimeMillis() - timerStart) / 1000.0;
    return -1;
}
}
