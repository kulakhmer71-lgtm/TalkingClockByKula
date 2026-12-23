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
 * Observes hardware volume-key presses through AccessibilityService without
 * consuming them, allowing Android to retain its normal volume behavior.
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

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        player = new TimeAudioPlayer(getApplicationContext());
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_SERVICE_CONNECTED keyFilter=true");
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null || event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0) {
            return false;
        }
        int keyCode = event.getKeyCode();
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            recordVolumePress(true);
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            recordVolumePress(false);
        }
        // Important: do not consume the key. Android must still change volume normally.
        return false;
    }

    private void recordVolumePress(boolean volumeUp) {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        boolean screenInteractive = powerManager == null || powerManager.isInteractive();
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_KEY_EVENT direction="
                + (volumeUp ? "UP" : "DOWN") + " screenInteractive=" + screenInteractive);
        if (volumeUp) {
            downCount = 0;
            if (downReset != null) handler.removeCallbacks(downReset);
            upCount++;
            if (upReset != null) handler.removeCallbacks(upReset);
            upReset = () -> upCount = 0;
            handler.postDelayed(upReset, SEQUENCE_TIMEOUT_MS);
            checkSequence(true);
        } else {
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
