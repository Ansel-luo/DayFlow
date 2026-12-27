package com.luohaowen.dayflow;

/** Pure JVM regression checks for the scheduling and review rules. */
public final class StudyRulesTest {
    private static int checks;

    private static Event range(long start, long end) {
        Event event = new Event();
        event.startAt = start;
        event.endAt = end;
        return event;
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
        checks++;
    }

    private static void window(long now, boolean active, long next, Event... events) {
        StudyWindow result = new StudyWindow();
        for (Event event : events) {
            result.include(event, now);
        }
        check(result.active == active && result.next == next,
                "at " + now + " expected " + active + "/" + next
                        + ", got " + result.active + "/" + result.next);
    }

    public static void main(String[] args) {
        long none = Long.MAX_VALUE;
        Event a = range(10, 30);
        Event b = range(20, 40);
        window(5, false, 10, b, a);
        window(10, true, 20, a, b);
        window(25, true, 30, a, b);
        window(30, true, 40, b, a);
        window(40, false, none, a, b);
        window(30, true, 70, a, range(30, 70));
        b.deletedAt = 1;
        window(31, false, none, b);
        b.deletedAt = 0;
        b.completed = true;
        window(31, false, none, b);
        b.completed = false;
        b.taskType = Event.TYPE_OTHER;
        window(31, false, none, b);
        window(10, false, none, range(10, 10));
        Event timer = range(20, 20);
        timer.kind = Event.KIND_POINT;
        window(22, false, none, timer);
        timer.timerActive = true;
        timer.timerStartedAt = 20;
        window(22, true, none, timer);
        timer.timerStartedAt = 0;
        window(22, false, none, timer);
        timer.kind = Event.KIND_QUICK;
        timer.timerStartedAt = 20;
        window(22, true, 30, a, timer);
        timer.endAt = 27;
        window(22, true, 27, timer);
        window(27, false, none, timer);

        Event study = range(1000, 3601000);
        study.plannedStudyMinutes = 60;
        study.timerStartedAt = 1000;
        study.timerAccumulatedMs = 120000;
        check(TimeUtils.timerElapsedMs(study, 61000) == 180000, "accumulated plus running");
        study.timerStartedAt = 0;
        check(TimeUtils.timerElapsedMs(study, 61000) == 120000, "pause freezes timer");
        study.completed = true;
        study.breakSeconds = 60;
        check(TimeUtils.reviewLimit(study, 61000) == 1, "early end minus break");
        study.timerAccumulatedMs = 4000000;
        check(TimeUtils.reviewLimit(study, 61000) == 59, "cap at plan minus break");
        study.timerAccumulatedMs = 500;
        check(TimeUtils.reviewLimit(study, 61000) == 0, "no negative limits");
        check(TimeUtils.elapsedMinutes(0) == 0, "zero duration");
        check(TimeUtils.elapsedMinutes(1) == 1, "short timer");
        check(TimeUtils.elapsedMinutes(60000) == 1, "one minute");
        check(TimeUtils.elapsedMinutes(60001) == 2, "round up once");
        System.out.println(checks + " checks passed");
    }
}
