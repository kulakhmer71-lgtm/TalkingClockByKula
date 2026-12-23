package com.kula.talkingclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Foreground playback service. A MediaSession is activated only for a temporary
 * ten-minute volume-shortcut test window, never restored after reboot.
 */
public class TalkingClockForegroundService extends Service {
    public static final String CHANNEL_ID = "talking_clock_foreground_channel";
    public static final int NOTIFICATION_ID = 1001;
    private static final String ACTION_START_VOLUME_TEST =
            "com.kula.talkingclock.action.START_VOLUME_SHORTCUT_TEST";
    private static final String ACTION_ANNOUNCE_VOLUME_SHORTCUT =
            "com.kula.talkingclock.action.ANNOUNCE_VOLUME_SHORTCUT";
    private static final String EXTRA_VOLUME_SHORTCUT_ACTION = "volumeShortcutAction";
    private static final long VOLUME_TEST_WINDOW_MS = 10L * 60L * 1000L;
    private static final long SEQUENCE_TIMEOUT_MS = 650L;
    private static final AtomicInteger ACTIVE_PLAYBACK_REQUESTS = new AtomicInteger(0);
    private static volatile boolean volumeShortcutTestActive = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioManager audioManager;
    private MediaSession volumeMediaSession;
    private TimeAudioPlayer player;
    private PowerManager.WakeLock playbackWakeLock;
    private int pendingCount;
    private int pendingDirection;
    private int pendingRequiredCount;
    private String pendingAction = "off";
    private Runnable pendingReset;
    private Runnable volumeTestTimeout;

    public static void requestVolumeShortcutAnnouncement(Context context, String action) {
        if (context == null || (!"time".equals(action) && !"date".equals(action))) return;
        Context app = context.getApplicationContext();
        Intent intent = new Intent(app, TalkingClockForegroundService.class);
        intent.setAction(ACTION_ANNOUNCE_VOLUME_SHORTCUT);
        intent.putExtra(EXTRA_VOLUME_SHORTCUT_ACTION, action);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(intent);
            else app.startService(intent);
            ClockAlarmReceiver.addDiagnostic(app, "VOLUME_SHORTCUT_ANNOUNCEMENT_REQUESTED action=" + action);
        } catch (RuntimeException error) {
            ClockAlarmReceiver.addDiagnostic(app, "VOLUME_SHORTCUT_ANNOUNCEMENT_START_FAILED "
                    + error.getClass().getSimpleName());
        }
    }

    public static void startVolumeShortcutTest(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE);
        String up = prefs.getString(VolumeShortcutAccessibilityService.KEY_UP_ACTION, "off");
        String down = prefs.getString(VolumeShortcutAccessibilityService.KEY_DOWN_ACTION, "off");
        if (!isShortcutAction(up) && !isShortcutAction(down)) {
            ClockAlarmReceiver.addDiagnostic(app, "VOLUME_SHORTCUT_TEST_NOT_STARTED no configured action");
            return;
        }
        Intent intent = new Intent(app, TalkingClockForegroundService.class);
        intent.setAction(ACTION_START_VOLUME_TEST);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(intent);
            else app.startService(intent);
        } catch (RuntimeException error) {
            ClockAlarmReceiver.addDiagnostic(app, "VOLUME_SHORTCUT_TEST_START_FAILED " + error.getClass().getSimpleName());
        }
    }

    private static boolean isShortcutAction(String action) {
        return "time".equals(action) || "date".equals(action);
    }

    public static void setBackgroundMode(Context context, boolean enabled) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        Intent intent = new Intent(appContext, TalkingClockForegroundService.class);
        if (enabled) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appContext.startForegroundService(intent);
                else appContext.startService(intent);
            } catch (RuntimeException error) {
                throw error;
            }
        } else if (ACTIVE_PLAYBACK_REQUESTS.get() <= 0 && !volumeShortcutTestActive) {
            appContext.stopService(intent);
        }
    }

    public static void startOrUpdate(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        Intent intent = new Intent(appContext, TalkingClockForegroundService.class);
        ACTIVE_PLAYBACK_REQUESTS.incrementAndGet();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appContext.startForegroundService(intent);
            else appContext.startService(intent);
        } catch (RuntimeException error) {
            ACTIVE_PLAYBACK_REQUESTS.updateAndGet(value -> Math.max(0, value - 1));
            throw error;
        }
    }

    public static void stopService(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        int remaining = ACTIVE_PLAYBACK_REQUESTS.updateAndGet(value -> Math.max(0, value - 1));
        if (remaining > 0 || volumeShortcutTestActive) return;
        boolean backgroundEnabled = appContext
                .getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        if (!backgroundEnabled) {
            appContext.stopService(new Intent(appContext, TalkingClockForegroundService.class));
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification());
        ClockAlarmReceiver.addDiagnostic(this, "FOREGROUND PLAYBACK SERVICE CREATED.");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, buildNotification());
        if (intent != null && ACTION_START_VOLUME_TEST.equals(intent.getAction())) {
            startVolumeMediaSession();
        } else if (intent != null && ACTION_ANNOUNCE_VOLUME_SHORTCUT.equals(intent.getAction())) {
            announceVolumeShortcut(intent.getStringExtra(EXTRA_VOLUME_SHORTCUT_ACTION));
        }
        boolean backgroundEnabled = getSharedPreferences(
                ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        ClockAlarmReceiver.addDiagnostic(this, "FOREGROUND SERVICE STARTED backgroundMode="
                + backgroundEnabled + ", volumeTestActive=" + volumeShortcutTestActive);
        return backgroundEnabled ? START_STICKY : START_NOT_STICKY;
    }

    private void startVolumeMediaSession() {
        if (volumeTestTimeout != null) handler.removeCallbacks(volumeTestTimeout);
        if (volumeMediaSession == null) {
            volumeMediaSession = new MediaSession(this, "TalkingClockVolumeShortcutTest");
            volumeMediaSession.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                    | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
            volumeMediaSession.setPlaybackToRemote(new VolumeProvider(
                    VolumeProvider.VOLUME_CONTROL_RELATIVE, 100, 50) {
                @Override
                public void onAdjustVolume(int direction) {
                    handler.post(() -> handleMediaVolumeAdjustment(direction));
                }
            });
            volumeMediaSession.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE)
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f)
                    .build());
            volumeMediaSession.setActive(true);
        }
        volumeShortcutTestActive = true;
        volumeTestTimeout = this::stopVolumeMediaSession;
        handler.postDelayed(volumeTestTimeout, VOLUME_TEST_WINDOW_MS);
        ClockAlarmReceiver.addDiagnostic(this,
                "VOLUME_SHORTCUT_MEDIA_SESSION_ACTIVE testWindowMinutes=10 remoteVolume=true");
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
    }

    private void handleMediaVolumeAdjustment(int direction) {
        if (direction == 0) return;
        int audioDirection = direction > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        boolean up = audioDirection == AudioManager.ADJUST_RAISE;
        SharedPreferences prefs = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        String action = prefs.getString(up
                ? VolumeShortcutAccessibilityService.KEY_UP_ACTION
                : VolumeShortcutAccessibilityService.KEY_DOWN_ACTION, "off");
        if (!isShortcutAction(action)) {
            replayVolumeChange(audioDirection, 1);
            return;
        }
        int required = prefs.getInt(up
                ? VolumeShortcutAccessibilityService.KEY_UP_COUNT
                : VolumeShortcutAccessibilityService.KEY_DOWN_COUNT, 2) == 3 ? 3 : 2;

        if (pendingCount > 0 && pendingDirection != audioDirection) replayPendingVolumeChanges();
        if (pendingCount == 0) {
            pendingDirection = audioDirection;
            pendingAction = action;
            pendingRequiredCount = required;
        }
        pendingCount++;
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_ADJUST direction="
                + (up ? "UP" : "DOWN") + " count=" + pendingCount
                + " required=" + pendingRequiredCount);
        if (pendingCount >= pendingRequiredCount) {
            String triggeredAction = pendingAction;
            clearPendingSequence();
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_TRIGGER action=" + triggeredAction);
            announceVolumeShortcut(triggeredAction);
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
        if (count > 0) replayVolumeChange(direction, count);
    }

    private void replayVolumeChange(int direction, int count) {
        if (audioManager == null) audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audioManager == null) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_REPLAY_FAILED audioManager=null");
            return;
        }
        for (int i = 0; i < count; i++) {
            // Direct local media-stream adjustment avoids routing the replay back
            // into this MediaSession's remote VolumeProvider.
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
        }
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_NORMAL_VOLUME_REPLAY direction="
                + (direction == AudioManager.ADJUST_RAISE ? "UP" : "DOWN") + " presses=" + count);
    }

    private void clearPendingSequence() {
        pendingCount = 0;
        pendingDirection = 0;
        pendingRequiredCount = 0;
        pendingAction = "off";
        if (pendingReset != null) handler.removeCallbacks(pendingReset);
        pendingReset = null;
    }

    private void announceVolumeShortcut(String action) {
        if (player == null) player = new TimeAudioPlayer(getApplicationContext());
        try {
            acquirePlaybackWakeLock();
            startOrUpdate(getApplicationContext());
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_PLAYBACK_START_FAILED "
                    + error.getClass().getSimpleName());
            releasePlaybackWakeLock();
            return;
        }
        player.stop();
        SharedPreferences prefs = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        if ("time".equals(action)) {
            player.setDiagnosticContext("VOLUME_SHORTCUT_TIME");
            boolean is24Hour = "24h".equals(prefs.getString("timeFormat", "12h"));
            String style = prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS);
            int chimeNumber = getConfiguredChimeNumber(prefs);
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_TIME chime=" + chimeNumber);
            player.playChimeAndSpeakTime(this, chimeNumber, is24Hour, true, style, this::finishShortcutPlayback);
        } else if ("date".equals(action)) {
            player.setDiagnosticContext("VOLUME_SHORTCUT_DATE");
            int mode = TimeAudioPlayer.resolveDateDisplayMode(prefs);
            int chimeNumber = getConfiguredChimeNumber(prefs);
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_DATE chime=" + chimeNumber);
            player.speakCurrentDateWithChime(this, chimeNumber, mode, this::finishShortcutPlayback);
        }
    }

    private int getConfiguredChimeNumber(SharedPreferences prefs) {
        if (!prefs.getBoolean("chimeEnabled", true)) return 0;
        String chime = prefs.getString("chimeSound", "chime1.mp3");
        return "chime2.mp3".equals(chime) ? 2 : ("chime3.mp3".equals(chime) ? 3 : 1);
    }

    private void finishShortcutPlayback() {
        stopService(getApplicationContext());
        releasePlaybackWakeLock();
    }

    private void acquirePlaybackWakeLock() {
        try {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            if (power == null) return;
            if (playbackWakeLock != null && playbackWakeLock.isHeld()) playbackWakeLock.release();
            playbackWakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                    getPackageName() + ":VolumeShortcutMediaPlayback");
            playbackWakeLock.setReferenceCounted(false);
            playbackWakeLock.acquire(3 * 60 * 1000L);
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_WAKELOCK_FAILED "
                    + error.getClass().getSimpleName());
        }
    }

    private void releasePlaybackWakeLock() {
        try {
            if (playbackWakeLock != null && playbackWakeLock.isHeld()) playbackWakeLock.release();
        } catch (Throwable ignored) { }
        playbackWakeLock = null;
    }

    private void stopVolumeMediaSession() {
        replayPendingVolumeChanges();
        if (volumeMediaSession != null) {
            volumeMediaSession.setActive(false);
            volumeMediaSession.release();
            volumeMediaSession = null;
        }
        volumeShortcutTestActive = false;
        volumeTestTimeout = null;
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_SESSION_STOPPED testWindowExpired=true");
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
        boolean backgroundEnabled = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        if (!backgroundEnabled && ACTIVE_PLAYBACK_REQUESTS.get() <= 0) stopSelf();
    }

    @Override
    public void onDestroy() {
        if (volumeTestTimeout != null) handler.removeCallbacks(volumeTestTimeout);
        if (pendingReset != null) handler.removeCallbacks(pendingReset);
        clearPendingSequence();
        if (volumeMediaSession != null) {
            volumeMediaSession.setActive(false);
            volumeMediaSession.release();
            volumeMediaSession = null;
        }
        volumeShortcutTestActive = false;
        if (player != null) {
            player.release();
            player = null;
        }
        releasePlaybackWakeLock();
        ClockAlarmReceiver.addDiagnostic(this, "FOREGROUND SERVICE DESTROYED.");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE);
        else {
            //noinspection deprecation
            stopForeground(true);
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) { return null; }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Talking Clock playback", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shown while Talking Clock is playing audio or testing volume shortcuts.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent openAppIntent = new Intent(this, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pendingIntentFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openAppIntent, pendingIntentFlags);
        boolean backgroundEnabled = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        String status = volumeShortcutTestActive
                ? "Volume shortcut test is active temporarily (up to 10 minutes)."
                : (backgroundEnabled
                    ? "Talking Clock is running in the background. Scheduled announcements are enabled."
                    : "Talking Clock is active while an announcement is playing.");
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Talking Clock Date Reminder by Kula")
                .setContentText(status)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentIntent(pendingIntent)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }
}
