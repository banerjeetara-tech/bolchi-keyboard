package com.tara.bolchi;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import java.io.InputStream;

/** A voice note shared to Bolchi (WhatsApp: hold the note, Share, Bolchi) is written out by her AI service. Nothing is sent before she taps, and the screen says whose voice goes where. */
public class VoiceNoteActivity extends Sheet {
    private TextView note, go, copy;
    private EditText out;
    private boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        col.addView(text("Read a voice note", 22, INK));
        final Uri u = sound(getIntent());
        if (off(Smart.VOICE)) { col.addView(text("This is switched off in the Bolchi app.", 15, MUTED)); return; }
        if (u == null) { col.addView(text("Hold a voice note in WhatsApp, tap Share and choose Bolchi.", 15, MUTED)); return; }
        final String google = pref("aikey"), groq = pref("groqKey");
        if (!AiHelp.canVoice(google, groq)) { col.addView(text("This needs a Google or Groq AI key. Save one in the Bolchi app, then share the voice note again.", 15, MUTED)); return; }
        String who = google.trim().isEmpty() ? "Groq's AI" : groq.trim().isEmpty() ? "Google's AI" : "Google's AI (or Groq's, if Google's does not answer)";
        note = text("This sends the voice note to " + who + " with your own key. It is the other person's voice too, so do it only when that is fine.", 15, MUTED);
        col.addView(note);
        go = button("Send it and show the words", true, new View.OnClickListener() { @Override public void onClick(View v) { write(u, google, groq); } });
        col.addView(go);
        out = field();
        out.setVisibility(View.GONE);
        col.addView(out);
        copy = button("Copy", true, new View.OnClickListener() { @Override public void onClick(View v) { copy(out.getText().toString()); } });
        copy.setVisibility(View.GONE);
        col.addView(copy);
    }

    static Uri sound(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return null;
        try { Object o = i.getParcelableExtra(Intent.EXTRA_STREAM); return o instanceof Uri && "content".equals(((Uri) o).getScheme()) && !String.valueOf(((Uri) o).getAuthority()).contains("com.tara.bolchi") ? (Uri) o : null; } catch (Throwable t) { return null; }
    }

    private void write(final Uri u, final String google, final String groq) {
        if (busy) return;
        busy = true;
        note.setText("Listening to it\u2026 a long note takes a little while.");
        go.setVisibility(View.GONE);
        final String type = kind(getContentResolver().getType(u), getIntent().getType());
        new Thread(new Runnable() { @Override public void run() {
            String t = "", bad = null;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                byte[] d = in == null ? null : bytes(in, AiHelp.MOST_BYTES);
                if (d == null) throw new Converter.UserMessage("This voice note is too long");
                if (d.length == 0) throw new Converter.UserMessage("This voice note is empty");
                t = AiHelp.voice(d, type, google, groq);
            } catch (Throwable e) { bad = AiHelp.why(e); }
            final String r = t, why = bad;
            runOnUiThread(new Runnable() { @Override public void run() {
                busy = false;
                if (isFinishing()) return;
                if (why != null) { note.setText(why); go.setText("Try again"); go.setVisibility(View.VISIBLE); return; }
                note.setText("Written out by the AI. It can mishear names and numbers.");
                out.setText(r);
                out.setVisibility(View.VISIBLE);
                copy.setVisibility(View.VISIBLE);
            } });
        } }).start();
    }

    /** The plain kind of sound: "audio/ogg; codecs=opus" is audio/ogg. */
    static String kind(String a, String b) {
        for (String t : new String[]{a, b}) {
            if (t == null) continue;
            t = t.toLowerCase(java.util.Locale.ROOT).replaceAll(";.*", "").trim();
            if (t.equals("application/ogg") || t.equals("audio/opus") || t.equals("audio/ogg")) return "audio/ogg";
            if (t.equals("audio/mp4") || t.equals("audio/x-m4a") || t.equals("audio/m4a")) return "audio/m4a";
            if (t.equals("audio/mpeg") || t.equals("audio/mp3")) return "audio/mp3";
            if (t.startsWith("audio/") && !t.endsWith("*")) return t;
        }
        return "audio/ogg";
    }
}
