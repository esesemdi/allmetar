package io.github.esesemdi.allmetar;

import android.content.Context;
import android.util.Log;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Scroller;

/** Pages laid side by side; a sideways swipe moves between them. */
final class Pager extends ViewGroup {
    private static final String TAG = "AllMetarPager";
    private static final boolean DEBUG = true;

    interface Listener {
        void onPage(int index);
    }

    private final Scroller scroller;
    private final int slop;
    private final int touchSlop;
    private final int minFling;
    private final int maxFling;
    private VelocityTracker tracker;
    private Listener listener;
    private int page;
    private float downX;
    private float downY;
    private float lastX;
    private boolean dragging;
    /** The finger has started moving up or down: this gesture belongs to the page. */
    private boolean vertical;

    Pager(Context c) {
        super(c);
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledPagingTouchSlop();
        touchSlop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity() * 4;
        maxFling = vc.getScaledMaximumFlingVelocity();
        scroller = new Scroller(c, new DecelerateInterpolator(1.8f));
    }

    void setListener(Listener l) {
        listener = l;
    }

    int page() {
        return page;
    }

    /** Shows a page; tells the listener when it is a different one. */
    void setPage(int index, boolean smooth) {
        int target = Math.max(0, Math.min(index, getChildCount() - 1));
        boolean changed = target != page;
        page = target;
        int x = page * getWidth();
        if (smooth && getWidth() > 0) {
            scroller.startScroll(getScrollX(), 0, x - getScrollX(), 0, 260);
            postInvalidateOnAnimation();
        } else {
            scroller.abortAnimation();
            scrollTo(x, 0);
        }
        if (changed && listener != null) {
            listener.onPage(page);
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        int cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(cw, ch);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, h);
        }
        if (!dragging && scroller.isFinished()) {
            scrollTo(page * w, 0);
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        }
    }

    private void track(MotionEvent e) {
        if (tracker == null) {
            tracker = VelocityTracker.obtain();
        }
        tracker.addMovement(e);
    }

    private void release() {
        if (tracker != null) {
            tracker.recycle();
            tracker = null;
        }
    }

    private boolean startsDrag(MotionEvent e) {
        float dx = e.getX() - downX;
        float dy = e.getY() - downY;
        if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
            dragging = true;
            lastX = e.getX();
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                release();
                track(e);
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                vertical = false;
                dragging = !scroller.isFinished();
                if (dragging) {
                    scroller.abortAnimation();
                }
                if (DEBUG) {
                    Log.d(TAG, "down x=" + downX + " y=" + downY + " dragging=" + dragging + " page=" + page);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                track(e);
                if (!dragging && !startsDrag(e)) {
                    float dy = Math.abs(e.getY() - downY);
                    if (dy > touchSlop && dy >= Math.abs(e.getX() - downX)) {
                        vertical = true;
                    }
                }
                if (DEBUG) {
                    Log.d(TAG, "move x=" + e.getX() + " y=" + e.getY() + " dragging=" + dragging + " vertical=" + vertical);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    settle(0);
                }
                release();
                break;
            default:
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                track(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                track(e);
                if (!dragging && !startsDrag(e)) {
                    return true;
                }
                float dx = lastX - e.getX();
                lastX = e.getX();
                int max = Math.max(0, (getChildCount() - 1) * getWidth());
                scrollTo(Math.max(0, Math.min(Math.round(getScrollX() + dx), max)), 0);
                return true;
            case MotionEvent.ACTION_UP:
                track(e);
                if (dragging) {
                    tracker.computeCurrentVelocity(1000, maxFling);
                    settle(tracker.getXVelocity());
                }
                release();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    settle(0);
                }
                release();
                return true;
            default:
                return true;
        }
    }

    /**
     * A page that is still gliding from an earlier scroll asks, the moment it is touched, that
     * nobody takes the gesture away from it. Honoured only once the finger really moves up or
     * down; until then a sideways swipe must still be able to turn the page.
     */
    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallow) {
        if (DEBUG) {
            Log.d(TAG, "disallow=" + disallow + " vertical=" + vertical + " dragging=" + dragging);
        }
        if (disallow && !vertical && !dragging) {
            return;
        }
        super.requestDisallowInterceptTouchEvent(disallow);
    }

    /** Ends a drag on the nearest page, or on the next one in the direction of a flick. */
    private void settle(float velocityX) {
        if (DEBUG) {
            Log.d(TAG, "settle v=" + velocityX + " scrollX=" + getScrollX() + " w=" + getWidth() + " page=" + page);
        }
        dragging = false;
        int w = getWidth();
        if (w <= 0) {
            return;
        }
        float position = getScrollX() / (float) w;
        int target;
        if (velocityX <= -minFling) {
            target = (int) Math.floor(position) + 1;
        } else if (velocityX >= minFling) {
            // also right for a flick so quick that the page had not moved yet
            target = (int) Math.ceil(position) - 1;
        } else {
            target = Math.round(position);
        }
        target = Math.max(page - 1, Math.min(target, page + 1));
        setPage(target, true);
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    /** The page views take the full size; nothing else is supported. */
    @Override
    public void addView(View child) {
        super.addView(child, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }
}
