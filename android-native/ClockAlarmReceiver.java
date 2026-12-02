package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;

import java.util.Calendar;
import java.util.Locale;

public class ClockAlarmReceiver extends BroadcastReceiver {
    private static final String TAG = "ClockAlarmReceiver";
    private static final String PREFS_NAME = "TalkingClockPrefs";

    public static final String ACTION_PERIODIC_SPEAK = "com.app.talkingclock.PERIODIC_SPEAK";
    public static final String ACTION_CUSTOM_ALARM = "com.app.talkingclock.CUSTOM_ALARM";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }

        String action = intent.getAction();
        if (action == null) {
            return;
        }

        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        int volumePercent = prefs.getInt("appVolumePercent", 50);
        if (volumePercent < 5 || volumePercent > 100) {
            volumePercent = 50;
        }

        String timeFormat = prefs.getString("timeFormat", "12h");
        boolean is24Hour = "24h".equals(timeFormat);

        String speechStyle = prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS);
        boolean chimeEnabled = prefs.getBoolean("chimeEnabled", true);
        String chimeSound = prefs.getString("chimeSound", "chime1.mp3");

        if (ACTION_PERIODIC_SPEAK.equals(action)) {
            int intervalMinutes = prefs.getInt("intervalMinutes", 60);
            if (intervalMinutes > 0) {
                reschedulePeriodic(appCtx, intervalMinutes);
            }

            boolean activeWindowEnabled = prefs.getBoolean("activeWindowEnabled", false);
            int startHour = prefs.getInt("startHour", 5);
            int endHour = prefs.getInt("endHour", 23);

            if (intervalMinutes <= 0 || !isWithinActiveWindow(activeWindowEnabled, startHour, endHour)) {
                return;
            }

            int chimeNum = chimeEnabled ? extractChimeNumber(chimeSound) : 0;
            playAnnouncement(appCtx, volumePercent, chimeNum, is24Hour, speechStyle);

        } else if (ACTION_CUSTOM_ALARM.equals(action)) {
            boolean alarmEnabled = prefs.getBoolean("alarmEnabled", false);
            String alarmSound = prefs.getString("alarmSound", TimeAudioPlayer.ALARM_ROOSTER);
            String alarmTime = prefs.getString("alarmTime", "07:00");

            if (!alarmEnabled) {
                return;
            }

            rescheduleNextDayAlarm(appCtx, alarmTime);
            playAlarmSound(appCtx, volumePercent, alarmSound);
        }
    }

    private void playAnnouncement(Context ctx, int volumePercent, int chimeNum, boolean is24Hour, String speechStyle) {
        PowerManager.WakeLock wakeLock = acquireWakeLock(ctx, "TalkingClock:SpeakLock");
        TimeAudioPlayer player = new TimeAudioPlayer(ctx);
        player.setVolumePercent(volumePercent);

        TimeAudioPlayer.OnCompleteListener doneListener = () -> {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            releaseWakeLock(wakeLock);
        };

        try {
            if (chimeNum > 0) {
                player.playChimeAndSpeakTime(ctx, chimeNum, is24Hour, true, speechStyle, doneListener);
            } else {
                player.speakCurrentTime(ctx, is24Hour, true, speechStyle, doneListener);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed speaking time in receiver", t);
            doneListener.onComplete();
        }
    }

    private void playAlarmSound(Context ctx, int volumePercent, String alarmSound) {
        PowerManager.WakeLock wakeLock = acquireWakeLock(ctx, "TalkingClock:AlarmLock");
        TimeAudioPlayer player = new TimeAudioPlayer(ctx);
        player.setVolumePercent(volumePercent);

        TimeAudioPlayer.OnCompleteListener doneListener = () -> {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            releaseWakeLock(wakeLock);
        };

        try {
            String sound = (alarmSound == null || alarmSound.trim().isEmpty())
                    ? TimeAudioPlayer.ALARM_ROOSTER
                    : alarmSound.trim();
            player.testAlarmSound(ctx, sound, doneListener);
        } catch (Throwable t) {
            Log.e(TAG, "Failed playing alarm in receiver", t);
            doneListener.onComplete();
        }
    }

    private boolean isWithinActiveWindow(boolean enabled, int startHour, int endHour) {
        if (!enabled) {
            return true;
        }
        int curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (startHour <= endHour) {
            return curHour >= startHour && curHour <= endHour;
        } else {
            return curHour >= startHour || curHour <= endHour;
        }
    }

    private int extractChimeNumber(String soundFile) {
        if (soundFile == null) {
            return 1;
        }
        String digits = soundFile.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return 1;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private void reschedulePeriodic(Context ctx, int intervalMinutes) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent intent = new Intent(ctx, ClockAlarmReceiver.class);
            intent.setAction(ACTION_PERIODIC_SPEAK);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 1001, intent, flags);

            Calendar next = Calendar.getInstance();
            next.set(Calendar.SECOND, 0);
            next.set(Calendar.MILLISECOND, 0);
            next.add(Calendar.MINUTE, intervalMinutes);

            setExactAlarm(am, next.getTimeInMillis(), pi);
        } catch (Throwable t) {
            Log.e(TAG, "Failed rescheduling periodic alarm", t);
        }
    }

    private void rescheduleNextDayAlarm(Context ctx, String alarmTime) {
        try {
            if (alarmTime == null || !alarmTime.contains(":")) {
                return;
            }
            String[] parts = alarmTime.split(":");
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);

            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent intent = new Intent(ctx, ClockAlarmReceiver.class);
            intent.setAction(ACTION_CUSTOM_ALARM);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 1002, intent, flags);

            Calendar target = Calendar.getInstance();
            target.set(Calendar.HOUR_OF_DAY, hour);
            target.set(Calendar.MINUTE, minute);
            target.set(Calendar.SECOND, 0);
            target.set(Calendar.MILLISECOND, 0);
            if (target.getTimeInMillis() <= System.currentTimeMillis()) {
                target.add(Calendar.DAY_OF_YEAR, 1);
            }

            setExactAlarm(am, target.getTimeInMillis(), pi);
        } catch (Throwable t) {
            Log.e(TAG, "Failed rescheduling custom alarm", t);
        }
    }

    private void setExactAlarm(AlarmManager am, long triggerAtMillis, PendingIntent pi) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
            }
        } catch (SecurityException se) {
            Log.w(TAG, "Exact alarm permission not granted, using fallback", se);
            am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        }
    }

    private PowerManager.WakeLock acquireWakeLock(Context ctx, String tag) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag);
                wl.setReferenceCounted(false);
                wl.acquire(60 * 1000L);
                return wl;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed acquiring WakeLock", t);
        }
        return null;
    }

    private void releaseWakeLock(PowerManager.WakeLock wl) {
        if (wl != null) {
            try {
                if (wl.isHeld()) {
                    wl.release();
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
