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

    public static final String ALARM_ROOSTER = "rooster";
    public static final String ALARM_BEEP = "beep";

    public static final String STYLE_THE_TIME_IS = "the_time_is";
    public static final String STYLE_IT_IS = "it_is";

    private static final String[] CHIME_FOLDERS = {"audio/chimes", "audio/Chimes"};
    private static final String ALARM_FOLDER = "audio/alarm";
    private static final String VOICE_FOLDER = "audio/voices/rose";

    private static final String FILE_HOURS = "hours.mp3";
    private static final String FILE_ON = "on.mp3";
    private static final String FILE_MINUTES = "minutes.mp3";
    private static final String FILE_OCLOCK = "o'clock.mp3";
    private static final String FILE_OH = "oh.mp3";

    public interface OnCompleteListener {
        void onComplete();
    }

    public interface OnDiagnosticListener {
        void onDiagnostic(String message, boolean isError);
    }

    private Context context;
    private MediaPlayer mediaPlayer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int volumePercent = 100;
    private int playbackToken = 0;
    private OnDiagnosticListener diagnosticListener;

    public TimeAudioPlayer() {
    }

    public TimeAudioPlayer(Context context) {
        if (context != null) {
            this.context = context.getApplicationContext();
        }
    }

    public void setDiagnosticListener(OnDiagnosticListener listener) {
        this.diagnosticListener = listener;
    }

    private void emitDiagnostic(String msg, boolean isError) {
        if (isError) {
            Log.e(TAG, msg);
        } else {
            Log.d(TAG, msg);
        }
        if (diagnosticListener != null) {
            mainHandler.post(() -> {
                try {
                    diagnosticListener.onDiagnostic(msg, isError);
                } catch (Throwable ignored) {
                }
            });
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
        int token = ++playbackToken;
        playSingleAsset(context, assetPath.trim(), token, null);
    }

    private String resolveChimeFileName(int chimeNum) {
        if (chimeNum <= 1) {
            return "chime1.mp3";
        }
        return "chime" + chimeNum + ".mp3";
    }

    private List<String> buildChimeCandidates(int chimeNum) {
        String fileName = resolveChimeFileName(chimeNum);
        List<String> candidates = new ArrayList<>();
        for (String folder : CHIME_FOLDERS) {
            candidates.add(folder + "/" + fileName);
        }
        for (String folder : CHIME_FOLDERS) {
            candidates.add(folder + "/chime.mp3");
        }
        return candidates;
    }

    public void playChime(Context ctx, int chimeNum, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            emitDiagnostic("Chime error: Context is null", true);
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        releasePlayerOnly();

        List<String> candidates = buildChimeCandidates(chimeNum);
        emitDiagnostic("Searching chime: " + resolveChimeFileName(chimeNum), false);
        playChimeCandidate(resolved, candidates, 0, token, listener);
    }

    private void playChimeCandidate(
            Context ctx,
            List<String> candidates,
            int idx,
            int token,
            OnCompleteListener listener
    ) {
        if (token != playbackToken) {
            return;
        }
        if (idx >= candidates.size()) {
            String missingMsg = "MISSING CHIME: " + candidates.get(0);
            emitDiagnostic(missingMsg, true);
            notifyComplete(listener);
            return;
        }

        String path = candidates.get(idx);
        playAssetInternal(ctx, path, token, true, (startedOk, errDetail) -> {
            if (token != playbackToken) {
                return;
            }
            if (startedOk) {
                emitDiagnostic("Playing chime: " + path, false);
                notifyComplete(listener);
            } else {
                if (idx == candidates.size() - 1) {
                    emitDiagnostic("MISSING/FAIL CHIME (" + path + "): " + errDetail, true);
                }
                playChimeCandidate(ctx, candidates, idx + 1, token, listener);
            }
        });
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
        playSingleAsset(resolved, path, token, () -> notifyComplete(listener));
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

        int token = ++playbackToken;
        releasePlayerOnly();

        List<String> fullQueue = new ArrayList<>();
        if (chimeNum > 0) {
            fullQueue.add("__CHIME_" + chimeNum);
        }
        fullQueue.addAll(buildTimeQueue(is24Hour, includeIntro, speechStyle));

        if (fullQueue.isEmpty()) {
            notifyComplete(listener);
            return;
        }
        playCombinedQueue(resolved, fullQueue, 0, token, listener);
    }

    private void playCombinedQueue(
            Context ctx,
            List<String> queue,
            int index,
            int token,
            OnCompleteListener listener
    ) {
        if (token != playbackToken) {
            return;
        }
        if (index >= queue.size()) {
            releasePlayerOnly();
            notifyComplete(listener);
            return;
        }

        String item = queue.get(index);
        if (item.startsWith("__CHIME_")) {
            int chimeNum = 1;
            try {
                chimeNum = Integer.parseInt(item.replace("__CHIME_", ""));
            } catch (NumberFormatException ignored) {
            }
            List<String> candidates = buildChimeCandidates(chimeNum);
            playChimeCandidate(ctx, candidates, 0, token, () ->
                    playCombinedQueue(ctx, queue, index + 1, token, listener)
            );
            return;
        }

        playSingleAsset(ctx, item, token, () ->
                playCombinedQueue(ctx, queue, index + 1, token, listener)
        );
    }

    private List<String> buildTimeQueue(boolean is24Hour, boolean includeIntro, String speechStyle) {
        Calendar now = Calendar.getInstance();
        int rawHour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        List<String> items = new ArrayList<>();

        if (includeIntro) {
            if (STYLE_IT_IS.equals(speechStyle)) {
                items.add(VOICE_FOLDER + "/it is.mp3");
            } else {
                items.add(VOICE_FOLDER + "/the time is.mp3");
            }
        }

        if (is24Hour) {
            int hour24 = (rawHour == 0) ? 24 : rawHour;
            items.add(VOICE_FOLDER + "/" + hour24 + ".mp3");
            items.add(VOICE_FOLDER + "/" + FILE_HOURS);

            if (minute == 0) {
                items.add(VOICE_FOLDER + "/" + FILE_OCLOCK);
            } else {
                items.add(VOICE_FOLDER + "/" + FILE_ON);
                items.add(VOICE_FOLDER + "/" + minute + ".mp3");
                items.add(VOICE_FOLDER + "/" + FILE_MINUTES);
            }
        } else {
            int hour12 = rawHour % 12;
            if (hour12 == 0) {
                hour12 = 12;
            }
            String amPm = (rawHour >= 12) ? "pm.mp3" : "am.mp3";

            items.add(VOICE_FOLDER + "/" + hour12 + ".mp3");

            if (minute == 0) {
                items.add(VOICE_FOLDER + "/" + FILE_OCLOCK);
            } else if (minute < 10) {
                items.add(VOICE_FOLDER + "/" + FILE_OH);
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
        playSingleAsset(ctx, path, token, () -> playQueueAtIndex(ctx, queue, index + 1, token, listener));
    }

    private void playSingleAsset(Context ctx, String assetPath, Integer token, Runnable onDone) {
        playAssetInternal(ctx, assetPath, token, false, (ok, err) -> {
            if (onDone != null) {
                onDone.run();
            }
        });
    }

    private interface SinglePlayCallback {
        void onFinished(boolean startedSuccessfully, String errorDetail);
    }

    private void playAssetInternal(
            Context ctx,
            String assetPath,
            Integer token,
            boolean strictStartCheck,
            SinglePlayCallback onDone
    ) {
        releasePlayerOnly();
        if (token != null && token != playbackToken) {
            return;
        }

        AssetFileDescriptor afd = null;
        try {
            afd = ctx.getAssets().openFd(assetPath);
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
            afd = null;

            applyVolumeToPlayer();

            final boolean[] completedOnce = {false};
            mp.setOnCompletionListener(player -> {
                if (completedOnce[0]) return;
                completedOnce[0] = true;
                releasePlayerOnly();
                if (token == null || token == playbackToken) {
                    if (onDone != null) {
                        mainHandler.post(() -> onDone.onFinished(true, null));
                    }
                }
            });

            mp.setOnErrorListener((player, what, extra) -> {
                String err = "MP error (" + what + "/" + extra + ")";
                Log.e(TAG, err + " on " + assetPath);
                if (completedOnce[0]) return true;
                completedOnce[0] = true;
                releasePlayerOnly();
                if (token == null || token == playbackToken) {
                    if (onDone != null) {
                        mainHandler.post(() -> onDone.onFinished(!strictStartCheck, err));
                    }
                }
                return true;
            });

            mp.prepare();
            mp.start();
        } catch (IOException | RuntimeException e) {
            if (afd != null) {
                try {
                    afd.close();
                } catch (IOException ignored) {
                }
            }
            String err = e.getClass().getSimpleName() + ": " + e.getMessage();
            Log.e(TAG, "Failed to play asset: " + assetPath + " -> " + err, e);
            releasePlayerOnly();
            if (token == null || token == playbackToken) {
                if (onDone != null) {
                    mainHandler.post(() -> onDone.onFinished(!strictStartCheck, err));
                }
            }
        }
    }

    private void applyVolumeToPlayer() {
        if (mediaPlayer == null) {
            return;
        }
        try {
            float vol = volumePercent / 100.0f;
            mediaPlayer.setVolume(vol, vol);
        } catch (IllegalStateException ignored) {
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
            } catch (Exception ignored) {
            }
        });
    }
}
