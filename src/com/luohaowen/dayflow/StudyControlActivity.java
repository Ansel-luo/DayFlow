package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 主界面日程卡片中间点进来的“认真学习”控制页。
 * 负责延后、手动结束、休息，以及跳转到纯计时页 / 认真学习复盘页。
 */
public class StudyControlActivity extends Activity {
    public static final String EXTRA_EVENT_ID = "event_id";

    private EventDb db;
    private long eventId = -1L;
    private Event event;
    private TextView tvTaskTitle;
    private TextView tvTaskTime;
    private TextView tvState;
    private TextView tvBreakInfo;
    private TextView btnBreak;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_study_control);
        db = EventDb.get(this);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        tvTaskTitle = findViewById(R.id.tvControlTaskTitle);
        tvTaskTime = findViewById(R.id.tvControlTaskTime);
        tvState = findViewById(R.id.tvControlState);
        tvBreakInfo = findViewById(R.id.tvControlBreakInfo);
        btnBreak = findViewById(R.id.btnControlBreak);

        findViewById(R.id.btnControlBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnControlPostpone).setOnClickListener(v -> postponeFiveMinutes());
        findViewById(R.id.btnControlEnd).setOnClickListener(v -> confirmManualEnd());
        btnBreak.setOnClickListener(v -> toggleBreak());
        refresh();
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void refresh() {
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        if (event.completed) {
            finish();
            return;
        }
        long now = System.currentTimeMillis();
        tvTaskTitle.setText(event.title);
        tvTaskTime.setText(TimeUtils.rangeText(event));
        boolean running = event.timerStartedAt > 0;
        long elapsed = TimeUtils.timerElapsedMs(event, now) / 1000L;
        tvState.setText((running ? "计时中" : "计时已暂停") + " · 已计时 " + TimeUtils.mmss(elapsed));
        int breakMin = TimeUtils.breakMinutes(event, now);
        int effective = TimeUtils.effectivePlannedStudyMinutes(event, now);
        tvBreakInfo.setText("已休息 " + TimeUtils.minutesText(breakMin)
                + " · 认真学习上限 " + TimeUtils.minutesText(effective));
        if (event.breakStartedAt > 0) {
            long rest = Math.max(0L, Math.min(now, event.endAt) - event.breakStartedAt) / 1000L;
            btnBreak.setText("结束休息 " + TimeUtils.mmss(rest));
        } else {
            btnBreak.setText("开始休息");
        }
    }

    private void postponeFiveMinutes() {
        Event updated = db.postponeTimedEnd(eventId, 5 * 60_000L);
        if (updated == null) {
            return;
        }
        ReminderScheduler.prepareCheckTimes(updated);
        db.update(updated);
        ReminderScheduler.scheduleEvent(this, updated);
        Toast.makeText(this, "已延后 5 分钟，结束闹钟同步后移", Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void toggleBreak() {
        long now = System.currentTimeMillis();
        event = db.getById(eventId);
        if (event == null) {
            return;
        }
        if (event.breakStartedAt > 0) {
            db.stopBreak(eventId, now);
            Toast.makeText(this, "休息已结束，认真学习上限已更新", Toast.LENGTH_SHORT).show();
        } else {
            db.stopAllBreaks(now);
            db.startBreak(eventId, now);
            Toast.makeText(this, "休息计时开始", Toast.LENGTH_SHORT).show();
        }
        refresh();
    }

    private void confirmManualEnd() {
        final long now = System.currentTimeMillis();
        event = db.getById(eventId);
        if (event == null) {
            return;
        }
        long elapsed = TimeUtils.timerElapsedMs(event, now) / 1000L;
        new AlertDialog.Builder(this)
                .setTitle("手动结束这个学习任务？")
                .setMessage("本次已计时 " + TimeUtils.mmss(elapsed)
                        + "。结束后会记录实际学习时间，并更新日程的结束时间。")
                .setPositiveButton("结束并记录", (dialog, which) -> manualEnd(now))
                .setNegativeButton("继续", null)
                .show();
    }

    private void manualEnd(long now) {
        if (event == null) {
            return;
        }
        db.stopBreak(eventId, now);
        db.finishTimedEarly(eventId, now);
        ReminderScheduler.cancelAll(this, eventId);
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(ReminderReceiver.notificationId(eventId, 1));
            manager.cancel(ReminderReceiver.notificationId(eventId, 2));
            manager.cancel(ReminderReceiver.notificationId(eventId, 8));
        }
        Toast.makeText(this, "已手动结束并记录实际学习时间", Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000L);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        finish();
    }
}
