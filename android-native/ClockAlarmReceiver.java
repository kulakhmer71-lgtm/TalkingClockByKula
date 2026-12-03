package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;

import java.util.Calendar;

public class ClockAlarmReceiver extends BroadcastReceiver {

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

    public static final String KEY_ALARM_ENABLED = "alarmEnabled";
    public static final String KEY_ALARM_HOUR = "alarmHour";
    public static final String KEY_ALARM_MINUTE = "alarmMinute";

    public static final String ACTION_PERIODIC_SPEAK = "com.app.talkingclock.ACTION_PERIODIC_SPEAK";
    public static final String ACTION_CUSTOM_ALARM = "com.app.talkingclock.ACTION_CUSTOM_ALARM";

    private static final int REQ_PERIODIC = 1001;
    private static final int REQ_CUSTOM_ALARM = 1002;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String action = (intent != null) ? intent.getAction() : null;

        if (ACTION_CUSTOM_ALARM.equals(action)) {
            boolean alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false);
            int alarmHour = prefs.getInt(KEY_ALARM_HOUR, 7);
            int alarmMinute = prefs.getInt(KEY_ALARM_MINUTE, 0);
            if (alarmEnabled) {
                playCustomAlarmBeat(context, null);
                scheduleCustomAlarm(context, alarmHour, alarmMinute);
            }
            return;
        }

        int interval = prefs.getInt(KEY_INTERVAL, 60);
        boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);
        String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");
        boolean activeWindow = prefs.getBoolean(KEY_ACTIVE_WINDOW_ENABLED, false);
        int startHour = prefs.getInt(KEY_START_HOUR, 5);
        int endHour = prefs.getInt(KEY_END_HOUR, 23);

        if (isWithinActiveWindow(activeWindow, startHour, endHour)) {
            if (chimeEnabled) {
                playTimeSequence(context, true, null);
            } else {
                playTimeSequence(context, false, null);
            }
        }

        if (interval > 0) {
            scheduleNextAlarm(context, interval);
        }
    }

    private static boolean isWithinActiveWindow(boolean activeWindow, int startHour, int endHour) {
        if (!activeWindow) {
            return true;
        }
        int curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (startHour <= endHour) {
            return curHour >= startHour && curHour <= endHour;
        } else {
            return curHour >= startHour || curHour <= endHour;
        }
    }

    private static int parseChimeNumber(String chimeSound) {
        if (chimeSound == null) {
            return 1;
        }
        String digits = chimeSound.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return 1;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    public static void scheduleNextAlarm(Context context, int intervalMinutes) {
        if (context == null) {
            return;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_PERIODIC_SPEAK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_PERIODIC, intent, flags);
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

        long triggerAt = next.getTimeInMillis();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        }
    }

    public static void cancelAlarm(Context context) {
        if (context == null) {
            return;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_PERIODIC_SPEAK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_PERIODIC, intent, flags);
        am.cancel(pi);
    }

    public static void scheduleCustomAlarm(Context context, int hour, int minute) {
        if (context == null) {
            return;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_CUSTOM_ALARM, intent, flags);
        am.cancel(pi);

        Calendar target = Calendar.getInstance();
        target.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
        target.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (target.getTimeInMillis() <= System.currentTimeMillis()) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }

        long triggerAt = target.getTimeInMillis();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        }
    }

    public static void cancelCustomAlarm(Context context) {
        if (context == null) {
            return;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_CUSTOM_ALARM, intent, flags);
        am.cancel(pi);
    }

    public static void playTimeSequence(Context context, boolean withChime, TimeAudioPlayer.OnCompleteListener listener) {
        if (context == null) {
            if (listener != null) listener.onComplete();
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int vol = prefs.getInt(KEY_APP_VOLUME, 50);
        boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");
        int chimeNum = withChime ? parseChimeNumber(chimeSound) : 0;

        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:SequenceWakeLock");
            wakeLock.acquire(30_000L);
        }
        final PowerManager.WakeLock finalWakeLock = wakeLock;

        TimeAudioPlayer player = new TimeAudioPlayer(context);
        player.setVolumePercent(vol);
        player.playChimeAndSpeakTime(context, chimeNum, is24h, true, TimeAudioPlayer.STYLE_THE_TIME_IS, () -> {
            player.release();
            if (finalWakeLock != null && finalWakeLock.isHeld()) {
                finalWakeLock.release();
            }
            if (listener != null) {
                listener.onComplete();
            }
        });
    }

    public static void playSingleChime(Context context, String chimeSound) {
        if (context == null) {
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int vol = prefs.getInt(KEY_APP_VOLUME, 50);
        int chimeNum = parseChimeNumber(chimeSound);

        TimeAudioPlayer player = new TimeAudioPlayer(context);
        player.setVolumePercent(vol);
        player.playChime(context, chimeNum, player::release);
    }

    public static void playCustomAlarmBeat(Context context, TimeAudioPlayer.OnCompleteListener listener) {
        if (context == null) {
            if (listener != null) listener.onComplete();
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int vol = prefs.getInt(KEY_APP_VOLUME, 50);
        String alarmSound = prefs.getString("alarmSound", TimeAudioPlayer.ALARM_ROOSTER);

        TimeAudioPlayer player = new TimeAudioPlayer(context);
        player.setVolumePercent(vol);
        player.testAlarmSound(context, alarmSound, () -> {
            player.release();
            if (listener != null) {
                listener.onComplete();
            }
        });
    }
}
