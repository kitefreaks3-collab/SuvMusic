package com.suvojeet.suvmusic.studio;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Small offline ranker. No network, models, or Android context required. */
public final class MixRules {
    private MixRules() {}
    private static final Pattern SPACE = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    private static final Pattern VIDEO = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final String[] THEMES = {
        "focus study padhai work coding calm ambient instrumental piano acoustic chill lofi",
        "gym workout energy energetic training running dance party edm beats cardio",
        "love romance romantic pyaar pyar ishq dil mohabbat sajna heart date",
        "sleep rain rainy baarish barish night midnight chill lofi relaxing soft slow",
        "sad heartbreak yaad dard judai emotional tears breakup broken",
        "road drive travel trip journey safar highway car roadtrip",
        "retro old classic evergreen vintage 90s 80s purane 1990s",
        "bhajan devotional aarti bhakti mantra spiritual",
        "wedding shaadi shadi mehndi sangeet baraat celebration"
    };
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
        "and","a","the","in","for","me","my","of","on","to","play","please","make","some",
        "songs","song","music","playlist","tracks","mix","with","ke","ka","ki","liye",
        "gaane","gane","bajao","wala","wale","karo","do","ek","mujhe","aur","create"));

    public static String key(String s) {
        return SPACE.matcher(Normalizer.normalize(s, Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT)).replaceAll(" ").trim().replace("lo fi", "lofi");
    }

    public static boolean validVideoId(String id) { return VIDEO.matcher(id).matches(); }

    public static final class Query {
        private final Set<String> exact = new HashSet<>(), related = new HashSet<>(), blocked = new HashSet<>();
        public Query(String text, String skip) {
            Collections.addAll(exact, key(text).split(" "));
            exact.remove("");
            exact.removeAll(STOP);
            for (String theme : THEMES) {
                List<String> group = Arrays.asList(theme.split(" "));
                if (!Collections.disjoint(exact, group)) related.addAll(group);
            }
            for (String part : skip.split("[,;\\n]")) {
                String normalized = key(part);
                if (!normalized.isEmpty()) blocked.add(" " + normalized + " ");
            }
        }

        /** -1 for hard exclusions, 0 for no matching terms, higher for stronger matches. */
        public int score(String metadata) {
            String clean = key(metadata);
            String padded = " " + clean + " ";
            for (String term : blocked) if (padded.contains(term)) return -1;
            if (exact.isEmpty()) return 1;
            int score = 0;
            for (String part : new HashSet<>(Arrays.asList(clean.split(" ")))) {
                if (exact.contains(part)) score += 8;
                else if (related.contains(part)) score++;
            }
            return score;
        }
    }

    public static int match(Collection<String> a, Collection<String> b) {
        Set<String> x = new HashSet<>(), y = new HashSet<>();
        for (String artist : a) x.add(key(artist));
        for (String artist : b) y.add(key(artist));
        x.remove(""); y.remove("");
        int total = x.size() + y.size();
        x.retainAll(y);
        return total == 0 ? 0 : Math.round(200f * x.size() / total);
    }

    public static <T> List<T> blend(List<T> a, List<T> b, int limit) {
        Set<T> both = new LinkedHashSet<>();
        for (int i = 0; i < Math.max(a.size(), b.size()) && both.size() < limit; i++) {
            if (i < a.size()) both.add(a.get(i));
            if (i < b.size() && both.size() < limit) both.add(b.get(i));
        }
        return new ArrayList<>(both);
    }

    /** No URI, cookie, file path, or user identifier travels with a mix. */
    private static String field(String s) {
        String clean = s.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]+", " ").trim();
        return clean.substring(0, Math.min(150, clean.length()));
    }
    public static String row(String artist, String title, String videoId) {
        return field(artist) + "\t" + field(title) + "\t" + (validVideoId(videoId) ? videoId : "-");
    }
    public static List<String[]> parse(String text) {
        List<String[]> rows = new ArrayList<>();
        if (text.length() > 24000) return rows;
        String[] lines = text.split("\\r?\\n", 52);
        if (!lines[0].trim().equals("SuvMix/1")) return rows;
        for (int i = 1; i < Math.min(51, lines.length); i++) {
            String[] columns = lines[i].split("\\t", -1);
            if (columns.length != 3) continue;
            String artist = field(columns[0]), song = field(columns[1]), id = columns[2].trim();
            if (song.isEmpty() || !(validVideoId(id) || id.equals("-"))) continue;
            rows.add(new String[]{artist, song, id});
        }
        return rows;
    }
    public static String clock(long positionMs) {
        long sec = Math.max(0L, positionMs) / 1000L;
        return String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
    }
}
