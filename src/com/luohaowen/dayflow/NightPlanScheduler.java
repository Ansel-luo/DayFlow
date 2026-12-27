package com.luohaowen.dayflow;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

final class NightPlanScheduler {
    private static final String PREFS = "dayflow_prefs";
    private static final String KEY_ENABLED = "night_plan_enabled";
    private static final String KEY_MINUTES = "night_plan_minutes";
    private static final int DEFAULT_MINUTES = 22 * 60;
    private static final int REQUEST_CODE = 815001;

    private NightPlanScheduler() {
    }

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    static int getMinutes(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_MINUTES, DEFAULT_MINUTES);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
        sync(context);
    }

    static void setMinutes(Context context, int minutes) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_MINUTES, Math.max(0, Math.min(23 * 60 + 59, minutes))).apply();
        sync(context);
    }

    static void sync(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        PendingIntent pending = pendingIntent(context);
        alarmManager.cancel(pending);
        if (!isEnabled(context)) {
            return;
        }
        long now = System.currentTimeMillis();
        int minutes = getMinutes(context);
        LocalDate today = LocalDate.now();
        LocalDateTime trigger = today.atStartOfDay().plusMinutes(minutes);
        long triggerAt = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        if (triggerAt <= now) {
            triggerAt = trigger.plusDays(1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        boolean canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || alarmManager.canScheduleExactAlarms();
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        }
    }

    private static PendingIntent pendingIntent(Context context) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_NIGHT_PLAN);
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
