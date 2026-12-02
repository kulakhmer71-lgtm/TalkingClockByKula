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

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class TimeAudioPlayer {
    private static final String TAG = "TimeAudioPlayer";

    public static final String ALARM_ROOSTER = "Rooster";
    public static final String ALARM_BEEP = "Beep";

    public static final String STYLE_THE_TIME_IS = "the_time_is";
    public static final String STYLE_IT_IS = "it_is";

    private static final String[] ALARM_CANDIDATE_FOLDERS = new String[]{
            "audio/alarm",
            "alarm"
    };

    private static final String[] CHIME_CANDIDATE_FOLDERS = new String[]{
            "audio/chimes",
            "audio/chime",
            "chimes",
            "chime"
    };

    private static final String[] VOICE_CANDIDATE_FOLDERS = new String[]{
            "audio/voices/rose",
            "voices/en/rose",
            "voices/rose"
    };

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

        for (String folder : CHIME_CANDIDATE_FOLDERS) {
            String[] candidates = new String[]{
                    folder + "/chime" + safeNum + ".mp3",
                    folder + "/chime_" + safeNum + ".mp3",
                    folder + "/" + safeNum + ".mp3"
            };
            for (String path : candidates) {
                if (assetExists(resolved, path)) {
                    playSingleAsset(resolved, path, token, () -> notifyComplete(listener));
                    return;
                }
            }
        }

        Log.w(TAG, "Chime mp3 asset not found for chime " + safeNum);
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

        String trimmed = alarmName.trim();
        String titleCase = normalizeAlarmName(trimmed);
        String lowerCase = trimmed.toLowerCase(Locale.US);

        for (String folder : ALARM_CANDIDATE_FOLDERS) {
            String[] candidates = new String[]{
                    folder + "/" + titleCase + ".mp3",
                    folder + "/" + lowerCase + ".mp3",
                    folder + "/" + trimmed + ".mp3"
            };
            for (String path : candidates) {
                if (assetExists(resolved, path)) {
                    playSingleAsset(resolved, path, token, () -> notifyComplete(listener));
                    return;
                }
            }
        }

        Log.w(TAG, "Alarm mp3 asset not found for: " + alarmName);
        notifyComplete(listener);
    }

    public void speakCurrentTime(Context ctx, boolean is24Hour, boolean includePrefix, OnCompleteListener listener) {
        speakCurrentTime(ctx, is24Hour, includePrefix, STYLE_THE_TIME_IS, listener);
    }

    public void speakCurrentTime(Context ctx, boolean is24Hour, boolean includePrefix, String speechStyle, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        int token = ++playbackToken;
        releasePlayerOnly();

        String voiceFolder = resolveVoiceFolder(resolved);
        List<String> queue = buildTimeQueue(resolved, voiceFolder, is24Hour, includePrefix, speechStyle);
        if (queue.isEmpty()) {
            notifyComplete(listener);
            return;
        }
        playQueueAtIndex(resolved, queue, 0, token, listener);
    }

    public void playChimeAndSpeakTime(Context ctx, int chimeNum, boolean is24Hour, boolean includePrefix, OnCompleteListener listener) {
        playChimeAndSpeakTime(ctx, chimeNum, is24Hour, includePrefix, STYLE_THE_TIME_IS, listener);
    }

    public void playChimeAndSpeakTime(Context ctx, int chimeNum, boolean is24Hour, boolean includePrefix, String speechStyle, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        if (chimeNum > 0) {
            playChime(resolved, chimeNum, () -> speakCurrentTime(resolved, is24Hour, includePrefix, speechStyle, listener));
        } else {
            speakCurrentTime(resolved, is24Hour, includePrefix, speechStyle, listener);
        }
    }

    private String resolveVoiceFolder(Context ctx) {
        for (String candidate : VOICE_CANDIDATE_FOLDERS) {
            if (assetExists(ctx, candidate + "/1.mp3")
                    || assetExists(ctx, candidate + "/the_time_is.mp3")
                    || assetExists(ctx, candidate + "/it_is.mp3")) {
                return candidate;
            }
        }
        return VOICE_CANDIDATE_FOLDERS[0];
    }

    private String resolvePrefixAsset(Context ctx, String baseFolder, String speechStyle) {
        String[] candidates = STYLE_IT_IS.equals(speechStyle)
                ? new String[]{
                        baseFolder + "/it_is.mp3",
                        baseFolder + "/itis.mp3",
                        baseFolder + "/it-is.mp3"
                }
                : new String[]{
                        baseFolder + "/the_time_is.mp3",
                        baseFolder + "/thetimeis.mp3",
                        baseFolder + "/the-time-is.mp3"
                };

        for (String path : candidates) {
            if (assetExists(ctx, path)) {
                return path;
            }
        }
        return candidates[0];
    }

    private List<String> buildTimeQueue(Context ctx, String baseFolder, boolean is24Hour, boolean includePrefix, String speechStyle) {
        Calendar now = Calendar.getInstance();
        int rawHour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        List<String> items = new ArrayList<>();

        if (includePrefix) {
            items.add(resolvePrefixAsset(ctx, baseFolder, speechStyle));
        }

        if (is24Hour) {
            int hour24 = (rawHour == 0) ? 24 : rawHour;
            items.add(baseFolder + "/" + hour24 + ".mp3");

            if (minute == 0) {
                items.add(baseFolder + "/oclock.mp3");
            } else if (minute < 10) {
                items.add(baseFolder + "/o.mp3");
                items.add(baseFolder + "/on.mp3");
                items.add(baseFolder + "/" + minute + ".mp3");
                items.add(baseFolder + "/minutes.mp3");
            } else {
                items.add(baseFolder + "/on.mp3");
                items.add(baseFolder + "/" + minute + ".mp3");
                items.add(baseFolder + "/minutes.mp3");
            }
        } else {
            int hour12 = rawHour % 12;
            if (hour12 == 0) {
                hour12 = 12;
            }
            String amPm = (rawHour >= 12) ? "pm.mp3" : "am.mp3";

            items.add(baseFolder + "/" + hour12 + ".mp3");

            if (minute == 0) {
                items.add(baseFolder + "/oclock.mp3");
            } else if (minute < 10) {
                items.add(baseFolder + "/o.mp3");
                items.add(baseFolder + "/" + minute + ".mp3");
            } else {
                items.add(baseFolder + "/" + minute + ".mp3");
            }

            items.add(baseFolder + "/" + amPm);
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
            releasePlayerOnly();
            if (token == null || token == playbackToken) {
                if (onDone != null) onDone.run();
            }
        }
    }

    private boolean assetExists(Context ctx, String assetPath) {
        try (AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath)) {
            return afd.getLength() >= 0;
        } catch (IOException e) {
            return false;
        }
    }

    private String normalizeAlarmName(String name) {
        if (ALARM_ROOSTER.equalsIgnoreCase(name)) {
            return ALARM_ROOSTER;
        }
        if (ALARM_BEEP.equalsIgnoreCase(name)) {
            return ALARM_BEEP;
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1).toLowerCase(Locale.US);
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
