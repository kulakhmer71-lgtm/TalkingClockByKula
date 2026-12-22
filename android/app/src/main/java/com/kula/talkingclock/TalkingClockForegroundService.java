package com.kula.talkingclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Short-lived foreground service used only while reminder/alarm audio is playing.
 * AlarmManager owns all future scheduling; this service is not a background scheduler.
 */
public class TalkingClockForegroundService extends Service {

    public static final String CHANNEL_ID = "talking_clock_foreground_channel";
    public static final int NOTIFICATION_ID = 1001;
    private static final AtomicInteger ACTIVE_PLAYBACK_REQUESTS = new AtomicInteger(0);

    public static void setBackgroundMode(Context context, boolean enabled) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        Intent intent = new Intent(appContext, TalkingClockForegroundService.class);
        if (enabled) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appContext.startForegroundService(intent);
                } else {
                    appContext.startService(intent);
                }
            } catch (RuntimeException error) {
                throw error;
            }
        } else {
            // Do not tear down the foreground service while a reminder/alarm is
            // actively playing. Its completion callback will decrement the
            // request count and stop the service once playback has finished.
            if (ACTIVE_PLAYBACK_REQUESTS.get() <= 0) {
                appContext.stopService(intent);
            }
        }
    }

    public static void startOrUpdate(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        Intent intent = new Intent(appContext, TalkingClockForegroundService.class);
        ACTIVE_PLAYBACK_REQUESTS.incrementAndGet();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent);
            } else {
                appContext.startService(intent);
            }
        } catch (RuntimeException error) {
            ACTIVE_PLAYBACK_REQUESTS.updateAndGet(value -> Math.max(0, value - 1));
            throw error;
        }
    }

    public static void stopService(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        int remaining = ACTIVE_PLAYBACK_REQUESTS.updateAndGet(value -> Math.max(0, value - 1));
        if (remaining > 0) return;
        boolean backgroundEnabled = appContext
                .getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        if (backgroundEnabled) {
            return;
        }
        appContext.stopService(new Intent(appContext, TalkingClockForegroundService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        // Promote immediately: Android requires this shortly after startForegroundService().
        startForeground(NOTIFICATION_ID, buildNotification());
        ClockAlarmReceiver.addDiagnostic(this, "BACKGROUND SERVICE CREATED and promoted to foreground.");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Background ON keeps this user-visible service alive; OFF uses it only for playback.
        startForeground(NOTIFICATION_ID, buildNotification());
        boolean backgroundEnabled = getSharedPreferences(
                ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        ClockAlarmReceiver.addDiagnostic(this, "BACKGROUND SERVICE STARTED backgroundMode=" + backgroundEnabled + ", restartPolicy=" + (backgroundEnabled ? "START_STICKY" : "START_NOT_STICKY"));
        return backgroundEnabled ? START_STICKY : START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        ClockAlarmReceiver.addDiagnostic(this, "BACKGROUND SERVICE DESTROYED.");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            //noinspection deprecation
            stopForeground(true);
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Talking Clock playback",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Shown only while Talking Clock is playing a reminder or alarm.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildNotification() {
        Intent openAppIntent = new Intent(this, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingIntentFlags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                openAppIntent,
                pendingIntentFlags
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Talking Clock background service")
                .setContentText(getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE)
                        .getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true)
                        ? "Talking Clock is running in the background. Scheduled announcements are enabled."
                        : "Talking Clock is active while an announcement is playing.")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentIntent(pendingIntent)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }
}
