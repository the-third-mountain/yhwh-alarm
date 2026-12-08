package com.thedynamiclinker.yhwh.tenistime;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class TimerReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        TimerAlarm timer = new TimerAlarm(context);
        switch (action) {
            case TimerAlarm.ACTION_DISMISS -> timer.dismissNotification();
            case Intent.ACTION_TIME_CHANGED -> {
                timer.updateWallAnchor();
                new StopwatchClock(context).updateWallAnchor();
            }
            case TimerAlarm.ACTION_FINISH, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> timer.reconcile();
            default -> { }
        }
    }
}
