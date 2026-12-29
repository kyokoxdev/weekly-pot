package app.weeklypot;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.Map;

/** The exchange rates on the phone: the downloaded ones, and any the person typed in. */
final class Rates {
    /** How much of one currency buys how much of another, and how fresh that is. */
    static final class Rate {
        final BigDecimal value;
        final LocalDate day;
        final boolean own;

        Rate(BigDecimal value, LocalDate day, boolean own) {
            this.value = value;
            this.day = day;
            this.own = own;
        }

        Rate turned() {
            return new Rate(BigDecimal.ONE.divide(value, MathContext.DECIMAL64), day, own);
        }
    }

    /** By code: how much of that currency one US dollar buys. */
    private final Map<String, Rate> perDollar;
    /** By pair, like "USD VND". */
    private final Map<String, Rate> own;

    Rates(Map<String, Rate> perDollar, Map<String, Rate> own) {
        this.perDollar = perDollar;
        this.own = own;
    }

    static String pair(Unit from, Unit to) {
        return from.code + " " + to.code;
    }

    /** How much {@code to} one {@code from} buys. A typed rate wins. Null when there is no rate. */
    Rate find(Unit from, Unit to) {
        if (from == to) return new Rate(BigDecimal.ONE, null, false);
        Rate typed = own.get(pair(from, to));
        if (typed != null) return typed;
        typed = own.get(pair(to, from));
        if (typed != null) return typed.turned();
        Rate a = perDollar.get(from.code);
        Rate b = perDollar.get(to.code);
        if (a == null || b == null) return null;
        return new Rate(b.value.divide(a.value, MathContext.DECIMAL64), a.day.isBefore(b.day) ? a.day : b.day, false);
    }

    boolean isEmpty() {
        return perDollar.isEmpty();
    }
}
