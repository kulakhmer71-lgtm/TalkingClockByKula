package com.kula.talkingclock;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Schedules configurable reminders for Khmer Sil days and observances. */
public final class KhmerObservanceReminder extends BroadcastReceiver {
    public static final String ACTION_REMIND = "com.kula.talkingclock.ACTION_KHMER_OBSERVANCE_REMINDER";
    private static final String EXTRA_DATE = "khmerObservanceDate";
    private static final String EXTRA_KIND = "khmerObservanceReminderKind";
    private static final String CHANNEL_BEFORE = "khmer_observances_before";
    private static final String CHANNEL_TODAY = "khmer_observances_today";
    private static final int FIRST_REQUEST_CODE = 31000;
    private static final int DAYS_AHEAD = 400;
    private static final String PREFS = "KhmerObservanceReminderPrefs";
    private static final String KEY_BEFORE_ENABLED = "before_enabled";
    private static final String KEY_BEFORE_HOUR = "before_hour";
    private static final String KEY_BEFORE_MINUTE = "before_minute";
    private static final String KEY_TODAY_ENABLED = "today_enabled";
    private static final String KEY_TODAY_HOUR = "today_hour";
    private static final String KEY_TODAY_MINUTE = "today_minute";

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    public static boolean isDayBeforeEnabled(Context c) { return prefs(c).getBoolean(KEY_BEFORE_ENABLED, true); }
    public static boolean isEventDayEnabled(Context c) { return prefs(c).getBoolean(KEY_TODAY_ENABLED, true); }
    public static int getDayBeforeHour(Context c) { return prefs(c).getInt(KEY_BEFORE_HOUR, 9); }
    public static int getDayBeforeMinute(Context c) { return prefs(c).getInt(KEY_BEFORE_MINUTE, 0); }
    public static int getEventDayHour(Context c) { return prefs(c).getInt(KEY_TODAY_HOUR, 7); }
    public static int getEventDayMinute(Context c) { return prefs(c).getInt(KEY_TODAY_MINUTE, 0); }

    public static void setDayBefore(Context c, boolean enabled, int hour, int minute) {
        prefs(c).edit().putBoolean(KEY_BEFORE_ENABLED, enabled).putInt(KEY_BEFORE_HOUR, hour)
                .putInt(KEY_BEFORE_MINUTE, minute).apply();
        scheduleAll(c);
    }
    public static void setEventDay(Context c, boolean enabled, int hour, int minute) {
        prefs(c).edit().putBoolean(KEY_TODAY_ENABLED, enabled).putInt(KEY_TODAY_HOUR, hour)
                .putInt(KEY_TODAY_MINUTE, minute).apply();
        scheduleAll(c);
    }

    public static void scheduleAll(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        LocalDate today = LocalDate.now(KhmerCalendarEngine.CAMBODIA_ZONE);
        LocalDate end = today.plusDays(DAYS_AHEAD);
        int count = 0;
        for (LocalDate date = today; !date.isAfter(end); date = date.plusDays(1)) {
            cancelLegacy(app, date);
            KhmerCalendarEngine.DateInfo info = KhmerCalendarEngine.fromDate(date);
            if (!info.silDay && info.holidays.isEmpty()) continue;
            if (isDayBeforeEnabled(app)) {
                scheduleOne(app, date, "before", date.minusDays(1), getDayBeforeHour(app), getDayBeforeMinute(app));
                count++;
            } else {
                cancelOne(app, date, "before");
            }
            if (isEventDayEnabled(app)) {
                scheduleOne(app, date, "today", date, getEventDayHour(app), getEventDayMinute(app));
                count++;
            } else {
                cancelOne(app, date, "today");
            }
        }
        ClockAlarmReceiver.addDiagnostic(app, "SOURCE=KHMER_OBSERVANCE_REMINDER | SCHEDULED_ALARMS=" + count
                + " | WINDOW_DAYS=" + DAYS_AHEAD
                + " | BEFORE=" + isDayBeforeEnabled(app) + "@" + getDayBeforeHour(app) + ":" + getDayBeforeMinute(app)
                + " | EVENT_DAY=" + isEventDayEnabled(app) + "@" + getEventDayHour(app) + ":" + getEventDayMinute(app));
    }

    private static void scheduleOne(Context app, LocalDate eventDate, String kind,
                                    LocalDate reminderDate, int hour, int minute) {
        if (prefs(app).getBoolean("fired_" + kind + "_" + eventDate, false)) return;
        long triggerAt = reminderDate.atTime(hour, minute).atZone(KhmerCalendarEngine.CAMBODIA_ZONE)
                .toInstant().toEpochMilli();
        long now = System.currentTimeMillis();
        if (triggerAt <= now && reminderDate.equals(LocalDate.now(KhmerCalendarEngine.CAMBODIA_ZONE))
                && "before".equals(kind)) {
            triggerAt = now + 60_000L;
        }
        if (triggerAt <= now) return;
        AlarmManager manager = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        PendingIntent pi = pendingIntent(app, eventDate, kind);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                manager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                manager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (SecurityException denied) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                else manager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                ClockAlarmReceiver.addDiagnostic(app, "WARNING SOURCE=KHMER_OBSERVANCE_REMINDER | EXACT_ALARM_DENIED | DATE=" + eventDate + " | KIND=" + kind);
            } catch (Throwable failure) {
                ClockAlarmReceiver.addDiagnostic(app, "ERROR SOURCE=KHMER_OBSERVANCE_REMINDER | SCHEDULE_FAILED | DATE=" + eventDate + " | KIND=" + kind + " | " + failure);
            }
        }
    }

    private static void cancelLegacy(Context app, LocalDate date) {
        AlarmManager manager = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Intent oldIntent = new Intent(app, KhmerObservanceReminder.class);
        oldIntent.setAction(ACTION_REMIND);
        oldIntent.setData(Uri.parse("talkingclock://khmer-observance/" + date));
        int flags = PendingIntent.FLAG_NO_CREATE;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent old = PendingIntent.getBroadcast(app,
                FIRST_REQUEST_CODE + Math.floorMod(date.hashCode(), 100000), oldIntent, flags);
        if (old != null) {
            manager.cancel(old);
            old.cancel();
        }
    }

    private static void cancelOne(Context app, LocalDate date, String kind) {
        AlarmManager manager = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (manager != null) manager.cancel(pendingIntent(app, date, kind));
    }

    private static PendingIntent pendingIntent(Context app, LocalDate date, String kind) {
        Intent intent = new Intent(app, KhmerObservanceReminder.class);
        intent.setAction(ACTION_REMIND);
        intent.setData(Uri.parse("talkingclock://khmer-observance/" + date + "/" + kind));
        intent.putExtra(EXTRA_DATE, date.toString());
        intent.putExtra(EXTRA_KIND, kind);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        int offset = "today".equals(kind) ? 1 : 0;
        int requestCode = FIRST_REQUEST_CODE + Math.floorMod(date.hashCode(), 100000) * 2 + offset;
        return PendingIntent.getBroadcast(app, requestCode, intent, flags);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || !ACTION_REMIND.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();
        String rawDate = intent.getStringExtra(EXTRA_DATE);
        String kind = intent.getStringExtra(EXTRA_KIND);
        try {
            LocalDate eventDate = LocalDate.parse(rawDate);
            if ("before".equals(kind) || "today".equals(kind)) {
                prefs(app).edit().putBoolean("fired_" + kind + "_" + eventDate, true).apply();
            }
            KhmerCalendarEngine.DateInfo info = KhmerCalendarEngine.fromDate(eventDate);
            String body = buildBody(info);
            if (!body.isEmpty()) showNotification(app, eventDate, kind, body);
            ClockAlarmReceiver.addDiagnostic(app, "SOURCE=KHMER_OBSERVANCE_REMINDER | FIRED | EVENT_DATE=" + eventDate + " | KIND=" + kind);
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(app, "ERROR SOURCE=KHMER_OBSERVANCE_REMINDER | INVALID_EVENT_DATE=" + rawDate + " | " + error);
        }
        scheduleAll(app);
    }

    private static String buildBody(KhmerCalendarEngine.DateInfo info) {
        StringBuilder body = new StringBuilder();
        body.append("កាលបរិច្ឆេទ៖ ").append(info.gregorianDate.format(
                DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", new Locale("km", "KH"))));
        if (info.silDay) body.append("\n").append(getSilName(info.lunarDay)).append("។ ").append(info.toKhmerText());
        for (KhmerCalendarEngine.HolidayInfo holiday : info.holidays) {
            if (body.length() > 0) body.append("\n");
            body.append(holiday.khmerName).append(" — ").append(holiday.englishName);
        }
        return body.toString();
    }

    private static String getSilName(String lunarDay) {
        String name = KhmerCalendarEngine.getSilDayName(lunarDay);
        return name.isEmpty() ? "ថ្ងៃសីល" : name;
    }

    private static void showNotification(Context app, LocalDate date, String kind, String body) {
        NotificationManager manager = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (!manager.areNotificationsEnabled()
                || (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)) {
            ClockAlarmReceiver.addDiagnostic(app, "WARNING SOURCE=KHMER_OBSERVANCE_REMINDER | NOTIFICATION_PERMISSION_MISSING | DATE=" + date);
            return;
        }
        boolean before = !"today".equals(kind);
        String channelId = before ? CHANNEL_BEFORE : CHANNEL_TODAY;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(channelId,
                    before ? "Khmer calendar — day before" : "Khmer calendar — event day",
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription(before ? "Advance reminders for Khmer Sil days and observances."
                    : "Reminders on the day of Khmer Sil days and observances.");
            channel.setSound(null, null);
            channel.enableVibration(false);
            manager.createNotificationChannel(channel);
        }
        Intent launch = app.getPackageManager().getLaunchIntentForPackage(app.getPackageName());
        PendingIntent contentIntent = null;
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            contentIntent = PendingIntent.getActivity(app, FIRST_REQUEST_CODE + Math.floorMod(date.hashCode(), 100000), launch, flags);
        }
        String title = before ? "ការរំលឹកជាមុន — ថ្ងៃស្អែក" : "ការរំលឹក — ថ្ងៃនេះ";
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(app, channelId) : new Notification.Builder(app);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
                .setContentText(body.replace('\n', ' ')).setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true).setOnlyAlertOnce(true).setDefaults(0);
        if (contentIntent != null) builder.setContentIntent(contentIntent);
        int id = FIRST_REQUEST_CODE + Math.floorMod(date.hashCode(), 100000) * 2 + (before ? 0 : 1);
        manager.notify(id, builder.build());
    }
}
