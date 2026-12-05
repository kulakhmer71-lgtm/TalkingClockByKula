package com.app.talkingclock;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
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

    private static final String CHIME_FOLDER = "audio/chimes";
    private static final String ALARM_FOLDER = "audio/alarm";
    private static final String VOICE_FOLDER = "audio/voices/rose";

    private static final String FILE_HOURS = "hours.mp3";
    private static final String FILE_ON = "on.mp3";
    private static final String FILE_MINUTES = "minutes.mp3";
    private static final String FILE_OCLOCK = "o'clock.mp3";
    private static final String FILE_OH = "oh.mp3";

    private static final long CHIME_TO_SPEECH_GAP_MS = 0L;
    private static final long CLIP_TRANSITION_GAP_MS = 0L;

    public interface OnCompleteListener {
        void onComplete();
    }

    public interface OnDiagnosticListener {
        void onDiagnostic(String message, boolean isError);
    }

    private Context context;
    private MediaPlayer playerA;
    private MediaPlayer playerB;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int playbackToken = 0;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean hasAudioFocus = false;

    private final AudioManager.OnAudioFocusChangeListener focusChangeListener = focusChange -> {
        if (playerA != null) {
            try {
                playerA.setVolume(1.0f, 1.0f);
            } catch (IllegalStateException ignored) {
            }
        }
        if (playerB != null) {
            try {
                playerB.setVolume(1.0f, 1.0f);
            } catch (IllegalStateException ignored) {
            }
        }
    };

    public TimeAudioPlayer() {
    }

    public TimeAudioPlayer(Context context) {
        if (context != null) {
            this.context = context.getApplicationContext();
            this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        }
    }

    public void setDiagnosticListener(OnDiagnosticListener listener) {
    }

    private Context resolveContext(Context ctx) {
        if (ctx != null) {
            this.context = ctx.getApplicationContext();
        }
        if (this.context != null && this.audioManager == null) {
            this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        }
        return this.context;
    }

    private AudioAttributes buildMediaSpeechAttributes() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
    }

    private void requestPlaybackAudioFocus() {
        if (audioManager == null && context != null) {
            audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        }
        if (audioManager == null) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (audioFocusRequest == null) {
                    audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                            .setAudioAttributes(buildMediaSpeechAttributes())
                            .setAcceptsDelayedFocusGain(true)
                            .setWillPauseWhenDucked(false)
                            .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                            .build();
                }
                int res = audioManager.requestAudioFocus(audioFocusRequest);
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                        || res == AudioManager.AUDIOFOCUS_REQUEST_DELAYED);
            } else {
                int res = audioManager.requestAudioFocus(
                        focusChangeListener,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                );
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            }
        } catch (Throwable ignored) {
        }
    }

    private void abandonPlaybackAudioFocus() {
        if (!hasAudioFocus && audioFocusRequest == null) {
            return;
        }
        if (audioManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                    audioManager.abandonAudioFocusRequest(audioFocusRequest);
                } else {
                    audioManager.abandonAudioFocus(focusChangeListener);
                }
            } catch (Throwable ignored) {
            }
        }
        hasAudioFocus = false;
    }

    private String resolveChimeFileName(int chimeNum) {
        if (chimeNum == 2) {
            return "chime2.mp3";
        }
        if (chimeNum == 3) {
            return "chime3.mp3";
        }
        return "chime1.mp3";
    }

    private List<String> buildChimeCandidates(int chimeNum) {
        String fileName = resolveChimeFileName(chimeNum);
        List<String> candidates = new ArrayList<>();
        candidates.add(CHIME_FOLDER + "/" + fileName);
        if (!"chime1.mp3".equals(fileName)) {
            candidates.add(CHIME_FOLDER + "/chime1.mp3");
        }
        candidates.add(CHIME_FOLDER + "/chime.mp3");
        return candidates;
    }

    private String resolveFirstAvailableAsset(Context ctx, List<String> candidates) {
        if (ctx == null || candidates == null) {
            return null;
        }
        for (String path : candidates) {
            try (AssetFileDescriptor afd = ctx.getAssets().openFd(path)) {
                if (afd != null && afd.getLength() > 0) {
                    return path;
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    private String resolveAlarmAssetPath(String alarmName) {
        if (alarmName == null || alarmName.trim().isEmpty()) {
            return null;
        }
        String fileName = alarmName.trim().toLowerCase(Locale.US);
        return ALARM_FOLDER + "/" + fileName + ".mp3";
    }

    public void playChime(Context ctx, int chimeNum, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        List<String> candidates = buildChimeCandidates(chimeNum);
        String chimePath = resolveFirstAvailableAsset(resolved, candidates);
        if (chimePath == null) {
            notifyComplete(listener);
            return;
        }
        requestPlaybackAudioFocus();
        List<String> singleQueue = new ArrayList<>();
        singleQueue.add(chimePath);
        playQueueSeamless(resolved, singleQueue, token, () -> notifyComplete(listener));
    }

    public void testAlarmSound(Context ctx, String alarmName, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        String path = resolveAlarmAssetPath(alarmName);
        if (resolved == null || path == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        requestPlaybackAudioFocus();
        playSingleAsset(resolved, path, token, () -> notifyComplete(listener));
    }

    public void playAlarmTwiceThenSpeakTime(
            Context ctx,
            String alarmName,
            boolean is24Hour,
            boolean includeIntro,
            String speechStyle,
            OnCompleteListener listener
    ) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        String alarmPath = resolveAlarmAssetPath(alarmName);
        List<String> fullQueue = new ArrayList<>();
        if (alarmPath != null) {
            fullQueue.add(alarmPath);
            fullQueue.add(alarmPath);
        }
        fullQueue.addAll(buildTimeQueue(is24Hour, includeIntro, speechStyle));

        if (fullQueue.isEmpty()) {
            releasePlayersOnly();
            notifyComplete(listener);
            return;
        }
        requestPlaybackAudioFocus();
        playQueueSeamless(resolved, fullQueue, token, () -> notifyComplete(listener));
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
        List<String> queue = buildTimeQueue(is24Hour, includeIntro, speechStyle);
        if (queue.isEmpty()) {
            releasePlayersOnly();
            notifyComplete(listener);
            return;
        }
        requestPlaybackAudioFocus();
        playQueueSeamless(resolved, queue, token, () -> notifyComplete(listener));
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
        List<String> speechQueue = buildTimeQueue(is24Hour, includeIntro, speechStyle);
        List<String> combinedQueue = new ArrayList<>();

        if (chimeNum > 0) {
            String chimePath = resolveFirstAvailableAsset(resolved, buildChimeCandidates(chimeNum));
            if (chimePath != null) {
                combinedQueue.add(chimePath);
            }
        }
        combinedQueue.addAll(speechQueue);

        if (combinedQueue.isEmpty()) {
            releasePlayersOnly();
            notifyComplete(listener);
            return;
        }

        requestPlaybackAudioFocus();

        if (chimeNum > 0 && !combinedQueue.isEmpty() && CHIME_TO_SPEECH_GAP_MS > 0L) {
            String firstClip = combinedQueue.remove(0);
            playSingleAsset(resolved, firstClip, token, () -> {
                if (token != playbackToken) {
                    return;
                }
                mainHandler.postDelayed(() -> {
                    if (token != playbackToken) {
                        return;
                    }
                    playQueueSeamless(resolved, combinedQueue, token, () -> notifyComplete(listener));
                }, CHIME_TO_SPEECH_GAP_MS);
            });
        } else {
            playQueueSeamless(resolved, combinedQueue, token, () -> notifyComplete(listener));
        }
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

    private void applyAudioAttributes(MediaPlayer mp) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            mp.setAudioAttributes(buildMediaSpeechAttributes());
        } else {
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        }
    }

    private MediaPlayer createConfiguredPlayer() {
        MediaPlayer mp = new MediaPlayer();
        applyAudioAttributes(mp);
        return mp;
    }

    private void configureAndLoadPlayer(Context ctx, MediaPlayer mp, String assetPath) throws IOException {
        try {
            if (mp.isPlaying()) {
                mp.stop();
            }
        } catch (IllegalStateException ignored) {
        }
        mp.reset();
        applyAudioAttributes(mp);

        AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
        try {
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
        } finally {
            afd.close();
        }
        mp.setVolume(1.0f, 1.0f);
        mp.prepare();
    }

    private void playQueueSeamless(Context ctx, List<String> queue, int token, Runnable onAllDone) {
        if (token != playbackToken) {
            return;
        }
        if (queue.isEmpty()) {
            releasePlayersOnly();
            if (onAllDone != null) {
                onAllDone.run();
            }
            return;
        }

        if (playerA == null) playerA = createConfiguredPlayer();
        if (playerB == null) playerB = createConfiguredPlayer();

        final int[] indexHolder = {0};
        final boolean[] slotA = {true};
        final boolean[] standbyReady = {false};

        final Runnable stepRunner = new Runnable() {
            @Override
            public void run() {
                if (token != playbackToken) {
                    return;
                }
                int idx = indexHolder[0];
                if (idx >= queue.size()) {
                    releasePlayersOnly();
                    if (onAllDone != null) {
                        onAllDone.run();
                    }
                    return;
                }

                MediaPlayer active = slotA[0] ? playerA : playerB;
                MediaPlayer standby = slotA[0] ? playerB : playerA;
                slotA[0] = !slotA[0];
                indexHolder[0] = idx + 1;

                String currentPath = queue.get(idx);
                final boolean[] completedOnce = {false};
                final Runnable advanceNext = () -> {
                    if (completedOnce[0]) return;
                    completedOnce[0] = true;
                    if (token != playbackToken) {
                        releasePlayersOnly();
                        return;
                    }
                    if (CLIP_TRANSITION_GAP_MS > 0L) {
                        mainHandler.postDelayed(this, CLIP_TRANSITION_GAP_MS);
                    } else {
                        run();
                    }
                };

                active.setOnCompletionListener(player -> advanceNext.run());

                active.setOnErrorListener((player, what, extra) -> {
                    Log.e(TAG, "MP error (" + what + "/" + extra + ") on " + currentPath);
                    advanceNext.run();
                    return true;
                });

                try {
                    if (!standbyReady[0]) {
                        configureAndLoadPlayer(ctx, active, currentPath);
                    }
                    standbyReady[0] = false;
                    active.start();

                    int nextIdx = indexHolder[0];
                    if (nextIdx < queue.size() && token == playbackToken) {
                        try {
                            configureAndLoadPlayer(ctx, standby, queue.get(nextIdx));
                            standbyReady[0] = true;
                        } catch (IOException ignored) {
                            standbyReady[0] = false;
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    standbyReady[0] = false;
                    Log.e(TAG, "Failed to play asset: " + currentPath, e);
                    advanceNext.run();
                }
            }
        };

        if (Looper.myLooper() == Looper.getMainLooper()) {
            stepRunner.run();
        } else {
            mainHandler.post(stepRunner);
        }
    }

    private void playSingleAsset(Context ctx, String assetPath, Integer token, Runnable onDone) {
        playSingleAssetBlockingUntilFinish(ctx, assetPath, token, false, (ok, err) -> {
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }

    private interface SinglePlayCallback {
        void onFinished(boolean finishedSuccessfully, String errorDetail);
    }

    private void playSingleAssetBlockingUntilFinish(
            Context ctx,
            String assetPath,
            Integer token,
            boolean strictStartCheck,
            SinglePlayCallback onDone
    ) {
        if (token != null && token != playbackToken) {
            return;
        }

        Runnable startTask = () -> {
            if (token != null && token != playbackToken) {
                return;
            }
            try {
                if (playerA == null) playerA = createConfiguredPlayer();
                MediaPlayer mp = playerA;
                configureAndLoadPlayer(ctx, mp, assetPath);

                final boolean[] completedOnce = {false};
                mp.setOnCompletionListener(player -> {
                    if (completedOnce[0]) return;
                    completedOnce[0] = true;
                    if (token != null && token != playbackToken) {
                        releasePlayersOnly();
                        return;
                    }
                    if (onDone != null) {
                        onDone.onFinished(true, null);
                    }
                });

                mp.setOnErrorListener((player, what, extra) -> {
                    String err = "MP error (" + what + "/" + extra + ")";
                    Log.e(TAG, err + " on " + assetPath);
                    if (completedOnce[0]) return true;
                    completedOnce[0] = true;
                    releasePlayersOnly();
                    if (token == null || token == playbackToken) {
                        if (onDone != null) {
                            onDone.onFinished(!strictStartCheck, err);
                        }
                    }
                    return true;
                });

                mp.start();
            } catch (IOException | RuntimeException e) {
                String err = e.getClass().getSimpleName() + ": " + e.getMessage();
                Log.e(TAG, "Failed to play asset: " + assetPath + " -> " + err, e);
                releasePlayersOnly();
                if (token == null || token == playbackToken) {
                    if (onDone != null) {
                        onDone.onFinished(!strictStartCheck, err);
                    }
                }
            }
        };

        if (Looper.myLooper() == Looper.getMainLooper()) {
            startTask.run();
        } else {
            mainHandler.post(startTask);
        }
    }

    private void releaseSingle(MediaPlayer mp) {
        if (mp != null) {
            try {
                if (mp.isPlaying()) {
                    mp.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            try {
                mp.reset();
                mp.release();
            } catch (Exception ignored) {
            }
        }
    }

    private void releasePlayersOnly() {
        releaseSingle(playerA);
        playerA = null;
        releaseSingle(playerB);
        playerB = null;
        abandonPlaybackAudioFocus();
    }

    public void stop() {
        playbackToken++;
        mainHandler.removeCallbacksAndMessages(null);
        releasePlayersOnly();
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
