package com.luohaowen.dayflow;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.TextView;

/** 只显示响铃时间和任务，锁屏上不提供编辑日程的入口。 */
public class PointAlarmActivity extends Activity {
    private int notificationId;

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
        findViewById(R.id.btnDismissAlarm).setOnClickListener(v -> dismiss());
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
        if (event == null || event.completed != (end || Event.KIND_POINT.equals(event.kind))) {
            finish();
            return;
        }
        ((TextView) findViewById(R.id.tvAlarmKind)).setText(end ? "结束闹钟"
                : Event.KIND_POINT.equals(event.kind) ? "定时闹钟" : "开始闹钟");
        ((TextView) findViewById(R.id.tvAlarmTime)).setText(TimeUtils.timeText(end ? event.endAt : event.startAt));
        ((TextView) findViewById(R.id.tvAlarmTitle)).setText(event.title);
    }

    private void dismiss() {
        getSystemService(NotificationManager.class).cancel(notificationId);
        finish();
    }

    @Override
    public void onBackPressed() {
        dismiss();
    }
}
