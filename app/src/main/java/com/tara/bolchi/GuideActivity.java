package com.tara.bolchi;

import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** "How to use Bolchi": the guide as a page in the app. */
public class GuideActivity extends Sheet {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView h = text("How to use Bolchi", 24, INK);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(h);
        col.addView(text(Guide.FIRST, 15, INK));
        for (int i = 0; i < Guide.ALL.length; i++) col.addView(group(Guide.ALL[i]));
        col.addView(text(Guide.LAST, 15, INK));
        col.addView(text("Try any of them here:", 14, MUTED));
        android.widget.EditText e = field();
        e.setHint("Type here");
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setMinLines(2);
        col.addView(e);
        col.setFocusableInTouchMode(true);       // the keyboard does not jump up over the guide
        col.requestFocus();
    }

    LinearLayout group(Guide.Group g) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView n = text(g.name, 19, ACCENT);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        n.setPadding(0, dp(14), 0, dp(4));
        c.addView(n);
        if (!g.note.isEmpty()) c.addView(text(g.note, 14, MUTED));
        for (String[] it : g.items) {
            LinearLayout k = new LinearLayout(this);
            k.setOrientation(LinearLayout.VERTICAL);
            k.setBackground(shape(CARD, LINE, dp(12), dp(1)));
            k.setPadding(dp(12), dp(8), dp(12), dp(8));
            TextView t = text(it[0], 16, INK);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(0, 0, 0, dp(2));
            k.addView(t);
            k.addView(pair("You: ", it[1]));
            k.addView(pair("Bolchi: ", it[2]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(3), 0, dp(3));
            c.addView(k, lp);
        }
        return c;
    }

    private TextView pair(String who, String what) {
        android.text.SpannableString s = new android.text.SpannableString(who + what);
        s.setSpan(new android.text.style.ForegroundColorSpan(MUTED), 0, who.length(), 0);
        TextView t = text("", 15, INK);
        t.setText(s);
        t.setPadding(0, dp(1), 0, dp(1));
        return t;
    }
}
