package com.luohaowen.dayflow;

import android.app.Activity;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

/** 四个主页面共用的左右滑切页与底部导航。 */
public abstract class PageActivity extends Activity {
    public static final String EXTRA_HOSTED = "pager_hosted";
    private float pageDownX;
    private float pageDownY;
    private boolean pageSwipeCandidate;
    private boolean pageDragging;
    private View pageDragView;
    private int pageTouchSlop;

    public abstract int pageIndex();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    protected boolean isTaskPicker() {
        return getIntent().getBooleanExtra(UnplannedActivity.EXTRA_PICK, false);
    }

    protected boolean isHostedPage() {
        return getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_HOSTED, false);
    }

    @Override
    public void setContentView(int layoutResID) {
        super.setContentView(layoutResID);
        if (isHostedPage() || isTaskPicker()) {
            View navTab = findViewById(R.id.navLeft);
            if (navTab != null && navTab.getParent() instanceof View) {
                ((View) navTab.getParent()).setVisibility(View.GONE);
            }
            View back = findViewById(R.id.btnBack);
            if (back != null && isHostedPage()) {
                back.setVisibility(View.GONE);
            }
            return;
        }
        PageNav.bind(this, pageIndex());
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (isHostedPage() || isTaskPicker()) {
            return super.dispatchTouchEvent(ev);
        }
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pageDownX = ev.getRawX();
            pageDownY = ev.getRawY();
            pageDragging = false;
            pageDragView = findViewById(R.id.pageContent);
            if (pageDragView == null) {
                pageDragView = findViewById(android.R.id.content);
            }
            if (pageDragView != null) {
                pageDragView.setTranslationX(0f);
            }
            // 卡片本身要用左右滑来标记没做/移入回收站，底部导航也不参与拖动切页。
            pageSwipeCandidate = !isOverSwipeableCard(getWindow().getDecorView(),
                    ev.getRawX(), ev.getRawY())
                    && !isOverBottomNav(ev.getRawX(), ev.getRawY());
            pageTouchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        } else if (action == MotionEvent.ACTION_MOVE && pageSwipeCandidate) {
            float dx = ev.getRawX() - pageDownX;
            float dy = ev.getRawY() - pageDownY;
            if (!pageDragging && Math.abs(dx) > pageTouchSlop
                    && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                pageDragging = true;
                // 停止原页面里的点击/滚动状态，让当前页面跟手。
                MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
            if (pageDragging) {
                int target = dx < 0 ? pageIndex() + 1 : pageIndex() - 1;
                float offset = dx;
                if (target < PageNav.PAGE_LEFT || target > PageNav.PAGE_SETTINGS) {
                    offset = dx * 0.25f;
                }
                if (pageDragView != null) {
                    pageDragView.setTranslationX(offset);
                }
                return true;
            }
        } else if (action == MotionEvent.ACTION_UP && pageSwipeCandidate) {
            pageSwipeCandidate = false;
            float dx = ev.getRawX() - pageDownX;
            float dy = ev.getRawY() - pageDownY;
            float threshold = 86f * getResources().getDisplayMetrics().density;
            int target = dx < 0 ? pageIndex() + 1 : pageIndex() - 1;
            boolean validTarget = target >= PageNav.PAGE_LEFT && target <= PageNav.PAGE_SETTINGS;
            if (pageDragging) {
                pageDragging = false;
                if (Math.abs(dx) > threshold && Math.abs(dx) > Math.abs(dy) * 1.4f
                        && validTarget) {
                    if (pageDragView != null) {
                        pageDragView.setTranslationX(0f);
                    }
                    PageNav.open(this, target, dx < 0 ? 1 : -1);
                } else if (pageDragView != null) {
                    pageDragView.animate().translationX(0f).setDuration(180L).start();
                }
                return true;
            }
            if (validTarget && Math.abs(dx) > threshold && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                PageNav.open(this, target, dx < 0 ? 1 : -1);
                return true;
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            pageSwipeCandidate = false;
            pageDragging = false;
            if (pageDragView != null) {
                pageDragView.animate().translationX(0f).setDuration(180L).start();
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean isOverBottomNav(float rawX, float rawY) {
        View anyTab = findViewById(R.id.navLeft);
        if (anyTab == null || !(anyTab.getParent() instanceof View)) {
            return false;
        }
        View nav = (View) anyTab.getParent();
        int[] location = new int[2];
        nav.getLocationOnScreen(location);
        return rawX >= location[0] && rawX <= location[0] + nav.getWidth()
                && rawY >= location[1] && rawY <= location[1] + nav.getHeight();
    }

    private boolean isOverSwipeableCard(View view, float rawX, float rawY) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return false;
        }
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        boolean inside = rawX >= location[0] && rawX <= location[0] + view.getWidth()
                && rawY >= location[1] && rawY <= location[1] + view.getHeight();
        if (view instanceof SwipeableCard || view instanceof android.widget.SeekBar) {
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
