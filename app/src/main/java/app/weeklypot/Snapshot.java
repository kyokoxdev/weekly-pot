package app.weeklypot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.SortedMap;

/** The plan and the records read together, with the sums and the next step worked out. */
final class Snapshot {
    final Plan plan;
    final SortedMap<Integer, Entry> paid;
    final List<Entry> extras;
    /** The week today falls in, see {@link Plan#weekOn}. */
    final int currentWeek;
    final long weeklyTotal;
    final long sideTotal;
    /** Weeks before the current one that have not been put in, and what they add up to. */
    final int missedWeeks;
    final long missedAmount;
    /** The week the main button puts in: this week first, then the oldest missed one. 0 when nothing is due. */
    final int dueWeek;

    Snapshot(Plan plan, SortedMap<Integer, Entry> paid, List<Entry> extras, LocalDate today) {
        this.plan = plan;
        this.paid = paid;
        this.extras = extras;
        currentWeek = plan.weekOn(today);

        long weekly = 0;
        for (Entry week : paid.values()) weekly += week.amount;
        weeklyTotal = weekly;

        long side = 0;
        for (Entry extra : extras) side += extra.amount;
        sideTotal = side;

        int missed = 0;
        int oldestMissed = 0;
        long missing = 0;
        for (int week = 1; week < currentWeek && week <= plan.weeks; week++) {
            if (paid.containsKey(week)) continue;
            if (oldestMissed == 0) oldestMissed = week;
            missed++;
            missing += plan.amountFor(week);
        }
        missedWeeks = missed;
        missedAmount = missing;

        boolean inPlan = currentWeek >= 1 && currentWeek <= plan.weeks;
        dueWeek = inPlan && !paid.containsKey(currentWeek) ? currentWeek : oldestMissed;
    }

    long total() {
        return weeklyTotal + sideTotal;
    }

    boolean isEmpty() {
        return paid.isEmpty() && extras.isEmpty();
    }

    /** What everything recorded would add up to after a change of currency, see {@link Entry#amountIn}. */
    long totalIn(Unit to, BigDecimal rate) {
        long sum = 0;
        for (Entry week : paid.values()) sum = Math.addExact(sum, week.amountIn(plan.unit, to, rate));
        for (Entry extra : extras) sum = Math.addExact(sum, extra.amountIn(plan.unit, to, rate));
        return sum;
    }

    /** What the weeks up to {@code week} have really put in. */
    long savedThrough(int week) {
        long sum = 0;
        for (Entry entry : paid.headMap(week + 1).values()) sum += entry.amount;
        return sum;
    }

    /** Where the line of real savings ends: this week, or a later one that is already in. */
    int lastSavedWeek() {
        int last = Math.max(0, Math.min(plan.weeks, currentWeek));
        return paid.isEmpty() ? last : Math.max(last, paid.lastKey());
    }

    /** What a week shows: the recorded amount once it is in, the planned one before that. */
    long amountOf(int week) {
        Entry recorded = paid.get(week);
        return recorded != null ? recorded.amount : plan.amountFor(week);
    }
}
