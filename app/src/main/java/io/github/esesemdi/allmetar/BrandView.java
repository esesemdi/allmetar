package io.github.esesemdi.allmetar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;

/**
 * The name in the top left corner, written by a typewriter: the letters so far and an underscore
 * after them. It is drawn rather than set as text, so that a screen reader (and anything else
 * that listens for changes of the screen) is not told about every single letter and blink.
 */
final class BrandView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String written = "";
    private boolean cursor = true;

    BrandView(Context c) {
        super(c);
        paint.setColor(Ui.FG);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15, c.getResources().getDisplayMetrics()));
        paint.setLetterSpacing(0.3f);
    }

    void show(String letters, boolean cursorOn) {
        if (!letters.equals(written) || cursorOn != cursor) {
            written = letters;
            cursor = cursorOn;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Ui.dp(getContext(), 48));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float y = getHeight() / 2f - (paint.ascent() + paint.descent()) / 2f;
        canvas.drawText(written, 0, y, paint);
        if (cursor) {
            canvas.drawText("_", paint.measureText(written), y, paint);
        }
    }
}
