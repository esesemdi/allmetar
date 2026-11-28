package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** A picture across the full width. Before it has arrived, the room it will take with a short note. */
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
        box.set(0, 0, getWidth(), getHeight());
        if (bitmap != null && !bitmap.isRecycled()) {
            canvas.drawBitmap(bitmap, null, box, picture);
            return;
        }
        float half = frame.getStrokeWidth() / 2f;
        box.inset(half, half);
        canvas.drawRect(box, frame);
        if (!message.isEmpty()) {
            canvas.drawText(message, getWidth() / 2f, getHeight() / 2f - (text.ascent() + text.descent()) / 2f, text);
        }
    }
}
