package com.luohaowen.dayflow;

import android.content.Context;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

/** 横向分页容器：页面内容随手指移动，松手吸附到相邻页。 */
public class PagedScrollView extends HorizontalScrollView {
    public interface OnPageSelected {
        void onPageSelected(int page);
    }

    private int pageWidth;
    private int currentPage;
    private int downScrollX;
    private float downX;
    private float downY;
    private int touchSlop;
    private boolean dragging;
    private boolean dragCandidate;
    private OnPageSelected listener;

    public PagedScrollView(Context context) {
        super(context);
    }

    public PagedScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public PagedScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    private void ensureSlop() {
        if (touchSlop == 0) {
            touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        }
    }

    public void setPageWidth(int width) {
        this.pageWidth = Math.max(1, width);
    }

    public void setOnPageSelected(OnPageSelected listener) {
        this.listener = listener;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public void setCurrentPage(int page, boolean animate) {
        if (pageWidth <= 0) {
            return;
        }
        currentPage = Math.max(0, Math.min(3, page));
        if (animate) {
            smoothScrollTo(currentPage * pageWidth, 0);
        } else {
            scrollTo(currentPage * pageWidth, 0);
        }
        if (listener != null) {
            listener.onPageSelected(currentPage);
        }
    }

    private int maxScroll() {
        return Math.max(0, (getChildCount() > 0 ? getChildAt(0).getWidth() : 0)
                - getWidth());
    }

    private void snapAfterDrag() {
        if (pageWidth <= 0) {
            return;
        }
        int downPage = Math.max(0, Math.round(downScrollX / (float) pageWidth));
        int dx = getScrollX() - downScrollX;
        int target = downPage;
        if (Math.abs(dx) > pageWidth * 0.26f) {
            target = downPage + (dx > 0 ? 1 : -1);
        }
        target = Math.max(0, Math.min(3, target));
        currentPage = target;
        smoothScrollTo(target * pageWidth, 0);
        if (listener != null) {
            listener.onPageSelected(target);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        // 从卡片上开始的触摸不能交给分页容器拦截。
        if (!dragCandidate) {
            return false;
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        ensureSlop();
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            // 以卡片为起点的横滑留给卡片自己的标记/回收站手势。
            dragCandidate = !isOverSwipeableCard(this, ev.getRawX(), ev.getRawY());
            dragging = false;
            downX = ev.getRawX();
            downY = ev.getRawY();
            downScrollX = getScrollX();
        } else if (action == MotionEvent.ACTION_MOVE && dragCandidate) {
            float dx = ev.getRawX() - downX;
            float dy = ev.getRawY() - downY;
            if (!dragging && Math.abs(dx) > touchSlop
                    && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                dragging = true;
                MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                if (listener != null) {
                    // Do not mark the target page until release.
                }
            }
            if (dragging) {
                int targetX = downScrollX - Math.round(dx);
                targetX = Math.max(0, Math.min(maxScroll(), targetX));
                scrollTo(targetX, 0);
                return true;
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) {
                dragging = false;
                snapAfterDrag();
                return true;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean isOverSwipeableCard(View view, float rawX, float rawY) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return false;
        }
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        boolean inside = rawX >= location[0] && rawX <= location[0] + view.getWidth()
                && rawY >= location[1] && rawY <= location[1] + view.getHeight();
        if (view instanceof SwipeableCard) {
            return inside;
        }
        if (inside && view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                if (isOverSwipeableCard(group.getChildAt(i), rawX, rawY)) {
                    return true;
                }
            }
        }
        return false;
    }
}
