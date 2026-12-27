package com.luohaowen.dayflow;

/** 按分钟汇总。每一份计划独立兑现，临时任务和超额学习不能补掉另一项的缺口。 */
final class StudyStats {
    int planned;
    int credited;
    int focused;
    int timedFocused;
    int available;
    int failed;
    int moved;
    int pending;
    int legacy;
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

    static boolean countsPlan(Event e, long now) {
        if (!isStudy(e) || originalMinutes(e) == 0) {
            return false;
        }
        if (e.bad || e.completed) {
            return true;
        }
        // 到点前改期只留轨迹。到点后改期，旧任务仍然要结算。
        return e.movedTo != 0 ? e.movedAt >= e.planStartAt : e.endAt <= now;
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
        if (countsPlan(e, now)) {
            int minutes = originalMinutes(e);
            planned += minutes;
            credited += Math.min(actual, minutes);
        }
        if (e.studyStartedAt > 0 && originalMinutes(e) > 0) {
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

    String completion() {
        return TimeUtils.ratioText(credited, planned);
    }

    String concentration() {
        return TimeUtils.ratioText(timedFocused, available);
    }
}
