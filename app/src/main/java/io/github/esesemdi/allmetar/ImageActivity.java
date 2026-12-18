package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/** One picture on the whole screen: pinch to zoom, drag to move, double tap to zoom in and back, turn. */
public final class ImageActivity extends BaseActivity {
    private static final String EXTRA_PATH = "path";
    private static final String EXTRA_TITLE = "title";
    private static final String EXTRA_INVERT = "invert";

    static void show(Context c, File file, String title, boolean invert) {
        c.startActivity(new Intent(c, ImageActivity.class)
                .putExtra(EXTRA_PATH, file.getPath())
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_INVERT, invert));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String path = getIntent().getStringExtra(EXTRA_PATH);
        Bitmap bitmap = null;
        if (path != null && allowed(new File(path))) {
            try {
                bitmap = BitmapFactory.decodeFile(path);
            } catch (OutOfMemoryError e) {
                bitmap = null;
            }
        }
        if (bitmap == null) {
            finish();
            return;
        }

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        Ui.fitSystemBars(root);
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        TextView back = Ui.action(this, "‹", v -> finish());
        back.setTextSize(24);
        back.setContentDescription("Back");
        bar.addView(back);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        TextView label = Ui.oneLine(Ui.text(this, title == null ? "" : title, 12, Ui.DIM, false));
        label.setLetterSpacing(0.14f);
        bar.addView(label, Ui.weighted());
        final ZoomView view = new ZoomView(this, bitmap, getIntent().getBooleanExtra(EXTRA_INVERT, false));
        view.setContentDescription(title);
        bar.addView(Ui.action(this, "ROTATE", v -> view.turn()));
        root.addView(bar, Ui.fill());
        root.addView(Ui.divider(this));
        root.addView(view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    /** Only pictures the app saved itself are opened. */
    private boolean allowed(File f) {
        try {
            String p = f.getCanonicalPath();
            return f.isFile() && (p.startsWith(getCacheDir().getCanonicalPath() + File.separator)
                    || p.startsWith(getFilesDir().getCanonicalPath() + File.separator));
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static final class ZoomView extends View {
        private Bitmap bitmap;
        private final Matrix matrix = new Matrix();
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF bounds = new RectF();
        private final ScaleGestureDetector pinch;
        private final GestureDetector gestures;
        private float fit = 1f;
        private float scale = 1f;

        ZoomView(Context c, Bitmap b, boolean invert) {
            super(c);
            bitmap = b;
            if (invert) {
                paint.setColorFilter(PictureView.INVERT);
            }
            pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector d) {
                    zoomBy(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                    return true;
                }
            });
            gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override
                public boolean onScroll(MotionEvent a, MotionEvent b2, float dx, float dy) {
                    matrix.postTranslate(-dx, -dy);
                    settle();
                    return true;
                }

                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    if (scale > fit * 1.2f) {
                        fit();
                    } else {
                        zoomBy(3f, e.getX(), e.getY());
                    }
                    return true;
                }
            });
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            fit();
        }

        /** A quarter turn clockwise. */
        void turn() {
            Matrix quarter = new Matrix();
            quarter.postRotate(90);
            try {
                bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), quarter, true);
            } catch (OutOfMemoryError e) {
                return;
            }
            fit();
        }

        private void fit() {
            if (getWidth() == 0 || getHeight() == 0) {
                return;
            }
            fit = Math.min(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight());
            scale = fit;
            matrix.reset();
            matrix.postScale(fit, fit);
            settle();
        }

        private void zoomBy(float factor, float x, float y) {
            float next = Math.max(fit, Math.min(scale * factor, fit * 10f));
            float f = next / scale;
            scale = next;
            matrix.postScale(f, f, x, y);
            settle();
        }

        /** Keeps the picture centred when it is smaller than the view and its edges inside otherwise. */
        private void settle() {
            bounds.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
            matrix.mapRect(bounds);
            float dx = 0;
            float dy = 0;
            if (bounds.width() <= getWidth()) {
                dx = (getWidth() - bounds.width()) / 2f - bounds.left;
            } else if (bounds.left > 0) {
                dx = -bounds.left;
            } else if (bounds.right < getWidth()) {
                dx = getWidth() - bounds.right;
            }
            if (bounds.height() <= getHeight()) {
                dy = (getHeight() - bounds.height()) / 2f - bounds.top;
            } else if (bounds.top > 0) {
                dy = -bounds.top;
            } else if (bounds.bottom < getHeight()) {
                dy = getHeight() - bounds.bottom;
            }
            matrix.postTranslate(dx, dy);
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            pinch.onTouchEvent(e);
            if (!pinch.isInProgress()) {
                gestures.onTouchEvent(e);
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawBitmap(bitmap, matrix, paint);
        }
    }
}
