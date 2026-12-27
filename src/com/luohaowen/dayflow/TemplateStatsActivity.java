package com.luohaowen.dayflow;

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    private TextView tvSumPlan;
    private TextView tvSumActual;
    private TextView tvSumRatio;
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
        tvSumPlan = findViewById(R.id.tvSumPlan);
        tvSumActual = findViewById(R.id.tvSumActual);
        tvSumRatio = findViewById(R.id.tvSumRatio);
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
            tvStatsHint.setText("周历 · 仅统计已完成的学习任务（计=计划 实=实际 底部=占比）");
        } else if (mode == MODE_MONTH) {
            YearMonth ym = YearMonth.from(anchor);
            start = ym.atDay(1);
            end = ym.atEndOfMonth();
            tvPeriodLabel.setText(ym.getYear() + "年" + ym.getMonthValue() + "月");
            tvStatsHint.setText("月历 · 仅统计已完成的学习任务（计=计划 实=实际 底部=占比）");
        } else {
            start = LocalDate.of(anchor.getYear(), 1, 1);
            end = LocalDate.of(anchor.getYear(), 12, 31);
            tvPeriodLabel.setText(anchor.getYear() + "年");
            tvStatsHint.setText("年历 · 仅统计已完成的学习任务（计=计划 实=实际 底部=占比）");
        }
        if (!Event.TYPE_STUDY.equals(templateType)) {
            tvStatsHint.setText("其他任务不记录学习时长和认真学习占比。");
        }

        long now = System.currentTimeMillis();
        List<Event> events = db.getByDateRange(start.toString(), end.toString());
        Map<String, int[]> daily = new HashMap<>();
        Map<Integer, int[]> monthly = new HashMap<>();
        int totalPlan = 0;
        int totalActual = 0;
        for (Event event : events) {
            if (event.templateId != templateId
                    || !Event.KIND_RANGE.equals(event.kind)
                    || !Event.TYPE_STUDY.equals(event.taskType)
                    || !event.completed || event.bad) {
                continue;
            }
            int plan = TimeUtils.effectivePlannedStudyMinutes(event, now);
            int actual = event.actualStudyMinutes;
            totalPlan += plan;
            totalActual += actual;
            int[] stat = daily.get(event.date);
            if (stat == null) {
                stat = new int[]{0, 0};
                daily.put(event.date, stat);
            }
            stat[0] += plan;
            stat[1] += actual;
            int month = 1;
            try {
                month = LocalDate.parse(event.date).getMonthValue();
            } catch (Exception ignored) {
            }
            int[] mstat = monthly.get(month);
            if (mstat == null) {
                mstat = new int[]{0, 0};
                monthly.put(month, mstat);
            }
            mstat[0] += plan;
            mstat[1] += actual;
        }
        tvSumPlan.setText(TimeUtils.minutesText(totalPlan));
        tvSumActual.setText(TimeUtils.minutesText(totalActual));
        tvSumRatio.setText(TimeUtils.ratioText(totalActual, totalPlan));

        LocalDate today = LocalDate.now();
        LayoutInflater inflater = LayoutInflater.from(this);
        if (mode == MODE_WEEK) {
            CalendarUi.addWeekRow(calendarContainer, this, inflater, start, daily, today);
        } else if (mode == MODE_MONTH) {
            CalendarUi.addMonthGrid(calendarContainer, this, inflater, start, end, daily, today);
        } else {
            CalendarUi.addYearGrid(calendarContainer, this, inflater, anchor.getYear(), monthly, today);
        }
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
