package com.kula.talkingclock;

import android.Manifest;
import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ClockAlarmReceiver extends BroadcastReceiver {

    public static final String PREFS_NAME = "TalkingClockPrefs";
    private static final String KEY_DIAGNOSTIC_LOG = "diagnosticLog";
    private static final String KEY_DIAGNOSTIC_SEQUENCE = "diagnosticSequence";
    private static final String KEY_DIAGNOSTIC_HOUR_START = "diagnosticHourStart";
    private static final int MAX_DIAGNOSTIC_ROWS = 250;
    private static volatile boolean crashHandlerInstalled = false;
    private static final String EXTRA_SCHEDULED_TRIGGER_AT_EPOCH_MS = "scheduledTriggerAtEpochMs";
    private static long diagnosticSequence = 0L;

    // Short, actionable explanations for common diagnostic failures.
    private static String diagnosticGuidance(String upper, String message, String type) {
        if (!"ERROR".equals(type) && !"WARNING".equals(type)) return "";
        if (upper.contains("EXACT ALARM PERMISSION MISSING") || upper.contains("PERMISSION IS NOT GRANTED"))
            return "DETAIL=ម៉ោងជូនដំណឹងអាចយឺត | CAUSE=មិនទាន់អនុញ្ញាត Exact Alarm | FIX=បើក Alarms & reminders ក្នុង App info";
        if (upper.contains("EXACT SCHEDULING WAS REJECTED"))
            return "DETAIL=ប្រព័ន្ធបដិសេធការកំណត់ម៉ោង | CAUSE=សិទ្ធិ Exact Alarm ឬការកំណត់ប្រព័ន្ធ | FIX=អនុញ្ញាត Exact Alarm ក្នុង App info";
        if (upper.contains("EXACT ALARM FALLBACK FAILED") || upper.contains("UNABLE TO SCHEDULE ALARM"))
            return "DETAIL=មិនអាចកំណត់ម៉ោងជូនដំណឹងបាន | CAUSE=AlarmManager ឬប្រព័ន្ធបដិសេធ | FIX=ពិនិត្យ Exact Alarm និងការរឹតត្បិតថ្ម";
        if (upper.contains("VOLUME_SHORTCUT_SERVICE_SYNC_FAILED") || upper.contains("VOLUME_SHORTCUT_FOREGROUND_UPDATE_FAILED"))
            return "DETAIL=ផ្លូវកាត់សំឡេងមិនអាចចាប់ផ្ដើមបាន | CAUSE=Android បដិសេធសេវាកម្ម | FIX=អនុញ្ញាត Background និងដកការរឹតត្បិតថ្ម";
        if (upper.contains("AUDIO PLAYER IS UNAVAILABLE") || upper.contains("PLAYER=NULL"))
            return "DETAIL=មិនអាចចាក់សំឡេងបាន | CAUSE=កម្មវិធីចាក់សំឡេងមិនទាន់រួចរាល់ | FIX=បិទបើកកម្មវិធីឡើងវិញ ហើយសាកម្ដងទៀត";
        if (upper.contains("TTS") && (upper.contains("NOT FOUND") || upper.contains("NO ENGINE") || upper.contains("LANGUAGE DATA") || upper.contains("NOT INSTALLED")))
            return "DETAIL=មិនអាចអានអត្ថបទបាន | CAUSE=ម៉ាស៊ីន TTS ឬទិន្នន័យភាសាមិនមាន | FIX=ដំឡើង/ជ្រើសរើសម៉ាស៊ីន TTS និងទិន្នន័យភាសា";
        String exception = "";
        int marker = upper.indexOf("EXCEPTION=");
        if (marker >= 0) {
            int start = marker + 10;
            int end = message.indexOf(' ', start);
            exception = message.substring(start, end < 0 ? message.length() : end).trim();
        }
        if (!exception.isEmpty())
            return "DETAIL=មុខងារនេះបរាជ័យ | CAUSE=" + exception + " (មើល RAW) | FIX=ពិនិត្យ SOURCE និងសារកំហុសដើម";
        return "DETAIL=មុខងារនេះមិនបានបញ្ចប់ | CAUSE=មិនទាន់អាចកំណត់បាន | FIX=ពិនិត្យ RAW ហើយសាកល្បងម្ដងទៀត";
    }
    // Wall-clock time is human-readable; elapsedRealtime is monotonic and is
    // suitable for measuring event-to-event delays without clock adjustments.
    private static String classifyDiagnostic(String message) {
        String upper = message == null ? "" : message.toUpperCase(java.util.Locale.US);
        String source = "UNKNOWN";
        int sourceAt = upper.indexOf("SOURCE=");
        if (sourceAt >= 0) {
            int start = sourceAt + "SOURCE=".length();
            int end = start;
            while (end < message.length() && message.charAt(end) != '|' 
                    && message.charAt(end) != ',' && !Character.isWhitespace(message.charAt(end))) end++;
            if (end > start) source = message.substring(start, end).trim();
        } else if (upper.contains("ACTION=")) {
            int start = upper.indexOf("ACTION=") + "ACTION=".length();
            int end = start;
            while (end < message.length() && message.charAt(end) != ',' 
                    && !Character.isWhitespace(message.charAt(end))) end++;
            if (end > start) source = message.substring(start, end).trim();
        } else if (upper.contains("VOLUME_SHORTCUT")) {
            source = "VOLUME_SHORTCUT";
        } else if (upper.contains("MANUAL_TEST")) {
            source = "MANUAL_TEST";
        } else if (upper.contains("FOREGROUND SERVICE") || upper.contains("APP LIFECYCLE")) {
            source = "APP_OR_SERVICE_LIFECYCLE";
        } else if (upper.contains("EXACT ALARM") || upper.contains("NEXT PERIODIC ALARM")) {
            source = "ALARM_SCHEDULER";
        } else if (upper.contains("DIAGNOSTIC LOG VIEWED")) {
            source = "LOG_VIEW";
        }

        String origin = "UNKNOWN";
        String normalizedSource = source.toUpperCase(java.util.Locale.US);
        if (normalizedSource.startsWith("MANUAL_TEST")
                || normalizedSource.startsWith("ANNOUNCE_TIME")
                || normalizedSource.startsWith("ANNOUNCE_DATE")
                || normalizedSource.startsWith("VOLUME_SHORTCUT")
                || "LOG_VIEW".equals(normalizedSource)
                || upper.contains("SETTINGS_USER_CHANGE")) {
            origin = "USER_ACTION";
        } else if (normalizedSource.contains("PERIODIC")
                || normalizedSource.contains("SCHEDULED")
                || normalizedSource.contains("CUSTOM_ALARM")
                || normalizedSource.contains("CUSTOM_TTS")
                || normalizedSource.contains("BATTERY")
                || normalizedSource.contains("ALARM_SCHEDULER")
                || upper.contains("ALARM RECEIVED")) {
            origin = "AUTOMATIC";
        } else if ("APP_OR_SERVICE_LIFECYCLE".equals(normalizedSource)
                || upper.contains("RECEIVER ENTER")
                || upper.contains("FOREGROUND")) {
            origin = "SYSTEM";
        }

        String type = "EVENT";
        if (upper.contains("ERROR") || upper.contains("FAILED")
                || upper.contains("FAILURE") || upper.contains("REJECTED")
                || upper.contains("EXCEPTION") || upper.contains("CRASH")
                || upper.contains("UNABLE TO")) {
            type = "ERROR";
        } else if (upper.contains("WARNING") || upper.contains("FALLBACK")
                || upper.contains("PERMISSION MISSING")) {
            type = "WARNING";
        }

        String feature = "GENERAL";
        if (upper.contains("VOLUME_SHORTCUT") || upper.contains("MEDIA_SESSION")) {
            feature = "VOLUME_SHORTCUT";
        } else if (upper.contains("AUDIO") || upper.contains("TTS") || upper.contains("CHIME")
                || upper.contains("SPEAK") || upper.contains("PLAYBACK") || upper.contains("VIBRATION")) {
            feature = "AUDIO_TTS";
        } else if (upper.contains("BATTERY")) {
            feature = "BATTERY_REMINDER";
        } else if (upper.contains("CUSTOM_TTS_REMINDER") || upper.contains("REMINDER")) {
            feature = "REMINDERS";
        } else if (upper.contains("CUSTOM_ALARM") || upper.contains("ALARM_RING")
                || upper.contains("ALARM SCHEDULE") || upper.contains("ALARM RECEIVED")) {
            feature = "ALARMS";
        } else if (upper.contains("PERIODIC") || upper.contains("SCHEDULED_DATE")
                || upper.contains("DATE SCHEDULE")) {
            feature = "SCHEDULES";
        } else if (upper.contains("BACKGROUND") || upper.contains("FOREGROUND SERVICE")) {
            feature = "BACKGROUND_SERVICE";
        } else if (upper.contains("EXACT ALARM") || upper.contains("SCHEDUL")) {
            feature = "ALARM_SCHEDULER";
        } else if (upper.contains("SETTINGS")) {
            feature = "SETTINGS";
        } else if (upper.contains("PERMISSION")) {
            feature = "PERMISSIONS";
        } else if (upper.contains("APP LIFECYCLE") || upper.contains("RECEIVER ENTER")) {
            feature = "APP_LIFECYCLE";
        }

        String stage = "EVENT";
        if (upper.contains("FAILED") || upper.contains("ERROR") || upper.contains("REJECTED")) stage = "FAILED";
        else if (upper.contains("COMPLETED") || upper.contains("COMPLETE")) stage = "COMPLETED";
        else if (upper.contains("START")) stage = "START";
        else if (upper.contains("SCHEDULED") || upper.contains("SCHEDULE")) stage = "SCHEDULED";
        else if (upper.contains("RECEIVED") || upper.contains("RECEIVER ENTER")) stage = "RECEIVED";
        else if (upper.contains("AUTO_STOP") || upper.contains("AUTO STOP")) stage = "AUTO_STOP";
        else if (upper.contains("REPEAT")) stage = "REPEAT";
        else if (upper.contains("DESTROYED") || upper.contains("STOPPED")) stage = "STOPPED";
        else if (upper.contains("CREATED")) stage = "CREATED";

        String guidance = diagnosticGuidance(upper, message, type);
        return "TYPE=" + type + " | FEATURE=" + feature + " | ORIGIN=" + origin
                + " | SOURCE=" + source + " | STAGE=" + stage
                + (guidance.isEmpty() ? "" : " | " + guidance) + " | RAW=" + message;
    }

    private static long getDiagnosticHourStart(long now) {
        Calendar hour = Calendar.getInstance();
        hour.setTimeInMillis(now);
        hour.set(Calendar.MINUTE, 0);
        hour.set(Calendar.SECOND, 0);
        hour.set(Calendar.MILLISECOND, 0);
        return hour.getTimeInMillis();
    }

    private static String diagnosticSystemSnapshot(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String version = "?";
        int targetSdk = 0;
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            version = info.versionName == null ? "?" : info.versionName;
            targetSdk = info.applicationInfo != null ? info.applicationInfo.targetSdkVersion : 0;
        } catch (Exception ignored) { }

        String manufacturer = Build.MANUFACTURER == null ? "?" : Build.MANUFACTURER;
        String model = Build.MODEL == null ? "?" : Build.MODEL;
        String release = Build.VERSION.RELEASE == null ? "?" : Build.VERSION.RELEASE;
        String locale = context.getResources().getConfiguration().getLocales().isEmpty()
                ? "?" : context.getResources().getConfiguration().getLocales().get(0).toLanguageTag();
        String timezone = java.util.TimeZone.getDefault().getID();

        boolean exactAlarm = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                exactAlarm = alarmManager != null && alarmManager.canScheduleExactAlarms();
            } catch (Exception ignored) { exactAlarm = false; }
        }
        boolean notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean batteryUnrestricted = true;
        boolean powerSave = false;
        boolean screenInteractive = true;
        try {
            PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (power != null) {
                batteryUnrestricted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                        || power.isIgnoringBatteryOptimizations(context.getPackageName());
                powerSave = power.isPowerSaveMode();
                screenInteractive = power.isInteractive();
            }
        } catch (Exception ignored) { }

        String memory = "?";
        try {
            ActivityManager activityManager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (activityManager != null) {
                ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
                activityManager.getMemoryInfo(memoryInfo);
                long availableMb = memoryInfo.availMem / (1024L * 1024L);
                memory = "ramAvailMB=" + availableMb + "/low=" + (memoryInfo.lowMemory ? "yes" : "no");
            }
            Runtime runtime = Runtime.getRuntime();
            long heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
            long heapMaxMb = runtime.maxMemory() / (1024L * 1024L);
            memory += "/heap=" + heapUsedMb + "/" + heapMaxMb + "MB";
        } catch (Exception ignored) { }

        String battery = "?";
        try {
            Intent state = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (state != null) {
                int level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int percent = (level >= 0 && scale > 0) ? Math.round(level * 100f / scale) : -1;
                int status = state.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                String charging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL) ? "yes" : "no";
                battery = (percent >= 0 ? percent + "%" : "?") + "/charging=" + charging;
            }
        } catch (Exception ignored) { }

        String background = prefs.getBoolean(KEY_BACKGROUND_ENABLED, true) ? "ON" : "OFF";
        int interval = prefs.getInt(KEY_INTERVAL, 60);
        String timeFormat = prefs.getString(KEY_TIME_FORMAT, "12h");
        String language = prefs.getString(KEY_LANGUAGE, "system");
        String voice = prefs.getString(KEY_VOICE_PROFILE, "default");
        boolean chime = prefs.getBoolean(KEY_CHIME, true);
        boolean vibrate = prefs.getBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, true);
        boolean alarm = prefs.getBoolean(KEY_ALARM_ENABLED, false);
        boolean dateSchedule = prefs.getBoolean(KEY_DATE_SCHEDULE_ENABLED, false);

        return "APP version=" + version + " targetSdk=" + targetSdk
                + " | DEVICE=" + manufacturer + "/" + model + " Android=" + release
                + " sdk=" + Build.VERSION.SDK_INT + " | LOCALE=" + locale + " tz=" + timezone
                + " | STATE background=" + background + " intervalMin=" + interval
                + " time=" + timeFormat + " lang=" + language + " voice=" + voice
                + " chime=" + (chime ? "ON" : "OFF") + " vibrate=" + (vibrate ? "ON" : "OFF")
                + " alarm=" + (alarm ? "ON" : "OFF") + " dateSchedule=" + (dateSchedule ? "ON" : "OFF")
                + " | ACCESS exactAlarm=" + (exactAlarm ? "OK" : "NO")
                + " notifications=" + (notifications ? "OK" : "NO")
                + " batteryUnrestricted=" + (batteryUnrestricted ? "YES" : "NO")
                + " powerSave=" + (powerSave ? "ON" : "OFF")
                + " screen=" + (screenInteractive ? "ON" : "OFF")
                + " battery=" + battery + " " + memory;
    }

    private static String buildDiagnosticRow(long now, long elapsedMs, long sequence, String message) {
        String stamp = new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.getDefault())
                .format(new java.util.Date(now));
        return stamp + " | epochMs=" + now + " | uptimeMs=" + elapsedMs
                + " | eventSeq=" + sequence + " | " + classifyDiagnostic(message) + "\n";
    }

    /** Capture fatal app crashes while preserving Android's normal crash handler. */
    public static void installCrashHandler(Context context) {
        if (context == null || crashHandlerInstalled) return;
        synchronized (ClockAlarmReceiver.class) {
            if (crashHandlerInstalled) return;
            Context app = context.getApplicationContext();
            Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
                try {
                    Throwable root = error;
                    int causeDepth = 0;
                    while (root != null && root.getCause() != null && root.getCause() != root && causeDepth++ < 5) {
                        root = root.getCause();
                    }
                    StringBuilder detail = new StringBuilder("CRASH thread=")
                            .append(thread == null ? "?" : thread.getName())
                            .append(" exception=").append(root == null ? "Unknown" : root.getClass().getSimpleName());
                    if (root != null && root.getStackTrace() != null && root.getStackTrace().length > 0) {
                        detail.append(" at=").append(root.getStackTrace()[0]);
                        StackTraceElement[] frames = root.getStackTrace();
                        for (int i = 1; i < Math.min(frames.length, 4); i++) {
                            detail.append(" > ").append(frames[i]);
                        }
                    }
                    addDiagnostic(app, detail.toString());
                } catch (Throwable ignored) { }
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(10);
                }
            });
            crashHandlerInstalled = true;
        }
    }

    public static synchronized void addDiagnostic(Context context, String message) {
        if (context == null || message == null) return;
        try {
            Context appContext = context.getApplicationContext();
            SharedPreferences p = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            if (message.length() > 1200) message = message.substring(0, 1200) + "...";
            long now = System.currentTimeMillis();
            long hourStart = getDiagnosticHourStart(now);
            boolean newHour = p.getLong(KEY_DIAGNOSTIC_HOUR_START, -1L) != hourStart;
            String old = newHour ? "" : p.getString(KEY_DIAGNOSTIC_LOG, "");
            long elapsedMs = SystemClock.elapsedRealtime();
            long sequence = newHour ? 0L : Math.max(diagnosticSequence,
                    p.getLong(KEY_DIAGNOSTIC_SEQUENCE, 0L));
            StringBuilder sessionRows = new StringBuilder();
            if (newHour) {
                sequence++;
                Calendar hour = Calendar.getInstance();
                hour.setTimeInMillis(hourStart);
                String hourLabel = new java.text.SimpleDateFormat("yyyy-MM-dd HH:00", java.util.Locale.getDefault())
                        .format(hour.getTime());
                sessionRows.append(buildDiagnosticRow(now, elapsedMs, sequence,
                        "NEW HOURLY LOG session=" + hourLabel));
                sequence++;
                sessionRows.append(buildDiagnosticRow(now, elapsedMs, sequence,
                        "SYSTEM SNAPSHOT " + diagnosticSystemSnapshot(appContext)));
            }
            sequence++;
            diagnosticSequence = sequence;
            String row = buildDiagnosticRow(now, elapsedMs, sequence, message);
            StringBuilder keep = new StringBuilder();
            String[] rows = (old + sessionRows + row).split("\n");
            for (String existing : rows) {
                if (existing == null || existing.trim().isEmpty()) continue;
                try {
                    int marker = existing.indexOf(" | epochMs=");
                    long eventTime;
                    if (marker >= 0) {
                        int valueStart = marker + " | epochMs=".length();
                        int valueEnd = existing.indexOf(" |", valueStart);
                        eventTime = Long.parseLong(existing.substring(valueStart, valueEnd));
                    } else {
                        java.util.Date parsed = new java.text.SimpleDateFormat(
                                "yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.getDefault())
                                .parse(existing.substring(0, Math.min(23, existing.length())));
                        if (parsed == null) continue;
                        eventTime = parsed.getTime();
                    }
                    if (eventTime >= now - 60L * 60L * 1000L && eventTime <= now + 60_000L) {
                        String retainedRow = (existing.startsWith("TYPE=") || existing.contains(" | TYPE="))
                                ? existing : classifyDiagnostic(existing);
                        keep.append(retainedRow).append("\n");
                    }
                } catch (Exception ignoredRow) {
                    // Discard malformed/undated rows so they cannot bypass the one-hour retention window.
                }
            }
            String[] retainedRows = keep.toString().split("\\n");
            if (retainedRows.length > MAX_DIAGNOSTIC_ROWS) {
                StringBuilder limited = new StringBuilder();
                for (int i = retainedRows.length - MAX_DIAGNOSTIC_ROWS; i < retainedRows.length; i++) {
                    if (!retainedRows[i].isEmpty()) limited.append(retainedRows[i]).append("\n");
                }
                keep = limited;
            }
            p.edit()
                    .putLong(KEY_DIAGNOSTIC_SEQUENCE, sequence)
                    .putLong(KEY_DIAGNOSTIC_HOUR_START, hourStart)
                    .putString(KEY_DIAGNOSTIC_LOG, keep.toString())
                    .apply();
        } catch (Exception ignored) { }
    }

    public static synchronized String getDiagnostics(Context context) {
        if (context == null) return "";
        addDiagnostic(context, "DIAGNOSTIC LOG VIEWED");
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_DIAGNOSTIC_LOG, "");
    }

    /**
     * Clear only the log snapshot that was copied. If new events arrive while
     * the clipboard is being updated, preserve those events as the next session.
     */
    public static synchronized void clearDiagnostics(Context context) {
        if (context == null) return;
        try {
            Context appContext = context.getApplicationContext();
            diagnosticSequence = 0L;
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(KEY_DIAGNOSTIC_LOG, "")
                    .putLong(KEY_DIAGNOSTIC_SEQUENCE, 0L)
                    .putLong(KEY_DIAGNOSTIC_HOUR_START, -1L)
                    .apply();
        } catch (Exception ignored) { }
    }

    public static synchronized boolean clearDiagnosticsAfterCopy(Context context, String copiedLog) {
        if (context == null) return false;
        try {
            Context appContext = context.getApplicationContext();
            SharedPreferences p = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String current = p.getString(KEY_DIAGNOSTIC_LOG, "");
            String snapshot = copiedLog == null ? "" : copiedLog;
            if (current.equals(snapshot)) {
                diagnosticSequence = 0L;
                p.edit()
                        .putString(KEY_DIAGNOSTIC_LOG, "")
                        .putLong(KEY_DIAGNOSTIC_SEQUENCE, 0L)
                        .putLong(KEY_DIAGNOSTIC_HOUR_START, -1L)
                        .apply();
                return true;
            }
            if (!snapshot.isEmpty() && current.startsWith(snapshot)) {
                String remaining = current.substring(snapshot.length());
                p.edit().putString(KEY_DIAGNOSTIC_LOG, remaining).apply();
                return remaining.isEmpty();
            }
            // The log changed in a way that cannot be safely separated.
            // Keep everything rather than risk losing diagnostic events.
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static final String KEY_INTERVAL = "intervalMinutes";
    public static final String KEY_BACKGROUND_ENABLED = "backgroundEnabled";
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
    public static final String KEY_CUSTOM_ALARMS_JSON = "customAlarmsJson";
    public static final String EXTRA_CUSTOM_ALARM_ID = "customAlarmId";

    public static final String KEY_DATE_SCHEDULE_HOUR = "dateScheduleHour";
    public static final String KEY_DATE_SCHEDULE_MINUTE = "dateScheduleMinute";
    public static final String KEY_DATE_SCHEDULE_TIMES_PER_DAY = "dateScheduleTimesPerDay";
    public static final String KEY_DATE_SCHEDULE_ENABLED = "dateScheduleEnabled";
    public static final String KEY_DATE_SCHEDULE_MODE = "dateScheduleMode";
    public static final String KEY_DATE_SCHEDULE_DAYS_MASK = "dateScheduleDaysMask";
    public static final String KEY_DATE_SCHEDULE_MANUAL_TIMES = "dateScheduleManualTimes";

    public static final String KEY_CUSTOM_REMINDERS_JSON = "customTtsRemindersJson";
    public static final String KEY_BATTERY_REMINDERS_JSON = "unlimitedBatteryRemindersJson";
    public static final String KEY_TRIGGERED_BATTERY_LEVELS = "triggeredBatteryLevels";

    public static final String ACTION_PERIODIC_SPEAK = "com.kula.talkingclock.ACTION_PERIODIC_SPEAK";
    public static final String ACTION_CUSTOM_ALARM = "com.kula.talkingclock.ACTION_CUSTOM_ALARM";
    public static final String ACTION_SCHEDULED_DATE = "com.kula.talkingclock.ACTION_SCHEDULED_DATE";
    public static final String ACTION_CUSTOM_TTS_REMINDER = "com.kula.talkingclock.ACTION_CUSTOM_TTS_REMINDER";
    public static final String ACTION_BATTERY_CHECK = "com.kula.talkingclock.ACTION_BATTERY_CHECK";

    private static final int REQ_PERIODIC = 1001;
    private static final int REQ_CUSTOM_ALARM = 1002;
    private static final int REQ_CUSTOM_ALARM_BASE = 2000;
    private static final int REQ_SCHEDULED_DATE = 1003;
    private static final int REQ_CUSTOM_TTS_REMINDER = 1004;
    private static final int REQ_BATTERY_CHECK = 1005;
    private static final int REQ_SHOW_APP = 1099;

    private static final long ONE_MINUTE_MS = 60_000L;
    private static final long CYCLE_INTERVAL_MS = 12_000L;

    private static final Object CUSTOM_REMINDER_LOCK = new Object();
    private static final Object CUSTOM_ALARM_CLAIM_LOCK = new Object();
    private static final Object ALARM_LOCK = new Object();
    private static Handler activeAlarmHandler;
    private static TimeAudioPlayer activeAlarmPlayer;
    private static PowerManager.WakeLock activeAlarmWakeLock;
    private static BroadcastReceiver activeScreenReceiver;
    private static Context activeScreenReceiverContext;
    private static boolean activeAlarmStartedWithScreenOn;
    private static final long ALARM_REPEAT_GAP_MS = 100L;
    private static final long ALARM_RING_DURATION_MS = 60_000L;

    private static final Object BATTERY_LOCK = new Object();
    private static BroadcastReceiver dynamicBatteryReceiver;
    private static Context dynamicBatteryReceiverContext;
    private static TimeAudioPlayer activeBatteryAlertPlayer;

    public static class CustomAlarmItem {
        public final String id;
        public final int hour;
        public final int minute;
        public final int daysMask;
        public final boolean enabled;

        public CustomAlarmItem(String id, int hour, int minute, int daysMask, boolean enabled) {
            this.id = (id == null || id.trim().isEmpty()) ? java.util.UUID.randomUUID().toString() : id.trim();
            this.hour = Math.max(0, Math.min(23, hour));
            this.minute = Math.max(0, Math.min(59, minute));
            this.daysMask = daysMask & 0x7F;
            this.enabled = enabled;
        }
    }

    public static List<CustomAlarmItem> loadCustomAlarms(SharedPreferences prefs) {
        List<CustomAlarmItem> out = new ArrayList<>();
        if (prefs == null) return out;
        if (!prefs.contains(KEY_CUSTOM_ALARMS_JSON)) {
            if (prefs.getBoolean(KEY_ALARM_ENABLED, false)) {
                int[] hm = resolveAlarmHourMinute(prefs);
                out.add(new CustomAlarmItem("legacy_alarm", hm[0], hm[1], 0x7F, true));
            }
            return out;
        }
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_ALARMS_JSON, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new CustomAlarmItem(
                        o.optString("id", "alarm_" + i),
                        o.optInt("hour", 7),
                        o.optInt("minute", 0),
                        o.optInt("daysMask", 0x7F),
                        o.optBoolean("enabled", true)
                ));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void saveCustomAlarms(Context context, SharedPreferences prefs, List<CustomAlarmItem> items) {
        if (context == null || prefs == null) return;
        for (CustomAlarmItem old : loadCustomAlarms(prefs)) {
            cancelCustomAlarmById(context, old.id);
        }
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (CustomAlarmItem item : items) {
                if (item == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", item.id);
                    o.put("hour", item.hour);
                    o.put("minute", item.minute);
                    o.put("daysMask", item.daysMask);
                    o.put("enabled", item.enabled);
                    arr.put(o);
                } catch (Throwable ignored) {
                }
            }
        }
        prefs.edit().putString(KEY_CUSTOM_ALARMS_JSON, arr.toString())
                .putBoolean(KEY_ALARM_ENABLED, false).apply();
        scheduleAllCustomAlarms(context);
    }

    public static boolean hasEnabledCustomAlarms(SharedPreferences prefs) {
        for (CustomAlarmItem item : loadCustomAlarms(prefs)) {
            if (item != null && item.enabled && item.daysMask != 0) return true;
        }
        return false;
    }

    public static void scheduleAllCustomAlarms(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        for (CustomAlarmItem item : loadCustomAlarms(prefs)) {
            if (item != null && item.enabled && item.daysMask != 0) {
                scheduleNextCustomAlarm(appCtx, item);
            } else if (item != null) {
                cancelCustomAlarmById(appCtx, item.id);
            }
        }
        cancelCustomAlarm(appCtx);
    }

    private static int requestCodeForCustomAlarm(String id) {
        return REQ_CUSTOM_ALARM_BASE + (id == null ? 0 : (id.hashCode() & 0x3FFFFFFF));
    }

    private static PendingIntent customAlarmPendingIntent(Context appCtx, String id) {
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_ALARM);
        intent.setData(Uri.parse("talkingclock://custom-alarm/" + Uri.encode(id)));
        intent.putExtra(EXTRA_CUSTOM_ALARM_ID, id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(appCtx, requestCodeForCustomAlarm(id), intent, flags);
    }

    private static void cancelCustomAlarmById(Context context, String id) {
        if (context == null || id == null || id.trim().isEmpty()) return;
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = customAlarmPendingIntent(appCtx, id);
        am.cancel(pi);
        pi.cancel();
    }

    private static boolean isCustomAlarmDueNow(CustomAlarmItem item, SharedPreferences prefs) {
        if (item == null || !item.enabled || prefs == null) return false;

        Calendar now = Calendar.getInstance();
        int bit = 1 << (now.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY);
        int currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int scheduledMinute = item.hour * 60 + item.minute;

        // Inexact alarms may be delivered well after their target time. Accept a
        // delayed delivery for the same scheduled day instead of dropping it after 5 minutes.
        if ((item.daysMask & bit) == 0 || currentMinute < scheduledMinute) {
            return false;
        }

        String todayKey = now.get(Calendar.YEAR) + "_" + now.get(Calendar.DAY_OF_YEAR)
                + "_" + scheduledMinute;
        String claimKey = "customAlarmLastFired_" + item.id;
        synchronized (CUSTOM_ALARM_CLAIM_LOCK) {
            if (todayKey.equals(prefs.getString(claimKey, ""))) {
                return false;
            }
            // Persist before playback so duplicate broadcasts cannot start the
            // same alarm twice. A changed alarm time has a distinct daily claim.
            return prefs.edit().putString(claimKey, todayKey).commit();
        }
    }

    private static void scheduleNextCustomAlarm(Context context, CustomAlarmItem item) {
        if (context == null || item == null) return;
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = customAlarmPendingIntent(appCtx, item.id);
        am.cancel(pi);
        if (!item.enabled || item.daysMask == 0) return;

        long nowMs = System.currentTimeMillis();
        Calendar now = Calendar.getInstance();
        Calendar candidate = (Calendar) now.clone();
        for (int offset = 0; offset <= 7; offset++) {
            candidate.setTimeInMillis(now.getTimeInMillis());
            candidate.add(Calendar.DAY_OF_YEAR, offset);
            int bit = 1 << (candidate.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY);
            if ((item.daysMask & bit) == 0) continue;
            candidate.set(Calendar.HOUR_OF_DAY, item.hour);
            candidate.set(Calendar.MINUTE, item.minute);
            candidate.set(Calendar.SECOND, 0);
            candidate.set(Calendar.MILLISECOND, 0);
            if (candidate.getTimeInMillis() > nowMs + 500L) {
                scheduleTrigger(appCtx, am, candidate.getTimeInMillis(), pi);
                return;
            }
        }
    }

    public static class CustomTtsReminderItem {
        public final String id;
        public final int hour;
        public final int minute;
        public final String message;
        public final String language;
        public final boolean enabled;

        public CustomTtsReminderItem(String id, int hour, int minute, String message, String language, boolean enabled) {
            this.id = id;
            this.hour = Math.max(0, Math.min(23, hour));
            this.minute = Math.max(0, Math.min(59, minute));
            this.message = (message != null) ? message : "";
            this.language = (language != null && !language.trim().isEmpty()) ? language.trim() : TimeAudioPlayer.TTS_LANG_AUTO;
            this.enabled = enabled;
        }
    }

    public static class BatteryReminderItem {
        public final String id;
        public final int percentage;
        public final String message;
        public final String language;
        public final boolean enabled;

        public BatteryReminderItem(String id, int percentage, String message, String language, boolean enabled) {
            this.id = id;
            this.percentage = Math.max(1, Math.min(100, percentage));
            this.message = (message != null) ? message : "";
            this.language = (language != null && !language.trim().isEmpty()) ? language.trim() : TimeAudioPlayer.TTS_LANG_AUTO;
            this.enabled = enabled;
        }
    }

    public static List<CustomTtsReminderItem> loadCustomReminders(SharedPreferences prefs) {
        List<CustomTtsReminderItem> out = new ArrayList<>();
        if (prefs == null) return out;
        String raw = prefs.getString(KEY_CUSTOM_REMINDERS_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "rem_" + i);
                int h = o.optInt("hour", 8);
                int m = o.optInt("minute", 0);
                String msg = o.optString("message", "");
                String lang = o.optString("language", TimeAudioPlayer.TTS_LANG_AUTO);
                boolean en = o.optBoolean("enabled", true);
                out.add(new CustomTtsReminderItem(id, h, m, msg, lang, en));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void saveCustomReminders(SharedPreferences prefs, List<CustomTtsReminderItem> items) {
        if (prefs == null) return;
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (CustomTtsReminderItem item : items) {
                if (item == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", item.id);
                    o.put("hour", item.hour);
                    o.put("minute", item.minute);
                    o.put("message", item.message);
                    o.put("language", item.language);
                    o.put("enabled", item.enabled);
                    arr.put(o);
                } catch (Throwable ignored) {
                }
            }
        }
        prefs.edit().putString(KEY_CUSTOM_REMINDERS_JSON, arr.toString()).apply();
    }

    public static List<BatteryReminderItem> loadBatteryReminders(SharedPreferences prefs) {
        List<BatteryReminderItem> out = new ArrayList<>();
        if (prefs == null) return out;
        String raw = prefs.getString(KEY_BATTERY_REMINDERS_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "bat_" + i);
                int pct = o.optInt("percentage", 20);
                String msg = o.optString("message", "");
                String lang = o.optString("language", TimeAudioPlayer.TTS_LANG_AUTO);
                boolean en = o.optBoolean("enabled", true);
                out.add(new BatteryReminderItem(id, pct, msg, lang, en));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void saveBatteryReminders(SharedPreferences prefs, List<BatteryReminderItem> items) {
        if (prefs == null) return;
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (BatteryReminderItem item : items) {
                if (item == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", item.id);
                    o.put("percentage", item.percentage);
                    o.put("message", item.message);
                    o.put("language", item.language);
                    o.put("enabled", item.enabled);
                    arr.put(o);
                } catch (Throwable ignored) {
                }
            }
        }
        prefs.edit().putString(KEY_BATTERY_REMINDERS_JSON, arr.toString()).apply();
    }

    public static void ensureBatteryMonitoringRegistered(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        synchronized (BATTERY_LOCK) {
            // Do not keep receiving battery broadcasts when the user has no active
            // battery reminders. This avoids needless work while the app is idle.
            if (!hasEnabledBatteryReminders(prefs)) {
                if (dynamicBatteryReceiver != null && dynamicBatteryReceiverContext != null) {
                    try {
                        dynamicBatteryReceiverContext.unregisterReceiver(dynamicBatteryReceiver);
                    } catch (IllegalArgumentException ignored) {
                    } catch (Throwable ignored) {
                    }
                }
                dynamicBatteryReceiver = null;
                dynamicBatteryReceiverContext = null;
                cancelBatteryCheck(appCtx);
                return;
            }

            scheduleBatteryCheck(appCtx);
            if (dynamicBatteryReceiver != null) {
                return;
            }

            BroadcastReceiver br = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent != null && Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                        SharedPreferences currentPrefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                        handleBatteryChanged(appCtx, currentPrefs, intent);
                    }
                }
            };
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            try {
                Intent sticky = appCtx.registerReceiver(br, filter);
                dynamicBatteryReceiver = br;
                dynamicBatteryReceiverContext = appCtx;
                if (sticky != null) {
                    handleBatteryChanged(appCtx, prefs, sticky);
                }
            } catch (Throwable ignored) {
                dynamicBatteryReceiver = null;
                dynamicBatteryReceiverContext = null;
            }
        }
    }

    private static boolean isScreenStopAction(String action) {
        // Stop a ringing alarm when the user wakes or unlocks the phone.
        // Do not stop it merely because the display turns off.
        return Intent.ACTION_SCREEN_ON.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action);
    }

    private static boolean isPeriodicCoincidingWithAlarm(SharedPreferences prefs) {
        if (prefs == null) return false;

        Calendar now = Calendar.getInstance();
        int curHour = now.get(Calendar.HOUR_OF_DAY);
        int curMin = now.get(Calendar.MINUTE);
        int todayBit = 1 << (now.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY);

        // Preserve the legacy single-alarm compatibility path.
        if (prefs.getBoolean(KEY_ALARM_ENABLED, false)) {
            int[] alarmHm = resolveAlarmHourMinute(prefs);
            if (curHour == alarmHm[0] && curMin == alarmHm[1]) {
                return true;
            }
        }

        // Custom alarms are stored separately and disable the legacy flag.
        // Suppress the periodic announcement when any enabled custom alarm
        // is scheduled for this same minute, avoiding overlapping audio.
        int currentMinute = curHour * 60 + curMin;
        for (CustomAlarmItem item : loadCustomAlarms(prefs)) {
            if (item != null && item.enabled && (item.daysMask & todayBit) != 0
                    && item.hour * 60 + item.minute == currentMinute) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            return;
        }

        Context appCtx = context.getApplicationContext();
        installCrashHandler(appCtx);
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String action = (intent != null) ? intent.getAction() : null;
        boolean backgroundEnabled = prefs.getBoolean(KEY_BACKGROUND_ENABLED, true);
        // Background OFF disables the persistent idle service, not user-scheduled alarms.
        // AlarmManager must still be allowed to wake this receiver for a configured announcement.
        if (isScreenStopAction(action)) {
            stopActiveCustomAlarm();
            if (Intent.ACTION_SCREEN_ON.equals(action)) {
                String upAction = prefs.getString(TimeAssistantForegroundService.KEY_UP_ACTION, "off");
                String downAction = prefs.getString(TimeAssistantForegroundService.KEY_DOWN_ACTION, "off");
                if ("time".equals(upAction) || "date".equals(upAction)
                        || "time".equals(downAction) || "date".equals(downAction)) {
                    TimeAssistantForegroundService.syncVolumeShortcutService(appCtx);
                    addDiagnostic(appCtx, "VOLUME_SHORTCUT_SCREEN_ON_RESYNC requested=true");
                }
            }
            return;
        }

        if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
            handleBatteryChanged(appCtx, prefs, intent);
            return;
        }

        if (ACTION_BATTERY_CHECK.equals(action)) {
            if (hasEnabledBatteryReminders(prefs)) {
                Intent stickyBattery = appCtx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (stickyBattery != null) {
                    handleBatteryChanged(appCtx, prefs, stickyBattery);
                }
                scheduleBatteryCheck(appCtx);
            } else {
                cancelBatteryCheck(appCtx);
            }
            return;
        }

        // Acquire the CPU wake lock as soon as a scheduled alarm reaches this
        // receiver. This minimizes app-side work before playback when the display
        // is off; AlarmManager delivery itself is still controlled by Android.
        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TimeAssistant:ReceiverLock");
            wakeLock.acquire(90_000L);
        }
        final PowerManager.WakeLock finalWakeLock = wakeLock;
        boolean screenInteractive = pm != null && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH
                ? pm.isInteractive() : pm.isScreenOn());
        boolean deviceIdle = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && pm != null && pm.isDeviceIdleMode();
        AlarmManager diagnosticAlarmManager =
                (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        boolean exactAlarmAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || (diagnosticAlarmManager != null && diagnosticAlarmManager.canScheduleExactAlarms());
        addDiagnostic(appCtx, "RECEIVER ENTER action=" + action
                + ", screenInteractive=" + screenInteractive
                + ", deviceIdle=" + deviceIdle
                + ", exactAlarmAllowed=" + exactAlarmAllowed);

        int interval = prefs.getInt(KEY_INTERVAL, 60);
        android.util.Log.i("ClockAlarmReceiver",
                "Received action=" + action + ", backgroundMode=" + backgroundEnabled
                        + ", intervalMinutes=" + interval + ". Scheduled alarms are independent of Background Mode.");
        if (ACTION_PERIODIC_SPEAK.equals(action) && intent != null
                && intent.hasExtra(EXTRA_SCHEDULED_TRIGGER_AT_EPOCH_MS)) {
            long scheduledAt = intent.getLongExtra(EXTRA_SCHEDULED_TRIGGER_AT_EPOCH_MS, 0L);
            long receivedAt = System.currentTimeMillis();
            addDiagnostic(appCtx, "ALARM RECEIVED action=" + action
                    + ", backgroundMode=" + backgroundEnabled + ", intervalMinutes=" + interval
                    + ", scheduledAtEpochMs=" + scheduledAt
                    + ", receivedAtEpochMs=" + receivedAt
                    + ", deliveryDelayMs=" + (receivedAt - scheduledAt));
        } else {
            addDiagnostic(appCtx, "ALARM RECEIVED action=" + action
                    + ", backgroundMode=" + backgroundEnabled + ", intervalMinutes=" + interval);
        }
        boolean alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false);
        int dateTimesPerDay = Math.max(0, Math.min(24, prefs.getInt(KEY_DATE_SCHEDULE_TIMES_PER_DAY, 0)));
        int dateStartHour = Math.max(0, Math.min(23, prefs.getInt(KEY_DATE_SCHEDULE_HOUR, 8)));
        int dateStartMin = Math.max(0, Math.min(55, prefs.getInt(KEY_DATE_SCHEDULE_MINUTE, 0)));
        boolean dateScheduleEnabled = prefs.getBoolean(KEY_DATE_SCHEDULE_ENABLED, false);
        int dateScheduleDaysMask = prefs.getInt(KEY_DATE_SCHEDULE_DAYS_MASK, 0) & 0x7F;
        String dateScheduleManualTimes = prefs.getString(KEY_DATE_SCHEDULE_MANUAL_TIMES, "");
        boolean dateScheduleHasTimes = "manual".equals(prefs.getString(KEY_DATE_SCHEDULE_MODE, "auto"))
                ? (dateScheduleManualTimes != null && !dateScheduleManualTimes.trim().isEmpty())
                : dateTimesPerDay > 0;
        boolean hasEnabledCustomReminders = hasEnabledCustomReminders(prefs);
        boolean hasEnabledBatteryReminders = hasEnabledBatteryReminders(prefs);

        if (hasEnabledBatteryReminders) {
            ensureBatteryMonitoringRegistered(appCtx);
        }

        // Re-arm the next aligned interval immediately, before any TTS/audio work.
        // This keeps the 15/30/45/60-minute cycle independent of playback success
        // and independent of the in-app Background toggle.
        boolean lifecycleResyncAction = Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action));

        if (interval > 0 && !isScreenStopAction(action)
                && !ACTION_SCHEDULED_DATE.equals(action)
                && !ACTION_CUSTOM_TTS_REMINDER.equals(action)
                && !lifecycleResyncAction) {
            scheduleNextAlarm(appCtx, interval);
        }

        // Do not keep a foreground service alive while the clock is idle.
        // Start it only for the short period in which audio is actually playing.

        try {
            if (Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                    || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        && AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action))) {
                if (interval > 0) scheduleNextAlarm(appCtx, interval);
                scheduleAllCustomAlarms(appCtx);
                if (dateScheduleEnabled && dateScheduleHasTimes && dateScheduleDaysMask != 0) {
                    scheduleNextDateAnnouncement(appCtx, dateStartHour, dateStartMin, dateTimesPerDay, dateScheduleDaysMask, "manual".equals(prefs.getString(KEY_DATE_SCHEDULE_MODE, "auto")) ? dateScheduleManualTimes : "");
                } else {
                    cancelDateAnnouncement(appCtx);
                }
                scheduleNextCustomTtsReminder(appCtx);
                KhmerObservanceReminder.scheduleAll(appCtx);
                releaseWakeLock(finalWakeLock);
                return;
            }

            if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                try {
                    TimeAssistantForegroundService.syncVolumeShortcutService(appCtx);
                } catch (Throwable ignored) {
                }
                if (prefs.getBoolean(KEY_BACKGROUND_ENABLED, true)) {
                    try {
                        TimeAssistantForegroundService.setBackgroundMode(appCtx, true);
                    } catch (Throwable ignored) {
                    }
                }
                if (interval > 0) {
                    scheduleNextAlarm(appCtx, interval);
                }
                scheduleAllCustomAlarms(appCtx);
                if (dateScheduleEnabled && dateScheduleHasTimes && dateScheduleDaysMask != 0) {
                    scheduleNextDateAnnouncement(appCtx, dateStartHour, dateStartMin, dateTimesPerDay, dateScheduleDaysMask, "manual".equals(prefs.getString(KEY_DATE_SCHEDULE_MODE, "auto")) ? dateScheduleManualTimes : "");
                } else {
                    cancelDateAnnouncement(appCtx);
                }
                scheduleNextCustomTtsReminder(appCtx);
                releaseWakeLock(finalWakeLock);
                return;
            }

            if (ACTION_SCHEDULED_DATE.equals(action)) {
                if (dateScheduleEnabled && dateScheduleHasTimes && dateScheduleDaysMask != 0) {
                    scheduleNextDateAnnouncement(appCtx, dateStartHour, dateStartMin, dateTimesPerDay, dateScheduleDaysMask);
                    boolean chimeEnabled = prefs.getBoolean(KEY_CHIME, true);
                    boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
                    String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
                    String chimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.wav");
                    int chimeNum = chimeEnabled ? parseChimeNumber(chimeSound) : 0;

                    startPlaybackService(appCtx);
                    TimeAudioPlayer combinedPlayer = new TimeAudioPlayer(appCtx);
                    combinedPlayer.setDiagnosticContext("SCHEDULED_DATE");
                    addDiagnostic(appCtx, "SOURCE=SCHEDULED_DATE | START");
                    combinedPlayer.playChimeAndSpeakTime(appCtx, chimeNum, is24h, true, speechStyle, true, () -> {
                        addDiagnostic(appCtx, "SOURCE=SCHEDULED_DATE | COMPLETED");
                        combinedPlayer.release();
                        stopPlaybackService(appCtx);
                        releaseWakeLock(finalWakeLock);
                    });
                } else {
                    cancelDateAnnouncement(appCtx);
                    releaseWakeLock(finalWakeLock);
                }
                return;
            }

            if (ACTION_CUSTOM_TTS_REMINDER.equals(action)) {
                scheduleNextCustomTtsReminder(appCtx);
                List<CustomTtsReminderItem> dueItems = collectDueCustomRemindersNow(prefs);
                addDiagnostic(appCtx, "SOURCE=CUSTOM_TTS_REMINDER | DUE_COUNT=" + dueItems.size());
                if (dueItems.isEmpty()) {
                    releaseWakeLock(finalWakeLock);
                } else {
                    startPlaybackService(appCtx);
                    speakCustomReminderQueueSequential(appCtx, dueItems, 0, () -> {
                        stopPlaybackService(appCtx);
                        releaseWakeLock(finalWakeLock);
                    });
                }
                return;
            }

            if (ACTION_CUSTOM_ALARM.equals(action)) {
                String customId = (intent != null) ? intent.getStringExtra(EXTRA_CUSTOM_ALARM_ID) : null;
                if (customId != null && !customId.trim().isEmpty()) {
                    CustomAlarmItem matched = null;
                    for (CustomAlarmItem item : loadCustomAlarms(prefs)) {
                        if (item != null && customId.equals(item.id)) {
                            matched = item;
                            break;
                        }
                    }
                    if (matched != null && matched.enabled) {
                        scheduleNextCustomAlarm(appCtx, matched);
                        if (isCustomAlarmDueNow(matched, prefs)) {
                            runOneMinuteCustomAlarm(appCtx, finalWakeLock);
                        } else {
                            releaseWakeLock(finalWakeLock);
                        }
                    } else {
                        releaseWakeLock(finalWakeLock);
                    }
                } else if (alarmEnabled) {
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
                if (isPeriodicCoincidingWithAlarm(prefs)) {
                    addDiagnostic(appCtx, "SOURCE=PERIODIC_ANNOUNCEMENT | SKIPPED reason=custom_alarm_collision");
                    releaseWakeLock(finalWakeLock);
                } else if (isWithinActiveWindow(activeWindow, startHour, endHour)) {
                    addDiagnostic(appCtx, "PERIODIC PLAYBACK START requested; screenInteractive="
                            + screenInteractive + ", deviceIdle=" + deviceIdle);
                    startPlaybackService(appCtx);
                    String selectedChimeSound = prefs.getString(KEY_CHIME_SOUND, "chime1.wav");
                    playTimeSequence(appCtx, chimeEnabled, selectedChimeSound, () -> {
                        stopPlaybackService(appCtx);
                        releaseWakeLock(finalWakeLock);
                    });
                } else {
                    addDiagnostic(appCtx, "SOURCE=PERIODIC_ANNOUNCEMENT | SKIPPED reason=outside_active_window");
                    releaseWakeLock(finalWakeLock);
                }
            } else {
                addDiagnostic(appCtx, "SOURCE=PERIODIC_ANNOUNCEMENT | SKIPPED reason=interval_disabled");
                cancelAlarm(appCtx);
                releaseWakeLock(finalWakeLock);
            }
        } catch (Throwable error) {
            android.util.Log.e("ClockAlarmReceiver", "Receiver processing failed for action=" + action, error);
            addDiagnostic(appCtx, "ERROR receiver processing failed action=" + action
                    + " exception=" + error.getClass().getSimpleName()
                    + " message=" + String.valueOf(error.getMessage()));
            if (interval > 0) {
                try {
                    scheduleNextAlarm(appCtx, interval);
                } catch (Throwable rescheduleError) {
                    addDiagnostic(appCtx, "ERROR receiver recovery reschedule failed exception="
                            + rescheduleError.getClass().getSimpleName()
                            + " message=" + String.valueOf(rescheduleError.getMessage()));
                }
            }
            stopPlaybackService(appCtx);
            releaseWakeLock(finalWakeLock);
        }
    }

    private static void startPlaybackService(Context context) {
        try {
            TimeAssistantForegroundService.startOrUpdate(context);
        } catch (Throwable error) {
            android.util.Log.e("ClockAlarmReceiver", "Unable to start foreground playback service.", error);
            addDiagnostic(context, "ERROR foreground playback service start failed exception="
                    + error.getClass().getSimpleName()
                    + " message=" + String.valueOf(error.getMessage()));
        }
    }

    private static void stopPlaybackService(Context context) {
        try {
            if (context == null) return;
            // Stop only the temporary playback service. AlarmManager entries are
            // independent and remain scheduled for the next reminder or announcement.
            TimeAssistantForegroundService.stopService(context.getApplicationContext());
        } catch (Throwable error) {
            android.util.Log.e("ClockAlarmReceiver", "Unable to stop playback foreground service.", error);
        }
    }

    private static boolean hasEnabledCustomReminders(SharedPreferences prefs) {
        for (CustomTtsReminderItem item : loadCustomReminders(prefs)) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // ACTION_BATTERY_CHANGED is only delivered to a dynamic receiver while the process lives.
    // This inexact wakeup alarm provides a process-independent fallback check.
    private static void scheduleBatteryCheck(Context context) {
        if (context == null) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_BATTERY_CHECK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_BATTERY_CHECK, intent, flags);
        long triggerAt = SystemClock.elapsedRealtime() + 15L * 60L * 1000L;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
            }
        } catch (SecurityException ignored) {
            // Best-effort battery check; never interrupt other alarms.
        }
    }

    private static void cancelBatteryCheck(Context context) {
        if (context == null) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(context, ClockAlarmReceiver.class);
        intent.setAction(ACTION_BATTERY_CHECK);
        int flags = PendingIntent.FLAG_NO_CREATE;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, REQ_BATTERY_CHECK, intent, flags);
        if (pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }

    private static boolean hasEnabledBatteryReminders(SharedPreferences prefs) {
        for (BatteryReminderItem item : loadBatteryReminders(prefs)) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static List<CustomTtsReminderItem> collectDueCustomRemindersNow(SharedPreferences prefs) {
        List<CustomTtsReminderItem> due = new ArrayList<>();
        if (prefs == null) {
            return due;
        }

        Calendar now = Calendar.getInstance();
        int currentMinuteOfDay = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        String todayKey = now.get(Calendar.YEAR) + "_" + now.get(Calendar.DAY_OF_YEAR);

        // Alarm delivery can be delayed by Android. Collect all reminders due
        // earlier today, not only those matching the exact current minute.
        // Persist each reminder's daily claim before speaking so duplicate
        // broadcasts cannot announce the same reminder twice.
        synchronized (CUSTOM_REMINDER_LOCK) {
            SharedPreferences.Editor editor = prefs.edit();
            Set<String> claimedKeys = new HashSet<>();
            for (CustomTtsReminderItem item : loadCustomReminders(prefs)) {
                if (item == null || !item.enabled || item.message.trim().isEmpty()) {
                    continue;
                }

                int reminderMinuteOfDay = item.hour * 60 + item.minute;
                if (reminderMinuteOfDay > currentMinuteOfDay) {
                    continue;
                }

                String reminderId = (item.id != null && !item.id.trim().isEmpty())
                        ? item.id.trim() : ("rem_" + reminderMinuteOfDay);
                String lastFiredKey = "customReminderLastFired_" + reminderId;
                if (claimedKeys.contains(lastFiredKey)
                        || todayKey.equals(prefs.getString(lastFiredKey, ""))) {
                    continue;
                }

                claimedKeys.add(lastFiredKey);
                editor.putString(lastFiredKey, todayKey);
                due.add(item);
            }

            if (!due.isEmpty() && !editor.commit()) {
                // If the daily de-duplication state cannot be persisted, do
                // not risk repeatedly speaking the same reminders.
                return new ArrayList<>();
            }
        }
        return due;
    }

    private static void speakCustomReminderQueueSequential(
            Context appCtx,
            List<CustomTtsReminderItem> items,
            int idx,
            Runnable onAllDone
    ) {
        if (items == null || idx >= items.size()) {
            if (onAllDone != null) {
                onAllDone.run();
            }
            return;
        }
        CustomTtsReminderItem item = items.get(idx);
        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        synchronized (BATTERY_LOCK) {
            activeBatteryAlertPlayer = player;
        }
        player.speakCustomReminderText(appCtx, item.message, item.language, () -> {
            player.release();
            synchronized (BATTERY_LOCK) {
                if (activeBatteryAlertPlayer == player) {
                    activeBatteryAlertPlayer = null;
                }
            }
            speakCustomReminderQueueSequential(appCtx, items, idx + 1, onAllDone);
        });
    }

    private static void handleBatteryChanged(Context appCtx, SharedPreferences prefs, Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);

        boolean isCharging = (plugged != 0)
                || (status == BatteryManager.BATTERY_STATUS_CHARGING)
                || (status == BatteryManager.BATTERY_STATUS_FULL);

        if (level < 0 || scale <= 0) {
            addDiagnostic(appCtx, "WARNING SOURCE=BATTERY_REMINDER | invalid battery reading level=" + level + " scale=" + scale);
            return;
        }
        int pct = (level * 100) / scale;

        if (isCharging) {
            prefs.edit().putStringSet(KEY_TRIGGERED_BATTERY_LEVELS, new HashSet<>()).apply();
            addDiagnostic(appCtx, "SOURCE=BATTERY_REMINDER | CHARGING levelPercent=" + pct + " triggeredLevelsReset=true");
            return;
        }

        Set<String> prevTriggered = new HashSet<>(prefs.getStringSet(KEY_TRIGGERED_BATTERY_LEVELS, new HashSet<>()));
        Set<String> updatedTriggered = new HashSet<>(prevTriggered);

        List<BatteryReminderItem> matching = new ArrayList<>();
        for (BatteryReminderItem item : loadBatteryReminders(prefs)) {
            if (!item.enabled || item.message.trim().isEmpty()) {
                continue;
            }
            String key = (item.id != null && !item.id.trim().isEmpty())
                    ? item.id.trim() : String.valueOf(item.percentage);
            boolean reached = (pct <= item.percentage);
            if (reached && !updatedTriggered.contains(key)) {
                updatedTriggered.add(key);
                matching.add(item);
            }
        }

        prefs.edit().putStringSet(KEY_TRIGGERED_BATTERY_LEVELS, updatedTriggered).apply();

        if (!matching.isEmpty()) {
            addDiagnostic(appCtx, "SOURCE=BATTERY_REMINDER | TRIGGERED levelPercent=" + pct
                    + " reminderCount=" + matching.size());
            List<CustomTtsReminderItem> asQueue = new ArrayList<>();
            for (BatteryReminderItem b : matching) {
                asQueue.add(new CustomTtsReminderItem(b.id, 0, 0, b.message, b.language, true));
            }
            startPlaybackService(appCtx);
            speakCustomReminderQueueSequential(appCtx, asQueue, 0, () -> stopPlaybackService(appCtx));
        }
    }

    public static void scheduleNextCustomTtsReminder(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_TTS_REMINDER);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_TTS_REMINDER, intent, flags);
        am.cancel(pi);

        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        List<CustomTtsReminderItem> items = loadCustomReminders(prefs);
        // Scheduled user reminders remain active even when the persistent Background mode is OFF.
        long nowMs = System.currentTimeMillis();
        long bestTriggerMs = Long.MAX_VALUE;

        Calendar base = Calendar.getInstance();
        base.setTimeInMillis(nowMs);
        base.set(Calendar.SECOND, 0);
        base.set(Calendar.MILLISECOND, 0);

        for (CustomTtsReminderItem item : items) {
            if (!item.enabled || item.message.trim().isEmpty()) {
                continue;
            }
            Calendar c = (Calendar) base.clone();
            c.set(Calendar.HOUR_OF_DAY, item.hour);
            c.set(Calendar.MINUTE, item.minute);
            long t = c.getTimeInMillis();
            if (t <= nowMs + 500L) {
                c.add(Calendar.DAY_OF_YEAR, 1);
                t = c.getTimeInMillis();
            }
            if (t < bestTriggerMs) {
                bestTriggerMs = t;
            }
        }

        if (bestTriggerMs != Long.MAX_VALUE) {
            scheduleTrigger(appCtx, am, bestTriggerMs, pi);
        }
    }

    public static void cancelCustomTtsReminder(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_CUSTOM_TTS_REMINDER);
        int flags = PendingIntent.FLAG_NO_CREATE;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_CUSTOM_TTS_REMINDER, intent, flags);
        if (pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }

    public static void cancelCustomAlarmByIdForBackground(Context context, String id) {
        cancelCustomAlarmById(context, id);
    }

    public static void scheduleNextDateAnnouncement(Context context, int anchorHour24, int timesPerDay) {
        scheduleNextDateAnnouncement(context, anchorHour24, 0, timesPerDay, 0x7F, "");
    }

    public static void scheduleNextDateAnnouncement(Context context, int anchorHour24, int anchorMinute, int timesPerDay) {
        scheduleNextDateAnnouncement(context, anchorHour24, anchorMinute, timesPerDay, 0x7F, "");
    }

    public static void scheduleNextDateAnnouncement(Context context, int anchorHour24, int anchorMinute, int timesPerDay, int daysMask) {
        scheduleNextDateAnnouncement(context, anchorHour24, anchorMinute, timesPerDay, daysMask, "");
    }

    public static void scheduleNextDateAnnouncement(Context context, int anchorHour24, int anchorMinute, int timesPerDay, int daysMask, String manualTimes) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_SCHEDULED_DATE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_SCHEDULED_DATE, intent, flags);
        am.cancel(pi);

        int safeMask = daysMask & 0x7F;
        if (safeMask == 0) return;

        List<Integer> minuteOfDayValues = new ArrayList<>();
        if (manualTimes != null && !manualTimes.trim().isEmpty()) {
            for (String part : manualTimes.split(",")) {
                try {
                    int value = Integer.parseInt(part.trim());
                    if (value >= 0 && value < 1440 && !minuteOfDayValues.contains(value)) minuteOfDayValues.add(value);
                } catch (NumberFormatException ignored) { }
            }
            java.util.Collections.sort(minuteOfDayValues);
        } else {
            int safeTimes = Math.max(0, Math.min(24, timesPerDay));
            if (safeTimes <= 0) return;
            int safeAnchorHour = Math.max(0, Math.min(23, anchorHour24));
            int safeAnchorMinute = Math.max(0, Math.min(59, anchorMinute));
            int stepMinutes = Math.max(1, 1440 / safeTimes);
            for (int i = 0; i < safeTimes; i++) {
                int minute = (safeAnchorHour * 60 + safeAnchorMinute + (i * stepMinutes)) % 1440;
                if (!minuteOfDayValues.contains(minute)) minuteOfDayValues.add(minute);
            }
            java.util.Collections.sort(minuteOfDayValues);
        }
        if (minuteOfDayValues.isEmpty()) return;

        long nowMs = System.currentTimeMillis();
        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(nowMs);
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);

        long chosenTriggerMs = Long.MAX_VALUE;
        for (int dayOffset = 0; dayOffset <= 7; dayOffset++) {
            for (Integer minuteOfDay : minuteOfDayValues) {
                Calendar candidate = (Calendar) today.clone();
                candidate.add(Calendar.DAY_OF_YEAR, dayOffset);
                int actualDay = candidate.get(Calendar.DAY_OF_WEEK);
                int dayBit = 1 << (actualDay - Calendar.SUNDAY);
                if ((safeMask & dayBit) == 0) continue;
                candidate.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
                candidate.set(Calendar.MINUTE, minuteOfDay % 60);
                long trigger = candidate.getTimeInMillis();
                if (trigger > nowMs + 500L && trigger < chosenTriggerMs) chosenTriggerMs = trigger;
            }
        }
        if (chosenTriggerMs != Long.MAX_VALUE) scheduleTrigger(appCtx, am, chosenTriggerMs, pi);
    }

    public static void cancelDateAnnouncement(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(appCtx, ClockAlarmReceiver.class);
        intent.setAction(ACTION_SCHEDULED_DATE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(appCtx, REQ_SCHEDULED_DATE, intent, flags);
        am.cancel(pi);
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
        if (appCtx == null || am == null || pi == null) {
            return;
        }

        // Both setAlarmClock() and setExact*() require exact-alarm access on Android 12+.
        // Check first so a denied permission is reported clearly instead of relying on an exception.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                    android.util.Log.w("ClockAlarmReceiver",
                            "Exact alarm permission is not granted; installed an allow-while-idle fallback. Delivery may be delayed.");
                    addDiagnostic(appCtx, "WARNING exact alarm permission missing; inexact fallback scheduled; delivery may be delayed.");
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                PendingIntent showPi = buildShowAppPendingIntent(appCtx);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAt, showPi), pi);
                android.util.Log.i("ClockAlarmReceiver",
                        "Exact alarm-clock trigger installed for " + new java.util.Date(triggerAt) + ".");
                addDiagnostic(appCtx, "EXACT ALARM SCHEDULED for " + new java.util.Date(triggerAt));
                return;
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (SecurityException exactError) {
            // If the device rejects exact scheduling, retain a best-effort
            // allow-while-idle fallback instead of dropping the announcement.
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                    android.util.Log.w("ClockAlarmReceiver",
                            "Exact scheduling was rejected; installed an inexact allow-while-idle fallback.",
                            exactError);
                    addDiagnostic(appCtx, "WARNING exact scheduling rejected; inexact fallback used: " + exactError);
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
            } catch (Throwable fallbackError) {
                android.util.Log.e("ClockAlarmReceiver",
                        "Unable to schedule alarm, including inexact fallback.", fallbackError);
                addDiagnostic(appCtx, "ERROR exact alarm fallback failed exception="
                        + fallbackError.getClass().getSimpleName()
                        + " message=" + String.valueOf(fallbackError.getMessage()));
            }
        } catch (Throwable error) {
            android.util.Log.e("ClockAlarmReceiver", "Unable to schedule alarm.", error);
            addDiagnostic(appCtx, "ERROR unable to schedule alarm: " + error);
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
        Context serviceContext;
        synchronized (ALARM_LOCK) {
            serviceContext = activeScreenReceiverContext;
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
            activeAlarmStartedWithScreenOn = false;

            if (activeAlarmWakeLock != null) {
                releaseWakeLock(activeAlarmWakeLock);
                activeAlarmWakeLock = null;
            }
        }
        if (serviceContext != null) {
            stopPlaybackService(serviceContext);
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
                    String action = intent.getAction();
                    if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                        // Locking the display stops an alarm only when it began
                        // while the display was already on.
                        boolean shouldStop;
                        synchronized (ALARM_LOCK) {
                            shouldStop = activeAlarmStartedWithScreenOn;
                        }
                        if (shouldStop) stopActiveCustomAlarm();
                    } else if (isScreenStopAction(action)) {
                        // Preserve the existing wake/unlock-to-stop behavior.
                        stopActiveCustomAlarm();
                    }
                }
            };

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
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
        startPlaybackService(appCtx);

        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        final boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        final String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        String alarmSound = prefs.getString(KEY_ALARM_SOUND, TimeAudioPlayer.ALARM_ROOSTER);
        if (alarmSound == null || alarmSound.trim().isEmpty()) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }
        final String selectedAlarm = alarmSound;

        final Handler handler = new Handler(Looper.getMainLooper());
        final TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.setDiagnosticContext("CUSTOM_ALARM");
        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        final boolean startedWithScreenOn = pm != null
                && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH
                    ? pm.isInteractive() : pm.isScreenOn());

        synchronized (ALARM_LOCK) {
            activeAlarmHandler = handler;
            activeAlarmPlayer = player;
            activeAlarmWakeLock = wakeLock;
            activeScreenReceiverContext = appCtx;
            activeAlarmStartedWithScreenOn = startedWithScreenOn;
        }

        registerScreenStopReceiver(appCtx);

        addDiagnostic(appCtx, "ALARM_RING_START durationMs=" + ALARM_RING_DURATION_MS
                + " vibrateEnabled=" + prefs.getBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, true));

        final Runnable[] repeatToneTask = new Runnable[1];
        repeatToneTask[0] = () -> {
            synchronized (ALARM_LOCK) {
                if (activeAlarmHandler != handler) return;
            }
            addDiagnostic(appCtx, "ALARM_RING_REPEAT tonePair=true");
            player.playAlarmToneTwice(appCtx, selectedAlarm, () -> {
                synchronized (ALARM_LOCK) {
                    if (activeAlarmHandler != handler) return;
                }
                handler.postDelayed(repeatToneTask[0], ALARM_REPEAT_GAP_MS);
            });
        };

        // Give the alarm a clear one-minute ringing window: play the sound twice,
        // announce the time once, then repeat the sound in pairs until the minute
        // window ends or the user wakes/unlocks the phone using the existing stop behavior.
        handler.postDelayed(() -> {
            synchronized (ALARM_LOCK) {
                if (activeAlarmHandler != handler) return;
            }
            addDiagnostic(appCtx, "ALARM_RING_AUTO_STOP elapsedMs=" + ALARM_RING_DURATION_MS);
            stopActiveCustomAlarm();
        }, ALARM_RING_DURATION_MS);

        player.playAlarmTwiceThenSpeakTime(appCtx, selectedAlarm, is24h, true,
                speechStyle, false, () -> {
                    synchronized (ALARM_LOCK) {
                        if (activeAlarmHandler != handler) return;
                    }
                    handler.postDelayed(repeatToneTask[0], ALARM_REPEAT_GAP_MS);
                });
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
        if (chimeSound == null) return 1;
        String normalized = chimeSound.trim().toLowerCase(java.util.Locale.US);
        // Compare the base name only; extension digits must never affect the chime number.
        int dot = normalized.lastIndexOf('.');
        if (dot > 0) normalized = normalized.substring(0, dot);
        if ("chime2".equals(normalized) || "2".equals(normalized)) return 2;
        if ("chime3".equals(normalized) || "3".equals(normalized)) return 3;
        return 1;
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

        // Align periodic announcements to wall-clock boundaries, not to the
        // time this receiver happened to run. For a 60-minute interval this
        // means every hour at HH:00; a late delivery will not shift later cycles.
        long nowMs = System.currentTimeMillis();
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(nowMs);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);

        int safeInterval = Math.max(1, Math.min(1440, intervalMinutes));
        int minuteOfDay = next.get(Calendar.HOUR_OF_DAY) * 60
                + next.get(Calendar.MINUTE);
        int remainder = minuteOfDay % safeInterval;
        int minutesToNextBoundary = safeInterval - remainder;
        if (minutesToNextBoundary <= 0) {
            minutesToNextBoundary = safeInterval;
        }
        next.add(Calendar.MINUTE, minutesToNextBoundary);
        long triggerAt = next.getTimeInMillis();

        // Store the intended wall-clock trigger in the PendingIntent so the
        // receiver can calculate actual delivery lateness when it fires.
        intent.putExtra(EXTRA_SCHEDULED_TRIGGER_AT_EPOCH_MS, triggerAt);
        pi = PendingIntent.getBroadcast(appCtx, REQ_PERIODIC, intent, flags);

        android.util.Log.i("ClockAlarmReceiver",
                "Next periodic announcement scheduled for " + new java.util.Date(triggerAt)
                        + " (interval=" + safeInterval + " minutes, wall-clock aligned).");
        addDiagnostic(appCtx, "NEXT PERIODIC ALARM requested for " + new java.util.Date(triggerAt) + ", triggerAtEpochMs=" + triggerAt + ", interval=" + safeInterval + " minutes.");
        scheduleTrigger(appCtx, am, triggerAt, pi);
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
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        playTimeSequence(context, withChime, prefs.getString(KEY_CHIME_SOUND, "chime1.wav"), listener);
    }

    public static void playTimeSequence(Context context, boolean withChime, String selectedChimeSound, TimeAudioPlayer.OnCompleteListener listener) {
        if (context == null) {
            if (listener != null) listener.onComplete();
            return;
        }
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean is24h = "24h".equals(prefs.getString(KEY_TIME_FORMAT, "12h"));
        String speechStyle = prefs.getString(KEY_SPEECH_STYLE, TimeAudioPlayer.STYLE_THE_TIME_IS);
        int chimeNum = withChime ? parseChimeNumber(selectedChimeSound) : 0;

        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TimeAssistant:SequenceWakeLock");
            wakeLock.acquire(30_000L);
        }
        final PowerManager.WakeLock finalWakeLock = wakeLock;

        TimeAudioPlayer player = new TimeAudioPlayer(appCtx);
        player.setDiagnosticContext("PERIODIC_ANNOUNCEMENT");
        addDiagnostic(appCtx, "SOURCE=PERIODIC_ANNOUNCEMENT | START");
        player.playChimeAndSpeakTime(appCtx, chimeNum, is24h, true, speechStyle, false, () -> {
            addDiagnostic(appCtx, "SOURCE=PERIODIC_ANNOUNCEMENT | COMPLETED");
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
