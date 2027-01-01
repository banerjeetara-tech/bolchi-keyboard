package com.tara.bolchi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Where her taps really land, and what word they meant (version 168; Tara, 1 Jan: "Wrong letter comes"). Pure Java, nothing is stored but six numbers.
 */
final class Taps {
    private Taps() { }

    /**
     * How far one thumb lands beside the key it aims at. The place inside a key repeats from key to key, so a tap that slips over the edge looks as if it came from the other side:
     * a plain average of the places (versions 152 to 167) came out far too small, 4.5 dp for a real 7. Measured on a circle, the edge does not matter.
     */
    static final class Drift {
        double c, s;
        int n;

        /** place: where in the key the tap landed, -0.5 = left edge, 0 = middle, 0.5 = right edge. */
        void add(double place) {
            n++;
            double k = 1.0 / Math.min(n, 300), a = place * 2 * Math.PI;
            c += (Math.cos(a) - c) * k;
            s += (Math.sin(a) - s) * k;
        }

        /** In key widths, + = right of the middle. 0 while too few taps are known or they are spread all over the key (then the direction means nothing). */
        double off() { return n < 200 || Math.hypot(c, s) < 0.12 ? 0 : Math.atan2(s, c) / (2 * Math.PI); }

        @Override public String toString() { return String.format(Locale.US, "%.5f %.5f %d", c, s, n); }

        static Drift read(String t) {
            Drift d = new Drift();
            try {
                String[] a = t.trim().split(" ");
                double c = Double.parseDouble(a[0]), s = Double.parseDouble(a[1]);
                if (Math.hypot(c, s) <= 1.01) { d.c = c; d.s = s; d.n = Math.max(0, Integer.parseInt(a[2])); }
            } catch (RuntimeException e) { /* nothing measured yet */ }
            return d;
        }
    }

    /** What a tap could have meant beside the letter that was written: the other letters and how much less likely each is (natural logarithm, 0 = just as likely). */
    static final class Tap {
        final char letter;
        final char[] other;
        final double[] less;
        Tap(char letter, char[] other, double[] less) { this.letter = letter; this.other = other; this.less = less; }
    }

    interface Lexicon {
        /** How usual a word is, about the natural logarithm of its place in the list (0 = the most usual); above 90 = no word. */
        double rare(String w);
    }

    static final double NO_WORD = 99;

    /**
     * The word the taps meant, when the letters that were written make no word and other letters right beside the taps do. Null when there is no clear answer.
     * Only letters are exchanged that lie next to the finger; a word tapped in the middle of its keys is never touched, however strange it is: that is a spelling of hers.
     */
    static String read(String typed, List<Tap> taps, Lexicon lex, double need, double lead) {
        int n = typed.length();
        if (n < 2 || n > 16 || taps.size() != n) return null;
        List<Object[]> found = new ArrayList<>();
        char[] w = typed.toCharArray();
        walk(w, 0, 0, 0, n >= 7 ? 3 : n == 2 ? 1 : 2, taps, lex, found);
        Object[] best = null, next = null;
        for (Object[] f : found) {
            if (best == null || (Double) f[1] > (Double) best[1]) { next = best; best = f; }
            else if (next == null || (Double) f[1] > (Double) next[1]) next = f;
        }
        if (best == null || (Double) best[1] < need || next != null && (Double) best[1] - (Double) next[1] < lead) return null;
        return (String) best[0];
    }

    private static final double MOST = -4.2;      // further from the finger than this is no slip

    private static void walk(char[] w, int from, double sum, int changed, int most, List<Tap> taps, Lexicon lex, List<Object[]> found) {
        if (changed > 0) {
            String s = new String(w);
            double r = lex.rare(s);
            if (r < 90) found.add(new Object[]{s, sum - r});
        }
        if (changed == most) return;
        for (int i = from; i < w.length; i++) {
            Tap t = taps.get(i);
            if (t == null) continue;
            char was = w[i];
            for (int k = 0; k < t.other.length; k++) {
                if (sum + t.less[k] < MOST * (changed == 0 ? 1 : 1.5)) continue;
                w[i] = t.other[k];
                walk(w, i + 1, sum + t.less[k], changed + 1, most, taps, lex, found);
            }
            w[i] = was;
        }
    }
}
