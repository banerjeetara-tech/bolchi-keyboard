package com.tara.bolchi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * She corrects herself while speaking (Tara, 31 Dec: "if I say Monday, no to Tuesday ... please take the final one, not whatever I have fumbled"):
 * "meeting Monday, no, Tuesday" is written as "meeting Tuesday", "Rahul ke na na Priya ke phone koro" as "Priya ke phone koro".
 *
 * Two layers. `fix` works on the phone, at once and without internet, and touches a text only when the words themselves show what replaces what: two days, two numbers, two months, two times of day, the same
 * ending ("Rahul ke" / "Priya ke"), or the phrase begun again. Everything else is left to the AI: `options` gives SpeechGuard the texts that taking the final one could lead to, so that the AI's answer can be checked.
 * "Monday na Tuesday?" is Bengali for "Monday or Tuesday?", and "jabo na" is "won't go": both stay as she said them. Pure Java, tested on a PC.
 */
final class FinalChoice {
    private FinalChoice() { }

    private static Set<String> set(String s) { return new HashSet<>(Arrays.asList(s.trim().split("\\s+"))); }

    private static final class Tok { String raw, w, gap = " "; }

    // ----- the words that mean "I said it wrong" -----
    private static final Set<String> NO = set("no nope na nah naa nahi nahin");
    private static final Set<String> SORRY = set("sorry sori");
    /** Two words that say it without doubt. */
    private static final String[][] SURE2 = {{"i", "mean"}, {"i", "meant"}, {"ai", "min"}, {"bhul", "bollam"}, {"bhul", "bolchi"}, {"bhul", "bolechi"}, {"vul", "bollam"}, {"vul", "bolchi"}, {"or", "rather"}, {"galat", "bola"}};
    private static final Set<String> SURE1 = set("thuri thudi dhuri oops");
    /** Weak alone: "wait", "actually", "mane" have other uses. */
    private static final Set<String> WEAK = set("wait actually rather mane matlab");
    /** Only beside another marker: "oh sorry", "arre na", "na thak", "na dhur". */
    private static final Set<String> ALONG = set("oh arre are arey dhur dhat uh um umm uff thak achha accha ok okay");

    // ----- kinds of words of which only one can be meant -----
    private static final int DAY = 1, REL = 2, MONTH = 3, PART = 4, NUM = 5, DATE = 6;
    private static final String[] DAYS = {
            "sunday sundays robibar rabibar ravivar itwar robbar", "monday mondays sombar shombar sombaar somvar somwar", "tuesday tuesdays mongolbar mangalbar mongalbar mangalvar mangalwar", "wednesday wednesdays budhbar budhobar budhvar budhwar",
            "thursday thursdays brihospotibar brihoshpotibar brihaspatibar bishyudbar guruvar guruwar", "friday fridays shukrobar sukrobar shukrabar shukravar shukrawar", "saturday saturdays shonibar sonibar shanibar shanivar shaniwar"};
    private static final String[] RELS = {"today aaj aj ajke aajke ajkei aajkei", "tomorrow yesterday kal kalke kalkei kaal kaalke", "porshu porsu parshu porshudin parso"};
    private static final String[] MONTHS = {"january januari", "february februari", "march", "april", "may", "june", "july", "august agost", "september", "october", "november", "december"};
    private static final String[] PARTS = {"morning sokal sokale shokal shokale sakal sakale subah", "noon dupur dupure dopahar dupurbela", "afternoon bikel bikele bikal bikale bikelbela", "evening sondhe sondhye sondhebela sandhya shondhe shaam sham", "night rat rate raat raate raatre ratre tonight"};
    private static final String[] NUMS = {"zero shunyo", "one ek ekta", "two dui duto", "three tin tinte tinta", "four char charte charta", "five pach panch pachta panchta", "six choy chhoy chota chhota", "seven sat saat satta", "eight aat aatta", "nine nota noyta",
            "ten dosh", "eleven egaro", "twelve baro", "thirteen tero", "fourteen choddo", "fifteen ponero", "sixteen sholo", "seventeen shotero", "eighteen atharo", "nineteen unish", "twenty kuri", "thirty tirish trish", "forty chollish", "fifty ponchash panchas", "sixty shat", "seventy shottor", "eighty ashi", "ninety nobboi", "dersho deRsho derso", "dusho duso", "tinsho tinso", "charsho charso", "pachsho panchsho pansho", "chhosho choysho", "satsho", "aatsho", "nosho noysho"};
    private static final Set<String> BIG = set("hundred thousand lakh lakhs lac lacs crore crores million hajar hazar haajar sho");
    /** What may stand behind a number and belongs to it. */
    private static final Set<String> UNIT = set("am pm a.m p.m o'clock oclock % percent shotangsh shotangsho shatangsho shotangso shatangsha protishot rupees rupee rs taka takar tk days day din diner tarikh tarikhe tarikher kilo hours hour ghonta ghontar minutes minute mins min weeks week months month years year bochor bochhor mash mas baje bje jon people pieces piece kg kgs gram grams km litre litres th st nd rd degree degrees ta te tay tar ti to");
    /** Endings of a number word: "pachtay" = at five, "chotar" = of six. */
    private static final String[] NUM_END = {"tay", "tar", "ta", "te", "ti", "to", "tei", "tai", "jon", "th"};
    private static final Set<String> NUM_STEM = set("ek du dui tin char cha pach panch cho choy chho chhoy sat saat aat at no noy dosh egaro baro");

    /** Small words that belong to the word before them (Bengali, Hindi). */
    private static final Set<String> AFTER = set("te e er r ke ta tar tay ei o ko ka ki se mein me par pe theke jonno jonne sathe shathe kache moddhe por pore age porjonto din");
    /** ... of these the ones that show the part a word plays: "Rahul ke" / "Priya ke". */
    private static final Set<String> FRAME = set("ke te er r e ta theke jonno jonne sathe shathe kache ko se");
    private static final Set<String> BEFORE = set("on at in by for from to till until before after around about the this next last coming of with");
    private static final Set<String> LEAD = set("on at in by for from to till until before after around about the this next it's its make it with");

    /** English words that carry no content of their own: never the thing that was said wrong. */
    private static final Set<String> SMALL = set("i you he she it we they me him her us them my your his our their its is am are was were be been being do does did have has had will would shall should can could may might must not no yes ok "
            + "the a an this that these those and or but so if because when then than as what why how where who which to of in on at for with by from about into there here please very too also just only really "
            + "ami tumi tui apni se amra tomra ora amar tomar apnar amake tomake oke ki ar kintu tai je jodi tahole ta eta ota ei oi main hum tum aap mera tera aur lekin "
            + "don't doesn't didn't isn't aren't wasn't can't won't i'm it's he's that's i'll we'll");
    private static final Set<String> SUBJECT = set("i you he she it we they there ami tumi tui apni se amra tomra ora main hum tum aap woh i'm it's i'll we'll he's she's");
    /** "I told him no sorry he can't come": the no is what was said, not a correction. */
    private static final Set<String> SAY = set("say says said saying told tell tells reply replied answer answered bole bollo bolo bolechi bolechilam bollam bolbo bolte bolche boleche bolchi bolben bolun bola kaha means mean meant yes or naki ba hyan ha haa");
    private static final Set<String> FINITE = set("is are was were will would has have can could should may might isn't aren't wasn't won't can't doesn't works suits seems looks");
    /** Orders: "Monday na Tuesday rakho" cannot ask "or". */
    private static final Set<String> ORDER = set("rakho rakhun rakhis koro korun koris dio diyo din dao diye pathao pathiyo pathan pathaben asho esho eso asun ashun likho lekho likhun kino kinun nao nio nin rekho eno");
    /** ... unless the order is to ask or to settle it: "Monday na Tuesday confirm koro". */
    private static final Set<String> SETTLE = set("confirm jigges jiggesh jiggasa jante janao janiyo check decide bolo bolun bolte bole final choose select thik poll vote option dekho dekhun chaichi");
    private static final Set<String> YOU = set("tumi tui apni tomra apnara you");
    private static final Set<String> ALSO = set("also too teo keo again both either aro");
    private static final Set<String> YES = set("yes yeah hyan hya haan han ha ok okay");
    /** Question words: with one of them "X na Y" asks for a choice. */
    private static final Set<String> ASKS = set("ki kobe kokhon kon konta konte naki kothay which when what where kab kaun kya who whom kake kothai jeta jekono jokhon jekhane subidha shubidha ichhe icche whichever whatever");

    // ------------------------------------------------------------------ reading

    private static boolean script(String s) { for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= '\u0900' && s.charAt(i) <= '\u0DFF') return true; return false; }

    private static final java.util.regex.Pattern WORD = java.util.regex.Pattern.compile("\\S+");

    private static List<Tok> read(String text) {
        List<Tok> out = new ArrayList<>();
        java.util.regex.Matcher m = WORD.matcher(text);
        while (m.find()) {
            String r = m.group();
            Tok t = new Tok();
            t.raw = r;
            if (m.start() > 0) { int g = m.start(); while (g > 0 && Character.isWhitespace(text.charAt(g - 1))) g--; t.gap = text.substring(g, m.start()); if (t.gap.isEmpty()) t.gap = " "; }
            String w = r;
            if (script(w)) w = HindiTranslit.toHinglish(Translit.toBanglish(w));
            w = w.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("^[\\p{Punct}\u0964\u2026&&[^%]]+|[\\p{Punct}\u0964\u2026&&[^%]]+$", "").trim();
            if (w.isEmpty()) { if (out.isEmpty()) { t.w = ""; out.add(t); } else out.get(out.size() - 1).raw += t.gap + r; continue; }          // a mark alone belongs to the word before
            t.w = w;
            out.add(t);
        }
        return out;
    }

    private static boolean ends(String raw) { if (raw.isEmpty()) return false; char c = raw.charAt(raw.length() - 1); return c == '.' || c == '?' || c == '!' || c == '\u0964'; }

    private static String write(List<Tok> l) {
        StringBuilder b = new StringBuilder();
        for (Tok t : l) { if (b.length() > 0) b.append(t.gap); b.append(t.raw); }
        return b.toString();
    }

    /** Fast way out: nearly every spoken text has none of these words. */
    static boolean maybe(String text) {
        if (text == null || text.length() < 5) return false;
        String l = " " + text.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\u0964\\s]+", " ") + " ";
        for (String k : QUICK) if (l.contains(k)) return true;
        return false;
    }
    private static final String[] QUICK = {" no ", " nope ", " na ", " nah ", " naa ", " nahi ", " nahin ", " sorry ", " sori ", " mean ", " meant ", " min ", " bollam ", " bolchi ", " bolechi ", " rather ", " bola ", " thuri ", " thudi ", " dhuri ", " oops ", " wait ", " actually ", " mane ", " matlab ",
            " that ", "\u09A8\u09BE", "\u09A8\u09CB", "\u09B8\u09B0\u09BF", "\u09AE\u09BE\u09A8\u09C7", "\u09AC\u09B2\u09B2\u09BE\u09AE", "\u09A5\u09C1\u09DC\u09BF", "\u09A5\u09C1\u09A1\u09BC\u09BF", "\u0928\u0939\u0940", "\u0938\u0949\u0930\u0940", "\u092E\u0924\u0932\u092C", "\u0928\u0939\u0940\u0902"};

    /** The stretch begins with "no", "na na", "sorry" ...: it may correct what stands before it. */
    static boolean begins(String part) {
        if (!maybe(part + "    ")) return false;
        List<Tok> t = read(part);
        return !t.isEmpty() && markAt(t, 0, 0) != null;
    }

    // ------------------------------------------------------------------ the marker

    /** A run of marker words [from, to). */
    private static final class Mark {
        int from, to, nos, sorry, along;
        boolean sure, weakWord, mane, mean, afterVerb, na;
        boolean strong() { return sure || nos + sorry + along + (weakWord ? 1 : 0) >= 2; }
        /** Nothing but no / na, however often. */
        boolean onlyNo() { return !sure && sorry == 0 && !weakWord; }
        /** One plain Bengali "na": as often "or" as a correction. */
        boolean oneNa() { return na && nos <= 1 && onlyNo(); }
    }

    private static boolean two(List<Tok> t, int i, String[] m) { return i + 1 < t.size() && t.get(i).w.equals(m[0]) && t.get(i + 1).w.equals(m[1]); }

    /** `breath`: she had paused right before word number `breath` (a new listening round began there), -1 = not known. */
    private static Mark markAt(List<Tok> t, int i, int breath) {
        Mark m = new Mark();
        m.from = i;
        int k = i;
        while (k < t.size()) {
            String w = t.get(k).w;
            if (k > i && ends(t.get(k - 1).raw) && !t.get(k - 1).raw.endsWith(".")) break;
            boolean s2 = false;
            for (String[] p : SURE2) if (two(t, k, p)) s2 = true;
            if (s2) { m.sure = true; if (w.equals("i") || w.equals("ai")) m.mean = true; k += 2; continue; }
            if (w.equals("no") && k + 1 < t.size() && t.get(k + 1).w.matches("one|body|more|longer|idea|problem|issue|issues|way|doubt|need|matter|use|point|such")) break;                 // "no one came"
            if (NO.contains(w)) { m.nos++; if (!w.startsWith("no")) m.na = true; k++; continue; }
            if (SORRY.contains(w) && k + 1 < t.size() && t.get(k + 1).w.matches("bol.*|bal.*|chai.*|chey.*|jana.*|likh.*|msg|message|mail|letter|card|note")) break;       // "Rina ke sorry bolechi"
            if (SORRY.contains(w)) { m.sorry++; k++; continue; }
            if (SURE1.contains(w)) { m.sure = true; k++; continue; }
            if (w.equals("wait") && k + 2 < t.size() && number(t.get(k + 1).w) >= 0 && t.get(k + 2).w.matches("min|mins|minutes?|hours?|days?|seconds?")) break;       // "wait 10 minutes"
            if (WEAK.contains(w)) { m.weakWord = true; m.mane |= w.equals("mane") || w.equals("matlab"); k++; continue; }
            if (ALONG.contains(w) && (k > i || k + 1 < t.size() && (NO.contains(t.get(k + 1).w) || SORRY.contains(t.get(k + 1).w)))) { if (w.matches("arre|arey|dhur|dhat") || w.equals("oh") && k + 1 < t.size() && SORRY.contains(t.get(k + 1).w)) m.along++; k++; continue; }
            break;
        }
        m.to = k;
        if (m.nos + m.sorry == 0 && !m.sure && !m.weakWord) return null;
        if (i > 0 && SORRY.contains(t.get(i).w) && t.get(i - 1).w.matches("am|i'm|im|very|so|really|are|say|feel|extremely")) return null;                 // "I am sorry"
        // "jabo na" = won't go: the first "na" behind a verb belongs to the verb, unless she had stopped to breathe before it
        if (i > 0 && i != breath && NO.contains(t.get(i).w) && !t.get(i).w.startsWith("no") && verb(t.get(i - 1).w)) { m.nos--; m.afterVerb = true; }
        return m;
    }

    /** A Bengali / Hindi verb form in English letters ("jabo", "korchi", "parbo", "hobe"), or a word "na" makes a no of. */
    static boolean verb(String w) {
        if (UNIT.contains(w)) return false;                             // "2 kilo"
        if (w.matches("(hobe|ache|achhe|nei|hoy|jay|jai|khai|kori|bhalo|valo|chai|lage|pari|pare|paro|jani|janina|thik|hai|tha|thi|hain|karo|dorkar|dekhi|bujhi|cholo|chol|korte|jete|dite|nite|khete|korle|gele|dao|dio|koro|jeo|jao|esho|eso|khao|khabe|kore|jeno|taina|tai|keno|ki|kichu|ar)")) return true;
        return w.length() >= 4 && w.matches(".*(bo|be|ben|bi|chi|che|chhi|chhe|cho|chho|chen|lam|lo|le|len|ini|oni|ni|unga|ungi|oge|enge|ega|egi|ta hai)") && kindOfWord(w) == 0;
    }

    // ------------------------------------------------------------------ a day, a number, a month ...

    private static final class Slot { int kind, from, to, value = -1, day = -1, month = -1, year = -1; char unit; int parts = 1; }

    private static int in(String[] rows, String w) { for (int i = 0; i < rows.length; i++) if ((" " + rows[i] + " ").contains(" " + w + " ")) return i; return -1; }
    private static String bare(String w) { return w.endsWith("'s") ? w.substring(0, w.length() - 2) : w; }

    private static int day(String w) {
        w = bare(w);
        int d = in(DAYS, w);
        for (String e : new String[]{"e", "er", "te", "tei", "ta", "ei", "ke"}) if (d < 0 && w.length() > e.length() + 5 && w.endsWith(e)) d = in(DAYS, w.substring(0, w.length() - e.length()));
        return d;
    }

    private static int number(String w) {
        if (w.matches("\\d[\\d,]*([.:]\\d+)?(st|nd|rd|th|am|pm|ta|te|tay|tar|ti|%|k)?")) return w.replaceAll("\\D", "").hashCode() & 0xFFFFFF;
        int v = in(NUMS, w);
        if (v >= 0) return v;
        for (String e : NUM_END) if (w.endsWith(e) && NUM_STEM.contains(w.substring(0, w.length() - e.length()))) {
            String s = w.substring(0, w.length() - e.length());
            for (int i = 0; i < NUMS.length; i++) for (String n : NUMS[i].split(" ")) if (n.equals(s) || n.equals(s + "y") || n.equals(s + "i") || n.equals(s + "r")) return i;
            return s.startsWith("no") ? 9 : 100 + s.hashCode() % 100;
        }
        return -1;
    }

    private static int kindOfWord(String w) {
        if (day(w) >= 0) return DAY;
        if (in(RELS, bare(w)) >= 0 || in(RELS, w.replaceAll("er$", "")) >= 0) return REL;
        if (in(MONTHS, bare(w)) >= 0) return MONTH;
        if (in(PARTS, bare(w)) >= 0) return PART;
        if (number(w) >= 0 || BIG.contains(w)) return NUM;
        return 0;
    }

    /** Stand before a number and belong to it: "sare tin", "half past 5". */
    private static final Set<String> HALF = set("sare saare share poune pone sowa soya soa shoa half quarter around approx approximately");
    private static final Set<String> SPAN = set("week month year weekend");

    /** The day, number, date ... that begins at word i, or null. A whole amount ("1 lakh 40 thousand"), time ("9 30 am") or date ("5 January 2026") is one. */
    private static Slot slot(List<Tok> t, int i, int end) {
        if (i >= end) return null;
        String w = t.get(i).w;
        Slot s = new Slot();
        s.from = i;
        s.to = i + 1;
        if (i + 1 < end && w.matches("next|this|last|coming") && SPAN.contains(t.get(i + 1).w)) { s.kind = REL; s.to = i + 2; s.value = 50 + (w + t.get(i + 1).w).hashCode() % 1000; return s; }
        if (i + 2 < end && w.equals("day") && t.get(i + 1).w.matches("after|before") && t.get(i + 2).w.matches("tomorrow|yesterday")) { s.kind = REL; s.to = i + 3; s.value = t.get(i + 1).w.equals("after") ? 2 : 3; return s; }
        if (HALF.contains(w)) {
            int q = i + 1;
            if (q < end && t.get(q).w.matches("past|to") && w.matches("half|quarter")) q++;
            Slot n = q < end && number(t.get(q).w) >= 0 ? slot(t, q, end) : null;
            if (n == null || n.kind != NUM) return null;
            n.from = i;
            n.value = n.value * 31 + 7;
            return n;
        }
        int k = kindOfWord(w);
        if (k == 0 || k == NUM && number(w) < 0) return null;
        s.kind = k;
        if (k == DAY) s.value = day(w);
        else if (k == REL) s.value = Math.max(in(RELS, bare(w)), in(RELS, w.replaceAll("er$", "")));
        else if (k == MONTH) {
            s.value = in(MONTHS, bare(w));
            if (s.to < end && dayNumber(t.get(s.to).w)) { s.kind = DATE; s.value = s.value * 40 + number(t.get(s.to).w) % 1000; s.day = s.to; s.month = i; s.to++; }
            if (s.to < end && year(t.get(s.to).w)) { s.year = s.to; s.to++; }
        } else if (k == PART) s.value = in(PARTS, bare(w));
        else {
            if (dayNumber(w)) {
                int q = i + 1;
                if (q + 1 < end && t.get(q).w.matches("of|th|st|nd|rd")) q++;
                if (q < end && in(MONTHS, bare(t.get(q).w)) >= 0) {
                    s.kind = DATE;
                    s.day = i;
                    s.month = q;
                    s.to = q + 1;
                    if (s.to < end && year(t.get(s.to).w)) { s.year = s.to; s.to++; }
                    s.value = in(MONTHS, bare(t.get(q).w)) * 40 + number(w) % 1000;
                    return s;
                }
            }
            s.value = number(w);
            s.unit = Character.isDigit(w.charAt(0)) ? unitOf(w.replaceAll("^[\\d,.:]+", "")) : 0;
            boolean glued = w.matches("\\d.*[a-z%]") || s.unit == 'T';
            while (s.to < end && !ends(t.get(s.to - 1).raw) && !t.get(s.to - 1).raw.endsWith(",")) {
                String x = t.get(s.to).w;
                if (BIG.contains(x)) { s.unit = 'M'; s.value = s.value * 31 + x.charAt(0); s.to++; continue; }
                if (!glued && number(x) >= 0 && (s.unit == 0 || s.unit == 'M')) {                                   // "twenty five", "9 30", "1 lakh 40 thousand"
                    s.value = s.value * 31 + number(x);
                    s.parts++;
                    glued = x.matches("\\d.*[a-z%]");
                    if (glued) s.unit = unitOf(x.replaceAll("^[\\d,.:]+", ""));
                    s.to++;
                    continue;
                }
                if (x.equals("to") && s.to + 1 < end && t.get(s.to + 1).w.equals("theke")) { s.to++; break; }               // "2 to theke 4 te"
                if (!UNIT.contains(x) || x.equals("to")) break;
                if (x.equals("ta") && s.to + 1 < end && t.get(s.to + 1).w.matches("[0-5]\\d")) { s.to += 2; s.parts++; s.value = s.value * 31 + number(t.get(s.to - 1).w); glued = true; continue; }          // "6 ta 20"
                char u = unitOf(x);
                if (u != 0) s.unit = u;
                s.to++;
                glued = true;
                if (!x.matches("ta|te|tay|tar|ti")) break;
            }
        }
        return s;
    }

    private static boolean dayNumber(String w) { if (w.matches("\\d{1,2}(st|nd|rd|th)?")) { int n = Integer.parseInt(w.replaceAll("\\D", "")); return n >= 1 && n <= 31; } int v = in(NUMS, w); return v >= 1 && v <= 21; }
    private static boolean year(String w) { return w.matches("(19|20)\\d\\d"); }

    /** T a time, M money and big numbers, % percent, another letter for days, people ..., 0 none. */
    private static char unitOf(String u) {
        if (u.isEmpty() || u.matches("ta|ti|to|te|tay|tar|st|nd|rd|th")) return 0;
        if (u.matches("am|pm|a\\.m|p\\.m|o'clock|oclock|baje|bje")) return 'T';
        if (u.matches("k|rupees|rupee|rs|taka|takar|tk") || BIG.contains(u)) return 'M';
        if (u.matches("%|percent|shotangsh|shotangsho|shatangsho|shotangso|shatangsha|protishot")) return '%';
        return u.startsWith("mo") || u.equals("mash") || u.equals("mas") ? 'o' : u.matches("mi.*") ? 'i' : u.charAt(0);
    }

    private static List<Tok> sub(List<Tok> l, int a, int b) { return new ArrayList<>(l.subList(a, b)); }
    private static boolean has(List<Tok> l, int a, int b, Set<String> s) { for (int i = a; i < b; i++) if (s.contains(l.get(i).w)) return true; return false; }

    // ------------------------------------------------------------------ on the phone

    /** The text with only the final choice, or the text itself. */
    static String fix(String text) { return fix(text, -1); }

    /** `newFrom`: where in the text (letters) the stretch she has just spoken begins, -1 = not known. A pause right before "na" shows that it corrects and does not ask "or". */
    static String fix(String text, int newFrom) {
        if (!maybe(text)) return text == null ? "" : text;
        String now = text.trim();
        int breath = newFrom < 0 || newFrom > text.length() || text.substring(0, newFrom).trim().isEmpty() ? -1 : read(text.substring(0, newFrom)).size();
        List<Tok> t = read(now);
        if (breath >= t.size()) return text;
        boolean any = false;
        for (int round = 0; round < 6; round++) {
            List<Tok> n = once(t, breath);
            if (n == null) break;
            t = n;
            any = true;
            if (breath >= 0) break;                                    // what stood there before is judged only where the new stretch joins it
        }
        if (!any) return text;
        String lead = text.substring(0, text.length() - text.replaceFirst("^\\s+", "").length());
        return lead + write(t) + text.substring(text.replaceFirst("\\s+$", "").length());
    }

    private static List<Tok> once(List<Tok> t, int breath) {
        for (int i = 0; i < t.size(); i++) {
            // "scratch that": the sentence said before it goes, when she says it anew ("scratch that sofa" is none)
            if (breath < 0 && i > 0 && i + 2 < t.size() && t.get(i + 1).w.equals("that") && t.get(i).w.matches("scratch|delete|cancel")) {
                int a = start(t, i);
                if (a < i && (again(t, a, i, i + 2) >= 0 || t.get(i).w.equals("scratch") && SUBJECT.contains(t.get(i + 2).w))) return begin(join(sub(t, 0, a), sub(t, i + 2, t.size())), t, a);
            }
            Mark m = markAt(t, i, breath);
            if (m == null) continue;
            if (i == 0) { i = m.to - 1; continue; }                                             // a text that begins with "na na"
            if (m.to < t.size() && m.to >= breath) {
                List<Tok> n = one(t, m, breath);
                if (n != null) return n;
            }
            i = m.to - 1;
        }
        return null;
    }

    /** First word of the sentence that holds word i. */
    private static int start(List<Tok> t, int i) { int a = i; while (a > 0 && !ends(t.get(a - 1).raw)) a--; return a; }

    private static List<Tok> one(List<Tok> t, Mark m, int breath) {
        String before = t.get(m.from - 1).raw;
        if (before.endsWith("?") || before.endsWith("!")) return null;                       // "Is it Monday? No, Tuesday" is an answer
        boolean stopped = before.endsWith(".") || before.endsWith("\u0964");
        int a = stopped ? start(t, m.from - 1) : start(t, m.from), y = m.to;
        if (a >= m.from || ends(t.get(y - 1).raw) && !t.get(y - 1).raw.endsWith(".")) return null;
        if (!stopped && (SAY.contains(t.get(m.from - 1).w) || m.from - 2 >= a && SAY.contains(t.get(m.from - 2).w) && SMALL.contains(t.get(m.from - 1).w)) && kindOfWord(t.get(m.from - 1).w) == 0) return null;
        if (m.afterVerb && m.nos < 1 && m.sorry == 0 && !m.sure) return null;                 // "kal jabo na porshu jabo": won't go tomorrow, will go the day after
        boolean paused = breath == m.from;
        int end = stop(t, y);
        if (negated(t, a, m.from, null)) return null;                                          // "not on Monday no Tuesday" is not "not on Tuesday"
        if (m.oneNa() && (has(t, a, end, SETTLE) || has(t, a, end, ASKS) || has(t, a, end, YOU))) return null;          // "tumi kal asbe ... na porshu?" asks
        if (!m.strong() && (has(t, a, m.from, YES) || has(t, y, end, YES))) return null;                    // "Saturday yes Sunday no Monday yes"
        if (has(t, y, end, ALSO)) return null;                                                     // "sorry Tuesday also closed" is one more thing
        for (int k = y + 1; k + 1 < end; k++) if (t.get(k).w.equals("o") && kindOfWord(t.get(k - 1).w) > 0) return null;
        if (!m.strong() && m.sorry == 0 && t.get(a).w.matches("is|are|was|were|did|do|does|has|have|will|can|could|should|would") ) return null;                      // "is today Monday no Tuesday": question and answer
        boolean[] both = new boolean[1];                                                           // two of a kind were seen
        List<Tok> n = kinds(t, m, a, y, paused, both);
        if (n != null) return n;
        if (stopped || both[0]) return null;                                                       // two days, not surely a correction: left to the AI
        n = frame(t, m, a, y, paused);
        if (n != null) return n;
        n = restart(t, m, a, y);
        if (n != null) return n;
        return last(t, m, a, y);
    }

    /** Where the sentence that begins at y stops. */
    private static int stop(List<Tok> t, int y) { int e = y; while (e < t.size()) { e++; if (ends(t.get(e - 1).raw)) break; } return e; }

    /** The last one of this kind before word `to`, whole. */
    private static Slot near(List<Tok> t, int a, int to, int kind) {
        for (int k = to - 1; k >= Math.max(a, to - 12); k--) {
            Slot s = slot(t, k, to);
            if (s == null) continue;
            for (int q = Math.max(a, k - 6); q < k; q++) { Slot w = slot(t, q, to); if (w != null && w.to >= s.to) { s = w; k = q; break; } }                 // the whole of "1 lakh 40 thousand"
            if (s.kind == kind) return s;
        }
        return null;
    }

    private static boolean r0(List<Tok> t, Slot x, Mark m) { return !(x.to < m.from && AFTER.contains(t.get(x.to).w)) && !t.get(x.to - 1).w.matches("ta|te|tay|tar|ti|.*\\d(ta|te|tay)"); }

    private static final Set<String> JOIN = set("with near about under over beside behind of and sathe shathe kache jonno");
    private static final String RANGE = "to|theke|till|until|se";
    private static final Set<String> PREP = set("on at in by for from to till until before after");

    /** Words before a number that make "no" mean "number". */
    private static final String LISTED = "no|number|flat|house|room|block|plot|ward|sector|gate|platform|bus|employee|emp|bill|serial|clause|invoice|page|line|id|code|sl|point|question|ticket";

    /** Two days, two numbers, two months ...: the second one is meant. */
    private static List<Tok> kinds(List<Tok> t, Mark m, int a, int y, boolean paused, boolean[] both) {
        int end = stop(t, y), p = y;
        // "no not Monday Tuesday": what is refused by name is skipped
        if (p + 2 < end && t.get(p).w.equals("not")) { Slot r = slot(t, p + 1, end); if (r != null && r.to < end && slot(t, r.to, end) != null && slot(t, r.to, end).kind == r.kind) p = r.to; }
        int lead = p;
        while (p < end && p - lead < 3 && LEAD.contains(t.get(p).w) && slot(t, p, end) == null) p++;
        Slot f = slot(t, p, end);
        boolean sentence = false;
        if (f == null) {                                                  // "ami Monday jabo na na ami Tuesday jabo", "I will come Monday no I will come Tuesday"
            for (int k = y; k < Math.min(end, y + 7) && f == null; k++) f = slot(t, k, end);
            if (f == null) return null;
            sentence = true;
        }
        // the nearest of the same kind before the marker
        Slot x = near(t, a, m.from, f.kind), day = null;
        if (x == null && f.kind == DATE) { x = near(t, a, m.from, NUM); if (x != null && (x.unit != 0 || x.to != m.from)) x = null; }          // "on 5 no 6 January"
        if (x == null && (f.kind == NUM && f.unit == 0 && f.to - f.from == 1 && dayNumber(t.get(f.from).w) || f.kind == MONTH)) {                  // "5 January no 6", "5 January no February"
            day = near(t, a, m.from, DATE);
            if (day != null) { x = new Slot(); x.kind = f.kind; x.from = f.kind == NUM ? day.day : day.month; x.to = x.from + 1; x.value = f.kind == NUM ? number(t.get(x.from).w) : in(MONTHS, bare(t.get(x.from).w)); }
        }
        if (x == null) return null;
        both[0] = true;
        // never into the middle of a longer number
        if (day == null && (x.from > a && kindOfWord(t.get(x.from - 1).w) == NUM && x.kind != DAY && x.kind != REL && x.kind != PART || x.to < m.from && x.kind == NUM && kindOfWord(t.get(x.to).w) == NUM)) return null;
        if (f.kind == NUM && f.to < end && (kindOfWord(t.get(f.to).w) == NUM || kindOfWord(t.get(f.to).w) == MONTH && day == null)) return null;
        boolean alone = !m.strong() && !paused;
        if (x.value == f.value && x.kind != NUM && (alone || m.mane)) return null;                                     // "sombar mane Monday": the same day in two languages
        if (m.mane && !paused && m.nos + m.sorry == 0 && (x.kind == NUM || x.kind != f.kind)) return null;                              // "5 lakh mane 500000" explains
        // ranges: "10 to 12 no sorry 2 to 4" changes both ends, "Monday to Friday no Saturday" changes nothing
        Slot f2 = f.to + 1 < end && t.get(f.to).w.matches(RANGE) ? slot(t, f.to + 1, end) : null, x0 = null;
        if (x.from - 2 >= a && t.get(x.from - 1).w.matches(RANGE)) { x0 = near(t, a, x.from - 1, x.kind); if (x0 != null && x0.to != x.from - 1) x0 = null; }
        if (f2 != null && f2.kind == f.kind) {
            if (x0 == null && !(x.from > a && t.get(x.from - 1).w.equals("from")) || x0 != null && !m.strong()) return null;        // "from Tuesday no Wednesday to Friday"
            if (x0 != null) {
                x.from = x0.from;
                x.parts += x0.parts;
                f.to = f2.to;
                f.parts += f2.parts;
                if (f.unit == 0) f.unit = f2.unit;
                if (x.unit != 0 && f.unit == 0) return null;
            }
        } else if (x0 != null && (!m.strong() || m.mane)) return null;
        if (f.kind == NUM && x.parts > f.parts) return null;                                          // "1 lakh 40 thousand no no 50 thousand"
        int nx = f.to;
        while (nx < end && AFTER.contains(t.get(nx).w)) nx++;
        if (!m.strong()) for (int k = nx; k < end; k++) if (NO.contains(t.get(k).w) && !verb(t.get(k - 1).w)) { Slot q = k + 1 < end ? slot(t, k + 1, end) : null; if (q == null || q.kind != f.kind) return null; }     // "Monday no Tuesday no any day", "1 no 2 no 3 no"
        if (nx < end && t.get(nx).w.matches("less|more|extra|kom|beshi")) return null;
        if (!sentence && nx < end && !(x.from == a && x.to == m.from && lead == f.from && t.get(nx).w.equals("ami")) && (SUBJECT.contains(t.get(nx).w) || t.get(nx).w.matches("my|amar|our|amader"))) return null;                                   // "no on Thursday I am travelling"
        if (!sentence && !m.strong() && f.kind == NUM && nx < end && t.get(nx).w.matches("for|per") && (x.unit == 0 || x.unit != f.unit)) return null;                                                   // "20000 sorry 5000 for parking"
        if (m.nos + m.sorry == 0 && !m.sure && !m.mane && nx < end && has(t, m.from, m.to, set("actually rather"))) return null;                                                                       // "planned 40 actually 35 joined"
        if (!sentence && !m.strong() && lead < f.from && x.from > a) {                                                                                 // "by 5 wait till 6"
            String p1 = t.get(x.from - 1).w.equals("the") && x.from - 2 >= a ? t.get(x.from - 2).w : t.get(x.from - 1).w, p2 = t.get(lead).w;
            if (PREP.contains(p1) && PREP.contains(p2) && !p1.equals(p2) && !(p1.matches("on|at|in") && p2.matches("on|at|in|to")) && !p2.equals("to")) return null;
        }
        if (alone && x.from - 2 >= a && t.get(x.from - 1).w.equals("to") && kindOfWord(t.get(x.from - 2).w) == x.kind) return null;                                             // "Monday to Friday no Sunday"
        if (f.kind == NUM) {
            if (x.unit != 0 && f.unit != 0 && x.unit != f.unit) return null;                                                                              // "5 percent no 6 lakh"
            if (x.unit == 0 && f.unit != 0 && "TM".indexOf(f.unit) < 0 && !m.strong()) return null;                                                      // "50000 no 5 percent hike"
            if (m.onlyNo() && m.nos == 1 && !m.na) {
                if (x.from > a && t.get(x.from - 1).w.matches(LISTED)) return null;                                                                          // "flat 5 no 6"
                if (alone && x.unit == 0 && f.unit == 0 && r0(t, x, m) && f.to < end && !BEFORE.contains(t.get(f.to).w) && !AFTER.contains(t.get(f.to).w)) return null;           // "5 no 6 wickets fell", "5 no 6 ward"
            }
        }
        // the second half says no: a statement of its own, unless nothing but the day was said before it
        if (negated(t, f.to, end, null) && !(m.strong() && !m.afterVerb && x.to >= m.from - 1)) return null;
        // "Monday na Tuesday?" asks "Monday or Tuesday?"; it corrects when she stopped before it, said more than one na, or gives an order
        if (alone && m.nos == 1 && !t.get(m.from).w.startsWith("no")) {
            if (m.afterVerb && covered(sub(t, x.to, m.from), t, f.to, end)) { /* "kal jabo na na porshu jabo": the same said again with the right day */ }
            else {
            if (m.afterVerb || has(t, a, end, ASKS) || t.get(end - 1).raw.endsWith("?")) return null;
            boolean order = false, told = false;
            for (int k = f.to; k < end; k++) { if (ORDER.contains(t.get(k).w)) order = true; if (t.get(k).w.matches("\\w{3,}lam")) told = true; }
            if (!order && !told) return null;
            }
        }
        if (m.afterVerb && m.sorry > 0) return null;                                                             // "kal ashte parbo na sorry porshu ashbo": she says no to tomorrow
        if (alone && m.nos == 0 && m.sorry == 0 && !m.mane && has(t, m.from, m.to, set("actually rather wait")) && sentence) return null;

        // what stands between the first one and the marker
        int r = x.to;
        while (r < m.from && (AFTER.contains(t.get(r).w) || r == m.from - 1 && x.kind == NUM && t.get(r).w.equals("to"))) r++;                                                       // "Monday te": the small word goes with it
        if (day != null) r = x.to;
        List<Tok> rest = sub(t, r, m.from);
        boolean only = true;                                                                                        // only further days, times, small words
        for (int k = r; k < m.from; k++) { if (day != null && k < day.to) continue; Slot s = slot(t, k, m.from); if (s != null) { k = s.to - 1; continue; } if (!AFTER.contains(t.get(k).w) && !BEFORE.contains(t.get(k).w)) only = false; }
        if (!only && alone && !sentence) {
            // "ami Monday jabo no Tuesday jabo": the same words behind both of them
            if (!covered(rest, t, f.to, end) || end - nx > rest.size()) return null;
        }

        if (sentence) {
            if (alone && !SUBJECT.contains(t.get(y).w) && !LEAD.contains(t.get(y).w)) return null;                         // "no meeting on Tuesday" is no correction
            // both halves have to be the same sentence: the same words behind the day, or the same words before it
            int g = again(t, a, x.from, y);
            if (g < 0) return null;
            int same = 0;
            while (g + same < x.from && y + same < f.from && t.get(g + same).w.equals(t.get(y + same).w)) same++;
            if (same < f.from - y && !(same >= 2)) return null;
            if (alone && same < 2 && !covered(rest, t, f.to, end)) return null;
            if (negated(t, g, m.from, m) && !negated(t, y, end, null) && !covered(rest, t, f.to, end)) return null;
            return begin(join(sub(t, 0, g), sub(t, y, t.size())), t, g);
        }

        // the number keeps its unit: "5 lakh no 6" = 6 lakh
        List<Tok> fresh = sub(t, f.from, f.to);
        int tail = f.to;
        boolean unitKept = false;
        if (f.kind == NUM && x.unit != 0 && f.unit == 0 && day == null) {
            int u = x.to;                                                                                    // the unit at the very end of the first: "5 pm", "5 lakh", "40 thousand rupees"
            while (u > x.from + 1 && (UNIT.contains(t.get(u - 1).w) || BIG.contains(t.get(u - 1).w))) u--;
            if (u == x.to) return null;                                                                          // "5pm no 6"
            for (int k = u; k < x.to; k++) { fresh.add(copy(t.get(k))); unitKept = true; }
        }
        if (x.year >= 0 && f.year < 0) { fresh.add(copy(t.get(x.year))); unitKept = true; }                               // "5 January 2026 no 6 January"
        while (tail < end && AFTER.contains(t.get(tail).w) && !ends(t.get(tail - 1).raw)) fresh.add(t.get(tail++));                       // its own small word: "Tuesday te"
        // further days / times after it that replace the ones after the first: "Monday 5 pm no Tuesday 6 pm"
        List<Tok> behind = new ArrayList<>(rest);
        while (tail < end && day == null) {
            Slot s = slot(t, tail, end);
            if (s == null && tail + 1 < end && BEFORE.contains(t.get(tail).w)) s = slot(t, tail + 1, end);
            if (s == null) break;
            int q = s.to;
            while (q < end && AFTER.contains(t.get(q).w)) q++;
            drop(behind, s.kind);
            fresh.addAll(sub(t, tail, q));
            tail = q;
        }
        List<Tok> after = sub(t, tail, t.size());
        boolean empty = tail >= end;
        // "not on Monday sorry Tuesday is also busy": the second one begins a sentence of its own
        if (!empty && FINITE.contains(t.get(tail).w)) return null;
        if (!behind.isEmpty() && !only) {
            if (covered(behind, t, tail, end) || !empty && verbs(behind) && verbs(sub(t, tail, end))) behind.clear();    // "Monday jabo na na Tuesday jabo"
            else if (!empty) return null;                                                                           // what of the first half still holds is not sure: left to the AI
            else if (m.afterVerb) return null;                                                                       // "Monday jabo na na Tuesday"
            else if (behind.size() > 5) return null;
        }
        // the word before it: "on Monday no on Tuesday", "from Monday no to Tuesday"
        int cut = x.from;
        List<Tok> front = new ArrayList<>();
        List<Tok> said = sub(t, lead, f.from);
        while (!said.isEmpty() && said.get(0).w.matches("it's|its|make|it")) said.remove(0);
        if (!said.isEmpty()) {
            int c = cut;
            boolean prep = has(said, 0, said.size(), PREP);                                                              // "on the 12th no the 13th": the "on" stays
            while (c > a && cut - c < 2 && BEFORE.contains(t.get(c - 1).w) && (prep || !PREP.contains(t.get(c - 1).w))) c--;
            boolean to = said.size() == 1 && said.get(0).w.equals("to");
            if (c < cut && to && m.nos > 0 && !t.get(c).w.matches("to|from")) { /* "on Monday no to Tuesday": her "no" and a stray "to" */ }
            else if (c < cut) { cut = c; front = said; }
            else if (!to) front = said;                               // "Monday no to Tuesday": the "to" was "no no" misheard, or "no, to Tuesday"
        }
        List<Tok> mid = join(front, fresh);
        mid = join(mid, behind);
        // the mark of the last word she said goes with the end of the sentence
        if (empty && !mid.isEmpty()) {
            String mk = marks(t.get(end - 1).raw);
            for (int k = 0; k < mid.size(); k++) mid.set(k, stripped(mid.get(k), k == mid.size() - 1 ? mk : ""));
        } else if (unitKept || !behind.isEmpty()) for (int k = 0; k < mid.size(); k++) mid.set(k, stripped(mid.get(k), ""));
        return begin(join(join(sub(t, 0, cut), mid), after), t, cut);
    }

    /** "Rahul ke na na Priya ke phone koro", "office jabo na na bank jabo", "rahulke na na priyake": the same ending. */
    private static List<Tok> frame(List<Tok> t, Mark m, int a, int y, boolean paused) {
        int end = stop(t, y);
        boolean twice = m.afterVerb && m.nos >= 1;                                                                // "office jabo na na bank jabo"
        if (!m.strong() && !paused && m.sorry == 0 && !twice || m.mean || m.mane && m.nos + m.sorry == 0) return null;
        if (m.afterVerb && (m.sorry > 0 || m.nos < 1)) return null;
        int z = m.from - 1;
        String l = t.get(z).w;
        // a small word behind both
        if (FRAME.contains(l) && z - 1 >= a) {
            for (int k = y + 1; k < Math.min(end, y + 3); k++) {
                if (!t.get(k).w.equals(l)) continue;
                int c = z - (k - y);
                if (k - y == 2 && (c < a || SMALL.contains(t.get(c).w))) c = z - 1;
                if (c < a || SMALL.contains(t.get(y).w) && !SMALL.contains(t.get(c).w) || verb(t.get(z - 1).w)) return null;
                if (same(t, c, y, k - y) || !edge(t, a, c)) return null;
                return begin(join(sub(t, 0, c), sub(t, y, t.size())), t, c);
            }
        }
        // one word with the same ending glued to it
        String f = t.get(y).w;
        if (!l.equals(f) && !verb(l) && !verb(f) && glued(l, f) && bengali(l) && bengali(f) && edge(t, a, z)) return begin(join(sub(t, 0, z), sub(t, y, t.size())), t, z);
        // the same verb closes both
        if (end - y >= 2 && end - y <= 4 && t.get(end - 1).w.equals(l) && verb(l) && !FRAME.contains(l)) {
            int c = z - (end - 1 - y);
            if (c < a) return null;
            if (SMALL.contains(t.get(c).w) != SMALL.contains(t.get(y).w)) return null;
            if (same(t, c, y, end - 1 - y) || !edge(t, a, c)) return null;
            for (int k = c; k < z; k++) if (verb(t.get(k).w) && !SMALL.contains(t.get(k).w)) return null;
            return begin(join(sub(t, 0, c), sub(t, y, t.size())), t, c);
        }
        return null;
    }

    /** The word before c is no part of the same name or phrase: "Rahul Das ke na na Priya ke" is not cut behind "Rahul". */
    private static boolean edge(List<Tok> t, int a, int c) {
        if (c <= a) return true;
        String w = t.get(c - 1).w;
        if (w.matches("er|r|amar|tomar|apnar|tar|or|amader|tomader|my|your|his|her|our|their|mera|tera")) return false;
        return SMALL.contains(w) || AFTER.contains(w) || BEFORE.contains(w) || verb(w) || kindOfWord(w) > 0 || t.get(c - 1).raw.endsWith(",");
    }

    private static boolean bengali(String w) { return !Words.inDictionary(w) || SpeechGuard.surelyBengali(w) || w.matches("amar|tomar|apnar|amader|tomader|amake|tomake|apnake"); }

    private static boolean same(List<Tok> t, int c, int y, int n) { for (int k = 0; k < n; k++) if (!t.get(c + k).w.equals(t.get(y + k).w)) return false; return true; }

    private static boolean glued(String x, String y) {
        for (String e : new String[]{"ke", "der", "er", "r", "ko"}) if (x.length() >= e.length() + 3 && y.length() >= e.length() + 3 && x.endsWith(e)) return y.endsWith(e) || e.equals("er") && y.endsWith("r");
        return false;
    }

    /** A day, time or number, or one more "to / for / from ...", that would be lost: "to Rahul by 5 no sorry to Priya". */
    private static boolean loses(List<Tok> t, int g, int to, int y, int end) {
        int p = 0, q = 0;
        for (int k = g; k < to; k++) {
            if (PREP.contains(t.get(k).w) || JOIN.contains(t.get(k).w)) p++;
            Slot s = slot(t, k, to);
            if (s == null) continue;
            boolean f = false;
            for (int j = y; j < end && !f; j++) { Slot n = slot(t, j, end); if (n != null) { f = n.kind == s.kind && (s.kind != NUM || n.parts >= s.parts); j = n.to - 1; } }
            if (!f) return true;
            k = s.to - 1;
        }
        for (int k = y; k < end; k++) if (PREP.contains(t.get(k).w) || JOIN.contains(t.get(k).w)) q++;
        return p > q && p > 1;
    }

    /** She begins the phrase again: "send it to Rahul no sorry to Priya". */
    private static List<Tok> restart(List<Tok> t, Mark m, int a, int y) {
        if (!m.strong() || m.afterVerb) return null;
        // "good I mean really good"
        if (!m.onlyNo() && stop(t, y) - y == 2 && t.get(y + 1).w.equals(t.get(m.from - 1).w) && !SMALL.contains(t.get(y + 1).w) && m.from - 2 >= a && SMALL.contains(t.get(m.from - 2).w)) return begin(join(sub(t, 0, m.from - 1), sub(t, y, t.size())), t, m.from - 1);
        int end = stop(t, y), g = again(t, a, m.from, y);
        if (g < 0) return null;
        int same = 0;
        while (g + same < m.from && y + same < end && t.get(g + same).w.equals(t.get(y + same).w)) same++;
        if (g + same >= m.from) return m.mean || m.sure ? begin(join(sub(t, 0, g), sub(t, y, t.size())), t, g) : null;                       // the same words once more: nothing was corrected ("no no" may be said on purpose)
        String w = t.get(y).w;
        boolean close = t.get(m.from - 1).w.equals(t.get(end - 1).w) || same >= 3;                                 // the same ending, or three words the same
        if (m.onlyNo() && !close) return null;                                                                      // "I am going no no I am fine": no no is often only strong talk
        if (SUBJECT.contains(w) && same < 2 && !close) return null;                                                // "I am busy no sorry I can't"
        if (SUBJECT.contains(w) && !close && same < 3 && m.sorry > 0 && !m.sure) return null;
        if (negated(t, g, m.from, m) && !negated(t, y, end, null) && !close) return null;
        if (m.from - g > 8 || loses(t, g, m.from, y, end)) return null;
        return begin(join(sub(t, 0, g), sub(t, y, t.size())), t, g);
    }

    /** One word for another at the very end: "the meeting is cancelled no sorry postponed", "call Rahul no Priya". */
    private static List<Tok> last(List<Tok> t, Mark m, int a, int y) {
        if (y != t.size() - 1 || m.from - 1 <= a || m.mean || m.mane || m.afterVerb || m.oneNa() || has(t, a, m.from, ASKS)) return null;
        Tok x = t.get(m.from - 1), f = t.get(y);
        if (SMALL.contains(x.w) || SMALL.contains(f.w) || x.w.equals(f.w) || AFTER.contains(x.w) || verb(x.w) && !Words.inDictionary(x.w) || verb(f.w) && !Words.inDictionary(f.w)) return null;
        if (kindOfWord(x.w) != kindOfWord(f.w)) return null;
        boolean names = Character.isUpperCase(x.raw.charAt(0)) && Character.isUpperCase(f.raw.charAt(0));
        Tok b = t.get(m.from - 2);
        if (names ? m.from - 2 > a && Character.isUpperCase(b.raw.charAt(0)) && !b.w.equals("i") : !SMALL.contains(b.w)) return null;                          // "to Samar Saha no Debasish"
        if (t.get(a).w.matches("thanks|thank|hi|hello|dear|good|sorry|congratulations|happy|welcome")) return null;
        if (!names && (m.onlyNo() || !m.strong() || !SentenceFix.isTotalEnglish(write(t)))) return null;
        if (names && m.weakWord && !m.strong()) return null;
        return begin(join(sub(t, 0, m.from - 1), sub(t, y, t.size())), t, m.from - 1);
    }

    /** The place before `to` where she used the same first word as at y: the nearest one within 8 words, or -1. */
    private static int again(List<Tok> t, int a, int to, int y) {
        int best = -1, most = 0;
        for (int j = to - 1; j >= Math.max(a, to - 9); j--) {
            int n = 0;
            while (j + n < to && y + n < t.size() && t.get(j + n).w.equals(t.get(y + n).w)) n++;
            if (n > most) { most = n; best = j; }
        }
        return best;
    }

    private static boolean negated(List<Tok> t, int a, int b, Mark m) {
        for (int i = a; i < b; i++) { String w = t.get(i).w; if (w.equals("not") || w.endsWith("n't") || w.equals("never") || w.equals("cannot") || w.equals("nei") || (w.equals("na") || w.equals("nahi")) && i > a && verb(t.get(i - 1).w)) return true; }
        return m != null && m.afterVerb;
    }

    /** Every word of `r` that means something is said again in [from, to). */
    private static boolean covered(List<Tok> r, List<Tok> t, int from, int to) {
        boolean any = false;
        for (Tok x : r) {
            if (AFTER.contains(x.w)) continue;
            boolean f = false;
            for (int k = from; k < to; k++) f |= t.get(k).w.equals(x.w);
            if (!f) return false;
            any = true;
        }
        return any;
    }

    private static boolean verbs(List<Tok> l) { int n = 0; for (Tok x : l) { if (AFTER.contains(x.w) || NO.contains(x.w)) continue; if (!verb(x.w)) return false; n++; } return n == 1; }

    /** Takes the first day / number ... of this kind out of the words that stood behind the wrong one. */
    private static void drop(List<Tok> l, int kind) {
        for (int k = 0; k < l.size(); k++) {
            Slot s = slot(l, k, l.size());
            if (s == null || s.kind != kind) continue;
            int b = s.to, c = s.from;
            while (b < l.size() && AFTER.contains(l.get(b).w)) b++;
            while (c > 0 && BEFORE.contains(l.get(c - 1).w)) c--;
            l.subList(c, b).clear();
            return;
        }
    }

    private static String marks(String raw) { int i = raw.length(); while (i > 0 && ".,!?;:\u0964\u2026".indexOf(raw.charAt(i - 1)) >= 0) i--; return raw.substring(i); }
    private static Tok copy(Tok o) { Tok t = new Tok(); t.raw = o.raw; t.w = o.w; t.gap = o.gap; return t; }
    private static Tok stripped(Tok o, String mark) { Tok t = copy(o); t.raw = o.raw.substring(0, o.raw.length() - marks(o.raw).length()) + mark; return t; }

    private static List<Tok> join(List<Tok> a, List<Tok> b) { List<Tok> l = new ArrayList<>(a); l.addAll(b); return l; }

    /** The word that now stands where the wrong one stood gets its capital, when that began the sentence. */
    private static List<Tok> begin(List<Tok> l, List<Tok> old, int at) {
        int k = Math.min(at, l.size());
        boolean first = k == 0 || ends(l.get(k - 1).raw);
        if (k < l.size() && first && at < old.size()) {
            Tok o = old.get(l.size() > 0 && k == 0 ? 0 : at);
            Tok n = copy(l.get(k));
            if (!o.raw.isEmpty() && Character.isUpperCase(o.raw.charAt(0)) && Character.isLowerCase(n.raw.charAt(0))) { n.raw = Character.toUpperCase(n.raw.charAt(0)) + n.raw.substring(1); l.set(k, n); }
        }
        return l;
    }

    // ------------------------------------------------------------------ for the check of the AI's answer

    /**
     * What the text could be when the final choice is taken: for every marker the words before it that may go (one to eight), or one to three words exchanged at their place. SpeechGuard lays the AI's answer beside each of these,
     * so that "cha dao na na coffee" -> "Coffee dao" is let through and an answer that drops something else is not. `asks`: the AI ends in a question mark.
     */
    /** Stands before a text in which the new word took the old one's place: the AI's answer has to be exactly that. */
    static final String PLACE = "\u0001";
    private static final Set<String> HERSELF = set("ami amra i we");
    static List<String> options(String said, boolean asks) {
        List<String> out = new ArrayList<>();
        if (!maybe(said)) return out;
        List<Tok> t = read(said);
        int marksSeen = 0;
        for (int i = 0; i < t.size() && marksSeen < 4; i++) {
            Mark m = markAt(t, i, -1);
            if (m == null) continue;
            if (i == 0) { i = m.to - 1; continue; }
            int y = m.to, a = start(t, m.from);
            i = m.to - 1;
            if (y >= t.size() || a >= m.from) continue;
            marksSeen++;
            if (SAY.contains(t.get(m.from - 1).w) || m.from - 2 >= a && SAY.contains(t.get(m.from - 2).w) && SMALL.contains(t.get(m.from - 1).w)) continue;
            if (m.afterVerb && (m.sorry > 0 || m.nos < 1 && !m.sure)) continue;
            int end = stop(t, y);
            boolean strong = m.strong() && !m.afterVerb || m.sure, twice = m.afterVerb && m.nos >= 1, one = !strong && !twice && !m.na && !m.mane && (m.nos == 0 || !has(t, y, end, NO) && !has(t, a, end, YES));
            // one "na" may be "or": only when she speaks of herself or gives an order, and the AI sees no question
            if (m.oneNa() && !twice && (asks || has(t, a, end, YOU) || has(t, a, end, SETTLE) || has(t, a, end, ASKS) || !has(t, a, end, HERSELF) && !has(t, y, end, ORDER))) continue;
            if (has(t, y, end, ALSO)) continue;
            if (!strong && kindOfWord(t.get(y).w) == NUM) { boolean list = false; for (int k = a + 1; k < m.from; k++) list |= number(t.get(k).w) >= 0 && t.get(k - 1).w.matches(LISTED); if (list) continue; }       // "no 45 no 46 and no 47"
            if (!strong && !twice && m.sorry == 0 && t.get(a).w.matches("is|are|was|were|did|do|does|has|have|will|can|could|should|would")) continue;
            int ny = y;
            while (ny < end && LEAD.contains(t.get(ny).w) && slot(t, ny, end) == null) ny++;
            Slot nf = slot(t, ny, end);
            if (nf != null && nf.to < end && (SUBJECT.contains(t.get(nf.to).w) || m.nos + m.sorry == 0 && !m.sure && !m.mane)) continue;                    // "sorry on Tuesday I have a meeting", "40 actually 35 joined"
            boolean no2 = negated(t, y, end, null), no0 = negated(t, a, m.from, null);
            for (int c = m.from - 1; c >= Math.max(a, m.from - 8); c--) {
                if (no0 && !(no2 && !negated(t, a, c, null))) continue;                                              // a "not" of hers never goes, and never comes to stand before the new word
                boolean noun = one && m.from - c <= 2 && !SUBJECT.contains(t.get(y).w) && !SMALL.contains(t.get(c).w) && !has(t, y, Math.min(end, y + 2), FINITE) && kindOfWord(t.get(c).w) == 0;       // "book the cab sorry hotel for Friday"
                if (!strong && !noun && !level(t, c, y)) continue;
                if (loses(t, c, m.from, y, end)) continue;
                if (has(t, c, m.from, FINITE) && !shared(t, c, m.from, y, end)) continue;                               // a sentence of its own: "the vendor is angry sorry sorry I will call him"
                out.add(write(join(sub(t, 0, c), sub(t, y, t.size()))));
            }
            // "coffee order koro na na cha": the new word goes to the place of the old one
            if (end - y <= 3 && (strong || twice) && !no0) for (int c = m.from - 2; c >= Math.max(a, m.from - 6); c--) for (int len = 1; len <= 2 && c + len < m.from; len++) {
                if (has(t, c, c + len, set("not never")) || SMALL.contains(t.get(c).w) && len == 1) continue;
                out.add(PLACE + write(join(join(join(sub(t, 0, c), sub(t, y, end)), sub(t, c + len, m.from)), sub(t, end, t.size()))));
            }
        }
        return out;
    }

    private static boolean shared(List<Tok> t, int a, int b, int y, int e) { for (int i = a; i < b; i++) if (!SMALL.contains(t.get(i).w) && !AFTER.contains(t.get(i).w)) for (int k = y; k < e; k++) if (t.get(k).w.equals(t.get(i).w)) return true; return false; }

    /** Both stretches begin alike: the same kind of day / number, or the same word. */
    private static boolean level(List<Tok> t, int c, int y) {
        int k = kindOfWord(t.get(c).w);
        return t.get(c).w.equals(t.get(y).w) || k > 0 && k == kindOfWord(t.get(y).w);
    }
}
