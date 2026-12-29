package com.luohaowen.dayflow;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class TimeUtils {
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA);
    private static final String[] WEEK_FULL = {"星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};
    private static final String[] WEEK_SHORT = {"一", "二", "三", "四", "五", "六", "日"};

    private TimeUtils() {
    }

    static long millis(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    static LocalTime localTime(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime();
    }

    static LocalDate localDate(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    static String timeText(long millis) {
        return HHMM.format(localTime(millis));
    }

    static String timeText(LocalTime time) {
        return HHMM.format(time);
    }

    static String rangeText(Event event) {
        if (Event.KIND_POINT.equals(event.kind)) {
            return timeText(event.startAt);
        }
        if (Event.KIND_QUICK.equals(event.kind)) {
            return "随时任务 · " + timeText(event.startAt);
        }
        return timeText(event.startAt) + " – " + timeText(event.endAt);
    }

    static String dateTitle(LocalDate date) {
        return date.getMonthValue() + "月" + date.getDayOfMonth() + "日 " + weekFull(date.getDayOfWeek());
    }

    static String dateFull(LocalDate date) {
        return date.getYear() + "年" + date.getMonthValue() + "月" + date.getDayOfMonth() + "日 "
                + weekFull(date.getDayOfWeek());
    }

    static String weekShort(LocalDate date) {
        return WEEK_SHORT[date.getDayOfWeek().getValue() - 1];
    }

    static String weekFull(DayOfWeek dayOfWeek) {
        return WEEK_FULL[dayOfWeek.getValue() - 1];
    }

    static String durationText(long millis) {
        long minutes = Math.max(0L, millis / 60_000L);
        return minutesText((int) minutes);
    }

    static String minutesText(int minutes) {
        long safe = Math.max(0, minutes);
        long hours = safe / 60L;
        long rest = safe % 60L;
        if (hours == 0) {
            return rest + "分钟";
        }
        if (rest == 0) {
            return hours + "小时";
        }
        return hours + "小时" + rest + "分";
    }

    static String compactMinutes(int minutes) {
        long safe = Math.max(0, minutes);
        long hours = safe / 60L;
        long rest = safe % 60L;
        if (hours == 0) {
            return rest + "分";
        }
        if (rest == 0) {
            return hours + "h";
        }
        return hours + "h" + rest;
    }

    static long totalBreakSeconds(Event event, long now) {
        long total = Math.max(0L, event.breakSeconds);
        if (event.breakStartedAt > 0) {
            long end = event.endAt > 0 ? Math.min(now, event.endAt) : now;
            total += Math.max(0L, end - event.breakStartedAt) / 1000L;
        }
        return total;
    }

    static int breakMinutes(Event event, long now) {
        return (int) Math.round(totalBreakSeconds(event, now) / 60.0);
    }

    static int effectivePlannedStudyMinutes(Event event, long now) {
        int available = event.plannedStudyMinutes;
        if (Event.KIND_RANGE.equals(event.planKind) && event.studyStartedAt > 0) {
            // 延后与提前结束只影响本次可用时长，原计划不变。
            available = elapsedMinutes(event.endAt - event.studyStartedAt);
        }
        return Math.max(0, available - breakMinutes(event, now));
    }

    static String mmss(long seconds) {
        long safe = Math.max(0L, seconds);
        long m = safe / 60L;
        long s = safe % 60L;
        return String.format(Locale.CHINA, "%02d:%02d", m, s);
    }

    static String ratioText(int actual, int planned) {
        if (planned <= 0) {
            return "--";
        }
        return Math.round(actual * 100.0 / planned) + "%";
    }

    static long timerElapsedMs(Event event, long now) {
        if (event == null) {
            return 0L;
        }
        long total = Math.max(0L, event.timerAccumulatedMs);
        if (event.timerStartedAt > 0) {
            total += Math.max(0L, now - event.timerStartedAt);
        }
        return total;
    }

    static int elapsedMinutes(long millis) {
        return (int) Math.ceil(Math.max(0L, millis) / 60_000.0);
    }

    static int reviewLimit(Event event, long now) {
        if (Event.KIND_RANGE.equals(event.planKind)
                && event.studyStartedAt <= 0) {
            return 0;
        }
        int planned = effectivePlannedStudyMinutes(event, now);
        if (event.completed && event.timerAccumulatedMs > 0) {
            int timed = elapsedMinutes(event.timerAccumulatedMs) - breakMinutes(event, now);
            return Math.max(0, Math.min(planned, timed));
        }
        return planned;
    }

    static int minutesBetween(long startAt, long endAt) {
        return (int) Math.max(0L, (endAt - startAt) / 60_000L);
    }
}
