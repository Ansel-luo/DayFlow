package com.luohaowen.dayflow;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    public static final String ACTION_REMIND = "com.luohaowen.dayflow.action.REMIND";
    public static final String ACTION_END = "com.luohaowen.dayflow.action.END";
    public static final String ACTION_CHECKIN = "com.luohaowen.dayflow.action.CHECKIN";
    public static final String ACTION_GOAL = "com.luohaowen.dayflow.action.GOAL_DEADLINE";
    public static final String ACTION_TODO = "com.luohaowen.dayflow.action.TODO_REMIND";
    public static final String ACTION_NIGHT_PLAN = "com.luohaowen.dayflow.action.NIGHT_PLAN";
    public static final String EXTRA_TODO_ID = "todo_id";
    public static final String ACTION_DISMISS = "com.luohaowen.dayflow.action.DISMISS";
    public static final String EXTRA_EVENT_ID = "event_id";
    public static final String EXTRA_GOAL_ID = "goal_id";
    public static final String EXTRA_CHECK_SLOT = "check_slot";
    public static final String EXTRA_NOTIF_ID = "notif_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        long eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }

        if (ACTION_DISMISS.equals(action)) {
            int notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 0);
            if (notifId != 0) {
                manager.cancel(notifId);
            }
            return;
        }
        if (ACTION_GOAL.equals(action)) {
            handleGoal(context, intent, manager);
            return;
        }
        if (ACTION_TODO.equals(action)) {
            handleTodo(context, intent, manager);
            return;
        }
        if (ACTION_NIGHT_PLAN.equals(action)) {
            handleNightPlan(context);
            return;
        }
        if (eventId < 0) {
            return;
        }

        Event event = EventDb.get(context).getById(eventId);
        if (event == null) {
            return;
        }
        DayFlowApp.ensureChannels(context);

        if (ACTION_REMIND.equals(action)) {
            handleStart(context, event, manager);
        } else if (ACTION_END.equals(action)) {
            handleEnd(context, event, manager);
        } else if (ACTION_CHECKIN.equals(action)) {
            int slot = intent.getIntExtra(EXTRA_CHECK_SLOT, 1);
            handleCheckin(context, event, slot, manager);
        }
    }

    private void handleStart(Context context, Event event, NotificationManager manager) {
        if (event.completed || event.timerActive || (Event.KIND_RANGE.equals(event.kind)
                && event.endAt <= System.currentTimeMillis())) {
            return;
        }
        boolean point = Event.KIND_POINT.equals(event.kind);
        if (point && Event.TYPE_STUDY.equals(event.taskType) && event.timerMode) {
            handleStudyTimerStart(context, event, manager);
            return;
        }
        if (point) {
            EventDb.get(context).setCompleted(event.id, true);
            event.completed = true;
        } else if (Event.TYPE_STUDY.equals(event.taskType)) {
            handleStartGate(context, event);
            return;
        }
        String range = TimeUtils.rangeText(event);
        String note = event.note == null ? "" : event.note.trim();
        String prefix = point ? "定时闹钟 " : "开始 ";
        String big = prefix + range + (note.isEmpty() ? "" : "\n" + note);

        boolean alarm = point || event.leadMinutes == 0;
        Intent open = alarm ? PointAlarmActivity.intent(context, event, false)
                : new Intent(context, PagerHostActivity.class)
                        .putExtra(PagerHostActivity.EXTRA_PAGE, PageNav.PAGE_MAIN)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(PagerHostActivity.EXTRA_DATE, event.date);
        PendingIntent openPending = PendingIntent.getActivity(
                context, (int) ((event.id * 20L + 6L) & 0x7FFFFFFFL), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_START)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(event.title)
                .setContentText(note.isEmpty() ? prefix + range : prefix + range + " · " + note)
                .setStyle(new Notification.BigTextStyle().bigText(big))
                .setColor(context.getColor(R.color.primary))
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_HIGH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openPending);
        if (alarm) {
            builder.setFullScreenIntent(openPending, true);
        }
        manager.notify(notificationId(event.id, 1), builder.build());
        if (alarm) {
            launchAlarm(context, open);
        }
    }

    private void launchAlarm(Context context, Intent open) {
        try {
            context.startActivity(open);
        } catch (RuntimeException denied) {
            // 系统限制直接启动时，仍可从全屏通知或横幅进入。
        }
    }

    private void sendQuickFinishedNotification(Context context, NotificationManager manager, Event event) {
        if (manager == null || event == null) {
            return;
        }
        DayFlowApp.ensureChannels(context);
        boolean study = Event.TYPE_STUDY.equals(event.taskType);
        Intent open = new Intent(context, PagerHostActivity.class)
                .putExtra(PagerHostActivity.EXTRA_PAGE, PageNav.PAGE_MAIN)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_DATE, event.date);
        PendingIntent pending = PendingIntent.getActivity(
                context, (int) ((event.id * 20L + 8L) & 0x7FFFFFFFL), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String detail = study
                ? "认真学习 " + TimeUtils.minutesText(event.actualStudyMinutes)
                : "实际做了 " + TimeUtils.minutesText(event.actualDoingMinutes);
        Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_START)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("随时任务已加入日程 · " + event.title)
                .setContentText(detail + " · 点击查看今天的日程")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "「" + event.title + "」已结束并记录：" + detail
                                + "。\n现在已加入今天的日程安排。"))
                .setColor(context.getColor(R.color.primary))
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_HIGH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pending);
        manager.notify(notificationId(event.id, 6), builder.build());
    }

    private void handleStartGate(Context context, Event event) {
        if (event.completed) {
            return;
        }
        Intent open = new Intent(context, StartGateActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(StartGateActivity.EXTRA_EVENT_ID, event.id);
        DndScheduler.sync(context);
        StartGateService.setSoundEnabled(event.remind);
        try {
            StartGateService.startForce(context, event.id);
        } catch (RuntimeException denied) {
            PendingIntent pending = PendingIntent.getActivity(context, notificationId(event.id, 1), open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            String channel = event.remind ? DayFlowApp.CHANNEL_START : DayFlowApp.CHANNEL_FORCE_REVIEW;
            context.getSystemService(NotificationManager.class).notify(notificationId(event.id, 1),
                    new Notification.Builder(context, channel)
                            .setSmallIcon(R.drawable.ic_notification)
                            .setCategory(Notification.CATEGORY_ALARM)
                            .setContentTitle(event.title)
                            .setContentText("学习时间到了，请确认开始")
                            .setAutoCancel(true)
                            .setContentIntent(pending)
                            .setFullScreenIntent(pending, true).build());
        }
        launchAlarm(context, open);
    }

    private void handleStudyTimerStart(Context context, Event event, NotificationManager manager) {
        if (event.completed) {
            return;
        }
        EventDb db = EventDb.get(context);
        event = db.startPointTimer(event.id, System.currentTimeMillis());
        if (event == null) {
            return;
        }
        StudyTimerActivity.showTimerNotification(context, event);
        if (!event.remind) {
            return;
        }
        Intent open = new Intent(context, StudyTimerActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(StudyTimerActivity.EXTRA_EVENT_ID, event.id);
        PendingIntent openPending = PendingIntent.getActivity(
                context, (int) ((event.id * 20L + 16L) & 0x7FFFFFFFL), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_START)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("计时闹钟 · " + event.title)
                .setContentText("计时已开始，点击查看")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "「" + event.title + "」已开始计时。点击可暂停或结束并填写认真学习时间。"))
                .setColor(context.getColor(R.color.primary))
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_HIGH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .setFullScreenIntent(openPending, true);
        manager.notify(notificationId(event.id, 1), builder.build());
        launchAlarm(context, open);
    }

    private void handleEnd(Context context, Event event, NotificationManager manager) {
        EventDb db = EventDb.get(context);
        long now = System.currentTimeMillis();
        if (event.endAt > now || (event.completed && event.reviewed
                && Event.TYPE_STUDY.equals(event.taskType))) {
            return;
        }
        if (Event.KIND_QUICK.equals(event.kind)) {
            db.stopExpiredBreaks(now);
            db.finishTimedEarly(event.id, now);
            Event finished = db.getById(event.id);
            ReminderScheduler.cancelAll(context, event.id);
            StartGateService.stop(context);
            CheckinService.stop(context);
            if (manager != null) {
                manager.cancel(notificationId(event.id, 8));
            }
            if (finished != null && Event.TYPE_STUDY.equals(finished.taskType)) {
                requestReview(context, finished);
            } else if (finished != null) {
                sendQuickFinishedNotification(context, manager, finished);
            }
            return;
        }
        if (!Event.KIND_RANGE.equals(event.kind)) {
            return;
        }
        if (manager != null) {
            manager.cancel(notificationId(event.id, 8));
        }
        db.stopExpiredBreaks(now);
        Event refreshed = db.getById(event.id);
        if (refreshed != null) {
            event = refreshed;
        }
        boolean study = Event.TYPE_STUDY.equals(event.taskType);
        boolean timed = study || event.timerMode || event.timerActive || event.studyStartedAt > 0;
        if (timed) {
            Event finalized = db.finalizeTimedAtEnd(event.id, now);
            if (finalized != null) {
                event = finalized;
            }
        } else if (!event.completed) {
            db.setCompleted(event.id, true);
            event.completed = true;
        }

        if (study && !event.reviewed) {
            // 到了结束时间还在开始确认页/抽查页的，先把它们停掉，让强制复盘接管。
            StartGateService.stop(context);
            CheckinService.stop(context);
            requestReview(context, event);
            return;
        }

        String channelId = DayFlowApp.ensureEndChannel(context, event.endSoundUri);
        Intent target;
        if (study) {
            target = new Intent(context, PagerHostActivity.class)
                .putExtra(PagerHostActivity.EXTRA_PAGE, PageNav.PAGE_MAIN)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(MainActivity.EXTRA_DATE, event.date);
        } else {
            target = new Intent(context, ReviewActivity.class)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(ReviewActivity.EXTRA_EVENT_ID, event.id)
                    .putExtra(ReviewActivity.EXTRA_FORCE, false);
        }
        PendingIntent targetPending = PendingIntent.getActivity(
                context, (int) ((event.id * 20L + 7L) & 0x7FFFFFFFL), target,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        int notifId = notificationId(event.id, 5);
        Notification.Builder builder = new Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(study ? "学习结束 · " + event.title : "结束闹钟 · " + event.title)
                .setContentText(study
                        ? "认真学习 " + TimeUtils.minutesText(event.actualStudyMinutes)
                        + " / 上限 " + TimeUtils.minutesText(
                        TimeUtils.effectivePlannedStudyMinutes(event, System.currentTimeMillis()))
                        : "到点自动完成，点击填写实际做了多久")
                .setStyle(new Notification.BigTextStyle().bigText(
                        event.title + "\n" + TimeUtils.rangeText(event)
                                + (study ? "\n认真学习占比 "
                                + TimeUtils.ratioText(event.actualStudyMinutes,
                                TimeUtils.effectivePlannedStudyMinutes(event, System.currentTimeMillis()))
                                : "\n其他任务不计入学习统计；点击填写实际用时。")))
                .setColor(context.getColor(R.color.primary))
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_HIGH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(targetPending);

        Intent alarm = PointAlarmActivity.intent(context, event, true);
        if (!study) {
            PendingIntent fullScreen = PendingIntent.getActivity(context, notificationId(event.id, 5),
                    alarm, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            builder.setFullScreenIntent(fullScreen, true);
            builder.addAction(0, "填写实际用时", targetPending);
        }
        PendingIntent dismiss = dismissIntent(context, event.id, notifId);
        builder.addAction(0, "知道了", dismiss);
        manager.notify(notifId, builder.build());
        if (!study) {
            launchAlarm(context, alarm);
        }
    }

    private void requestReview(Context context, Event event) {
        try {
            AlarmSoundService.startForce(context, event.id);
        } catch (RuntimeException denied) {
            postForceReviewFallback(context, event);
        }
        try {
            context.startActivity(AlarmSoundService.reviewIntent(context, event.id));
        } catch (Exception ignored) {
        }
    }

    private void postForceReviewFallback(Context context, Event event) {
        if (context == null || event == null) {
            return;
        }
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        Intent review = AlarmSoundService.reviewIntent(context, event.id);
        PendingIntent pending = PendingIntent.getActivity(
                context, (int) ((event.id * 20L + 9L) & 0x7FFFFFFFL), review,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_FORCE_REVIEW)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("结束闹钟 · " + event.title)
                .setContentText("填写认真学习时间后才会停止")
                .setStyle(new Notification.BigTextStyle().bigText("「" + event.title + "」已经到结束时间。\n点击填写认真学习时间。"))
                .setColor(context.getColor(R.color.red_dark))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .addAction(0, "去填写", pending);
        manager.notify(notificationId(event.id, 2), builder.build());
    }

    private void handleNightPlan(Context context) {
        if (!NightPlanScheduler.isEnabled(context)) {
            return;
        }
        NightPlanScheduler.sync(context);
        try {
            NightPlanService.startForce(context);
        } catch (Exception ignored) {
        }
        try {
            context.startActivity(new Intent(context, NightPlanActivity.class)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        } catch (Exception ignored) {
        }
    }

    private void handleTodo(Context context, Intent intent, NotificationManager manager) {
        long todoId = intent.getLongExtra(EXTRA_TODO_ID, -1L);
        if (todoId < 0) {
            return;
        }
        EventDb db = EventDb.get(context);
        Todo todo = db.getTodo(todoId);
        if (todo == null || todo.dueDate == null || todo.dueDate.isEmpty()) {
            return;
        }
        String today = java.time.LocalDate.now().toString();
        boolean dueToday = todo.dueDate.equals(today);
        String dates = todo.remindDates == null ? "" : todo.remindDates;
        boolean scheduledToday = false;
        for (String date : dates.split(",")) {
            if (today.equals(date.trim())) {
                scheduledToday = true;
                break;
            }
        }
        if (scheduledToday) {
            DayFlowApp.ensureChannels(context);
            Intent open = new Intent(context, TodoEditActivity.class)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(TodoEditActivity.EXTRA_TODO_ID, todoId);
            PendingIntent openPending = PendingIntent.getActivity(
                    context, (int) ((710000L + todoId) & 0x7FFFFFFFL), open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_TODO)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("待办日程提醒")
                    .setContentText(todo.title + " · 截止 " + todo.dueDate)
                    .setStyle(new Notification.BigTextStyle().bigText(
                            "「" + todo.title + "」截止日期是 " + todo.dueDate + "。"))
                    .setColor(context.getColor(R.color.amber))
                    .setCategory(Notification.CATEGORY_REMINDER)
                    .setPriority(Notification.PRIORITY_HIGH)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .setContentIntent(openPending);
            manager.notify((int) ((720000L + todoId) & 0x7FFFFFFFL), builder.build());
        }
        if (!dueToday) {
            TodoScheduler.scheduleTodo(context, todo);
        }
    }

    private void handleGoal(Context context, Intent intent, NotificationManager manager) {
        return;
    }

    private void legacyHandleGoal(Context context, Intent intent, NotificationManager manager) {
        long goalId = intent.getLongExtra(EXTRA_GOAL_ID, -1L);
        if (goalId < 0) {
            return;
        }
        EventDb db = EventDb.get(context);
        Goal goal = db.getGoal(goalId);
        if (goal == null || goal.targetDate == null || goal.targetDate.trim().isEmpty()) {
            return;
        }
        DayFlowApp.ensureChannels(context);
        Intent open = new Intent(context, GoalActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, (int) ((800000L + goalId) & 0x7FFFFFFFL), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_GOAL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("总目标到期提醒")
                .setContentText(goal.title)
                .setStyle(new Notification.BigTextStyle().bigText(
                        "「" + goal.title + "」目标日期已到（" + goal.targetDate + "）。"))
                .setColor(context.getColor(R.color.amber))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setPriority(Notification.PRIORITY_HIGH)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(openPending);
        manager.notify((int) ((800000L + goalId) & 0x7FFFFFFFL), builder.build());
        db.markGoalNotified(goalId, goal.targetDate);
    }

    private void handleCheckin(Context context, Event event, int slot, NotificationManager manager) {
        boolean timedKind = Event.KIND_RANGE.equals(event.kind)
                || Event.KIND_QUICK.equals(event.kind);
        if (event.completed || !timedKind
                || !Event.TYPE_STUDY.equals(event.taskType)) {
            return;
        }
        if (event.studyStartedAt <= 0 || !event.timerActive || event.timerStartedAt <= 0) {
            return;
        }
        if (event.breakStartedAt > 0) {
            return;
        }
        int notifId = checkinNotificationId(event.id, slot);
        Intent checkin = new Intent(context, CheckinActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(CheckinActivity.EXTRA_EVENT_ID, event.id)
                .putExtra(CheckinActivity.EXTRA_SLOT, slot)
                .putExtra(CheckinActivity.EXTRA_NOTIF_ID, notifId);
        PendingIntent pending = PendingIntent.getActivity(
                context, (int) ((event.id * 20L + 10L + slot) & 0x7FFFFFFFL), checkin,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = new Notification.Builder(context, DayFlowApp.CHANNEL_CHECKIN)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("抽查：你刚才在认真学习吗？")
                .setContentText(event.title + " · " + TimeUtils.rangeText(event))
                .setStyle(new Notification.BigTextStyle().bigText(
                        "「" + event.title + "」随机抽查：\n你刚才在认真学习吗？"))
                .setColor(context.getColor(R.color.primary))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setPriority(Notification.PRIORITY_HIGH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .addAction(0, "现在回答", pending);
        manager.notify(notifId, builder.build());
        try {
            CheckinService.startForce(context, event.id, slot, notifId);
        } catch (Exception ignored) {
            try {
                context.startActivity(checkin);
            } catch (Exception alsoIgnored) {
            }
        }
    }

    public static int checkinNotificationId(long eventId, int slot) {
        return notificationId(eventId, 5 + Math.max(1, slot));
    }

    public static int notificationId(long eventId, int slot) {
        return (int) (((eventId * 100L + slot) & 0x7FFFFFFL) + 100000L);
    }

    private PendingIntent dismissIntent(Context context, long eventId, int notifId) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_DISMISS);
        intent.putExtra(EXTRA_EVENT_ID, eventId);
        intent.putExtra(EXTRA_NOTIF_ID, notifId);
        return PendingIntent.getBroadcast(
                context, (int) ((eventId * 20L + 18L) & 0x7FFFFFFFL), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
