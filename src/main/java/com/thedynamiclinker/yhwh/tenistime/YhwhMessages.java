package com.thedynamiclinker.yhwh.tenistime;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.UserManager;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

final class YhwhMessages {
    static final String CHANNEL_ID = "yhwh_messages";
    static final String ACTION_DELIVER = "com.thedynamiclinker.yhwh.tenistime.DELIVER_MESSAGE";

    private static final int NOTIFICATION_ID = 13;
    private static final String PLANNED = "planned";
    private static final String LAST_SLEEP_NIGHT = "last_sleep_night";
    private static final String LAST_REMINDER = "last_reminder";

    private final Context context;
    private final AlarmManager alarms;
    private final NotificationManager notifications;
    private final SharedPreferences state;

    static void refresh(Context context, List<AlarmClock.Alarm> saved, boolean silent) {
        if (context.getSystemService(UserManager.class).isUserUnlocked()) {
            new YhwhMessages(context).schedule(saved, silent);
        }
    }

    static void deliver(Context context, Intent intent) {
        if (!context.getSystemService(UserManager.class).isUserUnlocked()) return;
        YhwhMessages messages = new YhwhMessages(context);
        long when = intent.getLongExtra(AlarmReceiver.EXTRA_WHEN, 0);
        if (when <= 0 || when != messages.state.getLong(PLANNED, 0)) return;

        AlarmClock clock = new AlarmClock(context);
        List<AlarmClock.Alarm> saved = clock.alarms();
        Instant now = Instant.now();
        ZoneId zone = ZoneId.systemDefault();
        YhwhMessageSchedule.Delivery delivery = messages.current(saved, when, now, zone);
        messages.state.edit().remove(PLANNED).apply();
        if (delivery != null && !clock.isElarm() && clock.ringingAt() == 0 && messages.canNotify()) {
            messages.post(delivery);
        }
        messages.schedule(saved, clock.isElarm());
    }

    private YhwhMessages(Context context) {
        this.context = context;
        alarms = context.getSystemService(AlarmManager.class);
        notifications = context.getSystemService(NotificationManager.class);
        state = context.getSharedPreferences("yhwh_messages", Context.MODE_PRIVATE);

        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.yhwh_messages_channel), NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(context.getString(R.string.yhwh_messages_channel_description));
        channel.setSound(null, null);
        channel.setShowBadge(false);
        notifications.createNotificationChannel(channel);
    }

    private boolean canNotify() {
        NotificationChannel channel = notifications.getNotificationChannel(CHANNEL_ID);
        return notifications.areNotificationsEnabled() && channel != null
                && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private void schedule(List<AlarmClock.Alarm> saved, boolean silent) {
        long previous = state.getLong(PLANNED, 0);
        Instant now = Instant.now();
        ZoneId zone = ZoneId.systemDefault();
        YhwhMessageSchedule.Delivery delivery = null;
        if (!silent && canNotify()) {
            delivery = current(saved, previous, now, zone);
            if (delivery == null) delivery = next(saved, now, zone);
        }
        long when = delivery == null ? 0 : delivery.when().toEpochMilli();

        if (previous > 0 && previous != when) {
            PendingIntent old = pending(previous, PendingIntent.FLAG_NO_CREATE);
            if (old != null) {
                alarms.cancel(old);
                old.cancel();
            }
        }
        state.edit().putLong(PLANNED, when).apply();
        if (when > 0) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending(when, 0));
        }
        if (silent) notifications.cancel(NOTIFICATION_ID);
    }

    private YhwhMessageSchedule.Delivery current(List<AlarmClock.Alarm> saved, long when,
                                                  Instant now, ZoneId zone) {
        if (when <= 0 || when > now.toEpochMilli()) return null;
        YhwhMessageSchedule.Delivery expected = next(saved, Instant.ofEpochMilli(when - 1), zone);
        return expected != null && expected.when().toEpochMilli() == when
                && now.isBefore(expected.expires()) ? expected : null;
    }

    private YhwhMessageSchedule.Delivery next(List<AlarmClock.Alarm> saved, Instant after, ZoneId zone) {
        return YhwhMessageSchedule.next(saved, after, zone,
                state.getLong(LAST_SLEEP_NIGHT, Long.MIN_VALUE),
                Instant.ofEpochMilli(state.getLong(LAST_REMINDER, 0)));
    }

    private void post(YhwhMessageSchedule.Delivery delivery) {
        SharedPreferences.Editor edit = state.edit();
        String message;
        if (delivery.kind() == YhwhMessageSchedule.Kind.SLEEP_TALK) {
            edit.putLong(LAST_SLEEP_NIGHT, delivery.night());
            String[] mumbles = context.getResources().getStringArray(R.array.yhwh_sleep_talk);
            message = mumbles[(int) Math.floorMod(delivery.night(), (long) mumbles.length)];
        } else {
            edit.putLong(LAST_REMINDER, delivery.when().toEpochMilli());
            message = context.getString(R.string.yhwh_seed_reminder);
        }
        edit.apply();
        notifications.notify(NOTIFICATION_ID, new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.yhwh_messages_sender))
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(AlarmNotifications.openApp(context))
                .setAutoCancel(true)
                .build());
    }

    private PendingIntent pending(long when, int flags) {
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(ACTION_DELIVER)
                .setData(Uri.fromParts("ten-is-time-message", Long.toString(when), null))
                .putExtra(AlarmReceiver.EXTRA_WHEN, when);
        return PendingIntent.getBroadcast(context, 0, intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }
}
