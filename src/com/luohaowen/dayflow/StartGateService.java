package com.luohaowen.dayflow;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

public class StartGateService extends Service {
    private static volatile long activeId = -1L;
    private static StartGateService active;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AlarmTone tone;
    private PowerManager.WakeLock wakeLock;

    static boolean running(long id) {
        return activeId == id && active != null;
    }

    static void startForce(Context context, long eventId) {
        context.startForegroundService(new Intent(context, StartGateService.class)
                .putExtra(StartGateActivity.EXTRA_EVENT_ID, eventId));
    }

    static void stop(Context context, long id) {
        if (running(id)) context.stopService(new Intent(context, StartGateService.class));
        context.getSystemService(NotificationManager.class).cancel(ReminderReceiver.notificationId(id, 1));
    }

    static void setSoundEnabled(long id, boolean enabled) {
        if (running(id)) active.sound(enabled);
    }

    private void sound(boolean enabled) {
        if (enabled) tone.start(null);
        else tone.stop();
    }

    // 已经看到确认页时收起系统横幅，免得它遮住返回和「任务还没开始」。
    static void gateVisible(Event event) {
        if (!running(event.id)) return;
        int id = ReminderReceiver.notificationId(event.id, 1);
        PendingIntent pending = PendingIntent.getActivity(active, id, StartGateActivity.alarm(active, event.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        active.startForeground(ReminderReceiver.notificationId(event.id, 9),
                new Notification.Builder(active, DayFlowApp.CHANNEL_FORCE_SERVICE)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle(event.title)
                        .setContentText("等待确认开始 · 尚未计时")
                        .setOngoing(true)
                        .setContentIntent(pending).build());
        active.getSystemService(NotificationManager.class).cancel(id);
    }

    static Notification notification(Context context, Event event) {
        int id = ReminderReceiver.notificationId(event.id, 1);
        PendingIntent pending = PendingIntent.getActivity(context, id, StartGateActivity.alarm(context, event.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_GATE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("确认开始 · " + event.title)
                .setContentText(TimeUtils.rangeText(event) + "  点击确认开始或暂不开始")
                .setColor(context.getColor(R.color.primary_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .addAction(0, "去确认", pending);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return builder.build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        long id = intent == null ? -1L : intent.getLongExtra(StartGateActivity.EXTRA_EVENT_ID, -1L);
        Event event = EventDb.get(this).getById(id);
        long now = System.currentTimeMillis();
        if (!StartGateActivity.canConfirm(event, now, false)) {
            if (active == null || running(id)) stopSelf(startId);
            return START_NOT_STICKY;
        }
        DayFlowApp.ensureChannels(this);
        if (activeId > 0 && activeId != id) stopForeground(STOP_FOREGROUND_REMOVE);
        active = this;
        activeId = id;
        if (StartGateActivity.visibleId == id) gateVisible(event);
        else startForeground(ReminderReceiver.notificationId(id, 1), notification(this, event));
        if (tone == null) tone = new AlarmTone(this);
        sound(event.remind);
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dayflow:startgate");
            wakeLock.setReferenceCounted(false);
        }
        long remaining = Math.max(1L, event.endAt - now);
        wakeLock.acquire(remaining);
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(() -> stopSelf(startId), remaining);
        return START_REDELIVER_INTENT;
    }

    @Override
    public void onDestroy() {
        active = null;
        activeId = -1L;
        handler.removeCallbacksAndMessages(null);
        if (tone != null) tone.stop();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
