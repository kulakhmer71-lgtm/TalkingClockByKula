package com.app.talkingclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.BridgeActivity;

import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends BridgeActivity {

    public static final String APP_VERSION_NAME = "1.10";
    public static final String APP_BRAND_NAME = "Talking Clock Date Reminder by Kula";

    private static final String PREFS_NAME = "TalkingClockPrefs";
    private static final String TELEGRAM_URL = "https://t.me/Kulaorgan";

    private static final float[] SPEECH_RATE_OPTIONS = {0.75f, 0.85f, 1.0f, 1.15f, 1.3f, 1.5f};

    private static final class PermissionHelper {
        private static final int REQ_RUNTIME_PERMISSIONS = 1001;

        private static void requestRuntimePermissionsIfNeeded(Activity activity) {
            if (activity == null || activity.isFinishing()) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(
                            activity,
                            new String[]{Manifest.permission.POST_NOTIFICATIONS},
                            REQ_RUNTIME_PERMISSIONS
                    );
                }
            }
        }

        private static boolean hasNotificationPermission(Context ctx) {
            if (ctx == null) return true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
            }
            return true;
        }

        private static boolean canScheduleExactAlarms(Context ctx) {
            if (ctx == null) return true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
                if (am != null) {
                    return am.canScheduleExactAlarms();
                }
            }
            return true;
        }

        private static boolean isBatteryUnrestricted(Context ctx) {
            if (ctx == null) return true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    return pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
                }
            }
            return true;
        }

        private static void openExactAlarmSettings(Activity activity) {
            if (activity == null) return;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    i.setData(Uri.parse("package:" + activity.getPackageName()));
                    activity.startActivity(i);
                    return;
                }
            } catch (Throwable ignored) {
            }
            openAppDetailsSettings(activity);
        }

        private static void openBatterySettings(Activity activity) {
            if (activity == null) return;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + activity.getPackageName()));
                    activity.startActivity(i);
                    return;
                }
            } catch (Throwable ignored) {
            }
            openAppDetailsSettings(activity);
        }

        private static void openAppDetailsSettings(Activity activity) {
            if (activity == null) return;
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(i);
            } catch (Throwable ignored) {
            }
        }
    }

    private FrameLayout rootContainer;
    private LinearLayout mainScreen;
    private ScrollView settingsScreen;

    private TextView appTitleText;
    private Button openSettingsBtn;
    private TextView timeDisplayText;
    private TextView ampmDisplayText;
    private TextView dateDisplayText;
    private TextView statusDisplayText;
    private Button speakNowBtn;
    private Button speakDateBtn;

    private TextView settingsTitleText;
    private Button backBtn;

    private TextView lblLanguage;
    private Button btnLanguage;

    private TextView lblFormat;
    private Button btnFormat;

    private TextView lblSpeechStyle;
    private Button btnSpeechStyle;

    private TextView lblInterval;
    private Button btnInterval;

    private TextView lblVoice;
    private Button btnVoice;

    private TextView lblVoiceEngine;
    private Button btnVoiceEngine;

    private LinearLayout phoneTtsBox;
    private TextView lblSelectTtsEngine;
    private Button btnSelectTtsEngine;
    private TextView lblTtsLanguage;
    private Button btnTtsLanguage;
    private TextView lblTtsSpeechRate;
    private Button btnTtsSpeechRate;

    private LinearLayout customRemindersBox;
    private TextView lblCustomReminders;
    private LinearLayout customRemindersListContainer;
    private Button btnAddCustomReminder;

    private LinearLayout batteryRemindersBox;
    private TextView lblBatteryReminders;
    private LinearLayout batteryRemindersListContainer;
    private Button btnAddBatteryReminder;

    private TextView lblPermissionHelper;
    private Button btnPermissionHelper;

    private TextView lblVolumeStream;
    private Button btnVolumeStream;

    private TextView lblVibrate;
    private Button btnVibrate;

    private TextView lblDateMode;
    private Button btnDateMode;

    private TextView lblCombineTimeDate;
    private Button btnCombineTimeDate;

    private TextView lblDateScheduleHour;
    private Button btnDateScheduleHour;

    private TextView lblDateScheduleMinute;
    private Button btnDateScheduleMinute;

    private TextView lblDateScheduleTimes;
    private Button btnDateScheduleTimes;

    private TextView lblWindowMode;
    private Button btnWindowMode;

    private LinearLayout customHoursBox;
    private TextView lblStartHour;
    private Button btnStartHour;
    private TextView lblEndHour;
    private Button btnEndHour;

    private TextView lblPreChime;
    private Button btnPreChime;

    private TextView lblChimeSound;
    private Button btnChimeSound;
    private Button testChimeBtn;

    private TextView lblAlarmSound;
    private Button btnAlarmSound;

    private TextView lblAlarmTime;
    private Button btnAlarmTime;

    private TextView lblAlarmStatus;
    private Button btnAlarmStatus;
    private Button testBeatBtn;

    private TextView lblTelegram;
    private Button btnTelegram;

    private TextView aboutSingleLineText;

    private String language = "en";
    private String timeFormat = "12h";
    private String speechStyle = TimeAudioPlayer.STYLE_THE_TIME_IS;
    private int intervalMinutes = 60;
    private final String voiceProfile = "rose";
    private String voiceEngine = TimeAudioPlayer.ENGINE_TIME_VOICE;
    private String ttsEnginePackage = "";
    private String ttsLanguage = TimeAudioPlayer.TTS_LANG_AUTO;
    private float ttsSpeechRate = TimeAudioPlayer.DEFAULT_SPEECH_RATE;
    private int dateDisplayMode = TimeAudioPlayer.DATE_MODE_FULL;
    private String volumeStream = TimeAudioPlayer.VOLUME_MEDIA;
    private boolean vibrateEnabled = true;
    private boolean dateFullMode = true;
    private boolean combineTimeDate = false;
    private int dateScheduleHour = 8;
    private int dateScheduleMinute = 0;
    private int dateScheduleTimesPerDay = 0;
    private boolean activeWindowEnabled = false;
    private int startHour = 5;
    private int endHour = 23;
    private boolean chimeEnabled = true;
    private String chimeSound = "chime1.mp3";
    private String alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
    private String alarmTime = "07:00";
    private boolean alarmEnabled = false;

    private List<ClockAlarmReceiver.CustomTtsReminderItem> customReminders = new ArrayList<>();
    private List<ClockAlarmReceiver.BatteryReminderItem> batteryReminders = new ArrayList<>();
    private List<TimeAudioPlayer.InstalledTtsEngineInfo> cachedInstalledEngines = new ArrayList<>();

    private Typeface kmRegularTypeface;
    private Typeface kmBoldTypeface;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private TimeAudioPlayer timeAudioPlayer;

    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            updateClockUI();
            clockHandler.postDelayed(this, 1000);
        }
    };

    private boolean isKm() {
        return "km".equals(language);
    }

    private String s(String en, String km) {
        return isKm() ? km : en;
    }

    private Typeface loadAssetFontIfPresent(String[] assetPaths, int fallbackStyle) {
        if (assetPaths != null) {
            for (String path : assetPaths) {
                try {
                    Typeface tf = Typeface.createFromAsset(getAssets(), path);
                    if (tf != null) {
                        return tf;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return Typeface.defaultFromStyle(fallbackStyle);
    }

    private void initKhmerTypefaces() {
        if (kmRegularTypeface == null) {
            kmRegularTypeface = loadAssetFontIfPresent(
                    new String[]{
                            "fonts/NotoSansKhmer-Regular.ttf",
                            "fonts/KhmerOS.ttf",
                            "fonts/KhmerOSsiemreap.ttf"
                    },
                    Typeface.NORMAL
            );
        }
        if (kmBoldTypeface == null) {
            kmBoldTypeface = loadAssetFontIfPresent(
                    new String[]{
                            "fonts/NotoSansKhmer-Bold.ttf",
                            "fonts/NotoSansKhmer-Regular.ttf",
                            "fonts/KhmerOS.ttf"
                    },
                    Typeface.BOLD
            );
        }
    }

    private void applyTextViewTypeface(TextView tv, boolean bold) {
        if (tv == null) {
            return;
        }
        if (isKm()) {
            initKhmerTypefaces();
            tv.setTypeface(bold ? kmBoldTypeface : kmRegularTypeface, bold ? Typeface.BOLD : Typeface.NORMAL);
        } else {
            tv.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void refreshTypographyForCurrentLanguage() {
        applyTextViewTypeface(appTitleText, true);
        applyTextViewTypeface(openSettingsBtn, true);
        applyTextViewTypeface(ampmDisplayText, true);
        applyTextViewTypeface(dateDisplayText, true);
        applyTextViewTypeface(statusDisplayText, false);
        applyTextViewTypeface(speakNowBtn, true);
        applyTextViewTypeface(speakDateBtn, true);

        applyTextViewTypeface(settingsTitleText, true);
        applyTextViewTypeface(backBtn, true);

        applyTextViewTypeface(lblLanguage, true);
        applyTextViewTypeface(btnLanguage, true);
        applyTextViewTypeface(lblFormat, true);
        applyTextViewTypeface(btnFormat, true);
        applyTextViewTypeface(lblSpeechStyle, true);
        applyTextViewTypeface(btnSpeechStyle, true);
        applyTextViewTypeface(lblInterval, true);
        applyTextViewTypeface(btnInterval, true);
        applyTextViewTypeface(lblVoice, true);
        applyTextViewTypeface(btnVoice, true);
        applyTextViewTypeface(lblVoiceEngine, true);
        applyTextViewTypeface(btnVoiceEngine, true);
        applyTextViewTypeface(lblSelectTtsEngine, true);
        applyTextViewTypeface(btnSelectTtsEngine, true);
        applyTextViewTypeface(lblTtsLanguage, true);
        applyTextViewTypeface(btnTtsLanguage, true);
        applyTextViewTypeface(lblTtsSpeechRate, true);
        applyTextViewTypeface(btnTtsSpeechRate, true);
        applyTextViewTypeface(lblCustomReminders, true);
        applyTextViewTypeface(btnAddCustomReminder, true);
        applyTextViewTypeface(lblBatteryReminders, true);
        applyTextViewTypeface(btnAddBatteryReminder, true);
        applyTextViewTypeface(lblPermissionHelper, true);
        applyTextViewTypeface(btnPermissionHelper, true);
        applyTextViewTypeface(lblVolumeStream, true);
        applyTextViewTypeface(btnVolumeStream, true);
        applyTextViewTypeface(lblVibrate, true);
        applyTextViewTypeface(btnVibrate, true);
        applyTextViewTypeface(lblDateMode, true);
        applyTextViewTypeface(btnDateMode, true);
        applyTextViewTypeface(lblCombineTimeDate, true);
        applyTextViewTypeface(btnCombineTimeDate, true);
        applyTextViewTypeface(lblDateScheduleHour, true);
        applyTextViewTypeface(btnDateScheduleHour, true);
        applyTextViewTypeface(lblDateScheduleMinute, true);
        applyTextViewTypeface(btnDateScheduleMinute, true);
        applyTextViewTypeface(lblDateScheduleTimes, true);
        applyTextViewTypeface(btnDateScheduleTimes, true);
        applyTextViewTypeface(lblWindowMode, true);
        applyTextViewTypeface(btnWindowMode, true);
        applyTextViewTypeface(lblStartHour, true);
        applyTextViewTypeface(btnStartHour, true);
        applyTextViewTypeface(lblEndHour, true);
        applyTextViewTypeface(btnEndHour, true);
        applyTextViewTypeface(lblPreChime, true);
        applyTextViewTypeface(btnPreChime, true);
        applyTextViewTypeface(lblChimeSound, true);
        applyTextViewTypeface(btnChimeSound, true);
        applyTextViewTypeface(testChimeBtn, true);
        applyTextViewTypeface(lblAlarmSound, true);
        applyTextViewTypeface(btnAlarmSound, true);
        applyTextViewTypeface(lblAlarmTime, true);
        applyTextViewTypeface(btnAlarmTime, true);
        applyTextViewTypeface(lblAlarmStatus, true);
        applyTextViewTypeface(btnAlarmStatus, true);
        applyTextViewTypeface(testBeatBtn, true);
        applyTextViewTypeface(lblTelegram, true);
        applyTextViewTypeface(btnTelegram, true);
        applyTextViewTypeface(aboutSingleLineText, false);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        overridePendingTransition(0, 0);
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        loadPreferences();
        buildNativeUI();
        applyLanguageAndValues();
        updateClockUI();

        timeAudioPlayer = new TimeAudioPlayer(this);
        PermissionHelper.requestRuntimePermissionsIfNeeded(this);
        ClockAlarmReceiver.ensureBatteryMonitoringRegistered(this);

        bgExecutor.execute(() -> {
            try {
                syncBackgroundServicesAndAlarms();
            } catch (Throwable ignored) {
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        overridePendingTransition(0, 0);
        try {
            if (rootContainer != null && rootContainer.getParent() == null) {
                setContentView(rootContainer);
            }
            if (mainScreen != null && (settingsScreen == null || settingsScreen.getVisibility() != View.VISIBLE)) {
                mainScreen.clearAnimation();
                mainScreen.setVisibility(View.VISIBLE);
            }
            if (speakNowBtn != null) {
                speakNowBtn.clearAnimation();
                speakNowBtn.setVisibility(View.VISIBLE);
            }
            if (speakDateBtn != null) {
                speakDateBtn.clearAnimation();
                speakDateBtn.setVisibility(View.VISIBLE);
            }
            ClockAlarmReceiver.ensureBatteryMonitoringRegistered(this);
            if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
                applyLanguageAndValues();
            }
            clockHandler.removeCallbacks(clockRunnable);
            clockHandler.post(clockRunnable);
            updateStatusText();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        overridePendingTransition(0, 0);
        try {
            clockHandler.removeCallbacks(clockRunnable);
        } catch (Throwable ignored) {
        }
    }

    private boolean hasEnabledCustomReminderItems() {
        for (ClockAlarmReceiver.CustomTtsReminderItem item : customReminders) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasEnabledBatteryReminderItems() {
        for (ClockAlarmReceiver.BatteryReminderItem item : batteryReminders) {
            if (item.enabled && !item.message.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void syncBackgroundServicesAndAlarms() {
        schedulePeriodicAlarm();
        scheduleCustomAlarm();
        scheduleDateAnnouncementAlarm();
        scheduleCustomRemindersAlarm();
        try {
            if (intervalMinutes > 0
                    || alarmEnabled
                    || dateScheduleTimesPerDay > 0
                    || hasEnabledCustomReminderItems()
                    || hasEnabledBatteryReminderItems()) {
                TalkingClockForegroundService.startOrUpdate(this);
            } else {
                TalkingClockForegroundService.stopService(this);
            }
        } catch (Throwable ignored) {
        }
    }

    private void openSettingsView() {
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        refreshInstalledTtsEnginesAsync();
        applyLanguageAndValues();
        mainScreen.clearAnimation();
        settingsScreen.clearAnimation();
        mainScreen.setVisibility(View.GONE);
        settingsScreen.setVisibility(View.VISIBLE);
        settingsScreen.scrollTo(0, 0);
    }

    private void refreshInstalledTtsEnginesAsync() {
        if (timeAudioPlayer == null) return;
        bgExecutor.execute(() -> {
            List<TimeAudioPlayer.InstalledTtsEngineInfo> list = timeAudioPlayer.queryInstalledTtsEngines(this);
            runOnUiThread(() -> {
                cachedInstalledEngines = list;
                if (btnSelectTtsEngine != null) {
                    setOptionButtonText(btnSelectTtsEngine, getSelectedTtsEngineDisplayLabel());
                }
            });
        });
    }

    private void closeSettingsView() {
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        autoApplyAndSave();
        settingsScreen.clearAnimation();
        mainScreen.clearAnimation();
        settingsScreen.setVisibility(View.GONE);
        mainScreen.setVisibility(View.VISIBLE);
        if (speakNowBtn != null) {
            speakNowBtn.clearAnimation();
            speakNowBtn.setVisibility(View.VISIBLE);
        }
        if (speakDateBtn != null) {
            speakDateBtn.clearAnimation();
            speakDateBtn.setVisibility(View.VISIBLE);
        }
    }

    private void openTelegramLink() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(
                    this,
                    s("Unable to open Telegram", "មិនអាចបើក Telegram បានទេ"),
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void showInstalledTtsEnginePickerDialog() {
        List<TimeAudioPlayer.InstalledTtsEngineInfo> engines = cachedInstalledEngines;
        if (engines == null || engines.isEmpty()) {
            if (timeAudioPlayer != null) {
                engines = timeAudioPlayer.queryInstalledTtsEngines(this);
                cachedInstalledEngines = engines;
            }
        }

        final List<String> pkgs = new ArrayList<>();
        final List<String> labels = new ArrayList<>();

        pkgs.add("");
        labels.add(s("System Default TTS", "ម៉ាស៊ីន TTS លំនាំដើមរបស់ទូរសព្ទ"));

        if (engines != null) {
            for (TimeAudioPlayer.InstalledTtsEngineInfo info : engines) {
                if (info != null && info.packageName != null && !info.packageName.trim().isEmpty()) {
                    pkgs.add(info.packageName.trim());
                    labels.add(info.label + " (" + info.packageName.trim() + ")");
                }
            }
        }

        int curIdx = 0;
        if (ttsEnginePackage != null && !ttsEnginePackage.trim().isEmpty()) {
            for (int i = 1; i < pkgs.size(); i++) {
                if (pkgs.get(i).equals(ttsEnginePackage.trim())) {
                    curIdx = i;
                    break;
                }
            }
        }

        showDialogList(
                lblSelectTtsEngine.getText().toString(),
                labels.toArray(new String[0]),
                curIdx,
                idx -> {
                    ttsEnginePackage = pkgs.get(idx);
                    autoApplyAndSave();
                }
        );
    }

    private String getSelectedTtsEngineDisplayLabel() {
        if (ttsEnginePackage == null || ttsEnginePackage.trim().isEmpty()) {
            return s("System Default TTS", "ម៉ាស៊ីន TTS លំនាំដើមរបស់ទូរសព្ទ");
        }
        if (cachedInstalledEngines != null) {
            for (TimeAudioPlayer.InstalledTtsEngineInfo info : cachedInstalledEngines) {
                if (info != null && ttsEnginePackage.trim().equals(info.packageName)) {
                    return info.label;
                }
            }
        }
        return ttsEnginePackage.trim();
    }

    private String getSpeechRateLabel(float rate) {
        float clamped = TimeAudioPlayer.clampSpeechRate(rate);
        if (Math.abs(clamped - 1.0f) < 0.01f) {
            return s("1.0x (Normal)", "1.0x (ធម្មតា)");
        }
        return String.format(Locale.US, "%.2fx", clamped);
    }

    private void showSpeechRatePickerDialog() {
        String[] opts = new String[SPEECH_RATE_OPTIONS.length];
        int cur = 2;
        float bestDiff = Float.MAX_VALUE;
        for (int i = 0; i < SPEECH_RATE_OPTIONS.length; i++) {
            opts[i] = getSpeechRateLabel(SPEECH_RATE_OPTIONS[i]);
            float diff = Math.abs(ttsSpeechRate - SPEECH_RATE_OPTIONS[i]);
            if (diff < bestDiff) {
                bestDiff = diff;
                cur = i;
            }
        }
        showDialogList(lblTtsSpeechRate.getText().toString(), opts, cur, idx -> {
            ttsSpeechRate = SPEECH_RATE_OPTIONS[idx];
            TimeAudioPlayer.setTtsSpeechRate(this, ttsSpeechRate);
            autoApplyAndSave();
        });
    }

    private String getPermissionHelperSummary() {
        boolean notifOk = PermissionHelper.hasNotificationPermission(this);
        boolean exactOk = PermissionHelper.canScheduleExactAlarms(this);
        boolean batOk = PermissionHelper.isBatteryUnrestricted(this);

        if (notifOk && exactOk && batOk) {
            return s("All reminder permissions ready (Check / Open)", "សិទ្ធិ Reminder គ្រប់គ្រាន់ហើយ (ពិនិត្យ / បើក)");
        }
        return s("Action needed for stability (Tap to fix)", "ត្រូវការបើកសិទ្ធិបន្ថែមដើម្បីស្ថិរភាព (ចុចដើម្បីរៀបចំ)");
    }

    private void showPermissionHelperDialog() {
        final boolean notifOk = PermissionHelper.hasNotificationPermission(this);
        final boolean exactOk = PermissionHelper.canScheduleExactAlarms(this);
        final boolean batOk = PermissionHelper.isBatteryUnrestricted(this);

        String okStr = s("Allowed", "បានអនុញ្ញាត");
        String needStr = s("Not Allowed", "មិនទាន់អនុញ្ញាត");

        String msg = s("Notifications: ", "ការជូនដំណឹង (Notifications): ") + (notifOk ? okStr : needStr) + "\n"
                + s("Alarms & reminders: ", "ម៉ោងរោទ៍ និងការរំលឹក (Alarms & reminders): ") + (exactOk ? okStr : needStr) + "\n"
                + s("Unrestricted Battery: ", "ថ្មមិនជាប់កំណត់ (Unrestricted Battery): ") + (batOk ? okStr : needStr);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(s("Reminder & Battery Permission Helper", "ជំនួយការពិនិត្យសិទ្ធិ Reminder និង Battery"));
        b.setMessage(msg);

        if (!notifOk) {
            b.setPositiveButton(s("Allow Notifications", "អនុញ្ញាត Notification"), (d, w) ->
                    PermissionHelper.requestRuntimePermissionsIfNeeded(this));
        } else if (!exactOk) {
            b.setPositiveButton(s("Open Alarms & Reminders", "បើក Alarms & reminders"), (d, w) ->
                    PermissionHelper.openExactAlarmSettings(this));
        } else if (!batOk) {
            b.setPositiveButton(s("Allow Unrestricted Battery", "បើក Unrestricted Battery"), (d, w) ->
                    PermissionHelper.openBatterySettings(this));
        } else {
            b.setPositiveButton(s("App Settings", "ការកំណត់កម្មវិធី"), (d, w) ->
                    PermissionHelper.openAppDetailsSettings(this));
        }

        b.setNeutralButton(s("Battery Settings", "កំណត់ថ្ម"), (d, w) ->
                PermissionHelper.openBatterySettings(this));
        b.setNegativeButton(s("Close", "បិទ"), null);
        b.show();
    }

    @Override
    public void onBackPressed() {
        if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
            closeSettingsView();
            return;
        }
        stopPlayback();
        super.onBackPressed();
        overridePendingTransition(0, 0);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PermissionHelper.REQ_RUNTIME_PERMISSIONS) {
            if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
                applyLanguageAndValues();
            }
            updateStatusText();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
            applyLanguageAndValues();
        }
        updateStatusText();
    }

    @Override
    public void onDestroy() {
        stopPlayback();
        clockHandler.removeCallbacksAndMessages(null);
        if (timeAudioPlayer != null) {
            timeAudioPlayer.release();
        }
        bgExecutor.shutdownNow();
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        );
    }

    private GradientDrawable makeCardBg(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        if (strokeColor != Color.TRANSPARENT) {
            d.setStroke(dp(1), strokeColor);
        }
        return d;
    }

    private String normalizeChimeSoundFile(String raw) {
        if ("chime2.mp3".equals(raw) || "2".equals(raw)) {
            return "chime2.mp3";
        }
        if ("chime3.mp3".equals(raw) || "3".equals(raw)) {
            return "chime3.mp3";
        }
        return "chime1.mp3";
    }

    private void loadPreferences()
