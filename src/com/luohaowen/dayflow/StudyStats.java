package com.luohaowen.dayflow;

/** 按分钟汇总。每一份计划独立兑现，临时任务和超额学习不能补掉另一项的缺口。 */
final class StudyStats {
    int scheduled;
    int planned;
    int credited;
    int focused;
    int timedFocused;
    int available;
    int failed;
    int moved;
    int pending;
    int legacy;
    int earlyMinutes;
    int lateMinutes;
    int breakMinutes;
    int interruptions;
    long interruptMs;

    static int originalMinutes(Event e) {
        return Event.KIND_RANGE.equals(e.planKind)
                ? TimeUtils.minutesBetween(e.planStartAt, e.planEndAt) : 0;
    }

    static boolean isStudy(Event e) {
        return Event.TYPE_STUDY.equals(e.taskType) && Event.KIND_RANGE.equals(e.kind);
    }

    // 旧版只填过分钟数、没有计时依据的记录可回看，不推算占比。
    static int measuredMinutes(Event e, long now) {
        if (e.studyStartedAt <= 0 && e.timerAccumulatedMs <= 0) return 0;
        return TimeUtils.reviewLimit(e, now);
    }

    static String focusRatio(Event e, int minutes, long now) {
        int net = measuredMinutes(e, now);
        return minutes > net ? "--" : TimeUtils.ratioText(minutes, net);
    }

    static boolean failed(Event e) {
        if (e.bad) return true;
        if (!isStudy(e)) return false;
        if (!e.completed) return e.movedTo > 0 && e.movedAt >= e.planStartAt && originalMinutes(e) > 0;
        return e.actualStudyMinutes == 0 && (e.reviewed || e.studyStartedAt == 0);
    }

    static boolean done(Event e) {
        return e.completed && !failed(e) && !needsReview(e);
    }

    static boolean needsReview(Event e) {
        return isStudy(e) && e.movedTo == 0 && e.completed && !e.reviewed
                && (e.reminded || e.timerAccumulatedMs > 0);
    }

    // 开始前改期仅保留轨迹，已结算或明确失败的原计划仍然纳入。
    static boolean hasPlan(Event e) {
        return e.deletedAt == 0 && originalMinutes(e) > 0
                && (e.movedTo == 0 || e.movedAt >= e.planStartAt || e.bad || e.completed);
    }

    // 首页按已走过的原计划分钟显示进度，学习用复盘值，普通任务用实际用时。
    static final class DayProgress {
        int elapsed;
        int credited;
        boolean unknown;

        void add(Event e, long now) {
            if (e.deletedAt != 0) return;
            if (e.planKind.isEmpty() && Event.KIND_RANGE.equals(e.kind)) unknown = true;
            if (!hasPlan(e)) return;
            int passed = TimeUtils.minutesBetween(e.planStartAt, Math.min(now, e.planEndAt));
            elapsed += passed;
            if (e.completed) {
                int actual = isStudy(e) ? (e.reviewed ? e.actualStudyMinutes : 0) : e.actualDoingMinutes;
                credited += Math.min(passed, Math.max(0, actual));
            }
        }

        String rate() {
            return TimeUtils.ratioText(credited, elapsed);
        }
    }

    static boolean countsPlan(Event e, long now) {
        return isStudy(e) && hasPlan(e)
                && (e.bad || e.completed || e.movedTo != 0 || e.endAt <= now);
    }

    void add(Event e, long now) {
        if (e.deletedAt != 0) {
            return;
        }
        if (e.movedTo != 0) moved++;
        if (failed(e)) failed++;
        if (e.interrupted) {
            interruptions++;
            interruptMs += e.interruptAccumulatedMs;
            if (e.interruptStartedAt > 0) {
                interruptMs += Math.max(0L, now - e.interruptStartedAt);
            }
        }
        if (!isStudy(e)) {
            return;
        }
        if (e.planKind.isEmpty()) legacy++;
        if (needsReview(e)) pending++;
        int actual = e.completed && e.reviewed ? Math.max(0, e.actualStudyMinutes) : 0;
        if (hasPlan(e)) scheduled += originalMinutes(e);
        if (countsPlan(e, now)) {
            int minutes = originalMinutes(e);
            planned += minutes;
            credited += Math.min(actual, minutes);
        }
        if (e.studyStartedAt > 0 && originalMinutes(e) > 0) {
            earlyMinutes += TimeUtils.minutesBetween(e.studyStartedAt, e.planStartAt);
            lateMinutes += TimeUtils.minutesBetween(e.planStartAt, e.studyStartedAt);
        }
        breakMinutes += TimeUtils.breakMinutes(e, now);
        if (e.completed && e.reviewed) {
            focused += actual;
            int net = measuredMinutes(e, now);
            if (net >= actual) {
                timedFocused += actual;
                available += net;
            }
        }
    }

    String scheduleText() {
        if (scheduled > 0) return TimeUtils.compactMinutes(scheduled);
        return legacy > 0 ? "未知" : "--";
    }

    String completion() {
        return TimeUtils.ratioText(credited, planned);
    }

    String concentration() {
        return TimeUtils.ratioText(timedFocused, available);
    }
}
