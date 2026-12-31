package com.tara.bolchi;

import java.util.*;
import java.util.regex.*;

/**
 * "60 days from 5 Jan", "15 din por", "5 Jan to 20 Jan", "joined on 12 Jun 2019" at the end of a
 * message. Returns {label, value} or null.
 */
public final class DateMath {
    static final String M =
            "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)";
    static final String D =
            "(?:(\\d{1,2})(?:st|nd|rd|th)? "
                    + M
                    + "(?:,? (\\d{4}))?|"
                    + M
                    + " (\\d{1,2})(?:st|nd|rd|th)?(?:,?"
                    + " (\\d{4}))?|(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d{2}))";
    static final String U = "(days?|din|weeks?|soptaho|shoptaho|months?|mash|maash|mas)";
    static final Pattern
            ADD =
                    Pattern.compile(
                            "(?<![\\d.\u2013-])(?<!\\d (?:to|or) )(?<!years? )(?<!years? and )(\\d{1,3}) ?"
                                    + U
                                    + "(?: notice(?: period)?)? (?:from|after|since|starting(?:"
                                    + " from)?|counting from) "
                                    + D
                                    + "$"),
            ADD2 =
                    Pattern.compile(
                            D
                                    + " (?:theke|er|\\+|plus) ?(\\d{1,3}) ?"
                                    + U
                                    + "(?: por| pore| baad)?$"),
            REL =
                    Pattern.compile(
                            "(?<![\\d.\u2013-])(?<!\\d (?:to|or) )(?<!years? )(?<!years? and )(\\d{1,3}) ?"
                                    + U
                                    + " (?:por|pore|baad|bade|later|from now|from today)$"),
            REL2 = Pattern.compile("\\b(?:after|in|within) (\\d{1,3}) ?" + U + "$"),
            REL3 = Pattern.compile("\\baaj theke (\\d{1,3}) ?" + U + "(?: por| pore)?$"),
            RANGE =
                    Pattern.compile(
                            "(?:"
                                    + D
                                    + "|(\\d{1,2})(?:st|nd|rd|th)?) (?:to|till|until|theke|-) "
                                    + D
                                    + "(?: porjonto)?(?: chuti| chhuti| leave| holiday)?$"),
            BEFORE = Pattern.compile("(?<![\\d.-])(\\d{1,3}) ?" + U + " before " + D + "$"),
            BORN = Pattern.compile("\\b(?:born(?: on)?|dob|date of birth|birth date|jonmo|jonmodin)(?: is| was| on|:|-)* " + D + "$"),
            LEFT = Pattern.compile("\\b(?:how many days|koto din|days left)(?: left| more| baki)?(?: to| till| until| before)? " + D + "$"),
            LEFT2 = Pattern.compile("(?<!\\d)" + D + "(?: er| te| ashte| aste)?(?: ar| r| aar)? koto din(?: baki| left| ache)*$"),
            DOJ =
                    Pattern.compile(
                            "\\b(?:joined(?: us)?(?: on)?|joining date|date of"
                                + " joining|doj|since|working from|joining|join korechilo|join"
                                + " korechi)(?: is| was| on|:|-)* "
                                    + D
                                    + "$");

    static Calendar d(Matcher m, int g, Calendar now, boolean past) {
        int dd, mo, y = 0;
        if (m.group(g) != null) {
            dd = I(m.group(g));
            mo = Remind.M.get(m.group(g + 1));
            y = I(m.group(g + 2));
        } else if (m.group(g + 3) != null) {
            mo = Remind.M.get(m.group(g + 3));
            dd = I(m.group(g + 4));
            y = I(m.group(g + 5));
        } else {
            dd = I(m.group(g + 6));
            mo = I(m.group(g + 7)) - 1;
            y = I(m.group(g + 8));
            if (y < 100) y += 2000;
        }
        if (mo > 11 || dd < 1 || dd > 31) return null;
        Calendar c = (Calendar) now.clone();
        c.set(Calendar.HOUR_OF_DAY, 12);
        c.set(Calendar.DATE, 1);
        c.set(Calendar.MONTH, mo);
        if (y > 0) c.set(Calendar.YEAR, y);
        else {
            long diff = now.getTimeInMillis() - c.getTimeInMillis();
            if (!past && diff > 92L * 86400000) c.add(Calendar.YEAR, 1);
        }
        if (dd > c.getActualMaximum(Calendar.DATE)) return null;
        c.set(Calendar.DATE, dd);
        return c;
    }

    static int I(String s) {
        return s == null ? 0 : Integer.parseInt(s);
    }

    static String day(Calendar c) {
        return new java.text.SimpleDateFormat("EEE d MMM yyyy", Locale.ENGLISH).format(c.getTime());
    }

    static void add(Calendar c, int n, String u) {
        c.add(
                u.startsWith("d")
                        ? Calendar.DATE
                        : u.startsWith("w") || u.contains("opt")
                                ? Calendar.WEEK_OF_YEAR
                                : Calendar.MONTH,
                n);
    }

    public static String[] find(String msg, Calendar now) {
        String t =
                msg.toLowerCase(Locale.ROOT)
                        .trim()
                        .replaceAll("[?.!]+$", "")
                        .replaceAll("\\s+", " ");
        if (t.length() > 90) t = t.substring(t.length() - 90);
        if (!SalaryMath.QUICK.matcher(t).find()) return null;
        Matcher m;
        Calendar c;
        if ((m = ADD.matcher(t)).find()) {
            c = d(m, 3, now, false);
            if (c == null) return null;
            add(c, I(m.group(1)), m.group(2));
            return new String[] {"date", day(c)};
        }
        if ((m = ADD2.matcher(t)).find()) {
            c = d(m, 1, now, false);
            if (c == null) return null;
            add(c, I(m.group(10)), m.group(11));
            return new String[] {"date", day(c)};
        }
        if ((m = DOJ.matcher(t)).find()) {
            c = d(m, 1, now, true);
            if (c == null || c.after(now) || m.group(3) == null && m.group(6) == null && m.group(9) == null && t.contains("joining")) return null;        // "joining 1 feb": it is still to come
            int mo =
                    (now.get(Calendar.YEAR) - c.get(Calendar.YEAR)) * 12
                            + now.get(Calendar.MONTH)
                            - c.get(Calendar.MONTH);
            if (now.get(Calendar.DATE) < c.get(Calendar.DATE)) mo--;
            if (mo < 1) return null;
            return new String[] {"service", (mo < 12 ? "" : mo / 12 + (mo / 12 == 1 ? " year" : " years")) + (mo > 11 && mo % 12 > 0 ? " " : "") + (mo % 12 == 0 ? "" : mo % 12 + (mo % 12 == 1 ? " month" : " months"))};
        }
        if ((m = BORN.matcher(t)).find()) {
            if (m.group(3) == null && m.group(6) == null && m.group(9) == null) return null; // no year, no age
            c = d(m, 1, now, true);
            if (c == null || c.after(now)) return null;
            int y = now.get(Calendar.YEAR) - c.get(Calendar.YEAR);
            if (now.get(Calendar.MONTH) < c.get(Calendar.MONTH)
                    || now.get(Calendar.MONTH) == c.get(Calendar.MONTH)
                            && now.get(Calendar.DATE) < c.get(Calendar.DATE)) y--;
            return y < 1 || y > 110 ? null : new String[] {"age", y + " years old"};
        }
        if ((m = LEFT.matcher(t)).find() || (m = LEFT2.matcher(t)).find()) {
            c = d(m, 1, now, false);
            if (c == null) return null;
            Calendar z = (Calendar) now.clone();
            z.set(Calendar.HOUR_OF_DAY, 12);
            long n = Math.round((c.getTimeInMillis() - z.getTimeInMillis()) / 86400000.0);
            return n < 1 || n > 1500 ? null : new String[] {"left", n + (n == 1 ? " day left" : " days left")};
        }
        if ((m = BEFORE.matcher(t)).find()) {
            c = d(m, 3, now, false);
            if (c == null) return null;
            add(c, -I(m.group(1)), m.group(2));
            return new String[] {"date", day(c)};
        }
        if ((m = RANGE.matcher(t)).find()
                && (m.group(10) == null || Rx.of(
                                "\\b(leave|chuti|chhuti|from|holiday|absent|tour|trip|days|period|stay)\\b")
                        .matcher(t)
                        .find())) {
            Calendar e = d(m, 11, now, false);
            if (e == null) return null;
            if (m.group(10) != null) {
                c = (Calendar) e.clone();
                if (I(m.group(10)) < 1 || I(m.group(10)) >= e.get(Calendar.DATE)) return null;
                c.set(Calendar.DATE, I(m.group(10)));
            } else {
                c = d(m, 1, now, false);
                if (c == null) return null;
                if (c.after(e) && m.group(3) == null && m.group(6) == null && m.group(9) == null)
                    c.add(Calendar.YEAR, -1);
            }
            long n = Math.round((e.getTimeInMillis() - c.getTimeInMillis()) / 86400000.0) + 1;
            if (n < 2 || n > 800) return null;
            int noSun = 0, week = 0;
            Calendar k = (Calendar) c.clone();
            for (long i = 0; i < n; i++, k.add(Calendar.DATE, 1)) {
                int w = k.get(Calendar.DAY_OF_WEEK);
                if (w != Calendar.SUNDAY) { noSun++; if (w != Calendar.SATURDAY) week++; }
            }
            if (noSun == n) return new String[] {"length", n + " days"};
            return new String[] {"length", n + " days", noSun + " without Sundays", week + " days Mon to Fri"};
        }
        for (Pattern p : new Pattern[] {REL3, REL, REL2})
            if ((m = p.matcher(t)).find()) {
                if (Rx.of(
                                "\\b(was|were|did|came|went|got|left|\\w+ed|\\w+(?:elam|alam|ilam|eche|echhe|echen|echi|chilo)|elo|gelo|holo)\\b")
                        .matcher(t)
                        .find()) return null;
                c = (Calendar) now.clone();
                add(c, I(m.group(1)), m.group(2));
                return new String[] {"date", day(c)};
            }
        return null;
    }
}
