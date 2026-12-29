package app.weeklypot;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Draws the savings chart. Touching or dragging across it picks a week. */
public final class ChartView extends View {
    interface OnWeek {
        void onWeek(int week);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float dp;
    private Snapshot data;
    private boolean total;
    private int chosen;
    private OnWeek onWeek;
    private float downX;

    private float left;
    private float right;
    private float top;
    private float floor;
    private double most;

    public ChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        paint.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
    }

    void setOnWeek(OnWeek listener) {
        onWeek = listener;
    }

    void show(Snapshot snapshot, boolean runningTotal, int week) {
        data = snapshot;
        total = runningTotal;
        chosen = week;
        invalidate();
    }

    /** The space between gridlines: 1, 2 or 5 times a power of ten, for about four lines. */
    static double gridStep(double most) {
        double raw = most / 4;
        double power = Math.pow(10, Math.floor(Math.log10(raw)));
        double lead = raw / power;
        return (lead <= 1 ? 1 : lead <= 2 ? 2 : lead <= 5 ? 5 : 10) * power;
    }

    private int color(int id) {
        return getContext().getColor(id);
    }

    private float x(int week) {
        return left + (right - left) * (week - 0.5f) / data.plan.weeks;
    }

    private float y(long amount) {
        return (float) (floor - (floor - top) * (amount / (double) data.plan.unit.parts) / most);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (data == null || getWidth() == 0) return;
        Plan plan = data.plan;
        long highest = total ? Math.max(plan.planTotal(), data.weeklyTotal) : plan.amountFor(plan.weeks);
        if (!total) for (Entry week : data.paid.values()) highest = Math.max(highest, week.amount);
        double step = gridStep(highest / (double) plan.unit.parts);
        most = Math.ceil(highest / (double) plan.unit.parts / step - 1e-9) * step;

        float line = paint.getFontSpacing();
        float labels = 0;
        for (double value = 0; value <= most * 1.0001; value += step) {
            labels = Math.max(labels, paint.measureText(Money.brief(value)));
        }
        left = labels + 8 * dp;
        right = getWidth() - 2 * dp;
        top = line;
        floor = getHeight() - line - 8 * dp;

        paint.setStyle(Paint.Style.FILL);
        for (double value = 0; value <= most * 1.0001; value += step) {
            float at = (float) (floor - (floor - top) * value / most);
            paint.setColor(color(value == 0 ? R.color.track : R.color.line));
            canvas.drawRect(left, at, right, at + Math.max(1, dp), paint);
            paint.setColor(color(R.color.ink_soft));
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(Money.brief(value), left - 8 * dp, at + line * 0.3f, paint);
        }
        drawWeekNumbers(canvas);
        if (total) drawLines(canvas);
        else drawBars(canvas);
    }

    private void drawWeekNumbers(Canvas canvas) {
        int weeks = data.plan.weeks;
        String first = getContext().getString(R.string.chart_axis) + " 1";
        paint.setColor(color(R.color.ink_soft));
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(first, left, getHeight() - 2 * dp, paint);
        float taken = left + paint.measureText(first) + 12 * dp;
        paint.setTextAlign(Paint.Align.RIGHT);
        if (weeks == 1) return;
        canvas.drawText(String.valueOf(weeks), right, getHeight() - 2 * dp, paint);
        float end = right - paint.measureText(String.valueOf(weeks)) - 12 * dp;
        paint.setTextAlign(Paint.Align.CENTER);
        int step = Math.max(1, (int) gridStep(weeks));
        for (int week = step; week < weeks; week += step) {
            float half = paint.measureText(String.valueOf(week)) / 2;
            if (x(week) - half < taken || x(week) + half > end) continue;
            canvas.drawText(String.valueOf(week), x(week), getHeight() - 2 * dp, paint);
        }
    }

    private void drawBars(Canvas canvas) {
        Plan plan = data.plan;
        float slot = (right - left) / plan.weeks;
        float width = Math.min(24 * dp, slot - Math.min(2 * dp, slot * 0.3f));
        float round = Math.min(4 * dp, width / 2);
        paint.setColor(color(R.color.press));
        float half = Math.max(slot / 2, 3 * dp);
        canvas.drawRect(x(chosen) - half, top, x(chosen) + half, floor, paint);
        for (int week = 1; week <= plan.weeks; week++) {
            boolean in = data.paid.containsKey(week);
            paint.setColor(color(in ? R.color.chart_in
                    : week < data.currentWeek ? R.color.chart_missed : R.color.chart_plan));
            float from = x(week) - width / 2;
            float up = Math.min(y(data.amountOf(week)), floor - dp);
            float bend = Math.min(round, floor - up);
            path.reset();
            path.addRoundRect(from, up, from + width, floor,
                    new float[] {bend, bend, bend, bend, 0, 0, 0, 0}, Path.Direction.CW);
            canvas.drawPath(path, paint);
        }
    }

    private void drawLines(Canvas canvas) {
        Plan plan = data.plan;
        paint.setColor(color(R.color.ink_soft));
        canvas.drawRect(x(chosen) - dp / 2, top, x(chosen) + dp / 2, floor, paint);
        path.reset();
        for (int week = 1; week <= plan.weeks; week++) {
            if (week == 1) path.moveTo(x(1), y(plan.totalThrough(1)));
            else path.lineTo(x(week), y(plan.totalThrough(week)));
        }
        stroke(canvas, R.color.chart_plan);

        int last = data.lastSavedWeek();
        long saved = 0;
        path.reset();
        for (int week = 1; week <= last; week++) {
            Entry entry = data.paid.get(week);
            if (entry != null) saved += entry.amount;
            if (week == 1) path.moveTo(x(1), y(saved));
            else path.lineTo(x(week), y(saved));
        }
        if (last > 0) {
            stroke(canvas, R.color.chart_in);
            dot(canvas, x(last), y(saved), R.color.chart_in);
        }
        dot(canvas, x(chosen), y(plan.totalThrough(chosen)), R.color.ink_soft);
    }

    private void stroke(Canvas canvas, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * dp);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color(color));
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void dot(Canvas canvas, float x, float y, int color) {
        paint.setColor(color(R.color.ground));
        canvas.drawCircle(x, y, 6 * dp, paint);
        paint.setColor(color(color));
        canvas.drawCircle(x, y, 4 * dp, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (data == null) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) downX = event.getX();
        // A sideways drag stays on the chart. An up or down one still scrolls the screen.
        if (Math.abs(event.getX() - downX) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
        int week = (int) Math.floor((event.getX() - left) / (right - left) * data.plan.weeks) + 1;
        week = Math.max(1, Math.min(data.plan.weeks, week));
        if (week != chosen && onWeek != null) onWeek.onWeek(week);
        if (event.getActionMasked() == MotionEvent.ACTION_UP) performClick();
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
