package com.luohaowen.dayflow;

import android.app.ActivityGroup;
import android.app.LocalActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 把四个主页面放进同一个横向分页容器，拖动时左右两页都能实时露出。 */
public class PagerHostActivity extends ActivityGroup {
    public PagerHostActivity() {
        // 四个本地页面要同时存活，拖动时左右页都要有真实内容。
        super(false);
    }

    public static final String EXTRA_PAGE = "page";
    public static final String EXTRA_DATE = "open_date";

    private static final int PAGE_LEFT = 0;
    private static final int PAGE_MAIN = 1;
    private static final int PAGE_STATS = 2;
    private static final int PAGE_SETTINGS = 3;

    private PagedScrollView pager;
    private LinearLayout pagesContainer;
    private TextView navLeft;
    private TextView navMain;
    private TextView navStats;
    private TextView navSettings;
    private int currentPage = PAGE_MAIN;
    private int pageWidth;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        applyOverrideConfiguration(ThemedActivity.themeOverride(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pager_host);
        pager = findViewById(R.id.homePager);
        pagesContainer = findViewById(R.id.homePagerPages);
        navLeft = findViewById(R.id.navLeft);
        navMain = findViewById(R.id.navMain);
        navStats = findViewById(R.id.navStats);
        navSettings = findViewById(R.id.navSettings);
        pageWidth = getResources().getDisplayMetrics().widthPixels;

        currentPage = getIntent().getIntExtra(EXTRA_PAGE, PAGE_MAIN);
        if (savedInstanceState != null) {
            currentPage = savedInstanceState.getInt("page", currentPage);
        }
        currentPage = Math.max(PAGE_LEFT, Math.min(PAGE_SETTINGS, currentPage));

        bindBottomNav();
        pager.setPageWidth(pageWidth);
        pager.setOnPageSelected(this::selectPageInternal);
        addChildPage("left", new Intent(this, UnplannedActivity.class),
                PageActivity.EXTRA_HOSTED, true);
        addChildPage("main", new Intent(this, MainActivity.class),
                PageActivity.EXTRA_HOSTED, true);
        addChildPage("stats", new Intent(this, StatsActivity.class),
                PageActivity.EXTRA_HOSTED, true);
        addChildPage("settings", new Intent(this, SettingsActivity.class),
                PageActivity.EXTRA_HOSTED, true);

        String openDate = getIntent().getStringExtra(EXTRA_DATE);
        if (savedInstanceState == null && openDate != null) {
            callMainOpenDate(openDate);
        }
        pager.post(() -> pager.setCurrentPage(currentPage, false));
    }

    void recreateForTheme() {
        // 避免恢复输入焦点时横向容器自动滚回屏外的待办输入框。
        pager.clearFocus();
        // ActivityGroup 保存状态时子页面已暂停，需趁它们仍在前台先保存日期和统计筛选。
        getLocalActivityManager().saveInstanceState();
        recreate();
    }

    private void addChildPage(String id, Intent intent, String extraKey, boolean extraValue) {
        intent.putExtra(extraKey, extraValue);
        LocalActivityManager manager = getLocalActivityManager();
        Window childWindow = manager.startActivity(id, intent);
        if (childWindow == null) {
            return;
        }
        View child = childWindow.getDecorView();
        FrameLayout page = new FrameLayout(this);
        page.setLayoutParams(new LinearLayout.LayoutParams(
                pageWidth, LinearLayout.LayoutParams.MATCH_PARENT));
        page.addView(child, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        pagesContainer.addView(page);
    }

    private void bindBottomNav() {
        navLeft.setText("待办·未计划");
        navMain.setText("日程");
        navStats.setText("统计");
        navSettings.setText("设置");
        navLeft.setOnClickListener(v -> pager.setCurrentPage(PAGE_LEFT, false));
        navMain.setOnClickListener(v -> pager.setCurrentPage(PAGE_MAIN, false));
        navStats.setOnClickListener(v -> pager.setCurrentPage(PAGE_STATS, false));
        navSettings.setOnClickListener(v -> pager.setCurrentPage(PAGE_SETTINGS, false));
        updateTabs(currentPage);
    }

    private void selectPageInternal(int page) {
        currentPage = page;
        updateTabs(page);
        LocalActivityManager manager = getLocalActivityManager();
        if (page == PAGE_LEFT && manager.getActivity("left") instanceof UnplannedActivity) {
            ((UnplannedActivity) manager.getActivity("left")).load();
        } else if (page == PAGE_MAIN && manager.getActivity("main") instanceof MainActivity) {
            ((MainActivity) manager.getActivity("main")).refresh();
        } else if (page == PAGE_STATS && manager.getActivity("stats") instanceof StatsActivity) {
            ((StatsActivity) manager.getActivity("stats")).render();
        }
    }

    private void updateTabs(int page) {
        styleTab(navLeft, page == PAGE_LEFT);
        styleTab(navMain, page == PAGE_MAIN);
        styleTab(navStats, page == PAGE_STATS);
        styleTab(navSettings, page == PAGE_SETTINGS);
    }

    private void styleTab(TextView tab, boolean selected) {
        if (tab == null) {
            return;
        }
        tab.setTextColor(getColor(selected ? R.color.primary_dark : R.color.ink_mute));
        tab.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void callMainOpenDate(String date) {
        LocalActivityManager manager = getLocalActivityManager();
        if (manager != null && manager.getActivity("main") instanceof MainActivity) {
            ((MainActivity) manager.getActivity("main")).openDate(date);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 意外退出或进程重建后仍需补完已结束的学习计时。
        long pending = EventDb.get(this).pendingTimerReview();
        if (pending > 0 && !ReviewActivity.isVisible) {
            startActivity(new Intent(this, ReviewActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(ReviewActivity.EXTRA_EVENT_ID, pending)
                    .putExtra(ReviewActivity.EXTRA_FORCE, AlarmSoundService.ACTIVE_EVENT_ID == pending));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent == null) {
            return;
        }
        if (intent.hasExtra(EXTRA_PAGE)) {
            int page = intent.getIntExtra(EXTRA_PAGE, currentPage);
            pager.setCurrentPage(Math.max(PAGE_LEFT, Math.min(PAGE_SETTINGS, page)), false);
        }
        String date = intent.getStringExtra(EXTRA_DATE);
        if (date != null) {
            callMainOpenDate(date);
        }
    }

    @Override
    public void onBackPressed() {
        if (pager != null && pager.getCurrentPage() != PAGE_MAIN) {
            pager.setCurrentPage(PAGE_MAIN, false);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("page", currentPage);
    }
}
