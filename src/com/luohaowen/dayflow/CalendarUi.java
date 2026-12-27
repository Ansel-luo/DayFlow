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
import java.util.Map;

final class CalendarUi {
    private CalendarUi() {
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
                             Map<String, int[]> data, LocalDate today) {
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
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(context, 68), 1f);
                    lp.setMargins(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2));
                    blank.setLayoutParams(lp);
                    row.addView(blank);
                } else {
                    row.addView(createDayCell(context, inflater, date, data.get(date.toString()), today, false, 68));
                }
            }
            container.addView(row);
            cursor = cursor.plusWeeks(1);
        }
    }

    static void addWeekRow(LinearLayout container, Context context, LayoutInflater inflater,
                           LocalDate weekStart, Map<String, int[]> data, LocalDate today) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < 7; i++) {
            LocalDate date = weekStart.plusDays(i);
            row.addView(createDayCell(context, inflater, date, data.get(date.toString()), today, true, 88));
        }
        container.addView(row);
    }

    private static View createDayCell(Context context, LayoutInflater inflater, LocalDate date,
                                      int[] stat, LocalDate today, boolean showWeekday, int heightDp) {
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
        int plan = stat == null ? 0 : stat[0];
        int actual = stat == null ? 0 : stat[1];
        if (plan > 0 || actual > 0) {
            tvPlan.setVisibility(View.VISIBLE);
            tvActual.setVisibility(View.VISIBLE);
            tvRatio.setVisibility(View.VISIBLE);
            tvPlan.setText("计" + TimeUtils.compactMinutes(plan));
            tvActual.setText("实" + TimeUtils.compactMinutes(actual));
            tvRatio.setText(TimeUtils.ratioText(actual, plan));
        } else {
            tvPlan.setVisibility(View.GONE);
            tvActual.setVisibility(View.GONE);
            tvRatio.setVisibility(View.GONE);
        }
        return cell;
    }

    static void addYearGrid(LinearLayout container, Context context, LayoutInflater inflater,
                            int year, Map<Integer, int[]> monthly, LocalDate today) {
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
                int[] stat = monthly.get(month);
                int plan = stat == null ? 0 : stat[0];
                int actual = stat == null ? 0 : stat[1];
                ((TextView) card.findViewById(R.id.tvMonthTitle)).setText(month + "月");
                ((TextView) card.findViewById(R.id.tvMonthPlan)).setText("计 " + TimeUtils.compactMinutes(plan));
                ((TextView) card.findViewById(R.id.tvMonthActual)).setText("实 " + TimeUtils.compactMinutes(actual));
                ((TextView) card.findViewById(R.id.tvMonthRatio)).setText(TimeUtils.ratioText(actual, plan));
                row.addView(card);
            }
            container.addView(row);
        }
    }

    private static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
