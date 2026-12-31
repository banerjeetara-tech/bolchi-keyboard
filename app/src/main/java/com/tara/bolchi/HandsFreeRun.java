package com.tara.bolchi;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/** Hands free while it is on: started by her on its own page, shown in the phone's notifications, off by itself after two hours. Reads aloud, listens, answers through WhatsApp's own Reply button. */
public class HandsFreeRun extends Service implements HandsFree.World {
    static volatile HandsFreeRun now;
    static volatile String last = "";                  // what the page shows
    static final long LONGEST = 2 * 3600 * 1000L;
    private static final String STOP = "stop", CHANNEL = "handsfree";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final HandsFree talk = new HandsFree(this);
    private final Speaker speaker = new Speaker();
    private SpeechRecognizer ear;
    private PowerManager.WakeLock awake;
    private final java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
    private int turn;
    private String sent, sentTo;
    private long sentAt;
    final java.util.Map<String, java.util.Set<String>> read = new java.util.concurrent.ConcurrentHashMap<>();       // chat -> its messages that were read
    private boolean spoken;
    private final Runnable watch = new Runnable() { @Override public void run() {
        if (now != HandsFreeRun.this) return;
        if (away()) { if (talk.busy() && !talk.held()) quiet(); }
        else if (talk.held()) talk.goOn();
        handler.postDelayed(this, talk.busy() ? 500 : 3000);
    } };

    /** In a call (also a WhatsApp call), or the keyboard's own Speak is listening: Hands free keeps still. */
    private boolean away() {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        return micTaken || am != null && am.getMode() != AudioManager.MODE_NORMAL;
    }

    static volatile boolean micTaken;                  // the keyboard's Speak is on

    private void quiet() {
        if (talk.closing()) { off(); return; }
        turn++;
        speaker.stop();
        try { if (ear != null) ear.destroy(); } catch (Throwable ignored) { /* already gone */ }
        ear = null;
        talk.hold();
        last = "Waiting until your call or your speaking is over";
    }

    /** She taps Speak on the keyboard: at once, not at the next look. */
    static void giveWay(boolean on) {
        micTaken = on;
        final HandsFreeRun r = now;
        if (on && r != null && r.talk.busy() && !r.talk.held()) r.quiet();
    }
    private final Runnable tooLong = new Runnable() { @Override public void run() { off(); } };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || STOP.equals(i.getAction()) || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (now == null) try { foreground(); } catch (Throwable ignored) { /* going away anyway */ }
            off();
            return START_NOT_STICKY;
        }
        try { foreground(); } catch (Throwable t) { last = "Android did not let it start (" + t.getClass().getSimpleName() + ")"; stopSelf(); return START_NOT_STICKY; }
        if (now == null) {
            now = this;
            last = "Waiting for a message";
            Sheet.loadWords(getApplicationContext());
            if (!Train.loaded()) Train.load(getSharedPreferences("bolchi", MODE_PRIVATE).getString("trainFix", ""));
            handler.postDelayed(watch, 3000);
            say("Hands free is on", "", new Runnable() { @Override public void run() {        // without a Bengali voice it is of no use, and says so before she drives off
                if (spoken && !speaker.has("bn")) { spoken = false; last = Speaker.NO_BENGALI; }        // Banglish messages could not be read
                if (!spoken) { String why = last; off(); last = why; return; }
                HandsFreeEar.waiting();
            } });
        }
        handler.removeCallbacks(tooLong);
        handler.postDelayed(tooLong, LONGEST);
        return START_NOT_STICKY;
    }

    private void foreground() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Hands free", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CHANNEL);
        } else b = new Notification.Builder(this);
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, HandsFreeActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, HandsFreeRun.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = b.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Bolchi hands free is on").setContentText("WhatsApp messages are read aloud").setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
        if (Build.VERSION.SDK_INT >= 30) startForeground(71, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE); else startForeground(71, n);
    }

    /** From HandsFreeEar (any thread). The same message comes again when WhatsApp refreshes its notification: read once. */
    void arrived(final String key, final long when, final HandsFree.Msg m) {
        handler.post(new Runnable() { @Override public void run() {
            if (now != HandsFreeRun.this || !seen.add(key + "|" + when + "|" + m.text)) return;
            if (seen.size() > 200) seen.remove(seen.iterator().next());
            if (m.text.equals(sent) && m.chat.equals(sentTo) && System.currentTimeMillis() - sentAt < 10000) { sent = null; return; }       // WhatsApp shows her own answer once more
            stayAwake();
            handler.removeCallbacks(watch);
            handler.postDelayed(watch, 500);
            talk.message(m);                       // in a call it waits its turn: speak() looks
        } });
    }

    private void stayAwake() {
        try {
            if (awake == null) awake = ((PowerManager) getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bolchi:handsfree");
            awake.setReferenceCounted(false);
            awake.acquire(3 * 60 * 1000L);
        } catch (Throwable ignored) { /* it works as long as the phone is awake */ }
    }

    // ---------- HandsFree.World ----------
    @Override public boolean spoken() { return spoken; }

    @Override
    public void say(final String own, final String text, final Runnable then) {
        stayAwake();
        speak(own, "en", new Runnable() { @Override public void run() {
            if (text.isEmpty() || !spoken) { then.run(); return; }
            boolean words = false;
            for (int i = 0; i < text.length() && !words; i++) words = Character.isLetterOrDigit(text.charAt(i));
            aloud(words ? text : "an emoji", then);
        } });
    }

    private void aloud(final String text, final Runnable then) {
        final String kind = Speaker.letters(text);
        if (!kind.equals("roman") || !Converter.looksBanglishText(text)) { speak(text, kind.equals("roman") ? "en" : kind, then); return; }
        final int t = ++turn;
        new Thread(new Runnable() { @Override public void run() {
            String s = null;
            try { s = Converter.romanToScript(text.length() > 600 ? text.substring(0, 600) : text, false); } catch (Throwable e) { /* no internet: read with the English voice */ }
            final String script = s;
            handler.post(new Runnable() { @Override public void run() { if (t == turn) speak(script == null ? text : script, script == null ? "en" : "bn", then); } });
        } }).start();
    }

    private void speak(String text, String lang, final Runnable then) {
        if (away()) { quiet(); return; }           // never into a call
        final int t = ++turn;                       // what an earlier step still waits for is over
        spoken = false;
        handler.postDelayed(new Runnable() { @Override public void run() { if (t == turn) { speaker.stop(); last = "The phone's voice did not answer"; then.run(); } } }, 15000 + text.length() * 150L);       // a voice that never comes back
        speaker.read(this, text, lang, new Speaker.Say() { @Override public void now(final String note, final boolean over) {
            if (!over) return;
            handler.post(new Runnable() { @Override public void run() {
                if (t != turn) return;
                if (!note.isEmpty() && !lang.equals("bn")) { speak(text, "bn", then); return; }        // no English or Hindi voice: the Bengali one reads it
                if (!note.isEmpty()) last = note;           // no voice for this language: the page says so, and nothing is sent
                spoken = note.isEmpty();
                final int u = ++turn;
                handler.postDelayed(new Runnable() { @Override public void run() { if (u == turn) then.run(); } }, 500);
            } });
        } });
    }

    @Override
    public void listen() {
        if (away()) { quiet(); return; }
        hear(++turn, 0);
    }

    private boolean earBusy;                       // it was started and has not answered yet

    /** One listener for all answers. A new one right behind the old one was cut off by the phone at once (code 11, seen on the test phone 31 Dec): every second answer began with "I did not hear you". */
    private void hear(final int t, final int again) {
        if (t != turn) return;
        final long began = System.currentTimeMillis();
        try {
            if (ear != null && earBusy) { ear.destroy(); ear = null; }
            if (ear == null) ear = SpeechRecognizer.createSpeechRecognizer(this);
            earBusy = true;
            ear.setRecognitionListener(new RecognitionListener() {
                private void over(String s) { if (t != turn) return; earBusy = false; turn++; talk.heard(s); }
                @Override public void onResults(Bundle b) { ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); over(r == null || r.isEmpty() ? "" : letters(r.get(0))); }
                @Override public void onError(int e) {
android.util.Log.i("TRIAL", "  bolchi listener error " + e + " try " + again);
                    if (t != turn) return;
                    if (again < 3 && cutOff(e, began)) {           // the listener itself, not her: tried again before she notices
                        try { ear.destroy(); } catch (Throwable ignored) { /* already gone */ }
                        ear = null;
                        handler.postDelayed(new Runnable() { @Override public void run() { if (t != turn) return; if (away()) quiet(); else hear(t, again + 1); } }, 400);
                        return;
                    }
                    if (e != SpeechRecognizer.ERROR_NO_MATCH && e != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) last = "Listening failed (code " + e + ")";
                    over("");
                }
                @Override public void onReadyForSpeech(Bundle b) { }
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
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);
            ear.startListening(i);
            if (again == 0) handler.postDelayed(new Runnable() { @Override public void run() { if (t == turn) { turn++; talk.heard(""); } } }, 60000);      // a listener that never answers
        } catch (Throwable e) { if (t == turn) { last = "Listening failed"; handler.post(new Runnable() { @Override public void run() { talk.heard(""); } }); } }
    }

    /** The phone's listener broke off right at the start: client error (5), busy (8) or disconnected (11). */
    static boolean cutOff(int code, long began) { return (code == 5 || code == 8 || code == 11) && System.currentTimeMillis() - began < 1500; }

    /** Written the way Speak on the Bangla tab writes it: Bengali in English letters, English words in English. */
    private static String letters(String heard) { return Train.apply(Train.letters(heard)); }

    @Override
    public boolean send(HandsFree.Msg m, String text) {
        try {
            if (away()) return false;
            Notification.Action a = (Notification.Action) m.reply;
            Bundle b = new Bundle();
            for (RemoteInput r : a.getRemoteInputs()) if (r.getAllowFreeFormInput()) b.putCharSequence(r.getResultKey(), text);
            Intent i = new Intent();
            RemoteInput.addResultsToIntent(a.getRemoteInputs(), i, b);
            a.actionIntent.send(this, 0, i);
            sentTo = m.chat;
            sentAt = System.currentTimeMillis();
            sent = text;                   // WhatsApp shows it once more in the notification: not read back to her
            return true;
        } catch (Throwable t) { return false; }
    }

    @Override public void show(String line) { last = line; }
    @Override public void rest() { try { if (awake != null && awake.isHeld()) awake.release(); } catch (Throwable ignored) { /* let go by itself */ } }
    @Override public void off() { stopForeground(true); stopSelf(); if (now == this) { now = null; last = "Off"; } }

    @Override
    public void onDestroy() {
        turn++;
        if (now == this) now = null;
        handler.removeCallbacksAndMessages(null);
        talk.stop();
        speaker.close();
        rest();
        try { if (ear != null) ear.destroy(); } catch (Throwable ignored) { /* already gone */ }
        super.onDestroy();
    }
}
