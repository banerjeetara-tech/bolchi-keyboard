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
        String s = t.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (s.length() > 130) s = s.substring(s.indexOf(' ', s.length() - 130) + 1);
        s = s.replaceAll("(\\d) ?(?:thousand|hazar|hajar|hazaar|hajaar)\\b", "$1k").replaceAll("[?.! ]+$", "");
        return s.replaceAll("(?: (?:mane|means))?(?: (?:mashe|month e|per month|monthly|ekhane|here))?(?: (?:koto|kotota|how much|ki|kobe|hobe|hoy|holo|hochhe|hochche|hocche|bolo|bolben|please|pls|plz|dekho|dekhun))+$", "").trim();
    }

    private static String amount(String n, String u) { return n + (u == null ? "" : u); }

    // ---------- hike, percent, a month, a year ----------
    static String[] sum(String text) {
        String t = low(text);
        Matcher m = Rx.of("(?<![\\w.,/-])" + N + " (?:to|theke|thekey|->) " + N + "(?: hole| holo| hoyeche| koto| how much)* ?(?:%|percent)(?: " + RISE + ")?$").matcher(t);
        if (m.find()) return SalaryMath.find("hike from " + amount(m.group(1), m.group(2)) + " to " + amount(m.group(3), m.group(4)));
        m = Rx.of("(?<![\\d.,])(\\d+(?:\\.\\d+)?) ?lpa(?: er| r)?(?: upor| opor| upore| with| \\+| plus)* (\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent) " + RISE + "$").matcher(t);
        String base = null, pc = null;
        if (m.find()) { base = m.group(1); pc = m.group(2); }
        else if ((m = Rx.of("(?<![\\d.,])(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent) " + RISE + " (?:on|over|er upor) (?:ctc )?(\\d+(?:\\.\\d+)?) ?lpa$").matcher(t)).find()) { base = m.group(3); pc = m.group(1); }
        if (base != null) {
            BigDecimal b = new BigDecimal(base), x = b.multiply(new BigDecimal(pc)).divide(SalaryMath.H);
            return new String[] {"after hike", plain(b.add(x)) + " LPA", "+" + plain(x) + " LPA"};
        }
        m = Rx.of("(?<![\\d.,])(\\d+(?:\\.\\d+)?) ?(?:-|to|theke) ?(\\d+(?:\\.\\d+)?) ?lpa$").matcher(t);
        if (m.find()) {
            BigDecimal a = month(m.group(1), "l"), b = month(m.group(2), "l");
            return a.compareTo(b) >= 0 ? null : new String[] {"a month", SalaryMath.f(a) + " to " + SalaryMath.f(b)};
        }
        m = Rx.of("(?<![\\w.,/-])" + N + " (?:er |r |ta )?(?:upor|opor|upore|opore|on|with|\\+) (?:a )?(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent)(?: " + RISE + ")?$").matcher(t);
        if (m.find()) return SalaryMath.find(m.group(3) + "% hike on " + amount(m.group(1), m.group(2)));
        m = Rx.of("\\b(?:present|current|old|ekhon|now|basic|salary|ctc|gross|beton|maine)(?: salary| ctc| basic| gross| pay| is| ta| holo)* " + N + ",? ?(?:and |ar |with )?" + RISE + " (?:of |hobe |dile |holo )?(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent)$").matcher(t);
        if (m.find()) return SalaryMath.find(m.group(4) + "% " + m.group(3) + " on " + amount(m.group(1), m.group(2)));
        m = Rx.of("(?<![\\w.,/-])" + N + " (?:er |ta |te )?(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent) (barle|barbe|barale|baralo|barano|barabe|beshi|increase korle|hike korle|hike dile|hike pele|hike hole|increment dile|increment pele|increment hole|komle|kombe|komale|komalo|kom|cut korle)$").matcher(t);
        if (m.find()) return SalaryMath.find(m.group(3) + "% " + (m.group(4).startsWith("kom") || m.group(4).startsWith("cut") ? "cut" : "hike") + " on " + amount(m.group(1), m.group(2)));
        m = Rx.of("(?<![\\w.,/-])" + N + " (?:er|r) (\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent)$").matcher(t);
        if (m.find()) return SalaryMath.find(m.group(3) + "% of " + amount(m.group(1), m.group(2)));
        m = Rx.of("(?<![\\w.,/-])" + N + " ?(?:/ ?|per |a |every |prati )?(?:month|mashe|mash|monthly|pm)$").matcher(text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("[?.! ]+$", ""));
        if (m.find()) {
            BigDecimal a = SalaryMath.n(m.group(1), m.group(2));
            if (a.compareTo(new BigDecimal(1000)) < 0 || SalaryMath.year(m.group(1), m.group(2))) return null;
            BigDecimal y = a.multiply(new BigDecimal(12));
            boolean pay = !Rx.of("\\b(rent|emi|fees?|loan|bhara|bill|kisti|installment|instalment|maid|sip|school)\\b").matcher(t).find() && y.compareTo(new BigDecimal(100000)) >= 0;
            return pay ? new String[] {"a year", SalaryMath.f(y), plain(y.divide(new BigDecimal(100000), 2, RoundingMode.HALF_UP)) + " LPA"} : new String[] {"a year", SalaryMath.f(y)};
        }
        m = Rx.of("\\b(?:ctc|package|annual|yearly)(?: salary| ctc| package| ta| is| of| hobe| =| :)* " + N + "$").matcher(t);
        if (m.find() && m.group(2) != null && !m.group(2).equals("k")) return new String[] {"a month", SalaryMath.f(month(m.group(1), m.group(2)))};
        return text.trim().toLowerCase(Locale.ROOT).equals(t) ? null : SalaryMath.find(t);                 // only the question words were in the way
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
        m = Rx.of("(?<![\\w.,/-])(?:rs\\.? ?|inr )?(\\d[\\d,]*(?:\\.\\d+)?) ?" + UNIT + "?(?: ta)? (?:(?:in|to|into|ke|mane|means|is|=|koto|how many|how much|hole)(?: |$))+" + UNIT + "(?: e| te| me| a)?(?: koto| hobe| hoy)*$").matcher(t);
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

    static String[] pay(String text, Calendar now) {
        String t = low(text);
        if (t.indexOf("gratuity") >= 0) {
            Matcher y = Rx.of("(?<![\\w.,/-])(\\d{1,2}) ?(?:years?|yrs?|bochor|bochhor|bachhor)\\b(?: ?(?:and |ar )?(\\d{1,2}) ?(?:months?|mash|maas))?").matcher(t);
            if (!y.find()) return null;
            String rest = t.substring(0, y.start()) + ";" + t.substring(y.end());
            List<String[]> a = amounts(rest);
            if (a.size() != 1 || new BigDecimal(a.get(0)[3]).compareTo(new BigDecimal(1000)) < 0 || rest.replaceAll("\\D", "").length() != a.get(0)[0].replaceAll("\\D", "").length()) return null;
            return More.pay("gratuity " + a.get(0)[0] + " " + y.group(1) + " years" + (y.group(2) == null ? "" : " " + y.group(2) + " months"));
        }
        if (!Rx.of("\\b(salary|sal|pay|wages?|beton|maine|basic|gross|lop|encash(?:ment)?)\\b").matcher(t).find()) return null;
        Matcher j = Rx.of("\\b(join\\w*|doj|last (?:working )?day|lwd|resign\\w*|release\\w*)(?: date)?(?: on| from| is| was| korlam| korechi| korbe| korchhe| korche| hobe| :| -)* " + DateMath.D + "\\b(?:,| e| te| theke| and)*(.*)$").matcher(t);
        if (j.find()) {
            Calendar c = DateMath.d(j, 2, now, false);
            List<String[]> a = amounts(j.group(11));
            if (c == null || a.size() != 1 || new BigDecimal(a.get(0)[3]).compareTo(new BigDecimal(1000)) < 0 || a.get(0)[0].replaceAll("\\D", "").length() != j.group(11).replaceAll("\\D", "").length()) return null;
            if (Math.abs(c.getTimeInMillis() - now.getTimeInMillis()) > 120L * 86400000) return null;                                // years ago: nobody asks for that month's pay now
            int last = c.getActualMaximum(Calendar.DATE), d = c.get(Calendar.DATE), days = j.group(1).startsWith("join") || j.group(1).equals("doj") ? last - d + 1 : d;
            if (days == last) return null;
            return new String[] {days + " of " + last + " days =", SalaryMath.f(new BigDecimal(a.get(0)[3]).multiply(new BigDecimal(days)).divide(new BigDecimal(last), 0, RoundingMode.HALF_UP))};
        }
        if (Rx.of("\\b(por|pore|moddhe|within|late|deri|ago|age|agei|after|before|by|theke|notice|advance|every|protidin|daily)\\b").matcher(t).find()) return null;
        String of = null;
        Matcher k = Rx.of(",? ?\\(?(?:in a |for a |of a |month of )?\\b(28|29|30|31|26)(?: days?)?(?: er| diner)? ?(?:month|mash|mase|days? month)\\b\\)?").matcher(t);
        if (k.find()) { of = k.group(1); t = (t.substring(0, k.start()) + t.substring(k.end())).trim(); }
        Matcher d = Rx.of("(?<![\\w.,/-])(\\d{1,2}) ?(?:days?|din|diner|dine)\\b").matcher(t);
        if (!d.find()) return null;
        String days = d.group(1), rest = t.substring(0, d.start()) + ";" + t.substring(d.end());
        if (rest.length() - rest.indexOf(';') > 36) return null;
        List<String[]> a = amounts(rest);
        if (a.size() != 1 || new BigDecimal(a.get(0)[3]).compareTo(new BigDecimal(1000)) < 0 || rest.replaceAll("\\D", "").length() != a.get(0)[0].replaceAll("\\D", "").length()) return null;
        String[] r = More.pay(days + " days salary " + a.get(0)[0]);
        if (r == null || of == null) return r;
        for (int i = 1; i < r.length; i++) if (r[i].startsWith(of + " days: ")) return new String[] {"month of", r[i]};
        int n = Integer.parseInt(days), full = Integer.parseInt(of);
        return n > full ? null : new String[] {"month of", of + " days: " + SalaryMath.f(new BigDecimal(a.get(0)[3]).multiply(new BigDecimal(n)).divide(new BigDecimal(full), 0, RoundingMode.HALF_UP))};
    }

    static String[] emi(String text) {
        String t = low(text);
        if (!Rx.of("\\b(emi|loan|instal?lments?|kisti)\\b").matcher(t).find()) return null;
        if (t.indexOf('%') < 0 && !Rx.of("percent|per cent|pct").matcher(t).find()) t = Rx.of("(?:\\bat|@) ?(\\d{1,2}(?:\\.\\d{1,2})?)(?! ?(?:am|pm|:|k|lakh|lac|cr|year|yr|month|\\d))").matcher(t).replaceFirst("$1%");
        t = t.replace("@", " ").replaceAll(" +", " ");
        return More.emi(Rx.of("\\bemi\\b").matcher(t).find() ? t : "emi " + t);
    }

    // ---------- "bill 2350 divide by 5 ppl", "amra 8 jon koto kore" ----------
    static String[] split(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("(\\d) ?(?:hazar|hajar|thousand)\\b", "$1k").replaceAll("[?.! ]+$", "");
        if (t.length() > 90) t = t.substring(t.length() - 90);
        if (!Rx.of("\\b(split|divided?|bhag|vag|bhaag|shared?|among|amongst|per head|per person|matha ?pichu|koto kore|each)\\b").matcher(t).find()) return null;
        Matcher p = Rx.of("(?<![\\w.,/-])(\\d{1,2}) ?(?:jon\\w*|ppl|people|persons?|friends|of us|bondhu\\w*|members?)\\b").matcher(t);
        int from, to;
        String n;
        if (p.find()) { n = p.group(1); from = p.start(); to = p.end(); }
        else if ((p = Rx.of("\\b(?:among|amongst|by|into|between) (\\d{1,2})$").matcher(t)).find()) { n = p.group(1); from = p.start(1); to = p.end(1); }
        else return null;
        String rest = t.substring(0, from) + ";" + t.substring(to);
        List<String[]> a = amounts(rest);
        if (a.size() != 1 || rest.replaceAll("\\D", "").length() != a.get(0)[0].replaceAll("\\D", "").length() || rest.length() - rest.indexOf(';') > 30) return null;
        return More.split(a.get(0)[0] + " split " + n);
    }

    // ---------- "in 9:42 am out 7:18 pm", "10 am to 7 pm minus 1 hr lunch" ----------
    static String[] hours(String text) {
        String t = low(text).replaceAll("\\b([ap])\\.m\\.?", "$1m");
        int less = 0;
        Matcher m = Rx.of(",? ?\\(?(?:(?:minus|less|without|excluding|with|baad|bad|and|-|\\+) )?(\\d{1,2}(?:\\.5)?|half|ek|one|an?) ?(?:an )?(hours?|hrs?|ghonta|mins?|minutes?)(?: er)? (?:lunch|break|tiffin)(?: break)?(?: baad| bad| diye| minus| less)*\\)?$").matcher(t);
        if (m.find()) {
            String n = m.group(1);
            double v = n.equals("half") ? 0.5 : Character.isDigit(n.charAt(0)) ? Double.parseDouble(n) : 1;
            less = (int) Math.round(m.group(2).startsWith("m") ? v : v * 60);
            t = t.substring(0, m.start());
        }
        t = t.replaceAll(" (?:koto ghonta|koto hours?|kotokhon|kotokkhon|how many hours|how long|total hours?|duty|shift|training|overtime|ot|work|working|kaj)$", "");
        t = Rx.of("\\bin (?:time |at |- ?|: ?)?(\\d{1,2}(?:[:.]\\d{2})? ?(?:am|pm)?),? ?(?:and |ar |- ?)?out (?:time |at |- ?|: ?)?").matcher(t).replaceFirst("$1 to ");
        int g = More.gap(t);
        if (g < 0 || less >= g) return null;
        return new String[] {less > 0 ? "less " + More.span(less) + " =" : "=", More.span(g - less)};
    }

    // ---------- dates ----------
    private static final String MON = DateMath.M;

    static String[] date(String text, Calendar now) {
        String t = low(text);
        t = t.replaceAll("(?:,? (?:last day|last working day|kon din|which day|ki bar|kobe|koto tarikh))+$", "").replaceAll("\\b(leave|chuti|chhuti|holiday|off) (?:nebo|nibo|niyechi|lagbe|chai|thakbo|thakbe|e|e jabo|e thakbo|chilo|apply korlam|apply korbo|din|please)$", "$1");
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
        Matcher m = Rx.of("(?i)^(?:total|mot|all total)(?: koto| khoroch| holo| hoyeche| bill| cost|:| -)* (?=\\D{0,20}\\d)(.+\\d)$").matcher(l);
        if (m.find() && amounts(m.group(1).toLowerCase(Locale.ROOT)).size() > 1) return m.group(1) + " total";
        if (l.endsWith("=") && l.indexOf('+') > 0 && Rx.of("\\p{L}").matcher(l).find()) return l.substring(0, l.length() - 1).trim() + " total";
        return null;
    }
}
