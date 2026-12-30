package com.tara.bolchi;

/** A text one of Bolchi's own screens hands to the keyboard (words from a photo): offered above the keys the next time a box is open, never written by itself. In memory only, ten minutes. */
final class Handoff {
    private Handoff() { }

    private static String text, label;
    private static long at;

    static synchronized void put(String label0, String text0) { label = label0; text = text0; at = System.currentTimeMillis(); }

    static synchronized String[] waiting() {
        if (text == null) return null;
        if (System.currentTimeMillis() - at > 10 * 60000L) { text = null; return null; }
        return new String[]{label, text};
    }

    static synchronized long since() { return at; }

    static synchronized void done() { text = null; }
}
