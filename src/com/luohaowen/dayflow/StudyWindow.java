package com.luohaowen.dayflow;

/** 合并所有当前学习时段，在下一个开始或结束边界重新计算。 */
final class StudyWindow {
    boolean active;
    long next = Long.MAX_VALUE;

    void include(Event event, long now) {
        if (event.bad || event.completed || event.deletedAt != 0 || !Event.TYPE_STUDY.equals(event.taskType)) {
            return;
        }
        if (Event.KIND_RANGE.equals(event.kind)) {
            if (event.endAt <= now || event.endAt <= event.startAt) {
                return;
            }
            active |= event.startAt <= now;
            next = Math.min(next, event.startAt > now ? event.startAt : event.endAt);
        } else if (event.timerActive && event.timerStartedAt > 0
                && (event.endAt <= event.startAt || event.endAt > now)) {
            active = true;
            if (event.endAt > now) {
                next = Math.min(next, event.endAt);
            }
        }
    }
}
