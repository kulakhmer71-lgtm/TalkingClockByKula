package com.app.talkingclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;\n\nimport java.util.concurrent.atomic.AtomicInteger;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

/**
 * Short-lived foreground service used only while a reminder/alarm is playing.
 * Scheduling is owned by AlarmManager; this service is never kept alive while idle.
 */
public class TalkingClockForegroundService extends Service {

    public static final String CHANNEL_ID = "talking_clock_foreground_channel";
    public static final int NOTIFICATION_ID = 1001;\n    private static final AtomicInteger ACTIVE_PLAYBACK_REQUESTS = new AtomicInteger(0);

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
        int remaining = ACTIVE_PLAYBACK_REQUESTS.updateAndGet(value -> Math.max(0, value - 1));
        if (remaining > 0) return;
        Context appContext = context.getApplicationContext();
        appContext.stopService(new Intent(appContext, TalkingClockForegroundService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        // Promote immediately: Android requires this shortly after startForegroundService().
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Keep the scheduler support service eligible for restart if Android reclaims
        // the process. AlarmManager remains the source of truth for all scheduled events.
        startForeground(NOTIFICATION_ID, buildNotification());
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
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
                .setContentTitle("Talking Clock is speaking")
                .setContentText("Temporary service active during reminder playback")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentIntent(pendingIntent)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }
}
