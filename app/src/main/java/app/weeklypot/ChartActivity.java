package app.weeklypot;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.time.LocalDate;

/** The whole plan as a chart: what each week puts in, or what it adds up to. */
public final class ChartActivity extends Screen {
    private static final String STATE_TOTAL = "total";
    private static final String STATE_WEEK = "week";

    private Snapshot data;
    private ChartView chart;
    private boolean total;
    private int week;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.chart);
        View frame = findViewById(R.id.frame);
        keepClearOfBars(frame, ((ViewGroup) frame).getChildAt(0));
        closeOn(findViewById(R.id.back));

        LocalDate today = LocalDate.now();
        Store store = app().store;
        data = new Snapshot(store.plan(today), store.paidWeeks(), store.extras(), today);
        total = state != null && state.getBoolean(STATE_TOTAL);
        week = state != null ? state.getInt(STATE_WEEK) : Math.max(1, Math.min(data.plan.weeks, data.currentWeek));

        chart = findViewById(R.id.chart_view);
        chart.setOnWeek(new ChartView.OnWeek() {
            @Override
            public void onWeek(int touched) {
                select(touched);
            }
        });
        View.OnClickListener taps = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int id = v.getId();
                if (id == R.id.chart_before) week = Math.max(1, week - 1);
                else if (id == R.id.chart_after) week = Math.min(data.plan.weeks, week + 1);
                else total = id == R.id.chart_tab_total;
                select(week);
            }
        };
        for (int id : new int[] {R.id.chart_before, R.id.chart_after, R.id.chart_tab_week, R.id.chart_tab_total}) {
            findViewById(id).setOnClickListener(taps);
        }
        text(R.id.chart_end, getString(R.string.chart_end, money(data.plan.planTotal()),
                LONG_DAY.format(data.plan.lastDayOf(data.plan.weeks))));
        select(week);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_TOTAL, total);
        out.putInt(STATE_WEEK, week);
    }

    private String money(long amount) {
        return Money.format(amount, data.plan.unit);
    }

    private void text(int id, String value) {
        ((TextView) findViewById(id)).setText(value);
    }

    private void select(int chosen) {
        week = chosen;
        Plan plan = data.plan;
        text(R.id.chart_when, getString(R.string.chart_when, week, SHORT_DAY.format(plan.firstDayOf(week)),
                LONG_DAY.format(plan.lastDayOf(week))));
        text(R.id.chart_amount, money(total ? plan.totalThrough(week) : data.amountOf(week)));
        text(R.id.chart_more, !total ? getString(R.string.chart_by_then, money(plan.totalThrough(week)))
                : week <= data.lastSavedWeek() ? getString(R.string.chart_saved_by, money(data.savedThrough(week)),
                        money(plan.totalThrough(week))) : "");

        findViewById(R.id.chart_tab_week).setSelected(!total);
        findViewById(R.id.chart_tab_total).setSelected(total);
        findViewById(R.id.chart_key_week).setVisibility(total ? View.GONE : View.VISIBLE);
        findViewById(R.id.chart_key_total).setVisibility(total ? View.VISIBLE : View.GONE);
        findViewById(R.id.chart_before).setEnabled(week > 1);
        findViewById(R.id.chart_after).setEnabled(week < plan.weeks);
        findViewById(R.id.chart_before).setAlpha(week > 1 ? 1 : 0.3f);
        findViewById(R.id.chart_after).setAlpha(week < plan.weeks ? 1 : 0.3f);
        chart.show(data, total, week);
        chart.setContentDescription(getString(R.string.stairs, data.paid.size(), plan.weeks) + ". "
                + ((TextView) findViewById(R.id.chart_end)).getText());
    }
}
