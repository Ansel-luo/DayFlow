package com.luohaowen.dayflow;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.List;

/** 从统计日历查看当天记录，复用夜间复盘的同一组数据。 */
public class DayReviewActivity extends Activity {
    static void open(Context context, LocalDate date) {
        context.startActivity(new Intent(context, DayReviewActivity.class)
                .putExtra("date", date.toString()));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(getColor(R.color.bg));
        getWindow().setNavigationBarColor(getColor(R.color.bg));
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        setContentView(R.layout.activity_day_review);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        String date = getIntent().getStringExtra("date");
        ((TextView) findViewById(R.id.tvReviewTitle)).setText(
                TimeUtils.dateFull(LocalDate.parse(date)) + " · 复盘");
        EventDb db = EventDb.get(this);
        bindDay(this, db.getRecords(date, date), db.dayReview(date));
    }

    static void bindDay(Activity host, List<Event> records, String[] notes) {
        StudyStats stats = new StudyStats();
        long now = System.currentTimeMillis();
        LinearLayout list = host.findViewById(R.id.dayRecords);
        list.removeAllViews();
        for (Event event : records) {
            stats.add(event, now);
            View row = host.getLayoutInflater().inflate(R.layout.item_day_record, list, false);
            TextView title = row.findViewById(R.id.tvRecordTitle);
            title.setText(event.title);
            if (StudyStats.failed(event)) {
                title.setTextColor(host.getColor(R.color.red_dark));
            }
            ((TextView) row.findViewById(R.id.tvRecordDetail)).setText(describe(event, now));
            list.addView(row);
        }
        CalendarUi.bindSummary(host.findViewById(R.id.summaryCard), stats);
        String detail = "晚开始 " + TimeUtils.minutesText(stats.lateMinutes)
                + "   ·   休息 " + TimeUtils.minutesText(stats.breakMinutes)
                + "\n被打断 " + stats.interruptions + " 项";
        if (stats.interruptMs > 0) detail += "   ·   打断计时 " + TimeUtils.durationText(stats.interruptMs);
        if (notes != null) {
            detail += "\n已确认当日复盘";
            if (!notes[0].isEmpty()) detail += "\n主要影响  " + notes[0];
            if (!notes[1].isEmpty()) detail += "\n明日调整  " + notes[1];
        }
        ((TextView) host.findViewById(R.id.tvDayDetails)).setText(detail);
        ((TextView) host.findViewById(R.id.tvDayRecords)).setText(records.isEmpty()
                ? "当天没有日程记录" : "当天记录  " + records.size());
    }

    private static String describe(Event e, long now) {
        StringBuilder text = new StringBuilder();
        if (e.planKind.isEmpty()) {
            text.append("旧版记录 ").append(TimeUtils.rangeText(e)).append(" · 原计划未知");
        } else if (Event.KIND_QUICK.equals(e.planKind)) {
            text.append("随时开始 · 无固定计划");
        } else {
            text.append("原计划 ");
            if (!e.planTitle.equals(e.title)) text.append(e.planTitle).append("  ");
            if (!e.planDate.equals(e.date)) text.append(e.planDate).append(" ");
            text.append(TimeUtils.timeText(e.planStartAt));
            if (Event.KIND_RANGE.equals(e.planKind)) {
                text.append(" – ").append(TimeUtils.timeText(e.planEndAt))
                        .append(" · ").append(TimeUtils.minutesText(StudyStats.originalMinutes(e)));
            }
        }
        if (e.bad) text.append("\n几乎没完成");
        else if (StudyStats.failed(e)) text.append("\n未完成");
        else if (e.wasBad) text.append("\n曾记为未完成");
        if (StudyStats.isStudy(e)) {
            if (e.studyStartedAt > 0) {
                text.append("\n实际开始 ").append(TimeUtils.timeText(e.studyStartedAt));
                if (e.completed) text.append(" · 结束 ").append(TimeUtils.timeText(e.endAt));
                if (e.breakSeconds > 0) {
                    text.append(" · 休息 ").append(TimeUtils.breakMinutes(e, now)).append(" 分钟");
                }
            }
            if (StudyStats.needsReview(e)) {
                text.append("\n待填写认真学习时间");
            } else if (e.completed && e.reviewed) {
                text.append("\n认真学习 ").append(TimeUtils.minutesText(e.actualStudyMinutes));
                if (e.studyStartedAt > 0 || e.timerAccumulatedMs > 0) {
                    text.append(" · 净计时 ").append(TimeUtils.minutesText(TimeUtils.reviewLimit(e, now)));
                }
            } else if (e.studyStartedAt == 0 && (e.completed || e.endAt <= now)
                    && (e.movedTo == 0 || e.movedAt >= e.startAt)) {
                text.append("\n未确认开始");
            }
        } else if (e.completed) {
            text.append("\n已完成");
            if (e.actualDoingMinutes > 0) text.append(" · 用时 ").append(TimeUtils.minutesText(e.actualDoingMinutes));
        }
        if (e.checkYes + e.checkNo > 0) {
            text.append("\n抽查 ").append(e.checkYes + e.checkNo).append(" 次 · 走神 ")
                    .append(e.checkNo).append(" 次");
        }
        if (e.interrupted) {
            text.append(e.interruptResolved ? "\n打断已处理" : "\n打断待处理");
            if ("special".equals(e.interruptKind)) text.append(" · 特殊事件");
            if ("switch".equals(e.interruptKind)) text.append(" · 换任务");
        }
        if (e.movedTo > 0) {
            text.append("\n已改期");
            if (e.nextDate != null) text.append("至 ").append(e.nextDate).append(" ")
                    .append(TimeUtils.timeText(e.nextStartAt));
        }
        return text.toString();
    }
}
