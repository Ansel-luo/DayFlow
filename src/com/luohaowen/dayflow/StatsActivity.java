package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StatsActivity extends PageActivity {
    @Override
    public int pageIndex() {
        return PageNav.PAGE_STATS;
    }
    private static final int MODE_WEEK = 0;
    private static final int MODE_MONTH = 1;
    private static final int MODE_YEAR = 2;
    private static final int MODE_COMMON = 3;

    private EventDb db;
    private int mode = MODE_MONTH;
    private LocalDate anchor = LocalDate.now();

    private TextView tvTabWeek;
    private TextView tvTabMonth;
    private TextView tvTabYear;
    private TextView tvTabCommon;
    private View periodRow;
    private TextView tvPeriodLabel;
    private View summaryCard;
    private TextView tvSumPlan;
    private TextView tvSumActual;
    private TextView tvSumRatio;
    private TextView tvStatsHint;
    private LinearLayout calendarContainer;
    private LinearLayout statsContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_stats);
        db = EventDb.get(this);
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
        bindViews();
        bindActions();
        updateTabs();
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void bindViews() {
        tvTabWeek = findViewById(R.id.tvTabWeek);
        tvTabMonth = findViewById(R.id.tvTabMonth);
        tvTabYear = findViewById(R.id.tvTabYear);
        tvTabCommon = findViewById(R.id.tvTabCommon);
        periodRow = findViewById(R.id.periodRow);
        tvPeriodLabel = findViewById(R.id.tvPeriodLabel);
        summaryCard = findViewById(R.id.summaryCard);
        tvSumPlan = findViewById(R.id.tvSumPlan);
        tvSumActual = findViewById(R.id.tvSumActual);
        tvSumRatio = findViewById(R.id.tvSumRatio);
        tvStatsHint = findViewById(R.id.tvStatsHint);
        calendarContainer = findViewById(R.id.calendarContainer);
        statsContainer = findViewById(R.id.statsContainer);
    }

    private void bindActions() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        tvTabWeek.setOnClickListener(v -> switchMode(MODE_WEEK));
        tvTabMonth.setOnClickListener(v -> switchMode(MODE_MONTH));
        tvTabYear.setOnClickListener(v -> switchMode(MODE_YEAR));
        tvTabCommon.setOnClickListener(v -> switchMode(MODE_COMMON));
        findViewById(R.id.btnPrevPeriod).setOnClickListener(v -> shiftPeriod(-1));
        findViewById(R.id.btnNextPeriod).setOnClickListener(v -> shiftPeriod(1));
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
        styleTab(tvTabCommon, mode == MODE_COMMON);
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
        } else if (mode == MODE_YEAR) {
            anchor = anchor.plusYears(delta);
        }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private boolean countedStudy(Event event) {
        return Event.KIND_RANGE.equals(event.kind)
                && Event.TYPE_STUDY.equals(event.taskType)
                && event.completed && !event.bad;
    }

    private void render() {
        calendarContainer.removeAllViews();
        statsContainer.removeAllViews();
        if (mode == MODE_COMMON) {
            periodRow.setVisibility(View.GONE);
            summaryCard.setVisibility(View.GONE);
            calendarContainer.setVisibility(View.GONE);
            statsContainer.setVisibility(View.VISIBLE);
            renderCommon();
            return;
        }
        periodRow.setVisibility(View.VISIBLE);
        summaryCard.setVisibility(View.VISIBLE);
        calendarContainer.setVisibility(View.VISIBLE);
        statsContainer.setVisibility(View.GONE);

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

        long now = System.currentTimeMillis();
        List<Event> events = db.getByDateRange(start.toString(), end.toString());
        Map<String, int[]> daily = new HashMap<>();
        Map<Integer, int[]> monthly = new HashMap<>();
        int totalPlan = 0;
        int totalActual = 0;
        for (Event event : events) {
            if (!countedStudy(event)) {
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
            tvStatsHint.setText("周历 · 仅统计已完成的学习任务（计=计划 实=实际 底部=占比）");
            CalendarUi.addWeekRow(calendarContainer, this, inflater, start, daily, today);
        } else if (mode == MODE_MONTH) {
            tvStatsHint.setText("月历 · 仅统计已完成的学习任务（计=计划 实=实际 底部=占比）");
            CalendarUi.addMonthGrid(calendarContainer, this, inflater, start, end, daily, today);
        } else {
            tvStatsHint.setText("年历 · 仅统计已完成的学习任务（计=计划 实=实际 底部=占比）");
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

    private void renderCommon() {
        List<CommonTemplate> templates = db.getTemplates();
        if (templates.isEmpty()) {
            tvStatsHint.setText("还没有常用事件。\n在新建日程页的标题右边点「常用」，可以把当前标题、类型和时长存成常用事件。");
            return;
        }
        tvStatsHint.setText("点击常用事件进入它的日历统计；右侧按钮可删除。仅统计已完成的学习任务。");
        long now = System.currentTimeMillis();
        List<Event> all = db.getByDateRange("0000-01-01", "9999-12-31");
        Map<Long, int[]> stats = new HashMap<>();
        for (Event event : all) {
            if (event.templateId <= 0 || !countedStudy(event)) {
                continue;
            }
            int[] stat = stats.get(event.templateId);
            if (stat == null) {
                stat = new int[]{0, 0};
                stats.put(event.templateId, stat);
            }
            stat[0] += TimeUtils.effectivePlannedStudyMinutes(event, now);
            stat[1] += event.actualStudyMinutes;
        }
        for (final CommonTemplate template : templates) {
            View.OnClickListener open = v -> {
                Intent intent = new Intent(this, TemplateStatsActivity.class);
                intent.putExtra(TemplateStatsActivity.EXTRA_TEMPLATE_ID, template.id);
                intent.putExtra(TemplateStatsActivity.EXTRA_TEMPLATE_TITLE, template.title);
                intent.putExtra(TemplateStatsActivity.EXTRA_TEMPLATE_TYPE, template.taskType);
                startActivity(intent);
            };
            View.OnClickListener delete = v -> confirmDeleteTemplate(template);
            if (Event.TYPE_STUDY.equals(template.taskType)) {
                int[] stat = stats.get(template.id);
                int plan = stat == null ? 0 : stat[0];
                int actual = stat == null ? 0 : stat[1];
                addRow(template.title,
                        "计划学习 " + TimeUtils.minutesText(plan)
                                + " · 实际学习 " + TimeUtils.minutesText(actual) + " · 累计",
                        TimeUtils.ratioText(actual, plan), false, open, delete);
            } else {
                String duration = template.planMinutes > 0
                        ? " · 默认 " + TimeUtils.minutesText(template.planMinutes) : "";
                addRow(template.title, "其他任务 · 不记录学习时长" + duration, "—", false, open, delete);
            }
        }
    }

    private void confirmDeleteTemplate(final CommonTemplate template) {
        new AlertDialog.Builder(this)
                .setTitle("删除常用事件？")
                .setMessage("「" + template.title + "」删除后，新建日程时不再出现；已创建日程的数据保留。")
                .setPositiveButton("删除", (dialog, which) -> {
                    db.deleteTemplate(template.id);
                    Toast.makeText(this, "已删除常用事件", Toast.LENGTH_SHORT).show();
                    render();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void addRow(String title, String sub, String ratio, boolean highlight,
                        View.OnClickListener clickListener, View.OnClickListener deleteListener) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_stats_row, statsContainer, false);
        TextView tvTitle = row.findViewById(R.id.tvRowTitle);
        TextView tvSub = row.findViewById(R.id.tvRowSub);
        TextView tvRatio = row.findViewById(R.id.tvRowRatio);
        TextView tvDelete = row.findViewById(R.id.tvRowDelete);
        tvTitle.setText(title);
        tvSub.setText(sub);
        tvRatio.setText(ratio);
        if (highlight) {
            tvTitle.setTextColor(getColor(R.color.primary));
        }
        if ("--".equals(ratio) || "—".equals(ratio)) {
            tvRatio.setTextColor(getColor(R.color.ink_mute));
        } else {
            tvRatio.setTextColor(getColor(R.color.primary_dark));
        }
        if (clickListener != null) {
            row.setClickable(true);
            row.setOnClickListener(clickListener);
        }
        if (deleteListener != null) {
            tvDelete.setVisibility(View.VISIBLE);
            tvDelete.setOnClickListener(deleteListener);
        } else {
            tvDelete.setVisibility(View.GONE);
        }
        statsContainer.addView(row);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("mode", mode);
        outState.putString("anchor", anchor.toString());
    }
}
