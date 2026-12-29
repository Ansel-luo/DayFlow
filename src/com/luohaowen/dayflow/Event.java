package com.luohaowen.dayflow;

public class Event {
    public static final String KIND_RANGE = "range";
    public static final String KIND_POINT = "point";
    /** 随时任务：正在计时、还没加入日程安排的临时任务。结束后转成 range。 */
    public static final String KIND_QUICK = "quick";
    public static final String TYPE_STUDY = "study";
    public static final String TYPE_OTHER = "other";

    public long id = -1L;
    public String title = "";
    public String note = "";
    public String date = "";
    public long startAt;
    public long endAt;
    public boolean remind = true;
    public int leadMinutes;
    public boolean completed;
    public boolean reminded;

    // 首次保存时写入，此后只改变执行时间。旧版已执行任务无法还原原计划。
    public String planKind = "";
    public String planDate = "";
    public String planTitle = "";
    public long planStartAt;
    public long planEndAt;
    public boolean wasBad;
    public long movedTo;
    public long movedAt;
    public String nextDate;
    public long nextStartAt;

    // v2 fields
    public String kind = KIND_RANGE;
    public String taskType = TYPE_STUDY;
    public int plannedStudyMinutes;
    public int actualStudyMinutes;
    public boolean reviewed;
    public boolean bad;
    public long templateId = -1L;
    public String endSoundUri = "";
    public int checkYes;
    public int checkNo;
    public long check1At;
    public long check2At;
    public int actualDoingMinutes;
    public long breakSeconds;
    public long breakStartedAt;
    public long deletedAt;
    public String sourceType = "";
    public long sourceId = -1L;
    public boolean interrupted;
    public long interruptStartedAt;
    public long interruptAccumulatedMs;
    public boolean interruptResolved;
    public String interruptKind = "";
    public boolean timerMode;
    public boolean lockAlarmMinute;
    public boolean startDeferred;
    public boolean timerActive;
    public long timerStartedAt;
    public long timerAccumulatedMs;
    /** 范围学习任务真正确认开始的时间；0 表示还没点过「确认开始」。 */
    public long studyStartedAt;
}
