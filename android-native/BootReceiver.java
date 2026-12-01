package com.app.talkingclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            SharedPreferences prefs = context.getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE);
            int intervalMinutes = prefs.getInt(ClockAlarmReceiver.KEY_INTERVAL, 60);
            if (intervalMinutes > 0) {
                ClockAlarmReceiver.scheduleNextAlarm(context, intervalMinutes);
            }

            boolean alarmEnabled = prefs.getBoolean(ClockAlarmReceiver.KEY_ALARM_ENABLED, false);
            if (alarmEnabled) {
                int alarmHour = prefs.getInt(ClockAlarmReceiver.KEY_ALARM_HOUR, 7);
                int alarmMinute = prefs.getInt(ClockAlarmReceiver.KEY_ALARM_MINUTE, 0);
                ClockAlarmReceiver.scheduleCustomAlarm(context, alarmHour, alarmMinute);
            }
        }
    }
}
