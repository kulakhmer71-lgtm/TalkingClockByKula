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
    private static final int ALARM_REQUEST_CODE = 1001;

    @Override
    public void onReceive(Context context, Intent intent) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:AlarmWakeLock");
            wakeLock.acquire(60 * 1000L);
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int intervalMinutes = prefs.getInt(KEY_INTERVAL, 60);
        boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);

        if (intervalMinutes > 0) {
            scheduleNextAlarm(context, intervalMinutes);
            playTimeSequence(context, chimeEnabled, wakeLock);
        } else if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    public static void scheduleNextAlarm(Context context, int intervalMinutes) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, pendingIntent);
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, pendingIntent);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, pendingIntent);
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, nextTrigger, pendingIntent);
        }
    }

    public static void cancelAlarm(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }
    }

    public static void playTimeSequence(Context context, boolean chimeEnabled, PowerManager.WakeLock wakeLock) {
        Calendar cal = Calendar.getInstance();
        int hours = cal.get(Calendar.HOUR_OF_DAY);
        int minutes = cal.get(Calendar.MINUTE);

        String hStr = String.format(Locale.US, "%02d", hours);
        String mStr = String.format(Locale.US, "%02d", minutes);

        List<String> files = new ArrayList<>();
        if (chimeEnabled) {
            files.add("public/audio/chime.mp3");
        }
        files.add("public/audio/prefix.mp3");
        files.add("public/audio/hour_" + hStr + ".mp3");
        files.add("public/audio/connector.mp3");
        files.add("public/audio/min_" + mStr + ".mp3");
        files.add("public/audio/suffix.mp3");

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
        MediaPlayer mp = new MediaPlayer();
        try {
            AssetFileDescriptor afd = context.getAssets().openFd(assetPath);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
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
