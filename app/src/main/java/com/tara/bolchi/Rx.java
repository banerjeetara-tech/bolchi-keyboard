package com.tara.bolchi;

import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Every search pattern of the smart offers is prepared once and kept: preparing it again after each word would cost more than the search itself. */
final class Rx {
    private Rx() { }

    private static final ConcurrentHashMap<String, Pattern> KEPT = new ConcurrentHashMap<>();

    static Pattern of(String p) {
        Pattern x = KEPT.get(p);
        if (x == null) { x = Pattern.compile(p); KEPT.put(p, x); }
        return x;
    }
}
