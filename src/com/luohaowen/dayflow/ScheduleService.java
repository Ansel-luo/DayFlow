package com.luohaowen.dayflow;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

/** 可选的前台日程状态。实际闹钟由 AlarmManager 持有，不依赖这个进程存活。 */
public class ScheduleService extends Service {
    private static final String KEY = "show_schedule_status";
    private static final String STOP = "com.luohaowen.dayflow.STOP_SCHEDULE_STATUS";
    private static final int ID = 990041;
    private static ScheduleService running;

    static boolean enabled(Context context) {
        return context.getSharedPreferences("dayflow_prefs", MODE_PRIVATE).getBoolean(KEY, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("dayflow_prefs", MODE_PRIVATE).edit()
                .putBoolean(KEY, enabled).apply();
    }

    static boolean sync(Context context) {
        Intent intent = new Intent(context, ScheduleService.class);
        if (!enabled(context)) {
            context.stopService(intent);
            return true;
        }
        if (!context.getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            context.stopService(intent);
            return false;
        }
        if (running == null) {
            try {
                context.startForegroundService(intent);
            } catch (IllegalStateException | SecurityException denied) {
                return false; // 从后台启动受限时，用户下次打开应用再重试。
            }
        } else {
            refreshIfRunning();
        }
        return true;
    }

    static void refreshIfRunning() {
        if (running != null) {
            running.getSystemService(NotificationManager.class).notify(ID, running.status());
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            setEnabled(this, false);
        }
        if (!enabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(ID, status());
        running = this;
        return START_STICKY;
    }

    private Notification status() {
        int active = 0;
        int pending = 0;
        long now = System.currentTimeMillis();
        for (Event event : EventDb.get(this).getActiveOrUpcoming(now)) {
            if (event.timerActive) {
                active++;
            } else {
                pending++;
            }
        }
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, ID,
                new Intent(this, PagerHostActivity.class)
                        .putExtra(PagerHostActivity.EXTRA_PAGE, PageNav.PAGE_MAIN), flags);
        PendingIntent stop = PendingIntent.getService(this, ID,
                new Intent(this, ScheduleService.class).setAction(STOP), flags);
        return new Notification.Builder(this, DayFlowApp.CHANNEL_TIMER)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("日序 · 后台常驻")
                .setContentText("计时任务 " + active + " 项 · 其他未完成日程 " + pending + " 项")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(0, "关闭常驻", stop)
                .build();
    }

    @Override
    public void onDestroy() {
        running = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
