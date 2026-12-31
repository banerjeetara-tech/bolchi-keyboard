package com.tara.bolchi;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The page where she reads the lines aloud. It goes on by itself from line to line, can be left and taken up again, and keeps nothing before she says so at the end. */
public class TrainActivity extends Sheet {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<String> lines = new ArrayList<>();
    private LinearLayout body;
    private TextView say, heard, count, go;
    private SpeechRecognizer ear;
    private boolean on;
    private int at, turn, misses;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("bolchi", MODE_PRIVATE);
        Train.load(prefs.getString("trainFix", ""));
        col.addView(text("Teach Bolchi my voice", 22, INK));
        if (off(Smart.TRAIN)) { col.addView(text("This is switched off in the Bolchi app.", 15, MUTED)); return; }
        for (String l : Train.LINES) lines.add(l);
        int own = 0;
        for (String w : prefs.getString("myWords", "").split("\\n")) if (w.trim().matches("[A-Za-z][A-Za-z .'-]{2,24}") && own++ < 8) lines.add("ami {" + w.trim() + "} er kotha bolchi");      // words and names she added herself
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body);
        at = Math.min(prefs.getInt("trainAt", 0), lines.size());
        loadWords(getApplicationContext());
        if (at >= lines.size()) review(); else reading();
    }

    private void reading() {
        body.removeAllViews();
        body.addView(text("Read " + lines.size() + " short lines aloud, the way you always speak. It takes about 5 minutes, and you can stop and go on later. Bolchi then corrects the words your phone mishears from you.", 15, INK));
        count = text("", 14, MUTED);
        body.addView(count);
        say = text("", 24, INK);
        say.setTypeface(Typeface.DEFAULT_BOLD);
        say.setGravity(Gravity.CENTER);
        say.setBackground(shape(CARD, LINE, dp(12), dp(1)));
        say.setPadding(dp(14), dp(26), dp(14), dp(26));
        body.addView(say);
        heard = text("", 15, MUTED);
        heard.setMinLines(2);
        body.addView(heard);
        go = button("", true, new View.OnClickListener() { @Override public void onClick(View v) { if (on) rest(""); else start(); } });
        body.addView(go);
        body.addView(button("Skip this line", false, new View.OnClickListener() { @Override public void onClick(View v) { next(); } }));
        if (!prefs.getString("trainGot", "").isEmpty()) body.addView(button("Show what was found so far", false, new View.OnClickListener() { @Override public void onClick(View v) { rest(""); review(); } }));
        body.addView(text("Your voice goes to the phone's own voice service, the same as when you tap Speak. Bolchi keeps only the misheard words.", 13, MUTED));
        paint();
    }

    private void paint() {
        if (at >= lines.size()) return;
        count.setText("Line " + (at + 1) + " of " + lines.size());
        say.setText(Train.plain(lines.get(at)));
        go.setText(on ? "\u25A0  Pause" : at == 0 ? "\uD83C\uDFA4  Start" : "\uD83C\uDFA4  Go on");
    }

    private void start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        on = true;
        HandsFreeRun.giveWay(true);
        misses = 0;
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        paint();
        listen();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) start(); else if (heard != null) heard.setText("It needs the microphone to hear you");
    }

    private void rest(String why) {
        on = false;
        HandsFreeRun.giveWay(false);
        turn++;
        handler.removeCallbacksAndMessages(null);
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (ear != null) try { ear.destroy(); } catch (Throwable ignored) { /* already gone */ }
        ear = null;
        if (go != null) paint();
        if (!why.isEmpty()) heard.setText(why);
    }

    private void listen() { listen(++turn, 0); }

    private void listen(final int t, final int tried) {
        if (t != turn) return;
        final long began = System.currentTimeMillis();
        try {
            if (ear != null) ear.destroy();
            ear = SpeechRecognizer.createSpeechRecognizer(this);
            ear.setRecognitionListener(new RecognitionListener() {
                @Override public void onResults(Bundle b) { ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); if (t == turn) got(r == null || r.isEmpty() ? "" : r.get(0)); }
                @Override public void onError(int e) {
                    if (t != turn) return;
                    if (tried < 3 && HandsFreeRun.cutOff(e, began)) {          // the old listener's end cut the new one off: see HandsFreeRun.hear
                        try { ear.destroy(); } catch (Throwable ignored) { /* already gone */ }
                        ear = null;
                        handler.postDelayed(new Runnable() { @Override public void run() { listen(t, tried + 1); } }, 400);
                        return;
                    }
                    if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) got("");
                    else rest(e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ? "No internet. Check your connection, then tap Go on" : "The phone's voice service stopped (code " + e + "). Tap Go on");
                }
                @Override public void onReadyForSpeech(Bundle b) { if (t == turn) heard.setText("Listening\u2026 read the line"); }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float v) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onPartialResults(Bundle b) { }
                @Override public void onEvent(int e, Bundle b) { }
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-IN");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-IN");
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            ear.startListening(i);
        } catch (Throwable e) { rest("The phone's voice service did not start"); }
    }

    void got(String raw) {
        if (raw.trim().isEmpty()) {
            if (++misses >= 3) { rest("Nothing was heard. Tap Go on when you are ready"); return; }
            heard.setText("Nothing was heard. Read it once more");
            again(900);
            return;
        }
        if (!Words.ready) { heard.setText("Getting ready\u2026"); again(1500); return; }
        misses = 0;
        String h = Train.letters(raw), line = lines.get(at);
        List<Train.Fix> f = Train.compare(line, h, KNOWN);
        StringBuilder b = new StringBuilder(prefs.getString("trainGot", ""));
        for (Train.Fix x : f) b.append(x.safe ? "+" : "-").append(x.heard).append('=').append(x.right).append('\n');
        prefs.edit().putString("trainGot", b.toString()).apply();
        StringBuilder s = new StringBuilder("Heard: ").append(h);
        for (Train.Fix x : f) s.append(x == f.get(0) ? "\n" : ", ").append(x.heard).append(" \u2192 ").append(x.right);
        heard.setText(s);
        handler.postDelayed(new Runnable() { @Override public void run() { next(); } }, f.isEmpty() ? 700 : 1600);
    }

    static final Train.Known KNOWN = new Train.Known() { @Override public boolean word(String w) { return Words.known(w); } };

    private void again(int ms) { final int t = turn; handler.postDelayed(new Runnable() { @Override public void run() { if (on && t == turn) listen(); } }, ms); }

    private void next() {
        handler.removeCallbacksAndMessages(null);
        turn++;
        at++;
        prefs.edit().putInt("trainAt", at).apply();
        if (at >= lines.size()) { rest(""); review(); return; }
        paint();
        if (on) listen();
    }

    /** What was found: each can be taken out with a tap before it is used. */
    private void review() {
        body.removeAllViews();
        go = null;
        final Map<String, String> keep = Train.all();
        final int before = keep.size();
        List<String> real = new ArrayList<>();
        for (String l : prefs.getString("trainGot", "").split("\n")) {
            int e = l.indexOf('=');
            if (e < 2) continue;
            String h = l.substring(1, e), r = l.substring(e + 1);
            if (l.charAt(0) == '+') keep.put(h, r); else if (!real.contains(h + " (you said " + r + ")")) real.add(h + " (you said " + r + ")");
        }
        body.addView(text(keep.isEmpty() ? "No word came out that Bolchi could learn from. Your phone hears you well on these lines." : "These are corrected when you speak. Tap a line to take it out.", 15, INK));
        for (final String h : new ArrayList<>(keep.keySet())) {
            final TextView v = text(h + "  \u2192  " + keep.get(h), 16, INK);
            v.setBackground(shape(CARD, LINE, dp(12), dp(1)));
            v.setPadding(dp(12), dp(11), dp(12), dp(11));
            final String r = keep.get(h);
            v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { boolean out = keep.remove(h) != null; if (!out) keep.put(h, r); v.setAlpha(out ? 0.35f : 1f); v.setText(out ? "Taken out: " + h : h + "  \u2192  " + r); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(2), 0, dp(3));
            body.addView(v, lp);
        }
        if (!keep.isEmpty() || before > 0) body.addView(button("Use these when I speak", true, new View.OnClickListener() { @Override public void onClick(View v) {
            prefs.edit().putString("trainFix", Train.save(keep)).remove("trainGot").apply();
            Train.load(Train.save(keep));
            android.widget.Toast.makeText(TrainActivity.this, keep.isEmpty() ? "Nothing is corrected now" : "Done. Bolchi uses " + keep.size() + " from now on", android.widget.Toast.LENGTH_LONG).show();
            finish();
        } }));
        if (!real.isEmpty()) {
            StringBuilder b = new StringBuilder("These came out as other real words, so Bolchi leaves them alone: ");
            for (int i = 0; i < real.size() && i < 12; i++) b.append(i > 0 ? ", " : "").append(real.get(i));
            body.addView(text(b + ".", 14, MUTED));
        }
        body.addView(button(at < lines.size() ? "Go on reading" : "Read the lines again", false, new View.OnClickListener() { @Override public void onClick(View v) {
            if (at >= lines.size()) { at = 0; prefs.edit().putInt("trainAt", 0).apply(); }
            reading();
        } }));
    }

    @Override protected void onPause() { super.onPause(); if (on) rest("Paused"); }
    @Override protected void onDestroy() { turn++; handler.removeCallbacksAndMessages(null); if (ear != null) try { ear.destroy(); } catch (Throwable ignored) { /* already gone */ } super.onDestroy(); }
}
