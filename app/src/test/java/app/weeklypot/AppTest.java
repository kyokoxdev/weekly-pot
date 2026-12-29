package app.weeklypot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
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

import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;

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
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        app = controller.get();
        settle();
    }

    /** Closes the app and opens it again, so that only what was saved is left. */
    private void reopen() {
        controller.pause().stop().destroy();
        open();
    }

    private static void settle() {
        ShadowLooper.idleMainLooper();
    }

    private String text(int id) {
        return ((TextView) app.findViewById(id)).getText().toString().replace('\u00A0', ' ');
    }

    private void tap(int id) {
        app.findViewById(id).performClick();
        settle();
    }

    private void laterTap(int id) {
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        tap(id);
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
        app.dialog.getButton(button).performClick();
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
        Store store = new Store(app);
        store.savePlan(Plan.startingOn(TODAY.minusWeeks(weeks)));
        store.close();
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
        laterTap(R.id.add_week);
        tap(R.id.add_week);
        assertEquals("30,000 ₫", text(R.id.total));
        assertEquals("Add 10,000 ₫ for week 1", text(R.id.add_week));
        laterTap(R.id.add_week);
        assertEquals("1 missed week, 20,000 ₫ to catch up", text(R.id.status));
        laterTap(R.id.add_week);
        assertEquals("60,000 ₫", text(R.id.total));
    }

    @Test
    public void aWeekCanBeAddedEarlyAndTakenOutFromTheList() {
        tapRow(4);
        press(DialogInterface.BUTTON_POSITIVE);
        assertEquals("50,000 ₫", text(R.id.total));
        tapRow(4);
        press(DialogInterface.BUTTON_NEGATIVE);
        assertEquals("50,000 ₫", text(R.id.total));
        tapRow(4);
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
        assertEquals("60,000 ₫", text(R.id.side_total));
        reopen();
        assertEquals("70,000 ₫", text(R.id.total));
    }

    @Test
    public void aWrongAmountKeepsTheFormOpenAndSavesNothing() {
        for (String wrong : new String[] {"", "0", "1000000001"}) {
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
        tap(R.id.add_extra);
        type(R.id.extra_amount, "150000");
        type(R.id.extra_note, "Sold old headphones");
        dialogPicture("extra");
    }

    @Test
    @Config(sdk = 36, qualifiers = "w392dp-h850dp-night-xxhdpi")
    public void picturesDark() throws Exception {
        fill();
        picture("dark");
        tap(R.id.settings);
        dialogPicture("dark-plan");
    }

    @Test
    @Config(sdk = 36, qualifiers = "w320dp-h560dp-xhdpi", fontScale = 1.5f)
    public void pictureSmallPhoneLargeText() throws Exception {
        fill();
        addExtra("999999999", "A very long note that goes on and on until the row has to wrap it somewhere");
        picture("small");
    }

    private void fill() {
        startPlanWeeksAgo(6);
        Store store = new Store(app);
        for (int week : new int[] {1, 2, 3, 5, 6}) store.addWeek(week, week * 10_000L, TODAY);
        store.addExtra(200_000, "Birthday money", TODAY.minusDays(20));
        store.addExtra(55_000, "", TODAY.minusDays(3));
        store.close();
        reopen();
    }

    private void picture(String name) throws Exception {
        save(app.getWindow().getDecorView(), name, 0);
    }

    private void dialogPicture(String name) throws Exception {
        save(app.dialog.getWindow().getDecorView(), name, 0xFF6B7280);
    }

    private void save(View view, String name, int ground) throws Exception {
        String folder = System.getProperty("pictures");
        if (folder == null) return;
        settle();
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
