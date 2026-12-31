package com.tara.bolchi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lakhs, crores and zeros, both ways (Tara, 30 Dec: "i confuse lakhs crs etc in numbers, 0 etc"): digits get their Indian commas, their size in lakh / crore and the count of
 * their zeros; "2.5 crore" gets its digits; "Rs 25" can become 25 thousand / lakh / crore without typing zeros. Pure Java, no internet.
 */
public final class Amounts {
    private Amounts() { }

    /** What the row shows: `read` = words to read only; each choice = {what the chip says, what a tap writes in place of the last `cut` letters of the text}. */
    public static final class Help {
        public String read = "";
        public int cut;
        public final List<String[]> choices = new ArrayList<>();
    }

    private static final BigDecimal LAKH = new BigDecimal(100000), CRORE = new BigDecimal(10000000);
    private static final BigDecimal MOST = new BigDecimal("999999999999");        // 99,999 crore

    /** 4512750 -> 45,12,750 */
    static String commas(long n) {
        String s = Long.toString(n);
        if (s.length() <= 3) return s;
        StringBuilder b = new StringBuilder("," + s.substring(s.length() - 3));
        s = s.substring(0, s.length() - 3);
        for (; s.length() > 2; s = s.substring(0, s.length() - 2)) b.insert(0, "," + s.substring(s.length() - 2));
        return s + b;
    }

    private static String plain(BigDecimal v) { return v.stripTrailingZeros().toPlainString(); }

    /** The size in the unit people say: "10 lakh", "2.5 crore", "about 45.13 lakh"; null under one lakh. */
    static String size(long n) {
        if (n < 100000) return null;
        BigDecimal v = new BigDecimal(n);
        boolean cr = n >= 10000000;
        BigDecimal r = v.divide(cr ? CRORE : LAKH).setScale(2, RoundingMode.HALF_UP);
        boolean exact = r.multiply(cr ? CRORE : LAKH).compareTo(v) == 0;
        if (!cr && r.compareTo(new BigDecimal(100)) >= 0) return "about 1 crore";      // 99,99,950: nobody says "100 lakh"
        return (exact ? "" : "about ") + plain(r) + (cr ? " crore" : " lakh");
    }

    /** The same amount in the other unit: 2.5 crore = 250 lakh, 25 lakh = 0.25 crore. Null when it would not be exact or helps nobody. */
    static String otherUnit(long n) {
        BigDecimal v = new BigDecimal(n);
        if (n >= 10000000 && n < 10000000000L && n % 1000 == 0) return (n >= 100000000 && n % 100000 == 0 ? commas(n / 100000) : plain(v.divide(LAKH))) + " lakh";
        if (n >= 1000000 && n < 10000000 && n % 100000 == 0) return plain(v.divide(CRORE)) + " crore";
        return null;
    }

    /** "6 zeros" for 1000000; "ends in 3 zeros" when there are other zeros or digits to mix them up with; "" under three. */
    static String zeros(long n) {
        String s = Long.toString(n);
        int end = 0;
        while (end < s.length() - 1 && s.charAt(s.length() - 1 - end) == '0') end++;
        if (end < 3) return "";
        return (s.length() - end > 3 || s.substring(0, s.length() - end).indexOf('0') >= 0 ? "ends in " : "") + end + " zeros";
    }

    private static final String[] ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen",
            "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
    private static final String[] TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

    private static String under100(int n) { return n < 20 ? ONES[n] : TENS[n / 10] + (n % 10 > 0 ? "-" + ONES[n % 10].toLowerCase(Locale.ROOT) : ""); }

    /** 4512750 -> Forty-five Lakh Twelve Thousand Seven Hundred Fifty */
    static String words(long n) {
        if (n == 0) return "Zero";
        StringBuilder b = new StringBuilder();
        if (n >= 10000000) { b.append(words(n / 10000000)).append(" Crore "); n %= 10000000; }
        if (n >= 100000) { b.append(under100((int) (n / 100000))).append(" Lakh "); n %= 100000; }
        if (n >= 1000) { b.append(under100((int) (n / 1000))).append(" Thousand "); n %= 1000; }
        if (n >= 100) { b.append(ONES[(int) (n / 100)]).append(" Hundred "); n %= 100; }
        if (n > 0) b.append(under100((int) n));
        return b.toString().trim();
    }

    // ---------- finding the amount at the end of the text ----------
    private static final String SIGN = "(\\brs\\b\\.?|\\binr\\b|₹|\\brupees\\b|\\btaka\\b)";
    private static final Pattern DIGITS = Pattern.compile("(?:" + SIGN + "( ?))?(?<![\\w,/@#+-]|(?<!\\brs)\\.)(\\d[\\d,]*)( ?(?:/-|rs|taka|rupees))?( ?)$", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> SAID = new HashMap<>();
    static {
        String[] p = ("one 1 two 2 three 3 four 4 five 5 six 6 seven 7 eight 8 nine 9 ten 10 eleven 11 twelve 12 fifteen 15 twenty 20 thirty 30 forty 40 fifty 50 sixty 60 seventy 70 eighty 80 ninety 90 "
                + "ek 1 dui 2 du 2 tin 3 char 4 panch 5 pach 5 choy 6 chhoy 6 sat 7 aat 8 noy 9 dosh 10 das 10 kuri 20 bish 20 tirish 30 trish 30 chollish 40 ponchash 50 shat 60 half 0.5 adha 0.5 adh 0.5 "
                + "der 1.5 deri 1.5 arai 2.5 aarai 2.5 dhai 2.5 adhai 2.5 sowa 1.25 soya 1.25 shoya 1.25").split(" ");
        for (int i = 0; i < p.length; i += 2) SAID.put(p[i], p[i + 1]);
    }
    private static final String UNIT = "(k|thousand|hazar|hajar|hazaar|hajaar|lakhs?|lacs?|lokkho|lokho|crores?|crs?|koti|millions?|billions?|l)";
    private static final String BIG = "twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety", PART = "sare|saare|shaare|sowa|soya|shoya|poune|pouna|pone";
    /** A number word right before the one that was read: "one hundred fifty crore" is not 50 crore. */
    private static final Pattern MORE_BEFORE;
    private static final Pattern SPOKEN = Pattern.compile("(?:" + SIGN + " ?)?(?<![\\w.,/-])((?:(?:" + PART + ") |(?:" + BIG + ")[ -])?(?:\\d[\\d,]*(?:\\.\\d+)?|" + String.join("|", SAID.keySet()) + ")) ?" + UNIT + "( ?)$",
            Pattern.CASE_INSENSITIVE);
    static { MORE_BEFORE = Pattern.compile("(?:\\b(?:" + String.join("|", SAID.keySet()) + "|hundred|thirteen|fourteen|sixteen|seventeen|eighteen|nineteen|and|and a|point|sho|shoto|eksho|" + PART + "|" + BIG + "|lakhs?|lacs?|crores?|koti)|[\\d.])[ -]*$", Pattern.CASE_INSENSITIVE); }
    /** Words that say "this is money". */
    private static final Pattern MONEY = Pattern.compile("\\b(rs|inr|taka|rupees?|salary|beton|ctc|amount|total|pay|payment|paid|basic|bonus|budget|cost|price|bill|loan|emi|fees?|provision|gross|net|advance|gratuity|"
            + "arrears?|deduction|tds|tax|balance|dues?|refund|expenses?|premium|rent|fund|turnover|revenue|sales|profit|lakhs?|lacs?|crores?|khoroch|dam|daam)\\b", Pattern.CASE_INSENSITIVE);
    /** Words that say "this is a number of something else": a phone, an account, a code. They win over MONEY. */
    private static final Pattern NOT_MONEY = Pattern.compile("(\\b(call|phone|mobile|mob|cell|tel|whatsapp|contact|otp|pin|pincode|code|account|acc|acct|a/c|ac|aadh?aa?r|adhaa?r|uan|pan|ifsc|gst|gstin|uid|id|emp|ref|reference|"
            + "order|ticket|token|policy|folio|card|vehicle|room|roll|esic?|challan|utr|txn|transaction|docket|awb|tracking|serial|sr|application|case|employee|staff|year|month|period|meter|consumer|cheque|chq|dd|pnr|flight|train|kolkata|howrah|delhi|mumbai|kmph|km)\\b|\\b(no|nos|number|num|nombor|nomor)\\b\\.? ?:?-? ?$)",
            Pattern.CASE_INSENSITIVE);

    private static final String W = "(\\d{1,3}|" + "one|two|three|four|five|six|seven|eight|nine|ten|twenty|thirty|forty|fifty|ek|dui|tin|char|panch|choy|sat|aat|noy|dosh|kuri|ponchash" + ")", J = " ?(?:and |ar |aar )?";
    /** "1 lakh 20 thousand", "5 crore 30 lakh", "ek lakh ponchash hajar" */
    private static final Pattern JOINED = Pattern.compile("(?<![\\w.,/-])(?:" + W + " ?(?:crores?|cr|koti)" + J + ")?(?:" + W + " ?(?:lakhs?|lacs?|lokkho|lokho)" + J + ")?(?:" + W + " ?(?:thousand|hazar|hajar|hazaar|hajaar|k))?( ?)$", Pattern.CASE_INSENSITIVE);

    private static Help joined(String t) {
        Matcher m = JOINED.matcher(t);
        if (!m.find()) return null;
        long n = 0;
        int parts = 0;
        long[] by = {10000000, 100000, 1000};
        for (int i = 0; i < 3; i++) {
            String g = m.group(i + 1);
            if (g == null) continue;
            long v = Character.isDigit(g.charAt(0)) ? Long.parseLong(g) : Long.parseLong(SAID.get(g.toLowerCase(Locale.ROOT)));
            if (i > 0 && parts > 0 && v > 99) return null;             // "1 lakh 200 thousand": said wrongly, not guessed at
            n += v * by[i];
            parts++;
        }
        if (parts < 2 || MORE_BEFORE.matcher(t.substring(0, m.start())).find()) return null;
        Help h = new Help();
        h.cut = t.length() - m.start();
        h.read = zeros(n);
        h.choices.add(new String[]{commas(n), commas(n) + " "});
        for (String x : new String[]{size(n), otherUnit(n)}) if (x != null && !x.startsWith("about")) h.choices.add(new String[]{x, x + " "});
        return h;
    }

    private static String sentence(String t) {
        int dot = t.lastIndexOf(". ");
        while (dot >= 0 && Rx.of("(?i)(^|[\\s(])(rs|no|mr|mrs|dr)$").matcher(t.substring(0, dot)).find()) dot = dot == 0 ? -1 : t.lastIndexOf(". ", dot - 1);          // "Rs. 25" is no new sentence
        int c = Math.max(t.lastIndexOf('\n'), Math.max(dot, Math.max(t.lastIndexOf("? "), t.lastIndexOf("! "))));
        return c >= 0 ? t.substring(c + 1) : t;
    }

    /**
     * Help for the amount that ends `text` (one trailing space allowed), or null. `amountBox`: the box itself says that it wants an amount. `numberBox`: a box for digits only, so nothing is
     * offered to tap there.
     */
    static Help find(String text, boolean amountBox, boolean numberBox) {
        if (text == null || text.isEmpty()) return null;
        if (text.length() > 160) text = text.substring(text.length() - 160);
        String t = sentence(text);
        if (!numberBox) { Help j = joined(t); if (j != null) return j; }
        Matcher m = SPOKEN.matcher(t);
        if (!numberBox && m.find()) return said(t, m);
        if (!numberBox) {                                                       // "bonus hobe rs 2.5": lakh or crore, nobody pays 2 rupees 50
            Matcher p = Rx.of("(?i)(?:\\brs\\b\\.? ?|\\binr\\b ?|\u20B9 ?)(\\d{1,3}\\.\\d{1,2})( ?)$").matcher(t);
            if (p.find() && p.group(1).matches("\\d{1,2}\\.\\d") && new BigDecimal(p.group(1)).compareTo(BigDecimal.ONE) >= 0 && Rx.of("(?i)\\b(salary|bonus|ctc|budget|provision|cost|payout|package|revenue|turnover|profit|sales|sanction)\\b").matcher(t).find()) {
                Help h = new Help();
                h.cut = p.group(1).length() + p.group(2).length();
                BigDecimal v = new BigDecimal(p.group(1));
                for (int i = 0; i < 2; i++) { long n = v.multiply(i == 0 ? LAKH : CRORE).longValueExact(); h.choices.add(new String[]{plain(v) + (i == 0 ? " lakh = " : " crore = ") + commas(n), commas(n) + " "}); }
                return h;
            }
        }
        m = DIGITS.matcher(t);
        if (!m.find()) return null;
        boolean sign = m.group(1) != null || m.group(4) != null;
        String typed = m.group(3), d = typed.replace(",", "");
        if (typed.endsWith(",") || d.length() > 12 || d.charAt(0) == '0') return null;
        long n = Long.parseLong(d);
        String gap = m.group(5);
        if (m.group(1) != null && m.group(4) == null && d.length() <= 3 && !numberBox) return zerosFor(n, typed + gap);
        if (d.length() < 5) return null;
        if (!sign) {
            String before = t.substring(0, m.start(3));
            if (NOT_MONEY.matcher(d.length() > 6 && d.endsWith("000") ? before.replaceAll("(?i)\\b(month|year|staff|employee|period)\\b", "") : before).find()) return null;          // "total payout this month 128600000"
            if (d.length() == 10 && d.charAt(0) >= '6' && d.charAt(0) <= '9' && !d.endsWith("000")) return null;         // a phone number
            boolean money = amountBox || MONEY.matcher(before).find();
            if (d.length() >= 10 && !money) return null;                                                                  // an account or phone number that happens to end in zeros
            if (d.length() > 10 && !d.endsWith("000")) return null;
            if (d.equals(typed) && d.matches("20[0-4]\\d(0[1-9]|1[0-2])|(0[1-9]|[12]\\d|3[01])(0[1-9]|1[0-2])20[0-4]\\d")) return null;       // 202612, 30122026: a month, a date
            boolean round = d.endsWith("000");
            if (!round && !money) return null;
        }
        Help h = new Help();
        h.cut = typed.length() + (m.group(4) == null ? 0 : m.group(4).length()) + gap.length();
        String tail = (m.group(4) == null ? "" : m.group(4)) + " ", size = size(n), z = zeros(n);
        String c = commas(n);
        boolean exact = size != null && !size.startsWith("about");
        h.read = (exact || size == null ? "" : size) + (z.isEmpty() ? "" : (exact || size == null ? "" : " \u00B7 ") + z);
        if (numberBox) { h.read = c + (size == null ? "" : "  =  " + size) + (z.isEmpty() ? "" : "  \u00B7  " + z); return h; }
        if (!c.equals(typed)) h.choices.add(new String[]{c, c + tail});
        if (exact) { h.choices.add(new String[]{size, size + " "}); String o = otherUnit(n); if (o != null) h.choices.add(new String[]{o, o + " "}); }
        if (sign) h.choices.add(new String[]{words(n), (c.equals(typed) ? typed : c) + (m.group(4) == null ? "" : m.group(4)) + " (" + (m.group(4) == null ? "Rupees " : "") + words(n) + " only) "});
        return h.choices.isEmpty() && h.read.isEmpty() ? null : h;
    }

    /** "2.5 crore" -> 2,50,00,000 (and 250 lakh). */
    private static Help said(String t, Matcher m) {
        String num = m.group(2).toLowerCase(Locale.ROOT), unit = m.group(3).toLowerCase(Locale.ROOT);
        boolean k = unit.equals("k");
        if (k && (!Character.isDigit(num.charAt(0)) || m.group(4).isEmpty() && m.group(1) == null && num.length() < 2)) return null;
        if (unit.equals("l") && (!m.group(3).equals("L") || !Character.isDigit(num.charAt(0)) || num.indexOf('.') < 0 && !MONEY.matcher(t.substring(0, m.start(2))).find())) return null;       // "5 l water"
        if (MORE_BEFORE.matcher(t.substring(0, m.start(2))).find()) return null;
        BigDecimal add = BigDecimal.ZERO;
        int gap = Math.max(num.indexOf(' '), num.indexOf('-'));
        if (gap > 0) {
            String p = num.substring(0, gap);
            num = num.substring(gap + 1);
            boolean tens = p.matches(BIG);
            BigDecimal one = SAID.containsKey(num) ? new BigDecimal(SAID.get(num)) : null;
            if (tens && (one == null || !num.matches("one|two|three|four|five|six|seven|eight|nine"))) return null;
            if (!tens && one != null && one.scale() > 0) return null;
            add = tens ? new BigDecimal(SAID.get(p)) : new BigDecimal(p.startsWith("sa") || p.startsWith("shaa") ? "0.5" : p.startsWith("po") ? "-0.25" : "0.25");
        }
        BigDecimal v;
        try { v = new BigDecimal(SAID.containsKey(num) ? SAID.get(num) : num.replace(",", "")).add(add); } catch (Exception e) { return null; }
        char u = unit.charAt(0);
        v = v.multiply(u == 'm' ? new BigDecimal(1000000) : u == 'b' ? new BigDecimal(1000000000) : u == 'l' ? LAKH : unit.startsWith("c") || unit.equals("koti") ? CRORE : new BigDecimal(1000));
        if (v.signum() <= 0 || v.compareTo(MOST) > 0 || v.stripTrailingZeros().scale() > 0) return null;
        long n = v.longValueExact();
        Help h = new Help();
        h.cut = t.length() - m.start(2);
        h.read = zeros(n);
        h.choices.add(new String[]{commas(n), commas(n) + " "});
        String size = size(n), o = otherUnit(n);
        String was = plain(new BigDecimal(SAID.containsKey(num) ? SAID.get(num) : num.replace(",", "")).add(add)) + (u == 'l' ? " lakh" : unit.startsWith("c") || unit.equals("koti") ? " crore" : u == 'm' ? " million" : u == 'b' ? " billion" : " thousand");
        for (String s : new String[]{size, o}) if (s != null && !s.startsWith("about") && !s.equals(was)) h.choices.add(new String[]{s, s + " "});
        return h;
    }

    /** "Rs 25": the zeros need not be typed. */
    private static Help zerosFor(long n, String typed) {
        if (n == 0) return null;
        Help h = new Help();
        h.cut = typed.length();
        long[] by = {1000, 100000, 10000000};
        String[] name = {" thousand", " lakh", " crore"};
        for (int i = 0; i < 3; i++) h.choices.add(new String[]{n + name[i] + " = " + commas(n * by[i]), commas(n * by[i]) + " "});
        return h;
    }
}
