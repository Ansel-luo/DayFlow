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

public class StartGateService extends Service {
    public static final String ACTION_START = "com.luohaowen.dayflow.action.START_GATE_START";
    public static final String ACTION_STOP = "com.luohaowen.dayflow.action.START_GATE_STOP";
    public static final String EXTRA_EVENT_ID = "event_id";
    private static final int NOTIFICATION_ID = 990021;
    private static final int FSI_NOTIFICATION_ID = 990022;
    public static volatile boolean RUNNING = false;
    public static volatile boolean SOUND_ENABLED = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AlarmTone tone;
    private PowerManager.WakeLock wakeLock;
    private long eventId = -1L;
    private long lastRelaunchElapsed;
    private boolean fsiPosted;

    private final Runnable relaunchTicker = new Runnable() {
        @Override
        public void run() {
            if (!RUNNING) {
                return;
            }
            if (SOUND_ENABLED) {
                if (tone == null) {
                    tone = new AlarmTone(getApplicationContext());
                }
                tone.start(null);
            } else if (tone != null) {
                tone.stop();
            }
            if (StartGateActivity.isVisible) {
                cancelFsi();
            } else {
                if (!fsiPosted) {
                    postFsi();
                }
                long now = SystemClock.elapsedRealtime();
                if (now - lastRelaunchElapsed > 1500L) {
                    lastRelaunchElapsed = now;
                    launchGate();
                }
            }
            handler.postDelayed(this, 800L);
        }
    };

    public static void startForce(Context context, long eventId) {
        Intent intent = new Intent(context, StartGateService.class);
        intent.setAction(ACTION_START);
        intent.putExtra(EXTRA_EVENT_ID, eventId);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, StartGateService.class));
    }

    public static void setSoundEnabled(boolean enabled) {
        SOUND_ENABLED = enabled;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        tone = new AlarmTone(this);
        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dayflow:startgate");
            wakeLock.acquire();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopEverything();
            return START_NOT_STICKY;
        }
        eventId = intent != null ? intent.getLongExtra(EXTRA_EVENT_ID, -1L) : -1L;
        if (eventId < 0) {
            stopEverything();
            return START_NOT_STICKY;
        }
        RUNNING = true;
        DayFlowApp.ensureChannels(this);
        startForegroundCompat(buildForegroundNotification());
        if (!StartGateActivity.isVisible && !fsiPosted) {
            postFsi();
        }
        if (SOUND_ENABLED) {
            if (tone == null) {
                tone = new AlarmTone(this);
            }
            tone.start(null);
        }
        handler.removeCallbacks(relaunchTicker);
        handler.postDelayed(relaunchTicker, 800L);
        return START_STICKY;
    }

    private void startForegroundCompat(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildForegroundNotification() {
        PendingIntent pending = gatePendingIntent();
        return new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_SERVICE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("开始确认进行中")
                .setContentText("答对题目并确认开始后才会结束")
                .setColor(getColor(R.color.primary_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .addAction(0, "去确认", pending)
                .build();
    }

    private void postFsi() {
        PendingIntent pending = gatePendingIntent();
        Notification notification = new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_REVIEW)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("学习任务要开始了")
                .setContentText("答对数学题并确认开始")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "学习任务到开始时间了。完成数学题并点击确认开始后才会结束。"))
                .setColor(getColor(R.color.primary_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .addAction(0, "去确认", pending)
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

    private PendingIntent gatePendingIntent() {
        Intent intent = new Intent(this, StartGateActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(StartGateActivity.EXTRA_EVENT_ID, eventId);
        return PendingIntent.getActivity(this, 816002, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void launchGate() {
        try {
            startActivity(new Intent(this, StartGateActivity.class)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
                            | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra(StartGateActivity.EXTRA_EVENT_ID, eventId));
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
