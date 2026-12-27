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

/** 学习随机抽查的后台强制唤起：锁屏/切到后台也会反复拉起抽查页。 */
public class CheckinService extends Service {
    public static final String ACTION_START = "com.luohaowen.dayflow.action.CHECKIN_FORCE_START";
    public static final String ACTION_STOP = "com.luohaowen.dayflow.action.CHECKIN_FORCE_STOP";
    public static final String EXTRA_EVENT_ID = "event_id";
    public static final String EXTRA_SLOT = "slot";
    public static final String EXTRA_NOTIF_ID = "notif_id";
    private static final int NOTIFICATION_ID = 990031;
    private static final int FSI_NOTIFICATION_ID = 990032;
    public static volatile boolean RUNNING = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wakeLock;
    private long eventId = -1L;
    private int slot = 1;
    private int notifId;
    private long lastRelaunchElapsed;
    private boolean fsiPosted;

    private final Runnable relaunchTicker = new Runnable() {
        @Override
        public void run() {
            if (!RUNNING) {
                return;
            }
            Event event = EventDb.get(getApplicationContext()).getById(eventId);
            if (event == null || event.completed || event.studyStartedAt <= 0) {
                stopEverything();
                return;
            }
            if (CheckinActivity.isVisible && CheckinActivity.visibleEventId == eventId) {
                cancelFsi();
            } else {
                if (!fsiPosted) {
                    postFsi(event);
                }
                long now = SystemClock.elapsedRealtime();
                if (now - lastRelaunchElapsed > 1500L) {
                    lastRelaunchElapsed = now;
                    launchCheckin(event);
                }
            }
            handler.postDelayed(this, 800L);
        }
    };

    public static void startForce(Context context, long eventId, int slot, int notifId) {
        Intent intent = new Intent(context, CheckinService.class);
        intent.setAction(ACTION_START);
        intent.putExtra(EXTRA_EVENT_ID, eventId)
                .putExtra(EXTRA_SLOT, slot)
                .putExtra(EXTRA_NOTIF_ID, notifId);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, CheckinService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dayflow:checkin");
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
        slot = intent != null ? intent.getIntExtra(EXTRA_SLOT, 1) : 1;
        notifId = intent != null ? intent.getIntExtra(EXTRA_NOTIF_ID, 0) : 0;
        Event event = EventDb.get(this).getById(eventId);
        if (event == null || event.completed || event.studyStartedAt <= 0) {
            DayFlowApp.ensureChannels(this);
            startForegroundCompat(buildEmptyNotification());
            stopEverything();
            return START_NOT_STICKY;
        }
        RUNNING = true;
        DayFlowApp.ensureChannels(this);
        startForegroundCompat(buildForegroundNotification(event));
        if (!CheckinActivity.isVisible && !fsiPosted) {
            postFsi(event);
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

    private Notification buildEmptyNotification() {
        return new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_SERVICE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("学习抽查已结束")
                .setContentText("已自动关闭")
                .build();
    }

    private Notification buildForegroundNotification(Event event) {
        PendingIntent pending = pendingIntent(this, event);
        return new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_SERVICE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("学习抽查进行中")
                .setContentText("回答「刚才在认真学习吗」后才会结束")
                .setColor(getColor(R.color.primary_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .addAction(0, "现在回答", pending)
                .build();
    }

    private void postFsi(Event event) {
        PendingIntent pending = pendingIntent(this, event);
        Notification notification = new Notification.Builder(this, DayFlowApp.CHANNEL_FORCE_REVIEW)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("抽查：你刚才在认真学习吗？")
                .setContentText(event.title + " · 现在回答")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "「" + event.title + "」随机抽查：\n你刚才在认真学习吗？"))
                .setColor(getColor(R.color.primary_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .addAction(0, "现在回答", pending)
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

    private PendingIntent pendingIntent(Context context, Event event) {
        Intent intent = checkinIntent(context, event, notifId, slot);
        return PendingIntent.getActivity(
                context,
                (int) ((event.id * 40L + 31L + slot) & 0x7FFFFFFFL),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static Intent checkinIntent(Context context, Event event, int notifId, int slot) {
        return new Intent(context, CheckinActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(CheckinActivity.EXTRA_EVENT_ID, event.id)
                .putExtra(CheckinActivity.EXTRA_SLOT, slot)
                .putExtra(CheckinActivity.EXTRA_NOTIF_ID, notifId);
    }

    private void launchCheckin(Event event) {
        try {
            startActivity(checkinIntent(this, event, notifId, slot));
        } catch (Exception ignored) {
        }
    }

    private void stopEverything() {
        RUNNING = false;
        fsiPosted = false;
        handler.removeCallbacks(relaunchTicker);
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
