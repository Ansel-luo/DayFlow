package com.luohaowen.dayflow;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;

public class UnfinishedActivity extends Activity {
    private EventDb db;
    private LinearLayout container;
    private TextView tvCount;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_unfinished);
        db = EventDb.get(this);
        container = findViewById(R.id.unfinishedContainer);
        tvCount = findViewById(R.id.tvUnfinishedCount);
        tvEmpty = findViewById(R.id.tvUnfinishedEmpty);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        long now = System.currentTimeMillis();
        db.stopExpiredBreaks(now);
        db.autoCompletePast(now);
        List<Event> events = db.getUnfinishedScheduled(now);
        tvCount.setText(events.size() + " 项");
        container.removeAllViews();
        tvEmpty.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (final Event event : events) {
            SwipeableCard row = (SwipeableCard) inflater.inflate(R.layout.item_unfinished, container, false);
            TextView tvTitle = row.findViewById(R.id.tvUnfinishedRowTitle);
            TextView tvTime = row.findViewById(R.id.tvUnfinishedRowTime);
            TextView tvMeta = row.findViewById(R.id.tvUnfinishedRowMeta);
            TextView tvStatus = row.findViewById(R.id.tvUnfinishedRowStatus);
            View bar = row.findViewById(R.id.unfinishedBar);

            tvTitle.setText(event.title);
            String dateText;
            try {
                dateText = TimeUtils.dateFull(LocalDate.parse(event.date));
            } catch (Exception ex) {
                dateText = event.date;
            }
            tvTime.setText(dateText + " · " + TimeUtils.rangeText(event));

            boolean study = Event.TYPE_STUDY.equals(event.taskType);
            String meta = Event.KIND_POINT.equals(event.kind)
                    ? "定时闹钟" : (study ? "学习任务" : "其他任务");
            if (Event.KIND_RANGE.equals(event.kind)) {
                int minutes = TimeUtils.minutesBetween(event.startAt, event.endAt);
                meta += " · 计划 " + TimeUtils.minutesText(minutes);
            }
            meta += " · 点一下重新安排";
            tvMeta.setText(meta);

            if (event.bad) {
                tvStatus.setText("几乎没完成 · 待重排");
            } else {
                tvStatus.setText("未完成 · 待重排");
            }
            tvStatus.setBackgroundResource(R.drawable.bg_tag_red);
            tvStatus.setTextColor(getColor(R.color.red_dark));

            GradientDrawable accent = new GradientDrawable();
            accent.setShape(GradientDrawable.RECTANGLE);
            accent.setCornerRadius(2f * getResources().getDisplayMetrics().density);
            accent.setColor(event.bad ? getColor(R.color.red) : getColor(R.color.amber));
            bar.setBackground(accent);

            row.setSpringBackOnRight(true);
            row.setOnClickListener(v -> reschedule(event));
            row.setSwipeListener(new SwipeableCard.Listener() {
                @Override
                public void onSwipeLeft() {
                    long now = System.currentTimeMillis();
                    db.stopBreak(event.id, now);
                    db.resolveUnfinished(event.id);
                    Toast.makeText(UnfinishedActivity.this, "已取消未完成标记", Toast.LENGTH_SHORT).show();
                    load();
                }

                @Override
                public void onSwipeRight() {
                    Toast.makeText(UnfinishedActivity.this, "向左滑取消未完成，点一下重新安排", Toast.LENGTH_SHORT).show();
                }
            });
            container.addView(row);
        }
    }

    private void reschedule(Event event) {
        Intent intent = new Intent(this, EditActivity.class);
        intent.putExtra(EditActivity.EXTRA_EVENT_ID, event.id);
        startActivity(intent);
    }
}
