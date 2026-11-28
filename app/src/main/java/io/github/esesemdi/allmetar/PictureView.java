package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * A picture across the full width. Before it has arrived, the room it will take with a short note.
 * A map can have more pictures laid over the first (same size, clear where they have nothing to
 * show), colour scales in its corner, and range rings around its centre.
 */
final class PictureView extends View {
    /** Turns black-on-white line art into white on black. */
    static final ColorMatrixColorFilter INVERT = new ColorMatrixColorFilter(new float[]{
            -1, 0, 0, 0, 255,
            0, -1, 0, 0, 255,
            0, 0, -1, 0, 255,
            0, 0, 0, 1, 0});

    private final Paint picture = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frame = new Paint();
    private final RectF box = new RectF();
    private Bitmap bitmap;
    private float aspect = 1.25f;
    private String message = "";
    private Bitmap[] overlays = new Bitmap[0];
    /** How solid each overlay is drawn, 0 to 255; solid when the list is shorter. */
    private int[] solidity = new int[0];
    private final Paint layerPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private Bitmap[] scales = new Bitmap[0];
    /** Name of the place at the centre of a map; null when the picture is not a map. */
    private String centre;
    /** Radius of each ring as a part of the picture's height, and what to write on it. */
    private float[] rings = new float[0];
    private String[] ringNames = new String[0];
    /** Pixels the map was made at: scales are drawn at their own size relative to this. */
    private int mapSize = 900;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paper = new Paint();

    PictureView(Context c) {
        super(c);
        text.setColor(Ui.DIM);
        text.setTextSize(Ui.dp(c, 11));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT);
        text.setLetterSpacing(0.14f);
        frame.setColor(Ui.LINE);
        frame.setStyle(Paint.Style.STROKE);
        frame.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
    }

    /** Width divided by height to reserve until the picture is known. */
    void setAspect(float widthOverHeight) {
        if (widthOverHeight > 0.2f && widthOverHeight < 5f && widthOverHeight != aspect) {
            aspect = widthOverHeight;
            requestLayout();
        }
    }

    void setInverted(boolean inverted) {
        picture.setColorFilter(inverted ? INVERT : null);
        invalidate();
    }

    void setMessage(String s) {
        message = s == null ? "" : s;
        invalidate();
    }

    /**
     * Pictures drawn over the first one, in this order, each as solid as its number says (0 to
     * 255). Missing ones (null) are skipped.
     */
    void setOverlays(Bitmap[] layers, int[] howSolid) {
        if (!java.util.Arrays.equals(overlays, layers) || !java.util.Arrays.equals(solidity, howSolid)) {
            overlays = layers;
            solidity = howSolid;
            invalidate();
        }
    }

    /** Colour scales, stacked in the top left corner. */
    void setScales(Bitmap... pictures) {
        if (!java.util.Arrays.equals(scales, pictures)) {
            scales = pictures;
            invalidate();
        }
    }

    /** Makes the picture a map: a mark and a name at its centre and rings around it. */
    void setMap(String centreName, int sizePx, float[] ringRadii, String[] names) {
        centre = centreName;
        mapSize = sizePx;
        rings = ringRadii;
        ringNames = names;
        invalidate();
    }

    /** The whole picture as it is drawn, for the full-screen viewer; null while there is none. */
    Bitmap snapshot() {
        if (bitmap == null || bitmap.isRecycled()) {
            return null;
        }
        Bitmap out = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        paint(new Canvas(out), out.getWidth(), out.getHeight());
        return out;
    }

    void setBitmap(Bitmap b) {
        if (b == bitmap) {
            return;
        }
        float before = ratio();
        bitmap = b;
        if (Math.abs(ratio() - before) > 0.001f) {
            requestLayout();
        }
        invalidate();
    }

    boolean hasBitmap() {
        return bitmap != null;
    }

    private float ratio() {
        return bitmap != null && bitmap.getHeight() > 0 ? bitmap.getWidth() / (float) bitmap.getHeight() : aspect;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.max(1, Math.round(w / ratio())));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bitmap != null && !bitmap.isRecycled()) {
            paint(canvas, getWidth(), getHeight());
            return;
        }
        box.set(0, 0, getWidth(), getHeight());
        float half = frame.getStrokeWidth() / 2f;
        box.inset(half, half);
        canvas.drawRect(box, frame);
        if (!message.isEmpty()) {
            canvas.drawText(message, getWidth() / 2f, getHeight() / 2f - (text.ascent() + text.descent()) / 2f, text);
        }
    }

    private void paint(Canvas canvas, int w, int h) {
        box.set(0, 0, w, h);
        canvas.drawBitmap(bitmap, null, box, picture);
        for (int i = 0; i < overlays.length; i++) {
            Bitmap layer = overlays[i];
            if (layer != null && !layer.isRecycled()) {
                layerPaint.setAlpha(i < solidity.length ? solidity[i] : 255);
                canvas.drawBitmap(layer, null, box, layerPaint);
            }
        }
        float unit = h / (float) mapSize; // one pixel of the map as it was made
        if (centre != null) {
            ink.setColor(0xFF000000);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(Math.max(1f, 1.6f * unit));
            halo.setColor(0xCCFFFFFF);
            halo.setStyle(Paint.Style.STROKE);
            halo.setStrokeWidth(Math.max(2f, 4.5f * unit));
            float cx = w / 2f;
            float cy = h / 2f;
            float size = 15f * unit;
            ink.setTextSize(size);
            halo.setTextSize(size);
            ink.setTypeface(Typeface.DEFAULT_BOLD);
            halo.setTypeface(Typeface.DEFAULT_BOLD);
            ink.setTextAlign(Paint.Align.CENTER);
            halo.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < rings.length; i++) {
                float r = rings[i] * h;
                canvas.drawCircle(cx, cy, r, halo);
                canvas.drawCircle(cx, cy, r, ink);
            }
            float arm = 7f * unit;
            canvas.drawLine(cx - arm, cy, cx + arm, cy, halo);
            canvas.drawLine(cx, cy - arm, cx, cy + arm, halo);
            canvas.drawLine(cx - arm, cy, cx + arm, cy, ink);
            canvas.drawLine(cx, cy - arm, cx, cy + arm, ink);
            // writing: a white edge first, then the letters
            ink.setStyle(Paint.Style.FILL);
            for (int i = 0; i < rings.length && i < ringNames.length; i++) {
                float y = cy - rings[i] * h - 5f * unit;
                canvas.drawText(ringNames[i], cx, y, halo);
                canvas.drawText(ringNames[i], cx, y, ink);
            }
            canvas.drawText(centre, cx, cy + arm + size + 2f * unit, halo);
            canvas.drawText(centre, cx, cy + arm + size + 2f * unit, ink);
        }
        float top = 8f * unit;
        float left = 8f * unit;
        paper.setColor(0xFFFFFFFF);
        for (Bitmap scale : scales) {
            if (scale == null || scale.isRecycled()) {
                continue;
            }
            float sw = scale.getWidth() * unit;
            float sh = scale.getHeight() * unit;
            box.set(left, top, left + sw, top + sh);
            canvas.drawRect(box, paper);
            canvas.drawBitmap(scale, null, box, picture);
            top += sh + 4f * unit;
        }
    }
}
