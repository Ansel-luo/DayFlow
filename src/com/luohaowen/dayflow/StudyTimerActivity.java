package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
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
        if (event == null || !event.timerActive || event.completed) {
            finish();
            return;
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
                quick ? "结束并加入日程" : (study ? "结束并填写学习时间" : "提前结束并记录用时"));
        ((TextView) findViewById(R.id.tvTimerHelp)).setText(quick
                ? "现在只是计时，还没有加入日程安排；结束并记录后才会出现在今天的日程。按返回键只离开页面，计时继续，可从通知或首页的「正在计时」回来。"
                : "返回后继续计时。可从通知或日程卡片重新打开，结束时填写认真学习时间。");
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
            if (Event.KIND_QUICK.equals(event.kind) || Event.KIND_POINT.equals(event.kind)) {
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
        showTimerNotification(this, event);
    }

    private void endTimer() {
        final long now = System.currentTimeMillis();
        event = db.getById(eventId);
        if (event == null) {
            return;
        }
        final boolean study = Event.TYPE_STUDY.equals(event.taskType);
        final boolean quick = Event.KIND_QUICK.equals(event.kind);
        long elapsedSeconds = TimeUtils.timerElapsedMs(event, now) / 1000L;
        new AlertDialog.Builder(this)
                .setTitle(quick ? "结束随时任务？" : "结束计时？")
                .setMessage("本次已计时 " + TimeUtils.mmss(elapsedSeconds)
                        + (study ? "，请在下一步填写认真学习时间。" : "，结束后将记录实际用时。"))
                .setPositiveButton(study ? "结束并复盘" : "结束并记录",
                        (dialog, which) -> finishEarly(this, eventId))
                .setNegativeButton("继续", (dialog, which) -> refreshTimer())
                .show();
    }

    static void finishEarly(Activity activity, long eventId) {
        EventDb db = EventDb.get(activity);
        Event event = db.getById(eventId);
        if (event == null || event.completed) {
            activity.finish();
            return;
        }
        long now = System.currentTimeMillis();
        db.stopBreak(eventId, now);
        int minutes = db.finishTimedEarly(eventId, now);
        ReminderScheduler.cancelAll(activity, eventId);
        NotificationManager manager = activity.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(ReminderReceiver.notificationId(eventId, 1));
            manager.cancel(ReminderReceiver.notificationId(eventId, 2));
            manager.cancel(ReminderReceiver.notificationId(eventId, 8));
        }
        if (Event.TYPE_STUDY.equals(event.taskType)) {
            activity.startActivity(new Intent(activity, ReviewActivity.class)
                    .putExtra(ReviewActivity.EXTRA_EVENT_ID, eventId));
        } else {
            Toast.makeText(activity, "已记录 " + TimeUtils.minutesText(minutes), Toast.LENGTH_SHORT).show();
        }
        activity.finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getLongExtra(EXTRA_EVENT_ID, -1L) != eventId) {
            setIntent(intent);
            recreate();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTimer();
        if (!isFinishing()) {
            showTimerNotification(this, event);
        }
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000L);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    static void showTimerNotification(Context context, Event latest) {
        if (latest == null || !latest.timerActive || latest.completed) {
            return;
        }
        long eventId = latest.id;
        boolean range = Event.KIND_RANGE.equals(latest.kind) && Event.TYPE_STUDY.equals(latest.taskType);
        DayFlowApp.ensureChannels(context);
        Intent open = new Intent(context, range ? StudyControlActivity.class : StudyTimerActivity.class)
                .setFlags(range ? Intent.FLAG_ACTIVITY_NEW_TASK
                        : Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_EVENT_ID, eventId);
        PendingIntent pending = PendingIntent.getActivity(
                context, (int) ((eventId * 20L + 18L) & 0x7FFFFFFFL), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, DayFlowApp.CHANNEL_TIMER)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle((latest.timerStartedAt > 0 ? "计时中 · " : "已暂停 · ") + latest.title)
                .setContentText(range ? "点击管理学习、休息或结束" : "点击返回计时页")
                .setColor(context.getColor(R.color.primary))
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .build();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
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
        Toast.makeText(this, "计时会在后台继续，可从通知返回。",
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
