package io.github.esesemdi.allmetar;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Wraps a scrolling view: pulling it down from its top asks for a refresh. */
final class PullRefreshLayout extends FrameLayout {
    interface Listener {
        void onRefresh();
    }

    private final View target;
    private final TextView label;
    private final Listener listener;
    private final int slop;
    private final int trigger;
    private final int limit;
    private float downX;
    private float downY;
    private float startY;
    private boolean pulling;
    private float pulled;

    PullRefreshLayout(Context c, View scrolling, Listener l) {
        super(c);
        target = scrolling;
        listener = l;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        trigger = Ui.dp(c, 64);
        limit = Ui.dp(c, 110);
        label = Ui.text(c, "", 11, Ui.DIM, false);
        label.setLetterSpacing(0.14f);
        label.setGravity(Gravity.CENTER);
        label.setAlpha(0f);
        addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 56), Gravity.TOP));
        addView(target, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                pulling = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy = e.getY() - downY;
                float dx = e.getX() - downX;
                if (!pulling && dy > slop && dy > Math.abs(dx) * 1.2f && !target.canScrollVertically(-1)) {
                    pulling = true;
                    startY = e.getY();
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }
                break;
            default:
                break;
        }
        return pulling;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!pulling) {
            return super.onTouchEvent(e);
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                show(Math.max(0f, (e.getY() - startY) * 0.5f));
                break;
            case MotionEvent.ACTION_UP:
                boolean fire = pulled >= trigger;
                finish();
                if (fire && listener != null) {
                    listener.onRefresh();
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                finish();
                break;
            default:
                break;
        }
        return true;
    }

    private void show(float distance) {
        pulled = Math.min(distance, limit);
        target.setTranslationY(pulled);
        label.setAlpha(Math.min(1f, pulled / trigger));
        label.setText(pulled >= trigger ? "RELEASE TO REFRESH" : "PULL TO REFRESH");
    }

    private void finish() {
        pulling = false;
        pulled = 0;
        target.animate().translationY(0f).setDuration(180).start();
        label.animate().alpha(0f).setDuration(120).start();
    }
}
