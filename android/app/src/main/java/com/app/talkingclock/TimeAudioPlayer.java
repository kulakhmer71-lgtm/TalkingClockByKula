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
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class TimeAudioPlayer {
    private static final String TAG = "TimeAudioPlayer";

    public static final String PREFS_NAME = "TalkingClockPrefs";
    public static final String KEY_VOLUME_STREAM = "volumeStream";
    public static final String KEY_VIBRATE_ENABLED = "vibrateEnabled";
    public static final String KEY_DATE_FULL_MODE = "dateFullMode";
    public static final String KEY_COMBINE_TIME_DATE = "combineTimeDate";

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
    private static final String FILE_TODAY_IS = "today is.mp3";
    private static final String FILE_THE_DATE_IS = "the date is.mp3";
    private static final String FILE_THOUSAND = "thousand.mp3";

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
    private MediaPlayer playerA;
    private MediaPlayer playerB;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int playbackToken = 0;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean hasAudioFocus = false;
    private final AudioManager.OnAudioFocusChangeListener audioFocusChangeListener = new AudioManager.OnAudioFocusChangeListener() {
        @Override
        public void onAudioFocusChange(int focusChange) {
            if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                hasAudioFocus = false;
            } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                applyActivePlayersVolume();
            } else if (focusChange == AudioManager.AUDIOFOCUS_GAIN
                    || focusChange == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                    || focusChange == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) {
                hasAudioFocus = true;
                applyActivePlayersVolume();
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
            if (this.audioManager == null) {
                this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
            }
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

    private String getSelectedVolumeStream(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return VOLUME_MEDIA;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeVolumeStream(prefs.getString(KEY_VOLUME_STREAM, VOLUME_MEDIA));
    }

    private boolean isVibrateEnabled(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return true;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_VIBRATE_ENABLED, true);
    }

    public boolean isFullDateMode(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return true;
        }
        SharedPreferences prefs = target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_DATE_FULL_MODE, true);
    }

    public boolean isCombineTimeAndDate(Context ctx) {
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

    private float computeNormalizedStreamVolume(Context ctx) {
        Context target = (ctx != null) ? ctx.getApplicationContext() : this.context;
        if (target == null) {
            return 1.0f;
        }
        AudioManager am = (this.audioManager != null)
                ? this.audioManager
                : (AudioManager) target.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            return 1.0f;
        }
        String streamMode = getSelectedVolumeStream(target);
        int legacyStream = resolveLegacyStreamType(streamMode);
        int cur = am.getStreamVolume(legacyStream);
        int max = am.getStreamMaxVolume(legacyStream);
        if (max <= 0) {
            return 1.0f;
        }
        if (cur <= 0) {
            int mediaCur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            int mediaMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            if (mediaMax > 0 && mediaCur > 0) {
                return Math.min(1.0f, Math.max(0.25f, (float) mediaCur / (float) mediaMax));
            }
            return 0.85f;
        }
        return Math.min(1.0f, Math.max(0.15f, (float) cur / (float) max));
    }

    private void applyActivePlayersVolume() {
        float vol = computeNormalizedStreamVolume(this.context);
        if (playerA != null) {
            try {
                playerA.setVolume(vol, vol);
            } catch (IllegalStateException ignored) {
            }
        }
        if (playerB != null) {
            try {
                playerB.setVolume(vol, vol);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void requestSafeAudioFocus(Context ctx) {
        Context target = resolveContext(ctx);
        if (target == null) {
            return;
        }
        AudioManager am = this.audioManager;
        if (am == null || hasAudioFocus) {
            return;
        }
        int focusGain = AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioFocusRequest.Builder builder = new AudioFocusRequest.Builder(focusGain)
                        .setAudioAttributes(buildAudioAttributesForContext(target))
                        .setAcceptsDelayedFocusGain(true)
                        .setWillPauseWhenDucked(false)
                        .setOnAudioFocusChangeListener(audioFocusChangeListener, mainHandler);
                audioFocusRequest = builder.build();
                int res = am.requestAudioFocus(audioFocusRequest);
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                        || res == AudioManager.AUDIOFOCUS_REQUEST_DELAYED);
            } else {
                @SuppressWarnings("deprecation")
                int res = am.requestAudioFocus(audioFocusChangeListener, resolveLegacyStreamType(getSelectedVolumeStream(target)), focusGain);
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            }
        } catch (Throwable ignored) {
        }
    }

    private void releaseSafeAudioFocus() {
        AudioManager am = this.audioManager;
        if (am == null) {
            hasAudioFocus = false;
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (audioFocusRequest != null) {
                    am.abandonAudioFocusRequest(audioFocusRequest);
                    audioFocusRequest = null;
                }
            } else {
                @SuppressWarnings("deprecation")
                int ignored = am.abandonAudioFocus(audioFocusChangeListener);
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
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }
        int token = ++playbackToken;
        String alarmPath = resolveAlarmAssetPath(alarmName);
        Calendar now = Calendar.getInstance();
        List<String> fullQueue = new ArrayList<>();
        if (alarmPath != null) {
            fullQueue.add(alarmPath);
            fullQueue.add(alarmPath);
        }
        fullQueue.addAll(buildTimeQueue(now, is24Hour, includeIntro, speechStyle));
        if (isCombineTimeAndDate(resolved)) {
            fullQueue.addAll(buildDateQueueRose(now, isFullDateMode(resolved)));
        }

        if (fullQueue.isEmpty()) {
            releasePlayersOnly();
            releaseSafeAudioFocus();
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
        Calendar now = Calendar.getInstance();
        List<String> queue = new ArrayList<>(buildTimeQueue(now, is24Hour, includeIntro, speechStyle));
        if (isCombineTimeAndDate(resolved)) {
            queue.addAll(buildDateQueueRose(now, isFullDateMode(resolved)));
        }
        if (queue.isEmpty()) {
            releasePlayersOnly();
            releaseSafeAudioFocus();
            notifyComplete(listener);
            return;
        }
        playQueueSeamless(resolved, queue, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    public void speakCurrentDate(Context ctx, boolean fullDateMode, OnCompleteListener listener) {
        Context resolved = resolveContext(ctx);
        if (resolved == null) {
            notifyComplete(listener);
            return;
        }

        int token = ++playbackToken;
        Calendar now = Calendar.getInstance();
        List<String> queue = buildDateQueueRose(now, fullDateMode);
        if (queue.isEmpty()) {
            releasePlayersOnly();
            releaseSafeAudioFocus();
            notifyComplete(listener);
            return;
        }
        playQueueSeamless(resolved, queue, -1, 0L, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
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
        Calendar now = Calendar.getInstance();
        List<String> queue = new ArrayList<>();
        int chimeTransitionIndex = -1;

        if (chimeNum > 0) {
            String chimePath = resolveFirstAvailableChimePath(resolved, chimeNum);
            if (chimePath != null) {
                queue.add(chimePath);
                chimeTransitionIndex = 0;
            }
        }

        queue.addAll(buildTimeQueue(now, is24Hour, includeIntro, speechStyle));
        if (isCombineTimeAndDate(resolved)) {
            queue.addAll(buildDateQueueRose(now, isFullDateMode(resolved)));
        }

        if (queue.isEmpty()) {
            releasePlayersOnly();
            releaseSafeAudioFocus();
            notifyComplete(listener);
            return;
        }

        long gapAfterChime = (chimeTransitionIndex >= 0) ? CHIME_TO_SPEECH_GAP_MS : 0L;
        playQueueSeamless(resolved, queue, chimeTransitionIndex, gapAfterChime, VIBRATE_DURATION_DEFAULT_MS, token, () -> notifyComplete(listener));
    }

    private List<String> buildTimeQueue(Calendar now, boolean is24Hour, boolean includeIntro, String speechStyle) {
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
            items.add(VOICE_FOLDER + "/" + rawHour + ".mp3");
            items.add(VOICE_FOLDER + "/" + FILE_HOURS);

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
        List<String> items = new ArrayList<>();
        if (cal == null) {
            return items;
        }

        String dayOfWeekFile = getDayOfWeekFile(cal.get(Calendar.DAY_OF_WEEK));
        if (!fullDateMode) {
            items.add(VOICE_FOLDER + "/" + FILE_TODAY_IS);
            if (dayOfWeekFile != null) {
                items.add(VOICE_FOLDER + "/" + dayOfWeekFile);
            }
            return items;
        }

        items.add(VOICE_FOLDER + "/" + FILE_THE_DATE_IS);
        if (dayOfWeekFile != null) {
            items.add(VOICE_FOLDER + "/" + dayOfWeekFile);
        }

        String dayNumFile = getDayNumberFile(cal.get(Calendar.DAY_OF_MONTH));
        if (dayNumFile != null) {
            items.add(VOICE_FOLDER + "/" + dayNumFile);
        }

        String monthFile = getMonthFile(cal.get(Calendar.MONTH));
        if (monthFile != null) {
            items.add(VOICE_FOLDER + "/" + monthFile);
        }

        int year = cal.get(Calendar.YEAR);
        appendYearFiles(items, year);
        return items;
    }

    private void appendYearFiles(List<String> items, int year) {
        if (year <= 0) {
            return;
        }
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

    private String getDayOfWeekFile(int calendarDayOfWeek) {
        switch (calendarDayOfWeek) {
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

    private String getDayNumberFile(int dayOfMonth) {
        if (dayOfMonth < 1 || dayOfMonth > 31) {
            return null;
        }
        return dayOfMonth + ".mp3";
    }

    private String getMonthFile(int calendarMonth) {
        switch (calendarMonth) {
            case Calendar.JANUARY:
                return "january.mp3";
            case Calendar.FEBRUARY:
                return "february.mp3";
            case Calendar.MARCH:
                return "march.mp3";
            case Calendar.APRIL:
                return "april.mp3";
            case Calendar.MAY:
                return "may.mp3";
            case Calendar.JUNE:
                return "june.mp3";
            case Calendar.JULY:
                return "july.mp3";
            case Calendar.AUGUST:
                return "august.mp3";
            case Calendar.SEPTEMBER:
                return "september.mp3";
            case Calendar.OCTOBER:
                return "october.mp3";
            case Calendar.NOVEMBER:
                return "november.mp3";
            case Calendar.DECEMBER:
            default:
                return "december.mp3";
        }
    }

    private void applyAudioAttributes(Context ctx, MediaPlayer mp) {
        String streamMode = getSelectedVolumeStream(ctx);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            AudioAttributes.Builder builder = new AudioAttributes.Builder()
                    .setUsage(resolveUsageType(streamMode))
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
            if (VOLUME_ALARM.equals(streamMode)) {
                builder.setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED);
            }
            mp.setAudioAttributes(builder.build());
        } else {
            @SuppressWarnings("deprecation")
            int legacy = resolveLegacyStreamType(streamMode);
            mp.setAudioStreamType(legacy);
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
        float vol = computeNormalizedStreamVolume(ctx);
        mp.setVolume(vol, vol);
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
            releaseSafeAudioFocus();
            if (onAllDone != null) {
                onAllDone.run();
            }
            return;
        }

        requestSafeAudioFocus(ctx);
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
                    releaseSafeAudioFocus();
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
                        releaseSafeAudioFocus();
                        return;
                    }
                    if (shouldPauseAfterThis) {
                        mainHandler.postDelayed(() -> {
                            if (token != playbackToken) {
                                releasePlayersOnly();
                                releaseSafeAudioFocus();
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
            try {
                requestSafeAudioFocus(ctx);
                if (playerA == null) playerA = createConfiguredPlayer(ctx);
                MediaPlayer mp = playerA;
                configureAndLoadPlayer(ctx, mp, assetPath);

                final boolean[] completedOnce = {false};
                mp.setOnCompletionListener(player -> {
                    if (completedOnce[0]) return;
                    completedOnce[0] = true;
                    if (token != null && token != playbackToken) {
                        releasePlayersOnly();
                        releaseSafeAudioFocus();
                        return;
                    }
                    releaseSafeAudioFocus();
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
                    releaseSafeAudioFocus();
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
                releaseSafeAudioFocus();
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

    public void stop() {
        playbackToken++;
        mainHandler.removeCallbacksAndMessages(null);
        cancelVibratorSafely();
        releasePlayersOnly();
        releaseSafeAudioFocus();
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
