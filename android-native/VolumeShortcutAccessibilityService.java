package com.kula.talkingclock;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Routes hardware volume keys through an active remote-volume MediaSession.
 * Every volume adjustment is forwarded to the phone's normal music stream,
 * while repeated presses can also trigger the user's configured announcement.
 */
public class VolumeShortcutAccessibilityService extends AccessibilityService {
    public static final String KEY_UP_ACTION = "volumeShortcutUpAction";
    public static final String KEY_UP_COUNT = "volumeShortcutUpCount";
    public static final String KEY_DOWN_ACTION = "volumeShortcutDownAction";
    public static final String KEY_DOWN_COUNT = "volumeShortcutDownCount";
    private static final long SEQUENCE_TIMEOUT_MS = 650L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int upCount;
    private int downCount;
    private Runnable upReset;
    private Runnable downReset;
    private TimeAudioPlayer player;
    private PowerManager.WakeLock playbackWakeLock;
    private AudioManager audioManager;
    private MediaSession volumeMediaSession;
    private VolumeProvider volumeProvider;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        player = new TimeAudioPlayer(getApplicationContext());
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        startVolumeMediaSession();
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_SERVICE_CONNECTED mediaSession="
                + (volumeMediaSession != null && volumeMediaSession.isActive()));
    }

    private void startVolumeMediaSession() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.LOLLIPOP) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_SESSION_UNAVAILABLE");
            return;
        }
        try {
            if (audioManager == null) audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (audioManager == null) return;

            volumeMediaSession = new MediaSession(getApplicationContext(), "KulaTalkingClockVolumeKeys");
            volumeMediaSession.setCallback(new MediaSession.Callback() { }, handler);

            final int initialVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            final int maxVolume = Math.max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            volumeProvider = new VolumeProvider(
                    VolumeProvider.VOLUME_CONTROL_RELATIVE, maxVolume, initialVolume) {
                @Override
                public void onAdjustVolume(int direction) {
                    handleVolumeAdjustment(direction);
                }
            };

            volumeMediaSession.setPlaybackToRemote(volumeProvider);
            volumeMediaSession.setActive(true);
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_SESSION_ACTIVE stream=MUSIC");
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_SESSION_FAILED "
                    + error.getClass().getSimpleName());
            releaseVolumeMediaSession();
        }
    }

    private void handleVolumeAdjustment(int direction) {
        if (audioManager == null) audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audioManager == null) return;

        // Preserve the normal hardware-key behavior: each press still changes
        // the phone's media volume and displays Android's standard volume UI.
        if (direction == AudioManager.ADJUST_RAISE || direction == AudioManager.ADJUST_LOWER) {
            try {
                audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
            } catch (Throwable error) {
                ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_FORWARD_FAILED "
                        + error.getClass().getSimpleName());
            }
        }
        if (volumeProvider != null) {
            try {
                volumeProvider.setCurrentVolume(
                        audioManager.getStreamVolume(AudioManager.STREAM_MUSIC));
            } catch (Throwable ignored) { }
        }

        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        boolean screenInteractive = powerManager == null || powerManager.isInteractive();
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_KEY direction=" + direction
                + " screenInteractive=" + screenInteractive);
        if (direction == AudioManager.ADJUST_RAISE) {
            downCount = 0;
            if (downReset != null) handler.removeCallbacks(downReset);
            upCount++;
            if (upReset != null) handler.removeCallbacks(upReset);
            upReset = () -> upCount = 0;
            handler.postDelayed(upReset, SEQUENCE_TIMEOUT_MS);
            checkSequence(true);
        } else if (direction == AudioManager.ADJUST_LOWER) {
            upCount = 0;
            if (upReset != null) handler.removeCallbacks(upReset);
            downCount++;
            if (downReset != null) handler.removeCallbacks(downReset);
            downReset = () -> downCount = 0;
            handler.postDelayed(downReset, SEQUENCE_TIMEOUT_MS);
            checkSequence(false);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { resetSequences(); }

    private void checkSequence(boolean volumeUp) {
        SharedPreferences prefs = getSharedPreferences(TimeAudioPlayer.PREFS_NAME, MODE_PRIVATE);
        String action = prefs.getString(volumeUp ? KEY_UP_ACTION : KEY_DOWN_ACTION, "off");
        int required = prefs.getInt(volumeUp ? KEY_UP_COUNT : KEY_DOWN_COUNT, 2) == 3 ? 3 : 2;
        int current = volumeUp ? upCount : downCount;
        if (current == required && ("time".equals(action) || "date".equals(action))) {
            resetSequences();
            announce(action);
        }
    }

    private void announce(String action) {
        if (player == null) player = new TimeAudioPlayer(getApplicationContext());
        try {
            acquirePlaybackWakeLock();
            TalkingClockForegroundService.startOrUpdate(getApplicationContext());
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_FOREGROUND_START_FAILED "
                    + error.getClass().getSimpleName());
            releasePlaybackWakeLock();
            return;
        }
        player.stop();
        SharedPreferences prefs = getSharedPreferences(TimeAudioPlayer.PREFS_NAME, MODE_PRIVATE);
        if ("time".equals(action)) {
            player.setDiagnosticContext("VOLUME_SHORTCUT_TIME");
            boolean is24Hour = "24h".equals(prefs.getString("timeFormat", "12h"));
            String style = prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS);
            String chime = prefs.getString("chimeSound", "chime1.mp3");
            int chimeNumber = "chime2.mp3".equals(chime) ? 2 : ("chime3.mp3".equals(chime) ? 3 : 1);
            if (!prefs.getBoolean("chimeEnabled", true)) chimeNumber = 0;
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_TIME chime=" + chimeNumber);
            player.playChimeAndSpeakTime(this, chimeNumber, is24Hour, true, style,
                    () -> {
                        TalkingClockForegroundService.stopService(getApplicationContext());
                        releasePlaybackWakeLock();
                    });
        } else {
            player.setDiagnosticContext("VOLUME_SHORTCUT_DATE");
            int mode = TimeAudioPlayer.resolveDateDisplayMode(prefs);
            String chime = prefs.getString("chimeSound", "chime1.mp3");
            int chimeNumber = "chime2.mp3".equals(chime) ? 2 : ("chime3.mp3".equals(chime) ? 3 : 1);
            if (!prefs.getBoolean("chimeEnabled", true)) chimeNumber = 0;
            player.speakCurrentDateWithChime(this, chimeNumber, mode,
                    () -> {
                        TalkingClockForegroundService.stopService(getApplicationContext());
                        releasePlaybackWakeLock();
                    });
        }
    }

    private void acquirePlaybackWakeLock() {
        try {
            PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
            if (powerManager == null) return;
            if (playbackWakeLock != null && playbackWakeLock.isHeld()) playbackWakeLock.release();
            playbackWakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK, getPackageName() + ":VolumeShortcutPlayback");
            playbackWakeLock.setReferenceCounted(false);
            playbackWakeLock.acquire(3 * 60 * 1000L);
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_WAKELOCK_FAILED "
                    + error.getClass().getSimpleName());
        }
    }

    private void releasePlaybackWakeLock() {
        try {
            if (playbackWakeLock != null && playbackWakeLock.isHeld()) playbackWakeLock.release();
        } catch (Throwable ignored) { }
        playbackWakeLock = null;
    }

    private void resetSequences() {
        upCount = 0;
        downCount = 0;
        if (upReset != null) handler.removeCallbacks(upReset);
        if (downReset != null) handler.removeCallbacks(downReset);
        upReset = null;
        downReset = null;
    }

    private void releaseVolumeMediaSession() {
        try {
            if (volumeMediaSession != null) {
                volumeMediaSession.setActive(false);
                volumeMediaSession.release();
            }
        } catch (Throwable ignored) { }
        volumeMediaSession = null;
        volumeProvider = null;
    }

    @Override
    public void onDestroy() {
        resetSequences();
        if (player != null) {
            player.release();
            player = null;
        }
        releasePlaybackWakeLock();
        releaseVolumeMediaSession();
        super.onDestroy();
    }
}
