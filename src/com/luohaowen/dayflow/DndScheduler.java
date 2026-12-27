package com.luohaowen.dayflow;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

final class DndScheduler {
    private static final String PREFS = "dayflow_prefs";
    private static final String KEY_ENABLED = "auto_dnd_enabled";
    private static final String KEY_START = "auto_dnd_start_minutes";
    private static final String KEY_END = "auto_dnd_end_minutes";
    private static final String KEY_OWN = "auto_dnd_own_active";
    private static final String KEY_PREV = "auto_dnd_prev_filter";
    private static final int DEFAULT_START = 22 * 60;
    private static final int DEFAULT_END = 7 * 60;
    private static final int REQ_START = 8401;
    private static final int REQ_END = 8402;

    private DndScheduler() {
    }

    static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    static int getStartMinutes(Context context) {
        return prefs(context).getInt(KEY_START, DEFAULT_START);
    }

    static int getEndMinutes(Context context) {
        return prefs(context).getInt(KEY_END, DEFAULT_END);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static void setTimes(Context context, int startMinutes, int endMinutes) {
        prefs(context).edit()
                .putInt(KEY_START, Math.max(0, Math.min(24 * 60 - 1, startMinutes)))
                .putInt(KEY_END, Math.max(0, Math.min(24 * 60 - 1, endMinutes)))
                .apply();
    }

    static boolean hasAccess(Context context) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        return manager != null && manager.isNotificationPolicyAccessGranted();
    }

    static boolean inWindow(LocalTime now, int startMinutes, int endMinutes) {
        if (startMinutes == endMinutes) {
            return false;
        }
        LocalTime start = LocalTime.of(startMinutes / 60, startMinutes % 60);
        LocalTime end = LocalTime.of(endMinutes / 60, endMinutes % 60);
        if (start.isBefore(end)) {
            return !now.isBefore(start) && now.isBefore(end);
        }
        return !now.isBefore(start) || now.isBefore(end);
    }

    static void sync(Context context) {
        SharedPreferences prefs = prefs(context);
        boolean enabled = prefs.getBoolean(KEY_ENABLED, false);
        int start = prefs.getInt(KEY_START, DEFAULT_START);
        int end = prefs.getInt(KEY_END, DEFAULT_END);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null || !enabled || !manager.isNotificationPolicyAccessGranted()) {
            cancelBoundaryAlarms(context);
            if (prefs.getBoolean(KEY_OWN, false)) {
                restoreFilter(context, prefs, manager);
            }
            return;
        }
        boolean inside = inWindow(LocalTime.now(), start, end);
        boolean own = prefs.getBoolean(KEY_OWN, false);
        if (inside && !own) {
            try {
                int previous = manager.getCurrentInterruptionFilter();
                prefs.edit().putInt(KEY_PREV, previous).putBoolean(KEY_OWN, true).apply();
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
            } catch (Exception ex) {
                prefs.edit().putBoolean(KEY_OWN, false).apply();
            }
        } else if (!inside && own) {
            restoreFilter(context, prefs, manager);
        }
        scheduleBoundaries(context, start, end);
    }

    private static void restoreFilter(Context context, SharedPreferences prefs, NotificationManager manager) {
        if (manager != null) {
            try {
                int previous = prefs.getInt(KEY_PREV, NotificationManager.INTERRUPTION_FILTER_ALL);
                if (previous == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
                    previous = NotificationManager.INTERRUPTION_FILTER_ALL;
                }
                manager.setInterruptionFilter(previous);
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putBoolean(KEY_OWN, false).apply();
    }

    private static void scheduleBoundaries(Context context, int start, int end) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long nextStart = nextTrigger(start, now);
        long nextEnd = nextTrigger(end, now);
        boolean canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || alarmManager.canScheduleExactAlarms();
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextStart, boundaryIntent(context, REQ_START, DndReceiver.ACTION_START));
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextEnd, boundaryIntent(context, REQ_END, DndReceiver.ACTION_END));
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextStart, boundaryIntent(context, REQ_START, DndReceiver.ACTION_START));
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextEnd, boundaryIntent(context, REQ_END, DndReceiver.ACTION_END));
        }
    }

    private static long nextTrigger(int minutes, long now) {
        LocalDateTime today = LocalDate.now().atStartOfDay().plusMinutes(minutes);
        long trigger = today.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        if (trigger <= now) {
            trigger = today.plusDays(1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        return trigger;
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
