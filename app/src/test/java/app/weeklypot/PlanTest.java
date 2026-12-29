package app.weeklypot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class PlanTest {
    private static final LocalDate START = LocalDate.of(2026, 12, 29);
    private final Plan plan = Plan.startingOn(START);

    private static Entry entry(long id, long amount) {
        return new Entry(id, true, amount, amount, Unit.VND, "", START, null);
    }

    private static Snapshot at(Plan plan, LocalDate day, int... paidWeeks) {
        TreeMap<Integer, Entry> paid = new TreeMap<>();
        for (int week : paidWeeks) paid.put(week, entry(week, plan.amountFor(week)));
        return new Snapshot(plan, paid, new ArrayList<Entry>(), day);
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
        for (Unit unit : Unit.all()) {
            Plan largest = new Plan(START, unit.most(), 520, unit);
            assertEquals(unit.most() * 135_460, largest.planTotal());
        }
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
        Plan two = new Plan(START, 10_000, 2, Unit.VND);
        Snapshot after = at(two, START.plusDays(60), 1);
        assertEquals(2, after.dueWeek);
        assertEquals(1, after.missedWeeks);
        assertEquals(20_000, after.missedAmount);
    }

    @Test
    public void totalsAddTheRecordedAmountsAndTheSidePot() {
        TreeMap<Integer, Entry> paid = new TreeMap<>();
        paid.put(1, entry(1, 10_000));
        paid.put(2, entry(2, 20_000));
        List<Entry> extras = new ArrayList<>();
        extras.add(entry(1, 55_000));
        extras.add(entry(2, 1));
        Snapshot s = new Snapshot(new Plan(START, 50_000, 52, Unit.VND), paid, extras, START);
        assertEquals(30_000, s.weeklyTotal);
        assertEquals(55_001, s.sideTotal);
        assertEquals(85_001, s.total());
        assertEquals("a recorded week keeps its amount", 20_000, s.amountOf(2));
        assertEquals("an open week uses the new step", 150_000, s.amountOf(3));
    }

    @Test
    public void everyCurrencyKeepsItsDecimals() {
        assertEquals(154, Unit.all().size());
        for (Unit unit : Unit.all()) {
            assertEquals(unit.code, java.util.Currency.getInstance(unit.code).getDefaultFractionDigits(), unit.decimals);
            for (long amount : new long[] {0, 1, 999, 1_234_567, unit.most()}) {
                assertEquals(amount, Money.parse(Money.digits(amount, unit), unit));
                assertEquals(amount, Money.parse(Money.format(amount, unit).replace(unit.code, ""), unit));
            }
        }
        assertEquals("10,000\u00A0\u20AB", Money.format(10_000, Unit.VND));
        assertEquals("12.50\u00A0USD", Money.format(1250, Unit.USD));
        assertEquals("1.005\u00A0KWD", Money.format(1005, Unit.of("KWD")));
        assertEquals("1,000\u00A0JPY", Money.format(1000, Unit.of("JPY")));
    }

    @Test
    public void typedAndPastedAmountsAreRead() {
        assertEquals(1_250_000, Money.parse("1,250,000", Unit.VND));
        assertEquals(50_000, Money.parse("50.000 \u20AB", Unit.VND));
        assertEquals(1_250_000, Money.parse("1.250.000", Unit.VND));
        assertEquals("a pasted fraction is dropped, not joined on", 1234, Money.parse("1,234.50", Unit.VND));
        assertEquals(0, Money.parse("", Unit.VND));
        assertEquals(7, Money.parse("0007", Unit.VND));
        assertEquals(123_450, Money.parse("1,234.50", Unit.USD));
        assertEquals(123_450, Money.parse("1.234,50", Unit.USD));
        assertEquals(123_499, Money.parse("1234.999", Unit.USD));
        assertEquals(50, Money.parse(".5", Unit.USD));
        assertEquals(1200, Money.parse("12.", Unit.USD));
        assertEquals("12.", Money.clean("12.", 2));
        assertEquals("0.05", Money.clean("0.05", 2));
        assertEquals("999,999,999,999", Money.clean("99999999999999999999", 0));
    }

    @Test
    public void conversionRoundsToTheDecimalsOfTheNewCurrency() {
        BigDecimal vndPerUsd = new BigDecimal("25980");
        assertEquals(25_980, Money.convert(100, Unit.USD, Unit.VND, vndPerUsd));
        assertEquals(519_600, Money.convert(2000, Unit.USD, Unit.VND, vndPerUsd));
        BigDecimal back = BigDecimal.ONE.divide(vndPerUsd, java.math.MathContext.DECIMAL64);
        assertEquals("425,000 / 25,980 = 16.3587", 1636, Money.convert(425_000, Unit.VND, Unit.USD, back));
        assertEquals("half goes up", 13, Money.convert(125, Unit.USD, Unit.of("JPY"), new BigDecimal("10")));
        assertEquals(40, Money.round(38));
        assertEquals(1, Money.round(0));
        assertEquals(300_000, Money.round(259_800));
        assertEquals("25,980", Money.rate(vndPerUsd));
        assertEquals("0.0000384911", Money.rate(back));
        assertEquals("1.0684", Money.rate(new BigDecimal("1.0684")));
        assertEquals("1,234,567", Money.rate(new BigDecimal("1234567.4")));
    }

    @Test
    public void ratesCrossThroughTheDollarAndATypedRateWins() throws Exception {
        Map<String, Rates.Rate> online = RateSource.read("[{\"date\":\"2026-12-29\",\"base\":\"USD\","
                + "\"quote\":\"VND\",\"rate\":25980},{\"date\":\"2026-12-28\",\"base\":\"USD\",\"quote\":\"EUR\","
                + "\"rate\":0.936},{\"date\":\"2026-12-28\",\"base\":\"USD\",\"quote\":\"BTC\",\"rate\":2.02E-5},"
                + "{\"date\":\"2026-12-28\",\"base\":\"USD\",\"quote\":\"JPY\",\"rate\":0}]");
        assertEquals("only usable national currencies are kept", 3, online.size());
        Map<String, Rates.Rate> own = new HashMap<>();
        Rates rates = new Rates(online, own);
        Unit eur = Unit.of("EUR");
        Rates.Rate cross = rates.find(eur, Unit.VND);
        assertEquals(27_756.41, cross.value.doubleValue(), 0.01);
        assertEquals("the older of the two dates", LocalDate.of(2026, 12, 28), cross.day);
        assertEquals(0.936 / 25_980, rates.find(Unit.VND, eur).value.doubleValue(), 1e-12);
        assertNull(rates.find(Unit.USD, Unit.of("JPY")));
        own.put("USD VND", new Rates.Rate(new BigDecimal("26000"), START, true));
        assertEquals("26,000", Money.rate(rates.find(Unit.USD, Unit.VND).value));
        assertTrue(rates.find(Unit.VND, Unit.USD).own);
        assertEquals("26,000", Money.rate(rates.find(Unit.VND, Unit.USD).turned().value));
        for (String wrong : new String[] {"", "<html>", "[]", "{\"message\":\"no\"}", "[{\"quote\":\"VND\"}]"}) {
            try {
                RateSource.read(wrong);
                fail(wrong);
            } catch (java.io.IOException expected) {
                // Refused, so the rates saved before stay in use.
            }
        }
    }

    @Test
    public void theChartsNumbersMatchThePlan() {
        Snapshot s = at(plan, plan.firstDayOf(4), 1, 2, 6);
        assertEquals(60_000, plan.totalThrough(3));
        assertEquals(30_000, s.savedThrough(3));
        assertEquals(90_000, s.savedThrough(6));
        assertEquals(6, s.lastSavedWeek());
        assertEquals(4, at(plan, plan.firstDayOf(4)).lastSavedWeek());
        assertEquals(0, at(plan, START.minusDays(9)).lastSavedWeek());
        assertEquals(200_000, ChartView.gridStep(520_000), 0);
        assertEquals(0.1, ChartView.gridStep(0.4), 1e-12);
        assertEquals("500K", Money.brief(500_000));
        assertEquals("1.5M", Money.brief(1_500_000));
        assertEquals("0.4", Money.brief(0.4));
    }

    @Test
    public void currenciesAreFoundByNameOrCode() {
        assertEquals(154, Screen.matching("").size());
        assertEquals(Unit.VND, Screen.matching("viet").get(0));
        assertEquals("ISK", Screen.matching("icelandic krona").get(0).code);
        assertEquals("THB", Screen.matching("thb").get(0).code);
        assertEquals(0, Screen.matching("zzz").size());
    }

    @Test
    public void impossiblePlansAreRefused() {
        long[][] wrong = {{0, 52}, {-1, 52}, {Unit.VND.most() + 1, 52}, {10_000, 0}, {10_000, 521}};
        for (long[] w : wrong) {
            try {
                new Plan(START, w[0], (int) w[1], Unit.VND);
                fail(w[0] + " " + w[1]);
            } catch (IllegalArgumentException expected) {
                // Refused, as it should be.
            }
        }
    }
}
