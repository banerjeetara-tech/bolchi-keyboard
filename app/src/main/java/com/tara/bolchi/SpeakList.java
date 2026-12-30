package com.tara.bolchi;

import java.util.*;
import java.util.regex.*;

/**
 * "point one call Samar point two send the file" becomes a numbered list. Null = ordinary
 * dictation.
 */
public final class SpeakList {
    static final String
            N = "(?:one|two|three|four|five|six|seven|eight|nine|ten|to|too|for|\\d{1,2})",
            B = "(?:ek|dui|tin|char|panch|chhoy|choy|sat|aat|at|noy|dosh)";
    private static final String NUMBERS = " one=1 two=2 to=2 too=2 three=3 four=4 for=4 five=5 six=6 seven=7 eight=8 nine=9 ten=10 1=1 2=2 3=3 4=4 5=5 6=6 7=7 8=8 9=9 10=10 ".replace(" ", "  ");
    static final Pattern MK =
            Pattern.compile(
                    "(?:^|(?<= ))(?:point (?:number )?"
                            + N
                            + "|(?:first|second|third|fourth|fifth|next|last|final|porer|sesh|shesh|prothom)"
                            + " point(?: is| holo)?)(?=[ ,:])[ ,:]*",
                    Pattern.CASE_INSENSITIVE);

    public static String find(String said) {
        String s = said.trim();
        Matcher m = MK.matcher(s);
        List<int[]> k = new ArrayList<>();
        while (m.find()) {
            // "nine point five percent" is a number; "no point to argue" is no point 2: the numbers must run 1, 2, 3
            String w = m.group().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
            if (Rx.of("(?i)^(percent|per cent|%|lakh|crore|percentage)\\b").matcher(s.substring(m.end())).find()) continue;
            if (w.startsWith("point ")) {
                String n = w.replaceAll("^point (number )?", "");
                int want = k.size() + 1;
                if (NUMBERS.indexOf(" " + n + "=" + want + " ") < 0) continue;
                if (Rx.of("(?i)(\\d|zero|one|two|three|four|five|six|seven|eight|nine|ten|ek|dui|tin|char|panch|noy|dosh|no|the|this|that)$").matcher(s.substring(0, m.start()).trim()).find()
                        && s.substring(0, m.start()).trim().length() > 0 && want == 1) continue;
            } else if (k.isEmpty() && !w.matches("(first|prothom|1st).*")) continue;
            k.add(new int[] {m.start(), m.end()});
        }
        if (k.size() < 2) return null;
        String intro = s.substring(0, k.get(0)[0]).trim();
        StringBuilder b = new StringBuilder();
        if (!intro.isEmpty()) {
            if (intro.split(" ").length > 8) return null;
            b.append(cap(intro.replaceAll("[ ,:]+$", ""))).append(":\n");
        }
        for (int i = 0; i < k.size(); i++) {
            String x =
                    s.substring(k.get(i)[1], i + 1 < k.size() ? k.get(i + 1)[0] : s.length())
                            .trim()
                            .replaceAll("(,| and| then| ar| aar)$", "")
                            .trim();
            if (x.isEmpty() || i + 1 < k.size() && x.length() < 2)
                return null;
            if (i > 0) b.append('\n');
            b.append(i + 1).append(". ").append(cap(x));
        }
        return b.toString();
    }

    static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
