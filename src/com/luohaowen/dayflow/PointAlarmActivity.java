package com.luohaowen.dayflow;

import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.TextView;

/** 只显示响铃时间和任务，锁屏上不提供编辑日程的入口。 */
public class PointAlarmActivity extends ThemedActivity {
    private int notificationId;
    private long until;
    private long timerId;
    private TextView dismissButton;
    private final Runnable tick = this::updateCountdown;

    static Intent intent(android.content.Context context, Event event, boolean end) {
        return new Intent(context, PointAlarmActivity.class)
                .putExtra(ReminderReceiver.EXTRA_EVENT_ID, event.id)
                .putExtra("end", end)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        setContentView(R.layout.activity_point_alarm);
        dismissButton = findViewById(R.id.btnDismissAlarm);
        dismissButton.setOnClickListener(v -> dismiss(true));
        showAlarm(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showAlarm(intent);
    }

    private void showAlarm(Intent intent) {
        long id = intent.getLongExtra(ReminderReceiver.EXTRA_EVENT_ID, -1L);
        boolean end = intent.getBooleanExtra("end", false);
        notificationId = ReminderReceiver.notificationId(id, end ? 5 : 1);
        Event event = EventDb.get(this).getById(id);
        until = intent.getLongExtra(PointAlarmService.EXTRA_UNTIL, 0L);
        timerId = event != null && until > 0 && event.timerActive ? id : -1L;
        if (event == null || event.bad || (timerId <= 0 && event.completed != (end || Event.KIND_POINT.equals(event.kind)))) {
            finish();
            return;
        }
        ((TextView) findViewById(R.id.tvAlarmKind)).setText(timerId > 0 ? "计时已开始" : end ? "结束闹钟"
                : Event.KIND_POINT.equals(event.kind) ? "定时闹钟" : "开始闹钟");
        ((TextView) findViewById(R.id.tvAlarmTime)).setText(TimeUtils.timeText(end ? event.endAt : event.startAt));
        ((TextView) findViewById(R.id.tvAlarmTitle)).setText(event.title);
        updateCountdown();
    }

    private void updateCountdown() {
        dismissButton.removeCallbacks(tick);
        long remaining = until - SystemClock.elapsedRealtime();
        dismissButton.setEnabled(remaining <= 0);
        if (remaining > 0) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            dismissButton.setText("响铃中 · " + (remaining + 999L) / 1000L + " 秒后自动停止");
            dismissButton.postDelayed(tick, (remaining - 1L) % 1000L + 1L);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            dismissButton.setText(timerId > 0 ? "查看计时" : "知道了");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateCountdown();
    }

    @Override
    protected void onPause() {
        dismissButton.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (until > SystemClock.elapsedRealtime() && (key == KeyEvent.KEYCODE_VOLUME_DOWN
                || key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_MUTE)) return true;
        return super.dispatchKeyEvent(event);
    }

    private void dismiss(boolean openTimer) {
        if (until > SystemClock.elapsedRealtime()) return;
        if (openTimer && timerId > 0) startActivity(new Intent(this, StudyTimerActivity.class)
                .putExtra(StudyTimerActivity.EXTRA_EVENT_ID, timerId));
        getSystemService(NotificationManager.class).cancel(notificationId);
        finish();
    }

    @Override
    public void onBackPressed() {
        dismiss(false);
    }
}
