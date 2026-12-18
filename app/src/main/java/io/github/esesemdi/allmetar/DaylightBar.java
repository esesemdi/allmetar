package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import io.github.esesemdi.allmetar.core.Sun;

/**
 * One day as a bar from solar midnight to solar midnight: night dark, civil twilight grey, day
 * white, with a mark for the present moment. Sunrise and sunset are ticked above the bar, the
 * beginning and end of twilight below it, to go with the times written there.
 */
final class DaylightBar extends View {
    private static final int NIGHT = 0xFF000000;
    private static final int TWILIGHT = 0xFF5A5A5A;
    private static final int DAY = 0xFFFFFFFF;
    private final Sun sun;
    private final long start;
    private final long now;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path pointer = new android.graphics.Path();

    /** @param dayStart epoch seconds of the left edge; the bar covers the 24 hours from there */
    DaylightBar(Context c, Sun sun, long dayStart, long now) {
        super(c);
        this.sun = sun;
        this.start = dayStart;
        this.now = now;
        setContentDescription("Daylight");
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Ui.dp(getContext(), 40));
    }

    private float x(long time) {
        float part = (time - start) / 86400f;
        return Math.max(0f, Math.min(1f, part)) * getWidth();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float tick = 7 * d;
        float top = tick + 2 * d;
        float bottom = getHeight() - tick - 2 * d;

        paint.setStyle(Paint.Style.FILL);
        boolean day = sun.sunrise != 0 && sun.sunset != 0;
        boolean twilight = sun.dawn != 0 && sun.dusk != 0;
        // night first, then what is lighter over it
        // the night is dark and the day is light whatever the screen around them looks like
        paint.setColor(sun.upAllDay ? DAY : !day && !twilight ? NIGHT : twilight ? NIGHT : TWILIGHT);
        canvas.drawRect(0, top, w, bottom, paint);
        if (twilight) {
            paint.setColor(TWILIGHT);
            canvas.drawRect(x(sun.dawn), top, x(sun.dusk), bottom, paint);
        }
        if (day) {
            paint.setColor(DAY);
            canvas.drawRect(x(sun.sunrise), top, x(sun.sunset), bottom, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, d));
        paint.setColor(Ui.DIM);
        float half = paint.getStrokeWidth() / 2f;
        canvas.drawRect(half, top, w - half, bottom, paint);

        // ticks towards the times written above (sun) and below (twilight)
        paint.setColor(Ui.FG);
        if (day) {
            canvas.drawLine(x(sun.sunrise), top - tick, x(sun.sunrise), top, paint);
            canvas.drawLine(x(sun.sunset), top - tick, x(sun.sunset), top, paint);
        }
        if (twilight) {
            canvas.drawLine(x(sun.dawn), bottom, x(sun.dawn), bottom + tick, paint);
            canvas.drawLine(x(sun.dusk), bottom, x(sun.dusk), bottom + tick, paint);
        }

        // now: a line that shows on white, grey and black alike, with a pointer above and below
        if (now >= start && now <= start + 86400) {
            float nx = x(now);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4 * d);
            paint.setColor(NIGHT);
            canvas.drawLine(nx, top, nx, bottom, paint);
            paint.setStrokeWidth(2 * d);
            paint.setColor(DAY);
            canvas.drawLine(nx, top, nx, bottom, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.FG);
            float s = 4.5f * d;
            pointer.reset();
            pointer.moveTo(nx, top - 1 * d);
            pointer.lineTo(nx - s, top - 1 * d - 1.4f * s);
            pointer.lineTo(nx + s, top - 1 * d - 1.4f * s);
            pointer.close();
            pointer.moveTo(nx, bottom + 1 * d);
            pointer.lineTo(nx - s, bottom + 1 * d + 1.4f * s);
            pointer.lineTo(nx + s, bottom + 1 * d + 1.4f * s);
            pointer.close();
            canvas.drawPath(pointer, paint);
        }
    }
}
