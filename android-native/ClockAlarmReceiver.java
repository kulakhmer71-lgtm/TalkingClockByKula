package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.Calendar;

public class ClockAlarmReceiver extends BroadcastReceiver {

    public static final String PREFS_NAME = "TalkingClockPrefs";

    public static final String KEY_INTERVAL = "intervalMinutes";
    public static final String KEY_CHIME = "chimeEnabled";
    public static final String KEY_CHIME_SOUND = "chimeSound";
    public static final String KEY_TIME_FORMAT = "timeFormat";
    public static final String KEY_SPEECH_STYLE = "speechStyle";
    public static final String KEY_LANGUAGE = "language";
    public static final String KEY_VOICE_PROFILE = "voiceProfile";
    public static final String KEY_ACTIVE_WINDOW_ENABLED = "activeWindowEnabled";
    public static final String KEY_START_HOUR = "startHour";
    public static final String KEY_END_HOUR = "endHour";
    public static final String KEY_APP_VOLUME = "appVolumePercent";

    public static final String KEY_ALARM_ENABLED = "alarmEnabled";
    public static final String KEY_ALARM_SOUND = "alarmSound";
    public static final String KEY_ALARM_TIME = "alarmTime";
    public static final String KEY_ALARM_HOUR = "alarmHour";
    public static final String KEY_ALARM_MINUTE = "alarmMinute";

    public static final String ACTION_PERIODIC_SPEAK = "com.app.talkingclock.ACTION_PERIODIC_SPEAK";
    public static final String ACTION_CUSTOM_ALARM = "com.app.talkingclock.ACTION_CUSTOM_ALARM";

    private static final int REQ_PERIODIC = 1001;
    private static final int REQ_CUSTOM_ALARM = 1002;
    private static final int REQ_SHOW_APP = 1099;

    private static final long ONE_MINUTE_MS = 60_000L;
    private static final long CYCLE_INTERVAL_MS = 10_000L;

    private static final Object ALARM_LOCK = new Object();
    private static Handler activeAlarmHandler;
    private static TimeAudioPlayer activeAlarmPlayer;
    private static PowerManager.WakeLock activeAlarmWakeLock;
    private static BroadcastReceiver activeScreenReceiver;
    private static Context activeScreenReceiverContext;

    public static class TalkingClockForegroundService extends Service {

        private static final String CHANNEL_ID = "talking_clock_bg_channel";
        private static final int NOTIFICATION_ID = 2026;

        public static void startOrUpdate(Context context) {
            if (context == null) {
                return;
            }
            Context appCtx = context.getApplicationContext();
            Intent svcIntent = new Intent(appCtx, TalkingClockForegroundService.class);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(svcIntent);
                } else {
                    appCtx.startService(svcIntent);
                }
            } catch (Throwable ignored) {
            }
        }

        public static void stopService(Context context) {
            if (context == null) {
                return;
            }
            Context appCtx = context.getApplicationContext();
            try {
                appCtx.stopService(new Intent(appCtx, TalkingClockForegroundService.class));
            } catch (Throwable ignored) {
            }
        }

        @Override
        public void onCreate() {
            super.onCreate();
            createNotificationChannel();
            startForeground(NOTIFICATION_ID, buildNotification());
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            createNotificationChannel();
            startForeground(NOTIFICATION_ID, buildNotification());
            return START_STICKY;
        }

        @Nullable
        @Override
        public IBinder onBind(Intent intent) {
            return null;
        }

        private void createNotificationChannel() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    NotificationChannel channel = new NotificationChannel(
                            CHANNEL_ID,
                            "Talking Clock Background",
                            NotificationManager.IMPORTANCE_MIN
                    );
                    channel.setDescription("Keeps talking clock active");
                    channel.setShowBadge(false);
                    nm.createNotificationChannel(channel);
                }
            }
        }

        private Notification buildNotification() {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            int interval = prefs.getInt(KEY_INTERVAL, 60);
            boolean alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false);

            String contentText;
            if (alarmEnabled) {
                contentText = "Alarm active";
            } else if (interval > 0) {
                contentText = "Announcing every " + interval + " min";
            } else {
                contentText = "Running";
            }

            Intent launchIntent = getPackageManager().getLaunchIntentForPackage(getPackageName());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent contentPi = (launchIntent != null)
                    ? PendingIntent.getActivity(this, 0, launchIntent, flags)
                    : null;

            NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Talking Clock")
                    .setContentText(contentText)
                    .setPriority(NotificationCompat.PRIORITY_MIN)
                    .setOngoing(true)
                    .setSilent(true);

            if (contentPi != null) {
                builder.setContentIntent(contentPi);
            }
            return builder.build();
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            return;
        }

        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String action = (intent != null) ? intent.getAction() : null;

        int interval = prefs.getInt(KEY_INTERVAL, 60);
        boolean alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false);

        if (interval > 0 && !Intent.ACTION_SCREEN_ON.equals(action) && !Intent.ACTION_USER_PRESENT.equals(action)) {
            scheduleNextAlarm(appCtx, interval);
        }

        if (interval > 0 || alarmEnabled) {
            try {
                TalkingClockForegroundService.startOrUpdate(appCtx);
            } catch (Throwable ignored) {
            }
        }

        if (Intent.ACTION_SCREEN_ON.equals(action) || Intent.ACTION_USER_PRESENT.equals(action)) {
            synchronized (ALARM_LOCK) {
                if (activeAlarmPlayer != null) {
                    stopActiveCustomAlarm();
                }
            }
            return;
        }

        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:ReceiverLock");
            wakeLock.acquire(75_000L);
        }
        final PowerManager.WakeLock finalWakeLock = wakeLock;

        try {
            if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                if (interval > 0) {
                    scheduleNextAlarm(appCtx, interval);
                }
                if (alarmEnabled) {
                    int[] hm = resolveAlarmHourMinute(prefs);
                    scheduleCustomAlarm(appCtx, hm[0], hm[1]);
                }
                releaseWakeLock(finalWakeLock);
                return;
            }

            if (ACTION_CUSTOM_ALARM.equals(action)) {
                if (alarmEnabled) {
                    int[] hm = resolveAlarmHourMinute(prefs);
                    scheduleCustomAlarm(appCtx, hm[0], hm[1]);

                    boolean isScreenOn = (pm != null) && pm.isInteractive();
                    if (isScreenOn) {
                        releaseWakeLock(finalWakeLock);
                        return;
                    }

                    runOneMinuteCustomAlarm(appCtx, finalWakeLock);
                } else {
                    releaseWakeLock(finalWakeLock);
                }
                return;
            }

            boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);
            boolean activeWindow = prefs.getBoolean(KEY_ACTIVE_WINDOW_ENABLED, false);
            int startHour = prefs.getInt(KEY_START_HOUR, 5);
            int endHour = prefs.getInt(KEY_END_HOUR, 23);

            if (interval > 0) {
                if (isWithinActiveWindow(activeWindow, startHour, endHour)) {
                    playTimeSequence(appCtx, chimeEnabled, () -> releaseWakeLock(finalWakeLock));
                } else {
                    releaseWakeLock(finalWakeLock);
                }
            } else {
                cancelAlarm(appCtx);
                releaseWakeLock(finalWakeLock);
            }
        } catch (Throwable ignored) {
            if (interval > 0) {
                try {
                    scheduleNextAlarm(appCtx, interval);
                } catch (Throwable ignored2) {
                }
            }
            releaseWakeLock(finalWakeLock);
        }
    }

    private static PendingIntent buildShowAppPendingIntent(Context appCtx) {
        Intent showIntent = appCtx.getPackageManager().getLaunchIntentForPackage(appCtx.getPackageName());
        if (showIntent == null) {
            return null;
        }
        int pFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(appCtx, REQ_SHOW_APP, showIntent, pFlags);
    }

    private static void scheduleTrigger(Context appCtx, AlarmManager am, long triggerAt, PendingIntent pi) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            PendingIntent showPi = buildShowAppPendingIntent(appCtx);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAt, showPi), pi);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } else {
            am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        }
    }

    private static int[] resolveAlarmHourMinute(SharedPreferences prefs) {
        if (prefs.contains(KEY_ALARM_TIME)) {
            String raw = prefs.getString(KEY_ALARM_TIME, null);
            if (raw != null && raw.contains(":")) {
                String[] parts = raw.split(":");
                try {
                    int h = Integer.parseInt(parts[0].trim());
                    int m = Integer.parseInt(parts[1].trim());
                    return new int[]{
                            Math.max(0, Math.min(23, h)),
                            Math.max(0, Math.min(59, m))
                    };
                } catch (NumberFormatException ignored) {
                }
            }
        }
        int h = prefs.getInt(KEY_ALARM_HOUR, 7);
        int m = prefs.getInt(KEY_ALARM_MINUTE, 0);
        return new int[]{
                Math.max(0, Math.min(23, h)),
                Math.max(0, Math.min(59, m))
        };
    }

    private static void stopActiveCustomAlarm() {
        synchronized (ALARM_LOCK) {
            if (activeAlarmHandler != null) {
                activeAlarmHandler.removeCallbacksAndMessages(null);
                activeAlarmHandler = null;
            }
            if (activeAlarmPlayer != null) {
                try {
                    activeAlarmPlayer.release();
                } catch (Throwable ignored) {
                }
                activeAlarmPlayer = null;
            }
            if (activeScreenReceiver != null && activeScreenReceiverContext != null) {
                try {
                    activeScreenReceiverContext.unregisterReceiver(activeScreenReceiver);
                } catch (Throwable ignored) {
                }
            }
            activeScreenReceiver = null;
            activeScreenReceiverContext = null;

            if (activeAlarmWakeLock != null) {
                releaseWakeLock(activeAlarmWakeLock);
                activeAlarmWakeLock = null;
            }
        }
    }

    private static void registerScreenStopReceiver(Context appCtx) {
        synchronized (ALARM_LOCK) {
            if (activeScreenReceiver != null) {
                return;
            }
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    String act = intent.getAction();
                    if (Intent.ACTION_SCREEN_ON.equals(act) || Intent.ACTION_USER_PRESENT.equals(act)) {
                        stopActiveCustomAlarm();
                    }
                }
            };

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_USER_PRESENT);

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appCtx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    appCtx.registerReceiver(receiver, filter);
                }
                activeScreenReceiver = receiver;
                activeScreenReceiverContext = appCtx;
            } catch (Throwable ignored) {
            }
        }
    }

    private static void runOneMinuteCustomAlarm(Context appCtx, PowerManager.WakeLock wakeLock) {
        stopActiveCustomAlarm();

        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        String alarmSound = prefs.getString(KEY_ALARM_SOUND, TimeAudioPlayer.ALARM_ROOSTER);
        if (alarmSound == null || alarmSound.trim().isEmpty()) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }
        final String selectedAlarm = alarmSound;

        final long startMs = System.currentTimeMillis();
        final long endMs = startMs + ONE_MINUTE_MS;
        final Handler handler = new Handler(Looper.getMainLooper());
        final TimeAudioPlayer player = new TimeAudioPlayer(appCtx);

        synchronized (ALARM_LOCK) {
            activeAlarmHandler = handler;
            activeAlarmPlayer = player;
            activeAlarmWakeLock = wakeLock;
        }

        registerScreenStopReceiver(appCtx);

        final Runnable finishTask = ClockAlarmReceiver::stopActiveCustomAlarm;

        final Runnable cycleTask = new Runnable() {
            @Override
            public void run() {
                synchronized (ALARM_LOCK) {
                    if (activeAlarmHandler != handler) {
                        return;
                    }
                }

                long now = System.currentTimeMillis();
                if (now >= endMs) {
                    finishTask.run();
                    return;
                }

                player.testAlarmSound(appCtx, selectedAlarm, () -> {
                    synchronized (ALARM_LOCK) {
                        if (activeAlarmHandler != handler) {
                            return;
                        }
                    }
                    if (System.currentTimeMillis() < endMs) {
                        handler.post(() -> {
                            synchronized (ALARM_LOCK) {
                                if (activeAlarmHandler != handler) {
                                    return;
                                }
                            }
                            player.speakCurrentTime(
                                    appCtx,
                                    is24h,
                                    true,
                                    speechStyle,
                                    null
                            );
                        });
                    }
                });

                long nextMs = System.currentTimeMillis() + CYCLE_INTERVAL_MS;
                if (nextMs < endMs) {
                    handler.postDelayed(this, CYCLE_INTERVAL_MS);
                } else {
                    long waitFinal = Math.max(0L, endMs - System.currentTimeMillis());
                    handler.postDelayed(finishTask, waitFinal);
                }
            }
        };

        handler.postDelayed(finishTask, ONE_MINUTE_MS);
        handler.post(cycleTask);
    }

    private static boolean isWithinActiveWindow(boolean activeWindow, int startHour, int endHour) {
        if (!activeWindow) {
            return true;
        }
        int curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (startHour <= endHour) {
            return curHour >= startHour && curHour <= endHour;
        } else {
            return curHour >= startHour || curHour <= endHour;
        }
    }

    private static int parseChimeNumber(String chimeSound) {
        if (chimeSound == null) {
            return 1;
        }
        String digits = chimeSound.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return 1;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    public static void scheduleNextAlarm(Context context, int intervalMinutes) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_PERIODIC_SPEAK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_PERIODIC, intent, flags);
        am.cancel(pi);

        if (intervalMinutes <= 0) {
            return;
        }

        long nowMs = System.currentTimeMillis();
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(nowMs);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);

        int curMin = next.get(Calendar.MINUTE);
        int rem = curMin % intervalMinutes;
        int addMins = (rem == 0) ? intervalMinutes : (intervalMinutes - rem);
        next.add(Calendar.MINUTE, addMins);

        while (next.getTimeInMillis() <= nowMs + 500L) {
            next.add(Calendar.MINUTE, intervalMinutes);
        }

        scheduleTrigger(appCtx, am, next.getTimeInMillis(), pi);
    }

    public static void cancelAlarm(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_PERIODIC_SPEAK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_PERIODIC, intent, flags);
        am.cancel(pi);
    }

    public static void scheduleCustomAlarm(Context context, int hour, int minute) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_ALARM, intent, flags);
        am.cancel(pi);

        long nowMs = System.currentTimeMillis();
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(nowMs);
        target.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
        target.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (target.getTimeInMillis() <= nowMs + 500L) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }

        scheduleTrigger(appCtx, am, target.getTimeInMillis(), pi);
    }

    public static void cancelCustomAlarm(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_ALARM, intent, flags);
        am.cancel(pi);
    }

    public static void playTimeSequence(Context context, boolean withChime, TimeAudioPlayer.OnCompleteListener listener) {
        if (context == null) {
            if (listener != null) listener.onComplete();
            return;
        }
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.mp3");
        int chimeNum = withChime ? parseChimeNumber(chimeSound) : 0;

        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:SequenceWakeLock");
            wakeLock.acquire(30_000L);
        }
        final PowerManager.WakeLock finalWakeLock = wakeLock;

        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.playChimeAndSpeakTime(appCtx, chimeNum, is24h, true, speechStyle, () -> {
            player.release();
            releaseWakeLock(finalWakeLock);
            if (listener != null) {
                listener.onComplete();
            }
        });
    }

    public static void playSingleChime(Context context, String chimeSound) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        int chimeNum = parseChimeNumber(chimeSound);

        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.playChime(appCtx, chimeNum, player::release);
    }

    public static void playCustomAlarmBeat(Context context, TimeAudioPlayer.OnCompleteListener listener) {
        if (context == null) {
            if (listener != null) listener.onComplete();
            return;
        }
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String alarmSound = prefs.getString(KEY_ALARM_SOUND, TimeAudioPlayer.ALARM_ROOSTER);

        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.testAlarmSound(appCtx, alarmSound, () -> {
            player.release();
            if (listener != null) {
                listener.onComplete();
            }
        });
    }

    private static void releaseWakeLock(PowerManager.WakeLock wakeLock) {
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {
        }
    }
}
