package com.tara.bolchi;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * English words the Bengali speech engine wrote in Bengali letters ("ডাইরেক্ট", "ক্লিয়ার", "কেস"): gives the English word back.
 *
 * assets/spoken.txt (made by tools/spoken/, sorted by its first column, UTF-8 bytes) holds three kinds of lines:
 *   "dairekt direct"   the SOUND KEY of a Bengali spelling and the English word that sounds so (see key());
 *   "=k.rp corp"       the same for the strict key, only where it means another word than the loose one;
 *   "দাইরেক্ট direct"   one exact Bengali spelling;
 *   "ওটার ?"            unsure: this list says nothing about it;
 *   "কাজ"              no English word: a real Bengali word that merely sounds like one. It is never changed.
 * Made from the CMU Pronouncing Dictionary (BSD) and the wordfreq word lists (CC BY-SA 4.0), checked against the Dakshina lexicon (CC BY-SA 4.0).
 */
public final class SpokenEnglish {
    private SpokenEnglish() {}

    private static volatile byte[] data;
    private static volatile int[] at;          // where each line starts

    public static boolean ready() { return at != null; }

    public static void load(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(1 << 21);
        byte[] buf = new byte[1 << 16];
        try { for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n); } finally { in.close(); }
        byte[] d = b.toByteArray();
        int lines = 0;
        for (byte c : d) if (c == '\n') lines++;
        int[] a = new int[lines];
        int k = 0, from = 0;
        for (int i = 0; i < d.length; i++) if (d[i] == '\n') { a[k++] = from; from = i + 1; }
        data = d;
        at = a;
    }

    /** The second column of the line with this first column: null = no such line, "" = a line without a second column. */
    private static String find(String first) {
        int[] a = at;
        byte[] d = data;
        if (a == null) return null;
        byte[] w = first.getBytes(StandardCharsets.UTF_8);
        int lo = 0, hi = a.length - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1, p = a[mid], i = 0, cmp;
            while (true) {
                int c = d[p + i] & 255;
                boolean end = c == ' ' || c == '\n';
                if (i == w.length) { cmp = end ? 0 : -1; break; }
                if (end) { cmp = 1; break; }
                cmp = (w[i] & 255) - c;
                if (cmp != 0) break;
                i++;
            }
            if (cmp < 0) hi = mid - 1;
            else if (cmp > 0) lo = mid + 1;
            else {
                int s = p + w.length, e = s;
                while (d[e] != '\n') e++;
                return e == s ? "" : new String(d, s + 1, e - s - 1, StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static final String CONS_BN = "কখগঘঙচছজযঝঞটঠডঢণতৎথদধনপফবভমরলশষসহ\u09DC\u09DDং", CONS_KEY = "kKgGNcCjjJntTdDnqqQxXnpfbvmrlSSshRRN";
    private static final String VOW = "ইঈউঊএওআঐঔঋ", SIGN = "িীুূেোাৈৌৃ";
    private static final String[] SOUND = {"i", "i", "u", "u", "e", "o", "a", "oi", "ou", "ri"};
    private static final char HAS = '\u09CD', YY = '\u09DF';

    static String norm(String s) {
        return s.replace("\u09A1\u09BC", "\u09DC").replace("\u09A2\u09BC", "\u09DD").replace("\u09AF\u09BC", "\u09DF").replace("\u09C7\u09BE", "\u09CB").replace("\u09C7\u09D7", "\u09CC")
                .replaceAll("[\u200B-\u200D\uFEFF]", "");
    }

    /**
     * How a Bengali spelling sounds, so that ডাইরেক্ট, ডায়রেক্ট and ডাইরেকট are one word. '.' = the unwritten vowel between two letters that are not joined.
     * The same rules as canon.py in tools/spoken: change both together. Null when the word holds something else than Bengali letters.
     */
    static String key(String w) {
        StringBuilder out = new StringBuilder();
        int n = w.length(), i = 0;
        boolean bare = false;                 // the letter before is a consonant without a written vowel
        while (i < n) {
            char c = w.charAt(i);
            char c1 = i + 1 < n ? w.charAt(i + 1) : 0, c2 = i + 2 < n ? w.charAt(i + 2) : 0;
            boolean firstO = out.length() == 1 && out.charAt(0) == 'O';
            int v;
            if (c == 'ঁ' || c == 'ঃ') { i++; continue; }
            if ((c == 'অ' || c == 'এ') && c1 == HAS && c2 == 'য') {        // অ্যা, এ্যা
                out.append('A');
                i += 3;
                if (i < n && w.charAt(i) == 'া') i++;
                bare = false;
            } else if (c == 'অ') {
                if (out.length() == 0) out.append('O');
                i++;
                bare = true;
            } else if ((v = VOW.indexOf(c)) >= 0) {
                if (bare && out.length() > 0 && !(out.charAt(out.length() - 1) == 'O')) out.append('.');
                out.append(SOUND[v]);
                i++;
                bare = false;
            } else if ((v = SIGN.indexOf(c)) >= 0) {
                out.append(SOUND[v]);
                i++;
                bare = false;
            } else if (c == HAS) {
                if (c1 == 'য') {
                    i += 2;
                    if (i >= n) { out.append('A'); i++; }
                    else if (w.charAt(i) == 'া') { out.append('A'); i++; }
                    else if (SIGN.indexOf(w.charAt(i)) >= 0) out.append('i');
                    else out.append('A');
                    bare = false;
                } else i++;
            } else if (c == YY) {
                boolean vowelNext = c1 != 0 && SIGN.indexOf(c1) >= 0 || c1 == HAS && c2 == 'য';
                if (vowelNext) {
                    int l = out.length() - 1;
                    if (l >= 0 && out.charAt(l) == 'o' && !bare) out.setCharAt(l, 'u');          // ওয়া, োয়া: the English w
                    else if (bare && !firstO && l >= 0) out.append(".y");
                    else if (bare || l < 0) out.append('y');
                } else out.append(!bare ? "i" : firstO ? "y" : ".y");
                i++;
                bare = false;
            } else if ((v = CONS_BN.indexOf(c)) >= 0) {
                char k = CONS_KEY.charAt(v);
                boolean joined = i > 0 && w.charAt(i - 1) == HAS;
                int l = out.length() - 1;
                if (!(joined && l >= 0 && out.charAt(l) == k)) {
                    if (bare && !joined && k != 'N' && l >= 0 && out.charAt(l) != 'O') out.append('.');
                    out.append(k);
                }
                i++;
                bare = true;
            } else return null;
        }
        return out.toString();
    }

    /** The key without the marks for unwritten vowels (a mark before a vowel stays: "বই" is not "বি"). */
    static String loose(String k) {
        StringBuilder b = new StringBuilder(k.length());
        for (int i = 0; i < k.length(); i++) {
            if (k.charAt(i) == '.' && (i + 1 >= k.length() || "aeiouAy".indexOf(k.charAt(i + 1)) < 0)) continue;
            b.append(k.charAt(i));
        }
        return b.toString();
    }

    /** One of the letters English words bring along (ট ড ফ ্যা শন ক্স). */
    private static boolean tell(String w) {
        return w.indexOf('ট') >= 0 || w.indexOf('ড') >= 0 || w.indexOf('ফ') >= 0 || w.contains("\u09CDযা") || w.endsWith("শন") || w.contains("ক্স");
    }

    private static int soundLength(String w) { String k = key(w); return k == null ? 0 : loose(k).length(); }

    /** The English word for one Bengali spelling without any ending; null when it is a Bengali word or unknown. */
    private static String exact(String w, boolean stem) {
        String own = find(w);
        if (own != null) return own.isEmpty() || own.equals("?") || stem && soundLength(w) < 3 ? null : own;       // "হবে" is not "hub" + ে
        String k = key(w);
        if (k == null) return null;
        String l = loose(k);
        if (l.length() < (stem ? 3 : 2)) return null;
        // a spelling that is in no list: only when it looks English or is long enough not to be a Bengali word by chance, and never a Bengali verb form
        if (!tell(w) && l.length() < 5) return null;
        for (String v : VERB) if (w.endsWith(v)) return null;
        String e = find("=" + k);
        return e != null ? e : find(l);
    }
    private static final String[] VERB = {"লেন", "বেন", "তেন", "ছেন", "লাম", "ছিল"};

    /** Bengali endings on English words ("অফিসের", "ফাইলগুলো"): the ending, in Banglish, in Bengali letters. The shortest first, so the English word is as long as it can be. */
    private static final String[][] ENDS = {
            {"ে", "e", "এ"}, {"ের", "er", "এর"}, {"র", "r", "র"}, {"কে", "ke", "কে"}, {"তে", "te", "তে"}, {"েরা", "era", "রা"}, {"রা", "ra", "রা"}, {"দের", "der", "দের"},
            {"য়ে", "e", "এ"}, {"য়ের", "er", "এর"}, {"এ", "e", "এ"}, {"এর", "er", "এর"}, {"য়", "y", "য়"},
            {"টা", "ta", "টা"}, {"টি", "ti", "টি"}, {"টার", "tar", "টার"}, {"টির", "tir", "টির"}, {"টায়", "tay", "টায়"}, {"টাতে", "tate", "টাতে"}, {"টিতে", "tite", "টিতে"},
            {"টাকে", "take", "টাকে"}, {"টিকে", "tike", "টিকে"}, {"দেরকে", "derke", "দেরকে"},
            {"গুলো", "gulo", "গুলো"}, {"গুলি", "guli", "গুলি"}, {"গুলোর", "gulor", "গুলোর"}, {"গুলির", "gulir", "গুলির"}, {"গুলোতে", "gulote", "গুলোতে"}, {"গুলোকে", "guloke", "গুলোকে"}};
    static { for (String[] e : ENDS) { e[0] = norm(e[0]); e[2] = norm(e[2]); } }

    /** True for a real Bengali word that merely sounds like an English one: it is never matched by sound. */
    public static boolean isBengali(String word) { String own = word == null ? null : find(norm(word)); return own != null && own.isEmpty(); }

    /**
     * What a Bengali-letter word is in English: {word} or {word, ending in Banglish, ending in Bengali letters}; null = leave it as it is.
     */
    public static String[] of(String word) {
        if (at == null || word == null || word.length() < 2 || word.length() > 40) return null;
        String w = norm(word);
        String own = find(w);
        if (own != null) return own.isEmpty() || own.equals("?") ? null : new String[]{own};      // a Bengali word is never taken apart either
        String e = exact(w, false);
        if (e != null) return new String[]{e};
        for (int pass = 0; pass < 2; pass++) {
            String base = w, em = "", emB = "";
            if (pass == 1) {
                char c = w.charAt(w.length() - 1);
                if (c != 'ই' && c != 'ও') return null;
                base = w.substring(0, w.length() - 1);
                em = c == 'ই' ? "i" : "o";
                emB = String.valueOf(c);
                String s = base.length() > 1 ? exact(base, true) : null;
                if (s != null) return new String[]{s, em, emB};
            }
            for (String[] end : ENDS) {
                if (base.length() <= end[0].length() + 1 || !base.endsWith(end[0])) continue;
                String stem = base.substring(0, base.length() - end[0].length());
                char last = stem.charAt(stem.length() - 1);
                if (last == HAS || end[0].charAt(0) == YY && last != 'ং' && !(end[0].length() == 1 && last == 'া')) continue;      // "মিটিংয়ে", "ইন্ডিয়ায়"
                String s = exact(stem, true);
                if (s != null) return new String[]{s, end[1] + em, end[2] + emB};
            }
        }
        return null;
    }

    private static final Pattern BN = Pattern.compile("[\u0980-\u09E3\u09F0-\u09FE\u200B-\u200D]+");

    /** Bengali text with its English words written in English letters; every Bengali word stays in Bengali letters. */
    public static String mixed(String text) {
        if (text == null || at == null) return text;
        Matcher m = BN.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String w = m.group();
            String[] e = Translit.english(w, text, m.start(), m.end());
            String r = e == null ? w : e.length == 1 ? e[0] : e[0] + "-" + e[2];
            m.appendReplacement(out, Matcher.quoteReplacement(r));
        }
        m.appendTail(out);
        return out.toString();
    }
}
