package com.thedynamiclinker.yhwh.tenistime;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

final class TimerAlarm {
    static final String ACTION_OPEN_TIMER = "com.thedynamiclinker.yhwh.tenistime.OPEN_TIMER";
    static final String ACTION_FINISH = "com.thedynamiclinker.yhwh.tenistime.FINISH_TIMER";
    static final String ACTION_DISMISS = "com.thedynamiclinker.yhwh.tenistime.DISMISS_TIMER";
    static final long MAX_MILLIS = (99 * 3600 + 59 * 60 + 59) * 1000L;

    private static final String CHANNEL = "timers";
    private static final int NOTIFICATION = 12;
    private static final int REQUEST_FINISH = 21;
    private static final int REQUEST_DISMISS = 22;
    private static final int REQUEST_OPEN = 23;

    enum Stage { READY, RUNNING, PAUSED, FINISHED }

    record Snapshot(Stage stage, long duration, long remaining) {}

    private final Context context;
    private final SharedPreferences prefs;
    private final AlarmManager alarms;
    private final NotificationManager notifications;
    private final int bootCount;

    TimerAlarm(Context context) {
        this.context = context.getApplicationContext();
        prefs = context.getSharedPreferences("countdown", Context.MODE_PRIVATE);
        alarms = context.getSystemService(AlarmManager.class);
        notifications = context.getSystemService(NotificationManager.class);
        bootCount = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        NotificationChannel alerts = new NotificationChannel(CHANNEL, "Countdown timers",
                NotificationManager.IMPORTANCE_HIGH);
        alerts.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        alerts.enableVibration(true);
        notifications.createNotificationChannel(alerts);
    }

    boolean canAlert() {
        NotificationChannel channel = notifications.getNotificationChannel(CHANNEL);
        return notifications.areNotificationsEnabled() && channel != null
                && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    boolean canScheduleExactly() {
        return Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms();
    }

    Snapshot snapshot() {
        long duration = prefs.getLong("duration", 10_000);
        long remaining = prefs.getLong("paused", duration);
        if (prefs.contains("deadline")) {
            remaining = deadline() - SystemClock.elapsedRealtime();
            if (remaining <= 0) {
                finish();
                return new Snapshot(Stage.FINISHED, duration, 0);
            }
            return new Snapshot(Stage.RUNNING, duration, remaining);
        }
        if (prefs.getBoolean("finished", false)) return new Snapshot(Stage.FINISHED, duration, 0);
        return new Snapshot(prefs.contains("paused") ? Stage.PAUSED : Stage.READY, duration, remaining);
    }

    void choose(long duration) {
        if (duration < 1000 || duration > MAX_MILLIS) throw new IllegalArgumentException("Timer duration is out of range");
        reset();
        prefs.edit().putLong("duration", duration).apply();
    }

    void start() {
        Snapshot before = snapshot();
        if (before.stage != Stage.RUNNING) {
            runFor(before.stage == Stage.PAUSED ? before.remaining : before.duration);
        }
    }

    void pause() {
        Snapshot before = snapshot();
        if (before.stage != Stage.RUNNING) return;
        prefs.edit().remove("deadline").remove("wallDeadline").putLong("paused", before.remaining).apply();
        cancelAlarm();
    }

    void addTen() {
        Snapshot before = snapshot();
        long remaining = Math.min(MAX_MILLIS, before.remaining + 10_000);
        if (before.stage == Stage.RUNNING) runFor(remaining);
        else if (before.stage == Stage.PAUSED) prefs.edit().putLong("paused", remaining).apply();
    }

    void reset() {
        prefs.edit().remove("deadline").remove("wallDeadline").remove("paused").remove("finished").apply();
        cancelAlarm();
        dismissNotification();
    }

    void dismissNotification() { notifications.cancel(NOTIFICATION); }

    void reconcile() {
        if (!prefs.contains("deadline")) return;
        long deadline = deadline();
        if (deadline <= SystemClock.elapsedRealtime()) finish();
        else schedule(deadline);
    }

    void updateWallAnchor() {
        // Clock changes never alter a running countdown. Only the reboot fallback uses wall time.
        if (prefs.contains("deadline") && prefs.getInt("boot", -1) == bootCount) {
            long remaining = Math.max(0, prefs.getLong("deadline", 0) - SystemClock.elapsedRealtime());
            prefs.edit().putLong("wallDeadline", System.currentTimeMillis() + remaining).apply();
        }
    }

    private long deadline() {
        if (prefs.getInt("boot", -1) == bootCount) return prefs.getLong("deadline", 0);
        long remaining = Math.max(0, Math.min(MAX_MILLIS,
                prefs.getLong("wallDeadline", 0) - System.currentTimeMillis()));
        long deadline = SystemClock.elapsedRealtime() + remaining;
        prefs.edit().putLong("deadline", deadline).putInt("boot", bootCount).apply();
        return deadline;
    }

    private void runFor(long milliseconds) {
        long deadline = SystemClock.elapsedRealtime() + milliseconds;
        prefs.edit().putLong("deadline", deadline).putInt("boot", bootCount)
                .putLong("wallDeadline", System.currentTimeMillis() + milliseconds)
                .remove("paused").remove("finished").apply();
        notifications.cancel(NOTIFICATION);
        schedule(deadline);
    }

    @SuppressLint("ScheduleExactAlarm")
    private void schedule(long deadline) {
        PendingIntent fire = broadcast(ACTION_FINISH, REQUEST_FINISH, PendingIntent.FLAG_UPDATE_CURRENT);
        if (canScheduleExactly()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, fire);
                return;
            } catch (SecurityException denied) {
                // Access may change between checking and scheduling.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, fire);
    }

    private void cancelAlarm() {
        PendingIntent fire = broadcast(ACTION_FINISH, REQUEST_FINISH, PendingIntent.FLAG_NO_CREATE);
        if (fire != null) alarms.cancel(fire);
    }

    private void finish() {
        prefs.edit().remove("deadline").remove("wallDeadline").remove("paused").putBoolean("finished", true).apply();
        cancelAlarm();
        if (!canAlert()) return;
        Intent open = new Intent(context, MainActivity.class).setAction(ACTION_OPEN_TIMER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openTimer = PendingIntent.getActivity(context, REQUEST_OPEN, open, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent dismiss = broadcast(ACTION_DISMISS, REQUEST_DISMISS, PendingIntent.FLAG_UPDATE_CURRENT);
        notifications.notify(NOTIFICATION, new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.timer_finished))
                .setContentText(context.getString(R.string.timer_name))
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(openTimer)
                .addAction(new Notification.Action.Builder(null, context.getString(R.string.timer_dismiss), dismiss).build())
                .build());
    }

    private PendingIntent broadcast(String action, int code, int flags) {
        return PendingIntent.getBroadcast(context, code, new Intent(context, TimerReceiver.class).setAction(action),
                flags | PendingIntent.FLAG_IMMUTABLE);
    }
}
