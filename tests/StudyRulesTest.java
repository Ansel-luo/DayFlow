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

    private static final long MINUTE = 60_000L;

    private static Event plan(int minutes) {
        Event e = range(100 * MINUTE, (100 + minutes) * MINUTE);
        e.planKind = Event.KIND_RANGE;
        e.planStartAt = e.startAt;
        e.planEndAt = e.endAt;
        e.plannedStudyMinutes = minutes;
        return e;
    }

    private static StudyStats totals(Event... events) {
        StudyStats stats = new StudyStats();
        for (Event e : events) stats.add(e, 200 * MINUTE);
        return stats;
    }

    private static void studyRecords() {
        Event e = plan(60);
        e.studyStartedAt = e.startAt = 115 * MINUTE;
        e.timerAccumulatedMs = 45 * MINUTE;
        e.breakSeconds = 300;
        e.completed = e.reviewed = true;
        e.actualStudyMinutes = 40;
        StudyStats s = totals(e);
        check(s.planned == 60 && s.available == 40 && s.focused == 40, "plan and net");
        check(s.lateMinutes == 15 && s.breakMinutes == 5, "delay and break");
        check("67%".equals(s.completion()) && "100%".equals(s.concentration()), "independent rates");
        check("100%".equals(StudyStats.focusRatio(e, 40, e.endAt)), "single-task net ratio");

        Event missed = plan(60);
        check(TimeUtils.reviewLimit(missed, missed.startAt - MINUTE) == 0, "no credit before start");
        missed.completed = missed.reviewed = true;
        missed.bad = true;
        s = totals(e, missed);
        check(StudyStats.done(e) && !StudyStats.done(missed), "failed is not completed on home");
        check(s.failed == 1 && s.planned == 120 && s.credited == 40, "failures stay in plan");
        check("33%".equals(s.completion()) && "100%".equals(s.concentration()), "never started");
        check(TimeUtils.reviewLimit(missed, missed.endAt) == 0, "cannot credit a missed plan");

        e.endAt += 30 * MINUTE;
        e.timerAccumulatedMs += 30 * MINUTE;
        e.actualStudyMinutes = 70;
        s = totals(e, missed);
        check(s.planned == 120 && s.focused == 70 && s.available == 70, "extension keeps original");
        check("50%".equals(s.completion()), "overtime cannot cover a different plan");
        e.endAt = 130 * MINUTE;
        e.timerAccumulatedMs = 15 * MINUTE;
        e.actualStudyMinutes = 5;
        s = totals(e);
        check(s.available == 10 && s.planned == 60, "early finish");
        check("8%".equals(s.completion()) && "50%".equals(s.concentration()), "early rates");

        Event quick = plan(20);
        quick.planKind = Event.KIND_QUICK;
        quick.completed = quick.reviewed = true;
        quick.studyStartedAt = quick.startAt;
        quick.timerAccumulatedMs = 20 * MINUTE;
        quick.actualStudyMinutes = 16;
        s = totals(e, quick);
        check(s.planned == 60 && s.credited == 5 && s.focused == 21, "quick outside commitment");
        check("70%".equals(s.concentration()), "weighted by minutes");
        quick.planKind = Event.KIND_POINT;
        s = totals(quick);
        check("--".equals(s.completion()) && "80%".equals(s.concentration()), "point timer");
        quick.planKind = "";
        s = totals(quick);
        check(s.legacy == 1 && s.planned == 0 && s.focused == 16, "unknown old plan");
        quick.studyStartedAt = quick.timerAccumulatedMs = 0;
        check("--".equals(totals(quick).concentration()), "no inferred legacy timer");
        check("--".equals(StudyStats.focusRatio(quick, 16, quick.endAt)), "no inferred legacy card ratio");
        quick.timerAccumulatedMs = 10 * MINUTE;
        check("--".equals(StudyStats.focusRatio(quick, 16, quick.endAt))
                && "--".equals(totals(quick).concentration()), "legacy self-report above measured time");

        Event moved = plan(60);
        moved.movedTo = 77;
        moved.movedAt = moved.startAt - 1;
        s = totals(moved);
        check(s.moved == 1 && s.planned == 0 && s.failed == 0, "moved before start");
        moved.movedAt = moved.startAt;
        check(totals(moved).planned == 60 && totals(moved).failed == 1, "moved at start keeps commitment");
        moved.bad = true;
        moved.movedAt = moved.startAt - 1;
        check(totals(moved).planned == 60 && totals(moved).failed == 1, "moved failure");
        e.movedTo = 99;
        e.movedAt = e.endAt + MINUTE;
        check(totals(e).focused == 5 && totals(e).planned == 60, "archived actual time");
        moved.deletedAt = 1;
        check(totals(moved).moved == 0 && totals(moved).planned == 0, "trash excluded");
        e.reviewed = false;
        e.reminded = true;
        check(!StudyStats.needsReview(e), "archive cannot reopen a review");
        e.movedTo = 0;
        check(totals(e).pending == 1 && totals(e).focused == 0, "awaiting review");
        e.taskType = Event.TYPE_OTHER;
        check(totals(e).planned == 0 && totals(e).available == 0, "non-study task");
        Event future = plan(180);
        check(totals(future).planned == 0, "not due");
        check("--".equals(totals().completion()) && "--".equals(totals().concentration()), "empty day");
    }

    private static void elapsedProgress() {
        Event study = plan(60);
        StudyStats.DayProgress day = new StudyStats.DayProgress();
        day.add(study, study.startAt - 1);
        check(day.elapsed == 0 && "--".equals(day.rate()), "no future plan collected");
        StudyStats before = new StudyStats();
        before.add(study, study.startAt - MINUTE);
        check(before.scheduled == 60 && before.planned == 0, "scheduled before settlement");
        study.studyStartedAt = study.startAt = 90 * MINUTE;
        study.completed = study.reviewed = true;
        study.endAt = 120 * MINUTE;
        study.timerAccumulatedMs = 30 * MINUTE;
        study.actualStudyMinutes = 25;
        StudyStats settled = totals(study);
        check(settled.earlyMinutes == 10 && settled.lateMinutes == 0, "actual early start");
        check(settled.scheduled == 60 && settled.planned == 60 && settled.credited == 25,
                "early start and end keep original plan");
        check(settled.available == 30 && "83%".equals(settled.concentration()), "early net time");
        day.add(study, 120 * MINUTE + 59000);
        check(day.elapsed == 20 && day.credited == 20, "cap at full elapsed minutes");
        Event task = plan(50);
        task.taskType = Event.TYPE_OTHER;
        task.completed = true;
        task.actualDoingMinutes = 5;
        day.add(task, 120 * MINUTE);
        check(day.elapsed == 40 && day.credited == 25 && "63%".equals(day.rate()),
                "home counts time for both study and other");
        day = new StudyStats.DayProgress();
        day.add(study, 200 * MINUTE);
        check(day.elapsed == 60 && day.credited == 25 && "42%".equals(day.rate()), "end of day");
        Event rescheduled = plan(60);
        rescheduled.movedTo = 12;
        rescheduled.movedAt = rescheduled.startAt - 1;
        day.add(rescheduled, 200 * MINUTE);
        check(day.elapsed == 60 && totals(rescheduled).scheduled == 0, "early reschedule excluded");
        rescheduled.bad = true;
        day.add(rescheduled, 200 * MINUTE);
        check(day.elapsed == 120 && "21%".equals(day.rate()), "failed original retained");
        task.planKind = Event.KIND_QUICK;
        day.add(task, 200 * MINUTE);
        check(day.elapsed == 120 && day.credited == 25, "quick outside planned time");
        Event deferred = plan(30);
        deferred.startDeferred = true;
        deferred.completed = deferred.reminded = true;
        check(StudyStats.needsReview(deferred) && TimeUtils.reviewLimit(deferred, deferred.endAt) == 0,
                "deferred needs zero confirmation");
        deferred.reviewed = true;
        check(StudyStats.failed(deferred) && !StudyStats.done(deferred) && !StudyStats.needsReview(deferred),
                "confirmed zero stays failed");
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
        studyRecords();
        elapsedProgress();
        System.out.println(checks + " checks passed");
    }
}
