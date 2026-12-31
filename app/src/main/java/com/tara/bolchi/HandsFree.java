package com.tara.bolchi;

import java.util.ArrayDeque;
import java.util.Locale;

/**
 * The talk of "Hands free": a message is read aloud, she says her answer, hears it back, and only her "yes" sends it. Knows nothing of Android: HandsFreeRun speaks, listens and sends.
 * Anything unclear means NOT sent.
 */
final class HandsFree {
    static final class Msg {
        final String who, text;
        final Object reply;             // what HandsFreeRun needs to answer exactly this chat
        final String chat;              // two people can have the same name
        Msg(String who, String text, Object reply, String chat) { this.who = who; this.text = text; this.reply = reply; this.chat = chat; }
    }

    interface World {
        void say(String bengali, String text, Runnable then);     // a Bengali sentence of Bolchi, then a text as it was written (may be empty)
        boolean spoken();                                         // was the last text really read aloud? (no voice, or it stopped)
        void listen();                                            // the answer comes back through heard()
        boolean send(Msg m, String text);
        void show(String line);
        void rest();                                              // nothing to do now
        void off();
    }

    private static final int IDLE = 0, READING = 1, ANSWER = 2, SURE = 3, HELD = 4, CLOSING = 5;
    private final World w;
    private final ArrayDeque<Msg> waiting = new ArrayDeque<>();
    private Msg now;
    private String answer;
    private int state, tries;

    HandsFree(World w) { this.w = w; }

    boolean busy() { return state != IDLE; }

    void message(Msg m) {
        if (state == CLOSING) return;
        if (waiting.size() >= 20) waiting.poll();
        waiting.add(m);
        if (state == IDLE) next();
    }

    private void next() {
        now = waiting.poll();
        answer = null;
        tries = 0;
        if (now == null) { state = IDLE; w.rest(); return; }
        // more from the same person: read in one go
        StringBuilder t = new StringBuilder(now.text);
        Msg last = now;
        while (!waiting.isEmpty() && waiting.peek().chat.equals(now.chat)) { last = waiting.poll(); t.append(". ").append(last.text); }
        now = new Msg(now.who, t.toString(), last.reply, last.chat);
        read();
    }

    /** The name as a voice can say it: "RAHUL SEN" is "Rahul Sen", or it may be spelt. Short ones ("TB", "HR") stay. */
    static String called(String who) {
        if (!who.matches("(?s).*\\b[A-Z]{3,}\\b.*") || who.matches("(?s).*[a-z].*")) return who;
        StringBuilder b = new StringBuilder();
        for (String w : who.split(" ")) b.append(b.length() > 0 ? " " : "").append(w.matches("[A-Z]{3,}") && w.matches(".*[AEIOUY].*") ? w.charAt(0) + w.substring(1).toLowerCase(Locale.ROOT) : w);
        return b.toString();
    }

    private void read() {
        state = READING;
        final Msg m = now;
        w.show(m.who + ": " + m.text);
        w.say(called(m.who) + " \u09B2\u09BF\u0996\u09C7\u099B\u09C7:", m.text, new Runnable() { @Override public void run() { if (m != now || state != READING) return; if (!w.spoken()) { leave(); return; } ask("\u0989\u09A4\u09CD\u09A4\u09B0 \u09AC\u09B2\u09C1\u09A8"); } });
    }

    /** "Tell me your answer" (or why she has to say it again), then listens. */
    private void ask(String bengali) {
        state = READING;
        final Msg m = now;
        w.say(bengali, "", new Runnable() { @Override public void run() { if (m == now && state == READING) { state = ANSWER; w.listen(); } } });
    }

    private void sure() {
        state = READING;
        final Msg m = now;
        w.show("To " + m.who + ": " + answer);
        // the question comes last, so that the end of her own answer ("... thik ache") is never heard as the yes
        w.say("\u0986\u09AA\u09A8\u09BE\u09B0 \u0989\u09A4\u09CD\u09A4\u09B0:", answer, new Runnable() { @Override public void run() {
            if (m != now || state != READING) return;
            if (!w.spoken()) { leave(); return; }                 // she did not hear what would go out
            w.say("\u09AA\u09BE\u09A0\u09BE\u09AC\u09CB?", "", new Runnable() { @Override public void run() { if (m != now || state != READING) return; if (!w.spoken()) { leave(); return; } state = SURE; w.listen(); } });
        } });
    }

    /** What she said, in English letters; "" or null = nothing was heard. */
    void heard(String said) {
        if (state != ANSWER && state != SURE) return;
        String s = said == null ? "" : said.trim();
        String l = s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]+", " ").replaceAll("\\s+", " ").trim();
        if (stops(l)) { state = CLOSING; now = null; waiting.clear(); w.say("\u09AC\u09A8\u09CD\u09A7 \u0995\u09B0\u09B2\u09BE\u09AE", "", new Runnable() { @Override public void run() { w.off(); } }); return; }
        if (state == ANSWER) {
            if (l.isEmpty()) { if (tries++ == 0) ask("\u09B6\u09C1\u09A8\u09A4\u09C7 \u09AA\u09BE\u0987\u09A8\u09BF, \u0986\u09AC\u09BE\u09B0 \u09AC\u09B2\u09C1\u09A8"); else leave(); return; }
            if (again(l)) { read(); return; }
            if (skips(l)) { leave(); return; }
            answer = plain(s);
            tries = 0;
            sure();
            return;
        }
        if (yes(l)) {
            boolean ok = w.send(now, answer);
            w.show(ok ? "Sent to " + now.who + ": " + answer : "Not sent to " + now.who);
            state = READING;
            now = null;                       // done with: a call coming in now does not bring it up again
            w.say(ok ? "\u09AA\u09BE\u09A0\u09BF\u09AF\u09BC\u09C7 \u09A6\u09BF\u09B2\u09BE\u09AE" : "\u09AA\u09BE\u09A0\u09BE\u09A8\u09CB \u0997\u09C7\u09B2 \u09A8\u09BE", "", new Runnable() { @Override public void run() { next(); } });
            return;
        }
        if (l.matches("(cancel|thak|thak na|lagbe na|baad dao|bad dao|chere dao|rehne do|skip)( .*)?")) { leave(); return; }
        if (l.matches("(na|no|nah|nahi|bhul|vul|wrong|change)( .*)?")) { if (tries++ < 2) ask("\u0986\u09AC\u09BE\u09B0 \u09AC\u09B2\u09C1\u09A8"); else leave(); return; }
        if (tries++ < 1) sure(); else leave();                   // not a clear yes: asked once more, then not sent
    }

    private void leave() {
        w.show("No answer sent to " + now.who);
        state = READING;
        now = null;
        w.say("\u0986\u099A\u09CD\u099B\u09BE, \u09AA\u09BE\u09A0\u09BE\u09B2\u09BE\u09AE \u09A8\u09BE", "", new Runnable() { @Override public void run() { next(); } });
    }

    void stop() { state = IDLE; now = null; waiting.clear(); }

    /** A phone call, or she speaks into the keyboard: nothing more is said or heard, a waiting answer is dropped. */
    void hold() { if (state == IDLE || state == CLOSING) return; state = HELD; answer = null; }

    /** Afterwards the message is read once more from the start. */
    void goOn() { if (state != HELD) return; tries = 0; if (now == null) next(); else read(); }

    boolean closing() { return state == CLOSING; }

    boolean held() { return state == HELD; }

    /** A clear yes and nothing else. "ha ha" is laughing, "yes but ..." is no yes. */
    static boolean yes(String l) {
        if (l.matches("h?a+h?( h?a+h?)+")) return false;
        String send = "(send( it| kore (dao|din|dio)| koro| korun| kor do| kar do)?|pathao|pathan|pathiye (dao|din|dio|den|de)|pathie (dao|din)|pathie de|bhejo|bhej do|bhejiye)", ha = "(yes|yeah|yep|ha|haa|haan|han|hya|hyan|hyaan|hae|hain|ji|ok|okay|thik ache|thik achhe|thik|theek hai|sure)";
        return l.matches("(" + ha + " ){0,3}(" + ha + "|" + send + ")( please)?") || l.matches("(oke|accha|achha|" + ha + ")( go| ekhon)? (" + send + "|dao|koro|din|korun)") || l.matches(send + " " + ha);
    }
    private static boolean skips(String l) { return l.matches("(na|no|nah|nahi|skip|next|later|pore|porey|pore debo|ekhon na|ekhon noy|thak|thak na|lagbe na|no reply|cancel|baad mein|uttor debo na)"); }
    private static boolean again(String l) { return l.matches("(abar|abar bolo|abar poro|abar porun|repeat|again|say again|read again|ki bollo|ki bolle|ki likheche|phir se|phir se bolo|what)"); }
    private static boolean stops(String l) { return l.matches("(stop|bondho|bondho koro|bandho koro|band karo|bandh karo|hands free off|hands free bondho( koro)?|turn off|stop hands free|off koro)"); }

    /** "bolo je bikele pathabo" is an order to Bolchi: what goes out is "bikele pathabo". */
    static String plain(String s) {
        String r = s.trim().replaceFirst("(?i)^(?:(?:oke|ok ke|take|tader|usko|unko)\\s+)?(?:(?:bolo|bole dao|likho|likhe dao|reply)\\s+(?:je|that)|(?:bol|bol do)\\s+(?:je|ki)|(?:say|tell (?:him|her|them))\\s+that)\\s+", "");
        r = r.trim();
        return r.isEmpty() ? s.trim() : Character.toUpperCase(r.charAt(0)) + r.substring(1);
    }
}
