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

public class ClockAlarmReceiver extends BroadcastReceiver {
    private static final String TAG = "ClockAlarmReceiver";

    public static final String PREFS_NAME = "TalkingClockPrefs";

    public static final String KEY_INTERVAL = "intervalMinutes";
    public static final String KEY_CHIME = "chimeEnabled";
    public static final String KEY_CHIME_SOUND = "chimeSound";
    public static final String KEY_TIME_FORMAT = "timeFormat";
    public static final String KEY_LANGUAGE = "language";
    public static final String KEY_VOICE_PROFILE = "voiceProfile";
    public static final String KEY_ACTIVE_WINDOW_ENABLED = "activeWindowEnabled";
    public static final String KEY_START_HOUR = "startHour";
    public static final String KEY_END_HOUR = "endHour";
    public static final String KEY_APP_VOLUME = "appVolumePercent";
    public static final String KEY_SPEECH_STYLE = "speechStyle";

    public static final String KEY_ALARM_ENABLED = "alarmEnabled";
    public static final String KEY_ALARM_HOUR = "alarmHour";
    public static final String KEY_ALARM_MINUTE = "alarmMinute";
    public static final String KEY_ALARM_SOUND = "alarmSound";
    public static final String KEY_ALARM_TIME = "alarmTime";

    public static final String ACTION_PERIODIC_SPEAK = "com.app.talkingclock.PERIODIC_SPEAK";
    public static final String ACTION_CUSTOM_ALARM = "com.app.talkingclock.CUSTOM_ALARM";

    private static final int REQ_PERIODIC = 1001;
    private static final int REQ_CUSTOM_ALARM = 1002;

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

        int volumePercent = prefs.getInt(KEY_APP_VOLUME, 50);
        if (volumePercent < 5 || volumePercent > 100) {
            volumePercent = 50;
        }

        String timeFormat = prefs.getString(KEY_TIME_FORMAT, "12h");
        boolean is24Hour = "24h".equals(timeFormat);

        String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);
        String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");

        if (ACTION_PERIODIC_SPEAK.equals(action)) {
            int intervalMinutes = prefs.getInt(KEY_INTERVAL, 60);
            if (intervalMinutes > 0) {
                scheduleNextAlarm(appCtx, intervalMinutes);
            }

            boolean activeWindowEnabled = prefs.getBoolean(KEY_ACTIVE_WINDOW_ENABLED, false);
            int startHour = prefs.getInt(KEY_START_HOUR, 5);
            int endHour = prefs.getInt(KEY_END_HOUR, 23);

            if (intervalMinutes <= 0 || !isWithinActiveWindow(activeWindowEnabled, startHour, endHour)) {
                return;
            }

            playTimeSequence(appCtx, chimeEnabled, null);

        } else if (ACTION_CUSTOM_ALARM.equals(action)) {
            boolean alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false);
            int alarmHour = prefs.getInt(KEY_ALARM_HOUR, 7);
            int alarmMinute = prefs.getInt(KEY_ALARM_MINUTE, 0);

            if (!alarmEnabled) {
                return;
            }

            scheduleCustomAlarm(appCtx, alarmHour, alarmMinute);
            playCustomAlarmBeat(appCtx, null);
        }
    }

    public static void scheduleNextAlarm(Context ctx, int intervalMinutes) {
        if (ctx == null) {
            return;
        }
        try {
            Context appCtx = ctx.getApplicationContext();
            AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }

            Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
            intent.setAction(ACTION_PERIODIC_SPEAK);
            PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_PERIODIC, intent, pendingIntentFlags());
            am.cancel(pi);

            if (intervalMinutes <= 0) {
                return;
            }

            Calendar next = Calendar.getInstance();
            next.set(Calendar.SECOND, 0);
            next.set(Calendar.MILLISECOND, 0);
            int curMin = next.get(Calendar.MINUTE);
            int rem = curMin % intervalMinutes;
            int addMins = (rem == 0) ? intervalMinutes : (intervalMinutes - rem);
            next.add(Calendar.MINUTE, addMins);

            setExactAlarmCompat(am, next.getTimeInMillis(), pi);
        } catch (Throwable t) {
            Log.e(TAG, "Failed scheduling periodic alarm", t);
        }
    }

    public static void cancelAlarm(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            Context appCtx = ctx.getApplicationContext();
            AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
            intent.setAction(ACTION_PERIODIC_SPEAK);
            PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_PERIODIC, intent, pendingIntentFlags());
            am.cancel(pi);
        } catch (Throwable t) {
            Log.e(TAG, "Failed canceling periodic alarm", t);
        }
    }

    public static void scheduleCustomAlarm(Context ctx, int hour, int minute) {
        if (ctx == null) {
            return;
        }
        try {
            Context appCtx = ctx.getApplicationContext();
            AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }

            Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
            intent.setAction(ACTION_CUSTOM_ALARM);
            PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_ALARM, intent, pendingIntentFlags());
            am.cancel(pi);

            Calendar target = Calendar.getInstance();
            target.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
            target.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
            target.set(Calendar.SECOND, 0);
            target.set(Calendar.MILLISECOND, 0);

            if (target.getTimeInMillis() <= System.currentTimeMillis()) {
                target.add(Calendar.DAY_OF_YEAR, 1);
            }

            setExactAlarmCompat(am, target.getTimeInMillis(), pi);
        } catch (Throwable t) {
            Log.e(TAG, "Failed scheduling custom alarm", t);
        }
    }

    public static void cancelCustomAlarm(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            Context appCtx = ctx.getApplicationContext();
            AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
            intent.setAction(ACTION_CUSTOM_ALARM);
            PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_ALARM, intent, pendingIntentFlags());
            am.cancel(pi);
        } catch (Throwable t) {
            Log.e(TAG, "Failed canceling custom alarm", t);
        }
    }

    public static void playTimeSequence(Context ctx, boolean chimeEnabled, TimeAudioPlayer.OnCompleteListener onComplete) {
        if (ctx == null) {
            if (onComplete != null) onComplete.onComplete();
            return;
        }

        Context appCtx = ctx.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int volumePercent = prefs.getInt(KEY_APP_VOLUME, 50);
        if (volumePercent < 5 || volumePercent > 100) volumePercent = 50;

        boolean is24Hour = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");
        int chimeNum = chimeEnabled ? extractChimeNumber(chimeSound) : 0;

        PowerManager.WakeLock wakeLock = acquireWakeLock(appCtx, "TalkingClock:TimeSeq");
        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.setVolumePercent(volumePercent);

        TimeAudioPlayer.OnCompleteListener done = () -> {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            releaseWakeLock(wakeLock);
            if (onComplete != null) {
                onComplete.onComplete();
            }
        };

        try {
            if (chimeNum > 0) {
                player.playChimeAndSpeakTime(appCtx, chimeNum, is24Hour, true, speechStyle, done);
            } else {
                player.speakCurrentTime(appCtx, is24Hour, true, speechStyle, done);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed playing time sequence", t);
            done.onComplete();
        }
    }

    public static void playSingleChime(Context ctx, String chimeSound) {
        if (ctx == null) {
            return;
        }
        Context appCtx = ctx.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int volumePercent = prefs.getInt(KEY_APP_VOLUME, 50);
        if (volumePercent < 5 || volumePercent > 100) volumePercent = 50;

        int chimeNum = extractChimeNumber(chimeSound);
        PowerManager.WakeLock wakeLock = acquireWakeLock(appCtx, "TalkingClock:Chime");
        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.setVolumePercent(volumePercent);

        player.playChime(appCtx, chimeNum, () -> {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            releaseWakeLock(wakeLock);
        });
    }

    public static void playCustomAlarmBeat(Context ctx, TimeAudioPlayer.OnCompleteListener onComplete) {
        if (ctx == null) {
            if (onComplete != null) onComplete.onComplete();
            return;
        }
        Context appCtx = ctx.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int volumePercent = prefs.getInt(KEY_APP_VOLUME, 50);
        if (volumePercent < 5 || volumePercent > 100) volumePercent = 50;

        String alarmSound = prefs.getString(KEY_ALARM_SOUND, TimeAudioPlayer.ALARM_ROOSTER);
        if (alarmSound == null || alarmSound.trim().isEmpty()) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }

        PowerManager.WakeLock wakeLock = acquireWakeLock(appCtx, "TalkingClock:Alarm");
        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.setVolumePercent(volumePercent);

        player.testAlarmSound(appCtx, alarmSound.trim(), () -> {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            releaseWakeLock(wakeLock);
            if (onComplete != null) {
                onComplete.onComplete();
            }
        });
    }

    private static int pendingIntentFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return flags;
    }

    private static void setExactAlarmCompat(AlarmManager am, long triggerAtMillis, PendingIntent pi) {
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

    private static boolean isWithinActiveWindow(boolean enabled, int startHour, int endHour) {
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

    private static int extractChimeNumber(String soundFile) {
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

    private static PowerManager.WakeLock acquireWakeLock(Context ctx, String tag) {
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

    private static void releaseWakeLock(PowerManager.WakeLock wl) {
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
