package com.luohaowen.dayflow;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

final class TodoScheduler {
    private TodoScheduler() {
    }

    static String buildRemindDates(String dueDate, long createdAt) {
        try {
            LocalDate due = LocalDate.parse(dueDate);
            LocalDate created = TimeUtils.localDate(createdAt > 0 ? createdAt : System.currentTimeMillis());
            java.util.TreeSet<LocalDate> dates = new java.util.TreeSet<>();
            for (int i = 2; i >= 0; i--) {
                LocalDate d = due.minusDays(i);
                if (!d.isBefore(created)) {
                    dates.add(d);
                }
            }
            List<LocalDate> pool = new ArrayList<>();
            for (LocalDate d = created.plusDays(2); d.isBefore(due.minusDays(1)); d = d.plusDays(1)) {
                if (!dates.contains(d)) {
                    pool.add(d);
                }
            }
            Collections.shuffle(pool);
            int extra = Math.min(pool.size(), 2 + new Random().nextInt(2));
            for (int i = 0; i < extra; i++) {
                dates.add(pool.get(i));
            }
            StringBuilder result = new StringBuilder();
            for (LocalDate d : dates) {
                if (result.length() > 0) {
                    result.append(',');
                }
                result.append(d);
            }
            return result.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    static void scheduleTodo(Context context, Todo todo) {
        if (todo == null || todo.id < 0) {
            return;
        }
        cancelTodo(context, todo.id);
        if (todo.deletedAt > 0 || todo.dueDate == null || todo.dueDate.isEmpty()) {
            return;
        }
        LocalDate due;
        try {
            due = LocalDate.parse(todo.dueDate);
        } catch (Exception ex) {
            return;
        }
        LocalDate today = LocalDate.now();
        if (due.isBefore(today)) {
            return;
        }
        long now = System.currentTimeMillis();
        long trigger = nextNineAm(today, now);
        if (due.equals(today) && trigger > now && !LocalTime.now().isBefore(LocalTime.of(9, 0))) {
            return;
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        PendingIntent pending = pendingIntent(context, todo.id);
        boolean canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || alarmManager.canScheduleExactAlarms();
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending);
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending);
        }
    }

    private static long nextNineAm(LocalDate today, long now) {
        long trigger = LocalDateTime.of(today, LocalTime.of(9, 0))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        if (trigger <= now) {
            trigger = LocalDateTime.of(today.plusDays(1), LocalTime.of(9, 0))
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        return trigger;
    }

    static void cancelTodo(Context context, long todoId) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null && todoId >= 0) {
            alarmManager.cancel(pendingIntent(context, todoId));
        }
    }

    static void rescheduleAll(Context context) {
        EventDb db = EventDb.get(context);
        for (Todo todo : db.getTodos()) {
            scheduleTodo(context, todo);
        }
    }

    private static PendingIntent pendingIntent(Context context, long todoId) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_TODO);
        intent.putExtra(ReminderReceiver.EXTRA_TODO_ID, todoId);
        return PendingIntent.getBroadcast(context, (int) ((700000L + todoId) & 0x7FFFFFFFL), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
