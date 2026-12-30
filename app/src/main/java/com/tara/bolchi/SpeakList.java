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
        while (m.find()) k.add(new int[] {m.start(), m.end()});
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
            if (x.isEmpty() || i + 1 < k.size() && x.split(" ").length < 2 && x.length() < 4)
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
