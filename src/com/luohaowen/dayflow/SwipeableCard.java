package com.luohaowen.dayflow;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;

public class SwipeableCard extends LinearLayout {
    public interface Listener {
        void onSwipeLeft();
        void onSwipeRight();
    }

    private int touchSlop;
    private float downX;
    private float downY;
    private boolean dragging;
    private boolean springBackOnRight;
    private Listener listener;

    public SwipeableCard(Context context) {
        super(context);
        init(context);
    }

    public SwipeableCard(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SwipeableCard(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setFocusable(true);
    }

    public void setSwipeListener(Listener listener) {
        this.listener = listener;
    }

    public void setSpringBackOnRight(boolean springBackOnRight) {
        this.springBackOnRight = springBackOnRight;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void beginDrag() {
        dragging = true;
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
    }

    private void endDrag() {
        dragging = false;
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getRawX();
                downY = ev.getRawY();
                dragging = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                float dx = ev.getRawX() - downX;
                float dy = ev.getRawY() - downY;
                if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    beginDrag();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return false;
            default:
                return false;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getRawX();
                downY = ev.getRawY();
                dragging = false;
                setPressed(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = ev.getRawX() - downX;
                float dy = ev.getRawY() - downY;
                if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    beginDrag();
                }
                if (dragging) {
                    setTranslationX(dx);
                    float width = Math.max(1f, getWidth());
                    setAlpha(1f - Math.min(0.22f, Math.abs(dx) / width * 0.55f));
                    return true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                setPressed(false);
                if (dragging) {
                    float dxUp = getTranslationX();
                    float threshold = Math.max(touchSlop * 2f, getWidth() * 0.28f);
                    if (dxUp > threshold) {
                        if (springBackOnRight) {
                            animate()
                                    .translationX(0f)
                                    .alpha(1f)
                                    .setInterpolator(new OvershootInterpolator(1.7f))
                                    .setDuration(340L)
                                    .withEndAction(() -> {
                                        setTranslationX(0f);
                                        setAlpha(1f);
                                        if (listener != null) {
                                            listener.onSwipeRight();
                                        }
                                    })
                                    .start();
                        } else {
                            animate()
                                    .translationX(getWidth() * 1.3f)
                                    .alpha(0.15f)
                                    .setDuration(160L)
                                    .withEndAction(() -> {
                                        setTranslationX(0f);
                                        setAlpha(1f);
                                        if (listener != null) {
                                            listener.onSwipeRight();
                                        }
                                    })
                                    .start();
                        }
                    } else if (dxUp < -threshold) {
                        animate()
                                .translationX(0f)
                                .alpha(1f)
                                .setInterpolator(new OvershootInterpolator(1.7f))
                                .setDuration(340L)
                                .withEndAction(() -> {
                                    setTranslationX(0f);
                                    setAlpha(1f);
                                    if (listener != null) {
                                        listener.onSwipeLeft();
                                    }
                                })
                                .start();
                    } else {
                        animate().translationX(0f).alpha(1f).setDuration(140L).start();
                    }
                    endDrag();
                    return true;
                }
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                setPressed(false);
                if (dragging) {
                    animate().translationX(0f).alpha(1f).setDuration(140L).start();
                    endDrag();
                }
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }
}
