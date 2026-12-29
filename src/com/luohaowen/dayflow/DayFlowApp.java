package com.luohaowen.dayflow;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

public class DayFlowApp extends Application {
    public static final String CHANNEL_ID = "schedule_reminders";
    static final String CHANNEL_LOCKED = "point_locked_minute_v1";
    static final String CHANNEL_GATE = "study_start_gate_v1";
    public static final String CHANNEL_START = "start_alarm_v2";
    public static final String CHANNEL_FORCE_REVIEW = "force_review_v2";
    public static final String CHANNEL_FORCE_SERVICE = "force_review_service_v2";
    public static final String CHANNEL_CHECKIN = "checkin_reminders_v2";
    public static final String CHANNEL_GOAL = "goal_deadlines_v4";
    public static final String CHANNEL_TODO = "todo_reminders_v6";
    public static final String CHANNEL_TIMER = "quick_timer_ongoing_v1";

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(new WallpaperSettings());
        ensureChannels(this);
    }

    public static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }

        createAlarmChannel(manager, CHANNEL_GATE, "学习开始确认", "到点弹出学习确认，响铃由每个任务单独控制");
        createAlarmChannel(manager, CHANNEL_LOCKED, "一分钟定时闹钟", "首分钟以最大闹钟音量持续响铃");
        if (manager.getNotificationChannel(CHANNEL_START) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_START,
                    "开始闹钟提醒",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("日程开始时响铃提醒");
            channel.setSound(defaultAlarmUri(), alarmAttributes());
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0L, 250L, 150L, 250L});
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
            manager.createNotificationChannel(channel);
        }

        if (manager.getNotificationChannel(CHANNEL_FORCE_REVIEW) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_FORCE_REVIEW,
                    "结束复盘（响铃由应用内播放）",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("学习任务结束后强制填写认真学习时间，闹钟在填写完成前持续响铃");
            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            manager.createNotificationChannel(channel);
        }

        if (manager.getNotificationChannel(CHANNEL_FORCE_SERVICE) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_FORCE_SERVICE,
                    "结束复盘进行中",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("强制复盘进行中的常驻通知，不弹出横幅");
            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
            manager.createNotificationChannel(channel);
        }

        if (manager.getNotificationChannel(CHANNEL_TODO) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_TODO,
                    "待办日程提醒",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("在随机选中的日期和临近截止的日期提醒待办日程");
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build());
            channel.enableVibration(true);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
            manager.createNotificationChannel(channel);
        }

        if (manager.getNotificationChannel(CHANNEL_GOAL) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_GOAL,
                    "总目标到期提醒",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("有期限的总目标到期时发送普通通知提醒，不使用闹钟铃声");
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build());
            channel.enableVibration(true);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
            manager.createNotificationChannel(channel);
        }

        if (manager.getNotificationChannel(CHANNEL_TIMER) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_TIMER,
                    "计时和日程状态",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("显示计时和可选的后台日程状态");
            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
            manager.createNotificationChannel(channel);
        }

        if (manager.getNotificationChannel(CHANNEL_CHECKIN) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_CHECKIN,
                    "学习随机抽查",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("学习过程中随机弹出抽查是否在认真学习");
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build());
            channel.enableVibration(true);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
            manager.createNotificationChannel(channel);
        }
    }

    // 铃声由对应的前台服务播放，避免通知渠道再播放一遍系统铃声。
    private static void createAlarmChannel(NotificationManager manager, String id, String name, String description) {
        if (manager.getNotificationChannel(id) != null) return;
        NotificationChannel channel = new NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(description);
        channel.setSound(null, alarmAttributes());
        channel.enableVibration(true);
        channel.setVibrationPattern(new long[]{0L, 180L});
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(channel);
    }

    public static Uri defaultAlarmUri() {
        Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (uri == null) {
            uri = Settings.System.DEFAULT_ALARM_ALERT_URI;
        }
        return uri;
    }

    public static AudioAttributes alarmAttributes() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
    }

    public static String endChannelId(String soundUri) {
        if (soundUri == null || soundUri.trim().isEmpty()) {
            return "end_alarm_default_v2";
        }
        return "end_alarm_" + (soundUri.hashCode() & 0x7FFFFFFF);
    }

    public static String ensureEndChannel(Context context, String soundUri) {
        String channelId = endChannelId(soundUri);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return channelId;
        }
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return channelId;
        }
        if (manager.getNotificationChannel(channelId) == null) {
            NotificationChannel channel = new NotificationChannel(
                    channelId,
                    "结束闹钟",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("范围日程结束时响铃");
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            boolean custom = soundUri != null && !soundUri.trim().isEmpty();
            if (custom) {
                try {
                    uri = Uri.parse(soundUri);
                } catch (Exception ignored) {
                    uri = defaultAlarmUri();
                }
            }
            channel.setSound(uri, alarmAttributes());
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0L, 250L, 150L, 250L});
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
            manager.createNotificationChannel(channel);
        }
        return channelId;
    }
}
