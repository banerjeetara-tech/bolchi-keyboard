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
        boolean near;                                       // only the sound is alike: asked, not taken for granted
    }

    // ---- "Rahul ke bolo (je) ...", "Rahul ko bol do ki ...": only real orders. "Rahul ke bolechi", "bole diyechi", "message korechilam" tell what happened, "bolte hobe" is said to herself: no offer. ----
    private static final String GIVE = "(?:dao|dio|diyo|deo|din|den|dien|diben|dibi|de|do|dena|dijiye|dijiyega)", DO = "(?:koro|korun|koren|kor|karo|kijiye|kore\\s+" + GIVE + "|kor\\s+" + GIVE + "|kar\\s+" + GIVE + "|pathao|pathan|pathiye\\s+" + GIVE + "|" + GIVE + "|bhejo|bhej\\s+" + GIVE + ")";
    private static final String TELL = "(?:bole\\s*" + GIVE + "|bolo|bolun|bolben|bolio|boldio|boldao|bol\\s+" + GIVE + "|boliye|bolna(?!\\s+mat\\b)|bata\\s+" + GIVE + "|batao|bataiye|kaho|kah\\s+" + GIVE + "|janao|janan|janio|janiye\\s+" + GIVE + "|jana\\s+" + GIVE
            + "|likho|likhun|likhe\\s+" + GIVE + "|likh\\s+" + GIVE + "|(?:message|msg|whatsapp|text|ping|jiggesh|jigges|jiggasa|jiges)\\s+" + DO + "|khobor\\s+" + GIVE + "|pucho|puchho|puch\\s+" + GIVE + ")";
    private static final Pattern ORDER = Pattern.compile("^(?:(?:ektu|please|plz|accha|achha|oi|hi|hey|hello|bolchi)[\\s,]+){0,2}([\\p{L}'.]+(?:\\s+[\\p{L}'.]+){0,3}?)(?:[\\s-]+(ke|k|ko|re)|(?<=\\p{L}{3})(ke|ko))\\s+(?:ektu\\s+|ekta\\s+|ekbar\\s+)?(" + TELL + ")(?=[\\s,:-])(?:\\s+(?:je|that)\\b)?[\\s,:-]+(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ENGLISH = Pattern.compile("^(?:(?:please|pls|plz|hey|bolchi)[\\s,]+)?(tell|ask|message|msg|text|whatsapp|inform|ping|write to|write|send(?: a)? (?:message|msg|text)(?: to)?|send|let)\\s+(.+)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final java.util.Set<String> TITLE = set("didi di dada da bhai bhaiya sir madam maam mam ma'am babu mr mrs ms dr kaku kaki mama mami mashi pishi boudi ji uncle aunty auntie");
    /** Nobody in particular: "sobai ke bolo", "tell me that ...". */
    private static final java.util.Set<String> NOBODY = set("me us you him her them it that this the a an my your our their his everyone everybody all someone somebody anyone people sobai sobaike shobai sobar sabko sab ama amar amay ami amader toma tomar tumi tomader tui to ta tar tader ta o oder uni ei oi eta ota apna apnar apni"
            + " apnader ke ki kake kau keu kono kichu mujhe mujh tum tujh aap us usko un unko is isko in inko hum koi kisi nije nijer kore koro korbo korben korun koren kor koris korio korte karo kar dio dao diyo din");
    private static java.util.Set<String> set(String s) { return new java.util.HashSet<>(java.util.Arrays.asList(s.split(" "))); }

    /** The phone book, taken apart once when it is read (off the typing thread): looking a name up is then quick, also with thousands of names. */
    static final class Book {
        final List<String> names;
        private final String[][] words, sounds;
        private final java.util.HashMap<String, List<String>> found = new java.util.HashMap<>();
        private final java.util.Set<String> near = new java.util.HashSet<>();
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
            List<String> l = found.get(spoken);
            if (l == null) { if (found.size() > 60) { found.clear(); near.clear(); } l = match(spoken, this); found.put(spoken, l); }
            return l;
        }
        synchronized boolean near(String spoken) { return near.contains(spoken); }
    }

    /** A quick look first: nearly every message stops here. */
    private static boolean maybe(String l) {
        return l.contains("ke ") || l.contains("k ") || l.contains("ko ") || l.contains("re ") || l.startsWith("tell ") || l.startsWith("ask ") || l.startsWith("message ") || l.startsWith("msg ") || l.startsWith("text ") || l.startsWith("whatsapp ")
                || l.startsWith("inform ") || l.startsWith("ping ") || l.startsWith("write ") || l.startsWith("send ") || l.startsWith("let ") || l.startsWith("please ") || l.startsWith("pls ") || l.startsWith("plz ") || l.startsWith("hey ") || l.startsWith("bolchi ");
    }

    static Hit find(String said, Book book) {
        if (said == null || book == null || book.names.isEmpty() || said.length() > 700) return null;
        String t = said.trim().replaceAll("[\\s.?!\u0964]+$", "");
        if (t.length() < 10 || t.length() > 600 || !maybe((t.length() > 90 ? t.substring(0, 90) : t).toLowerCase(Locale.ROOT))) return null;
        Matcher m = ORDER.matcher(t);
        String name = null, say = null;
        if (m.matches()) {
            name = m.group(1);
            say = m.group(5);
            if ("ko".equalsIgnoreCase(m.group(2)) || "ko".equalsIgnoreCase(m.group(3))) say = say.replaceFirst("(?i)^ki\\s+", "");       // Hindi "ki" = that; Bengali "ki" = what: "bolo ki korte hobe" keeps it
            if (say.matches("(?is)(mat|na|hobe|hoy|chai|lagbe)\\b\\s*")) return null;
        } else {
            m = ENGLISH.matcher(t);
            if (!m.matches()) return null;
            String verb = m.group(1).toLowerCase(Locale.ROOT);
            String[] w = m.group(2).split("(?<=\\S)\\s+");
            for (int n = Math.min(4, w.length - 1); n > 0 && name == null; n--) {              // the longest name that is in the phone book
                StringBuilder b = new StringBuilder();
                boolean cut = false;
                for (int k = 0; k < n; k++) { b.append(k > 0 ? " " : "").append(w[k].replaceAll("[,:]+$", "")); if (k < n - 1 && w[k].matches(".*[,:]$")) cut = true; }
                if (cut || look(b.toString(), book).isEmpty()) continue;
                name = b.toString();
                StringBuilder r = new StringBuilder();
                for (int k = n; k < w.length; k++) r.append(k > n ? " " : "").append(w[k]);
                say = r.toString();
            }
            if (name == null) return null;
            if (say.matches("(?is)(and|ar|aar|o|&)\\b.*") || book.near(name.toLowerCase(Locale.ROOT)) && Words.ready && Words.isDesi(name.toLowerCase(Locale.ROOT))) return null;        // two people at once; "message kore dio"
            if (verb.equals("let")) { if (!say.matches("(?is)know\\b.*")) return null; say = say.replaceFirst("(?is)^know[\\s,:]*", ""); }
            if (verb.equals("send")) { if (!say.matches("(?is)(a )?(message|msg|text)\\b.*")) return null; say = say.replaceFirst("(?is)^(a )?(message|msg|text)[\\s,:]*", ""); }
            if (verb.equals("write") && !say.matches("(?is)(that|to|saying)\\b.*")) return null;
            say = say.replaceFirst("(?is)^(?:to(?! the\\b)|that|saying|[,:-])\\s+", "");
        }
        if (say.trim().split("\\s+").length < 2) return null;
        List<String> who = look(name, book);
        if (who.isEmpty()) return null;
        Hit h = new Hit();
        h.names.addAll(who);
        h.near = book.near(name.toLowerCase(Locale.ROOT));
        h.say = say.trim();
        return h;
    }

    private static List<String> look(String name, Book book) { return book.look(name.toLowerCase(Locale.ROOT)); }

    static final int MOST = 12;

    /** Phone book names for a spoken name, best first. Every spoken word (a title like didi aside) must be a word of the name. */
    private static List<String> match(String spoken, Book book) {
        List<String> want = new ArrayList<>();
        for (String w : spoken.split("[^\\p{L}']+")) { if (NOBODY.contains(w)) return new ArrayList<>(); if (!w.isEmpty()) want.add(w); }
        List<String> plain = new ArrayList<>(), stem = new ArrayList<>();
        for (String w : want) if (!TITLE.contains(w)) plain.add(w);
        for (String w : plain) { String x = w.length() > 5 ? w.replaceFirst("(di|da|ji|babu)$", "") : w; stem.add(x); }          // "Rinadi"
        List<String> out = new ArrayList<>();
        for (int round = 0; round < 4 && out.isEmpty(); round++) {
            List<String> need = round == 0 ? want : round == 2 ? stem : plain;      // "Rina didi" as she saved it, then Rina alone, "Rinadi", then the way it sounds
            if (need.isEmpty() || need.size() == 1 && need.get(0).length() < (round == 0 ? 2 : round == 3 ? 4 : 3)) continue;
            List<int[]> found = new ArrayList<>();
            List<String> names = book.names, heard = new ArrayList<>();
            for (String w : need) heard.add(sounds(w));
            for (int i = 0; i < names.size(); i++) {
                String[] have = round < 3 ? book.words[i] : book.sounds[i];
                boolean all = true;
                for (int q = 0; q < need.size(); q++) {
                    String w = round < 3 ? need.get(q) : heard.get(q);
                    boolean one = false;
                    for (int k = 0; k < have.length; k++) if (have[k].equals(w) && (round < 3 || w.length() > 2 && book.words[i][k].charAt(0) == need.get(q).charAt(0))) one = true;
                    if (!one) { all = false; break; }
                }
                if (all) found.add(new int[]{i, have.length});
            }
            found.sort((a, b) -> a[1] != b[1] ? a[1] - b[1] : names.get(a[0]).compareToIgnoreCase(names.get(b[0])));
            for (int[] f : found) if (out.size() < MOST) out.add(names.get(f[0]));
            if (round == 3 && !out.isEmpty()) book.near.add(spoken);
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
