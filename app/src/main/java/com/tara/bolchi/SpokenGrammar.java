package com.tara.bolchi;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The plainest English slips of speaking, put right on the phone itself. Used only when no AI answers (no key, no net, limit reached), and only in a sentence that is entirely English
 * (SentenceFix.isTotalEnglish): a mixed sentence needs the AI. Few and sure rules: a sentence they do not know stays as she said it. Pure Java, tested on a PC.
 */
final class SpokenGrammar {
    private SpokenGrammar() { }

    /** Before one of these a "he have" can be right: "does he have", "let him have", "should she have". */
    private static final String ASKED = "(?<!\\b(?:do|does|did|don't|doesn't|didn't|can|could|will|would|shall|should|may|might|must|let|make|and|or|if|that|than|won't|can't|couldn't|wouldn't|shouldn't) )";
    /** Only where the word begins a sentence or a clause: "the email I got from you was late" and "he and I are going" are right. */
    private static final String START = "(^\\s*|, |\\b(?:but|because|so|when|then|yesterday|today|now) )";
    private static final String[][] PAST = {{"went", "go"}, {"came", "come"}, {"saw", "see"}, {"got", "get"}, {"took", "take"}, {"gave", "give"}, {"told", "tell"}, {"said", "say"}, {"sent", "send"}, {"did", "do"},
            {"had", "have"}, {"made", "make"}, {"knew", "know"}, {"thought", "think"}, {"bought", "buy"}, {"ate", "eat"}, {"called", "call"}, {"received", "receive"}, {"finished", "finish"}, {"completed", "complete"},
            {"attended", "attend"}, {"reached", "reach"}, {"worked", "work"}, {"found", "find"}, {"met", "meet"}, {"spoke", "speak"}, {"wrote", "write"}, {"understood", "understand"}, {"replied", "reply"}, {"shared", "share"}};
    private static final Pattern DID = Pattern.compile("(?i)\\b(did not|didn't|did (?:you|he|she|they|we|i|it))( ever| even| really)? (" + pasts() + ")\\b");

    private static String pasts() { StringBuilder b = new StringBuilder(); for (String[] p : PAST) { if (b.length() > 0) b.append('|'); b.append(p[0]); } return b.toString(); }

    private static final String[][] RULES = {
            {"\\b(he|she|it) don't\\b", "$1 doesn't"},
            {"\\b(I|you|we|they) doesn't\\b", "$1 don't"},
            {ASKED + "\\b(he|she|it) have (?=(?:a|an|the|to|no|not|been|gone|done|come|already|just|some|two|three|his|her|my|sent|taken|given|told)\\b)", "$1 has "},
            {"\\b(I|you|we|they) has\\b", "$1 have"},
            {START + "(you|we|they) was\\b", "$1$2 were"},
            {START + "(you|we|they) is\\b", "$1$2 are"},
            {START + "I is\\b", "$1I am"},
            {START + "I are\\b", "$1I am"},
            {"\\b(I am|I'm|we are|you are|they are|he is|she is) agree\\b", "AGREE"},
            {"\\bmore (better|worse|easier|faster|cheaper|bigger|smaller)\\b", "$1"},
            {"\\b(discuss|discussed|discussing) about\\b", "$1"},
            {"\\b(return|reply|repeat|revert)( it| this| that)? back\\b", "$1$2"},
            {"\\bmyself (is|am) (?=[A-Z])", "I am "},
            {"\\bone of (my|our|your|his|her|the|their) (friend|colleague|employee|manager|brother|sister|cousin|student|client|vendor|neighbour|neighbor)\\b(?= (?:is|are|was|were|has|have|had|will|said|told|called|came|sent|did|does|who|from|in|at)\\b)", "one of $1 $2s"},
            {"(?<!\\b(?:a|an|the|this|that|my|our|your|his|her|their|every|per|no) )\\b(two|three|four|five|six|seven|eight|nine|ten|many|several|few) (month|day|week|year|hour|minute|employee|file|report|email|mail|person|friend|time)(?=$|[.,?!]| (?:is|are|was|were|has|have|had|will|in|on|at|ago|for|from|to|and|but|today|tomorrow|yesterday|only|now|left|here|there|came|joined|pending)\\b)", "PLURAL"},
            {"\\b(can|could|will|would|should|must) (able to)\\b", "$1 be able to"},
            {"\\b(can|could) be able to\\b", "$1"}};
    private static final Pattern[] P = new Pattern[RULES.length];
    static { for (int i = 0; i < RULES.length; i++) P[i] = Pattern.compile("(?i)" + RULES[i][0]); }

    /** One sentence, entirely English. */
    static String fix(String s) {
        Matcher d = DID.matcher(s);
        StringBuffer b = new StringBuffer();
        while (d.find()) {
            String base = d.group(3);
            for (String[] p : PAST) if (p[0].equalsIgnoreCase(d.group(3))) base = p[1];
            d.appendReplacement(b, Matcher.quoteReplacement(d.group(1) + (d.group(2) == null ? "" : d.group(2)) + " " + base));
        }
        d.appendTail(b);
        String t = b.toString();
        for (int i = 0; i < P.length; i++) {
            Matcher m = P[i].matcher(t);
            String to = RULES[i][1];
            if (to.equals("AGREE")) {
                StringBuffer o = new StringBuffer();
                while (m.find()) {
                    String who = m.group(1).split("[ ']")[0];
                    m.appendReplacement(o, who + (who.equalsIgnoreCase("he") || who.equalsIgnoreCase("she") ? " agrees" : " agree"));
                }
                m.appendTail(o);
                t = o.toString();
            } else if (to.equals("PLURAL")) {
                StringBuffer o = new StringBuffer();
                while (m.find()) m.appendReplacement(o, m.group(1) + " " + (m.group(2).equalsIgnoreCase("person") ? "people" : m.group(2) + "s"));
                m.appendTail(o);
                t = o.toString();
            } else t = m.replaceAll(to);
        }
        return t;
    }

    /** The English sentences of a spoken text; the others stay letter for letter. */
    static String fixAll(String text) {
        StringBuilder out = new StringBuilder();
        Matcher m = Pattern.compile("[^.?!\u0964\n]+(?:[.](?=\\S)[^.?!\u0964\n]*)*[.?!\u0964\n]*|[.?!\u0964\n]+").matcher(text);
        while (m.find()) {
            String s = m.group();
            out.append(SentenceFix.isTotalEnglish(s) ? fix(s) : s);
        }
        String t = out.toString();
        return SentenceFix.fix(t, t.length(), false).text;          // spelling, "i" and the capital of an English sentence
    }
}
