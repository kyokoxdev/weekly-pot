package app.weeklypot;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** Shows a picture that can be pinched, dragged and double tapped to read the small print. */
public final class ZoomView extends ImageView {
    private static final float CLOSEST = 8;

    private final Matrix place = new Matrix();
    private final float[] values = new float[9];
    private final ScaleGestureDetector pinch;
    private final GestureDetector drag;
    private Bitmap picture;
    private float fit = 1;

    public ZoomView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoom(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        drag = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent from, MotionEvent to, float x, float y) {
                place.postTranslate(-x, -y);
                settle();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                boolean close = zoomed() > 1.5f;
                zoom(close ? 1 / zoomed() : 3, e.getX(), e.getY());
                return true;
            }
        });
    }

    void show(Bitmap bitmap) {
        picture = bitmap;
        setImageBitmap(bitmap);
        fitWhole();
    }

    /** How much closer than the whole picture this is. */
    float zoomed() {
        place.getValues(values);
        return values[Matrix.MSCALE_X] / fit;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        fitWhole();
    }

    private void fitWhole() {
        if (picture == null || getWidth() == 0) return;
        fit = Math.min(getWidth() / (float) picture.getWidth(), getHeight() / (float) picture.getHeight());
        place.setScale(fit, fit);
        settle();
    }

    void zoom(float by, float x, float y) {
        if (picture == null) return;
        by = Math.max(1 / zoomed(), Math.min(CLOSEST / zoomed(), by));
        place.postScale(by, by, x, y);
        settle();
    }

    /** Keeps the picture's edges on the screen's edges, and centres it where it is smaller than the screen. */
    private void settle() {
        if (picture == null) return;
        place.getValues(values);
        float wide = picture.getWidth() * values[Matrix.MSCALE_X];
        float tall = picture.getHeight() * values[Matrix.MSCALE_Y];
        values[Matrix.MTRANS_X] = kept(values[Matrix.MTRANS_X], wide, getWidth());
        values[Matrix.MTRANS_Y] = kept(values[Matrix.MTRANS_Y], tall, getHeight());
        place.setValues(values);
        setImageMatrix(place);
    }

    private static float kept(float at, float size, float room) {
        return size <= room ? (room - size) / 2 : Math.max(room - size, Math.min(0, at));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        pinch.onTouchEvent(event);
        if (!pinch.isInProgress()) drag.onTouchEvent(event);
        return true;
    }
}
