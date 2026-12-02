package com.app.talkingclock;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.util.Log;

import java.io.IOException;

public class TimeAudioPlayer {
    private static final String TAG = "TimeAudioPlayer";

    // ឈ្មោះសំឡេងក្នុង folder alarm (ផ្ដើមដោយអក្សរធំពីមុខ)
    public static final String ALARM_ROOSTER = "Rooster";
    public static final String ALARM_BEEP = "Beep";

    private static final String ALARM_FOLDER = "alarm";

    private Context context;
    private MediaPlayer mediaPlayer;
    private int volumePercent = 100;

    public TimeAudioPlayer() {
    }

    public TimeAudioPlayer(Context context) {
        if (context != null) {
            this.context = context.getApplicationContext();
        }
    }

    public void attachContext(Context context) {
        if (context != null) {
            this.context = context.getApplicationContext();
        }
    }

    public void setVolumePercent(int volumePercent) {
        this.volumePercent = Math.max(0, Math.min(100, volumePercent));
        applyVolumeToPlayer();
    }

    public int getVolumePercent() {
        return volumePercent;
    }

    public void playAlarm(String alarmName) {
        if (context == null || alarmName == null || alarmName.trim().isEmpty()) {
            return;
        }

        String normalizedName = normalizeAlarmName(alarmName.trim());
        playAssetFile(ALARM_FOLDER + "/" + normalizedName + ".mp3", normalizedName);
    }

    public void playAsset(String assetPath) {
        if (context == null || assetPath == null || assetPath.trim().isEmpty()) {
            return;
        }
        playAssetFile(assetPath.trim(), null);
    }

    private String normalizeAlarmName(String name) {
        if (ALARM_ROOSTER.equalsIgnoreCase(name)) {
            return ALARM_ROOSTER; // "Rooster"
        }
        if (ALARM_BEEP.equalsIgnoreCase(name)) {
            return ALARM_BEEP; // "Beep"
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private void playAssetFile(String assetPath, String fallbackAlarmName) {
        stop();

        try {
            AssetFileDescriptor afd = context.getAssets().openFd(assetPath);
            mediaPlayer = new MediaPlayer();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                mediaPlayer.setAudioAttributes(attrs);
            } else {
                mediaPlayer.setAudioStreamType(AudioManager.STREAM_ALARM);
            }

            mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();

            applyVolumeToPlayer();

            mediaPlayer.setOnCompletionListener(mp -> stop());
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                Log.e(TAG, "MediaPlayer error playing " + assetPath + ": what=" + what + ", extra=" + extra);
                stop();
                return true;
            });

            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (IOException e) {
            if (fallbackAlarmName != null && !assetPath.endsWith(".wav")) {
                playAssetFile(ALARM_FOLDER + "/" + fallbackAlarmName + ".wav", null);
            } else {
                Log.e(TAG, "Failed to play asset: " + assetPath, e);
                stop();
            }
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error playing asset: " + assetPath, e);
            stop();
        }
    }

    private void applyVolumeToPlayer() {
        if (mediaPlayer == null) {
            return;
        }
        try {
            float vol = volumePercent / 100.0f;
            mediaPlayer.setVolume(vol, vol);
        } catch (IllegalStateException e) {
            Log.w(TAG, "MediaPlayer not in valid state for setVolume", e);
        }
    }

    public void stop() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            try {
                mediaPlayer.reset();
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }

    public void release() {
        stop();
    }
}
