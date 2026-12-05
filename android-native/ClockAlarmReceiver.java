package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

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
    public static final String KEY_VOLUME_STREAM = TimeAudioPlayer.KEY_VOLUME_STREAM;
    public static final String KEY_ACTIVE_WINDOW_ENABLED = "activeWindowEnabled";
    public static final String KEY_START_HOUR = "startHour";
    public static final String KEY_END_HOUR = "endHour";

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
    private static final long CYCLE_INTERVAL_MS = 12_000L;

    private static final Object ALARM_LOCK = new Object();
    private static Handler activeAlarmHandler;
    private static TimeAudioPlayer activeAlarmPlayer;
    private static PowerManager.WakeLock activeAlarmWakeLock;
    private static BroadcastReceiver activeScreenReceiver;
    private static Context activeScreenReceiverContext;

    private static boolean isScreenStopAction(String action) {
        return Intent.ACTION_SCREEN_ON.equals(action)
                || Intent.ACTION_SCREEN_OFF.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action);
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

        if (interval > 0 && !isScreenStopAction(action)) {
            scheduleNextAlarm(appCtx, interval);
        }

        if (interval > 0 || alarmEnabled) {
            try {
                TalkingClockForegroundService.startOrUpdate(appCtx);
            } catch (Throwable ignored) {
            }
        }

        if (isScreenStopAction(action)) {
            stopActiveCustomAlarm();
            return;
        }

        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:ReceiverLock");
            wakeLock.acquire(90_000L);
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
                if (isWithinActiveWindow(active
