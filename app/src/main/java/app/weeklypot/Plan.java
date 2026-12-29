package app.weeklypot;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** The weekly plan: week n puts in n times the step. Nothing here touches Android. */
final class Plan {
    static final long DEFAULT_STEP = 10_000L;
    static final int DEFAULT_WEEKS = 52;
    static final long MAX_AMOUNT = 1_000_000_000L;
    static final int MAX_WEEKS = 520;

    final LocalDate start;
    final long step;
    final int weeks;

    Plan(LocalDate start, long step, int weeks) {
        if (start == null) throw new IllegalArgumentException("start");
        if (step < 1 || step > MAX_AMOUNT) throw new IllegalArgumentException("step " + step);
        if (weeks < 1 || weeks > MAX_WEEKS) throw new IllegalArgumentException("weeks " + weeks);
        this.start = start;
        this.step = step;
        this.weeks = weeks;
    }

    static Plan startingOn(LocalDate day) {
        return new Plan(day, DEFAULT_STEP, DEFAULT_WEEKS);
    }

    /** What week {@code week} asks for. Week 1 is one step, week 2 two steps, and so on. */
    long amountFor(int week) {
        return step * week;
    }

    /** What the whole plan adds up to if every week is put in at today's step. */
    long planTotal() {
        return step * weeks * (weeks + 1L) / 2L;
    }

    /** The week {@code day} falls in: 0 or less before the start, above {@link #weeks} after the end. */
    int weekOn(LocalDate day) {
        long days = ChronoUnit.DAYS.between(start, day);
        return (int) Math.floorDiv(days, 7L) + 1;
    }

    LocalDate firstDayOf(int week) {
        return start.plusDays((week - 1L) * 7L);
    }

    LocalDate lastDayOf(int week) {
        return firstDayOf(week).plusDays(6);
    }
}
