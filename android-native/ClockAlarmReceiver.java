package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

public class TalkingClockAlarmReceiver extends BroadcastReceiver {
    public static final String EXTRA_CHIME_NUM = "extra_chime_num";
    public static final String EXTRA_IS_24_HOUR = "extra_is_24_hour";
    public static final String EXTRA_INCLUDE_INTRO = "extra_include_intro";
    public static final String EXTRA_SPEECH_STYLE = "extra_speech_style";
    public static final String EXTRA_VOLUME_PERCENT = "extra_volume_percent";
    private static final int REQUEST_CODE_CLOCK = 2026;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            return;
        }

        if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }

        int chimeNum = intent != null ? intent.getIntExtra(EXTRA_CHIME_NUM, 1) : 1;
        boolean is24Hour = intent != null && intent.getBooleanExtra(EXTRA_IS_24_HOUR, false);
        boolean includeIntro = intent == null || intent.getBooleanExtra(EXTRA_INCLUDE_INTRO, true);
        String speechStyle = (intent != null && intent.getStringExtra(EXTRA_SPEECH_STYLE) != null)
                ? intent.getStringExtra(EXTRA_SPEECH_STYLE)
                : TimeAudioPlayer.STYLE_THE_TIME_IS;
        int volumePercent = intent != null ? intent.getIntExtra(EXTRA_VOLUME_PERCENT, 100) : 100;

        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:SpeakWakeLock");
            wakeLock.acquire(30_000L);
        }

        final PowerManager.WakeLock finalWakeLock = wakeLock;
        TimeAudioPlayer player = new TimeAudioPlayer(context);
        player.setVolumePercent(volumePercent);
        player.playChimeAndSpeakTime(context, chimeNum, is24Hour, includeIntro, speechStyle, () -> {
            player.release();
            if (finalWakeLock != null && finalWakeLock.isHeld()) {
                finalWakeLock.release();
            }
        });
    }

    public static void scheduleExactAlarmAt(
            Context context,
            long triggerAtMillis,
            int chimeNum,
            boolean is24Hour,
            boolean includeIntro,
            String speechStyle,
            int volumePercent
    ) {
        if (context == null) {
            return;
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }

        Intent intent = new Intent(context, TalkingClockAlarmReceiver.class);
        intent.putExtra(EXTRA_CHIME_NUM, chimeNum);
        intent.putExtra(EXTRA_IS_24_HOUR, is24Hour);
        intent.putExtra(EXTRA_INCLUDE_INTRO, includeIntro);
        intent.putExtra(EXTRA_SPEECH_STYLE, speechStyle);
        intent.putExtra(EXTRA_VOLUME_PERCENT, volumePercent);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_CLOCK,
                intent,
                flags
        );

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
}
