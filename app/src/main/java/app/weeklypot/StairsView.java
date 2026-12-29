package app.weeklypot;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** The plan as a staircase: one bar a week, each one step taller, filled once the week is in. */
public final class StairsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Snapshot data;

    public StairsView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void show(Snapshot snapshot) {
        data = snapshot;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (data == null || getWidth() == 0) return;
        float density = getResources().getDisplayMetrics().density;
        int weeks = data.plan.weeks;
        float slot = (float) getWidth() / weeks;
        float gap = Math.min(slot * 0.3f, 3 * density);
        float marker = 8 * density;
        float room = getHeight() - marker;
        float least = 3 * density;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int week = 1; week <= weeks; week++) {
            boolean in = data.paid.containsKey(week);
            boolean missed = !in && week < data.currentWeek;
            paint.setColor(getContext().getColor(in ? R.color.weekly : missed ? R.color.missed : R.color.track));
            int place = rtl ? weeks - week : week - 1;
            float left = place * slot;
            float height = least + (room - least) * week / weeks;
            float radius = Math.min((slot - gap) / 2, 2 * density);
            canvas.drawRoundRect(left, room - height, left + slot - gap, room, radius, radius, paint);
            if (week == data.currentWeek) {
                paint.setColor(getContext().getColor(R.color.ink));
                canvas.drawCircle(left + (slot - gap) / 2, getHeight() - 2.5f * density, 2.5f * density, paint);
            }
        }
    }
}
