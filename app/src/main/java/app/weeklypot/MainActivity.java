package app.weeklypot;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The app's one screen: the totals, this week's step, and the list of weeks or side pot entries. */
public final class MainActivity extends Activity {
    private static final String STATE_SIDE = "side";
    private static final long DOUBLE_TAP_MS = 700;

    private final DateTimeFormatter shortDay = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private final DateTimeFormatter longDay = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
    private final Rows rows = new Rows();

    private Store store;
    private Snapshot now;
    private boolean showSide;
    private long lastAdd = -DOUBLE_TAP_MS;
    AlertDialog dialog;

    private TextView total;
    private TextView weeklyTotal;
    private TextView sideTotal;
    private TextView where;
    private TextView status;
    private StairsView stairs;
    private Button addWeek;
    private View tabWeeks;
    private View tabSide;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        showSide = state != null && state.getBoolean(STATE_SIDE);

        setContentView(R.layout.main);
        ListView list = findViewById(R.id.list);
        keepClearOfBars(findViewById(R.id.frame), list);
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

        addWeek.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addDueWeek();
            }
        });
        header.findViewById(R.id.add_extra).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editExtra(null);
            }
        });
        header.findViewById(R.id.settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editPlan();
            }
        });
        View.OnClickListener tabs = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSide = v == tabSide;
                refresh();
            }
        };
        tabWeeks.setOnClickListener(tabs);
        tabSide.setOnClickListener(tabs);

        refresh();
        list.setAdapter(rows);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Object item = parent.getItemAtPosition(position);
                if (item instanceof Extra) editExtra((Extra) item);
                else if (item instanceof Integer) askAboutWeek((Integer) item);
            }
        });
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
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        store.close();
        super.onDestroy();
    }

    /**
     * Android 15 and later draw apps behind the status and navigation bars. The frame stays clear of the
     * top and sides; the list scrolls behind the bottom bar but can be scrolled clear of it.
     */
    private static void keepClearOfBars(View frame, final View list) {
        frame.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    v.setPadding(bars.left, bars.top, bars.right, 0);
                    list.setPadding(0, 0, 0, bars.bottom);
                } else {
                    v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(), 0);
                    list.setPadding(0, 0, 0, insets.getSystemWindowInsetBottom());
                }
                return insets;
            }
        });
    }

    /** Reads everything back from storage and shows it, so the screen never differs from what is saved. */
    private void refresh() {
        LocalDate today = LocalDate.now();
        Plan plan = store.plan(today);
        now = new Snapshot(plan, store.paidWeeks(), store.extras(), today);

        total.setText(Money.format(now.total()));
        weeklyTotal.setText(Money.format(now.weeklyTotal));
        sideTotal.setText(Money.format(now.sideTotal));
        stairs.show(now);
        stairs.setContentDescription(getString(R.string.stairs, now.paid.size(), plan.weeks));

        if (now.currentWeek < 1) {
            where.setText(getString(R.string.where_before, longDay.format(plan.start)));
        } else if (now.currentWeek > plan.weeks) {
            where.setText(getString(R.string.where_after, plan.weeks));
        } else {
            where.setText(getString(R.string.where_running, now.currentWeek, plan.weeks,
                    shortDay.format(plan.firstDayOf(now.currentWeek)),
                    shortDay.format(plan.lastDayOf(now.currentWeek))));
        }

        if (now.dueWeek > 0) {
            addWeek.setVisibility(View.VISIBLE);
            addWeek.setText(getString(R.string.add_week,
                    Money.format(plan.amountFor(now.dueWeek)), now.dueWeek));
        } else {
            addWeek.setVisibility(View.GONE);
        }
        showStatus(plan);

        tabWeeks.setSelected(!showSide);
        tabSide.setSelected(showSide);
        rows.notifyDataSetChanged();
    }

    private void showStatus(Plan plan) {
        status.setVisibility(View.VISIBLE);
        status.setTextColor(getColor(R.color.ink));
        if (now.missedWeeks > 0) {
            status.setTextColor(getColor(R.color.missed_text));
            status.setText(getResources().getQuantityString(R.plurals.missed, now.missedWeeks,
                    now.missedWeeks, Money.format(now.missedAmount)));
        } else if (now.paid.size() >= plan.weeks) {
            status.setText(R.string.plan_complete);
        } else if (now.dueWeek == 0 && now.currentWeek >= 1) {
            int next = now.currentWeek + 1;
            while (now.paid.containsKey(next)) next++;
            status.setText(next > plan.weeks ? getString(R.string.up_to_date)
                    : getString(R.string.up_to_date_next, next,
                            shortDay.format(plan.firstDayOf(next)), Money.format(plan.amountFor(next))));
        } else {
            status.setVisibility(View.GONE);
        }
    }

    private void addDueWeek() {
        // After a tap the button moves on to the next missed week, so a double tap must not add two.
        long tapped = SystemClock.elapsedRealtime();
        if (tapped - lastAdd < DOUBLE_TAP_MS) return;
        lastAdd = tapped;
        if (now.dueWeek == 0) return;
        store.addWeek(now.dueWeek, now.plan.amountFor(now.dueWeek), LocalDate.now());
        refresh();
    }

    private void askAboutWeek(final int week) {
        final boolean in = now.paid.containsKey(week);
        final long amount = now.amountOf(week);
        show(new AlertDialog.Builder(this)
                .setTitle(getString(in ? R.string.ask_remove_week : R.string.ask_add_week, week))
                .setMessage(getString(in ? R.string.ask_remove_week_text : R.string.ask_add_week_text,
                        Money.format(amount)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(in ? R.string.take_out : R.string.add, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (in) store.removeWeek(week);
                        else store.addWeek(week, amount, LocalDate.now());
                        refresh();
                    }
                }), false);
    }

    /** Adds a side pot entry, or changes {@code entry} when there is one. */
    private void editExtra(final Extra entry) {
        View form = getLayoutInflater().inflate(R.layout.dialog_extra, null);
        final EditText amount = form.findViewById(R.id.extra_amount);
        final EditText note = form.findViewById(R.id.extra_note);
        AmountField.attach(amount);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(entry == null ? R.string.extra_new : R.string.extra_edit)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(entry == null ? R.string.add : R.string.save, null);
        if (entry != null) {
            amount.setText(Money.digits(entry.amount));
            amount.setSelection(amount.length());
            note.setText(entry.note);
            builder.setNeutralButton(R.string.delete, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    store.removeExtra(entry.id);
                    refresh();
                }
            });
        }
        show(builder, true);
        amount.requestFocus();
        // Set here and not in the builder, so that a wrong amount keeps the form open.
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long value = amountIn(amount);
                if (value == 0) return;
                String text = note.getText().toString().trim();
                if (entry == null) store.addExtra(value, text, LocalDate.now());
                else store.changeExtra(entry.id, value, text);
                dialog.dismiss();
                showSide = true;
                refresh();
            }
        });
    }

    private void editPlan() {
        View form = getLayoutInflater().inflate(R.layout.dialog_plan, null);
        final EditText step = form.findViewById(R.id.plan_step);
        final EditText weeks = form.findViewById(R.id.plan_weeks);
        final Button start = form.findViewById(R.id.plan_start);
        final TextView sum = form.findViewById(R.id.plan_sum);
        final LocalDate[] day = {now.plan.start};
        AmountField.attach(step);

        TextWatcher preview = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int at, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int at, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                long money = Money.parse(step.getText());
                long number = Money.parse(weeks.getText());
                boolean fits = money >= 1 && money <= Plan.MAX_AMOUNT && number >= 1 && number <= Plan.MAX_WEEKS;
                sum.setVisibility(fits ? View.VISIBLE : View.INVISIBLE);
                if (!fits) return;
                Plan draft = new Plan(day[0], money, (int) number);
                sum.setText(getString(R.string.plan_total, Money.format(draft.amountFor(1)),
                        Money.format(draft.amountFor(2)), Money.format(draft.planTotal())));
            }
        };
        step.addTextChangedListener(preview);
        weeks.addTextChangedListener(preview);
        step.setText(Money.digits(now.plan.step));
        step.setSelection(step.length());
        weeks.setText(String.valueOf(now.plan.weeks));
        start.setText(longDay.format(day[0]));
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new DatePickerDialog(MainActivity.this, new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker picker, int year, int month, int dayOfMonth) {
                        day[0] = LocalDate.of(year, month + 1, dayOfMonth);
                        start.setText(longDay.format(day[0]));
                    }
                }, day[0].getYear(), day[0].getMonthValue() - 1, day[0].getDayOfMonth()).show();
            }
        });

        show(new AlertDialog.Builder(this)
                .setTitle(R.string.plan_title)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null), false);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long money = amountIn(step);
                if (money == 0) return;
                // The plan can't end before a week that is already in.
                int fewest = now.paid.isEmpty() ? 1 : now.paid.lastKey();
                long number = Money.parse(weeks.getText());
                if (number < fewest || number > Plan.MAX_WEEKS) {
                    weeks.setError(getString(R.string.weeks_wrong, fewest, Plan.MAX_WEEKS));
                    weeks.requestFocus();
                    return;
                }
                store.savePlan(new Plan(day[0], money, (int) number));
                dialog.dismiss();
                refresh();
            }
        });
    }

    /** The amount typed in {@code field}, or 0 with an error shown on it. */
    private long amountIn(EditText field) {
        long value = Money.parse(field.getText());
        if (value >= 1 && value <= Plan.MAX_AMOUNT) return value;
        field.setError(getString(R.string.amount_wrong, Money.format(Plan.MAX_AMOUNT)));
        field.requestFocus();
        return 0;
    }

    private void show(AlertDialog.Builder builder, boolean keyboard) {
        if (dialog != null) dialog.dismiss();
        dialog = builder.create();
        if (keyboard) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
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

        private void showExtra(View row, Extra extra) {
            row.findViewById(R.id.mark).setVisibility(View.GONE);
            TextView detail = row.findViewById(R.id.detail);
            text(row, R.id.title, extra.note.isEmpty() ? getString(R.string.extra_plain) : extra.note);
            detail.setText(longDay.format(extra.day));
            detail.setTextColor(getColor(R.color.ink_soft));
            text(row, R.id.amount, Money.format(extra.amount));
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

            String from = shortDay.format(now.plan.firstDayOf(week));
            String to = shortDay.format(now.plan.lastDayOf(week));
            TextView detail = row.findViewById(R.id.detail);
            detail.setText(current ? getString(R.string.range_now, to)
                    : getString(missed ? R.string.range_missed : R.string.range, from, to));
            detail.setTextColor(getColor(missed ? R.color.missed_text : R.color.ink_soft));
            text(row, R.id.title, getString(R.string.week_name, week));
            text(row, R.id.amount, Money.format(now.amountOf(week)));
        }

        private void text(View row, int id, String value) {
            ((TextView) row.findViewById(id)).setText(value);
        }
    }
}
