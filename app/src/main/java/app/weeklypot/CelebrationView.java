package app.weeklypot;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/**
 * The effect when money goes in: a tick draws itself, the amount shows, and coins fly out. It lets every touch
 * through. With animations switched off on the phone, it shows the tick and the amount without moving.
 */
public final class CelebrationView extends View {
    private static final long LASTS_MS = 1700;
    private static final int COINS = 28;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tick = new Path();
    private final Path drawn = new Path();
    private final float[] angle = new float[COINS];
    private final float[] speed = new float[COINS];
    private final float[] spin = new float[COINS];
    private final Random random = new Random();
    private final float dp;
    private ValueAnimator animator;
    private String amount = "";
    private int color;
    private float time;
    private boolean still;

    public CelebrationView(Context context, AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void play(String text, int potColor) {
        if (animator != null) animator.cancel();
        amount = text;
        color = potColor;
        still = !ValueAnimator.areAnimatorsEnabled();
        for (int i = 0; i < COINS; i++) {
            angle[i] = (float) (-Math.PI / 2 + (random.nextFloat() - 0.5f) * Math.PI * 1.5f);
            speed[i] = 260 + random.nextFloat() * 380;
            spin[i] = 6 + random.nextFloat() * 10;
        }
        time = still ? 0.6f : 0;
        setVisibility(VISIBLE);
        invalidate();
        if (still) {
            postDelayed(new Runnable() {
                @Override
                public void run() {
                    setVisibility(GONE);
                }
            }, LASTS_MS);
            return;
        }
        animator = ValueAnimator.ofFloat(0, 1).setDuration(LASTS_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                time = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                setVisibility(GONE);
            }
        });
        animator.start();
    }

    /** Freezes the effect at a moment from 0 to 1, for pictures of it. */
    void freeze(float at) {
        animator.removeAllListeners();
        animator.cancel();
        time = at;
        setVisibility(VISIBLE);
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) animator.cancel();
    }

    /** How far a part of the effect is, from 0 at {@code from} to 1 at {@code to}. */
    private float part(float from, float to) {
        return Math.max(0, Math.min(1, (time - from) / (to - from)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float x = getWidth() / 2f;
        float y = getHeight() * 0.36f;
        int alpha = (int) (255 * (1 - part(0.82f, 1)));
        if (!still) drawCoins(canvas, x, y, alpha);

        float in = part(0, 0.16f);
        float pop = still ? 1 : (float) (1 + 1.7 * Math.pow(in - 1, 3) + 0.7 * Math.pow(in - 1, 2)); // Overshoots a little.
        canvas.save();
        canvas.scale(pop, pop, x, y);

        paint.setTextSize(24 * getResources().getDisplayMetrics().scaledDensity);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.CENTER);
        float most = getWidth() - 88 * dp;
        float width = paint.measureText(amount);
        if (width > most) {
            paint.setTextSize(paint.getTextSize() * most / width);
            width = most;
        }
        float half = Math.max(76 * dp, width / 2 + 28 * dp);
        paint.setColor(getContext().getColor(R.color.card));
        paint.setAlpha(alpha);
        paint.setShadowLayer(12 * dp, 0, 4 * dp, (alpha / 4) << 24);
        canvas.drawRoundRect(x - half, y - 72 * dp, x + half, y + 72 * dp, 20 * dp, 20 * dp, paint);
        paint.clearShadowLayer();

        paint.setColor(color);
        paint.setAlpha(alpha);
        canvas.drawCircle(x, y - 20 * dp, 32 * dp, paint);
        tick.reset();
        tick.moveTo(x - 14 * dp, y - 19 * dp);
        tick.lineTo(x - 4 * dp, y - 9 * dp);
        tick.lineTo(x + 15 * dp, y - 31 * dp);
        PathMeasure measure = new PathMeasure(tick, false);
        drawn.reset();
        measure.getSegment(0, measure.getLength() * part(0.12f, 0.3f), drawn, true);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5 * dp);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(getContext().getColor(R.color.card));
        paint.setAlpha(alpha);
        canvas.drawPath(drawn, paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setColor(getContext().getColor(R.color.ink));
        paint.setAlpha(alpha);
        canvas.drawText(amount, x, y + 48 * dp, paint);
        canvas.restore();
    }

    private void drawCoins(Canvas canvas, float x, float y, int alpha) {
        float seconds = Math.max(0, time - 0.08f) * LASTS_MS / 1000;
        if (seconds == 0) return;
        int coin = getContext().getColor(R.color.coin);
        for (int i = 0; i < COINS; i++) {
            float across = x + (float) Math.cos(angle[i]) * speed[i] * seconds * dp;
            float down = y + (float) (Math.sin(angle[i]) * speed[i] * seconds + 420 * seconds * seconds) * dp;
            float tall = (6 + i % 4) * dp;
            float wide = tall * Math.max(0.15f, Math.abs((float) Math.cos(spin[i] * seconds)));
            paint.setColor(i % 3 == 0 ? color : coin);
            paint.setAlpha(alpha);
            canvas.drawOval(across - wide, down - tall, across + wide, down + tall, paint);
        }
    }
}
