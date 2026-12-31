package com.tara.bolchi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Version 161, the second group of smart offers (30 Dec, her words: "All okay i expected but more as some were already there"): none of these was in Bolchi in any form.
 * Each looks only at the END of the text before the cursor and gives {words to read, chip 1, chip 2 ...} or null. When a number could mean two things, nothing is offered.
 */
public final class More {
    private More() { }

    private static final String A = SalaryMath.A;
    private static final String PAYWORD = "\\b(salary|sal|days? pay|wages?|beton|maine|basic|gross|ctc|lop|encash(?:ment)?|leave|absent)\\b";

    private static String low(String t) {
        String s = t.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        return s.length() > 110 ? s.substring(s.length() - 110) : s;
    }

    // ---- "auto 80, lunch 250, medicine 430 total" ----
    private static final Pattern END_TOTAL = Pattern.compile("(?:^|[\\s,.=:;+-])(?:in total|total|totally|mot|moth|altogether|sob miliye|all together|add korle|jog korle)(?: (?:is|holo|hoy|hobe|hoyeche|comes to|koto|how much|khoroch|bill|cost))*[\\s:=?-]*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUM = Pattern.compile("(?<![\\p{L}\\d.,/:-])(?:rs\\.? ?|inr |\u20B9 ?)?(\\d[\\d,]*(?:\\.\\d{1,2})?)(?: ?(k|lakhs?|lacs?|crores?|cr)\\b)?(?:/-)?(?![\\d:/%-]|\\.\\d)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT_COST = Pattern.compile("^ ?(?:am|pm|st|nd|rd|th|ta|tay|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|kg|gm?|gram|ml|ltr|litres?|km|days?|din|jon|people|persons?|hours?|hrs?|mins?|minutes?|years?|months?|pcs?|pieces?|percent|x)\\b|^ ?\\*", Pattern.CASE_INSENSITIVE);

    /** The whole text before the cursor (several lines too). `cut` = the text may have been cut at its start, so an amount could be missing: nothing is offered. */
    public static String[] total(String before, boolean cut) {
        Matcher e = END_TOTAL.matcher(before);
        if (cut || !e.find()) return null;
        String t = before.substring(0, e.start());
        // a total written higher up closes that list: only what stands after it is counted
        Matcher old = Rx.of("(?i)\\btotal\\b[^\\n]*").matcher(t);
        int from = 0;
        while (old.find()) from = old.end();
        t = t.substring(from);
        t = Rx.of("(?m)^\\s*\\d{1,2}[.)] ").matcher(t).replaceAll("");                                          // "1. auto 80"
        if (Rx.of("(?i)\\b(less|minus|baad|bad|kete|deduct\\w*|discount|out of|of(?= ?\\d)|flat|room|house|floor|age|marks?|score|got|roll|km|refund\\w*|return\\w*(?! gifts?)|cashback|income|earn\\w*|spent|achiev\\w*|target|gross|net|pf|pt|tds|esi|emp\\w*|headcount|staff|invoice|inv|no|id|code|ref|order)\\b|\\d\\s*[-\u2013]\\s*\\d").matcher(t).find()) return null;      // something is taken off, or a number is no cost
        // "25 samosa 500": 25 pieces, or Rs 25? No answer when a small number stands before a larger one with only a word between them
        for (String part : t.split("[,;\\n+&]| and | ar | aar ")) {
            Matcher q = NUM.matcher(part);
            BigDecimal prev = null;
            int at = 0, count = 0, all = 0;
            while (q.find()) all++;
            BigDecimal small = new BigDecimal(all > 2 && Character.isLetter((part.trim() + " ").charAt(0)) ? 30 : 60);        // "milk 60 bread 45 egg 80" is a list
            q.reset();
            while (q.find()) {
                BigDecimal v = SalaryMath.n(q.group(1), q.group(2) == null ? null : q.group(2).toLowerCase(Locale.ROOT));
                if (prev != null && prev.compareTo(small) <= 0 && v.compareTo(prev) > 0) return null;
                if (++count == 1) at = part.substring(0, q.start()).trim().length();
                prev = v;
            }
            if (count > 1 && at == 0 && !Character.isLetter(part.trim().charAt(part.trim().length() - 1))) return null;      // starts with a number and ends with one: "12 plates 600"
        }
        Matcher m = NUM.matcher(t);
        BigDecimal sum = BigDecimal.ZERO;
        StringBuilder seen = new StringBuilder();
        int n = 0, digits = 0;
        while (m.find()) {
            if (NOT_COST.matcher(t.substring(m.end())).find()) return null;
            String plain = m.group(1).replace(",", "");
            BigDecimal v = SalaryMath.n(m.group(1), m.group(2) == null ? null : m.group(2).toLowerCase(Locale.ROOT));
            if (plain.length() > 8 || (m.group(2) == null && v.compareTo(BigDecimal.TEN) < 0)) return null;        // "2 eggs 30": is the 2 a price? not sure, so no answer
            if (m.group(2) == null && plain.matches("20[12]\\d|203\\d")) return null;                                 // 2026: a year?
            for (int i = m.start(); i < m.end(); i++) if (Character.isDigit(t.charAt(i))) digits++;
            sum = sum.add(v);
            if (n++ > 0) seen.append(" + ");
            seen.append(SalaryMath.f(v));
        }
        for (int i = 0; i < t.length(); i++) if (Character.isDigit(t.charAt(i))) digits--;
        if (n < 2 || digits != 0) return null;                                                                  // some digit was not understood (a date, a time, a code)
        return new String[] {(n <= 4 ? seen.toString() : n + " amounts") + " =", SalaryMath.f(sum)};
    }

    // ---- "1840 split 4", "1840 bhag 4 jon", "split 1840 by 4" ----
    private static final Pattern SPLIT = Pattern.compile("(?<![\\d,.])" + A + " (?:ke |ta |taka |rs |bill |total )?(?:split|divided?|bhag|vag|share)(?: korle| kore| hobe)?(?: by| in| into| between| among)? (\\d{1,2})(?: ?(?:jon|jone|joner|people|persons?|ways?|friends|of us|parts?|bhag))?(?: er modhye| e)?$"),
            SPLIT2 = Pattern.compile("\\b(?:split|divide|share|bhag koro) (?:the )?(?:bill |total )?(?:of )?" + A + " (?:by|in|into|between|among) (\\d{1,2})(?: ?(?:jon|people|persons?|ways?|friends|of us|parts?))?$");

    public static String[] split(String text) {
        String t = low(text);
        Matcher m = SPLIT.matcher(t);
        if (!m.find()) { m = SPLIT2.matcher(t); if (!m.find()) return null; }
        int k = Integer.parseInt(m.group(3));
        BigDecimal a = SalaryMath.n(m.group(1), m.group(2));
        if (k < 2 || a.compareTo(BigDecimal.TEN) < 0) return null;
        return new String[] {"each pays", SalaryMath.f(a.divide(new BigDecimal(k), 2, RoundingMode.HALF_UP))};
    }

    // ---- "17 days of 45000 salary", "lop 2 days on 45000", "45000 salary 17 days" ----
    private static final String WHAT = "(?:the |his |her |their |my )?(?:monthly |month )?(?:salary |pay |wages |beton |basic |gross |ctc |lop |of |on |er |for |is |= ?|x )*";
    private static final Pattern DAYS = Pattern.compile("(?<![\\d.,/-])(\\d{1,2}) ?(?:days?|din)(?:'?s?)(?: ?er)? " + WHAT + A + "$"),
            DAYS2 = Pattern.compile("(?<![\\d,.])" + A + " " + WHAT + "(\\d{1,2}) ?(?:days?|din)(?:'?s?)(?: ?er)?(?: (?:salary|pay|wages|beton|lop))?$"),
            GRAT = Pattern.compile("\\bgratuity (?:on |for |of |basic |= ?|: ?)*" + A + " (?:basic |salary |for |x |and |, )*(\\d{1,2}) ?(?:years?|yrs?|bochor|bochhor)(?: (?:and )?(\\d{1,2}) ?(?:months?|mash))?(?: service)?$");

    public static String[] pay(String text) {
        String t = low(text);
        Matcher m = GRAT.matcher(t);
        if (m.find()) {
            BigDecimal b = SalaryMath.n(m.group(1), m.group(2));
            int y = Integer.parseInt(m.group(3));
            if (y < 1 || y > 50 || b.compareTo(new BigDecimal(1000)) < 0) return null;
            boolean young = y < 5;
            if (m.group(4) != null && Integer.parseInt(m.group(4)) > 6) y++;                                              // more than six months count as a year
            BigDecimal g = b.multiply(new BigDecimal(15 * y)).divide(new BigDecimal(26), 0, RoundingMode.HALF_UP);
            return new String[] {(young ? "\u26A0 under 5 years. " : g.compareTo(new BigDecimal(2000000)) > 0 ? "\u26A0 above 20 lakh. " : "") + "15/26 x " + y + " years =", SalaryMath.f(g)};
        }
        if (!Rx.of(PAYWORD).matcher(t).find()) return null;
        if (Rx.of("\\d ?(?:of|out of|/) ?\\d+ ?(?:days?|din)\\b|\\b(?:annum|yearly|annual|lpa|ctc)\\b").matcher(t).find()) return null;                       // "worked 22 of 31 days": Say knows it
        BigDecimal b;
        int d;
        if ((m = DAYS.matcher(t)).find()) { d = Integer.parseInt(m.group(1)); b = SalaryMath.n(m.group(2), m.group(3)); }
        else if ((m = DAYS2.matcher(t)).find()) { b = SalaryMath.n(m.group(1), m.group(2)); d = Integer.parseInt(m.group(3)); }
        else return null;
        if (d < 1 || d > 31 || b.compareTo(new BigDecimal(1000)) < 0) return null;
        List<String> o = new ArrayList<>();
        o.add("month of");
        for (int k : new int[] {30, 31, 26}) if (d <= k) o.add(k + " days: " + SalaryMath.f(b.multiply(new BigDecimal(d)).divide(new BigDecimal(k), 0, RoundingMode.HALF_UP)));
        return o.toArray(new String[0]);
    }

    // ---- "emi 5 lakh 9% 5 years" ----
    public static String[] emi(String text) {
        String t = low(text);
        if (!Rx.of("\\bemi\\b").matcher(t).find()) return null;
        if (Rx.of("down ?payment|\\bflat (?:rate|\\d)|\\d ?% flat|\\b(?:hike|increment|discount|experience|processing|fees?|every)\\b|(?:%|percent|per cent|pct) ?(?:per month|monthly|a month|mashe|p\\.?m\\b)(?! emi)").matcher(t).find()) return null;       // a monthly or flat rate, or a percent of something else
        t = t.substring(Math.max(0, t.lastIndexOf(". ", t.length() - 40) + 1));                  // a new sentence, never the dot of "5.5 lakh" (that gave the EMI of 5 lakh)
        Matcher r = Rx.of("(?<![\\d.])(\\d{1,2}(?:\\.\\d{1,2})?) ?(?:%|percent|per cent|pct)").matcher(t), y = Rx.of("(?<![\\d.])(\\d{1,3}(?:\\.5)?) ?(years?|yrs?|bochor|bochhor|months?|mash|maas)\\b").matcher(t);
        if (!r.find() || !y.find()) return null;
        String rate = r.group(1), num = y.group(1), unit = y.group(2);
        boolean years = unit.startsWith("y") || unit.startsWith("b");
        String rest = (t.substring(0, r.start()) + " ; " + t.substring(r.end())).replace(y.group(), ";");
        Matcher a = Rx.of("(?<![\\d,.])" + A + "(?![\\d%])").matcher(rest);
        if (!a.find()) return null;
        BigDecimal p = SalaryMath.n(a.group(1), a.group(2));
        if (a.find() || r.find() || y.find()) return null;                    // two loans, two rates or two periods: not clear which
        int end = Math.max(Math.max(t.lastIndexOf('%'), t.lastIndexOf(unit)), t.lastIndexOf("emi"));
        if (t.length() - end > 40 && t.length() - end > unit.length() + 14) return null;
        double months = Double.parseDouble(num) * (years ? 12 : 1), i = Double.parseDouble(rate) / 1200;
        if (p.compareTo(new BigDecimal(5000)) < 0 || months < 2 || months > 480 || i <= 0 || i > 0.04) return null;
        double q = Math.pow(1 + i, months), e = p.doubleValue() * i * q / (q - 1);
        return new String[] {"EMI a month", SalaryMath.f(new BigDecimal(e).setScale(0, RoundingMode.HALF_UP)), "interest in all " + SalaryMath.f(new BigDecimal(e * months - p.doubleValue()).setScale(0, RoundingMode.HALF_UP))};
    }

    // ---- "10:30 am to 6:15 pm" ----
    private static final String T = "(\\d{1,2})(?:[:.](\\d{2}))? ?(am|pm)?";
    private static final Pattern GAP = Pattern.compile("(?<![\\d.:/,-])" + T + " ?(?:to|till|until|theke|-) ?" + T + "(?: porjonto)?$");

    public static String[] hours(String text) {
        int g = gap(low(text).replaceAll("\\b([ap])\\.m\\.?", "$1m"));
        return g < 0 ? null : new String[] {"=", span(g)};
    }

    static String span(int g) {
        int h = g / 60, mi = g % 60;
        return (h > 0 ? h + (h == 1 ? " hour" : " hours") : "") + (h > 0 && mi > 0 ? " " : "") + (mi > 0 ? mi + " min" : "");
    }

    /** Minutes between the two clock times at the end of the text, or -1. */
    static int gap(String t) {
        Matcher m = GAP.matcher(t);
        if (!m.find()) return -1;
        String p = m.group(3), q = m.group(6);
        boolean colon = m.group().matches("\\d{1,2}:\\d{2}.*\\D\\d{1,2}:\\d{2}.*");
        if (!(colon || q != null && (p != null || m.group(2) != null))) return -1;           // "5 to 7", "5.30 to 6.15" can be anything
        int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(4)), am = m.group(2) == null ? 0 : Integer.parseInt(m.group(2)), bm = m.group(5) == null ? 0 : Integer.parseInt(m.group(5));
        if (a > 23 || b > 23 || am > 59 || bm > 59 || (p != null && (a < 1 || a > 12)) || (q != null && (b < 1 || b > 12))) return -1;
        if (p != null) a = a % 12 + (p.equals("pm") ? 12 : 0);
        if (q != null) b = b % 12 + (q.equals("pm") ? 12 : 0);
        int x = a * 60 + am, y = b * 60 + bm;
        if (p == null && q != null && a <= 12) { x = a % 12 * 60 + am + (q.equals("pm") ? 720 : 0); if (x >= y) x -= 720; }        // "10:30 to 6:15 pm"
        int g = y - x;
        if (g <= 0) g += p == null && q == null && a <= 12 && b <= 12 ? 720 : 1440;           // over noon, or over midnight
        if (g <= 0) g += 720;
        return g < 5 || g > 1080 ? -1 : g;
    }

    // ---- a mobile number with a digit missing or one too many ----
    private static final Pattern MOB = Pattern.compile("\\b(?:phone|mobile|mob|whatsapp|contact|call|cell|ph)\\b[^\\d\\n]{0,24}(?<!\\d)(\\+?91[ -]?)?([6-9]\\d(?:[ -]?\\d){5,11})$");

    /** "my no is 983001234", "+91 98300 1234": her own words for a phone number, or the country code itself. */
    private static final Pattern MOB2 = Pattern.compile("(?:\\b(?:(?:my|amar|amr|new|notun|his|her|or|tar|ei|phone|mobile|contact)|(?!order|bill|policy|account|card|ticket|room|flat|seat|roll)[a-z]+ er) (?:no|number|num)\\b[^\\d\\n]{0,12}(\\+?91[ -]?)?|(?<!\\d)(\\+91[ -]?))([6-9]\\d(?:[ -]?\\d){5,11})$");

    public static String mobile(String text) {
        String t = low(text);
        if (Rx.of("\\b(?:mobile|mob|whatsapp|cell)(?: no| number| num| ta| is|:|\\.)* ?(?:\\+?91[ -]?)?[1-5]\\d{9}$").matcher(t).find()) return "An Indian mobile number starts with 6, 7, 8 or 9";
        Matcher m = MOB.matcher(t);
        String d;
        if (m.find()) d = m.group(2);
        else { m = MOB2.matcher(t); if (!m.find()) return null; d = m.group(3); }
        if (Rx.of("\\b(bill|otp|account|a/c|order|ref|id|amount|rs|policy|ticket|card|token)\\b").matcher(t.substring(Math.max(0, m.start() - 12))).find()) return null;
        int n = d.replaceAll("\\D", "").length();
        return n == 9 ? "This mobile number has 9 digits, 1 is missing" : n == 11 ? "This mobile number has 11 digits, 1 too many" : null;
    }

    // ---- "name@gmial.com" ----
    private static final String[] MAIL = {"gmail.com", "yahoo.com", "yahoo.co.in", "yahoo.in", "outlook.com", "hotmail.com", "rediffmail.com", "icloud.com"};
    private static final java.util.Set<String> REAL = new java.util.HashSet<>(java.util.Arrays.asList("mail.com", "email.com", "ymail.com", "rocketmail.com", "gmx.com", "live.com", "hmail.com", "zmail.com", "msn.com", "me.com", "yahoo.co", "yahoo.co.uk", "outlook.in", "hotmail.co.uk", "googlemail.com"));

    /** {the part after @ as it stands, the right one} */
    public static String[] mail(String text) {
        Matcher m = Rx.of("[A-Za-z0-9._%+-]+@([A-Za-z0-9.-]{5,18})$").matcher(text.replaceAll("[\\s.,]+$", ""));
        if (!m.find()) return null;
        String d = m.group(1).toLowerCase(Locale.ROOT);
        if (REAL.contains(d)) return null;
        for (String r : MAIL) if (d.equals(r)) return null;
        for (String r : MAIL) if (d.charAt(0) == r.charAt(0) && near(d, r)) return new String[] {m.group(1), r};
        return null;
    }

    /** One slip apart, or two for the part before the dot when the first letter is the same ("gmial.con"). */
    private static boolean near(String a, String b) {
        int dot = b.indexOf('.');
        int l = swapped(a, b) ? 1 : VoiceEdit.lev(a, b);
        if (l <= 1) return true;
        int da = a.indexOf('.');
        if (da < 0) return a.equals(b.replace(".", ""));
        String x = a.substring(0, da), y = b.substring(0, dot), xe = a.substring(da + 1), ye = b.substring(dot + 1);
        return (swapped(x, y) || VoiceEdit.lev(x, y) <= 1) && xe.length() <= 4 && VoiceEdit.lev(xe, ye) <= 1 && x.charAt(0) == y.charAt(0);
    }

    private static boolean swapped(String a, String b) {
        if (a.length() != b.length()) return false;
        int i = 0;
        while (i < a.length() && a.charAt(i) == b.charAt(i)) i++;
        return i + 1 < a.length() && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i) && a.substring(i + 2).equals(b.substring(i + 2));
    }

    // ---- "31 April" ----
    private static final Pattern NODATE = Pattern.compile("(?<![\\d.,/-])(29|30|31)(?:st|th)? ?(feb(?:ruary)?|apr(?:il)?|june?|sept?(?:ember)?|nov(?:ember)?)\\b(?:,? (\\d{4}))?(?:\\s*\\S+){0,2}\\s*$", Pattern.CASE_INSENSITIVE);

    public static String noDate(String text, Calendar now) {
        Matcher m = NODATE.matcher(text);
        if (!m.find()) return null;
        int mo = Remind.M.get(m.group(2).toLowerCase(Locale.ROOT)), d = Integer.parseInt(m.group(1));
        Calendar c = (Calendar) now.clone();
        c.set(Calendar.DATE, 1);
        if (m.group(3) != null) c.set(Calendar.YEAR, Integer.parseInt(m.group(3)));
        else if (mo < now.get(Calendar.MONTH)) c.add(Calendar.YEAR, 1);
        c.set(Calendar.MONTH, mo);
        int last = c.getActualMaximum(Calendar.DATE);
        if (d <= last) return null;
        return new java.text.SimpleDateFormat("MMMM", Locale.ENGLISH).format(c.getTime()) + " has only " + last + " days" + (mo == 1 ? " in " + c.get(Calendar.YEAR) : "");
    }
}
