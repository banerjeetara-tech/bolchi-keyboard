package com.tara.bolchi;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;

/** Bengali meanings of office and harder English words (assets/meanings.txt, written by hand for Tara, 30 Dec). On the phone, no internet. */
final class Meaning {
    private Meaning() { }

    private static volatile HashMap<String, String> all;

    static boolean ready() { return all != null; }

    static void load(InputStream in) throws Exception {
        HashMap<String, String> m = new HashMap<>(1600);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String l;
            while ((l = r.readLine()) != null) { int i = l.indexOf('='); if (i > 0) m.put(l.substring(0, i), l.substring(i + 1)); }
        }
        all = m;
    }

    /** {the word as it stands in the list, its meaning}, or null. "allocated", "provisions", "complying" find their base word. */
    static String[] of(String word) {
        HashMap<String, String> m = all;
        if (m == null || word == null) return null;
        String w = word.toLowerCase(Locale.ROOT).replaceAll("'s$", "");
        String[] tries = {w, cut(w, "s", ""), cut(w, "es", ""), cut(w, "ies", "y"), cut(w, "d", ""), cut(w, "ed", ""), cut(w, "ied", "y"), cut(w, "ing", ""), cut(w, "ing", "e"), twice(w, "ed"), twice(w, "ing"), cut(w, "ly", "")};
        for (String t : tries) if (t != null && m.containsKey(t)) return new String[]{t, m.get(t)};
        return null;
    }

    private static String cut(String w, String end, String put) { return w.endsWith(end) && w.length() - end.length() >= 3 ? w.substring(0, w.length() - end.length()) + put : null; }

    /** "submitted" -> "submit" */
    private static String twice(String w, String end) {
        String b = cut(w, end, "");
        return b != null && b.length() > 3 && b.charAt(b.length() - 1) == b.charAt(b.length() - 2) ? b.substring(0, b.length() - 1) : null;
    }
}
