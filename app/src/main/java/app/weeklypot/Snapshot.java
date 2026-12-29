package app.weeklypot;

import java.time.LocalDate;
import java.util.List;
import java.util.SortedMap;

/** The plan and the records read together, with the sums and the next step worked out. */
final class Snapshot {
    final Plan plan;
    final SortedMap<Integer, Long> paid;
    final List<Extra> extras;
    /** The week today falls in, see {@link Plan#weekOn}. */
    final int currentWeek;
    final long weeklyTotal;
    final long sideTotal;
    /** Weeks before the current one that have not been put in, and what they add up to. */
    final int missedWeeks;
    final long missedAmount;
    /** The week the main button puts in: this week first, then the oldest missed one. 0 when nothing is due. */
    final int dueWeek;

    Snapshot(Plan plan, SortedMap<Integer, Long> paid, List<Extra> extras, LocalDate today) {
        this.plan = plan;
        this.paid = paid;
        this.extras = extras;
        currentWeek = plan.weekOn(today);

        long weekly = 0;
        for (long amount : paid.values()) weekly += amount;
        weeklyTotal = weekly;

        long side = 0;
        for (Extra extra : extras) side += extra.amount;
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

    /** What a week shows: the recorded amount once it is in, the planned one before that. */
    long amountOf(int week) {
        Long recorded = paid.get(week);
        return recorded != null ? recorded : plan.amountFor(week);
    }
}
