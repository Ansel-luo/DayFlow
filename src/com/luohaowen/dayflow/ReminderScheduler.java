package com.luohaowen.dayflow;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;
import java.util.Random;

public final class ReminderScheduler {
    private static final int SLOT_START = 1;
    private static final int SLOT_END = 2;
    private static final int SLOT_CHECK1 = 3;
    private static final int SLOT_CHECK2 = 4;

    private ReminderScheduler() {
    }

    public static void prepareCheckTimes(Event event) {
        event.check1At = 0L;
        event.check2At = 0L;
        boolean quick = Event.KIND_QUICK.equals(event.kind);
        if ((!Event.KIND_RANGE.equals(event.kind) && !quick)
                || !Event.TYPE_STUDY.equals(event.taskType)) {
            return;
        }
        if (quick && event.endAt <= event.startAt) {
            // 随时任务不再追问时长，也没有固定结束时间；抽查固定放在开始后 15 / 45 分钟。
            event.check1At = event.startAt + 15 * 60_000L;
            event.check2At = event.startAt + 45 * 60_000L;
            return;
        }
        long duration = event.endAt - event.startAt;
        if (duration < 17 * 60_000L) {
            return;
        }
        long windowStart = event.startAt + 15 * 60_000L;
        long windowEnd = Math.min(event.endAt - 60_000L, event.startAt + 75 * 60_000L);
        if (windowEnd < windowStart) {
            return;
        }
        int maxMinute = (int) ((windowEnd - windowStart) / 60_000L);
        if (maxMinute < 1) {
            return;
        }
        Random random = new Random();
        int a = random.nextInt(maxMinute + 1);
        int b = random.nextInt(maxMinute);
        if (b >= a) {
            b++;
        }
        long t1 = windowStart + a * 60_000L;
        long t2 = windowStart + b * 60_000L;
        if (t1 > t2) {
            long tmp = t1;
            t1 = t2;
            t2 = tmp;
        }
        event.check1At = t1;
        event.check2At = t2;
    }

    public static void scheduleEvent(Context context, Event event) {
        cancelAll(context, event.id);
        if (event.id < 0) {
            return;
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        long now = System.currentTimeMillis();

        if (Event.KIND_POINT.equals(event.kind)) {
            // 定时闹钟：到点响铃（学习计时模式还会自动开始计时）。
            if (!event.completed && event.startAt > now) {
                scheduleAt(context, alarmManager, event.startAt, startPending(context, event.id));
            }
            return;
        }

        if (event.completed) {
            return;
        }

        boolean quick = Event.KIND_QUICK.equals(event.kind);
        boolean rangeStudy = Event.TYPE_STUDY.equals(event.taskType) && !quick;
        if (!quick) {
            if (rangeStudy && event.studyStartedAt <= 0 && event.startAt > now) {
                // 学习任务的开始确认页是强制的；remind 只控制是否响铃，不能取消开始页。
                scheduleAt(context, alarmManager, event.startAt, startPending(context, event.id));
            } else if (!rangeStudy && event.remind && event.startAt > now) {
                long triggerAt = event.startAt - Math.max(0, event.leadMinutes) * 60_000L;
                if (triggerAt <= now) {
                    triggerAt = now + 1_500L;
                }
                scheduleAt(context, alarmManager, triggerAt, startPending(context, event.id));
            }
        }

        if (event.endAt > now) {
            scheduleAt(context, alarmManager, event.endAt, endPending(context, event.id));
        }

        boolean noFixedEnd = quick && event.endAt <= event.startAt;
        if (Event.TYPE_STUDY.equals(event.taskType)) {
            if (event.check1At > now && (noFixedEnd || event.check1At < event.endAt)) {
                scheduleAt(context, alarmManager, event.check1At,
                        checkinPending(context, event.id, 1, SLOT_CHECK1));
            }
            if (event.check2At > now && (noFixedEnd || event.check2At < event.endAt)) {
                scheduleAt(context, alarmManager, event.check2At,
                        checkinPending(context, event.id, 2, SLOT_CHECK2));
            }
        }
    }

    private static void scheduleAt(Context context, AlarmManager alarmManager, long triggerAt, PendingIntent pending) {
        boolean canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || alarmManager.canScheduleExactAlarms();
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        }
    }

    public static void cancelAll(Context context, long eventId) {
        if (eventId < 0) {
            return;
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        alarmManager.cancel(startPending(context, eventId));
        alarmManager.cancel(endPending(context, eventId));
        alarmManager.cancel(checkinPending(context, eventId, 1, SLOT_CHECK1));
        alarmManager.cancel(checkinPending(context, eventId, 2, SLOT_CHECK2));
    }

    public static void rescheduleAll(Context context) {
        EventDb db = EventDb.get(context);
        long now = System.currentTimeMillis();
        db.finishExpiredQuick(now);
        List<Event> events = db.getActiveOrUpcoming(now);
        for (Event event : events) {
            scheduleEvent(context, event);
        }
    }

    private static PendingIntent startPending(Context context, long eventId) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_REMIND);
        intent.putExtra(ReminderReceiver.EXTRA_EVENT_ID, eventId);
        return PendingIntent.getBroadcast(context, requestCode(eventId, SLOT_START), intent, flags());
    }

    private static PendingIntent endPending(Context context, long eventId) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_END);
        intent.putExtra(ReminderReceiver.EXTRA_EVENT_ID, eventId);
        return PendingIntent.getBroadcast(context, requestCode(eventId, SLOT_END), intent, flags());
    }

    private static PendingIntent checkinPending(Context context, long eventId, int slot, int codeSlot) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_CHECKIN);
        intent.putExtra(ReminderReceiver.EXTRA_EVENT_ID, eventId);
        intent.putExtra(ReminderReceiver.EXTRA_CHECK_SLOT, slot);
        return PendingIntent.getBroadcast(context, requestCode(eventId, codeSlot), intent, flags());
    }

    private static int flags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    }

    private static int requestCode(long eventId, int slot) {
        return (int) ((eventId * 20L + slot) & 0x7FFFFFFFL);
    }
}
