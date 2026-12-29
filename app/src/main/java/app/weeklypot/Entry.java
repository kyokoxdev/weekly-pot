package app.weeklypot;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One recorded amount: a week of the plan, or an entry in the side pot. */
final class Entry {
    /** The week's number, or the side pot entry's own id. */
    final long id;
    final boolean week;
    /** In the pot's currency. */
    final long amount;
    /** What was recorded in the first place. It differs from {@link #amount} after a change of currency. */
    final long firstAmount;
    final Unit firstUnit;
    final String note;
    final LocalDate day;
    /** File name of the transfer picture, or null. */
    final String proof;

    Entry(long id, boolean week, long amount, long firstAmount, Unit firstUnit, String note, LocalDate day,
            String proof) {
        this.id = id;
        this.week = week;
        this.amount = amount;
        this.firstAmount = firstAmount;
        this.firstUnit = firstUnit;
        this.note = note;
        this.day = day;
        this.proof = proof;
    }

    /**
     * This entry's amount once the pot changes from {@code from} to {@code to}, where one {@code from} buys
     * {@code rate} of {@code to}. An entry first recorded in {@code to} gets exactly that amount back.
     */
    long amountIn(Unit from, Unit to, BigDecimal rate) {
        return firstUnit == to ? firstAmount : Money.convert(amount, from, to, rate);
    }
}
