package com.kula.talkingclock;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.io.IOException;
import java.io.File;
import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public class TimeAudioPlayer {
    private static final String TAG = "TimeAudioPlayer";
    private static final Map<TimeAudioPlayer, Boolean> PLAYER_INSTANCES =
            Collections.synchronizedMap(new WeakHashMap<>());
    public static final String PREFS_NAME = "TalkingClockPrefs";
    public static final String KEY_VOLUME_STREAM = "volumeStream";
    public static final String KEY_VIBRATE_ENABLED = "vibrateEnabled";
    public static final String KEY_DATE_FULL_MODE = "dateFullMode";
    public static final String KEY_COMBINE_TIME_DATE = "combineTimeDate";

    public static final String KEY_VOICE_ENGINE = "voiceEngine";
    public static final String KEY_TTS_ENGINE = "ttsEnginePackage";
    public static final String KEY_TTS_LANGUAGE = "ttsLanguage";
    public static final String KEY_TTS_SPEECH_RATE = "ttsSpeechRate";
    public static final String KEY_DATE_DISPLAY_MODE = "dateDisplayMode";
    public static final String KEY_VOICE_PROFILE = "voiceProfile";

    public static final String ENGINE_TIME_VOICE = "time_voice";
    public static final String ENGINE_PHONE_TTS = "phone_tts";

    public static final String TTS_LANG_AUTO = "auto";
    public static final String TTS_LANG_KM = "km";
    public static final String TTS_LANG_EN = "en";

    public static final float DEFAULT_SPEECH_RATE = 1.0f;
    public static final float MIN_SPEECH_RATE = 0.25f;
    public static final float MAX_SPEECH_RATE = 2.5f;

    public static final int DATE_MODE_FULL = 0;
    public static final int DATE_MODE_DAY_DATE_MONTH = 1;
    public static final int DATE_MODE_DAY_DATE = 2;

    public static final String VOLUME_ALARM = "alarm";
    public static final String VOLUME_MEDIA = "media";

    public static final String ALARM_ROOSTER = "rooster";
    public static final String ALARM_BEEP = "beep";

    public static final String STYLE_THE_TIME_IS = "the_time_is";
    public static final String STYLE_IT_IS = "it_is";
    public static final String STYLE_IT_IS_NOW = "it_is_now";
    public static final String STYLE_ITS = "its";

    private static final String CHIME_FOLDER = "audio/chimes";
    private static final String ALARM_FOLDER = "audio/alarm";
    private String voiceFolder = "audio/voices/rose";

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
    private static final long DATE_MONTH_TO_YEAR_GAP_MS = 0L;
    private static final long VIBRATE_DURATION_ALARM_MS = 900L;
    private static final long VIBRATE_DURATION_DEFAULT_MS = VIBRATE_DURATION_ALARM_MS;
    // Keep haptics immediate. Optimize audio startup rather than delaying vibration.
    private static final long TTS_INIT_TIMEOUT_MS = 8000L;
    private static final long TTS_SPEAK_TIMEOUT_MS = 25000L;
    private static final int VIBRATE_STRONG_AMPLITUDE = 255;

    public static class InstalledTtsEngineInfo {
        public final String packageName;
        public final String label;

        public InstalledTtsEngineInfo(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
        }
    }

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
    private final List<File> composedVoiceFiles = Collections.synchronizedList(new ArrayList<>());
    private MediaPlayer playerA;
    private MediaPlayer playerB;
    private TextToSpeech ttsEngine;
    private String activeTtsEnginePackage;
    private boolean ttsEngineReady = false;
    private TextToSpeech probeTtsEngine;
    private volatile OnDiagnosticListener diagnosticListener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int playbackToken = 0;
    private volatile String diagnosticSource = "UNSPECIFIED";
    private final String diagnosticSessionId = UUID.randomUUID().toString();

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
        PLAYER_INSTANCES.put(this, Boolean.TRUE);
    }

    public TimeAudioPlayer(Context context) {
        if (context != null) {
            this.context = context.getApplicationContext();
            this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
            this.voiceFolder = resolveVoiceFolder(this.context);
            PLAYER_INSTANCES.put(this, Boolean.TRUE);
        }
    }

    private static void stopOtherPlayers(TimeAudioPlayer current) {
        ArrayList<TimeAudioPlayer> others;
        synchronized (PLAYER_INSTANCES) {
            others = new ArrayList<>(PLAYER_INSTANCES.keySet());
        }
        for (TimeAudioPlayer other : others) {
            if (other != null && other != current) {
                other.stop();
            }
        }
    }

    /**
     * Start a replacement time/date announcement with no audio left running
     * in this player or any other player instance.
     */
    private static void stopAllPlayersForAnnouncement(TimeAudioPlayer current) {
        ArrayList<TimeAudioPlayer> players;
        synchronized (PLAYER_INSTANCES) {
            players = new ArrayList<>(PLAYER_INSTANCES.keySet());
        }
        for (TimeAudioPlayer player : players) {
            if (player != null) {
                player.stop();
            }
        }
    }

    public void setDiagnosticListener(OnDiagnosticListener listener) {
        diagnosticListener = listener;
    }

    public void setDiagnosticContext(String source) {
        diagnosticSource = (source == null || source.trim().isEmpty()) ? "UNSPECIFIED" : source.trim();
    }

    private void recordPlaybackEvent(String message) {
        Context app = context;
        if (app != null && message != null) {
            ClockAlarmReceiver.addDiagnostic(app, "AUDIO | source=" + diagnosticSource
                    + " | session=" + diagnosticSessionId + " | " + message);
        }
    }

    private String describeAudioQueue(List<String> queue) {
        if (queue == null || queue.isEmpty()) return "[]";
        StringBuilder value = new StringBuilder("[");
        for (int i = 0; i < queue.size(); i++) {
            if (i > 0) value.append(" -> ");
            String item = queue.get(i);
            if (item == null) value.append("<null>");
            else {
                int slash = Math.max(item.lastIndexOf('/'), item.lastIndexOf(File.separatorChar));
                value.append(i).append(':').append(slash >= 0 ? item.substring(slash + 1) : item);
            }
        }
        return value.append(']').toString();
    }

    private void reportDiagnostic(String message, boolean isError) {
        recordPlaybackEvent("ERROR " + message);
        OnDiagnosticListener listener = diagnosticListener;
        if (listener == null || message == null || message.trim().isEmpty()) {
            return;
        }
        mainHandler.post(() -> {
            OnDiagnosticListener currentListener = diagnosticListener;
            if (currentListener != null) {
                currentListener.onDiagnostic(message, isError);
            }
        });
    }

    private Context resolveContext(Context ctx) {
        if (ctx != null) {
            this.context = ctx.getApplicationContext();
            this.voiceFolder = resolveVoiceFolder(this.context);
            PLAYER_INSTANCES.put(this, Boolean.TRUE);
        }
        if (this.context != null && this.audioManager == null) {
            this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        }
        return this.context;
    }

    /** Refresh the selected recorded voice after the user changes profiles in Settings. */
    public void refreshVoiceProfile(Context ctx) {
        resolveContext(ctx);
    }

    public static String normalizeVoiceProfile(String raw) {
        if (raw == null) return "rose";
        String value = raw.trim().toLowerCase(Locale.US);
        switch (value) {
            case "rose": case "alan": case "anne": case "bernadette": case "chris":
            case "kymberli": case "paula": case "richard": case "ryan": case "taffy":
                return value;
            default: return "rose";
        }
    }

    private static String resolveVoiceFolder(Context ctx) {
        if (ctx == null) return "audio/voices/rose";
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String profile = normalizeVoiceProfile(prefs.getString(KEY_VOICE_PROFILE, "rose"));
        return "audio/voices/" + profile;
    }

    public static String normalizeVoiceEngine(String raw) {
        if (raw == null) {
            return ENGINE_TIME_VOICE;
        }
        String v = raw.trim().toLowerCase(Locale.US);
        if (ENGINE_PHONE_TTS.equals(v) || "tts".equals(v) || "phone_tts_engine".equals(v)) {
            return ENGINE_PHONE_TTS;
        }
        return ENGINE_TIME_VOICE;
    }

    public static String normalizeTtsLanguage(String raw) {
        if (raw == null) {
            return TTS_LANG_AUTO;
        }
        String v = raw.trim().toLowerCase(Locale.US);
        if (TTS_LANG_KM.equals(v) || "khmer".equals(v) || v.startsWith("km-")) {
            return TTS_LANG_KM;
        }
        if (TTS_LANG_EN.equals(v) || "english".equals(v) || v.startsWith("en-")) {
            return TTS_LANG_EN;
        }
        return TTS_LANG_AUTO;
    }

    public static float clampSpeechRate(float rate) {
        if (Float.isNaN(rate) || Float.isInfinite(rate) || rate <= 0.05f) {
            return DEFAULT_SPEECH_RATE;
        }
        if (rate < MIN_SPEECH_RATE) {
            return MIN_SPEECH_RATE;
        }
        if (rate > MAX_SPEECH_RATE) {
            return MAX_SPEECH_RATE;
        }
        return rate;
    }

    public static float getTtsSpeechRate(Context ctx) {
        if (ctx == null) {
            return DEFAULT_SPEECH_RATE;
        }
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        try {
            Object raw = prefs.getAll().get(KEY_TTS_SPEECH_RATE);
            if (raw instanceof Number) {
                return clampSpeechRate(((Number) raw).floatValue());
            }
            if (raw instanceof String) {
                return clampSpeechRate(Float.parseFloat(((String) raw).trim()));
            }
        } catch (Throwable ignored) {
        }
        return clampSpeechRate(prefs.getFloat(KEY_TTS_SPEECH_RATE, DEFAULT_SPEECH_RATE));
    }

    public static void setTtsSpeechRate(Context ctx, float rate) {
        if (ctx == null) {
            return;
        }
        float clamped = clampSpeechRate(rate);
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putFloat(KEY_TTS_SPEECH_RATE, clamped).apply();
    }

    public static int resolveDateDisplayMode(SharedPreferences prefs) {
        if (prefs == null) {
            return DATE_MODE_FULL;
        }
        if (prefs.contains(KEY_DATE_DISPLAY_MODE)) {
            int mode = prefs.getInt(KEY_DATE_DISPLAY_MODE, DATE_MODE_FULL);
            if (mode == DATE_MODE_DAY_DATE || mode == DATE_MODE_DAY_DATE_MONTH || mode == DATE_MODE_FULL) {
                return mode;
            }
        }
        boolean full = prefs.getBoolean(KEY_DATE_FULL_MODE, true);
        return full ? DATE_MODE_FULL : DATE_MODE_DAY_DATE;
    }

    public static String normalizeVolumeStream(String raw) {
        if (raw == null) {
            return VOLUME_MEDIA;
        }
        String v = raw.trim().toLowerCase(Locale.US);
        if (VOLUME_ALARM.equals(v)) {
            return VOLUME_ALARM;
        }
        return VOLUME_MEDIA;
    }

    private String getSelectedVolumeStream(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return VOLUME_MEDIA;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeVolumeStream(prefs.getString(KEY_VOLUME_STREAM, VOLUME_MEDIA));
    }

    private boolean isUsingPhoneTts(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return false;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String eng = prefs.getString(KEY_VOICE_ENGINE, ENGINE_TIME_VOICE);
        return ENGINE_PHONE_TTS.equals(normalizeVoiceEngine(eng));
    }

    private String getConfiguredTtsEnginePackage(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return null;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String pkg = prefs.getString(KEY_TTS_ENGINE, "");
        if (pkg == null || pkg.trim().isEmpty()) {
            return null;
        }
        String trimmed = pkg.trim();
        return isPackageInstalled(target.getPackageManager(), trimmed) ? trimmed : null;
    }

    private String getConfiguredTtsLanguage(Context ctx, String explicitLanguage) {
        if (explicitLanguage != null && !explicitLanguage.trim().isEmpty()) {
            return normalizeTtsLanguage(explicitLanguage);
        }
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return TTS_LANG_AUTO;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeTtsLanguage(prefs.getString(KEY_TTS_LANGUAGE, TTS_LANG_AUTO));
    }

    private boolean isPackageInstalled(PackageManager pm, String packageName) {
        if (pm == null || packageName == null || packageName.trim().isEmpty()) {
            return false;
        }
        try {
            pm.getPackageInfo(packageName.trim(), 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private String resolveEngineLabel(PackageManager pm, String pkg, CharSequence rawLabel) {
        if (rawLabel != null && rawLabel.toString().trim().length() > 0) {
            return rawLabel.toString().trim();
        }
        if (pm != null && pkg != null) {
            try {
                CharSequence appLabel = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (appLabel != null && appLabel.toString().trim().length() > 0) {
                    return appLabel.toString().trim();
                }
            } catch (Throwable ignored) {
            }
        }
        return pkg;
    }

    public List<InstalledTtsEngineInfo> queryInstalledTtsEngines(Context ctx) {
        Context target = resolveContext(ctx);
        Map<String, InstalledTtsEngineInfo> uniqueEngines = new LinkedHashMap<>();
        if (target == null) {
            return new ArrayList<>();
        }
        PackageManager pm = target.getPackageManager();

        try {
            if (probeTtsEngine != null) {
                try {
                    probeTtsEngine.shutdown();
                } catch (Throwable ignored) {
                }
                probeTtsEngine = null;
            }
            probeTtsEngine = new TextToSpeech(target, status -> {
                if (status == TextToSpeech.SUCCESS && probeTtsEngine != null) {
                    try {
                        List<TextToSpeech.EngineInfo> engines = probeTtsEngine.getEngines();
                        if (engines != null) {
                            for (TextToSpeech.EngineInfo info : engines) {
                                if (info != null && info.name != null && !info.name.trim().isEmpty()) {
                                    String pkg = info.name.trim();
                                    if (isPackageInstalled(pm, pkg) && !uniqueEngines.containsKey(pkg)) {
                                        uniqueEngines.put(pkg, new InstalledTtsEngineInfo(
                                                pkg,
                                                resolveEngineLabel(pm, pkg, info.label)
                                        ));
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }

        try {
            Intent serviceIntent = new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE);
            List<ResolveInfo> services;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                services = pm.queryIntentServices(serviceIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL));
            } else {
                @SuppressWarnings("deprecation")
                List<ResolveInfo> legacyList = pm.queryIntentServices(serviceIntent, PackageManager.MATCH_ALL);
                services = legacyList;
            }
            if (services != null) {
                for (ResolveInfo ri : services) {
                    if (ri == null || ri.serviceInfo == null || ri.serviceInfo.packageName == null) {
                        continue;
                    }
                    String pkg = ri.serviceInfo.packageName.trim();
                    if (pkg.isEmpty() || !isPackageInstalled(pm, pkg)) {
                        continue;
                    }
                    if (!uniqueEngines.containsKey(pkg)) {
                        CharSequence svcLabel = null;
                        try {
                            svcLabel = ri.serviceInfo.loadLabel(pm);
                        } catch (Throwable ignored) {
                        }
                        uniqueEngines.put(pkg, new InstalledTtsEngineInfo(
                                pkg,
                                resolveEngineLabel(pm, pkg, svcLabel)
                        ));
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        return new ArrayList<>(uniqueEngines.values());
    }

    private boolean isVibrateEnabled(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return true;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_VIBRATE_ENABLED, true);
    }

    private int resolveDateDisplayModeForContext(Context ctx) {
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
        boolean enabled = isVibrateEnabled(ctx);
        if (!enabled) {
            if ("CUSTOM_ALARM".equals(diagnosticSource)) {
                ClockAlarmReceiver.addDiagnostic(resolveContext(ctx),
                        "ALARM_VIBRATION skipped reason=global_setting_off");
            }
            return;
        }
        Vibrator v = resolveVibrator(ctx);
        if (v == null) {
            if ("CUSTOM_ALARM".equals(diagnosticSource)) {
                ClockAlarmReceiver.addDiagnostic(resolveContext(ctx),
                        "ALARM_VIBRATION skipped reason=vibrator_service_unavailable");
            }
            return;
        }
        try {
            if (!v.hasVibrator()) {
                if ("CUSTOM_ALARM".equals(diagnosticSource)) {
                    ClockAlarmReceiver.addDiagnostic(resolveContext(ctx),
                            "ALARM_VIBRATION skipped reason=device_has_no_vibrator");
                }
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
            if ("CUSTOM_ALARM".equals(diagnosticSource)) {
                ClockAlarmReceiver.addDiagnostic(resolveContext(ctx),
                        "ALARM_VIBRATION requested durationMs=" + safeDuration
                                + " amplitudeControl=" + v.hasAmplitudeControl());
            }
        } catch (Throwable error) {
            if ("CUSTOM_ALARM".equals(diagnosticSource)) {
                ClockAlarmReceiver.addDiagnostic(resolveContext(ctx),
                        "ALARM_VIBRATION failed error=" + error.getClass().getSimpleName());
            }
        }
    }

    private long resolveVibrationDuration(MediaPlayer player, String assetPath, long fallbackMs) {
        // Match the complete chime/alarm cue. Speech-only notifications use
        // the same standard duration so every announcement has consistent haptics.
        if (assetPath != null && (assetPath.startsWith(CHIME_FOLDER + "/")
                || assetPath.startsWith(ALARM_FOLDER + "/")) && player != null) {
            try {
                int durationMs = player.getDuration();
                if (durationMs > 0) {
                    // The vibration motor has a physical ramp-up/ramp-down time.
                    // A small 150 ms allowance makes the perceived vibration cover
                    // the full chime/alarm instead of ending slightly before the audio.
                    return (long) durationMs + 150L;
                }
            } catch (Throwable ignored) {
            }
        }
        return Math.max(50L, VIBRATE_DURATION_ALARM_MS);
    }

    private void scheduleMediaVibrationAtAudibleStart(Context ctx, long durationMs, int token) {
        // Vibration already starts promptly on the user's device. Never delay it
        // to compensate for slow audio preparation; the audio path must be optimized.
        long safeDurationMs = Math.max(50L, durationMs);
        if (token == playbackToken) {
            triggerStrongOneShotVibrateIfEnabled(ctx, safeDurationMs);
            recordPlaybackEvent("HAPTIC STARTED immediately durationMs=" + safeDurationMs);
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
        return AudioManager.STREAM_MUSIC;
    }

    private int resolveUsageType(String streamMode) {
        String norm = normalizeVolumeStream(streamMode);
        if (VOLUME_ALARM.equals(norm)) {
            return AudioAttributes.USAGE_ALARM;
        }
        return AudioAttributes.USAGE_MEDIA;
    }

    private AudioAttributes buildAudioAttributesForContext(Context ctx) {
        String streamMode = getSelectedVolumeStream(ctx);
        AudioAttributes.Builder builder = new AudioAttributes.Builder()
                .setUsage(resolveUsageType(streamMode))
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
        return builder.build();
    }

    /**
     * Route Phone TTS through the same user-selected volume stream as the
     * app's other announcements. Never classify app-generated clock speech
     * as accessibility output: it must remain audible when TalkBack is off
     * and must follow Alarm or Media volume independently of Accessibility.
     */
    private AudioAttributes buildPhoneTtsAudioAttributes() {
        // Keep the selected Alarm/Media usage so Android applies the chosen
        // volume control, but do not force the audibility-enforced speaker
        // route. That flag can bypass normal stereo routing on some devices.
        String streamMode = getSelectedVolumeStream(this.context);
        return new AudioAttributes.Builder()
                .setUsage(resolveUsageType(streamMode))
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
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
            boolean includeDate,
            OnCompleteListener listener
    ) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        stopOtherPlayers(this);
        int token = ++playbackToken;
        boolean shouldIncludeDate = includeDate || isCombineTimeAndDate(resolved);
        int dateMode = resolveDateDisplayModeForContext(resolved);

        if (isUsingPhoneTts(resolved)) {
            String alarmPath = resolveAlarmAssetPath(alarmName);
            List<String> alarmQueue = new ArrayList<>();
            if (alarmPath != null) {
                alarmQueue.add(alarmPath);
                alarmQueue.add(alarmPath);
            }
            String spokenText = buildTtsTimeAndDateText(resolved, is24Hour, includeIntro, speechStyle, shouldIncludeDate, dateMode);
            if (!alarmQueue.isEmpty()) {
                playQueueSeamless(resolved, alarmQueue, -1, 0L, VIBRATE_DURATION_ALARM_MS, token, () -> {
                    if (token != playbackToken) return;
                    speakWithPhoneTtsInternal(resolved, spokenText, null, VIBRATE_DURATION_ALARM_MS, token, () -> notifyComplete(listener));
                });
            } else {
                speakWithPhoneTtsInternal(resolved, spokenText, null, VIBRATE_DURATION_ALARM_MS, token, () -> notifyComplete(listener));
            }
            return;
        }

        String alarmPath = resolveAlarmAssetPath(alarmName);
        List<String> fullQueue = new ArrayList<>();
        if (alarmPath != null) {
            fullQueue.add(alarmPath);
            fullQueue.add(alarmPath);
        }
        fullQueue.addAll(buildTimeQueue(is24Hour, includeIntro, speechStyle));
        if (shouldIncludeDate) {
            fullQueue.addAll(buildDateQueueForMode(Calendar.getInstance(), dateMode));
        }

        if (fullQueue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }
        playQueueSeamless(resolved, fullQueue, -1, 0L, VIBRATE_DURATION_ALARM_MS, token, () -> notifyComplete(listener));
    }

    public void playAlarmToneTwice(Context ctx, String alarmName, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        String alarmPath = resolveAlarmAssetPath(alarmName);
        if (alarmPath == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        List<String> queue = new ArrayList<>();
        queue.add(alarmPath);
        queue.add(alarmPath);
        playQueueSeamless(resolved, queue, -1, 0L, VIBRATE_DURATION_ALARM_MS,
                token, () -> notifyComplete(listener));
    }

    public void playAlarmTone(Context ctx, String alarmName, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        String alarmPath = resolveAlarmAssetPath(alarmName);
        if (alarmPath == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        List<String> queue = new ArrayList<>();
        queue.add(alarmPath);
        playQueueSeamless(resolved, queue, -1, 0L, VIBRATE_DURATION_ALARM_MS,
                token, () -> notifyComplete(listener));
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

        stopAllPlayersForAnnouncement(this);
        int token = ++playbackToken;
        diagnosticSource = "ANNOUNCE_TIME#" + token;
        recordPlaybackEvent("ANNOUNCEMENT BEGIN type=TIME token=" + token
                + " | engine=" + (isUsingPhoneTts(resolved) ? "PHONE_TTS" : "RECORDED_VOICE"));
        recordPlaybackEvent("ANNOUNCEMENT TYPE=TIME"
                + " | profile=" + normalizeVoiceProfile(resolved.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(KEY_VOICE_PROFILE, "rose"))
                + " | is24Hour=" + is24Hour + " | includeIntro=" + includeIntro
                + " | localDateTime=" + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                        .format(Calendar.getInstance().getTime()));
        boolean shouldIncludeDate = isCombineTimeAndDate(resolved);
        int dateMode = resolveDateDisplayModeForContext(resolved);

        if (isUsingPhoneTts(resolved)) {
            String spokenText = buildTtsTimeAndDateText(resolved, is24Hour, includeIntro, speechStyle, shouldIncludeDate, dateMode);
            recordPlaybackEvent("ROUTE type=TIME engine=PHONE_TTS textLength=" + spokenText.length()
                    + " | configuredEngine=" + getConfiguredTtsEnginePackage(resolved)
                    + " | language=" + getConfiguredTtsLanguage(resolved, null));
            speakWithPhoneTtsInternal(resolved, spokenText, null, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
            return;
        }

        List<String> queue = new ArrayList<>(buildTimeQueue(is24Hour, includeIntro, speechStyle));
        if (shouldIncludeDate) {
            queue.addAll(buildDateQueueForMode(Calendar.getInstance(), dateMode));
        }
        if (queue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }
        recordPlaybackEvent("ROUTE type=TIME engine=RECORDED_VOICE queueCount=" + queue.size()
                + " | queue=" + describeAudioQueue(queue));
        String missingVoiceAsset = findMissingAsset(resolved, queue);
        if (missingVoiceAsset != null) {
            recordPlaybackEvent("ROUTE type=TIME fallback=PHONE_TTS reason=MISSING_ASSET path=" + missingVoiceAsset);
            String spokenText = buildTtsTimeAndDateText(
                    resolved, is24Hour, includeIntro, speechStyle, shouldIncludeDate, dateMode);
            speakWithPhoneTtsInternal(resolved, spokenText, null, VIBRATE_DURATION_DEFAULT_MS,
                    token, () -> notifyComplete(listener));
            return;
        }
        playQueueSeamless(resolved, queue, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    public void playChimeAndSpeakTime(Context ctx, int chimeNum, boolean is24Hour, boolean includeIntro, OnCompleteListener listener) {
        playChimeAndSpeakTime(ctx, chimeNum, is24Hour, includeIntro, STYLE_THE_TIME_IS, false, listener);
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
            boolean includeDate,
            OnCompleteListener listener
    ) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        // All time/date entry points (app buttons and hardware volume shortcuts)
        // share one exclusive playback session across TimeAudioPlayer instances.
        stopAllPlayersForAnnouncement(this);
        int token = ++playbackToken;
        boolean shouldIncludeDate = includeDate || isCombineTimeAndDate(resolved);
        int dateMode = resolveDateDisplayModeForContext(resolved);

        if (isUsingPhoneTts(resolved)) {
            String spokenText = buildTtsTimeAndDateText(resolved, is24Hour, includeIntro, speechStyle, shouldIncludeDate, dateMode);
            String chimePath = (chimeNum > 0) ? resolveFirstAvailableChimePath(resolved, chimeNum) : null;
            if (chimePath != null) {
                List<String> chimeOnly = new ArrayList<>();
                chimeOnly.add(chimePath);
                playQueueSeamless(resolved, chimeOnly, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> {
                    if (token != playbackToken) return;
                    // Start TTS immediately when the chime playback callback fires.
                    speakWithPhoneTtsInternal(resolved, spokenText, null, 0L, token, () -> notifyComplete(listener));
                });
            } else {
                speakWithPhoneTtsInternal(resolved, spokenText, null, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
            }
            return;
        }

        List<String> queue = new ArrayList<>();
        List<String> voiceQueue = new ArrayList<>(buildTimeQueue(is24Hour, includeIntro, speechStyle));
        if (shouldIncludeDate) {
            voiceQueue.addAll(buildDateQueueForMode(Calendar.getInstance(), dateMode));
        }
        if (voiceQueue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }
        String missingVoiceAsset = findMissingAsset(resolved, voiceQueue);
        if (missingVoiceAsset != null) {
            recordPlaybackEvent("RECORDED TIME/DATE ASSET MISSING path=" + missingVoiceAsset
                    + " | FALLBACK=PHONE_TTS");
            String spokenText = buildTtsTimeAndDateText(
                    resolved, is24Hour, includeIntro, speechStyle, shouldIncludeDate, dateMode);
            String chimePath = (chimeNum > 0) ? resolveFirstAvailableChimePath(resolved, chimeNum) : null;
            if (chimePath != null) {
                List<String> chimeOnly = new ArrayList<>();
                chimeOnly.add(chimePath);
                playQueueSeamless(resolved, chimeOnly, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> {
                    if (token != playbackToken) return;
                    speakWithPhoneTtsInternal(resolved, spokenText, null, 0L, token,
                            () -> notifyComplete(listener));
                });
            } else {
                speakWithPhoneTtsInternal(resolved, spokenText, null, VIBRATE_DURATION_DEFAULT_MS, token,
                        () -> notifyComplete(listener));
            }
            return;
        }

        int chimeTransitionIndex = -1;
        if (chimeNum > 0) {
            String chimePath = resolveFirstAvailableChimePath(resolved, chimeNum);
            if (chimePath != null) {
                queue.add(chimePath);
                chimeTransitionIndex = 0;
            }
        }
        int dateStartIndex = queue.size();
        queue.addAll(voiceQueue);

        // Keep the recorded date month-to-year transition gap at the configured value.
        // The day-to-month transition and the TTS path remain unchanged.
        int monthIndex = dateStartIndex + 3;
        int[] pauseIndexes;
        long[] pauseDurations;
        if (shouldIncludeDate && dateMode == DATE_MODE_FULL && chimeTransitionIndex >= 0) {
            pauseIndexes = new int[] {chimeTransitionIndex, monthIndex};
            pauseDurations = new long[] {CHIME_TO_SPEECH_GAP_MS, DATE_MONTH_TO_YEAR_GAP_MS};
        } else if (shouldIncludeDate && dateMode == DATE_MODE_FULL) {
            pauseIndexes = new int[] {monthIndex};
            pauseDurations = new long[] {DATE_MONTH_TO_YEAR_GAP_MS};
        } else if (chimeTransitionIndex >= 0) {
            pauseIndexes = new int[] {chimeTransitionIndex};
            pauseDurations = new long[] {CHIME_TO_SPEECH_GAP_MS};
        } else {
            pauseIndexes = new int[0];
            pauseDurations = new long[0];
        }
        playQueueSeamless(resolved, queue, pauseIndexes, pauseDurations,
                VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    public void speakCurrentDate(Context ctx, boolean fullDateMode, OnCompleteListener listener) {
        speakCurrentDateWithMode(ctx, fullDateMode ? DATE_MODE_FULL : DATE_MODE_DAY_DATE, listener);
    }

    public void speakCurrentDateWithMode(Context ctx, int dateMode, OnCompleteListener listener) {
        speakCurrentDateWithChime(ctx, 0, dateMode, listener);
    }

    public void speakCurrentDateWithChime(Context ctx, int chimeNum, int dateMode, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        stopAllPlayersForAnnouncement(this);
        int token = ++playbackToken;
        diagnosticSource = "ANNOUNCE_DATE#" + token;
        recordPlaybackEvent("ANNOUNCEMENT BEGIN type=DATE token=" + token
                + " | engine=" + (isUsingPhoneTts(resolved) ? "PHONE_TTS" : "RECORDED_VOICE"));
        recordPlaybackEvent("ANNOUNCEMENT TYPE=DATE"
                + " | profile=" + normalizeVoiceProfile(resolved.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(KEY_VOICE_PROFILE, "rose"))
                + " | dateMode=" + dateMode
                + " | calendar=" + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                        .format(Calendar.getInstance().getTime()));
        String chimePath = (chimeNum > 0) ? resolveFirstAvailableChimePath(resolved, chimeNum) : null;

        if (isUsingPhoneTts(resolved)) {
            String spokenDate = buildTtsDateText(resolved, Calendar.getInstance(), dateMode);
            recordPlaybackEvent("ROUTE type=DATE engine=PHONE_TTS textLength=" + spokenDate.length()
                    + " | configuredEngine=" + getConfiguredTtsEnginePackage(resolved)
                    + " | language=" + getConfiguredTtsLanguage(resolved, null)
                    + " | chime=" + (chimePath == null ? "none" : chimePath));
            if (chimePath != null) {
                List<String> chimeOnly = new ArrayList<>();
                chimeOnly.add(chimePath);
                playQueueSeamless(resolved, chimeOnly, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> {
                    if (token != playbackToken) return;
                    mainHandler.postDelayed(() -> {
                        if (token != playbackToken) return;
                        speakWithPhoneTtsInternal(resolved, spokenDate, null, 0L, token, () -> notifyComplete(listener));
                    }, CHIME_TO_SPEECH_GAP_MS);
                });
            } else {
                speakWithPhoneTtsInternal(resolved, spokenDate, null, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
            }
            return;
        }

        List<String> queue = new ArrayList<>();
        int chimeTransitionIndex = -1;
        if (chimePath != null) {
            queue.add(chimePath);
            chimeTransitionIndex = 0;
        }
        int dateStartIndex = queue.size();
        queue.addAll(buildDateQueueForMode(Calendar.getInstance(), dateMode));
        if (queue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            notifyComplete(listener);
            return;
        }

        recordPlaybackEvent("ROUTE type=DATE engine=RECORDED_VOICE queueCount=" + queue.size()
                + " | chime=" + (chimePath == null ? "none" : chimePath)
                + " | queue=" + describeAudioQueue(queue));

        // Never play a partial recorded date (for example, "two thousand"
        // when the selected voice has no "sixty.mp3" for a future year).
        // If any required asset is missing, speak the complete date through
        // the configured phone TTS engine instead of silently skipping a word.
        String missingDateAsset = findMissingAsset(resolved, queue);
        if (missingDateAsset != null) {
            recordPlaybackEvent("ROUTE type=DATE fallback=PHONE_TTS reason=MISSING_ASSET path=" + missingDateAsset);
            String spokenDate = buildTtsDateText(resolved, Calendar.getInstance(), dateMode);
            if (chimePath != null) {
                List<String> chimeOnly = new ArrayList<>();
                chimeOnly.add(chimePath);
                playQueueSeamless(resolved, chimeOnly, -1, 0L,
                        VIBRATE_DURATION_DEFAULT_MS, token, () -> {
                            if (token != playbackToken) return;
                            mainHandler.postDelayed(() -> {
                                if (token != playbackToken) return;
                                speakWithPhoneTtsInternal(resolved, spokenDate, null, 0L,
                                        token, () -> notifyComplete(listener));
                            }, CHIME_TO_SPEECH_GAP_MS);
                        });
            } else {
                speakWithPhoneTtsInternal(resolved, spokenDate, null,
                        VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
            }
            return;
        }
        int monthIndex = dateStartIndex + 3;
        int[] pauseIndexes;
        long[] pauseDurations;
        if (dateMode == DATE_MODE_FULL && chimeTransitionIndex >= 0) {
            pauseIndexes = new int[] {chimeTransitionIndex, monthIndex};
            pauseDurations = new long[] {CHIME_TO_SPEECH_GAP_MS, DATE_MONTH_TO_YEAR_GAP_MS};
        } else if (dateMode == DATE_MODE_FULL) {
            pauseIndexes = new int[] {monthIndex};
            pauseDurations = new long[] {DATE_MONTH_TO_YEAR_GAP_MS};
        } else if (chimeTransitionIndex >= 0) {
            pauseIndexes = new int[] {chimeTransitionIndex};
            pauseDurations = new long[] {CHIME_TO_SPEECH_GAP_MS};
        } else {
            pauseIndexes = new int[0];
            pauseDurations = new long[0];
        }
        playQueueSeamless(resolved, queue, pauseIndexes, pauseDurations,
                VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    public void speakCustomReminderText(Context ctx, String message, String language, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        String cleanMsg = (message != null) ? message.trim() : "";
        if (resolved == null || cleanMsg.isEmpty()) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        speakWithPhoneTtsInternal(resolved, cleanMsg, language, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    private String resolveEffectiveTtsLang(Context ctx, String explicitLanguage, String sampleText) {
        String norm = getConfiguredTtsLanguage(ctx, explicitLanguage);
        if (TTS_LANG_AUTO.equals(norm)) {
            if (containsKhmerCharacters(sampleText)) {
                return TTS_LANG_KM;
            }
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String appLang = prefs.getString("language", "en");
            if ("km".equals(appLang)) {
                return TTS_LANG_KM;
            }
            return TTS_LANG_EN;
        }
        return norm;
    }

    private String buildTtsTimeAndDateText(
            Context ctx,
            boolean is24Hour,
            boolean includeIntro,
            String speechStyle,
            boolean includeDate,
            int dateMode
    ) {
        Calendar now = Calendar.getInstance();
        String sample = includeDate ? "time date" : "time";
        String effectiveLang = resolveEffectiveTtsLang(ctx, null, sample);
        boolean khmer = TTS_LANG_KM.equals(effectiveLang);
        String timeText = buildTtsTimeText(now, is24Hour, includeIntro, speechStyle, khmer);
        if (!includeDate) {
            return timeText;
        }
        String dateText = buildTtsDateTextForLang(now, dateMode, khmer);
        return khmer ? (timeText + "។ " + dateText) : (timeText + ". " + dateText);
    }

    private String buildTtsTimeText(
            Calendar now,
            boolean is24Hour,
            boolean includeIntro,
            String speechStyle,
            boolean khmer
    ) {
        int rawHour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        if (khmer) {
            // Keep the hour cue in one place only. The previous wording
            // repeated "ម៉ោង" after the hour (for example, "ម៉ោង 9 ម៉ោង 56 នាទី").
            // The selected Phone TTS phrase style must also be respected when
            // the selected TTS language is Khmer (this is independent of app UI language).
            String prefix = "";
            if (includeIntro) {
                prefix = STYLE_IT_IS.equals(speechStyle) ? "ឥឡូវនេះគឺ" : "ឥឡូវនេះ";
            }
            if (is24Hour) {
                if (minute == 0) {
                    return prefix + " ម៉ោង " + rawHour;
                }
                return prefix + " ម៉ោង " + rawHour + " និង " + minute + " នាទី";
            } else {
                int h12 = rawHour % 12;
                if (h12 == 0) h12 = 12;
                // Khmer 12-hour speech: say the hour and minutes first,
                // then place the time-of-day label at the end.
                // 00:xx = midnight; 01:xx-05:xx = hour only;
                // 06:xx-10:xx = morning; 11:xx-12:xx = noon;
                // 13:xx-16:xx = afternoon; 17:xx-18:xx = evening;
                // 19:xx-23:xx = night.
                String period = "";
                if (rawHour == 0) {
                    period = "អធ្រាត្រ";
                } else if (rawHour >= 6 && rawHour <= 10) {
                    period = "ព្រឹក";
                } else if (rawHour == 11 || rawHour == 12) {
                    period = "ថ្ងៃត្រង់";
                } else if (rawHour >= 13 && rawHour <= 16) {
                    period = "រសៀល";
                } else if (rawHour >= 17 && rawHour <= 18) {
                    period = "ល្ងាច";
                } else if (rawHour >= 19) {
                    period = "យប់";
                }

                String time = h12 + (minute == 0 ? "" : " និង " + minute + " នាទី");
                if (!period.isEmpty()) {
                    time += " " + period;
                }
                return prefix + (prefix.isEmpty() ? "ម៉ោង " : " ម៉ោង ") + time;
            }
        } else {
            String prefix = "";
            if (includeIntro) {
                if (STYLE_IT_IS_NOW.equals(speechStyle)) {
                    prefix = "It is now ";
                } else if (STYLE_ITS.equals(speechStyle)) {
                    prefix = "It's ";
                } else if (STYLE_IT_IS.equals(speechStyle)) {
                    prefix = "It is ";
                } else {
                    prefix = "The time is ";
                }
            }
            if (is24Hour) {
                if (minute == 0) {
                    return prefix + rawHour + " hours";
                }
                return prefix + rawHour + " hours " + minute + " minutes";
            } else {
                int h12 = rawHour % 12;
                if (h12 == 0) h12 = 12;
                String amPm = (rawHour >= 12) ? "PM" : "AM";
                if (minute == 0) {
                    return prefix + h12 + " o'clock " + amPm;
                }
                if (minute < 10) {
                    return prefix + h12 + " oh " + minute + " " + amPm;
                }
                return prefix + h12 + " " + minute + " " + amPm;
            }
        }
    }

    private String buildTtsDateText(Context ctx, Calendar cal, int dateMode) {
        String effectiveLang = resolveEffectiveTtsLang(ctx, null, "date");
        return buildTtsDateTextForLang(cal, dateMode, TTS_LANG_KM.equals(effectiveLang));
    }

    private String buildTtsDateTextForLang(Calendar cal, int dateMode, boolean khmer) {
        if (cal == null) {
            cal = Calendar.getInstance();
        }
        int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        int month = cal.get(Calendar.MONTH);
        int year = cal.get(Calendar.YEAR);

        if (khmer) {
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
            if (dateMode == DATE_MODE_DAY_DATE) {
                return "ថ្ងៃនេះ " + dName + " ទី " + dayOfMonth;
            }
            if (dateMode == DATE_MODE_DAY_DATE_MONTH) {
                return "ថ្ងៃនេះ " + dName + " ទី " + dayOfMonth + " ខែ" + mName;
            }
            return "ថ្ងៃនេះ " + dName + " ទី " + dayOfMonth + " ខែ" + mName + " ឆ្នាំ " + year;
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
                return "The date is " + dName + ", " + mName + " " + dayOfMonth;
            }
            return "The date is " + dName + ", " + mName + " " + dayOfMonth + ", " + year;
        }
    }

    private void speakWithPhoneTtsInternal(
            Context resolved,
            String cleanMsg,
            String language,
            long vibrateMs,
            int token,
            Runnable onDone
    ) {
        if (cleanMsg == null || cleanMsg.trim().isEmpty()) {
            if (onDone != null) onDone.run();
            return;
        }

        recordPlaybackEvent("PHONE_TTS_REQUEST token=" + token + " textLength=" + cleanMsg.length()
                + " | language=" + getConfiguredTtsLanguage(resolved, language));
        mainHandler.post(() -> {
            if (token != playbackToken) {
                if (onDone != null) onDone.run();
                return;
            }
            final String selectedEnginePkg = getConfiguredTtsEnginePackage(resolved);
            final float speechRate = getTtsSpeechRate(resolved);
            recordPlaybackEvent("PHONE_TTS_ENGINE token=" + token + " package=" + selectedEnginePkg
                    + " | speechRate=" + speechRate + " | language=" + getConfiguredTtsLanguage(resolved, language));
            final boolean[] finishedOnce = {false};
            final Runnable[] initTimeoutHolder = {null};
            final Runnable[] speakTimeoutHolder = {null};
            final Runnable finishTts = () -> {
                if (finishedOnce[0]) return;
                finishedOnce[0] = true;
                if (initTimeoutHolder[0] != null) mainHandler.removeCallbacks(initTimeoutHolder[0]);
                if (speakTimeoutHolder[0] != null) mainHandler.removeCallbacks(speakTimeoutHolder[0]);
                // Keep the engine alive after completion so the next announcement
                // does not pay the TextToSpeech service initialization delay.
                if (onDone != null) mainHandler.post(onDone);
            };

            boolean sameEngine = ttsEngine != null && ttsEngineReady
                    && ((activeTtsEnginePackage == null && selectedEnginePkg == null)
                    || (activeTtsEnginePackage != null && activeTtsEnginePackage.equals(selectedEnginePkg)));
            if (sameEngine) {
                speakWithReadyPhoneTts(resolved, cleanMsg, language, token, vibrateMs, speechRate,
                        selectedEnginePkg, finishTts, speakTimeoutHolder);
                return;
            }

            // Engine preference changed, or no initialized engine exists.
            // Shutdown is only needed on this path, not after every utterance.
            releaseTtsOnly();
            final String[] enginePackageHolder = {selectedEnginePkg};
            final boolean[] fallbackAttempted = {false};
            initTimeoutHolder[0] = () -> {
                if (token == playbackToken && !finishedOnce[0]) {
                    releaseTtsOnly();
                    finishTts.run();
                }
            };
            mainHandler.postDelayed(initTimeoutHolder[0], TTS_INIT_TIMEOUT_MS);

            final TextToSpeech.OnInitListener[] listenerHolder = new TextToSpeech.OnInitListener[1];
            listenerHolder[0] = status -> {
                if (initTimeoutHolder[0] != null) mainHandler.removeCallbacks(initTimeoutHolder[0]);
                if (token != playbackToken || finishedOnce[0]) {
                    finishTts.run();
                    return;
                }
                if (status != TextToSpeech.SUCCESS || ttsEngine == null) {
                    ttsEngineReady = false;
                    recordPlaybackEvent("TTS INIT FAILED status=" + status);
                    reportDiagnostic("Text-to-speech engine initialization failed (status=" + status + ")", true);
                    if (selectedEnginePkg != null && !fallbackAttempted[0]) {
                        fallbackAttempted[0] = true;
                        try {
                            if (ttsEngine != null) {
                                ttsEngine.shutdown();
                                ttsEngine = null;
                            }
                            enginePackageHolder[0] = null;
                            ttsEngine = new TextToSpeech(resolved, listenerHolder[0]);
                            initTimeoutHolder[0] = () -> {
                                if (token == playbackToken && !finishedOnce[0]) {
                                    releaseTtsOnly();
                                    finishTts.run();
                                }
                            };
                            mainHandler.postDelayed(initTimeoutHolder[0], TTS_INIT_TIMEOUT_MS);
                            return;
                        } catch (Throwable fallbackError) {
                            Log.e(TAG, "Failed to initialize default TTS fallback", fallbackError);
                        }
                    }
                    releaseTtsOnly();
                    finishTts.run();
                    return;
                }

                ttsEngineReady = true;
                activeTtsEnginePackage = enginePackageHolder[0];
                speakWithReadyPhoneTts(resolved, cleanMsg, language, token, vibrateMs, speechRate,
                        enginePackageHolder[0], finishTts, speakTimeoutHolder);
            };

            try {
                if (selectedEnginePkg != null && !selectedEnginePkg.isEmpty()) {
                    ttsEngine = new TextToSpeech(resolved, listenerHolder[0], selectedEnginePkg);
                } else {
                    ttsEngine = new TextToSpeech(resolved, listenerHolder[0]);
                }
            } catch (Throwable error) {
                Log.e(TAG, "Failed to initialize selected TextToSpeech engine", error);
                reportDiagnostic("Failed to initialize selected text-to-speech engine: "
                        + error.getClass().getSimpleName(), true);
                if (selectedEnginePkg != null && !fallbackAttempted[0]) {
                    fallbackAttempted[0] = true;
                    try {
                        enginePackageHolder[0] = null;
                        ttsEngine = new TextToSpeech(resolved, listenerHolder[0]);
                        return;
                    } catch (Throwable fallbackError) {
                        Log.e(TAG, "Failed to initialize default TTS fallback", fallbackError);
                    }
                }
                if (initTimeoutHolder[0] != null) mainHandler.removeCallbacks(initTimeoutHolder[0]);
                releaseTtsOnly();
                finishTts.run();
            }
        });
    }

    private void speakWithReadyPhoneTts(
            Context resolved,
            String cleanMsg,
            String language,
            int token,
            long vibrateMs,
            float speechRate,
            String selectedEnginePkg,
            Runnable finishTts,
            Runnable[] speakTimeoutHolder
    ) {
        if (token != playbackToken || ttsEngine == null || !ttsEngineReady) {
            finishTts.run();
            return;
        }
        if (!configureTtsLocale(ttsEngine, resolved, language, cleanMsg)) {
            finishTts.run();
            return;
        }
        try {
            ttsEngine.setSpeechRate(speechRate);
        } catch (Throwable ignored) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            ttsEngine.setAudioAttributes(buildPhoneTtsAudioAttributes());
        }
        ttsEngine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            private final boolean[] hapticsStarted = {false};

            @Override
            public void onStart(String utteranceId) {
                recordPlaybackEvent("TTS PLAYBACK STARTED utteranceId=" + utteranceId);
                // Start haptics on the TTS engine's utterance-start callback,
                // not when the request is merely accepted into its queue.
                if (!hapticsStarted[0] && vibrateMs > 0L && token == playbackToken) {
                    hapticsStarted[0] = true;
                    triggerStrongOneShotVibrateIfEnabled(resolved, vibrateMs);
                    recordPlaybackEvent("HAPTIC STARTED fromTtsOnStart durationMs=" + vibrateMs);
                }
            }

            @Override
            public void onDone(String utteranceId) {
                recordPlaybackEvent("TTS PLAYBACK COMPLETED utteranceId=" + utteranceId);
                mainHandler.post(finishTts);
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onError(String utteranceId) {
                recordPlaybackEvent("TTS PLAYBACK FAILED utteranceId=" + utteranceId);
                reportDiagnostic("Text-to-speech playback failed", true);
                mainHandler.post(finishTts);
            }
        });

        long dynamicSpeakTimeout = Math.max(
                TTS_SPEAK_TIMEOUT_MS,
                (long) ((cleanMsg.length() * 160L) / Math.max(0.3f, speechRate)) + 5000L
        );
        speakTimeoutHolder[0] = finishTts;
        mainHandler.postDelayed(finishTts, dynamicSpeakTimeout);

        String utteranceId = "tts_" + UUID.randomUUID();
        int speakRes;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Bundle params = new Bundle();
            params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
            speakRes = ttsEngine.speak(cleanMsg, TextToSpeech.QUEUE_FLUSH, params, utteranceId);
        } else {
            @SuppressWarnings("deprecation")
            HashMap<String, String> map = new HashMap<>();
            map.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId);
            speakRes = ttsEngine.speak(cleanMsg, TextToSpeech.QUEUE_FLUSH, map);
        }

        if (speakRes != TextToSpeech.SUCCESS) {
            recordPlaybackEvent("TTS REQUEST REJECTED status=" + speakRes);
            reportDiagnostic("Text-to-speech request was rejected (status=" + speakRes + ")", true);
            finishTts.run();
        } else {
            recordPlaybackEvent("TTS REQUEST ACCEPTED language=" + language + ", engine="
                    + (selectedEnginePkg == null ? "system-default" : selectedEnginePkg));
            // Haptics are started from UtteranceProgressListener.onStart(), avoiding
            // vibration during TTS queue latency.
        }
    }

    private boolean configureTtsLocale(TextToSpeech tts, Context ctx, String rawLang, String text) {
        if (tts == null) {
            return false;
        }
        String norm = resolveEffectiveTtsLang(ctx, rawLang, text);
        Locale[] candidates = TTS_LANG_KM.equals(norm)
                ? new Locale[]{new Locale("km", "KH"), new Locale("km"), Locale.forLanguageTag("km-KH")}
                : new Locale[]{Locale.ENGLISH};

        for (Locale candidate : candidates) {
            try {
                int availability = tts.isLanguageAvailable(candidate);
                if (availability == TextToSpeech.LANG_MISSING_DATA
                        || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
                    continue;
                }
                int result = tts.setLanguage(candidate);
                if (result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }

        reportDiagnostic(
                TTS_LANG_KM.equals(norm)
                        ? "Phone TTS does not have Khmer voice data installed or supported"
                        : "Phone TTS does not support the selected English voice",
                true
        );
        return false;
    }

    private boolean containsKhmerCharacters(String text) {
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

    private List<String> buildTimeQueue(boolean is24Hour, boolean includeIntro, String speechStyle) {
        Calendar now = Calendar.getInstance();
        int rawHour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        List<String> items = new ArrayList<>();

        if (includeIntro) {
            if (STYLE_IT_IS_NOW.equals(speechStyle)) {
                items.add(voiceFolder + "/itIsNow.mp3");
            } else if (STYLE_ITS.equals(speechStyle)) {
                items.add(voiceFolder + "/its.mp3");
            } else if (STYLE_IT_IS.equals(speechStyle)) {
                items.add(voiceFolder + "/it is.mp3");
            } else {
                items.add(voiceFolder + "/the time is.mp3");
            }
        }

        if (is24Hour) {
            if (rawHour == 0) {
                items.add(voiceFolder + "/" + FILE_ZERO);
                items.add(voiceFolder + "/" + FILE_HOURS);
            } else {
                items.add(voiceFolder + "/" + rawHour + ".mp3");
                items.add(voiceFolder + "/" + FILE_HOURS);
            }

            if (minute > 0) {
                items.add(voiceFolder + "/" + FILE_ON);
                if (minute >= 1 && minute <= 9) {
                    items.add(voiceFolder + "/" + FILE_ZERO);
                }
                items.add(voiceFolder + "/" + minute + ".mp3");
                items.add(voiceFolder + "/" + FILE_MINUTES);
            }
        } else {
            int hour12 = rawHour % 12;
            if (hour12 == 0) {
                hour12 = 12;
            }
            String amPm = (rawHour >= 12) ? "pm.mp3" : "am.mp3";

            items.add(voiceFolder + "/" + hour12 + ".mp3");

            if (minute == 0) {
                items.add(voiceFolder + "/" + FILE_OCLOCK);
            } else if (minute < 10) {
                items.add(voiceFolder + "/" + FILE_OH);
                items.add(voiceFolder + "/" + minute + ".mp3");
            } else {
                items.add(voiceFolder + "/" + minute + ".mp3");
            }

            items.add(voiceFolder + "/" + amPm);
        }

        return items;
    }

    public List<String> buildDateQueueRose(Calendar cal, boolean fullDateMode) {
        return buildDateQueueForMode(cal, fullDateMode ? DATE_MODE_FULL : DATE_MODE_DAY_DATE);
    }

    public List<String> buildDateQueueForMode(Calendar cal, int dateMode) {
        List<String> items = new ArrayList<>();
        if (cal == null) {
            cal = Calendar.getInstance();
        }

        String dayOfWeekFile = getDayOfWeekFile(cal.get(Calendar.DAY_OF_WEEK));
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        String ordinalDayFile = getOrdinalDayFile(dayOfMonth);

        if (dateMode == DATE_MODE_DAY_DATE) {
            items.add(voiceFolder + "/" + FILE_TODAY_IS);
            if (dayOfWeekFile != null) {
                items.add(voiceFolder + "/" + dayOfWeekFile);
            }
            if (ordinalDayFile != null) {
                items.add(voiceFolder + "/" + ordinalDayFile);
            }
            return items;
        }

        items.add(voiceFolder + "/" + FILE_THE_DATE_IS);
        if (dayOfWeekFile != null) {
            items.add(voiceFolder + "/" + dayOfWeekFile);
        }
        if (ordinalDayFile != null) {
            items.add(voiceFolder + "/" + ordinalDayFile);
        }

        String monthFile = getMonthFile(cal.get(Calendar.MONTH));
        if (monthFile != null) {
            items.add(voiceFolder + "/" + monthFile);
        }

        if (dateMode == DATE_MODE_DAY_DATE_MONTH) {
            return items;
        }

        int year = cal.get(Calendar.YEAR);
        appendYearFiles(items, year);
        return items;
    }

    private String findMissingAsset(Context ctx, List<String> assetPaths) {
        if (ctx == null || assetPaths == null) return null;
        for (String assetPath : assetPaths) {
            if (assetPath == null || assetPath.trim().isEmpty()) return String.valueOf(assetPath);
            try (java.io.InputStream ignored = ctx.getAssets().open(assetPath)) {
                // Opening the asset verifies it is packaged and readable.
            } catch (Throwable error) {
                return assetPath;
            }
        }
        return null;
    }

    private void appendYearFiles(List<String> items, int year) {
        // Build the year from this selected voice's number recordings every time.
        // Never pin the announcement to a single calendar year or a one-off asset.
        int thousands = year / 1000;
        int remainder = year % 1000;
        if (thousands > 0) {
            items.add(voiceFolder + "/" + thousands + ".mp3");
            items.add(voiceFolder + "/" + FILE_THOUSAND);
        }
        if (remainder > 0) {
            items.add(voiceFolder + "/" + remainder + ".mp3");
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
        recordPlaybackEvent("AUDIO_ATTRIBUTES streamMode=" + streamMode
                + " | usage=" + resolveUsageType(streamMode)
                + " | contentType=SPEECH | api=" + Build.VERSION.SDK_INT);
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

    private interface MediaPrepareCallback {
        void onPrepared();
        void onError(String detail);
    }

    private void configureAndPreparePlayerAsync(
            Context ctx, MediaPlayer mp, String assetPath, MediaPrepareCallback callback
    ) throws IOException {
        try {
            if (mp.isPlaying()) mp.stop();
        } catch (IllegalStateException ignored) {
        }
        mp.reset();
        applyAudioAttributes(ctx, mp);
        if (assetPath != null && assetPath.startsWith("file:")) {
            mp.setDataSource(assetPath.substring("file:".length()));
        } else {
            AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
            try {
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            } finally {
                afd.close();
            }
        }
        mp.setVolume(1.0f, 1.0f);
        recordPlaybackEvent("MEDIAPLAYER_CONFIG route=ASYNC asset=" + assetPath + " volumeLeft=1.0 volumeRight=1.0");
        final long prepareStartedAt = SystemClock.elapsedRealtime();
        mp.setOnPreparedListener(prepared -> {
            long elapsed = SystemClock.elapsedRealtime() - prepareStartedAt;
            recordPlaybackEvent("FIRST CUE ASYNC PREPARED asset=" + assetPath
                    + " prepareDurationMs=" + elapsed);
            if (callback != null) callback.onPrepared();
        });
        mp.setOnErrorListener((player, what, extra) -> {
            String detail = "MP error (" + what + "/" + extra + ") on " + assetPath;
            if (callback != null) callback.onError(detail);
            return true;
        });
        recordPlaybackEvent("FIRST CUE ASYNC PREPARE REQUESTED asset=" + assetPath);
        mp.prepareAsync();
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

        if (assetPath != null && assetPath.startsWith("file:")) {
            mp.setDataSource(assetPath.substring("file:".length()));
        } else {
            AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
            try {
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            } finally {
                afd.close();
            }
        }
        mp.setVolume(1.0f, 1.0f);
        recordPlaybackEvent("MEDIAPLAYER_CONFIG route=SYNC asset=" + assetPath + " volumeLeft=1.0 volumeRight=1.0");
        // Keep the existing synchronous preparation behavior for this safe
        // diagnostic build, but measure it so we can prove whether it is
        // contributing to UI/TalkBack delays before changing playback threading.
        long prepareStartedAt = SystemClock.elapsedRealtime();
        mp.prepare();
        long prepareDurationMs = SystemClock.elapsedRealtime() - prepareStartedAt;
        if (prepareDurationMs >= 100L) {
            String warning = "SLOW MEDIA PREPARE durationMs=" + prepareDurationMs
                    + " asset=" + assetPath;
            Log.w(TAG, warning);
            reportDiagnostic(warning, false);
        }
    }

    private boolean linkNextMediaPlayerSafely(MediaPlayer current, MediaPlayer next) {
        if (current == null || next == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN) {
            return false;
        }
        try {
            current.setNextMediaPlayer(next);
            return true;
        } catch (Throwable error) {
            Log.w(TAG, "Unable to link next audio segment; using prepared sequential playback", error);
            return false;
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
        int[] indexes = pauseAfterIndex >= 0 ? new int[] {pauseAfterIndex} : new int[0];
        long[] durations = pauseAfterIndex >= 0 ? new long[] {pauseDurationMs} : new long[0];
        playQueueSeamless(ctx, queue, indexes, durations, vibrateDurationMs, token, onAllDone);
    }

    private void playQueueSeamless(
            Context ctx,
            List<String> queue,
            int[] pauseAfterIndexes,
            long[] pauseDurationsMs,
            long vibrateDurationMs,
            int token,
            Runnable onAllDone
    ) {
        if (token != playbackToken) return;
        boolean hasRecordedVoice = false;
        for (String asset : queue) {
            if (asset != null && asset.startsWith("audio/voices/")
                    && asset.toLowerCase(Locale.US).endsWith(".mp3")) {
                hasRecordedVoice = true;
                break;
            }
        }
        if (!hasRecordedVoice) {
            playQueueSeamlessPrepared(ctx, queue, pauseAfterIndexes, pauseDurationsMs,
                    vibrateDurationMs, token, onAllDone);
            return;
        }

        // Date phrases must use the complete original MP3 assets. PCM decoding,
        // channel conversion, and resampling in RecordedVoiceComposer can alter
        // the perceived tone of the date recordings. Keeping the chime and date
        // clips in one prepared queue also lets the first speech clip preload
        // during the chime, avoiding a second prepareAsync delay after the chime.
        boolean containsDatePhrase = false;
        for (String asset : queue) {
            if (asset == null) continue;
            String normalizedAsset = asset.toLowerCase(Locale.US);
            if (normalizedAsset.endsWith("/the date is.mp3")
                    || normalizedAsset.endsWith("/today is.mp3")) {
                containsDatePhrase = true;
                break;
            }
        }
        if (containsDatePhrase) {
            recordPlaybackEvent("DATE VOICE ROUTE composer=SKIPPED"
                    + " | source=ORIGINAL_MP3_ASSETS"
                    + " | preload=IN_SAME_CHIME_QUEUE"
                    + " | queue=" + describeAudioQueue(queue));
            playQueueSeamlessPrepared(ctx, queue, pauseAfterIndexes, pauseDurationsMs,
                    vibrateDurationMs, token, onAllDone);
            return;
        }

        // If a chime is first, do not make it wait for recorded-voice composition.
        // Start the chime immediately while the remaining voice clips compose in parallel.
        String first = queue.isEmpty() ? null : queue.get(0);
        boolean chimeFirst = first != null && first.startsWith("audio/chimes/");
        if (chimeFirst && queue.size() > 1) {
            List<String> voiceQueue = new ArrayList<>(queue.subList(1, queue.size()));
            int[] shiftedIndexes;
            long[] shiftedDurations;
            ArrayList<Integer> shiftedI = new ArrayList<>();
            ArrayList<Long> shiftedD = new ArrayList<>();
            long chimeSpeechGap = 0L;
            for (int p = 0; pauseAfterIndexes != null && pauseDurationsMs != null
                    && p < pauseAfterIndexes.length && p < pauseDurationsMs.length; p++) {
                if (pauseAfterIndexes[p] == 0) {
                    chimeSpeechGap = Math.max(chimeSpeechGap, pauseDurationsMs[p]);
                } else if (pauseAfterIndexes[p] > 0) {
                    shiftedI.add(pauseAfterIndexes[p] - 1);
                    shiftedD.add(pauseDurationsMs[p]);
                }
            }
            shiftedIndexes = new int[shiftedI.size()];
            shiftedDurations = new long[shiftedD.size()];
            for (int i = 0; i < shiftedI.size(); i++) {
                shiftedIndexes[i] = shiftedI.get(i);
                shiftedDurations[i] = shiftedD.get(i);
            }

            final long speechGapMs = chimeSpeechGap;
            final RecordedVoiceComposer.Result[] composed = {null};
            final boolean[] chimeDone = {false};
            final boolean[] compositionDone = {false};
            final boolean[] dispatched = {false};
            final Runnable[] dispatch = new Runnable[1];
            dispatch[0] = () -> {
                // The chime is the timing boundary: never wait for PCM composition
                // before starting speech. Use the composed queue only if it is ready;
                // otherwise play the original original voice clips immediately with async cue
                // preparation. Composition may finish in the background for the next
                // announcement, but it must not delay this one.
                if (dispatched[0] || !chimeDone[0] || token != playbackToken) return;
                dispatched[0] = true;
                RecordedVoiceComposer.Result result = compositionDone[0] ? composed[0] : null;
                List<String> speechQueue = voiceQueue;
                int[] speechPauseIndexes = shiftedIndexes;
                long[] speechPauseDurations = shiftedDurations;
                if (result != null && result.error == null && !result.queue.isEmpty()) {
                    speechQueue = result.queue;
                    speechPauseIndexes = result.pauseIndexes;
                    speechPauseDurations = result.pauseDurations;
                    if (!result.files.isEmpty()) composedVoiceFiles.addAll(result.files);
                    recordPlaybackEvent("RECORDED VOICE COMPOSED profile=" + resolveVoiceFolder(ctx) + " groups=" + result.files.size()
                            + " originalSegments=" + voiceQueue.size());
                } else if (result != null && result.error != null) {
                    recordPlaybackEvent("RECORDED VOICE COMPOSITION FALLBACK: " + result.error);
                } else {
                    recordPlaybackEvent("RECORDED VOICE IMMEDIATE FALLBACK: composition not ready at chime end");
                }
                final List<String> readyQueue = speechQueue;
                final int[] readyPauseIndexes = speechPauseIndexes;
                final long[] readyPauseDurations = speechPauseDurations;
                Runnable playSpeech = () -> playQueueSeamlessPrepared(ctx, readyQueue,
                        readyPauseIndexes, readyPauseDurations, 0L, token, onAllDone, false);
                if (speechGapMs > 0L) mainHandler.postDelayed(playSpeech, speechGapMs);
                else playSpeech.run();
            };

            // Start first audible cue before the background voice composition.
            playQueueSeamlessPrepared(ctx, Collections.singletonList(first),
                    new int[0], new long[0], vibrateDurationMs, token, () -> {
                        chimeDone[0] = true;
                        dispatch[0].run();
                    });

            Thread composerThread = new Thread(() -> {
                RecordedVoiceComposer.Result result = RecordedVoiceComposer.compose(
                        ctx, voiceQueue, shiftedIndexes, shiftedDurations, ctx.getCacheDir());
                mainHandler.post(() -> {
                    if (token != playbackToken) {
                        for (File file : result.files) try { file.delete(); } catch (Throwable ignored) {}
                        return;
                    }
                    composed[0] = result;
                    compositionDone[0] = true;
                    // If speech already started from the original clips, this late
                    // composition is intentionally not allowed to interrupt playback.
                    if (!dispatched[0]) dispatch[0].run();
                });
            }, "SelectedVoiceComposer");
            composerThread.start();
            return;
        }

        Thread composerThread = new Thread(() -> {
            RecordedVoiceComposer.Result result = RecordedVoiceComposer.compose(
                    ctx, queue, pauseAfterIndexes, pauseDurationsMs, ctx.getCacheDir());
            mainHandler.post(() -> {
                if (token != playbackToken) {
                    for (File file : result.files) try { file.delete(); } catch (Throwable ignored) {}
                    return;
                }
                if (result.error != null) {
                    recordPlaybackEvent("RECORDED VOICE COMPOSITION FALLBACK: " + result.error);
                } else if (!result.files.isEmpty()) {
                    composedVoiceFiles.addAll(result.files);
                    recordPlaybackEvent("RECORDED VOICE COMPOSED profile=" + resolveVoiceFolder(ctx) + " groups=" + result.files.size()
                            + " originalSegments=" + queue.size());
                }
                playQueueSeamlessPrepared(ctx, result.queue, result.pauseIndexes,
                        result.pauseDurations, vibrateDurationMs, token, onAllDone);
            });
        }, "SelectedVoiceComposer");
        composerThread.start();
    }

    private void playQueueSeamlessPrepared(
            Context ctx, List<String> queue, int[] pauseAfterIndexes, long[] pauseDurationsMs,
            long vibrateDurationMs, int token, Runnable onAllDone
    ) {
        playQueueSeamlessPrepared(ctx, queue, pauseAfterIndexes, pauseDurationsMs,
                vibrateDurationMs, token, onAllDone, true);
    }

    private void playQueueSeamlessPrepared(
            Context ctx,
            List<String> queue,
            int[] pauseAfterIndexes,
            long[] pauseDurationsMs,
            long vibrateDurationMs,
            int token,
            Runnable onAllDone,
            boolean vibrateOnFirstCue
    ) {
        if (token != playbackToken) return;
        if (queue.isEmpty()) {
            releasePlayersOnly();
            abandonFocusSafely();
            if (onAllDone != null) onAllDone.run();
            return;
        }

        recordPlaybackEvent("PLAYER ROUTE token=" + token + " preparedQueueCount=" + queue.size()
                + " | queue=" + describeAudioQueue(queue));
        requestFocusForContext(ctx);
        recordPlaybackEvent("AUDIO_FOCUS token=" + token + " hasAudioFocus=" + hasAudioFocus);
        if (playerA == null) playerA = createConfiguredPlayer(ctx);
        if (playerB == null) playerB = createConfiguredPlayer(ctx);

        final int[] indexHolder = {0};
        final boolean[] slotA = {true};
        final boolean[] standbyReady = {false};
        final boolean[] nextWillAutoStart = {false};

        final Runnable stepRunner = new Runnable() {
            @Override
            public void run() {
                if (token != playbackToken) return;
                int idx = indexHolder[0];
                if (idx >= queue.size()) {
                    releasePlayersOnly();
                    abandonFocusSafely();
                    if (onAllDone != null) onAllDone.run();
                    return;
                }

                MediaPlayer active = slotA[0] ? playerA : playerB;
                MediaPlayer standby = slotA[0] ? playerB : playerA;
                slotA[0] = !slotA[0];
                indexHolder[0] = idx + 1;

                final boolean activeAlreadyStarted = nextWillAutoStart[0];
                nextWillAutoStart[0] = false;

                String currentPath = queue.get(idx);
                long pauseDurationForThis = 0L;
                for (int p = 0; pauseAfterIndexes != null && pauseDurationsMs != null
                        && p < pauseAfterIndexes.length && p < pauseDurationsMs.length; p++) {
                    if (idx == pauseAfterIndexes[p]) {
                        pauseDurationForThis = Math.max(0L, pauseDurationsMs[p]);
                        break;
                    }
                }
                final boolean shouldPauseAfterThis = pauseDurationForThis > 0L && indexHolder[0] < queue.size();
                final long selectedPauseDurationMs = pauseDurationForThis;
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
                        }, selectedPauseDurationMs);
                    } else {
                        run();
                    }
                };

                active.setOnCompletionListener(player -> {
                    recordPlaybackEvent("VOICE ASSET COMPLETED token=" + token + " index=" + idx + " path=" + currentPath);
                    advanceNext.run();
                });
                active.setOnErrorListener((player, what, extra) -> {
                    String error = "MP error (" + what + "/" + extra + ") on " + currentPath;
                    Log.e(TAG, error);
                    reportDiagnostic(error, true);
                    advanceNext.run();
                    return true;
                });

                try {
                    // Prepare the first audible cue asynchronously. Synchronous
                    // MediaPlayer.prepare() can block the UI thread and leave haptics
                    // noticeably ahead of the chime. Keep vibration immediate once
                    // the decoder reports ready; do not change speech rate or cue gaps.
                    if (idx == 0 && !standbyReady[0]) {
                        configureAndPreparePlayerAsync(ctx, active, currentPath, new MediaPrepareCallback() {
                            @Override
                            public void onPrepared() {
                                if (token != playbackToken) return;
                                try {
                                    active.start();
                                    recordPlaybackEvent("MEDIA START REQUESTED asset=" + currentPath
                                            + " elapsedRealtimeMs=" + SystemClock.elapsedRealtime());
                                    if (vibrateOnFirstCue) {
                                        long hapticDuration = resolveVibrationDuration(
                                                active, currentPath, vibrateDurationMs);
                                        scheduleMediaVibrationAtAudibleStart(ctx, hapticDuration, token);
                                        recordPlaybackEvent("FIRST CUE timing asset=" + currentPath
                                                + " durationMs=" + active.getDuration()
                                                + " hapticDurationMs=" + hapticDuration);
                                    }
                                    recordPlaybackEvent("TIME VOICE ASSET PLAYBACK STARTED " + currentPath);
                                    int nextIdx = indexHolder[0];
                                    if (nextIdx < queue.size() && token == playbackToken) {
                                        try {
                                            configureAndLoadPlayer(ctx, standby, queue.get(nextIdx));
                                            standbyReady[0] = true;
                                            nextWillAutoStart[0] = !shouldPauseAfterThis
                                                    && linkNextMediaPlayerSafely(active, standby);
                                            recordPlaybackEvent("QUEUE HANDOFF mode="
                                                    + (nextWillAutoStart[0] ? "MEDIA_PLAYER_AUTO_LINK" : "MANUAL_SEQUENTIAL")
                                                    + " nextAsset=" + queue.get(nextIdx));
                                        } catch (IOException | RuntimeException error) {
                                            standbyReady[0] = false;
                                            nextWillAutoStart[0] = false;
                                            recordPlaybackEvent("STANDBY PREPARE FAILED nextAsset="
                                                    + queue.get(nextIdx) + " error="
                                                    + error.getClass().getSimpleName());
                                        }
                                    }
                                } catch (RuntimeException startError) {
                                    Log.e(TAG, "Failed to start first cue: " + currentPath, startError);
                                    reportDiagnostic("Failed to start audio asset " + currentPath
                                            + ": " + startError.getClass().getSimpleName(), true);
                                    advanceNext.run();
                                }
                            }

                            @Override
                            public void onError(String detail) {
                                if (token != playbackToken) return;
                                Log.e(TAG, detail);
                                reportDiagnostic(detail, true);
                                advanceNext.run();
                            }
                        });
                        return;
                    }
                    if (!standbyReady[0]) {
                        configureAndLoadPlayer(ctx, active, currentPath);
                    }
                    standbyReady[0] = false;

                    // Start the first cue immediately after its own preparation.
                    // Preparing the second player BEFORE active.start() delayed both
                    // audible output and haptics, especially for short chimes.
                    if (!activeAlreadyStarted) {
                        active.start();
                        recordPlaybackEvent("MEDIA START REQUESTED asset=" + currentPath
                                + " elapsedRealtimeMs=" + SystemClock.elapsedRealtime());
                    }
                    if (idx == 0 && vibrateOnFirstCue) {
                        long hapticDuration = resolveVibrationDuration(active, currentPath, vibrateDurationMs);
                        scheduleMediaVibrationAtAudibleStart(ctx, hapticDuration, token);
                        recordPlaybackEvent("FIRST CUE timing asset=" + currentPath
                                + " durationMs=" + active.getDuration()
                                + " hapticDurationMs=" + hapticDuration);
                    }
                    recordPlaybackEvent("TIME VOICE ASSET PLAYBACK STARTED " + currentPath);

                    // Prepare and link the following cue only AFTER current audio has
                    // started. This preserves gapless handoff where preparation finishes
                    // in time, without making the first sound wait for standby.prepare().
                    int nextIdx = indexHolder[0];
                    if (nextIdx < queue.size() && token == playbackToken) {
                        try {
                            configureAndLoadPlayer(ctx, standby, queue.get(nextIdx));
                            standbyReady[0] = true;
                            nextWillAutoStart[0] = !shouldPauseAfterThis
                                    && linkNextMediaPlayerSafely(active, standby);
                            recordPlaybackEvent("QUEUE HANDOFF mode="
                                    + (nextWillAutoStart[0] ? "MEDIA_PLAYER_AUTO_LINK" : "MANUAL_SEQUENTIAL")
                                    + " nextAsset=" + queue.get(nextIdx));
                        } catch (IOException | RuntimeException error) {
                            standbyReady[0] = false;
                            nextWillAutoStart[0] = false;
                            recordPlaybackEvent("STANDBY PREPARE FAILED nextAsset="
                                    + queue.get(nextIdx) + " error=" + error.getClass().getSimpleName());
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    standbyReady[0] = false;
                    nextWillAutoStart[0] = false;
                    Log.e(TAG, "Failed to play asset: " + currentPath, e);
                    reportDiagnostic("Failed to play audio asset " + currentPath + ": " + e.getClass().getSimpleName(), true);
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
                final long prepareStartedAt = SystemClock.elapsedRealtime();
                final boolean[] completedOnce = {false};
                final boolean[] startHandled = {false};

                Runnable finishFailure = () -> {
                    if (completedOnce[0]) return;
                    completedOnce[0] = true;
                    releasePlayersOnly();
                    abandonFocusSafely();
                    if (token == null || token == playbackToken) {
                        if (onDone != null) onDone.onFinished(!strictStartCheck, "asynchronous media preparation failed");
                    }
                };

                mp.setOnCompletionListener(player -> {
                    recordPlaybackEvent("TIME VOICE ASSET COMPLETED " + assetPath);
                    if (completedOnce[0]) return;
                    completedOnce[0] = true;
                    abandonFocusSafely();
                    if (token != null && token != playbackToken) {
                        releasePlayersOnly();
                        return;
                    }
                    if (onDone != null) onDone.onFinished(true, null);
                });

                mp.setOnErrorListener((player, what, extra) -> {
                    String err = "MP error (" + what + "/" + extra + ")";
                    Log.e(TAG, err + " on " + assetPath);
                    reportDiagnostic(err + " on " + assetPath, true);
                    finishFailure.run();
                    return true;
                });

                mp.setOnPreparedListener(prepared -> {
                    if (startHandled[0]) return;
                    startHandled[0] = true;
                    if (token != null && token != playbackToken) {
                        releasePlayersOnly();
                        return;
                    }
                    long prepareDurationMs = SystemClock.elapsedRealtime() - prepareStartedAt;
                    recordPlaybackEvent("MEDIA PREPARED asset=" + assetPath
                            + " prepareDurationMs=" + prepareDurationMs);
                    try {
                        prepared.start();
                        recordPlaybackEvent("MEDIA START REQUESTED asset=" + assetPath
                                + " elapsedRealtimeMs=" + SystemClock.elapsedRealtime());
                        scheduleMediaVibrationAtAudibleStart(ctx,
                                resolveVibrationDuration(prepared, assetPath, VIBRATE_DURATION_DEFAULT_MS),
                                token == null ? playbackToken : token);
                        recordPlaybackEvent("TIME VOICE ASSET PLAYBACK STARTED " + assetPath);
                    } catch (RuntimeException startError) {
                        Log.e(TAG, "Failed to start prepared asset: " + assetPath, startError);
                        reportDiagnostic("Failed to start audio asset " + assetPath + ": "
                                + startError.getClass().getSimpleName(), true);
                        finishFailure.run();
                    }
                });

                // Configure the source without synchronously decoding it on the UI thread.
                try {
                    if (mp.isPlaying()) mp.stop();
                } catch (IllegalStateException ignored) {
                }
                mp.reset();
                applyAudioAttributes(ctx, mp);
                if (assetPath != null && assetPath.startsWith("file:")) {
                    mp.setDataSource(assetPath.substring("file:".length()));
                } else {
                    AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
                    try {
                        mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                    } finally {
                        afd.close();
                    }
                }
                mp.setVolume(1.0f, 1.0f);
                recordPlaybackEvent("MEDIA PREPARE ASYNC REQUESTED asset=" + assetPath);
                mp.prepareAsync();
            } catch (IOException | RuntimeException e) {
                String err = e.getClass().getSimpleName() + ": " + e.getMessage();
                Log.e(TAG, "Failed to prepare asset: " + assetPath + " -> " + err, e);
                reportDiagnostic("Failed to prepare audio asset " + assetPath + ": " + err, true);
                releasePlayersOnly();
                abandonFocusSafely();
                if (token == null || token == playbackToken) {
                    if (onDone != null) onDone.onFinished(!strictStartCheck, err);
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
        synchronized (composedVoiceFiles) {
            for (File file : composedVoiceFiles) {
                try { file.delete(); } catch (Throwable ignored) {}
            }
            composedVoiceFiles.clear();
        }
    }

    private void releaseTtsOnly() {
        if (ttsEngine != null) {
            // Do not call TextToSpeech.stop() here. When TalkBack and this
            // app use the same TTS engine service, stop() can interfere with
            // speech owned by the accessibility client. Shutting down this
            // app's client connection releases its resources without issuing
            // a global-style stop command to the shared engine.
            try {
                ttsEngine.shutdown();
            } catch (Throwable ignored) {
            }
            ttsEngine = null;
        }
        ttsEngineReady = false;
        activeTtsEnginePackage = null;
    }

    public void stop() {
        playbackToken++;
        mainHandler.removeCallbacksAndMessages(null);
        cancelVibratorSafely();
        releaseTtsOnly();
        releasePlayersOnly();
        abandonFocusSafely();
    }

    public void release() {
        stop();
        if (probeTtsEngine != null) {
            try {
                probeTtsEngine.shutdown();
            } catch (Throwable ignored) {
            }
            probeTtsEngine = null;
        }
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
