package com.tara.bolchi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks what the AI made of a spoken sentence before it goes into her text (Tara, 30 Dec: whole mixed sentences are corrected too, and her Bengali words stay as she said them).
 *
 * The AI's answer is laid beside what was said, word by word. Punctuation and capitals are always taken from the AI. A changed stretch of words is taken only when it is a correction of
 * ENGLISH: another form of the same word (go / went, meeting / meetings), small grammar words (a, the, is, to ...), the right spelling of a word written by sound, or words taken out because
 * she corrected or repeated herself. In every other stretch what she said is put back: a Bengali / Hindi word is never changed, translated, dropped or added, a number is never changed,
 * a "not" never comes or goes, and no new word is brought in. So an AI that answers, translates or rewrites can do no harm. Pure Java (needs Words), tested on a PC.
 */
final class SpeechGuard {
    private SpeechGuard() { }

    static final class Result {
        String text = "";        // what is written
        int taken;               // changed stretches taken from the AI
        int kept;                // changed stretches refused: her own words stand there
        boolean junk;            // the answer had next to nothing to do with what was said
        final List<String> back = new ArrayList<>();     // "what the AI wrote < what she said", for tests and the Bolchi app
    }

    private static Set<String> set(String s) { return new HashSet<>(Arrays.asList(s.split(" "))); }

    /** Words the AI may add, drop or swap to make English right. No negations and no question words: those change what is said. */
    private static final Set<String> SMALL = set("a an the is are am was were be been being do does did done doing has have had having will would shall should can could may might must "
            + "to of in on at for with from by into about as than that this these those it its i me my mine we us our you your he him his she her they them their there and or but so if "
            + "make makes made making get gets got take takes took go goes going gone went give gives gave some any much many more most very too also just well up out off over");
    private static final Set<String> NEG = set("not no never none nothing nobody nor without na nai nei noy nahi nahin mat cannot");
    private static final Set<String> FILL = set("um umm uh uhh uhm er erm hmm hm ah");
    /** English words that are just as often Bengali / Hindi ones in English letters ("take" = him, "or" = his, "to", "are" = and): beside a Bengali word they are Bengali. */
    private static final Set<String> BOTH = set("to take are or he she same main more made bar jam mane ache pore bole hole kore age par din dao sob kan dam nam mon gun rag dal man tar tore jan jar ban bon bone "
            + "pan pay pale name home some tale toke tome theke kane mama papa dada didi baba kaka ta ti te o e ei je ki ke na ne se tui tumi ami ache age gale male chile bhai kal aj aaj ar er dekhi din dine rate "
            + "sathe pathe hate mathe ghar char par bari gari ho hum tum the tha thi me mere so jab tab ab kab sab hi bhi par pal pas has hai lo do la gelo shob besh bhul chup are ore are kobe koto pete dik diye");

    private static final class Tok { String raw, w; boolean bn; }

    private static boolean isMark(char c) { return ".,!?;:\u0964\u2026\"()\u201C\u201D".indexOf(c) >= 0; }

    private static String norm(String s) {
        String t = s.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        int a = 0, b = t.length();
        while (a < b && !letter(t.charAt(a))) a++;
        while (b > a && !letter(t.charAt(b - 1))) b--;
        return t.substring(a, b);
    }

    private static boolean letter(char c) {
        int ty = Character.getType(c);
        return Character.isLetterOrDigit(c) || ty == Character.NON_SPACING_MARK || ty == Character.COMBINING_SPACING_MARK;
    }

    private static List<Tok> cut(String s) {
        List<Tok> out = new ArrayList<>();
        for (String r : s.trim().split("\\s+")) {
            if (r.isEmpty()) continue;
            Tok k = new Tok();
            k.raw = r;
            k.w = norm(r);
            if (k.w.isEmpty()) { if (!out.isEmpty()) out.get(out.size() - 1).raw += r; continue; }       // a mark standing alone belongs to the word before
            out.add(k);
        }
        // first the plain cases, then the words that are Bengali only in Bengali company
        int n = out.size();
        boolean[] sure = new boolean[n];
        for (int i = 0; i < n; i++) sure[i] = out.get(i).bn = surelyBengali(out.get(i).w);
        for (int pass = 0; pass < 2; pass++)
            for (int i = 0; i < n; i++) if (!out.get(i).bn && BOTH.contains(out.get(i).w) && (i > 0 && out.get(i - 1).bn || i + 1 < n && out.get(i + 1).bn)) out.get(i).bn = true;
        return out;
    }

    /** A Bengali / Hindi word (in its own letters or in English letters), whatever stands beside it. */
    static boolean surelyBengali(String w) {
        for (int i = 0; i < w.length(); i++) if (w.charAt(i) >= '\u0900' && w.charAt(i) <= '\u0DFF') return true;
        if (w.indexOf('\'') >= 0 || hasDigit(w)) return false;
        if (Words.inDictionary(w) && !SentenceFix.desiExtra(w)) return !BOTH.contains(w) && Words.inBanglish(w) && !Words.common(w);
        return SentenceFix.desiExtra(w) || Words.isDesi(w) || Words.inBanglish(w);
    }

    private static boolean hasDigit(String w) { for (int i = 0; i < w.length(); i++) if (Character.isDigit(w.charAt(i))) return true; return false; }

    private static boolean neg(String w) { return NEG.contains(w) || w.endsWith("n't") || w.matches("(do|does|did|is|are|was|were|ca|wo|would|could|should|have|has|had)nt"); }

    private static int negs(List<Tok> l, int a, int b) { int n = 0; for (int i = a; i < b; i++) if (neg(l.get(i).w)) n++; return n; }

    private static String glue(List<Tok> l, int a, int b) { StringBuilder s = new StringBuilder(); for (int i = a; i < b; i++) s.append(l.get(i).w.replaceAll("['\\-]", "")); return s.toString(); }

    /** Verbs whose forms do not look alike. */
    private static final String[] IRREGULAR = {"go goes went gone going", "buy buys bought buying", "bring brings brought bringing", "think thinks thought thinking", "teach teaches taught teaching",
            "catch catches caught catching", "see sees saw seen seeing", "eat eats ate eaten eating", "say says said saying", "tell tells told telling", "sell sells sold selling", "leave leaves left leaving",
            "feel feels felt feeling", "keep keeps kept keeping", "sleep sleeps slept sleeping", "meet meets met meeting", "lose loses lost losing", "pay pays paid paying", "hear hears heard hearing",
            "stand stands stood standing", "understand understands understood understanding", "write writes wrote written writing", "speak speaks spoke spoken speaking", "break breaks broke broken breaking",
            "choose chooses chose chosen choosing", "drive drives drove driven driving", "fly flies flew flown flying", "know knows knew known knowing", "grow grows grew grown growing", "throw throws threw thrown throwing",
            "come comes came coming", "become becomes became becoming", "run runs ran running", "begin begins began begun beginning", "sit sits sat sitting", "find finds found finding", "hold holds held holding",
            "send sends sent sending", "spend spends spent spending", "build builds built building", "lend lends lent lending", "fall falls fell fallen falling", "wear wears wore worn wearing", "win wins won winning",
            "good better best", "bad worse worst", "child children", "man men", "woman women", "person people", "foot feet", "tooth teeth", "life lives", "wife wives", "this these", "that those"};

    /** Another form of the same English word: meeting / meetings, reach / reached, go / went, study / studied. */
    static boolean sameWord(String a, String b) {
        if (a.equals(b)) return true;
        String pa = " " + a + " ", pb = " " + b + " ";
        for (String f : IRREGULAR) { String g = " " + f + " "; if (g.contains(pa) && g.contains(pb)) return true; }
        String x = stem(a), y = stem(b);
        if (x.length() < 3 || y.length() < 3) return false;
        return x.equals(y);
    }

    private static String stem(String w) {
        String s = w.replace("'s", "").replace("'", "");
        for (String e : new String[]{"ing", "ied", "ies", "ed", "es", "ly", "s"}) if (s.length() > e.length() + 2 && s.endsWith(e) && !s.endsWith("ss")) { s = s.substring(0, s.length() - e.length()); if (e.startsWith("ie")) s += "y"; break; }
        if (s.length() > 3 && s.charAt(s.length() - 1) == s.charAt(s.length() - 2) && "aeiou".indexOf(s.charAt(s.length() - 1)) < 0) s = s.substring(0, s.length() - 1);      // stopped -> stop
        if (s.length() > 3 && s.endsWith("e")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** How a word sounds, roughly: "apdeting" and "updating", "ophis" and "office", "miting" and "meeting" are alike. */
    private static String sound(String w) {
        String s = w.replaceAll("[^a-z]", "").replace("ph", "f").replace("ck", "k").replace("sh", "s").replace("sch", "s").replace("tion", "sn").replace("sion", "sn").replaceAll("c(?=[eiy])", "s")
                .replace("ch", "s").replace('c', 'k').replace('q', 'k').replace("x", "ks").replace('z', 's').replace("bh", "v").replace('w', 'v').replace("gh", "g").replace("j", "g").replace("th", "t").replace("dh", "d");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean vowel = "aeiouyh".indexOf(c) >= 0;
            if (vowel) { if (i == 0) b.append('a'); continue; }
            if (b.length() == 0 || b.charAt(b.length() - 1) != c) b.append(c);
        }
        return b.toString();
    }

    /** A word that is no English word, and the English word it was meant to be. */
    private static boolean spelling(String said, String out) {
        if (said.length() < 3 || out.length() < 2 || Words.inDictionary(said) || !Words.inDictionary(out) || hasDigit(said)) return false;
        String a = sound(said), b = sound(out);
        return a.length() >= 2 && a.equals(b) || a.length() >= 4 && b.length() >= 4 && near(a, b) || Words.knownSlip(said) && out.equalsIgnoreCase(Words.fix(said, false));
    }

    private static boolean script(String w) { for (int i = 0; i < w.length(); i++) if (w.charAt(i) >= '\u0900' && w.charAt(i) <= '\u0DFF') return true; return false; }

    /** An English word that still stood in Bengali / Hindi letters ("\u0986\u09AA\u09A1\u09C7\u099F\u09BF\u0982"), now in English letters. */
    private static boolean scriptEnglish(String said, String out) {
        if (SpokenEnglish.isBengali(said) || !Words.inDictionary(out)) return false;
        String l = HindiTranslit.toHinglish(Translit.toBanglish(said)).toLowerCase(Locale.ROOT).trim();
        return l.equals(out) || !surelyBengali(l) && spelling(l, out);
    }

    private static boolean near(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return false;
        int i = 0, j = a.length(), k = b.length();
        while (i < j && i < k && a.charAt(i) == b.charAt(i)) i++;
        while (j > i && k > i && a.charAt(j - 1) == b.charAt(k - 1)) { j--; k--; }
        return j - i <= 1 && k - i <= 1;
    }

    /** She corrected herself or stammered: words [a, b) of what she said may go. */
    private static boolean dropped(List<Tok> s, int a, int b) {
        StringBuilder t = new StringBuilder(" ");
        for (int i = a; i < b; i++) t.append(s.get(i).w).append(' ');
        String x = t.toString();
        if (b - a <= 9 && (x.contains(" sorry ") || x.contains(" no no ") || x.contains(" na na ") || x.contains(" no wait ") || x.contains(" i mean ") || x.contains(" scratch that ")
                || x.contains(" \u09B8\u09B0\u09BF ") || x.contains(" \u09A8\u09BE \u09A8\u09BE "))) return true;
        for (int i = a; i < b; i++) {
            String w = s.get(i).w;
            if (FILL.contains(w)) continue;
            boolean twice = false;
            int len = b - a;
            // the same words again right before or right after (one word up to the whole stretch)
            for (int n = 1; n <= len && !twice; n++) {
                if (i + n < s.size() && s.get(i + n).w.equals(w) && (n > 1 || !s.get(i).bn)) twice = same(s, i, i + n, n, a, b);
                if (!twice && i - n >= 0 && s.get(i - n).w.equals(w) && (n > 1 || !s.get(i).bn)) twice = same(s, i - n, i, n, a, b);
            }
            boolean broken = !s.get(i).bn && w.length() <= 3 && i + 1 < s.size() && s.get(i + 1).w.length() > w.length() && s.get(i + 1).w.startsWith(w) && !Words.common(w);
            if (!twice && !broken) return false;
        }
        return true;
    }

    /** True when the group of n words that holds position p (and its copy at q) is really said twice. */
    private static boolean same(List<Tok> s, int p, int q, int n, int a, int b) {
        for (int st = Math.max(0, p - n + 1); st <= p; st++) {
            boolean ok = st + 2 * n <= s.size() && q - p == n;
            for (int k = 0; k < n && ok; k++) ok = s.get(st + k).w.equals(s.get(st + n + k).w);
            if (ok) return true;
        }
        return false;
    }

    /** May the stretch [a1, a2) of what she said become [b1, b2) of the answer? */
    private static boolean fine(List<Tok> s, int a1, int a2, List<Tok> o, int b1, int b2) {
        if (a1 < a2 && b1 < b2 && glue(s, a1, a2).equals(glue(o, b1, b2))) return true;                     // only spaces, hyphens, apostrophes
        boolean drop = a1 < a2 && dropped(s, a1, a2);
        if (b1 == b2) return drop || smallOnly(s, a1, a2);
        if (!drop && negs(s, a1, a2) != negs(o, b1, b2)) return false;
        boolean[] used = new boolean[a2 - a1];
        for (int j = b1; j < b2; j++) {
            Tok t = o.get(j);
            boolean ok = false;
            for (int i = a1; i < a2 && !ok; i++) {
                if (used[i - a1]) continue;
                Tok u = s.get(i);
                if (u.w.equals(t.w)) ok = true;
                else if (!u.bn && !t.bn && !hasDigit(u.w) && !hasDigit(t.w)) ok = sameWord(u.w, t.w) || spelling(u.w, t.w);
                else if (u.bn && !t.bn && script(u.w)) ok = scriptEnglish(u.w, t.w);
                if (ok) used[i - a1] = true;
            }
            if (ok) continue;
            boolean small = SMALL.contains(t.w) && !surelyBengali(t.w) && j + 1 < o.size() && !o.get(j + 1).bn;       // "acho? The meeting": an English "the", though it stands beside a Bengali word
            if (t.bn && !small || hasDigit(t.w) || neg(t.w) && !(negs(s, a1, a2) > 0)) return false;
            if (!SMALL.contains(t.w) && !t.w.matches("(i|you|we|they|he|she|it|that|there|what|who|let)'(m|re|ve|ll|d|s)") && !neg(t.w)) return false;       // a new word she never said
        }
        if (drop) return true;
        for (int i = a1; i < a2; i++) {
            Tok u = s.get(i);
            if (used[i - a1] || FILL.contains(u.w)) continue;
            if (u.bn || hasDigit(u.w)) return false;
            if (!SMALL.contains(u.w) && !neg(u.w) && !u.w.matches("[a-z]+'[a-z]+")) return false;                 // a word she said is gone
        }
        return true;
    }

    private static boolean smallOnly(List<Tok> s, int a, int b) {
        for (int i = a; i < b; i++) { Tok u = s.get(i); if (FILL.contains(u.w)) continue; if (u.bn || neg(u.w) || hasDigit(u.w) || !SMALL.contains(u.w)) return false; }
        return true;
    }

    private static String endMarks(String raw) { int i = raw.length(); while (i > 0 && isMark(raw.charAt(i - 1))) i--; return raw.substring(i); }
    private static String noEndMarks(String raw) { int i = raw.length(); while (i > 0 && isMark(raw.charAt(i - 1))) i--; return raw.substring(0, i); }
    private static boolean closes(String raw) { String m = endMarks(raw); return m.indexOf('.') >= 0 || m.indexOf('?') >= 0 || m.indexOf('!') >= 0 || m.indexOf('\u0964') >= 0; }

    /** `said` = what was written while she spoke, `ai` = the AI's version of it. */
    static Result check(String said, String ai) {
        Result r = new Result();
        List<Tok> s = cut(said == null ? "" : said), o = cut(ai == null ? "" : ai);
        int n = s.size(), m = o.size();
        r.text = said == null ? "" : said.trim();
        if (n == 0 || m == 0 || (long) n * m > 400000L) { r.junk = true; return r; }
        // longest common run of words
        int[][] L = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) for (int j = m - 1; j >= 0; j--)
            L[i][j] = s.get(i).w.equals(o.get(j).w) ? L[i + 1][j + 1] + 1 : Math.max(L[i + 1][j], L[i][j + 1]);
        List<String> out = new ArrayList<>();
        int i = 0, j = 0, lost = 0;
        while (i < n || j < m) {
            if (i < n && j < m && s.get(i).w.equals(o.get(j).w)) { out.add(keep(s.get(i), o, j, out)); i++; j++; continue; }
            int a = i, b = j;
            while ((i < n || j < m) && !(i < n && j < m && s.get(i).w.equals(o.get(j).w))) {
                if (j >= m || i < n && L[i + 1][j] >= L[i][j + 1]) i++; else j++;
            }
            if (fine(s, a, i, o, b, j)) {
                r.taken++;
                for (int k = b; k < j; k++) out.add(k == b ? keep(null, o, k, out) : o.get(k).raw);
                continue;
            }
            r.kept++;
            lost += i - a;
            r.back.add(join(o, b, j) + " < " + join(s, a, i));
            if (a == i) {                                             // the AI put words in: only its marks stay
                if (b < j && !out.isEmpty()) { int x = out.size() - 1; String mk = endMarks(o.get(j - 1).raw); if (!mk.isEmpty() && endMarks(out.get(x)).isEmpty()) out.set(x, out.get(x) + mk); }
                continue;
            }
            boolean begins = out.isEmpty() || closes(out.get(out.size() - 1));
            for (int k = a; k < i; k++) {
                String w = s.get(k).raw;
                if (k == a && begins && !w.isEmpty() && w.charAt(0) >= 'a' && w.charAt(0) <= 'z') w = Character.toUpperCase(w.charAt(0)) + w.substring(1);
                if (k == i - 1 && b < j && endMarks(w).isEmpty()) w += endMarks(o.get(j - 1).raw);
                out.add(w);
            }
        }
        r.junk = 2 * L[0][0] < Math.min(n, 12) && lost > n / 2;
        if (r.junk) return r;
        StringBuilder t = new StringBuilder();
        for (String w : out) { if (t.length() > 0) t.append(' '); t.append(w); }
        r.text = t.toString();
        // her words went back into the last sentence: when they ask something, the AI's full stop is not right any more
        if (r.kept > 0 && r.text.endsWith(".")) {
            int from = r.text.length() - 1;
            while (from > 0 && !(closes(r.text.substring(from - 1, from)) && Character.isWhitespace(r.text.charAt(from)))) from--;
            String last = r.text.substring(from, r.text.length() - 1).trim();
            if ("?".equals(Spoken.markFor(last, SentenceFix.isTotalEnglish(last)))) r.text = r.text.substring(0, r.text.length() - 1) + "?";
        }
        return r;
    }

    /** Word j of the AI's text, with its marks. Its capital is put right when a refused stretch moved the beginning of the sentence. */
    private static String keep(Tok said, List<Tok> o, int j, List<String> out) {
        String w = o.get(j).raw;
        if (w.isEmpty()) return w;
        boolean aiBegins = j == 0 || closes(o.get(j - 1).raw), begins = out.isEmpty() || closes(out.get(out.size() - 1));
        char c = w.charAt(0);
        if (aiBegins && !begins && c >= 'A' && c <= 'Z' && !w.matches("I\\b.*") && !(said != null && Character.isUpperCase(said.raw.charAt(0)))) return Character.toLowerCase(c) + w.substring(1);
        if (begins && !aiBegins && c >= 'a' && c <= 'z') return Character.toUpperCase(c) + w.substring(1);
        return w;
    }

    private static String join(List<Tok> l, int a, int b) { StringBuilder t = new StringBuilder(); for (int i = a; i < b; i++) { if (t.length() > 0) t.append(' '); t.append(l.get(i).raw); } return t.toString(); }
}
