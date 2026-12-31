package com.tara.bolchi;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads a text aloud with the phone's own voice (Android's text to speech). Nothing is sent anywhere by Bolchi. Use from the main thread; `say` may be told from another one. */
final class Speaker {
    interface Say { void now(String note, boolean over); }

    private TextToSpeech tts;
    private boolean speaking, ready;
    private TextToSpeech.OnInitListener wanted;        // what the voice engine does when it has started: the newest ask
    private int job;

    boolean speaking() { return speaking; }

    /** bn, hi or en for the letters of the text; "roman" when they are English letters and the words are for the caller to judge. */
    static String letters(String t) {
        int bn = 0, hi = 0, en = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '\u0980' && c <= '\u09FF') bn++; else if (c >= '\u0900' && c <= '\u097F') hi++; else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) en++;
        }
        return bn > 0 && bn * 3 >= en ? "bn" : hi > 0 && hi * 3 >= en ? "hi" : "roman";
    }

    void read(Context c, final String text, final String lang, final Say say) {
        stop();
        final int j = ++job;
        speaking = true;
        final TextToSpeech.OnInitListener go = new TextToSpeech.OnInitListener() { @Override public void onInit(int status) {
            if (j != job) return;
            if (status != TextToSpeech.SUCCESS || tts == null) { over(j, say, "\u26A0 This phone has no voice to read with. Install \u201CSpeech Services by Google\u201D"); close(); return; }
            try { speak(j, text, lang, say); } catch (Throwable t) { over(j, say, "\u26A0 It could not be read aloud"); }
        } };
        if (tts != null && ready) { go.onInit(TextToSpeech.SUCCESS); return; }
        say.now("Getting the voice ready\u2026", false);
        wanted = go;
        if (tts != null) return;
        try { tts = new TextToSpeech(c.getApplicationContext(), new TextToSpeech.OnInitListener() { @Override public void onInit(final int s) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { @Override public void run() { ready = s == TextToSpeech.SUCCESS && tts != null; if (wanted != null) wanted.onInit(s); wanted = null; } });
        } }); } catch (Throwable t) { over(j, say, "\u26A0 It could not be read aloud"); }
    }

    private void speak(final int j, String text, String lang, final Say say) {
        int r = tts.setLanguage(new Locale(lang, "IN"));
        if (r < 0) {
            over(j, say, "\u26A0 Your phone has no " + (lang.equals("bn") ? "Bengali" : lang.equals("hi") ? "Hindi" : "English") + " voice yet. Phone Settings, search \u201Ctext to speech\u201D, install it there");
            return;
        }
        final boolean english = tts.isLanguageAvailable(new Locale("en", "IN")) >= 0;
        final List<String[]> parts = pieces(text, lang, english);
        if (parts.isEmpty()) { over(j, say, ""); return; }              // only emojis: nothing to say, and it must not wait for a voice that never comes
        final String last = "b" + j + "_" + (parts.size() - 1);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { if (last.equals(id)) over(j, say, ""); }
            @Override public void onError(String id) { over(j, say, "\u26A0 It could not be read aloud"); }
        });
        say.now("Reading aloud\u2026", false);
        for (int i = 0; i < parts.size(); i++) {
            if (tts.setLanguage(new Locale(parts.get(i)[0], "IN")) < 0) tts.setLanguage(new Locale(lang, "IN"));
android.util.Log.i("TRIAL", "  bolchi voice " + (tts.getVoice() == null ? "none" : tts.getVoice().getLocale()) + " reads " + parts.get(i)[1]);
            if (tts.speak(parts.get(i)[1], i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, new Bundle(), "b" + j + "_" + i) != TextToSpeech.SUCCESS) { over(j, say, "\u26A0 It could not be read aloud"); return; }
        }
    }

    /**
     * What each voice reads: {language, words}. A Bengali or Hindi voice spells English letters one by one (Tara, 31 Dec, on her Samsung: "name is saying by letter pronunciation"),
     * so words in English letters inside a Bengali or Hindi text go to the English voice, when the phone has one.
     */
    static List<String[]> pieces(String text, String lang, boolean english) {
        List<String[]> out = new ArrayList<>();
        for (String p : parts(text, 1500)) {
            if (!english) { out.add(new String[]{lang, p}); continue; }
            java.util.regex.Matcher m = (lang.equals("en") ? INDIAN : LATIN).matcher(p);           // and a name in Bengali letters in an English sentence goes to the Bengali voice
            int from = 0;
            while (m.find()) { own(out, lang, p.substring(from, m.start())); out.add(new String[]{lang.equals("en") ? m.group().charAt(0) >= '\u0980' ? "bn" : "hi" : "en", m.group()}); from = m.end(); }
            own(out, lang, p.substring(from));
        }
        return out;
    }

    private static final java.util.regex.Pattern LATIN = java.util.regex.Pattern.compile("[A-Za-z][A-Za-z.'\u2019&-]*(?: +[A-Za-z][A-Za-z.'\u2019&-]*)*");

    private static final java.util.regex.Pattern INDIAN = java.util.regex.Pattern.compile("[\\u0980-\\u09FF]+(?:[ \\u200C\\u200D]+[\\u0980-\\u09FF]+)*|[\\u0900-\\u097F]+(?:[ \\u200C\\u200D]+[\\u0900-\\u097F]+)*");

    static final String NO_BENGALI = "\u26A0 Your phone has no Bengali voice yet. Phone Settings, search \u201Ctext to speech\u201D, install it there";
    /** True also while the voice is not ready: only a clear no counts. */
    boolean has(String lang) { try { return tts == null || !ready || tts.isLanguageAvailable(new Locale(lang, "IN")) >= 0; } catch (Throwable t) { return true; } }

    private static void own(List<String[]> out, String lang, String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) { out.add(new String[]{lang, s.trim()}); return; }
    }

    private void over(int j, Say say, String note) { if (j != job || !speaking) return; speaking = false; say.now(note, true); }

    /** Pieces the phone's voice can take, cut at a sentence or a space. Links and emojis are left out: nobody wants to hear them spelt. */
    static List<String> parts(String text, int most) {
        String t = text.replaceAll("https?://\\S+", " link ").replaceAll("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]", " ").replaceAll("[*_~]{1,3}(?=\\S)|(?<=\\S)[*_~]{1,3}", " ").replaceAll("[ \\t]+", " ").trim();
        List<String> out = new ArrayList<>();
        while (t.length() > most) {
            int cut = -1;
            for (int i = most; i > most / 3 && cut < 0; i--) if (".!?\n\u0964".indexOf(t.charAt(i - 1)) >= 0) cut = i;
            if (cut < 0) cut = t.lastIndexOf(' ', most);
            if (cut <= 0) cut = most;
            out.add(t.substring(0, cut).trim());
            t = t.substring(cut).trim();
        }
        if (!t.isEmpty()) out.add(t);
        return out;
    }

    void stop() {
        job++;
        speaking = false;
        try { if (tts != null) tts.stop(); } catch (Throwable ignored) { /* already gone */ }
    }

    void close() {
        stop();
        try { if (tts != null) tts.shutdown(); } catch (Throwable ignored) { /* already gone */ }
        tts = null;
        ready = false;
        wanted = null;
    }
}
