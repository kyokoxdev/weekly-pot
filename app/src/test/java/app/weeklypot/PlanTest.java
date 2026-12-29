package app.weeklypot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

public class PlanTest {
    private static final LocalDate START = LocalDate.of(2026, 12, 29);
    private final Plan plan = Plan.startingOn(START);

    private static Snapshot at(Plan plan, LocalDate day, int... paidWeeks) {
        TreeMap<Integer, Long> paid = new TreeMap<>();
        for (int week : paidWeeks) paid.put(week, plan.amountFor(week));
        return new Snapshot(plan, paid, new ArrayList<Extra>(), day);
    }

    @Test
    public void eachWeekAsksForOneStepMore() {
        assertEquals(10_000, plan.amountFor(1));
        assertEquals(20_000, plan.amountFor(2));
        assertEquals(520_000, plan.amountFor(52));
        long sum = 0;
        for (int week = 1; week <= 52; week++) sum += plan.amountFor(week);
        assertEquals(13_780_000, sum);
        assertEquals(sum, plan.planTotal());
        assertEquals(1_000_000_000L * 520 * 521 / 2, new Plan(START, Plan.MAX_AMOUNT, 520).planTotal());
    }

    @Test
    public void weeksTurnOverEverySevenDaysAcrossTheNewYear() {
        assertEquals(0, plan.weekOn(START.minusDays(1)));
        assertEquals(0, plan.weekOn(START.minusDays(7)));
        assertEquals(-1, plan.weekOn(START.minusDays(8)));
        assertEquals(1, plan.weekOn(START));
        assertEquals(1, plan.weekOn(LocalDate.of(2027, 1, 4)));
        assertEquals(2, plan.weekOn(LocalDate.of(2027, 1, 5)));
        assertEquals(52, plan.weekOn(plan.lastDayOf(52)));
        assertEquals(53, plan.weekOn(plan.lastDayOf(52).plusDays(1)));
        for (int week = 1; week <= 520; week++) {
            assertEquals(week, plan.weekOn(plan.firstDayOf(week)));
            assertEquals(week, plan.weekOn(plan.lastDayOf(week)));
        }
    }

    @Test
    public void thisWeekIsDueBeforeMissedOnes() {
        LocalDate week4 = plan.firstDayOf(4);
        Snapshot s = at(plan, week4, 2);
        assertEquals(4, s.dueWeek);
        assertEquals(2, s.missedWeeks);
        assertEquals(40_000, s.missedAmount);
        assertEquals(1, at(plan, week4, 2, 4).dueWeek);
        assertEquals(3, at(plan, week4, 1, 2, 4).dueWeek);
        assertEquals(0, at(plan, week4, 1, 2, 3, 4).dueWeek);
    }

    @Test
    public void nothingIsDueBeforeTheStartAndMissedWeeksStayDueAfterTheEnd() {
        assertEquals(0, at(plan, START.minusDays(3)).dueWeek);
        Plan two = new Plan(START, 10_000, 2);
        Snapshot after = at(two, START.plusDays(60), 1);
        assertEquals(2, after.dueWeek);
        assertEquals(1, after.missedWeeks);
        assertEquals(20_000, after.missedAmount);
    }

    @Test
    public void totalsAddTheRecordedAmountsAndTheSidePot() {
        TreeMap<Integer, Long> paid = new TreeMap<>();
        paid.put(1, 10_000L);
        paid.put(2, 20_000L);
        List<Extra> extras = new ArrayList<>();
        extras.add(new Extra(1, 55_000, "", START));
        extras.add(new Extra(2, 1, "", START));
        Snapshot s = new Snapshot(new Plan(START, 50_000, 52), paid, extras, START);
        assertEquals(30_000, s.weeklyTotal);
        assertEquals(55_001, s.sideTotal);
        assertEquals(85_001, s.total());
        assertEquals("a recorded week keeps its amount", 20_000, s.amountOf(2));
        assertEquals("an open week uses the new step", 150_000, s.amountOf(3));
    }

    @Test
    public void moneyIsWrittenAndReadBack() {
        assertEquals("10,000\u00A0\u20AB", Money.format(10_000));
        assertEquals("0\u00A0\u20AB", Money.format(0));
        assertEquals("13,780,000", Money.digits(13_780_000));
        assertEquals(1_250_000, Money.parse("1,250,000"));
        assertEquals(50_000, Money.parse("50.000 \u20AB"));
        assertEquals(0, Money.parse(""));
        assertEquals(7, Money.parse("0007"));
        assertEquals(999_999_999_999L, Money.parse("99999999999999999999999999"));
    }

    @Test
    public void impossiblePlansAreRefused() {
        long[][] wrong = {{0, 52}, {-1, 52}, {Plan.MAX_AMOUNT + 1, 52}, {10_000, 0}, {10_000, 521}};
        for (long[] w : wrong) {
            try {
                new Plan(START, w[0], (int) w[1]);
                fail(w[0] + " " + w[1]);
            } catch (IllegalArgumentException expected) {
                // Refused, as it should be.
            }
        }
    }
}
