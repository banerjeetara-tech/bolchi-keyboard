package com.tara.bolchi;

import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A clock time with a place, in India time (Tara, 31 Dec, on "3pm georgia", which gave a reminder: "Time zone"). "3pm georgia" and "3 pm London time" both work; a name that stands for two places
 * shows both and she taps the one she means. Summer time comes from the phone's own zone list. No internet.
 */
final class Zones {
    private Zones() { }

    private static final String LIST =
            "Europe/London london uk u.k. england britain great_britain scotland wales edinburgh manchester birmingham glasgow liverpool leeds;" +
            "UTC gmt utc;" +
            "America/New_York new_york nyc ny new_jersey boston washington washington_dc miami florida atlanta philadelphia pennsylvania virginia north_carolina south_carolina charlotte massachusetts connecticut maryland ohio michigan detroit est edt et eastern us_eastern;" +
            "America/Chicago chicago texas houston dallas austin illinois minnesota wisconsin missouri oklahoma louisiana cst cdt us_central;" +
            "America/Denver denver colorado utah mst mdt us_mountain;" +
            "America/Phoenix arizona phoenix;" +
            "America/Los_Angeles california los_angeles san_francisco seattle san_diego san_jose las_vegas nevada oregon portland silicon_valley pst pdt us_pacific;" +
            "America/Toronto toronto ottawa montreal ontario quebec;" +
            "America/Vancouver vancouver british_columbia;" +
            "America/Edmonton calgary edmonton alberta;" +
            "Pacific/Honolulu hawaii;" +
            "America/Mexico_City mexico mexico_city;" +
            "America/Sao_Paulo brazil sao_paulo rio;" +
            "America/Argentina/Buenos_Aires argentina buenos_aires;" +
            "Asia/Dubai dubai uae abu_dhabi sharjah;" +
            "Asia/Muscat oman muscat;" +
            "Asia/Qatar qatar doha;" +
            "Asia/Riyadh saudi saudi_arabia riyadh jeddah;" +
            "Asia/Kuwait kuwait;" +
            "Asia/Bahrain bahrain;" +
            "Asia/Amman jordan;" +
            "Asia/Jerusalem israel tel_aviv;" +
            "Asia/Tehran iran tehran;" +
            "Asia/Baghdad iraq baghdad;" +
            "Europe/Istanbul turkey istanbul;" +
            "Asia/Baku azerbaijan baku;" +
            "Asia/Yerevan armenia;" +
            "Asia/Tashkent uzbekistan tashkent;" +
            "Asia/Singapore singapore sgt;" +
            "Asia/Kuala_Lumpur malaysia kuala_lumpur kl;" +
            "Asia/Bangkok thailand bangkok phuket;" +
            "Asia/Jakarta indonesia jakarta;" +
            "Asia/Makassar bali;" +
            "Asia/Ho_Chi_Minh vietnam hanoi;" +
            "Asia/Manila philippines manila;" +
            "Asia/Hong_Kong hong_kong hk;" +
            "Asia/Shanghai china beijing shanghai;" +
            "Asia/Taipei taiwan taipei;" +
            "Asia/Tokyo japan tokyo jst;" +
            "Asia/Seoul korea south_korea seoul;" +
            "Asia/Dhaka bangladesh dhaka chittagong;" +
            "Asia/Kathmandu nepal kathmandu;" +
            "Asia/Thimphu bhutan thimphu;" +
            "Asia/Colombo sri_lanka colombo;" +
            "Indian/Maldives maldives;" +
            "Asia/Karachi pakistan karachi lahore islamabad;" +
            "Asia/Kabul afghanistan kabul;" +
            "Asia/Yangon myanmar yangon;" +
            "Australia/Sydney sydney canberra aest aedt;" +
            "Australia/Melbourne melbourne;" +
            "Australia/Brisbane brisbane queensland;" +
            "Australia/Perth perth;" +
            "Australia/Adelaide adelaide;" +
            "Pacific/Auckland new_zealand auckland wellington nzt;" +
            "Pacific/Fiji fiji;" +
            "Europe/Paris france paris cet cest;" +
            "Europe/Berlin germany berlin munich frankfurt hamburg;" +
            "Europe/Amsterdam netherlands amsterdam holland;" +
            "Europe/Brussels belgium brussels;" +
            "Europe/Zurich switzerland zurich geneva;" +
            "Europe/Rome italy rome milan;" +
            "Europe/Madrid spain madrid barcelona;" +
            "Europe/Lisbon portugal lisbon;" +
            "Europe/Vienna austria vienna;" +
            "Europe/Stockholm sweden stockholm;" +
            "Europe/Oslo norway oslo;" +
            "Europe/Copenhagen denmark copenhagen;" +
            "Europe/Helsinki finland helsinki;" +
            "Europe/Warsaw poland warsaw;" +
            "Europe/Prague prague czech_republic;" +
            "Europe/Budapest hungary budapest;" +
            "Europe/Athens greece athens;" +
            "Europe/Bucharest romania;" +
            "Europe/Kiev ukraine kyiv;" +
            "Europe/Moscow russia moscow;" +
            "Europe/Dublin ireland dublin;" +
            "Africa/Cairo egypt cairo;" +
            "Africa/Johannesburg south_africa johannesburg cape_town;" +
            "Africa/Nairobi kenya nairobi;" +
            "Africa/Lagos nigeria lagos;" +
            "Indian/Mauritius mauritius";
    private static final String SHORT = "gmt|utc|bst|est|edt|et|cst|pst|pdt|sgt|cet|cest|cdt|mst|mdt|jst|aest|aedt";
    /** One name, two clocks: {what the chip says, zone, ...}. */
    private static final String[][] TWO = {
        {"georgia", "US", "America/New_York", "Country", "Asia/Tbilisi"},
        {"us", "New York", "America/New_York", "California", "America/Los_Angeles"}, {"usa", "New York", "America/New_York", "California", "America/Los_Angeles"},
        {"america", "New York", "America/New_York", "California", "America/Los_Angeles"}, {"canada", "Toronto", "America/Toronto", "Vancouver", "America/Vancouver"},
        {"australia", "Sydney", "Australia/Sydney", "Perth", "Australia/Perth"}, {"bst", "UK", "Europe/London", "Bangladesh", "Asia/Dhaka"}};
    /** Also a person's name, an everyday word or an Indian one: only with "time" after it. */
    private static final String RISKY = "jordan|austin|virginia|charlotte|florence|rio|et|eastern|us|kl|ny|hk|turkey|wales|leeds|china|cst|bst|portland|phoenix|houston|dallas|denver|perth|milan|colombo|bali|boston|manchester|birmingham";
    /** These stand for a clock of their own anywhere in the message; the others only right beside the time ("meeting with Boston team at 4 pm" is her own four o'clock). */
    private static final String OLD = "london|uk|england|gmt|utc|est|edt|new york|toronto|pst|pdt|california|chicago|dubai|uae|abu dhabi|singapore|sgt|sydney|melbourne|tokyo|japan|germany|berlin|paris|france|cet|dhaka|bangladesh|qatar|doha|saudi|riyadh|hong kong|malaysia|bangkok|thailand|nepal|kathmandu|ireland|dublin|bst|cst|aest|jst";
    /** The letters that name summer time (or its absence) mean just that, whatever the date. */
    private static final String FIXED = " edt GMT-4 cdt GMT-5 mdt GMT-6 pdt GMT-7 cest GMT+2 aedt GMT+11 aest GMT+10 ";
    private static final Map<String, String[]> AT = new HashMap<>();                 // name -> {label, zone, label, zone}
    private static final Pattern END, FIRST, BACK, NAMED, PLACE;
    static {
        for (String l : LIST.split(";")) { String[] w = l.trim().split(" "); for (int i = 1; i < w.length; i++) { String k = w[i].replace('_', ' '); AT.put(k, new String[] {name(k), w[0]}); } }
        String[] fx = FIXED.trim().split(" ");
        for (int i = 0; i < fx.length; i += 2) AT.put(fx[i], new String[] {name(fx[i]), fx[i + 1]});
        for (String[] t : TWO) AT.put(t[0], new String[] {t[1], t[2], t[3], t[4]});
        java.util.List<String> k = new java.util.ArrayList<>(AT.keySet());
        java.util.Collections.sort(k, (a, b) -> b.length() - a.length());                      // the longer name first: "new york" before "ny"
        StringBuilder all = new StringBuilder(), sure = new StringBuilder();
        for (String s : k) { String q = s.replace(".", "\\."); all.append(all.length() == 0 ? "" : "|").append(q); if (!s.matches(RISKY)) sure.append(sure.length() == 0 ? "" : "|").append(q); }
        String T = "(?<![\\d.:/])(\\d{1,2})(?:[:.](\\d{2}))? ?(am|pm) ";
        END = Pattern.compile(T + "(?:in |at |of )?(?:the )?(" + all + ")(?:'?s)?((?: local| standard)? time| somoy| er somoy| te| e)?$");
        FIRST = Pattern.compile("\\b(" + all + ")(?:'?s)?(?: te| e| time| is| at| in|:|-)* (\\d{1,2})(?:[:.](\\d{2}))? ?(am|pm)$");
        BACK = Pattern.compile(T + "(?:ist|india time|indian time|india|kolkata time|kolkata)(?: is| mane| means| =|,)* (?:what time )?(?:in |at |to |on )(?:the )?(" + all + ")(?: time| somoy| e| te)?$");
        NAMED = Pattern.compile("(?<![\\d.:/])\\d{1,2}(?:[:.]\\d{2})? ?(?:am|pm) (?:in |at )?(?:(" + all + ")(?:'?s)? (?:time|somoy)|(" + SHORT.replace("|et|", "|") + "|et(?= |$)))\\b");
        PLACE = Pattern.compile("\\b(" + OLD + "|gst time)\\b|\\d ?(?:am|pm) (?:in |at )?(?:" + sure + ")\\b|\\b(?:" + sure + ")(?: te| e| time| at|:)* \\d{1,2}(?:[:.]\\d{2})? ?(?:am|pm)\\b|(?:am|pm) (?!(?:india|indian|ist|kolkata|local|our|my|office|meeting|interview|call|lunch|dinner|class|start|end|the|some|any|good|this|same|that)\\b)[a-z]+ time\\b");
    }

    private static String name(String k) {
        if (k.length() <= 4 && k.matches("uk|gmt|utc|nyc|ny|est|edt|et|cst|cdt|mst|mdt|pst|pdt|uae|sgt|kl|hk|jst|aest|aedt|nzt|cet|cest")) return k.toUpperCase(Locale.ROOT);
        StringBuilder b = new StringBuilder();
        for (String w : k.split(" ")) b.append(b.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }


    private static volatile String[] kept;

    private static String clean(String text) {
        String[] k = kept;
        if (k != null && k[0].equals(text)) return k[1];
        String r = plainer(text);
        kept = new String[] {text, r};
        return r;
    }

    private static String plainer(String text) {
        String s = text.toLowerCase(Locale.ROOT).replaceAll("[,;]", " ").replaceAll("\\s+", " ").trim().replaceAll("\\b(?:12 )?noon\\b", "12 pm").replaceAll("\\bmidnight\\b", "12 am");
        if (s.length() > 110) s = s.substring(s.length() - 110);
        s = s.replaceAll("\\b([ap])\\.m\\.?", "$1m").replaceAll("[?.!]+$", "").replaceAll("(?: (?:mane|means|hole|so|thats|that is))*(?: (?:ekhane|here|india te|india|in india|in ist|india time|indian time|to ist|ist|our time|amader|amader time|amader somoy))?(?: (?:tokhon|koto|kotota|kota|ki|hobe|hoy|bajbe|baje|what time|when|how much))*$", "")
                .replaceAll("(?: (?:tomorrow|tmrw|today|tonight|kal|kalke|aaj|aj|ajke))+$", "");
        return s.replaceAll(" (?:mane|means|=)$", "").trim();
    }

    /** The zone of a clock time written with a place ("3 pm London time", "7 pm EST"), anywhere in the text; null when there is none or it could be two. */
    static TimeZone of(String text) {
        Matcher m = NAMED.matcher(clean(text));
        if (!m.find()) return null;
        String[] z = AT.get(m.group(1) != null ? m.group(1) : m.group(2));
        return z.length > 2 ? null : TimeZone.getTimeZone(z[1]);
    }

    /** A place abroad stands somewhere in the text: whose clock is meant cannot be known. */
    static boolean place(String text) { return PLACE.matcher(clean(text)).find(); }

    /** {words to read, chip ...}; a chip "Georgia US: 1:30 AM India time next day" writes what stands after ": ". */
    static String[] find(String text, Calendar now) {
        String t = clean(text), raw = text.toLowerCase(Locale.ROOT);
        Matcher clocks = Rx.of("\\d ?[ap]\\.?m\\b").matcher(raw);
        int n = 0;
        while (clocks.find()) n++;
        if (n > 1 || Rx.of("\\d ?(?:-|to|and|or|theke) ?\\d{1,2}(?:[:.]\\d{2})? ?[ap]\\.?m\\b").matcher(raw).find()) return null;                       // two times: "3 pm london, 8.30 pm india time"
        Matcher m = BACK.matcher(t);
        boolean back = m.find();
        if (!back) {
            m = END.matcher(t);
            if (!m.find()) {                                                                  // "tokyo 9am"; "call with london at 3 pm IST" is India's three o'clock
                Matcher q = FIRST.matcher(t);
                if (!q.find()) return null;
                back = Rx.of("\\d ?[ap]\\.?m\\.? (?:ist|india(?:n)?(?: time)?|our time|amader|here|kolkata)\\b").matcher(raw).find();
                String at = q.group(2) + (q.group(3) == null ? "" : ":" + q.group(3)) + " " + q.group(4) + " ";
                m = back ? BACK.matcher(at + "ist in " + q.group(1)) : END.matcher(at + q.group(1));
                if (!m.find()) return null;
            }
        }
        String p = m.group(4), after = back ? "" : m.group(5);
        boolean said = back || after != null && after.matches(".*(?:time|somoy)") || p.matches(SHORT);
        if (!said && p.matches(RISKY)) return null;
        int h = Integer.parseInt(m.group(1)), mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        if (h < 1 || h > 12 || mi > 59) return null;
        h = h % 12 + (m.group(3).equals("pm") ? 12 : 0);
        String[] z = AT.get(p);
        TimeZone here = now.getTimeZone();
        String[] r = new String[1 + z.length / 2];
        boolean india = here.getID().matches("Asia/(Kolkata|Calcutta)");
        r[0] = z.length > 2 && !back ? (india ? "India time:" : "Here:") : said ? "=" : z[0] + " time =";
        Remind.Hit on = Remind.look(text, Remind.midnight(now));                // "5 April 3 pm London time": summer time there on that day
        if ((on == null || !on.day) && Rx.of("\\b\\d{1,2}/\\d{1,2}\\b").matcher(raw).find()) return null;                  // a date that was not understood: summer time could be wrong
        for (int i = 0; i < z.length; i += 2) {
            TimeZone there = TimeZone.getTimeZone(z[i + 1]);
            String v = turn(h, mi, back ? here : there, back ? there : here, now, on != null && on.day ? on.at : null);
            if (v == null) return null;
            int d = v.indexOf('|');
            r[1 + i / 2] = (z.length > 2 && !back ? z[i] + ": " : "") + v.substring(0, d) + (back ? " in " + (p.equals("georgia") ? "Georgia " + z[i].replace("Country", "(the country)") : z[i]) : z.length > 2 ? "" : india ? " India time" : " here") + v.substring(d + 1);
        }
        return r;
    }

    private static String turn(int h, int mi, TimeZone from, TimeZone to, Calendar now, Calendar on) {
        Calendar c = Calendar.getInstance(from);
        c.setTimeInMillis(now.getTimeInMillis());
        if (on != null) c.set(on.get(Calendar.YEAR), on.get(Calendar.MONTH), on.get(Calendar.DATE));
        int d0 = c.get(Calendar.DAY_OF_YEAR);
        c.get(Calendar.HOUR_OF_DAY);
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, mi);
        c.set(Calendar.SECOND, 0);
        if (from.getOffset(c.getTimeInMillis()) == to.getOffset(c.getTimeInMillis())) return null;
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("h:mm a", Locale.ENGLISH);
        f.setTimeZone(to);
        Calendar mine = Calendar.getInstance(to);
        mine.setTimeInMillis(c.getTimeInMillis());
        int gone = mine.get(Calendar.DAY_OF_YEAR) - d0;
        return f.format(c.getTime()) + "|" + (gone == 0 ? "" : gone == 1 || gone < -300 ? " next day" : " the day before");
    }
}
