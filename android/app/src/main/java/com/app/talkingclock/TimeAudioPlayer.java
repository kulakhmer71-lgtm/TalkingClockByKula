package com.app.talkingclock;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class TimeAudioPlayer {
    private static final String TAG = "TimeAudioPlayer";

    public static final String ALARM_ROOSTER = "rooster";
    public static final String ALARM_BEEP = "beep";

    public static final String STYLE_THE_TIME_IS = "the_time_is";
    public static final String STYLE_IT_IS = "it_is";

    private static final String CHIME_FOLDER = "audio/chimes";
    private static final String ALARM_FOLDER = "audio/alarm";
    private static final String VOICE_FOLDER = "audio/voices/rose";

    public interface OnCompleteListener {
        void onComplete();
    }

    private Context context;
    private MediaPlayer mediaPlayer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int volumePercent = 100;
    private int playbackToken = 0;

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

    private Context resolveContext(Context ctx) {
        if (ctx != null) {
            this.context = ctx.getApplicationContext();
        }
        return this.context;
    }

    public void setVolumePercent(int volumePercent) {
        this.volumePercent = Math.max(0, Math.min(100, volumePercent));
        applyVolumeToPlayer();
    }

    public int getVolumePercent() {
        return volumePercent;
    }

    public void playAlarm(String alarmName) {
        testAlarmSound(this.context, alarmName, null);
    }

    public void playAsset(String assetPath) {
        if (context == null || assetPath == null || assetPath.trim().isEmpty()) {
            return;
        }
        playSingleAsset(context, assetPath.trim(), null, null);
    }

    public void playChime(Context ctx, int chimeNum, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        int safeNum = Math.max(1, chimeNum);
        int token = ++playbackToken;
        releasePlayerOnly();

        String path = CHIME_FOLDER + "/chime" + safeNum + ".mp3";
        if (assetExists(resolved, path)) {
            playSingleAsset(resolved, path, token, () -> notifyComplete(listener));
            return;
        }

        Log.w(TAG, "Missing chime asset: " + path);
        showDebugToast(resolved, "Missing: " + path);
        notifyComplete(listener);
    }

    public void testAlarmSound(Context ctx, String alarmName, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null || alarmName == null || alarmName.trim().isEmpty()) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        releasePlayerOnly();

        String fileName = alarmName.trim().toLowerCase(Locale.US);
        String path = ALARM_FOLDER + "/" + fileName + ".mp3";
        if (assetExists(resolved, path)) {
            playSingleAsset(resolved, path, token, () -> notifyComplete(listener));
            return;
        }

        Log.w(TAG, "Missing alarm asset: " + path);
        showDebugToast(resolved, "Missing: " + path);
        notifyComplete(listener);
    }

    public void speakCurrentTime(Context ctx, boolean is24Hour, boolean includeIntro, OnCompleteListener listener) {
        speakCurrentTime(ctx, is24Hour, includeIntro, STYLE_THE_TIME_IS, listener);
    }

    public void speakCurrentTime(Context ctx, boolean is24Hour, boolean includeIntro, String speechStyle, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        int token = ++playbackToken;
        releasePlayerOnly();

        List<String> queue = buildTimeQueue(is24Hour, includeIntro, speechStyle);
        if (queue.isEmpty()) {
            notifyComplete(listener);
            return;
        }
        playQueueAtIndex(resolved, queue, 0, token, listener);
    }

    public void playChimeAndSpeakTime(Context ctx, int chimeNum, boolean is24Hour, boolean includeIntro, OnCompleteListener listener) {
        playChimeAndSpeakTime(ctx, chimeNum, is24Hour, includeIntro, STYLE_THE_TIME_IS, listener);
    }

    public void playChimeAndSpeakTime(Context ctx, int chimeNum, boolean is24Hour, boolean includeIntro, String speechStyle, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        if (chimeNum > 0) {
            playChime(resolved, chimeNum, () -> speakCurrentTime(resolved, is24Hour, includeIntro, speechStyle, listener));
        } else {
            speakCurrentTime(resolved, is24Hour, includeIntro, speechStyle, listener);
        }
    }

    private List<String> buildTimeQueue(boolean is24Hour, boolean includeIntro, String speechStyle) {
        Calendar now = Calendar.getInstance();
        int rawHour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        List<String> items = new ArrayList<>();

        if (includeIntro) {
            if (STYLE_IT_IS.equals(speechStyle)) {
                items.add(VOICE_FOLDER + "/itis.mp3");
            } else {
                items.add(VOICE_FOLDER + "/thetimeis.mp3");
            }
        }

        if (is24Hour) {
            int hour24 = (rawHour == 0) ? 24 : rawHour;
            items.add(VOICE_FOLDER + "/" + hour24 + ".mp3");
            items.add(VOICE_FOLDER + "/hour.mp3");

            if (minute == 0) {
                items.add(VOICE_FOLDER + "/oclock.mp3");
            } else {
                items.add(VOICE_FOLDER + "/on.mp3");
                items.add(VOICE_FOLDER + "/" + minute + ".mp3");
                items.add(VOICE_FOLDER + "/minutes.mp3");
            }
        } else {
            int hour12 = rawHour % 12;
            if (hour12 == 0) {
                hour12 = 12;
            }
            String amPm = (rawHour >= 12) ? "pm.mp3" : "am.mp3";

            items.add(VOICE_FOLDER + "/" + hour12 + ".mp3");

            if (minute == 0) {
                items.add(VOICE_FOLDER + "/oclock.mp3");
            } else if (minute < 10) {
                items.add(VOICE_FOLDER + "/o.mp3");
                items.add(VOICE_FOLDER + "/" + minute + ".mp3");
            } else {
                items.add(VOICE_FOLDER + "/" + minute + ".mp3");
            }

            items.add(VOICE_FOLDER + "/" + amPm);
        }

        return items;
    }

    private void playQueueAtIndex(Context ctx, List<String> queue, int index, int token, OnCompleteListener listener) {
        if (token != playbackToken) {
            return;
        }
        if (index >= queue.size()) {
            releasePlayerOnly();
            notifyComplete(listener);
            return;
        }

        String path = queue.get(index);
        if (!assetExists(ctx, path)) {
            Log.w(TAG, "Missing audio asset, skipping: " + path);
            showDebugToast(ctx, "Missing: " + path);
            playQueueAtIndex(ctx, queue, index + 1, token, listener);
            return;
        }

        playSingleAsset(ctx, path, token, () -> playQueueAtIndex(ctx, queue, index + 1, token, listener));
    }

    private void playSingleAsset(Context ctx, String assetPath, Integer token, Runnable onDone) {
        releasePlayerOnly();
        try {
            AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
            MediaPlayer mp = new MediaPlayer();
            mediaPlayer = mp;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                mp.setAudioAttributes(attrs);
            } else {
                mp.setAudioStreamType(AudioManager.STREAM_ALARM);
            }

            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();

            applyVolumeToPlayer();

            mp.setOnCompletionListener(player -> {
                releasePlayerOnly();
                if (token == null || token == playbackToken) {
                    if (onDone != null) onDone.run();
                }
            });

            mp.setOnErrorListener((player, what, extra) -> {
                Log.e(TAG, "MediaPlayer error on " + assetPath + " (" + what + ", " + extra + ")");
                showDebugToast(ctx, "MP err: " + assetPath + " (" + what + ")");
                releasePlayerOnly();
                if (token == null || token == playbackToken) {
                    if (onDone != null) onDone.run();
                }
                return true;
            });

            mp.prepare();
            mp.start();
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Failed playing asset: " + assetPath, e);
            showDebugToast(ctx, "Err: " + assetPath + " -> " + e.getMessage());
            releasePlayerOnly();
            if (token == null || token == playbackToken) {
                if (onDone != null) onDone.run();
            }
        }
    }

    private void showDebugToast(Context ctx, String msg) {
        if (ctx == null || msg == null) return;
        mainHandler.post(() -> {
            try {
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        });
    }

    private boolean assetExists(Context ctx, String assetPath) {
        try (AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath)) {
            return afd.getLength() >= 0;
        } catch (IOException e) {
            return false;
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

    private void releasePlayerOnly() {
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

    public void stop() {
        playbackToken++;
        mainHandler.removeCallbacksAndMessages(null);
        releasePlayerOnly();
    }

    public void release() {
        stop();
    }

    private void notifyComplete(OnCompleteListener listener) {
        if (listener == null) {
            return;
        }
        mainHandler.post(() -> {
            try {
                listener.onComplete();
            } catch (Exception e) {
                Log.e(TAG, "Error in OnCompleteListener", e);
            }
        });
    }
}
