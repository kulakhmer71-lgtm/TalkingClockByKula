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
import android.net.Uri;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.List;

/** Schedules one-day-ahead silent, TalkBack-readable notifications for Khmer observances. */
public final class KhmerObservanceReminder extends BroadcastReceiver {
    public static final String ACTION_REMIND = "com.kula.talkingclock.ACTION_KHMER_OBSERVANCE_REMINDER";
    private static final String EXTRA_DATE = "khmerObservanceDate";
    private static final String CHANNEL_ID = "khmer_observances";
    private static final int FIRST_REQUEST_CODE = 31000;
    private static final int DAYS_AHEAD = 400;
    private static final int REMINDER_HOUR = 9;

    public static void scheduleAll(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        LocalDate today = LocalDate.now(KhmerCalendarEngine.CAMBODIA_ZONE);
        LocalDate end = today.plusDays(DAYS_AHEAD);
        int count = 0;
        for (LocalDate date = today.plusDays(1); !date.isAfter(end); date = date.plusDays(1)) {
            KhmerCalendarEngine.DateInfo info = KhmerCalendarEngine.fromDate(date);
            if (!info.silDay && info.holidays.isEmpty()) continue;
            scheduleOne(app, date);
            count++;
        }
        ClockAlarmReceiver.addDiagnostic(app, "SOURCE=KHMER_OBSERVANCE_REMINDER | SCHEDULED_DATES=" + count
                + " | WINDOW_DAYS=" + DAYS_AHEAD + " | REMINDER_HOUR=" + REMINDER_HOUR);
    }

    private static void scheduleOne(Context app, LocalDate eventDate) {
        LocalDateTime reminderTime = eventDate.minusDays(1).atTime(REMINDER_HOUR, 0);
        long triggerAt = reminderTime.atZone(KhmerCalendarEngine.CAMBODIA_ZONE).toInstant().toEpochMilli();
        long now = System.currentTimeMillis();
        if (triggerAt <= now && eventDate.minusDays(1).equals(LocalDate.now(KhmerCalendarEngine.CAMBODIA_ZONE))) {
            triggerAt = now + 60_000L;
        }
        if (triggerAt <= now) return;
        AlarmManager manager = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        PendingIntent pi = pendingIntent(app, eventDate);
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                } else {
                    manager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
                ClockAlarmReceiver.addDiagnostic(app, "WARNING SOURCE=KHMER_OBSERVANCE_REMINDER | EXACT_ALARM_DENIED | DATE=" + eventDate);
            } catch (Throwable failure) {
                ClockAlarmReceiver.addDiagnostic(app, "ERROR SOURCE=KHMER_OBSERVANCE_REMINDER | SCHEDULE_FAILED | DATE=" + eventDate + " | " + failure);
            }
        }
    }

    private static PendingIntent pendingIntent(Context app, LocalDate date) {
        Intent intent = new Intent(app, KhmerObservanceReminder.class);
        intent.setAction(ACTION_REMIND);
        intent.setData(Uri.parse("talkingclock://khmer-observance/" + date));
        intent.putExtra(EXTRA_DATE, date.toString());
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(app, FIRST_REQUEST_CODE + Math.floorMod(date.hashCode(), 100000), intent, flags);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || !ACTION_REMIND.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();
        String rawDate = intent.getStringExtra(EXTRA_DATE);
        try {
            LocalDate eventDate = LocalDate.parse(rawDate);
            KhmerCalendarEngine.DateInfo info = KhmerCalendarEngine.fromDate(eventDate);
            String body = buildBody(info);
            if (!body.isEmpty()) showNotification(app, eventDate, body);
            ClockAlarmReceiver.addDiagnostic(app, "SOURCE=KHMER_OBSERVANCE_REMINDER | FIRED | EVENT_DATE=" + eventDate);
        } catch (Throwable error) {
            ClockAlarmReceiver.addDiagnostic(app, "ERROR SOURCE=KHMER_OBSERVANCE_REMINDER | INVALID_EVENT_DATE=" + rawDate + " | " + error);
        }
        scheduleAll(app);
    }

    private static String buildBody(KhmerCalendarEngine.DateInfo info) {
        StringBuilder body = new StringBuilder();
        body.append("កាលបរិច្ឆេទ៖ ")
                .append(info.gregorianDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", new Locale("km", "KH"))));
        if (info.silDay) {
            body.append("\\n");
            String silName = getSilName(info.lunarDay);
            body.append(silName).append("។ ").append(info.toKhmerText());
        }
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

    private static void showNotification(Context app, LocalDate date, String body) {
        NotificationManager manager = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (!manager.areNotificationsEnabled()
                || (Build.VERSION.SDK_INT >= 33
                    && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)) {
            ClockAlarmReceiver.addDiagnostic(app, "WARNING SOURCE=KHMER_OBSERVANCE_REMINDER | NOTIFICATION_PERMISSION_MISSING | DATE=" + date);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Khmer calendar reminders", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("One-day-ahead reminders for Khmer Sil days and important observances.");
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
            contentIntent = PendingIntent.getActivity(app, FIRST_REQUEST_CODE + Math.floorMod(date.hashCode(), 100000),
                    launch, flags);
        }
        String title = "ការរំលឹកប្រតិទិនខ្មែរ — ថ្ងៃស្អែក";
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(app, CHANNEL_ID) : new Notification.Builder(app);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body.replace('\n', ' '))
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setDefaults(0);
        if (contentIntent != null) builder.setContentIntent(contentIntent);
        manager.notify(FIRST_REQUEST_CODE + Math.floorMod(date.hashCode(), 100000), builder.build());
    }
}
