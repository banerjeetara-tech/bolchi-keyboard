package com.tara.bolchi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks at what the AI made of her message (Fix my grammar, Rewrite it better, Change tone, replies) before she sees it (Tara, 30 Dec: "gives nothing new or else false").
 * `clean` takes off what is not the message (thinking, "Here is ...", quotes). `judge` says whether it is the same text again, or what is wrong with it: a number, day or name lost or made up,
 * a "not" lost, another language, an answer instead of a rewrite, "he" / "sir" nobody mentioned, half a message. It knows signs, not meaning: a wrong sentence without any of these signs gets through.
 * Pure Java (needs Words for names and Bengali words), tested on a PC.
 */
final class RewriteCheck {
    private RewriteCheck() { }

    static final int GRAMMAR = -2, REWRITE = -1;          // otherwise a number of Converter.TONES: 0 write it for me, 1 formal, 2 friendly, 3 short, 4 polite, 5 email, 6 funny
    private static final int WRITE = 0, FRIENDLY = 2, SHORT = 3, EMAIL = 5, FUNNY = 6;

    static final class Verdict {
        boolean same;            // her own words again (marks and capitals aside)
        boolean marksOnly;       // the same words, but other marks or capitals
        String wrong;            // never shown to her: why, in plain words ("it left out 5 pm")
        String likely;           // most often wrong, sometimes fine ("not in office" / "out of office"): shown only when the AI, asked to compare both, sees no difference
        String doubt;            // may be shown, with this note beside it
        boolean stays;           // a comparison that finds nothing does not silence it: the note stays beside the answer
        boolean ok() { return wrong == null; }
    }

    private static Set<String> set(String s) { return new HashSet<>(Arrays.asList(s.split(" "))); }

    // ---------- taking off what is not the message ----------
    static String noThinking(String s) {
        String t = s.replaceAll("(?is)<(think|thinking|reasoning)>.*?</\\1>", "");
        int close = t.toLowerCase(Locale.ROOT).lastIndexOf("</think>");            // some services leave out the opening mark
        if (close >= 0) t = t.substring(close + 8);
        if (t.matches("(?is)\\s*<think(ing)?>.*")) return "";                       // never finished thinking: there is no answer
        return t.trim();
    }

    private static final String IT = "(?:message|version|text|rewrite|rewritten|rephrased|sentence|wording|tone|grammar|draft|reply|replies|original|translation)";
    private static final Pattern LEAD = Pattern.compile("(?i)^(?:(?:sure|certainly|of course|absolutely|okay|ok|great)\\b[^\\n:]{0,60}[,.!:]\\s*)?"
            + "(?:here(?:'s| is| are)\\b[^\\n:]{0,60}\\b" + IT + "\\b[^\\n:]{0,40}|here you go|(?:the )?(?:re-?written|revised|corrected|improved|polished|edited|formal|friendly|polite|short(?:er)?|funny|casual|professional|final|better)\\b[^\\n:]{0,40}\\b" + IT + "|"
            + "rewritten|rewrite|revised|corrected|output|version(?: 1)?|option (?:1|a|one))\\s*:\\s*");
    private static final Pattern LEAD_LINE = Pattern.compile("(?i)^(?:sure|certainly|of course|absolutely|okay|great)?[^\\n]{0,20}\\b(?:here(?:'s| is| are)\\b[^\\n]{0,60}\\b" + IT + "|i(?:'ve| have) (?:rewritten|corrected|revised|rephrased))\\b[^\\n]{0,60}[:.!]\\s*\\n+");
    private static final Pattern TAIL = Pattern.compile("(?i)\\n\\s*(?:-{3,}\\s*\\n\\s*)?\\(?\\s*(?:(?:note|explanation|changes made|what changed)\\s*:[^\\n]{0,200}\\b" + IT + "\\b|(?:i|i've|i have) (?:kept|changed|corrected|made|used|added|replaced|fixed|softened)\\b[^\\n]{0,120}\\b" + IT + "\\b"
            + "|let me know if you(?:'d| would)? (?:like|want|need) (?:another|a different|any (?:other |more )?changes|me to (?:make|change|adjust|rewrite|rephrase|try))\\b|(?:would|do) you (?:like|want) (?:another|a different|me to (?:make|change|adjust|rewrite|rephrase|try))\\b)");
    private static final Pattern SECOND = Pattern.compile("(?i)\\n\\s*\\**(?:(?:option|version|alternative) (?:2|b|two)\\b|or\\s*:)");
    private static final Pattern NOUN = Pattern.compile("(?i)\\b" + IT + "\\b");

    /** The message alone. Nothing is taken off that stands in her own text too. */
    static String clean(String ai, String src) {
        if (ai == null) return "";
        String t = noThinking(ai).replace("\r", "");
        t = t.replaceAll("(?i)</?message>", "").trim();
        String l0 = src.toLowerCase(Locale.ROOT);
        if (!l0.contains("let me know")) t = t.replaceAll("(?is)\\s+let me know if you(?:'d| would) like (?:me to (?:make|change|adjust|rewrite|rephrase|try)|any (?:other )?changes|another version|a different)[^\\n]*$", "").trim();
        if (!l0.contains("subject")) t = t.replaceAll("(?i)^\\**(?:subject|\u09AC\u09BF\u09B7\u09AF\u09BC|\u09AC\u09BF\u09B7\u09AF\u09BC|\u0935\u093F\u0937\u092F)\\**\\s*:[^\\n]*\\n+", "").trim();          // she writes the subject herself
        t = t.replaceAll("(?s)^```[a-z]*\\s*\\n(.*?)\\n?```\\s*$", "$1").trim();
        boolean own = NOUN.matcher(src).find();                 // she writes about a message or a draft herself: nothing is guessed away
        boolean many = t.matches("(?is)^\\**(?:option|version) (?:1|a|one)\\b.*") || LEAD_LINE.matcher(t).find() || LEAD.matcher(t.replace("**", "")).find();
        for (int i = 0; i < 3 && !own; i++) {
            String was = t;
            Matcher m = LEAD_LINE.matcher(t);
            if (m.find()) t = t.substring(m.end()).trim();
            m = LEAD.matcher(t.replace("**", ""));
            if (m.find() && m.end() < t.replace("**", "").length()) t = t.replace("**", "").substring(m.end()).trim();
            m = TAIL.matcher(t);
            if (m.find() && enough(t.substring(0, m.start()), src)) t = t.substring(0, m.start()).trim();
            m = SECOND.matcher(t);
            if (many && m.find() && enough(t.substring(0, m.start()), src)) t = t.substring(0, m.start()).trim();
            t = unquote(t, src);
            if (t.equals(was)) break;
        }
        if (src.indexOf('*') < 0) t = t.replaceAll("\\*\\*(\\S(?:[^*]*\\S)?)\\*\\*", "$1").replaceAll("(?<![\\w*])\\*(\\S(?:[^*\\n]*\\S)?)\\*(?![\\w*])", "$1");
        if (src.indexOf('\u2014') < 0 && src.indexOf('\u2013') < 0) t = t.replaceAll("(?<=\\d)\\s*\u2014\\s*(?=\\d)", "-").replaceAll("\\s*\u2014\\s*", ", ");              // she never writes the long dash
        // "[Your Name]" alone on the last line, "Dear [Name],": taken off, what is left is whole
        if (!HOLE.matcher(src).find()) {
            t = t.replaceAll("(?s)(\\n\\s*" + HOLE.pattern() + "[.,]?\\s*)+$", "").trim();
            t = t.replaceAll("(?i)^(hi|hello|dear|hey)\\s+" + HOLE.pattern(), "Hello");
        }
        return t.trim();
    }

    /** More than a greeting stands there: at least half as many words as she wrote. */
    private static boolean enough(String part, String src) { int n = words(part).size(); return n >= 2 && n * 2 >= Math.min(words(src).size(), 24); }

    private static String unquote(String t, String src) {
        if (t.length() < 3) return t;
        char a = t.charAt(0), b = t.charAt(t.length() - 1);
        boolean q = a == '"' && b == '"' || a == '\u201C' && b == '\u201D' || a == '\'' && b == '\'' || a == '`' && b == '`' || a == '\u2018' && b == '\u2019';
        if (!q || src.trim().length() > 0 && src.trim().charAt(0) == a) return t;
        String in = t.substring(1, t.length() - 1);
        return in.indexOf(a) >= 0 && a != '\'' ? t : in.trim();
    }

    private static final Pattern HOLE = Pattern.compile("(?:\\[(?=[^\\]\\n]*[A-Za-z\u0980-\u09FF\u0900-\u097F])[^\\]\\n]{2,40}\\]|\\{\\{?[A-Za-z][^}\\n]{1,30}\\}\\}?|<(?!/?message)[A-Z][A-Za-z ]{2,25}>)");

    // ---------- words ----------
    private static final class W { String raw, low; boolean first; }        // first = begins a sentence or a line (its capital says nothing)

    private static boolean letter(char c) { int ty = Character.getType(c); return Character.isLetterOrDigit(c) || ty == Character.NON_SPACING_MARK || ty == Character.COMBINING_SPACING_MARK || c == '\u200C' || c == '\u200D'; }

    private static List<W> words(String s) {
        List<W> out = new ArrayList<>();
        boolean first = true;
        int i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (!letter(c)) {
                if (".!?\u0964\n:;\"\u201C\u2022(".indexOf(c) >= 0) first = true;
                i++;
                continue;
            }
            int a = i;
            while (i < n && (letter(s.charAt(i)) || ("'\u2019".indexOf(s.charAt(i)) >= 0 || ".,:".indexOf(s.charAt(i)) >= 0 && Character.isDigit(s.charAt(i - 1)) && i + 1 < n && Character.isDigit(s.charAt(i + 1))) && i + 1 < n && letter(s.charAt(i + 1)))) i++;
            W w = new W();
            w.raw = s.substring(a, i);
            w.low = w.raw.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
            w.first = first;
            first = false;
            out.add(w);
        }
        return out;
    }

    private static final String[][] LONG = {{"i'm", "i am"}, {"im", "i am"}, {"i'll", "i will"}, {"i've", "i have"}, {"i'd", "i would"}, {"can't", "can not"}, {"cannot", "can not"}, {"cant", "can not"}, {"won't", "will not"}, {"wont", "will not"},
            {"it's", "it is"}, {"that's", "that is"}, {"there's", "there is"}, {"let's", "let us"}, {"what's", "what is"}, {"where's", "where is"}, {"who's", "who is"}, {"how's", "how is"}, {"he's", "he is"}, {"she's", "she is"}};
    private static final Map<String, String> FULL = new HashMap<>();
    static { for (String[] p : LONG) FULL.put(p[0], p[1]); }

    /** Short forms written out, marks and capitals gone: two texts with the same `plain` say the same in the same words. */
    static String plain(String s) {
        StringBuilder b = new StringBuilder();
        for (W w : words(s)) {
            String l = w.low, f = FULL.get(l);
            if (f == null && l.endsWith("n't")) f = l.substring(0, l.length() - 3) + " not";
            else if (f == null && l.endsWith("'re")) f = l.substring(0, l.length() - 3) + " are";
            else if (f == null && l.endsWith("'ll")) f = l.substring(0, l.length() - 3) + " will";
            else if (f == null && l.endsWith("'ve")) f = l.substring(0, l.length() - 3) + " have";
            b.append(f == null ? l : f).append(' ');
        }
        return b.toString().trim();
    }

    /** How many words of the answer are not her own ones in their place. */
    static int changed(String src, String out) {
        TextDiff d = TextDiff.compare(plain(src), plain(out));
        return d == null ? 99 : Math.max(d.added, d.removed);
    }

    // ---------- language ----------
    private static final Set<String> HINDI = set("hai hain hoon hun ho tha thi the nahi nahin kya kyun kyon mera meri mere tera teri tere aap aapka aapki aapko tum tumhara mujhe tumhe hum humko main mein mai raha rahi rahe gaya gayi karo karna kar karke kab kaise kahan aur lekin abhi bhi ka ki ko se wala wali chahiye sakta sakti sakte liye baad kal aaj dijiye dijiyega kijiye kripya kripaya karein karenge gaye bhejo bataiye chutti paas lekin yeh woh unka uska iska");
    private static final Set<String> BANGLA = set("ta gulo gulir er theke korte dite nite tomra tader oder oke take ora ami tumi apni amar tomar apnar amake tomake apnake amra tomra ache achhe achi nei noy na ki keno kobe kothay kemon korbo korbe korchi korchhi korche korechi koro korun bolo bolun jabo jabe jacchi jachhi hobe hoyeche holo ektu eta ota ebong kintu ekhon kal aaj aj khub bhalo valo sathe jonno theke diye niye ke dao din pathao pathan parbo parbe parbo parchi chai dekho dekhun shorir kharap bari kaj");
    private static final Set<String> SHARED = set("ta er take ora paas the main ho mere tum hum ki ke na se kar to are take he me so her do has hi in is it on an at a i");

    private static int bengali(String s) { int n = 0; for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= '\u0980' && s.charAt(i) <= '\u09FF') n++; return n; }
    private static int nagari(String s) { int n = 0; for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= '\u0900' && s.charAt(i) <= '\u097F') n++; return n; }
    private static int latin(String s) { int n = 0; for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z') n++; } return n; }

    /** The part of the words in English letters that is Bengali / Hindi. */
    private static float desi(List<W> l) {
        int n = 0, d = 0;
        for (W w : l) {
            if (!w.low.matches("[a-z']+")) continue;
            n++;
            boolean b = HINDI.contains(w.low) || BANGLA.contains(w.low);
            if (b ? !SHARED.contains(w.low) : w.low.length() > 2 && w.low.indexOf('\'') < 0 && SpeechGuard.surelyBengali(w.low)) d++;
        }
        return n == 0 ? 0 : (float) d / n;
    }

    /** What the message is written in, for the request: "" when it is English. */
    static String language(String s) {
        int b = bengali(s), h = nagari(s), l = latin(s);
        if (b > h && b * 3 > l) return l * 4 > b ? "Bengali in Bengali script, with some English words" : "Bengali in Bengali script";
        if (h > 0 && h * 3 > l) return l * 4 > h ? "Hindi in Devanagari script, with some English words" : "Hindi in Devanagari script";
        List<W> w = words(s);
        float d = desi(w);
        if (d < 0.12f) return "";
        int hi = 0, bn = 0;
        for (W x : w) { if (HINDI.contains(x.low) && !BANGLA.contains(x.low)) hi++; if (BANGLA.contains(x.low) && !HINDI.contains(x.low)) bn++; }
        String name = hi > bn ? "Hinglish (Hindi written in English letters)" : "Banglish (Bengali written in English letters)";
        return d < 0.75f ? name + " mixed with English words" : name;
    }

    private static String wrongLanguage(String src, String out, List<W> a, List<W> b) {
        int sb = bengali(src), sh = nagari(src), sl = latin(src), ob = bengali(out), oh = nagari(out), ol = latin(out);
        String msg = "it changed the language";
        if (sb > sh && sb >= sl) return ob * 2 < ol || oh > ob ? msg : null;
        if (sh > sb && sh >= sl) return oh * 2 < ol || ob > oh ? msg : null;
        if (sb + sh == 0 && ob + oh > 0) return msg;
        if ((sb + sh) * 4 > sl && ob + oh == 0) return msg;
        if (sl == 0 || sb + sh > 0) return null;
        float x = desi(a), y = desi(b);
        if (a.size() >= 2 && x >= 0.34f && y < 0.4f * x) return msg;
        int en = 0;
        for (W w : a) if (w.low.matches("[a-z']+") && (Words.inDictionary(w.low) || w.low.indexOf('\'') > 0)) en++;
        if (x < 0.05f && y > 0.25f && en * 100 >= a.size() * 85 && a.size() > 3) return msg;
        int sHi = 0, sBn = 0, oHi = 0, oBn = 0;
        for (W w : a) { if (HINDI.contains(w.low) && !BANGLA.contains(w.low) && !SHARED.contains(w.low)) sHi++; if (BANGLA.contains(w.low) && !HINDI.contains(w.low)) sBn++; }
        for (W w : b) { if (HINDI.contains(w.low) && !BANGLA.contains(w.low) && !SHARED.contains(w.low)) oHi++; if (BANGLA.contains(w.low) && !HINDI.contains(w.low)) oBn++; }
        if (sHi >= 1 && sBn == 0 && oHi == 0 && oBn >= 2 || sBn >= 1 && sHi == 0 && oBn == 0 && oHi >= 2) return msg;
        return null;
    }

    // ---------- numbers ----------
    private static final Map<String, Integer> NUM = new HashMap<>();
    static {
        String[] g = {"0 zero shunno", "2 two twice second du couple dui duto duita do both \u09A6\u09C1\u0987 \u09A6\u09C1\u099F\u09CB \u0926\u094B", "3 three thrice third tin tinte tinta teen \u09A4\u09BF\u09A8 \u09A4\u09BF\u09A8\u099F\u09C7 \u0924\u0940\u0928", "4 four char charte charta chaar \u099A\u09BE\u09B0 \u099A\u09BE\u09B0\u099F\u09C7 \u091A\u093E\u0930",
                "5 five pach panch paanch pachta panchta \u09AA\u09BE\u0981\u099A \u09AA\u09BE\u0981\u099A\u099F\u09BE \u092A\u093E\u0902\u091A \u092A\u093E\u0901\u091A", "6 six choy chhoy choyta chhoyta chhe \u099B\u09AF\u09BC \u099B\u09DF \u099B\u099F\u09BE \u091B\u0939", "7 seven sat saat satta saatta \u09B8\u09BE\u09A4 \u09B8\u09BE\u09A4\u099F\u09BE \u0938\u093E\u0924",
                "8 eight aat atta aatta aath \u0986\u099F \u0986\u099F\u099F\u09BE \u0906\u0920", "9 nine noy noyta nau \u09A8\u09AF\u09BC \u09A8\u09DF \u09A8\u099F\u09BE \u0928\u094C", "10 ten dosh doshta das \u09A6\u09B6 \u09A6\u09B6\u099F\u09BE \u0926\u0938", "11 eleven egaro gyarah \u098F\u0997\u09BE\u09B0\u09CB", "12 twelve noon midnight dozen baro barah \u09AC\u09BE\u09B0\u09CB",
                "13 thirteen tero", "14 fourteen choddo", "15 fifteen ponero pandrah \u09AA\u09A8\u09C7\u09B0\u09CB", "16 sixteen sholo", "17 seventeen sotero", "18 eighteen atharo", "19 nineteen unish", "20 twenty bish kuri bees \u0995\u09C1\u09A1\u09BC\u09BF \u09AC\u09BF\u09B6", "25 twentyfive pochish", "30 thirty tirish tees \u09A4\u09CD\u09B0\u09BF\u09B6",
                "40 forty chollish", "45 fortyfive", "50 fifty ponchash pochas half ordhek adha \u09AA\u099E\u09CD\u099A\u09BE\u09B6", "60 sixty shat", "70 seventy", "80 eighty ashi", "90 ninety", "100 hundred eksho sau \u098F\u0995\u09B6\u09CB", "200 dusho duisho \u09A6\u09C1\u09B6\u09CB", "300 tinsho \u09A4\u09BF\u09A8\u09B6\u09CB", "400 charsho \u099A\u09BE\u09B0\u09B6\u09CB", "500 pachsho panchsho \u09AA\u09BE\u0981\u099A\u09B6\u09CB",
                "600 chhosho choysho", "700 satsho", "800 atsho", "900 noysho"};
        for (String s : g) { String[] p = s.split(" "); for (int i = 1; i < p.length; i++) NUM.put(p[i], Integer.parseInt(p[0])); }
    }
    /** These count only as a number that must stay, never as one made up: they are everyday words too. */
    private static final Set<String> LOOSE = set("second third du both couple twice thrice noon midnight dozen half ordhek adha do char sat das noy zero shunno baro bish bees tees tero shat ashi kuri aat atta satta nau hundred sau");
    private static final Pattern DIGITS = Pattern.compile("(?<![\\d.,:])(\\d+(?:[.,:]\\d+)*)(?:\\s*(k|lakhs?|lacs?|lakh|crores?|cr|thousand|hajar|hazar|million|mn)(?![a-z]))?", Pattern.CASE_INSENSITIVE);

    private static String ascii(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c >= '\u09E6' && c <= '\u09EF' ? (char) (c - '\u09E6' + '0') : c >= '\u0966' && c <= '\u096F' ? (char) (c - '\u0966' + '0') : c);
        }
        return b.toString();
    }

    /** Every number written with digits, by its value: 3:00 = 3, 5.30 = 5:30, 50k = 50,000. */
    private static Map<String, String> digits(String s0) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        Matcher m = DIGITS.matcher(ascii(s0).replaceAll("(?i)\\b(2m[a-z]+|2day|2nite|gr8|b4|l8r?|m8|w8|1stly|2ndly|3rdly|sum1|some1|any1|every1|no1|2gether|4ever|4got)\\b|\\b2(?=\\s+(?:u|ur|you|your|me|him|her|them|go|talk|see|meet|be|do|get|ask|tell|know|come|send|make|check|discuss|speak|say|call|buy|pay)\\b)|\\b4(?=\\s+(?:u|ur|you|your|me|my|the|this|that|us|him|her|them)\\b)", " "));
        while (m.find()) {
            String t = m.group(1), k = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
            String v = t.matches("\\d{1,3}(,\\d{2,3})+(\\.\\d+)?") ? t.replace(",", "") : t.replace(':', '.').replace(',', '.');
            try {
                if (v.indexOf('.') != v.lastIndexOf('.')) { out.put(v, m.group()); continue; }        // 12.01.2027
                java.math.BigDecimal d = new java.math.BigDecimal(v);
                if (k.startsWith("k") || k.startsWith("th") || k.startsWith("ha")) d = d.multiply(new java.math.BigDecimal(1000));
                else if (k.startsWith("la")) d = d.multiply(new java.math.BigDecimal(100000));
                else if (k.startsWith("cr")) d = d.multiply(new java.math.BigDecimal(10000000));
                else if (k.startsWith("m")) d = d.multiply(new java.math.BigDecimal(1000000));
                out.put(d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString(), m.group().trim());
            } catch (Exception e) { out.put(v, m.group()); }
        }
        return out;
    }

    private static String allDigits(String s) { return ascii(s).replaceAll("\\D", ""); }

    /** 5.30 pm = 17:30, 0600 hrs = 6. */
    private static void clock(String text, Set<String> keys, Set<String> to) {
        boolean pm = halves(text).contains("p");
        for (String k : keys) {
            if (!k.matches("\\d{1,4}(\\.\\d{1,2})?")) continue;
            double v = Double.parseDouble(k);
            java.math.BigDecimal d = new java.math.BigDecimal(k);
            if (v >= 13 && v < 24) to.add(d.subtract(new java.math.BigDecimal(12)).toPlainString());
            else if (pm && v < 12) to.add(d.add(new java.math.BigDecimal(12)).toPlainString());
            else if (v >= 100 && v < 2400 && v % 100 < 60 && text.toLowerCase(Locale.ROOT).matches("(?s).*\\d\\s*(hrs|hours)\\b.*")) {
                java.math.BigDecimal h = d.movePointLeft(2).stripTrailingZeros();
                to.add(h.toPlainString());
                if (v >= 1300) to.add(h.subtract(new java.math.BigDecimal(12)).stripTrailingZeros().toPlainString());
            }
        }
    }

    /** Amounts and times said in several words: du hajar = 2000, half past six = 6.30, quarter to nine = 8.45. */
    private static void spoken(List<W> l, Set<String> to) {
        for (int i = 0; i + 1 < l.size(); i++) {
            String w = l.get(i).low, x = l.get(i + 1).low;
            if (w.matches("dedh|der|deer|derh|\u09A6\u09C7\u09A1\u09BC|\u09A6\u09C7\u09A1\u09BC|\u0921\u0947\u0922\u093C|arai|adhai|dhai|\u0986\u09A1\u09BC\u09BE\u0987|\u0986\u09A1\u09BC\u09BE\u0987|\u0922\u093E\u0908")) {
                double q = w.matches("dedh|der|deer|derh|\u09A6\u09C7\u09A1\u09BC|\u09A6\u09C7\u09A1\u09BC|\u0921\u0947\u0922\u093C") ? 1.5 : 2.5;
                to.add("" + q);
                int k = x.matches("hajar|hazar|hazaar|thousand|\u09B9\u09BE\u099C\u09BE\u09B0|\u0939\u091C\u093E\u0930") ? 1000 : x.matches("lakhs?|lacs?|\u09B2\u09BE\u0996|\u09B2\u0995\u09CD\u09B7|\u0932\u093E\u0916") ? 100000 : x.matches("crores?|koti|\u0995\u09CB\u099F\u09BF") ? 10000000 : 0;
                if (k > 0) to.add(String.valueOf((long) (q * k)));
                if (q == 1.5) to.add("90");
                continue;
            }
            if (w.matches("aadh|adh|adha|aadha|half|\u0986\u09A7|\u0986\u09A7\u09BE|\u0906\u0927\u093E|\u0906\u0927\u0947") && (x.matches("(ghont|ghant|hour|\u0998\u09A3\u09CD\u099F|\u0998\u09A8\u09CD\u099F|\u0918\u0902\u091F).*") || i + 2 < l.size() && l.get(i + 2).low.startsWith("hour"))) to.add("30");
            if (w.matches("sadhe|sade|sarhe|saadhe|sare|share|\u09B8\u09BE\u09A1\u09BC\u09C7|\u09B8\u09BE\u09A1\u09BC\u09C7|\u0938\u093E\u0922\u093C\u0947|sowa|soa|shoa|sawa|\u09B8\u0993\u09AF\u09BC\u09BE|\u0938\u0935\u093E|poune|paune|pone|\u09AA\u09CC\u09A8\u09C7|\u092A\u094C\u0928\u0947")) {
                String h = ascii(x);
                Integer n = NUM.get(h);
                if (n == null && h.matches("\\d{1,2}")) n = Integer.valueOf(h);
                if (n == null) continue;
                int c = "\u09B8s".indexOf(w.charAt(0)) >= 0 && w.matches("sowa|soa|shoa|sawa|\u09B8\u0993\u09AF\u09BC\u09BE") || w.equals("\u0938\u0935\u093E") ? 15 : w.matches("poune|paune|pone|\u09AA\u09CC\u09A8\u09C7|\u092A\u094C\u0928\u0947") ? 45 : 30;
                if (c == 45) n = n == 1 ? 12 : n - 1;
                to.add("" + (c == 45 ? n + 1 : n));
                to.add(n + (c == 30 ? ".3" : c == 15 ? ".15" : ".45"));
                double q = n + c / 60.0;
                to.add(c == 30 ? n + ".5" : c == 15 ? n + ".25" : n + ".75");
                String k = i + 2 < l.size() ? l.get(i + 2).low : "";
                long f = k.matches("hajar|hazar|hazaar|thousand|\u09B9\u09BE\u099C\u09BE\u09B0|\u0939\u091C\u093E\u0930") ? 1000 : k.matches("lakhs?|lacs?|\u09B2\u09BE\u0996|\u09B2\u0995\u09CD\u09B7|\u0932\u093E\u0916") ? 100000 : k.matches("crores?|koti|\u0995\u09CB\u099F\u09BF") ? 10000000 : 0;
                if (f > 0) to.add(String.valueOf(Math.round(q * f)));
                continue;
            }
            Integer v = w.matches("ek|one|a|an") ? Integer.valueOf(1) : NUM.get(w);
            if (w.equals("du")) v = 2;
            if (v != null) {
                int k = x.matches("hundred|sho|shoo|sau|\u09B6\u09CB") ? 100 : x.matches("thousand|hajar|hazar|hazaar|k|\u09B9\u09BE\u099C\u09BE\u09B0|\u0939\u091C\u093E\u0930") ? 1000 : x.matches("lakhs?|lacs?|\u09B2\u09BE\u0996|\u09B2\u0995\u09CD\u09B7|\u0932\u093E\u0916") ? 100000 : x.matches("crores?|koti|\u0995\u09CB\u099F\u09BF") ? 10000000 : 0;
                if (k > 0) to.add(String.valueOf((long) v * k));
            }
            if (i + 2 < l.size() && x.matches("past|to") && w.matches("half|quarter")) {
                String h = ascii(l.get(i + 2).low);
                Integer n = h.equals("one") ? Integer.valueOf(1) : NUM.get(h);
                if (n == null && h.matches("\\d{1,2}")) n = Integer.valueOf(h);
                if (n == null) continue;
                to.add("" + n);
                to.add(w.equals("half") ? n + ".3" : x.equals("past") ? n + ".15" : (n == 1 ? 12 : n - 1) + ".45");
            }
        }
    }

    /** {left out, made up, doubt}: each null or how it is written. */
    private static String[] numbers(String src, String out, List<W> a, List<W> b) {
        String[] r = new String[3];
        Map<String, String> x = digits(src), y = digits(out);
        Set<String> wx = new HashSet<>(), wy = new HashSet<>();
        Map<String, String> said = new HashMap<>();
        for (W w : a) if (NUM.containsKey(w.low)) { String v = "" + NUM.get(w.low); wx.add(v); if (!LOOSE.contains(w.low)) said.put(v, w.raw); }
        Map<String, String> put = new HashMap<>();
        for (W w : b) if (NUM.containsKey(w.low)) { String v = "" + NUM.get(w.low); wy.add(v); if (!LOOSE.contains(w.low)) put.put(v, w.raw); }
        for (String l : new String[]{"1", "one", "ek", "akta", "ekta", "first", "single", "once", "prothom", "a", "an", "\u098F\u0995\u099F\u09BE", "\u098F\u0995", "\u09AA\u09CD\u09B0\u09A5\u09AE", "\u090F\u0915"}) { for (W w : b) if (w.low.equals(l)) wy.add("1"); for (W w : a) if (w.low.equals(l)) wx.add("1"); }
        Set<String> sx = new HashSet<>(), sy = new HashSet<>();
        spoken(a, sx);
        spoken(b, sy);
        wx.addAll(sx);
        wy.addAll(sy);
        clock(src, x.keySet(), wx);
        clock(out, y.keySet(), wy);
        Set<String> half = new HashSet<>(sx), half2 = new HashSet<>(sy);
        half.retainAll(y.keySet());                                    // "half past 4" came back as 4:30: the 4 is not lost
        half2.retainAll(x.keySet());
        String ds = allDigits(src), dout = allDigits(out);
        boolean allThere = ds.equals(dout);
        if (!allThere) for (Map.Entry<String, String> e : x.entrySet()) {
            String raw = allDigits(e.getValue());
            if (y.containsKey(e.getKey()) || wy.contains(e.getKey()) || !half.isEmpty() && sx.contains(e.getKey()) || raw.length() >= 5 && dout.contains(raw) || asMonth(e.getKey(), src, b)) continue;
            r[0] = e.getValue();
            break;
        }
        if (!allThere) for (Map.Entry<String, String> e : y.entrySet()) {
            String raw = allDigits(e.getValue());
            if (x.containsKey(e.getKey()) || wx.contains(e.getKey()) || !half2.isEmpty() && sy.contains(e.getKey()) || raw.length() >= 5 && ds.contains(raw) || asMonth(e.getKey(), out, a)) continue;
            r[1] = e.getValue();
            break;
        }
        for (Map.Entry<String, String> e : said.entrySet()) if (!wy.contains(e.getKey()) && !y.containsKey(e.getKey())) r[2] = "\u201C" + e.getValue() + "\u201D is gone";
        for (Map.Entry<String, String> e : put.entrySet()) if (!wx.contains(e.getKey()) && !x.containsKey(e.getKey())) r[2] = "\u201C" + e.getValue() + "\u201D is new";
        return r;
    }

    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
    private static final Pattern SLASHED = Pattern.compile("\\b\\d{1,2}\\s?[/.-]\\s?(\\d{1,2})(?:\\s?[/.-]\\s?\\d{2,4})?\\b");
    /** The months of dates like 5/1 or 05-01-2027, by name. */
    private static Set<String> slashed(String s) {
        Set<String> r = new HashSet<>();
        Matcher m = SLASHED.matcher(ascii(s));
        while (m.find()) { int k = Integer.parseInt(m.group(1)); if (k >= 1 && k <= 12) r.add(MONTHS[k - 1]); }
        return r;
    }
    /** 5/1 may come back as 5 January, and the other way round: the month is there, only written differently. */
    private static boolean asMonth(String value, String withNumber, List<W> withName) {
        if (!value.matches("\\d{1,2}")) return false;
        int k = Integer.parseInt(value);
        return k >= 1 && k <= 12 && slashed(withNumber).contains(MONTHS[k - 1]) && days(withName).contains(MONTHS[k - 1]);
    }

    // ---------- days, months, am / pm ----------
    private static final Map<String, String> DAY = new HashMap<>();
    static {
        String[] g = {"Monday monday sombar shombar somvar \u09B8\u09CB\u09AE\u09AC\u09BE\u09B0 \u0938\u094B\u092E\u0935\u093E\u0930", "Tuesday tuesday tue mongolbar mangalvar \u09AE\u0999\u09CD\u0997\u09B2\u09AC\u09BE\u09B0 \u092E\u0902\u0917\u0932\u0935\u093E\u0930", "Wednesday wednesday budhbar budhvar \u09AC\u09C1\u09A7\u09AC\u09BE\u09B0 \u092C\u0941\u0927\u0935\u093E\u0930",
                "Thursday thursday thu thurs brihospotibar guruvar \u09AC\u09C3\u09B9\u09B8\u09CD\u09AA\u09A4\u09BF\u09AC\u09BE\u09B0 \u0917\u0941\u0930\u0941\u0935\u093E\u0930", "Friday friday fri shukrobar sukrobar shukravar \u09B6\u09C1\u0995\u09CD\u09B0\u09AC\u09BE\u09B0 \u0936\u0941\u0915\u094D\u0930\u0935\u093E\u0930",
                "Saturday saturday shonibar sonibar shanivar \u09B6\u09A8\u09BF\u09AC\u09BE\u09B0 \u0936\u0928\u093F\u0935\u093E\u0930", "Sunday sunday robibar ravivar itwar \u09B0\u09AC\u09BF\u09AC\u09BE\u09B0 \u0930\u0935\u093F\u0935\u093E\u0930",
                "January january", "February february feb", "March march", "April april apr", "June june", "July july", "August august", "September september sept", "October october oct", "November november nov", "December december",
                "today today 2day 2nite tonite 2night tonight aj aaj aajke ajke ajker ajkei \u0986\u099C \u0986\u099C\u0995\u09C7 \u0986\u099C\u0995\u09C7\u09B0 \u0986\u099C\u0995\u09C7\u0987 \u0906\u091C", "tomorrow tomorrow 2mrw 2moro 2morrow tom tomoro tomorow tmrw tmr tomorow tommorow tommorrow agamikal agamikaal \u0986\u0997\u09BE\u09AE\u09C0\u0995\u09BE\u09B2", "yesterday yesterday gotokal gotokaal \u0997\u09A4\u0995\u09BE\u09B2",
                "kal kal kaal kalke kalker \u0995\u09BE\u09B2 \u0995\u09BE\u09B2\u0995\u09C7 \u0995\u09BE\u09B2\u0995\u09C7\u09B0 \u0915\u0932"};
        for (String s : g) { String[] p = s.split(" "); for (int i = 1; i < p.length; i++) DAY.put(p[i], p[0]); }
    }

    private static Set<String> days(List<W> l) {
        Set<String> s = new TreeSet<>();
        for (int i = 0; i < l.size(); i++) {
            W w = l.get(i);
            String k = w.low.endsWith("'s") ? w.low.substring(0, w.low.length() - 2) : w.low.endsWith("days") ? w.low.substring(0, w.low.length() - 1) : w.low, d = DAY.get(k);
            boolean num = i > 0 && Character.isDigit(ascii(l.get(i - 1).raw).charAt(0)) || i + 1 < l.size() && Character.isDigit(ascii(l.get(i + 1).raw).charAt(0));
            if (k.equals("march") && !num && !(i > 0 && l.get(i - 1).low.matches("by|in|till|until|from|since|next|last|before|after|of|this")) && (w.first || !Character.isUpperCase(w.raw.charAt(0)))) d = null;
            if (d == null && (num || !w.first && Character.isUpperCase(w.raw.charAt(0)))) d = k.equals("may") ? "May" : k.equals("jan") ? "January" : k.equals("mar") && num ? "March" : k.equals("jun") ? "June" : k.equals("jul") ? "July" : k.equals("aug") ? "August" : k.equals("sep") ? "September" : k.equals("dec") ? "December"
                    : k.equals("mon") ? "Monday" : k.equals("wed") ? "Wednesday" : k.equals("sat") && !num ? "Saturday" : k.equals("sun") ? "Sunday" : null;
            if (d == null && k.equals("dec")) d = "December";
            if (d == null && i > 0 && k.matches("morning|evening|afternoon|night")) { String p = l.get(i - 1).low; d = p.equals("this") ? "today" : p.equals("last") && k.matches("evening|night") ? "yesterday" : null; }
            if (d != null) s.add(d);
        }
        return s;
    }

    /** "wed", "sat", "jan" in small letters: too often another word to count by themselves, but they explain a Wednesday in the answer. */
    private static boolean shortFor(List<W> l, String day) { for (W w : l) if (day.length() > 3 && w.low.length() >= 3 && w.low.length() < day.length() && day.toLowerCase(Locale.ROOT).startsWith(w.low)) return true; return false; }

    private static final Pattern PART = Pattern.compile("(?i)\\b(morning|evening|evng|eve|afternoon|night|noon|mrng)\\b");
    private static final Pattern NEXT_DAY = Pattern.compile("(?i)\\b(following|next) day\\b|\\bporer din\\b");
    private static final Pattern HALF = Pattern.compile("(?i)(?<=[\\d\\s])([ap])\\.?\\s?m\\b\\.?");
    private static String halves(String s) { Matcher m = HALF.matcher(ascii(s)); Set<String> t = new TreeSet<>(); while (m.find()) if (m.start() > 0 && ascii(s).substring(0, m.start()).trim().matches("(?s).*\\d$")) t.add(m.group(1).toLowerCase(Locale.ROOT)); return t.toString(); }

    // ---------- "not" ----------
    private static final String NO_RUSH = "(?i)\\b(don'?t|do not|please don'?t) (forget|hesitate|worry|mind)\\b|\\b(wouldn'?t|would not|won'?t|if you don'?t) mind\\b|\\bno (rush|worries|problem|issues?|doubt|hurry|pressure)\\b|\\b(can'?t|cannot|can not) (wait|thank)\\b|\\bwhy (don'?t|not)\\b|\\bif not\\b|\\bnot only\\b|\\bor not\\b"
            + "|\\b(isn'?t|aren'?t|won'?t|don'?t|didn'?t|doesn'?t|couldn'?t|can'?t|hasn'?t|haven'?t) (it|you|we|they|i)\\b|\\bnot sure (if|whether)\\b|\\bat no\\b|\\bno[.:]? ?\\d|\\bbhulo na\\b|\\bbhulben na\\b|\\bkichu mone (koro|korben|koiro) na\\b|\\bchinta (koro|korben) na\\b|\\bmat bh(?:oo|u)lna\\b|\\bbhulo na\\b|\\bnothing but\\b|\\bcouldn'?t help\\b";
    private static final Set<String> NOT = set("not no never none nothing nobody nor without cannot cant wont dont didnt doesnt isnt arent wasnt werent hasnt havent couldnt shouldnt wouldnt na nei noy nai ni nahi nahin mat noi nhi nhin \u09A8\u09BE \u09A8\u09C7\u0987 \u09A8\u09DF \u09A8\u09AF\u09BC \u09A8\u09BF \u0928\u0939\u0940\u0902 \u0928\u0939\u0940 \u092E\u0924 \u0928");
    /** Words that say "not" in another way. */
    private static final Set<String> SOFT_NOT = set("unable unavailable unfortunately impossible incorrect wrong incomplete missing miss missed fail failed fails refuse decline declined avoid stop stopped cancel cancelled canceled skip absent pending yet hardly barely rather instead late delay delayed lack lacking unless difficult hard off away unwell "
            + "\u09AC\u09CD\u09AF\u09B8\u09CD\u09A4 \u09AC\u09A8\u09CD\u09A7 \u099B\u09C1\u099F\u09BF \u0935\u094D\u092F\u0938\u094D\u0924 \u092C\u093F\u091C\u093C\u0940 \u092C\u0902\u0926 \u091B\u0941\u091F\u094D\u091F\u0940 busy occupied full strike broken broke dead down gone another later possible closed out remember improvement improve holiday chuti chhuti byasto bysto vyast incapable inability refrain nope except regret pending away only until remains remain still postpone postponed reject rejected leave free asambhab osombhob badh bondho baaki baki");

    private static boolean isNot(String w) {
        if (NOT.contains(w) || w.endsWith("n't")) return true;
        return strongNot(w) || w.matches("[a-z]{2,}(bo|be|bi|ben|chi|chhi|che|chhe|cho|chho|chen|chhen|lam|le|len)na") && !Words.inDictionary(w)                 // jabona, parchina
                || w.length() > 3 && w.matches(".*(\u09AC\u09CB|\u09AC\u09C7|\u09AC|\u099B\u09BF|\u099B\u09C7|\u09AC\u09C7\u09A8)\u09A8\u09BE");
    }

    /** In Bengali and Hindi: a "not" that is never only a soft ending (the lone "na" often is). */
    private static boolean strongNot(String w) {
        return w.matches("nei|noy|nahi|nahin|nhi|nhin|noi|\u09A8\u09C7\u0987|\u09A8\u09AF\u09BC|\u09A8\u09AF\u09BC|\u09A8\u09BF|\u0928\u0939\u0940\u0902|\u0928\u0939\u0940") || w.matches("[a-z]+(ai|oy|ei|ri|re|le|he|se|te|ke|ye|che)ni") && !w.matches("tini|mini|rini") && !Words.inDictionary(w)       // korini, hoyni, asheni
                || w.matches(".*(\u09C7\u09A8\u09BF|\u09AF\u09BC\u09A8\u09BF|\u09AF\u09BC\u09A8\u09BF|\u0987\u09A8\u09BF|\u09BF\u09A8\u09BF)") && !w.matches("\u09A4\u09BF\u09A8\u09BF|\u099A\u09BF\u09A8\u09BF|\u09AF\u09BF\u09A8\u09BF|\u0987\u09A8\u09BF|\u0989\u09A8\u09BF");
    }

    /** "bolo na", "shunun na": please, not "not". */
    private static final Set<String> COAX = set("bolo bolun shono shunun sono sunun dao din den eso esho asun dekho dekhun korun chalo cholo chai \u09AC\u09B2\u09CB \u09AC\u09B2\u09C1\u09A8 \u09B6\u09CB\u09A8\u09CB \u09B6\u09C1\u09A8\u09C1\u09A8 \u09A6\u09BE\u0993 \u09A6\u09BF\u09A8 \u098F\u09B8\u09CB \u0986\u09B8\u09C1\u09A8 \u09A6\u09C7\u0996\u09CB \u09A6\u09C7\u0996\u09C1\u09A8 \u099A\u09B2\u09CB");
    private static int nots(String s, boolean strong) {
        int n = 0;
        String before = "";
        for (W w : words(s.replace('\u2019', '\'').replaceAll(NO_RUSH, " "))) {
            if (strong ? strongNot(w.low) : isNot(w.low) && !(w.low.matches("na|\u09A8\u09BE") && COAX.contains(before))) n++;
            before = w.low;
        }
        return n;
    }
    private static boolean softNot(List<W> l) { for (W w : l) if (SOFT_NOT.contains(w.low) || w.low.matches("(un|in|im|dis)[a-z]{5,}") && Words.inDictionary(w.low.replaceFirst("^(un|in|im|dis)", ""))) return true; return false; }

    // ---------- names and persons ----------
    private static final Set<String> ABBR = set("jan feb mar apr jun jul aug sep oct nov dec mon tue tues wed thu thurs fri sat sun");
    private static final Set<String> TITLES = set("mr mrs ms miss dr prof team all everyone everybody regards thanks thank dear hi hello hey best sincerely warm kind respected good morning afternoon evening night i ok okay hr ceo md pdf god");
    private static boolean caps(String w) { return w.length() > 1 && Character.isUpperCase(w.charAt(0)); }

    private static boolean hasWord(List<W> l, String low) {
        for (W w : l) if (w.low.equals(low) || w.low.equals(low + "'s") || low.equals(w.low + "'s") || low.length() >= 4 && w.low.startsWith(low) && w.low.length() <= low.length() + 3 && !Words.inDictionary(low)) return true;
        return false;
    }

    /** A capital in the middle of a sentence on a word that is not an everyday one. */
    private static boolean nameLike(W w, boolean manyCaps) {
        String l = w.low.endsWith("'s") ? w.low.substring(0, w.low.length() - 2) : w.low;
        if (l.endsWith("days") && DAY.containsKey(l.substring(0, l.length() - 1))) return false;
        if (l.length() < 3 || !caps(w.raw) || w.first || manyCaps || TITLES.contains(l) || DAY.containsKey(l) || ABBR.contains(l) || !l.matches("[a-z]+")) return false;
        return !Words.common(l);
    }

    private static boolean manyCaps(List<W> l) { int c = 0, n = 0; for (W w : l) if (w.low.matches("[a-z']{2,}")) { n++; if (caps(w.raw)) c++; } return n >= 3 && c * 2 > n; }

    private static String lostName(List<W> a, List<W> b, boolean many) {
        for (W w : a) {
            String l = w.low.endsWith("'s") ? w.low.substring(0, w.low.length() - 2) : w.low;
            boolean person = nameLike(w, many) || l.length() >= 4 && isContact(l) && !Words.inDictionary(l);
            if (!person || hasWord(b, l)) continue;
            String fx = Words.fix(l, false);
            if (fx != null && !Words.common(l) && Words.common(fx.toLowerCase(Locale.ROOT)) && hasWord(b, fx.toLowerCase(Locale.ROOT))) continue;       // a slip, now put right
            return w.raw;
        }
        return null;
    }

    private static boolean isContact(String l) { for (String n : Words.contactNamesFor(l, 5)) for (String p : n.split("\\s+")) if (p.equalsIgnoreCase(l)) return true; return false; }

    private static String newName(List<W> a, List<W> b) {
        boolean many = manyCaps(b);
        for (int i = 0; i < b.size(); i++) {
            W w = b.get(i);
            String l = w.low.endsWith("'s") ? w.low.substring(0, w.low.length() - 2) : w.low;
            boolean greeted = i > 0 && b.get(i - 1).low.matches("hi|hello|dear|hey|mr|mrs|ms|dr") && caps(w.raw) && !w.first && !TITLES.contains(l) && l.matches("[a-z]{3,}") && !Words.common(l);
            if (!greeted && !nameLike(w, many) || hasWord(a, l)) continue;
            boolean slip = false;                       // her slip, put right: "debasis" is not touched, "recieved" is
            for (W x : a) if (x.low.length() > 3 && l.equalsIgnoreCase(Words.fix(x.low, false))) slip = true;
            if (!slip && !isInitials(a, w.raw)) return w.raw;
        }
        return null;
    }

    private static boolean isInitials(List<W> a, String raw) { for (W x : a) if (x.low.equalsIgnoreCase(raw)) return true; return false; }

    private static final String[] SEXED = {"he him his himself", "she her hers herself", "sir", "madam maam ma'am mam", "mr", "mrs ms miss", "bhai bhaiya bro brother dada", "didi sis sister", "uncle kaka kaku", "aunty auntie aunt", "\u09B8\u09CD\u09AF\u09BE\u09B0", "\u09AE\u09CD\u09AF\u09BE\u09A1\u09BE\u09AE", "\u09AD\u09BE\u0987", "\u09A6\u09BF\u09A6\u09BF", "\u09A6\u09BE\u09A6\u09BE", "\u0938\u0930", "\u092D\u093E\u0908", "\u0926\u0940\u0926\u0940", "buddy dude mate"};

    private static final Set<String> HE = set("husband father dad papa baba son brother uncle grandfather boy man guy boyfriend groom mr bhai dada kaka beta chele bor jamai abbu"), SHE = set("wife mother mom mum mummy ma maa daughter sister aunt aunty grandmother girl woman lady girlfriend bride mrs ms didi mashi pishi beti meye bou ammu");
    /** He, she, sir, didi ... that her message does not have: nobody told the AI who it is. */
    private static String newPerson(List<W> a, List<W> b) {
        for (String g : SEXED) {
            Set<String> s = set(g);
            boolean had = false;
            for (W w : a) had |= s.contains(w.low) || w.low.indexOf('\'') > 0 && s.contains(w.low.substring(0, w.low.indexOf('\'')));
            if (!had && g.startsWith("he ")) for (W w : a) had |= HE.contains(w.low);
            if (!had && g.startsWith("she ")) for (W w : a) had |= SHE.contains(w.low);
            if (!had) for (W w : b) if (s.contains(w.low) || w.low.indexOf('\'') > 0 && s.contains(w.low.substring(0, w.low.indexOf('\'')))) return w.raw;
        }
        return null;
    }

    /** Hindi says who is speaking: "jaunga" (a man) must not become "jaungi" (a woman), nor the other way. */
    private static boolean speakerTurned(List<W> a, List<W> b) {
        boolean am = false, af = false, bm = false, bf = false;
        for (W w : a) { am |= w.low.matches("[a-z]{2,}(unga|oonga)|.*\u0942\u0902\u0917\u093E|.*\u090A\u0902\u0917\u093E"); af |= w.low.matches("[a-z]{2,}(ungi|oongi)|.*\u0942\u0902\u0917\u0940|.*\u090A\u0902\u0917\u0940"); }
        for (W w : b) { bm |= w.low.matches("[a-z]{2,}(unga|oonga)|.*\u0942\u0902\u0917\u093E|.*\u090A\u0902\u0917\u093E"); bf |= w.low.matches("[a-z]{2,}(ungi|oongi)|.*\u0942\u0902\u0917\u0940|.*\u090A\u0902\u0917\u0940"); }
        if (am && !af && bf || af && !am && bm) return true;
        am = af = bm = bf = false;
        for (int i = 0; i + 1 < a.size(); i++) if (a.get(i + 1).low.matches("hoon|hun|hu|\u0939\u0942\u0901|\u0939\u0942\u0902")) { am |= a.get(i).low.matches("raha|sakta|karta|chahta|\u0930\u0939\u093E|\u0938\u0915\u0924\u093E|\u0915\u0930\u0924\u093E|\u091A\u093E\u0939\u0924\u093E"); af |= a.get(i).low.matches("rahi|sakti|karti|chahti|\u0930\u0939\u0940|\u0938\u0915\u0924\u0940|\u0915\u0930\u0924\u0940|\u091A\u093E\u0939\u0924\u0940"); }
        for (int i = 0; i + 1 < b.size(); i++) if (b.get(i + 1).low.matches("hoon|hun|hu|\u0939\u0942\u0901|\u0939\u0942\u0902")) { bm |= b.get(i).low.matches("raha|sakta|karta|chahta|\u0930\u0939\u093E|\u0938\u0915\u0924\u093E|\u0915\u0930\u0924\u093E|\u091A\u093E\u0939\u0924\u093E"); bf |= b.get(i).low.matches("rahi|sakti|karti|chahti|\u0930\u0939\u0940|\u0938\u0915\u0924\u0940|\u0915\u0930\u0924\u0940|\u091A\u093E\u0939\u0924\u0940"); }
        return am && !af && bf || af && !am && bm;
    }

    // ---------- an answer instead of a rewrite ----------
    private static final Pattern TALK = Pattern.compile("(?i)\\b(as an ai|i(?:'m| am) an ai|language model|(?:please )?(?:provide|share|give me|send me|paste) (?:me )?(?:the|your) (?:original )?(?:message|text)\\b.{0,30}(?:rewrite|rewritten|correct|improve|help)|need the (?:original )?(?:text|message) (?:you|to)|i can(?:'t|not) (?:help|assist|rewrite|comply)|"
            + "no (?:text|message) (?:was )?(?:provided|given)|(?:rewrite|rephrase|rewritten) (?:the|your|this) (?:message|text|sentence)|there (?:is|was) no (?:message|text)|the user(?:'s)? (?:message|wants|wrote)|you(?:'d| would) like (?:me to )?(?:rewrite|cleaned|rewritten))\\b");
    private static final Pattern FINE = Pattern.compile("(?i)^\\W*(already good|(?:the|your|this) (?:message|text|sentence) (?:is|looks|seems) (?:already )?(?:good|fine|correct|clear|well[- ]written|perfect)|no (?:changes?|corrections?) (?:are |is )?(?:needed|necessary|required))\\b.*$");
    private static final Pattern YES = Pattern.compile("(?i)^\\W*(sure|of course|certainly|absolutely|yes|yeah|yep|no|nope|okay|ok|alright|got it|noted|no problem|you're welcome|thank you for (?:your|the) (?:message|asking|reaching out|email|letting me know|informing)|i'd be happy to|i would be happy to|i'll be happy to|haan|hyan|hya|ji|thik ache|thik achhe|\u09B9\u09CD\u09AF\u09BE\u0981|\u09A0\u09BF\u0995 \u0986\u099B\u09C7|\u0939\u093E\u0901|\u0939\u093E\u0902)(?![\\w\u0980-\u09FF\u0900-\u097F])");
    private static final Pattern HER_YES = Pattern.compile("(?i)^\\W*(ya|yaa|yah|yea|yup|k|kk|fine|its? (?:fine|ok|okay)|it's (?:fine|ok|okay)|that's (?:fine|ok)|thanks|thank|thx|tnx|dhonnobad|dhanyavaad|shukriya|np|right|acha|achha|accha)\\b");
    private static final Pattern ASK = Pattern.compile("(?i)\\b(please|pls|plz|kindly|send|dile|pathiye|pathiyo|pathio|dio|diyo|deben|dijiye|dijiyega|bhejo|bhej do|could you|can you|would you|will you|let me know|let us know|request(?:ing)?|wondering|like to know|want(?:ed)? to (?:know|ask|check)|appreciate|grateful|ask(?:ing)?|confirm|advise|share|update me|tell me|inform|if you|whether|hope you|ki|kobe|keno|kokhon|kothay|kemon|kivabe|janaben|janio|janan|janao|bolo|bolben|bolun|doya kore|kya|kab|kahan|kaise|kyun|batao|bataiye|please)\\b"
            + "|\u09A6\u09AF\u09BC\u09BE \u0995\u09B0\u09C7|\u09A6\u09DF\u09BE \u0995\u09B0\u09C7|\u0995\u09BF|\u099C\u09BE\u09A8\u09BE|\u09AC\u09B2|\u0995\u09CB\u09A5\u09BE|\u0995\u09C7\u09A8|\u0995\u0916\u09A8|\u0995\u09AC\u09C7|\u0995\u0943\u092A\u092F\u093E|\u0915\u094D\u092F\u093E|\u092C\u0924\u093E|\u0915\u092C");
    private static final Pattern QUESTION = Pattern.compile("(?i)^\\W*((?:can|could|will|would|did|do|does|is|are|am|was|were|have|has|had|shall|should|may) (?:u|you|i|we|they|it|the|this|that|your|ur|he|she|there|my|our)|(?:what|when|where|why|who|which|how) (?:u|you|i|we|they|it|the|this|that|your|ur|he|she|is|are|did|do|does|will|much|many|about|my|our|time|can|to))\\b");
    private static final Set<String> ME = set("i me my mine myself we us our ours i'm i'll i've i'd im we'll we're we've ami amar amake amra amader main mujhe mera meri mere hum humein \u0986\u09AE\u09BF \u0986\u09AE\u09BE\u09B0 \u0986\u09AE\u09BE\u0995\u09C7 \u0986\u09AE\u09B0\u09BE \u092E\u0948\u0902 \u092E\u0941\u091D\u0947 \u092E\u0947\u0930\u093E \u0939\u092E");
    private static final Set<String> YOU = set("you your yours u ur you're you'll you've youre tumi tomar tomake apni apnar apnake tui tor toke aap aapka aapki aapko tum tumhara tumhe \u09A4\u09C1\u09AE\u09BF \u09A4\u09CB\u09AE\u09BE\u09B0 \u09A4\u09CB\u09AE\u09BE\u0995\u09C7 \u0986\u09AA\u09A8\u09BF \u0986\u09AA\u09A8\u09BE\u09B0 \u0986\u09AA\u09A8\u09BE\u0995\u09C7 \u0986\u09AA \u0924\u0941\u092E");

    private static boolean any(List<W> l, Set<String> s) { for (W w : l) if (s.contains(w.low)) return true; return false; }

    private static boolean answered(String src, String out, List<W> a, List<W> b) {
        if (YES.matcher(out).find() && !YES.matcher(src).find() && !HER_YES.matcher(src).find()) return true;
        boolean asks = src.indexOf('?') >= 0 || QUESTION.matcher(src).find();
        if (asks && out.indexOf('?') < 0 && !ASK.matcher(out).find()) return true;
        boolean me = any(a, ME), you = any(a, YOU) || src.toLowerCase(Locale.ROOT).matches("(?s).*\\b(please|pls|plz|kindly)\\b.*");
        return !me && you && any(b, ME) && !any(b, YOU) && !ASK.matcher(out).find();
    }

    // ---------- things made up ----------
    private static final Set<String> SMALL = set("the a an and or but so to of in on at for from by with is am are was were be been being do does did have has had will would shall should can could may might must not no i me my we us our you your u ur he him his she her it its they them their this that these those there here please pls plz just very really too also as if then than when what which who how why all any some "
            + "ami tumi apni amar tomar apnar ta ti ke er te ki je o ar na to ei oi eta ota kore hoy ache hobe holo jonno theke diye niye ektu khub ka ki ke ko se hai hain mein par aur bhi");
    private static String stem(String w) {
        String l = w.endsWith("'s") ? w.substring(0, w.length() - 2) : w;
        if (l.charAt(0) >= '\u0900') return l.length() > 3 ? l.substring(0, 3) : l;
        for (String e : new String[]{"ing", "ied", "ies", "ed", "es", "s", "ly", "e", "y"}) if (l.length() > e.length() + 2 && l.endsWith(e)) { l = l.substring(0, l.length() - e.length()); break; }
        return l.length() > 5 ? l.substring(0, 5) : l;
    }
    private static Set<String> stems(List<W> l) { Set<String> s = new HashSet<>(); for (W w : l) if (!SMALL.contains(w.low) && w.low.length() > 1) { s.add(stem(w.low)); String f = Words.knownSlip(w.low) ? Words.fix(w.low, false) : null; if (f != null) for (String p : f.toLowerCase(Locale.ROOT).split(" ")) if (p.length() > 0) s.add(stem(p)); } return s; }

    private static final Pattern WHY = Pattern.compile("(?i)\\b(because|due to|owing to|on account of|as a result of|karon|kyunki|kyonki)\\b|\u0995\u09BE\u09B0\u09A3|\u0995\u09C7\u09A8\u09A8\u09BE|\u0915\u094D\u092F\u094B\u0902\u0915\u093F");

    /** "due to a family emergency": a reason, and nothing of it stands in her message. */
    private static String madeUpReason(String src, String out, Set<String> hers) {
        Matcher m = WHY.matcher(out);
        while (m.find()) {
            if (WHY.matcher(src).find()) return null;
            String rest = out.substring(m.end()).split("[.!?\u0964\n]", 2)[0];
            Set<String> s = stems(words(rest));
            boolean known = s.isEmpty();
            for (String x : s) known |= hers.contains(x);
            if (!known) { String r = (m.group() + rest).trim(); return r.length() > 40 ? r.substring(0, 40) + "\u2026" : r; }
        }
        return null;
    }

    private static final String[][] CLAIMS = {{"attached attachment enclosed attach", "attach pathacchi pathalam pathiye dilam bhej raha bhej rahi enclos send sent sending share file document photo pdf here"}, {"already", "already done sent finish complet alread yet time twice again before earlier still since reminder remind"}, {"emergency", "emergen"}, {"apologize apologise apologies", "sorry apolog delay late miss mistake wrong forgot error can't cant cannot not unable"}};

    private static String madeUpClaim(String src, List<W> b) {
        String s = src.toLowerCase(Locale.ROOT);
        for (String[] c : CLAIMS) {
            boolean had = false;
            for (String k : c[1].split(" ")) had |= s.contains(k);
            if (!had && (c[0].startsWith("attach") || desi(words(src)) < 0.12f && latin(src) > 0)) for (W w : b) if (set(c[0]).contains(w.low)) return w.raw;
        }
        return null;
    }

    // ---------- turned round ----------
    private static final String[][] OPPOSITE = {{"minimum|least|atleast|kompokkhe", "maximum|most"}, {"before|by|age|agey|\u0986\u0997\u09C7|pehle", "after|pore|por|\u09AA\u09B0\u09C7|baad"}, {"from|since|theke|\u09A5\u09C7\u0995\u09C7", "until|till|porjonto|obdhi|\u09AA\u09B0\u09CD\u09AF\u09A8\u09CD\u09A4|tak"},
            {"increased?|increasing|hike|raised?|bar[ae]\\w*|\u09AC\u09C7\u09A1\u09BC\u09C7\u099B\u09C7|\u09AC\u09BE\u09A1\u09BC\u09BE\u09A8\u09CB", "decreased?|decreasing|reduced?|cut|komano|komeche|komiye|\u0995\u09AE\u09C7\u099B\u09C7|\u0995\u09AE\u09BE\u09A8\u09CB"}, {"start(?:ed|ing)?|beg[iau]n|shuru|suru|\u09B6\u09C1\u09B0\u09C1", "finish(?:ed)?|complet(?:e|ed)|shesh|sesh|\u09B6\u09C7\u09B7|khatam"},
            {"maybe|perhaps|might|probably|hoyto|\u09B9\u09AF\u09BC\u09A4\u09CB|\u09B9\u09AF\u09BC\u09A4\u09CB|shayad", "definitely|surely|certainly|nischoi|nishchoi|obosshoi|\u09A8\u09BF\u09B6\u09CD\u099A\u09AF\u09BC|\u09A8\u09BF\u09B6\u09CD\u099A\u09AF\u09BC\u0987|zaroor"}, {"approved?|accept(?:ed)?", "reject(?:ed)?|declined?|refused?"}, {"more|above|over", "less|below|under"}, {"open(?:ed)?|khola", "closed?|shut|bondho"},
            {"some|few|kichu|\u0995\u09BF\u099B\u09C1", "all|every|everyone|sob|shob|sobai|\u09B8\u09AC"}, {"cheap(?:er)?|sosta", "expensive|costly|dami"}, {"credited", "debited"}, {"yes|haan|hya|hyan", "no|nahi"}};
    /** Who does it to whom: {she, me} must not come back as {I, her}. */
    private static final String[][] ROLE = {{"he|she|they", "me|us", "i|we", "him|her|them"}, {"i|we", "you|him|her|them", "you|he|she|they", "me|us"}, {"ami|amra", "tomake|apnake|oke|take|toke", "tumi|apni|o|she|tui", "amake|amader"}, {"tumi|apni|o|tui", "amake|amader", "ami|amra", "tomake|apnake|oke|toke"},
            {"main|maine|hum|humne", "aapko|tumhe|tumko|usko|use", "aap|aapne|tum|woh|usne", "mujhe|humein|mujhko"}, {"aap|aapne|tum|usne|woh", "mujhe|mujhko|humein", "main|maine|hum", "aapko|tumhe|usko|use"},
            {"\u0986\u09AE\u09BF|\u0986\u09AE\u09B0\u09BE", "\u09A4\u09CB\u09AE\u09BE\u0995\u09C7|\u0986\u09AA\u09A8\u09BE\u0995\u09C7|\u0993\u0995\u09C7|\u09A4\u09BE\u0995\u09C7", "\u09A4\u09C1\u09AE\u09BF|\u0986\u09AA\u09A8\u09BF|\u0993|\u09B8\u09C7", "\u0986\u09AE\u09BE\u0995\u09C7|\u0986\u09AE\u09BE\u09A6\u09C7\u09B0"}, {"\u09A4\u09C1\u09AE\u09BF|\u0986\u09AA\u09A8\u09BF|\u0993|\u09B8\u09C7", "\u0986\u09AE\u09BE\u0995\u09C7", "\u0986\u09AE\u09BF|\u0986\u09AE\u09B0\u09BE", "\u09A4\u09CB\u09AE\u09BE\u0995\u09C7|\u0986\u09AA\u09A8\u09BE\u0995\u09C7|\u0993\u0995\u09C7|\u09A4\u09BE\u0995\u09C7"}, {"\u092E\u0948\u0902|\u092E\u0948\u0902\u0928\u0947", "\u0909\u0938\u0947|\u0906\u092A\u0915\u094B|\u0924\u0941\u092E\u094D\u0939\u0947\u0902", "\u0909\u0938\u0928\u0947|\u0906\u092A|\u0906\u092A\u0928\u0947|\u0924\u0941\u092E|\u0935\u0939", "\u092E\u0941\u091D\u0947"}};

    private static boolean holds(String padded, String words) { return Pattern.compile(" (?:" + words + ") ").matcher(padded).find(); }
    private static String padded(List<W> l) { StringBuilder b = new StringBuilder(" "); for (W w : l) b.append(w.low.replaceFirst("'(ll|ve|m|d|re|s)$", "")).append(' '); return b.toString(); }

    /** A doubt only: these words have other uses too. */
    private static String turned(List<W> a, List<W> b) {
        String s = padded(a), o = padded(b);
        for (String[] p : ROLE) if (holds(s, p[0]) && holds(s, p[1]) && !holds(s, p[3]) && holds(o, p[2]) && holds(o, p[3]) && !holds(o, p[0])) return "check who does it: that may be turned round";
        for (String[] p : OPPOSITE) for (int i = 0; i < 2; i++) {
            if (!holds(s, p[i]) || holds(s, p[1 - i]) || !holds(o, p[1 - i]) || holds(o, p[i])) continue;
            Matcher m = Pattern.compile(" (?:" + p[1 - i] + ") ").matcher(o);
            if (m.find()) return "check: \u201C" + m.group().trim() + "\u201D may turn the meaning round";
        }
        return null;
    }

    // ---------- the verdict ----------
    /** `seen` = versions she already looked at ("Another"); may be empty. */
    static Verdict judge(String src, String out, int kind, List<String> seen) {
        Verdict v = new Verdict();
        List<W> a = words(src), b = words(out);
        if (b.isEmpty() || FINE.matcher(out).matches() && !FINE.matcher(src).matches()) {
            if (b.isEmpty() && !a.isEmpty()) v.wrong = "it was empty"; else v.same = true;
            return v;
        }
        String ps = plain(src), po = plain(out);
        if (ps.equals(po)) { v.same = true; v.marksOnly = !squeeze(src).equals(squeeze(out)); return v; }
        for (String s : seen) if (plain(s).equals(po)) { v.same = true; return v; }

        int n = a.size(), m = b.size();
        if (TALK.matcher(out).find() && !TALK.matcher(src).find()) { v.wrong = "it talked about your message instead of writing it"; return v; }
        Matcher hole = HOLE.matcher(out);
        if (hole.find() && !HOLE.matcher(src).find()) { v.wrong = "it left an empty place: " + hole.group(); return v; }
        String w = wrongLanguage(src, out, a, b);
        if (w != null) { v.wrong = w; return v; }
        if (answered(src, out, a, b)) { v.likely = "it answered your message instead of rewriting it"; return v; }
        String[] num = numbers(src, out, a, b);
        if (num[0] != null) { v.wrong = "it left out \u201C" + num[0] + "\u201D"; return v; }
        if (num[1] != null) { v.wrong = "it made up a number: " + num[1]; return v; }
        String h1 = halves(src), h2 = halves(out);
        if (!h1.equals("[]") && !h2.equals("[]") && !h1.equals(h2)) { v.wrong = "it mixed up am and pm"; return v; }
        Set<String> d1 = days(a), d2 = days(b);
        d1.removeAll(slashed(out));
        d2.removeAll(slashed(src));
        boolean kal = d1.contains("kal") || d2.contains("kal");
        if (NEXT_DAY.matcher(out).find()) d1.remove("tomorrow");
        if (!d1.contains("today") && PART.matcher(src).find() && !out.toLowerCase(Locale.ROOT).contains("today")) d2.remove("today");       // "since morning" / "this morning"
        for (String d : new ArrayList<>(d2)) if (!d1.contains(d) && shortFor(a, d)) d2.remove(d);
        for (String d : new ArrayList<>(d1)) if (!d2.contains(d) && shortFor(b, d)) d1.remove(d);
        String gone = null;
        if (kind == SHORT) for (String d : new String[]{"today", "yesterday"}) if (d1.contains(d) && !d2.contains(d)) { d1.remove(d); gone = d; }        // "I went to the bank today": a detail
        Set<String> lost = new TreeSet<>(d1), made = new TreeSet<>(d2);
        lost.removeAll(d2);
        made.removeAll(d1);
        if (!kal && !lost.isEmpty() && !made.isEmpty()) { v.wrong = "it wrote \u201C" + made.iterator().next() + "\u201D in place of \u201C" + lost.iterator().next() + "\u201D"; return v; }
        for (String d : d1) if (!d2.contains(d) && !(kal && d.matches("kal|tomorrow|yesterday") && (d2.contains("kal") || d2.contains("tomorrow") || d2.contains("yesterday")))) { v.likely = "it left out \u201C" + d + "\u201D"; return v; }
        for (String d : d2) if (!d1.contains(d) && !(kal && d.matches("kal|tomorrow|yesterday") && (d1.contains("kal") || d1.contains("tomorrow") || d1.contains("yesterday"))) && !(d.equals("today") && kind != GRAMMAR && kind != REWRITE && d1.isEmpty() && out.toLowerCase(Locale.ROOT).contains("today?"))) { v.likely = "it made up a day: " + d; return v; }
        String name = lostName(a, b, manyCaps(a));
        if (name != null) { v.likely = "it left out or changed the name " + name; return v; }
        name = newName(a, b);
        if (name != null) { v.likely = "it made up a name: " + name; return v; }
        name = newPerson(a, b);
        if (name != null) { v.likely = "it wrote \u201C" + name + "\u201D, which your message does not say"; return v; }
        if (speakerTurned(a, b)) { v.wrong = "it changed who is speaking (man or woman)"; return v; }
        int na = nots(src, false), nb = nots(out, false);
        boolean soft = desi(a) >= 0.12f || bengali(src) + nagari(src) > 0;             // in Bengali "na" is often only a soft ending
        if (na > 0 && nb == 0 && !softNot(b) && (soft || !softNot(a))) { if (soft && (src.indexOf('?') >= 0 || nots(src, true) == 0)) v.doubt = "check: your \u201Cna / not\u201D is gone"; else { v.likely = "it lost your \u201Cnot\u201D"; v.stays = !src.matches("(?is).*\\bwhy\\b.*"); return v; } }
        if (na == 0 && nb > 0 && !softNot(a)) { if (soft) v.doubt = "check: a \u201Cna / not\u201D is new"; else { v.likely = "it put in a \u201Cnot\u201D"; v.stays = true; return v; } }
        Set<String> s1 = stems(a), s2 = stems(b);
        String why = madeUpReason(src, out, s1);
        if (why != null) { v.likely = "it made up a reason: " + why; return v; }
        why = madeUpClaim(src, b);
        if (why != null) { v.likely = "it added \u201C" + why + "\u201D, which your message does not say"; return v; }
        int kept = 0;
        for (String x : s1) if (s2.contains(x)) kept++;
        if (kept == 0) for (W x : a) { String f = x.low.length() > 3 && !SMALL.contains(x.low) ? Words.fix(x.low, false) : null; if (f != null && s2.contains(stem(f.toLowerCase(Locale.ROOT)))) kept++; }       // full of slips, now put right
        if (kept == 0 && s1.size() >= 8) { v.wrong = "it had nothing to do with your message"; return v; }
        if (kind == SHORT) { if (m >= n && n >= 6 && po.length() >= ps.length()) { v.same = true; return v; } }
        else if (n >= 20 && m * 100 < n * 45) { v.likely = "it left out a part of your message"; return v; }
        int room = kind == EMAIL || kind == WRITE ? n * 3 + 40 : kind == FUNNY || kind == FRIENDLY ? n * 2 + 18 : kind == GRAMMAR ? n + n / 2 + 4 : n * 2 + 12;
        if (m > room) { v.likely = "it added things you did not write"; return v; }
        if (v.doubt == null && gone != null) v.doubt = "check: \u201C" + gone + "\u201D is gone";
        String t = turned(a, b);
        if (t != null && (v.doubt == null || t.startsWith("check who"))) { v.doubt = t; v.stays = t.startsWith("check who"); }
        if (v.doubt == null && num[2] != null) v.doubt = "check: " + num[2];
        if (v.doubt == null && (kept * 6 < s1.size() && s1.size() >= 6 || kept == 0 && s1.size() >= 4)) v.doubt = "check it: most of your words are gone";
        return v;
    }

    private static String squeeze(String s) { return s.replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201C', '"').replace('\u201D', '"').replaceAll("\\s+", " ").trim(); }

    // ---------- replies to a message she received ----------
    private static final Pattern NUMBERED = Pattern.compile("^\\s*(?:[-*\u2022]+\\s+|\\(?\\d{1,2}[.)]\\s+|(?i:(?:reply|option)\\s*\\d\\s*[:.)-]\\s*))");
    private static final Pattern LABEL = Pattern.compile("(?i)^\\**\\s*(agree(?:ing|s)?|yes|accept(?:ing)?|positive|neutral|maybe|more (?:time|details?)|ask(?:ing)? for (?:more )?(?:time|details?)|polite(?:ly)? declin(?:e|es|ing)|declin(?:e|es|ing)|no|negative|friendly|formal)\\s*(?:reply|response|answer)?\\s*\\**\\s*:\\s*\\**\\s*");

    /** The answers she could send, at most `max`: no headings, no labels, none she has seen, none with a time, an amount or a "sir" that the message does not have. A number at the start ("10 AM works") stays. */
    static List<String> replyLines(String ai, String received, List<String> seen, int max) {
        List<String> out = new ArrayList<>();
        Set<String> had = new HashSet<>();
        for (String s : seen) had.add(plain(s));
        had.add(plain(received));
        List<W> a = words(received);
        String[] lines = noThinking(ai).split("\n");
        for (String line : lines) {
            String l = NUMBERED.matcher(line.replace("**", "").trim()).replaceFirst("").trim();
            l = LABEL.matcher(l).replaceFirst("").trim();
            l = unquote(l, "");
            if (l.isEmpty() || l.endsWith(":") || LEAD_LINE.matcher(l + "\n").find() && lines.length > 3 || TALK.matcher(l).find() || HOLE.matcher(l).find()) continue;
            List<W> b = words(l);
            if (b.isEmpty() || had.contains(plain(l))) continue;
            if (wrongLanguage(received, l, a, b) != null && b.size() > 3) continue;
            if (numbers(received, l, a, b)[1] != null && !digits(l).isEmpty() && !digits(received).keySet().containsAll(digits(l).keySet())) continue;
            if (newPerson(a, b) != null || newName(a, b) != null) continue;
            had.add(plain(l));
            out.add(l);
            if (out.size() == max) break;
        }
        return out;
    }
}
