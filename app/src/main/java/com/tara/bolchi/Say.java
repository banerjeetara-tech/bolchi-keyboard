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
 * The same question in the many ways people write it (31 Dec, after "I tested all the new features, but it is not working": on 230 lines written by someone who did not know the patterns, a third
 * gave no offer). Each method turns such a wording into the plain one that SalaryMath, More and DateMath know, and asks them; the sums themselves stay where they are. Only offers that are ADDED
 * after the text go through here, so a reworded copy never changes what she wrote. When a number could mean two things, null.
 */
final class Say {
    private Say() { }

    private static final String N = "(?:rs\\.? ?|inr |₹ ?)?(\\d[\\d,]*(?:\\.\\d+)?) ?(k|lakhs?|lacs?|crores?|cr|l)?(?![\\w%])";
    private static final Pattern NUM = Pattern.compile("(?<![\\w.,/:-])" + N);
    private static final String RISE = "(hike|increment|increase|raise|appraisal)";

    /** Lower case, one space, no question words at the end ("mane mashe koto", "koto hobe"). */
    static String low(String t) {
        String[] k = kept;                                         // the same line is asked about by every kind of sum: made plain once
        if (k != null && k[0].equals(t)) return k[1];
        String r = plainer(t);
        kept = new String[] {t, r};
        return r;
    }

    private static volatile String[] kept;

    private static String plainer(String t) {
        String s = t.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (s.length() > 130) s = s.substring(s.indexOf(' ', s.length() - 130) + 1);
        s = s.replaceAll("(\\d) ?(?:thousand|hazar|hajar|hazaar|hajaar)\\b", "$1k").replaceAll("[?.! ]+$", "");
        return s.replaceAll("(?: (?:mane|means))?(?: (?:mashe|month e|per month|monthly|ekhane|here))?(?: (?:koto|kotota|how much|what|ki|kobe|hobe|hoy|holo|hochhe|hochche|hocche|bolo|bolben|please|pls|plz|dekho|dekhun|so|is|will be|katbe|pabe|amt|amount))+$", "").trim();
    }

    // ---------- "1 crore 20 lakh", "1 lakh 20k", "12 hazar" ----------
    private static final Pattern PARTS = Pattern.compile("(?<![\\w.,/:-])(?:(\\d{1,3}(?:\\.\\d+)?) ?(?:crores?|cr)\\b)?(?: ?(?:and |ar |aar )?(\\d{1,3}(?:\\.\\d+)?) ?(?:lakhs?|lacs?|lac)\\b)?(?: ?(?:and |ar |aar )?(\\d{1,3}(?:\\.\\d+)?) ?(?:k|thousand|hazar|hajar|hazaar|hajaar)\\b)?(?: ?(?:and |ar |aar )?(\\d{1,3})(?= (?:only|in words?|words? e|kothay|taka|rupees)\\b))?", Pattern.CASE_INSENSITIVE);

    /** An amount said in parts, or with "thousand", as one row of digits, so that no sum takes only its last part. For reading only: never written. */
    static String fold(String t) {
        if (!Rx.of("(?i)\\d ?(?:crores?|cr|lakhs?|lacs?|lac|k|thousand|haz\\w+|haj\\w+)\\b").matcher(t).find()) return t;
        Matcher m = PARTS.matcher(t);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int n = 0;
            BigDecimal v = BigDecimal.ZERO;
            long[] by = {10000000, 100000, 1000, 1};
            for (int i = 0; i < 4; i++) if (m.group(i + 1) != null) { n++; v = v.add(new BigDecimal(m.group(i + 1)).multiply(new BigDecimal(by[i]))); }
            boolean plain = n == 1 && m.group(3) != null && !m.group().toLowerCase(Locale.ROOT).endsWith("k");
            if (n < 2 && !plain || v.stripTrailingZeros().scale() > 0) continue;
            String lead = m.group().startsWith(" ") ? " " : "";
            m.appendReplacement(b, Matcher.quoteReplacement(lead + v.setScale(0).toPlainString()));
        }
        m.appendTail(b);
        return b.toString();
    }

    /** Wordings in which the plain patterns would take a year's figure for a month's, or only one of two percents. */
    static boolean unclear(String text) {
        String t = low(text);
        return Rx.of("\\d ?(?:-|to|theke) ?\\d+(?:\\.\\d+)? ?lpa$").matcher(t).find()
                || Rx.of("\\b(?:mashe|monthly|per month|every month|a month)\\b[^\\d%]{0,14}\\d[\\d,.]* ?(?:k|lakhs?|lacs?)? ?(?:per annum|per year|a year|yearly|annually|annual|bochore|bochhore|p\\.?a)").matcher(t).find()
                || Rx.of("\\d ?(?:%|percent)\\D.*\\d ?(?:%|percent)").matcher(t).find();
    }

    private static String amount(String n, String u) { return n + (u == null ? "" : u); }

    // ---------- hike, percent, a month, a year ----------
    static String[] sum(String text) {
        String t = low(text);
        if (Rx.of("\\d ?(?:%|percent)\\D.*\\d ?(?:%|percent)").matcher(t).find()) return null;
        boolean after = Rx.of("\\b(?:new|revised|notun|now|ekhon|after hike|after increment)\\b").matcher(t).find();           // "new salary 55000, hike 10%": it is in already
        Matcher m = Rx.of("(?<![\\w.,/-])" + N + " (?:to|theke|thekey|->) " + N + "(?: hole| holo| hoyeche| koto| how much| is| what| so)* ?(?:%|percent)(?: " + RISE + ")?$").matcher(t);
        if (m.find()) return SalaryMath.find("hike from " + amount(m.group(1), m.group(2)) + " to " + amount(m.group(3), m.group(4)));
        m = Rx.of("(?<![\\d.,])(\\d+(?:\\.\\d+)?) ?lpa(?: er| r)?(?: upor| opor| upore| with| \\+| plus)* (\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent) " + RISE + "$").matcher(t);
        String base = null, pc = null;
        if (m.find()) { base = m.group(1); pc = m.group(2); }
        else if ((m = Rx.of("(?<![\\d.,])(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent) " + RISE + " (?:on|over|er upor) (?:ctc )?(\\d+(?:\\.\\d+)?) ?lpa$").matcher(t)).find()) { base = m.group(3); pc = m.group(1); }
        if (base != null) {
            BigDecimal b = new BigDecimal(base), x = b.multiply(new BigDecimal(pc)).divide(SalaryMath.H);
            return new String[] {"after hike", plain(b.add(x)) + " LPA", "+" + plain(x) + " LPA"};
        }
        // two salaries, one called old and one new, and the question how much more: "offer 21 lakh, present ctc 17.5 lakh so hike"
        if (Rx.of("(?:%|percent|percentage|hike|increment|increase|change|difference|diff)(?: hike| change| increase| increment| koto)*$").matcher(t).find()) {
            List<String[]> a = amounts(t.replaceAll("\\b(?:grade|m|e|band) ?\\d+\\b", ""));
            if (a.size() == 2) {
                String was = "(?:old|present|current|ager(?: mashe)?|last(?: month| year| yr)?|before|purono|previous|earlier|now|ekhon)", neu = "(?:new|offer(?:ed)?|ebar|this(?: month| year| yr)?|revised|notun|proposed|asking|expected|ekhon|now)", mid = "(?: ctc| salary| basic| gross| is| was| chilo| of| ta|,)* $";
                String g1 = " " + t.substring(0, Integer.parseInt(a.get(0)[1])), g2 = t.substring(Integer.parseInt(a.get(0)[2]), Integer.parseInt(a.get(1)[1]));
                String one = a.get(0)[0], two = a.get(1)[0];
                if (Rx.of(" " + was + mid).matcher(g1).find() && Rx.of("\\b" + neu + mid).matcher(g2).find()) return SalaryMath.find("hike from " + one + " to " + two);
                if (Rx.of(" " + neu + mid).matcher(g1).find() && Rx.of("\\b" + was + mid).matcher(g2).find()) return SalaryMath.find("hike from " + two + " to " + one);
            }
        }
        m = Rx.of("(?<![\\d.,])(\\d+(?:\\.\\d+)?) ?(?:-|to|theke) ?(\\d+(?:\\.\\d+)?) ?lpa$").matcher(t);
        if (m.find()) {
            BigDecimal a = month(m.group(1), "l"), b = month(m.group(2), "l");
            return a.compareTo(b) >= 0 ? null : new String[] {"a month", SalaryMath.f(a) + " to " + SalaryMath.f(b)};
        }
        m = Rx.of("(?<![\\w.,/-])" + N + ",? (?:er |r |ta )?(?:upor|opor|upore|opore|on|with|\\+|(?:and )?give (?:him|her|them)) (?:a )?(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent)( " + RISE + ")?$").matcher(t);
        if (m.find() && !after && (m.group(4) != null || m.group().contains("+"))) return SalaryMath.find(m.group(3) + "% hike on " + amount(m.group(1), m.group(2)));
        m = Rx.of("\\b(?:present|current|old|basic|salary|ctc|gross|beton|maine)(?: salary| ctc| basic| gross| pay| is| ta| holo)* " + N + ",? ?(?:and |ar |with )?" + RISE + " (?:of |hobe |dile |holo )?(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent)$").matcher(t);
        if (m.find() && !after) return SalaryMath.find(m.group(4) + "% " + m.group(3) + " on " + amount(m.group(1), m.group(2)));
        m = Rx.of("(?<![\\w.,/-])" + N + " (?:(?:basic|salary|ctc|gross|pay|beton) )?(?:er |ta |te |ke )?(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent) (barle|barbe|barale|baralo|barano|barabe|beshi|increase korle|hike korle|hike dile|hike pele|hike hole|increment dile|increment pele|increment hole|komle|kombe|komale|komalo|kom|cut korle)$").matcher(t);
        if (m.find()) return SalaryMath.find(m.group(3) + "% " + (m.group(4).startsWith("kom") || m.group(4).startsWith("cut") ? "cut" : "hike") + " on " + amount(m.group(1), m.group(2)));
        m = Rx.of("(?<![\\w.,/-])" + N + " (?:er|r) (\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent)$").matcher(t);
        if (m.find()) return SalaryMath.find(m.group(3) + "% of " + amount(m.group(1), m.group(2)));
        String[] y = yearMonth(text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("[?.! ]+$", ""));
        if (y != null) return y;
        return text.trim().toLowerCase(Locale.ROOT).equals(t) || unclear(text) ? null : SalaryMath.find(t);                 // only the question words were in the way
    }

    /** One figure that is for a month or for a year, and the other one asked for: "ctc 9 lakh monthly", "85000 pm yearly", "mashe 62500 hole bochore", "85k per month", "ctc 15 lakh". */
    private static String[] yearMonth(String t) {
        String u = t.replaceAll("(\\d) ?(?:hazar|hajar|thousand)\\b", "$1k").replaceAll("(\\d) ?lpa\\b", "$1l lpa").replaceAll("\\b12 months?(?: e)?$", "yearly");
        Matcher n = NUM.matcher(u);
        if (!n.find()) return null;
        String head = " " + u.substring(0, n.start()), tail = " " + u.substring(n.end()).replaceAll("^ ?/ ?(?=month|mash)", "per ").replaceAll("^[ ]+", "") + " ", num = n.group(1), unit = n.group(2);
        if (n.find() || tail.length() > 42 || Rx.of("\\d").matcher(tail).find() || Rx.of("\\d ?%|\\d[/:]\\d").matcher(head).find()) return null;
        BigDecimal a = SalaryMath.n(num, unit);
        if (a.compareTo(new BigDecimal(1000)) < 0 || SalaryMath.year(num, unit)) return null;
        String M = "(?:per month|/ ?month|a month|monthly|every month|prati mashe|mashe|mash e|month e|in a month|pm|per mash)", Y = "(?:per annum|per year|a year|yearly|annually|annual|p\\.?a\\.?|bochore|bochhore|bochor e|lpa)", ASK = "(?: ?[,=]| so| thats| that's| that is| mane| means| hole| to| in| is| ki| koto| kotota| how much| ctc| salary| hobe| hoy| what)*";
        boolean month = Rx.of("^ ?(?:rs )?" + M + "\\b").matcher(tail).find(), year = Rx.of("^ ?(?:rs )?(?:ctc )?" + Y).matcher(tail).find(), headYear = Rx.of(" (?:ctc|package|annual|yearly|bochore|bochhore)(?: ctc| salary| package| pay| is| ta| hobe| of| =|:)* $").matcher(head).find(), headMonth = Rx.of(" (?:mashe|monthly|per month|every month)(?: salary| pay| gross| ctc| package| is| ta| =|:)* $").matcher(head).find();
        if (headMonth && Rx.of("^" + ASK + " ?" + Y + ASK + " $").matcher(tail).find()) return yearly(a, u);
        if (headMonth) return null;
        // "ctc 1.5 lakh per month", "ctc 85000 pm": the figure itself is a month's, whatever she calls it
        if (headYear && !year && Rx.of("^ ?(?:rs )?(?:per month|/ ?month|a month|monthly|mashe|pm) $").matcher(tail).find() && a.compareTo(new BigDecimal(300000)) < 0) return yearly(a, u);
        if (headYear && !year && Rx.of("^ ?(?:rs )?(?:per month|/ ?month|a month|pm) $").matcher(tail).find()) return null;
        if (year || headYear) {                                                                   // for a year: what is that a month?
            boolean asked = Rx.of("^ ?(?:rs )?(?:ctc )?(?:" + Y + ")?" + ASK + " ?" + M + ASK + " $").matcher(tail).find();
            if (asked || !year && tail.trim().isEmpty() && unit != null && !unit.equals("k") && a.compareTo(new BigDecimal(300000)) >= 0) return new String[] {"a month", SalaryMath.f(month(num, unit))};
            return null;
        }
        return month && Rx.of("^ ?(?:rs )?" + M + "(?:" + ASK + " ?" + Y + ASK + ")? $").matcher(tail).find() ? yearly(a, u) : null;
    }

    private static String[] yearly(BigDecimal a, String u) {
        BigDecimal y = a.multiply(new BigDecimal(12));
        boolean pay = Rx.of("\\b(salary|sal|ctc|gross|basic|pay|beton|maine|stipend|earns?|earning|package|offer|candidate|expected|asking|lpa|fixed|he|she|gets?)\\b").matcher(u).find() && !Rx.of("\\b(rent|emi|fees?|loan|bhara|bill|kisti|instal?lment|maid|sip|school|target|savings?)\\b").matcher(u).find();
        return pay && y.compareTo(new BigDecimal(100000)) >= 0 ? new String[] {"a year", SalaryMath.f(y), plain(y.divide(new BigDecimal(100000), 2, RoundingMode.HALF_UP)) + " LPA"} : new String[] {"a year", SalaryMath.f(y)};
    }

    private static BigDecimal month(String n, String u) { return SalaryMath.n(n, u).divide(new BigDecimal(12), 0, RoundingMode.HALF_UP); }

    static String plain(BigDecimal v) { return v.stripTrailingZeros().toPlainString(); }

    // ---------- "54320 in words", "2.5 cr in lakh", "480 lakh mane koto cr" ----------
    private static final String UNIT = "(k|thousand|lakhs?|lacs?|crores?|cr|l|millions?|mn|billions?|bn)";

    static String[] convert(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("(\\d) ?(?:hazar|hajar|hazaar|hajaar)\\b", "$1 thousand").replaceAll("[?.! ]+$", "");
        Matcher m = Rx.of("(?<![\\w.,/-])(?:rs\\.? ?|inr )?(\\d[\\d,]*(?:\\.\\d+)?) ?" + UNIT + "?(?: ke| er| ta| taka| rupees)? (?:in words?|words? e|words? me|words? a|kothay|kothai)(?: koto| likho| likhle| ki)?$").matcher(t);
        if (m.find()) {
            BigDecimal v = value(m.group(1), m.group(2));
            return v == null || v.stripTrailingZeros().scale() > 0 ? null : new String[] {"=", Amounts.words(v.longValueExact())};
        }
        m = Rx.of("(?:\\brs\\.? ?|\\binr )(\\d[\\d,]*) only$").matcher(t);
        if (m.find()) {
            BigDecimal v = value(m.group(1), null);
            return v == null || v.compareTo(new BigDecimal(100)) < 0 ? null : new String[] {"=", "Rupees " + Amounts.words(v.longValueExact()) + " only"};
        }
        m = Rx.of("(?<![\\w.,/-])(?:rs\\.? ?|inr )?(\\d[\\d,]*(?:\\.\\d+)?) ?" + UNIT + "?(?: ta)? (?:(?:in|to|into|ke|mane|means|is|=|koto|how many|how much|hole|thats|that is|so)(?: |$))+" + UNIT + "(?: e| te| me| a)?(?: koto| hobe| hoy)*$").matcher(t);
        if (!m.find()) return null;
        BigDecimal v = value(m.group(1), m.group(2));
        if (v == null || m.group(2) == null && v.compareTo(new BigDecimal(1000)) < 0) return null;
        String to = m.group(3), from = m.group(2);
        BigDecimal by = value("1", to), r = v.divide(by, 4, RoundingMode.HALF_UP);
        if (from != null && value("1", from).compareTo(by) == 0) return null;
        String name = to.charAt(0) == 'l' ? "lakh" : to.charAt(0) == 'c' ? "crore" : to.charAt(0) == 'm' ? "million" : to.charAt(0) == 'b' ? "billion" : "thousand";
        String said = r.compareTo(new BigDecimal(1000)) >= 0 && r.stripTrailingZeros().scale() <= 0 ? Amounts.commas(r.longValue()) : plain(r);
        if (r.signum() == 0) return null;
        return v.stripTrailingZeros().scale() > 0 ? new String[] {"=", said + " " + name} : new String[] {"=", said + " " + name, Amounts.commas(v.longValueExact())};
    }

    private static BigDecimal value(String n, String u) {
        BigDecimal v = new BigDecimal(n.replace(",", ""));
        if (u != null) v = v.multiply(new BigDecimal(u.charAt(0) == 'k' || u.startsWith("t") ? 1000L : u.charAt(0) == 'l' ? 100000L : u.charAt(0) == 'c' ? 10000000L : u.charAt(0) == 'm' ? 1000000L : 1000000000L));
        return v.signum() <= 0 || v.compareTo(new BigDecimal("999999999999")) > 0 ? null : v;
    }

    // ---------- gratuity, part of a month ----------
    /** All plain amounts of the text ({value as typed + unit, start, end}) that are no part of a date, a clock time, a percent or a phone number. */
    private static List<String[]> amounts(String t) {
        List<String[]> o = new ArrayList<>();
        Matcher m = NUM.matcher(t);
        while (m.find()) o.add(new String[] {amount(m.group(1), m.group(2)), "" + m.start(), "" + m.end(), SalaryMath.n(m.group(1), m.group(2)).toPlainString()});
        return o;
    }

    private static final BigDecimal MONTH_MOST = new BigDecimal(500000);              // more than that is a year's pay, whatever the sentence says

    static String[] pay(String text, Calendar now) {
        String t = low(text);
        if (Rx.of("\\b(annum|yearly|annual|annually|lpa|p\\.?a|bochore|bochhore|ctc|package)\\b").matcher(t).find()) return null;                // a year's figure is no month's pay
        if (t.indexOf("gratuity") >= 0) {
            if (Rx.of("\\b(gross|net|salary)\\b").matcher(t).find()) return null;                                                          // it is worked out on the basic
            Matcher y = Rx.of("(?<![\\w.,/-])(\\d{1,2}) ?(?:years?|yrs?|bochor|bochhor|bachhor)\\b(?: ?(?:and |ar )?(\\d{1,2}) ?(?:months?|mash|maas))?").matcher(t);
            if (!y.find()) return null;
            String rest = t.substring(0, y.start()) + ";" + t.substring(y.end());
            List<String[]> a = amounts(rest);
            if (a.size() != 1 || new BigDecimal(a.get(0)[3]).compareTo(new BigDecimal(1000)) < 0 || rest.replaceAll("\\D", "").length() != a.get(0)[0].replaceAll("\\D", "").length()) return null;
            return More.pay("gratuity " + a.get(0)[0] + " " + y.group(1) + " years" + (y.group(2) == null ? "" : " " + y.group(2) + " months"));
        }
        if (Rx.of("\\b(advance|bonus|release|allowance|incentive|reimburse\\w*|hotel|rent|fees?|loan)\\b").matcher(t).find()) return null;
        boolean cut = Rx.of("\\b(lop|lwp|absent|kamai|loss of pay)\\b").matcher(t).find(), money = Rx.of("\\b(salary|sal|wages?|beton|maine|basic|gross|days? pay|encash(?:ment)?)\\b").matcher(t).find() || Rx.of("\\d ?(?:k|lakhs?)?(?: ?/ ?| per | a )?(?:month|pm|mashe|monthly)\\b").matcher(t).find();
        Matcher j = Rx.of("\\b(join\\w*|doj|last (?:working )?day|lwd|relieved|reliev\\w*)(?: date)?(?: on| from| is| was| korlam| korechi| korbe| korchhe| korche| hobe| :| -)* " + DateMath.D + "\\b").matcher(t);
        if (!money && !cut) return null;
        if (j.find()) {
            Calendar c = DateMath.d(j, 2, now, false);
            String side = t.substring(0, j.start()) + " ; " + t.substring(j.end());
            List<String[]> a = amounts(side);
            if (c == null || a.size() != 1 || new BigDecimal(a.get(0)[3]).compareTo(new BigDecimal(1000)) < 0 || new BigDecimal(a.get(0)[3]).compareTo(MONTH_MOST) > 0 || a.get(0)[0].replaceAll("\\D", "").length() != side.replaceAll("\\D", "").length()) return null;
            if (Math.abs(c.getTimeInMillis() - now.getTimeInMillis()) > 120L * 86400000) return null;                                // years ago: nobody asks for that month's pay now
            int last = c.getActualMaximum(Calendar.DATE), d = c.get(Calendar.DATE), days = j.group(1).startsWith("join") || j.group(1).equals("doj") ? last - d + 1 : d;
            if (days == last) return null;
            return new String[] {days + " of " + last + " days =", SalaryMath.f(new BigDecimal(a.get(0)[3]).multiply(new BigDecimal(days)).divide(new BigDecimal(last), 0, RoundingMode.HALF_UP))};
        }
        if (Rx.of("\\b(por|pore|moddhe|within|late|deri|ago|age|agei|after|before|by|theke|notice|advance|every|protidin|daily)\\b").matcher(t).find()) return null;
        if (!cut && !Rx.of("\\b(salary|sal|wages?|beton|maine|basic|gross|days? pay|encash(?:ment)?|worked|kaj)\\b").matcher(t).find()) return null;
        if (Rx.of("\\b(in|for next|next) \\d+ (?:days?|din)\\b(?! month)").matcher(t).find()) return null;                                              // "salary will come in 2 days"
        t = Rx.of("(\\d{1,2}) ?(?:of|out of|/) ?(28|29|30|31|26) ?(?:days?|din)\\b").matcher(t).replaceFirst("$1 days $2 days month");
        String of = null;
        Matcher k = Rx.of(",? ?\\(?(?:in a |for a |of a |month of )?\\b(28|29|30|31|26)(?: days?)?(?: er| diner)? ?(?:month|mash|mase|days? month)\\b\\)?").matcher(t);
        if (k.find()) { of = k.group(1); t = (t.substring(0, k.start()) + t.substring(k.end())).trim(); }
        Matcher hf = Rx.of("\\b(?:half|adha|aadha|adh) ?(?:a )?(?:day|din)\\b").matcher(t);
        if (cut && hf.find()) {
            List<String[]> a = amounts(t);
            if (a.size() != 1 || new BigDecimal(a.get(0)[3]).compareTo(new BigDecimal(1000)) < 0) return null;
            String[] r = {"to cut, month of", "", "", ""};
            int[] k3 = {30, 31, 26};
            for (int i = 0; i < 3; i++) r[i + 1] = k3[i] + " days: " + SalaryMath.f(new BigDecimal(a.get(0)[3]).divide(new BigDecimal(2 * k3[i]), 0, RoundingMode.HALF_UP));
            return r;
        }
        Matcher d = Rx.of("(?<![\\w.,/-])(\\d{1,2}) ?(?:days?|din|diner|dine)\\b").matcher(t);
        if (!d.find()) return null;
        String days = d.group(1), rest = t.substring(0, d.start()) + ";" + t.substring(d.end());
        if (rest.length() - rest.indexOf(';') > 36) return null;
        List<String[]> a = amounts(rest);
        if (a.size() != 1 || new BigDecimal(a.get(0)[3]).compareTo(new BigDecimal(1000)) < 0 || rest.replaceAll("\\D", "").length() != a.get(0)[0].replaceAll("\\D", "").length()) return null;
        if (new BigDecimal(a.get(0)[3]).compareTo(MONTH_MOST) > 0) return null;
        String[] r = More.pay(days + " days salary " + a.get(0)[0]);
        if (r != null && cut) r[0] = "to cut, month of";
        if (r == null || of == null) return r;
        for (int i = 1; i < r.length; i++) if (r[i].startsWith(of + " days: ")) return new String[] {r[0], r[i]};
        int n = Integer.parseInt(days), full = Integer.parseInt(of);
        return n > full ? null : new String[] {"month of", of + " days: " + SalaryMath.f(new BigDecimal(a.get(0)[3]).multiply(new BigDecimal(n)).divide(new BigDecimal(full), 0, RoundingMode.HALF_UP))};
    }

    static String[] emi(String text) {
        String t = low(text);
        if (!Rx.of("\\b(emi|loan|instal?lments?|kisti)\\b").matcher(t).find()) return null;
        if (t.indexOf('%') < 0 && !Rx.of("percent|per cent|pct").matcher(t).find()) t = Rx.of("(?:\\bat|@) ?(\\d{1,2}+(?:\\.\\d{1,2}+)?+)(?![\\d.])(?! ?(?:am|pm|:|/|k\\b|lakh|lac|cr|year|yr|month|st\\b|nd\\b|rd\\b|th\\b|every|tarikh))").matcher(t).replaceFirst("$1%");
        if (t.indexOf('%') < 0 && !Rx.of("percent|per cent|pct").matcher(t).find()) t = Rx.of("\\b(?:interest|rate|roi)(?: of| is| at|:|=)* ?(\\d{1,2}+(?:\\.\\d{1,2}+)?+)(?![\\d.])(?! ?(?:k\\b|lakh|lac|cr|year|yr|month|st\\b|nd\\b|rd\\b|th\\b))").matcher(t).replaceFirst("$1%");
        t = t.replace("@", " ").replaceAll(" +", " ");
        return More.emi(Rx.of("\\bemi\\b").matcher(t).find() ? t : "emi " + t);
    }

    // ---------- "bill 2350 divide by 5 ppl", "amra 8 jon koto kore" ----------
    static String[] split(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("(\\d) ?(?:hazar|hajar|thousand)\\b", "$1k").replaceAll("[?.! ]+$", "");
        if (t.length() > 90) t = t.substring(t.length() - 90);
        String[] say = {"dui", "tin", "char", "panch", "choy", "chhoy", "sat", "aat", "noy", "dosh", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};
        for (int i = 0; i < say.length; i++) if (t.contains(say[i])) t = Rx.of("\\b" + say[i] + "(?= (?:jon|ppl|people|persons?|friends|of us)\\w*\\b)").matcher(t).replaceAll("" + (i < 5 ? i + 2 : i < 10 ? i + 1 : i - 8));
        t = t.replaceAll(" half half$| adha adha$| fifty fifty$| 50 50$", " split 2 jon");
        // an amount for each one already ("300 per head 40 jon", "dinner 500 kore 4 jon"), a room number, or friends beside herself: how many pay is not clear
        if (Rx.of("(?:\\d|k|lakh) ?(?:/-|rs|taka)? (?:each|per head|per person|pp|matha ?pichu|kore)\\b(?! split)").matcher(t).find() && !Rx.of("(?:jon\\w*|ppl|people|persons?|members?|friends|of us) (?:each|per head|per person|matha ?pichu|koto kore)|(?:we (?:r|are|were)|amra) \\d{1,2},? (?:so )?(?:per head|each|per person|matha ?pichu)|\\bbill\\b.*(?:per head|matha ?pichu|per person)$").matcher(t).find()
                || Rx.of("\\b(?:room|flat|seat|table|bus|gate|house|floor|no|block)\\b").matcher(t).find()
                || Rx.of("\\b(?:friends|bondhu\\w*)\\b").matcher(t).find() && Rx.of("\\b(?:with|me|ami|amar|amr|sathe|niye|my)\\b").matcher(t).find()) return null;
        if (!Rx.of("\\b(split|divided?|bhag|vag|bhaag|shared?|among|amongst|per head|per person|matha ?pichu|koto kore|each)\\b|\\b(?:bill|dinner|lunch|cab|khabar|pizza|chanda|party)\\b.*\\d ?jon(?: e)?$").matcher(t).find()) return null;
        Matcher p = Rx.of("(?<![\\w.,/-])(\\d{1,2}) ?(?:jon\\w*|ppl|people|persons?|friends|of us|bondhu\\w*|members?)\\b").matcher(t);
        int from, to;
        String n;
        if (p.find()) { n = p.group(1); from = p.start(); to = p.end(); }
        else if ((p = Rx.of("\\b(?:among|amongst|by|into|between) (\\d{1,2})$").matcher(t)).find()) { n = p.group(1); from = p.start(1); to = p.end(1); }
        else if ((p = Rx.of("\\b(?:we (?:r|are|were)|amra|total) (\\d{1,2}),? (?:so )?(?:per head|each|koto kore|matha ?pichu|per person)").matcher(t)).find()) { n = p.group(1); from = p.start(1); to = p.end(1); }
        else return null;
        String rest = t.substring(0, from) + ";" + t.substring(to);
        List<String[]> a = amounts(rest);
        if (a.size() != 1 || rest.replaceAll("\\D", "").length() != a.get(0)[0].replaceAll("\\D", "").length() || rest.length() - rest.indexOf(';') > 30) return null;
        return More.split(a.get(0)[0] + " split " + n);
    }

    // ---------- "in 9:42 am out 7:18 pm", "10 am to 7 pm minus 1 hr lunch" ----------
    static String[] hours(String text) {
        String t = low(text);
        if (!Rx.of("\\d ?[ap]\\.?m\\b|\\d:\\d|ghonta|\\bhours?\\b|\\bhrs?\\b|\\bshift\\b|\\bduty\\b|\\boffice\\b|theke").matcher(t).find()) return null;
        t = t.replaceAll("\\b([ap])\\.m\\.?", "$1m");
        // "sokal 11 ta theke bikel 4.30": the part of the day says am or pm
        Matcher q = Rx.of("\\b(sokal|shokal|bhor|dupur|bikel|bikal|sondhe|sondhye|sondha|shondhe|rat|raat|night|morning|evening|afternoon)e?(?: at)? (\\d{1,2})(?:[:.](\\d{2}))?(?: ?(?:ta|tay|te|tar|to)\\b)?(?! ?(?:am|pm))").matcher(t);
        StringBuffer sb = new StringBuffer();
        while (q.find()) {
            int h = Integer.parseInt(q.group(2));
            String w = q.group(1);
            boolean am = w.endsWith("okal") || w.equals("bhor") || w.equals("morning") || w.equals("dupur") && h == 11 || (w.equals("rat") || w.equals("raat") || w.equals("night")) && (h == 12 || h < 5);
            q.appendReplacement(sb, h + (q.group(3) == null ? "" : ":" + q.group(3)) + (am ? " am" : " pm"));
        }
        q.appendTail(sb);
        t = sb.toString();
        boolean about = Rx.of("\\b(shift|duty|office)\\b").matcher(t).find() && !Rx.of("\\d ?(?:hours?|hrs?|ghonta)$").matcher(t).find();
        t = t.replaceAll("(?:,? (?:mot ghonta|so hours|how many hrs|how many hours|total hours?|working hours|travel time|duration|hours|hrs|how long|koto ghonta|koto hours?|kotokhon|kotokkhon))+$", "");
        int less = 0;
        Matcher m = Rx.of(",? ?\\(?(?:(?:minus|less|without|excluding|with|baad|bad|and|-|\\+) )?(\\d{1,2}(?:\\.5)?|half|ek|one|an?) ?(?:an )?(hours?|hrs?|ghonta|mins?|minutes?)(?: er)? (?:lunch|break|tiffin)(?: break)?(?: baad| bad| diye| minus| less)*\\)?$").matcher(t);
        if (m.find()) {
            String n = m.group(1);
            double v = n.equals("half") ? 0.5 : Character.isDigit(n.charAt(0)) ? Double.parseDouble(n) : 1;
            less = (int) Math.round(m.group(2).startsWith("m") ? v : v * 60);
            t = t.substring(0, m.start());
        }
        t = t.replaceAll(" (?:koto ghonta|koto hours?|kotokhon|kotokkhon|how many hours|how long|total hours?|duty|shift|training|overtime|ot|work|working|kaj)$", "");
        t = Rx.of("\\bin (?:time |at |- ?|: ?)?(\\d{1,2}(?:[:.]\\d{2})? ?(?:am|pm)?),? ?(?:and |ar |- ?)?(?:punch )?out (?:time |at |- ?|: ?)?").matcher(t).replaceFirst("$1 to ");
        t = Rx.of("\\b(?:came|come|esechi|esechilo|entered|reached|leaves?|departs?|starts?)(?: in)?(?: at)? (\\d{1,2}(?:[:.]\\d{2})? ?(?:am|pm)),? ?(?:and |ar )?(?:left|leaves|went|reaches|arrives|ends?|gelo|out)(?: at)? (?=\\d)").matcher(t).replaceFirst("$1 to ");
        t = Rx.of("(\\d ?(?:am|pm)),? (?:chhare|chharbe|chare|charbe),? (?:pouchhay|pouchay|pouchhabe|pouchabe|reaches|reach) (?=\\d)").matcher(t).replaceFirst("$1 to ");
        if (about || less > 0) t = Rx.of("(?<![\\d.:/])(\\d{1,2}) ?(?:to|-|theke) ?(\\d{1,2})$").matcher(t).replaceFirst("$1:00 to $2:00");             // "9 to 6 with 1 hr lunch"
        int g = More.gap(t);
        if (g < 0 || less >= g) return null;
        return new String[] {less > 0 ? "less " + More.span(less) + " =" : "=", More.span(g - less)};
    }

    // ---------- dates ----------
    private static final String MON = DateMath.M;

    static String[] date(String text, Calendar now) {
        if (!Rx.of("(?i)\\d[/.-]\\d|\\b(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)|days?\\b|\\bdin\\b|months?\\b|weeks?\\b|mash\\b").matcher(text).find()) return null;
        String t = low(text).replaceAll(" ?,(?= )", "").replaceAll("(?: (?:total|so|his|her|now|till now|till date|ekhon|mot))*(?: (?:service|experience|age|boyosh|boyos|tenure))+(?: here| so far| ekhane| now)*$", "");
        t = t.replaceAll("(?:,? (?:last day|last working day|kon din|which day|ki bar|kobe|koto tarikh))+$", "").replaceAll("\\b(leave|chuti|chhuti|holiday|off) (?:nebo|nibo|niyechi|lagbe|chai|thakbo|thakbe|e|e jabo|e thakbo|chilo|apply korlam|apply korbo|din|please)$", "$1");
        t = Rx.of("\\bbetween (.{4,16}) (?:and|ar|&) ").matcher(t).replaceFirst("$1 to ");
        // "joined 6 july 2026, 6 months probation", "fd 1 dec 2026 te korechi 18 months por mature": counted from the date that is written
        Matcher f = Rx.of("(?<![\\d/.-])" + DateMath.D + "(?: te| e| theke)?(?: (?:korechi|korlam|kinechi|niyechi|start|started|suru|shuru|dilam|diyechi|joined|join|opened|khulechi)){0,2} (\\d{1,3}) ?" + DateMath.U + "(?: (?:probation|notice)(?: period)?(?: ends?| over| shesh)?| (?:por|pore|later|baad|bade)(?: \\w+)?)$").matcher(t);
        if (f.find()) {
            int end = 0;
            for (int i = 1; i <= 9; i++) end = Math.max(end, f.end(i));
            return DateMath.find(f.group(10) + " " + f.group(11) + " from " + t.substring(f.start(), end), now);
        }
        Matcher m = Rx.of("\\b(?:how many )?(?:working|office|kajer) days? (?:in|of|er) " + MON + ",?(?: (\\d{4}))?$").matcher(t);
        if (!m.find()) m = Rx.of("\\b" + MON + "(?: (\\d{4}))?(?: te| e| er| mashe| month e)*(?: koto(?: gulo)?)? (?:working|office|kajer) days?(?: ache| koto)*$").matcher(t);
        m.reset();
        if (m.find()) {
            Calendar c = (Calendar) now.clone();
            c.set(Calendar.DATE, 1);
            int mo = Remind.M.get(m.group(1));
            if (m.group(2) != null) c.set(Calendar.YEAR, Integer.parseInt(m.group(2)));
            else if (mo < now.get(Calendar.MONTH) - 2) c.add(Calendar.YEAR, 1);
            c.set(Calendar.MONTH, mo);
            String s = " " + m.group(1) + " " + c.get(Calendar.YEAR);
            return DateMath.find("1" + s + " to " + c.getActualMaximum(Calendar.DATE) + s, now);
        }
        m = Rx.of("\\b(?:since|from|joined(?: in)?|joining|doj|working since) " + MON + ",? (\\d{4})$").matcher(t);
        if (m.find()) return DateMath.find("since 1 " + m.group(1) + " " + m.group(2), now);
        m = Rx.of("\\bjoin(?:ed|ing)?(?: korechen| korechi| korechilo| korechilam| korechhen| korlam| korlo| korechhe| koreche| korechish| koren)? ((?:\\d{1,2}(?:st|nd|rd|th)? " + MON + ",? \\d{4})|\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{4})(?: e| te| a)?$").matcher(t);
        if (m.find()) return DateMath.find("joined on " + m.group(1), now);
        // "5 jan theke 20 jan koto din": a stretch, not the days left until its end
        String r = t.replaceAll("(?: koto din| kotodin| how many days| total days| koto diner)(?: hobe| hoy| er)?$", "");
        if (!r.equals(t) && Rx.of(DateMath.RANGE.pattern()).matcher(r).find()) return DateMath.find(r, now);
        return text.trim().toLowerCase(Locale.ROOT).equals(t) ? null : DateMath.find(t, now);
    }

    // ---------- "total sabji 210 mach 480 dim 84", "uber 236 + lunch 410 =" ----------
    static String total(String before) {
        int nl = before.lastIndexOf('\n') + 1;
        String l = before.substring(nl).trim();
        if (Rx.of("(?i)\\b(salary|ctc|gross|basic|provision|strength|headcount|male|female|payout|budget|due|dues|paid|pay|used|taken|left|baki|present|absent|approved|claim\\w*|kata|deduct\\w*|last|previous|target|achieved|leave|fixed|variable|beton|staff|employees?|collection|received|invested|limit|out of|theke)\\b").matcher(l).find()) return null;       // a total and its own parts
        Matcher m = Rx.of("(?i)^(?:total|mot|all total)(?: koto| khoroch| holo| hoyeche| bill| cost|:| -)* (?=\\D{0,20}\\d)(.+\\d)$").matcher(l);
        if (m.find()) {
            List<String[]> a = amounts(m.group(1).toLowerCase(Locale.ROOT));
            BigDecimal rest = BigDecimal.ZERO;
            for (int i = 1; i < a.size(); i++) rest = rest.add(new BigDecimal(a.get(i)[3]));
            if (a.size() > 2 && new BigDecimal(a.get(0)[3]).compareTo(rest) < 0) return m.group(1) + " total";
        }
        if (l.endsWith("=") && l.indexOf('+') > 0 && Rx.of("\\p{L}").matcher(l).find()) return l.substring(0, l.length() - 1).trim() + " total";
        return null;
    }
}
