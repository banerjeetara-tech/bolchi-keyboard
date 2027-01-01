package com.tara.bolchi;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.TreeMap;

/**
 * "Save my words" and "Bring them back": her words, habits and settings as one text file. Pure Java: SetupActivity reads and writes the settings and the file.
 * Only what is named here goes into the file. NOT in it, on purpose: the AI and GIF keys, codes from SMS, copied texts that are not pinned, unsent messages, the diary and error notes.
 * Bringing back ADDS to what the phone has (words of both stay, the bigger count wins); only plain settings are taken over from the file.
 */
final class Backup {
    private Backup() {}

    static final String MARK = "bolchi words";
    /** Lists: name, what stands between two entries. Both sides are kept, the phone's own first. */
    static final String[][] LISTS = {{"ownWords", " "}, {"keptWords", " "}, {"myWords", "\n"}, {"myNumbers", "\n"}, {"quickReplies", "\u0001"}, {"clipPins", "\u0001"}};
    /** Learned habits, one "what<mark>result" on a line: both sides are kept; for the same "what" the phone's own stays. "mend" is of this kind too. */
    static final String[][] HABITS = {{"voiceFix", "="}, {"phonPick", "="}};
    /** Taken from the file only where the phone has none yet. */
    static final String[] SMALL = {"slipStats", "recent", "tapDrift"};
    static final String[] TEXTS = {"themeName", "smartOff"};
    static final String[] NUMBERS = {"theme", "mode", "layout", "touchUp", "engineMarks"};
    /** The last four say that a one-time change was already made: without them a fresh app would make it again over her choice. */
    static final String[] SWITCHES = {"hiScript", "bnScript", "autoFix", "aiFix", "langSwitch", "keptCleaned81", "autoOn82", "scriptReset132", "aiFixOn160"};
    /** Where her thumbs land: taken together, from the side that measured more taps. */
    static final String[] TOUCH_COUNTS = {"touchN", "touchNXL", "touchNXR"}, TOUCH_SHIFTS = {"touchBias", "touchBiasXL", "touchBiasXR"};

    /** main = all settings, use = the word memory's own file, live = the word memory as the running keyboard has it ("" = not running). */
    static String write(Map<String, ?> main, Map<String, ?> use, String live, String version, String day) {
        try {
            JSONObject words = new JSONObject();
            for (String[] l : LISTS) copy(main, l[0], words, String.class);
            for (String[] h : HABITS) copy(main, h[0], words, String.class);
            for (String k : SMALL) copy(main, k, words, String.class);
            for (String k : TEXTS) copy(main, k, words, String.class);
            for (String k : NUMBERS) copy(main, k, words, Integer.class);
            for (String k : TOUCH_COUNTS) copy(main, k, words, Integer.class);
            for (String k : TOUCH_SHIFTS) copy(main, k, words, Float.class);
            for (String k : SWITCHES) copy(main, k, words, Boolean.class);
            String kept = text(use, "usage");
            if (kept.isEmpty()) kept = text(main, "usage");
            words.put("usage", counts(kept, live == null ? "" : live));
            copy(use, "mend", words, String.class);
            return new JSONObject().put("what", MARK).put("form", 1).put("version", version).put("saved", day).put("words", words).put("end", true).toString(1);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private static void copy(Map<String, ?> from, String k, JSONObject to, Class<?> kind) throws JSONException {
        Object v = from.get(k);
        if (!kind.isInstance(v)) return;
        to.put(k, v instanceof Float ? (Object) (double) (Float) v : v);
    }

    /** The file read and checked; null when it is something else or not whole. */
    static JSONObject read(String file) {
        try {
            JSONObject o = new JSONObject(file.startsWith("\uFEFF") ? file.substring(1) : file);
            return MARK.equals(o.optString("what")) && o.optInt("form") == 1 && o.optBoolean("end") && o.optJSONObject("words") != null ? o : null;
        } catch (Exception e) { return null; }
    }

    static int words(JSONObject file) { return size(file.optJSONObject("words").optString("usage", ""), file.optJSONObject("words").optString("ownWords", "")); }

    /** How many different words are known: learned ones and counted ones. */
    static int size(String usage, String own) {
        LinkedHashSet<String> all = new LinkedHashSet<>();
        for (String l : usage.split("\n")) { if (l.startsWith("#")) break; int at = l.lastIndexOf(' '); if (at > 0) all.add(l.substring(0, at)); }
        for (String w : own.split(" ")) if (!w.isEmpty()) all.add(w);
        return all.size();
    }

    /** What to write into the settings: value by name. "usage" and "mend" belong in the word memory's own file. */
    static Map<String, Object> bringBack(JSONObject file, Map<String, ?> main, Map<String, ?> use, String live) {
        JSONObject w = file.optJSONObject("words");
        Map<String, Object> out = new LinkedHashMap<>();
        for (String[] l : LISTS) if (w.has(l[0])) out.put(l[0], main.get(l[0]) instanceof String ? join(text(main, l[0]), w.optString(l[0]), l[1]) : w.optString(l[0]));
        for (String[] h : HABITS) if (w.has(h[0])) out.put(h[0], lines(text(main, h[0]), w.optString(h[0]), h[1]));
        for (String k : SMALL) if (w.has(k) && text(main, k).isEmpty()) out.put(k, w.optString(k));
        for (String k : TEXTS) if (w.has(k)) out.put(k, w.optString(k));
        for (String k : NUMBERS) if (w.opt(k) instanceof Integer && w.optInt(k) >= -1 && w.optInt(k) <= (k.equals("touchUp") ? 11 : 100000)) out.put(k, w.optInt(k));
        for (String k : SWITCHES) if (w.opt(k) instanceof Boolean) out.put(k, w.optBoolean(k));
        Object n = main.get("touchN");
        if (w.optInt("touchN") > (n instanceof Integer ? (Integer) n : 0)) {
            for (String k : TOUCH_COUNTS) out.put(k, Math.max(0, w.optInt(k)));
            for (String k : TOUCH_SHIFTS) { double d = w.optDouble(k, 0); out.put(k, Double.isNaN(d) || Math.abs(d) > 40 ? 0f : (float) d); }
        }
        String here = text(use, "usage");
        if (here.isEmpty()) here = text(main, "usage");
        out.put("usage", counts(counts(here, live == null ? "" : live), w.optString("usage", "")));
        if (w.has("mend")) out.put("mend", lines(text(use, "mend"), w.optString("mend"), "\t"));
        return out;
    }

    private static String text(Map<String, ?> m, String k) { Object v = m.get(k); return v instanceof String ? (String) v : ""; }

    private static String join(String a, String b, String between) {
        LinkedHashSet<String> all = new LinkedHashSet<>();
        for (String x : (a + between + b).split(between)) if (!x.trim().isEmpty()) all.add(x);
        StringBuilder s = new StringBuilder();
        for (String x : all) { if (s.length() > 0) s.append(between); s.append(x); }
        return s.toString();
    }

    private static String lines(String own, String more, String mark) {
        LinkedHashMap<String, String> hers = new LinkedHashMap<>(), all = new LinkedHashMap<>();
        for (String l : own.split("\n")) { int at = l.indexOf(mark); if (at > 0) hers.put(l.substring(0, at), l); }
        for (String l : more.split("\n")) { int at = l.indexOf(mark); if (at > 0 && !hers.containsKey(l.substring(0, at))) all.put(l.substring(0, at), l); }
        all.putAll(hers);                                // the phone's own last: when the list is full the keyboard drops the first ones
        StringBuilder s = new StringBuilder();
        for (String l : all.values()) s.append(l).append('\n');
        return s.toString();
    }

    /** Two word memories (`Words.exportUsage`) as one: every word, pair and phrase of both, with the bigger count. */
    static String counts(String a, String b) {
        String[] parts = {"", "#pairs", "#phrases"};
        StringBuilder out = new StringBuilder();
        TreeMap<Integer, LinkedHashMap<String, Integer>> all = new TreeMap<>();
        for (int i = 0; i < 3; i++) all.put(i, new LinkedHashMap<String, Integer>());
        for (String t : new String[]{a, b}) {
            int part = 0;
            for (String l : t.split("\n")) {
                if (l.equals(parts[1])) { part = 1; continue; }
                if (l.equals(parts[2])) { part = 2; continue; }
                int at = Math.max(l.lastIndexOf(' '), l.lastIndexOf('\t'));
                if (at <= 0) continue;
                String key = l.substring(0, at + 1);
                if (part == 2 && key.indexOf('\t') < 0) {                    // the old way of writing a phrase: "one two next 3"
                    String[] p = l.split(" ");
                    if (p.length != 4) continue;
                    key = p[0] + " " + p[1] + "\t" + p[2] + "\t";
                }
                try {
                    int n = Math.max(0, Math.min(1000000, Integer.parseInt(l.substring(at + 1).trim())));
                    Integer had = all.get(part).get(key);
                    if (had == null || had < n) all.get(part).put(key, n);
                } catch (NumberFormatException ignored) { /* a damaged line */ }
            }
        }
        for (int i = 0; i < 3; i++) {
            if (i > 0) out.append(parts[i]).append('\n');
            for (Map.Entry<String, Integer> e : all.get(i).entrySet()) out.append(e.getKey()).append(e.getValue()).append('\n');
        }
        return out.toString();
    }
}
