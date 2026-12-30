package com.tara.bolchi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Rahul ke bolo kal sokale report ta pathate", "tell Rahul to send the report tomorrow": who is meant (only somebody in her phone book) and what is to be said. Pure Java, no internet.
 * No contact with that name = null: "amake bolo", "take bole dao" and ordinary messages give no offer.
 */
final class WhomTo {
    private WhomTo() { }

    static final class Hit {
        final List<String> names = new ArrayList<>();       // the phone book names that fit, best first
        String say = "";                                    // what is to be said, in her words
    }

    private static final String TELL = "(?:bolo|bol|bole|boliye|bolun|bolte|janao|janie|janiye|janan|likho|lekho|likhe|message|msg|whatsapp|text|ping|khobor|batao|bata|bolna|kaho|likh)";
    /** "Rahul ke bolo (je) ...", "Rahul ko bol do ki ..." */
    private static final Pattern BN = Pattern.compile("^(?:(?:ektu|please|accha|achha|oi)\\s+)?([\\p{L}'.]+(?:\\s+[\\p{L}'.]+){0,3}?)[\\s-]*(?:ke|k|ko|re)\\s+(?:ektu\\s+|ekta\\s+)?" + TELL
            + "(?:\\s+(?:dao|dio|deo|diyo|den|din|do|dena|dijiye|koro|kore|korun|pathao|pathiye|send|likho))*(?:\\s+(?:je|ki|that))?[\\s,:-]+(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    /** "tell Rahul to ...", "message Rahul that ..." */
    private static final Pattern EN = Pattern.compile("^(?:please\\s+)?(?:tell|ask|message|msg|text|whatsapp|inform|ping|write to|send a message to)\\s+([\\p{L}'.]+(?:\\s+[\\p{L}'.]+){0,3}?)(\\s+(?:to|that|about|not to|if|whether)\\b|\\s*[,:-])\\s*(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final java.util.Set<String> TITLE = new java.util.HashSet<>(java.util.Arrays.asList("didi di dada da bhai bhaiya sir madam maam mam ma'am babu mr mrs ms dr kaku kaki mama mami mashi pishi boudi ji uncle aunty auntie".split(" ")));

    /** The phone book, taken apart once when it is read (off the typing thread): looking a name up is then quick, also with thousands of names. */
    static final class Book {
        final List<String> names;
        private final String[][] words, sounds;
        private String askedFor;
        private List<String> found;
        Book(Collection<String> all) {
            names = new ArrayList<>(all);
            words = new String[names.size()][];
            sounds = new String[names.size()][];
            for (int i = 0; i < words.length; i++) {
                words[i] = names.get(i).toLowerCase(Locale.ROOT).split("[^\\p{L}']+");
                sounds[i] = new String[words[i].length];
                for (int k = 0; k < words[i].length; k++) sounds[i][k] = sounds(words[i][k]);
            }
        }
        synchronized List<String> look(String spoken) {
            if (!spoken.equals(askedFor)) { found = match(spoken, this); askedFor = spoken; }
            return found;
        }
    }

    /** A quick look first: nearly every message stops here. */
    private static boolean maybe(String l) {
        return l.contains("ke ") || l.contains("k ") || l.contains("ko ") || l.contains("re ") || l.startsWith("tell ") || l.startsWith("ask ") || l.startsWith("message ") || l.startsWith("msg ") || l.startsWith("text ") || l.startsWith("whatsapp ")
                || l.startsWith("inform ") || l.startsWith("ping ") || l.startsWith("write to ") || l.startsWith("send a message ") || l.startsWith("please ");
    }

    static Hit find(String said, Book book) {
        if (said == null || book == null || book.names.isEmpty() || said.length() > 700 || !maybe(said.trim().toLowerCase(Locale.ROOT))) return null;
        String t = said.trim().replaceAll("[\\s.?!\u0964]+$", "");
        if (t.length() < 10 || t.length() > 600) return null;
        Matcher m = BN.matcher(t);
        // the shortest name that fits is tried first: "Rahul Das ke bolo" reads the longer one when "Rahul" is not followed by "ke"
        String name = null, say = null;
        if (m.matches()) { name = m.group(1); say = m.group(2); }
        else {
            m = EN.matcher(t);
            if (m.matches()) { name = m.group(1); String link = m.group(2).trim(); say = link.matches("(?i)to|that|[,:-]") ? m.group(3) : link + " " + m.group(3); }
        }
        if (name == null || say.trim().split("\\s+").length < 2) return null;
        List<String> who = book.look(name.toLowerCase(Locale.ROOT));
        if (who.isEmpty()) return null;
        Hit h = new Hit();
        h.names.addAll(who);
        h.say = say.trim();
        return h;
    }

    /** Phone book names for a spoken name, best first, at most four. Every spoken word (a title like didi aside) must be a word of the name. */
    private static List<String> match(String spoken, Book book) {
        List<String> want = new ArrayList<>();
        for (String w : spoken.toLowerCase(Locale.ROOT).split("[^\\p{L}']+")) if (!w.isEmpty()) want.add(w);
        List<String> plain = new ArrayList<>();
        for (String w : want) if (!TITLE.contains(w)) plain.add(w);
        List<String> out = new ArrayList<>();
        for (int round = 0; round < 3 && out.isEmpty(); round++) {
            List<String> need = round == 0 ? want : plain;           // "Rina didi" as she saved it, then Rina alone, then the way it sounds
            if (need.isEmpty() || (need.size() == 1 && need.get(0).length() < (round == 0 ? 2 : 3))) continue;
            List<int[]> found = new ArrayList<>();
            List<String> names = book.names;
            List<String> heard = new ArrayList<>();
            for (String w : need) heard.add(sounds(w));
            for (int i = 0; i < names.size(); i++) {
                String[] have = round < 2 ? book.words[i] : book.sounds[i];
                boolean all = true;
                for (String w : round < 2 ? need : heard) {
                    boolean one = false;
                    for (String h : have) if (h.equals(w) && (round < 2 || w.length() > 2)) one = true;
                    if (!one) { all = false; break; }
                }
                if (all) found.add(new int[]{i, have.length});
            }
            found.sort((a, b) -> a[1] != b[1] ? a[1] - b[1] : names.get(a[0]).compareToIgnoreCase(names.get(b[0])));
            for (int[] f : found) if (out.size() < 4) out.add(names.get(f[0]));
        }
        return out;
    }

    /** One spelling for names that sound alike: Samor / Samar, Debashish / Debasish, Sourav / Sourabh. */
    static String sounds(String w) {
        String s = w.replaceAll("[^a-z]", "").replace("sh", "s").replace("bh", "v").replace("w", "v").replace("b", "v").replace("ph", "f").replace("th", "t").replace("dh", "d").replace("kh", "k").replace("gh", "g").replace("ch", "c").replace("jh", "j")
                .replace("z", "j").replace("y", "i").replace("ck", "k").replace("q", "k").replaceAll("(.)\\1+", "$1");
        if (s.isEmpty()) return s;
        String first = s.substring(0, 1).replaceAll("[oa]", "a").replaceAll("[iey]", "i");
        return first + s.substring(1).replaceAll("[aeiou]+", "a").replaceAll("a$", "");
    }

    /** The number the way WhatsApp's link wants it: with the country, digits only. Null when it is no mobile or landline number of a person (short codes). */
    static String number(String n) {
        if (n == null) return null;
        String t = n.trim();
        boolean plus = t.startsWith("+");
        String d = t.replaceAll("[^0-9]", "");
        if (plus) return d.length() >= 8 && d.length() <= 15 ? d : null;
        if (d.startsWith("00")) { d = d.substring(2); return d.length() >= 8 && d.length() <= 15 ? d : null; }
        if (d.length() == 11 && d.startsWith("0")) d = d.substring(1);
        if (d.length() == 10) return d.charAt(0) >= '6' ? "91" + d : null;
        if (d.length() == 12 && d.startsWith("91")) return d;
        return null;
    }
}
