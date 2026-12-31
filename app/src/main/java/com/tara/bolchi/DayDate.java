package com.tara.bolchi;

import java.util.*;
import java.util.regex.*;

/** a weekday written beside a date that falls on another weekday. */
public final class DayDate {
    static final String DAY =
            "(sun(?:day)?|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:s|nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|robibar|rabibar|sh?om(?:o)?bar|mongolbar|mangalbar|budhbar|brihospotibar|brihaspatibar|sh?ukrobar|sh?[oa]nibar)";
    static final String MON =
            "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)";
    static final String YR = "(?:[ ,]+(20\\d\\d))?";
    static final String D1 = "(\\d{1,2})(?:st|nd|rd|th)?(?: of)?[ -]?" + MON + YR,
            D2 = MON + " (\\d{1,2})(?:st|nd|rd|th)?" + YR,
            D3 = "(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})",
            D4 = "(\\d{1,2})(?:st|nd|rd|th)";
    static final String SEP = "[ ,]*(?:\\(|the |on |is |hocche |holo )?[ ]*";
    static final Pattern[] P = {
        Pattern.compile("\\b" + DAY + SEP + D1 + "\\b"),
        Pattern.compile("\\b" + DAY + SEP + D2 + "\\b"),
        Pattern.compile("\\b" + DAY + SEP + D3 + "\\b"),
        Pattern.compile("\\b" + DAY + SEP + D4 + "\\b(?! ?(?:floor|" + MON + "|person|time|of))"),
        Pattern.compile("\\b" + D1 + SEP + DAY + "\\b"),
        Pattern.compile("\\b" + D2 + SEP + DAY + "\\b"),
        Pattern.compile("\\b" + D3 + SEP + DAY + "\\b")
    };

    static int wd(String s) {
        Integer v = Remind.W.get(s);
        if (v != null) return v;
        s = s.replace("sh", "s");
        for (Map.Entry<String, Integer> e : Remind.W.entrySet())
            if (e.getKey().replace("sh", "s").equals(s)) return e.getValue();
        return -1;
    }

    static final String[] NM = {
        "", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
    };

    /**
     * The right weekday written the way she wrote the wrong one: Mon -> Tue, monday -> tuesday,
     * sombar -> mongolbar.
     */
    static String like(String typed, int w) {
        String l = typed.toLowerCase(Locale.ROOT);
        String r = l.endsWith("bar") ? BN[w] : l.endsWith("day") ? NM[w] : NM[w].substring(0, 3);
        return Character.isUpperCase(typed.charAt(0))
                ? Character.toUpperCase(r.charAt(0)) + r.substring(1)
                : r.toLowerCase(Locale.ROOT);
    }

    static final String[] BN = {
        "", "robibar", "sombar", "mongolbar", "budhbar", "brihospotibar", "shukrobar", "shonibar"
    };

    /**
     * null = nothing wrong; else {the day she wrote, the right one, what to say, where the wrong
     * day starts and ends in msg}
     */
    public static String[] check(String msg, Calendar now) {
        String t = msg.toLowerCase(Locale.ROOT);
Matcher sl = Rx.of("\\b" + DAY + "[ ,]+(\\d{1,2})/(\\d{1,2})(?=[ .,?!]*$| (?:at|e|te|on|theke|from)\\b)").matcher(t);         // "tuesday 13/1", but not "friday 1/2 day leave" or "5/10 marks"
        int moved = Integer.MAX_VALUE;
        if (sl.find() && I(sl.group(3)) >= 1 && I(sl.group(3)) <= 12 && !sl.group(3).equals("10") && !(sl.group(2) + "/" + sl.group(3)).matches("1/[234]|3/4")) {
            moved = sl.start(2);
            t = t.substring(0, sl.start(2)) + sl.group(2) + " " + new String[] {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"}[I(sl.group(3)) - 1] + t.substring(sl.end());
        }
        for (int i = 0; i < P.length; i++) {
            Matcher m = P[i].matcher(t);
            while (m.find()) {
                // "Monday to Friday, 5 Jan": the weekday closes a range, it does not name the date
                String before = t.substring(0, m.start());
                if (i < 4 && before.matches("(?s).*\\b" + DAY + " ?(to|-|–|theke|and|&) ?$"))
                    continue;
                String day;
                int d, mo, y = 0;
                switch (i) {
                    case 0:
                        day = m.group(1);
                        d = I(m.group(2));
                        mo = Remind.M.get(m.group(3));
                        y = I(m.group(4));
                        break;
                    case 1:
                        day = m.group(1);
                        mo = Remind.M.get(m.group(2));
                        d = I(m.group(3));
                        y = I(m.group(4));
                        break;
                    case 2:
                        day = m.group(1);
                        d = I(m.group(2));
                        mo = I(m.group(3)) - 1;
                        y = I(m.group(4));
                        break;
                    case 3:
                        day = m.group(1);
                        d = I(m.group(2));
                        mo = -1;
                        break;
                    case 4:
                        d = I(m.group(1));
                        mo = Remind.M.get(m.group(2));
                        y = I(m.group(3));
                        day = m.group(4);
                        break;
                    case 5:
                        mo = Remind.M.get(m.group(1));
                        d = I(m.group(2));
                        y = I(m.group(3));
                        day = m.group(4);
                        break;
                    default:
                        d = I(m.group(1));
                        mo = I(m.group(2)) - 1;
                        y = I(m.group(3));
                        day = m.group(4);
                }
                if (y > 0 && y < 100) y += 2000;
                if (d < 1 || d > 31 || mo > 11) continue;
                if (i >= 4) {
                    String aft = t.substring(m.end());
                    if (aft.matches("(?s)^ ?(to|-|–|,)? ?(\\d|" + MON + ").*")) continue;
                }
                Calendar c = (Calendar) now.clone();
                c.setLenient(false);
                c.set(Calendar.DATE, 1);
                if (mo < 0) {
                    c.set(Calendar.DATE, 1);
                    if (d < now.get(Calendar.DATE)) {
                        c.setLenient(true);
                        c.add(Calendar.MONTH, 1);
                        c.setLenient(false);
                    }
                } else {
                    c.set(Calendar.MONTH, mo);
                    if (y > 0) c.set(Calendar.YEAR, y);
                }
                try {
                    c.set(Calendar.DATE, d);
                    long x = c.getTimeInMillis();
                    if (mo >= 0 && y == 0) {
                        long diff = now.getTimeInMillis() - x;
                        if (diff > 120L * 86400000) {
                            c.set(Calendar.YEAR, now.get(Calendar.YEAR) + 1);
                            c.getTimeInMillis();
                        }
                    }
                } catch (Exception e) {
                    continue;
                }
                int w = c.get(Calendar.DAY_OF_WEEK);
                if (wd(day) > 0 && wd(day) != w) {
                    int g = i < 4 ? 1 : 4, from = m.start(g), to = m.end(g);
                    if (from >= moved) { from += msg.length() - t.length(); to += msg.length() - t.length(); }         // "13/1" was read as "13 jan", one letter longer
                    if (from < 0 || to > msg.length() || !msg.substring(from, to).equalsIgnoreCase(day)) continue;        // never write anywhere but on the day itself
                    return new String[] {msg.substring(from, to), like(msg.substring(from, to), w),
                        d + " " + new java.text.SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(c.getTime()) + " is " + NM[w], "" + from, "" + to};
                }
            }
        }
        return null;
    }

    static int I(String s) {
        return s == null ? 0 : Integer.parseInt(s);
    }
}
