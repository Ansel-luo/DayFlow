package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

public class StudyTimerActivity extends Activity {
    public static final String EXTRA_EVENT_ID = "event_id";
    private EventDb db;
    private long eventId = -1L;
    private Event event;
    private TextView tvStudyTimer;
    private TextView tvState;
    private TextView tvTaskTime;
    private TextView btnPause;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refreshTimer();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_study_timer);
        db = EventDb.get(this);
        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        if (!event.timerActive && !event.completed) {
            db.startStudyTimer(eventId, System.currentTimeMillis());
            event = db.getById(eventId);
        }
        ((TextView) findViewById(R.id.tvTimerTaskTitle)).setText(event.title);
        findViewById(R.id.btnTimerBack).setOnClickListener(v -> finish());
        tvTaskTime = findViewById(R.id.tvTimerTaskTime);
        tvStudyTimer = findViewById(R.id.tvStudyTimer);
        tvState = findViewById(R.id.tvStudyTimerState);
        btnPause = findViewById(R.id.btnTimerPause);
        btnPause.setOnClickListener(v -> togglePause());
        findViewById(R.id.btnTimerEnd).setOnClickListener(v -> endTimer());
        boolean study = Event.TYPE_STUDY.equals(event.taskType);
        boolean quick = Event.KIND_QUICK.equals(event.kind);
        ((TextView) findViewById(R.id.tvTimerHeading)).setText(
                quick ? "随时任务" : (study ? "学习计时" : "任务计时"));
        ((TextView) findViewById(R.id.btnTimerEnd)).setText(
                quick ? "结束并加入日程" : (study ? "提前结束并记录学习" : "提前结束并记录用时"));
        ((TextView) findViewById(R.id.tvTimerHelp)).setText(quick
                ? "现在只是计时，还没有加入日程安排；结束并记录后才会出现在今天的日程。按返回键只离开页面，计时继续，可从通知或首页的「正在计时」回来。"
                : "计时页只负责计时和记录；延后、休息、手动结束请回到卡片中间的「认真学习」页面。");
        refreshTimer();
    }

    private void configureWindow() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.setStatusBarColor(getColor(R.color.bg));
        window.setNavigationBarColor(getColor(R.color.bg));
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private void refreshTimer() {
        event = db.getById(eventId);
        if (event == null) {
            finish();
            return;
        }
        if (tvStudyTimer == null) {
            return;
        }
        if (event.completed) {
            cancelQuickNotification();
            finish();
            return;
        }
        if (tvTaskTime != null) {
            if (Event.KIND_QUICK.equals(event.kind)) {
                tvTaskTime.setText("开始 " + TimeUtils.timeText(event.startAt));
            } else {
                tvTaskTime.setText(TimeUtils.rangeText(event));
            }
        }
        tvStudyTimer.setText(TimeUtils.mmss(
                TimeUtils.timerElapsedMs(event, System.currentTimeMillis()) / 1000L));
        boolean running = event.timerStartedAt > 0;
        tvState.setText(running ? "计时中" : "计时已暂停");
        btnPause.setText(running ? "暂停计时" : "继续计时");
    }

    private void togglePause() {
        long now = System.currentTimeMillis();
        event = db.getById(eventId);
        if (event == null || event.completed) {
            return;
        }
        if (event.timerStartedAt > 0) {
            db.pauseStudyTimer(eventId, now);
        } else {
            db.resumeStudyTimer(eventId, now);
        }
        refreshTimer();
    }

    private void endTimer() {
        final long now = System.currentTimeMillis();
        event = db.getById(eventId);
        if (event == null) {
            return;
        }
        final boolean study = Event.TYPE_STUDY.equals(event.taskType);
        final boolean quick = Event.KIND_QUICK.equals(event.kind);
        long elapsedTotal = TimeUtils.timerElapsedMs(event, now);
        int minutes = elapsedTotal > 0 ? (int) Math.ceil(elapsedTotal / 60_000.0) : 0;
        long elapsedSeconds = TimeUtils.timerElapsedMs(event, now) / 1000L;
        new AlertDialog.Builder(this)
                .setTitle(quick ? "结束随时任务？" : (study ? "提前结束学习？" : "结束任务？"))
                .setMessage(quick
                        ? "本次已计时 " + TimeUtils.mmss(elapsedSeconds)
                        + "，将记录为 " + minutes + " 分钟。\n结束后才会加入今天的日程安排。"
                        : "本次已计时 " + TimeUtils.mmss(elapsedSeconds)
                        + "，将记录为 " + minutes + " 分钟。\n"
                        + "日程的结束时间会改成现在，原来的结束闹钟会取消。")
                .setPositiveButton(quick ? "结束并加入日程" : "结束并记录",
                        (dialog, which) -> finishEarly(now))
                .setNegativeButton("继续", (dialog, which) -> refreshTimer())
                .show();
    }

    private void finishEarly(long now) {
        event = db.getById(eventId);
        if (event == null) {
            return;
        }
        if (Event.TYPE_STUDY.equals(event.taskType)) {
            db.stopBreak(eventId, now);
        }
        boolean quick = Event.KIND_QUICK.equals(event.kind);
        int minutes = db.finishTimedEarly(eventId, now);
        ReminderScheduler.cancelAll(this, eventId);
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(ReminderReceiver.notificationId(eventId, 1));
            manager.cancel(ReminderReceiver.notificationId(eventId, 2));
            manager.cancel(ReminderReceiver.notificationId(eventId, 8));
        }
        Toast.makeText(this, quick
                ? "已结束并记录 " + TimeUtils.minutesText(minutes) + "，已加入今天的日程安排"
                : "已提前结束，记录 " + TimeUtils.minutesText(minutes)
                + "，日程结束时间已改为现在", Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTimer();
        if (!isFinishing()) {
            updateQuickNotification();
        }
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000L);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    private void updateQuickNotification() {
        Event latest = db.getById(eventId);
        if (latest == null || !latest.timerActive || latest.completed) {
            cancelQuickNotification();
            return;
        }
        boolean quick = Event.KIND_QUICK.equals(latest.kind);
        boolean study = Event.TYPE_STUDY.equals(latest.taskType);
        DayFlowApp.ensureChannels(this);
        Intent open = new Intent(this, StudyTimerActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_EVENT_ID, eventId);
        PendingIntent pending = PendingIntent.getActivity(
                this, (int) ((eventId * 20L + 18L) & 0x7FFFFFFFL), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(this, DayFlowApp.CHANNEL_TIMER)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle((quick ? "随时任务计时中 · "
                        : (study ? "学习计时中 · " : "任务计时中 · ")) + latest.title)
                .setContentText(quick
                        ? "点击返回计时页；结束并记录后才加入日程"
                        : (study ? "点击返回计时页；结束并记录实际学习时间"
                        : "点击返回计时页；结束并记录实际用时"))
                .setColor(getColor(R.color.primary))
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .build();
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(ReminderReceiver.notificationId(eventId, 8), notification);
        }
    }

    private void cancelQuickNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(ReminderReceiver.notificationId(eventId, 8));
        }
    }

    @Override
    public void onBackPressed() {
        Toast.makeText(this, "计时会在后台继续，提前结束请点「提前结束并记录」。",
                Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_UP
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
