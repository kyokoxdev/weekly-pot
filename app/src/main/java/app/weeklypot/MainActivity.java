package app.weeklypot;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.Editable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;

/** The main screen: the totals, this week's step, and the list of weeks or side pot entries. */
public final class MainActivity extends Screen {
    private static final String STATE_SIDE = "side";
    private static final String STATE_FOR_WEEK = "picture_for_week";
    private static final String STATE_FOR_ID = "picture_for_id";
    private static final long DOUBLE_TAP_MS = 700;
    private static final long NOTICE_MS = 10_000;
    private static final long COUNT_MS = 900;

    static final int ASK_RATES = 1;
    static final int ASK_CAMERA = 2;
    static final int ASK_PICTURE = 3;

    private final Rows rows = new Rows();
    private final Runnable hideNotice = new Runnable() {
        @Override
        public void run() {
            notice.setVisibility(View.GONE);
        }
    };

    private Store store;
    private Snapshot now;
    private boolean showSide;
    private long lastAdd = -DOUBLE_TAP_MS;
    /** The entry a picture was asked for. An id of 0 is none. */
    private boolean pictureForWeek;
    private long pictureForId;
    /** The picture part of the open dialog, and the entry it is about. */
    private View proofPart;
    private Entry proofEntry;
    private ValueAnimator counting;

    private TextView total;
    private TextView weeklyTotal;
    private TextView sideTotal;
    private TextView where;
    private TextView status;
    private StairsView stairs;
    private Button addWeek;
    private View tabWeeks;
    private View tabSide;
    private View notice;
    private CelebrationView celebration;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = app().store;
        if (state != null) {
            showSide = state.getBoolean(STATE_SIDE);
            pictureForWeek = state.getBoolean(STATE_FOR_WEEK);
            pictureForId = state.getLong(STATE_FOR_ID);
        }

        setContentView(R.layout.main);
        ListView list = findViewById(R.id.list);
        notice = findViewById(R.id.notice);
        celebration = findViewById(R.id.celebration);
        keepClearOfBars(findViewById(R.id.frame), list, findViewById(R.id.notice_room));
        View header = getLayoutInflater().inflate(R.layout.header, list, false);
        list.addHeaderView(header, null, false);

        total = header.findViewById(R.id.total);
        weeklyTotal = header.findViewById(R.id.weekly_total);
        sideTotal = header.findViewById(R.id.side_total);
        where = header.findViewById(R.id.where);
        status = header.findViewById(R.id.status);
        stairs = header.findViewById(R.id.stairs);
        addWeek = header.findViewById(R.id.add_week);
        tabWeeks = header.findViewById(R.id.tab_weeks);
        tabSide = header.findViewById(R.id.tab_side);

        View.OnClickListener taps = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tapped(v);
            }
        };
        for (View v : new View[] {addWeek, stairs, tabWeeks, tabSide, header.findViewById(R.id.add_extra),
                header.findViewById(R.id.chart), header.findViewById(R.id.rates), header.findViewById(R.id.settings),
                findViewById(R.id.notice_action)}) {
            v.setOnClickListener(taps);
        }

        refresh();
        list.setAdapter(rows);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Object item = parent.getItemAtPosition(position);
                if (item instanceof Entry) editExtra((Entry) item);
                else if (item instanceof Integer) openWeek((Integer) item);
            }
        });
        clearLostPictures();
    }

    private void tapped(View v) {
        int id = v.getId();
        if (id == R.id.add_week) {
            addDueWeek();
        } else if (id == R.id.add_extra) {
            newExtra(0, "");
        } else if (id == R.id.chart || id == R.id.stairs) {
            startActivity(new Intent(this, ChartActivity.class));
        } else if (id == R.id.rates) {
            startActivityForResult(new Intent(this, RatesActivity.class), ASK_RATES);
        } else if (id == R.id.settings) {
            editPlan();
        } else if (id == R.id.notice_action) {
            hideNotice.run();
            askForPicture();
        } else {
            showSide = id == R.id.tab_side;
            refresh();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(); // The day, and so the week, may have changed since the app was last in front.
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_SIDE, showSide);
        out.putBoolean(STATE_FOR_WEEK, pictureForWeek);
        out.putLong(STATE_FOR_ID, pictureForId);
    }

    @Override
    protected void onDestroy() {
        if (counting != null) counting.cancel();
        app().main.removeCallbacks(hideNotice);
        super.onDestroy();
    }

    /** Reads everything back from storage and shows it, so the screen never differs from what is saved. */
    private void refresh() {
        LocalDate today = LocalDate.now();
        Plan plan = store.plan(today);
        now = new Snapshot(plan, store.paidWeeks(), store.extras(), today);

        if (counting != null) counting.cancel();
        total.setText(money(now.total()));
        weeklyTotal.setText(money(now.weeklyTotal));
        sideTotal.setText(money(now.sideTotal));
        stairs.show(now);
        stairs.setContentDescription(getString(R.string.stairs, now.paid.size(), plan.weeks) + ". "
                + getString(R.string.chart));

        if (now.currentWeek < 1) {
            where.setText(getString(R.string.where_before, LONG_DAY.format(plan.start)));
        } else if (now.currentWeek > plan.weeks) {
            where.setText(getString(R.string.where_after, plan.weeks));
        } else {
            where.setText(getString(R.string.where_running, now.currentWeek, plan.weeks,
                    SHORT_DAY.format(plan.firstDayOf(now.currentWeek)),
                    SHORT_DAY.format(plan.lastDayOf(now.currentWeek))));
        }

        if (now.dueWeek > 0) {
            addWeek.setVisibility(View.VISIBLE);
            addWeek.setText(getString(R.string.add_week, money(plan.amountFor(now.dueWeek)), now.dueWeek));
        } else {
            addWeek.setVisibility(View.GONE);
        }
        showStatus(plan);

        tabWeeks.setSelected(!showSide);
        tabSide.setSelected(showSide);
        rows.notifyDataSetChanged();
    }

    private String money(long amount) {
        return Money.format(amount, now.plan.unit);
    }

    private void showStatus(Plan plan) {
        status.setVisibility(View.VISIBLE);
        status.setTextColor(getColor(R.color.ink));
        if (now.missedWeeks > 0) {
            status.setTextColor(getColor(R.color.missed_text));
            status.setText(getResources().getQuantityString(R.plurals.missed, now.missedWeeks,
                    now.missedWeeks, money(now.missedAmount)));
        } else if (now.paid.size() >= plan.weeks) {
            status.setText(R.string.plan_complete);
        } else if (now.dueWeek == 0 && now.currentWeek >= 1) {
            int next = now.currentWeek + 1;
            while (now.paid.containsKey(next)) next++;
            status.setText(next > plan.weeks ? getString(R.string.up_to_date)
                    : getString(R.string.up_to_date_next, next,
                            SHORT_DAY.format(plan.firstDayOf(next)), money(plan.amountFor(next))));
        } else {
            status.setVisibility(View.GONE);
        }
    }

    // Adding money

    private void addDueWeek() {
        // After a tap the button moves on to the next missed week, so a double tap must not add two.
        long tapped = SystemClock.elapsedRealtime();
        if (tapped - lastAdd < DOUBLE_TAP_MS) return;
        lastAdd = tapped;
        if (now.dueWeek > 0) addWeek(now.dueWeek);
    }

    private void addWeek(int week) {
        long amount = now.plan.amountFor(week);
        if (store.addWeek(week, amount, now.plan.unit, LocalDate.now())) {
            celebrate(true, week, amount, getString(R.string.added_week, week));
        }
    }

    /** Shows that money went in: the effect, the total counting up, and the offer to attach a picture. */
    private void celebrate(boolean week, long id, long amount, String said) {
        long before = now.total();
        refresh();
        String plus = getString(R.string.plus, money(amount));
        celebration.play(plus, getColor(week ? R.color.weekly : R.color.side));
        celebration.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
        countUp(before, now.total());

        pictureForWeek = week;
        pictureForId = id;
        ((TextView) findViewById(R.id.notice_text)).setText(said);
        notice.setVisibility(View.VISIBLE);
        notice.announceForAccessibility(said + ", " + plus);
        app().main.removeCallbacks(hideNotice);
        app().main.postDelayed(hideNotice, NOTICE_MS);
    }

    private void countUp(final long from, final long to) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        counting = ValueAnimator.ofFloat(0, 1).setDuration(COUNT_MS);
        counting.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float part = a.getAnimatedFraction();
                total.setText(money(part >= 1 ? to : from + (long) ((to - from) * (double) part)));
            }
        });
        counting.start();
    }

    private void newExtra(long amount, String note) {
        final View form = extraForm(R.string.extra_new, R.string.add, amount, note, null);
        form.findViewById(R.id.proof).setVisibility(View.GONE); // Offered once the entry is saved.
        onPositive(dialog, new Runnable() {
            @Override
            public void run() {
                long value = amountIn((EditText) form.findViewById(R.id.extra_amount), now.plan.unit);
                if (value == 0) return;
                long id = store.addExtra(value, now.plan.unit, noteIn(form), LocalDate.now());
                dialog.dismiss();
                showSide = true;
                celebrate(false, id, value, getString(R.string.added_extra));
            }
        });
    }

    // Opening an entry

    private void openWeek(final int week) {
        final Entry entry = now.paid.get(week);
        if (entry == null) {
            show(new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.ask_add_week, week))
                    .setMessage(getString(R.string.ask_add_week_text, money(now.amountOf(week))))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.add, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int which) {
                            addWeek(week);
                        }
                    }), false);
            return;
        }
        View form = getLayoutInflater().inflate(R.layout.dialog_week, null);
        ((TextView) form.findViewById(R.id.week_amount)).setText(money(entry.amount));
        ((TextView) form.findViewById(R.id.week_day)).setText(recorded(entry));
        showProof(form.findViewById(R.id.proof), entry);
        show(new AlertDialog.Builder(this)
                .setTitle(getString(R.string.week_name, week))
                .setView(form)
                .setNeutralButton(R.string.take_out, askToRemove(entry))
                .setPositiveButton(R.string.close, null), false);
    }

    private String recorded(Entry entry) {
        String day = LONG_DAY.format(entry.day);
        return entry.firstUnit == now.plan.unit ? getString(R.string.recorded, day)
                : getString(R.string.recorded_first, day, Money.format(entry.firstAmount, entry.firstUnit));
    }

    private void editExtra(final Entry entry) {
        final View form = extraForm(R.string.extra_edit, R.string.save, entry.amount, entry.note, entry);
        showProof(form.findViewById(R.id.proof), entry);
        onPositive(dialog, new Runnable() {
            @Override
            public void run() {
                long value = amountIn((EditText) form.findViewById(R.id.extra_amount), now.plan.unit);
                if (value == 0) return;
                store.changeExtra(entry, value, now.plan.unit, noteIn(form));
                dialog.dismiss();
                refresh();
            }
        });
    }

    private static String noteIn(View form) {
        return ((EditText) form.findViewById(R.id.extra_note)).getText().toString().trim();
    }

    private View extraForm(int title, int save, long amount, String note, Entry entry) {
        View form = getLayoutInflater().inflate(R.layout.dialog_extra, null);
        Unit unit = now.plan.unit;
        ((TextView) form.findViewById(R.id.extra_amount_label)).setText(getString(R.string.amount, unit.sign()));
        EditText field = form.findViewById(R.id.extra_amount);
        AmountField.attach(field, unit.decimals);
        if (amount > 0) field.setText(Money.digits(amount, unit));
        field.setSelection(field.length());
        ((EditText) form.findViewById(R.id.extra_note)).setText(note);
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(title).setView(form)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(save, null);
        if (entry != null) builder.setNeutralButton(R.string.delete, askToRemove(entry));
        show(builder, entry == null);
        field.requestFocus();
        return form;
    }

    private DialogInterface.OnClickListener askToRemove(final Entry entry) {
        return new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String text = getString(entry.week ? R.string.ask_remove_week_text : R.string.ask_delete_text,
                        money(entry.amount));
                if (store.proof(entry.week, entry.id) != null) text += " " + getString(R.string.ask_picture_too);
                show(new AlertDialog.Builder(MainActivity.this)
                        .setTitle(entry.week ? getString(R.string.ask_remove_week, entry.id)
                                : getString(R.string.ask_delete))
                        .setMessage(text)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(entry.week ? R.string.take_out : R.string.delete,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int which) {
                                        remove(entry);
                                    }
                                }), false);
            }
        };
    }

    private void remove(Entry entry) {
        String picture = store.proof(entry.week, entry.id);
        store.remove(entry);
        app().proofs.delete(picture);
        if (pictureForWeek == entry.week && pictureForId == entry.id) hideNotice.run();
        refresh();
    }

    // Transfer pictures

    /** Fills in the picture part of a dialog about {@code entry}. */
    private void showProof(View part, final Entry entry) {
        proofPart = part;
        proofEntry = entry;
        final String file = store.proof(entry.week, entry.id);
        ImageView image = part.findViewById(R.id.proof_image);
        Bitmap small = null;
        if (file != null) {
            try {
                small = Proofs.load(app().proofs.file(file), 1_000_000);
            } catch (IOException e) {
                // Shown as an empty frame, with the buttons to replace or remove it.
            }
        }
        image.setImageBitmap(small);
        image.setVisibility(file != null ? View.VISIBLE : View.GONE);
        part.findViewById(R.id.proof_remove).setVisibility(file != null ? View.VISIBLE : View.GONE);
        View.OnClickListener taps = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pictureForWeek = entry.week;
                pictureForId = entry.id;
                if (v.getId() == R.id.proof_camera) {
                    openCamera();
                } else if (v.getId() == R.id.proof_choose) {
                    choosePicture();
                } else if (v.getId() == R.id.proof_image) {
                    startActivity(new Intent(MainActivity.this, ProofActivity.class)
                            .putExtra(ProofActivity.FILE, file));
                } else {
                    store.setProof(entry.week, entry.id, null);
                    app().proofs.delete(file);
                    pictureChanged();
                }
            }
        };
        for (int id : new int[] {R.id.proof_camera, R.id.proof_choose, R.id.proof_image, R.id.proof_remove}) {
            part.findViewById(id).setOnClickListener(taps);
        }
    }

    private void pictureChanged() {
        refresh();
        if (dialog != null && dialog.isShowing() && proofPart != null && proofPart.isAttachedToWindow()) {
            showProof(proofPart, proofEntry);
        }
    }

    private void askForPicture() {
        CharSequence[] ways = {getString(R.string.proof_camera), getString(R.string.proof_choose)};
        show(new AlertDialog.Builder(this).setTitle(R.string.proof)
                .setItems(ways, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) openCamera();
                        else choosePicture();
                    }
                })
                .setNegativeButton(R.string.cancel, null), false);
    }

    /** Asks the phone's camera app for a photo, so this app needs no camera permission. */
    private void openCamera() {
        app().proofs.shot().delete();
        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, ShotProvider.SHOT)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        camera.setClipData(ClipData.newRawUri("", ShotProvider.SHOT));
        if (!start(camera, ASK_CAMERA)) say(R.string.proof_no_app);
    }

    /** Opens the system's picker, which hands over the one picture chosen and nothing else. */
    private void choosePicture() {
        if (Build.VERSION.SDK_INT >= 33
                && start(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), ASK_PICTURE)) {
            return;
        }
        Intent picker = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        if (!start(picker, ASK_PICTURE)) say(R.string.proof_no_app);
    }

    private boolean start(Intent intent, int ask) {
        try {
            startActivityForResult(intent, ask);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private void say(int text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onActivityResult(int ask, int result, Intent data) {
        super.onActivityResult(ask, result, data);
        if (result != RESULT_OK) return;
        if (ask == ASK_RATES && data != null) {
            newExtra(data.getLongExtra(RatesActivity.AMOUNT, 0), data.getStringExtra(RatesActivity.NOTE));
        } else if (ask == ASK_CAMERA) {
            savePicture(null);
        } else if (ask == ASK_PICTURE && data != null && data.getData() != null) {
            savePicture(data.getData());
        }
    }

    /** Copies a picture into the app and links it to the entry it was asked for. Null is the camera's photo. */
    private void savePicture(final Uri picked) {
        final boolean week = pictureForWeek;
        final long id = pictureForId;
        final App app = app();
        if (id == 0) return;
        app.background.execute(new Runnable() {
            @Override
            public void run() {
                boolean worked = false;
                try {
                    String file = picked == null ? app.proofs.keepShot()
                            : app.proofs.copy(getContentResolver(), picked);
                    String old = app.store.proof(week, id);
                    worked = app.store.setProof(week, id, file);
                    app.proofs.delete(worked ? old : file);
                } catch (IOException | RuntimeException | OutOfMemoryError e) {
                    // Said below. The entry keeps the picture it had.
                }
                app.tell(new App.Done() {
                    @Override
                    public void done(boolean saved) {
                        if (isDestroyed()) return;
                        say(saved ? R.string.proof_saved : R.string.proof_failed);
                        pictureChanged();
                    }
                }, worked);
            }
        });
    }

    private void clearLostPictures() {
        final App app = app();
        app.background.execute(new Runnable() {
            @Override
            public void run() {
                app.proofs.deleteAllBut(app.store.proofs());
            }
        });
    }

    // The plan and its currency

    private void editPlan() {
        View form = getLayoutInflater().inflate(R.layout.dialog_plan, null);
        final EditText step = form.findViewById(R.id.plan_step);
        final EditText weeks = form.findViewById(R.id.plan_weeks);
        final Button start = form.findViewById(R.id.plan_start);
        final Button currency = form.findViewById(R.id.plan_currency);
        final TextView stepLabel = form.findViewById(R.id.plan_step_label);
        final TextView sum = form.findViewById(R.id.plan_sum);
        final LocalDate[] day = {now.plan.start};
        final Unit[] unit = {now.plan.unit};
        final AmountField typing = AmountField.attach(step, unit[0].decimals);

        final Changed preview = new Changed() {
            @Override
            public void afterTextChanged(Editable s) {
                long money = Money.parse(step.getText(), unit[0]);
                int number = Money.number(weeks.getText(), 0).intValue();
                boolean fits = money >= 1 && money <= unit[0].most() && number >= 1 && number <= Plan.MAX_WEEKS;
                sum.setVisibility(fits ? View.VISIBLE : View.INVISIBLE);
                if (!fits) return;
                Plan draft = new Plan(day[0], money, number, unit[0]);
                sum.setText(getString(R.string.plan_total, Money.format(draft.amountFor(1), unit[0]),
                        Money.format(draft.amountFor(2), unit[0]), Money.format(draft.planTotal(), unit[0])));
            }
        };
        step.addTextChangedListener(preview);
        weeks.addTextChangedListener(preview);
        currency.setText(unit[0].toString());
        stepLabel.setText(getString(R.string.plan_step, unit[0].sign()));
        weeks.setText(String.valueOf(now.plan.weeks));
        step.setText(Money.digits(now.plan.step, unit[0]));
        step.setSelection(step.length());
        start.setText(LONG_DAY.format(day[0]));

        currency.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickCurrency(new Picked() {
                    @Override
                    public void picked(Unit chosen) {
                        if (chosen == unit[0]) return;
                        unit[0] = chosen;
                        currency.setText(chosen.toString());
                        stepLabel.setText(getString(R.string.plan_step, chosen.sign()));
                        step.setText("");
                        step.setError(null);
                        typing.setDecimals(chosen.decimals);
                        suggestStep(step, chosen);
                        if (chosen == now.plan.unit || app().ratesAreFresh()) return;
                        app().updateRates(new App.Done() {
                            @Override
                            public void done(boolean worked) {
                                if (!isDestroyed() && unit[0] == chosen && step.length() == 0) {
                                    suggestStep(step, chosen);
                                }
                            }
                        });
                    }
                });
            }
        });
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new DatePickerDialog(MainActivity.this, new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker picker, int year, int month, int dayOfMonth) {
                        day[0] = LocalDate.of(year, month + 1, dayOfMonth);
                        start.setText(LONG_DAY.format(day[0]));
                    }
                }, day[0].getYear(), day[0].getMonthValue() - 1, day[0].getDayOfMonth()).show();
            }
        });

        show(new AlertDialog.Builder(this)
                .setTitle(R.string.plan_title)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null), false);
        onPositive(dialog, new Runnable() {
            @Override
            public void run() {
                long money = amountIn(step, unit[0]);
                if (money == 0) return;
                // The plan can't end before a week that is already in.
                int fewest = now.paid.isEmpty() ? 1 : now.paid.lastKey();
                int number = Money.number(weeks.getText(), 0).intValue();
                if (number < fewest || number > Plan.MAX_WEEKS) {
                    weeks.setError(getString(R.string.weeks_wrong, fewest, Plan.MAX_WEEKS));
                    weeks.requestFocus();
                    return;
                }
                Plan plan = new Plan(day[0], money, number, unit[0]);
                if (plan.unit != now.plan.unit && !now.isEmpty()) {
                    askToConvert(plan);
                    return;
                }
                store.savePlan(plan);
                dialog.dismiss();
                refresh();
            }
        });
    }

    /** Fills in this plan's step in another currency, to one meaningful digit so that it stays easy to add. */
    private void suggestStep(EditText step, Unit unit) {
        if (unit == now.plan.unit) {
            step.setText(Money.digits(now.plan.step, unit));
        } else {
            Rates.Rate rate = store.rates().find(now.plan.unit, unit);
            if (rate == null) return;
            try {
                long amount = Money.round(Money.convert(now.plan.step, now.plan.unit, unit, rate.value));
                step.setText(Money.digits(Math.min(amount, unit.most()), unit));
            } catch (ArithmeticException e) {
                return; // Too large to suggest, so it stays empty.
            }
        }
        step.setSelection(step.length());
    }

    /** A change of currency converts the records. The person sees the rate and the new total before it happens. */
    private void askToConvert(final Plan plan) {
        View form = getLayoutInflater().inflate(R.layout.dialog_convert, null);
        final EditText field = form.findViewById(R.id.rate);
        final TextView dayText = form.findViewById(R.id.rate_day);
        final TextView sum = form.findViewById(R.id.convert_sum);
        Rates.Rate rate = store.rates().find(now.plan.unit, plan.unit);
        final RateField typed = new RateField(this, (TextView) form.findViewById(R.id.rate_label), field,
                now.plan.unit, plan.unit, rate);
        Changed preview = new Changed() {
            @Override
            public void afterTextChanged(Editable s) {
                BigDecimal value = typed.value();
                String text = "";
                try {
                    if (value != null) {
                        text = getString(R.string.convert_sum, money(now.total()),
                                Money.format(now.totalIn(plan.unit, value), plan.unit));
                    }
                } catch (ArithmeticException e) {
                    text = getString(R.string.rate_too_much);
                }
                sum.setText(text);
            }
        };
        field.addTextChangedListener(preview);
        preview.afterTextChanged(null);
        dayText.setText(rateDay(rate, false));

        showUpper(new AlertDialog.Builder(this)
                .setTitle(getString(R.string.convert_title, plan.unit.name))
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.convert, null), false);
        onPositive(upper, new Runnable() {
            @Override
            public void run() {
                BigDecimal value = typed.value();
                if (value == null) {
                    field.setError(getString(R.string.rate_wrong));
                    return;
                }
                try {
                    now.totalIn(plan.unit, value);
                } catch (ArithmeticException e) {
                    field.setError(getString(R.string.rate_too_much));
                    return;
                }
                store.changeCurrency(now, plan, value);
                upper.dismiss();
                dialog.dismiss();
                refresh();
            }
        });
        if (rate != null) return;
        dayText.setText(rateDay(null, true));
        app().updateRates(new App.Done() {
            @Override
            public void done(boolean worked) {
                if (isDestroyed() || !upper.isShowing()) return;
                Rates.Rate found = store.rates().find(now.plan.unit, plan.unit);
                if (field.length() == 0) typed.fill(found);
                dayText.setText(rateDay(found, false));
            }
        });
    }

    private String rateDay(Rates.Rate rate, boolean looking) {
        if (rate == null) return getString(looking ? R.string.rate_looking : R.string.rate_none_yet);
        return getString(rate.own ? R.string.rates_own_day : R.string.rates_day, LONG_DAY.format(rate.day));
    }

    /** The list under the header: every week of the plan, or every side pot entry. */
    private final class Rows extends BaseAdapter {
        private static final int ROW = 0;
        private static final int EMPTY = 1;

        private boolean empty() {
            return showSide && now.extras.isEmpty();
        }

        @Override
        public int getCount() {
            if (empty()) return 1;
            return showSide ? now.extras.size() : now.plan.weeks;
        }

        @Override
        public Object getItem(int position) {
            if (empty()) return null;
            return showSide ? now.extras.get(position) : (Object) (position + 1);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return empty() ? EMPTY : ROW;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return !empty();
        }

        @Override
        public View getView(int position, View old, ViewGroup parent) {
            int layout = empty() ? R.layout.empty : R.layout.row;
            View row = old != null ? old : getLayoutInflater().inflate(layout, parent, false);
            if (empty()) return row;
            if (showSide) showExtra(row, now.extras.get(position));
            else showWeek(row, position + 1);
            return row;
        }

        private void showExtra(View row, Entry extra) {
            row.findViewById(R.id.mark).setVisibility(View.GONE);
            TextView detail = row.findViewById(R.id.detail);
            text(row, R.id.title, extra.note.isEmpty() ? getString(R.string.extra_plain) : extra.note);
            detail.setText(LONG_DAY.format(extra.day));
            detail.setTextColor(getColor(R.color.ink_soft));
            text(row, R.id.amount, money(extra.amount));
            row.findViewById(R.id.has_proof).setVisibility(extra.proof != null ? View.VISIBLE : View.GONE);
        }

        private void showWeek(View row, int week) {
            boolean in = now.paid.containsKey(week);
            boolean current = week == now.currentWeek;
            boolean missed = !in && week < now.currentWeek;
            ImageView mark = row.findViewById(R.id.mark);
            mark.setVisibility(View.VISIBLE);
            mark.setImageResource(in ? R.drawable.week_in : current ? R.drawable.week_now
                    : missed ? R.drawable.week_missed : R.drawable.week_out);
            mark.setContentDescription(getString(in ? R.string.state_in : R.string.state_out));

            String from = SHORT_DAY.format(now.plan.firstDayOf(week));
            String to = SHORT_DAY.format(now.plan.lastDayOf(week));
            TextView detail = row.findViewById(R.id.detail);
            detail.setText(current ? getString(R.string.range_now, to)
                    : getString(missed ? R.string.range_missed : R.string.range, from, to));
            detail.setTextColor(getColor(missed ? R.color.missed_text : R.color.ink_soft));
            text(row, R.id.title, getString(R.string.week_name, week));
            text(row, R.id.amount, money(now.amountOf(week)));
            row.findViewById(R.id.has_proof).setVisibility(
                    in && now.paid.get(week).proof != null ? View.VISIBLE : View.GONE);
        }

        private void text(View row, int id, String value) {
            ((TextView) row.findViewById(id)).setText(value);
        }
    }
}
