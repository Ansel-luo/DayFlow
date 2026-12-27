package com.luohaowen.dayflow;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;

public class TemplateStatsActivity extends Activity {
    public static final String EXTRA_TEMPLATE_ID = "template_id";
    public static final String EXTRA_TEMPLATE_TITLE = "template_title";
    public static final String EXTRA_TEMPLATE_TYPE = "template_type";

    private static final int MODE_WEEK = 0;
    private static final int MODE_MONTH = 1;
    private static final int MODE_YEAR = 2;

    private EventDb db;
    private long templateId = -1L;
    private String templateTitle = "";
    private String templateType = Event.TYPE_STUDY;
    private int mode = MODE_MONTH;
    private LocalDate anchor = LocalDate.now();

    private TextView tvTabWeek;
    private TextView tvTabMonth;
    private TextView tvTabYear;
    private TextView tvPeriodLabel;
    private TextView tvStatsHint;
    private LinearLayout calendarContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_template_stats);
        db = EventDb.get(this);
        templateId = getIntent().getLongExtra(EXTRA_TEMPLATE_ID, -1L);
        templateTitle = getIntent().getStringExtra(EXTRA_TEMPLATE_TITLE);
        templateType = getIntent().getStringExtra(EXTRA_TEMPLATE_TYPE);
        if (templateTitle == null) {
            templateTitle = "常用事件";
        }
        if (templateType == null) {
            templateType = Event.TYPE_STUDY;
        }
        if (savedInstanceState != null) {
            mode = savedInstanceState.getInt("mode", MODE_MONTH);
            String saved = savedInstanceState.getString("anchor");
            if (saved != null) {
                try {
                    anchor = LocalDate.parse(saved);
                } catch (Exception ignored) {
                }
            }
        }
        ((TextView) findViewById(R.id.tvTemplateTitle)).setText(templateTitle);
        tvTabWeek = findViewById(R.id.tvTabWeek);
        tvTabMonth = findViewById(R.id.tvTabMonth);
        tvTabYear = findViewById(R.id.tvTabYear);
        tvPeriodLabel = findViewById(R.id.tvPeriodLabel);
        tvStatsHint = findViewById(R.id.tvStatsHint);
        calendarContainer = findViewById(R.id.calendarContainer);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        tvTabWeek.setOnClickListener(v -> switchMode(MODE_WEEK));
        tvTabMonth.setOnClickListener(v -> switchMode(MODE_MONTH));
        tvTabYear.setOnClickListener(v -> switchMode(MODE_YEAR));
        findViewById(R.id.btnPrevPeriod).setOnClickListener(v -> shiftPeriod(-1));
        findViewById(R.id.btnNextPeriod).setOnClickListener(v -> shiftPeriod(1));
        updateTabs();
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void switchMode(int newMode) {
        mode = newMode;
        updateTabs();
        render();
    }

    private void updateTabs() {
        styleTab(tvTabWeek, mode == MODE_WEEK);
        styleTab(tvTabMonth, mode == MODE_MONTH);
        styleTab(tvTabYear, mode == MODE_YEAR);
    }

    private void styleTab(TextView tab, boolean selected) {
        tab.setBackgroundResource(selected ? R.drawable.bg_tab_selected : R.drawable.bg_tab_unselected);
        tab.setTextColor(getColor(selected ? R.color.white : R.color.ink_soft));
    }

    private void shiftPeriod(int delta) {
        if (mode == MODE_WEEK) {
            anchor = anchor.plusWeeks(delta);
        } else if (mode == MODE_MONTH) {
            anchor = anchor.plusMonths(delta);
        } else {
            anchor = anchor.plusYears(delta);
        }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        calendarContainer.removeAllViews();
        LocalDate start;
        LocalDate end;
        if (mode == MODE_WEEK) {
            start = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            end = start.plusDays(6);
            tvPeriodLabel.setText(rangeLabel(start, end));
        } else if (mode == MODE_MONTH) {
            YearMonth ym = YearMonth.from(anchor);
            start = ym.atDay(1);
            end = ym.atEndOfMonth();
            tvPeriodLabel.setText(ym.getYear() + "年" + ym.getMonthValue() + "月");
        } else {
            start = LocalDate.of(anchor.getYear(), 1, 1);
            end = LocalDate.of(anchor.getYear(), 12, 31);
            tvPeriodLabel.setText(anchor.getYear() + "年");
        }
        CalendarUi.renderPeriod(calendarContainer, findViewById(R.id.summaryCard), tvStatsHint,
                db.getRecords(start.toString(), end.toString()), start, end,
                mode == MODE_WEEK, mode == MODE_YEAR, templateId);
    }

    private String rangeLabel(LocalDate start, LocalDate end) {
        if (start.getYear() == end.getYear()) {
            if (start.getMonthValue() == end.getMonthValue()) {
                return start.getYear() + "年" + start.getMonthValue() + "月"
                        + start.getDayOfMonth() + "日 – " + end.getDayOfMonth() + "日";
            }
            return start.getYear() + "年" + start.getMonthValue() + "月" + start.getDayOfMonth()
                    + "日 – " + end.getMonthValue() + "月" + end.getDayOfMonth() + "日";
        }
        return start.getYear() + "年" + start.getMonthValue() + "月" + start.getDayOfMonth()
                + "日 – " + end.getYear() + "年" + end.getMonthValue() + "月" + end.getDayOfMonth() + "日";
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("mode", mode);
        outState.putString("anchor", anchor.toString());
    }
}
