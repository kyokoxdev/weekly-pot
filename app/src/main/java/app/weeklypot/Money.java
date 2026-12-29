package app.weeklypot;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Writes, reads and converts amounts. Commas group thousands and a point starts the decimals. */
final class Money {
    private static final int LONGEST = 12;

    private Money() {}

    private static DecimalFormat pattern(String pattern) {
        return new DecimalFormat(pattern, new DecimalFormatSymbols(Locale.US));
    }

    /** The bare number, with every decimal the currency has: 10,000 for VND, 12.50 for USD. */
    static String digits(long amount, Unit unit) {
        return pattern(unit.decimals == 0 ? "#,##0" : unit.decimals == 2 ? "#,##0.00" : "#,##0.000")
                .format(BigDecimal.valueOf(amount, unit.decimals));
    }

    static String format(long amount, Unit unit) {
        return digits(amount, unit) + "\u00A0" + unit.sign();
    }

    /** A short form for the chart's axis: 500, 20K, 1.5M. */
    static String brief(double major) {
        String[] names = {"", "K", "M", "B", "T"};
        int step = 0;
        while (major >= 1000 && step < names.length - 1) {
            major /= 1000;
            step++;
        }
        return pattern("0.##").format(major) + names[step];
    }

    /** An exchange rate to six meaningful digits, with none lost from the whole part. */
    static String rate(BigDecimal rate) {
        int whole = Math.max(0, rate.precision() - rate.scale());
        BigDecimal shown = rate.round(new MathContext(Math.max(6, whole), RoundingMode.HALF_UP));
        return pattern("#,##0.###############").format(shown);
    }

    /**
     * Tidies what was typed or pasted: thousands commas in, everything that isn't part of the number out.
     * An unfinished "12." stays, so that the decimals can follow.
     */
    static String clean(CharSequence typed, int decimals) {
        String text = typed.toString();
        int point = text.indexOf('.');
        if (point >= 0 && text.lastIndexOf(',') > text.lastIndexOf('.')) {
            text = text.replace(".", "").replace(',', '.'); // Pasted as 1.234,50.
        } else if (decimals == 0 && text.matches(".*\\.\\d{1,2}(\\D.*)?") && !text.matches(".*\\.\\d{3}.*")) {
            text = text.substring(0, point); // Pasted as 1,234.50 for a currency without decimals.
        }
        StringBuilder whole = new StringBuilder();
        StringBuilder part = new StringBuilder();
        boolean inPart = false;
        for (int i = 0; i < text.length(); i++) {
            int digit = Character.digit(text.charAt(i), 10);
            if (digit >= 0) {
                if (inPart) {
                    if (part.length() < decimals) part.append(digit);
                } else if (whole.length() < LONGEST) {
                    if (whole.length() == 1 && whole.charAt(0) == '0') whole.setLength(0);
                    whole.append(digit);
                }
            } else if (text.charAt(i) == '.' && decimals > 0) {
                inPart = true;
            }
        }
        if (whole.length() == 0 && !inPart) return "";
        if (whole.length() == 0) whole.append('0');
        for (int i = whole.length() - 3; i > 0; i -= 3) whole.insert(i, ',');
        return inPart ? whole.append('.').append(part).toString() : whole.toString();
    }

    /** The number in a cleaned text. Empty is zero. */
    static BigDecimal number(CharSequence typed, int decimals) {
        String text = clean(typed, decimals).replace(",", "");
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        return text.isEmpty() ? BigDecimal.ZERO : new BigDecimal(text);
    }

    /** What was typed, in the currency's smallest part. */
    static long parse(CharSequence typed, Unit unit) {
        return number(typed, unit.decimals).movePointRight(unit.decimals).longValueExact();
    }

    /** Converts at {@code rate}, the {@code to} that one {@code from} buys, rounding halves up. */
    static long convert(long amount, Unit from, Unit to, BigDecimal rate) {
        return BigDecimal.valueOf(amount, from.decimals).multiply(rate)
                .movePointRight(to.decimals).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** The nearest amount with one meaningful digit, like 0.40 for 0.38, and never nothing. */
    static long round(long amount) {
        long place = 1;
        while (amount / place >= 10) place *= 10;
        return Math.max(1, (amount + place / 2) / place * place);
    }
}
