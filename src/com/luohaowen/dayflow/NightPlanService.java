package com.luohaowen.dayflow;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

public class NightPlanService extends Service {
    public static final String ACTION_START = "com.luohaowen.dayflow.action.NIGHT_PLAN_START";
    public static final String ACTION_STOP = "com.luohaowen.dayflow.action.NIGHT_PLAN_STOP";
    private static final int NOTIFICATION_ID = 990011;
    private static final int FSI_NOTIFICATION_ID = 990012;
    public static volatile boolean RUNNING = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AlarmTone tone;
    private PowerManager.WakeLock wakeLock;
    private long lastRelaunchElapsed;
    private boolean fsiPosted;

    private final Runnable relaunchTicker = new Runnable() {
        @Override
        public void run() {
            if (!RUNNING) {
                return;
            }
            if (NightPlanActivity.isVisible) {
                cancelFsi();
            } else {
                if (!fsiPosted) {
                    postFsi();
                }
                long now = SystemClock.elapsedRealtime();
                if (now - lastRelaunchElapsed > 1500L) {
                    lastRelaunchElapsed = now;
                    launchPlan();
                }
            }
            handler.postDelayed(this, 800L);
        }
    };

    public static void startForce(Context context) {
        Intent intent = new Intent(context, NightPlanService.class);
        intent.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, NightPlanService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        tone = new AlarmTone(this);
        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dayflow:nightplan");
            wakeLock.acquire();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopEverything();
            return START_NOT_STICKY;
        }
        RUNNING = true;
        DayFlowApp.ensureChannels(this);
        startForegroundCompat(buildForegroundNotification());
        if (!NightPlanActivity.isVisible && !fsiPosted) {
            postFsi();
        }
        if (tone == null) {
            tone = new AlarmTone(this);
        }
        tone.start(null);
        handler.removeCallbacks(relaunchTicker);
        handler.postDelayed(relaunchTicker, 800L);
        return START_STICKY;
    }

    private void startForegroundCompat(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildForegroundNotification() {
        PendingIntent pending = planPendingIntent();
        return new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_SERVICE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("夜间计划进行中")
                .setContentText("完成明天计划后才会停止闹钟")
                .setColor(getColor(R.color.red_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .addAction(0, "去安排", pending)
                .build();
    }

    private void postFsi() {
        PendingIntent pending = planPendingIntent();
        Notification notification = new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_REVIEW)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("晚上好，该安排明天的计划了")
                .setContentText("完成明天计划后闹钟才会停止")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "现在是夜间强制规划时间。请先处理被打断的任务，再完成明天的计划；完成后闹钟才会停止。"))
                .setColor(getColor(R.color.red_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .addAction(0, "去安排", pending)
                .build();
        NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(FSI_NOTIFICATION_ID, notification);
            fsiPosted = true;
        }
    }

    private void cancelFsi() {
        if (fsiPosted) {
            NotificationManager manager =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.cancel(FSI_NOTIFICATION_ID);
            }
            fsiPosted = false;
        }
    }

    private PendingIntent planPendingIntent() {
        Intent intent = new Intent(this, NightPlanActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        return PendingIntent.getActivity(this, 815002, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void launchPlan() {
        try {
            startActivity(new Intent(this, NightPlanActivity.class)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
                            | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } catch (Exception ignored) {
        }
    }

    private void stopEverything() {
        RUNNING = false;
        fsiPosted = false;
        handler.removeCallbacks(relaunchTicker);
        if (tone != null) {
            tone.stop();
        }
        NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
            manager.cancel(FSI_NOTIFICATION_ID);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        RUNNING = false;
        fsiPosted = false;
        handler.removeCallbacks(relaunchTicker);
        if (tone != null) {
            tone.stop();
        }
        NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
            manager.cancel(FSI_NOTIFICATION_ID);
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
