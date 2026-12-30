package com.tara.bolchi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "mone rakho Rina didi anniversary 14 Feb" is kept, and "Rina didi anniversary kobe" weeks later gives "14 Feb". On the phone only (a file that is not backed up). Pure Java, no internet, no AI:
 * the answer is always her own words, never a guess.
 */
final class Facts {
    static final int MOST = 300;

    static final class Fact { String text; long at; }

    private final List<Fact> list = new ArrayList<>();
    private final List<List<String>> words = new ArrayList<>();        // of each fact, small letters

    private static final Pattern KEEP = Pattern.compile("^\\s*(?:please\\s+|ektu\\s+|eta\\s+|ye\\s+)?(?:mone\\s+(?:rakho|rekho|rakhbe|rakh|rakhis)|remember(?:\\s+that)?|yaad\\s+(?:rakho|rakhna)|note\\s+(?:rakho|koro|kore\\s+rakho))\\b[\\s,:-]*(?:je\\s+|ki\\s+|that\\s+)?(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Set<String> ASKS = new HashSet<>(Arrays.asList(("kobe koto kota kothay kothai kon ki ke kar dao dio den kab kahan kitna kitne kya kaun when where what which who whose how much many").split(" ")));
    private static final Set<String> SMALL = new HashSet<>(Arrays.asList(("is are was the a an of on at in to for er r ta ti te ke holo hocche hochhe chilo ache achhe hai hain ka ki ke my amar tar his her its and ar o == = - : , ? je that").split(" ")));

    private static final Pattern PASSING = Pattern.compile("(?is).*\\b(aaj|aj|aajker|ajker|kal|kalke|kalker|porshu|porsu|parso|today|tomorrow|tonight|yesterday|next (week|month)|this (week|month)|ekhon|now|always|love)\\b.*");
    private static final Pattern ANSWERS = Pattern.compile("(?is).*(\\d|\\b(" + Facts.MONTH + "|is|are|holo|hocche|number|address|naam|name|birthday|jonmodin|anniversary|size|code|colou?r|rong|brand|favou?rite|group|thake|thaken|rehta|rehti)\\b|[=:]).*");

    /** What she wants kept, or null. Only something that can be looked up later: a number, a date, a name, "x is y". "mone rekho bajar theke dim ante hobe" is a message to somebody. */
    static String asked(String line) {
        if (line == null || line.length() > 400) return null;
        Matcher m = KEEP.matcher(line);
        if (!m.matches()) return null;
        String f = m.group(1).trim().replaceAll("[\\s.\u0964]+$", "");
        if (f.matches("(?is)(to|kintu|na|me|this|it|when|how|the time|the day|i|we|you|ami|tumi|amra)\\b.*") || PASSING.matcher(f).matches() || !ANSWERS.matcher(f).matches()) return null;      // "kal" means nothing weeks later: the reminder takes those
        if (f.matches("(?is).*\\b(hobe|khabe|ante|korbe|korte|korbo|dio|diyo|niyo|nio|jeo|jabe|asbe|debe|please|plz)$")) return null;          // something to do, not something to know
        List<String> w = split(f);
        return w.size() >= 2 && w.size() <= 25 && !f.endsWith("?") && content(w).size() >= 2 ? f : null;
    }

    private static final Pattern SECRET = Pattern.compile("(?is).*\\b(p[a@]+s+w\\w*|passcode|passphrase|pwd|otp|cvv|cvc|[mt]?pin(?! ?codes?\\b)|(atm|card|bank|sim|upi|phone|debit|credit)\\W+(\\w+\\W+)?pin\\w*|net ?banking|a/?c|acct?|account(?! ?(manager|ant|s dep|s team|officer))|ifsc"
            + "|(credit|debit|atm) card|card (no|number)|a+dha*r|aadhaar|pan (card|no|number)|voter|customer id|user ?id|(security|locker|safe|door|gate|lock|unlock|recovery|backup|secret|access|alarm) (code|key)|seed phrase|private key)\\b.*");
    /** Harmless with a date or a time ("passport renewal 14 Feb"), not with a number of its own. */
    private static final Pattern MAYBE = Pattern.compile("(?i)\\b(passport|log ?in|locker|unlock|upi|codes?|gpay|phonepe|paytm)\\b");
    private static final Pattern LABELLED = Pattern.compile("(?i)\\b(pnr|policy|consumer|customer care|toll ?free|helpline|meter|booking|docket|tracking|awb|order|invoice|bill|complaint|ticket|1800|1860)\\b");

    /** Passwords, codes, card, Aadhaar, PAN, passport and account numbers are not kept: this is a notebook, not a safe. */
    static boolean secret(String f) {
        if (SECRET.matcher(f).matches()) return true;
        if (Pattern.compile("(?i)\\bpass\\b\\W*(?=\\S*[\\d@#$%&!_])\\S{5,}").matcher(f).find() || Pattern.compile("(?i)\\b([a-z]{5}\\d{4}[a-z]|[a-z]\\d{7})\\b").matcher(f).find()) return true;
        for (String w : f.split("\\s+")) if (w.matches(".*[@#$%&!*].*") && w.matches(".*\\d.*") && w.matches(".*\\p{L}.*") && !w.matches(".+@[\\w-]+\\.[\\w.]+")) return true;       // "tara@123", but not a mail address
        String post = f.replaceAll("(?i)\\bpin ?codes?\\b(.{0,20}?)(?<!\\d)[1-9]\\d{2} ?\\d{3}(?!\\d)", " $1 ");                 // a postal pin code
        if (Pattern.compile("(?i)\\bpin ?codes?\\b").matcher(post).find()) return true;
        if (MAYBE.matcher(post).find() && Pattern.compile("\\d{4,}").matcher(post.replaceAll("\\b(19|20)\\d\\d\\b", " ").replaceAll("(?<!\\d)[6-9]\\d{9}(?!\\d)", " ")).find()) return true;
        boolean named = LABELLED.matcher(f).find();
        Matcher m = Pattern.compile("(?<![\\d+])\\+?\\d(?:[ -]?\\d){8,18}(?!\\d)").matcher(f);
        while (!named && m.find()) if (WhomTo.number(m.group()) == null && !m.group().replaceAll("\\D", "").matches("0\\d{10}")) return true;             // nine digits and more: only a phone number, or one she names (PNR, policy)
        return false;
    }

    synchronized void keep(String f, long now) {
        List<String> w = split(f);
        // the same thing said again with another number or date ("... 15 Feb"): the newer one counts. Anything else that differs is another thing, both stay
        for (int i = list.size() - 1; i >= 0; i--) if (fixed(words.get(i)).equals(fixed(w)) && (words.get(i).equals(w) || !counts(w))) { list.remove(i); words.remove(i); }
        Fact x = new Fact();
        x.text = f;
        x.at = now;
        list.add(0, x);
        words.add(0, w);
        while (list.size() > MOST) { list.remove(list.size() - 1); words.remove(words.size() - 1); }
    }

    synchronized void drop(Fact f) { int i = list.indexOf(f); if (i >= 0) { list.remove(i); words.remove(i); } }
    synchronized List<Fact> all() { return new ArrayList<>(list); }
    synchronized boolean isEmpty() { return list.isEmpty(); }

    /** {answer, the whole fact, "?" when she asked with a question word} for a line she is writing: one, or two or three when several facts fit. All that she names must be in the fact, and the fact must say more than she wrote. */
    synchronized List<String[]> answers(String line) {
        List<String[]> r = new ArrayList<>();
        if (list.isEmpty() || line == null) return r;
        String q = line.trim();
        if (q.length() < 6 || q.length() > 90 || q.matches("(?is).*\\b(ke|ko|k) (bol|jan|likh|bata|kah).*")) return r;
        List<String> ws = split(q);
        if (ws.size() < 2 || ws.size() > 9) return r;
        boolean asks = q.endsWith("?");
        List<String> want = new ArrayList<>(), titles = new ArrayList<>();
        for (String w : ws) if (ASKS.contains(w)) asks = true; else if (TITLES.contains(w)) titles.add(w); else if (!SMALL.contains(w)) want.add(w);
        if (want.size() < 2) { if (want.size() + titles.size() < 2) return r; want.addAll(titles); titles.clear(); }
        List<Integer> hit = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            List<String> have = words.get(i);
            boolean all = true;
            for (String w : want) if (at(have, w) < 0 && !(NUMBER.contains(w) && phone(have))) { all = false; break; }
            if (!all) continue;
            if (!asks && named(names(have)) != named(want) + titles.size()) continue;            // without a question word: only when she wrote all of its name ("Rina didi anniversary")
            hit.add(i);
        }
        if (hit.size() > 3) return r;                                            // too many fit: no guess
        want.addAll(titles);
        for (int i : hit) { String a = rest(list.get(i).text, want); if (!a.isEmpty()) r.add(new String[]{a, list.get(i).text, asks ? "?" : ""}); }
        return r;
    }

    private static final Set<String> TITLES = new HashSet<>(Arrays.asList("didi di dada da bhai sir madam mam babu ji kaku kaki mama mami mashi pishi boudi uncle aunty".split(" "))), NUMBER = new HashSet<>(Arrays.asList("number nambar no phone mobile".split(" ")));
    private static int named(List<String> w) { int n = 0; for (String x : w) if (!NUMBER.contains(x)) n++; return n; }
    private static boolean phone(List<String> have) { int n = 0; for (String x : have) for (int i = 0; i < x.length(); i++) if (Character.isDigit(x.charAt(i))) n++; return n >= 5; }

    /** A fact without its numbers and months. */
    private static List<String> fixed(List<String> w) { List<String> l = new ArrayList<>(); for (String x : w) if (!digit(x) && !x.matches(MONTH)) l.add(x); return l; }
    /** "Flat 302 Mithu thake": the number is no answer but part of the name (it does not stand at the end). */
    private static boolean counts(List<String> w) { String e = w.get(w.size() - 1); return !digit(e) && !e.matches(MONTH); }

    /** The fact without the words she already wrote: "Rina didi anniversary 14 Feb" - "Rina didi anniversary" = "14 Feb". The first or the last piece that is left in one go; the whole fact when it falls apart. */
    static String rest(String fact, List<String> want) {
        String[] raw = fact.trim().split("\\s+");
        int n = raw.length;
        boolean[] out = new boolean[n];
        for (int i = 0; i < n; i++) { String w = bare(raw[i]); out[i] = SMALL.contains(w) || w.isEmpty() || at(want, w) >= 0 || isIn(want, w); }
        int from = -1, to = -1;
        for (int i = 0; i < n; i++) if (!out[i]) { if (from < 0) from = i; to = i; }
        if (from < 0) return "";
        for (int i = from; i <= to; i++) if (out[i] && !SMALL.contains(bare(raw[i])) && !bare(raw[i]).isEmpty()) return fact.trim();
        StringBuilder b = new StringBuilder();
        for (int i = from; i <= to; i++) b.append(b.length() > 0 ? " " : "").append(raw[i]);
        return b.toString().replaceAll("^[\\s=:,-]+|[\\s=:,.-]+$", "");
    }

    /** The naming words of a fact: what stands before its first number or date, else all but its last two words. */
    private static List<String> names(List<String> w) {
        List<String> c = content(w), out = new ArrayList<>();
        for (String x : c) { if (digit(x) || x.matches(MONTH)) break; out.add(x); }
        if (out.size() == c.size()) out = c.size() > 3 ? new ArrayList<>(c.subList(0, c.size() - 2)) : c.size() > 1 ? new ArrayList<>(c.subList(0, c.size() - 1)) : c;
        return out;
    }

    static final String MONTH = "jan(uary)?|feb(ruary)?|mar(ch)?|apr(il)?|may|june?|july?|aug(ust)?|sept?(ember)?|oct(ober)?|nov(ember)?|dec(ember)?";

    /** The next time a day named in the answer comes round ("14 Feb"), for the calendar; null when it names none. */
    static Calendar day(String a, Calendar now) {
        Matcher m = Pattern.compile("(?i)\\b(?:(\\d{1,2})(?:st|nd|rd|th)?\\s+(" + MONTH + ")|(" + MONTH + ")\\s+(\\d{1,2}))\\b(?:,?\\s+(\\d{4}))?").matcher(a);
        if (!m.find()) return null;
        String d = null, mo = null, y = null;
        for (int i = 1; i <= m.groupCount(); i++) {
            String g = m.group(i);
            if (g == null) continue;
            if (g.matches("\\d{1,2}")) d = g; else if (g.matches("\\d{4}")) y = g; else if (mo == null) mo = g;
        }
        if (d == null || mo == null) return null;
        int month = "janfebmaraprmayjunjulaugsepoctnovdec".indexOf(mo.substring(0, 3).toLowerCase(Locale.ROOT)) / 3;
        Calendar c = (Calendar) now.clone();
        c.setLenient(false);
        try {
            c.set(y != null ? Integer.parseInt(y) : now.get(Calendar.YEAR), month, Integer.parseInt(d), 0, 0, 0);
            c.set(Calendar.MILLISECOND, 0);
            c.getTimeInMillis();
            Calendar today = (Calendar) now.clone();
            today.set(Calendar.HOUR_OF_DAY, 0); today.set(Calendar.MINUTE, 0); today.set(Calendar.SECOND, 0); today.set(Calendar.MILLISECOND, 0);
            if (c.before(today)) { c.set(Calendar.YEAR, now.get(Calendar.YEAR)); if (c.before(today)) c.set(Calendar.YEAR, now.get(Calendar.YEAR) + 1); c.getTimeInMillis(); }      // a birthday "14 Feb 1990" comes every year
            return c;
        } catch (IllegalArgumentException e) { return null; }
    }

    private static List<String> split(String t) {
        List<String> l = new ArrayList<>();
        for (String x : t.toLowerCase(Locale.ROOT).split("[\\s,;:=?!\u0964]+")) { String w = bare(x); if (!w.isEmpty()) l.add(w); }
        return l;
    }

    private static List<String> content(List<String> w) { List<String> l = new ArrayList<>(); for (String x : w) if (!SMALL.contains(x) && !ASKS.contains(x)) l.add(x); return l; }

    private static String bare(String x) { return x.toLowerCase(Locale.ROOT).replaceAll("^[^\\p{L}\\p{N}+]+|[^\\p{L}\\p{N}]+$", "").replaceAll("'(s|er|r)$", ""); }

    private static int at(List<String> have, String w) { for (int i = 0; i < have.size(); i++) if (same(have.get(i), w)) return i; return -1; }
    private static boolean isIn(List<String> want, String w) { return at(want, w) >= 0; }

    private static boolean digit(String x) { for (int i = 0; i < x.length(); i++) if (Character.isDigit(x.charAt(i))) return true; return false; }

    private static final Set<String> ENDS = new HashSet<>(Arrays.asList("s er r ta ti te ke tar der ra o".split(" ")));

    /** The same word, also with a Bengali ending: "Rinar", "anniversaryta", "didir". Quick: it runs while she types. */
    private static boolean same(String a, String b) {
        if (a.equals(b)) return true;
        int n = Math.min(a.length(), b.length()), d = Math.abs(a.length() - b.length());
        if (n < 3 || d > 3 || d == 0 || a.charAt(0) != b.charAt(0)) return false;
        String s = a.length() < b.length() ? a : b, l = s == a ? b : a;
        return l.startsWith(s) && ENDS.contains(l.substring(n)) && !digit(l);
    }

    synchronized String save() {
        try { JSONArray a = new JSONArray(); for (Fact f : list) a.put(new JSONObject().put("t", f.text).put("w", f.at)); return a.toString(); } catch (Exception e) { return "[]"; }
    }

    synchronized void load(String s) {
        list.clear();
        words.clear();
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length() && i < MOST; i++) { Fact f = new Fact(); f.text = a.getJSONObject(i).getString("t"); f.at = a.getJSONObject(i).getLong("w"); list.add(f); words.add(split(f.text)); }
        } catch (Exception e) { list.clear(); words.clear(); }
    }
}
