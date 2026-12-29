package com.luohaowen.dayflow;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

/** 只锁定用户启用的一分钟定时闹钟。离开界面或重建进程不重新计满一分钟。 */
public class PointAlarmService extends Service {
    static final String EXTRA_UNTIL = "alarm_until_elapsed";
    private static final String EXTRA_VOLUME = "alarm_previous_volume";
    private static final int NOTIFICATION_ID = 990031;
    private static int previousVolume = -1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AlarmTone tone;
    private PowerManager.WakeLock lock;
    private long until;

    static Intent start(Context context, Event event) {
        long until = SystemClock.elapsedRealtime() + 60_000L;
        AudioManager audio = context.getSystemService(AudioManager.class);
        int volume = previousVolume >= 0 ? previousVolume : audio.getStreamVolume(AudioManager.STREAM_ALARM);
        context.startForegroundService(new Intent(context, PointAlarmService.class)
                .putExtra(ReminderReceiver.EXTRA_EVENT_ID, event.id)
                .putExtra(EXTRA_UNTIL, until).putExtra(EXTRA_VOLUME, volume));
        return PointAlarmActivity.intent(context, event, false).putExtra(EXTRA_UNTIL, until);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        long id = intent == null ? -1L : intent.getLongExtra(ReminderReceiver.EXTRA_EVENT_ID, -1L);
        Event event = EventDb.get(this).getById(id);
        if (intent != null && previousVolume < 0) previousVolume = intent.getIntExtra(EXTRA_VOLUME, -1);
        long deadline = intent == null ? 0L : intent.getLongExtra(EXTRA_UNTIL, 0L);
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (event == null || remaining <= 0 || remaining > 60_000L) {
            if (until <= SystemClock.elapsedRealtime()) stopSelf();
            return START_NOT_STICKY;
        }
        // 重叠响铃共用音轨，最后一个闹钟到期时才复原最初的音量。
        if (deadline <= until) return START_REDELIVER_INTENT;
        until = deadline;
        Intent open = PointAlarmActivity.intent(this, event, false).putExtra(EXTRA_UNTIL, until);
        PendingIntent pending = PendingIntent.getActivity(this, NOTIFICATION_ID, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = new Notification.Builder(this, DayFlowApp.CHANNEL_LOCKED)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("定时闹钟 · " + event.title)
                .setContentText("最大音量响铃中，倒计时结束后自动停止")
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setWhen(System.currentTimeMillis() + remaining)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        startForeground(NOTIFICATION_ID, builder.build());
        if (lock == null) {
            lock = getSystemService(PowerManager.class).newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK, "dayflow:pointalarm");
            lock.setReferenceCounted(false);
        }
        lock.acquire(remaining + 1000L);
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::stopSelf, Math.max(1L, until - SystemClock.elapsedRealtime()));
        if (tone == null) tone = new AlarmTone(this);
        tone.start(null, true);
        return START_REDELIVER_INTENT;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (tone != null) tone.stop();
        if (lock != null && lock.isHeld()) lock.release();
        if (previousVolume >= 0) {
            try {
                getSystemService(AudioManager.class).setStreamVolume(AudioManager.STREAM_ALARM, previousVolume, 0);
            } catch (SecurityException ignored) {
                // 系统音量策略可能在响铃期间发生变化。
            }
            previousVolume = -1;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
