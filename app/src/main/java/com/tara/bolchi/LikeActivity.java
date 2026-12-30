package com.tara.bolchi;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** "Reply as me": screenshots of a chat (or a copied message) go to her AI when she taps, and three answers in her own way of writing come back. Her side of the chat shows it how she writes. */
public class LikeActivity extends Sheet {
    private static final int PICK = 3;
    private final List<Uri> pictures = new ArrayList<>();
    private final List<String> seen = new ArrayList<>();
    private String copied;
    private TextView note, go;
    private LinearLayout out;
    private EditText mine;
    private int job;

    private static File file(Context c) { return new File(c.getNoBackupFilesDir(), "mystyle.txt"); }

    /** The messages of her own that she pasted as examples; "" when none. */
    static String samples(Context c) {
        try (java.io.InputStream in = new java.io.FileInputStream(file(c))) { byte[] d = bytes(in, 20000); return d == null ? "" : new String(d, "UTF-8"); } catch (Exception e) { return ""; }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        col.addView(text("Reply as me", 22, INK));
        if (off(Smart.LIKE)) { col.addView(text("This is switched off in the Bolchi app.", 15, MUTED)); return; }
        col.addView(text("Take a screenshot of the chat and choose it here. Your own messages in it show the AI how you write to this person.", 15, INK));
        col.addView(button("\uD83D\uDDBC  Choose a screenshot (up to 3)", true, new View.OnClickListener() { @Override public void onClick(View v) { pick(); } }));
        col.addView(button("Use the message I copied", false, new View.OnClickListener() { @Override public void onClick(View v) { takeCopied(); } }));
        note = text("", 15, MUTED);
        col.addView(note);
        go = button("", true, new View.OnClickListener() { @Override public void onClick(View v) { write(); } });
        go.setVisibility(View.GONE);
        out = new LinearLayout(this);
        out.setOrientation(LinearLayout.VERTICAL);
        col.addView(out);
        col.addView(go);                 // under the replies: "Write 3 others"
        col.addView(text("How I write (you can leave this empty)", 16, INK));
        col.addView(text("Paste 5 to 10 of your own messages. They stay on this phone and go along to your AI only when you tap Send here, or when Bolchi writes a message to a contact for you.", 13, MUTED));
        mine = field();
        mine.setMinLines(3);
        mine.setText(samples(this));
        col.addView(mine);
        col.setFocusableInTouchMode(true);
        col.requestFocus();
        shared(getIntent());
    }

    /** A screenshot shared to Bolchi straight from the phone's screenshot bar. */
    private void shared(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        Uri u = null;
        try { Object o = i.getParcelableExtra(Intent.EXTRA_STREAM); if (o instanceof Uri) u = (Uri) o; } catch (Throwable ignored) { /* not a picture */ }
        if (fine(u)) { pictures.add(u); ready(); }
    }

    private static boolean fine(Uri u) { return u != null && "content".equals(u.getScheme()) && !String.valueOf(u.getAuthority()).contains("com.tara.bolchi"); }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, PICK); } catch (Exception e) { note.setText("No picture app opened."); }
    }

    @Override
    protected void onActivityResult(int what, int result, Intent data) {
        super.onActivityResult(what, result, data);
        if (what != PICK || result != RESULT_OK || data == null || note == null) return;
        pictures.clear();
        ClipData c = data.getClipData();
        for (int k = 0; c != null && k < c.getItemCount() && pictures.size() < 3; k++) if (fine(c.getItemAt(k).getUri())) pictures.add(c.getItemAt(k).getUri());
        if (pictures.isEmpty() && fine(data.getData())) pictures.add(data.getData());
        if (!pictures.isEmpty()) ready();
    }

    private void ready() {
        copied = null;
        fresh();
        if (pref("aikey").trim().isEmpty()) { note.setText("A screenshot needs a Google AI key. Save one in the Bolchi app. A copied message works with any of your AI keys."); go.setVisibility(View.GONE); return; }
        note.setText((pictures.size() == 1 ? "This sends the screenshot" : "This sends the " + pictures.size() + " screenshots") + " to Google's AI with your own key. The other person's messages are in it too, so do it only when that is fine.");
        go.setText("Send it and write 3 replies");
        go.setVisibility(View.VISIBLE);
    }

    private void takeCopied() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData c = cm == null ? null : cm.getPrimaryClip();
        if (c != null && android.os.Build.VERSION.SDK_INT >= 24 && c.getDescription().getExtras() != null && c.getDescription().getExtras().getBoolean("android.content.extra.IS_SENSITIVE")) { note.setText("What you copied is marked as a password. It is not read."); return; }
        CharSequence t = c == null || c.getItemCount() == 0 ? null : c.getItemAt(0).getText();
        if (t == null || t.toString().trim().isEmpty()) { note.setText("Copy the message first, then tap again."); return; }
        if (t.length() > 6000) { note.setText("This message is too long (over 6,000 letters)."); return; }
        pictures.clear();
        copied = t.toString().trim();
        fresh();
        String s = copied.replaceAll("\\s+", " ");
        note.setText("\u201C" + (s.length() > 90 ? s.substring(0, 90) + "\u2026" : s) + "\u201D\nThis sends it to your AI service." + (mine.getText().toString().trim().isEmpty() ? " Without your own messages below, the AI can only guess how you write." : ""));
        go.setText("Send it and write 3 replies");
        go.setVisibility(View.VISIBLE);
    }

    private void fresh() { job++; seen.clear(); out.removeAllViews(); }

    private void keepSamples() {
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(file(this))) { String t = mine.getText().toString(); o.write((t.length() > 4000 ? t.substring(0, 4000) : t).getBytes("UTF-8")); } catch (Exception ignored) { /* they are asked for again */ }
    }

    private void write() {
        keepSamples();
        final int j = ++job;
        final String key = pref("aikey"), text = copied, how = mine.getText().toString();
        final List<Uri> p = new ArrayList<>(pictures);
        final List<String> had = new ArrayList<>(seen);
        go.setVisibility(View.GONE);
        note.setText("Reading and writing\u2026 it takes a few seconds.");
        new Thread(new Runnable() { @Override public void run() {
            List<String> r = null;
            String bad = null;
            try {
                Converter.useExtraKeys(getSharedPreferences("bolchi", MODE_PRIVATE));
                if (text != null) r = AiHelp.asMe(text, how, had, key);
                else { List<byte[]> d = new ArrayList<>(); for (Uri u : p) d.add(small(LikeActivity.this, u)); r = AiHelp.asMe(d, how, had, key); }
            } catch (Throwable e) { bad = AiHelp.why(e); }
            final List<String> got = r;
            final String why = bad;
            runOnUiThread(new Runnable() { @Override public void run() {
                if (j != job || isFinishing()) return;
                go.setText(why != null ? "Try again" : "Write 3 others");
                go.setVisibility(View.VISIBLE);
                if (why != null) { note.setText(why); return; }
                show(got);
            } });
        } }).start();
    }

    private void show(List<String> got) {
        out.removeAllViews();
        note.setText((got.get(0).isEmpty() ? "" : "What they want: " + got.get(0) + "\n") + "Tap one. It waits above the keys in the chat, and you send it yourself.");
        for (int i = 1; i < got.size(); i++) {
            final String t = got.get(i);
            seen.add(t);
            TextView v = text(t, 17, INK);
            v.setBackground(shape(CARD, LINE, dp(12), dp(1)));
            v.setPadding(dp(12), dp(12), dp(12), dp(12));
            v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { copy(t); Handoff.put("Your reply:", t); finish(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(3), 0, dp(4));
            out.addView(v, lp);
        }
    }

    @Override protected void onPause() { super.onPause(); if (mine != null) keepSamples(); }
}
