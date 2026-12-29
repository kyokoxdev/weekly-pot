package app.weeklypot;

import java.time.LocalDate;

/** One entry in the side pot. */
final class Extra {
    final long id;
    final long amount;
    final String note;
    final LocalDate day;

    Extra(long id, long amount, String note, LocalDate day) {
        this.id = id;
        this.amount = amount;
        this.note = note;
        this.day = day;
    }
}
