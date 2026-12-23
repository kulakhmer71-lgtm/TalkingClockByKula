package com.kula.talkingclock;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Handles configured volume-key shortcuts exclusively.
 *
 * A configured key is temporarily held while the multi-press window is open.
 * If the shortcut count is reached, the key presses are consumed and only the
 * announcement runs. If the window expires before the shortcut count is
 * reached, the held presses are replayed as ordinary Android volume changes.
 * When a direction is configured OFF, its keys are left to Android directly.
 */
public class VolumeShortcutAccessibilityService extends AccessibilityService {
    public static final String KEY_UP_ACTION = "volumeShortcutUpAction";
    public static final String KEY_UP_COUNT = "volumeShortcutUpCount";
    public static final String KEY_DOWN_ACTION = "volumeShortcutDownAction";
    public static final String KEY_DOWN_COUNT = "volumeShortcutDownCount";
    private static final long SEQUENCE_TIMEOUT_MS = 650L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int pendingCount;
    private int pendingDirection;
    private Runnable pendingReset;
    private TimeAudioPlayer player;
    private PowerManager.WakeLock playbackWakeLock;
    private AudioManager audioManager;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        player = new TimeAudioPlayer(getApplicationContext());
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_SERVICE_CONNECTED keyFilter=true");
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;
        int keyCode = event.getKeyCode();
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false;
        }

        boolean volumeUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP;
        SharedPreferences prefs = getSharedPreferences(TimeAudioPlayer.PREFS_NAME, MODE_PRIVATE);
        String action = prefs.getString(volumeUp ? KEY_UP_ACTION : KEY_DOWN_ACTION, "off");
        boolean shortcutEnabled = "time".equals(action) || "date".equals(action);

        // Unconfigured directions retain Android's immediate native behavior.
        if (!shortcutEnabled) return false;

        // Consume the matching key-up and key-repeat events as part of this
        // configured shortcut sequence; only the initial ACTION_DOWN is counted.
        if (event.getAction() != KeyEvent.ACTION_DOWN) return true;
        if (event.getRepeatCount() != 0) return true;

        int direction = volumeUp ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        recordConfiguredPress(direction, action, prefs.getInt(
                volumeUp ? KEY_UP_COUNT : KEY_DOWN_COUNT, 2) == 3 ? 3 : 2);
        return true;
    }

    private void recordConfiguredPress(int direction, String action, int requiredCount) {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        boolean screenInteractive = powerManager == null || powerManager.isInteractive();

        if (pendingCount > 0 && pendingDirection != direction) {
            // A direction change ends the previous incomplete sequence. Replay
            // those presses as ordinary volume adjustments before starting anew.
            replayPendingVolumeChanges();
        }

        if (pendingCount == 0) pendingDirection = direction;
        pendingCount++;

        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_KEY_EVENT direction="
                + (direction == AudioManager.ADJUST_RAISE ? "UP" : "DOWN")
                + " count=" + pendingCount + " screenInteractive=" + screenInteractive);

        if (pendingCount >= requiredCount) {
            clearPendingSequence();
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_TRIGGER action=" + action);
            announce(action);
            return;
        }

        if (pendingReset != null) handler.removeCallbacks(pendingReset);
        pendingReset = this::replayPendingVolumeChanges;
        handler.postDelayed(pendingReset, SEQUENCE_TIMEOUT_MS);
    }

    private void replayPendingVolumeChanges() {
        int count = pendingCount;
        int direction = pendingDirection;
        clearPendingSequence();
        if (count <= 0) return;

        if (audioManager == null) {
            audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        }
        if (audioManager == null) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_REPLAY_FAILED audioManager=null");
            return;
        }

        // Re-issue the held presses through Android's suggested-volume routing,
        // preserving the normal volume UI and the appropriate active stream.
        for (int i = 0; i < count; i++) {
            audioManager.adjustSuggestedStreamVolume(direction,
                    AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI);
        }
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_NORMAL_VOLUME_REPLAY direction="
                + (direction == AudioManager.ADJUST_RAISE ? "UP" : "DOWN")
                + " presses=" + count);
    }

    private void clearPendingSequence() {
        pendingCount = 0;
        pendingDirection = 0;
        if (pendingReset != null) handler.removeCallbacks(pendingReset);
        pendingReset = null;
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
        clearPendingSequence();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { resetSequences(); }

    @Override
    public void onDestroy() {
        resetSequences();
        if (player != null) {
            player.release();
            player = null;
        }
        releasePlaybackWakeLock();
        super.onDestroy();
    }
}
