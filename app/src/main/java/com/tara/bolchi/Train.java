package com.tara.bolchi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Bolchi learns how you speak": she reads short lines aloud, and where the phone's listener writes something else for a marked word ("perol" for payroll), that is put right from then on.
 * The listener itself cannot be taught. A word that is also a real word ("kal" for call) is never changed: that would spoil the sentences where she means it. Pure Java.
 */
final class Train {
    private Train() { }

    /** The marked words are the ones looked at; the Bengali around them only makes it her usual way of speaking. */
    static final String[] LINES = {
            "ami kal {payroll} er {file} ta pathabo", "{salary} {register} ta ekbar {check} kore nio", "{gratuity} ar {provident fund} alada kore dekhao", "ei mash er {provision} ta ektu beshi", "{increment} {letter} gulo ready ache",
            "{appraisal} er {deadline} kobe", "{attendance} {report} ta {update} korte hobe", "{leave} {encashment} er {amount} koto", "{reimbursement} er {bill} ta {upload} koro", "{variance} ta keno eto beshi",
            "{compensation} ar {benefits} niye {meeting} ache", "{insurance} {policy} ta {renew} korte hobe", "{recruitment} er {budget} {approve} hoyeche", "{resignation} ta {accept} kora hoyeche", "{notice period} koto din er",
            "{Excel} {sheet} ta {share} kore dao", "{formula} ta thik koro", "{presentation} ta {management} ke dekhabo", "{auditor} kal {office} e asbe", "{statutory} {compliance} er {data} lagbe",
            "{bonus} er {calculation} ta abar dekho", "{bank} {transfer} hoye geche", "{invoice} {number} ta pathao", "{vendor} er {payment} {pending} ache", "{approval} er jonno {mail} korechi",
            "ami {traffic} e atke achi", "{car} niye bari jabo", "{doctor} er {appointment} niyechi", "{medicine} gulo {order} koro", "{school} er {function} e jabo",
            "{electricity} {bill} ta diyechi", "{gas} {cylinder} {book} korte hobe", "{weekend} e {plan} ki", "{ticket} {confirm} hoyeche", "{hotel} {booking} ta {cancel} koro",
            "{birthday} {party} te asbe to", "{direct} amake {call} koro", "{urgent} kaj ache", "{internet} khub {slow}", "{password} ta {change} koro",
    };

    static final class Fix {
        final String heard, right;
        final boolean safe;             // false: what was heard is a word of its own, it is only shown
        Fix(String heard, String right, boolean safe) { this.heard = heard; this.right = right; this.safe = safe; }
    }

    interface Known { boolean word(String w); }

    static String plain(String line) { return line.replace("{", "").replace("}", ""); }

    static int marked(String line) { int n = 0; for (int i = 0; i < line.length(); i++) if (line.charAt(i) == '{') n++; return n; }

    /** What was heard instead of the marked words; nothing for a word that came out right, or when the whole line was heard quite differently (she said something else). */
    static List<Fix> compare(String line, String heard, Known known) {
        List<Fix> out = new ArrayList<>();
        List<String> want = new ArrayList<>();                  // a marked phrase is one piece
        List<Boolean> mark = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\{([^}]+)\\}|\\S+").matcher(line);
        while (m.find()) { want.add(m.group(1) != null ? m.group(1) : m.group()); mark.add(m.group(1) != null); }
        String[] got = heard.trim().isEmpty() ? new String[0] : heard.trim().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]+", " ").trim().split("\\s+");
        int n = want.size(), k = got.length;
        if (k == 0) return out;
        double[][] cost = new double[n + 1][k + 1];
        int[][] took = new int[n + 1][k + 1];                   // how many heard words stand for this piece; -1 = a heard word too many
        for (int i = 0; i <= n; i++) for (int j = 0; j <= k; j++) {
            if (i == 0 && j == 0) continue;
            double best = 1e9;
            int t = 0;
            if (i > 0) { double c = cost[i - 1][j] + 0.7; if (c < best) { best = c; t = 0; } }
            if (j > 0) { double c = cost[i][j - 1] + 0.7; if (c < best) { best = c; t = -1; } }
            for (int x = 1; i > 0 && x <= 4 && x <= j; x++) { double c = cost[i - 1][j - x] + far(want.get(i - 1), join(got, j - x, j, "")) + (x - 1) * 0.05; if (c < best) { best = c; t = x; } }
            cost[i][j] = best;
            took[i][j] = t;
        }
        if (cost[n][k] > 0.62 * n) return out;
        for (int i = n, j = k; i > 0; ) {
            int t = took[i][j];
            if (t == -1) { j--; continue; }
            if (t > 0 && mark.get(i - 1)) {
                String w = want.get(i - 1), h = stem(join(got, j - t, j, " "), w);
                if (!h.equalsIgnoreCase(w)) {
                    double d = far(w, h.replace(" ", ""));
                    if (d < 0.65) out.add(0, new Fix(h, w, safe(h, w, known)));
                }
            }
            j -= Math.max(0, t);
            i--;
        }
        return out;
    }

    private static final String[] ENDS = {"gulo", "der", "er", "ta", "te", "ke", "r", "e"};

    /** "daktarer" for "doctor er": the ending is no part of the word that was misheard. */
    private static String stem(String h, String w) {
        if (h.equalsIgnoreCase(w)) return h;
        double best = far(w, h.replace(" ", ""));
        String r = h;
        for (String e : ENDS) {
            if (!h.endsWith(e) || h.length() - e.length() < 3) continue;
            String s = h.substring(0, h.length() - e.length()).trim();
            double d = far(w, s.replace(" ", ""));
            if (d < best - (r.equals(h) ? 0.1 : 0)) { best = d; r = s; }
        }
        return r;
    }

    /** Bengali words the word list lacks and an English word can be misheard as. */
    private static final java.util.Set<String> REAL = new java.util.HashSet<>(java.util.Arrays.asList("kola kolar kolate mela melar khela khelar bela belar mala chela kela tala tola thela paka phata pata kata kaka kalo bhalo dola dala gola gala nola nala cheke seke".split(" ")));

    private static boolean safe(String h, String w, Known known) {
        if (h.length() < 4 || h.matches(".*\\d.*") || h.startsWith(w.toLowerCase(Locale.ROOT))) return false;
        if (REAL.contains(h)) return false;
        String[] p = h.split(" ");
        if (p.length == 1) return !known.word(h);
        if (h.replace(" ", "").equalsIgnoreCase(w.replace(" ", ""))) return true;          // "pay roll"
        for (String x : p) if (x.length() > 1 && !known.word(x)) return true;               // "pe rol": at least one piece is no word
        return false;
    }

    private static String join(String[] a, int from, int to, String by) { StringBuilder b = new StringBuilder(); for (int i = from; i < to; i++) b.append(b.length() > 0 ? by : "").append(a[i]); return b.toString(); }

    /** 0 = the same, 1 = nothing in common; by letters and by sound, whichever is nearer. */
    static double far(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT).replace(" ", ""), y = b.toLowerCase(Locale.ROOT);
        String sx = WhomTo.sounds(x), sy = WhomTo.sounds(y);
        double l = steps(x, y) / (double) Math.max(1, Math.max(x.length(), y.length()));
        double s = sx.isEmpty() || sy.isEmpty() ? 1 : steps(sx, sy) / (double) Math.max(sx.length(), sy.length());
        return Math.min(1, Math.min(l, 0.1 + s * 0.9));
    }

    private static int steps(String a, String b) {
        int[] p = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int was = p[0];
            p[0] = i;
            for (int j = 1; j <= b.length(); j++) { int up = p[j]; p[j] = Math.min(Math.min(p[j] + 1, p[j - 1] + 1), was + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1)); was = up; }
        }
        return p[b.length()];
    }

    // ---------- what she kept, used on every spoken sentence ----------
    private static volatile Map<String, String> fixes = new LinkedHashMap<>();
    private static volatile boolean loaded;

    static boolean loaded() { return loaded; }
    static Map<String, String> all() { return new LinkedHashMap<>(fixes); }

    static void load(String saved) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String l : saved.split("\n")) { int e = l.indexOf('='); if (e > 0 && e < l.length() - 1) m.put(l.substring(0, e), l.substring(e + 1)); }
        fixes = m;
        loaded = true;
    }

    static String save(Map<String, String> m) { StringBuilder b = new StringBuilder(); for (Map.Entry<String, String> e : m.entrySet()) b.append(e.getKey()).append('=').append(e.getValue()).append('\n'); return b.toString(); }

    static String apply(String text) {
        Map<String, String> m = fixes;
        if (m.isEmpty() || text == null || text.isEmpty()) return text;
        String[] t = text.split(" ", -1);
        StringBuilder b = new StringBuilder();
        boolean any = false;
        for (int i = 0; i < t.length; ) {
            int n = 0;
            String r = null;
            for (int x = Math.min(4, t.length - i); x > 0 && r == null; x--) {
                StringBuilder k = new StringBuilder();
                boolean whole = true;
                for (int j = i; j < i + x; j++) {
                    String w = t[j];
                    if (j > i && !w.isEmpty() && !Character.isLetterOrDigit(w.charAt(0)) || j < i + x - 1 && !w.isEmpty() && !Character.isLetterOrDigit(w.charAt(w.length() - 1))) { whole = false; break; }   // a mark between them
                    k.append(j > i ? " " : "").append(bare(w));
                }
                if (whole) { r = m.get(k.toString()); n = x; }
                if (whole && r == null) for (String e : ENDS) {                       // "perole", "daktarer": the ending is written on its own
                    int c = k.length() - e.length();
                    if (c < 4 || !k.toString().endsWith(e) || x == 1 && (REAL.contains(k.toString()) || Words.ready && Words.known(k.toString()))) continue;
                    String y = m.get(k.substring(0, c));
                    if (y != null) { r = y + " " + e; break; }
                }
            }
            if (i > 0) b.append(' ');
            if (r == null) { b.append(t[i++]); continue; }
            String first = t[i], last = t[i + n - 1];
            int from = 0, to = last.length();
            while (from < first.length() && !Character.isLetterOrDigit(first.charAt(from))) from++;
            while (to > 0 && !Character.isLetterOrDigit(last.charAt(to - 1))) to--;
            boolean big = from < first.length() && Character.isUpperCase(first.charAt(from));
            b.append(first, 0, from).append(big ? Character.toUpperCase(r.charAt(0)) + r.substring(1) : r).append(last, to, last.length());
            any = true;
            i += n;
        }
        return any ? b.toString() : text;
    }

    private static String bare(String w) { return w.toLowerCase(Locale.ROOT).replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", ""); }

    /** Written the way Speak on the Bangla tab writes it: Bengali in English letters, English words in English. */
    static String letters(String heard) { return HindiTranslit.toHinglish(Translit.toBanglish(heard)).trim(); }
}
