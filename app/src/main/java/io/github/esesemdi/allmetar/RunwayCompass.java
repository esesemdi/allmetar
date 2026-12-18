package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import io.github.esesemdi.allmetar.core.RunwayLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * The aerodrome as a symbol inside a compass: the runways where they lie, to scale with each
 * other and on their true bearings, drawn the way the Canada Flight Supplement draws them
 * (paved ones solid, grass and gravel ones dotted, each number at the end it is painted on),
 * and the wind as red arrows that blow across them from where it comes from, as fast as it blows.
 */
final class RunwayCompass extends View {
    private static final int LANES = 5;
    /** Knots of wind that carry an arrow one compass radius in a second. */
    private static final float KT_PER_RADIUS = 22f;
    /** Seconds from one gust to the next, and how long one lasts. */
    private static final float GUST_EVERY = 5.5f;
    private static final float GUST_LASTS = 1.8f;

    private final RunwayLayout layout;
    private final double windFrom;
    private final int windKt;
    private final int gustKt;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path clip = new Path();
    private final float d;
    /** How far the arrows have been blown so far, in pixels, and when that was last added to. */
    private float travelled;
    private long lastFrame;
    private float clock;

    /**
     * @param windFromTrue degrees true the wind comes from; NaN when calm, variable or unknown
     * @param gustKt the speed in gusts; anything not above the wind speed means there are none
     */
    RunwayCompass(Context c, RunwayLayout layout, double windFromTrue, int windKt, int gustKt) {
        super(c);
        this.layout = layout;
        this.windFrom = windFromTrue;
        this.windKt = windKt;
        this.gustKt = gustKt;
        d = c.getResources().getDisplayMetrics().density;
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextAlign(Paint.Align.CENTER);
        setContentDescription("Wind on the runways");
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.round(Math.min(w, 290 * d)));
    }

    /** Knots the arrows move at right now: the wind speed, rising to the gust speed every few seconds. */
    static float speedNow(int windKt, int gustKt, float seconds) {
        float kt = Math.max(2f, Math.min(windKt, 70));
        if (gustKt > windKt) {
            float into = seconds % GUST_EVERY;
            if (into < GUST_LASTS) {
                float swell = (float) Math.sin(Math.PI * into / GUST_LASTS);
                kt += (Math.min(gustKt, 90) - kt) * swell * swell;
            }
        }
        return kt;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f - 20 * d;

        // the compass: a ring, a tick every ten degrees, the four points named
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, d));
        paint.setColor(Ui.FAINT);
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

        drawRunways(canvas, cx, cy, r);

        if (Double.isNaN(windFrom) || windKt <= 0) {
            return;
        }
        // the wind: arrows in five lanes, moving from where it comes from to where it goes,
        // a compass radius a second for every 22 kt, and faster for a moment when it gusts
        long frame = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (frame - lastFrame) / 1000f);
        lastFrame = frame;
        clock += dt;
        travelled += dt * r * speedNow(windKt, gustKt, clock) / KT_PER_RADIUS;
        double a = Math.toRadians(windFrom);
        float vx = (float) -Math.sin(a);            // the way the air moves
        float vy = (float) Math.cos(a);
        float nx = -vy;                             // across it
        float ny = vx;
        float arrow = r * 0.2f;
        float spacing = r * 0.95f;
        if (travelled > spacing * 1000f) {
            travelled -= spacing * 1000f;
        }
        clip.reset();
        clip.addCircle(cx, cy, r - 1.5f * d, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        paint.setColor(Ui.red());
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

    private void drawRunways(Canvas canvas, float cx, float cy, float r) {
        List<RunwayLayout.Strip> strips = layout.strips;
        if (strips.isEmpty()) {
            return;
        }
        // the farthest runway end sits this far out, which leaves room for its number inside the ticks
        float reach = r * 0.68f;
        float scale = reach / (float) layout.radiusFt;
        int n = strips.size();
        float[] x1 = new float[n];
        float[] y1 = new float[n];
        float[] x2 = new float[n];
        float[] y2 = new float[n];
        float[] width = new float[n];
        for (int i = 0; i < n; i++) {
            RunwayLayout.Strip s = strips.get(i);
            x1[i] = cx + (float) s.x1 * scale;
            y1[i] = cy - (float) s.y1 * scale;      // north is up, and y grows downwards on a screen
            x2[i] = cx + (float) s.x2 * scale;
            y2[i] = cy - (float) s.y2 * scale;
            // to scale as well, but never so thin that it is lost nor so wide that it is a field
            width[i] = Math.max(4.5f * d, Math.min((float) s.widthFt * scale, 13 * d));
        }
        // grass, gravel and water first, so that a paved runway crossing them stays whole
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < n; i++) {
                boolean paved = strips.get(i).surface == RunwayLayout.PAVED;
                if (paved == (pass == 1)) {
                    drawStrip(canvas, strips.get(i).surface, x1[i], y1[i], x2[i], y2[i], width[i]);
                }
            }
        }
        // each number just beyond the end it is painted on; where another runway or number is in
        // the way there, a little further out or to one side
        text.setColor(Ui.FG);
        text.setTextSize(11.5f * d);
        float lift = -(text.ascent() + text.descent()) / 2f;
        List<float[]> placed = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            float len = (float) Math.hypot(x2[i] - x1[i], y2[i] - y1[i]);
            if (len <= 0) {
                continue;
            }
            float ux = (x2[i] - x1[i]) / len;
            float uy = (y2[i] - y1[i]) / len;
            String[] names = {strips.get(i).lowEnd, strips.get(i).highEnd};
            for (int end = 0; end < 2; end++) {
                if (names[end] == null || names[end].isEmpty()) {
                    continue;
                }
                float ex = end == 0 ? x1[i] : x2[i];
                float ey = end == 0 ? y1[i] : y2[i];
                float ox = end == 0 ? -ux : ux;     // outwards, away from the runway
                float oy = end == 0 ? -uy : uy;
                float halfWidth = names[end].length() * 3.6f * d + 1.5f * d;
                float lx = ex + ox * 10 * d;
                float ly = ey + oy * 10 * d;
                for (float[] attempt : TRIES) {
                    double turn = Math.toRadians(attempt[0]);
                    float tx = (float) (ox * Math.cos(turn) - oy * Math.sin(turn));
                    float ty = (float) (ox * Math.sin(turn) + oy * Math.cos(turn));
                    float px = ex + tx * attempt[1] * d;
                    float py = ey + ty * attempt[1] * d;
                    if (Math.hypot(px - cx, py - cy) <= r - 16 * d
                            && free(px, py, halfWidth, placed, x1, y1, x2, y2, width)) {
                        lx = px;
                        ly = py;
                        break;
                    }
                }
                placed.add(new float[]{lx, ly, halfWidth});
                canvas.drawText(names[end], lx, ly + lift, text);
            }
        }
    }

    /** Where a runway number is tried: degrees off the line of the runway, and how far beyond its end. */
    private static final float[][] TRIES = {{0, 10}, {0, 14}, {32, 13}, {-32, 13}, {58, 14}, {-58, 14}, {0, 19},
            {85, 14}, {-85, 14}, {32, 19}, {-32, 19}, {0, 24}, {58, 20}, {-58, 20}};

    /** True when a number at (x, y) would sit clear of every runway and of the numbers written so far. */
    private boolean free(float x, float y, float halfWidth, List<float[]> placed, float[] x1, float[] y1,
                         float[] x2, float[] y2, float[] width) {
        for (float[] p : placed) {
            if (Math.abs(p[0] - x) < p[2] + halfWidth + d && Math.abs(p[1] - y) < 13.5f * d) {
                return false;
            }
        }
        for (int j = 0; j < x1.length; j++) {
            if (distance(x, y, x1[j], y1[j], x2[j], y2[j]) < width[j] / 2 + 6.5f * d) {
                return false;
            }
        }
        return true;
    }

    private static double distance(float x, float y, float ax, float ay, float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        float len = dx * dx + dy * dy;
        float t = len == 0 ? 0 : Math.max(0f, Math.min(1f, ((x - ax) * dx + (y - ay) * dy) / len));
        return Math.hypot(x - (ax + t * dx), y - (ay + t * dy));
    }

    /**
     * One runway from end to end. Paved: a solid bar. Grass, gravel, dirt: an outline filled with
     * dots. Water: a dashed outline. Not known: a plain outline.
     */
    private void drawStrip(Canvas canvas, int surface, float ax, float ay, float bx, float by, float width) {
        float len = (float) Math.hypot(bx - ax, by - ay);
        if (len <= 0) {
            return;
        }
        canvas.save();
        // turned so that the runway lies along the x axis from (0, 0) to (len, 0)
        canvas.translate(ax, ay);
        canvas.rotate((float) Math.toDegrees(Math.atan2(by - ay, bx - ax)));
        float half = width / 2f;
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(surface == RunwayLayout.PAVED ? Ui.FG : Ui.BG);
        canvas.drawRect(0, -half, len, half, paint);
        if (surface != RunwayLayout.PAVED) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, 1.1f * d));
            paint.setColor(Ui.FG);
            if (surface == RunwayLayout.WATER) {
                paint.setPathEffect(new DashPathEffect(new float[]{5 * d, 3 * d}, 0));
            }
            canvas.drawRect(0, -half, len, half, paint);
            paint.setPathEffect(null);
            if (surface == RunwayLayout.UNPAVED) {
                paint.setStyle(Paint.Style.FILL);
                float step = 3.6f * d;
                float dot = 0.65f * d;
                int rows = Math.max(1, Math.round((width - 2.4f * d) / step));
                for (int row = 0; row < rows; row++) {
                    float y = rows == 1 ? 0 : -half + 1.9f * d + row * (width - 3.8f * d) / (rows - 1);
                    for (float x = step * (row % 2 == 0 ? 0.6f : 1.1f); x < len - step * 0.4f; x += step) {
                        canvas.drawCircle(x, y, dot, paint);
                    }
                }
            }
        }
        canvas.restore();
    }
}
