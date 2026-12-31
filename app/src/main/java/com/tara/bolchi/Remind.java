package com.tara.bolchi;

import java.util.*;
import java.util.regex.*;

/** finds the future moment a message promises ("kal 11 tay call korbo"). Pure Java, no internet. */
public final class Remind {
    public static final class Hit {
        public Calendar at;
        public boolean time, day, abroad;      // day: a day was named; abroad: worked out from a place's own clock
    }

    static final String[][] WD = {
        {"sunday", "sun", "robibar", "rabibar", "robbar", "rabbar"},
        {"monday", "mon", "sombar", "shombar", "somobar", "shomobar"},
        {"tuesday", "tue", "tues", "mongolbar", "mangalbar", "mongalbar"},
        {"wednesday", "wed", "weds", "budhbar", "budhbaar", "budbar"},
        {
            "thursday",
            "thu",
            "thur",
            "thurs",
            "brihospotibar",
            "brihaspatibar",
            "bishyudbar",
            "brihospotbar",
            "bisshutbar",
            "bishutbar"
        },
        {"friday", "fri", "shukrobar", "sukrobar", "shukrabar", "sukkurbar", "shukkurbar"},
        {"saturday", "sat", "shonibar", "sonibar", "shanibar", "sanibar"}
    };
    static final Map<String, Integer> W = new HashMap<>(), M = new HashMap<>();

    static {
        for (int i = 0; i < 7; i++) for (String s : WD[i]) W.put(s, i + 1);
        String[] m = {
            "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"
        };
        String[] f = {
            "january",
            "february",
            "march",
            "april",
            "may",
            "june",
            "july",
            "august",
            "september",
            "october",
            "november",
            "december"
        };
        for (int i = 0; i < 12; i++) {
            M.put(m[i], i);
            M.put(f[i], i);
        }
        M.put("sept", 8);
    }

    static final Map<String, Integer> NUM = new HashMap<>();

    static {
        String[] n = {
            "ek", "dui", "tin", "char", "panch", "chhoy", "sat", "aat", "noy", "dosh", "egaro",
            "baro"
        };
        for (int i = 0; i < n.length; i++) NUM.put(n[i], i + 1);
        NUM.put("duto", 2);
        NUM.put("tinte", 3);
        NUM.put("charte", 4);
        NUM.put("pachta", 5);
        NUM.put("one", 1);
        NUM.put("two", 2);
        NUM.put("three", 3);
        NUM.put("four", 4);
        NUM.put("five", 5);
        NUM.put("six", 6);
        NUM.put("seven", 7);
        NUM.put("eight", 8);
        NUM.put("nine", 9);
        NUM.put("ten", 10);
        NUM.put("an", 1);
        NUM.put("a", 1);
    }

    static final Pattern PAST =
            Pattern.compile(
                    "\\b(yesterday|gotokal|goto|gato|last|was|were|did|left|went|came|met|had|sent|called|told|said|paid|got|spoke|finished|completed|ago|\\w{2,}(chilam|chilo|chhilo|chile|chilen|elam|alam|ilam|lam|echi|echhi|eche|echhe|echen)|chilo|chhilo|gelo|elo|holo|bollo|korlo|dilo|dilen|bolechen|gelen|elen|gechi|gache|geche)\\b");
    static final Pattern FUT =
            Pattern.compile(
                    "\\b(will|shall|'ll|i'll|we'll|he'll|going"
                        + " to|let's|lets|please|plz|pls|remind|need to|have to|must|should|can"
                        + " you|could you|by|due|\\w{2,}(bo|be|ben|bi)|jabo|jabe|dite"
                        + " hobe|hobe|korte|korish|koro|korun|deben|debe|debo|dio|diyo|asbo|asbe|ashbo|ashbe|pathao|pathio|esho|eso|bolo|nite|dite|jete|aste|asche|aschen|jacchi|jachchi|korchi|meeting|call|interview|appointment|deadline|submit|send|share|join|meet|review|training|flight|train)\\b");

    static int num(String s) {
        Integer v = NUM.get(s);
        return v != null ? v : Integer.parseInt(s);
    }

    static final String N =
            "(\\d{1,3}|ek|dui|duto|tin|char|panch|chhoy|aat|noy|dosh|one|two|three|four|five|six|ten|an|a)";

    /** With a place abroad in the message the moment is worked out from that place's clock ("kal 3 pm London time" is 8:30 PM in India); when the clock is not clear, nothing. */
    public static Hit find(String msg, Calendar now) {
        java.util.TimeZone z = Zones.of(msg);
        if (z == null) return Zones.place(msg) ? null : look(msg, now);
        Hit h = look(msg, midnight(now));
        if (h == null || !h.time) return null;
        if (!h.day) {
            Calendar there = Calendar.getInstance(z), as = (Calendar) now.clone();
            there.setTimeInMillis(now.getTimeInMillis());
            as.set(there.get(Calendar.YEAR), there.get(Calendar.MONTH), there.get(Calendar.DATE), there.get(Calendar.HOUR_OF_DAY), there.get(Calendar.MINUTE), 0);
            h = look(msg, as);
            if (h == null || !h.time) return null;
        }
        Calendar c = Calendar.getInstance(z);
        c.clear();
        c.set(h.at.get(Calendar.YEAR), h.at.get(Calendar.MONTH), h.at.get(Calendar.DATE), h.at.get(Calendar.HOUR_OF_DAY), h.at.get(Calendar.MINUTE), 0);
        if (c.getTimeInMillis() <= now.getTimeInMillis()) return null;
        h.at = (Calendar) now.clone();
        h.at.setTimeInMillis(c.getTimeInMillis());
        h.abroad = true;
        return h;
    }

    static Calendar midnight(Calendar now) {
        Calendar c = (Calendar) now.clone();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        return c;
    }

    static Hit look(String msg, Calendar now) {
        String t =
                " "
                        + msg.toLowerCase(Locale.ROOT)
                                .replace('’', '\'')
                                .replaceAll("[,;!?()]", " ")
                                .replaceAll("\\s+", " ")
                        + " ";
        t = Rx.of("\\b(\\d{1,2}) ?(?:te|tay|ta) (\\d{2}) ?(?:e|te|minute|minit)(?= )(?! er )").matcher(t).replaceAll("$1:$2 e").replace(" 12 noon ", " 12 pm ");      // "4 te 30 e"
        if (Rx.of("\\b(did|didn't|reached|woke|cancell?ed|cancel (?:hoye|holo|kore|korechi|koreche)|(?:bill|msg|mail|message|call) (?:of|from) \\d)\\b").matcher(t).find()
                || Rx.of("\\b(won't|can't|cannot|will not|not coming|not able|don't(?! forget| miss| be late)|no (?:meeting|call|class|office)|nei|nai)\\b").matcher(t).find()
                || !t.contains(" deri ") && !Rx.of("\\bbhul\\w* \\w+ na\\b").matcher(t).find()
                        && Rx.of("\\b(?!bhul)\\w+(?:bo|be|ben|chi|chhi|chen) na\\b(?! (?:hole|holeo|hoy|ki|to)\\b)").matcher(t).find()) return null; // it is over, called off, or she says no
        if (Rx.of("\\b(?:opens?|closes|opening|closing|timings?) (?:at |from |time )?\\d").matcher(t).find() && !FUT.matcher(t).find()) return null; // opening hours
        boolean past = PAST.matcher(t).find(), fut = FUT.matcher(t).find();
        Matcher m;
        if (Rx.of("\\b(adh|adha|aadh|half an|half) ?(ghonta|ghanta|hour)( por| pore| later)?\\b")
                        .matcher(t)
                        .find()
                && Rx.of("\\b(in half|pore|por|later)\\b").matcher(t).find()) {
            if (past && !fut) return null;
            Hit h = new Hit();
            h.at = (Calendar) now.clone();
            h.at.add(Calendar.MINUTE, 30);
            h.time = true;
            return h;
        }
        if ((m =
                                Rx.of(
                                                "\\b(?:in|after|within) "
                                                        + N
                                                        + " ?(hours?|hrs?|minutes?|mins?|days?)\\b")
                                        .matcher(t))
                        .find()
                || (m =
                                Rx.of(
                                                "\\b"
                                                        + N
                                                        + " ?(ghonta|ghanta|hours?|hrs?|minutes?|mins?|minit|din|days?)"
                                                        + " (?:por|pore|baad|bade|later|er"
                                                        + " modhye|er moddhe)\\b")
                                        .matcher(t))
                        .find()) {
            if (past && !fut) return null;
            Hit h = new Hit();
            h.at = (Calendar) now.clone();
            String u = m.group(2);
            int k = num(m.group(1));
            if (u.startsWith("d")) {
                h.at.add(Calendar.DATE, k);
                return h;
            }
            if (u.startsWith("m") && k < 10) return null; // over before a reminder is any use
            h.at.add(u.startsWith("h") || u.startsWith("g") ? Calendar.HOUR : Calendar.MINUTE, k);
            h.time = true;
            return h;
        }
        if (past && !fut) return null;
        if (Rx.of(
                        "\\b(was|were|born|\\w+(?:echo|echho)|chilo|chhilo|chile|chilen|\\w+(?:echi|echhi|eche|echhe|echen|elam|alam|ilam)|yesterday|gotokal|goto|gato|shesh"
                            + " hoyeche|hoye geche|hoye gelo|gechilam|esechilo|\\w+chilam)\\b")
                .matcher(t)
                .find()) return null;
        // the day
        Calendar d = (Calendar) now.clone();
        boolean day = false, today = false, wk = false;
        if (Rx.of("\\b(porshu|parshu|poroshu|porshudin|day after tomorrow)\\b").matcher(t).find()) {
            d.add(Calendar.DATE, 2);
            day = true;
        } else if (Rx.of(
                        "\\b(tomorrow|tomorow|tommorow|tomorrow's|tmrw|tmr|tmw|tomo|agamikal|agami"
                            + " kal|kal|kalke|kaal|kalker)\\b")
                .matcher(t)
                .find()) {
            d.add(Calendar.DATE, 1);
            day = true;
        } else if (Rx.of("\\b(today|tonight|aaj|aj|ajke|aajke|aajkei|ajkei)\\b")
                .matcher(t)
                .find()) {
            day = true;
            today = true;
        } else if ((m =
                        Rx.of(
                                        "\\b(\\d{1,2})(?:st|nd|rd|th)? ?(?:of"
                                            + " )?(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\b")
                                .matcher(t))
                .find()) {
            d = date(now, M.get(m.group(2)), Integer.parseInt(m.group(1)));
            day = true;
        } else if ((m =
                        Rx.of(
                                        "\\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
                                            + " (\\d{1,2})(?:st|nd|rd|th)?\\b")
                                .matcher(t))
                .find()) {
            d = date(now, M.get(m.group(1)), Integer.parseInt(m.group(2)));
            day = true;
        } else if ((m = Rx.of("\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](20)?(\\d{2})\\b").matcher(t))
                        .find()
                && Integer.parseInt(m.group(2)) <= 12) {
            d.set(
                    2000 + Integer.parseInt(m.group(4)),
                    Integer.parseInt(m.group(2)) - 1,
                    Integer.parseInt(m.group(1)));
            day = true;
        } else if ((m = Rx.of("\\b(?:on|by) (\\d{1,2})/(\\d{1,2})\\b(?!/)").matcher(t)).find() && Integer.parseInt(m.group(2)) >= 1 && Integer.parseInt(m.group(2)) <= 12) {
            d = date(now, Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(1)));
            day = true;
        } else if ((m =
                                Rx.of(
                                                "\\b(\\d{1,2}) ?(?:th |st |nd |rd"
                                                    + " )?(?:tarikh|tarik|tarikhe)\\b")
                                        .matcher(t))
                        .find()
                || (m = Rx.of("\\b(?:on|by|the) (?:the )?(\\d{1,2})(?:st|nd|rd|th)\\b").matcher(t))
                        .find()) {
            int k = Integer.parseInt(m.group(1));
            d.set(Calendar.DATE, k);
            if (d.before(now)) d.add(Calendar.MONTH, 1);
            day = true;
        } else {
            for (Map.Entry<String, Integer> e : W.entrySet()) {
                String w = e.getKey();
                if (w.equals("sun") || w.equals("sat") || w.equals("mon") || w.equals("wed")) {
                    if (!Rx.of("\\b(on|by|next|this) " + w + "\\b").matcher(t).find()) continue;
                }
                if ((m = Rx.of("\\b(next |agami |next week )?" + w + "(e|er)?\\b").matcher(t))
                        .find()) {
                    int k = (e.getValue() - now.get(Calendar.DAY_OF_WEEK) + 7) % 7;
                    if (m.group(1) != null
                            && m.group(1)
                                    .startsWith(
                                            "next")) { // "next X": the X of the next calendar week
                                                       // (Mon-Sun)
                        int today0 = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7,
                                x0 = (e.getValue() + 5) % 7;
                        k = x0 - today0 + 7;
                    } else wk = true;
                    d.add(Calendar.DATE, k);
                    day = true;
                    break;
                }
            }
        }
        // the time
        String part =
                Rx.of(
                                        "\\b(sokal|sokale|breakfast|shokal|shokale|morning|mrng|sakal|sakale|bhor|bhore|bhorbela|a\\.m)\\b")
                                .matcher(t)
                                .find()
                        ? "am"
                        : Rx.of(
                                                "\\b(dupur|dupure|dinner|noon|afternoon|bikel|bikele|bikal|evening|sondhe|sondha|sondhye|sondhebela|shondhe|rat|raat|rate|raate|night|tonight|eve)\\b")
                                        .matcher(t)
                                        .find()
                                ? "pm"
                                : null;
        if (part == null && Rx.of("\\b(wake|wakeup|alarm|uthbo|uthte|uthiye)\\b").matcher(t).find()) part = "am";
        int hh = -1, mm = 0;
        boolean strong = false;
        if (Rx.of("\\b\\d{1,2} ?(am|pm)? ?(to|-|–|theke) ?\\d{1,2} ?(am|pm|ta|tar|tay)?\\b")
                        .matcher(t)
                        .find()
                && !day) return null;
        if ((m = Rx.of("\\b(\\d{1,2})(?:[:.](\\d{2}))? ?(am|pm|a\\.m|p\\.m)\\b").matcher(t))
                .find()) {
            hh = Integer.parseInt(m.group(1)) % 12;
            if (m.group(3).startsWith("p")) hh += 12;
            mm = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            strong = true;
        } else {
            String nn = "(\\d{1,2}|ek|dui|tin|char|panch|chhoy|sat|aat|noy|dosh|egaro|baro)";
            int add = 0;
            if ((m =
                            Rx.of(
                                            "\\b(sare|share|saare|soya|sowa|poune|paune) ?"
                                                    + nn
                                                    + " ?(?:tay|ta|tar|tai|te)?\\b(?! ?(?:lakh|lac|lokkho|crore|cr\\b|koti|hajar|hazar|k\\b|taka|rs))")
                                    .matcher(t))
                    .find()) {
                hh = num(m.group(2));
                String q = m.group(1);
                if (q.startsWith("s") && q.contains("r")) mm = 30;
                else if (q.startsWith("s")) mm = 15;
                else {
                    hh--;
                    mm = 45;
                }
            } else if (Rx.of("\\bderta(y|r)?\\b").matcher(t).find()) {
                hh = 1;
                mm = 30;
            } else if (Rx.of("\\barai?ta(y|r)?\\b").matcher(t).find()) {
                hh = 2;
                mm = 30;
            } else if ((m =
                                    Rx.of(
                                                    "\\b(\\d{1,2})[:.](\\d{2})(?:"
                                                        + " ?(?:e|er|tay|ta|tar|te|hrs))?\\b(?![%.\\d])")
                                            .matcher(t))
                            .find()
                    && Integer.parseInt(m.group(2)) < 60) {
                hh = Integer.parseInt(m.group(1));
                mm = Integer.parseInt(m.group(2));
                if (!day
                        && !Rx.of("(\\bat |\\bby |\\be\\b|\\ber\\b|before |around )")
                                .matcher(t)
                                .find()) return null;
            } else if ((m =
                                    Rx.of("\\b" + nn + " ?(?:tay|tai|tar|ta|tate|te|o'clock)\\b")
                                            .matcher(t))
                            .find()
                    && (Character.isDigit(m.group(1).charAt(0))
                            || t.matches(".*(tay|tai|tar) .*"))) {
                String z = m.group().trim();
                if (z.endsWith("ta") && !day && part == null) return null;
                if (z.endsWith("te") && !day && part == null && !fut) return null;                  // "raj er 3 te bachcha": three, not three o'clock
                if (z.endsWith("ta")
                        && Rx.of(
                                        "\\bta (interview|meeting"
                                            + " e|laptop|file|chair|form|mail|call|boi|item|lok|cheque|page)")
                                .matcher(t.substring(m.start()))
                                .find()) {
                    if (!day) return null;
                } else hh = num(m.group(1));
            } else if ((m =
                            Rx.of(
                                            "\\b(?:at|by|before|around|after|till) (\\d{1,2})\\b(?!\\.\\d)(?!"
                                                + " ?(?:%|percent|wickets?|goals?|runs?|points?|marks?|km|kms|kg|cm|inch|lpa|persons?|ppl|jon|floors?|lacs?|cr|crores?|members?|rs|lakhs?|st|nd|rd|th|jan|feb|mar|apr|dec|people|days?|weeks?|months?|years?|hours?|hrs?|mins?|minutes?|files?|k\\b))")
                                    .matcher(t))
                    .find()) hh = Integer.parseInt(m.group(1));
            else if (day
                    && (m =
                                    Rx.of(
                                                    "\\b(?:sokal|shokal|bikel|sondhe|rat|raat|dupur|morning|mrng|evening)"
                                                        + " (\\d{1,2})\\b(?! ?(?:%|rs|lakh))")
                                            .matcher(t))
                            .find()) hh = Integer.parseInt(m.group(1));
            if (hh > 24) return null;
            if (hh >= 0 && hh <= 12) {
                if ("am".equals(part)) hh %= 12;
                else if ("pm".equals(part)) {
                    if ((hh == 12 || hh < 5) && t.matches(".*\\b(rat|raat|night|rate|raate|tonight)\\b.*")) {
                        if (hh < 5 && day && !wk && !today) return null;                                  // "kal raat 2 ta": the night before or after that day? not guessed
                        hh %= 12;                                                                          // "raat 2 ta" is 2 in the night, never 2 in the afternoon
                        if (day || hh == 0) d.add(Calendar.DATE, 1);
                    } else if (hh < 12) hh += 12;
                } else if (hh >= 1 && hh <= 7) hh += 12;
            }
        }
        if (!day && hh < 0) return null;
        Hit h = new Hit();
        h.at = d;
        h.day = day;
        if (hh >= 0) {
            d.set(Calendar.HOUR_OF_DAY, hh);
            d.set(Calendar.MINUTE, mm);
            d.set(Calendar.SECOND, 0);
            h.time = true;
            if (!d.after(now)) {
                if (wk) d.add(Calendar.DATE, 7);
                else if (!day) {
                    if (hh < 12 && part == null && !strong) {
                        d.add(Calendar.HOUR, 12);
                        if (!d.after(now)) d.add(Calendar.HOUR, 12);
                    } else d.add(Calendar.DATE, 1);
                } else return null;
            }
        } else {
            if (!fut) return null;
            if (today) return null;
            if (d.before(now)) {
                if (wk) d.add(Calendar.DATE, 7);
                else return null;
            }
        }
        return h;
    }

    static Calendar date(Calendar now, int mon, int day) {
        Calendar c = (Calendar) now.clone();
        c.set(Calendar.DATE, 1);
        c.set(Calendar.MONTH, mon);
        c.set(Calendar.DATE, day);
        Calendar y = (Calendar) now.clone();
        y.add(Calendar.DATE, -1);
        if (c.before(y)) c.add(Calendar.YEAR, 1);
        return c;
    }
}
