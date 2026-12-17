package com.hfrc.ottnavigator.uhdextreme.epg;

import java.util.Arrays;
import java.util.Objects;

public final class GuidePolicyTest {
    private static int runs;
    private static void check(Object expected, Object observed) {
        if (!Objects.equals(expected, observed)) throw new AssertionError("case " + runs);
        runs++;
    }
    public static void main(String[] args) {
        GuidePolicy.Index index = new GuidePolicy.Index();
        index.add("sport", Arrays.asList("Canal Fútbol 4K", "Fútbol HDR"));
        index.add("news", Arrays.asList("Noticias HD"));
        check("sport", index.resolve("sport", "news", "Noticias"));
        check("sport", index.resolve("  SpOrt ", "news", "Noticias"));
        check("news", index.resolve("absent", "news", "Fútbol"));
        check("sport", index.resolve(null, "", "Futbol SD"));
        check(null, index.resolve("", "", "No data"));
        index.add("SPORT", Arrays.asList("Fútbol"));
        check(null, index.resolve("SpOrT", "", "Futbol SD"));
        check("SPORT", index.resolve("SPORT", "news", "Noticias"));
        GuidePolicy.Playlist playlist = new GuidePolicy.Playlist();
        playlist.add("Canal Uno", "a", "/live/example/456.ts");
        playlist.add("Uno", "b", "/live/example/789.m3u8");
        playlist.add("Canal Dos", "c", "/series/example/456.mp4");
        check("a", playlist.lookup(456, "Dos"));
        check("b", playlist.lookup(789, "Uno"));
        check(null, playlist.lookup(123, "Uno"));
        check(null, playlist.lookup(123, "Dos"));
        check("XMLTV", GuidePolicy.source(true, true, true));
        check("metadata.php", GuidePolicy.source(false, true, true));
        check("get_short_epg", GuidePolicy.source(false, false, true));
        check("", GuidePolicy.source(false, false, false));
        check(21600L, GuidePolicy.next(100, 100, true));
        check(900L, GuidePolicy.next(100, 100, false));
        check(1L, GuidePolicy.next(999, 100, false));
        check(0L, GuidePolicy.next(1000, 100, false));
        check(0L, GuidePolicy.next(21700, 100, true));
        check(0L, GuidePolicy.next(99, 100, true));
        check(0L, GuidePolicy.next(99, 0, true));
        check(false,GuidePolicy.due(9,0,false));
        check(false,GuidePolicy.due(9,10,false));
        check(true,GuidePolicy.due(10,10,false));
        check(true,GuidePolicy.due(100,10,false));
        check(false,GuidePolicy.due(100,10,true));
        System.out.println("GuidePolicyTest PASS " + runs);
    }
}
