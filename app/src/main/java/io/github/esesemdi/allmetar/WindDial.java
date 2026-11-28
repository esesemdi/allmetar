package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

/**
 * The wind on one runway, seen from above with the landing direction up the page: the wind as an
 * arrow blowing towards the aeroplane's place on the runway, split into its part along the runway
 * (head or tail wind) and its part across it.
 */
final class WindDial extends View {
    private final float relative;
    private final String number;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    /**
     * @param relativeDeg where the wind comes from, in degrees clockwise from the landing direction
     * @param runwayNumber the end that is landed on, e.g. "31"
     */
    WindDial(Context c, double relativeDeg, String runwayNumber) {
        super(c);
        relative = (float) relativeDeg;
        number = runwayNumber;
        line.setColor(Ui.FG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(c, 2));
        line.setStrokeCap(Paint.Cap.ROUND);
        thin.setColor(Ui.DIM);
        thin.setStyle(Paint.Style.STROKE);
        thin.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
        fill.setColor(Ui.FG);
        fill.setStyle(Paint.Style.FILL);
        text.setColor(Ui.FG);
        text.setTextSize(Ui.dp(c, 12));
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextAlign(Paint.Align.CENTER);
        setContentDescription("Wind on runway " + runwayNumber);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Ui.dp(getContext(), 132));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        float label = 16 * d;                 // room for the runway number under the runway
        float r = Math.min(w * 0.42f, (h - label) / 2f - 4 * d);
        float cx = w / 2f;
        float cy = (h - label) / 2f;

        // the runway: landing is up the page, its number at the end that is landed on
        float halfWidth = 7 * d;
        float halfLength = r * 0.92f;
        thin.setPathEffect(null);
        canvas.drawRect(cx - halfWidth, cy - halfLength, cx + halfWidth, cy + halfLength, thin);
        thin.setPathEffect(new DashPathEffect(new float[]{5 * d, 5 * d}, 0));
        canvas.drawLine(cx, cy - halfLength + 4 * d, cx, cy + halfLength - 4 * d, thin);
        canvas.drawText(number, cx, cy + halfLength + label - 3 * d, text);

        double a = Math.toRadians(relative);
        float tx = cx + (float) (r * Math.sin(a));
        float ty = cy - (float) (r * Math.cos(a));

        // its two parts: across the runway, then along it
        thin.setPathEffect(new DashPathEffect(new float[]{3 * d, 3 * d}, 0));
        canvas.drawLine(tx, ty, cx, ty, thin);
        thin.setPathEffect(null);
        line.setStrokeWidth(3 * d);
        canvas.drawLine(cx, ty, cx, cy, line);
        line.setStrokeWidth(2 * d);

        // the wind itself, blowing towards the middle
        float stop = 9 * d;
        float hx = cx + (float) (stop * Math.sin(a));
        float hy = cy - (float) (stop * Math.cos(a));
        canvas.drawLine(tx, ty, hx, hy, line);
        float head = 9 * d;
        double back = a;            // direction from the tip back towards the tail
        path.reset();
        path.moveTo(cx + (float) (2 * d * Math.sin(a)), cy - (float) (2 * d * Math.cos(a)));
        path.lineTo(hx + (float) (head * 0.5 * Math.cos(back)) + (float) (head * 0.3 * Math.sin(back)),
                hy + (float) (head * 0.5 * Math.sin(back)) - (float) (head * 0.3 * Math.cos(back)));
        path.lineTo(hx - (float) (head * 0.5 * Math.cos(back)) + (float) (head * 0.3 * Math.sin(back)),
                hy - (float) (head * 0.5 * Math.sin(back)) - (float) (head * 0.3 * Math.cos(back)));
        path.close();
        canvas.drawPath(path, fill);
    }
}
