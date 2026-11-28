package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.List;
import java.util.Locale;

import io.github.esesemdi.allmetar.core.Sky;

/**
 * The sky over the aerodrome seen from the side: the ground at the bottom and each cloud layer at
 * its height, as eight boxes of which as many are filled as eighths of the sky are covered. The
 * layer that makes the ceiling is the bright one, with a line under it.
 */
final class CloudView extends View {
    private final List<Sky.Layer> layers;
    private final int ceilingColor;
    private final float[] rowY;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float d;

    /** @param ceilingColor what the ceiling layer is drawn in (red when it is what makes the report LIFR) */
    CloudView(Context c, Sky sky, int ceilingColor) {
        super(c);
        this.layers = sky.layers;
        this.ceilingColor = ceilingColor;
        this.rowY = new float[layers.size()];
        d = c.getResources().getDisplayMetrics().density;
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(12 * d);
        StringBuilder say = new StringBuilder("Cloud cover");
        for (Sky.Layer l : layers) {
            say.append(", ").append(l.coverName().toLowerCase(Locale.US)).append(' ').append(l.baseFt).append(" feet")
                    .append(l.ceiling ? " (ceiling)" : "");
        }
        setContentDescription(say);
    }

    private float rowGap() {
        return 26 * d;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        // room for every layer even when they are close together in height
        float needed = Math.max(4, layers.size() + 1) * rowGap() + 30 * d;
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Math.round(Math.max(124 * d, needed)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float ground = getHeight() - 14 * d;
        float top = 16 * d;
        float left = 0;
        float right = w * 0.5f;                     // the boxes; the writing goes to the right of them
        float cell = (right - left - 7 * 2 * d) / 8f;
        float cellHeight = 9 * d;

        // where each layer goes: by the square root of its height, so that the low ones (which
        // matter most) are not squeezed together, and never closer than a row apart
        int highest = 6000;
        for (Sky.Layer l : layers) {
            highest = Math.max(highest, (int) (l.baseFt * 1.15));
        }
        float previous = ground;
        for (int i = 0; i < layers.size(); i++) {
            float part = (float) Math.sqrt(layers.get(i).baseFt / (double) highest);
            float y = ground - part * (ground - top);
            y = Math.min(y, previous - rowGap());
            rowY[i] = y;
            previous = y;
        }
        // if the top ones were pushed off the page, slide all of them down evenly
        if (layers.size() > 0 && rowY[layers.size() - 1] < top) {
            float squeeze = (ground - rowGap() * 0.9f - top) / (ground - rowGap() * 0.9f - rowY[layers.size() - 1]);
            for (int i = 0; i < rowY.length; i++) {
                rowY[i] = ground - rowGap() * 0.9f - (ground - rowGap() * 0.9f - rowY[i]) * squeeze;
            }
        }

        // the ground
        paint.setStyle(Paint.Style.STROKE);
        paint.setPathEffect(null);
        paint.setStrokeWidth(2 * d);
        paint.setColor(Ui.DIM);
        canvas.drawLine(left, ground, w, ground, paint);
        text.setColor(Ui.DIM);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("SURFACE", right + 14 * d, ground - 5 * d, text);

        for (int i = 0; i < layers.size(); i++) {
            Sky.Layer l = layers.get(i);
            float y = rowY[i];
            int color = l.ceiling ? ceilingColor : 0xFF8A8A8A;
            if (l.ceiling) {
                // the ceiling: a line right across at its base
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1, d));
                paint.setColor(color);
                paint.setPathEffect(new DashPathEffect(new float[]{4 * d, 4 * d}, 0));
                canvas.drawLine(left, y + 3 * d, w, y + 3 * d, paint);
                paint.setPathEffect(null);
            }
            for (int k = 0; k < 8; k++) {
                float x = left + k * (cell + 2 * d);
                box.set(x, y - cellHeight, x + cell, y);
                if (k < l.oktas()) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(color);
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1, d));
                    paint.setColor(0xFF4A4A4A);
                }
                canvas.drawRoundRect(box, 2 * d, 2 * d, paint);
            }
            text.setColor(l.ceiling ? color : Ui.FG);
            String height = String.format(Locale.US, "%,d FT", l.baseFt);
            String name = l.cover.equals("VV") ? "OBSCURED" : l.cover;
            canvas.drawText(height + "  " + name + (l.type.isEmpty() ? "" : " " + l.type)
                    + (l.ceiling ? "  CEILING" : ""), right + 14 * d, y - 1 * d, text);
        }
    }
}
