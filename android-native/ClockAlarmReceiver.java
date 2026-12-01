package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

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

    private static final int INTERVAL_ALARM_REQUEST_CODE = 1001;
    private static final int CUSTOM_ALARM_REQUEST_CODE = 1002;
    public static final String ACTION_CUSTOM_ALARM = "com.app.talkingclock.ACTION_CUSTOM_ALARM";

    @Override
    public void onReceive(Context context, Intent intent) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:AlarmWakeLock");
            wakeLock.acquire(90 * 1000L);
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String action = intent != null ? intent.getAction() : null;

        if (ACTION_CUSTOM_ALARM.equals(action)) {
            boolean alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false);
            if (alarmEnabled) {
                int alarmHour = prefs.getInt(KEY_ALARM_HOUR, 7);
                int alarmMinute = prefs.getInt(KEY_ALARM_MINUTE, 0);
                scheduleCustomAlarm(context, alarmHour, alarmMinute);
                playCustomAlarmBeat(context, wakeLock);
            } else if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
            return;
        }

        int intervalMinutes = prefs.getInt(KEY_INTERVAL, 60);
        boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);

        if (intervalMinutes > 0) {
            scheduleNextAlarm(context, intervalMinutes);
            if (isWithinActiveHourWindow(prefs)) {
                playTimeSequence(context, chimeEnabled, wakeLock);
            } else if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } else if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    private static boolean isWithinActiveHourWindow(SharedPreferences prefs) {
        boolean windowEnabled = prefs.getBoolean(KEY_ACTIVE_WINDOW_ENABLED, false);
        if (!windowEnabled) {
            return true;
        }

        int startHour = prefs.getInt(KEY_START_HOUR, 0);
        int endHour = prefs.getInt(KEY_END_HOUR, 23);
        int currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);

        if (startHour <= endHour) {
            return currentHour >= startHour && currentHour <= endHour;
        } else {
            return currentHour >= startHour || currentHour <= endHour;
        }
    }

    private static float getNormalizedVolume(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int volPercent = prefs.getInt(KEY_APP_VOLUME, 100);
        if (volPercent < 5) volPercent = 5;
        if (volPercent > 100) volPercent = 100;
        return volPercent / 100.0f;
    }

    public static void scheduleNextAlarm(Context context, int intervalMinutes) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
            context,
            INTERVAL_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        if (alarmManager == null) return;

        if (intervalMinutes <= 0) {
            alarmManager.cancel(pendingIntent);
            return;
        }

        long now = System.currentTimeMillis();
        long intervalMs = intervalMinutes * 60L * 1000L;
        long nextTrigger = ((now / intervalMs) + 1L) * intervalMs;

        setExactWakeAlarm(alarmManager, nextTrigger, pendingIntent);
    }

    public static void cancelAlarm(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
            context,
            INTERVAL_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }
    }

    public static void scheduleCustomAlarm(Context context, int hourOfDay, int minute) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
            context,
            CUSTOM_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        if (alarmManager == null) return;

        Calendar target = Calendar.getInstance();
        target.set(Calendar.HOUR_OF_DAY, hourOfDay);
        target.set(Calendar.MINUTE, minute);
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (target.getTimeInMillis() <= System.currentTimeMillis()) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }

        setExactWakeAlarm(alarmManager, target.getTimeInMillis(), pendingIntent);
    }

    public static void cancelCustomAlarm(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
            context,
            CUSTOM_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }
    }

    private static void setExactWakeAlarm(AlarmManager alarmManager, long triggerAtMillis, PendingIntent pendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
        }
    }

    public static void playSingleChime(Context context, String chimeFileName) {
        String safeFile = (chimeFileName != null && !chimeFileName.trim().isEmpty())
            ? chimeFileName.trim()
            : "chime1.mp3";
        List<String> files = new ArrayList<>();
        files.add("public/audio/" + safeFile);
        playNext(context, files, 0, null);
    }

    public static void playCustomAlarmBeat(Context context, PowerManager.WakeLock wakeLock) {
        List<String> files = new ArrayList<>();
        files.add("public/audio/alarm_beat.mp3");
        playNext(context, files, 0, wakeLock);
    }

    private static String resolveRoseAudioPath(Context context) {
        String roseDir = "public/audio/en/rose";
        try {
            String[] files = context.getAssets().list(roseDir);
            if (files != null && files.length > 0) {
                return roseDir;
            }
        } catch (Exception ignored) {
        }
        return "public/audio/en";
    }

    public static void playTimeSequence(Context context, boolean chimeEnabled, PowerManager.WakeLock wakeLock) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");
        String timeFormat = prefs.getString(KEY_TIME_FORMAT, "12h");
        String baseFolder = resolveRoseAudioPath(context);

        Calendar cal = Calendar.getInstance();
        int rawHour = cal.get(Calendar.HOUR_OF_DAY);
        int minutes = cal.get(Calendar.MINUTE);

        int spokenHour = rawHour;
        String amPmFile = null;
        if ("12h".equals(timeFormat)) {
            amPmFile = rawHour >= 12 ? "pm.mp3" : "am.mp3";
            int h12 = rawHour % 12;
            spokenHour = (h12 == 0) ? 12 : h12;
        }

        String hStr = String.format(Locale.US, "%02d", spokenHour);
        String mStr = String.format(Locale.US, "%02d", minutes);

        List<String> files = new ArrayList<>();
        if (chimeEnabled) {
            files.add("public/audio/" + chimeSound);
        }
        files.add(baseFolder + "/prefix.mp3");
        files.add(baseFolder + "/hour_" + hStr + ".mp3");
        files.add(baseFolder + "/connector.mp3");
        files.add(baseFolder + "/min_" + mStr + ".mp3");
        if (amPmFile != null) {
            files.add(baseFolder + "/" + amPmFile);
        }
        files.add(baseFolder + "/suffix.mp3");

        playNext(context, files, 0, wakeLock);
    }

    private static void playNext(Context context, List<String> files, int index, PowerManager.WakeLock wakeLock) {
        if (index >= files.size()) {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
            return;
        }

        String assetPath = files.get(index);
        float vol = getNormalizedVolume(context);
        MediaPlayer mp = new MediaPlayer();
        try {
            AssetFileDescriptor afd = context.getAssets().openFd(assetPath);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            mp.setVolume(vol, vol);
            mp.prepare();
            mp.setOnCompletionListener(player -> {
                player.release();
                playNext(context, files, index + 1, wakeLock);
            });
            mp.setOnErrorListener((player, what, extra) -> {
                player.release();
                playNext(context, files, index + 1, wakeLock);
                return true;
            });
            mp.start();
        } catch (Exception e) {
            mp.release();
            playNext(context, files, index + 1, wakeLock);
        }
    }
}
