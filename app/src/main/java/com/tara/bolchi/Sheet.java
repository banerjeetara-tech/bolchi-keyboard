package com.tara.bolchi;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.media.ExifInterface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** The look shared by Bolchi's small screens (photo, voice note, guide): the same colours and buttons as the setup screen. */
abstract class Sheet extends Activity {
    static final int BG = Color.parseColor("#F6ECE0"), INK = Color.parseColor("#2B211A"), MUTED = Color.parseColor("#7A6A5C"), ACCENT = Color.parseColor("#B9502B"), CARD = Color.parseColor("#FFFAF2"), LINE = Color.parseColor("#E6D7C3");
    LinearLayout col;

    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    static GradientDrawable shape(int fill, int stroke, float radius, int width) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (stroke != 0) g.setStroke(width, stroke);
        return g;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(BG);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(18), dp(18), dp(18));
        s.addView(col);
        setContentView(s);
    }

    TextView text(String t, float size, int color) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setPadding(0, dp(4), 0, dp(6));
        return v;
    }

    TextView button(String t, boolean strong, View.OnClickListener run) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(16);
        v.setTextColor(strong ? Color.WHITE : INK);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(10), dp(13), dp(10), dp(13));
        v.setBackground(shape(strong ? ACCENT : CARD, strong ? 0 : LINE, dp(12), dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        v.setLayoutParams(lp);
        v.setOnClickListener(run);
        return v;
    }

    EditText field() {
        EditText e = new EditText(this);
        e.setTextSize(16);
        e.setTextColor(INK);
        e.setGravity(Gravity.TOP);
        e.setMinLines(4);
        e.setMaxLines(12);
        e.setBackground(shape(CARD, LINE, dp(12), dp(1)));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        return e;
    }

    boolean off(String kind) { return !Smart.on(getSharedPreferences("bolchi", MODE_PRIVATE).getString("smartOff", ""), kind); }

    String pref(String name) { return getSharedPreferences("bolchi", MODE_PRIVATE).getString(name, ""); }

    void copy(String t) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Bolchi", t));
        android.widget.Toast.makeText(this, "Copied", android.widget.Toast.LENGTH_SHORT).show();
    }

    /** Reads at most `most` bytes; null when there is more. */
    static byte[] bytes(java.io.InputStream in, int most) throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > most) return null; }
        return b.toByteArray();
    }

    /** The picture the right way up and at most 1600 dots long: enough to read, quick to send. */
    static byte[] small(android.content.Context c, android.net.Uri p) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(p)) { BitmapFactory.decodeStream(in, null, o); }
        int big = Math.max(o.outWidth, o.outHeight);
        if (big <= 0) throw new Converter.UserMessage("This picture cannot be opened");
        o = new BitmapFactory.Options();
        o.inSampleSize = 1;
        while (big / (o.inSampleSize * 2) >= 1600) o.inSampleSize *= 2;
        Bitmap b;
        try (InputStream in = c.getContentResolver().openInputStream(p)) { b = BitmapFactory.decodeStream(in, null, o); }
        if (b == null) throw new Converter.UserMessage("This picture cannot be opened");
        int turn = 0;
        try (InputStream in = c.getContentResolver().openInputStream(p)) {
            int e = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            turn = e == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : e == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : e == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Throwable ignored) { /* no turning mark in the picture */ }
        float f = Math.min(1f, 1600f / Math.max(b.getWidth(), b.getHeight()));
        if (f < 1f || turn != 0) {
            Matrix m = new Matrix();
            m.postScale(f, f);
            m.postRotate(turn);
            b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        }
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 85, s);
        return s.toByteArray();
    }

    /** The word lists, when the keyboard itself has not been opened yet since the phone started. */
    static void loadWords(final android.content.Context c) {
        new Thread(new Runnable() { @Override public void run() {
            try { if (!SpokenEnglish.ready()) SpokenEnglish.load(c.getAssets().open("spoken.txt")); } catch (Throwable ignored) { /* fewer English words are recognised */ }
            try { if (!Words.banglishReady()) Words.loadBanglish(c.getAssets().open("banglish.txt")); if (!Words.ready) Words.load(c.getAssets().open("words.txt")); } catch (Throwable ignored) { /* the caller looks at Words.ready */ }
        } }).start();
    }
}
