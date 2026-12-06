package com.example.talkingclock;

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

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class TimeAudioPlayer {

    public static final String PREFS_NAME = "TalkingClockPrefs";
    public static final String KEY_VOLUME_MODE = "volume_mode";
    public static final String KEY_VIBRATE_ENABLED = "vibrate_enabled";
    public static final String KEY_DATE_FULL_MODE = "date_full_mode";
    public static final String KEY_COMBINE_TIME_DATE = "combine_time_date";
    public static final String KEY_VOICE_PACK = "voice_pack";
    public static final String KEY_TIME_FORMAT_24H = "time_format_24h";
    public static final String KEY_INTRO_PHRASE_ENABLED = "intro_phrase_enabled";
    public static final String KEY_CHIME_BEFORE_TIME = "chime_before_time";

    public static final String MODE_MEDIA = "media";
    public static final String MODE_SYSTEM = "system";
    public static final String MODE_ALARM = "alarm";

    public static final String ROSE_VOICE_FOLDER = "audio/voices/rose";
    public static final String DEFAULT_CHIME_PATH = "audio/chimes/chime_bell.mp3";

    private static final long CHIME_GAP_MS = 80L;
    private static final long VIBRATE_SHORT_MS = 700L;
    private static final long VIBRATE_LONG_MS = 900L;

    public interface PlaybackCallback {
        void onComplete();
    }

    private final Context appContext;
    private final AudioManager audioManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;

    private MediaPlayer currentPlayer;
    private AudioFocusRequest audioFocusRequest;
    private boolean hasAudioFocus = false;
    private boolean isPlayingSequence = false;

    private final AudioManager.OnAudioFocusChangeListener focusChangeListener = new AudioManager.OnAudioFocusChangeListener() {
        @Override
        public void onAudioFocusChange(int focusChange) {
            if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                hasAudioFocus = false;
            } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                applyVolumeToCurrentPlayer();
            } else if (focusChange == AudioManager.AUDIOFOCUS_GAIN
                    || focusChange == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                    || focusChange == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) {
                hasAudioFocus = true;
                applyVolumeToCurrentPlayer();
            }
        }
    };

    public TimeAudioPlayer(Context context) {
        this.appContext = context.getApplicationContext();
        this.audioManager = (AudioManager) this.appContext.getSystemService(Context.AUDIO_SERVICE);
        this.prefs = this.appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        ensureDefaultPreferences();
    }

    private void ensureDefaultPreferences() {
        SharedPreferences.Editor editor = prefs.edit();
        boolean changed = false;
        if (!prefs.contains(KEY_VOLUME_MODE)) {
            editor.putString(KEY_VOLUME_MODE, MODE_MEDIA);
            changed = true;
        }
        if (!prefs.contains(KEY_VIBRATE_ENABLED)) {
            editor.putBoolean(KEY_VIBRATE_ENABLED, true);
            changed = true;
        }
        if (!prefs.contains(KEY_DATE_FULL_MODE)) {
            editor.putBoolean(KEY_DATE_FULL_MODE, true);
            changed = true;
        }
        if (!prefs.contains(KEY_COMBINE_TIME_DATE)) {
            editor.putBoolean(KEY_COMBINE_TIME_DATE, false);
            changed = true;
        }
        if (!prefs.contains(KEY_VOICE_PACK)) {
            editor.putString(KEY_VOICE_PACK, "rose");
            changed = true;
        }
        if (!prefs.contains(KEY_TIME_FORMAT_24H)) {
            editor.putBoolean(KEY_TIME_FORMAT_24H, true);
            changed = true;
        }
        if (!prefs.contains(KEY_INTRO_PHRASE_ENABLED)) {
            editor.putBoolean(KEY_INTRO_PHRASE_ENABLED, true);
            changed = true;
        }
        if (!prefs.contains(KEY_CHIME_BEFORE_TIME)) {
            editor.putBoolean(KEY_CHIME_BEFORE_TIME, false);
            changed = true;
        }
        if (changed) {
            editor.apply();
        }
    }

    public String getVolumeMode() {
        String mode = prefs.getString(KEY_VOLUME_MODE, MODE_MEDIA);
        if (MODE_SYSTEM.equalsIgnoreCase(mode)) {
            return MODE_SYSTEM;
        }
        if (MODE_ALARM.equalsIgnoreCase(mode)) {
            return MODE_ALARM;
        }
        return MODE_MEDIA;
    }

    public void setVolumeMode(String mode) {
        String normalized = MODE_MEDIA;
        if (MODE_SYSTEM.equalsIgnoreCase(mode)) {
            normalized = MODE_SYSTEM;
        } else if (MODE_ALARM.equalsIgnoreCase(mode)) {
            normalized = MODE_ALARM;
        }
        prefs.edit().putString(KEY_VOLUME_MODE, normalized).apply();
        applyVolumeToCurrentPlayer();
    }

    public boolean isVibrateEnabled() {
        return prefs.getBoolean(KEY_VIBRATE_ENABLED, true);
    }

    public void setVibrateEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_VIBRATE_ENABLED, enabled).apply();
    }

    public boolean isFullDateMode() {
        return prefs.getBoolean(KEY_DATE_FULL_MODE, true);
    }

    public void setFullDateMode(boolean fullDate) {
        prefs.edit().putBoolean(KEY_DATE_FULL_MODE, fullDate).apply();
    }

    public boolean isCombineTimeAndDate() {
        return prefs.getBoolean(KEY_COMBINE_TIME_DATE, false);
    }

    public void setCombineTimeAndDate(boolean combine) {
        prefs.edit().putBoolean(KEY_COMBINE_TIME_DATE, combine).apply();
    }

    public boolean is24HourFormat() {
        return prefs.getBoolean(KEY_TIME_FORMAT_24H, true);
    }

    public void set24HourFormat(boolean is24Hour) {
        prefs.edit().putBoolean(KEY_TIME_FORMAT_24H, is24Hour).apply();
    }

    public boolean isIntroPhraseEnabled() {
        return prefs.getBoolean(KEY_INTRO_PHRASE_ENABLED, true);
    }

    public void setIntroPhraseEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_INTRO_PHRASE_ENABLED, enabled).apply();
    }

    public boolean isChimeBeforeTimeEnabled() {
        return prefs.getBoolean(KEY_CHIME_BEFORE_TIME, false);
    }

    public void setChimeBeforeTimeEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_CHIME_BEFORE_TIME, enabled).apply();
    }

    public String getVoicePack() {
        String pack = prefs.getString(KEY_VOICE_PACK, "rose");
        if (pack == null || pack.trim().isEmpty()) {
            return "rose";
        }
        return pack.trim();
    }

    public void setVoicePack(String voicePack) {
        String clean = (voicePack == null || voicePack.trim().isEmpty()) ? "rose" : voicePack.trim();
        prefs.edit().putString(KEY_VOICE_PACK, clean).apply();
    }

    public String getActiveVoiceFolder() {
        String pack = getVoicePack();
        if (pack.startsWith("audio/")) {
            return pack;
        }
        return "audio/voices/" + pack;
    }

    public int getLegacyStreamType() {
        String mode = getVolumeMode();
        if (MODE_SYSTEM.equals(mode)) {
            return AudioManager.STREAM_SYSTEM;
        }
        if (MODE_ALARM.equals(mode)) {
            return AudioManager.STREAM_ALARM;
        }
        return AudioManager.STREAM_MUSIC;
    }

    public AudioAttributes buildAudioAttributes() {
        String mode = getVolumeMode();
        int usage;
        int contentType = AudioAttributes.CONTENT_TYPE_SPEECH;

        if (MODE_SYSTEM.equals(mode)) {
            usage = AudioAttributes.USAGE_ASSISTANCE_SONIFICATION;
        } else if (MODE_ALARM.equals(mode)) {
            usage = AudioAttributes.USAGE_ALARM;
        } else {
            usage = AudioAttributes.USAGE_MEDIA;
        }

        AudioAttributes.Builder builder = new AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(contentType);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && MODE_ALARM.equals(mode)) {
            builder.setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED);
        }
        return builder.build();
    }

    private float computeNormalizedVolume() {
        if (audioManager == null) {
            return 1.0f;
        }
        int streamType = getLegacyStreamType();
        int current = audioManager.getStreamVolume(streamType);
        int max = audioManager.getStreamMaxVolume(streamType);
        if (max <= 0) {
            return 1.0f;
        }
        if (current <= 0) {
            int mediaCurrent = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            int mediaMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            if (mediaMax > 0 && mediaCurrent > 0) {
                return Math.min(1.0f, Math.max(0.25f, (float) mediaCurrent / (float) mediaMax));
            }
            return 0.85f;
        }
        return Math.min(1.0f, Math.max(0.15f, (float) current / (float) max));
    }

    private void applyVolumeToCurrentPlayer() {
        if (currentPlayer == null) {
            return;
        }
        try {
            float vol = computeNormalizedVolume();
            currentPlayer.setVolume(vol, vol);
        } catch (IllegalStateException ignored) {
        }
    }

    private void requestSafeAudioFocus() {
        if (audioManager == null || hasAudioFocus) {
            return;
        }
        int focusGain = AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder reqBuilder = new AudioFocusRequest.Builder(focusGain)
                    .setAudioAttributes(buildAudioAttributes())
                    .setAcceptsDelayedFocusGain(true)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(focusChangeListener, mainHandler);
            audioFocusRequest = reqBuilder.build();
            int result = audioManager.requestAudioFocus(audioFocusRequest);
            hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    || result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED);
        } else {
            int result = audioManager.requestAudioFocus(focusChangeListener, getLegacyStreamType(), focusGain);
            hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        }
    }

    private void releaseSafeAudioFocus() {
        if (audioManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest != null) {
                audioManager.abandonAudioFocusRequest(audioFocusRequest);
                audioFocusRequest = null;
            }
        } else {
            audioManager.abandonAudioFocus(focusChangeListener);
        }
        hasAudioFocus = false;
    }

    public void triggerStrongVibrate(boolean longPulse) {
        if (!isVibrateEnabled()) {
            return;
        }
        Vibrator vibrator = (Vibrator) appContext.getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        long duration = longPulse ? VIBRATE_LONG_MS : VIBRATE_SHORT_MS;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            VibrationEffect effect = VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                vibrator.vibrate(effect, buildAudioAttributes());
            } else {
                vibrator.vibrate(effect);
            }
        } else {
            vibrator.vibrate(duration);
        }
    }

    public void stopAndRelease() {
        mainHandler.removeCallbacksAndMessages(null);
        isPlayingSequence = false;
        releaseCurrentPlayerOnly();
        releaseSafeAudioFocus();
    }

    private void releaseCurrentPlayerOnly() {
        if (currentPlayer != null) {
            try {
                if (currentPlayer.isPlaying()) {
                    currentPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            try {
                currentPlayer.reset();
                currentPlayer.release();
            } catch (Exception ignored) {
            }
            currentPlayer = null;
        }
    }

    public boolean isPlayingSequence() {
        return isPlayingSequence;
    }

    public void playQueueSeamless(List<String> assetPaths, long interItemDelayMs, Runnable onComplete) {
        stopAndRelease();
        if (assetPaths == null || assetPaths.isEmpty()) {
            if (onComplete != null) {
                mainHandler.post(onComplete);
            }
            return;
        }
        isPlayingSequence = true;
        requestSafeAudioFocus();
        playAssetAtIndex(assetPaths, 0, interItemDelayMs, onComplete);
    }

    private void playAssetAtIndex(final List<String> assetPaths,
                                  final int index,
                                  final long interItemDelayMs,
                                  final Runnable onComplete) {
        if (index >= assetPaths.size()) {
            isPlayingSequence = false;
            releaseCurrentPlayerOnly();
            releaseSafeAudioFocus();
            if (onComplete != null) {
                mainHandler.post(onComplete);
            }
            return;
        }

        String path = assetPaths.get(index);
        AssetFileDescriptor afd = null;
        try {
            afd = appContext.getAssets().openFd(path);
            MediaPlayer mp = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mp.setAudioAttributes(buildAudioAttributes());
            } else {
                mp.setAudioStreamType(getLegacyStreamType());
            }
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            afd = null;

            float vol = computeNormalizedVolume();
            mp.setVolume(vol, vol);
            currentPlayer = mp;

            mp.setOnCompletionListener(completedMp -> {
                try {
                    completedMp.reset();
                    completedMp.release();
                } catch (Exception ignored) {
                }
                if (currentPlayer == completedMp) {
                    currentPlayer = null;
                }
                long delay = Math.max(0L, interItemDelayMs);
                if (delay == 0L) {
                    playAssetAtIndex(assetPaths, index + 1, interItemDelayMs, onComplete);
                } else {
                    mainHandler.postDelayed(
                            () -> playAssetAtIndex(assetPaths, index + 1, interItemDelayMs, onComplete),
                            delay
                    );
                }
            });

            mp.setOnErrorListener((errMp, what, extra) -> {
                try {
                    errMp.reset();
                    errMp.release();
                } catch (Exception ignored) {
                }
                if (currentPlayer == errMp) {
                    currentPlayer = null;
                }
                playAssetAtIndex(assetPaths, index + 1, interItemDelayMs, onComplete);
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
            playAssetAtIndex(assetPaths, index + 1, interItemDelayMs, onComplete);
        }
    }

    public List<String> buildTimeQueue(Calendar cal) {
        if (is24HourFormat()) {
            return buildTimeQueue24Hour(cal);
        }
        return buildTimeQueue12Hour(cal);
    }

    public List<String> buildTimeQueue24Hour(Calendar cal) {
        String folder = getActiveVoiceFolder();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        List<String> queue = new ArrayList<>();
        if (isIntroPhraseEnabled()) {
            queue.add(folder + "/the time is.mp3");
        }

        if (hour == 0) {
            queue.add(folder + "/0.mp3");
            queue.add(folder + "/hours.mp3");
        } else {
            queue.add(folder + "/" + hour + ".mp3");
            queue.add(folder + "/hours.mp3");
        }

        if (minute > 0) {
            queue.add(folder + "/on.mp3");
            if (minute >= 1 && minute <= 9) {
                queue.add(folder + "/0.mp3");
            }
            queue.add(folder + "/" + minute + ".mp3");
            queue.add(folder + "/minutes.mp3");
        }

        return queue;
    }

    public List<String> buildTimeQueue12Hour(Calendar cal) {
        String folder = getActiveVoiceFolder();
        int hour24 = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);
        int hour12 = cal.get(Calendar.HOUR);
        if (hour12 == 0) {
            hour12 = 12;
        }

        List<String> queue = new ArrayList<>();
        if (isIntroPhraseEnabled()) {
            queue.add(folder + "/the time is.mp3");
        }

        queue.add(folder + "/" + hour12 + ".mp3");
        if (minute == 0) {
            queue.add(folder + "/o'clock.mp3");
        } else {
            queue.add(folder + "/" + minute + ".mp3");
        }

        if (hour24 < 12) {
            queue.add(folder + "/am.mp3");
        } else {
            queue.add(folder + "/pm.mp3");
        }

        return queue;
    }

    public List<String> buildDateQueueRose(Calendar cal) {
        String folder = ROSE_VOICE_FOLDER;
        List<String> queue = new ArrayList<>();

        String dayFile = getDayOfWeekFile(cal.get(Calendar.DAY_OF_WEEK));
        if (!isFullDateMode()) {
            queue.add(folder + "/today is.mp3");
            if (dayFile != null) {
                queue.add(folder + "/" + dayFile);
            }
            return queue;
        }

        queue.add(folder + "/the date is.mp3");
        if (dayFile != null) {
            queue.add(folder + "/" + dayFile);
        }

        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        String ordinalDayFile = getOrdinalDayFile(dayOfMonth);
        if (ordinalDayFile != null) {
            queue.add(folder + "/" + ordinalDayFile);
        }

        String monthFile = getMonthFile(cal.get(Calendar.MONTH));
        if (monthFile != null) {
            queue.add(folder + "/" + monthFile);
        }

        int year = cal.get(Calendar.YEAR);
        appendYearFiles(queue, folder, year);
        return queue;
    }

    private void appendYearFiles(List<String> queue, String folder, int year) {
        int thousands = year / 1000;
        int remainder = year % 1000;
        if (thousands > 0) {
            queue.add(folder + "/" + thousands + ".mp3");
            queue.add(folder + "/thousand.mp3");
        }
        if (remainder > 0) {
            queue.add(folder + "/" + remainder + ".mp3");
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

    private String getOrdinalDayFile(int day) {
        switch (day) {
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

    public void speakCurrentTime(Runnable onComplete) {
        triggerStrongVibrate(false);
        Calendar now = Calendar.getInstance(Locale.getDefault());
        List<String> queue = new ArrayList<>();
        if (isChimeBeforeTimeEnabled()) {
            queue.add(DEFAULT_CHIME_PATH);
        }
        queue.addAll(buildTimeQueue(now));
        if (isCombineTimeAndDate()) {
            queue.addAll(buildDateQueueRose(now));
        }
        long delay = isChimeBeforeTimeEnabled() ? CHIME_GAP_MS : 0L;
        playQueueSeamless(queue, delay, onComplete);
    }

    public void speakCurrentDate(Runnable onComplete) {
        triggerStrongVibrate(false);
        Calendar now = Calendar.getInstance(Locale.getDefault());
        List<String> queue = buildDateQueueRose(now);
        playQueueSeamless(queue, 0L, onComplete);
    }

    public void playAlarmTwiceThenSpeakTime(String alarmAssetPath, Runnable onComplete) {
        triggerStrongVibrate(true);
        Calendar now = Calendar.getInstance(Locale.getDefault());
        List<String> queue = new ArrayList<>();
        String chimePath = (alarmAssetPath != null && !alarmAssetPath.trim().isEmpty())
                ? alarmAssetPath.trim()
                : DEFAULT_CHIME_PATH;
        queue.add(chimePath);
        queue.add(chimePath);
        queue.addAll(buildTimeQueue(now));
        if (isCombineTimeAndDate()) {
            queue.addAll(buildDateQueueRose(now));
        }
        playQueueSeamless(queue, CHIME_GAP_MS, onComplete);
    }
}
