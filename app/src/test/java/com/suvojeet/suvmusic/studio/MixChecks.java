package com.suvojeet.suvmusic.studio;

import java.util.Arrays;
import java.util.Collections;

public class MixChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError();
    }
    public static void main(String[] args) {
        MixRules.Query q = new MixRules.Query("Padhai ke liye LO-FI gaane", "Metal, DJ Remix");
        check(q.score("Piano beats") > 0);
        check(q.score("Lo fi beats") > q.score("Acoustic guitar"));
        check(q.score("Hindi DJ remix Lo-Fi") == -1);
        check(q.score("K-Pop") == 0);
        check(new MixRules.Query("प्यार", "").score("प्यार") > 0);
        check(new MixRules.Query("","pop").score("Popular") == 1);
        check(MixRules.match(Arrays.asList("A","A","B"), Arrays.asList("a","C")) == 50);
        check(MixRules.match(Collections.emptyList(), Collections.emptyList()) == 0);
        check(MixRules.blend(Arrays.asList(1,2,3,4), Arrays.asList(2,5), 4).equals(Arrays.asList(1,2,5,3)));
        String mix = "SuvMix/1\n" + MixRules.row("A\tB","曲\nC","file:///secret") + "\n" +
            MixRules.row("A","B","abcDEF_234-");
        check(!mix.contains("file:"));
        check(MixRules.parse(mix).size() == 2);
        check(MixRules.parse("SuvMix/1\nA\tB\thttps://example.org").isEmpty());
        check(MixRules.parse("no header\nA\tB\t-").isEmpty());
        check(MixRules.parse("SuvMix/1\n" + String.join("", Collections.nCopies(80,"a\tb\t-\n"))).size() == 50);
        check(MixRules.clock(62999L).equals("1:02"));
        check(MixRules.clock(-1L).equals("0:00"));
        System.out.println("16 mix, exchange and timestamp checks passed");
    }
}
