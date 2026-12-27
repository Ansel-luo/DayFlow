package com.luohaowen.dayflow;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

public final class PageNav {
    public static final int PAGE_LEFT = 0;
    public static final int PAGE_MAIN = 1;
    public static final int PAGE_STATS = 2;
    public static final int PAGE_SETTINGS = 3;

    private PageNav() {
    }

    public static void bind(Activity activity, int currentPage) {
        bindTab(activity, R.id.navLeft, PAGE_LEFT, currentPage, "待办·未计划");
        bindTab(activity, R.id.navMain, PAGE_MAIN, currentPage, "日程");
        bindTab(activity, R.id.navStats, PAGE_STATS, currentPage, "统计");
        bindTab(activity, R.id.navSettings, PAGE_SETTINGS, currentPage, "设置");
    }

    private static void bindTab(Activity activity, int id, int page, int currentPage, String label) {
        View view = activity.findViewById(id);
        if (!(view instanceof TextView)) {
            return;
        }
        TextView tab = (TextView) view;
        boolean selected = page == currentPage;
        tab.setText(label);
        tab.setTextColor(activity.getColor(selected ? R.color.primary_dark : R.color.ink_mute));
        tab.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        tab.setOnClickListener(v -> openInstant(activity, page));
    }

    public static void openInstant(Activity activity, int page) {
        int current = activity instanceof PageActivity ? ((PageActivity) activity).pageIndex() : -1;
        int direction = page >= current ? 1 : -1;
        open(activity, page, direction, false);
    }

    public static void open(Activity activity, int page) {
        int current = activity instanceof PageActivity ? ((PageActivity) activity).pageIndex() : -1;
        int direction = page >= current ? 1 : -1;
        open(activity, page, direction, true);
    }

    public static void open(Activity activity, int page, int direction) {
        open(activity, page, direction, true);
    }

    private static void open(Activity activity, int page, int direction, boolean animate) {
        int current = activity instanceof PageActivity ? ((PageActivity) activity).pageIndex() : -1;
        if (page == current) {
            return;
        }
        Class<?> target;
        switch (page) {
            case PAGE_LEFT:
                target = UnplannedActivity.class;
                break;
            case PAGE_STATS:
                target = StatsActivity.class;
                break;
            case PAGE_SETTINGS:
                target = SettingsActivity.class;
                break;
            case PAGE_MAIN:
            default:
                target = MainActivity.class;
                break;
        }
        Intent intent = new Intent(activity, target)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        activity.startActivity(intent);
        if (!animate) {
            activity.overridePendingTransition(0, 0);
        } else if (direction >= 0) {
            activity.overridePendingTransition(R.anim.page_in_right, R.anim.page_out_left);
        } else {
            activity.overridePendingTransition(R.anim.page_in_left, R.anim.page_out_right);
        }
    }
}
