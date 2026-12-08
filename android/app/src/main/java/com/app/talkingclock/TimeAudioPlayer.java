package com.app.talkingclock;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class TimeAudioPlayer {
    private static final String TAG = "TimeAudioPlayer";

    public static final String PREFS_NAME = "TalkingClockPrefs";
    public static final String KEY_VOLUME_STREAM = "volumeStream";
    public static final String KEY_VIBRATE_ENABLED = "vibrateEnabled";
    public static final String KEY_DATE_FULL_MODE = "dateFullMode";
    public static final String KEY_DATE_DISPLAY_MODE = "dateDisplayMode";
    public static final String KEY_COMBINE_TIME_DATE = "combineTimeDate";
    public static final String KEY_VOICE_ENGINE = "voiceEngine";
    public static final String KEY_TTS_LANGUAGE = "ttsLanguage";
    public static final String KEY_TTS_ENGINE_PACKAGE = "ttsEnginePackage";

    public static final String ENGINE_TIME_VOICE = "time_voice";
    public static final String ENGINE_PHONE_TTS = "phone_tts";

    public static final String TTS_LANG_AUTO = "auto";
    public static final String TTS_LANG_KM = "km";
    public static final String TTS_LANG_EN = "en";

    public static final int DATE_MODE_FULL = 0;
    public static final int DATE_MODE_DAY_DATE_MONTH = 1;
    public static final int DATE_MODE_DAY_DATE = 2;

    public static final String VOLUME_ALARM = "alarm";
    public static final String VOLUME_SYSTEM = "system";
    public static final String VOLUME_MEDIA = "media";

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
    private static final String FILE_ZERO = "0.mp3";
    private static final String FILE_THOUSAND = "thousand.mp3";
    private static final String FILE_TODAY_IS = "today is.mp3";
    private static final String FILE_THE_DATE_IS = "the date is.mp3";

    private static final long CHIME_TO_SPEECH_GAP_MS = 80L;
    private static final long VIBRATE_DURATION_DEFAULT_MS = 700L;
    private static final long VIBRATE_DURATION_ALARM_MS = 900L;
    private static final int VIBRATE_STRONG_AMPLITUDE = 255;

    public interface OnCompleteListener {
        void onComplete();
    }

    public interface OnDiagnosticListener {
        void onDiagnostic(String message, boolean isError);
    }

    private Context context;
    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean hasAudioFocus = false;
    private MediaPlayer playerA;
    private MediaPlayer playerB;
    private TextToSpeech ttsEngine;
    private boolean ttsReady = false;
    private String activeTtsPackage;
    private final List<Runnable> pendingTtsTasks = new ArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int playbackToken = 0;

    private final AudioManager.OnAudioFocusChangeListener audioFocusChangeListener = focusChange -> {
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
            hasAudioFocus = false;
        } else if (focusChange == AudioManager.AUDIOFOCUS_GAIN
                || focusChange == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                || focusChange == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) {
            hasAudioFocus = true;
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

    public static String normalizeVolumeStream(String raw) {
        if (raw == null) {
            return VOLUME_MEDIA;
        }
        String v = raw.trim().toLowerCase(Locale.US);
        if (VOLUME_ALARM.equals(v)) {
            return VOLUME_ALARM;
        }
        if (VOLUME_SYSTEM.equals(v)) {
            return VOLUME_SYSTEM;
        }
        return VOLUME_MEDIA;
    }

    public static String normalizeVoiceEngine(String raw) {
        if (raw == null) {
            return ENGINE_TIME_VOICE;
        }
        String v = raw.trim().toLowerCase(Locale.US);
        if (ENGINE_PHONE_TTS.equals(v)) {
            return ENGINE_PHONE_TTS;
        }
        return ENGINE_TIME_VOICE;
    }

    public static String normalizeTtsLanguage(String raw) {
        if (raw == null) {
            return TTS_LANG_AUTO;
        }
        String v = raw.trim().toLowerCase(Locale.US);
        if (TTS_LANG_KM.equals(v) || "km-kh".equals(v) || "khmer".equals(v)) {
            return TTS_LANG_KM;
        }
        if (TTS_LANG_EN.equals(v) || "en-us".equals(v) || "en-gb".equals(v) || "english".equals(v)) {
            return TTS_LANG_EN;
        }
        return TTS_LANG_AUTO;
    }

    public static int resolveDateDisplayMode(SharedPreferences prefs) {
        if (prefs == null) {
            return DATE_MODE_FULL;
        }
        if (prefs.contains(KEY_DATE_DISPLAY_MODE)) {
            int raw = prefs.getInt(KEY_DATE_DISPLAY_MODE, DATE_MODE_FULL);
            if (raw == DATE_MODE_DAY_DATE_MONTH || raw == DATE_MODE_DAY_DATE || raw == DATE_MODE_FULL) {
                return raw;
            }
        }
        boolean full = prefs.getBoolean(KEY_DATE_FULL_MODE, true);
        return full ? DATE_MODE_FULL : DATE_MODE_DAY_DATE;
    }

    private String getSelectedVolumeStream(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return VOLUME_MEDIA;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeVolumeStream(prefs.getString(KEY_VOLUME_STREAM, VOLUME_MEDIA));
    }

    public String getSelectedVoiceEngine(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return ENGINE_TIME_VOICE;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeVoiceEngine(prefs.getString(KEY_VOICE_ENGINE, ENGINE_TIME_VOICE));
    }

    public boolean isPhoneTtsMode(Context ctx) {
        return ENGINE_PHONE_TTS.equals(getSelectedVoiceEngine(ctx));
    }

    public String getSelectedTtsLanguage(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return TTS_LANG_AUTO;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeTtsLanguage(prefs.getString(KEY_TTS_LANGUAGE, TTS_LANG_AUTO));
    }

    private boolean isVibrateEnabled(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return true;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_VIBRATE_ENABLED, true);
    }

    private int getDateDisplayMode(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return DATE_MODE_FULL;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return resolveDateDisplayMode(prefs);
    }

    private boolean isCombineTimeAndDate(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return false;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_COMBINE_TIME_DATE, false);
    }

    private Vibrator resolveVibrator(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return null;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) target.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    return vm.getDefaultVibrator();
                }
            } else {
                @SuppressWarnings("deprecation")
                Vibrator v = (Vibrator) target.getSystemService(Context.VIBRATOR_SERVICE);
                return v;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void triggerStrongOneShotVibrateIfEnabled(Context ctx, long durationMs) {
        if (!isVibrateEnabled(ctx)) {
            return;
        }
        Vibrator v = resolveVibrator(ctx);
        if (v == null) {
            return;
        }
        try {
            if (!v.hasVibrator()) {
                return;
            }
            long safeDuration = Math.max(50L, durationMs);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                int amplitude = v.hasAmplitudeControl()
                        ? VIBRATE_STRONG_AMPLITUDE
                        : VibrationEffect.DEFAULT_AMPLITUDE;
                v.vibrate(VibrationEffect.createOneShot(safeDuration, amplitude));
            } else {
                @SuppressWarnings("deprecation")
                long legacyMs = safeDuration;
                v.vibrate(legacyMs);
            }
        } catch (Throwable ignored) {
        }
    }

    private void cancelVibratorSafely() {
        Vibrator v = resolveVibrator(this.context);
        if (v == null) {
            return;
        }
        try {
            v.cancel();
        } catch (Throwable ignored) {
        }
    }

    private int resolveLegacyStreamType(String streamMode) {
        String norm = normalizeVolumeStream(streamMode);
        if (VOLUME_ALARM.equals(norm)) {
            return AudioManager.STREAM_ALARM;
        }
        if (VOLUME_SYSTEM.equals(norm)) {
            return AudioManager.STREAM_SYSTEM;
        }
        return AudioManager.STREAM_MUSIC;
    }

    private int resolveUsageType(String streamMode) {
        String norm = normalizeVolumeStream(streamMode);
        if (VOLUME_ALARM.equals(norm)) {
            return AudioAttributes.USAGE_ALARM;
        }
        if (VOLUME_SYSTEM.equals(norm)) {
            return AudioAttributes.USAGE_ASSISTANCE_SONIFICATION;
        }
        return AudioAttributes.USAGE_MEDIA;
    }

    private AudioAttributes buildAudioAttributesForContext(Context ctx) {
        String streamMode = getSelectedVolumeStream(ctx);
        AudioAttributes.Builder builder = new AudioAttributes.Builder()
                .setUsage(resolveUsageType(streamMode))
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && VOLUME_ALARM.equals(streamMode)) {
            builder.setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED);
        }
        return builder.build();
    }

    private void requestFocusForContext(Context ctx) {
        Context target = resolveContext(ctx);
        if (target == null || audioManager == null || hasAudioFocus) {
            return;
        }
        int focusGain = AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioFocusRequest.Builder reqBuilder = new AudioFocusRequest.Builder(focusGain)
                        .setAudioAttributes(buildAudioAttributesForContext(target))
                        .setAcceptsDelayedFocusGain(true)
                        .setWillPauseWhenDucked(false)
                        .setOnAudioFocusChangeListener(audioFocusChangeListener, mainHandler);
                audioFocusRequest = reqBuilder.build();
                int res = audioManager.requestAudioFocus(audioFocusRequest);
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                        || res == AudioManager.AUDIOFOCUS_REQUEST_DELAYED);
            } else {
                @SuppressWarnings("deprecation")
                int res = audioManager.requestAudioFocus(
                        audioFocusChangeListener,
                        resolveLegacyStreamType(getSelectedVolumeStream(target)),
                        focusGain
                );
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            }
        } catch (Throwable ignored) {
        }
    }

    private void abandonFocusSafely() {
        if (audioManager == null) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (audioFocusRequest != null) {
                    audioManager.abandonAudioFocusRequest(audioFocusRequest);
                    audioFocusRequest = null;
                }
            } else {
                @SuppressWarnings("deprecation")
                int ignored = audioManager.abandonAudioFocus(audioFocusChangeListener);
            }
        } catch (Throwable ignored) {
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

    private String resolveAlarmAssetPath(String alarmName) {
        if (alarmName == null || alarmName.trim().isEmpty()) {
            return null;
        }
        String fileName = alarmName.trim().toLowerCase(Locale.US);
        return ALARM_FOLDER + "/" + fileName + ".mp3";
    }

    private String resolveFirstAvailableChimePath(Context ctx, int chimeNum) {
        if (ctx == null) {
            return null;
        }
        List<String> candidates = buildChimeCandidates(chimeNum);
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

    public void playChime(Context ctx, int chimeNum, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        List<String> candidates = buildChimeCandidates(chimeNum);
        playChimeCandidateUntilDone(resolved, candidates, 0, token, listener);
    }

    private void playChimeCandidateUntilDone(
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
            notifyComplete(listener);
            return;
        }

        String path = candidates.get(idx);
        playSingleAssetBlockingUntilFinish(ctx, path, token, true, (finishedOk, errDetail) -> {
            if (token != playbackToken) {
                return;
            }
            if (finishedOk) {
                if (listener != null) {
                    listener.onComplete();
                }
            } else {
                playChimeCandidateUntilDone(ctx, candidates, idx + 1, token, listener);
            }
        });
    }

    public void testAlarmSound(Context ctx, String alarmName, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        String path = resolveAlarmAssetPath(alarmName);
        if (resolved == null || path == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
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
        playAlarmTwiceThenSpeakTime(ctx, alarmName, is24Hour, includeIntro, speechStyle, false, listener);
    }

    public void playAlarmTwiceThenSpeakTime(
            Context ctx,
            String alarmName,
            boolean is24Hour,
            boolean includeIntro,
            String speechStyle,
            boolean includeDateAfterTime,
            OnCompleteListener listener
    ) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        String alarmPath = resolveAlarmAssetPath(alarmName);
        List<String> alarmsOnly = new ArrayList<>();
        if (alarmPath != null) {
            alarmsOnly.add(alarmPath);
            alarmsOnly.add(alarmPath);
        }

        if (isPhoneTtsMode(resolved)) {
            String ttsText = buildTtsTimeAndOptionalDateText(
                    resolved,
                    Calendar.getInstance(),
                    is24Hour,
                    includeIntro,
                    speechStyle,
                    includeDateAfterTime,
                    getDateDisplayMode(resolved)
            );
            Runnable speakAfterAlarm = () -> {
                if (token != playbackToken) {
                    return;
                }
                speakPhoneTtsInternal(resolved, ttsText, null, VIBRATE_DURATION_ALARM_MS, token, () -> notifyComplete(listener));
            };
            if (alarmsOnly.isEmpty()) {
                speakAfterAlarm.run();
            } else {
                playQueueSeamless(resolved, alarmsOnly, -1, 0L, VIBRATE_DURATION_ALARM_MS, token, speakAfterAlarm);
            }
            return;
        }

        List<String> fullQueue = new ArrayList<>(alarmsOnly);
        fullQueue.addAll(buildTimeQueue(is24Hour, includeIntro, speechStyle));
        if (includeDateAfterTime) {
            fullQueue.addAll(buildDateQueueRose(Calendar.getInstance(), getDateDisplayMode(resolved)));
        }

        if (fullQueue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }
        playQueueSeamless(resolved, fullQueue, -1, 0L, VIBRATE_DURATION_ALARM_MS, token, () -> notifyComplete(listener));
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
        boolean appendDate = isCombineTimeAndDate(resolved);
        int dateMode = getDateDisplayMode(resolved);

        if (isPhoneTtsMode(resolved)) {
            String ttsText = buildTtsTimeAndOptionalDateText(
                    resolved,
                    Calendar.getInstance(),
                    is24Hour,
                    includeIntro,
                    speechStyle,
                    appendDate,
                    dateMode
            );
            speakPhoneTtsInternal(resolved, ttsText, null, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
            return;
        }

        List<String> queue = new ArrayList<>(buildTimeQueue(is24Hour, includeIntro, speechStyle));
        if (appendDate) {
            queue.addAll(buildDateQueueRose(Calendar.getInstance(), dateMode));
        }
        if (queue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }
        playQueueSeamless(resolved, queue, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    public void playChimeAndSpeakTime(Context ctx, int chimeNum, boolean is24Hour, boolean includeIntro, OnCompleteListener listener) {
        playChimeAndSpeakTime(ctx, chimeNum, is24Hour, includeIntro, STYLE_THE_TIME_IS, listener);
    }

    public void playChimeAndSpeakTime(Context ctx, int chimeNum, boolean is24Hour, boolean includeIntro, String speechStyle, OnCompleteListener listener) {
        playChimeAndSpeakTime(ctx, chimeNum, is24Hour, includeIntro, speechStyle, false, listener);
    }

    public void playChimeAndSpeakTime(
            Context ctx,
            int chimeNum,
            boolean is24Hour,
            boolean includeIntro,
            String speechStyle,
            boolean forceDateAfterTime,
            OnCompleteListener listener
    ) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        int token = ++playbackToken;
        boolean appendDate = forceDateAfterTime || isCombineTimeAndDate(resolved);
        int dateMode = getDateDisplayMode(resolved);

        if (isPhoneTtsMode(resolved)) {
            String ttsText = buildTtsTimeAndOptionalDateText(
                    resolved,
                    Calendar.getInstance(),
                    is24Hour,
                    includeIntro,
                    speechStyle,
                    appendDate,
                    dateMode
            );
            Runnable speakSpeech = () -> {
                if (token != playbackToken) {
                    return;
                }
                speakPhoneTtsInternal(resolved, ttsText, null, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
            };

            if (chimeNum > 0) {
                String chimePath = resolveFirstAvailableChimePath(resolved, chimeNum);
                if (chimePath != null) {
                    List<String> chimeOnly = new ArrayList<>();
                    chimeOnly.add(chimePath);
                    playQueueSeamless(resolved, chimeOnly, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> {
                        if (token != playbackToken) {
                            return;
                        }
                        mainHandler.postDelayed(speakSpeech, CHIME_TO_SPEECH_GAP_MS);
                    });
                    return;
                }
            }
            speakSpeech.run();
            return;
        }

        List<String> queue = new ArrayList<>();
        int chimeTransitionIndex = -1;

        if (chimeNum > 0) {
            String chimePath = resolveFirstAvailableChimePath(resolved, chimeNum);
            if (chimePath != null) {
                queue.add(chimePath);
                chimeTransitionIndex = 0;
            }
        }

        queue.addAll(buildTimeQueue(is24Hour, includeIntro, speechStyle));
        if (appendDate) {
            queue.addAll(buildDateQueueRose(Calendar.getInstance(), dateMode));
        }

        if (queue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }

        long gapAfterChime = (chimeTransitionIndex >= 0) ? CHIME_TO_SPEECH_GAP_MS : 0L;
        playQueueSeamless(resolved, queue, chimeTransitionIndex, gapAfterChime, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    public void speakCurrentDate(Context ctx, boolean fullDateMode, OnCompleteListener listener) {
        int mode = fullDateMode ? DATE_MODE_FULL : DATE_MODE_DAY_DATE;
        speakCurrentDateWithMode(ctx, mode, listener);
    }

    public void speakCurrentDateWithMode(Context ctx, int dateMode, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        int token = ++playbackToken;
        int safeMode = (dateMode == DATE_MODE_DAY_DATE_MONTH || dateMode == DATE_MODE_DAY_DATE || dateMode == DATE_MODE_FULL)
                ? dateMode
                : DATE_MODE_FULL;

        if (isPhoneTtsMode(resolved)) {
            String dateText = buildTtsDateText(resolved, Calendar.getInstance(), safeMode);
            speakPhoneTtsInternal(resolved, dateText, null, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
            return;
        }

        List<String> queue = buildDateQueueRose(Calendar.getInstance(), safeMode);
        if (queue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }
        playQueueSeamless(resolved, queue, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    public void speakCustomReminderText(Context ctx, String customText, String explicitLanguage, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        if (!isPhoneTtsMode(resolved)) {
            notifyComplete(listener);
            return;
        }
        if (customText == null || customText.trim().isEmpty()) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        speakPhoneTtsInternal(resolved, customText.trim(), explicitLanguage, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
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
            if (rawHour == 0) {
                items.add(VOICE_FOLDER + "/" + FILE_ZERO);
                items.add(VOICE_FOLDER + "/" + FILE_HOURS);
            } else {
                items.add(VOICE_FOLDER + "/" + rawHour + ".mp3");
                items.add(VOICE_FOLDER + "/" + FILE_HOURS);
            }

            if (minute > 0) {
                items.add(VOICE_FOLDER + "/" + FILE_ON);
                if (minute >= 1 && minute <= 9) {
                    items.add(VOICE_FOLDER + "/" + FILE_ZERO);
                }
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

    public List<String> buildDateQueueRose(Calendar cal, boolean fullDateMode) {
        return buildDateQueueRose(cal, fullDateMode ? DATE_MODE_FULL : DATE_MODE_DAY_DATE);
    }

    public List<String> buildDateQueueRose(Calendar cal, int dateMode) {
        List<String> items = new ArrayList<>();
        if (cal == null) {
            cal = Calendar.getInstance();
        }

        int safeMode = (dateMode == DATE_MODE_DAY_DATE_MONTH || dateMode == DATE_MODE_DAY_DATE || dateMode == DATE_MODE_FULL)
                ? dateMode
                : DATE_MODE_FULL;

        String dayOfWeekFile = getDayOfWeekFile(cal.get(Calendar.DAY_OF_WEEK));
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        String ordinalDayFile = getOrdinalDayFile(dayOfMonth);

        if (safeMode == DATE_MODE_DAY_DATE) {
            items.add(VOICE_FOLDER + "/" + FILE_TODAY_IS);
            if (dayOfWeekFile != null) {
                items.add(VOICE_FOLDER + "/" + dayOfWeekFile);
            }
            if (ordinalDayFile != null) {
                items.add(VOICE_FOLDER + "/" + ordinalDayFile);
            }
            return items;
        }

        items.add(VOICE_FOLDER + "/" + FILE_THE_DATE_IS);
        if (dayOfWeekFile != null) {
            items.add(VOICE_FOLDER + "/" + dayOfWeekFile);
        }
        if (ordinalDayFile != null) {
            items.add(VOICE_FOLDER + "/" + ordinalDayFile);
        }

        String monthFile = getMonthFile(cal.get(Calendar.MONTH));
        if (monthFile != null) {
            items.add(VOICE_FOLDER + "/" + monthFile);
        }

        if (safeMode == DATE_MODE_FULL) {
            int year = cal.get(Calendar.YEAR);
            appendYearFiles(items, year);
        }
        return items;
    }

    private boolean containsKhmerScript(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u1780' && c <= '\u17FF') {
                return true;
            }
        }
        return false;
    }

    private Locale resolveEffectiveTtsLocale(Context ctx, String textToSpeak, String explicitLanguage) {
        String prefLang = getSelectedTtsLanguage(ctx);
        if (explicitLanguage != null && !explicitLanguage.trim().isEmpty()) {
            String normExplicit = normalizeTtsLanguage(explicitLanguage);
            if (!TTS_LANG_AUTO.equals(normExplicit)) {
                return TTS_LANG_KM.equals(normExplicit) ? new Locale("km", "KH") : Locale.ENGLISH;
            }
        }
        if (TTS_LANG_KM.equals(prefLang)) {
            return new Locale("km", "KH");
        }
        if (TTS_LANG_EN.equals(prefLang)) {
            return Locale.ENGLISH;
        }
        if (containsKhmerScript(textToSpeak)) {
            return new Locale("km", "KH");
        }
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String uiLang = prefs.getString("language", "en");
        return "km".equals(uiLang) ? new Locale("km", "KH") : Locale.ENGLISH;
    }

    private String buildTtsTimeAndOptionalDateText(
            Context ctx,
            Calendar cal,
            boolean is24Hour,
            boolean includeIntro,
            String speechStyle,
            boolean includeDate,
            int dateMode
    ) {
        Calendar now = (cal != null) ? cal : Calendar.getInstance();
        int rawHour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        String prefLang = getSelectedTtsLanguage(ctx);
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean useKhmer = TTS_LANG_KM.equals(prefLang)
                || (TTS_LANG_AUTO.equals(prefLang) && "km".equals(prefs.getString("language", "en")));

        String timePart;
        if (useKhmer) {
            if (is24Hour) {
                timePart = (minute > 0)
                        ? ("ម៉ោង " + rawHour + " នាទី " + minute)
                        : ("ម៉ោង " + rawHour + " គត់");
            } else {
                int h12 = rawHour % 12;
                if (h12 == 0) h12 = 12;
                String period = (rawHour >= 12) ? "ល្ងាច/យប់" : "ព្រឹក";
                timePart = (minute > 0)
                        ? ("ម៉ោង " + h12 + " នាទី " + minute + " " + period)
                        : ("ម៉ោង " + h12 + " " + period);
            }
            if (includeDate) {
                return timePart + "។ " + buildTtsDateText(ctx, now, dateMode);
            }
            return timePart;
        } else {
            String intro = "";
            if (includeIntro) {
                intro = STYLE_IT_IS.equals(speechStyle) ? "It is " : "The time is ";
            }
            if (is24Hour) {
                String hStr = (rawHour == 0) ? "0 hours" : (rawHour + " hours");
                if (minute > 0) {
                    String mStr = (minute < 10) ? ("0 " + minute + " minutes") : (minute + " minutes");
                    timePart = intro + hStr + " on " + mStr;
                } else {
                    timePart = intro + hStr;
                }
            } else {
                int h12 = rawHour % 12;
                if (h12 == 0) h12 = 12;
                String amPm = (rawHour >= 12) ? "PM" : "AM";
                if (minute == 0) {
                    timePart = intro + h12 + " o'clock " + amPm;
                } else if (minute < 10) {
                    timePart = intro + h12 + " oh " + minute + " " + amPm;
                } else {
                    timePart = intro + h12 + " " + minute + " " + amPm;
                }
            }
            if (includeDate) {
                return timePart + ". " + buildTtsDateText(ctx, now, dateMode);
            }
            return timePart;
        }
    }

    private String buildTtsDateText(Context ctx, Calendar cal, int dateMode) {
        Calendar c = (cal != null) ? cal : Calendar.getInstance();
        int dayOfWeek = c.get(Calendar.DAY_OF_WEEK);
        int dayOfMonth = c.get(Calendar.DAY_OF_MONTH);
        int month = c.get(Calendar.MONTH);
        int year = c.get(Calendar.YEAR);

        String prefLang = getSelectedTtsLanguage(ctx);
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean useKhmer = TTS_LANG_KM.equals(prefLang)
                || (TTS_LANG_AUTO.equals(prefLang) && "km".equals(prefs.getString("language", "en")));

        if (useKhmer) {
            String[] kmDays = {
                    "", "ថ្ងៃអាទិត្យ", "ថ្ងៃច័ន្ទ", "ថ្ងៃអង្គារ", "ថ្ងៃពុធ",
                    "ថ្ងៃព្រហស្បតិ៍", "ថ្ងៃសុក្រ", "ថ្ងៃសៅរ៍"
            };
            String[] kmMonths = {
                    "មករា", "កុម្ភៈ", "មីនា", "មេសា", "ឧសភា", "មិថុនា",
                    "កក្កដា", "សីហា", "កញ្ញា", "តុលា", "វិច្ឆិកា", "ធ្នូ"
            };
            String dName = (dayOfWeek >= 1 && dayOfWeek <= 7) ? kmDays[dayOfWeek] : "";
            String mName = (month >= 0 && month <= 11) ? kmMonths[month] : "";
            if (dateMode == DATE_MODE_DAY_DATE) {
                return dName + " ទី " + dayOfMonth;
            }
            if (dateMode == DATE_MODE_DAY_DATE_MONTH) {
                return dName + " ទី " + dayOfMonth + " ខែ" + mName;
            }
            return dName + " ទី " + dayOfMonth + " ខែ" + mName + " ឆ្នាំ " + year;
        } else {
            DateFormatSymbols dfs = new DateFormatSymbols(Locale.ENGLISH);
            String[] weekdays = dfs.getWeekdays();
            String[] months = dfs.getMonths();
            String dName = (dayOfWeek >= 1 && dayOfWeek < weekdays.length) ? weekdays[dayOfWeek] : "";
            String mName = (month >= 0 && month < months.length) ? months[month] : "";
            if (dateMode == DATE_MODE_DAY_DATE) {
                return "Today is " + dName + " " + dayOfMonth;
            }
            if (dateMode == DATE_MODE_DAY_DATE_MONTH) {
                return "The date is " + dName + " " + dayOfMonth + " " + mName;
            }
            return "The date is " + dName + " " + dayOfMonth + " " + mName + " " + year;
        }
    }

    private List<String> buildCandidateTtsEngines(Context ctx) {
        List<String> engines = new ArrayList<>();
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String preferred = prefs.getString(KEY_TTS_ENGINE_PACKAGE, null);
        if (preferred != null && !preferred.trim().isEmpty()) {
            engines.add(preferred.trim());
        }
        try {
            TextToSpeech probe = new TextToSpeech(ctx, null);
            String defPkg = probe.getDefaultEngine();
            if (defPkg != null && !defPkg.trim().isEmpty() && !engines.contains(defPkg)) {
                engines.add(defPkg);
            }
            List<TextToSpeech.EngineInfo> infos = probe.getEngines();
            if (infos != null) {
                for (TextToSpeech.EngineInfo info : infos) {
                    if (info != null && info.name != null && !engines.contains(info.name)) {
                        engines.add(info.name);
                    }
                }
            }
            probe.shutdown();
        } catch (Throwable ignored) {
        }
        if (engines.isEmpty()) {
            engines.add(null);
        }
        return engines;
    }

    private void ensureTtsReadyWithAutoSwitch(Context ctx, Runnable onReady, Runnable onAllFailed) {
        if (ttsReady && ttsEngine != null) {
            if (onReady != null) {
                onReady.run();
            }
            return;
        }

        List<String> candidates = buildCandidateTtsEngines(ctx);
        tryTtsEngineAtIndex(ctx, candidates, 0, onReady, onAllFailed);
    }

    private void tryTtsEngineAtIndex(
            Context ctx,
            List<String> candidates,
            int idx,
            Runnable onReady,
            Runnable onAllFailed
    ) {
        if (idx >= candidates.size()) {
            ttsReady = false;
            if (onAllFailed != null) {
                onAllFailed.run();
            }
            return;
        }

        final String pkg = candidates.get(idx);
        shutdownTtsOnly();

        final boolean[] settled = {false};
        TextToSpeech.OnInitListener initListener = status -> {
            if (settled[0]) {
                return;
            }
            settled[0] = true;
            if (status == TextToSpeech.SUCCESS && ttsEngine != null) {
                ttsReady = true;
                activeTtsPackage = pkg;
                if (pkg != null && !pkg.isEmpty()) {
                    try {
                        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(KEY_TTS_ENGINE_PACKAGE, pkg)
                                .apply();
                    } catch (Throwable ignored) {
                    }
                }
                if (onReady != null) {
                    onReady.run();
                }
            } else {
                tryTtsEngineAtIndex(ctx, candidates, idx + 1, onReady, onAllFailed);
            }
        };

        try {
            if (pkg != null && !pkg.isEmpty()) {
                ttsEngine = new TextToSpeech(ctx, initListener, pkg);
            } else {
                ttsEngine = new TextToSpeech(ctx, initListener);
            }
        } catch (Throwable t) {
            settled[0] = true;
            tryTtsEngineAtIndex(ctx, candidates, idx + 1, onReady, onAllFailed);
        }
    }

    private void speakPhoneTtsInternal(
            Context ctx,
            String text,
            String explicitLanguage,
            long vibrateMs,
            int token,
            Runnable onDone
    ) {
        if (token != playbackToken) {
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }

        requestFocusForContext(ctx);
        triggerStrongOneShotVibrateIfEnabled(ctx, vibrateMs);

        Runnable finishNoFallback = () -> {
            abandonFocusSafely();
            if (token == playbackToken && onDone != null) {
                mainHandler.post(onDone);
            }
        };

        ensureTtsReadyWithAutoSwitch(ctx, () -> {
            if (token != playbackToken || ttsEngine == null) {
                finishNoFallback.run();
                return;
            }
            Locale targetLocale = resolveEffectiveTtsLocale(ctx, text, explicitLanguage);
            try {
                int langRes = ttsEngine.setLanguage(targetLocale);
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    if (TTS_LANG_AUTO.equals(getSelectedTtsLanguage(ctx))) {
                        Locale alt = "km".equals(targetLocale.getLanguage()) ? Locale.ENGLISH : new Locale("km", "KH");
                        ttsEngine.setLanguage(alt);
                    }
                }
                ttsEngine.setAudioAttributes(buildAudioAttributesForContext(ctx));
            } catch (Throwable ignored) {
            }

            String utteranceId = "utt_" + token + "_" + UUID.randomUUID();
            final boolean[] doneOnce = {false};
            Runnable finishUtterance = () -> {
                if (doneOnce[0]) return;
                doneOnce[0] = true;
                abandonFocusSafely();
                if (token == playbackToken && onDone != null) {
                    mainHandler.post(onDone);
                }
            };

            try {
                ttsEngine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String id) {
                    }

                    @Override
                    public void onDone(String id) {
                        if (utteranceId.equals(id)) {
                            finishUtterance.run();
                        }
                    }

                    @Override
                    public void onError(String id) {
                        if (utteranceId.equals(id)) {
                            finishUtterance.run();
                        }
                    }
                });

                int speakRes;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    speakRes = ttsEngine.speak(text.trim(), TextToSpeech.QUEUE_FLUSH, null, utteranceId);
                } else {
                    @SuppressWarnings("deprecation")
                    HashMap<String, String> params = new HashMap<>();
                    params.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId);
                    speakRes = ttsEngine.speak(text.trim(), TextToSpeech.QUEUE_FLUSH, params);
                }

                if (speakRes != TextToSpeech.SUCCESS) {
                    finishUtterance.run();
                } else {
                    mainHandler.postDelayed(finishUtterance, 20_000L);
                }
            } catch (Throwable t) {
                finishUtterance.run();
            }
        }, finishNoFallback);
    }

    private void appendYearFiles(List<String> items, int year) {
        int thousands = year / 1000;
        int remainder = year % 1000;
        if (thousands > 0) {
            items.add(VOICE_FOLDER + "/" + thousands + ".mp3");
            items.add(VOICE_FOLDER + "/" + FILE_THOUSAND);
        }
        if (remainder > 0) {
            items.add(VOICE_FOLDER + "/" + remainder + ".mp3");
        }
    }

    private String getDayOfWeekFile(int dayOfWeek) {
        switch (dayOfWeek) {
            case Calendar.MONDAY:
                return "monday.mp3";
            case Calendar.TUESDAY:
                return "tuesday.mp3";
            case Calendar.WEDNESDAY:
                return "wednesday.mp3";
            case Calendar.THURSDAY:
                return "thursday.mp3";
            case Calendar.FRIDAY:
                return "friday.mp3";
            case Calendar.SATURDAY:
                return "saturday.mp3";
            case Calendar.SUNDAY:
            default:
                return "sunday.mp3";
        }
    }

    private String getOrdinalDayFile(int dayOfMonth) {
        switch (dayOfMonth) {
            case 1: return "first.mp3";
            case 2: return "second.mp3";
            case 3: return "third.mp3";
            case 4: return "fourth.mp3";
            case 5: return "fifth.mp3";
            case 6: return "sixth.mp3";
            case 7: return "seventh.mp3";
            case 8: return "eighth.mp3";
            case 9: return "ninth.mp3";
            case 10: return "tenth.mp3";
            case 11: return "eleventh.mp3";
            case 12: return "twelfth.mp3";
            case 13: return "thirteenth.mp3";
            case 14: return "fourteenth.mp3";
            case 15: return "fifteenth.mp3";
            case 16: return "sixteenth.mp3";
            case 17: return "seventeenth.mp3";
            case 18: return "eighteenth.mp3";
            case 19: return "nineteenth.mp3";
            case 20: return "twentieth.mp3";
            case 21: return "twentyfirst.mp3";
            case 22: return "twentysecond.mp3";
            case 23: return "twentythird.mp3";
            case 24: return "twentyfourth.mp3";
            case 25: return "twentyfifth.mp3";
            case 26: return "twentysixth.mp3";
            case 27: return "twentyseventh.mp3";
            case 28: return "twentyeighth.mp3";
            case 29: return "twentyninth.mp3";
            case 30: return "thirtieth.mp3";
            case 31: return "thirtyfirst.mp3";
            default: return null;
        }
    }

    private String getMonthFile(int calendarMonth) {
        switch (calendarMonth) {
            case Calendar.JANUARY: return "january.mp3";
            case Calendar.FEBRUARY: return "february.mp3";
            case Calendar.MARCH: return "march.mp3";
            case Calendar.APRIL: return "april.mp3";
            case Calendar.MAY: return "may.mp3";
            case Calendar.JUNE: return "june.mp3";
            case Calendar.JULY: return "july.mp3";
            case Calendar.AUGUST: return "august.mp3";
            case Calendar.SEPTEMBER: return "september.mp3";
            case Calendar.OCTOBER: return "october.mp3";
            case Calendar.NOVEMBER: return "november.mp3";
            case Calendar.DECEMBER:
            default:
                return "december.mp3";
        }
    }

    private void applyAudioAttributes(Context ctx, MediaPlayer mp) {
        String streamMode = getSelectedVolumeStream(ctx);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(resolveUsageType(streamMode))
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();
            mp.setAudioAttributes(attrs);
        } else {
            @SuppressWarnings("deprecation")
            int legacyStream = resolveLegacyStreamType(streamMode);
            mp.setAudioStreamType(legacyStream);
        }
    }

    private MediaPlayer createConfiguredPlayer(Context ctx) {
        MediaPlayer mp = new MediaPlayer();
        applyAudioAttributes(ctx, mp);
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
        applyAudioAttributes(ctx, mp);

        AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
        try {
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
        } finally {
            afd.close();
        }
        mp.setVolume(1.0f, 1.0f);
        mp.prepare();
    }

    private void linkNextMediaPlayerSafely(MediaPlayer current, MediaPlayer next) {
        if (current == null || next == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            try {
                current.setNextMediaPlayer(next);
            } catch (Throwable ignored) {
            }
        }
    }

    private void playQueueSeamless(
            Context ctx,
            List<String> queue,
            int pauseAfterIndex,
            long pauseDurationMs,
            long vibrateDurationMs,
            int token,
            Runnable onAllDone
    ) {
        if (token != playbackToken) {
            return;
        }
        if (queue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            if (onAllDone != null) {
                onAllDone.run();
            }
            return;
        }

        requestFocusForContext(ctx);

        if (playerA == null) playerA = createConfiguredPlayer(ctx);
        if (playerB == null) playerB = createConfiguredPlayer(ctx);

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
                    abandonFocusSafely();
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
                final boolean shouldPauseAfterThis = (idx == pauseAfterIndex) && (pauseDurationMs > 0L) && (indexHolder[0] < queue.size());
                final boolean[] completedOnce = {false};
                final Runnable advanceNext = () -> {
                    if (completedOnce[0]) return;
                    completedOnce[0] = true;
                    if (token != playbackToken) {
                        releasePlayersOnly();
                        abandonFocusSafely();
                        return;
                    }
                    if (shouldPauseAfterThis) {
                        mainHandler.postDelayed(() -> {
                            if (token != playbackToken) {
                                releasePlayersOnly();
                                abandonFocusSafely();
                                return;
                            }
                            run();
                        }, pauseDurationMs);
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

                    int nextIdx = indexHolder[0];
                    if (nextIdx < queue.size() && token == playbackToken) {
                        try {
                            configureAndLoadPlayer(ctx, standby, queue.get(nextIdx));
                            standbyReady[0] = true;
                            linkNextMediaPlayerSafely(active, standby);
                        } catch (IOException ignored) {
                            standbyReady[0] = false;
                        }
                    }

                    if (idx == 0) {
                        triggerStrongOneShotVibrateIfEnabled(ctx, vibrateDurationMs);
                    }
                    active.start();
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
            requestFocusForContext(ctx);
            try {
                if (playerA == null) playerA = createConfiguredPlayer(ctx);
                MediaPlayer mp = playerA;
                configureAndLoadPlayer(ctx, mp, assetPath);

                final boolean[] completedOnce = {false};
                mp.setOnCompletionListener(player -> {
                    if (completedOnce[0]) return;
                    completedOnce[0] = true;
                    abandonFocusSafely();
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
                    abandonFocusSafely();
                    if (token == null || token == playbackToken) {
                        if (onDone != null) {
                            onDone.onFinished(!strictStartCheck, err);
                        }
                    }
                    return true;
                });

                triggerStrongOneShotVibrateIfEnabled(ctx, VIBRATE_DURATION_DEFAULT_MS);
                mp.start();
            } catch (IOException | RuntimeException e) {
                String err = e.getClass().getSimpleName() + ": " + e.getMessage();
                Log.e(TAG, "Failed to play asset: " + assetPath + " -> " + err, e);
                releasePlayersOnly();
                abandonFocusSafely();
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
    }

    private void shutdownTtsOnly() {
        pendingTtsTasks.clear();
        ttsReady = false;
        if (ttsEngine != null) {
            try {
                ttsEngine.stop();
            } catch (Throwable ignored) {
            }
            try {
                ttsEngine.shutdown();
            } catch (Throwable ignored) {
            }
            ttsEngine = null;
        }
    }

    public void stop() {
        playbackToken++;
        mainHandler.removeCallbacksAndMessages(null);
        cancelVibratorSafely();
        releasePlayersOnly();
        if (ttsEngine != null) {
            try {
                ttsEngine.stop();
            } catch (Throwable ignored) {
            }
        }
        abandonFocusSafely();
    }

    public void release() {
        stop();
        shutdownTtsOnly();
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
```[span_5](start_span)[span_5](end_span)

---

### 2. `ClockAlarmReceiver.java` (ពេញលេញ)

```java
package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ClockAlarmReceiver extends BroadcastReceiver {

    public static final String PREFS_NAME = "TalkingClockPrefs";

    public static final String KEY_INTERVAL = "intervalMinutes";
    public static final String KEY_CHIME = "chimeEnabled";
    public static final String KEY_CHIME_SOUND = "chimeSound";
    public static final String KEY_TIME_FORMAT = "timeFormat";
    public static final String KEY_SPEECH_STYLE = "speechStyle";
    public static final String KEY_LANGUAGE = "language";
    public static final String KEY_VOICE_PROFILE = "voiceProfile";
    public static final String KEY_ACTIVE_WINDOW_ENABLED = "activeWindowEnabled";
    public static final String KEY_START_HOUR = "startHour";
    public static final String KEY_END_HOUR = "endHour";
    public static final String KEY_APP_VOLUME = "appVolumePercent";

    public static final String KEY_ALARM_ENABLED = "alarmEnabled";
    public static final String KEY_ALARM_SOUND = "alarmSound";
    public static final String KEY_ALARM_TIME = "alarmTime";
    public static final String KEY_ALARM_HOUR = "alarmHour";
    public static final String KEY_ALARM_MINUTE = "alarmMinute";

    public static final String KEY_DATE_SCHEDULE_HOUR = "dateScheduleHour";
    public static final String KEY_DATE_SCHEDULE_MINUTE = "dateScheduleMinute";
    public static final String KEY_DATE_SCHEDULE_TIMES_PER_DAY = "dateScheduleTimesPerDay";

    public static final String KEY_CUSTOM_REMINDERS_JSON = "customTtsRemindersJson";
    public static final String KEY_BATTERY_REMINDERS_JSON = "unlimitedBatteryRemindersJson";
    public static final String KEY_TRIGGERED_BATTERY_LEVELS = "triggeredBatteryLevels";

    public static final String ACTION_PERIODIC_SPEAK = "com.app.talkingclock.ACTION_PERIODIC_SPEAK";
    public static final String ACTION_CUSTOM_ALARM = "com.app.talkingclock.ACTION_CUSTOM_ALARM";
    public static final String ACTION_SCHEDULED_DATE = "com.app.talkingclock.ACTION_SCHEDULED_DATE";
    public static final String ACTION_CUSTOM_TTS_REMINDER = "com.app.talkingclock.ACTION_CUSTOM_TTS_REMINDER";

    private static final int REQ_PERIODIC = 1001;
    private static final int REQ_CUSTOM_ALARM = 1002;
    private static final int REQ_SCHEDULED_DATE = 1003;
    private static final int REQ_CUSTOM_TTS_REMINDER = 1004;
    private static final int REQ_SHOW_APP = 1099;

    private static final long ONE_MINUTE_MS = 60_000L;
    private static final long CYCLE_INTERVAL_MS = 12_000L;

    private static final Object ALARM_LOCK = new Object();
    private static Handler activeAlarmHandler;
    private static TimeAudioPlayer activeAlarmPlayer;
    private static PowerManager.WakeLock activeAlarmWakeLock;
    private static BroadcastReceiver activeScreenReceiver;
    private static Context activeScreenReceiverContext;

    public static class CustomTtsReminderItem {
        public final String id;
        public final int hour;
        public final int minute;
        public final String message;
        public final String language;
        public final boolean enabled;

        public CustomTtsReminderItem(String id, int hour, int minute, String message, String language, boolean enabled) {
            this.id = id;
            this.hour = Math.max(0, Math.min(23, hour));
            this.minute = Math.max(0, Math.min(59, minute));
            this.message = (message != null) ? message : "";
            this.language = (language != null && !language.trim().isEmpty()) ? language.trim() : TimeAudioPlayer.TTS_LANG_AUTO;
            this.enabled = enabled;
        }
    }

    public static class BatteryReminderItem {
        public final String id;
        public final int percentage;
        public final String message;
        public final String language;
        public final boolean enabled;

        public BatteryReminderItem(String id, int percentage, String message, String language, boolean enabled) {
            this.id = id;
            this.percentage = Math.max(1, Math.min(100, percentage));
            this.message = (message != null) ? message : "";
            this.language = (language != null && !language.trim().isEmpty()) ? language.trim() : TimeAudioPlayer.TTS_LANG_AUTO;
            this.enabled = enabled;
        }
    }

    public static List<CustomTtsReminderItem> loadCustomReminders(SharedPreferences prefs) {
        List<CustomTtsReminderItem> out = new ArrayList<>();
        if (prefs == null) return out;
        String raw = prefs.getString(KEY_CUSTOM_REMINDERS_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "rem_" + i);
                int h = o.optInt("hour", 8);
                int m = o.optInt("minute", 0);
                String msg = o.optString("message", "");
                String lang = o.optString("language", TimeAudioPlayer.TTS_LANG_AUTO);
                boolean en = o.optBoolean("enabled", true);
                out.add(new CustomTtsReminderItem(id, h, m, msg, lang, en));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void saveCustomReminders(SharedPreferences prefs, List<CustomTtsReminderItem> items) {
        if (prefs == null) return;
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (CustomTtsReminderItem item : items) {
                if (item == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", item.id);
                    o.put("hour", item.hour);
                    o.put("minute", item.minute);
                    o.put("message", item.message);
                    o.put("language", item.language);
                    o.put("enabled", item.enabled);
                    arr.put(o);
                } catch (Throwable ignored) {
                }
            }
        }
        prefs.edit().putString(KEY_CUSTOM_REMINDERS_JSON, arr.toString()).apply();
    }

    public static List<BatteryReminderItem> loadBatteryReminders(SharedPreferences prefs) {
        List<BatteryReminderItem> out = new ArrayList<>();
        if (prefs == null) return out;
        String raw = prefs.getString(KEY_BATTERY_REMINDERS_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "bat_" + i);
                int pct = o.optInt("percentage", 20);
                String msg = o.optString("message", "");
                String lang = o.optString("language", TimeAudioPlayer.TTS_LANG_AUTO);
                boolean en = o.optBoolean("enabled", true);
                out.add(new BatteryReminderItem(id, pct, msg, lang, en));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void saveBatteryReminders(SharedPreferences prefs, List<BatteryReminderItem> items) {
        if (prefs == null) return;
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (BatteryReminderItem item : items) {
                if (item == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", item.id);
                    o.put("percentage", item.percentage);
                    o.put("message", item.message);
                    o.put("language", item.language);
                    o.put("enabled", item.enabled);
                    arr.put(o);
                } catch (Throwable ignored) {
                }
            }
        }
        prefs.edit().putString(KEY_BATTERY_REMINDERS_JSON, arr.toString()).apply();
    }

    private static boolean isPhoneTtsEnabled(Context appCtx, SharedPreferences prefs) {
        String eng = prefs.getString(TimeAudioPlayer.KEY_VOICE_ENGINE, TimeAudioPlayer.ENGINE_TIME_VOICE);
        return TimeAudioPlayer.ENGINE_PHONE_TTS.equals(TimeAudioPlayer.normalizeVoiceEngine(eng));
    }

    private static boolean isScreenStopAction(String action) {
        return Intent.ACTION_SCREEN_ON.equals(action)
                || Intent.ACTION_SCREEN_OFF.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            return;
        }

        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String action = (intent != null) ? intent.getAction() : null;

        if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
            handleBatteryChanged(appCtx, prefs, intent);
            return;
        }

        int interval = prefs.getInt(KEY_INTERVAL, 60);
        boolean alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false);
        int dateTimesPerDay = Math.max(0, Math.min(4, prefs.getInt(KEY_DATE_SCHEDULE_TIMES_PER_DAY, 0)));
        int dateStartHour = Math.max(0, Math.min(23, prefs.getInt(KEY_DATE_SCHEDULE_HOUR, 8)));
        int dateStartMin = Math.max(0, Math.min(55, prefs.getInt(KEY_DATE_SCHEDULE_MINUTE, 0)));
        boolean hasEnabledCustomReminders = hasEnabledCustomReminders(prefs);
        boolean hasEnabledBatteryReminders = isPhoneTtsEnabled(appCtx, prefs) && hasEnabledBatteryReminders(prefs);

        if (interval > 0 && !isScreenStopAction(action) && !ACTION_SCHEDULED_DATE.equals(action) && !ACTION_CUSTOM_TTS_REMINDER.equals(action)) {
            scheduleNextAlarm(appCtx, interval);
        }

        if (interval > 0 || alarmEnabled || dateTimesPerDay > 0 || hasEnabledCustomReminders || hasEnabledBatteryReminders) {
            try {
                TalkingClockForegroundService.startOrUpdate(appCtx);
            } catch (Throwable ignored) {
            }
        }

        if (isScreenStopAction(action)) {
            stopActiveCustomAlarm();
            return;
        }

        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:ReceiverLock");
            wakeLock.acquire(90_000L);
        }
        final PowerManager.WakeLock finalWakeLock = wakeLock;

        try {
            if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                if (interval > 0) {
                    scheduleNextAlarm(appCtx, interval);
                }
                if (alarmEnabled) {
                    int[] hm = resolveAlarmHourMinute(prefs);
                    scheduleCustomAlarm(appCtx, hm[0], hm[1]);
                }
                if (dateTimesPerDay > 0) {
                    scheduleNextDateAnnouncement(appCtx, dateStartHour, dateStartMin, dateTimesPerDay);
                } else {
                    cancelDateAnnouncement(appCtx);
                }
                scheduleNextCustomTtsReminder(appCtx);
                releaseWakeLock(finalWakeLock);
                return;
            }

            if (ACTION_SCHEDULED_DATE.equals(action)) {
                if (dateTimesPerDay > 0) {
                    scheduleNextDateAnnouncement(appCtx, dateStartHour, dateStartMin, dateTimesPerDay);
                    boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);
                    boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
                    String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
                    String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");
                    int chimeNum = chimeEnabled ? parseChimeNumber(chimeSound) : 0;

                    TimeAudioPlayer combinedPlayer = new TimeAudioPlayer(appCtx);
                    combinedPlayer.playChimeAndSpeakTime(appCtx, chimeNum, is24h, true, speechStyle, true, () -> {
                        combinedPlayer.release();
                        releaseWakeLock(finalWakeLock);
                    });
                } else {
                    cancelDateAnnouncement(appCtx);
                    releaseWakeLock(finalWakeLock);
                }
                return;
            }

            if (ACTION_CUSTOM_TTS_REMINDER.equals(action)) {
                scheduleNextCustomTtsReminder(appCtx);
                if (!isPhoneTtsEnabled(appCtx, prefs)) {
                    releaseWakeLock(finalWakeLock);
                    return;
                }
                List<CustomTtsReminderItem> dueItems = collectDueCustomRemindersNow(prefs);
                speakCustomReminderQueueSequential(appCtx, dueItems, 0, () -> releaseWakeLock(finalWakeLock));
                return;
            }

            if (ACTION_CUSTOM_ALARM.equals(action)) {
                if (alarmEnabled) {
                    int[] hm = resolveAlarmHourMinute(prefs);
                    scheduleCustomAlarm(appCtx, hm[0], hm[1]);
                    runOneMinuteCustomAlarm(appCtx, finalWakeLock);
                } else {
                    releaseWakeLock(finalWakeLock);
                }
                return;
            }

            boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);
            boolean activeWindow = prefs.getBoolean(KEY_ACTIVE_WINDOW_ENABLED, false);
            int startHour = prefs.getInt(KEY_START_HOUR, 5);
            int endHour = prefs.getInt(KEY_END_HOUR, 23);

            if (interval > 0) {
                if (isWithinActiveWindow(activeWindow, startHour, endHour)) {
                    playTimeSequence(appCtx, chimeEnabled, () -> releaseWakeLock(finalWakeLock));
                } else {
                    releaseWakeLock(finalWakeLock);
                }
            } else {
                cancelAlarm(appCtx);
                releaseWakeLock(finalWakeLock);
            }
        } catch (Throwable ignored) {
            if (interval > 0) {
                try {
                    scheduleNextAlarm(appCtx, interval);
                } catch (Throwable ignored2) {
                }
            }
            releaseWakeLock(finalWakeLock);
        }
    }

    private static boolean hasEnabledCustomReminders(SharedPreferences prefs) {
        for (CustomTtsReminderItem item : loadCustomReminders(prefs)) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasEnabledBatteryReminders(SharedPreferences prefs) {
        for (BatteryReminderItem item : loadBatteryReminders(prefs)) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static List<CustomTtsReminderItem> collectDueCustomRemindersNow(SharedPreferences prefs) {
        Calendar now = Calendar.getInstance();
        int curH = now.get(Calendar.HOUR_OF_DAY);
        int curM = now.get(Calendar.MINUTE);
        List<CustomTtsReminderItem> due = new ArrayList<>();
        for (CustomTtsReminderItem item : loadCustomReminders(prefs)) {
            if (item.enabled && !item.message.trim().isEmpty() && item.hour == curH && item.minute == curM) {
                due.add(item);
            }
        }
        return due;
    }

    private static void speakCustomReminderQueueSequential(
            Context appCtx,
            List<CustomTtsReminderItem> items,
            int idx,
            Runnable onAllDone
    ) {
        if (items == null || idx >= items.size()) {
            if (onAllDone != null) {
                onAllDone.run();
            }
            return;
        }
        CustomTtsReminderItem item = items.get(idx);
        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.speakCustomReminderText(appCtx, item.message, item.language, () -> {
            player.release();
            speakCustomReminderQueueSequential(appCtx, items, idx + 1, onAllDone);
        });
    }

    private static void handleBatteryChanged(Context appCtx, SharedPreferences prefs, Intent intent) {
        int level = intent.getIntExtra("level", -1);
        int scale = intent.getIntExtra("scale", 100);
        int status = intent.getIntExtra("status", -1);
        boolean isCharging = (status == 2 || status == 5);
        if (level < 0 || scale <= 0) {
            return;
        }
        int pct = (level * 100) / scale;

        Set<String> prevTriggered = new HashSet<>(prefs.getStringSet(KEY_TRIGGERED_BATTERY_LEVELS, new HashSet<>()));
        Set<String> updatedTriggered = new HashSet<>();
        for (String sPct : prevTriggered) {
            try {
                int oldP = Integer.parseInt(sPct);
                if (pct <= oldP && !isCharging) {
                    updatedTriggered.add(sPct);
                }
            } catch (NumberFormatException ignored) {
            }
        }

        if (!isPhoneTtsEnabled(appCtx, prefs)) {
            prefs.edit().putStringSet(KEY_TRIGGERED_BATTERY_LEVELS, updatedTriggered).apply();
            return;
        }

        List<BatteryReminderItem> matching = new ArrayList<>();
        for (BatteryReminderItem item : loadBatteryReminders(prefs)) {
            if (!item.enabled || item.message.trim().isEmpty()) {
                continue;
            }
            String key = String.valueOf(item.percentage);
            boolean reached = (pct <= item.percentage);
            if (reached && !updatedTriggered.contains(key)) {
                updatedTriggered.add(key);
                matching.add(item);
            }
        }

        prefs.edit().putStringSet(KEY_TRIGGERED_BATTERY_LEVELS, updatedTriggered).apply();

        if (!matching.isEmpty()) {
            List<CustomTtsReminderItem> asQueue = new ArrayList<>();
            for (BatteryReminderItem b : matching) {
                asQueue.add(new CustomTtsReminderItem(b.id, 0, 0, b.message, b.language, true));
            }
            speakCustomReminderQueueSequential(appCtx, asQueue, 0, null);
        }
    }

    public static void scheduleNextCustomTtsReminder(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_TTS_REMINDER);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_TTS_REMINDER, intent, flags);
        am.cancel(pi);

        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!isPhoneTtsEnabled(appCtx, prefs)) {
            return;
        }

        List<CustomTtsReminderItem> items = loadCustomReminders(prefs);
        long nowMs = System.currentTimeMillis();
        long bestTriggerMs = Long.MAX_VALUE;

        Calendar base = Calendar.getInstance();
        base.setTimeInMillis(nowMs);
        base.set(Calendar.SECOND, 0);
        base.set(Calendar.MILLISECOND, 0);

        for (CustomTtsReminderItem item : items) {
            if (!item.enabled || item.message.trim().isEmpty()) {
                continue;
            }
            Calendar c = (Calendar) base.clone();
            c.set(Calendar.HOUR_OF_DAY, item.hour);
            c.set(Calendar.MINUTE, item.minute);
            long t = c.getTimeInMillis();
            if (t <= nowMs + 500L) {
                c.add(Calendar.DAY_OF_YEAR, 1);
                t = c.getTimeInMillis();
            }
            if (t < bestTriggerMs) {
                bestTriggerMs = t;
            }
        }

        if (bestTriggerMs != Long.MAX_VALUE) {
            scheduleTrigger(appCtx, am, bestTriggerMs, pi);
        }
    }

    public static void scheduleNextDateAnnouncement(Context context, int anchorHour24, int timesPerDay) {
        scheduleNextDateAnnouncement(context, anchorHour24, 0, timesPerDay);
    }

    public static void scheduleNextDateAnnouncement(Context context, int anchorHour24, int anchorMinute, int timesPerDay) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_SCHEDULED_DATE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_SCHEDULED_DATE, intent, flags);
        am.cancel(pi);

        int safeTimes = Math.max(0, Math.min(4, timesPerDay));
        if (safeTimes <= 0) {
            return;
        }

        int safeAnchor = Math.max(0, Math.min(23, anchorHour24));
        int safeMin = Math.max(0, Math.min(59, anchorMinute));
        int stepHours = Math.max(1, 24 / safeTimes);
        long nowMs = System.currentTimeMillis();

        Calendar base = Calendar.getInstance();
        base.setTimeInMillis(nowMs);
        base.set(Calendar.MINUTE, safeMin);
        base.set(Calendar.SECOND, 0);
        base.set(Calendar.MILLISECOND, 0);

        long chosenTriggerMs = Long.MAX_VALUE;
        for (int i = 0; i < safeTimes; i++) {
            int candidateHour = (safeAnchor + (i * stepHours)) % 24;
            Calendar c = (Calendar) base.clone();
            c.set(Calendar.HOUR_OF_DAY, candidateHour);
            long t = c.getTimeInMillis();
            if (t > nowMs + 500L && t < chosenTriggerMs) {
                chosenTriggerMs = t;
            }
        }

        if (chosenTriggerMs == Long.MAX_VALUE) {
            Calendar tomorrow = (Calendar) base.clone();
            tomorrow.add(Calendar.DAY_OF_YEAR, 1);
            tomorrow.set(Calendar.HOUR_OF_DAY, safeAnchor);
            chosenTriggerMs = tomorrow.getTimeInMillis();
        }

        scheduleTrigger(appCtx, am, chosenTriggerMs, pi);
    }

    public static void cancelDateAnnouncement(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_SCHEDULED_DATE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_SCHEDULED_DATE, intent, flags);
        am.cancel(pi);
    }

    private static PendingIntent buildShowAppPendingIntent(Context appCtx) {
        Intent showIntent = appCtx.getPackageManager().getLaunchIntentForPackage(appCtx.getPackageName());
        if (showIntent == null) {
            return null;
        }
        int pFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(appCtx, REQ_SHOW_APP, showIntent, pFlags);
    }

    private static void scheduleTrigger(Context appCtx, AlarmManager am, long triggerAt, PendingIntent pi) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            PendingIntent showPi = buildShowAppPendingIntent(appCtx);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAt, showPi), pi);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } else {
            am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        }
    }

    private static int[] resolveAlarmHourMinute(SharedPreferences prefs) {
        if (prefs.contains(KEY_ALARM_TIME)) {
            String raw = prefs.getString(KEY_ALARM_TIME, null);
            if (raw != null && raw.contains(":")) {
                String[] parts = raw.split(":");
                try {
                    int h = Integer.parseInt(parts[0].trim());
                    int m = Integer.parseInt(parts[1].trim());
                    return new int[]{
                            Math.max(0, Math.min(23, h)),
                            Math.max(0, Math.min(59, m))
                    };
                } catch (NumberFormatException ignored) {
                }
            }
        }
        int h = prefs.getInt(KEY_ALARM_HOUR, 7);
        int m = prefs.getInt(KEY_ALARM_MINUTE, 0);
        return new int[]{
                Math.max(0, Math.min(23, h)),
                Math.max(0, Math.min(59, m))
        };
    }

    private static void stopActiveCustomAlarm() {
        synchronized (ALARM_LOCK) {
            if (activeAlarmHandler != null) {
                activeAlarmHandler.removeCallbacksAndMessages(null);
                activeAlarmHandler = null;
            }
            if (activeAlarmPlayer != null) {
                try {
                    activeAlarmPlayer.release();
                } catch (Throwable ignored) {
                }
                activeAlarmPlayer = null;
            }
            if (activeScreenReceiver != null && activeScreenReceiverContext != null) {
                try {
                    activeScreenReceiverContext.unregisterReceiver(activeScreenReceiver);
                } catch (Throwable ignored) {
                }
            }
            activeScreenReceiver = null;
            activeScreenReceiverContext = null;

            if (activeAlarmWakeLock != null) {
                releaseWakeLock(activeAlarmWakeLock);
                activeAlarmWakeLock = null;
            }
        }
    }

    private static void registerScreenStopReceiver(Context appCtx) {
        synchronized (ALARM_LOCK) {
            if (activeScreenReceiver != null) {
                return;
            }
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    if (isScreenStopAction(intent.getAction())) {
                        stopActiveCustomAlarm();
                    }
                }
            };

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appCtx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    appCtx.registerReceiver(receiver, filter);
                }
                activeScreenReceiver = receiver;
                activeScreenReceiverContext = appCtx;
            } catch (Throwable ignored) {
            }
        }
    }

    private static void runOneMinuteCustomAlarm(Context appCtx, PowerManager.WakeLock wakeLock) {
        stopActiveCustomAlarm();

        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        final boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        final String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        String alarmSound = prefs.getString(KEY_ALARM_SOUND, TimeAudioPlayer.ALARM_ROOSTER);
        if (alarmSound == null || alarmSound.trim().isEmpty()) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }
        final String selectedAlarm = alarmSound;

        final long startMs = System.currentTimeMillis();
        final long endMs = startMs + ONE_MINUTE_MS;
        final Handler handler = new Handler(Looper.getMainLooper());
        final TimeAudioPlayer player = new TimeAudioPlayer(appCtx);

        synchronized (ALARM_LOCK) {
            activeAlarmHandler = handler;
            activeAlarmPlayer = player;
            activeAlarmWakeLock = wakeLock;
        }

        registerScreenStopReceiver(appCtx);

        final Runnable finishTask = ClockAlarmReceiver::stopActiveCustomAlarm;

        final Runnable cycleTask = new Runnable() {
            @Override
            public void run() {
                synchronized (ALARM_LOCK) {
                    if (activeAlarmHandler != handler) {
                        return;
                    }
                }

                long now = System.currentTimeMillis();
                if (now >= endMs) {
                    finishTask.run();
                    return;
                }

                player.playAlarmTwiceThenSpeakTime(appCtx, selectedAlarm, is24h, true, speechStyle, false, null);

                long nextMs = System.currentTimeMillis() + CYCLE_INTERVAL_MS;
                if (nextMs < endMs) {
                    handler.postDelayed(this, CYCLE_INTERVAL_MS);
                } else {
                    long waitFinal = Math.max(0L, endMs - System.currentTimeMillis());
                    handler.postDelayed(finishTask, waitFinal);
                }
            }
        };

        handler.postDelayed(finishTask, ONE_MINUTE_MS);
        handler.post(cycleTask);
    }

    private static boolean isWithinActiveWindow(boolean activeWindow, int startHour, int endHour) {
        if (!activeWindow) {
            return true;
        }
        int curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (startHour <= endHour) {
            return curHour >= startHour && curHour <= endHour;
        } else {
            return curHour >= startHour || curHour <= endHour;
        }
    }

    private static int parseChimeNumber(String chimeSound) {
        if (chimeSound == null) {
            return 1;
        }
        String digits = chimeSound.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return 1;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    public static void scheduleNextAlarm(Context context, int intervalMinutes) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_PERIODIC_SPEAK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_PERIODIC, intent, flags);
        am.cancel(pi);

        if (intervalMinutes <= 0) {
            return;
        }

        long nowMs = System.currentTimeMillis();
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(nowMs);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);

        int curMin = next.get(Calendar.MINUTE);
        int rem = curMin % intervalMinutes;
        int addMins = (rem == 0) ? intervalMinutes : (intervalMinutes - rem);
        next.add(Calendar.MINUTE, addMins);

        while (next.getTimeInMillis() <= nowMs + 500L) {
            next.add(Calendar.MINUTE, intervalMinutes);
        }

        scheduleTrigger(appCtx, am, next.getTimeInMillis(), pi);
    }

    public static void cancelAlarm(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_PERIODIC_SPEAK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_PERIODIC, intent, flags);
        am.cancel(pi);
    }

    public static void scheduleCustomAlarm(Context context, int hour, int minute) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_ALARM, intent, flags);
        am.cancel(pi);

        long nowMs = System.currentTimeMillis();
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(nowMs);
        target.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
        target.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (target.getTimeInMillis() <= nowMs + 500L) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }

        scheduleTrigger(appCtx, am, target.getTimeInMillis(), pi);
    }

    public static void cancelCustomAlarm(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_ALARM, intent, flags);
        am.cancel(pi);
    }

    public static void playTimeSequence(Context context, boolean withChime, TimeAudioPlayer.OnCompleteListener listener) {
        if (context == null) {
            if (listener != null) listener.onComplete();
            return;
        }
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");
        int chimeNum = withChime ? parseChimeNumber(chimeSound) : 0;

        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:SequenceWakeLock");
            wakeLock.acquire(30_000L);
        }
        final PowerManager.WakeLock finalWakeLock = wakeLock;

        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.playChimeAndSpeakTime(appCtx, chimeNum, is24h, true, speechStyle, false, () -> {
            player.release();
            releaseWakeLock(finalWakeLock);
            if (listener != null) {
                listener.onComplete();
            }
        });
    }

    public static void playSingleChime(Context context, String chimeSound) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        int chimeNum = parseChimeNumber(chimeSound);

        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.playChime(appCtx, chimeNum, player::release);
    }

    public static void playCustomAlarmBeat(Context context, TimeAudioPlayer.OnCompleteListener listener) {
        if (context == null) {
            if (listener != null) listener.onComplete();
            return;
        }
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String alarmSound = prefs.getString(KEY_ALARM_SOUND, TimeAudioPlayer.ALARM_ROOSTER);

        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.testAlarmSound(appCtx, alarmSound, () -> {
            player.release();
            if (listener != null) {
                listener.onComplete();
            }
        });
    }

    private static void releaseWakeLock(PowerManager.WakeLock wakeLock) {
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {
        }
    }
}
```[span_6](start_span)[span_6](end_span)

---

### 3. `MainActivity.java` (ពេញលេញ)

```java
package com.app.talkingclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.BridgeActivity;

import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends BridgeActivity {

    public static final String APP_VERSION_NAME = "1.10";
    public static final String APP_BRAND_NAME = "Talking Clock Date Reminder by Kula";

    private static final String PREFS_NAME = "TalkingClockPrefs";
    private static final String TELEGRAM_URL = "https://t.me/Kulaorgan";

    private static final class PermissionHelper {
        private static final int REQ_RUNTIME_PERMISSIONS = 1001;

        private static void requestRuntimePermissionsIfNeeded(Activity activity) {
            if (activity == null || activity.isFinishing()) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(
                            activity,
                            new String[]{Manifest.permission.POST_NOTIFICATIONS},
                            REQ_RUNTIME_PERMISSIONS
                    );
                }
            }
        }
    }

    private FrameLayout rootContainer;
    private LinearLayout mainScreen;
    private ScrollView settingsScreen;

    private TextView appTitleText;
    private Button openSettingsBtn;
    private TextView timeDisplayText;
    private TextView ampmDisplayText;
    private TextView dateDisplayText;
    private TextView statusDisplayText;
    private Button speakNowBtn;
    private Button speakDateBtn;

    private TextView settingsTitleText;
    private Button backBtn;

    private TextView lblLanguage;
    private Button btnLanguage;

    private TextView lblFormat;
    private Button btnFormat;

    private TextView lblSpeechStyle;
    private Button btnSpeechStyle;

    private TextView lblInterval;
    private Button btnInterval;

    private TextView lblVoice;
    private Button btnVoice;

    private TextView lblVoiceEngine;
    private Button btnVoiceEngine;

    private LinearLayout phoneTtsBox;
    private TextView lblTtsLanguage;
    private Button btnTtsLanguage;
    private Button btnOpenTtsSettings;

    private LinearLayout customRemindersBox;
    private TextView lblCustomReminders;
    private LinearLayout customRemindersListContainer;
    private Button btnAddCustomReminder;

    private LinearLayout batteryRemindersBox;
    private TextView lblBatteryReminders;
    private LinearLayout batteryRemindersListContainer;
    private Button btnAddBatteryReminder;

    private TextView lblVolumeStream;
    private Button btnVolumeStream;

    private TextView lblVibrate;
    private Button btnVibrate;

    private TextView lblDateMode;
    private Button btnDateMode;

    private TextView lblCombineTimeDate;
    private Button btnCombineTimeDate;

    private TextView lblDateScheduleHour;
    private Button btnDateScheduleHour;

    private TextView lblDateScheduleMinute;
    private Button btnDateScheduleMinute;

    private TextView lblDateScheduleTimes;
    private Button btnDateScheduleTimes;

    private TextView lblWindowMode;
    private Button btnWindowMode;

    private LinearLayout customHoursBox;
    private TextView lblStartHour;
    private Button btnStartHour;
    private TextView lblEndHour;
    private Button btnEndHour;

    private TextView lblPreChime;
    private Button btnPreChime;

    private TextView lblChimeSound;
    private Button btnChimeSound;
    private Button testChimeBtn;

    private TextView lblAlarmSound;
    private Button btnAlarmSound;

    private TextView lblAlarmTime;
    private Button btnAlarmTime;

    private TextView lblAlarmStatus;
    private Button btnAlarmStatus;
    private Button testBeatBtn;

    private TextView lblTelegram;
    private Button btnTelegram;

    private TextView aboutSingleLineText;

    private String language = "en";
    private String timeFormat = "12h";
    private String speechStyle = TimeAudioPlayer.STYLE_THE_TIME_IS;
    private int intervalMinutes = 60;
    private final String voiceProfile = "rose";
    private String voiceEngine = TimeAudioPlayer.ENGINE_TIME_VOICE;
    private String ttsLanguage = TimeAudioPlayer.TTS_LANG_AUTO;
    private int dateDisplayMode = TimeAudioPlayer.DATE_MODE_FULL;
    private String volumeStream = TimeAudioPlayer.VOLUME_MEDIA;
    private boolean vibrateEnabled = true;
    private boolean dateFullMode = true;
    private boolean combineTimeDate = false;
    private int dateScheduleHour = 8;
    private int dateScheduleMinute = 0;
    private int dateScheduleTimesPerDay = 0;
    private boolean activeWindowEnabled = false;
    private int startHour = 5;
    private int endHour = 23;
    private boolean chimeEnabled = true;
    private String chimeSound = "chime1.mp3";
    private String alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
    private String alarmTime = "07:00";
    private boolean alarmEnabled = false;

    private List<ClockAlarmReceiver.CustomTtsReminderItem> customReminders = new ArrayList<>();
    private List<ClockAlarmReceiver.BatteryReminderItem> batteryReminders = new ArrayList<>();

    private Typeface kmRegularTypeface;
    private Typeface kmBoldTypeface;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private TimeAudioPlayer timeAudioPlayer;

    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            updateClockUI();
            clockHandler.postDelayed(this, 1000);
        }
    };

    private boolean isKm() {
        return "km".equals(language);
    }

    private String s(String en, String km) {
        return isKm() ? km : en;
    }

    private Typeface loadAssetFontIfPresent(String[] assetPaths, int fallbackStyle) {
        if (assetPaths != null) {
            for (String path : assetPaths) {
                try {
                    Typeface tf = Typeface.createFromAsset(getAssets(), path);
                    if (tf != null) {
                        return tf;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return Typeface.defaultFromStyle(fallbackStyle);
    }

    private void initKhmerTypefaces() {
        if (kmRegularTypeface == null) {
            kmRegularTypeface = loadAssetFontIfPresent(
                    new String[]{
                            "fonts/NotoSansKhmer-Regular.ttf",
                            "fonts/KhmerOS.ttf",
                            "fonts/KhmerOSsiemreap.ttf"
                    },
                    Typeface.NORMAL
            );
        }
        if (kmBoldTypeface == null) {
            kmBoldTypeface = loadAssetFontIfPresent(
                    new String[]{
                            "fonts/NotoSansKhmer-Bold.ttf",
                            "fonts/NotoSansKhmer-Regular.ttf",
                            "fonts/KhmerOS.ttf"
                    },
                    Typeface.BOLD
            );
        }
    }

    private void applyTextViewTypeface(TextView tv, boolean bold) {
        if (tv == null) {
            return;
        }
        if (isKm()) {
            initKhmerTypefaces();
            tv.setTypeface(bold ? kmBoldTypeface : kmRegularTypeface, bold ? Typeface.BOLD : Typeface.NORMAL);
        } else {
            tv.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void refreshTypographyForCurrentLanguage() {
        applyTextViewTypeface(appTitleText, true);
        applyTextViewTypeface(openSettingsBtn, true);
        applyTextViewTypeface(ampmDisplayText, true);
        applyTextViewTypeface(dateDisplayText, true);
        applyTextViewTypeface(statusDisplayText, false);
        applyTextViewTypeface(speakNowBtn, true);
        applyTextViewTypeface(speakDateBtn, true);

        applyTextViewTypeface(settingsTitleText, true);
        applyTextViewTypeface(backBtn, true);

        applyTextViewTypeface(lblLanguage, true);
        applyTextViewTypeface(btnLanguage, true);
        applyTextViewTypeface(lblFormat, true);
        applyTextViewTypeface(btnFormat, true);
        applyTextViewTypeface(lblSpeechStyle, true);
        applyTextViewTypeface(btnSpeechStyle, true);
        applyTextViewTypeface(lblInterval, true);
        applyTextViewTypeface(btnInterval, true);
        applyTextViewTypeface(lblVoice, true);
        applyTextViewTypeface(btnVoice, true);
        applyTextViewTypeface(lblVoiceEngine, true);
        applyTextViewTypeface(btnVoiceEngine, true);
        applyTextViewTypeface(lblTtsLanguage, true);
        applyTextViewTypeface(btnTtsLanguage, true);
        applyTextViewTypeface(btnOpenTtsSettings, true);
        applyTextViewTypeface(lblCustomReminders, true);
        applyTextViewTypeface(btnAddCustomReminder, true);
        applyTextViewTypeface(lblBatteryReminders, true);
        applyTextViewTypeface(btnAddBatteryReminder, true);
        applyTextViewTypeface(lblVolumeStream, true);
        applyTextViewTypeface(btnVolumeStream, true);
        applyTextViewTypeface(lblVibrate, true);
        applyTextViewTypeface(btnVibrate, true);
        applyTextViewTypeface(lblDateMode, true);
        applyTextViewTypeface(btnDateMode, true);
        applyTextViewTypeface(lblCombineTimeDate, true);
        applyTextViewTypeface(btnCombineTimeDate, true);
        applyTextViewTypeface(lblDateScheduleHour, true);
        applyTextViewTypeface(btnDateScheduleHour, true);
        applyTextViewTypeface(lblDateScheduleMinute, true);
        applyTextViewTypeface(btnDateScheduleMinute, true);
        applyTextViewTypeface(lblDateScheduleTimes, true);
        applyTextViewTypeface(btnDateScheduleTimes, true);
        applyTextViewTypeface(lblWindowMode, true);
        applyTextViewTypeface(btnWindowMode, true);
        applyTextViewTypeface(lblStartHour, true);
        applyTextViewTypeface(btnStartHour, true);
        applyTextViewTypeface(lblEndHour, true);
        applyTextViewTypeface(btnEndHour, true);
        applyTextViewTypeface(lblPreChime, true);
        applyTextViewTypeface(btnPreChime, true);
        applyTextViewTypeface(lblChimeSound, true);
        applyTextViewTypeface(btnChimeSound, true);
        applyTextViewTypeface(testChimeBtn, true);
        applyTextViewTypeface(lblAlarmSound, true);
        applyTextViewTypeface(btnAlarmSound, true);
        applyTextViewTypeface(lblAlarmTime, true);
        applyTextViewTypeface(btnAlarmTime, true);
        applyTextViewTypeface(lblAlarmStatus, true);
        applyTextViewTypeface(btnAlarmStatus, true);
        applyTextViewTypeface(testBeatBtn, true);
        applyTextViewTypeface(lblTelegram, true);
        applyTextViewTypeface(btnTelegram, true);
        applyTextViewTypeface(aboutSingleLineText, false);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        overridePendingTransition(0, 0);
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        loadPreferences();
        buildNativeUI();
        applyLanguageAndValues();
        updateClockUI();

        timeAudioPlayer = new TimeAudioPlayer(this);
        PermissionHelper.requestRuntimePermissionsIfNeeded(this);

        bgExecutor.execute(() -> {
            try {
                syncBackgroundServicesAndAlarms();
            } catch (Throwable ignored) {
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        overridePendingTransition(0, 0);
        try {
            if (rootContainer != null && rootContainer.getParent() == null) {
                setContentView(rootContainer);
            }
            if (mainScreen != null && (settingsScreen == null || settingsScreen.getVisibility() != View.VISIBLE)) {
                mainScreen.clearAnimation();
                mainScreen.setVisibility(View.VISIBLE);
            }
            if (speakNowBtn != null) {
                speakNowBtn.clearAnimation();
                speakNowBtn.setVisibility(View.VISIBLE);
            }
            if (speakDateBtn != null) {
                speakDateBtn.clearAnimation();
                speakDateBtn.setVisibility(View.VISIBLE);
            }
            clockHandler.removeCallbacks(clockRunnable);
            clockHandler.post(clockRunnable);
            updateStatusText();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        overridePendingTransition(0, 0);
        try {
            clockHandler.removeCallbacks(clockRunnable);
        } catch (Throwable ignored) {
        }
    }

    private boolean hasEnabledCustomReminderItems() {
        for (ClockAlarmReceiver.CustomTtsReminderItem item : customReminders) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasEnabledBatteryReminderItems() {
        if (!TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)) {
            return false;
        }
        for (ClockAlarmReceiver.BatteryReminderItem item : batteryReminders) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void syncBackgroundServicesAndAlarms() {
        schedulePeriodicAlarm();
        scheduleCustomAlarm();
        scheduleDateAnnouncementAlarm();
        scheduleCustomRemindersAlarm();
        try {
            if (intervalMinutes > 0
                    || alarmEnabled
                    || dateScheduleTimesPerDay > 0
                    || hasEnabledCustomReminderItems()
                    || hasEnabledBatteryReminderItems()) {
                TalkingClockForegroundService.startOrUpdate(this);
            } else {
                TalkingClockForegroundService.stopService(this);
            }
        } catch (Throwable ignored) {
        }
    }

    private void openSettingsView() {
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        applyLanguageAndValues();
        mainScreen.clearAnimation();
        settingsScreen.clearAnimation();
        mainScreen.setVisibility(View.GONE);
        settingsScreen.setVisibility(View.VISIBLE);
        settingsScreen.scrollTo(0, 0);
    }

    private void closeSettingsView() {
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        autoApplyAndSave();
        settingsScreen.clearAnimation();
        mainScreen.clearAnimation();
        settingsScreen.setVisibility(View.GONE);
        mainScreen.setVisibility(View.VISIBLE);
        if (speakNowBtn != null) {
            speakNowBtn.clearAnimation();
            speakNowBtn.setVisibility(View.VISIBLE);
        }
        if (speakDateBtn != null) {
            speakDateBtn.clearAnimation();
            speakDateBtn.setVisibility(View.VISIBLE);
        }
    }

    private void openTelegramLink() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(
                    this,
                    s("Unable to open Telegram", "មិនអាចបើក Telegram បានទេ"),
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void openSystemTtsSettings() {
        Intent[] candidates = new Intent[]{
                new Intent("com.android.settings.TTS_SETTINGS"),
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        };
        for (Intent intent : candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            } catch (Throwable ignored) {
            }
        }
        Toast.makeText(
                this,
                s("Unable to open TTS Settings", "មិនអាចបើកការកំណត់ TTS បានទេ"),
                Toast.LENGTH_SHORT
        ).show();
    }

    @Override
    public void onBackPressed() {
        if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
            closeSettingsView();
            return;
        }
        stopPlayback();
        super.onBackPressed();
        overridePendingTransition(0, 0);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PermissionHelper.REQ_RUNTIME_PERMISSIONS) {
            updateStatusText();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        updateStatusText();
    }

    @Override
    public void onDestroy() {
        stopPlayback();
        clockHandler.removeCallbacksAndMessages(null);
        if (timeAudioPlayer != null) {
            timeAudioPlayer.release();
        }
        bgExecutor.shutdownNow();
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        );
    }

    private GradientDrawable makeCardBg(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        if (strokeColor != Color.TRANSPARENT) {
            d.setStroke(dp(1), strokeColor);
        }
        return d;
    }

    private String normalizeChimeSoundFile(String raw) {
        if ("chime2.mp3".equals(raw) || "2".equals(raw)) {
            return "chime2.mp3";
        }
        if ("chime3.mp3".equals(raw) || "3".equals(raw)) {
            return "chime3.mp3";
        }
        return "chime1.mp3";
    }

    private void loadPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String sysLang = Locale.getDefault().getLanguage();
        String defaultLang = (sysLang != null && sysLang.toLowerCase(Locale.US).startsWith("km")) ? "km" : "en";

        language = prefs.getString("language", defaultLang);
        if (!"km".equals(language) && !"en".equals(language)) {
            language = "en";
        }
        timeFormat = prefs.getString("timeFormat", "12h");
        if (!"24h".equals(timeFormat) && !"12h".equals(timeFormat)) {
            timeFormat = "12h";
        }
        speechStyle = prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS);
        if (!TimeAudioPlayer.STYLE_THE_TIME_IS.equals(speechStyle) && !TimeAudioPlayer.STYLE_IT_IS.equals(speechStyle)) {
            speechStyle = TimeAudioPlayer.STYLE_THE_TIME_IS;
        }

        intervalMinutes = prefs.getInt("intervalMinutes", 60);
        voiceEngine = TimeAudioPlayer.normalizeVoiceEngine(
                prefs.getString(TimeAudioPlayer.KEY_VOICE_ENGINE, TimeAudioPlayer.ENGINE_TIME_VOICE)
        );
        ttsLanguage = TimeAudioPlayer.normalizeTtsLanguage(
                prefs.getString(TimeAudioPlayer.KEY_TTS_LANGUAGE, TimeAudioPlayer.TTS_LANG_AUTO)
        );
        dateDisplayMode = TimeAudioPlayer.resolveDateDisplayMode(prefs);
        dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);

        volumeStream = TimeAudioPlayer.normalizeVolumeStream(
                prefs.getString(TimeAudioPlayer.KEY_VOLUME_STREAM, TimeAudioPlayer.VOLUME_MEDIA)
        );
        vibrateEnabled = prefs.getBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, true);
        combineTimeDate = prefs.getBoolean(TimeAudioPlayer.KEY_COMBINE_TIME_DATE, false);
        dateScheduleHour = Math.max(0, Math.min(23, prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_HOUR, 8)));
        dateScheduleMinute = Math.max(0, Math.min(55, (prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MINUTE, 0) / 5) * 5));
        dateScheduleTimesPerDay = Math.max(0, Math.min(4, prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_TIMES_PER_DAY, 0)));
        activeWindowEnabled = prefs.getBoolean("activeWindowEnabled", false);
        startHour = Math.max(0, Math.min(23, prefs.getInt("startHour", 5)));
        endHour = Math.max(0, Math.min(23, prefs.getInt("endHour", 23)));
        chimeEnabled = prefs.getBoolean("chimeEnabled", true);
        chimeSound = normalizeChimeSoundFile(prefs.getString("chimeSound", "chime1.mp3"));
        alarmSound = prefs.getString("alarmSound", TimeAudioPlayer.ALARM_ROOSTER);
        if (!TimeAudioPlayer.ALARM_ROOSTER.equals(alarmSound) && !TimeAudioPlayer.ALARM_BEEP.equals(alarmSound)) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }
        alarmTime = prefs.getString("alarmTime", "07:00");
        alarmEnabled = prefs.getBoolean("alarmEnabled", false);

        customReminders = ClockAlarmReceiver.loadCustomReminders(prefs);
        batteryReminders = ClockAlarmReceiver.loadBatteryReminders(prefs);
    }

    private void savePreferences() {
        chimeSound = normalizeChimeSoundFile(chimeSound);
        volumeStream = TimeAudioPlayer.normalizeVolumeStream(volumeStream);
        voiceEngine = TimeAudioPlayer.normalizeVoiceEngine(voiceEngine);
        ttsLanguage = TimeAudioPlayer.normalizeTtsLanguage(ttsLanguage);
        dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        ed.putString("language", language);
        ed.putString("timeFormat", timeFormat);
        ed.putString("speechStyle", speechStyle);
        ed.putInt("intervalMinutes", intervalMinutes);
        ed.putString("voiceProfile", voiceProfile);
        ed.putString(TimeAudioPlayer.KEY_VOICE_ENGINE, voiceEngine);
        ed.putString(TimeAudioPlayer.KEY_TTS_LANGUAGE, ttsLanguage);
        ed.putInt(TimeAudioPlayer.KEY_DATE_DISPLAY_MODE, dateDisplayMode);
        ed.putString(TimeAudioPlayer.KEY_VOLUME_STREAM, volumeStream);
        ed.putBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, vibrateEnabled);
        ed.putBoolean(TimeAudioPlayer.KEY_DATE_FULL_MODE, dateFullMode);
        ed.putBoolean(TimeAudioPlayer.KEY_COMBINE_TIME_DATE, combineTimeDate);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_HOUR, dateScheduleHour);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MINUTE, dateScheduleMinute);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_TIMES_PER_DAY, dateScheduleTimesPerDay);
        ed.putBoolean("activeWindowEnabled", activeWindowEnabled);
        ed.putInt("startHour", startHour);
        ed.putInt("endHour", endHour);
        ed.putBoolean("chimeEnabled", chimeEnabled);
        ed.putString("chimeSound", chimeSound);
        ed.putString("alarmSound", alarmSound);
        ed.putString("alarmTime", alarmTime);
        ed.putBoolean("alarmEnabled", alarmEnabled);
        ed.apply();

        ClockAlarmReceiver.saveCustomReminders(prefs, customReminders);
        ClockAlarmReceiver.saveBatteryReminders(prefs, batteryReminders);
    }

    private void autoApplyAndSave() {
        savePreferences();
        applyLanguageAndValues();
        updateClockUI();
        bgExecutor.execute(this::syncBackgroundServicesAndAlarms);
    }

    private void buildNativeUI() {
        int bgDark = Color.parseColor("#070C16");
        int cardBg = Color.parseColor("#101A2E");
        int borderCol = Color.parseColor("#243759");
        int goldCol = Color.parseColor("#FACC15");
        int cyanCol = Color.parseColor("#7DD3FC");
        int btnBg = Color.parseColor("#172642");

        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(bgDark);

        mainScreen = new LinearLayout(this);
        mainScreen.setOrientation(LinearLayout.VERTICAL);
        mainScreen.setPadding(dp(16), dp(16), dp(16), dp(20));
        mainScreen.setGravity(Gravity.FILL_HORIZONTAL);
        mainScreen.setVisibility(View.VISIBLE);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(14), dp(12), dp(14), dp(12));
        topBar.setBackground(makeCardBg(cardBg, borderCol, 16));

        appTitleText = new TextView(this);
        appTitleText.setTextColor(Color.WHITE);
        appTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        appTitleText.setTypeface(null, Typeface.BOLD);
        appTitleText.setLineSpacing(dp(5), 1.2f);
        topBar.addView(appTitleText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        openSettingsBtn = new Button(this);
        openSettingsBtn.setAllCaps(false);
        openSettingsBtn.setTextColor(goldCol);
        openSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        openSettingsBtn.setTypeface(null, Typeface.BOLD);
        openSettingsBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        openSettingsBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#385485"), 12));
        LinearLayout.LayoutParams openSetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        openSetLp.leftMargin = dp(8);
        topBar.addView(openSettingsBtn, openSetLp);

        mainScreen.addView(topBar);

        LinearLayout clockCard = new LinearLayout(this);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setGravity(Gravity.CENTER);
        clockCard.setPadding(dp(16), dp(22), dp(16), dp(22));
        clockCard.setBackground(makeCardBg(cardBg, borderCol, 22));
        LinearLayout.LayoutParams clockCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clockCardLp.topMargin = dp(14);
        clockCardLp.bottomMargin = dp(14);

        timeDisplayText = new TextView(this);
        timeDisplayText.setText("--:--:--");
        timeDisplayText.setTextColor(Color.WHITE);
        timeDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        timeDisplayText.setTypeface(Typeface.DEFAULT_BOLD);
        timeDisplayText.setGravity(Gravity.CENTER);
        clockCard.addView(timeDisplayText);

        ampmDisplayText = new TextView(this);
        ampmDisplayText.setText("AM");
        ampmDisplayText.setTextColor(goldCol);
        ampmDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        ampmDisplayText.setTypeface(null, Typeface.BOLD);
        ampmDisplayText.setPadding(dp(16), dp(6), dp(16), dp(6));
        ampmDisplayText.setBackground(makeCardBg(Color.parseColor("#262212"), Color.parseColor("#665618"), 20));
        LinearLayout.LayoutParams ampmParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ampmParams.topMargin = dp(10);
        clockCard.addView(ampmDisplayText, ampmParams);

        dateDisplayText = new TextView(this);
        dateDisplayText.setTextColor(Color.WHITE);
        dateDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        dateDisplayText.setTypeface(null, Typeface.BOLD);
        dateDisplayText.setGravity(Gravity.CENTER);
        dateDisplayText.setLineSpacing(dp(4), 1.2f);
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        dateParams.topMargin = dp(10);
        clockCard.addView(dateDisplayText, dateParams);

        statusDisplayText = new TextView(this);
        statusDisplayText.setTextColor(cyanCol);
        statusDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusDisplayText.setGravity(Gravity.CENTER);
        statusDisplayText.setLineSpacing(dp(5), 1.2f);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusParams.topMargin = dp(10);
        clockCard.addView(statusDisplayText, statusParams);

        mainScreen.addView(clockCard, clockCardLp);

        speakNowBtn = new Button(this);
        speakNowBtn.setAllCaps(false);
        speakNowBtn.setTextColor(bgDark);
        speakNowBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        speakNowBtn.setTypeface(null, Typeface.BOLD);
        speakNowBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
        speakNowBtn.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 22));
        speakNowBtn.setVisibility(View.VISIBLE);
        mainScreen.addView(speakNowBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(100)
        ));

        speakDateBtn = new Button(this);
        speakDateBtn.setAllCaps(false);
        speakDateBtn.setTextColor(Color.WHITE);
        speakDateBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        speakDateBtn.setTypeface(null, Typeface.BOLD);
        speakDateBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        speakDateBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#385485"), 18));
        speakDateBtn.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams speakDateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64)
        );
        speakDateLp.topMargin = dp(10);
        mainScreen.addView(speakDateBtn, speakDateLp);

        rootContainer.addView(mainScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        settingsScreen = new ScrollView(this);
        settingsScreen.setBackgroundColor(bgDark);
        settingsScreen.setVisibility(View.GONE);

        LinearLayout settingsBody = new LinearLayout(this);
        settingsBody.setOrientation(LinearLayout.VERTICAL);
        settingsBody.setPadding(dp(16), dp(16), dp(16), dp(36));

        LinearLayout settingsHeader = new LinearLayout(this);
        settingsHeader.setOrientation(LinearLayout.HORIZONTAL);
        settingsHeader.setGravity(Gravity.CENTER_VERTICAL);
        settingsHeader.setPadding(dp(4), dp(4), dp(4), dp(12));

        settingsTitleText = new TextView(this);
        settingsTitleText.setTextColor(goldCol);
        settingsTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        settingsTitleText.setTypeface(null, Typeface.BOLD);
        settingsHeader.addView(settingsTitleText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));

        backBtn = new Button(this);
        backBtn.setAllCaps(false);
        backBtn.setTextColor(goldCol);
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        backBtn.setTypeface(null, Typeface.BOLD);
        backBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        backBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#385485"), 12));
        settingsHeader.addView(backBtn);

        settingsBody.addView(settingsHeader);

        SelectorField fLang = addSettingBox(settingsBody);
        lblLanguage = fLang.label;
        btnLanguage = fLang.button;

        SelectorField fFmt = addSettingBox(settingsBody);
        lblFormat = fFmt.label;
        btnFormat = fFmt.button;

        SelectorField fStyle = addSettingBox(settingsBody);
        lblSpeechStyle = fStyle.label;
        btnSpeechStyle = fStyle.button;

        SelectorField fInt = addSettingBox(settingsBody);
        lblInterval = fInt.label;
        btnInterval = fInt.button;

        SelectorField fVoice = addSettingBox(settingsBody);
        lblVoice = fVoice.label;
        btnVoice = fVoice.button;

        SelectorField fEngine = addSettingBox(settingsBody);
        lblVoiceEngine = fEngine.label;
        btnVoiceEngine = fEngine.button;

        phoneTtsBox = createGroupBox(settingsBody);
        phoneTtsBox.setVisibility(View.GONE);

        SelectorField fTtsLang = addSettingBox(phoneTtsBox);
        lblTtsLanguage = fTtsLang.label;
        btnTtsLanguage = fTtsLang.button;

        btnOpenTtsSettings = new Button(this);
        btnOpenTtsSettings.setAllCaps(false);
        btnOpenTtsSettings.setTextColor(goldCol);
        btnOpenTtsSettings.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btnOpenTtsSettings.setTypeface(null, Typeface.BOLD);
        btnOpenTtsSettings.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnOpenTtsSettings.setBackground(makeCardBg(btnBg, Color.parseColor("#385485"), 12));
        LinearLayout.LayoutParams openTtsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        openTtsLp.topMargin = dp(10);
        phoneTtsBox.addView(btnOpenTtsSettings, openTtsLp);

        customRemindersBox = createGroupBox(settingsBody);
        customRemindersBox.setVisibility(View.GONE);
        lblCustomReminders = new TextView(this);
        lblCustomReminders.setTextColor(goldCol);
        lblCustomReminders.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lblCustomReminders.setTypeface(null, Typeface.BOLD);
        lblCustomReminders.setPadding(dp(4), dp(4), dp(4), dp(6));
        customRemindersBox.addView(lblCustomReminders);

        customRemindersListContainer = new LinearLayout(this);
        customRemindersListContainer.setOrientation(LinearLayout.VERTICAL);
        customRemindersBox.addView(customRemindersListContainer);

        btnAddCustomReminder = new Button(this);
        btnAddCustomReminder.setAllCaps(false);
        btnAddCustomReminder.setTextColor(bgDark);
        btnAddCustomReminder.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btnAddCustomReminder.setTypeface(null, Typeface.BOLD);
        btnAddCustomReminder.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnAddCustomReminder.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 12));
        LinearLayout.LayoutParams addRemLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        addRemLp.topMargin = dp(8);
        customRemindersBox.addView(btnAddCustomReminder, addRemLp);

        batteryRemindersBox = createGroupBox(settingsBody);
        batteryRemindersBox.setVisibility(View.GONE);
        lblBatteryReminders = new TextView(this);
        lblBatteryReminders.setTextColor(goldCol);
        lblBatteryReminders.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lblBatteryReminders.setTypeface(null, Typeface.BOLD);
        lblBatteryReminders.setPadding(dp(4), dp(4), dp(4), dp(6));
        batteryRemindersBox.addView(lblBatteryReminders);

        batteryRemindersListContainer = new LinearLayout(this);
        batteryRemindersListContainer.setOrientation(LinearLayout.VERTICAL);
        batteryRemindersBox.addView(batteryRemindersListContainer);

        btnAddBatteryReminder = new Button(this);
        btnAddBatteryReminder.setAllCaps(false);
        btnAddBatteryReminder.setTextColor(bgDark);
        btnAddBatteryReminder.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btnAddBatteryReminder.setTypeface(null, Typeface.BOLD);
        btnAddBatteryReminder.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnAddBatteryReminder.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 12));
        LinearLayout.LayoutParams addBatLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        addBatLp.topMargin = dp(8);
        batteryRemindersBox.addView(btnAddBatteryReminder, addBatLp);

        SelectorField fVolStream = addSettingBox(settingsBody);
        lblVolumeStream = fVolStream.label;
        btnVolumeStream = fVolStream.button;

        SelectorField fVibrate = addSettingBox(settingsBody);
        lblVibrate = fVibrate.label;
        btnVibrate = fVibrate.button;

        SelectorField fDateMode = addSettingBox(settingsBody);
        lblDateMode = fDateMode.label;
        btnDateMode = fDateMode.button;

        SelectorField fCombine = addSettingBox(settingsBody);
        lblCombineTimeDate = fCombine.label;
        btnCombineTimeDate = fCombine.button;

        SelectorField fDateHour = addSettingBox(settingsBody);
        lblDateScheduleHour = fDateHour.label;
        btnDateScheduleHour = fDateHour.button;

        SelectorField fDateMin = addSettingBox(settingsBody);
        lblDateScheduleMinute = fDateMin.label;
        btnDateScheduleMinute = fDateMin.button;

        SelectorField fDateTimes = addSettingBox(settingsBody);
        lblDateScheduleTimes = fDateTimes.label;
        btnDateScheduleTimes = fDateTimes.button;

        SelectorField fWin = addSettingBox(settingsBody);
        lblWindowMode = fWin.label;
        btnWindowMode = fWin.button;

        customHoursBox = new LinearLayout(this);
        customHoursBox.setOrientation(LinearLayout.HORIZONTAL);
        customHoursBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams pairParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        pairParams.topMargin = dp(8);

        LinearLayout startWrap = new LinearLayout(this);
        startWrap.setOrientation(LinearLayout.VERTICAL);
        SelectorField fStart = addSettingBox(startWrap);
        lblStartHour = fStart.label;
        btnStartHour = fStart.button;
        LinearLayout.LayoutParams colLeftParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLeftParams.rightMargin = dp(5);
        customHoursBox.addView(startWrap, colLeftParams);

        LinearLayout endWrap = new LinearLayout(this);
        endWrap.setOrientation(LinearLayout.VERTICAL);
        SelectorField fEnd = addSettingBox(endWrap);
        lblEndHour = fEnd.label;
        btnEndHour = fEnd.button;
        LinearLayout.LayoutParams colRightParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colRightParams.leftMargin = dp(5);
        customHoursBox.addView(endWrap, colRightParams);

        settingsBody.addView(customHoursBox, pairParams);

        SelectorField fPreChime = addSettingBox(settingsBody);
        lblPreChime = fPreChime.label;
        btnPreChime = fPreChime.button;

        LinearLayout chimeGroupCard = createGroupBox(settingsBody);
        SelectorField fChimeSound = addSettingBox(chimeGroupCard);
        lblChimeSound = fChimeSound.label;
        btnChimeSound = fChimeSound.button;

        testChimeBtn = new Button(this);
        testChimeBtn.setAllCaps(false);
        testChimeBtn.setTextColor(Color.WHITE);
        testChimeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        testChimeBtn.setTypeface(null, Typeface.BOLD);
        testChimeBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        testChimeBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#35507D"), 12));
        LinearLayout.LayoutParams testChimeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        testChimeParams.topMargin = dp(10);
        chimeGroupCard.addView(testChimeBtn, testChimeParams);

        LinearLayout alarmGroupCard = createGroupBox(settingsBody);
        SelectorField fAlarmSound = addSettingBox(alarmGroupCard);
        lblAlarmSound = fAlarmSound.label;
        btnAlarmSound = fAlarmSound.button;

        SelectorField fAlarmTime = addSettingBox(alarmGroupCard);
        lblAlarmTime = fAlarmTime.label;
        btnAlarmTime = fAlarmTime.button;

        SelectorField fAlarmStatus = addSettingBox(alarmGroupCard);
        lblAlarmStatus = fAlarmStatus.label;
        btnAlarmStatus = fAlarmStatus.button;

        testBeatBtn = new Button(this);
        testBeatBtn.setAllCaps(false);
        testBeatBtn.setTextColor(Color.WHITE);
        testBeatBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        testBeatBtn.setTypeface(null, Typeface.BOLD);
        testBeatBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        testBeatBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#35507D"), 12));
        LinearLayout.LayoutParams testBeatParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        testBeatParams.topMargin = dp(10);
        alarmGroupCard.addView(testBeatBtn, testBeatParams);

        SelectorField fTelegram = addSettingBox(settingsBody);
        lblTelegram = fTelegram.label;
        btnTelegram = fTelegram.button;

        LinearLayout aboutCard = createGroupBox(settingsBody);
        aboutCard.setPadding(dp(16), dp(14), dp(16), dp(16));

        aboutSingleLineText = new TextView(this);
        aboutSingleLineText.setTextColor(Color.parseColor("#E2E8F0"));
        aboutSingleLineText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aboutSingleLineText.setSingleLine(false);
        aboutSingleLineText.setLineSpacing(dp(6), 1.25f);
        aboutCard.addView(aboutSingleLineText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        settingsScreen.addView(settingsBody);

        rootContainer.addView(settingsScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setContentView(rootContainer);
        bindListeners();
    }

    private LinearLayout createGroupBox(LinearLayout parent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(12));
        box.setBackground(makeCardBg(Color.parseColor("#0D1626"), Color.parseColor("#243759"), 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(10);
        parent.addView(box, lp);
        return box;
    }

    private static class SelectorField {
        final TextView label;
        final Button button;

        SelectorField(TextView label, Button button) {
            this.label = label;
            this.button = button;
        }
    }

    private SelectorField addSettingBox(LinearLayout parent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(12));
        box.setBackground(makeCardBg(Color.parseColor("#101A2E"), Color.parseColor("#243759"), 16));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        boxLp.topMargin = dp(8);

        TextView tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#CBD5E1"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setLineSpacing(dp(4), 1.2f);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        tvLp.bottomMargin = dp(6);
        box.addView(tv, tvLp);

        Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(null, Typeface.BOLD);
        b.setLineSpacing(dp(4), 1.2f);
        b.setPadding(dp(14), dp(12), dp(14), dp(12));
        b.setBackground(makeCardBg(Color.parseColor("#172642"), Color.parseColor("#35507D"), 12));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        box.addView(b, bLp);

        parent.addView(box, boxLp);
        return new SelectorField(tv, b);
    }

    private void setOptionButtonText(Button btn, String valueText) {
        btn.setText(valueText);
        btn.setContentDescription(valueText);
    }

    private interface ChoiceCallback {
        void onSelected(int index);
    }

    private void showDialogList(String title, String[] labels, int currentIndex, final ChoiceCallback cb) {
        int safeIdx = Math.max(0, Math.min(labels.length - 1, currentIndex));
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(title);
        builder.setSingleChoiceItems(labels, safeIdx, (dialog, which) -> {
            cb.onSelected(which);
            dialog.dismiss();
        });
        builder.setNegativeButton(s("Close", "បិទ"), null);
        builder.show();
    }

    private String formatHourOption(int h) {
        int h12 = (h % 12 == 0) ? 12 : (h % 12);
        String suf = (h >= 12) ? "PM" : "AM";
        return String.format(Locale.US, "%02d:00 (%02d:00 %s)", h, h12, suf);
    }

    private String formatMinuteOption(int m) {
        return isKm() ? (m + " នាទី") : String.format(Locale.US, "%02d min", m);
    }

    private String getDateScheduleTimesLabel(int times) {
        if (times <= 0) {
            return s("OFF", "បិទ");
        }
        return isKm()
                ? (times + " ដងក្នុងមួយថ្ងៃ")
                : (times == 1 ? "1 time per day" : (times + " times per day"));
    }

    private String getIntervalLabel(int mins) {
        if (mins == 0) return s("OFF", "បិទ");
        return isKm()
                ? ("រៀងរាល់ " + mins + " នាទី")
                : ("Every " + mins + " min");
    }

    private String getVoiceEngineLabel(String eng) {
        if (TimeAudioPlayer.ENGINE_PHONE_TTS.equals(TimeAudioPlayer.normalizeVoiceEngine(eng))) {
            return s("Phone TTS", "ម៉ាស៊ីន TTS ទូរសព្ទ (Phone TTS)");
        }
        return s("Time Voice", "សំឡេងថតទុក (Time Voice)");
    }

    private String getTtsLanguageLabel(String lang) {
        String norm = TimeAudioPlayer.normalizeTtsLanguage(lang);
        if (TimeAudioPlayer.TTS_LANG_KM.equals(norm)) {
            return s("Khmer", "ខ្មែរ (Khmer)");
        }
        if (TimeAudioPlayer.TTS_LANG_EN.equals(norm)) {
            return s("English", "អង់គ្លេស (English)");
        }
        return s("Auto (Khmer / English)", "ស្វ័យប្រវត្តិ (ខ្មែរ / អង់គ្លេស)");
    }

    private String getDateModeLabel(int mode) {
        if (mode == TimeAudioPlayer.DATE_MODE_DAY_DATE) {
            return s("Day + Date Number (Today is...)", "អានថ្ងៃ និងថ្ងៃទី");
        }
        if (mode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) {
            return s("Day + Date + Month (No Year)", "អានថ្ងៃ ថ្ងៃទី និងខែ (គ្មានឆ្នាំ)");
        }
        return s("Full Date (Day, Date, Month, Year)", "អានថ្ងៃ ខែ ឆ្នាំពេញលេញ");
    }

    private String getVolumeStreamLabel(String streamMode) {
        String norm = TimeAudioPlayer.normalizeVolumeStream(streamMode);
        if (TimeAudioPlayer.VOLUME_ALARM.equals(norm)) {
            return s("Alarm", "ម៉ោងរោទ៍ (Alarm)");
        }
        if (TimeAudioPlayer.VOLUME_SYSTEM.equals(norm)) {
            return s("System", "ប្រព័ន្ធ (System)");
        }
        return s("Media", "មេឌៀ (Media)");
    }

    private String getChimeLabel(String file) {
        String norm = normalizeChimeSoundFile(file);
        if ("chime2.mp3".equals(norm)) return s("Chime 2", "ជួង ២");
        if ("chime3.mp3".equals(norm)) return s("Chime 3", "ជួង ៣");
        return s("Chime 1", "ជួង ១");
    }

    private String getAlarmSoundLabel(String sound) {
        if (TimeAudioPlayer.ALARM_BEEP.equals(sound)) {
            return s("Beep", "សំឡេងប៊ីប");
        }
        return s("Rooster", "សំឡេងមាន់រងាវ");
    }

    private String getSpeechStyleLabel(String style) {
        if (TimeAudioPlayer.STYLE_IT_IS.equals(style)) {
            return "It is";
        }
        return "The time is";
    }

    private String formatCurrentDateForScreen(Calendar cal) {
        int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        int month = cal.get(Calendar.MONTH);
        int year = cal.get(Calendar.YEAR);

        if (isKm()) {
            String[] kmDays = {
                    "",
                    "ថ្ងៃអាទិត្យ",
                    "ថ្ងៃច័ន្ទ",
                    "ថ្ងៃអង្គារ",
                    "ថ្ងៃពុធ",
                    "ថ្ងៃព្រហស្បតិ៍",
                    "ថ្ងៃសុក្រ",
                    "ថ្ងៃសៅរ៍"
            };
            String[] kmMonths = {
                    "មករា", "កុម្ភៈ", "មីនា", "មេសា", "ឧសភា", "មិថុនា",
                    "កក្កដា", "សីហា", "កញ្ញា", "តុលា", "វិច្ឆិកា", "ធ្នូ"
            };
            String dName = (dayOfWeek >= 1 && dayOfWeek <= 7) ? kmDays[dayOfWeek] : "";
            String mName = (month >= 0 && month <= 11) ? kmMonths[month] : "";
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE) {
                return dName + " ទី " + dayOfMonth;
            }
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) {
                return dName + " ទី " + dayOfMonth + " ខែ" + mName;
            }
            return dName + " ទី " + dayOfMonth + " ខែ" + mName + " ឆ្នាំ " + year;
        } else {
            DateFormatSymbols dfs = new DateFormatSymbols(Locale.ENGLISH);
            String[] weekdays = dfs.getWeekdays();
            String[] months = dfs.getMonths();
            String dName = (dayOfWeek >= 1 && dayOfWeek < weekdays.length) ? weekdays[dayOfWeek] : "";
            String mName = (month >= 0 && month < months.length) ? months[month] : "";
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE) {
                return dName + ", " + dayOfMonth;
            }
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) {
                return dName + ", " + mName + " " + dayOfMonth;
            }
            return dName + ", " + mName + " " + dayOfMonth + ", " + year;
        }
    }

    private void setAboutText() {
        if (aboutSingleLineText == null) return;
        String text = s(
                APP_BRAND_NAME + ". Created with a humanitarian spirit, care, and respect to help blind, low-vision, and all users hear the time, date, custom reminders, and battery alerts clearly, smoothly, and independently with Phone TTS and Reminder support without clashing with other sounds or screen readers. Made in Cambodia, 2026. All rights reserved.",
                APP_BRAND_NAME + "។ រៀបចំឡើងដោយស្មារតីមនុស្សធម៌ និងក្តីយកចិត្តទុកដាក់ ដើម្បីជួយសម្រួល និងជួយមើលពេលវេលា កាលបរិច្ឆេទ ការរំលឹក និងការជូនដំណឹងប្រចាំថ្ងៃឱ្យអ្នកប្រើប្រាស់គ្រប់រូប ជាពិសេសបងប្អូនជនពិការ អ្នកពិការភ្នែក អ្នកមានកម្រិតមើលឃើញ ឬអ្នកដែលត្រូវការសំឡេងជួយប្រាប់ព័ត៌មានជំនួសការមើលអេក្រង់ ដោយបានបញ្ចូលមុខងារ Reminder និង Phone TTS បន្ថែម ព្រមទាំងរៀបចំសំឡេង និងការរំញ័រឱ្យដំណើរការបានរលូន មិនប៉ះទង្គិចជាមួយសំឡេងផ្សេង ឬកម្មវិធីជំនួយការអានអេក្រង់។ ផលិតនៅកម្ពុជា ឆ្នាំ ២០២៦។ រក្សាសិទ្ធិគ្រប់យ៉ាង។"
        );
        aboutSingleLineText.setText(text);
        aboutSingleLineText.setContentDescription(text);
    }

    private void rebuildCustomRemindersUI() {
        if (customRemindersListContainer == null) return;
        customRemindersListContainer.removeAllViews();

        for (int i = 0; i < customReminders.size(); i++) {
            final int index = i;
            final ClockAlarmReceiver.CustomTtsReminderItem item = customReminders.get(i);

            LinearLayout rowCard = new LinearLayout(this);
            rowCard.setOrientation(LinearLayout.VERTICAL);
            rowCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            rowCard.setBackground(makeCardBg(Color.parseColor("#101A2E"), Color.parseColor("#243759"), 12));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rowLp.topMargin = dp(6);

            String stateTxt = item.enabled ? s("ON", "បើក") : s("OFF", "បិទ");
            String msgShow = item.message.trim().isEmpty()
                    ? s("(Empty message)", "(មិនទាន់មានពាក្យ)")
                    : item.message.trim();
            String summary = String.format(Locale.US, "%02d:%02d [%s] — %s", item.hour, item.minute, stateTxt, msgShow);

            TextView tv = new TextView(this);
            tv.setText(summary);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setLineSpacing(dp(4), 1.2f);
            applyTextViewTypeface(tv, true);
            rowCard.addView(tv);

            LinearLayout actionsRow = new LinearLayout(this);
            actionsRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            actLp.topMargin = dp(8);

            Button toggleBtn = new Button(this);
            toggleBtn.setAllCaps(false);
            toggleBtn.setText(item.enabled ? s("Turn OFF", "បិទ") : s("Turn ON", "បើក"));
            toggleBtn.setTextColor(Color.WHITE);
            toggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            toggleBtn.setBackground(makeCardBg(Color.parseColor("#172642"), Color.parseColor("#35507D"), 10));
            applyTextViewTypeface(toggleBtn, true);
            toggleBtn.setOnClickListener(v -> {
                customReminders.set(index, new ClockAlarmReceiver.CustomTtsReminderItem(
                        item.id, item.hour, item.minute, item.message, item.language, !item.enabled
                ));
                autoApplyAndSave();
            });

            Button editBtn = new Button(this);
            editBtn.setAllCaps(false);
            editBtn.setText(s("Edit", "កែ"));
            editBtn.setTextColor(Color.parseColor("#FACC15"));
            editBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            editBtn.setBackground(makeCardBg(Color.parseColor("#172642"), Color.parseColor("#35507D"), 10));
            applyTextViewTypeface(editBtn, true);
            LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            editLp.leftMargin = dp(6);
            editLp.rightMargin = dp(6);
            editBtn.setOnClickListener(v -> showEditCustomReminderDialog(index, item));

            Button delBtn = new Button(this);
            delBtn.setAllCaps(false);
            delBtn.setText(s("Delete", "លុប"));
            delBtn.setTextColor(Color.parseColor("#FCA5A5"));
            delBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            delBtn.setBackground(makeCardBg(Color.parseColor("#2A1520"), Color.parseColor("#7F1D1D"), 10));
            applyTextViewTypeface(delBtn, true);
            delBtn.setOnClickListener(v -> {
                customReminders.remove(index);
                autoApplyAndSave();
            });

            actionsRow.addView(toggleBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            actionsRow.addView(editBtn, editLp);
            actionsRow.addView(delBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            rowCard.addView(actionsRow, actLp);
            customRemindersListContainer.addView(rowCard, rowLp);
        }
    }

    private void showEditCustomReminderDialog(int existingIndex, ClockAlarmReceiver.CustomTtsReminderItem existing) {
        final int[] selHour = {existing != null ? existing.hour : 8};
        final int[] selMin = {existing != null ? existing.minute : 0};
        final boolean[] selEnabled = {existing != null ? existing.enabled : true};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(8));

        final Button timePickBtn = new Button(this);
        timePickBtn.setAllCaps(false);
        timePickBtn.setTextColor(Color.WHITE);
        timePickBtn.setBackground(makeCardBg(Color.parseColor("#172642"), Color.parseColor("#35507D"), 10));
        Runnable refreshTimeBtn = () -> timePickBtn.setText(
                s("Time: ", "ម៉ោង: ") + String.format(Locale.US, "%02d:%02d", selHour[0], selMin[0])
        );
        refreshTimeBtn.run();
        timePickBtn.setOnClickListener(v -> {
            String[] hOpts = new String[24];
            for (int h = 0; h < 24; h++) hOpts[h] = formatHourOption(h);
            showDialogList(s("Hour", "ម៉ោង"), hOpts, selHour[0], hIdx -> {
                selHour[0] = hIdx;
                refreshTimeBtn.run();
                String[] mOpts = new String[12];
                for (int m = 0; m < 12; m++) mOpts[m] = formatMinuteOption(m * 5);
                showDialogList(s("Minute", "នាទី"), mOpts, selMin[0] / 5, mIdx -> {
                    selMin[0] = mIdx * 5;
                    refreshTimeBtn.run();
                });
            });
        });
        box.addView(timePickBtn);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setText(existing != null ? existing.message : "");
        input.setHint(s("Custom message (Khmer or English)", "ពាក្យជូនដំណឹងផ្ទាល់ខ្លួន (ខ្មែរ ឬអង់គ្លេស)"));
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        inLp.topMargin = dp(10);
        box.addView(input, inLp);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(existing != null ? s("Edit Reminder", "កែ Reminder") : s("Add Reminder", "បន្ថែម Reminder"));
        b.setView(box);
        b.setPositiveButton(s("Save", "រក្សាទុក"), (d, w) -> {
            String msg = input.getText() != null ? input.getText().toString() : "";
            String id = (existing != null && existing.id != null) ? existing.id : ("rem_" + UUID.randomUUID());
            ClockAlarmReceiver.CustomTtsReminderItem updated = new ClockAlarmReceiver.CustomTtsReminderItem(
                    id, selHour[0], selMin[0], msg, ttsLanguage, selEnabled[0]
            );
            if (existingIndex >= 0 && existingIndex < customReminders.size()) {
                customReminders.set(existingIndex, updated);
            } else {
                customReminders.add(updated);
            }
            autoApplyAndSave();
        });
        b.setNegativeButton(s("Cancel", "បោះបង់"), null);
        b.show();
    }

    private void rebuildBatteryRemindersUI() {
        if (batteryRemindersListContainer == null) return;
        batteryRemindersListContainer.removeAllViews();

        for (int i = 0; i < batteryReminders.size(); i++) {
            final int index = i;
            final ClockAlarmReceiver.BatteryReminderItem item = batteryReminders.get(i);

            LinearLayout rowCard = new LinearLayout(this);
            rowCard.setOrientation(LinearLayout.VERTICAL);
            rowCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            rowCard.setBackground(makeCardBg(Color.parseColor("#101A2E"), Color.parseColor("#243759"), 12));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rowLp.topMargin = dp(6);

            String stateTxt = item.enabled ? s("ON", "បើក") : s("OFF", "បិទ");
            String msgShow = item.message.trim().isEmpty()
                    ? s("(Empty message)", "(មិនទាន់មានពាក្យ)")
                    : item.message.trim();
            String summary = String.format(Locale.US, "%d%% [%s] — %s", item.percentage, stateTxt, msgShow);

            TextView tv = new TextView(this);
            tv.setText(summary);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setLineSpacing(dp(4), 1.2f);
            applyTextViewTypeface(tv, true);
            rowCard.addView(tv);

            LinearLayout actionsRow = new LinearLayout(this);
            actionsRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            actLp.topMargin = dp(8);

            Button toggleBtn = new Button(this);
            toggleBtn.setAllCaps(false);
            toggleBtn.setText(item.enabled ? s("Turn OFF", "បិទ") : s("Turn ON", "បើក"));
            toggleBtn.setTextColor(Color.WHITE);
            toggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            toggleBtn.setBackground(makeCardBg(Color.parseColor("#172642"), Color.parseColor("#35507D"), 10));
            applyTextViewTypeface(toggleBtn, true);
            toggleBtn.setOnClickListener(v -> {
                batteryReminders.set(index, new ClockAlarmReceiver.BatteryReminderItem(
                        item.id, item.percentage, item.message, item.language, !item.enabled
                ));
                autoApplyAndSave();
            });

            Button editBtn = new Button(this);
            editBtn.setAllCaps(false);
            editBtn.setText(s("Edit", "កែ"));
            editBtn.setTextColor(Color.parseColor("#FACC15"));
            editBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            editBtn.setBackground(makeCardBg(Color.parseColor("#172642"), Color.parseColor("#35507D"), 10));
            applyTextViewTypeface(editBtn, true);
            LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            editLp.leftMargin = dp(6);
            editLp.rightMargin = dp(6);
            editBtn.setOnClickListener(v -> showEditBatteryReminderDialog(index, item));

            Button delBtn = new Button(this);
            delBtn.setAllCaps(false);
            delBtn.setText(s("Delete", "លុប"));
            delBtn.setTextColor(Color.parseColor("#FCA5A5"));
            delBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            delBtn.setBackground(makeCardBg(Color.parseColor("#2A1520"), Color.parseColor("#7F1D1D"), 10));
            applyTextViewTypeface(delBtn, true);
            delBtn.setOnClickListener(v -> {
                batteryReminders.remove(index);
                autoApplyAndSave();
            });

            actionsRow.addView(toggleBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            actionsRow.addView(editBtn, editLp);
            actionsRow.addView(delBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            rowCard.addView(actionsRow, actLp);
            batteryRemindersListContainer.addView(rowCard, rowLp);
        }
    }

    private void showEditBatteryReminderDialog(int existingIndex, ClockAlarmReceiver.BatteryReminderItem existing) {
        final int[] selPct = {existing != null ? existing.percentage : 20};
        final boolean[] selEnabled = {existing != null ? existing.enabled : true};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(8));

        final EditText pctInput = new EditText(this);
        pctInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        pctInput.setText(String.valueOf(selPct[0]));
        pctInput.setHint(s("Battery percentage (1 - 100)", "ភាគរយថ្ម (១ - ១០០)"));
        box.addView(pctInput);

        final EditText msgInput = new EditText(this);
        msgInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        msgInput.setText(existing != null ? existing.message : "");
        msgInput.setHint(s("Battery alert message (Khmer or English)", "ពាក្យជូនដំណឹងថ្ម (ខ្មែរ ឬអង់គ្លេស)"));
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        msgLp.topMargin = dp(10);
        box.addView(msgInput, msgLp);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(existing != null ? s("Edit Battery Alert", "កែ Battery Alert") : s("Add Battery Alert", "បន្ថែម Battery Alert"));
        b.setView(box);
        b.setPositiveButton(s("Save", "រក្សាទុក"), (d, w) -> {
            int parsed = 20;
            try {
                String rawP = pctInput.getText() != null ? pctInput.getText().toString().trim() : "20";
                parsed = Integer.parseInt(rawP);
            } catch (NumberFormatException ignored) {
            }
            parsed = Math.max(1, Math.min(100, parsed));
            String msg = msgInput.getText() != null ? msgInput.getText().toString() : "";
            String id = (existing != null && existing.id != null) ? existing.id : ("bat_" + UUID.randomUUID());
            ClockAlarmReceiver.BatteryReminderItem updated = new ClockAlarmReceiver.BatteryReminderItem(
                    id, parsed, msg, ttsLanguage, selEnabled[0]
            );
            if (existingIndex >= 0 && existingIndex < batteryReminders.size()) {
                batteryReminders.set(existingIndex, updated);
            } else {
                batteryReminders.add(updated);
            }
            autoApplyAndSave();
        });
        b.setNegativeButton(s("Cancel", "បោះបង់"), null);
        b.show();
    }

    private void applyLanguageAndValues() {
        refreshTypographyForCurrentLanguage();

        String onWord = s("ON", "បើក");
        String offWord = s("OFF", "បិទ");

        appTitleText.setText(s(APP_BRAND_NAME, "នាឡិកាប្រាប់ម៉ោង និងថ្ងៃខែឆ្នាំ Kula"));
        openSettingsBtn.setText(s("Settings", "ការកំណត់"));
        backBtn.setText(s("Back", "ត្រឡប់ក្រោយ"));
        settingsTitleText.setText(s("Settings", "ការកំណត់"));
        speakNowBtn.setText(s("ANNOUNCE TIME", "ប្រាប់ម៉ោងឥឡូវនេះ"));
        speakDateBtn.setText(s("ANNOUNCE DATE", "ប្រាប់ថ្ងៃខែឆ្នាំ"));
        testChimeBtn.setText(s("Test Chime", "សាកល្បងសំឡេងជួង"));
        testBeatBtn.setText(s("Test Alarm", "សាកល្បងសំឡេងម៉ោងរោទ៍"));

        lblLanguage.setText(s("Language", "ភាសា"));
        setOptionButtonText(btnLanguage, isKm() ? "ខ្មែរ" : "English");

        lblFormat.setText(s("Time Format", "ទម្រង់ម៉ោង"));
        String fmtVal = "24h".equals(timeFormat)
                ? s("24 Hours", "២៤ ម៉ោង")
                : s("12 Hours (AM / PM)", "១២ ម៉ោង (AM / PM)");
        setOptionButtonText(btnFormat, fmtVal);

        lblSpeechStyle.setText(s("Speech Style", "ទម្រង់ប្រយោគអាន"));
        setOptionButtonText(btnSpeechStyle, getSpeechStyleLabel(speechStyle));

        lblInterval.setText(s("Announcement Interval", "រយៈពេលប្រាប់ម៉ោង"));
        setOptionButtonText(btnInterval, getIntervalLabel(intervalMinutes));

        lblVoice.setText(s("Voice", "សំឡេង"));
        setOptionButtonText(btnVoice, "Rose");

        lblVoiceEngine.setText(s("Voice Engine", "ប្រភេទម៉ាស៊ីនសំឡេង"));
        setOptionButtonText(btnVoiceEngine, getVoiceEngineLabel(voiceEngine));

        boolean showPhoneTts = TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine);
        phoneTtsBox.setVisibility(showPhoneTts ? View.VISIBLE : View.GONE);
        customRemindersBox.setVisibility(showPhoneTts ? View.VISIBLE : View.GONE);
        batteryRemindersBox.setVisibility(showPhoneTts ? View.VISIBLE : View.GONE);

        lblTtsLanguage.setText(s("TTS Language", "ភាសា TTS"));
        setOptionButtonText(btnTtsLanguage, getTtsLanguageLabel(ttsLanguage));
        btnOpenTtsSettings.setText(s("Open Phone TTS Settings", "បើកការកំណត់ TTS របស់ទូរសព្ទ"));

        lblCustomReminders.setText(s("Custom TTS Reminders", "ការរំលឹកផ្ទាល់ខ្លួន (Custom TTS Reminders)"));
        btnAddCustomReminder.setText(s("+ Add Custom Reminder", "+ បន្ថែម Reminder ផ្ទាល់ខ្លួន"));
        rebuildCustomRemindersUI();

        lblBatteryReminders.setText(s("Unlimited Battery Reminders", "ការជូនដំណឹងថ្មគ្មានកំណត់ (Battery Reminders)"));
        btnAddBatteryReminder.setText(s("+ Add Battery Alert", "+ បន្ថែម Battery Alert"));
        rebuildBatteryRemindersUI();

        lblVolumeStream.setText(s("Volume Type", "ប្រភេទកម្រិតសំឡេង"));
        setOptionButtonText(btnVolumeStream, getVolumeStreamLabel(volumeStream));

        lblVibrate.setText(s("Vibrate", "រំញ័រ"));
        setOptionButtonText(btnVibrate, vibrateEnabled ? onWord : offWord);

        lblDateMode.setText(s("Date Announcement Mode", "របៀបប្រាប់ថ្ងៃខែ"));
        setOptionButtonText(btnDateMode, getDateModeLabel(dateDisplayMode));

        lblCombineTimeDate.setText(s("Combine Time + Date", "ផ្សំម៉ោងជាមួយថ្ងៃខែឆ្នាំ"));
        setOptionButtonText(btnCombineTimeDate, combineTimeDate ? onWord : offWord);

        lblDateScheduleHour.setText(s("24-Hour Date Schedule Hour", "ម៉ោងកំណត់ប្រាប់ថ្ងៃខែ (២៤ ម៉ោង)"));
        setOptionButtonText(btnDateScheduleHour, formatHourOption(dateScheduleHour));

        lblDateScheduleMinute.setText(s("Date Schedule Minute", "នាទីកំណត់ប្រាប់ថ្ងៃខែ"));
        setOptionButtonText(btnDateScheduleMinute, formatMinuteOption(dateScheduleMinute));

        lblDateScheduleTimes.setText(s("Date Announcements Per Day", "ចំនួនដងប្រាប់ថ្ងៃខែក្នុងមួយថ្ងៃ"));
        setOptionButtonText(btnDateScheduleTimes, getDateScheduleTimesLabel(dateScheduleTimesPerDay));

        lblWindowMode.setText(s("Active Window", "ម៉ោងដំណើរការ"));
        String winVal = activeWindowEnabled
                ? s("Custom Range", "កំណត់ម៉ោងផ្ទាល់")
                : s("24 Hours", "២៤ ម៉ោង");
        setOptionButtonText(btnWindowMode, winVal);

        customHoursBox.setVisibility(activeWindowEnabled ? View.VISIBLE : View.GONE);
        lblStartHour.setText(s("Start Hour", "ម៉ោងចាប់ផ្តើម"));
        setOptionButtonText(btnStartHour, formatHourOption(startHour));
        lblEndHour.setText(s("End Hour", "ម៉ោងបញ្ចប់"));
        setOptionButtonText(btnEndHour, formatHourOption(endHour));

        lblPreChime.setText(s("Pre-Chime", "សំឡេងជួងមុនប្រាប់ម៉ោង"));
        setOptionButtonText(btnPreChime, chimeEnabled ? onWord : offWord);

        lblChimeSound.setText(s("Chime Sound", "សំឡេងជួង"));
        setOptionButtonText(btnChimeSound, getChimeLabel(chimeSound));

        lblAlarmSound.setText(s("Alarm Sound", "សំឡេងម៉ោងរោទ៍"));
        setOptionButtonText(btnAlarmSound, getAlarmSoundLabel(alarmSound));

        lblAlarmTime.setText(s("Alarm Time", "ម៉ោងរោទ៍"));
        setOptionButtonText(btnAlarmTime, alarmTime);

        lblAlarmStatus.setText(s("Alarm", "ម៉ោងរោទ៍"));
        setOptionButtonText(btnAlarmStatus, alarmEnabled ? onWord : offWord);

        lblTelegram.setText(s("Contact (Telegram)", "ទំនាក់ទំនង Telegram"));
        String tgVal = s("Open Telegram (@Kulaorgan)", "បើក Telegram (@Kulaorgan)");
        btnTelegram.setText(tgVal);
        btnTelegram.setContentDescription(tgVal);

        setAboutText();
        updateStatusText();
    }

    private void bindListeners() {
        openSettingsBtn.setOnClickListener(v -> openSettingsView());

        backBtn.setOnClickListener(v -> closeSettingsView());

        btnTelegram.setOnClickListener(v -> openTelegramLink());

        btnLanguage.setOnClickListener(v -> {
            String[] opts = new String[]{"English", "ខ្មែរ"};
            showDialogList(lblLanguage.getText().toString(), opts, isKm() ? 1 : 0, idx -> {
                language = (idx == 1) ? "km" : "en";
                autoApplyAndSave();
            });
        });

        btnFormat.setOnClickListener(v -> {
            String[] opts = new String[]{
                    s("12 Hours (AM / PM)", "១២ ម៉ោង (AM / PM)"),
                    s("24 Hours", "២៤ ម៉ោង")
            };
            showDialogList(lblFormat.getText().toString(), opts, "24h".equals(timeFormat) ? 1 : 0, idx -> {
                timeFormat = (idx == 1) ? "24h" : "12h";
                autoApplyAndSave();
            });
        });

        btnSpeechStyle.setOnClickListener(v -> {
            String[] opts = new String[]{"The time is", "It is"};
            int cur = TimeAudioPlayer.STYLE_IT_IS.equals(speechStyle) ? 1 : 0;

            showDialogList(lblSpeechStyle.getText().toString(), opts, cur, idx -> {
                speechStyle = (idx == 1) ? TimeAudioPlayer.STYLE_IT_IS : TimeAudioPlayer.STYLE_THE_TIME_IS;
                autoApplyAndSave();
            });
        });

        btnInterval.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getIntervalLabel(15),
                    getIntervalLabel(30),
                    getIntervalLabel(45),
                    getIntervalLabel(60),
                    getIntervalLabel(0)
            };
            int cur = 3;
            if (intervalMinutes == 15) cur = 0;
            else if (intervalMinutes == 30) cur = 1;
            else if (intervalMinutes == 45) cur = 2;
            else if (intervalMinutes == 60) cur = 3;
            else if (intervalMinutes == 0) cur = 4;

            showDialogList(lblInterval.getText().toString(), opts, cur, idx -> {
                if (idx == 0) intervalMinutes = 15;
                else if (idx == 1) intervalMinutes = 30;
                else if (idx == 2) intervalMinutes = 45;
                else if (idx == 3) intervalMinutes = 60;
                else intervalMinutes = 0;
                autoApplyAndSave();
            });
        });

        btnVoice.setOnClickListener(v -> showDialogList(
                lblVoice.getText().toString(),
                new String[]{"Rose"},
                0,
                idx -> autoApplyAndSave()
        ));

        btnVoiceEngine.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getVoiceEngineLabel(TimeAudioPlayer.ENGINE_TIME_VOICE),
                    getVoiceEngineLabel(TimeAudioPlayer.ENGINE_PHONE_TTS)
            };
            int cur = TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine) ? 1 : 0;
            showDialogList(lblVoiceEngine.getText().toString(), opts, cur, idx -> {
                voiceEngine = (idx == 1) ? TimeAudioPlayer.ENGINE_PHONE_TTS : TimeAudioPlayer.ENGINE_TIME_VOICE;
                autoApplyAndSave();
            });
        });

        btnTtsLanguage.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getTtsLanguageLabel(TimeAudioPlayer.TTS_LANG_AUTO),
                    getTtsLanguageLabel(TimeAudioPlayer.TTS_LANG_KM),
                    getTtsLanguageLabel(TimeAudioPlayer.TTS_LANG_EN)
            };
            int cur = 0;
            if (TimeAudioPlayer.TTS_LANG_KM.equals(ttsLanguage)) cur = 1;
            else if (TimeAudioPlayer.TTS_LANG_EN.equals(ttsLanguage)) cur = 2;

            showDialogList(lblTtsLanguage.getText().toString(), opts, cur, idx -> {
                if (idx == 1) ttsLanguage = TimeAudioPlayer.TTS_LANG_KM;
                else if (idx == 2) ttsLanguage = TimeAudioPlayer.TTS_LANG_EN;
                else ttsLanguage = TimeAudioPlayer.TTS_LANG_AUTO;
                autoApplyAndSave();
            });
        });

        btnOpenTtsSettings.setOnClickListener(v -> openSystemTtsSettings());

        btnAddCustomReminder.setOnClickListener(v -> showEditCustomReminderDialog(-1, null));

        btnAddBatteryReminder.setOnClickListener(v -> showEditBatteryReminderDialog(-1, null));

        btnVolumeStream.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getVolumeStreamLabel(TimeAudioPlayer.VOLUME_ALARM),
                    getVolumeStreamLabel(TimeAudioPlayer.VOLUME_SYSTEM),
                    getVolumeStreamLabel(TimeAudioPlayer.VOLUME_MEDIA)
            };
            String norm = TimeAudioPlayer.normalizeVolumeStream(volumeStream);
            int cur = 2;
            if (TimeAudioPlayer.VOLUME_ALARM.equals(norm)) cur = 0;
            else if (TimeAudioPlayer.VOLUME_SYSTEM.equals(norm)) cur = 1;

            showDialogList(lblVolumeStream.getText().toString(), opts, cur, idx -> {
                if (idx == 0) volumeStream = TimeAudioPlayer.VOLUME_ALARM;
                else if (idx == 1) volumeStream = TimeAudioPlayer.VOLUME_SYSTEM;
                else volumeStream = TimeAudioPlayer.VOLUME_MEDIA;
                autoApplyAndSave();
            });
        });

        btnVibrate.setOnClickListener(v -> {
            String[] opts = new String[]{s("ON", "បើក"), s("OFF", "បិទ")};
            showDialogList(lblVibrate.getText().toString(), opts, vibrateEnabled ? 0 : 1, idx -> {
                vibrateEnabled = (idx == 0);
                autoApplyAndSave();
            });
        });

        btnDateMode.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getDateModeLabel(TimeAudioPlayer.DATE_MODE_FULL),
                    getDateModeLabel(TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH),
                    getDateModeLabel(TimeAudioPlayer.DATE_MODE_DAY_DATE)
            };
            int cur = 0;
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) cur = 1;
            else if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE) cur = 2;

            showDialogList(lblDateMode.getText().toString(), opts, cur, idx -> {
                if (idx == 1) dateDisplayMode = TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH;
                else if (idx == 2) dateDisplayMode = TimeAudioPlayer.DATE_MODE_DAY_DATE;
                else dateDisplayMode = TimeAudioPlayer.DATE_MODE_FULL;
                dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);
                autoApplyAndSave();
            });
        });

        btnCombineTimeDate.setOnClickListener(v -> {
            String[] opts = new String[]{s("OFF", "បិទ"), s("ON", "បើក")};
            showDialogList(lblCombineTimeDate.getText().toString(), opts, combineTimeDate ? 1 : 0, idx -> {
                combineTimeDate = (idx == 1);
                autoApplyAndSave();
            });
        });

        btnDateScheduleHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) {
                opts[h] = formatHourOption(h);
            }
            showDialogList(lblDateScheduleHour.getText().toString(), opts, dateScheduleHour, idx -> {
                dateScheduleHour = idx;
                autoApplyAndSave();
            });
        });

        btnDateScheduleMinute.setOnClickListener(v -> {
            String[] opts = new String[12];
            for (int m = 0; m < 12; m++) {
                opts[m] = formatMinuteOption(m * 5);
            }
            showDialogList(lblDateScheduleMinute.getText().toString(), opts, dateScheduleMinute / 5, idx -> {
                dateScheduleMinute = idx * 5;
                autoApplyAndSave();
            });
        });

        btnDateScheduleTimes.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getDateScheduleTimesLabel(0),
                    getDateScheduleTimesLabel(1),
                    getDateScheduleTimesLabel(2),
                    getDateScheduleTimesLabel(3),
                    getDateScheduleTimesLabel(4)
            };
            int cur = Math.max(0, Math.min(4, dateScheduleTimesPerDay));
            showDialogList(lblDateScheduleTimes.getText().toString(), opts, cur, idx -> {
                dateScheduleTimesPerDay = idx;
                autoApplyAndSave();
            });
        });

        btnWindowMode.setOnClickListener(v -> {
            String[] opts = new String[]{
                    s("24 Hours", "២៤ ម៉ោង"),
                    s("Custom Range", "កំណត់ម៉ោងផ្ទាល់")
            };
            showDialogList(lblWindowMode.getText().toString(), opts, activeWindowEnabled ? 1 : 0, idx -> {
                activeWindowEnabled = (idx == 1);
                autoApplyAndSave();
            });
        });

        btnStartHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h);
            showDialogList(lblStartHour.getText().toString(), opts, startHour, idx -> {
                startHour = idx;
                autoApplyAndSave();
            });
        });

        btnEndHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h);
            showDialogList(lblEndHour.getText().toString(), opts, endHour, idx -> {
                endHour = idx;
                autoApplyAndSave();
            });
        });

        btnPreChime.setOnClickListener(v -> {
            String[] opts = new String[]{s("ON", "បើក"), s("OFF", "បិទ")};
            showDialogList(lblPreChime.getText().toString(), opts, chimeEnabled ? 0 : 1, idx -> {
                chimeEnabled = (idx == 0);
                autoApplyAndSave();
            });
        });

        btnChimeSound.setOnClickListener(v -> {
            String[] opts = new String[]{
                    s("Chime 1", "ជួង ១"),
                    s("Chime 2", "ជួង ២"),
                    s("Chime 3", "ជួង ៣")
            };
            String norm = normalizeChimeSoundFile(chimeSound);
            int cur = 0;
            if ("chime2.mp3".equals(norm)) cur = 1;
            else if ("chime3.mp3".equals(norm)) cur = 2;

            showDialogList(lblChimeSound.getText().toString(), opts, cur, idx -> {
                chimeSound = (idx == 1) ? "chime2.mp3" : (idx == 2 ? "chime3.mp3" : "chime1.mp3");
                autoApplyAndSave();
            });
        });

        btnAlarmSound.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getAlarmSoundLabel(TimeAudioPlayer.ALARM_ROOSTER),
                    getAlarmSoundLabel(TimeAudioPlayer.ALARM_BEEP)
            };
            int cur = TimeAudioPlayer.ALARM_BEEP.equals(alarmSound) ? 1 : 0;
            showDialogList(lblAlarmSound.getText().toString(), opts, cur, idx -> {
                alarmSound = (idx == 1) ? TimeAudioPlayer.ALARM_BEEP : TimeAudioPlayer.ALARM_ROOSTER;
                autoApplyAndSave();
            });
        });

        btnAlarmTime.setOnClickListener(v -> {
            String[] opts = new String[288];
            int cur = 84;
            int k = 0;
            for (int h = 0; h < 24; h++) {
                for (int m = 0; m < 60; m += 5) {
                    String val = String.format(Locale.US, "%02d:%02d", h, m);
                    int h12 = (h % 12 == 0) ? 12 : (h % 12);
                    String suf = (h >= 12) ? "PM" : "AM";
                    opts[k] = String.format(Locale.US, "%d:%02d %s (%s)", h12, m, suf, val);
                    if (val.equals(alarmTime)) cur = k;
                    k++;
                }
            }
            showDialogList(lblAlarmTime.getText().toString(), opts, cur, idx -> {
                int ah = idx / 12;
                int am = (idx % 12) * 5;
                alarmTime = String.format(Locale.US, "%02d:%02d", ah, am);
                autoApplyAndSave();
            });
        });

        btnAlarmStatus.setOnClickListener(v -> {
            String[] opts = new String[]{s("OFF", "បិទ"), s("ON", "បើក")};
            showDialogList(lblAlarmStatus.getText().toString(), opts, alarmEnabled ? 1 : 0, idx -> {
                alarmEnabled = (idx == 1);
                autoApplyAndSave();
            });
        });

        speakNowBtn.setOnClickListener(v -> announceCurrentTime(chimeEnabled));

        speakDateBtn.setOnClickListener(v -> announceCurrentDate());

        testChimeBtn.setOnClickListener(v -> {
            stopPlayback();
            if (timeAudioPlayer != null) {
                chimeSound = normalizeChimeSoundFile(chimeSound);
                int chimeNum = extractChimeNumber(chimeSound);
                updateStatusText();
                timeAudioPlayer.playChime(this, chimeNum, () ->
                        runOnUiThread(this::updateStatusText)
                );
            }
        });

        testBeatBtn.setOnClickListener(v -> {
            stopPlayback();
            if (timeAudioPlayer != null) {
                String selectedAlarm = (alarmSound == null || alarmSound.trim().isEmpty())
                        ? TimeAudioPlayer.ALARM_ROOSTER
                        : alarmSound;
                updateStatusText();
                timeAudioPlayer.testAlarmSound(this, selectedAlarm, () ->
                        runOnUiThread(this::updateStatusText)
                );
            }
        });
    }

    private int extractChimeNumber(String soundFile) {
        String norm = normalizeChimeSoundFile(soundFile);
        if ("chime2.mp3".equals(norm)) return 2;
        if ("chime3.mp3".equals(norm)) return 3;
        return 1;
    }

    private void updateClockUI() {
        Calendar now = Calendar.getInstance();
        int rawH = now.get(Calendar.HOUR_OF_DAY);
        int m = now.get(Calendar.MINUTE);
        int s = now.get(Calendar.SECOND);

        if ("12h".equals(timeFormat)) {
            String ampm = (rawH >= 12) ? "PM" : "AM";
            int h12 = (rawH % 12 == 0) ? 12 : (rawH % 12);
            timeDisplayText.setText(String.format(Locale.US, "%02d:%02d:%02d", h12, m, s));
            ampmDisplayText.setText(ampm);
        } else {
            timeDisplayText.setText(String.format(Locale.US, "%02d:%02d:%02d", rawH, m, s));
            ampmDisplayText.setText("24H");
        }

        if (dateDisplayText != null) {
            String formattedDate = formatCurrentDateForScreen(now);
            dateDisplayText.setText(formattedDate);
            dateDisplayText.setContentDescription(formattedDate);
        }
    }

    private void updateStatusText() {
        if (statusDisplayText == null) return;
        statusDisplayText.setTextColor(Color.parseColor("#7DD3FC"));

        String base = (intervalMinutes == 0)
                ? s("Every: OFF", "ប្រាប់ម៉ោង: បិទ")
                : (isKm()
                ? ("ប្រាប់ម៉ោងរាល់ " + intervalMinutes + " នាទី")
                : ("Every: " + intervalMinutes + " min"));

        if (activeWindowEnabled) {
            base = String.format(Locale.US, "%s (%02d:00-%02d:00)", base, startHour, endHour);
        }

        if (alarmEnabled) {
            String alarmPart = s(
                    "Alarm ON: " + alarmTime + " (" + getAlarmSoundLabel(alarmSound) + ")",
                    "ម៉ោងរោទ៍បើក: " + alarmTime + " (" + getAlarmSoundLabel(alarmSound) + ")"
            );
            statusDisplayText.setText(alarmPart + " | " + base);
        } else {
            statusDisplayText.setText(base);
        }
    }

    private void announceCurrentTime(boolean withChime) {
        stopPlayback();
        if (timeAudioPlayer == null) return;
        chimeSound = normalizeChimeSoundFile(chimeSound);

        boolean is24Hour = "24h".equals(timeFormat);
        boolean includeIntro = true;
        int chimeNum = (withChime && chimeEnabled) ? extractChimeNumber(chimeSound) : 0;

        statusDisplayText.setTextColor(Color.parseColor("#7DD3FC"));
        statusDisplayText.setText(s("Speaking...", "កំពុងប្រាប់ម៉ោង..."));
        if (chimeNum > 0) {
            timeAudioPlayer.playChimeAndSpeakTime(this, chimeNum, is24Hour, includeIntro, speechStyle, false, () ->
                    runOnUiThread(this::updateStatusText)
            );
        } else {
            timeAudioPlayer.speakCurrentTime(this, is24Hour, includeIntro, speechStyle, () ->
                    runOnUiThread(this::updateStatusText)
            );
        }
    }

    private void announceCurrentDate() {
        stopPlayback();
        if (timeAudioPlayer == null) return;

        statusDisplayText.setTextColor(Color.parseColor("#7DD3FC"));
        statusDisplayText.setText(s("Speaking date...", "កំពុងប្រាប់ថ្ងៃខែឆ្នាំ..."));
        timeAudioPlayer.speakCurrentDateWithMode(this, dateDisplayMode, () ->
                runOnUiThread(this::updateStatusText)
        );
    }

    private void stopPlayback() {
        if (timeAudioPlayer != null) {
            timeAudioPlayer.stop();
        }
    }

    private void schedulePeriodicAlarm() {
        try {
            if (intervalMinutes > 0) {
                ClockAlarmReceiver.scheduleNextAlarm(this, intervalMinutes);
            } else {
                ClockAlarmReceiver.cancelAlarm(this);
            }
        } catch (Throwable ignored) {
        }
    }

    private void scheduleCustomAlarm() {
        try {
            if (alarmEnabled && alarmTime != null && alarmTime.contains(":")) {
                String[] parts = alarmTime.split(":");
                int hour = Integer.parseInt(parts[0].trim());
                int minute = Integer.parseInt(parts[1].trim());
                ClockAlarmReceiver.scheduleCustomAlarm(this, hour, minute);
            } else {
                ClockAlarmReceiver.cancelCustomAlarm(this);
            }
        } catch (Throwable ignored) {
        }
    }

    private void scheduleDateAnnouncementAlarm() {
        try {
            if (dateScheduleTimesPerDay > 0) {
                ClockAlarmReceiver.scheduleNextDateAnnouncement(this, dateScheduleHour, dateScheduleMinute, dateScheduleTimesPerDay);
            } else {
                ClockAlarmReceiver.cancelDateAnnouncement(this);
            }
        } catch (Throwable ignored) {
        }
    }

    private void scheduleCustomRemindersAlarm() {
        try {
            ClockAlarmReceiver.scheduleNextCustomTtsReminder(this);
        } catch (Throwable ignored) {
        }
    }
}
```[span_7](start_span)[span_7](end_span)

---

### 4. `AndroidManifest.xml` (ពេញលេញ)

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.app.talkingclock">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.USE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/AppTheme">

        <activity
            android:name="com.app.talkingclock.MainActivity"
            android:configChanges="orientation|keyboardHidden|keyboard|screenSize|locale|smallestScreenSize|screenLayout|uiMode"
            android:exported="true"
            android:label="@string/title_activity_main"
            android:launchMode="singleTask"
            android:theme="@style/AppTheme.NoActionBarLaunch">

            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>

        </activity>

        <receiver
            android:name="com.app.talkingclock.ClockAlarmReceiver"
            android:enabled="true"
            android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
                <action android:name="android.intent.action.SCREEN_ON" />
                <action android:name="android.intent.action.USER_PRESENT" />
                <action android:name="android.intent.action.BATTERY_CHANGED" />
                <action android:name="com.app.talkingclock.ACTION_PERIODIC_SPEAK" />
                <action android:name="com.app.talkingclock.ACTION_CUSTOM_ALARM" />
                <action android:name="com.app.talkingclock.ACTION_SCHEDULED_DATE" />
                <action android:name="com.app.talkingclock.ACTION_CUSTOM_TTS_REMINDER" />
            </intent-filter>
        </receiver>

        <service
            android:name=".TalkingClockForegroundService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="mediaPlayback" />

        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/file_paths" />
        </provider>

    </application>

</manifest>
```[span_8](start_span)[span_8](end_span)

---

### 5. `build-apk.yml` (ពេញលេញ)

```yaml
name: Build Android APK

on:
  workflow_dispatch:
  push:
    branches:
      - main

jobs:
  build-apk:
    runs-on: ubuntu-24.04

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up Node.js
        uses: actions/setup-node@v4
        with:
          node-version: "20"

      - name: Set up Java (JDK 21)
        uses: actions/setup-java@v4
        with:
          distribution: "temurin"
          java-version: "21"

      - name: Set up Android SDK and build tools
        run: |
          export ANDROID_HOME=/usr/local/lib/android/sdk
          export ANDROID_SDK_ROOT=/usr/local/lib/android/sdk
          export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
          yes | sdkmanager --licenses >/dev/null || true
          sdkmanager --install "platform-tools" "platforms;android-34" "build-tools;34.0.0" "ndk;26.3.11579264" "cmake;3.22.1"

      - name: Install dependencies
        run: npm install

      - name: Sync Capacitor Android and preserve custom files
        run: |
          rm -rf /tmp/talkingclock_keep
          mkdir -p /tmp/talkingclock_keep/java/com/app/talkingclock
          mkdir -p /tmp/talkingclock_keep/assets

          for f in TimeAudioPlayer.java TalkingClockForegroundService.java ClockAlarmReceiver.java MainActivity.java; do
            if [ -f "android/app/src/main/java/com/app/talkingclock/$f" ]; then
              cp "android/app/src/main/java/com/app/talkingclock/$f" /tmp/talkingclock_keep/java/com/app/talkingclock/
            fi
          done

          if [ -f "android/app/src/main/AndroidManifest.xml" ]; then
            cp "android/app/src/main/AndroidManifest.xml" /tmp/talkingclock_keep/AndroidManifest.xml
          fi

          if [ -d "android/app/src/main/assets/audio" ]; then
            cp -r "android/app/src/main/assets/audio" /tmp/talkingclock_keep/assets/
          fi

          rm -rf android
          npx cap add android
          npx cap sync android

          mkdir -p "android/app/src/main/java/com/app/talkingclock"
          cp -f /tmp/talkingclock_keep/java/com/app/talkingclock/*.java "android/app/src/main/java/com/app/talkingclock/" 2>/dev/null || true

          if [ ! -f "android/app/src/main/java/com/app/talkingclock/TalkingClockForegroundService.java" ]; then
            cat << 'EOF' > "android/app/src/main/java/com/app/talkingclock/TalkingClockForegroundService.java"
          package com.app.talkingclock;

          import android.app.Notification;
          import android.app.NotificationChannel;
          import android.app.NotificationManager;
          import android.app.Service;
          import android.content.Context;
          import android.content.Intent;
          import android.os.Build;
          import android.os.IBinder;

          public class TalkingClockForegroundService extends Service {
              public static final String CHANNEL_ID = "talking_clock_channel";
              public static final int NOTIFICATION_ID = 1001;

              public static void startOrUpdate(Context context) {
                  if (context == null) return;
                  Intent intent = new Intent(context, TalkingClockForegroundService.class);
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                      context.startForegroundService(intent);
                  } else {
                      context.startService(intent);
                  }
              }

              public static void stopService(Context context) {
                  if (context == null) return;
                  Intent intent = new Intent(context, TalkingClockForegroundService.class);
                  context.stopService(intent);
              }

              @Override
              public void onCreate() {
                  super.onCreate();
                  createNotificationChannel();
                  Notification notification = buildNotification();
                  startForeground(NOTIFICATION_ID, notification);
              }

              @Override
              public int onStartCommand(Intent intent, int flags, int startId) {
                  createNotificationChannel();
                  startForeground(NOTIFICATION_ID, buildNotification());
                  return START_STICKY;
              }

              private void createNotificationChannel() {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                      NotificationManager manager = getSystemService(NotificationManager.class);
                      if (manager != null) {
                          NotificationChannel channel = new NotificationChannel(
                                  CHANNEL_ID,
                                  "Talking Clock Service",
                                  NotificationManager.IMPORTANCE_LOW
                          );
                          manager.createNotificationChannel(channel);
                      }
                  }
              }

              private Notification buildNotification() {
                  Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                          ? new Notification.Builder(this, CHANNEL_ID)
                          : new Notification.Builder(this);
                  return builder
                          .setContentTitle("Talking Clock Date Reminder by Kula")
                          .setContentText("Running in background")
                          .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                          .build();
              }

              @Override
              public IBinder onBind(Intent intent) {
                  return null;
              }
          }
          EOF
          fi

          if [ -f "/tmp/talkingclock_keep/AndroidManifest.xml" ]; then
            cp -f "/tmp/talkingclock_keep/AndroidManifest.xml" "android/app/src/main/AndroidManifest.xml"
          fi

          if [ -d "/tmp/talkingclock_keep/assets/audio" ]; then
            mkdir -p "android/app/src/main/assets"
            cp -r "/tmp/talkingclock_keep/assets/audio" "android/app/src/main/assets/"
          fi

      - name: Run Android alarm setup script
        run: node scripts/setup-android-alarm.js

      - name: Configure English launcher app names and manifest label
        run: |
          mkdir -p android/app/src/main/res/values
          mkdir -p android/app/src/main/res/values-km

          cat << 'EOF' > android/app/src/main/res/values/strings.xml
          <?xml version="1.0" encoding="utf-8"?>
          <resources>
              <string name="app_name">Talking Clock Date Reminder by Kula</string>
              <string name="title_activity_main">Talking Clock Date Reminder by Kula</string>
              <string name="package_name">com.app.talkingclock</string>
              <string name="custom_url_scheme">com.app.talkingclock</string>
          </resources>
          EOF

          cat << 'EOF' > android/app/src/main/res/values-km/strings.xml
          <?xml version="1.0" encoding="utf-8"?>
          <resources>
              <string name="app_name">Talking Clock Date Reminder by Kula</string>
              <string name="title_activity_main">Talking Clock Date Reminder by Kula</string>
          </resources>
          EOF

          MANIFEST="android/app/src/main/AndroidManifest.xml"
          if [ -f "$MANIFEST" ]; then
            node -e '
              const fs = require("fs");
              const p = "android/app/src/main/AndroidManifest.xml";
              let xml = fs.readFileSync(p, "utf8");

              if (/android:label="[^"]*"/.test(xml)) {
                xml = xml.replace(/android:label="[^"]*"/g, `android:label="@string/app_name"`);
              } else {
                xml = xml.replace(/<application\b/, `<application android:label="@string/app_name"`);
              }

              const hasLauncher = xml.includes("android.intent.category.LAUNCHER");
              if (!hasLauncher && xml.includes("android.intent.action.MAIN")) {
                xml = xml.replace(
                  /<action\s+android:name="android\.intent\.action\.MAIN"\s*\/>/,
                  `<action android:name="android.intent.action.MAIN" />\n                <category android:name="android.intent.category.LAUNCHER" />`
                );
              } else if (!hasLauncher && xml.includes("<activity")) {
                xml = xml.replace(
                  /(<activity\b[^>]*android:name="[^"]*MainActivity"[^>]*>)/,
                  `$1\n            <intent-filter>\n                <action android:name="android.intent.action.MAIN" />\n                <category android:name="android.intent.category.LAUNCHER" />\n            </intent-filter>`
                );
              }

              if (!xml.includes("TalkingClockForegroundService")) {
                xml = xml.replace(
                  /<\/application>/,
                  `        <service\n            android:name=".TalkingClockForegroundService"\n            android:enabled="true"\n            android:exported="false"\n            android:foregroundServiceType="mediaPlayback" />\n    </application>`
                );
              }

              fs.writeFileSync(p, xml, "utf8");
              console.log("Updated AndroidManifest.xml successfully.");
            '
          fi

      - name: Set versionCode and versionName
        id: version
        run: |
          python3 - <<'PY'
          import re
          from pathlib import Path

          gradle_path = Path("android/app/build.gradle")
          content = gradle_path.read_text(encoding="utf-8")

          target_code = 110
          target_name = "1.10"

          if re.search(r"\bversionCode\s+\d+", content):
              content = re.sub(r"(\bversionCode\s+)\d+", rf"\g<1>{target_code}", content, count=1)
          else:
              content = re.sub(r"(defaultConfig\s*\{)", rf"\1\n        versionCode {target_code}", content, count=1)

          if re.search(r'\bversionName\s+"[^"]+"', content):
              content = re.sub(r'(\bversionName\s+")[^"]+(")', rf"\g<1>{target_name}\g<2>", content, count=1)
          else:
              content = re.sub(r"(defaultConfig\s*\{)", rf'\1\n        versionName "{target_name}"', content, count=1)

          gradle_path.write_text(content, encoding="utf-8")

          with open("/tmp/apk_version.env", "w", encoding="utf-8") as env_file:
              env_file.write(f"VERSION_CODE={target_code}\nVERSION_NAME={target_name}\n")

          print(f"Configured versionCode={target_code}, versionName={target_name}")
          PY

      - name: Decode release keystore and configure signing
        env:
          KEYSTORE_BASE64: ${{ secrets.KEYSTORE_BASE64 }}
          KEYSTORE_PASSWORD: ${{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: |
          mkdir -p android/app/signing
          printf '%s' "$KEYSTORE_BASE64" | tr -d '\r\n ' | base64 --decode > android/app/signing/release-key.jks
          test -s android/app/signing/release-key.jks

          python3 - <<'PY'
          import os
          import re
          from pathlib import Path

          gradle_path = Path("android/app/build.gradle")
          content = gradle_path.read_text(encoding="utf-8")

          def esc(val: str) -> str:
              return val.replace("\\", "\\\\").replace("'", "\\'")

          store_pass = esc(os.environ["KEYSTORE_PASSWORD"])
          key_alias = esc(os.environ["KEY_ALIAS"])
          key_pass = esc(os.environ["KEY_PASSWORD"])

          signing_config_block = f"""signingConfigs {{
                  release {{
                      storeFile file('signing/release-key.jks')
                      storePassword '{store_pass}'
                      keyAlias '{key_alias}'
                      keyPassword '{key_pass}'
                  }}
              }}"""

          if "signingConfigs {" not in content:
              content = re.sub(
                  r"(android\s*\{\s*)",
                  r"\1\n    " + signing_config_block + "\n",
                  content,
                  count=1
              )

          if re.search(r"buildTypes\s*\{[\s\S]*?release\s*\{", content):
              content = re.sub(
                  r"(buildTypes\s*\{[\s\S]*?release\s*\{)",
                  r"\1\n            signingConfig signingConfigs.release",
                  content,
                  count=1
              )
          else:
              content = content + f"""
          android {{
              buildTypes {{
                  release {{
                      signingConfig signingConfigs.release
                  }}
              }}
          }}
          """

          gradle_path.write_text(content, encoding="utf-8")
          PY

      - name: Build Release APK
        run: |
          export ANDROID_HOME=/usr/local/lib/android/sdk
          export ANDROID_SDK_ROOT=/usr/local/lib/android/sdk
          cd android
          chmod +x ./gradlew
          ./gradlew assembleRelease --stacktrace

      - name: Rename Release APK with creator, version, and release
        run: |
          set -a
          source /tmp/apk_version.env
          set +a

          APK_DIR="android/app/build/outputs/apk/release"
          for apk in "$APK_DIR"/*.apk; do
            [ -f "$apk" ] || continue
            mv "$apk" "$APK_DIR/TalkingClockDateReminderByKula_version${VERSION_NAME}_release.apk"
          done

      - name: Upload Release APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: TalkingClockDateReminderByKula_Release
          path: android/app/build/outputs/apk/release/TalkingClockDateReminderByKula_version*_release.apk
          if-no-files-found: error
```[span_9](start_span)[span_9](end_span)

---

តើកូដទាំង ៥ ហ្វាល់នេះ ត្រូវនឹងអ្វីដែលអ្នកត្រូវការហើយឬនៅ ហើយតើអ្នកចង់ពិនិត្យ ឬកែសម្រួលត្រង់ចំណុចណាបន្ថែមទៀត?
