package com.tara.bolchi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks what the AI made of a spoken sentence before it goes into her text (Tara, 30 Dec: whole mixed sentences are corrected too, and her Bengali words stay as she said them).
 *
 * The AI's answer is laid beside what was said, word by word. Punctuation and capitals come from the AI. A changed stretch of words is taken only when it is a correction of ENGLISH:
 * another form of the same word (go / went, employee / employees), a small grammar word of the same kind (a / the, is / does, in / at), the right spelling of a word written by sound, or words
 * taken out because she corrected or repeated herself. In every other stretch what she said is put back: a Bengali / Hindi word is never changed, translated, dropped or added; numbers, signs,
 * names, persons (you / I, him / her), "not", "must / may", "on / off" stay hers. So an AI that answers, translates or rewrites can do little harm. Pure Java (needs Words), tested on a PC.
 */
final class SpeechGuard {
    private SpeechGuard() { }

    static final class Result {
        String text = "";        // what is written
        int taken;               // changed stretches taken from the AI
        int kept;                // changed stretches refused: her own words stand there
        boolean junk;            // the answer had next to nothing to do with what was said
        final List<String> back = new ArrayList<>();     // "what the AI wrote < what she said", for the tests
    }

    private static Set<String> set(String s) { return new HashSet<>(Arrays.asList(s.split(" "))); }

    // ----- kinds of small words: one may stand in for another of the same kind -----
    private static final Set<String> ART = set("a an the");
    private static final Set<String> AUX = set("is am are was were be been being do does did have has had having");
    private static final Set<String> PREP = set("to of in at for with by from about into as on since during");
    private static final Set<String> MODAL = set("will would shall should can could may might must");
    private static final String[] PERSONS = {"i me my mine myself", "we us our ours ourselves", "you your yours yourself u ur", "he him his himself", "she her hers herself", "it its itself", "they them their theirs themselves"};
    /** Words that are often mixed up in spoken English and mean the same there. Both ways. */
    private static final String[] PAIRS = {"much many", "some any", "what that", "which that", "who that", "then than", "before ago", "do make", "did made", "done made", "will would", "can could", "shall should", "shall will", "may might",
            "today this", "yesterday last", "few little", "there their", "your you're", "complaint complain", "complaint complained", "advice advise", "good well", "elder older", "eldest oldest", "every all", "loose lose", "affect effect"};
    private static final Set<String> NEG = set("not no never none nothing nobody nor without na nai nei noy nahi nahin mat cannot");
    private static final Set<String> FILL = set("um umm uhm uh uhh erm");
    /** English words that are just as often Bengali / Hindi ones in English letters ("take" = him, "or" = his, "to", "are" = and). */
    private static final Set<String> BOTH = set("to take are or she same main more made bar jam mane pore bole hole kore age par din dao sob kan dam nam mon gun rag dal man tar tore jan jar ban bon bone "
            + "pan pale some tale toke tome theke kane mama papa dada didi baba kaka ta ti te o e ei je ki ke na ne se tui tumi ami gale chile bhai kal aj aaj ar er dekhi dine "
            + "sathe pathe hate mathe ghar char bari gari ho hum tum tha thi mere jab tab ab kab sab bhi pal pas hai lo la gelo shob besh bhul chup ore kobe koto pete dik diye");
    /** A stretch with these is spoken English, not English words inside Bengali. */
    private static final Set<String> CLAUSE = set("i you he we they it is am was were the will would can could should have has had does did please this that my your his our their for with from of and but not because when what if very already still last next every all why how where who everybody everyone nobody someone they're we're "
            + "don't didn't doesn't isn't can't i'm it's he's a an in at");

    private static final class Tok { String raw, w; boolean bn, sign; }

    private static final String MARKS = ".,!?;:\u0964\u2026";
    private static boolean isMark(char c) { return MARKS.indexOf(c) >= 0; }

    private static boolean letter(char c) {
        int ty = Character.getType(c);
        return Character.isLetterOrDigit(c) || ty == Character.NON_SPACING_MARK || ty == Character.COMBINING_SPACING_MARK;
    }

    /** From the first to the last letter or digit. */
    private static int[] core(String s) {
        int a = 0, b = s.length();
        while (a < b && !letter(s.charAt(a))) a++;
        while (b > a && !letter(s.charAt(b - 1))) b--;
        return new int[]{a, b};
    }

    /** The answer without the wrapping some AIs add: quotes, stars, a line of dashes, line breaks. */
    private static String unwrap(String ai) {
        String t = ai.replace('\u2019', '\'').replace('\u2018', '\'').replaceAll("[*`_]{1,3}(?=\\S)|(?<=\\S)[*`_]{1,3}", "").replaceAll("\\s*[\u2014\u2013]\\s*", " ").replaceAll("[\"\u201C\u201D]", "").replaceAll("\\s+", " ").trim();
        return t;
    }

    private static List<Tok> cut(String s, boolean said) {
        List<Tok> out = new ArrayList<>();
        for (String r : s.trim().split("\\s+")) {
            if (r.isEmpty()) continue;
            int[] c = core(r);
            Tok k = new Tok();
            k.raw = r;
            k.w = r.substring(c[0], c[1]).toLowerCase(Locale.ROOT).replace('\u2019', '\'');
            if (k.w.indexOf(',') > 0 && k.w.matches("\\d{1,3}(,\\d{2,3})+")) k.w = k.w.replace(",", "");                 // 54,000 is 54000
            if (k.w.isEmpty()) {
                boolean marks = true;
                for (int i = 0; i < r.length(); i++) if (!isMark(r.charAt(i))) marks = false;
                if (marks) { if (!out.isEmpty()) out.get(out.size() - 1).raw += r; continue; }      // a mark standing alone belongs to the word before
                k.sign = true;                                                                          // "5 + 3", "rice & dal"
                k.w = r;
            }
            if (FILL.contains(k.w)) {                                                                   // "um" is never written; a mark on it stays
                String m = endMarks(r);
                if (!out.isEmpty() && !m.isEmpty() && endMarks(out.get(out.size() - 1).raw).isEmpty()) out.get(out.size() - 1).raw += m;
                continue;
            }
            out.add(k);
        }
        // first the plain cases, then the words that are Bengali only in Bengali company
        int n = out.size();
        boolean any = false;
        for (Tok k : out) { k.bn = !k.sign && surelyBengali(k.w); any |= k.bn; }
        if (!any) return out;
        boolean[] near = new boolean[n];
        for (int a = 0; a < n; ) {
            if (out.get(a).bn) { a++; continue; }
            int b = a, marks = 0;
            while (b < n && !out.get(b).bn) { if (CLAUSE.contains(out.get(b).w)) marks++; b++; }
            boolean clause = marks >= 2 || marks == 1 && b - a >= 3;
            for (int i = a; i < b; i++) near[i] = BOTH.contains(out.get(i).w) && (!clause || (i == a && a > 0 || i == b - 1 && b < n) && !out.get(i).w.equals("she"));
            a = b;
        }
        for (int i = 0; i < n; i++) if (near[i]) out.get(i).bn = true;
        return out;
    }

    /** A Bengali / Hindi word (in its own letters or in English letters), whatever stands beside it. */
    static boolean surelyBengali(String w) {
        if (script(w)) return true;
        if (w.equals("ache")) return true;                           // "is there": far more often than the pain
        if (w.matches("he|the|me|so|her|has|do|hi")) return false;
        if (w.equals("aai")) return false;                           // "I", written by sound
        if (w.indexOf('\'') >= 0 || hasDigit(w)) return false;
        if (Words.inDictionary(w) && !SentenceFix.desiExtra(w)) return !BOTH.contains(w) && Words.inBanglish(w) && !Words.common(w);
        if (w.equals("she")) return false;
        return SentenceFix.desiExtra(w) || Words.isDesi(w) || Words.inBanglish(w);
    }

    private static boolean script(String w) { for (int i = 0; i < w.length(); i++) if (w.charAt(i) >= '\u0900' && w.charAt(i) <= '\u0DFF') return true; return false; }
    private static boolean hasDigit(String w) { for (int i = 0; i < w.length(); i++) if (Character.isDigit(w.charAt(i))) return true; return false; }

    // ----- one English word in two forms -----
    private static final String[] IRREGULAR = {"have has had having", "go goes went gone going goed", "buy buys bought buying", "bring brings brought bringing brang", "think thinks thought thinking", "teach teaches taught teaching",
            "catch catches caught catching", "see sees saw seen seeing", "eat eats ate eaten eating", "say says said saying", "tell tells told telling", "sell sells sold selling", "leave leaves left leaving",
            "feel feels felt feeling", "keep keeps kept keeping", "sleep sleeps slept sleeping", "meet meets met meeting", "lose loses lost losing", "pay pays paid paying", "hear hears heard hearing",
            "stand stands stood standing", "understand understands understood understanding", "write writes wrote written writing", "speak speaks spoke spoken speaking", "break breaks broke broken breaking",
            "choose chooses chose chosen choosing", "drive drives drove driven driving", "fly flies flew flown flying", "know knows knew known knowing", "grow grows grew grown growing", "throw throws threw thrown throwing",
            "come comes came coming", "become becomes became becoming", "run runs ran running", "begin begins began begun beginning", "sit sits sat sitting", "find finds found finding", "hold holds held holding",
            "send sends sent sending", "spend spends spent spending", "build builds built building", "lend lends lent lending", "fall falls fell fallen falling", "wear wears wore worn wearing", "win wins won winning",
            "make makes made making", "take takes took taken taking", "get gets got gotten getting", "give gives gave given giving", "forget forgets forgot forgotten forgetting", "show shows showed shown showing",
            "lead leads led leading", "mean means meant meaning", "deal deals dealt dealing", "draw draws drew drawn drawing", "rise rises rose risen rising", "drink drinks drank drunk drinking", "wake wakes woke woken waking",
            "hang hangs hung hanging", "fight fights fought fighting", "sing sings sang sung singing", "swim swims swam swum swimming", "steal steals stole stolen stealing", "seek seeks sought seeking", "do does did done doing", "lie lies lay lying lied", "die dies died dying",
            "let lets", "put puts putting", "cut cuts cutting", "set sets setting", "read reads reading", "quit quits quitting", "bear bore born", "shake shook shaken", "ride rode ridden riding", "hide hid hidden hiding", "bite bit bitten",
            "good better best", "bad worse worst", "child children childrens", "man men", "woman women", "person people persons peoples", "foot feet", "tooth teeth", "life lives", "wife wives", "this these", "that those", "leaf leaves", "far farther further"};
    private static final Set<String> ADJ = set("late early easy happy big small old young fast slow high low cheap costly hard long short near new busy few great nice large strong weak heavy light simple safe clean clear close tall wide deep hot cold warm smart quick lazy angry healthy");

    /** The plain words this one can be a form of. */
    private static Set<String> bases(String w0) {
        Set<String> b = new HashSet<>();
        String w = w0.endsWith("'s") ? w0.substring(0, w0.length() - 2) : w0;
        b.add(w);
        for (String f : IRREGULAR) if ((" " + f + " ").contains(" " + w + " ")) b.add(f.substring(0, f.indexOf(' ')));
        add(b, w, "s", ""); add(b, w, "es", ""); add(b, w, "ies", "y"); add(b, w, "ed", ""); add(b, w, "ed", "e"); add(b, w, "ied", "y"); add(b, w, "ing", ""); add(b, w, "ing", "e");
        add(b, w, "ings", ""); add(b, w, "ings", "e");
        for (String e : new String[]{"ed", "ing"}) if (w.endsWith(e) && w.length() > e.length() + 3) {
            String s = w.substring(0, w.length() - e.length());
            if (s.charAt(s.length() - 1) == s.charAt(s.length() - 2)) { String o = s.substring(0, s.length() - 1); if (Words.inDictionary(o)) b.add(o); }       // stopped
        }
        for (String e : new String[]{"er", "est"}) if (w.endsWith(e)) {
            String s = w.substring(0, w.length() - e.length());
            for (String o : new String[]{s, s + "e", s.endsWith("i") ? s.substring(0, s.length() - 1) + "y" : s, s.length() > 2 ? s.substring(0, s.length() - 1) : s}) if (ADJ.contains(o)) b.add(o);
        }
        if (w.endsWith("ly") && w.length() > 5) { String o = w.substring(0, w.length() - 2); if (Words.inDictionary(o) && !o.equals("hard") && !o.equals("late") && !o.equals("near") && !o.equals("short")) b.add(o); }
        return b;
    }

    private static void add(Set<String> b, String w, String end, String put) {
        if (!w.endsWith(end) || w.length() - end.length() < 2) return;
        String s = w.substring(0, w.length() - end.length()) + put;
        if (s.length() >= 3 && Words.inDictionary(s)) {
            b.add(s);
            for (String f : IRREGULAR) if ((" " + f + " ").contains(" " + s + " ")) b.add(f.substring(0, f.indexOf(' ')));         // "choosed" -> choose, like "chose"
        }
    }

    static boolean sameWord(String a, String b) {
        if (a.equals(b)) return true;
        if (a.length() < 2 || b.length() < 2) return false;
        Set<String> x = bases(a);
        x.retainAll(bases(b));
        return !x.isEmpty();
    }

    /** How a word sounds, roughly: "apdeting" and "updating", "ophis" and "office", "miting" and "meeting" are alike. */
    private static String sound(String w) {
        String s = w.replaceAll("[^a-z]", "").replace("ph", "f").replace("ck", "k").replace("tion", "sn").replace("sion", "sn").replace("shan", "sn").replace("sch", "s").replace("sh", "s").replaceAll("c(?=[eiy])", "s")
                .replace("ch", "s").replace('c', 'k').replace('q', 'k').replace("x", "ks").replace('z', 's').replace("bh", "v").replace('w', 'v').replace("gh", "g").replace("j", "g").replace("th", "t").replace("dh", "d");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean vowel = "aeiouyh".indexOf(c) >= 0;
            if (vowel) { if (i == 0) b.append('a'); continue; }
            if (b.length() == 0 || b.charAt(b.length() - 1) != c) b.append(c);
        }
        return b.toString();
    }

    private static final Set<String> SHORT_SOUND = set("aai=i ai=i em=am yor=your phrom=from hij=his haj=has woj=was iz=is ij=is dis=this dat=that wit=with mai=my hev=have");

    /** A word that is no English word, and the English word it was meant to be. */
    private static boolean spelling(String said, String out) {
        if (SHORT_SOUND.contains(said + "=" + out)) return true;
        if (said.length() < 3 || out.length() < 2 || Words.inDictionary(said) || !Words.inDictionary(out) || hasDigit(said)) return false;
        String a = sound(said), b = sound(out);
        return a.length() >= 2 && a.equals(b) || a.length() >= 4 && b.length() >= 4 && near(a, b) || Words.knownSlip(said) && out.equalsIgnoreCase(Words.fix(said, false));
    }

    /** An English word that still stood in Bengali / Hindi letters, now in English letters. */
    private static boolean scriptEnglish(String said, String out) {
        if (SpokenEnglish.isBengali(said) || !Words.inDictionary(out)) return false;
        String l = HindiTranslit.toHinglish(Translit.toBanglish(said)).toLowerCase(Locale.ROOT).trim();
        return l.equals(out) || !surelyBengali(l) && spelling(l, out);
    }

    private static boolean near(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return false;
        int i = 0, j = a.length(), k = b.length();
        while (i < j && i < k && a.charAt(i) == b.charAt(i)) i++;
        while (j > i && k > i && a.charAt(j - 1) == b.charAt(k - 1)) { j--; k--; }
        return j - i <= 1 && k - i <= 1;
    }

    // ----- what she took back herself -----
    private static final Set<String> DAY = set("kal porshu aj aaj monday tuesday wednesday thursday friday saturday sunday today tomorrow yesterday sombar mongolbar budhbar brihospotibar shukrobar shonibar robibar morning evening afternoon night");
    private static final Set<String> NUMBER = set("one two three four five six seven eight nine ten eleven twelve fifteen twenty thirty forty fifty hundred thousand ek dui tin char pach panch choy chhoy sat aat noy dosh");
    private static final Set<String> ALONE = set("ami tumi apni amra tomra ora era se eta ota ei oi main hum tum aap yeh woh");

    private static int markerAt(List<Tok> s, int a, int b, int[] len) {
        String[][] strong = {{"no", "sorry"}, {"no", "no"}, {"na", "na"}, {"no", "wait"}, {"i", "mean"}, {"scratch", "that"}, {"\u09A8\u09BE", "\u09A8\u09BE"}};
        for (int i = a; i < b; i++) for (String[] m : strong) if (i + 1 < b && s.get(i).w.equals(m[0]) && s.get(i + 1).w.equals(m[1])) { len[0] = 2; return i; }
        for (int i = a; i < b; i++) if (s.get(i).w.equals("sorry") || s.get(i).w.equals("\u09B8\u09B0\u09BF")) { len[0] = 1; return i; }
        return -1;
    }

    /** She corrected herself or stammered: words [a, b) of what she said may go. */
    private static boolean dropped(List<Tok> s, int a, int b) {
        if (a >= b) return false;
        int[] len = new int[1];
        int m = markerAt(s, a, b, len);
        if (m > a && b < s.size() && b - a <= 9) {
            int e = m + len[0];
            if (e < b && s.get(e).w.equals("sorry")) e++;
            boolean clean = true, again = false;
            for (int i = e; i < b; i++) if (!s.get(i).w.matches("i|mean|that|is")) clean = false;                 // nothing said after "sorry" goes
            for (int i = a; i < m; i++) for (int k = e; k < Math.min(s.size(), e + 6); k++) if (s.get(i).w.equals(s.get(k).w) && s.get(i).w.length() > 1) again = true;       // she started the phrase again
            String l = s.get(m - 1).w, f = s.get(b).w;
            boolean kind = DAY.contains(l) && DAY.contains(f) || (NUMBER.contains(l) || hasDigit(l)) && (NUMBER.contains(f) || hasDigit(f));
            boolean neg = negs(s, a, m) > 0;
            int n1 = 0, n2 = 0;                                                                                    // "1 lakh 40 thousand no no 50 thousand" is not 50 thousand
            for (int i = a; i < m; i++) if (hasDigit(s.get(i).w)) n1++;
            for (int i = b; i < Math.min(s.size(), b + 8); i++) if (hasDigit(s.get(i).w)) n2++;
            if (n1 > n2) return false;
            if (neg && negs(s, b, Math.min(s.size(), b + 8)) == 0) return false;                                  // "Rahul will not come sorry Priya will come": two facts
            for (int i = b; i < Math.min(s.size(), b + 8); i++) if (s.get(i).w.matches("also|too|teo|keo")) return false;       // "... sorry Tuesday closed too"
            if (clean && (again || kind && !neg || len[0] == 2 && m - a <= 2 && !neg)) return true;
        }
        for (int i = a; i < b; i++) {
            String w = s.get(i).w;
            boolean twice = false;
            for (int n = 1; n <= b - a && !twice; n++) {
                boolean may = n > 1 || !s.get(i).bn || ALONE.contains(w);
                if (i + n < s.size() && may && s.get(i + n).w.equals(w)) twice = same(s, i, n);
                if (!twice && i - n >= 0 && may && s.get(i - n).w.equals(w)) twice = same(s, i - n, n);
            }
            boolean broken = !s.get(i).bn && w.length() <= 3 && i + 1 < s.size() && s.get(i + 1).w.length() > w.length() && s.get(i + 1).w.startsWith(w) && !Words.common(w);
            if (!twice && !broken) return false;
        }
        return true;
    }

    /** True when some group of n words that holds position p stands twice in a row. */
    private static boolean same(List<Tok> s, int p, int n) {
        for (int st = Math.max(0, p - n + 1); st <= p; st++) {
            boolean ok = st + 2 * n <= s.size();
            for (int k = 0; k < n && ok; k++) ok = s.get(st + k).w.equals(s.get(st + n + k).w);
            if (ok) return true;
        }
        return false;
    }

    // ----- is a changed stretch a correction of English? -----
    private static boolean neg(String w) { return NEG.contains(w) || w.endsWith("n't") || w.matches("(do|does|did|is|are|was|were|ca|wo|would|could|should|have|has|had)nt"); }
    private static int negs(List<Tok> l, int a, int b) { int n = 0; for (int i = a; i < b; i++) if (neg(l.get(i).w)) n++; return n; }

    /** One word, short forms written out: "don't" = do not, "i'll" = i will. */
    private static final class Unit { final String w; final boolean bn; boolean used; int tok; Unit(String w, boolean bn) { this.w = w; this.bn = bn; } }

    private static List<Unit> units(List<Tok> l, int a, int b) {
        List<Unit> u = new ArrayList<>();
        for (int i = a; i < b; i++) {
            int from = u.size();
            split(l.get(i), u);
            for (int k = from; k < u.size(); k++) u.get(k).tok = i;
        }
        return u;
    }

    private static void split(Tok t, List<Unit> u) {
        String w = t.w;
        if (t.bn || t.sign) { u.add(new Unit(w, true)); return; }
        if (w.equals("cannot") || w.equals("can't") || w.equals("cant")) { u.add(new Unit("can", false)); u.add(new Unit("not", false)); return; }
        if (w.equals("won't") || w.equals("wont")) { u.add(new Unit("will", false)); u.add(new Unit("not", false)); return; }
        if (neg(w) && (w.endsWith("n't") || w.endsWith("nt")) && w.length() > 3) { u.add(new Unit(w.replaceAll("n'?t$", ""), false)); u.add(new Unit("not", false)); return; }
        int q = w.indexOf('\'');
        if (q > 0) {
            String e = w.substring(q + 1), full = e.equals("m") ? "am" : e.equals("re") ? "are" : e.equals("ll") ? "will" : e.equals("ve") ? "have" : e.equals("d") ? "would"
                    : e.equals("s") && w.matches("(he|she|it|that|there|what|who|where|how|let)'s") ? "is" : null;
            if (full != null) { u.add(new Unit(w.substring(0, q), false)); u.add(new Unit(full, false)); return; }
        }
        if (w.equals("im")) { u.add(new Unit("i", false)); u.add(new Unit("am", false)); return; }
        u.add(new Unit(w, false));
    }

    private static int person(String w) { for (int i = 0; i < PERSONS.length; i++) if ((" " + PERSONS[i] + " ").contains(" " + w + " ")) return i; return -1; }
    private static boolean pair(String a, String b) { for (String p : PAIRS) if (p.equals(a + " " + b) || p.equals(b + " " + a)) return true; return false; }

    private static boolean swap(String a, String b) {
        if (ART.contains(a) && ART.contains(b) || AUX.contains(a) && AUX.contains(b)) return true;
        if (PREP.contains(a) && PREP.contains(b)) return !(a.equals("from") && b.equals("to") || a.equals("to") && b.equals("from") || a.equals("for") && b.equals("from"));
        int p = person(a);
        return p >= 0 && p == person(b) || pair(a, b);
    }

    private static String glue(List<Tok> l, int a, int b) { StringBuilder s = new StringBuilder(); for (int i = a; i < b; i++) s.append(l.get(i).w.replaceAll("['\\-:]", "")); return s.toString(); }

    /** Only letters, digits and what belongs inside a word: a currency sign, a star or an emoji of the AI does not come in. */
    private static boolean plain(Tok t) {
        int[] c = core(t.raw);
        for (int i = 0; i < c[0]; i++) return false;
        for (int i = c[0]; i < c[1]; i++) { char x = t.raw.charAt(i); if (!letter(x) && "'\u2019-:.".indexOf(x) < 0) return false; }
        for (int i = c[1]; i < t.raw.length(); i++) if (!(t.raw.charAt(i) == '\'' && i == c[1] && i > 0 && t.raw.charAt(i - 1) == 's') && !isMark(t.raw.charAt(i))) return false;
        return true;
    }

    /** An English grammar word may be put in at j only inside spoken English: "ami office jabo" gets no "will". */
    private static boolean inEnglish(List<Tok> o, int j, List<Tok> s) {
        boolean any = false;
        for (Tok t : s) any |= t.bn;
        if (!any) return true;
        int a = j, b = j;
        while (a > 0 && !o.get(a - 1).bn && !closes(o.get(a - 1).raw)) a--;
        while (b < o.size() - 1 && !o.get(b + 1).bn && !closes(o.get(b).raw)) b++;
        int marks = 0, len = 0;
        for (int i = a; i <= b; i++) {
            if (i == j) continue;
            boolean hers = false;
            for (Tok t : s) hers |= !t.bn && (t.w.equals(o.get(i).w) || AUX.contains(t.w) && sameWord(t.w, o.get(i).w));
            if (hers) { len++; if (CLAUSE.contains(o.get(i).w)) marks++; }
        }
        return marks >= 1 && len >= 3 || marks >= 2 || len >= 4;
    }

    /** May the stretch [a1, a2) of what she said become [b1, b2) of the answer? */
    private static boolean fine(List<Tok> s, int a1, int a2, List<Tok> o, int b1, int b2) {
        for (int j = b1; j < b2; j++) if (!plain(o.get(j))) return false;
        boolean bnA = false;
        for (int i = a1; i < a2; i++) bnA |= s.get(i).bn;
        if (a2 - a1 == 2 && s.get(a1).w.equals("o") && s.get(a1 + 1).w.equals("clock") && glue(o, b1, b2).equals("oclock")) return true;
        if (a1 < a2 && b1 < b2 && !bnA && glue(s, a1, a2).equals(glue(o, b1, b2))) return true;             // only spaces, hyphens, apostrophes
        boolean drop = dropped(s, a1, a2);
        if (drop && b1 == b2) return true;
        // the AI's "are" / "to" / "or" is the English word where it replaces an English one, or stands in spoken English
        for (int j = b1; j < b2; j++) { Tok t = o.get(j); if (t.bn && !surelyBengali(t.w) && (a1 < a2 && !bnA || inEnglish(o, j, s))) t.bn = false; }
        List<Unit> A = units(s, a1, a2), B = units(o, b1, b2);
        for (int pass = 0; pass < 3; pass++) for (Unit y : B) for (Unit x : A) {
            if (y.used || x.used) continue;
            boolean ok = x.w.equals(y.w);
            if (!ok && pass > 0 && !x.bn && !y.bn && !hasDigit(x.w) && !hasDigit(y.w)) ok = pass == 1 ? sameWord(x.w, y.w) || spelling(x.w, y.w) : swap(x.w, y.w);
            if (!ok && pass == 1 && x.bn && !y.bn && script(x.w)) ok = scriptEnglish(x.w, y.w);
            if (ok) x.used = y.used = true;
        }
        boolean fromA = false, toA = false, fromB = false, toB = false;                                      // "from him" is not "to him"
        for (Unit x : A) if (!x.used) { fromA |= x.w.equals("from"); toA |= x.w.equals("to"); }
        for (Unit y : B) if (!y.used) { fromB |= y.w.equals("from"); toB |= y.w.equals("to"); }
        if (fromA && toB || toA && fromB) return false;
        boolean auxOrVerb = false, modalA = false, modalB = false;
        for (Unit x : A) { if (AUX.contains(x.w) || !x.used) auxOrVerb = true; modalA |= MODAL.contains(x.w); }
        for (Unit y : B) modalB |= MODAL.contains(y.w);
        for (int k = 0; k < B.size(); k++) {
            Unit y = B.get(k);
            if (y.used) continue;
            if (y.bn && !(ART.contains(y.w) || y.w.equals("to")) || hasDigit(y.w) || neg(y.w)) return false;
            String next = k + 1 < B.size() ? B.get(k + 1).w : b2 < o.size() ? o.get(b2).w : "";
            boolean ok = ART.contains(y.w) || AUX.contains(y.w) || PREP.contains(y.w) || y.w.equals("it") || y.w.equals("there") || y.w.equals("that") || y.w.equals("and") && b2 < o.size() || y.w.equals("up") && b1 > 0 && o.get(b1 - 1).w.startsWith("pick")
                    || y.w.equals("i") && (next.equals("am") || next.equals("have")) || MODAL.contains(y.w) && !modalA && !auxOrVerb && !y.w.equals("must");
            if (!ok) return false;
        }
        for (int j = b1; j < b2; j++) {                                                                      // a word put in where she spoke Bengali
            boolean hers = false;
            for (Unit y : B) hers |= y.tok == j && y.used;
            if (!hers && !inEnglish(o, j, s)) return false;
        }
        if (drop) return true;
        for (int k = 0; k < A.size(); k++) {
            Unit x = A.get(k);
            if (x.used) continue;
            if (x.bn || neg(x.w) || hasDigit(x.w)) return false;
            String next = k + 1 < A.size() ? A.get(k + 1).w : a2 < s.size() ? s.get(a2).w : "";
            boolean ok = ART.contains(x.w) || AUX.contains(x.w) || PREP.contains(x.w) || x.w.equals("that") || x.w.equals("able") && modalA && modalB || (x.w.equals("can") || x.w.equals("could")) && next.equals("not") && a2 < s.size() && s.get(a2).w.equals("able") || x.w.equals("back")
                    || x.w.equals("more") && next.matches(".*er|better|worse|prefer.*") || x.w.equals("much") && ADJ.contains(next) || x.w.equals("very") && next.equals("much") || MODAL.contains(x.w) && modalB
                    || (x.w.equals("he") || x.w.equals("she") || x.w.equals("they")) && k == 0 && a1 > 0 && !s.get(a1 - 1).bn && AUX.contains(next);         // "the manager he is"
            if (!ok) return false;
        }
        return true;
    }

    // ----- putting the text together -----
    private static String endMarks(String raw) { int i = raw.length(); while (i > 0 && isMark(raw.charAt(i - 1))) i--; return raw.substring(i); }
    private static String noEndMarks(String raw) { return raw.substring(0, raw.length() - endMarks(raw).length()); }
    private static boolean closes(String raw) { String m = endMarks(raw); return m.indexOf('.') >= 0 || m.indexOf('?') >= 0 || m.indexOf('!') >= 0 || m.indexOf('\u0964') >= 0; }

    private static final class Span { int a, i, b, j; boolean ok; Span(int a, int i, int b, int j) { this.a = a; this.i = i; this.b = b; this.j = j; } }

    /**
     * `said` = what was written while she spoke, `ai` = the AI's version of it.
     * She changed her mind while speaking ("cha dao na na coffee"): the AI's answer may also be the text with only the final choice. It is laid beside every text that taking the final one could give, and the one it
     * fits better than her full words counts.
     */
    static Result check(String said, String ai) {
        Result r = lay(said, ai);
        if (r.junk && said == null || r.kept == 0 && !r.junk || ai == null || said == null) return r;
        for (String o : FinalChoice.options(said, ai.trim().endsWith("?"))) {
            boolean place = o.startsWith(FinalChoice.PLACE);
            Result x = lay(place ? o.substring(1) : o, ai);
            if (x.junk || x.text.isEmpty() || place && x.kept > 0 || !(x.kept < r.kept || r.junk && x.kept == 0)) continue;
            x.taken++;
            r = x;
            if (r.kept == 0) break;
        }
        return r;
    }

    private static Result lay(String said, String ai) {
        Result r = new Result();
        r.text = said == null ? "" : said.trim();
        List<Tok> s = cut(said == null ? "" : said, true), o = cut(ai == null ? "" : unwrap(ai), false);
        int n = s.size(), m = o.size();
        if (n == 0 || m == 0 || (long) n * m > 400000L) { r.junk = n > 0; return r; }
        // the same word is judged Bengali or English as it stood in what she said
        int[][] L = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) for (int j = m - 1; j >= 0; j--)
            L[i][j] = s.get(i).w.equals(o.get(j).w) ? L[i + 1][j + 1] + 1 : Math.max(L[i + 1][j], L[i][j + 1]);
        List<Span> spans = new ArrayList<>();
        for (int i = 0, j = 0; i < n || j < m; ) {
            if (i < n && j < m && s.get(i).w.equals(o.get(j).w)) { o.get(j).bn = s.get(i).bn; i++; j++; continue; }
            int a = i, b = j;
            while ((i < n || j < m) && !(i < n && j < m && s.get(i).w.equals(o.get(j).w))) { if (j >= m || i < n && L[i + 1][j] >= L[i][j + 1]) i++; else j++; }
            spans.add(new Span(a, i, b, j));
        }
        for (Span x : spans) x.ok = fine(s, x.a, x.i, o, x.b, x.j);
        // an English word moved to another place ("why you are" -> "why are you") is one change: both ends of it or neither
        for (Span x : spans) for (Span y : spans) if (x != y && !(x.ok && y.ok) && x.a <= y.a && y.a - x.i <= 6 && moved(s, o, x, y)) x.ok = y.ok = true;
        for (boolean again = true; again; ) {
            again = false;
            for (Span x : spans) for (Span y : spans) {
                if (x == y || x.ok == y.ok || Math.max(x.a, y.a) - Math.min(x.i, y.i) > 8) continue;
                Span yes = x.ok ? x : y, no = x.ok ? y : x;
                if (shares(s, no.a, no.i, o, yes.b, yes.j) || shares(s, yes.a, yes.i, o, no.b, no.j)) { yes.ok = false; again = true; }
            }
        }
        List<String> out = new ArrayList<>();
        boolean asked = false;                 // a question the AI made out of something else was refused
        int i = 0, j = 0, lost = 0, sp = 0;
        while (i < n || j < m) {
            if (sp >= spans.size() || spans.get(sp).a != i || spans.get(sp).b != j) { out.add(keep(s.get(i), o, j, out)); i++; j++; continue; }
            Span x = spans.get(sp++);
            i = x.i;
            j = x.j;
            if (x.ok) {
                r.taken++;
                for (int k = x.b; k < x.j; k++) out.add(k == x.b ? keep(null, o, k, out) : o.get(k).raw);
                if (x.b == x.j && x.i == n && !out.isEmpty() && endMarks(out.get(out.size() - 1)).isEmpty()) out.set(out.size() - 1, out.get(out.size() - 1) + endMarks(s.get(n - 1).raw));
                continue;
            }
            r.kept++;
            lost += x.i - x.a;
            r.back.add(join(o, x.b, x.j) + " < " + join(s, x.a, x.i));
            for (int k = x.b; k < x.j; k++) if (o.get(k).w.matches("could|would|can|will|do|did|may")) asked = true;
            String mk = x.b < x.j ? endMarks(o.get(x.j - 1).raw) : "";
            if (x.a == x.i) {                                         // the AI put words in: only its marks stay
                if (!out.isEmpty() && !mk.isEmpty() && endMarks(out.get(out.size() - 1)).isEmpty()) out.set(out.size() - 1, out.get(out.size() - 1) + mk);
                continue;
            }
            if (x.b == x.j && !out.isEmpty() && (closes(out.get(out.size() - 1)) || out.get(out.size() - 1).endsWith(",") && x.i - x.a == 1 && neg(s.get(x.a).w))) {      // it left words out and closed the sentence before them: the mark moves behind them
                String last = out.get(out.size() - 1);
                mk = endMarks(last);
                out.set(out.size() - 1, noEndMarks(last));
            }
            boolean begins = out.isEmpty() || closes(out.get(out.size() - 1));
            for (int k = x.a; k < x.i; k++) {
                String w = s.get(k).raw;
                if (k == x.a && begins && w.charAt(0) >= 'a' && w.charAt(0) <= 'z') w = Character.toUpperCase(w.charAt(0)) + w.substring(1);
                if (w.equals("i") || w.startsWith("i'")) w = "I" + w.substring(1);
                if (k == x.i - 1 && endMarks(w).isEmpty()) w += mk;
                out.add(w);
            }
        }
        r.junk = 2 * L[0][0] < Math.min(n, 12) && lost > n / 2;
        if (r.junk) {
            char c = r.text.charAt(0);
            if (c >= 'a' && c <= 'z') r.text = Character.toUpperCase(c) + r.text.substring(1);
            return r;
        }
        StringBuilder t = new StringBuilder();
        for (String w : out) { if (t.length() > 0) t.append(' '); t.append(w); }
        r.text = t.toString();
        // her words went back into the last sentence: a mark the AI chose for other words is judged again
        if (r.kept > 0 && (r.text.endsWith(".") || asked && r.text.endsWith("?"))) {
            int from = r.text.length() - 1;
            while (from > 0 && !(closes(r.text.substring(from - 1, from)) && Character.isWhitespace(r.text.charAt(from)))) from--;
            String last = r.text.substring(from, r.text.length() - 1).trim(), mark = Spoken.markFor(last, SentenceFix.isTotalEnglish(last));
            if (mark.equals("?") || mark.equals(".")) r.text = r.text.substring(0, r.text.length() - 1) + mark;
        }
        return r;
    }

    /** Both stretches together hold the same English words: nothing but the order (and an article, a preposition or an is / are) is new. */
    private static boolean moved(List<Tok> s, List<Tok> o, Span x, Span y) {
        List<Unit> A = units(s, x.a, x.i), B = units(o, x.b, x.j);
        A.addAll(units(s, y.a, y.i));
        B.addAll(units(o, y.b, y.j));
        for (int j = x.b; j < x.j; j++) if (!plain(o.get(j))) return false;
        for (int j = y.b; j < y.j; j++) if (!plain(o.get(j))) return false;
        boolean word = false;
        for (Unit u : A) if (u.bn || neg(u.w) || hasDigit(u.w)) return false;
        for (Unit u : B) if (u.bn || neg(u.w) || hasDigit(u.w)) return false;
        for (int pass = 0; pass < 2; pass++) for (Unit b : B) for (Unit a : A) if (!a.used && !b.used && (a.w.equals(b.w) || pass == 1 && (sameWord(a.w, b.w) && person(a.w) < 0 || AUX.contains(a.w) && AUX.contains(b.w)))) { a.used = b.used = true; word = true; }
        for (Unit u : A) if (!u.used && !ART.contains(u.w) && !PREP.contains(u.w) && !AUX.contains(u.w)) return false;
        for (Unit u : B) if (!u.used && !ART.contains(u.w) && !PREP.contains(u.w) && !AUX.contains(u.w)) return false;
        return word;
    }

    private static boolean shares(List<Tok> s, int a, int i, List<Tok> o, int b, int j) {
        for (int p = a; p < i; p++) for (int q = b; q < j; q++) if (s.get(p).w.equals(o.get(q).w) || i - a == 1 && j - b == 1 && AUX.contains(s.get(p).w) && AUX.contains(o.get(q).w)) return true;      // "is everybody are"
        return false;
    }

    /** Word j of the AI's text with its marks. Its capital is put right when a refused stretch moved the beginning of the sentence; signs she did not say are left out. */
    private static String keep(Tok said, List<Tok> o, int j, List<String> out) {
        String w = o.get(j).raw;
        if (said != null && !said.sign && !plain(o.get(j))) {                 // "8%", "$500", "much!<emoji>": her word, the AI's marks and capital
            int[] c = core(w), d = core(said.raw);
            String end = w.substring(c[1]).replaceAll("[^" + MARKS + "]", ""), own = said.raw.substring(0, d[1]);
            if (Character.isUpperCase(w.charAt(c[0])) && own.length() > 0 && Character.isLowerCase(own.charAt(0))) own = Character.toUpperCase(own.charAt(0)) + own.substring(1);
            w = own + (end.isEmpty() ? said.raw.substring(d[1]) : end);
        } else if (said != null && said.sign) w = said.raw;
        else if (said != null && said.bn && !script(said.w) && w.length() > 1 && !w.substring(1).equals(w.substring(1).toLowerCase(Locale.ROOT))) w = w.charAt(0) + w.substring(1).toLowerCase(Locale.ROOT);     // "poRe"
        if (w.isEmpty()) return w;
        boolean aiBegins = j == 0 || closes(o.get(j - 1).raw), begins = out.isEmpty() || closes(out.get(out.size() - 1));
        char c = w.charAt(0);
        if (aiBegins && !begins && c >= 'A' && c <= 'Z' && !w.matches("I\\b.*") && !(said != null && Character.isUpperCase(said.raw.charAt(0)))) return Character.toLowerCase(c) + w.substring(1);
        if (begins && !aiBegins && c >= 'a' && c <= 'z') return Character.toUpperCase(c) + w.substring(1);
        return w;
    }

    private static String join(List<Tok> l, int a, int b) { StringBuilder t = new StringBuilder(); for (int i = a; i < b; i++) { if (t.length() > 0) t.append(' '); t.append(l.get(i).raw); } return t.toString(); }
}
