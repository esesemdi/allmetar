package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.util.List;

/**
 * The aerodrome as a symbol: every runway through the middle of a compass, each on its true
 * heading with its numbers at its ends, and the wind as red arrows that keep blowing across it
 * from where the wind comes from.
 */
final class RunwayCompass extends View {
    /** One runway: the numbers at its two ends and the true heading flown when landing on the first. */
    static final class Strip {
        final String first;
        final String second;
        final double heading;

        Strip(String first, String second, double heading) {
            this.first = first;
            this.second = second;
            this.heading = heading;
        }
    }

    private static final int LANES = 5;
    private final List<Strip> strips;
    private final double windFrom;
    private final int windKt;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path clip = new Path();
    private final float d;

    /** @param windFromTrue degrees true the wind comes from; NaN when calm, variable or unknown */
    RunwayCompass(Context c, List<Strip> strips, double windFromTrue, int windKt) {
        super(c);
        this.strips = strips;
        this.windFrom = windFromTrue;
        this.windKt = windKt;
        d = c.getResources().getDisplayMetrics().density;
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextAlign(Paint.Align.CENTER);
        setContentDescription("Wind on the runways");
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.round(Math.min(w, 280 * d)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f - 20 * d;

        // the compass: a ring, a tick every ten degrees, the four points named
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, d));
        paint.setColor(0xFF5A5A5A);
        canvas.drawCircle(cx, cy, r, paint);
        for (int deg = 0; deg < 360; deg += 10) {
            double a = Math.toRadians(deg);
            float len = deg % 90 == 0 ? 9 * d : deg % 30 == 0 ? 7 * d : 4 * d;
            float sx = (float) Math.sin(a);
            float sy = (float) -Math.cos(a);
            canvas.drawLine(cx + sx * r, cy + sy * r, cx + sx * (r - len), cy + sy * (r - len), paint);
        }
        text.setColor(Ui.DIM);
        text.setTextSize(11 * d);
        String[] points = {"N", "E", "S", "W"};
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90);
            float x = cx + (float) Math.sin(a) * (r + 11 * d);
            float y = cy - (float) Math.cos(a) * (r + 11 * d) - (text.ascent() + text.descent()) / 2f;
            canvas.drawText(points[i], x, y, text);
        }

        // the runways, each with its numbers at the ends they are painted on
        float half = r * 0.62f;
        float width = 9 * d;
        for (int i = 0; i < strips.size(); i++) {
            Strip s = strips.get(i);
            // parallel runways sit side by side instead of on top of each other
            float aside = 0;
            int twins = 0;
            int mine = 0;
            for (int j = 0; j < strips.size(); j++) {
                if (Math.abs(angle(strips.get(j).heading - s.heading)) < 8) {
                    if (j < i) {
                        mine++;
                    }
                    twins++;
                }
            }
            if (twins > 1) {
                aside = (mine - (twins - 1) / 2f) * (width + 7 * d);
            }
            canvas.save();
            canvas.rotate((float) s.heading, cx, cy);
            canvas.translate(aside, 0);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.BG);
            canvas.drawRect(cx - width / 2, cy - half, cx + width / 2, cy + half, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * d);
            paint.setColor(Ui.FG);
            canvas.drawRect(cx - width / 2, cy - half, cx + width / 2, cy + half, paint);
            canvas.restore();
            // Landing on the first end is flown on its heading, so its numbers are at the far side.
            text.setColor(Ui.FG);
            text.setTextSize(12 * d);
            double a = Math.toRadians(s.heading);
            float px = (float) Math.cos(a) * aside;
            float py = (float) Math.sin(a) * aside;
            float out = half + 11 * d;
            float ty = -(text.ascent() + text.descent()) / 2f;
            canvas.drawText(s.first, cx + px - (float) Math.sin(a) * out, cy + py + (float) Math.cos(a) * out + ty, text);
            canvas.drawText(s.second, cx + px + (float) Math.sin(a) * out, cy + py - (float) Math.cos(a) * out + ty, text);
        }

        if (Double.isNaN(windFrom) || windKt <= 0) {
            return;
        }
        // the wind: arrows in five lanes, moving from where it comes from to where it goes
        double a = Math.toRadians(windFrom);
        float vx = (float) -Math.sin(a);            // the way the air moves
        float vy = (float) Math.cos(a);
        float nx = -vy;                             // across it
        float ny = vx;
        float arrow = r * 0.2f;
        float spacing = r * 0.95f;
        float speed = r * (0.22f + Math.min(windKt, 60) / 45f);    // per second
        float travelled = (SystemClock.uptimeMillis() % 100000L) / 1000f * speed;
        clip.reset();
        clip.addCircle(cx, cy, r - 1.5f * d, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        paint.setColor(ReportStyle.RED);
        paint.setStrokeWidth(2 * d);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int lane = 0; lane < LANES; lane++) {
            float off = (lane - (LANES - 1) / 2f) * r * 0.36f;
            float reach = (float) Math.sqrt(Math.max(0, r * r - off * off));
            float shift = (travelled + lane * spacing * 0.37f) % spacing;
            for (float at = -reach - arrow + shift; at < reach + arrow; at += spacing) {
                // faint where it enters and leaves, solid in between
                float edge = Math.min(at + reach + arrow, reach - at) / (r * 0.35f);
                paint.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, edge))));
                float hx = cx + nx * off + vx * at;     // the tip
                float hy = cy + ny * off + vy * at;
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(hx - vx * arrow, hy - vy * arrow, hx - vx * 4 * d, hy - vy * 4 * d, paint);
                path.reset();
                path.moveTo(hx, hy);
                path.lineTo(hx - vx * 8 * d + nx * 4 * d, hy - vy * 8 * d + ny * 4 * d);
                path.lineTo(hx - vx * 8 * d - nx * 4 * d, hy - vy * 8 * d - ny * 4 * d);
                path.close();
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path, paint);
            }
        }
        paint.setAlpha(255);
        paint.setStrokeCap(Paint.Cap.BUTT);
        canvas.restore();
        // keeps moving while it is on the screen; drawing stops by itself once it is not
        postInvalidateOnAnimation();
    }

    /** The smaller angle between two directions of a line (a runway points both ways). */
    private static double angle(double deg) {
        double x = ((deg % 180) + 180) % 180;
        return x > 90 ? x - 180 : x;
    }
}
