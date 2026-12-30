package com.tara.bolchi;

import java.util.*;
import java.util.regex.*;

/**
 * "change Monday to Tuesday" / "Monday noy Tuesday" spoken after a message: the message with that
 * change, or null when it is ordinary dictation.
 */
public final class VoiceEdit {
    static final String X = "(.{1,30}?)",
            Y = "(.{1,40}?)",
            DO =
                    "(?: (?:koro|korun|kore dao|kore de|kore din|koro"
                        + " na|kor|likho|lekho|hobe|dao|please))?";
    static final Pattern[] P = {
        Pattern.compile(
                "^(?:please |no )?(?:change|correct|replace|swap) "
                        + X
                        + " (?:to|with) "
                        + Y
                        + "(?: please)?$"),
        Pattern.compile("^" + X + "(?: ?ta| ?er| ?r)? ja[iy]ga(?:y|te|i|ye)? " + Y + DO + "$"),
        Pattern.compile("^" + X + "(?: ?ta)? (?:noy|noi)[ ,]+" + Y + DO + "$"),
        Pattern.compile(
                "^" + X + "(?: ?ta)? na[ ,]+" + Y + " (?:hobe|koro|korun|likho|lekho|kore dao)$"),
        Pattern.compile("^(?:no,? not|it's not|its not) " + X + "[ ,]+(?:it's |but )?" + Y + "$"),
        Pattern.compile("^" + X + "(?: ?er| ?r)? bodole " + Y + DO + "$"),
        Pattern.compile("^" + X + "(?: ?ta)? change kore " + Y + DO + "$"),
        Pattern.compile(
                "^"
                        + X
                        + "(?: ?ta|ta ke| ?ke) "
                        + Y
                        + " (?:koro|korun|kore dao|kore de|kore din|kor|likho|lekho|banao)$")
    };
    static final Pattern
            DEL = Pattern.compile("^(?:please )?(?:delete|remove|erase) " + X + "(?: please)?$"),
            DEL2 =
                    Pattern.compile(
                            "^"
                                    + X
                                    + "(?: ?ta)? (?:delete|remove|baad|bad|muche)(?:"
                                    + " (?:koro|korun|kore dao|kore de|kore din|dao|din|de))$");
    static final Set<String> VERBISH =
            new HashSet<>(
                    Arrays.asList(
                            "delete remove erase cancel dile dao phone call mail message inform remind request include add cover reflect allow show bolo jiggesh thanks help send share confirm"
                                    .split(" ")));

    static String cap(String like, String s) {
        return !like.isEmpty() && Character.isUpperCase(like.charAt(0)) && !s.isEmpty()
                ? Character.toUpperCase(s.charAt(0)) + s.substring(1)
                : s;
    }

    static int[] where(String box, String x) {
        x = x.trim();
        if (x.isEmpty()) return null;
        Matcher m =
                Pattern.compile(
                                "(?<![\\p{L}\\p{N}])(?<!\\d[.,])" + Pattern.quote(x) + "(?![\\p{L}\\p{N}]|[.,]\\d)",
                                Pattern.CASE_INSENSITIVE)
                        .matcher(box);
        int[] r = null;
        while (m.find()) r = new int[] {m.start(), m.end()};
        if (r == null && x.matches("\\d{4,}")) {                     // "45000" said, 45,000 written
            m = Pattern.compile("(?<![\\d,])" + x.replaceAll("(?<=\\d)(?=\\d)", ",?") + "(?![\\d,]\\d|\\d)").matcher(box);
            while (m.find()) r = new int[] {m.start(), m.end()};
        }
        if (r != null) return r;
        if (x.length() >= 5 && x.indexOf(' ') < 0) {
            m = Pattern.compile("\\p{L}+").matcher(box);
            while (m.find())
                if (lev(m.group().toLowerCase(), x.toLowerCase()) <= 1)
                    r = new int[] {m.start(), m.end()};
        }
        if (r == null && x.length() >= 4 && x.indexOf(' ') < 0) {
            String q = sk(x);
            m = Pattern.compile("\\p{L}+").matcher(box);
            while (m.find())
                if (q.length() >= 3 && sk(m.group()).equals(q)) r = new int[] {m.start(), m.end()};
        }
        return r;
    }

    /** consonants only: "somor" and "Samar" are the same name said aloud */
    static String sk(String w) {
        return w.toLowerCase(Locale.ROOT)
                .replace("sh", "s")
                .replace("ph", "f")
                .replace("bh", "b")
                .replace("v", "b")
                .replace("w", "o")
                .replaceAll("[aeiouyh]", "")
                .replaceAll("(.)\\1+", "$1");
    }

    static int lev(String a, String b) {
        int[] p = new int[b.length() + 1];
        for (int j = 0; j < p.length; j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int q = p[0];
            p[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int t = p[j];
                p[j] =
                        Math.min(
                                Math.min(p[j] + 1, p[j - 1] + 1),
                                q + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                q = t;
            }
        }
        return p[b.length()];
    }

    /** 1 a number, 2 a weekday, 3 a month, 4 a day or time of day, 5 a name; 0 anything else */
    static int kind(String w) {
        String l = w.toLowerCase(Locale.ROOT).trim();
        if (l.matches(".*\\d.*")) return 1;
        String first = l.split(" ")[0];
        if (Remind.W.containsKey(first)) return 2;
        if (Remind.M.containsKey(first)) return 3;
        if (l.matches("(aaj|aj|ajke|kal|kalke|porshu|today|tomorrow|tonight|sokal|sokale|bikel|bikele|dupur|dupure|rat|rate|sondhe|sondhebela|morning|evening|afternoon|night)")) return 4;
        if (l.matches("(ek|dui|tin|char|panch|chhoy|choy|sat|aat|noy|dosh|egaro|baro|one|two|three|four|five|six|seven|eight|nine|ten)")) return 1;
        return !Words.contactNamesFor(l, 1).isEmpty() || Character.isUpperCase(w.trim().charAt(0)) && !Words.inDictionary(l) ? 5 : 0;
    }

    static String tidy(String s) {
        s = s.replaceAll(" {2,}", " ").replaceAll(" ([,.?!])", "$1").trim();
        return s;
    }

    public static String apply(String box, String said) {
        if (box == null || box.trim().isEmpty()) return null;
        String s = said.trim().replaceAll("[.?!]+$", ""), l = s.toLowerCase(Locale.ROOT);
        if (l.split(" ").length > 10) return null;
        for (int k = 0; k < 2; k++) {
            Matcher m = (k == 0 ? DEL : DEL2).matcher(l);
            if (!m.find()) continue;
            String x = m.group(1).replaceAll("^the (?:word )?", "").replaceAll(" ?ta$", "").trim();
            if (x.matches("(last|sesh|shesh)( er)? (word|kotha|shobdo)"))
                return tidy(box.trim().replaceAll("\\s*\\S+$", ""));
            if (x.matches("(last|sesh|shesh)( er)? (line|sentence)")) {
                String b = box.trim();
                int c =
                        Math.max(
                                b.lastIndexOf('\n'),
                                b.replaceAll("[.?!]+$", "").lastIndexOf(". ") + 1);
                for (char q : new char[] {'?', '!'})
                    c = Math.max(c, b.replaceAll("[.?!]+$", "").lastIndexOf(q + " ") + 1);
                return c <= 0 ? "" : b.substring(0, c).trim();
            }
            if (!m.group(1).startsWith("the word ") && !m.group(1).startsWith("word ")) continue;
            int[] w = where(box, x.replaceAll("^word ", ""));
            if (w == null) continue;
            boolean first = box.substring(0, w[0]).trim().isEmpty();
            String r = tidy(box.substring(0, w[0]) + box.substring(w[1]));
            return first ? cap("A", r) : r;
        }
        for (int i = 0; i < P.length; i++) {
            Matcher m = P[i].matcher(l);
            if (!m.find()) continue;
            String x = m.group(1).replaceAll("^the ", "").trim(), yl = m.group(2).trim();
            int at = l.lastIndexOf(yl);
            String y = s.substring(at, at + yl.length());
            if (yl.split(" ").length > 3
                    || x.split(" ").length > 3
                    || x.equals(yl)
                    || yl.matches("(a|an) .*|.*\\b(new|not|something|be)\\b.*")) continue;
            yl = yl.replaceAll("(?<=\\d) (ta|tay)$", "");
            y = y.substring(0, yl.length());
            x = x.replaceAll("(?<=\\d) (ta|tay)$", "");
            if (VERBISH.contains(yl.split(" ")[0])) continue;
            if (yl.matches(".*\\b\\w{2,}(bo|be|ben|chi|che|lam|chilo)\\b.*")) continue;
            int[] w = where(box, x);
            if (w == null && x.endsWith("er")) w = where(box, x.substring(0, x.length() - 2));
            if (w == null && x.endsWith("r")) w = where(box, x.substring(0, x.length() - 1));
            if (w == null && x.endsWith("ta")) w = where(box, x.substring(0, x.length() - 2));
            if (w == null) continue;
            // "report ta ready koro" is an ordinary sentence; "Monday ta Tuesday koro" is a change: both must be of one kind
            if (i == 7 || i == 3) {
                int kind = kind(box.substring(w[0], w[1]));
                if (kind == 0 || kind != kind(y)) continue;
            }
            if (y.matches("\\d{4,12}") && box.substring(w[0], w[1]).indexOf(',') > 0) y = Amounts.commas(Long.parseLong(y));
            return box.substring(0, w[0]) + cap(box.substring(w[0], w[1]), y) + box.substring(w[1]);
        }
        return null;
    }

    /** "Monday → Tuesday" for the chip */
    static String brief(String a, String b) {
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        int x = a.length(), y = b.length();
        while (x > i && y > i && a.charAt(x - 1) == b.charAt(y - 1)) {
            x--;
            y--;
        }
        while (i > 0 && a.charAt(i - 1) != ' ') i--;
        while (x < a.length() && a.charAt(x) != ' ') {
            x++;
            y++;
        }
        String o = a.substring(i, x).trim(), n = b.substring(i, Math.max(i, y)).trim();
        return n.isEmpty() ? "remove \u201C" + o + "\u201D" : o + " \u2192 " + n;
    }
}
