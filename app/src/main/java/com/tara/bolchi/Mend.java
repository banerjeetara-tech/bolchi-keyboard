package com.tara.bolchi;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Learns a wrong word from her own repair: she typed "emmai", went back and wrote "Emami". After the second such repair the right word is OFFERED the next time she types the
 * wrong one (never swapped in by itself). Words Bolchi knows, Banglish spellings and words she saved are never taken for a mistake. Kept on the phone only.
 */
public final class Mend {
    private static final int MAX = 300;
    private final LinkedHashMap<String, String> right = new LinkedHashMap<>();      // wrong -> right, learned
    private final Map<String, Integer> repairs = new HashMap<>();                    // "wrong>right" -> how often she repaired it so
    private final Map<String, Integer> ignored = new HashMap<>();                    // offered and not taken
    private String longest = "";
    private boolean cut;

    /** The word that stands before the cursor just before a backspace. */
    public synchronized void deleting(String word) {
        if (word.length() > longest.length()) longest = word;
        cut = true;
    }

    /** A new box or a jump of the cursor: what was being repaired is over. */
    public synchronized void forgetNow() { longest = ""; cut = false; }

    /** A word is finished. True when something new was learned or counted (worth saving). */
    public synchronized boolean finished(String word) {
        String a = longest.toLowerCase(Locale.ROOT), b = word.toLowerCase(Locale.ROOT);
        boolean was = cut;
        forgetNow();
        if (!was || a.length() < 4 || b.length() < 4 || a.equals(b) || b.startsWith(a) || a.charAt(0) != b.charAt(0)) return false;
        if (Math.abs(a.length() - b.length()) > 2 || VoiceEdit.lev(a, b) > 2) return false;
        if (Words.inDictionary(a) || Words.isSaved(a) || Words.inBanglish(a) || Words.isDesi(a)) return false;
        String k = a + ">" + b;
        Integer n = repairs.get(k);
        if (repairs.size() > MAX) repairs.clear();
        repairs.put(k, n == null ? 1 : n + 1);
        if (n != null) { right.remove(a); right.put(a, word); ignored.remove(a); if (right.size() > MAX) right.remove(right.keySet().iterator().next()); }
        return true;
    }

    /** The right word for a wrong one she has repaired twice, or null. */
    public synchronized String rightFor(String word) {
        String r = right.get(word.toLowerCase(Locale.ROOT));
        if (r == null) return null;
        return Character.isUpperCase(word.charAt(0)) ? Character.toUpperCase(r.charAt(0)) + r.substring(1) : r;
    }

    /** It was offered: after four times without a tap it is dropped (she means the word as she types it). */
    public synchronized void offered(String word) {
        String a = word.toLowerCase(Locale.ROOT);
        Integer n = ignored.get(a);
        if (n != null && n >= 3) { right.remove(a); ignored.remove(a); } else ignored.put(a, n == null ? 1 : n + 1);
    }

    public synchronized void taken(String word) { ignored.remove(word.toLowerCase(Locale.ROOT)); }

    public synchronized String save() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : right.entrySet()) b.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        for (Map.Entry<String, Integer> e : repairs.entrySet()) b.append('#').append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        return b.toString();
    }

    public synchronized void load(String s) {
        right.clear(); repairs.clear(); ignored.clear();
        for (String l : s.split("\n")) {
            int i = l.indexOf('\t');
            if (i <= 0 || i == l.length() - 1) continue;
            if (l.charAt(0) != '#') right.put(l.substring(0, i), l.substring(i + 1));
            else try { repairs.put(l.substring(1, i), Integer.parseInt(l.substring(i + 1))); } catch (NumberFormatException ignoredLine) { /* a damaged line */ }
        }
    }
}
