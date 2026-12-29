package app.weeklypot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Drives the real screen and the real database on Android's own framework code, off a phone. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {26, 33, 36, 37}, qualifiers = "w392dp-h850dp-xxhdpi")
public class AppTest {
    private static final LocalDate TODAY = LocalDate.now();
    private ActivityController<MainActivity> controller;
    private MainActivity app;

    @Before
    public void open() {
        // No test goes online. Those that need rates put in a source of their own.
        application().source = source(null);
        start();
    }

    private static App application() {
        return (App) RuntimeEnvironment.getApplication();
    }

    /** Rates like the ones the real service gave on Dec 29, 2026, or no connection. */
    private static RateSource source(final String json) {
        return new RateSource("") {
            @Override
            Map<String, Rates.Rate> download() throws IOException {
                if (json == null) throw new IOException("offline");
                return read(json);
            }
        };
    }

    private static final String RATES = "[{\"date\":\"2026-12-29\",\"base\":\"USD\",\"quote\":\"VND\",\"rate\":25980},"
            + "{\"date\":\"2026-12-29\",\"base\":\"USD\",\"quote\":\"EUR\",\"rate\":0.936},"
            + "{\"date\":\"2026-12-29\",\"base\":\"USD\",\"quote\":\"JPY\",\"rate\":162.38}]";

    private void online() {
        application().source = source(RATES);
    }

    private void start() {
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        app = controller.get();
        work();
    }

    /** Closes the app and its database and opens it again, so that only what was saved is left. */
    private void reopen() {
        controller.pause().stop().destroy();
        application().store.close();
        start();
    }

    private static void settle() {
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);
    }

    /** Lets the background thread finish, then the screen. */
    private static void work() {
        try {
            application().background.submit(new Runnable() {
                @Override
                public void run() {}
            }).get(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        settle();
    }

    private String text(int id) {
        return ((TextView) app.findViewById(id)).getText().toString().replace('\u00A0', ' ');
    }

    private void tap(int id) {
        app.findViewById(id).performClick();
        settle();
    }

    private void tapRow(int row) {
        ListView list = app.findViewById(R.id.list);
        list.performItemClick(null, row + list.getHeaderViewsCount(), row);
        settle();
    }

    private String rowText(int row, int id) {
        ListView list = app.findViewById(R.id.list);
        View view = list.getAdapter().getView(row + list.getHeaderViewsCount(), null, list);
        return ((TextView) view.findViewById(id)).getText().toString().replace('\u00A0', ' ');
    }

    private void press(int button) {
        press(app.dialog, button);
    }

    private static void press(AlertDialog open, int button) {
        open.getButton(button).performClick();
        settle();
    }

    private void type(int id, String value) {
        ((EditText) app.dialog.findViewById(id)).setText(value);
    }

    private void addExtra(String amount, String note) {
        tap(R.id.add_extra);
        type(R.id.extra_amount, amount);
        type(R.id.extra_note, note);
        press(DialogInterface.BUTTON_POSITIVE);
    }

    private void startPlanWeeksAgo(int weeks) {
        Store store = application().store;
        store.savePlan(Plan.startingOn(TODAY.minusWeeks(weeks)));
        reopen();
    }

    @Test
    public void firstOpeningStartsAtWeekOneWithTenThousand() {
        assertEquals("0 ₫", text(R.id.total));
        assertEquals("Add 10,000 ₫ for week 1", text(R.id.add_week));
        assertTrue(text(R.id.where).startsWith("Week 1 of 52, "));
        assertEquals("10,000 ₫", rowText(0, R.id.amount));
        assertEquals("20,000 ₫", rowText(1, R.id.amount));
        assertEquals("520,000 ₫", rowText(51, R.id.amount));
    }

    @Test
    public void addingTheWeekIsSavedAndSurvivesClosing() {
        tap(R.id.add_week);
        assertEquals("10,000 ₫", text(R.id.total));
        assertEquals(View.GONE, app.findViewById(R.id.add_week).getVisibility());
        assertTrue(text(R.id.status), text(R.id.status).startsWith("You’re up to date. Week 2 starts on "));
        assertTrue(text(R.id.status).endsWith("asks for 20,000 ₫."));
        reopen();
        assertEquals("10,000 ₫", text(R.id.total));
        assertEquals("10,000 ₫", text(R.id.weekly_total));
        assertEquals("0 ₫", text(R.id.side_total));
    }

    @Test
    public void missedWeeksCanBeCaughtUpAndADoubleTapAddsOne() {
        startPlanWeeksAgo(2);
        assertEquals("Add 30,000 ₫ for week 3", text(R.id.add_week));
        assertEquals("2 missed weeks, 30,000 ₫ to catch up", text(R.id.status));
        app.findViewById(R.id.add_week).performClick();
        tap(R.id.add_week);
        assertEquals("30,000 ₫", text(R.id.total));
        assertEquals("Add 10,000 ₫ for week 1", text(R.id.add_week));
        tap(R.id.add_week);
        assertEquals("1 missed week, 20,000 ₫ to catch up", text(R.id.status));
        tap(R.id.add_week);
        assertEquals("60,000 ₫", text(R.id.total));
    }

    @Test
    public void aWeekCanBeAddedEarlyAndTakenOutFromTheList() {
        tapRow(4);
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("50,000 ₫", text(R.id.total));
        tapRow(4);
        press(DialogInterface.BUTTON_NEUTRAL);
        press(DialogInterface.BUTTON_NEGATIVE);
        assertEquals("50,000 ₫", text(R.id.total));
        tapRow(4);
        press(DialogInterface.BUTTON_NEUTRAL);
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("0 ₫", text(R.id.total));
        reopen();
        assertEquals("0 ₫", text(R.id.total));
    }

    @Test
    public void sidePotEntriesAreSavedChangedAndDeleted() {
        tap(R.id.add_week);
        addExtra("55000", " Birthday money ");
        addExtra("1,250,000", "");
        assertEquals("1,305,000 ₫", text(R.id.side_total));
        assertEquals("10,000 ₫", text(R.id.weekly_total));
        assertEquals("1,315,000 ₫", text(R.id.total));
        reopen();
        assertEquals("1,315,000 ₫", text(R.id.total));
        tap(R.id.tab_side);
        assertEquals("Extra money", rowText(0, R.id.title));
        assertEquals("Birthday money", rowText(1, R.id.title));
        tapRow(1);
        assertEquals("55,000", ((EditText) app.dialog.findViewById(R.id.extra_amount)).getText().toString());
        type(R.id.extra_amount, "60000");
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("1,310,000 ₫", text(R.id.side_total));
        tapRow(0);
        press(DialogInterface.BUTTON_NEUTRAL);
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("60,000 ₫", text(R.id.side_total));
        reopen();
        assertEquals("70,000 ₫", text(R.id.total));
    }

    @Test
    public void aWrongAmountKeepsTheFormOpenAndSavesNothing() {
        for (String wrong : new String[] {"", "0", "10000000001"}) {
            tap(R.id.add_extra);
            type(R.id.extra_amount, wrong);
            press(DialogInterface.BUTTON_POSITIVE);
            assertTrue(app.dialog.isShowing());
            assertNotNull(((EditText) app.dialog.findViewById(R.id.extra_amount)).getError());
            assertEquals("0 ₫", text(R.id.total));
        }
    }

    @Test
    public void changingThePlanKeepsRecordedWeeks() {
        tapRow(2);
        press(DialogInterface.BUTTON_POSITIVE);
        tap(R.id.settings);
        type(R.id.plan_step, "20000");
        type(R.id.plan_weeks, "2");
        press(DialogInterface.BUTTON_POSITIVE);
        assertTrue("week 3 is in, so the plan can't stop at 2", app.dialog.isShowing());
        type(R.id.plan_weeks, "10");
        assertEquals("Week 1 is 20,000 ₫, week 2 is 40,000 ₫. The whole plan adds up to 1,100,000 ₫.",
                ((TextView) app.dialog.findViewById(R.id.plan_sum)).getText().toString().replace('\u00A0', ' '));
        press(DialogInterface.BUTTON_POSITIVE);
        assertFalse(app.dialog.isShowing());
        assertEquals("30,000 ₫", text(R.id.total));
        assertEquals("Add 20,000 ₫ for week 1", text(R.id.add_week));
        reopen();
        assertEquals("30,000 ₫", rowText(2, R.id.amount));
        assertEquals("80,000 ₫", rowText(3, R.id.amount));
        assertTrue(text(R.id.where).startsWith("Week 1 of 10, "));
    }

    @Test
    public void typedAmountsGetTheirCommas() {
        tap(R.id.add_extra);
        EditText field = app.dialog.findViewById(R.id.extra_amount);
        for (char c : "1234567".toCharArray()) field.getText().insert(field.getSelectionStart(), String.valueOf(c));
        assertEquals("1,234,567", field.getText().toString());
        assertEquals(9, field.getSelectionStart());
        field.setSelection(1);
        field.getText().insert(1, "9");
        assertEquals("19,234,567", field.getText().toString());
        assertEquals(2, field.getSelectionStart());
        field.getText().clear();
        assertEquals("", field.getText().toString());
    }

    @Test
    public void decimalsCanBeTypedWithAPointOrAComma() {
        tap(R.id.settings);
        chooseCurrency("USD");
        EditText step = app.dialog.findViewById(R.id.plan_step);
        for (char c : "1234,56".toCharArray()) step.getText().insert(step.getSelectionStart(), String.valueOf(c));
        assertEquals("1,234.56", step.getText().toString());
        step.getText().insert(step.getSelectionStart(), ",");
        step.getText().insert(step.getSelectionStart(), "7");
        assertEquals("1,234.56", step.getText().toString());
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("Add 1,234.56 USD for week 1", text(R.id.add_week));
        assertEquals("2,469.12 USD", rowText(1, R.id.amount));
    }

    private void chooseCurrency(String code) {
        app.dialog.findViewById(R.id.plan_currency).performClick();
        settle();
        pickCurrency(app, code);
    }

    private static void pickCurrency(Screen screen, String code) {
        ((EditText) screen.upper.findViewById(R.id.currency_find)).setText(code);
        settle();
        ListView list = screen.upper.findViewById(R.id.currency_list);
        list.performItemClick(null, 0, 0);
        work();
    }

    @Test
    public void changingTheCurrencyConvertsAndGoingBackRestoresTheFirstAmounts() {
        online();
        tap(R.id.add_week);
        addExtra("415000", "Gift");
        tap(R.id.settings);
        chooseCurrency("USD");
        assertEquals("10,000 VND is 0.38 USD, rounded to an easy step", "0.40",
                ((EditText) app.dialog.findViewById(R.id.plan_step)).getText().toString());
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("425,000 ₫ becomes 16.35 USD", upperText(R.id.convert_sum));
        assertEquals("1 USD in VND", upperText(R.id.rate_label));
        assertEquals("nothing changes before the yes", "425,000 ₫", text(R.id.total));
        press(app.upper, DialogInterface.BUTTON_POSITIVE);
        assertEquals("16.35 USD", text(R.id.total));
        tap(R.id.tab_weeks);
        assertEquals("0.38 USD", rowText(0, R.id.amount));
        assertEquals("0.80 USD", rowText(1, R.id.amount));
        addExtra("5.50", "Lunch");
        reopen();
        assertEquals("21.85 USD", text(R.id.total));
        tap(R.id.tab_weeks);
        tapRow(0);
        assertTrue(dialogText(R.id.week_day).endsWith(" as 10,000 ₫"));

        tap(R.id.settings);
        chooseCurrency("VND");
        type(R.id.plan_step, "10000");
        press(DialogInterface.BUTTON_POSITIVE);
        press(app.upper, DialogInterface.BUTTON_POSITIVE);
        assertEquals("the first amounts come back exactly", "567,890 ₫", text(R.id.total));
        assertEquals("10,000 ₫", text(R.id.weekly_total));
        assertEquals("142,890 ₫", rowTextOf("Lunch"));
    }

    @Test
    public void withoutAConnectionTheRateCanBeTypedAndCancellingChangesNothing() {
        tap(R.id.add_week);
        tap(R.id.settings);
        chooseCurrency("KWD");
        type(R.id.plan_step, "0.050");
        press(DialogInterface.BUTTON_POSITIVE);
        work();
        assertTrue(upperText(R.id.rate_day).startsWith("There’s no saved rate"));
        press(app.upper, DialogInterface.BUTTON_POSITIVE);
        assertTrue("no rate, no conversion", app.upper.isShowing());
        press(app.upper, DialogInterface.BUTTON_NEGATIVE);
        press(DialogInterface.BUTTON_NEGATIVE);
        assertEquals("10,000 ₫", text(R.id.total));
        tap(R.id.settings);
        chooseCurrency("KWD");
        type(R.id.plan_step, "0.050");
        press(DialogInterface.BUTTON_POSITIVE);
        ((EditText) app.upper.findViewById(R.id.rate)).setText("80000");
        press(app.upper, DialogInterface.BUTTON_POSITIVE);
        assertEquals("0.125 KWD", text(R.id.total));
        assertEquals("0.100 KWD", rowText(1, R.id.amount));
    }

    private String upperText(int id) {
        return ((TextView) app.upper.findViewById(id)).getText().toString().replace('\u00A0', ' ');
    }

    private String dialogText(int id) {
        return ((TextView) app.dialog.findViewById(id)).getText().toString().replace('\u00A0', ' ');
    }

    /** The amount beside the side pot entry with this note. */
    private String rowTextOf(String note) {
        tap(R.id.tab_side);
        for (int row = 0; row < 9; row++) {
            if (rowText(row, R.id.title).equals(note)) return rowText(row, R.id.amount);
        }
        throw new AssertionError(note);
    }

    @Test
    public void recordsFromVersionOneSurviveTheUpdate() throws Exception {
        controller.pause().stop().destroy();
        application().store.close();
        File file = app.getDatabasePath(Store.FILE);
        for (File old : file.getParentFile().listFiles()) old.delete();
        Files.copy(resource("weeklypot-1.0.db"), file.toPath());
        application().store = new Store(application());
        start();
        assertEquals("305,001 ₫", text(R.id.total));
        assertEquals("50,000 ₫", text(R.id.weekly_total));
        assertEquals("255,001 ₫", text(R.id.side_total));
        assertEquals("10,000 ₫", rowText(0, R.id.amount));
        assertEquals("40,000 ₫", rowText(1, R.id.amount));
        assertEquals("a week that wasn't in uses the saved step", "60,000 ₫", rowText(2, R.id.amount));
        assertEquals("255,000 ₫", rowTextOf("Birthday money"));
        Plan plan = application().store.plan(TODAY);
        assertEquals(LocalDate.of(2026, 12, 8), plan.start);
        assertEquals(40, plan.weeks);
        assertEquals(Unit.VND, plan.unit);
        for (Entry week : application().store.paidWeeks().values()) assertEquals(week.amount, week.firstAmount);
        assertEquals(LocalDate.of(2026, 12, 16), application().store.paidWeeks().get(2).day);
        reopen();
        assertEquals("305,001 ₫", text(R.id.total));
    }

    private InputStream resource(String name) {
        return getClass().getClassLoader().getResourceAsStream(name);
    }

    // The calculator

    private RatesActivity rates() {
        ActivityController<RatesActivity> made = Robolectric.buildActivity(RatesActivity.class).setup();
        work();
        return made.get();
    }

    private static String text(Screen screen, int id) {
        return ((TextView) screen.findViewById(id)).getText().toString().replace('\u00A0', ' ');
    }

    @Test
    public void theCalculatorConvertsSwapsAndKeepsRatesForOfflineUse() {
        online();
        RatesActivity rates = rates();
        assertEquals("25,980 ₫", text(rates, R.id.rates_result));
        assertEquals("1 USD = 25,980 VND", text(rates, R.id.rates_line));
        assertEquals("Rate of Dec 29, 2026", text(rates, R.id.rates_day));
        ((EditText) rates.findViewById(R.id.rates_amount)).setText("20.5");
        assertEquals("532,590 ₫", text(rates, R.id.rates_result));
        rates.findViewById(R.id.rates_swap).performClick();
        ((EditText) rates.findViewById(R.id.rates_amount)).setText("1000000");
        assertEquals("38.49 USD", text(rates, R.id.rates_result));
        assertEquals("1 USD = 25,980 VND", text(rates, R.id.rates_line));
        rates.findViewById(R.id.rates_to).performClick();
        settle();
        pickCurrency(rates, "JPY");
        assertEquals("6,250 JPY", text(rates, R.id.rates_result));
        rates.finish();

        application().source = source(null);
        application().store.set("fetched_at", "0");
        rates = rates();
        assertTrue(text(rates, R.id.rates_status).startsWith("Couldn’t get new rates."));
        assertEquals("the pair and the rates are still there", "1 JPY = 159.995 VND", text(rates, R.id.rates_line));
    }

    @Test
    public void aTypedRateIsUsedUntilItIsTakenBack() {
        RatesActivity rates = rates();
        assertTrue(text(rates, R.id.rates_line).startsWith("No rate for this pair yet."));
        typeRate(rates, "26500", DialogInterface.BUTTON_POSITIVE);
        assertEquals("26,500 ₫", text(rates, R.id.rates_result));
        assertTrue(text(rates, R.id.rates_day).startsWith("Your own rate, set on "));
        online();
        rates.findViewById(R.id.rates_update).performClick();
        work();
        assertEquals("26,500 ₫", text(rates, R.id.rates_result));
        typeRate(rates, "1", DialogInterface.BUTTON_NEUTRAL);
        assertEquals("25,980 ₫", text(rates, R.id.rates_result));
    }

    private static void typeRate(RatesActivity rates, String rate, int button) {
        rates.findViewById(R.id.rates_own).performClick();
        settle();
        ((EditText) rates.dialog.findViewById(R.id.rate)).setText(rate);
        press(rates.dialog, button);
    }

    @Test
    public void aConvertedAmountCanGoIntoTheSidePot() {
        online();
        tap(R.id.rates);
        Intent asked = shadowOf(app).getNextStartedActivityForResult().intent;
        RatesActivity rates = rates();
        ((EditText) rates.findViewById(R.id.rates_amount)).setText("20");
        assertEquals("Add 519,600 ₫ to the side pot", text(rates, R.id.rates_add));
        rates.findViewById(R.id.rates_add).performClick();
        shadowOf(app).receiveResult(asked, Activity.RESULT_OK, shadowOf(rates).getResultIntent());
        settle();
        assertEquals("519,600", dialogText(R.id.extra_amount));
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("519,600 ₫", text(R.id.side_total));
        assertEquals("20.00 USD (1 USD = 25,980 VND)", rowText(0, R.id.title));
    }

    @Test
    public void downloadingSendsOnlyTheSameRequestForEveryone() throws Exception {
        final StringBuilder seen = new StringBuilder();
        ServerSocket server = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"));
        Thread answer = new Thread() {
            @Override
            public void run() {
                try (Socket socket = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    for (String l = in.readLine(); l != null && !l.isEmpty(); l = in.readLine()) seen.append(l).append('|');
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + RATES.length()
                            + "\r\nConnection: close\r\n\r\n" + RATES).getBytes("UTF-8"));
                } catch (IOException e) {
                    seen.append(e);
                }
            }
        };
        answer.start();
        Map<String, Rates.Rate> got = new RateSource("http://127.0.0.1:" + server.getLocalPort()
                + "/v2/rates?base=USD").download();
        answer.join();
        server.close();
        assertEquals("25980", got.get("VND").value.toPlainString());
        assertEquals(4, got.size());
        assertTrue(seen.toString(), seen.toString().startsWith("GET /v2/rates?base=USD "));
        assertTrue(seen.toString(), seen.toString().contains("User-Agent: WeeklyPot|"));
        assertFalse(seen.toString(), seen.toString().contains("Cookie"));
        assertEquals("https://api.frankfurter.dev/v2/rates?base=USD", RateSource.ADDRESS);
    }

    // The effect

    @Test
    public void addingMoneyPlaysTheEffectAndThenClearsAway() {
        View effect = app.findViewById(R.id.celebration);
        app.findViewById(R.id.add_week).performClick();
        assertEquals(View.VISIBLE, effect.getVisibility());
        assertEquals("Week 1 added", text(R.id.notice_text));
        assertFalse("touches go through it", effect.isClickable());
        settle();
        assertEquals(View.GONE, effect.getVisibility());
        assertEquals("10,000 ₫", text(R.id.total));
        assertEquals(View.VISIBLE, app.findViewById(R.id.notice).getVisibility());
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);
        assertEquals(View.GONE, app.findViewById(R.id.notice).getVisibility());
        tapRow(0);
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("looking plays nothing", View.GONE, effect.getVisibility());
    }

    // The chart

    @Test
    public void theChartShowsEachWeekAndTheRunningTotal() {
        fill();
        ActivityController<ChartActivity> made = Robolectric.buildActivity(ChartActivity.class).setup();
        ChartActivity chart = made.get();
        settle();
        assertEquals("70,000 ₫", text(chart, R.id.chart_amount));
        assertEquals("The plan reaches 280,000 ₫ by the end of this week.", text(chart, R.id.chart_more));
        assertTrue(text(chart, R.id.chart_end).startsWith("The whole plan reaches 13,780,000 ₫ on "));
        chart.findViewById(R.id.chart_after).performClick();
        assertEquals("80,000 ₫", text(chart, R.id.chart_amount));
        chart.findViewById(R.id.chart_before).performClick();
        chart.findViewById(R.id.chart_tab_total).performClick();
        assertEquals("280,000 ₫", text(chart, R.id.chart_amount));
        assertEquals("You’ve saved 170,000 ₫ of the 280,000 ₫ planned by this week.", text(chart, R.id.chart_more));
        ChartView view = chart.findViewById(R.id.chart_view);
        long time = SystemClock.uptimeMillis();
        view.draw(new Canvas(Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888)));
        view.dispatchTouchEvent(MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, view.getWidth() - 8, 200, 0));
        assertTrue(text(chart, R.id.chart_when).startsWith("Week 52, "));
        assertEquals("13,780,000 ₫", text(chart, R.id.chart_amount));
    }

    // Transfer pictures

    private String[] savedPictures() {
        String[] names = new File(app.getFilesDir(), "proofs").list();
        return names == null ? new String[0] : names;
    }

    private Uri original(String name) throws Exception {
        File file = new File(app.getCacheDir(), name);
        Files.copy(resource(name), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return Uri.fromFile(file);
    }

    private void choose(String name) throws Exception {
        app.dialog.findViewById(R.id.proof_choose).performClick();
        Intent asked = shadowOf(app).getNextStartedActivityForResult().intent;
        assertEquals("image/*", asked.getType());
        shadowOf(app).receiveResult(asked, Activity.RESULT_OK, new Intent().setData(original(name)));
        work();
    }

    @Test
    public void aChosenPictureIsCopiedReplacedAndDeletedWithItsEntry() throws Exception {
        tap(R.id.add_week);
        assertEquals(View.GONE, rowView(0).findViewById(R.id.has_proof).getVisibility());
        tapRow(0);
        choose("receipt.png");
        assertEquals(1, savedPictures().length);
        String first = savedPictures()[0];
        assertEquals(View.VISIBLE, app.dialog.findViewById(R.id.proof_image).getVisibility());
        for (File file : app.getCacheDir().listFiles()) file.delete();
        reopen();
        assertEquals("the copy outlives the original", first, savedPictures()[0]);
        assertEquals(View.VISIBLE, rowView(0).findViewById(R.id.has_proof).getVisibility());
        Bitmap kept = Proofs.load(application().proofs.file(first), 12_000_000);
        assertEquals(360, kept.getWidth());
        assertEquals(640, kept.getHeight());

        tapRow(0);
        choose("sideways.jpg");
        assertEquals(1, savedPictures().length);
        assertFalse(first.equals(savedPictures()[0]));
        press(DialogInterface.BUTTON_NEUTRAL);
        assertTrue(((TextView) app.dialog.findViewById(android.R.id.message)).getText().toString()
                .endsWith("Its transfer picture is deleted too."));
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals(0, savedPictures().length);
    }

    @Test
    public void aPhotoFromTheCameraIsTurnedUprightAndLosesItsPlace() throws Exception {
        addExtra("55000", "Gift");
        app.findViewById(R.id.notice_action).performClick();
        settle();
        app.dialog.getListView().performItemClick(null, 0, 0);
        Intent asked = shadowOf(app).getNextStartedActivityForResult().intent;
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, asked.getAction());
        Uri target = asked.getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        try (OutputStream out = app.getContentResolver().openOutputStream(target, "w");
                InputStream in = resource("sideways.jpg")) {
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) out.write(buffer, 0, n);
        }
        shadowOf(app).receiveResult(asked, Activity.RESULT_OK, null);
        work();
        assertEquals(1, savedPictures().length);
        File file = application().proofs.file(savedPictures()[0]);
        Bitmap kept = Proofs.load(file, 12_000_000);
        assertEquals("360 by 640, though the camera stored it lying down", 360, kept.getWidth());
        assertEquals(640, kept.getHeight());
        String bytes = new String(Files.readAllBytes(file.toPath()), "ISO-8859-1");
        assertFalse(bytes.contains("Exif"));
        assertFalse(bytes.contains("TestCam"));
        assertFalse(application().proofs.shot().exists());
        assertEquals(View.VISIBLE, rowView(0).findViewById(R.id.has_proof).getVisibility());
    }

    @Test
    public void aPictureReachesItsEntryEvenIfThePhoneClosedTheAppBehindTheCamera() throws Exception {
        tap(R.id.add_week);
        tapRow(0);
        app.dialog.findViewById(R.id.proof_camera).performClick();
        Bundle state = new Bundle();
        controller.pause().stop().saveInstanceState(state).destroy();
        Files.copy(resource("sideways.jpg"), application().proofs.shot().toPath(), StandardCopyOption.REPLACE_EXISTING);
        controller = Robolectric.buildActivity(MainActivity.class).create(state).start().restoreInstanceState(state);
        app = controller.get();
        app.onActivityResult(MainActivity.ASK_CAMERA, Activity.RESULT_OK, null);
        controller.resume().visible();
        work();
        assertNotNull(application().store.proof(true, 1));
        assertEquals(1, savedPictures().length);
    }

    @Test
    public void aFileThatIsNoPictureIsRefusedAndTheOldOneStays() throws Exception {
        tap(R.id.add_week);
        tapRow(0);
        choose("receipt.png");
        String kept = savedPictures()[0];
        choose("weeklypot-1.0.db");
        assertEquals(1, savedPictures().length);
        assertEquals(kept, savedPictures()[0]);
        assertEquals("That picture couldn’t be saved", ShadowToast.getTextOfLatestToast());
        app.dialog.findViewById(R.id.proof_remove).performClick();
        settle();
        assertEquals(0, savedPictures().length);
        assertEquals("10,000 ₫", text(R.id.total));
    }

    @Test
    public void aLongScreenshotStaysSharpEnoughToRead() throws Exception {
        File file = new File(app.getCacheDir(), "long.png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            Bitmap.createBitmap(1080, 9000, Bitmap.Config.RGB_565).compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        assertEquals(1080, Proofs.load(file, 12_000_000).getWidth());
        assertEquals(540, Proofs.load(file, 9_000_000).getWidth());
    }

    private View rowView(int row) {
        ListView list = app.findViewById(R.id.list);
        return list.getAdapter().getView(row + list.getHeaderViewsCount(), null, list);
    }

    @Test
    @Config(sdk = {33, 36, 37})
    public void theScreenStaysClearOfTheStatusAndNavigationBars() {
        View frame = app.findViewById(R.id.frame);
        frame.dispatchApplyWindowInsets(new WindowInsets.Builder()
                .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 90, 0, 0))
                .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 60)).build());
        assertEquals(90, frame.getPaddingTop());
        assertEquals(60, app.findViewById(R.id.list).getPaddingBottom());
    }

    @Test
    @Config(sdk = {26, 36, 37})
    public void pictures() throws Exception {
        picture("first");
        fill();
        picture("weeks");
        tap(R.id.tab_side);
        picture("side");
        tap(R.id.settings);
        dialogPicture("plan");
        app.dialog.dismiss();
        app.findViewById(R.id.add_week).performClick();
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
        ((CelebrationView) app.findViewById(R.id.celebration)).freeze(0.42f);
        save(app.getWindow().getDecorView(), "effect", 0);
        settle();
        tap(R.id.tab_weeks);
        tapRow(6);
        choose("receipt.png");
        dialogPicture("proof");
        app.dialog.dismiss();
        screens("");
    }

    private void screens(String kind) throws Exception {
        online();
        RatesActivity rates = rates();
        ((EditText) rates.findViewById(R.id.rates_amount)).setText("20");
        save(rates.getWindow().getDecorView(), "rates" + kind, 0);
        rates.findViewById(R.id.rates_to).performClick();
        settle();
        save(rates.upper.getWindow().getDecorView(), "currencies" + kind, 0xFF6B7280);
        ChartActivity chart = Robolectric.buildActivity(ChartActivity.class).setup().get();
        settle();
        save(chart.getWindow().getDecorView(), "chart" + kind, 0);
        chart.findViewById(R.id.chart_tab_total).performClick();
        settle();
        save(chart.getWindow().getDecorView(), "chart-total" + kind, 0);
        tap(R.id.settings);
        chooseCurrency("USD");
        press(DialogInterface.BUTTON_POSITIVE);
        save(app.upper.getWindow().getDecorView(), "convert" + kind, 0xFF6B7280);
    }

    @Test
    @Config(sdk = 36, qualifiers = "w392dp-h850dp-night-xxhdpi")
    public void picturesDark() throws Exception {
        fill();
        picture("dark");
        app.findViewById(R.id.add_week).performClick();
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
        ((CelebrationView) app.findViewById(R.id.celebration)).freeze(0.42f);
        save(app.getWindow().getDecorView(), "dark-effect", 0);
        settle();
        screens("-dark");
    }

    @Test
    @Config(sdk = 36, qualifiers = "w320dp-h560dp-xhdpi", fontScale = 1.5f)
    public void pictureSmallPhoneLargeText() throws Exception {
        fill();
        addExtra("999999999", "A very long note that goes on and on until the row has to wrap it somewhere");
        picture("small");
        screens("-small");
    }

    private void fill() {
        startPlanWeeksAgo(6);
        Store store = application().store;
        for (int week : new int[] {1, 2, 3, 5, 6}) store.addWeek(week, week * 10_000L, Unit.VND, TODAY);
        store.addExtra(200_000, Unit.VND, "Birthday money", TODAY.minusDays(20));
        store.addExtra(55_000, Unit.VND, "", TODAY.minusDays(3));
        reopen();
    }

    private void picture(String name) throws Exception {
        settle();
        save(app.getWindow().getDecorView(), name, 0);
    }

    private void dialogPicture(String name) throws Exception {
        settle();
        save(app.dialog.getWindow().getDecorView(), name, 0xFF6B7280);
    }

    private void save(View view, String name, int ground) throws Exception {
        String folder = System.getProperty("pictures");
        if (folder == null) return;
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(ground);
        view.draw(canvas);
        File file = new File(folder, name + "-" + RuntimeEnvironment.getApiLevel() + ".png");
        FileOutputStream out = new FileOutputStream(file);
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }
}
