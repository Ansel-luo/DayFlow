package com.luohaowen.dayflow;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class CalendarUi {
    private CalendarUi() {
    }

    static void bindSummary(View card, StudyStats stats) {
        ((TextView) card.findViewById(R.id.tvPlanRate)).setText(stats.completion());
        ((TextView) card.findViewById(R.id.tvFocusRate)).setText(stats.concentration());
        ((TextView) card.findViewById(R.id.tvPlanFractions)).setText(
                stats.planned > 0 ? stats.credited + " / " + stats.planned + " 分钟"
                        : stats.scheduled > 0 ? "待结算" : stats.legacy > 0 ? "原计划未知" : "无固定计划");
        ((TextView) card.findViewById(R.id.tvFocusFractions)).setText(
                stats.available > 0 ? stats.timedFocused + " / " + stats.available + " 分钟" : "暂无净计时");
        String info = "已排学习 " + (stats.scheduled > 0 ? TimeUtils.minutesText(stats.scheduled) : stats.scheduleText())
                + "  ·  认真 " + TimeUtils.minutesText(stats.focused)
                + "\n未完成 " + stats.failed + "  ·  改期 " + stats.moved;
        if (stats.pending > 0) info += "\n待填学习时间 " + stats.pending + " 项";
        if (stats.legacy > 0) info += "\n旧版 " + stats.legacy + " 项原计划未知，未计入完成率";
        ((TextView) card.findViewById(R.id.tvStatsContext)).setText(info);
    }

    static void renderPeriod(LinearLayout container, View summary, TextView hint,
                             List<Event> events, LocalDate start, LocalDate end,
                             boolean week, boolean year, long templateId) {
        long now = System.currentTimeMillis();
        StudyStats total = new StudyStats();
        Map<String, StudyStats> daily = new HashMap<>();
        Map<Integer, StudyStats> monthly = new HashMap<>();
        for (Event event : events) {
            if (templateId > 0 && event.templateId != templateId) continue;
            total.add(event, now);
            if (year) {
                int month = LocalDate.parse(event.date).getMonthValue();
                monthly.computeIfAbsent(month, k -> new StudyStats()).add(event, now);
            } else {
                daily.computeIfAbsent(event.date, k -> new StudyStats()).add(event, now);
            }
        }
        bindSummary(summary, total);
        hint.setText("计划完成率 = 已兑现分钟 ÷ 已结算的原计划分钟。每项按认真学习时间计，最多算到原计划时长。\n已排学习含未到期的范围学习。净计时扣除暂停和休息。"
                + (year ? "" : "\n点击日期查看当天全部记录"));
        Context context = container.getContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        LocalDate today = LocalDate.now();
        if (week) {
            addWeekRow(container, context, inflater, start, daily, today);
        } else if (year) {
            addYearGrid(container, context, inflater, start.getYear(), monthly, today);
        } else {
            addMonthGrid(container, context, inflater, start, end, daily, today);
        }
    }

    static void addWeekdayHeader(LinearLayout container, Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        String[] days = {"一", "二", "三", "四", "五", "六", "日"};
        for (String day : days) {
            TextView tv = new TextView(context);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tv.setLayoutParams(lp);
            tv.setGravity(Gravity.CENTER);
            tv.setText(day);
            tv.setTextColor(context.getColor(R.color.ink_mute));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            row.addView(tv);
        }
        container.addView(row);
    }

    static void addMonthGrid(LinearLayout container, Context context, LayoutInflater inflater,
                             LocalDate monthStart, LocalDate monthEnd,
                             Map<String, StudyStats> data, LocalDate today) {
        addWeekdayHeader(container, context);
        LocalDate cursor = monthStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        while (!cursor.isAfter(monthEnd)) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            for (int i = 0; i < 7; i++) {
                LocalDate date = cursor.plusDays(i);
                if (date.getYear() != monthStart.getYear()
                        || date.getMonthValue() != monthStart.getMonthValue()) {
                    View blank = new View(context);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(context, 82), 1f);
                    lp.setMargins(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2));
                    blank.setLayoutParams(lp);
                    row.addView(blank);
                } else {
                    row.addView(createDayCell(context, inflater, date, data.get(date.toString()), today, false, 82));
                }
            }
            container.addView(row);
            cursor = cursor.plusWeeks(1);
        }
    }

    static void addWeekRow(LinearLayout container, Context context, LayoutInflater inflater,
                           LocalDate weekStart, Map<String, StudyStats> data, LocalDate today) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < 7; i++) {
            LocalDate date = weekStart.plusDays(i);
            row.addView(createDayCell(context, inflater, date, data.get(date.toString()), today, true, 98));
        }
        container.addView(row);
    }

    private static View createDayCell(Context context, LayoutInflater inflater, LocalDate date,
                                      StudyStats stat, LocalDate today, boolean showWeekday, int heightDp) {
        View cell = inflater.inflate(R.layout.item_calendar_day, null, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(context, heightDp), 1f);
        lp.setMargins(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2));
        cell.setLayoutParams(lp);
        cell.setBackgroundResource(date.equals(today) ? R.drawable.bg_cal_today : R.drawable.bg_row_soft);

        TextView tvWeekday = cell.findViewById(R.id.tvCalWeekday);
        TextView tvDay = cell.findViewById(R.id.tvCalDay);
        TextView tvPlan = cell.findViewById(R.id.tvCalPlan);
        TextView tvActual = cell.findViewById(R.id.tvCalActual);
        TextView tvRatio = cell.findViewById(R.id.tvCalRatio);

        tvDay.setText(String.valueOf(date.getDayOfMonth()));
        if (showWeekday) {
            tvWeekday.setVisibility(View.VISIBLE);
            tvWeekday.setText("周" + TimeUtils.weekShort(date));
        } else {
            tvWeekday.setVisibility(View.GONE);
        }
        cell.setOnClickListener(v -> DayReviewActivity.open(context, date));
        cell.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                context, R.animator.action_press));
        if (stat != null) {
            tvPlan.setVisibility(View.VISIBLE);
            tvActual.setVisibility(View.VISIBLE);
            tvRatio.setVisibility(View.VISIBLE);
            tvPlan.setText("计" + stat.scheduleText());
            tvActual.setText("实" + TimeUtils.compactMinutes(stat.focused));
            tvRatio.setText("完" + stat.completion() + "\n专" + stat.concentration());
        } else {
            tvPlan.setVisibility(View.GONE);
            tvActual.setVisibility(View.GONE);
            tvRatio.setVisibility(View.GONE);
        }
        return cell;
    }

    static void addYearGrid(LinearLayout container, Context context, LayoutInflater inflater,
                            int year, Map<Integer, StudyStats> monthly, LocalDate today) {
        for (int startMonth = 1; startMonth <= 12; startMonth += 3) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            for (int i = 0; i < 3; i++) {
                int month = startMonth + i;
                if (month > 12) {
                    View blank = new View(context);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(context, 86), 1f);
                    lp.setMargins(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));
                    blank.setLayoutParams(lp);
                    row.addView(blank);
                    continue;
                }
                View card = inflater.inflate(R.layout.item_calendar_month, row, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));
                card.setLayoutParams(lp);
                if (year == today.getYear() && month == today.getMonthValue()) {
                    card.setBackgroundResource(R.drawable.bg_cal_today);
                } else {
                    card.setBackgroundResource(R.drawable.bg_row_soft);
                }
                StudyStats stat = monthly.getOrDefault(month, new StudyStats());
                ((TextView) card.findViewById(R.id.tvMonthTitle)).setText(month + "月");
                ((TextView) card.findViewById(R.id.tvMonthPlan)).setText("计 " + stat.scheduleText());
                ((TextView) card.findViewById(R.id.tvMonthActual)).setText("实 " + TimeUtils.compactMinutes(stat.focused));
                ((TextView) card.findViewById(R.id.tvMonthRatio)).setText(
                        "完成 " + stat.completion() + "\n认真 " + stat.concentration());
                row.addView(card);
            }
            container.addView(row);
        }
    }

    private static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
