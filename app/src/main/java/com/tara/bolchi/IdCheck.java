package com.tara.bolchi;

import java.util.*;
import java.util.regex.*;

/**
 * spots a mistyped Aadhaar, PAN, IFSC or GST number at the end of a message, by the check built
 * into the number itself. Nothing is stored.
 */
public final class IdCheck {
    static final int[][] DD = new int[10][10], PP = new int[8][10];

    static {
        for (int i = 0; i < 10; i++)
            for (int j = 0; j < 10; j++)
                DD[i][j] =
                        i < 5
                                ? (j < 5 ? (i + j) % 5 : 5 + (i + j) % 5)
                                : (j < 5 ? 5 + ((i - j) % 5 + 5) % 5 : ((i - j) % 5 + 5) % 5);
        int[] p1 = {1, 5, 7, 6, 2, 8, 3, 0, 9, 4};
        for (int j = 0; j < 10; j++) {
            PP[0][j] = j;
            PP[1][j] = p1[j];
        }
        for (int i = 2; i < 8; i++) for (int j = 0; j < 10; j++) PP[i][j] = PP[i - 1][p1[j]];
    }

    static boolean aadhaar(String s) {
        if (s.charAt(0) < '2') return false;
        int c = 0;
        for (int i = 0; i < 12; i++) c = DD[c][PP[i % 8][s.charAt(11 - i) - '0']];
        return c == 0;
    }

    static boolean gst(String s) {
        String a = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        int sum = 0;
        for (int i = 0; i < 14; i++) {
            int v = a.indexOf(s.charAt(i)) * (i % 2 == 0 ? 1 : 2);
            sum += v / 36 + v % 36;
        }
        return a.charAt((36 - sum % 36) % 36) == s.charAt(14);
    }

    static final Pattern
            AAD =
                    Pattern.compile(
                            "\\b(aadh?aa?r|adhaa?r|aadhar|uid)\\b[^0-9]{0,20}((?:\\d{4}[ -]\\d{4}["
                                + " -]\\d{4})|\\d{12})$",
                            Pattern.CASE_INSENSITIVE),
            TOK =
                    Pattern.compile(
                            "\\b(pan|ifsc|gst|gstin|gstn)\\b(?:"
                                + " ?(?:card|code|no|number|num|is|:|-|\\.))*"
                                + " ?\\b([A-Za-z0-9]{10}|[A-Za-z0-9]{11}|[A-Za-z0-9]{15})$",
                            Pattern.CASE_INSENSITIVE);

    /** null = nothing to say; {kind, "ok"} or {kind, "bad", why} */
    public static String[] find(String msg) {
        String t = msg.trim().replaceAll("[.]+$", "");
        if (t.isEmpty() || !Character.isLetterOrDigit(t.charAt(t.length() - 1))) return null;
        if (t.length() > 70) t = t.substring(t.length() - 70);
        Matcher m = AAD.matcher(t);
        if (m.find()
                && (m.group(1) != null
                        || m.group(2).length() == 14
                                && !t.substring(0, m.start())
                                        .toLowerCase()
                                        .matches(".*\\b(a/c|account|acct|card|ac)\\b.*"))) {
            String d = m.group(2).replaceAll("[ -]", "");
            return aadhaar(d)
                    ? new String[] {"Aadhaar", "ok"}
                    : new String[] {
                        "Aadhaar",
                        "bad",
                        d.charAt(0) < '2'
                                ? "it cannot start with " + d.charAt(0)
                                : "one digit looks wrong"
                    };
        }
        // one digit or letter short, or one too many: only when the number is named, and never for a longer slip (she may still be typing)
        m = Rx.of("(?i)\\b(?:aadh?aa?r|adhaa?r|uid)\\b[^0-9]{0,20}((?:\\d[ -]?){10,12}\\d)$").matcher(t);
        if (m.find()) { int n = m.group(1).replaceAll("\\D", "").length(); if (n == 11 || n == 13) return new String[] {"Aadhaar", "bad", "it has " + n + " digits, not 12"}; }
        m = Rx.of("(?i)\\b(pan|ifsc|gst|gstin|gstn)\\b(?: ?(?:card|code|no|number|num|is|:|-|\\.))* ?\\b([a-z0-9]+)$").matcher(t);
        if (m.find() && m.group(2).matches("(?i)(?=(?:.*[a-z]){3})(?=(?:.*\\d){3}).*")) {
            int full = m.group(1).equalsIgnoreCase("pan") ? 10 : m.group(1).equalsIgnoreCase("ifsc") ? 11 : 15, n = m.group(2).length();
            if (Math.abs(n - full) == 1) return new String[] {m.group(1).equalsIgnoreCase("pan") ? "PAN" : full == 11 ? "IFSC" : "GST", "bad", "it has " + n + " letters and digits, not " + full};
        }
        m = TOK.matcher(t);
        if (!m.find()) return null;
        String k = m.group(1) == null ? "" : m.group(1).toLowerCase(),
                s = m.group(2).toUpperCase(Locale.ROOT);
        int dg = 0, lt = 0;
        for (char c : s.toCharArray())
            if (Character.isDigit(c)) dg++;
            else lt++;
        if (dg < (s.length() == 10 ? 2 : s.length() == 11 ? 3 : 5)) return null; // an ordinary word: "pan correction"
        if (s.length() == 10 && (k.equals("pan") || k.isEmpty() && dg >= 3 && lt >= 5 && near(s))) {
            if (!s.matches("[A-Z]{5}\\d{4}[A-Z]")) {
                for (int i = 0; i < 10; i++) {
                    boolean L = i < 5 || i == 9;
                    if (L != Character.isLetter(s.charAt(i)))
                        return new String[] {
                            "PAN",
                            "bad",
                            (L ? "letter" : "digit") + " expected in place of " + s.charAt(i)
                        };
                }
            }
            return "PCHFATBLJG".indexOf(s.charAt(3)) < 0
                    ? new String[] {"PAN", "bad", "the 4th letter cannot be " + s.charAt(3)}
                    : new String[] {"PAN", "ok"};
        }
        if (s.length() == 11
                && (k.equals("ifsc")
                        || k.isEmpty() && s.matches("[A-Z]{4}[0O][A-Z0-9]{6}") && dg >= 3)) {
            if (s.matches("[A-Z]{4}0[A-Z0-9]{6}")) return new String[] {"IFSC", "ok"};
            return new String[] {
                "IFSC",
                "bad",
                s.matches("[A-Z]{4}O.*")
                        ? "zero expected, not the letter O"
                        : "the shape is not right"
            };
        }
        if (s.length() == 15
                && (k.startsWith("gst") || s.matches("\\d{2}[A-Z]{5}\\d{4}[A-Z][A-Z0-9]Z[A-Z0-9]")))
            return s.matches("\\d{2}[A-Z]{5}\\d{4}[A-Z][A-Z0-9]Z[A-Z0-9]") && gst(s)
                    ? new String[] {"GST", "ok"}
                    : new String[] {"GST", "bad", "one character looks wrong"};
        return null;
    }

    static boolean near(String s) {
        int r = 0;
        for (int i = 0; i < 10; i++) if ((i < 5 || i == 9) == Character.isLetter(s.charAt(i))) r++;
        return r >= 9;
    }
}
