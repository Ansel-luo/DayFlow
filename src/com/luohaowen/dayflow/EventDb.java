package com.luohaowen.dayflow;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class EventDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "dayflow.db";
    private static final int DB_VERSION = 11;
    private static final String TABLE = "events";
    private static final String TABLE_TEMPLATES = "templates";
    private static final String TABLE_GOALS = "goals";
    private static final String TABLE_UNPLANNED = "unplanned";
    private static final String TABLE_TODOS = "todos";

    private final Context app;
    private static EventDb instance;

    private EventDb(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        app = context.getApplicationContext();
    }

    private void scheduleChanged() {
        ScheduleService.refreshIfRunning();
        if (DndScheduler.isEnabled(app)) {
            DndScheduler.sync(app);
        }
    }

    public static synchronized EventDb get(Context context) {
        if (instance == null) {
            instance = new EventDb(context);
        }
        return instance;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "title TEXT NOT NULL,"
                + "note TEXT NOT NULL DEFAULT '',"
                + "date TEXT NOT NULL,"
                + "start_at INTEGER NOT NULL,"
                + "end_at INTEGER NOT NULL,"
                + "remind INTEGER NOT NULL DEFAULT 1,"
                + "lead_minutes INTEGER NOT NULL DEFAULT 0,"
                + "completed INTEGER NOT NULL DEFAULT 0,"
                + "reminded INTEGER NOT NULL DEFAULT 0,"
                + "kind TEXT NOT NULL DEFAULT 'range',"
                + "task_type TEXT NOT NULL DEFAULT 'other',"
                + "planned_study_minutes INTEGER NOT NULL DEFAULT 0,"
                + "actual_study_minutes INTEGER NOT NULL DEFAULT 0,"
                + "reviewed INTEGER NOT NULL DEFAULT 1,"
                + "bad INTEGER NOT NULL DEFAULT 0,"
                + "template_id INTEGER NOT NULL DEFAULT -1,"
                + "end_sound_uri TEXT NOT NULL DEFAULT '',"
                + "check_yes INTEGER NOT NULL DEFAULT 0,"
                + "check_no INTEGER NOT NULL DEFAULT 0,"
                + "check1_at INTEGER NOT NULL DEFAULT 0,"
                + "check2_at INTEGER NOT NULL DEFAULT 0,"
                + "actual_doing_minutes INTEGER NOT NULL DEFAULT 0,"
                + "break_seconds INTEGER NOT NULL DEFAULT 0,"
                + "break_started_at INTEGER NOT NULL DEFAULT 0,"
                + "deleted_at INTEGER NOT NULL DEFAULT 0,"
                + "source_type TEXT NOT NULL DEFAULT '',"
                + "source_id INTEGER NOT NULL DEFAULT -1,"
                + "interrupted INTEGER NOT NULL DEFAULT 0,"
                + "interrupt_started_at INTEGER NOT NULL DEFAULT 0,"
                + "interrupt_accumulated_ms INTEGER NOT NULL DEFAULT 0,"
                + "interrupt_resolved INTEGER NOT NULL DEFAULT 0,"
                + "interrupt_kind TEXT NOT NULL DEFAULT '',"
                + "timer_mode INTEGER NOT NULL DEFAULT 0,"
                + "timer_active INTEGER NOT NULL DEFAULT 0,"
                + "timer_started_at INTEGER NOT NULL DEFAULT 0,"
                + "timer_accumulated_ms INTEGER NOT NULL DEFAULT 0,"
                + "study_started_at INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE INDEX idx_events_date ON " + TABLE + " (date)");
        createExtraTables(db);
        createPlanRecords(db);
        addAlarmOptions(db);
    }

    private void addAlarmOptions(SQLiteDatabase db) {
        addColumn(db, "lock_alarm_minute", "INTEGER NOT NULL DEFAULT 0");
        addColumn(db, "start_deferred", "INTEGER NOT NULL DEFAULT 0");
    }

    private void createPlanRecords(SQLiteDatabase db) {
        addColumn(db, "plan_kind", "TEXT NOT NULL DEFAULT ''");
        addColumn(db, "plan_title", "TEXT NOT NULL DEFAULT ''");
        addColumn(db, "plan_date", "TEXT NOT NULL DEFAULT ''");
        addColumn(db, "plan_start_at", "INTEGER NOT NULL DEFAULT 0");
        addColumn(db, "plan_end_at", "INTEGER NOT NULL DEFAULT 0");
        addColumn(db, "was_bad", "INTEGER NOT NULL DEFAULT 0");
        addColumn(db, "moved_to", "INTEGER NOT NULL DEFAULT 0");
        addColumn(db, "moved_at", "INTEGER NOT NULL DEFAULT 0");
        db.execSQL("CREATE TABLE daily_reviews (date TEXT PRIMARY KEY, reflection TEXT NOT NULL,"
                + " adjustment TEXT NOT NULL, confirmed_at INTEGER NOT NULL)");
    }

    private void createExtraTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_TEMPLATES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "title TEXT NOT NULL,"
                + "task_type TEXT NOT NULL DEFAULT 'study',"
                + "plan_minutes INTEGER NOT NULL DEFAULT 60"
                + ")");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_GOALS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "title TEXT NOT NULL,"
                + "target_date TEXT NOT NULL DEFAULT '',"
                + "created_at INTEGER NOT NULL DEFAULT 0,"
                + "last_notified_date TEXT NOT NULL DEFAULT ''"
                + ")");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_UNPLANNED + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "title TEXT NOT NULL,"
                + "created_at INTEGER NOT NULL DEFAULT 0,"
                + "deleted_at INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_TODOS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "title TEXT NOT NULL,"
                + "due_date TEXT NOT NULL,"
                + "created_at INTEGER NOT NULL DEFAULT 0,"
                + "deleted_at INTEGER NOT NULL DEFAULT 0,"
                + "remind_dates TEXT NOT NULL DEFAULT ''"
                + ")");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            addColumn(db, "kind", "TEXT NOT NULL DEFAULT 'range'");
            addColumn(db, "task_type", "TEXT NOT NULL DEFAULT 'other'");
            addColumn(db, "planned_study_minutes", "INTEGER NOT NULL DEFAULT 0");
            addColumn(db, "actual_study_minutes", "INTEGER NOT NULL DEFAULT 0");
            addColumn(db, "reviewed", "INTEGER NOT NULL DEFAULT 1");
            addColumn(db, "bad", "INTEGER NOT NULL DEFAULT 0");
            addColumn(db, "template_id", "INTEGER NOT NULL DEFAULT -1");
            addColumn(db, "end_sound_uri", "TEXT NOT NULL DEFAULT ''");
            addColumn(db, "check_yes", "INTEGER NOT NULL DEFAULT 0");
            addColumn(db, "check_no", "INTEGER NOT NULL DEFAULT 0");
            addColumn(db, "check1_at", "INTEGER NOT NULL DEFAULT 0");
            addColumn(db, "check2_at", "INTEGER NOT NULL DEFAULT 0");
            addColumn(db, "actual_doing_minutes", "INTEGER NOT NULL DEFAULT 0");
            createExtraTables(db);
        }
        if (oldVersion < 3) {
            createExtraTables(db);
            migrateOldGoal(db);
        }
        if (oldVersion < 4) {
            addColumnIfMissing(db, TABLE, "break_seconds", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "break_started_at", "INTEGER NOT NULL DEFAULT 0");
            createExtraTables(db);
            addColumnIfMissing(db, TABLE_GOALS, "last_notified_date", "TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 5) {
            addColumnIfMissing(db, TABLE, "deleted_at", "INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 6) {
            addColumnIfMissing(db, TABLE, "source_type", "TEXT NOT NULL DEFAULT ''");
            addColumnIfMissing(db, TABLE, "source_id", "INTEGER NOT NULL DEFAULT -1");
            createExtraTables(db);
            addColumnIfMissing(db, TABLE_UNPLANNED, "deleted_at", "INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 7) {
            addColumnIfMissing(db, TABLE, "interrupted", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "interrupt_started_at", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "interrupt_accumulated_ms", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "interrupt_resolved", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "interrupt_kind", "TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 8) {
            addColumnIfMissing(db, TABLE, "timer_mode", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "timer_active", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "timer_started_at", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(db, TABLE, "timer_accumulated_ms", "INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 9) {
            addColumnIfMissing(db, TABLE, "study_started_at", "INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 10) {
            createPlanRecords(db);
            // 旧版执行时曾覆写起止时间。仅将升级时尚未执行的安排作为计划基线。
            db.execSQL("UPDATE events SET was_bad = bad");
            db.execSQL("UPDATE events SET plan_kind = kind, plan_title = title, plan_date = date,"
                    + " plan_start_at = start_at, plan_end_at = end_at"
                    + " WHERE completed = 0 AND study_started_at = 0 AND timer_active = 0"
                    + " AND timer_accumulated_ms = 0 AND kind != 'quick'");
        }
        if (oldVersion < 11) {
            addAlarmOptions(db);
        }
    }

    private void addColumnIfMissing(SQLiteDatabase db, String table, String column, String definition) {
        try (Cursor cursor = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int nameIndex = cursor.getColumnIndex("name");
            while (cursor.moveToNext()) {
                if (column.equals(cursor.getString(nameIndex))) {
                    return;
                }
            }
        }
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    private boolean tableExists(SQLiteDatabase db, String name) {
        try (Cursor cursor = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                new String[]{name})) {
            return cursor.moveToFirst();
        }
    }

    private void migrateOldGoal(SQLiteDatabase db) {
        if (!tableExists(db, "goal")) {
            return;
        }
        try (Cursor cursor = db.query("goal", new String[]{"title", "target_date"}, null, null, null, null, null)) {
            while (cursor.moveToNext()) {
                ContentValues values = new ContentValues();
                values.put("title", cursor.getString(0));
                values.put("target_date", cursor.getString(1) == null ? "" : cursor.getString(1));
                values.put("created_at", System.currentTimeMillis());
                db.insert(TABLE_GOALS, null, values);
            }
        } catch (Exception ignored) {
        }
        db.execSQL("DROP TABLE IF EXISTS goal");
    }

    private void addColumn(SQLiteDatabase db, String column, String definition) {
        db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN " + column + " " + definition);
    }

    private ContentValues valuesOf(Event event) {
        ContentValues values = new ContentValues();
        values.put("title", event.title);
        values.put("note", event.note == null ? "" : event.note);
        values.put("date", event.date);
        values.put("start_at", event.startAt);
        values.put("end_at", event.endAt);
        values.put("remind", event.remind ? 1 : 0);
        values.put("lead_minutes", event.leadMinutes);
        values.put("completed", event.completed ? 1 : 0);
        values.put("kind", event.kind == null ? Event.KIND_RANGE : event.kind);
        values.put("task_type", event.taskType == null ? Event.TYPE_OTHER : event.taskType);
        values.put("planned_study_minutes", event.plannedStudyMinutes);
        values.put("actual_study_minutes", event.actualStudyMinutes);
        values.put("reviewed", event.reviewed ? 1 : 0);
        values.put("bad", event.bad ? 1 : 0);
        values.put("template_id", event.templateId);
        values.put("end_sound_uri", event.endSoundUri == null ? "" : event.endSoundUri);
        values.put("check_yes", event.checkYes);
        values.put("check_no", event.checkNo);
        values.put("check1_at", event.check1At);
        values.put("check2_at", event.check2At);
        values.put("actual_doing_minutes", event.actualDoingMinutes);
        values.put("break_seconds", event.breakSeconds);
        values.put("break_started_at", event.breakStartedAt);
        values.put("deleted_at", event.deletedAt);
        values.put("source_type", event.sourceType == null ? "" : event.sourceType);
        values.put("source_id", event.sourceId);
        values.put("interrupted", event.interrupted ? 1 : 0);
        values.put("interrupt_started_at", event.interruptStartedAt);
        values.put("interrupt_accumulated_ms", event.interruptAccumulatedMs);
        values.put("interrupt_resolved", event.interruptResolved ? 1 : 0);
        values.put("interrupt_kind", event.interruptKind == null ? "" : event.interruptKind);
        values.put("timer_mode", event.timerMode ? 1 : 0);
        values.put("lock_alarm_minute", event.lockAlarmMinute ? 1 : 0);
        values.put("start_deferred", event.startDeferred ? 1 : 0);
        values.put("timer_active", event.timerActive ? 1 : 0);
        values.put("timer_started_at", event.timerStartedAt);
        values.put("timer_accumulated_ms", event.timerAccumulatedMs);
        values.put("study_started_at", event.studyStartedAt);
        return values;
    }

    private long insertPlan(SQLiteDatabase db, Event event) {
        ContentValues values = valuesOf(event);
        values.put("reminded", 0);
        values.put("plan_kind", event.kind);
        values.put("plan_title", event.title);
        values.put("plan_date", event.date);
        values.put("plan_start_at", event.startAt);
        values.put("plan_end_at", event.endAt);
        return db.insertOrThrow(TABLE, null, values);
    }

    public long insert(Event event) {
        return savePlan(event, 0, System.currentTimeMillis());
    }

    /** 先插入新计划，再链接旧记录。两步在同一事务内完成，取消编辑不会改动原任务。 */
    boolean reschedule(Event event, long now) {
        return savePlan(event, event.id, now) > 0;
    }

    private long savePlan(Event event, long previousId, long now) {
        SQLiteDatabase db = getWritableDatabase();
        long id;
        db.beginTransaction();
        try {
            // 被标记失败的待办或未计划任务会回到来源列表。从那里再次安排也要串起历史。
            if (previousId == 0 && event.sourceId > 0 && !event.sourceType.isEmpty()) {
                try (Cursor c = db.query(TABLE, new String[]{"id"},
                        "source_type = ? AND source_id = ? AND bad = 1 AND deleted_at = 0"
                                + " AND moved_to = 0 AND timer_active = 0"
                                + " AND (interrupted = 0 OR interrupt_resolved = 1)"
                                + " AND NOT (completed = 1 AND reviewed = 0 AND"
                                + " (reminded = 1 OR timer_accumulated_ms > 0))",
                        new String[]{event.sourceType, String.valueOf(event.sourceId)},
                        null, null, "id DESC", "1")) {
                    if (c.moveToFirst()) previousId = c.getLong(0);
                }
            }
            id = insertPlan(db, event);
            if (previousId > 0) {
                ContentValues link = new ContentValues();
                link.put("moved_to", id);
                link.put("moved_at", now);
                if (db.update(TABLE, link, "id = ? AND moved_to = 0 AND deleted_at = 0"
                        + " AND timer_active = 0", new String[]{String.valueOf(previousId)}) != 1) {
                    return -1L;
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (previousId > 0) {
            ReminderScheduler.cancelAll(app, previousId);
            StartGateService.stop(app, previousId);
            android.app.NotificationManager notifications = app.getSystemService(android.app.NotificationManager.class);
            // 旧日程的开始、复盘、结束、两次抽查以及计时通知都不再可操作。
            for (int slot : new int[]{1, 2, 5, 6, 7, 8}) {
                notifications.cancel(ReminderReceiver.notificationId(previousId, slot));
            }
        }
        event.id = id;
        event.reminded = false;
        event.wasBad = false;
        event.planKind = event.kind;
        event.planTitle = event.title;
        event.planDate = event.date;
        event.planStartAt = event.startAt;
        event.planEndAt = event.endAt;
        scheduleChanged();
        return id;
    }

    public void update(Event event) {
        ContentValues values = valuesOf(event);
        values.put("reminded", 0);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0",
                new String[]{String.valueOf(event.id)});
        event.reminded = false;
        scheduleChanged();
    }

    public void delete(long id) {
        getWritableDatabase().delete(TABLE, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    public void softDelete(long id, long now) {
        StartGateService.stop(app, id);
        ContentValues values = new ContentValues();
        values.put("deleted_at", now);
        getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at = 0 AND moved_to = 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    public void restore(long id) {
        ContentValues values = new ContentValues();
        values.put("deleted_at", 0);
        getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at > 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    public List<Event> getDeletedEvents() {
        List<Event> events = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null, "deleted_at > 0", null,
                null, null, "deleted_at DESC, id DESC")) {
            while (cursor.moveToNext()) {
                events.add(read(cursor));
            }
        }
        return events;
    }

    public void setCompleted(long id, boolean completed) {
        ContentValues values = new ContentValues();
        values.put("completed", completed ? 1 : 0);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    public void autoCompletePast(long now) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("completed", 1);
        // 设备关机或漏发结束广播时，也要停止计时，不能让已到期的学习仍显示在通知栏。
        String expired = "bad = 0 AND completed = 0 AND kind = 'range' AND end_at <= ? AND deleted_at = 0 AND moved_to = 0";
        String[] args = {String.valueOf(now)};
        List<Long> timers = new ArrayList<>();
        try (Cursor cursor = db.query(TABLE, new String[]{"id"}, expired + " AND (task_type = 'study' OR timer_active = 1)",
                args, null, null, null)) {
            while (cursor.moveToNext()) {
                timers.add(cursor.getLong(0));
            }
        }
        for (long id : timers) {
            finalizeTimedAtEnd(id, now);
            app.getSystemService(android.app.NotificationManager.class)
                    .cancel(ReminderReceiver.notificationId(id, 8));
        }
        if (db.update(TABLE, values, expired, args) > 0) {
            scheduleChanged();
        }
    }

    long pendingTimerReview() {
        try (Cursor cursor = getReadableDatabase().query(TABLE, new String[]{"id"},
                "kind = 'range' AND task_type = 'study' AND completed = 1 AND reviewed = 0 "
                        + "AND deleted_at = 0 AND moved_to = 0 AND (reminded = 1 OR timer_accumulated_ms > 0)",
                null, null, null, "end_at DESC", "1")) {
            return cursor.moveToFirst() ? cursor.getLong(0) : -1L;
        }
    }

    public void updateStudyReview(long id, int minutes, boolean clearBad) {
        ContentValues values = new ContentValues();
        values.put("actual_study_minutes", Math.max(0, minutes));
        values.put("reviewed", 1);
        if (minutes == 0) values.put("was_bad", 1);
        if (clearBad) {
            values.put("bad", 0);
        }
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    public void updateDoingMinutes(long id, int minutes) {
        ContentValues values = new ContentValues();
        values.put("actual_doing_minutes", Math.max(0, minutes));
        if (minutes > 0) {
            values.put("bad", 0);
        }
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    // 左滑和恢复共用同一条来源记录。没有来源的日程首次左滑才创建未计划任务。
    Event toggleUnfinished(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Event e = getById(id);
            if (e == null || e.timerActive || (e.bad && StudyStats.needsReview(e))) return null;
            if (e.bad) {
                clearBad(id);
                consumeSource(e);
            } else {
                markBad(id);
                String source = "todo".equals(e.sourceType) ? TABLE_TODOS : TABLE_UNPLANNED;
                ContentValues restore = new ContentValues();
                restore.put("deleted_at", 0);
                if (e.sourceId <= 0 || e.sourceType.isEmpty() ||
                        db.update(source, restore, "id = ?", new String[]{String.valueOf(e.sourceId)}) == 0) {
                    ContentValues link = new ContentValues();
                    link.put("source_type", "unplanned");
                    link.put("source_id", insertUnplannedTask(e.title));
                    db.update(TABLE, link, "id = ?", new String[]{String.valueOf(id)});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        scheduleChanged();
        return getById(id);
    }

    public void markBad(long id) {
        ContentValues values = new ContentValues();
        values.put("bad", 1);
        values.put("was_bad", 1);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    public void clearBad(long id) {
        ContentValues values = new ContentValues();
        values.put("bad", 0);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    public void startBreak(long id, long now) {
        ContentValues values = new ContentValues();
        values.put("break_started_at", now);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    public void stopBreak(long id, long now) {
        Event event = getById(id);
        if (event == null || event.breakStartedAt <= 0) {
            return;
        }
        long end = event.endAt > 0 ? Math.min(now, event.endAt) : now;
        long elapsed = Math.max(0L, end - event.breakStartedAt) / 1000L;
        ContentValues values = new ContentValues();
        values.put("break_seconds", event.breakSeconds + elapsed);
        values.put("break_started_at", 0);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    public void stopAllBreaks(long now) {
        stopBreaks(now, false);
    }

    public void stopExpiredBreaks(long now) {
        stopBreaks(now, true);
    }

    private void stopBreaks(long now, boolean onlyExpired) {
        List<Long> ids = new ArrayList<>();
        String selection = onlyExpired
                ? "break_started_at > 0 AND end_at <= ? AND deleted_at = 0 AND moved_to = 0"
                : "break_started_at > 0 AND deleted_at = 0 AND moved_to = 0";
        String[] args = onlyExpired ? new String[]{String.valueOf(now)} : null;
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, new String[]{"id"}, selection, args, null, null, null)) {
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0));
            }
        }
        for (Long id : ids) {
            stopBreak(id, now);
        }
    }

    public List<Event> getUnfinishedScheduled(long now) {
        List<Event> events = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null,
                "deleted_at = 0 AND moved_to = 0 AND kind IN ('range','point') AND timer_active = 0 AND (bad = 1 OR (completed = 0 AND end_at <= ?))",
                new String[]{String.valueOf(now)},
                null, null, "start_at DESC, id DESC")) {
            while (cursor.moveToNext()) {
                events.add(read(cursor));
            }
        }
        return events;
    }

    public void resolveUnfinished(long id) {
        ContentValues values = new ContentValues();
        values.put("bad", 0);
        values.put("completed", 1);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    // ---------- unplanned tasks ----------

    public List<UnplannedTask> getUnplannedTasks() {
        return getUnplannedTasksWhere("deleted_at = 0", "created_at DESC, id DESC");
    }

    public List<UnplannedTask> getDeletedUnplannedTasks() {
        return getUnplannedTasksWhere("deleted_at > 0", "deleted_at DESC, id DESC");
    }

    private List<UnplannedTask> getUnplannedTasksWhere(String selection, String orderBy) {
        List<UnplannedTask> list = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_UNPLANNED, null, selection, null, null, null, orderBy)) {
            while (cursor.moveToNext()) {
                UnplannedTask task = new UnplannedTask();
                task.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                task.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
                task.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
                task.deletedAt = cursor.getLong(cursor.getColumnIndexOrThrow("deleted_at"));
                list.add(task);
            }
        }
        return list;
    }

    public void softDeleteUnplanned(long id, long now) {
        ContentValues values = new ContentValues();
        values.put("deleted_at", now);
        getWritableDatabase().update(TABLE_UNPLANNED, values,
                "id = ? AND deleted_at = 0", new String[]{String.valueOf(id)});
    }

    public void restoreUnplanned(long id) {
        ContentValues values = new ContentValues();
        values.put("deleted_at", 0);
        getWritableDatabase().update(TABLE_UNPLANNED, values,
                "id = ? AND deleted_at > 0", new String[]{String.valueOf(id)});
    }

    public List<Todo> getTodos() {
        return getTodosWhere("deleted_at = 0", "due_date ASC, id DESC");
    }

    public List<Todo> getDeletedTodos() {
        return getTodosWhere("deleted_at > 0", "deleted_at DESC, id DESC");
    }

    private List<Todo> getTodosWhere(String selection, String orderBy) {
        List<Todo> list = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_TODOS, null, selection, null, null, null, orderBy)) {
            while (cursor.moveToNext()) {
                list.add(readTodo(cursor));
            }
        }
        return list;
    }

    public Todo getTodo(long id) {
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_TODOS, null, "id = ? AND deleted_at = 0",
                new String[]{String.valueOf(id)}, null, null, null)) {
            if (cursor.moveToFirst()) {
                return readTodo(cursor);
            }
        }
        return null;
    }

    public long insertTodo(Todo todo) {
        ContentValues values = new ContentValues();
        values.put("title", todo.title);
        values.put("due_date", todo.dueDate);
        values.put("created_at", todo.createdAt > 0 ? todo.createdAt : System.currentTimeMillis());
        values.put("deleted_at", 0);
        values.put("remind_dates", todo.remindDates == null ? "" : todo.remindDates);
        long id = getWritableDatabase().insertOrThrow(TABLE_TODOS, null, values);
        todo.id = id;
        return id;
    }

    public void updateTodo(Todo todo) {
        ContentValues values = new ContentValues();
        values.put("title", todo.title);
        values.put("due_date", todo.dueDate);
        values.put("remind_dates", todo.remindDates == null ? "" : todo.remindDates);
        getWritableDatabase().update(TABLE_TODOS, values, "id = ? AND deleted_at = 0",
                new String[]{String.valueOf(todo.id)});
    }

    public void softDeleteTodo(long id, long now) {
        ContentValues values = new ContentValues();
        values.put("deleted_at", now);
        getWritableDatabase().update(TABLE_TODOS, values,
                "id = ? AND deleted_at = 0", new String[]{String.valueOf(id)});
    }

    public void restoreTodo(long id) {
        ContentValues values = new ContentValues();
        values.put("deleted_at", 0);
        getWritableDatabase().update(TABLE_TODOS, values,
                "id = ? AND deleted_at > 0", new String[]{String.valueOf(id)});
    }

    private Todo readTodo(Cursor cursor) {
        Todo todo = new Todo();
        todo.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        todo.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
        todo.dueDate = cursor.getString(cursor.getColumnIndexOrThrow("due_date"));
        todo.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
        todo.deletedAt = cursor.getLong(cursor.getColumnIndexOrThrow("deleted_at"));
        todo.remindDates = cursor.getString(cursor.getColumnIndexOrThrow("remind_dates"));
        return todo;
    }

    public void restoreSource(Event event) {
        if (event == null || event.sourceId <= 0) {
            return;
        }
        if ("unplanned".equals(event.sourceType)) {
            restoreUnplanned(event.sourceId);
        } else if ("todo".equals(event.sourceType)) {
            restoreTodo(event.sourceId);
        }
    }

    /** 日程重新回到已计划状态时，把被恢复出来的待办/未计划来源再次隐藏。 */
    public void consumeSource(Event event) {
        if (event == null || event.sourceId <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if ("unplanned".equals(event.sourceType)) {
            softDeleteUnplanned(event.sourceId, now);
        } else if ("todo".equals(event.sourceType)) {
            softDeleteTodo(event.sourceId, now);
        }
    }

    public void setStartRemind(long id, boolean enabled) {
        ContentValues values = new ContentValues();
        values.put("remind", enabled ? 1 : 0);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    boolean deferStudyStart(long id, long now) {
        ContentValues values = new ContentValues();
        values.put("start_deferred", 1);
        return getWritableDatabase().update(TABLE, values,
                "id = ? AND kind = 'range' AND task_type = 'study' AND start_at <= ? AND end_at > ?"
                        + " AND study_started_at = 0 AND completed = 0 AND bad = 0 AND moved_to = 0 AND deleted_at = 0",
                new String[]{String.valueOf(id), String.valueOf(now), String.valueOf(now)}) == 1;
    }

    /** 普通范围任务提前开始，同样只改实际起点，保留原计划和结束时间。 */
    Event startOtherEarly(long id, long now) {
        ContentValues values = new ContentValues();
        values.put("start_at", now);
        values.put("date", TimeUtils.localDate(now).toString());
        if (getWritableDatabase().update(TABLE, values, "id = ? AND kind = 'range' AND task_type = 'other'"
                + " AND start_at > ? AND completed = 0 AND bad = 0 AND deleted_at = 0 AND moved_to = 0",
                new String[]{String.valueOf(id), String.valueOf(now)}) != 1) return null;
        scheduleChanged();
        return getById(id);
    }

    /**
     * 通过学习任务的数学确认后，真正的学习从此刻才开始。
     * 日程的显示开始时间也同步改到此刻；保留原定结束时间。
     */
    public Event confirmStudyStart(long id, long now) {
        Event event = getById(id);
        if (event == null || !StudyStats.isStudy(event) || event.completed || event.bad
                || event.endAt <= now || event.studyStartedAt > 0) {
            return null;
        }
        ContentValues values = new ContentValues();
        values.put("date", TimeUtils.localDate(now).toString());
        values.put("start_at", now);
        values.put("study_started_at", now);
        values.put("start_deferred", 0);
        values.put("completed", 0);
        values.put("bad", 0);
        values.put("reviewed", 0);
        values.put("break_seconds", 0);
        values.put("break_started_at", 0);
        values.put("timer_active", 1);
        values.put("timer_started_at", now);
        values.put("timer_accumulated_ms", 0);
        if (getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at = 0 AND moved_to = 0"
                        + " AND completed = 0 AND bad = 0 AND study_started_at = 0",
                new String[]{String.valueOf(id)}) != 1) return null;
        scheduleChanged();
        return getById(id);
    }

    public Event postponeTimedEnd(long id, long extraMs) {
        Event event = getById(id);
        if (event == null) {
            return null;
        }
        long safeExtra = Math.max(60_000L, extraMs);
        long baseEnd = Math.max(event.endAt, System.currentTimeMillis());
        ContentValues values = new ContentValues();
        values.put("end_at", baseEnd + safeExtra);
        if (event.planKind.isEmpty() && Event.TYPE_STUDY.equals(event.taskType)) {
            // 兼容升级时正在计时、没有计划快照的范围任务。
            values.put("planned_study_minutes", event.plannedStudyMinutes + TimeUtils.elapsedMinutes(safeExtra));
        }
        getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at = 0 AND moved_to = 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
        return getById(id);
    }

    /** 学习计时只提供复盘上限，必须由用户填写真正的学习分钟数。 */
    public int finishTimedEarly(long id, long now) {
        Event event = getById(id);
        if (event == null || event.completed) {
            return 0;
        }
        boolean study = Event.TYPE_STUDY.equals(event.taskType);
        long elapsedMs = TimeUtils.timerElapsedMs(event, now);
        int minutes = TimeUtils.elapsedMinutes(elapsedMs);
        ContentValues values = new ContentValues();
        values.put("kind", Event.KIND_RANGE);
        values.put("end_at", Math.max(event.startAt, now));
        values.put("completed", 1);
        values.put("reviewed", study ? 0 : 1);
        values.put("reminded", study ? 1 : 0);
        values.put("timer_active", 0);
        values.put("timer_started_at", 0);
        values.put("timer_accumulated_ms", elapsedMs);
        values.put("timer_mode", 0);
        values.put("bad", 0);
        if (study) {
            values.put("actual_study_minutes", 0);
            if (!Event.KIND_RANGE.equals(event.kind)) {
                values.put("planned_study_minutes", minutes);
                // 兼容旧版已在计时但没有写入确认时间的定时闹钟。
                if (event.studyStartedAt <= 0) {
                    values.put("study_started_at", event.startAt);
                }
            }
        } else {
            values.put("actual_doing_minutes", Math.max(0, minutes));
        }
        getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at = 0 AND moved_to = 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
        return Math.max(0, minutes);
    }

    /**
     * 到结束时间收口计时。学习任务仍然进入强制复盘；
     * 如果从未确认开始，则实际学习分钟只能是 0，由复盘页锁定。
     */
    public Event finalizeTimedAtEnd(long id, long now) {
        Event event = getById(id);
        if (event == null || event.completed || event.bad) {
            return event;
        }
        long elapsed = TimeUtils.timerElapsedMs(event, Math.min(now, event.endAt));
        int minutes = TimeUtils.elapsedMinutes(elapsed);
        ContentValues values = new ContentValues();
        values.put("completed", 1);
        values.put("timer_active", 0);
        values.put("timer_started_at", 0);
        values.put("timer_accumulated_ms", elapsed);
        if (Event.TYPE_STUDY.equals(event.taskType)) {
            values.put("actual_study_minutes", 0);
            values.put("reviewed", 0);
            // 即便未确认开始、计时为零，也要在重叠闹钟结束后依次补完复盘。
            values.put("reminded", 1);
        } else {
            values.put("actual_doing_minutes", Math.max(0, minutes));
        }
        getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at = 0 AND moved_to = 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
        return getById(id);
    }

    public void startInterrupt(long id, long now) {
        ContentValues values = new ContentValues();
        values.put("interrupted", 1);
        values.put("interrupt_started_at", now);
        values.put("interrupt_accumulated_ms", 0);
        values.put("interrupt_resolved", 0);
        values.put("interrupt_kind", "");
        getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at = 0 AND moved_to = 0",
                new String[]{String.valueOf(id)});
    }

    public void pauseInterrupt(long id, long now) {
        Event event = getById(id);
        if (event == null || !event.interrupted || event.interruptStartedAt <= 0) {
            return;
        }
        long accumulated = event.interruptAccumulatedMs
                + Math.max(0L, now - event.interruptStartedAt);
        ContentValues values = new ContentValues();
        values.put("interrupt_started_at", 0);
        values.put("interrupt_accumulated_ms", accumulated);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0",
                new String[]{String.valueOf(id)});
    }

    public void resumeInterrupt(long id, long now) {
        Event event = getById(id);
        if (event == null || !event.interrupted || event.interruptStartedAt > 0) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put("interrupt_started_at", now);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0",
                new String[]{String.valueOf(id)});
    }

    public void finishInterruptTimer(long id, long now) {
        pauseInterrupt(id, now);
    }

    public void resolveInterrupt(long id, String kind, long now) {
        pauseInterrupt(id, now);
        ContentValues values = new ContentValues();
        values.put("interrupt_resolved", 1);
        values.put("interrupt_kind", kind == null ? "" : kind);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0",
                new String[]{String.valueOf(id)});
    }

    /** 手动启动与到点启动走同一条路径，晚到的广播不能重置正在计时的任务。 */
    public Event startPointTimer(long id, long now) {
        ContentValues values = new ContentValues();
        values.put("date", TimeUtils.localDate(now).toString());
        values.put("start_at", now);
        values.put("end_at", now);
        values.put("study_started_at", now);
        values.put("timer_active", 1);
        values.put("timer_started_at", now);
        values.put("timer_accumulated_ms", 0);
        int changed = getWritableDatabase().update(TABLE, values,
                "id = ? AND deleted_at = 0 AND moved_to = 0 AND completed = 0 AND bad = 0 AND kind = 'point' "
                        + "AND task_type = 'study' AND timer_mode = 1 AND timer_active = 0",
                new String[]{String.valueOf(id)});
        if (changed == 0) {
            return null;
        }
        scheduleChanged();
        return getById(id);
    }

    public void pauseStudyTimer(long id, long now) {
        Event event = getById(id);
        if (event == null || !event.timerActive || event.timerStartedAt <= 0) {
            return;
        }
        long accumulated = event.timerAccumulatedMs
                + Math.max(0L, now - event.timerStartedAt);
        ContentValues values = new ContentValues();
        values.put("timer_started_at", 0);
        values.put("timer_accumulated_ms", accumulated);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    public void resumeStudyTimer(long id, long now) {
        Event event = getById(id);
        if (event == null || !event.timerActive || event.timerStartedAt > 0) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put("timer_started_at", now);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    public void finishStudyTimer(long id, int actualMinutes) {
        ContentValues values = new ContentValues();
        values.put("timer_active", 0);
        values.put("timer_started_at", 0);
        values.put("timer_accumulated_ms", 0);
        values.put("actual_study_minutes", Math.max(0, actualMinutes));
        values.put("reviewed", 1);
        values.put("completed", 1);
        getWritableDatabase().update(TABLE, values, "id = ? AND deleted_at = 0 AND moved_to = 0",
                new String[]{String.valueOf(id)});
        scheduleChanged();
    }

    public List<Event> getUnresolvedInterrupts() {
        List<Event> events = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null,
                "deleted_at = 0 AND moved_to = 0 AND interrupted = 1 AND interrupt_resolved = 0",
                null, null, null, "start_at DESC, id DESC")) {
            while (cursor.moveToNext()) {
                events.add(read(cursor));
            }
        }
        return events;
    }

    public long insertUnplannedTask(String title) {
        ContentValues values = new ContentValues();
        values.put("title", title);
        values.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insertOrThrow(TABLE_UNPLANNED, null, values);
    }

    public void deleteUnplannedTask(long id) {
        getWritableDatabase().delete(TABLE_UNPLANNED, "id = ?", new String[]{String.valueOf(id)});
    }

    public void incrementCheck(long id, boolean yes) {
        String column = yes ? "check_yes" : "check_no";
        getWritableDatabase().execSQL("UPDATE " + TABLE + " SET " + column + " = " + column
                + " + 1 WHERE id = ? AND moved_to = 0", new Object[]{id});
    }

    public void markReminded(long id) {
        ContentValues values = new ContentValues();
        values.put("reminded", 1);
        getWritableDatabase().update(TABLE, values, "id = ? AND moved_to = 0", new String[]{String.valueOf(id)});
    }

    public Event getById(long id) {
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null, "id = ? AND deleted_at = 0 AND moved_to = 0", new String[]{String.valueOf(id)},
                null, null, null)) {
            if (cursor.moveToFirst()) {
                return read(cursor);
            }
        }
        return null;
    }

    public List<Event> getByDate(String date) {
        List<Event> events = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null, "date = ? AND deleted_at = 0 AND moved_to = 0 AND kind != 'quick'", new String[]{date},
                null, null, "start_at ASC, id ASC")) {
            while (cursor.moveToNext()) {
                events.add(read(cursor));
            }
        }
        return events;
    }

    public List<Event> getByDateRange(String startDate, String endDate) {
        List<Event> events = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null, "date BETWEEN ? AND ? AND deleted_at = 0 AND moved_to = 0 AND kind != 'quick'", new String[]{startDate, endDate},
                null, null, "date ASC, start_at ASC, id ASC")) {
            while (cursor.moveToNext()) {
                events.add(read(cursor));
            }
        }
        return events;
    }

    /** 历史与统计保留原任务。日程、闹钟和复盘队列只取未改期的当前版本。 */
    List<Event> getRecords(String start, String end) {
        List<Event> records = new ArrayList<>();
        String sql = "SELECT e.*, n.plan_date AS next_date, n.plan_start_at AS next_start"
                + " FROM events e LEFT JOIN events n ON n.id = e.moved_to"
                + " WHERE e.date BETWEEN ? AND ? AND e.deleted_at = 0 AND e.kind != 'quick'"
                + " ORDER BY e.date, e.start_at, e.id";
        try (Cursor cursor = getReadableDatabase().rawQuery(sql, new String[]{start, end})) {
            while (cursor.moveToNext()) {
                Event event = read(cursor);
                event.nextDate = cursor.getString(cursor.getColumnIndexOrThrow("next_date"));
                event.nextStartAt = cursor.getLong(cursor.getColumnIndexOrThrow("next_start"));
                records.add(event);
            }
        }
        return records;
    }

    void saveDayReview(String date, String reflection, String adjustment) {
        ContentValues values = new ContentValues();
        values.put("date", date);
        values.put("reflection", reflection);
        values.put("adjustment", adjustment);
        values.put("confirmed_at", System.currentTimeMillis());
        getWritableDatabase().replaceOrThrow("daily_reviews", null, values);
    }

    String[] dayReview(String date) {
        try (Cursor cursor = getReadableDatabase().query("daily_reviews",
                new String[]{"reflection", "adjustment"}, "date = ?", new String[]{date},
                null, null, null)) {
            return cursor.moveToFirst() ? new String[]{cursor.getString(0), cursor.getString(1)} : null;
        }
    }

    public Set<String> getDatesWithEvents(String startDate, String endDate) {
        Set<String> dates = new HashSet<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT DISTINCT date FROM " + TABLE + " WHERE date BETWEEN ? AND ? AND deleted_at = 0 AND moved_to = 0 AND kind != 'quick'",
                new String[]{startDate, endDate})) {
            while (cursor.moveToNext()) {
                dates.add(cursor.getString(0));
            }
        }
        return dates;
    }

    public List<Event> getActiveOrUpcoming(long now) {
        List<Event> events = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null,
                "deleted_at = 0 AND moved_to = 0 AND bad = 0 AND ((kind = 'point' AND completed = 0 AND (start_at > ? OR timer_active = 1)) OR "
                        + "(kind = 'range' AND completed = 0 AND end_at > ?) OR "
                        + "(kind = 'quick' AND completed = 0))",
                new String[]{String.valueOf(now), String.valueOf(now)},
                null, null, "start_at ASC, id ASC")) {
            while (cursor.moveToNext()) {
                events.add(read(cursor));
            }
        }
        return events;
    }

    public void finishExpiredQuick(long now) {
        List<Long> ids = new ArrayList<>();
        List<Long> ends = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, new String[]{"id", "end_at"},
                "kind = 'quick' AND completed = 0 AND deleted_at = 0 AND moved_to = 0 AND end_at > start_at AND end_at <= ?",
                new String[]{String.valueOf(now)}, null, null, "end_at ASC, id ASC")) {
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0));
                ends.add(cursor.getLong(1));
            }
        }
        for (int i = 0; i < ids.size(); i++) {
            finishTimedEarly(ids.get(i), ends.get(i));
        }
    }

    public Event getActiveQuick() {
        try (Cursor cursor = getReadableDatabase().query(
                TABLE, null,
                "kind = 'quick' AND completed = 0 AND deleted_at = 0 AND moved_to = 0",
                null, null, null, "start_at DESC, id DESC", "1")) {
            if (cursor.moveToFirst()) {
                return read(cursor);
            }
        }
        return null;
    }

    // ---------- common templates ----------

    public List<CommonTemplate> getTemplates() {
        List<CommonTemplate> list = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_TEMPLATES, null, null, null, null, null, "id DESC")) {
            while (cursor.moveToNext()) {
                CommonTemplate t = new CommonTemplate();
                t.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                t.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
                t.taskType = cursor.getString(cursor.getColumnIndexOrThrow("task_type"));
                t.planMinutes = cursor.getInt(cursor.getColumnIndexOrThrow("plan_minutes"));
                list.add(t);
            }
        }
        return list;
    }

    public long insertTemplate(CommonTemplate template) {
        ContentValues values = new ContentValues();
        values.put("title", template.title);
        values.put("task_type", template.taskType);
        values.put("plan_minutes", template.planMinutes);
        long id = getWritableDatabase().insertOrThrow(TABLE_TEMPLATES, null, values);
        template.id = id;
        return id;
    }

    public void deleteTemplate(long id) {
        getWritableDatabase().delete(TABLE_TEMPLATES, "id = ?", new String[]{String.valueOf(id)});
    }

    // ---------- goals ----------

    public List<Goal> getGoals() {
        List<Goal> list = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_GOALS, null, null, null, null, null,
                "CASE WHEN target_date = '' THEN 1 ELSE 0 END ASC, "
                        + "CASE WHEN target_date != '' THEN target_date ELSE '' END ASC, "
                        + "created_at DESC, id DESC")) {
            while (cursor.moveToNext()) {
                list.add(readGoal(cursor));
            }
        }
        return list;
    }

    public Goal getGoal(long id) {
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_GOALS, null, "id = ?", new String[]{String.valueOf(id)},
                null, null, null)) {
            if (cursor.moveToFirst()) {
                return readGoal(cursor);
            }
        }
        return null;
    }

    public long insertGoal(Goal goal) {
        ContentValues values = new ContentValues();
        values.put("title", goal.title);
        values.put("target_date", goal.targetDate == null ? "" : goal.targetDate);
        values.put("created_at", goal.createdAt > 0 ? goal.createdAt : System.currentTimeMillis());
        values.put("last_notified_date", goal.lastNotifiedDate == null ? "" : goal.lastNotifiedDate);
        long id = getWritableDatabase().insertOrThrow(TABLE_GOALS, null, values);
        goal.id = id;
        return id;
    }

    public void updateGoal(Goal goal) {
        ContentValues values = new ContentValues();
        values.put("title", goal.title);
        values.put("target_date", goal.targetDate == null ? "" : goal.targetDate);
        values.put("last_notified_date", goal.lastNotifiedDate == null ? "" : goal.lastNotifiedDate);
        getWritableDatabase().update(TABLE_GOALS, values, "id = ?",
                new String[]{String.valueOf(goal.id)});
    }

    public void markGoalNotified(long id, String targetDate) {
        ContentValues values = new ContentValues();
        values.put("last_notified_date", targetDate == null ? "" : targetDate);
        getWritableDatabase().update(TABLE_GOALS, values, "id = ?", new String[]{String.valueOf(id)});
    }

    public void deleteGoal(long id) {
        getWritableDatabase().delete(TABLE_GOALS, "id = ?", new String[]{String.valueOf(id)});
    }

    private Goal readGoal(Cursor cursor) {
        Goal goal = new Goal();
        goal.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        goal.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
        String date = cursor.getString(cursor.getColumnIndexOrThrow("target_date"));
        goal.targetDate = date == null ? "" : date;
        goal.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
        String notified = cursor.getString(cursor.getColumnIndexOrThrow("last_notified_date"));
        goal.lastNotifiedDate = notified == null ? "" : notified;
        return goal;
    }

    private Event read(Cursor cursor) {
        Event event = new Event();
        event.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        event.planKind = cursor.getString(cursor.getColumnIndexOrThrow("plan_kind"));
        event.planTitle = cursor.getString(cursor.getColumnIndexOrThrow("plan_title"));
        event.planDate = cursor.getString(cursor.getColumnIndexOrThrow("plan_date"));
        event.planStartAt = cursor.getLong(cursor.getColumnIndexOrThrow("plan_start_at"));
        event.planEndAt = cursor.getLong(cursor.getColumnIndexOrThrow("plan_end_at"));
        event.wasBad = cursor.getInt(cursor.getColumnIndexOrThrow("was_bad")) != 0;
        event.movedTo = cursor.getLong(cursor.getColumnIndexOrThrow("moved_to"));
        event.movedAt = cursor.getLong(cursor.getColumnIndexOrThrow("moved_at"));
        event.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
        event.note = cursor.getString(cursor.getColumnIndexOrThrow("note"));
        event.date = cursor.getString(cursor.getColumnIndexOrThrow("date"));
        event.startAt = cursor.getLong(cursor.getColumnIndexOrThrow("start_at"));
        event.endAt = cursor.getLong(cursor.getColumnIndexOrThrow("end_at"));
        event.remind = cursor.getInt(cursor.getColumnIndexOrThrow("remind")) != 0;
        event.leadMinutes = cursor.getInt(cursor.getColumnIndexOrThrow("lead_minutes"));
        event.completed = cursor.getInt(cursor.getColumnIndexOrThrow("completed")) != 0;
        event.reminded = cursor.getInt(cursor.getColumnIndexOrThrow("reminded")) != 0;
        event.kind = cursor.getString(cursor.getColumnIndexOrThrow("kind"));
        event.taskType = cursor.getString(cursor.getColumnIndexOrThrow("task_type"));
        event.plannedStudyMinutes = cursor.getInt(cursor.getColumnIndexOrThrow("planned_study_minutes"));
        event.actualStudyMinutes = cursor.getInt(cursor.getColumnIndexOrThrow("actual_study_minutes"));
        event.reviewed = cursor.getInt(cursor.getColumnIndexOrThrow("reviewed")) != 0;
        event.bad = cursor.getInt(cursor.getColumnIndexOrThrow("bad")) != 0;
        event.templateId = cursor.getLong(cursor.getColumnIndexOrThrow("template_id"));
        event.endSoundUri = cursor.getString(cursor.getColumnIndexOrThrow("end_sound_uri"));
        event.checkYes = cursor.getInt(cursor.getColumnIndexOrThrow("check_yes"));
        event.checkNo = cursor.getInt(cursor.getColumnIndexOrThrow("check_no"));
        event.check1At = cursor.getLong(cursor.getColumnIndexOrThrow("check1_at"));
        event.check2At = cursor.getLong(cursor.getColumnIndexOrThrow("check2_at"));
        event.actualDoingMinutes = cursor.getInt(cursor.getColumnIndexOrThrow("actual_doing_minutes"));
        event.breakSeconds = cursor.getLong(cursor.getColumnIndexOrThrow("break_seconds"));
        event.breakStartedAt = cursor.getLong(cursor.getColumnIndexOrThrow("break_started_at"));
        event.deletedAt = cursor.getLong(cursor.getColumnIndexOrThrow("deleted_at"));
        event.sourceType = cursor.getString(cursor.getColumnIndexOrThrow("source_type"));
        event.sourceId = cursor.getLong(cursor.getColumnIndexOrThrow("source_id"));
        event.interrupted = cursor.getInt(cursor.getColumnIndexOrThrow("interrupted")) != 0;
        event.interruptStartedAt = cursor.getLong(cursor.getColumnIndexOrThrow("interrupt_started_at"));
        event.interruptAccumulatedMs = cursor.getLong(cursor.getColumnIndexOrThrow("interrupt_accumulated_ms"));
        event.interruptResolved = cursor.getInt(cursor.getColumnIndexOrThrow("interrupt_resolved")) != 0;
        event.interruptKind = cursor.getString(cursor.getColumnIndexOrThrow("interrupt_kind"));
        event.timerMode = cursor.getInt(cursor.getColumnIndexOrThrow("timer_mode")) != 0;
        event.lockAlarmMinute = cursor.getInt(cursor.getColumnIndexOrThrow("lock_alarm_minute")) != 0;
        event.startDeferred = cursor.getInt(cursor.getColumnIndexOrThrow("start_deferred")) != 0;
        event.timerActive = cursor.getInt(cursor.getColumnIndexOrThrow("timer_active")) != 0;
        event.timerStartedAt = cursor.getLong(cursor.getColumnIndexOrThrow("timer_started_at"));
        event.timerAccumulatedMs = cursor.getLong(cursor.getColumnIndexOrThrow("timer_accumulated_ms"));
        event.studyStartedAt = cursor.getLong(cursor.getColumnIndexOrThrow("study_started_at"));
        return event;
    }
}
