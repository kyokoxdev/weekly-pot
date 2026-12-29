package app.weeklypot;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Writes and reads whole amounts of Vietnamese dong. */
final class Money {
    private Money() {}

    static String digits(long amount) {
        return new DecimalFormat("#,##0", new DecimalFormatSymbols(Locale.US)).format(amount);
    }

    static String format(long amount) {
        return digits(amount) + "\u00A0\u20AB";
    }

    /** Reads the digits out of what was typed. Empty gives 0; anything too long is cut to 12 digits. */
    static long parse(CharSequence typed) {
        long value = 0;
        int used = 0;
        for (int i = 0; i < typed.length() && used < 12; i++) {
            int digit = Character.digit(typed.charAt(i), 10);
            if (digit < 0) continue;
            value = value * 10 + digit;
            if (value > 0) used++;
        }
        return value;
    }
}
