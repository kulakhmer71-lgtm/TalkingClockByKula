package com.example.talkingclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

public class ClockAlarmReceiver extends BroadcastReceiver {

    public static final String EXTRA_ALARM_SOUND_PATH = "extra_alarm_sound_path";
    private static final long WAKE_LOCK_TIMEOUT_MS = 35_000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        PowerManager powerManager = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "TalkingClockDate:AlarmWakeLock"
            );
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS);
        }

        final PowerManager.WakeLock finalWakeLock = wakeLock;
        String alarmAsset = intent != null ? intent.getStringExtra(EXTRA_ALARM_SOUND_PATH) : null;
        if (alarmAsset == null || alarmAsset.trim().isEmpty()) {
            alarmAsset = TimeAudioPlayer.DEFAULT_CHIME_PATH;
        }

        TimeAudioPlayer player = new TimeAudioPlayer(appContext);
        player.playAlarmTwiceThenSpeakTime(alarmAsset, () -> {
            if (finalWakeLock != null && finalWakeLock.isHeld()) {
                try {
                    finalWakeLock.release();
                } catch (RuntimeException ignored) {
                }
            }
        });
    }
}
