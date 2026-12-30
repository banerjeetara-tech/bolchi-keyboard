package com.tara.bolchi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Texts that were left in a box and never seen sent ("if an app closes while you're typing, one tap brings your message back"). Kept on the phone only (a file that is not backed up), at most five, for six
 * hours. The keyboard never hands over password, private, number, search or address boxes. Pure Java: BolchiIME decides when to call it.
 */
final class Lost {
    static final long KEEP = 6 * 3600 * 1000L, SOON = 5 * 60 * 1000L;
    static final int MOST = 5;

    static final class Text { String app, box, text; long at; boolean offered; }

    private final List<Text> list = new ArrayList<>();

    /** Worth keeping: a real message, not a word or two. */
    static boolean worth(String t) {
        String s = t == null ? "" : t.trim();
        return s.length() >= 20 && s.split("\\s+").length >= 4;
    }

    /** The box holds this text now. True when something changed. An empty or short text means that it was sent or cleared: forgotten. */
    synchronized boolean holds(String app, String box, String text, long now) {
        old(now);
        Text t = find(app, box);
        if (!worth(text)) { if (t == null) return false; list.remove(t); return true; }
        if (text.length() > 6000) text = text.substring(0, 6000);
        if (t != null && t.text.equals(text)) { t.at = now; return false; }
        if (t == null) { t = new Text(); t.app = app; t.box = box; } else list.remove(t);
        t.text = text;
        t.at = now;
        t.offered = false;
        list.add(0, t);
        while (list.size() > MOST) list.remove(list.size() - 1);
        return true;
    }

    synchronized void drop(Text t) { list.remove(t); }

    synchronized void clear() { list.clear(); }

    /** The box was opened again and is empty: its text of a few minutes ago, once. */
    synchronized Text back(String app, String box, long now) {
        old(now);
        Text t = find(app, box);
        if (t == null || t.offered || now - t.at > SOON) return null;
        t.offered = true;
        return t;
    }

    synchronized List<Text> all(long now) { old(now); return new ArrayList<>(list); }

    private Text find(String app, String box) { for (Text t : list) if (t.app.equals(app) && t.box.equals(box)) return t; return null; }

    private void old(long now) { for (int i = list.size() - 1; i >= 0; i--) if (now - list.get(i).at > KEEP || list.get(i).at > now + 60000) list.remove(i); }

    synchronized String save() {
        try {
            JSONArray a = new JSONArray();
            for (Text t : list) a.put(new JSONObject().put("a", t.app).put("b", t.box).put("t", t.text).put("w", t.at).put("o", t.offered));
            return a.toString();
        } catch (Exception e) { return "[]"; }
    }

    synchronized void load(String s, long now) {
        list.clear();
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length() && i < MOST; i++) {
                JSONObject o = a.getJSONObject(i);
                Text t = new Text();
                t.app = o.getString("a"); t.box = o.getString("b"); t.text = o.getString("t"); t.at = o.getLong("w"); t.offered = o.optBoolean("o");
                list.add(t);
            }
        } catch (Exception e) { list.clear(); }
        old(now);
    }
}
