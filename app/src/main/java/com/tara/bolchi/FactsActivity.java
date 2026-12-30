package com.tara.bolchi;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/** What she told Bolchi to remember: to read, add and take out. The keyboard uses the same list. */
public class FactsActivity extends Sheet {
    private static Facts mine;
    private static final java.util.concurrent.ExecutorService writer = java.util.concurrent.Executors.newSingleThreadExecutor();

    private static File file(Context c) { return new File(c.getNoBackupFilesDir(), "facts.json"); }

    static synchronized Facts facts(Context c) {
        if (mine != null) return mine;
        Facts f = new Facts();
        try (java.io.InputStream in = new java.io.FileInputStream(file(c))) { byte[] d = bytes(in, 400000); if (d != null) f.load(new String(d, "UTF-8")); } catch (Exception ignored) { /* nothing kept yet */ }
        return mine = f;
    }

    /** Written beside the old file first, so that a phone switched off in the middle loses nothing. */
    static void save(Context c) {
        final String all = facts(c).save();
        final File f = file(c);
        writer.execute(new Runnable() { @Override public void run() {
            File n = new File(f.getPath() + ".new");
            try {
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(n)) { o.write(all.getBytes("UTF-8")); o.getFD().sync(); }
                if (!n.renameTo(f)) { f.delete(); n.renameTo(f); }
            } catch (Exception ignored) { n.delete(); }
        } });
    }

    private LinearLayout list;
    private TextView note;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        col.addView(text("What Bolchi remembers", 22, INK));
        col.addView(text("Type \u201Cmone rakho Rina didi anniversary 14 Feb\u201D anywhere, or add it here. Ask with \u201CRina didi anniversary kobe\u201D. It stays on this phone and goes to nobody. Not for passwords or bank details.", 15, INK));
        if (off(Smart.KEEP)) col.addView(text("This is switched off in the Bolchi app.", 15, ACCENT));
        final EditText e = field();
        e.setMinLines(1);
        e.setHint("Rina didi anniversary 14 Feb");
        col.addView(e);
        note = text("", 14, ACCENT);
        note.setVisibility(View.GONE);
        col.addView(button("Remember this", true, new View.OnClickListener() { @Override public void onClick(View v) {
            String t = e.getText().toString().trim(), k = Facts.asked(t);
            if (k == null) k = Facts.asked("remember " + t);
            note.setVisibility(View.VISIBLE);
            if (k == null) { note.setText("Write what it is and the answer, like \u201Cshoe size 38\u201D. Words like kal or tomorrow mean nothing weeks later, so write the date."); return; }
            if (Facts.secret(k)) { note.setText("Passwords, PINs, card, account and Aadhaar numbers are not kept here."); return; }
            facts(FactsActivity.this).keep(k, System.currentTimeMillis());
            save(FactsActivity.this);
            note.setVisibility(View.GONE);
            e.setText("");
            fill();
        } }));
        col.addView(note);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
        fill();
    }

    private void fill() {
        list.removeAllViews();
        java.util.List<Facts.Fact> all = facts(this).all();
        list.addView(text(all.isEmpty() ? "Nothing yet." : "Tap one to take it out.", 14, MUTED));
        for (final Facts.Fact f : all) {
            final TextView v = text(f.text, 16, INK);
            v.setBackground(shape(CARD, LINE, dp(12), dp(1)));
            v.setPadding(dp(12), dp(11), dp(12), dp(11));
            v.setOnClickListener(new View.OnClickListener() { private boolean sure; @Override public void onClick(View x) {
                if (!sure) { sure = true; v.setText("Take out \u201C" + f.text + "\u201D? Tap again"); return; }
                facts(FactsActivity.this).drop(f);
                save(FactsActivity.this);
                fill();
            } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(2), 0, dp(3));
            list.addView(v, lp);
        }
    }
}
