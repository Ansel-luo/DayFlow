package com.luohaowen.dayflow;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

final class DndScheduler {
    private static final String PREFS = "dayflow_prefs";
    private static final String KEY_ENABLED = "auto_dnd_enabled";
    private static final String KEY_OWN = "auto_dnd_own_active";
    private static final String KEY_PREV = "auto_dnd_prev_filter";
    private static final String KEY_APPLIED = "auto_dnd_applied_filter";
    private static final int REQ_START = 8401;
    private static final int REQ_END = 8402;

    private DndScheduler() {
    }

    static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static boolean hasAccess(Context context) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        return manager != null && manager.isNotificationPolicyAccessGranted();
    }

    static void sync(Context context) {
        SharedPreferences prefs = prefs(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        cancelBoundaryAlarms(context); // 同时移除旧版本手选时段留下的两个闹钟
        if (manager == null || !manager.isNotificationPolicyAccessGranted()) {
            return;
        }
        long now = System.currentTimeMillis();
        StudyWindow window = new StudyWindow();
        if (isEnabled(context)) {
            for (Event event : EventDb.get(context).getActiveOrUpcoming(now)) {
                window.include(event, now);
            }
        }
        if (window.next != Long.MAX_VALUE) {
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            if (alarms != null) {
                ReminderScheduler.scheduleAt(context, alarms, window.next,
                        boundaryIntent(context, REQ_START, DndReceiver.ACTION_START));
            }
        }

        boolean own = prefs.getBoolean(KEY_OWN, false);
        int current = manager.getCurrentInterruptionFilter();
        int applied = prefs.getInt(KEY_APPLIED, NotificationManager.INTERRUPTION_FILTER_NONE);
        int alarmsOnly = NotificationManager.INTERRUPTION_FILTER_ALARMS;
        try {
            if (window.active && !own && current == NotificationManager.INTERRUPTION_FILTER_ALL) {
                manager.setInterruptionFilter(alarmsOnly);
                prefs.edit().putInt(KEY_PREV, current).putInt(KEY_APPLIED, alarmsOnly)
                        .putBoolean(KEY_OWN, true).apply();
            } else if (own && (!window.active || applied != alarmsOnly)) {
                // 用户在学习期间手动改过模式时保留其选择。旧版的完全静音切换为仅闹钟。
                if (current == applied) {
                    int previous = prefs.getInt(KEY_PREV, NotificationManager.INTERRUPTION_FILTER_ALL);
                    manager.setInterruptionFilter(window.active ? alarmsOnly : previous);
                }
                prefs.edit().putBoolean(KEY_OWN, window.active && current == applied)
                        .putInt(KEY_APPLIED, alarmsOnly).apply();
            }
        } catch (SecurityException ignored) {
            // 系统授权可能在检查后被收回，保留恢复信息供重新授权后使用。
        }
    }

    private static void cancelBoundaryAlarms(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        alarmManager.cancel(boundaryIntent(context, REQ_START, DndReceiver.ACTION_START));
        alarmManager.cancel(boundaryIntent(context, REQ_END, DndReceiver.ACTION_END));
    }

    private static PendingIntent boundaryIntent(Context context, int requestCode, String action) {
        Intent intent = new Intent(context, DndReceiver.class);
        intent.setAction(action);
        return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
