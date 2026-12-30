package com.tara.bolchi;

import java.util.*;

/** the word after "good", "shubho", "happy", "merry" that fits the clock and the date. */
public final class KnowsDay {
    static final int[][] D = {
        {1230, 107}, {124, 126}, {213, 214}, {307, 308}, {813, 815}, {904, 905}, {1113, 1114}
    };
    static final String[] W = {
        "New Year",
        "Republic Day",
        "Valentine's Day",
        "Women's Day",
        "Independence Day",
        "Teachers' Day",
        "Children's Day"
    };

    public static String next(String w, Calendar c) {
        int h = c.get(Calendar.HOUR_OF_DAY),
                k = (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DATE);
        w = w.toLowerCase(Locale.ROOT);
        if (w.equals("good"))
            return h < 4
                    ? "night"
                    : h < 12 ? "morning" : h < 16 ? "afternoon" : h < 21 ? "evening" : "night";
        if (w.equals("shubho") || w.equals("subho"))
            return k >= 414 && k <= 416
                    ? "noboborsho"
                    : h < 4
                            ? "ratri"
                            : h < 12 ? "sokal" : h < 16 ? "dupur" : h < 21 ? "sondhya" : "ratri";
        if (w.equals("merry")) return k >= 1220 && k <= 1226 ? "Christmas" : null;
        if (w.equals("happy"))
            for (int i = 0; i < D.length; i++)
                if (D[i][0] <= D[i][1]
                        ? k >= D[i][0] && k <= D[i][1]
                        : k >= D[i][0] || k <= D[i][1]) return W[i];
        return null;
    }
}
