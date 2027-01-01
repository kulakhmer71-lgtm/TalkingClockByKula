package com.kula.talkingclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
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
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.ArrayDeque;

/**
 * Foreground playback service and persistent MediaSession volume-key shortcuts.
 */
public class TimeAssistantForegroundService extends Service {
    public static final String CHANNEL_ID = "time_assistant_foreground_channel";
    private static final String SHORTCUT_CHANNEL_ID = "time_assistant_volume_shortcut_silent_channel";
    public static final int NOTIFICATION_ID = 1001;
    private static final String ACTION_SYNC_VOLUME_SHORTCUTS =
            "com.kula.talkingclock.action.SYNC_VOLUME_SHORTCUTS";
    private static final String EXTRA_VOLUME_SHORTCUT_ACTION = "volumeShortcutAction";
    public static final String KEY_UP_ACTION = "volumeShortcutUpAction";
    public static final String KEY_UP_COUNT = "volumeShortcutUpCount";
    public static final String KEY_DOWN_ACTION = "volumeShortcutDownAction";
    public static final String KEY_DOWN_COUNT = "volumeShortcutDownCount";
    private static final long SEQUENCE_TIMEOUT_MS = 500L;
    private static final long MAX_DOUBLE_PRESS_GAP_MS = 350L;
    private static final long INVALID_SEQUENCE_SUPPRESSION_MS = 650L;
    private static final long MEDIA_SESSION_HEALTH_CHECK_INTERVAL_MS = 60_000L;
    private static final AtomicInteger ACTIVE_PLAYBACK_REQUESTS = new AtomicInteger(0);
    private static volatile boolean volumeShortcutActive = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioManager audioManager;
    private MediaSession volumeMediaSession;
    private int remoteVolumeLevel = 50;
    private TimeAudioPlayer player;
    private PowerManager.WakeLock playbackWakeLock;
    private int pendingCount;
    private int pendingDirection;
    private int pendingRequiredCount;
    private long pendingFirstPressAtMs;
    private long pendingSecondPressGapMs;
    private int suppressedDirection;
    private long suppressDirectionUntilMs;
    private String pendingAction = "off";
    private Runnable pendingReset;
    private Runnable mediaSessionHealthCheck;
    private BroadcastReceiver volumeShortcutScreenReceiver;
    private final ArrayDeque<String> shortcutAnnouncementQueue = new ArrayDeque<>();
    private boolean shortcutAnnouncementPlaying = false;
    private int shortcutPlaybackGeneration = 0;

    public static void syncVolumeShortcutService(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE);
        boolean enabled = isShortcutAction(prefs.getString(KEY_UP_ACTION, "off"))
                || isShortcutAction(prefs.getString(KEY_DOWN_ACTION, "off"));
        boolean backgroundEnabled = prefs.getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        if (!enabled && !backgroundEnabled && ACTIVE_PLAYBACK_REQUESTS.get() <= 0) {
            app.stopService(new Intent(app, TimeAssistantForegroundService.class));
            return;
        }
        Intent intent = new Intent(app, TimeAssistantForegroundService.class);
        intent.setAction(ACTION_SYNC_VOLUME_SHORTCUTS);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(intent);
            else app.startService(intent);
        } catch (RuntimeException error) {
            ClockAlarmReceiver.addDiagnostic(app, "VOLUME_SHORTCUT_SERVICE_SYNC_FAILED " + error.getClass().getSimpleName()
                    + " message=" + String.valueOf(error.getMessage()));
        }
    }

    private static boolean hasConfiguredVolumeShortcuts(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE);
        return isShortcutAction(prefs.getString(KEY_UP_ACTION, "off"))
                || isShortcutAction(prefs.getString(KEY_DOWN_ACTION, "off"));
    }

    private static boolean isShortcutAction(String action) {
        return "time".equals(action) || "date".equals(action);
    }

    private boolean isBackgroundModeEnabled() {
        return getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
    }

    private void removeForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            //noinspection deprecation
            stopForeground(true);
        }
    }

    private void updateForegroundNotification() {
        // A MediaSession shortcut must remain attached to a foreground service even
        // when Background mode is OFF. In that mode buildNotification() uses a
        // silent, minimum-importance notification with no text or actions.
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    public static void setBackgroundMode(Context context, boolean enabled) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        Intent intent = new Intent(appContext, TimeAssistantForegroundService.class);
        if (enabled) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appContext.startForegroundService(intent);
                else appContext.startService(intent);
            } catch (RuntimeException error) {
                throw error;
            }
        } else if (ACTIVE_PLAYBACK_REQUESTS.get() <= 0 && !hasConfiguredVolumeShortcuts(appContext)) {
            appContext.stopService(intent);
        } else {
            // Keep the MediaSession hosted by a foreground service, but switch to
            // the quiet shortcut-only notification while Background mode is OFF.
            intent.setAction(ACTION_SYNC_VOLUME_SHORTCUTS);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appContext.startForegroundService(intent);
                else appContext.startService(intent);
            } catch (RuntimeException error) {
                ClockAlarmReceiver.addDiagnostic(appContext,
                        "VOLUME_SHORTCUT_FOREGROUND_UPDATE_FAILED " + error.getClass().getSimpleName()
                                + " message=" + String.valueOf(error.getMessage()));
            }
        }
    }

    public static void startOrUpdate(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        Intent intent = new Intent(appContext, TimeAssistantForegroundService.class);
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
        if (remaining > 0 || hasConfiguredVolumeShortcuts(appContext)) return;
        boolean backgroundEnabled = appContext
                .getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        if (!backgroundEnabled) {
            appContext.stopService(new Intent(appContext, TimeAssistantForegroundService.class));
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ClockAlarmReceiver.installCrashHandler(this);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        createNotificationChannel();
        // A service launched with startForegroundService() must enter foreground
        // promptly. Remove the notification immediately when Background mode is OFF.
        startForeground(NOTIFICATION_ID, buildNotification());
        registerVolumeShortcutScreenReceiver();
        ClockAlarmReceiver.addDiagnostic(this, "FOREGROUND PLAYBACK SERVICE CREATED.");
    }

    private void registerVolumeShortcutScreenReceiver() {
        if (volumeShortcutScreenReceiver != null) return;
        volumeShortcutScreenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) return;
                String action = intent.getAction();
                boolean screenOff = Intent.ACTION_SCREEN_OFF.equals(action);
                boolean screenOn = Intent.ACTION_SCREEN_ON.equals(action);
                boolean userPresent = Intent.ACTION_USER_PRESENT.equals(action);
                if (!screenOff && !screenOn && !userPresent) return;
                if (!hasConfiguredVolumeShortcuts(TimeAssistantForegroundService.this)) return;

                ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                        "VOLUME_SHORTCUT_DISPLAY_STATE action=" + action
                                + " serviceAlive=true"
                                + " sessionBefore=" + (volumeMediaSession != null && volumeMediaSession.isActive()));
                // Reassert the remote-volume MediaSession at both sides of the
                // display transition. In particular, do this on SCREEN_OFF before
                // the device enters deeper idle states, not only after wake/unlock.
                syncVolumeMediaSessionFromPreferences();
                if (screenOff) {
                    handler.post(() -> {
                        if (hasConfiguredVolumeShortcuts(TimeAssistantForegroundService.this)) {
                            syncVolumeMediaSessionFromPreferences();
                            ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                                    "VOLUME_SHORTCUT_SCREEN_OFF_RESYNC completed=true"
                                            + " sessionActive="
                                            + (volumeMediaSession != null && volumeMediaSession.isActive()));
                        }
                    });
                }
                scheduleMediaSessionHealthCheck();
                ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                        "VOLUME_SHORTCUT_DISPLAY_STATE_SYNC completed=true"
                                + " sessionActive="
                                + (volumeMediaSession != null && volumeMediaSession.isActive()));
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(volumeShortcutScreenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(volumeShortcutScreenReceiver, filter);
            }
            ClockAlarmReceiver.addDiagnostic(this,
                    "VOLUME_SHORTCUT_SCREEN_RECEIVER_REGISTERED=true");
        } catch (RuntimeException error) {
            volumeShortcutScreenReceiver = null;
            ClockAlarmReceiver.addDiagnostic(this,
                    "VOLUME_SHORTCUT_SCREEN_RECEIVER_FAILED "
                            + error.getClass().getSimpleName());
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        updateForegroundNotification();
        syncVolumeMediaSessionFromPreferences();
        scheduleMediaSessionHealthCheck();
        boolean backgroundEnabled = getSharedPreferences(
                ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        ClockAlarmReceiver.addDiagnostic(this, "FOREGROUND SERVICE STARTED backgroundMode="
                + backgroundEnabled + ", volumeShortcutsActive=" + volumeShortcutActive);
        return (backgroundEnabled || volumeShortcutActive) ? START_STICKY : START_NOT_STICKY;
    }

    private void syncVolumeMediaSessionFromPreferences() {
        SharedPreferences prefs = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        boolean enabled = isShortcutAction(prefs.getString(KEY_UP_ACTION, "off"))
                || isShortcutAction(prefs.getString(KEY_DOWN_ACTION, "off"));
        if (enabled) startVolumeMediaSession();
        else if (volumeMediaSession != null || volumeShortcutActive) stopVolumeMediaSession();
    }

    private void startVolumeMediaSession() {
        if (volumeMediaSession == null) {
            volumeMediaSession = new MediaSession(this, "TimeAssistantVolumeShortcuts");
            volumeMediaSession.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                    | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
            volumeMediaSession.setCallback(new MediaSession.Callback() {
                @Override
                public void onPlay() {
                    ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                            "VOLUME_SHORTCUT_MEDIA_SESSION_CALLBACK_PLAY");
                }

                @Override
                public void onPause() {
                    ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                            "VOLUME_SHORTCUT_MEDIA_SESSION_CALLBACK_PAUSE");
                }
            });
            volumeMediaSession.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE)
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f)
                    .build());
            volumeMediaSession.setPlaybackToRemote(new VolumeProvider(
                    VolumeProvider.VOLUME_CONTROL_RELATIVE, 100, remoteVolumeLevel) {
                @Override
                public void onAdjustVolume(int direction) {
                    ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                            "VOLUME_SHORTCUT_MEDIA_PROVIDER_ADJUST direction=" + direction);
                    // Do not publish a remote-volume change for each physical key press.
                    // That update can make Android show its system volume overlay even
                    // when the press sequence is later recognized as a shortcut.
                    // Actual volume changes are replayed only for single/invalid sequences.
                    final long eventAtMs = SystemClock.elapsedRealtime();
                    handler.post(() -> handleMediaVolumeAdjustment(direction, eventAtMs));
                }

                @Override
                public void onSetVolumeTo(int volume) {
                    ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                            "VOLUME_SHORTCUT_MEDIA_PROVIDER_SET volume=" + volume);
                    int previousVolume = remoteVolumeLevel;
                    remoteVolumeLevel = Math.max(0, Math.min(100, volume));
                    setCurrentVolume(remoteVolumeLevel);

                    // Some Android/OEM media routers deliver hardware volume keys
                    // through onSetVolumeTo() instead of onAdjustVolume(). Treat a
                    // real remote-volume change as the equivalent UP/DOWN callback
                    // so the shortcut still works after the screen has been locked.
                    if (remoteVolumeLevel != previousVolume) {
                        final int direction = remoteVolumeLevel > previousVolume ? 1 : -1;
                        final long eventAtMs = SystemClock.elapsedRealtime();
                        ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                                "VOLUME_SHORTCUT_MEDIA_PROVIDER_SET_FALLBACK direction="
                                        + (direction > 0 ? "UP" : "DOWN")
                                        + " previous=" + previousVolume
                                        + " current=" + remoteVolumeLevel);
                        handler.post(() -> handleMediaVolumeAdjustment(direction, eventAtMs));
                    }
                }
            });
            volumeMediaSession.setActive(true);
        }
        // Re-assert remote-volume session state whenever the service synchronizes.
        // Some device builds can leave the MediaSession object allocated but inactive.
        if (volumeMediaSession != null) {
            volumeMediaSession.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE)
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f)
                    .build());
            volumeMediaSession.setActive(true);
        }
        volumeShortcutActive = true;
        ClockAlarmReceiver.addDiagnostic(this,
                "VOLUME_SHORTCUT_MEDIA_SESSION_ACTIVE persistent=true remoteVolume=true"
                        + " active=" + volumeMediaSession.isActive()
                        + " playbackState=PLAYING control=RELATIVE"
                        + " upAction=" + getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                                .getString(KEY_UP_ACTION, "off")
                        + " downAction=" + getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                                .getString(KEY_DOWN_ACTION, "off"));
        if (isBackgroundModeEnabled()) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
        }
    }

    private void scheduleMediaSessionHealthCheck() {
        if (mediaSessionHealthCheck != null) {
            handler.removeCallbacks(mediaSessionHealthCheck);
            mediaSessionHealthCheck = null;
        }
        if (!hasConfiguredVolumeShortcuts(this)) return;

        mediaSessionHealthCheck = new Runnable() {
            @Override
            public void run() {
                if (!hasConfiguredVolumeShortcuts(TimeAssistantForegroundService.this)) {
                    mediaSessionHealthCheck = null;
                    return;
                }

                PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
                boolean deviceIdle = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        && power != null && power.isDeviceIdleMode();
                boolean batteryUnrestricted = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && power != null) {
                    batteryUnrestricted = power.isIgnoringBatteryOptimizations(getPackageName());
                }
                boolean sessionActive = volumeMediaSession != null && volumeMediaSession.isActive();
                ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                        "VOLUME_SHORTCUT_HEALTH serviceAlive=true sessionExists="
                                + (volumeMediaSession != null)
                                + " sessionActive=" + sessionActive
                                + " shortcutsActive=" + volumeShortcutActive
                                + " deviceIdle=" + deviceIdle
                                + " batteryUnrestricted=" + batteryUnrestricted);

                if (volumeMediaSession == null || !sessionActive) {
                    ClockAlarmReceiver.addDiagnostic(TimeAssistantForegroundService.this,
                            "VOLUME_SHORTCUT_MEDIA_SESSION_RECOVERY requested=true reason="
                                    + (volumeMediaSession == null ? "session_missing" : "session_inactive"));
                    startVolumeMediaSession();
                }
                handler.postDelayed(this, MEDIA_SESSION_HEALTH_CHECK_INTERVAL_MS);
            }
        };
        handler.postDelayed(mediaSessionHealthCheck, MEDIA_SESSION_HEALTH_CHECK_INTERVAL_MS);
    }

    private void handleMediaVolumeAdjustment(int direction, long eventAtMs) {
        if (direction == 0) return;
        int audioDirection = direction > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        boolean up = audioDirection == AudioManager.ADJUST_RAISE;
        // Use the time the MediaSession callback arrived, not when the main
        // thread eventually processes it. Screen-off scheduling delays must not
        // turn a valid double press into an apparently slow sequence.
        long now = eventAtMs > 0L ? eventAtMs : SystemClock.elapsedRealtime();

        // Once a sequence is rejected or accepted, ignore same-direction repeats
        // briefly so a held key cannot be interpreted as another double press.
        if (suppressedDirection == audioDirection && now < suppressDirectionUntilMs) {
            replayVolumeChange(audioDirection, 1);
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_REPEAT_SUPPRESSED direction="
                    + (up ? "UP" : "DOWN"));
            return;
        }
        if (now >= suppressDirectionUntilMs) {
            suppressedDirection = 0;
            suppressDirectionUntilMs = 0L;
        }

        SharedPreferences prefs = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        String action = prefs.getString(up ? KEY_UP_ACTION : KEY_DOWN_ACTION, "off");
        if (!isShortcutAction(action)) {
            replayVolumeChange(audioDirection, 1);
            return;
        }

        // A direction change ends the previous sequence; Up and Down never combine.
        if (pendingCount > 0 && pendingDirection != audioDirection) {
            // A direction change ends the previous sequence, but must not
            // automatically reject a valid double press already received.
            finishPendingSequence(true);
        }
        if (pendingCount == 0) {
            pendingDirection = audioDirection;
            pendingAction = action;
            pendingRequiredCount = 2;
            pendingFirstPressAtMs = now;
            pendingSecondPressGapMs = 0L;
        }
        pendingCount++;
        long elapsedFromFirst = now - pendingFirstPressAtMs;
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_ADJUST direction="
                + (up ? "UP" : "DOWN") + " count=" + pendingCount
                + " elapsedFromFirstMs=" + elapsedFromFirst + " required=2");

        // Three or more callbacks are never a shortcut. Treat them as ordinary
        // volume changes and suppress the rest of a held/repeating key sequence.
        if (pendingCount > 2) {
            int count = pendingCount;
            clearPendingSequence();
            suppressDirection(audioDirection, now);
            ClockAlarmReceiver.addDiagnostic(this,
                    "VOLUME_SHORTCUT_MEDIA_SEQUENCE_REJECTED reason=more_than_two count=" + count);
            replayVolumeChange(audioDirection, count);
            return;
        }

        // Android's long-press repeat starts after the initial key-down delay.
        // Only two distinct callbacks close together can qualify as a double press.
        if (pendingCount == 2) {
            pendingSecondPressGapMs = elapsedFromFirst;
            if (pendingSecondPressGapMs > MAX_DOUBLE_PRESS_GAP_MS) {
                int count = pendingCount;
                clearPendingSequence();
                suppressDirection(audioDirection, now);
                ClockAlarmReceiver.addDiagnostic(this,
                        "VOLUME_SHORTCUT_MEDIA_SEQUENCE_REJECTED reason=press_gap_too_long elapsedMs="
                                + elapsedFromFirst);
                replayVolumeChange(audioDirection, count);
                return;
            }

            // Trigger immediately on the second matching callback. Do not wait for
            // a Handler timeout: while the display is off/dozing Android may defer
            // that callback until another hardware volume event wakes the process.
            // The short direction suppression below prevents long-press repeats or
            // a third press from being mistaken for a new shortcut.
            finishPendingSequence(true);
            return;
        }

        if (pendingReset != null) handler.removeCallbacks(pendingReset);
        pendingReset = () -> finishPendingSequence(true);
        handler.postDelayed(pendingReset, SEQUENCE_TIMEOUT_MS);
    }

    private void suppressDirection(int direction, long now) {
        suppressedDirection = direction;
        suppressDirectionUntilMs = now + INVALID_SEQUENCE_SUPPRESSION_MS;
    }

    private void replayPendingVolumeChanges() {
        finishPendingSequence(false);
    }

    private void finishPendingSequence(boolean allowShortcut) {
        int count = pendingCount;
        int direction = pendingDirection;
        int required = pendingRequiredCount;
        String action = pendingAction;
        long firstPressAtMs = pendingFirstPressAtMs;
        long secondPressGapMs = pendingSecondPressGapMs;
        clearPendingSequence();
        if (count <= 0) return;

        long elapsedFromFirst = SystemClock.elapsedRealtime() - firstPressAtMs;
        if (allowShortcut && count == 2 && secondPressGapMs <= MAX_DOUBLE_PRESS_GAP_MS
                && isShortcutAction(action)) {
            suppressDirection(direction, SystemClock.elapsedRealtime());
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_TRIGGER exactCount=2 action="
                    + action + " secondPressGapMs=" + secondPressGapMs
                    + " decisionDelayMs=" + elapsedFromFirst);
            announceVolumeShortcut(action);
            return;
        }
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_SEQUENCE_REJECTED count="
                + count + " required=2 allowShortcut=" + allowShortcut
                + " elapsedFromFirstMs=" + elapsedFromFirst);
        if (count >= 2) suppressDirection(direction, SystemClock.elapsedRealtime());
        replayVolumeChange(direction, count);
    }

    private void replayVolumeChange(int direction, int count) {
        if (audioManager == null) audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audioManager == null) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_REPLAY_FAILED audioManager=null");
            return;
        }
        SharedPreferences prefs = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        String selectedStream = TimeAudioPlayer.normalizeVolumeStream(
                prefs.getString(TimeAudioPlayer.KEY_VOLUME_STREAM, TimeAudioPlayer.VOLUME_MEDIA));
        // Replay volume changes on the same stream selected for app playback.
        int streamType = TimeAudioPlayer.VOLUME_ALARM.equals(selectedStream)
                ? AudioManager.STREAM_ALARM
                : AudioManager.STREAM_MUSIC;
        for (int i = 0; i < count; i++) {
            // Adjust the same Android stream selected for app playback. This
            // avoids changing Media volume while the app is routed to Alarm.
            audioManager.adjustStreamVolume(streamType, direction, AudioManager.FLAG_SHOW_UI);
        }
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_NORMAL_VOLUME_REPLAY stream="
                + selectedStream + " streamType=" + streamType
                + " direction=" + (direction == AudioManager.ADJUST_RAISE ? "UP" : "DOWN")
                + " presses=" + count);
    }

    private void clearPendingSequence() {
        pendingCount = 0;
        pendingDirection = 0;
        pendingRequiredCount = 0;
        pendingFirstPressAtMs = 0L;
        pendingSecondPressGapMs = 0L;
        pendingAction = "off";
        if (pendingReset != null) handler.removeCallbacks(pendingReset);
        pendingReset = null;
    }

    private void announceVolumeShortcut(String action) {
        if (!"time".equals(action) && !"date".equals(action)) return;

        // Match the app buttons' exclusive playback behavior: the newest request
        // replaces any current or pending shortcut announcement.
        shortcutPlaybackGeneration++;
        shortcutAnnouncementQueue.clear();
        if (shortcutAnnouncementPlaying) {
            if (player != null) player.stop();
            shortcutAnnouncementPlaying = false;
            stopService(getApplicationContext());
            releasePlaybackWakeLock();
            ClockAlarmReceiver.addDiagnostic(this,
                    "VOLUME_SHORTCUT_PLAYBACK_REPLACED_BY_NEW_REQUEST action=" + action);
        }

        shortcutAnnouncementQueue.addLast(action);
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_REQUEST action=" + action
                + " policy=LATEST_REQUEST_WINS");
        playNextVolumeShortcutAnnouncement();
    }

    private void playNextVolumeShortcutAnnouncement() {
        if (shortcutAnnouncementPlaying || shortcutAnnouncementQueue.isEmpty()) return;
        final String action = shortcutAnnouncementQueue.removeFirst();
        final int generation = shortcutPlaybackGeneration;
        shortcutAnnouncementPlaying = true;
        if (player == null) player = new TimeAudioPlayer(getApplicationContext());
        try {
            acquirePlaybackWakeLock();
            startOrUpdate(getApplicationContext());
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_PLAYBACK_START_FAILED "
                    + error.getClass().getSimpleName()
                    + " message=" + String.valueOf(error.getMessage()));
            if (generation == shortcutPlaybackGeneration) {
                shortcutAnnouncementPlaying = false;
                releasePlaybackWakeLock();
                stopService(getApplicationContext());
            }
            return;
        }
        SharedPreferences prefs = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_PLAYBACK_START action=" + action
                + " generation=" + generation
                + " remainingQueue=" + shortcutAnnouncementQueue.size());
        if ("time".equals(action)) {
            player.setDiagnosticContext("VOLUME_SHORTCUT_TIME");
            boolean is24Hour = "24h".equals(prefs.getString("timeFormat", "12h"));
            String style = prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS);
            int chimeNumber = getConfiguredChimeNumber(prefs);
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_TIME chime=" + chimeNumber);
            player.playChimeAndSpeakTime(this, chimeNumber, is24Hour, true, style,
                    () -> finishShortcutPlayback(generation));
        } else {
            player.setDiagnosticContext("VOLUME_SHORTCUT_DATE");
            int mode = TimeAudioPlayer.resolveDateDisplayMode(prefs);
            int chimeNumber = getConfiguredChimeNumber(prefs);
            ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_DATE chime=" + chimeNumber);
            player.speakCurrentDateWithChime(this, chimeNumber, mode,
                    () -> finishShortcutPlayback(generation));
        }
    }

    private int getConfiguredChimeNumber(SharedPreferences prefs) {
        if (!prefs.getBoolean("chimeEnabled", true)) return 0;
        String chime = prefs.getString("chimeSound", "chime1.wav");
        if (chime == null) return 1;
        String base = chime.trim().toLowerCase(java.util.Locale.US);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        return "chime2".equals(base) || "2".equals(base) ? 2
                : ("chime3".equals(base) || "3".equals(base) ? 3 : 1);
    }

    private void finishShortcutPlayback(int generation) {
        if (generation != shortcutPlaybackGeneration) {
            ClockAlarmReceiver.addDiagnostic(this,
                    "VOLUME_SHORTCUT_STALE_COMPLETION_IGNORED generation=" + generation
                            + " currentGeneration=" + shortcutPlaybackGeneration);
            return;
        }
        ClockAlarmReceiver.addDiagnostic(this,
                "VOLUME_SHORTCUT_PLAYBACK_COMPLETED generation=" + generation);
        stopService(getApplicationContext());
        releasePlaybackWakeLock();
        shortcutAnnouncementPlaying = false;
        if (!shortcutAnnouncementQueue.isEmpty()) {
            handler.post(this::playNextVolumeShortcutAnnouncement);
        }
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
                    + error.getClass().getSimpleName()
                    + " message=" + String.valueOf(error.getMessage()));
        }
    }

    private void releasePlaybackWakeLock() {
        try {
            if (playbackWakeLock != null && playbackWakeLock.isHeld()) playbackWakeLock.release();
        } catch (Throwable ignored) { }
        playbackWakeLock = null;
    }

    private void stopVolumeMediaSession() {
        if (mediaSessionHealthCheck != null) {
            handler.removeCallbacks(mediaSessionHealthCheck);
            mediaSessionHealthCheck = null;
        }
        replayPendingVolumeChanges();
        if (volumeMediaSession != null) {
            volumeMediaSession.setActive(false);
            volumeMediaSession.release();
            volumeMediaSession = null;
        }
        volumeShortcutActive = false;
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_MEDIA_SESSION_STOPPED shortcutsDisabled=true");
        if (isBackgroundModeEnabled()) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
        }
        boolean backgroundEnabled = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        if (!backgroundEnabled && ACTIVE_PLAYBACK_REQUESTS.get() <= 0) stopSelf();
    }

    @Override
    public void onDestroy() {
        if (volumeShortcutScreenReceiver != null) {
            try { unregisterReceiver(volumeShortcutScreenReceiver); }
            catch (IllegalArgumentException ignored) { }
            volumeShortcutScreenReceiver = null;
        }
        if (mediaSessionHealthCheck != null) handler.removeCallbacks(mediaSessionHealthCheck);
        mediaSessionHealthCheck = null;
        if (pendingReset != null) handler.removeCallbacks(pendingReset);
        clearPendingSequence();
        shortcutAnnouncementQueue.clear();
        shortcutAnnouncementPlaying = false;
        if (volumeMediaSession != null) {
            volumeMediaSession.setActive(false);
            volumeMediaSession.release();
            volumeMediaSession = null;
        }
        volumeShortcutActive = false;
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
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager == null) return;
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Kula Time Assistant playback", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shown while Kula Time Assistant Background mode is enabled.");
            manager.createNotificationChannel(channel);

            NotificationChannel shortcutChannel = new NotificationChannel(
                    SHORTCUT_CHANNEL_ID, "Volume shortcut service", NotificationManager.IMPORTANCE_MIN);
            shortcutChannel.setDescription("Silent service notification required to keep volume shortcuts available.");
            shortcutChannel.setShowBadge(false);
            shortcutChannel.enableLights(false);
            shortcutChannel.enableVibration(false);
            shortcutChannel.setSound(null, null);
            manager.createNotificationChannel(shortcutChannel);
        }
    }

    private Notification buildNotification() {
        boolean backgroundEnabled = isBackgroundModeEnabled();
        String channelId = backgroundEnabled ? CHANNEL_ID : SHORTCUT_CHANNEL_ID;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setVisibility(backgroundEnabled
                        ? NotificationCompat.VISIBILITY_PRIVATE
                        : NotificationCompat.VISIBILITY_SECRET);
        if (backgroundEnabled) {
            Intent openAppIntent = new Intent(this, MainActivity.class);
            openAppIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pendingIntentFlags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openAppIntent, pendingIntentFlags);
            builder.setContentTitle("Kula Time Assistant")
                    .setContentText("Kula Time Assistant is running in the background.")
                    .setContentIntent(pendingIntent);
        } else {
            // Android requires a notification for a foreground service. Keep this
            // notification silent, minimum-importance, text-free, and action-free.
            builder.setPriority(NotificationCompat.PRIORITY_MIN);
        }
        return builder.build();
    }
}
