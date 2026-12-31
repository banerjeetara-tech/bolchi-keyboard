package com.tara.bolchi;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Version 161 (Tara, 30 Dec: "smart features as many as you can pull, but not making the keyboard so clumsy or typing slow"): what the word row can offer after a finished word or
 * number. ONE offer at a time, in the word row's own place, never a new button or row, nothing changed without her tap, no internet and no AI key. Pure Java.
 */
public final class Smart {
    private Smart() { }

    public static final String REMIND = "remind", EDIT = "edit", LIST = "list", SUM = "sum", DATE = "date", DAY = "day", AMOUNT = "amount", ID = "id", LEARN = "learn", GREET = "greet",
            TOTAL = "total", SPLIT = "split", PAY = "pay", EMI = "emi", HOURS = "hours", ABROAD = "abroad", CONTACT = "contact",
            LOST = "lost", GIST = "gist", READ = "read", MEAN = "mean", ASK = "ask", PHOTO = "photo", VOICE = "voice", WHOM = "whom", KEEP = "keep", LIKE = "like", TRAIN = "train", HANDS = "hands";

    /** One thing to tap. `cut` letters before the cursor are replaced by `put`; or the whole box by `whole`; or `at` goes to the calendar. */
    public static final class Chip {
        public final String show;
        public int cut;
        public String put, whole;
        public Calendar at;
        public Runnable run;                    // does something else than writing
        Chip(String show) { this.show = show; }
        static Chip write(String show, int cut, String put) { Chip c = new Chip(show); c.cut = cut; c.put = put; return c; }
        static Chip run(String show, Runnable r) { Chip c = new Chip(show); c.run = r; return c; }
        static Chip whole(String show, String text) { Chip c = new Chip(show); c.whole = text; return c; }
    }

    public static final class Offer {
        public final String kind, seen;         // `seen` = the text before the cursor it was made for: a tap does nothing when that text is gone
        public String read = "";                // words to read, not to tap
        public boolean warn;
        public String base;                     // spoken offers: the text that stood in the box before the sentence
        public final List<Chip> chips = new ArrayList<>();
        Offer(String kind, String seen) { this.kind = kind; this.seen = seen; }
        Offer read(String s) { read = s; return this; }
        Offer add(Chip c) { chips.add(c); return this; }
    }

    /** A quick look first: nearly every message holds no digit and none of these words, and stops here. */
    private static final Pattern GATE = Pattern.compile("\\d|@|\\b(?:kal|kalke|porshu|parshu|poroshu|aaj|aj|ajke|aajke|tomorrow|tmrw|tmr|today|tonight|(?:sun|mon|tues|wednes|thurs|fri|satur)day"
            + "|\\w{3,}bar|ghonta|hour|lakhs?|lacs?|crores?|crs?|koti|hazar|hajar|thousand|working days|noon|midnight)\\b", Pattern.CASE_INSENSITIVE);

    /** The offer for the text before the cursor, or null. `off` holds the kinds she switched off (",sum,day,"). `amountBox`: the box asks for an amount. */
    public static Offer find(String before, Calendar now, String off, boolean amountBox) {
        try { return look(before, now, off, amountBox); } catch (ArithmeticException | NumberFormatException e) { return null; }        // a number longer than any amount or date
    }

    private static Offer look(String before, Calendar now, String off, boolean amountBox) {
        if (before == null || before.length() < 2 || !GATE.matcher(before).find()) return null;
        String line = before.substring(before.lastIndexOf('\n') + 1);
        String t = line.replaceAll("\\s+$", "");
        if (t.length() < 3) return null;
        char e = t.charAt(t.length() - 1);
        if (Character.isLetterOrDigit(e) || e == '-' || e == '%') {
            if (on(off, ID)) {
                String[] r = IdCheck.find(t);
                if (r != null && r[1].equals("bad")) { Offer o = new Offer(ID, before).read("\u26A0 Check this " + r[0] + ": " + r[2]); o.warn = true; return o; }
            }
            if (on(off, CONTACT)) {
                String mob = More.mobile(t);
                if (mob != null) { Offer o = new Offer(CONTACT, before).read("\u26A0 " + mob); o.warn = true; return o; }
            }
            final String q = Say.fold(t);                                            // for reading only: "1 lakh 20 thousand" is one amount
            int sp = line.length() - t.length();                                    // spaces she typed after it are part of what is replaced
            if (on(off, SUM)) {
                String[] r = Say.unclear(q) ? null : SalaryMath.find(q);        // "12-15 lpa" is two figures
                if (r == null) r = Say.sum(q);
                if (r != null && r[0].startsWith("a ")) {                                    // "ctc 15 lakh": the month, and the digits of the lakh as before
                    Offer o = new Offer(SUM, before).read(r[0]).add(Chip.write(r[1], sp, " = " + r[1] + " " + r[0] + " "));
                    if (r.length > 2) o.add(Chip.write(r[2], sp, " (" + r[2] + ") "));
                    Amounts.Help h = r[0].equals("a month") && on(off, AMOUNT) && !t.matches("(?i).*(lpa|annum|year|yearly|annually|p\\.?a\\.?|bochore|bochhore)") ? Amounts.find(line, amountBox, false) : null;
                    if (h != null) for (String[] c : h.choices) o.add(Chip.write(c[0], h.cut, c[1]));
                    return o;
                }
                if (r != null) {
                    Offer o = new Offer(SUM, before).read(r[0]).add(Chip.write(r[1], sp, " = " + r[1] + " "));
                    if (r.length > 2) o.add(Chip.write(r[2], sp, " (" + r[2] + ") "));
                    return o;
                }
                r = Say.convert(q);
                if (r != null) return chips(SUM, before, r, sp, " = ", " ");
            }
            Offer x = on(off, EMI) ? chips(EMI, before, or(More.emi(q), () -> Say.emi(q)), sp, " (EMI ", ") ") : null;
            if (x != null) x.chips.get(1).put = " (" + x.chips.get(1).show + ") ";
            if (x == null && on(off, PAY)) {
                x = chips(PAY, before, or(More.pay(q), () -> Say.pay(q, now)), sp, " = ", " ");
                if (x != null) for (Chip c : x.chips) if (c.show.contains(" days: ")) c.put = " = " + c.show.replaceAll("^\\d+ days: ", "") + " ";            // "30 days: 25,500" writes 25,500
            }
            if (x == null && on(off, SPLIT)) x = chips(SPLIT, before, or(More.split(q), () -> Say.split(q)), sp, " = ", " each ");
            if (x == null && on(off, HOURS)) x = chips(HOURS, before, or(More.hours(t), () -> Say.hours(t)), sp, " (", ") ");
            if (x == null && on(off, ABROAD)) {
                x = chips(ABROAD, before, Zones.find(t, now), sp, " (", ") ");
                if (x != null) for (Chip c : x.chips) c.put = " (" + (c.show.indexOf(": ") < 0 ? c.show : c.show.substring(c.show.indexOf(": ") + 2).replaceFirst("([AP]M)", "$1" + (x.read.startsWith("India") ? " India time" : " here"))) + ") ";        // two places: short on the chip, so that both fit, whole in the message
            }
            if (x == null && on(off, DATE)) {
                String[] r = Rx.of("(?i)koto ?din|how many days").matcher(t).find() ? or(Say.date(t, now), () -> DateMath.find(t, now)) : or(DateMath.find(t, now), () -> Say.date(t, now));
                if (r != null) { boolean d = r[0].equals("date"); r[0] = "="; x = chips(DATE, before, r, sp, d ? " = " : " (", d ? " " : ") "); }
            }
            if (x != null) return x;
        }
        if (on(off, TOTAL)) {
            final String whole = Say.fold(before), again = before.length() >= 160 ? null : Say.total(whole);
            Offer x = chips(TOTAL, before, or(More.total(whole, before.length() >= 160), () -> again == null ? null : More.total(again, false)), before.length() - before.replaceAll("[\\s:=?-]+$", "").length(), " = ", " ");
            if (x != null) return x;
        }
        if (on(off, CONTACT) && t.indexOf('@') >= 0) {
            String[] m = More.mail(t);
            if (m != null) {
                int from = before.lastIndexOf('@') + 1;
                return new Offer(CONTACT, before).read("\u26A0 " + m[0] + " ?").add(Chip.write("Write " + m[1], before.length() - from, m[1] + before.substring(from + m[0].length())));
            }
        }
        if (on(off, AMOUNT)) {
            Amounts.Help h = Amounts.find(line, amountBox, false);
            if (h != null) {
                Offer o = new Offer(AMOUNT, before).read(h.read);
                for (String[] c : h.choices) o.add(Chip.write(c[0], h.cut, c[1]));
                return o;
            }
        }
        if (on(off, DAY)) {
            String none = More.noDate(line, now);
            if (none != null) { Offer o = new Offer(DAY, before).read("\u26A0 " + none); o.warn = true; return o; }
            String day = Character.isLetterOrDigit(before.charAt(before.length() - 1)) ? before + " " : before;          // "26 jan is monday": no space needed
            String[] d = DayDate.check(day, now);
            if (d != null) {
                int from = Integer.parseInt(d[3]), to = Integer.parseInt(d[4]);
                Offer o = new Offer(DAY, before).read("\u26A0 " + d[2]).add(Chip.write("Write " + d[1], before.length() - from, d[1] + before.substring(Math.min(to, before.length()))));
                o.warn = true;
                return o;
            }
        }
        if (on(off, REMIND)) {
            Remind.Hit h = Remind.find(t, now);
            if (h != null && h.time) {
                Chip c = new Chip("\u23F0 Remind me: " + new java.text.SimpleDateFormat("EEE d MMM, h:mm a", Locale.ENGLISH).format(h.at.getTime())
                        + (h.abroad ? now.getTimeZone().getID().matches("Asia/(Kolkata|Calcutta)") ? " India time" : " here" : ""));
                c.at = h.at;
                return new Offer(REMIND, before).add(c);
            }
        }
        return null;
    }

    private static String[] or(String[] a, java.util.function.Supplier<String[]> b) { return a != null ? a : b.get(); }

    private static Offer chips(String kind, String before, String[] r, int cut, String pre, String post) {
        if (r == null) return null;
        Offer o = new Offer(kind, before).read(r[0]);
        for (int i = 1; i < r.length; i++) o.add(Chip.write(r[i], cut, pre + r[i] + post));
        return o;
    }

    /** What a sentence just spoken after `box` could mean besides its own words: a change ("Monday noy Tuesday") or a numbered list ("point one ..."). */
    public static Offer spoken(String box, String said, String off) {
        String all = box + said;
        if (on(off, LIST)) {
            String l = SpeakList.find(said.trim());
            if (l != null) return from(new Offer(LIST, all), box).add(Chip.whole("Make it a numbered list", listed(box, l))).add(new Chip("keep as it is"));
        }
        if (on(off, EDIT)) {
            String n = VoiceEdit.apply(box, said.trim());
            if (n != null && !n.equals(box)) return from(new Offer(EDIT, all), box).add(Chip.whole(VoiceEdit.brief(box, n), n)).add(new Chip("keep both"));
        }
        return null;
    }

    private static Offer from(Offer o, String box) { o.base = box; return o; }

    static String listed(String box, String l) { return (box.trim().isEmpty() ? "" : box.replaceAll("\\s+$", "") + "\n") + l; }

    static boolean on(String off, String kind) { return off == null || !off.contains("," + kind + ","); }
}
