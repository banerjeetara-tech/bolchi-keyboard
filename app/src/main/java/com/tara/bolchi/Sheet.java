package com.tara.bolchi;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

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
}
