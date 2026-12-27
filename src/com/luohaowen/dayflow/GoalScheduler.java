package com.luohaowen.dayflow;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.List;

final class GoalScheduler {
    private GoalScheduler() {
    }

    // 总目标已不再带期限，保留旧入口用于取消历史遗留的到期提醒。
    static void scheduleGoal(Context context, Goal goal) {
        if (goal != null) {
            cancelGoal(context, goal.id);
        }
    }

    static void cancelGoal(Context context, long goalId) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null && goalId >= 0) {
            alarmManager.cancel(pendingIntent(context, goalId));
        }
    }

    static void rescheduleAll(Context context) {
        cancelAllGoals(context);
    }

    static void cancelAllGoals(Context context) {
        List<Goal> goals = EventDb.get(context).getGoals();
        for (Goal goal : goals) {
            cancelGoal(context, goal.id);
        }
    }

    private static PendingIntent pendingIntent(Context context, long goalId) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_GOAL);
        intent.putExtra(ReminderReceiver.EXTRA_GOAL_ID, goalId);
        return PendingIntent.getBroadcast(
                context,
                (int) ((900000L + goalId) & 0x7FFFFFFFL),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
