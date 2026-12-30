package com.tara.bolchi;

import java.math.*;
import java.util.*;
import java.util.regex.*;

/**
 * sums written in words at the end of a message ("12% of 45000", "10% hike on 45000", "from 45000
 * to 54000", "12 LPA"). Returns {label, value} or null.
 */
public final class SalaryMath {
    static final String A =
            "(?:rs\\.? ?|inr |₹ ?)?(\\d[\\d,]*(?:\\.\\d+)?) ?(k|lakhs?|lacs?|l|crores?|cr)?";
    static final Pattern
            OF =
                    Pattern.compile(
                            "(?<![\\d.,\u2013-])(?<!\\dto )(?<!\\d to )(\\d+(?:\\.\\d+)?) ?(?:%|percent|per cent|pct) (?:of|er|on) (?:the"
                                + " )?(?:basic |salary |ctc |gross |fixed )?"
                                    + A
                                    + "$"),
            HIKE =
                    Pattern.compile(
                            "(?<![\\d.,\u2013-])(?<!\\dto )(?<!\\d to )(\\d+(?:\\.\\d+)?) ?(?:%|percent|per cent)"
                                + " (hike|increment|increase|raise|revision|bonus|deduction|cut|discount|less|kom|beshi)"
                                + " (?:on|of|over|from|in|er upor|upor) (?:the )?(?:basic |salary"
                                + " |ctc |gross |fixed |current )*"
                                    + A
                                    + "$"),
            HIKE2 =
                    Pattern.compile(
                            "(?<![\\d,.])"
                                    + A
                                    + " (?:er |te |e |with |plus |\\+ ?)?(?:a )?(\\d+(?:\\.\\d+)?)"
                                    + " ?(?:%|percent)"
                                    + " (hike|increment|increase|raise|deduction|cut|discount|less)$"),
            HIKE3 =
                    Pattern.compile(
                            "\\b(hike|increment|increase|raise) (?:of )?(\\d{1,2}(?:\\.\\d+)?) ?(?:%|percent)"
                                + " (?:on |of |over )?((?:rs\\.? ?)?\\d[\\d,.]* ?(?:k|lakhs?|lacs?|l|crores?|cr)?)$"),
            FT =
                    Pattern.compile(
                            "(?:from )?"
                                    + A
                                    + " (?:to|theke|->) "
                                    + A
                                    + "( hike| increment| increase| hoyeche| holo)?$"),
            YR =
                    Pattern.compile(
                            "(?<![\\d,.])"
                                    + A
                                    + " ?(lpa|p\\.?a\\.?|per annum|per year|a"
                                    + " year|yearly|annually|bochore|bochhore)$");
    static final Pattern QUICK = Pattern.compile("\\d");

    static BigDecimal n(String s, String m) {
        BigDecimal v = new BigDecimal(s.replace(",", ""));
        if (m == null) return v;
        char c = m.charAt(0);
        return v.multiply(new BigDecimal(c == 'k' ? 1000 : c == 'l' ? 100000 : 10000000));
    }

    /** 2026 written plainly is a year before it is an amount. */
    static boolean year(String s, String unit) { return unit == null && s.matches("(19|20)\\d\\d"); }

    static String f(BigDecimal v) {
        v = v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        if (v.scale() < 0) v = v.setScale(0);
        String p = v.toPlainString();
        int d = p.indexOf('.');
        return Amounts.commas(Long.parseLong(d < 0 ? p : p.substring(0, d)))
                + (d < 0 ? "" : p.substring(d) + (p.length() - d == 2 ? "0" : ""));
    }

    static final BigDecimal H = new BigDecimal(100);

    public static String[] find(String msg) {
        String t =
                msg.toLowerCase(Locale.ROOT)
                        .trim()
                        .replaceAll("[?.!]+$", "")
                        .replaceAll("\\s+", " ");
        if (t.length() > 90) t = t.substring(t.length() - 90);
        if (!QUICK.matcher(t).find()) return null;
        Matcher m = HIKE3.matcher(t);
        if (m.find()) t = m.group(2) + "% " + m.group(1) + " on " + t.substring(m.start(3));
        if ((m = HIKE.matcher(t)).find()) {
            BigDecimal b = n(m.group(3), m.group(4)),
                    x = b.multiply(new BigDecimal(m.group(1))).divide(H);
            String w = m.group(2);
            if (b.intValue() < 100 || new BigDecimal(m.group(1)).compareTo(H) > 0) return null;
            if (w.equals("bonus")) return new String[] {w, f(x)};
            boolean dn = w.matches("deduction|cut|discount|less|kom");
            return new String[] {
                (dn ? "after " : "after ") + w,
                f(dn ? b.subtract(x) : b.add(x)),
                (dn ? "-" : "+") + f(x)
            };
        }
        if ((m = OF.matcher(t)).find())
            return new String[] {
                "=", f(n(m.group(2), m.group(3)).multiply(new BigDecimal(m.group(1))).divide(H))
            };
        if ((m = HIKE2.matcher(t)).find()) {
            BigDecimal b = n(m.group(1), m.group(2)),
                    x = b.multiply(new BigDecimal(m.group(3))).divide(H);
            if (b.intValue() < 100 || year(m.group(1), m.group(2)) || new BigDecimal(m.group(3)).compareTo(H) > 0) return null;
            boolean dn = m.group(4).matches("deduction|cut|discount|less");
            return new String[] {
                "after " + m.group(4), f(dn ? b.subtract(x) : b.add(x)), (dn ? "-" : "+") + f(x)
            };
        }
        if ((m = FT.matcher(t)).find()) {
            String b4 = t.substring(0, m.start());
            boolean say =
                    m.group(5) != null
                            || Rx.of(
                                            "\\b(salary|ctc|hike|increment|increased?|raised?|revised|revision|basic|gross|pay|fixed|beton|baralo|barlo|barano|decreased?|reduced|package)\\b")
                                    .matcher(b4)
                                    .find();
            if (!say || year(m.group(1), m.group(2)) && year(m.group(3), m.group(4))) return null;
            if (Rx.of("\\b(range|band|slab|bracket|between|around|package|offer|scale|budget|grade)\\b").matcher(b4).find()) return null; // from ... to ... is a range, no hike
            BigDecimal
                    a =
                            n(
                                    m.group(1),
                                    m.group(2) != null
                                            ? m.group(2)
                                            : m.group(4) != null
                                                            && n(m.group(1), null)
                                                                            .compareTo(
                                                                                    new BigDecimal(
                                                                                            1000))
                                                                    < 0
                                                    ? m.group(4)
                                                    : null),
                    c = n(m.group(3), m.group(4));
            if (a.compareTo(new BigDecimal(1000)) < 0 || c.compareTo(new BigDecimal(1000)) < 0)
                return null;
            BigDecimal p =
                    c.subtract(a)
                            .multiply(H)
                            .divide(a, 2, RoundingMode.HALF_UP)
                            .stripTrailingZeros();
            return new String[] {
                p.signum() < 0 ? "change" : "hike",
                p.toPlainString() + "%",
                (p.signum() < 0 ? "-" : "+") + f(c.subtract(a).abs())
            };
        }
        if ((m = YR.matcher(t)).find()) {
            BigDecimal a =
                    n(
                            m.group(1),
                            m.group(2) != null
                                    ? m.group(2)
                                    : m.group(3).equals("lpa") ? "l" : null);
            if (a.compareTo(new BigDecimal(20000)) < 0) return null;
            return new String[] {
                "a month", f(a.divide(new BigDecimal(12), 2, RoundingMode.HALF_UP))
            };
        }
        return null;
    }
}
