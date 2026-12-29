package com.luohaowen.dayflow;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

public class AlarmSoundService extends Service {
    public static final String ACTION_START = "com.luohaowen.dayflow.action.ALARM_START";
    public static final String ACTION_STOP = "com.luohaowen.dayflow.action.ALARM_STOP";
    public static final String EXTRA_EVENT_ID = "event_id";
    private static final String PREFS = "dayflow_prefs";
    private static final String PREF_PENDING_EVENT = "force_event_id";
    private static final int NOTIFICATION_ID = 990001;
    public static final int FSI_NOTIFICATION_ID = 990002;

    public static volatile boolean RUNNING = false;
    public static volatile long ACTIVE_EVENT_ID = -1L;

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
            Event event = EventDb.get(getApplicationContext()).getById(eventId);
            if (event == null || event.reviewed) {
                stopEverything();
                return;
            }
            if (ReviewActivity.isVisible) {
                cancelFsiNotification();
            } else {
                if (!fsiPosted) {
                    postFsiNotification(event);
                }
                long now = SystemClock.elapsedRealtime();
                if (now - lastRelaunchElapsed > 1500L) {
                    lastRelaunchElapsed = now;
                    launchReview(eventId);
                }
            }
            handler.postDelayed(this, 800L);
        }
    };

    public static void startForce(Context context, long eventId) {
        Intent intent = new Intent(context, AlarmSoundService.class);
        intent.setAction(ACTION_START);
        intent.putExtra(EXTRA_EVENT_ID, eventId);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, AlarmSoundService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        tone = new AlarmTone(this);
        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dayflow:alarm");
            wakeLock.acquire();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopEverything();
            return START_NOT_STICKY;
        }

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (intent == null) {
            eventId = prefs.getLong(PREF_PENDING_EVENT, -1L);
            if (eventId < 0) {
                stopSelf();
                return START_NOT_STICKY;
            }
        } else {
            eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L);
            if (eventId < 0) {
                stopEverything();
                return START_NOT_STICKY;
            }
            prefs.edit().putLong(PREF_PENDING_EVENT, eventId).apply();
        }

        final Event event = EventDb.get(this).getById(eventId);
        if (event == null || event.reviewed) {
            stopEverything();
            return START_NOT_STICKY;
        }

        boolean sameEvent = RUNNING && ACTIVE_EVENT_ID == eventId;
        RUNNING = true;
        ACTIVE_EVENT_ID = eventId;

        startForegroundCompat(buildForegroundNotification(event));
        if (!ReviewActivity.isVisible && !fsiPosted) {
            postFsiNotification(event);
        }
        if (!sameEvent) {
            if (tone == null) {
                tone = new AlarmTone(this);
            }
            tone.start(event.endSoundUri);
            handler.removeCallbacks(relaunchTicker);
            handler.postDelayed(relaunchTicker, 800L);
        }
        return START_STICKY;
    }

    private void startForegroundCompat(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildForegroundNotification(Event event) {
        DayFlowApp.ensureChannels(this);
        PendingIntent pending = reviewPendingIntent(this, event.id);
        return new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_SERVICE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("结束复盘进行中 · " + event.title)
                .setContentText("填写认真学习时间后才会停止响铃")
                .setColor(getColor(R.color.red_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .addAction(0, "去填写", pending)
                .build();
    }

    private void postFsiNotification(Event event) {
        DayFlowApp.ensureChannels(this);
        PendingIntent pending = reviewPendingIntent(this, event.id);
        String title = "结束闹钟 · " + event.title;
        String text = "填写认真学习时间后才会停止响铃";
        String big = "「" + event.title + "」已经到结束时间。\n"
                + "填写认真学习时间后才会停止响铃；未填完会持续响铃并自动调大音量。";
        Notification notification = new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_REVIEW)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(big))
                .setColor(getColor(R.color.red_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .addAction(0, "去填写", pending)
                .build();
        NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(FSI_NOTIFICATION_ID, notification);
            fsiPosted = true;
        }
    }

    public static void cancelFsiNotification(Context context) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(FSI_NOTIFICATION_ID);
        }
    }

    private PendingIntent reviewPendingIntent(Context context, long id) {
        return PendingIntent.getActivity(
                context,
                (int) ((id * 20L + 9L) & 0x7FFFFFFFL),
                reviewIntent(context, id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static Intent reviewIntent(Context context, long eventId) {
        return new Intent(context, ReviewActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(ReviewActivity.EXTRA_EVENT_ID, eventId)
                .putExtra(ReviewActivity.EXTRA_FORCE, true);
    }

    private void cancelFsiNotification() {
        if (fsiPosted) {
            NotificationManager manager =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.cancel(FSI_NOTIFICATION_ID);
            }
            fsiPosted = false;
        }
    }

    private void launchReview(long id) {
        try {
            startActivity(reviewIntent(this, id));
        } catch (Exception ignored) {
        }
    }

    private void stopEverything() {
        RUNNING = false;
        ACTIVE_EVENT_ID = -1L;
        fsiPosted = false;
        handler.removeCallbacks(relaunchTicker);
        if (tone != null) {
            tone.stop();
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(PREF_PENDING_EVENT).apply();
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
        ACTIVE_EVENT_ID = -1L;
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
