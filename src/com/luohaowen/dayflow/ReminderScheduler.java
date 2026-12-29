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
        if (event.id < 0 || event.bad || event.movedTo > 0 || event.deletedAt > 0) {
            return;
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        long now = System.currentTimeMillis();

        if (Event.KIND_POINT.equals(event.kind)) {
            // 定时闹钟：到点响铃（学习计时模式还会自动开始计时）。
            if (!event.completed && !event.timerActive && event.startAt > now) {
                if (event.remind || !event.timerMode) {
                    scheduleAlarm(context, alarmManager, event, event.startAt, startPending(context, event.id));
                } else {
                    scheduleAt(context, alarmManager, event.startAt, startPending(context, event.id));
                }
            }
            return;
        }

        if (event.completed) {
            return;
        }

        boolean quick = Event.KIND_QUICK.equals(event.kind);
        boolean rangeStudy = Event.TYPE_STUDY.equals(event.taskType) && !quick;
        if (!quick) {
            if (rangeStudy && event.studyStartedAt <= 0 && !event.startDeferred && event.endAt > now
                    && !StartGateService.running(event.id)) {
                // 新建在当前分钟、重启或恢复未完成任务时，开始时刻可能已经过去。
                scheduleAlarm(context, alarmManager, event, Math.max(now + 500L, event.startAt),
                        startPending(context, event.id));
            } else if (!rangeStudy && event.remind && event.startAt > now) {
                long triggerAt = event.startAt - Math.max(0, event.leadMinutes) * 60_000L;
                if (triggerAt <= now) {
                    triggerAt = now + 1_500L;
                }
                if (event.leadMinutes == 0) {
                    scheduleAlarm(context, alarmManager, event, triggerAt, startPending(context, event.id));
                } else {
                    scheduleAt(context, alarmManager, triggerAt, startPending(context, event.id));
                }
            }
        }

        if (event.endAt > now) {
            scheduleAlarm(context, alarmManager, event, event.endAt, endPending(context, event.id));
        }

        boolean noFixedEnd = quick && event.endAt <= event.startAt;
        if (Event.TYPE_STUDY.equals(event.taskType) && event.timerActive) {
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

    private static void scheduleAlarm(Context context, AlarmManager alarms, Event event,
                                      long when, PendingIntent operation) {
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
                Intent show = new Intent(context, PagerHostActivity.class)
                        .putExtra(PagerHostActivity.EXTRA_PAGE, PageNav.PAGE_MAIN)
                        .putExtra(PagerHostActivity.EXTRA_DATE, event.date);
                PendingIntent open = PendingIntent.getActivity(context, requestCode(event.id, 19), show, flags());
                alarms.setAlarmClock(new AlarmManager.AlarmClockInfo(when, open), operation);
                return;
            }
        } catch (SecurityException ignored) {
            // 没有精确闹钟权限时仍保留普通提醒。
        }
        scheduleAt(context, alarms, when, operation);
    }

    static void scheduleAt(Context context, AlarmManager alarmManager, long triggerAt, PendingIntent pending) {
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
                return;
            }
        } catch (SecurityException ignored) {
            // 在检查后撤销了精确闹钟权限。
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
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
            if (event.timerActive) {
                StudyTimerActivity.showTimerNotification(context, event);
            }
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
