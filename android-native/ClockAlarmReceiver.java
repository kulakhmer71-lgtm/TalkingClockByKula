package com.example.talkingclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

public class ClockAlarmReceiver extends BroadcastReceiver {

    public static final String EXTRA_ALARM_SOUND_PATH = "extra_alarm_sound_path";
    private static final String DEFAULT_CHIME_ASSET = "audio/chimes/chime_bell.mp3";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        PowerManager pm = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClockDate:AlarmWakeLock");
            wakeLock.acquire(30_000L);
        }

        final PowerManager.WakeLock finalWakeLock = wakeLock;
        String alarmAsset = intent != null ? intent.getStringExtra(EXTRA_ALARM_SOUND_PATH) : null;
        if (alarmAsset == null || alarmAsset.trim().isEmpty()) {
            alarmAsset = DEFAULT_CHIME_ASSET;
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
