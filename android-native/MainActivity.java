package com.kula.talkingclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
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
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.animation.ValueAnimator;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;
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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends BridgeActivity {

    public static final String APP_VERSION_NAME = "1.30";
    public static final String APP_BRAND_NAME = "Kula Time Assistant";

    private static final String PREFS_NAME = "TalkingClockPrefs";
    private static final String CREATOR_TELEGRAM_URL = "https://t.me/Kulaorgan";
    private static final String TEAM_GROUP_TELEGRAM_URL = "https://t.me/Team_CBTA";
    private static final String TEAM_CHANNEL_TELEGRAM_URL = "https://t.me/CambodianBlindTechAccess";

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
    private LinearLayout settingsBody;

    private TextView appTitleText;
    private TextView welcomeMessageText;
    private String lastWelcomeText = "";
    private Button openSettingsBtn;
    private TextView timeDisplayText;
    private TextView ampmDisplayText;
    private TextView dateDisplayText;
    private String lastDisplayedDateKey;
    private TextView statusDisplayText;
    private Button speakNowBtn;
    private Button speakDateBtn;
    private Button khmerCalendarBtn;

    private TextView settingsTitleText;
    private Button backBtn;

    private TextView lblLanguage;
    private Button btnLanguage;
    private TextView lblWelcomeSpeech;
    private Button btnWelcomeSpeech;
    private TextView lblGoodbyeSpeech;
    private Button btnGoodbyeSpeech;
    private TextView lblThemeMode;
    private Button btnThemeMode;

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

    private TextView lblBackgroundMode;
    private Button btnBackgroundMode;
    private TextView lblDiagnosticLog;
    private Button btnDiagnosticLog;

    private TextView lblVolumeStream;
    private Button btnVolumeStream;
    private TextView lblVolumeUpAction;
    private Button btnVolumeUpAction;
    private TextView lblVolumeUpCount;
    private Button btnVolumeUpCount;
    private TextView lblVolumeDownAction;
    private Button btnVolumeDownAction;
    private TextView lblVolumeDownCount;
    private Button btnVolumeDownCount;
    private String volumeUpAction = "off";
    private int volumeUpCount = 2;
    private String volumeDownAction = "off";
    private int volumeDownCount = 2;

    private TextView lblVibrate;
    private Button btnVibrate;

    private TextView lblDateMode;
    private Button btnDateMode;
    private TextView lblDateScheduleEnabled;
    private Button btnDateScheduleEnabled;
    private TextView lblDateScheduleMode;
    private Button btnDateScheduleMode;
    private TextView lblDateScheduleDays;
    private Button btnDateScheduleDays;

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

    private TextView lblCustomAlarms;
    private LinearLayout customAlarmsListContainer;
    private Button btnAddCustomAlarm;
    private Button testBeatBtn;

    private TextView lblCreatorTelegram;
    private Button btnCreatorTelegram;
    private TextView lblTeamGroupTelegram;
    private Button btnTeamGroupTelegram;
    private TextView lblTeamChannelTelegram;
    private Button btnTeamChannelTelegram;
    private Button btnUserGuide;

    private TextView aboutTitleText;
    private TextView aboutSingleLineText;
    private final List<TextView> settingsSectionHeaders = new ArrayList<>();
    private final List<String[]> settingsSectionTitles = new ArrayList<>();
    private final List<LinearLayout> settingsSectionBodies = new ArrayList<>();
    private LinearLayout currentSettingsSection;
    private int settingsCategoryIndex = -1;

    private String language = "en";
    private boolean welcomeSpeechEnabled = true;
    private boolean goodbyeSpeechEnabled = true;
    private String themeMode = "auto";
    private String lastAppliedThemeKey = "";
    private boolean exitDialogShowing = false;
    private String timeFormat = "12h";
    private String speechStyle = TimeAudioPlayer.STYLE_THE_TIME_IS;
    private int intervalMinutes = 60;
    private String voiceProfile = "rose";
    private String voiceEngine = TimeAudioPlayer.ENGINE_TIME_VOICE;
    private String ttsEnginePackage = "";
    private String ttsLanguage = TimeAudioPlayer.TTS_LANG_AUTO;
    private float ttsSpeechRate = TimeAudioPlayer.DEFAULT_SPEECH_RATE;
    private int dateDisplayMode = TimeAudioPlayer.DATE_MODE_FULL;
    private String volumeStream = TimeAudioPlayer.VOLUME_MEDIA;
    private boolean vibrateEnabled = true;
    private boolean backgroundEnabled = true;
    private boolean dateFullMode = true;
    private boolean combineTimeDate = false;
    private int dateScheduleHour = 8;
    private int dateScheduleMinute = 0;
    private int dateScheduleTimesPerDay = 0;
    private boolean dateScheduleEnabled = false;
    private String dateScheduleMode = "auto";
    private int dateScheduleDaysMask = 0;
    private String dateScheduleManualTimes = "";
    private boolean activeWindowEnabled = false;
    private int startHour = 5;
    private int endHour = 23;
    private boolean chimeEnabled = true;
    private String chimeSound = "chime1.wav";
    private String alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
    private String alarmTime = "07:00";
    private boolean alarmEnabled = false;
    private List<ClockAlarmReceiver.CustomAlarmItem> customAlarms = new ArrayList<>();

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
        applyTextViewTypeface(welcomeMessageText, true);
        applyTextViewTypeface(openSettingsBtn, true);
        applyTextViewTypeface(ampmDisplayText, true);
        applyTextViewTypeface(dateDisplayText, true);
        applyTextViewTypeface(statusDisplayText, false);
        applyTextViewTypeface(speakNowBtn, true);
        applyTextViewTypeface(speakDateBtn, true);
        applyTextViewTypeface(khmerCalendarBtn, true);

        applyTextViewTypeface(settingsTitleText, true);
        applyTextViewTypeface(backBtn, true);

        applyTextViewTypeface(lblLanguage, true);
        applyTextViewTypeface(btnLanguage, true);
        applyTextViewTypeface(lblWelcomeSpeech, true);
        applyTextViewTypeface(btnWelcomeSpeech, true);
        applyTextViewTypeface(lblGoodbyeSpeech, true);
        applyTextViewTypeface(btnGoodbyeSpeech, true);
        applyTextViewTypeface(lblThemeMode, true);
        applyTextViewTypeface(btnThemeMode, true);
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
        applyTextViewTypeface(lblBackgroundMode, true);
        applyTextViewTypeface(btnBackgroundMode, true);
        applyTextViewTypeface(lblVolumeStream, true);
        applyTextViewTypeface(btnVolumeStream, true);
        applyTextViewTypeface(lblVolumeUpAction, true);
        applyTextViewTypeface(btnVolumeUpAction, true);
        applyTextViewTypeface(lblVolumeUpCount, true);
        applyTextViewTypeface(btnVolumeUpCount, true);
        applyTextViewTypeface(lblVolumeDownAction, true);
        applyTextViewTypeface(btnVolumeDownAction, true);
        applyTextViewTypeface(lblVolumeDownCount, true);
        applyTextViewTypeface(btnVolumeDownCount, true);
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
        applyTextViewTypeface(lblCustomAlarms, true);
        applyTextViewTypeface(btnAddCustomAlarm, true);
        applyTextViewTypeface(testBeatBtn, true);
        applyTextViewTypeface(lblCreatorTelegram, true);
        applyTextViewTypeface(btnCreatorTelegram, true);
        applyTextViewTypeface(lblTeamGroupTelegram, true);
        applyTextViewTypeface(btnTeamGroupTelegram, true);
        applyTextViewTypeface(lblTeamChannelTelegram, true);
        applyTextViewTypeface(btnTeamChannelTelegram, true);
        for (TextView sectionHeader : settingsSectionHeaders) applyTextViewTypeface(sectionHeader, true);
        applyTextViewTypeface(aboutTitleText, true);
        applyTextViewTypeface(aboutSingleLineText, false);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ClockAlarmReceiver.installCrashHandler(this);
        ClockAlarmReceiver.addDiagnostic(this, "APP LIFECYCLE STARTED version=" + APP_VERSION_NAME);
        overridePendingTransition(0, 0);

        loadPreferences();
        buildNativeUI();
        applyLanguageAndValues();
        updateClockUI();

        timeAudioPlayer = new TimeAudioPlayer(this);
        new Handler(Looper.getMainLooper()).postDelayed(this::startPermissionSetupIfNeeded, 500);
        ClockAlarmReceiver.ensureBatteryMonitoringRegistered(this);

        // Initial alarm synchronization is handled in onResume().
    }

    private static final String PREF_PERMISSION_SETUP_DONE = "permission_setup_done";
    private static final String PREF_PERMISSION_SETUP_STATE = "permission_setup_state";

    private void finishPermissionSetup() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(PREF_PERMISSION_SETUP_DONE, true)
                .putInt(PREF_PERMISSION_SETUP_STATE, 6)
                .apply();
    }

    private void startPermissionSetupIfNeeded() {
        if (isFinishing()) return;
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean setupDone = prefs.getBoolean(PREF_PERMISSION_SETUP_DONE, false);
        boolean notificationMissing = !PermissionHelper.hasNotificationPermission(this);
        // This flag is evaluated only during the first automatic walkthrough.

        // Run the automatic permission walkthrough only once. If the user skips
        // a permission, the status remains visible in the manual Permission Helper.
        if (setupDone) return;

        if (notificationMissing) {
            new AlertDialog.Builder(this)
                    .setTitle(s("Allow notifications", "អនុញ្ញាតការជូនដំណឹង"))
                    .setMessage(s("Talking Clock uses notifications to keep alarm and reminder information visible. Allow this permission?",
                            "Talking Clock ប្រើការជូនដំណឹង ដើម្បីបង្ហាញព័ត៌មាន Alarm និង Reminder។ តើអ្នកអនុញ្ញាតទេ?"))
                    .setPositiveButton(s("Allow", "អនុញ្ញាត"), (d, w) ->
                            PermissionHelper.requestRuntimePermissionsIfNeeded(this))
                    .setNegativeButton(s("Continue", "បន្ត"), (d, w) -> showExactAlarmPermissionStep())
                    .setOnCancelListener(d -> showExactAlarmPermissionStep())
                    .show();
            return;
        }
        showExactAlarmPermissionStep();
    }

    private void showExactAlarmPermissionStep() {
        if (isFinishing()) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || PermissionHelper.canScheduleExactAlarms(this)) {
            showBatteryPermissionStep();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(s("Allow alarms and reminders", "អនុញ្ញាតម៉ោងរោទ៍ និងការរំលឹក"))
                .setMessage(s("Exact alarm access helps scheduled announcements and reminders run at the selected time. Android will open its permission settings.",
                        "សិទ្ធិ Exact Alarm ជួយឱ្យការប្រកាសម៉ោង និង Reminder ដំណើរការតាមពេលដែលបានកំណត់។ Android នឹងបើកទំព័រកំណត់សិទ្ធិ។"))
                .setPositiveButton(s("Allow", "អនុញ្ញាត"), (d, w) -> {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putInt(PREF_PERMISSION_SETUP_STATE, 3).apply();
                    PermissionHelper.openExactAlarmSettings(this);
                })
                .setNegativeButton(s("Don't allow", "កុំអនុញ្ញាត"), (d, w) -> finishPermissionSetup())
                .setOnCancelListener(d -> finishPermissionSetup())
                .show();
    }

    private void showBatteryPermissionStep() {
        if (isFinishing()) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || PermissionHelper.isBatteryUnrestricted(this)) {
            finishPermissionSetup();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(s("Allow unrestricted battery use", "អនុញ្ញាតការប្រើប្រាស់ថ្មដោយមិនកំណត់"))
                .setMessage(s("This optional Android setting can reduce delays to background reminders. You can choose not to allow it; the app will not ask again automatically.",
                        "ការកំណត់ Android ជាជម្រើសនេះអាចជួយកាត់បន្ថយការពន្យារពេល Reminder នៅផ្ទៃខាងក្រោយ។ អ្នកអាចមិនអនុញ្ញាតបាន ហើយកម្មវិធីនឹងមិនស្នើសុំម្ដងទៀតដោយស្វ័យប្រវត្តិទេ។"))
                .setPositiveButton(s("Allow", "អនុញ្ញាត"), (d, w) -> {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putInt(PREF_PERMISSION_SETUP_STATE, 5).apply();
                    PermissionHelper.openBatterySettings(this);
                })
                .setNegativeButton(s("Don't allow", "កុំអនុញ្ញាត"), (d, w) -> finishPermissionSetup())
                .setOnCancelListener(d -> finishPermissionSetup())
                .show();
    }

    private static final String PREF_VOLUME_SHORTCUT_BATTERY_PROMPTED = "volume_shortcut_battery_prompted";
    private static final String PREF_VOLUME_SHORTCUT_BATTERY_REQUEST_PENDING = "volume_shortcut_battery_request_pending";

    private boolean hasEnabledVolumeShortcuts() {
        return "time".equals(volumeUpAction) || "date".equals(volumeUpAction)
                || "time".equals(volumeDownAction) || "date".equals(volumeDownAction);
    }

    /**
     * A configured MediaSession shortcut depends on Android keeping its foreground
     * service alive while the display is off. Offer the battery exemption at the
     * moment the user enables a shortcut, rather than relying only on the first-run
     * reminder permission walkthrough.
     */
    private void maybePromptVolumeShortcutBatteryExemption() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || PermissionHelper.isBatteryUnrestricted(this)
                || !hasEnabledVolumeShortcuts()) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(PREF_VOLUME_SHORTCUT_BATTERY_PROMPTED, false)) return;
        prefs.edit().putBoolean(PREF_VOLUME_SHORTCUT_BATTERY_PROMPTED, true).apply();

        ClockAlarmReceiver.addDiagnostic(this,
                "VOLUME_SHORTCUT_BATTERY_EXEMPTION_PROMPT shown=true granted=false");
        new AlertDialog.Builder(this)
                .setTitle(s("Keep Volume Shortcuts available", "រក្សាផ្លូវកាត់ Volume ឱ្យដំណើរការជាប់លាប់"))
                .setMessage(s(
                        "Android battery optimization can delay or stop the background service that receives Volume Up/Down shortcuts while the screen is locked or off. Allow unrestricted battery use to improve reliability. Android will open the system permission page; you must approve it there. This does not guarantee that every phone manufacturer's extra battery controls will be disabled.",
                        "ការសន្សំថ្មរបស់ Android អាចពន្យារពេល ឬបញ្ឈប់សេវាផ្ទៃខាងក្រោយដែលទទួលប៊ូតុង Volume Up/Down ពេលអេក្រង់ចាក់សោ ឬបិទ។ សូមអនុញ្ញាតការប្រើប្រាស់ថ្មដោយមិនកំណត់ ដើម្បីជួយឱ្យផ្លូវកាត់មានស្ថិរភាព។ Android នឹងបើកទំព័រសិទ្ធិប្រព័ន្ធ ហើយអ្នកត្រូវចុចអនុញ្ញាតនៅទីនោះ។ វាមិនធានាថាការកំណត់សន្សំថ្មបន្ថែមរបស់គ្រប់ម៉ាកទូរស័ព្ទនឹងត្រូវបានបិទទាំងអស់ទេ។"))
                .setPositiveButton(s("Open battery permission", "បើកសិទ្ធិថ្ម"), (dialog, which) -> {
                    prefs.edit().putBoolean(PREF_VOLUME_SHORTCUT_BATTERY_REQUEST_PENDING, true).apply();
                    PermissionHelper.openBatterySettings(this);
                })
                .setNegativeButton(s("Not now", "ពេលក្រោយ"), (dialog, which) ->
                        ClockAlarmReceiver.addDiagnostic(this,
                                "VOLUME_SHORTCUT_BATTERY_EXEMPTION_PROMPT declined=true"))
                .setOnCancelListener(dialog -> ClockAlarmReceiver.addDiagnostic(this,
                        "VOLUME_SHORTCUT_BATTERY_EXEMPTION_PROMPT cancelled=true"))
                .show();
    }

    private void handleVolumeShortcutBatteryPermissionResume() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (!prefs.getBoolean(PREF_VOLUME_SHORTCUT_BATTERY_REQUEST_PENDING, false)) return;
        prefs.edit().putBoolean(PREF_VOLUME_SHORTCUT_BATTERY_REQUEST_PENDING, false).apply();
        boolean unrestricted = PermissionHelper.isBatteryUnrestricted(this);
        ClockAlarmReceiver.addDiagnostic(this,
                "VOLUME_SHORTCUT_BATTERY_EXEMPTION_RESULT granted=" + unrestricted);
        if (unrestricted) {
            Toast.makeText(this,
                    s("Unrestricted battery use allowed. Volume Shortcuts should be more reliable.",
                      "បានអនុញ្ញាតការប្រើប្រាស់ថ្មដោយមិនកំណត់។ ផ្លូវកាត់ Volume គួរតែមានស្ថិរភាពជាងមុន។"),
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this,
                    s("Battery restriction is still active. You can retry in Settings > Alarm & Reminder Permissions.",
                      "ការរឹតត្បិតថ្មនៅតែសកម្ម។ អ្នកអាចសាកល្បងម្ដងទៀតនៅ Settings > Alarm & Reminder Permissions។"),
                    Toast.LENGTH_LONG).show();
        }
        if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
            applyLanguageAndValues();
        }
    }

    private void handlePermissionSetupResume() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(PREF_PERMISSION_SETUP_DONE, false)) return;
        int state = prefs.getInt(PREF_PERMISSION_SETUP_STATE, 0);
        if (state == 3) {
            // Android Settings has returned. Continue only if granted.
            // If skipped, complete this one-time walkthrough; the user can retry
            // later from the manual Permission Helper button.
            if (PermissionHelper.canScheduleExactAlarms(this)) {
                showBatteryPermissionStep();
            } else {
                finishPermissionSetup();
            }
        } else if (state == 5) {
            // Battery exemption is optional; finish after the user returns.
            finishPermissionSetup();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        ClockAlarmReceiver.addDiagnostic(this, "APP LIFECYCLE RESUMED");
        overridePendingTransition(0, 0);
        handlePermissionSetupResume();
        handleVolumeShortcutBatteryPermissionResume();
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
            // Re-sync saved schedules when returning from Android Settings, so alarms
            // begin only after the user has manually granted exact-alarm access.
            bgExecutor.execute(() -> {
                try {
                    syncBackgroundServicesAndAlarms();
                    KhmerObservanceReminder.scheduleAll(getApplicationContext());
                } catch (Throwable error) {
                    ClockAlarmReceiver.addDiagnostic(this, "ERROR SOURCE=KHMER_OBSERVANCE_REMINDER | RESYNC_FAILED | " + error);
                }
            });
            if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
                applyLanguageAndValues();
            }
            lastAppliedThemeKey = "";
            applyAppTheme(Calendar.getInstance());
            clockHandler.removeCallbacks(clockRunnable);
            clockHandler.post(clockRunnable);
            updateStatusText();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        ClockAlarmReceiver.addDiagnostic(this, "APP LIFECYCLE PAUSED");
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
        Context appContext = getApplicationContext();
        // setBackgroundMode() already starts/updates the service and synchronizes
        // the configured MediaSession shortcuts. Avoid issuing a second start request.
        if (!backgroundEnabled) {
            // Background OFF stops the persistent idle service only.
            // Keep all user-configured AlarmManager schedules active; the receiver
            // starts a short-lived playback foreground service only when audio is due.
            TalkingClockForegroundService.setBackgroundMode(appContext, false);
            ClockAlarmReceiver.ensureBatteryMonitoringRegistered(appContext);
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
            scheduleDateAnnouncementAlarm();
            scheduleCustomRemindersAlarm();
            return;
        }
        // Keep the user-enabled background foreground service alive independently of audio playback.
        TalkingClockForegroundService.setBackgroundMode(appContext, true);
        ClockAlarmReceiver.ensureBatteryMonitoringRegistered(appContext);
        schedulePeriodicAlarm();
        scheduleCustomAlarm();
        scheduleDateAnnouncementAlarm();
        scheduleCustomRemindersAlarm();
    }

    private void openSettingsView() {
        ClockAlarmReceiver.addDiagnostic(this, "SOURCE=SETTINGS_USER_CHANGE | OPEN");
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        refreshInstalledTtsEnginesAsync();
        applyLanguageAndValues();
        transitionScreens(mainScreen, settingsScreen, true);
        showSettingsMenu();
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
        ClockAlarmReceiver.addDiagnostic(this, "SOURCE=SETTINGS_USER_CHANGE | CLOSE");
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        autoApplyAndSave();
        settingsCategoryIndex = -1;
        transitionScreens(settingsScreen, mainScreen, false);
        if (speakNowBtn != null) {
            speakNowBtn.setVisibility(View.VISIBLE);
        }
        if (speakDateBtn != null) {
            speakDateBtn.setVisibility(View.VISIBLE);
        }
        if (openSettingsBtn != null) {
            openSettingsBtn.post(openSettingsBtn::requestFocus);
        }
    }

    private void openTelegramLink(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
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
        int percent = Math.round(clamped * 100.0f);
        if (percent == 100) {
            return s("100% (Normal)", "100% (ធម្មតា)");
        }
        if (percent < 100) {
            return s(percent + "% (Slower)", percent + "% (ថយល្បឿន)");
        }
        return s(percent + "% (Faster)", percent + "% (បង្កើនល្បឿន)");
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

    private void showDiagnosticLogDialog() {
        String log = ClockAlarmReceiver.getDiagnostics(this);
        SharedPreferences p = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        String status = s("Current status: ", "ស្ថានភាពបច្ចុប្បន្ន៖ ")
                + "Background Mode=" + (backgroundEnabled ? "ON" : "OFF")
                + ", interval=" + p.getInt(ClockAlarmReceiver.KEY_INTERVAL, 60) + " min\n\n";
        String body = status + ((log == null || log.trim().isEmpty())
                ? s("No events recorded yet. Check again after the next scheduled time.", "មិនទាន់មានកំណត់ហេតុទេ។ សូមពិនិត្យម្ដងទៀតក្រោយម៉ោងកំណត់បន្ទាប់។")
                : log);
        new AlertDialog.Builder(this)
                .setTitle(s("Diagnostic Log", "កំណត់ហេតុពិនិត្យបញ្ហា"))
                .setMessage(body)
                .setPositiveButton(s("Close", "បិទ"), null)
                .setNegativeButton(s("Clear Log", "សម្អាតកំណត់ហេតុ"), (d, which) -> {
                    new AlertDialog.Builder(this)
                            .setMessage(s("Clear all diagnostic log entries?", "តើអ្នកចង់សម្អាតកំណត់ហេតុទាំងអស់មែនទេ?"))
                            .setNegativeButton(s("Cancel", "បោះបង់"), null)
                            .setPositiveButton(s("Clear", "សម្អាត"), (confirm, selected) -> {
                                ClockAlarmReceiver.clearDiagnostics(this);
                                Toast.makeText(this,
                                        s("Diagnostic log cleared.", "បានសម្អាតកំណត់ហេតុរួចរាល់។"),
                                        Toast.LENGTH_SHORT).show();
                            }).show();
                })
                .setNeutralButton(s("Copy Log", "ចម្លងកំណត់ហេតុ"), (d, which) -> {
                    android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard == null) {
                        Toast.makeText(this, s("Could not access clipboard. Log was kept.", "មិនអាចប្រើ Clipboard បានទេ។ កំណត់ហេតុនៅតែរក្សាទុក។"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    try {
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Talking Clock diagnostic log", body));
                        boolean cleared = ClockAlarmReceiver.clearDiagnosticsAfterCopy(this, log == null ? "" : log);
                        Toast.makeText(this, cleared
                                ? s("Log copied. A new log session has started.", "បានចម្លងកំណត់ហេតុ។ បានចាប់ផ្តើមកំណត់ហេតុថ្មី។")
                                : s("Log copied. New events were preserved; please copy again to clear the remaining log.", "បានចម្លងកំណត់ហេតុ។ ព្រឹត្តិការណ៍ថ្មីត្រូវបានរក្សាទុក សូមចម្លងម្ដងទៀតដើម្បីសម្អាតកំណត់ហេតុដែលនៅសល់។"), Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, s("Copy failed. Log was kept.", "ចម្លងមិនបានសម្រេចទេ។ កំណត់ហេតុនៅតែរក្សាទុក។"), Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void showPermissionHelperDialog() {
        final boolean notifOk = PermissionHelper.hasNotificationPermission(this);
        final boolean exactOk = PermissionHelper.canScheduleExactAlarms(this);
        final boolean batOk = PermissionHelper.isBatteryUnrestricted(this);

        String okStr = s("Allowed", "បានអនុញ្ញាត");
        String needStr = s("Not allowed", "មិនទាន់អនុញ្ញាត");
        String optionalStr = s("Optional", "ជាជម្រើស");

        String msg = s("Notifications: ", "ការជូនដំណឹង (Notifications): ") + (notifOk ? okStr : needStr) + "\n"
                + s("Alarms & reminders: ", "ម៉ោងរោទ៍ និងការរំលឹក (Alarms & reminders): ") + (exactOk ? okStr : needStr) + "\n"
                + s("Unrestricted Battery: ", "ថ្មមិនជាប់កំណត់ (Unrestricted Battery): ") + (batOk ? okStr : optionalStr)
                + "\n\n"
                + s("Press the button below to check and guide you through each permission in order.",
                        "ចុចប៊ូតុងខាងក្រោម ដើម្បីពិនិត្យ និងណែនាំអនុញ្ញាតសិទ្ធិម្ដងមួយៗតាមលំដាប់។");

        new AlertDialog.Builder(this)
                .setTitle(s("Set up all app permissions", "រៀបចំសិទ្ធិកម្មវិធីទាំងអស់"))
                .setMessage(msg)
                .setPositiveButton(s("Start permission setup", "ចាប់ផ្ដើមរៀបចំសិទ្ធិ"), (d, w) -> {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putBoolean(PREF_PERMISSION_SETUP_DONE, false)
                            .putInt(PREF_PERMISSION_SETUP_STATE, 0)
                            .apply();
                    startPermissionSetupIfNeeded();
                })
                .setNegativeButton(s("Close", "បិទ"), null)
                .show();
    }

    @Override
    public void onBackPressed() {
        if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
            if (settingsCategoryIndex >= 0) {
                showSettingsMenu();
            } else {
                closeSettingsView();
            }
            return;
        }
        exitApplicationWithThanks();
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
            SharedPreferences permissionPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            if (!permissionPrefs.getBoolean(PREF_PERMISSION_SETUP_DONE, false)
                    && permissionPrefs.getInt(PREF_PERMISSION_SETUP_STATE, 0) == 0) {
                // Continue the sequence after the runtime permission dialog whether
                // the user grants or denies Notifications.
                showExactAlarmPermissionStep();
            }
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

    private boolean shouldAnimateScreenTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()) {
            return false;
        }
        AccessibilityManager accessibilityManager =
                (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        return accessibilityManager == null || !accessibilityManager.isTouchExplorationEnabled();
    }

    private void transitionScreens(View outgoing, View incoming, boolean forward) {
        if (outgoing == null || incoming == null) return;
        outgoing.animate().cancel();
        incoming.animate().cancel();
        if (!shouldAnimateScreenTransitions()) {
            outgoing.setVisibility(View.GONE);
            outgoing.setAlpha(1f);
            outgoing.setTranslationX(0f);
            incoming.setAlpha(1f);
            incoming.setTranslationX(0f);
            incoming.setVisibility(View.VISIBLE);
            return;
        }
        incoming.setVisibility(View.VISIBLE);
        incoming.setAlpha(0f);
        incoming.setTranslationX(dp(forward ? 10 : -10));
        incoming.animate().alpha(1f).translationX(0f).setDuration(150).start();
        outgoing.animate()
                .alpha(0f)
                .translationX(dp(forward ? -8 : 8))
                .setDuration(130)
                .withEndAction(() -> {
                    outgoing.setVisibility(View.GONE);
                    outgoing.setAlpha(1f);
                    outgoing.setTranslationX(0f);
                })
                .start();
    }

    private void animateSettingsContent() {
        if (settingsBody == null) return;
        settingsBody.animate().cancel();
        if (!shouldAnimateScreenTransitions()) {
            settingsBody.setAlpha(1f);
            return;
        }
        settingsBody.setAlpha(0f);
        settingsBody.animate().alpha(1f).setDuration(140).start();
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        );
    }

    private GradientDrawable makeGradientBg(int topColor, int bottomColor, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topColor, bottomColor});
        d.setCornerRadius(dp(radiusDp));
        if (strokeColor != Color.TRANSPARENT) d.setStroke(dp(1), strokeColor);
        return d;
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
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.US);
        int dot = value.lastIndexOf('.');
        if (dot > 0) value = value.substring(0, dot);
        if ("chime2".equals(value) || "2".equals(value)) return "chime2.wav";
        if ("chime3".equals(value) || "3".equals(value)) return "chime3.wav";
        return "chime1.wav";
    }

    private void loadPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String sysLang = Locale.getDefault().getLanguage();
        String defaultLang = (sysLang != null && sysLang.toLowerCase(Locale.US).startsWith("km")) ? "km" : "en";

        language = prefs.getString("language", defaultLang);
        welcomeSpeechEnabled = prefs.getBoolean("welcomeSpeechEnabled", true);
        goodbyeSpeechEnabled = prefs.getBoolean("goodbyeSpeechEnabled", true);
        themeMode = prefs.getString("themeMode", "auto");
        if (!"auto".equals(themeMode) && !"light".equals(themeMode) && !"dark".equals(themeMode)) themeMode = "auto";
        if (!"km".equals(language) && !"en".equals(language)) {
            language = "en";
        }
        timeFormat = prefs.getString("timeFormat", "12h");
        if (!"24h".equals(timeFormat) && !"12h".equals(timeFormat)) {
            timeFormat = "12h";
        }
        voiceProfile = TimeAudioPlayer.normalizeVoiceProfile(prefs.getString(TimeAudioPlayer.KEY_VOICE_PROFILE, "rose"));
        voiceEngine = TimeAudioPlayer.normalizeVoiceEngine(
                prefs.getString(TimeAudioPlayer.KEY_VOICE_ENGINE, TimeAudioPlayer.ENGINE_TIME_VOICE)
        );
        if (TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)) {
            speechStyle = prefs.getString("speechStyle_phone_tts",
                    prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS));
        } else {
            speechStyle = prefs.getString("speechStyle_" + voiceProfile,
                    prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS));
        }
        if (!getAvailableSpeechStyleKeys().contains(speechStyle)) {
            speechStyle = getDefaultSpeechStyle();
        }

        intervalMinutes = prefs.getInt("intervalMinutes", 60);
        ttsEnginePackage = prefs.getString(TimeAudioPlayer.KEY_TTS_ENGINE, "");
        ttsLanguage = TimeAudioPlayer.normalizeTtsLanguage(
                prefs.getString(TimeAudioPlayer.KEY_TTS_LANGUAGE, TimeAudioPlayer.TTS_LANG_AUTO)
        );
        ttsSpeechRate = TimeAudioPlayer.getTtsSpeechRate(this);
        dateDisplayMode = TimeAudioPlayer.resolveDateDisplayMode(prefs);
        dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);

        volumeStream = TimeAudioPlayer.normalizeVolumeStream(
                prefs.getString(TimeAudioPlayer.KEY_VOLUME_STREAM, TimeAudioPlayer.VOLUME_MEDIA)
        );
        volumeUpAction = prefs.getString(TalkingClockForegroundService.KEY_UP_ACTION, "off");
        volumeUpCount = prefs.getInt(TalkingClockForegroundService.KEY_UP_COUNT, 2) == 3 ? 3 : 2;
        volumeDownAction = prefs.getString(TalkingClockForegroundService.KEY_DOWN_ACTION, "off");
        volumeDownCount = prefs.getInt(TalkingClockForegroundService.KEY_DOWN_COUNT, 2) == 3 ? 3 : 2;
        vibrateEnabled = prefs.getBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, true);
        backgroundEnabled = prefs.getBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, true);
        combineTimeDate = prefs.getBoolean(TimeAudioPlayer.KEY_COMBINE_TIME_DATE, false);
        dateScheduleHour = Math.max(0, Math.min(23, prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_HOUR, 8)));
        dateScheduleMinute = Math.max(0, Math.min(55, (prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MINUTE, 0) / 5) * 5));
        dateScheduleTimesPerDay = Math.max(0, Math.min(24, prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_TIMES_PER_DAY, 0)));
        dateScheduleEnabled = prefs.getBoolean(ClockAlarmReceiver.KEY_DATE_SCHEDULE_ENABLED, false);
        dateScheduleMode = prefs.getString(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MODE, "auto");
        if (!"manual".equals(dateScheduleMode)) dateScheduleMode = "auto";
        dateScheduleDaysMask = prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_DAYS_MASK, 0) & 0x7F;
        dateScheduleManualTimes = prefs.getString(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MANUAL_TIMES, "");
        activeWindowEnabled = prefs.getBoolean("activeWindowEnabled", false);
        startHour = Math.max(0, Math.min(23, prefs.getInt("startHour", 5)));
        endHour = Math.max(0, Math.min(23, prefs.getInt("endHour", 23)));
        chimeEnabled = prefs.getBoolean("chimeEnabled", true);
        chimeSound = normalizeChimeSoundFile(prefs.getString("chimeSound", "chime1.wav"));
        alarmSound = prefs.getString("alarmSound", TimeAudioPlayer.ALARM_ROOSTER);
        if (!TimeAudioPlayer.ALARM_ROOSTER.equals(alarmSound) && !TimeAudioPlayer.ALARM_BEEP.equals(alarmSound)) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }
        alarmTime = prefs.getString("alarmTime", "07:00");
        alarmEnabled = prefs.getBoolean("alarmEnabled", false);
        customAlarms = ClockAlarmReceiver.loadCustomAlarms(prefs);

        customReminders = ClockAlarmReceiver.loadCustomReminders(prefs);
        batteryReminders = ClockAlarmReceiver.loadBatteryReminders(prefs);
    }

    private void savePreferences() {
        chimeSound = normalizeChimeSoundFile(chimeSound);
        volumeStream = TimeAudioPlayer.normalizeVolumeStream(volumeStream);
        voiceEngine = TimeAudioPlayer.normalizeVoiceEngine(voiceEngine);
        ttsLanguage = TimeAudioPlayer.normalizeTtsLanguage(ttsLanguage);
        ttsSpeechRate = TimeAudioPlayer.clampSpeechRate(ttsSpeechRate);
        dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        ed.putString("language", language);
        ed.putBoolean("welcomeSpeechEnabled", welcomeSpeechEnabled);
        ed.putBoolean("goodbyeSpeechEnabled", goodbyeSpeechEnabled);
        ed.putString("themeMode", themeMode);
        ed.putString("timeFormat", timeFormat);
        ed.putString("speechStyle", speechStyle);
        if (TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)) {
            ed.putString("speechStyle_phone_tts", speechStyle);
        } else {
            ed.putString("speechStyle_" + voiceProfile, speechStyle);
        }
        ed.putInt("intervalMinutes", intervalMinutes);
        ed.putString("voiceProfile", voiceProfile);
        ed.putString(TimeAudioPlayer.KEY_VOICE_ENGINE, voiceEngine);
        ed.putString(TimeAudioPlayer.KEY_TTS_ENGINE, ttsEnginePackage != null ? ttsEnginePackage : "");
        ed.putString(TimeAudioPlayer.KEY_TTS_LANGUAGE, ttsLanguage);
        ed.putFloat(TimeAudioPlayer.KEY_TTS_SPEECH_RATE, ttsSpeechRate);
        ed.putInt(TimeAudioPlayer.KEY_DATE_DISPLAY_MODE, dateDisplayMode);
        ed.putString(TimeAudioPlayer.KEY_VOLUME_STREAM, volumeStream);
        ed.putString(TalkingClockForegroundService.KEY_UP_ACTION, volumeUpAction);
        ed.putInt(TalkingClockForegroundService.KEY_UP_COUNT, volumeUpCount);
        ed.putString(TalkingClockForegroundService.KEY_DOWN_ACTION, volumeDownAction);
        ed.putInt(TalkingClockForegroundService.KEY_DOWN_COUNT, volumeDownCount);
        ed.putBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, vibrateEnabled);
        ed.putBoolean(ClockAlarmReceiver.KEY_BACKGROUND_ENABLED, backgroundEnabled);
        ed.putBoolean(TimeAudioPlayer.KEY_DATE_FULL_MODE, dateFullMode);
        ed.putBoolean(TimeAudioPlayer.KEY_COMBINE_TIME_DATE, combineTimeDate);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_HOUR, dateScheduleHour);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MINUTE, dateScheduleMinute);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_TIMES_PER_DAY, dateScheduleTimesPerDay);
        ed.putBoolean(ClockAlarmReceiver.KEY_DATE_SCHEDULE_ENABLED, dateScheduleEnabled);
        ed.putString(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MODE, dateScheduleMode);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_DAYS_MASK, dateScheduleDaysMask);
        ed.putString(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MANUAL_TIMES, dateScheduleManualTimes);
        ed.putBoolean("activeWindowEnabled", activeWindowEnabled);
        ed.putInt("startHour", startHour);
        ed.putInt("endHour", endHour);
        ed.putBoolean("chimeEnabled", chimeEnabled);
        ed.putString("chimeSound", chimeSound);
        ed.putString("alarmSound", alarmSound);
        ed.putString("alarmTime", alarmTime);
        ed.putBoolean("alarmEnabled", alarmEnabled);
        ed.apply();

        ClockAlarmReceiver.saveCustomAlarms(this, prefs, customAlarms);
        ClockAlarmReceiver.saveCustomReminders(prefs, customReminders);
        ClockAlarmReceiver.saveBatteryReminders(prefs, batteryReminders);
    }

    private void autoApplyAndSave() {
        ClockAlarmReceiver.addDiagnostic(this, "SOURCE=SETTINGS_USER_CHANGE | SAVE");
        savePreferences();
        if (timeAudioPlayer != null) {
            timeAudioPlayer.refreshVoiceProfile(this);
        }
        applyLanguageAndValues();
        updateClockUI();
        bgExecutor.execute(this::syncBackgroundServicesAndAlarms);
    }

    private void buildNativeUI() {
        int bgDark = Color.parseColor("#071426");
        int cardBg = Color.parseColor("#10243A");
        int borderCol = Color.parseColor("#294A68");
        int goldCol = Color.parseColor("#F6C85F");
        int cyanCol = Color.parseColor("#58D6D0");
        int btnBg = Color.parseColor("#183650");

        rootContainer = new FrameLayout(this);
        rootContainer.setBackground(makeGradientBg(bgDark, Color.parseColor("#0A1D32"), Color.TRANSPARENT, 0));

        mainScreen = new LinearLayout(this);
        mainScreen.setOrientation(LinearLayout.VERTICAL);
        mainScreen.setPadding(dp(16), dp(16), dp(16), dp(20));
        mainScreen.setGravity(Gravity.FILL_HORIZONTAL);
        mainScreen.setVisibility(View.VISIBLE);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(14), dp(12), dp(14), dp(12));
        topBar.setBackground(makeGradientBg(cardBg, Color.parseColor("#0B2138"), borderCol, 18));
        topBar.setElevation(dp(3));

        ImageView brandLogo = new ImageView(this);
        int brandLogoId = getResources().getIdentifier("kula_clock_logo", "drawable", getPackageName());
        if (brandLogoId != 0) brandLogo.setImageResource(brandLogoId);
        brandLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        // Decorative logo only: keep it out of TalkBack navigation.
        brandLogo.setContentDescription(null);
        brandLogo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        brandLogo.setFocusable(false);
        brandLogo.setFocusableInTouchMode(false);
        brandLogo.setClickable(false);
        brandLogo.setLongClickable(false);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        logoLp.rightMargin = dp(12);
        topBar.addView(brandLogo, logoLp);

        appTitleText = new TextView(this);
        appTitleText.setTextColor(Color.WHITE);
        appTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        appTitleText.setTypeface(null, Typeface.BOLD);
        appTitleText.setLineSpacing(dp(5), 1.2f);
        topBar.addView(appTitleText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        openSettingsBtn = new Button(this);
        openSettingsBtn.setAllCaps(false);
        openSettingsBtn.setTextColor(goldCol);
        openSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        openSettingsBtn.setTypeface(null, Typeface.BOLD);
        openSettingsBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        openSettingsBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#37647A"), 12));
        LinearLayout.LayoutParams openSetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        openSetLp.leftMargin = dp(8);
        topBar.addView(openSettingsBtn, openSetLp);

        mainScreen.addView(topBar);

        welcomeMessageText = new TextView(this);
        welcomeMessageText.setTextColor(Color.parseColor("#F6C85F"));
        welcomeMessageText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        welcomeMessageText.setTypeface(null, Typeface.BOLD);
        welcomeMessageText.setGravity(Gravity.CENTER);
        welcomeMessageText.setPadding(dp(8), dp(10), dp(8), dp(6));
        welcomeMessageText.setLineSpacing(dp(3), 1.1f);
        mainScreen.addView(welcomeMessageText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout clockCard = new LinearLayout(this);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setGravity(Gravity.CENTER);
        clockCard.setPadding(dp(16), dp(22), dp(16), dp(22));
        clockCard.setBackground(makeGradientBg(cardBg, Color.parseColor("#15344E"), Color.parseColor("#4A7D84"), 24));
        clockCard.setElevation(dp(5));
        LinearLayout.LayoutParams clockCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clockCardLp.topMargin = dp(14);
        clockCardLp.bottomMargin = dp(14);

        timeDisplayText = new TextView(this);
        timeDisplayText.setText("--:--:--");
        timeDisplayText.setTextColor(Color.WHITE);
        timeDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        timeDisplayText.setTypeface(Typeface.DEFAULT_BOLD);
        timeDisplayText.setGravity(Gravity.CENTER);
        clockCard.addView(timeDisplayText);

        ampmDisplayText = new TextView(this);
        ampmDisplayText.setText("AM");
        ampmDisplayText.setTextColor(goldCol);
        ampmDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        ampmDisplayText.setTypeface(null, Typeface.BOLD);
        ampmDisplayText.setPadding(dp(16), dp(6), dp(16), dp(6));
        ampmDisplayText.setBackground(makeCardBg(Color.parseColor("#302B1B"), Color.parseColor("#8B7135"), 20));
        LinearLayout.LayoutParams ampmParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ampmParams.topMargin = dp(10);
        clockCard.addView(ampmDisplayText, ampmParams);

        dateDisplayText = new TextView(this);
        dateDisplayText.setTextColor(Color.WHITE);
        dateDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        dateDisplayText.setTypeface(null, Typeface.BOLD);
        dateDisplayText.setGravity(Gravity.CENTER);
        dateDisplayText.setLineSpacing(dp(4), 1.2f);
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        dateParams.topMargin = dp(10);
        clockCard.addView(dateDisplayText, dateParams);

        statusDisplayText = new TextView(this);
        statusDisplayText.setTextColor(cyanCol);
        statusDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusDisplayText.setGravity(Gravity.CENTER);
        statusDisplayText.setLineSpacing(dp(5), 1.2f);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusParams.topMargin = dp(10);
        clockCard.addView(statusDisplayText, statusParams);

        mainScreen.addView(clockCard, clockCardLp);

        speakNowBtn = new Button(this);
        speakNowBtn.setAllCaps(false);
        speakNowBtn.setTextColor(bgDark);
        speakNowBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        speakNowBtn.setTypeface(null, Typeface.BOLD);
        speakNowBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
        speakNowBtn.setBackground(makeGradientBg(goldCol, Color.parseColor("#E9A94F"), Color.TRANSPARENT, 22));
        speakNowBtn.setElevation(dp(4));
        speakNowBtn.setMinHeight(dp(100));
        speakNowBtn.setGravity(Gravity.CENTER);
        speakNowBtn.setFocusable(true);
        speakNowBtn.setClickable(true);
        speakNowBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        speakNowBtn.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams speakTimeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(100)
        );
        mainScreen.addView(speakNowBtn, speakTimeLp);

        speakDateBtn = new Button(this);
        speakDateBtn.setAllCaps(false);
        speakDateBtn.setTextColor(Color.WHITE);
        speakDateBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        speakDateBtn.setTypeface(null, Typeface.BOLD);
        speakDateBtn.setGravity(Gravity.CENTER);
        speakDateBtn.setPadding(dp(16), dp(16), dp(16), dp(16));
        speakDateBtn.setBackground(makeGradientBg(Color.parseColor("#14516A"), Color.parseColor("#236F82"), Color.parseColor("#65B8B0"), 22));
        speakDateBtn.setElevation(dp(3));
        speakDateBtn.setMinHeight(dp(100));
        speakDateBtn.setFocusable(true);
        speakDateBtn.setClickable(true);
        speakDateBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        speakDateBtn.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams speakDateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(100)
        );
        speakDateLp.topMargin = dp(14);
        mainScreen.addView(speakDateBtn, speakDateLp);

        khmerCalendarBtn = new Button(this);
        khmerCalendarBtn.setAllCaps(false);
        khmerCalendarBtn.setTextColor(Color.WHITE);
        khmerCalendarBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        khmerCalendarBtn.setTypeface(null, Typeface.BOLD);
        khmerCalendarBtn.setGravity(Gravity.CENTER);
        khmerCalendarBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
        khmerCalendarBtn.setBackground(makeGradientBg(Color.parseColor("#24523F"), Color.parseColor("#32785B"), Color.parseColor("#77B88A"), 22));
        khmerCalendarBtn.setElevation(dp(3));
        khmerCalendarBtn.setMinHeight(dp(84));
        khmerCalendarBtn.setFocusable(true);
        khmerCalendarBtn.setClickable(true);
        khmerCalendarBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams khmerCalendarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(84)
        );
        khmerCalendarLp.topMargin = dp(14);
        mainScreen.addView(khmerCalendarBtn, khmerCalendarLp);

        rootContainer.addView(mainScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        settingsScreen = new ScrollView(this);
        settingsScreen.setBackground(makeGradientBg(bgDark, Color.parseColor("#0A1D32"), Color.TRANSPARENT, 0));
        settingsScreen.setFillViewport(true);
        settingsScreen.setVisibility(View.GONE);

        settingsBody = new LinearLayout(this);
        settingsBody.setOrientation(LinearLayout.VERTICAL);
        settingsBody.setPadding(dp(16), dp(16), dp(16), dp(36));

        LinearLayout settingsHeader = new LinearLayout(this);
        settingsHeader.setOrientation(LinearLayout.HORIZONTAL);
        settingsHeader.setGravity(Gravity.CENTER_VERTICAL);
        settingsHeader.setPadding(dp(4), dp(4), dp(4), dp(12));

        settingsTitleText = new TextView(this);
        settingsTitleText.setTextColor(goldCol);
        settingsTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        settingsTitleText.setTypeface(null, Typeface.BOLD);
        settingsTitleText.setFocusable(true);
        settingsTitleText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        if (Build.VERSION.SDK_INT >= 28) settingsTitleText.setAccessibilityHeading(true);
        settingsHeader.addView(settingsTitleText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));

        backBtn = new Button(this);
        backBtn.setAllCaps(false);
        backBtn.setTextColor(goldCol);
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        backBtn.setTypeface(null, Typeface.BOLD);
        backBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        backBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#37647A"), 12));
        settingsHeader.addView(backBtn);

        settingsBody.addView(settingsHeader);

        addSettingsSection(settingsBody, "App Preferences", "ចំណូលចិត្តកម្មវិធី");
        SelectorField fLang = addSettingBox(settingsBody);
        lblLanguage = fLang.label;
        btnLanguage = fLang.button;
        SelectorField fWelcome = addSettingBox(settingsBody);
        lblWelcomeSpeech = fWelcome.label;
        btnWelcomeSpeech = fWelcome.button;
        SelectorField fGoodbye = addSettingBox(settingsBody);
        lblGoodbyeSpeech = fGoodbye.label;
        btnGoodbyeSpeech = fGoodbye.button;
        SelectorField fTheme = addSettingBox(settingsBody);
        lblThemeMode = fTheme.label;
        btnThemeMode = fTheme.button;

        addSettingsSection(settingsBody, "Speech and Voice", "ការនិយាយ និងសំឡេង");
        SelectorField fFmt = addSettingBox(settingsBody);
        lblFormat = fFmt.label;
        btnFormat = fFmt.button;

        SelectorField fStyle = addSettingBox(settingsBody);
        lblSpeechStyle = fStyle.label;
        btnSpeechStyle = fStyle.button;

        SelectorField fVoice = addSettingBox(settingsBody);
        lblVoice = fVoice.label;
        btnVoice = fVoice.button;

        SelectorField fEngine = addSettingBox(settingsBody);
        lblVoiceEngine = fEngine.label;
        btnVoiceEngine = fEngine.button;

        phoneTtsBox = createGroupBox(settingsBody);
        phoneTtsBox.setVisibility(View.GONE);

        SelectorField fPickEngine = addSettingBox(phoneTtsBox);
        lblSelectTtsEngine = fPickEngine.label;
        btnSelectTtsEngine = fPickEngine.button;

        SelectorField fTtsLang = addSettingBox(phoneTtsBox);
        lblTtsLanguage = fTtsLang.label;
        btnTtsLanguage = fTtsLang.button;

        SelectorField fTtsRate = addSettingBox(phoneTtsBox);
        lblTtsSpeechRate = fTtsRate.label;
        btnTtsSpeechRate = fTtsRate.button;

        addSettingsSection(settingsBody, "Reminders", "ការរំលឹក");
        customRemindersBox = createGroupBox(settingsBody);
        customRemindersBox.setVisibility(View.VISIBLE);
        lblCustomReminders = new TextView(this);
        lblCustomReminders.setTextColor(goldCol);
        lblCustomReminders.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lblCustomReminders.setTypeface(null, Typeface.BOLD);
        lblCustomReminders.setPadding(dp(4), dp(4), dp(4), dp(6));
        customRemindersBox.addView(lblCustomReminders);

        customRemindersListContainer = new LinearLayout(this);
        customRemindersListContainer.setOrientation(LinearLayout.VERTICAL);
        customRemindersBox.addView(customRemindersListContainer);

        btnAddCustomReminder = new Button(this);
        btnAddCustomReminder.setAllCaps(false);
        btnAddCustomReminder.setTextColor(bgDark);
        btnAddCustomReminder.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btnAddCustomReminder.setTypeface(null, Typeface.BOLD);
        btnAddCustomReminder.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnAddCustomReminder.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 12));
        LinearLayout.LayoutParams addRemLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        addRemLp.topMargin = dp(8);
        customRemindersBox.addView(btnAddCustomReminder, addRemLp);

        batteryRemindersBox = createGroupBox(settingsBody);
        batteryRemindersBox.setVisibility(View.VISIBLE);
        lblBatteryReminders = new TextView(this);
        lblBatteryReminders.setTextColor(goldCol);
        lblBatteryReminders.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lblBatteryReminders.setTypeface(null, Typeface.BOLD);
        lblBatteryReminders.setPadding(dp(4), dp(4), dp(4), dp(6));
        batteryRemindersBox.addView(lblBatteryReminders);

        batteryRemindersListContainer = new LinearLayout(this);
        batteryRemindersListContainer.setOrientation(LinearLayout.VERTICAL);
        batteryRemindersBox.addView(batteryRemindersListContainer);

        btnAddBatteryReminder = new Button(this);
        btnAddBatteryReminder.setAllCaps(false);
        btnAddBatteryReminder.setTextColor(bgDark);
        btnAddBatteryReminder.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btnAddBatteryReminder.setTypeface(null, Typeface.BOLD);
        btnAddBatteryReminder.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnAddBatteryReminder.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 12));
        LinearLayout.LayoutParams addBatLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        addBatLp.topMargin = dp(8);
        batteryRemindersBox.addView(btnAddBatteryReminder, addBatLp);

        addSettingsSection(settingsBody, "Background and Permissions", "ផ្ទៃខាងក្រោយ និងសិទ្ធិអនុញ្ញាត");
        SelectorField fPermHelper = addSettingBox(settingsBody);
        lblPermissionHelper = fPermHelper.label;
        btnPermissionHelper = fPermHelper.button;

        SelectorField fBackground = addSettingBox(settingsBody);
        lblBackgroundMode = fBackground.label;
        btnBackgroundMode = fBackground.button;

        addSettingsSection(settingsBody, "Volume Button Shortcuts", "ផ្លូវកាត់ប៊ូតុងបង្កើន/បន្ថយសំឡេង");
        SelectorField fVolUpAction = addSettingBox(settingsBody);
        lblVolumeUpAction = fVolUpAction.label;
        btnVolumeUpAction = fVolUpAction.button;
        SelectorField fVolUpCount = addSettingBox(settingsBody);
        lblVolumeUpCount = fVolUpCount.label;
        btnVolumeUpCount = fVolUpCount.button;
        SelectorField fVolDownAction = addSettingBox(settingsBody);
        lblVolumeDownAction = fVolDownAction.label;
        btnVolumeDownAction = fVolDownAction.button;
        SelectorField fVolDownCount = addSettingBox(settingsBody);
        lblVolumeDownCount = fVolDownCount.label;
        btnVolumeDownCount = fVolDownCount.button;

        addSettingsSection(settingsBody, "Date and Schedule", "កាលបរិច្ឆេទ និងកាលវិភាគ");
        SelectorField fInt = addSettingBox(settingsBody);
        lblInterval = fInt.label;
        btnInterval = fInt.button;

        SelectorField fDateMode = addSettingBox(settingsBody);
        lblDateMode = fDateMode.label;
        btnDateMode = fDateMode.button;

        SelectorField fDateEnabled = addSettingBox(settingsBody);
        lblDateScheduleEnabled = fDateEnabled.label;
        btnDateScheduleEnabled = fDateEnabled.button;
        SelectorField fDateScheduleMode = addSettingBox(settingsBody);
        lblDateScheduleMode = fDateScheduleMode.label;
        btnDateScheduleMode = fDateScheduleMode.button;
        SelectorField fDateScheduleDays = addSettingBox(settingsBody);
        lblDateScheduleDays = fDateScheduleDays.label;
        btnDateScheduleDays = fDateScheduleDays.button;

        SelectorField fCombine = addSettingBox(settingsBody);
        lblCombineTimeDate = fCombine.label;
        btnCombineTimeDate = fCombine.button;

        SelectorField fDateHour = addSettingBox(settingsBody);
        lblDateScheduleHour = fDateHour.label;
        btnDateScheduleHour = fDateHour.button;

        SelectorField fDateMin = addSettingBox(settingsBody);
        lblDateScheduleMinute = fDateMin.label;
        btnDateScheduleMinute = fDateMin.button;

        SelectorField fDateTimes = addSettingBox(settingsBody);
        lblDateScheduleTimes = fDateTimes.label;
        btnDateScheduleTimes = fDateTimes.button;

        SelectorField fWin = addSettingBox(settingsBody);
        lblWindowMode = fWin.label;
        btnWindowMode = fWin.button;

        customHoursBox = new LinearLayout(this);
        customHoursBox.setOrientation(LinearLayout.HORIZONTAL);
        customHoursBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams pairParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        pairParams.topMargin = dp(8);

        LinearLayout startWrap = new LinearLayout(this);
        startWrap.setOrientation(LinearLayout.VERTICAL);
        SelectorField fStart = addSettingBox(startWrap);
        lblStartHour = fStart.label;
        btnStartHour = fStart.button;
        LinearLayout.LayoutParams colLeftParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLeftParams.rightMargin = dp(5);
        customHoursBox.addView(startWrap, colLeftParams);

        LinearLayout endWrap = new LinearLayout(this);
        endWrap.setOrientation(LinearLayout.VERTICAL);
        SelectorField fEnd = addSettingBox(endWrap);
        lblEndHour = fEnd.label;
        btnEndHour = fEnd.button;
        LinearLayout.LayoutParams colRightParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colRightParams.leftMargin = dp(5);
        customHoursBox.addView(endWrap, colRightParams);

        currentSettingsSection.addView(customHoursBox, pairParams);

        addSettingsSection(settingsBody, "Audio and Alarm", "សំឡេង និងម៉ោងរោទ៍");
        SelectorField fVibrate = addSettingBox(settingsBody);
        lblVibrate = fVibrate.label;
        btnVibrate = fVibrate.button;

        SelectorField fVolStream = addSettingBox(settingsBody);
        lblVolumeStream = fVolStream.label;
        btnVolumeStream = fVolStream.button;

        SelectorField fPreChime = addSettingBox(settingsBody);
        lblPreChime = fPreChime.label;
        btnPreChime = fPreChime.button;

        LinearLayout chimeGroupCard = createGroupBox(settingsBody);
        SelectorField fChimeSound = addSettingBox(chimeGroupCard);
        lblChimeSound = fChimeSound.label;
        btnChimeSound = fChimeSound.button;

        testChimeBtn = new Button(this);
        testChimeBtn.setAllCaps(false);
        testChimeBtn.setTextColor(Color.WHITE);
        testChimeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        testChimeBtn.setTypeface(null, Typeface.BOLD);
        testChimeBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        testChimeBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#37647A"), 12));
        LinearLayout.LayoutParams testChimeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        testChimeParams.topMargin = dp(10);
        chimeGroupCard.addView(testChimeBtn, testChimeParams);

        LinearLayout alarmGroupCard = createGroupBox(settingsBody);
        SelectorField fAlarmSound = addSettingBox(alarmGroupCard);
        lblAlarmSound = fAlarmSound.label;
        btnAlarmSound = fAlarmSound.button;

        lblCustomAlarms = new TextView(this);
        lblCustomAlarms.setTextColor(goldCol);
        lblCustomAlarms.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lblCustomAlarms.setTypeface(null, Typeface.BOLD);
        lblCustomAlarms.setPadding(dp(4), dp(8), dp(4), dp(6));
        alarmGroupCard.addView(lblCustomAlarms);

        customAlarmsListContainer = new LinearLayout(this);
        customAlarmsListContainer.setOrientation(LinearLayout.VERTICAL);
        alarmGroupCard.addView(customAlarmsListContainer);

        btnAddCustomAlarm = new Button(this);
        btnAddCustomAlarm.setAllCaps(false);
        btnAddCustomAlarm.setTextColor(bgDark);
        btnAddCustomAlarm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btnAddCustomAlarm.setTypeface(null, Typeface.BOLD);
        btnAddCustomAlarm.setPadding(dp(14), dp(12), dp(14), dp(12));
        btnAddCustomAlarm.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 12));
        LinearLayout.LayoutParams addAlarmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        addAlarmLp.topMargin = dp(8);
        alarmGroupCard.addView(btnAddCustomAlarm, addAlarmLp);

        testBeatBtn = new Button(this);
        testBeatBtn.setAllCaps(false);
        testBeatBtn.setTextColor(Color.WHITE);
        testBeatBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        testBeatBtn.setTypeface(null, Typeface.BOLD);
        testBeatBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        testBeatBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#37647A"), 12));
        LinearLayout.LayoutParams testBeatParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        testBeatParams.topMargin = dp(10);
        alarmGroupCard.addView(testBeatBtn, testBeatParams);

        addSettingsSection(settingsBody, "Help and About", "ជំនួយ និងអំពីកម្មវិធី");
        SelectorField fDiagnostic = addSettingBox(settingsBody);
        lblDiagnosticLog = fDiagnostic.label;
        btnDiagnosticLog = fDiagnostic.button;

        SelectorField fCreatorTelegram = addSettingBox(settingsBody);
        lblCreatorTelegram = fCreatorTelegram.label;
        btnCreatorTelegram = fCreatorTelegram.button;

        SelectorField fTeamGroupTelegram = addSettingBox(settingsBody);
        lblTeamGroupTelegram = fTeamGroupTelegram.label;
        btnTeamGroupTelegram = fTeamGroupTelegram.button;

        SelectorField fTeamChannelTelegram = addSettingBox(settingsBody);
        lblTeamChannelTelegram = fTeamChannelTelegram.label;
        btnTeamChannelTelegram = fTeamChannelTelegram.button;

        // Keep User Guide easy to find before the About App section.
        btnUserGuide = new Button(this);
        btnUserGuide.setAllCaps(false);
        btnUserGuide.setTextColor(bgDark);
        btnUserGuide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        btnUserGuide.setTypeface(null, Typeface.BOLD);
        btnUserGuide.setPadding(dp(16), dp(15), dp(16), dp(15));
        btnUserGuide.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 14));
        LinearLayout.LayoutParams guideLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        guideLp.topMargin = dp(14);
        currentSettingsSection.addView(btnUserGuide, guideLp);

        // About App is intentionally the final item in the settings screen.
        LinearLayout aboutCard = createGroupBox(settingsBody);
        aboutCard.setPadding(dp(16), dp(14), dp(16), dp(16));

        aboutTitleText = new TextView(this);
        aboutTitleText.setTextColor(Color.parseColor("#F6C85F"));
        aboutTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        aboutTitleText.setTypeface(null, Typeface.BOLD);
        aboutTitleText.setPadding(0, 0, 0, dp(8));
        aboutCard.addView(aboutTitleText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        aboutSingleLineText = new TextView(this);
        aboutSingleLineText.setTextColor(Color.parseColor("#E8F0F7"));
        aboutSingleLineText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aboutSingleLineText.setSingleLine(false);
        aboutSingleLineText.setLineSpacing(dp(7), 1.3f);
        aboutCard.addView(aboutSingleLineText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        settingsScreen.addView(settingsBody);

        rootContainer.addView(settingsScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setContentView(rootContainer);
        bindListeners();
    }

    private void addSettingsSection(LinearLayout parent, String english, String khmer) {
        TextView heading = new TextView(this);
        heading.setTextColor(Color.parseColor("#F6C85F"));
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(18), dp(14), dp(18), dp(14));
        heading.setBackground(makeGradientBg(Color.parseColor("#17364F"),
                Color.parseColor("#10243A"), Color.parseColor("#4A8290"), 16));
        heading.setMinHeight(dp(58));
        heading.setElevation(dp(2));
        heading.setFocusable(true);
        heading.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        heading.setClickable(true);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        headingParams.topMargin = dp(10);
        parent.addView(heading, headingParams);

        LinearLayout sectionBody = new LinearLayout(this);
        sectionBody.setOrientation(LinearLayout.VERTICAL);
        sectionBody.setPadding(0, dp(2), 0, dp(6));
        sectionBody.setVisibility(View.GONE);
        parent.addView(sectionBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        final int sectionIndex = settingsSectionHeaders.size();
        settingsSectionHeaders.add(heading);
        settingsSectionTitles.add(new String[]{english, khmer});
        settingsSectionBodies.add(sectionBody);
        heading.setOnClickListener(v -> showSettingsCategory(sectionIndex));
        currentSettingsSection = sectionBody;
        refreshSettingsSectionTitles();
    }

    private void showSettingsMenu() {
        int previousCategoryIndex = settingsCategoryIndex;
        settingsCategoryIndex = -1;
        for (int i = 0; i < settingsSectionHeaders.size(); i++) {
            settingsSectionHeaders.get(i).setVisibility(View.VISIBLE);
            settingsSectionBodies.get(i).setVisibility(View.GONE);
        }
        if (settingsTitleText != null) {
            settingsTitleText.setText(s("Settings", "ការកំណត់"));
            settingsTitleText.setContentDescription(s("Settings categories", "ប្រភេទការកំណត់"));
        }
        if (backBtn != null) {
            backBtn.setText(s("Back", "ត្រឡប់ក្រោយ"));
            backBtn.setContentDescription(s("Return to the home screen", "ត្រឡប់ទៅទំព័រដើម"));
        }
        if (settingsScreen != null) settingsScreen.scrollTo(0, 0);
        refreshSettingsSectionTitles();
        animateSettingsContent();
        int focusIndex = previousCategoryIndex >= 0 && previousCategoryIndex < settingsSectionHeaders.size()
                ? previousCategoryIndex : 0;
        if (!settingsSectionHeaders.isEmpty()) {
            settingsSectionHeaders.get(focusIndex).post(settingsSectionHeaders.get(focusIndex)::requestFocus);
        }
    }

    private void showSettingsCategory(int index) {
        if (index < 0 || index >= settingsSectionHeaders.size()) return;
        settingsCategoryIndex = index;
        for (int i = 0; i < settingsSectionHeaders.size(); i++) {
            settingsSectionHeaders.get(i).setVisibility(View.GONE);
            settingsSectionBodies.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        String[] pair = settingsSectionTitles.get(index);
        String title = s(pair[0], pair[1]);
        if (settingsTitleText != null) {
            settingsTitleText.setText(title);
            settingsTitleText.setContentDescription(title + s(" settings", " ការកំណត់"));
        }
        if (backBtn != null) {
            backBtn.setText(s("Back", "ត្រឡប់ក្រោយ"));
            backBtn.setContentDescription(s("Return to settings categories", "ត្រឡប់ទៅបញ្ជីប្រភេទការកំណត់"));
        }
        if (settingsScreen != null) settingsScreen.scrollTo(0, 0);
        refreshSettingsSectionTitles();
        animateSettingsContent();
        if (settingsTitleText != null) settingsTitleText.requestFocus();
    }

    private void refreshSettingsSectionTitles() {
        for (int i = 0; i < settingsSectionHeaders.size() && i < settingsSectionTitles.size(); i++) {
            String[] pair = settingsSectionTitles.get(i);
            String title = s(pair[0], pair[1]);
            String sectionIcon = "•";
            if ("App Preferences".equals(pair[0])) sectionIcon = "⚙️";
            else if ("Speech and Voice".equals(pair[0])) sectionIcon = "🔊";
            else if ("Reminders".equals(pair[0])) sectionIcon = "🔔";
            else if ("Background and Permissions".equals(pair[0])) sectionIcon = "🔐";
            else if ("Volume Button Shortcuts".equals(pair[0])) sectionIcon = "🔉";
            else if ("Date and Schedule".equals(pair[0])) sectionIcon = "📅";
            else if ("Audio and Alarm".equals(pair[0])) sectionIcon = "⏰";
            else if ("Help and About".equals(pair[0])) sectionIcon = "✦";
            settingsSectionHeaders.get(i).setText(sectionIcon + "   " + title);
            settingsSectionHeaders.get(i).setContentDescription(title);
        }
        if (settingsCategoryIndex >= 0 && settingsCategoryIndex < settingsSectionTitles.size()) {
            String[] pair = settingsSectionTitles.get(settingsCategoryIndex);
            String title = s(pair[0], pair[1]);
            if (settingsTitleText != null) {
                settingsTitleText.setText(title);
                settingsTitleText.setContentDescription(title + s(" settings", " ការកំណត់"));
            }
            if (backBtn != null) {
                backBtn.setText(s("Back", "ត្រឡប់ក្រោយ"));
                backBtn.setContentDescription(s("Return to settings categories", "ត្រឡប់ទៅបញ្ជីប្រភេទការកំណត់"));
            }
        } else {
            if (settingsTitleText != null) {
                settingsTitleText.setText(s("Settings", "ការកំណត់"));
                settingsTitleText.setContentDescription(s("Settings categories", "ប្រភេទការកំណត់"));
            }
            if (backBtn != null) {
                backBtn.setText(s("Back", "ត្រឡប់ក្រោយ"));
                backBtn.setContentDescription(s("Return to the home screen", "ត្រឡប់ទៅទំព័រដើម"));
            }
        }
    }

    private LinearLayout resolveSettingsParent(LinearLayout parent) {
        return parent == settingsBody && currentSettingsSection != null
                ? currentSettingsSection : parent;
    }

    private LinearLayout createGroupBox(LinearLayout parent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(12));
        box.setBackground(makeCardBg(Color.parseColor("#0B1D30"), Color.parseColor("#294A68"), 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(10);
        resolveSettingsParent(parent).addView(box, lp);
        return box;
    }

    private static class SelectorField {
        final TextView label;
        final Button button;

        SelectorField(TextView label, Button button) {
            this.label = label;
            this.button = button;
        }
    }

    private SelectorField addSettingBox(LinearLayout parent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(12));
        box.setBackground(makeCardBg(Color.parseColor("#10243A"), Color.parseColor("#294A68"), 16));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        boxLp.topMargin = dp(8);

        TextView tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#B9C9D8"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setLineSpacing(dp(4), 1.2f);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        tvLp.bottomMargin = dp(6);
        box.addView(tv, tvLp);

        Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(null, Typeface.BOLD);
        b.setLineSpacing(dp(4), 1.2f);
        b.setPadding(dp(14), dp(12), dp(14), dp(12));
        b.setMinHeight(dp(52));
        b.setBackground(makeGradientBg(Color.parseColor("#1A3A55"), Color.parseColor("#183650"), Color.parseColor("#37647A"), 14));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        box.addView(b, bLp);

        resolveSettingsParent(parent).addView(box, boxLp);
        return new SelectorField(tv, b);
    }

    private void setOptionButtonText(Button btn, String valueText) {
        if (btn == null) return;
        btn.setText(valueText);
        String controlLabel = null;
        if (btn.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) btn.getParent();
            for (int i = 0; i < parent.getChildCount(); i++) {
                View child = parent.getChildAt(i);
                if (child instanceof TextView && child != btn) {
                    CharSequence label = ((TextView) child).getText();
                    if (label != null && label.length() > 0) {
                        controlLabel = label.toString();
                        child.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        break;
                    }
                }
            }
        }
        String spokenLabel = (controlLabel == null || controlLabel.trim().isEmpty())
                ? valueText : controlLabel + ". " + valueText;
        btn.setContentDescription(spokenLabel);
        btn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private interface ChoiceCallback {
        void onSelected(int index);
    }

    private void showDialogList(String title, String[] labels, int currentIndex, final ChoiceCallback cb) {
        int safeIdx = Math.max(0, Math.min(labels.length - 1, currentIndex));
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(title);
        builder.setSingleChoiceItems(labels, safeIdx, (dialog, which) -> {
            cb.onSelected(which);
            dialog.dismiss();
        });
        builder.setNegativeButton(s("Close", "បិទ"), null);
        builder.show();
    }

    private String formatHourOption(int h) {
        int h12 = (h % 12 == 0) ? 12 : (h % 12);
        String suf = (h >= 12) ? "PM" : "AM";
        return String.format(Locale.US, "%02d:00 (%02d:00 %s)", h, h12, suf);
    }

    private String formatMinuteOption(int m) {
        return isKm() ? (m + " នាទី") : String.format(Locale.US, "%02d min", m);
    }

    private String getDateScheduleDaysLabel() {
        if (dateScheduleDaysMask == 0) return s("No days selected", "មិនទាន់ជ្រើសថ្ងៃណាមួយ");
        String[] names = isKm()
                ? new String[]{"អាទិត្យ", "ចន្ទ", "អង្គារ", "ពុធ", "ព្រហស្បតិ៍", "សុក្រ", "សៅរ៍"}
                : new String[]{"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 7; i++) if ((dateScheduleDaysMask & (1 << i)) != 0) {
            if (out.length() > 0) out.append(", ");
            out.append(names[i]);
        }
        return out.toString();
    }

    private void showDateScheduleDaysDialog() {
        String[] days = isKm()
                ? new String[]{"ថ្ងៃអាទិត្យ", "ថ្ងៃចន្ទ", "ថ្ងៃអង្គារ", "ថ្ងៃពុធ", "ថ្ងៃព្រហស្បតិ៍", "ថ្ងៃសុក្រ", "ថ្ងៃសៅរ៍"}
                : new String[]{"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
        boolean[] checked = new boolean[7];
        for (int i = 0; i < 7; i++) checked[i] = (dateScheduleDaysMask & (1 << i)) != 0;
        new AlertDialog.Builder(this)
                .setTitle(lblDateScheduleDays.getText())
                .setMultiChoiceItems(days, checked, (dialog, which, isChecked) -> {
                    if (isChecked) dateScheduleDaysMask |= (1 << which);
                    else dateScheduleDaysMask &= ~(1 << which);
                })
                .setPositiveButton(s("Save", "រក្សាទុក"), (dialog, which) -> autoApplyAndSave())
                .setNegativeButton(s("Cancel", "បោះបង់"), (dialog, which) -> {
                    dateScheduleDaysMask = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                            .getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_DAYS_MASK, 0) & 0x7F;
                }).show();
    }

    private void showAutomaticDateTimesDialog() {
        String[] opts = new String[25];
        for (int i = 0; i <= 24; i++) opts[i] = getDateScheduleTimesLabel(i);
        int cur = Math.max(0, Math.min(24, dateScheduleTimesPerDay));
        showDialogList(lblDateScheduleTimes.getText().toString(), opts, cur, idx -> {
            dateScheduleTimesPerDay = idx;
            autoApplyAndSave();
        });
    }

    private List<Integer> getManualDateTimes() {
        List<Integer> values = new ArrayList<>();
        if (dateScheduleManualTimes == null || dateScheduleManualTimes.trim().isEmpty()) return values;
        for (String part : dateScheduleManualTimes.split(",")) {
            try {
                int value = Integer.parseInt(part.trim());
                if (value >= 0 && value < 1440 && !values.contains(value)) values.add(value);
            } catch (NumberFormatException ignored) { }
        }
        java.util.Collections.sort(values);
        return values;
    }

    private void showManualDateTimesDialog() {
        List<Integer> values = getManualDateTimes();
        String[] labels = new String[values.size()];
        for (int i = 0; i < values.size(); i++) labels[i] = String.format(Locale.US, "%02d:%02d", values.get(i) / 60, values.get(i) % 60);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(s("Manual date announcement times — tap a time to remove", "ម៉ោងអានដោយដៃ — ចុចលើម៉ោងដើម្បីលុប"))
                .setItems(labels, (d, which) -> {
                    values.remove(which);
                    saveManualDateTimes(values);
                    showManualDateTimesDialog();
                })
                .setPositiveButton(s("+ Add time", "+ បន្ថែមម៉ោង"), (d, which) -> {
                    Calendar now = Calendar.getInstance();
                    new TimePickerDialog(this, (picker, hour, minute) -> {
                        int selected = hour * 60 + minute;
                        List<Integer> updated = getManualDateTimes();
                        if (!updated.contains(selected)) updated.add(selected);
                        saveManualDateTimes(updated);
                        showManualDateTimesDialog();
                    }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show();
                })
                .setNegativeButton(s("Close", "បិទ"), null)
                .create();
        dialog.show();
    }

    private void saveManualDateTimes(List<Integer> values) {
        java.util.Collections.sort(values);
        StringBuilder encoded = new StringBuilder();
        for (Integer value : values) {
            if (encoded.length() > 0) encoded.append(",");
            encoded.append(value);
        }
        dateScheduleManualTimes = encoded.toString();
        dateScheduleTimesPerDay = values.size();
        autoApplyAndSave();
    }

    private String getDateScheduleTimesLabel(int times) {
        if (times <= 0) {
            return s("OFF", "បិទ");
        }
        return isKm()
                ? (times + " ដងក្នុងមួយថ្ងៃ")
                : (times == 1 ? "1 time per day" : (times + " times per day"));
    }

    private String getIntervalLabel(int mins) {
        if (mins == 0) return s("OFF", "បិទ");
        return isKm()
                ? ("រៀងរាល់ " + mins + " នាទី")
                : ("Every " + mins + " min");
    }

    private String getVoiceEngineLabel(String eng) {
        if (TimeAudioPlayer.ENGINE_PHONE_TTS.equals(TimeAudioPlayer.normalizeVoiceEngine(eng))) {
            return s("Time TTS", "ការអានម៉ោងតាម TTS (Time TTS)");
        }
        return s("Time Voice", "សំឡេងថតទុក (Time Voice)");
    }

    private String getTtsLanguageLabel(String lang) {
        String norm = TimeAudioPlayer.normalizeTtsLanguage(lang);
        if (TimeAudioPlayer.TTS_LANG_KM.equals(norm)) {
            return s("Khmer", "ខ្មែរ (Khmer)");
        }
        if (TimeAudioPlayer.TTS_LANG_EN.equals(norm)) {
            return s("English", "អង់គ្លេស (English)");
        }
        return s("Auto (Khmer / English)", "ស្វ័យប្រវត្តិ (ខ្មែរ / អង់គ្លេស)");
    }

    private String getDateModeLabel(int mode) {
        if (mode == TimeAudioPlayer.DATE_MODE_DAY_DATE) {
            return s("Day + Date Number (Today is...)", "អានថ្ងៃ និងថ្ងៃទី");
        }
        if (mode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) {
            return s("Day + Date + Month (No Year)", "អានថ្ងៃ ថ្ងៃទី និងខែ (គ្មានឆ្នាំ)");
        }
        return s("Full Date (Day, Date, Month, Year)", "អានថ្ងៃ ខែ ឆ្នាំពេញលេញ");
    }

    private String getVolumeStreamLabel(String streamMode) {
        String norm = TimeAudioPlayer.normalizeVolumeStream(streamMode);
        if (TimeAudioPlayer.VOLUME_ALARM.equals(norm)) {
            return s("Alarm", "ម៉ោងរោទ៍ (Alarm)");
        }
        return s("Media", "មេឌៀ (Media)");
    }

    private String getVolumeShortcutActionLabel(String action) {
        if ("time".equals(action)) return s("Speak current time", "អានម៉ោងបច្ចុប្បន្ន");
        if ("date".equals(action)) return s("Speak current date", "អានថ្ងៃខែឆ្នាំបច្ចុប្បន្ន");
        return s("Off", "បិទ");
    }

    private String getVolumeShortcutCountLabel(int count) {
        return count == 3 ? s("Triple press (3 times)", "ចុច ៣ ដងជាប់គ្នា") : s("Double press (2 times)", "ចុច ២ ដងជាប់គ្នា");
    }

    private String getChimeLabel(String file) {
        String norm = normalizeChimeSoundFile(file);
        if ("chime2.wav".equals(norm)) return s("Chime 2", "ជួង ២");
        if ("chime3.wav".equals(norm)) return s("Chime 3", "ជួង ៣");
        return s("Chime 1", "ជួង ១");
    }

    private String getAlarmSoundLabel(String sound) {
        if (TimeAudioPlayer.ALARM_BEEP.equals(sound)) {
            return s("Beep", "សំឡេងប៊ីប");
        }
        return s("Rooster", "សំឡេងមាន់រងាវ");
    }

    private String getSpeechStyleLabel(String style) {
        if (TimeAudioPlayer.STYLE_IT_IS_NOW.equals(style)) return "It is now";
        if (TimeAudioPlayer.STYLE_ITS.equals(style)) return "It's";
        if (TimeAudioPlayer.STYLE_IT_IS.equals(style)) return "It is";
        return "The time is";
    }

    private String getVoiceProfileLabel(String profile) {
        if (profile == null || profile.isEmpty()) return "Rose";
        return Character.toUpperCase(profile.charAt(0)) + profile.substring(1);
    }

    private boolean hasVoiceAsset(String profile, String filename) {
        if (profile == null || profile.trim().isEmpty()
                || filename == null || filename.trim().isEmpty()) return false;
        try (java.io.InputStream input = getAssets().open(
                "audio/voices/" + TimeAudioPlayer.normalizeVoiceProfile(profile) + "/" + filename)) {
            return input != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private List<String> getAvailableVoiceProfiles() {
        List<String> available = new ArrayList<>();
        // Use the known profile catalogue and open real files directly. AssetManager.list()
        // can return an incomplete directory listing on some packaged Android asset layouts.
        // A profile is selectable only when its core number and both main intro recordings open.
        String[] preferred = {"rose", "alan", "anne", "bernadette", "chris",
                "kymberli", "paula", "richard", "ryan", "taffy"};
        for (String name : preferred) {
            if (hasVoiceAsset(name, "0.wav")
                    && hasVoiceAsset(name, "the time is.wav")
                    && hasVoiceAsset(name, "it is.wav")) {
                available.add(name);
            }
        }
        ClockAlarmReceiver.addDiagnostic(this,
                "SOURCE=VOICE_PROFILE_SCAN | available=" + available.size()
                        + " | profiles=" + available.toString());
        return available;
    }

    private boolean hasVoicePhrase(String filename) {
        return hasVoiceAsset(voiceProfile, filename);
    }

    private List<String> getAvailableSpeechStyleKeys() {
        List<String> styles = new ArrayList<>();
        if (TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)) {
            styles.add(TimeAudioPlayer.STYLE_THE_TIME_IS);
            styles.add(TimeAudioPlayer.STYLE_IT_IS);
            styles.add(TimeAudioPlayer.STYLE_IT_IS_NOW);
            styles.add(TimeAudioPlayer.STYLE_ITS);
            return styles;
        }
        // Recorded Voice exposes only phrase recordings that actually exist
        // in the selected voice profile. Never synthesize or substitute missing clips.
        if (hasVoicePhrase("the time is.wav")) styles.add(TimeAudioPlayer.STYLE_THE_TIME_IS);
        if (hasVoicePhrase("it is.wav")) styles.add(TimeAudioPlayer.STYLE_IT_IS);
        if (hasVoicePhrase("itIsNow.wav")) styles.add(TimeAudioPlayer.STYLE_IT_IS_NOW);
        if (hasVoicePhrase("its.wav")) styles.add(TimeAudioPlayer.STYLE_ITS);
        return styles;
    }

    private String getDefaultSpeechStyle() {
        List<String> styles = getAvailableSpeechStyleKeys();
        if (styles.contains(TimeAudioPlayer.STYLE_THE_TIME_IS)) return TimeAudioPlayer.STYLE_THE_TIME_IS;
        return styles.isEmpty() ? TimeAudioPlayer.STYLE_THE_TIME_IS : styles.get(0);
    }

    private String formatCurrentDateForScreen(Calendar cal) {
        int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        int month = cal.get(Calendar.MONTH);
        int year = cal.get(Calendar.YEAR);

        if (isKm()) {
            String[] kmDays = {
                    "",
                    "ថ្ងៃអាទិត្យ",
                    "ថ្ងៃច័ន្ទ",
                    "ថ្ងៃអង្គារ",
                    "ថ្ងៃពុធ",
                    "ថ្ងៃព្រហស្បតិ៍",
                    "ថ្ងៃសុក្រ",
                    "ថ្ងៃសៅរ៍"
            };
            String[] kmMonths = {
                    "មករា", "កុម្ភៈ", "មីនា", "មេសា", "ឧសភា", "មិថុនា",
                    "កក្កដា", "សីហា", "កញ្ញា", "តុលា", "វិច្ឆិកា", "ធ្នូ"
            };
            String dName = (dayOfWeek >= 1 && dayOfWeek <= 7) ? kmDays[dayOfWeek] : "";
            String mName = (month >= 0 && month <= 11) ? kmMonths[month] : "";
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE) {
                return dName + " ទី " + dayOfMonth;
            }
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) {
                return dName + " ទី " + dayOfMonth + " ខែ" + mName;
            }
            return dName + " ទី " + dayOfMonth + " ខែ" + mName + " ឆ្នាំ " + year;
        } else {
            DateFormatSymbols dfs = new DateFormatSymbols(Locale.ENGLISH);
            String[] weekdays = dfs.getWeekdays();
            String[] months = dfs.getMonths();
            String dName = (dayOfWeek >= 1 && dayOfWeek < weekdays.length) ? weekdays[dayOfWeek] : "";
            String mName = (month >= 0 && month < months.length) ? months[month] : "";
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE) {
                return dName + ", " + dayOfMonth;
            }
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) {
                return dName + ", " + mName + " " + dayOfMonth;
            }
            return dName + ", " + mName + " " + dayOfMonth + ", " + year;
        }
    }

    private void showUserGuide() {
        final String[] titles = new String[]{
                s("Getting started", "ការចាប់ផ្តើមប្រើប្រាស់"),
                s("General settings", "ការកំណត់ទូទៅ"),
                s("Announcement interval", "ចន្លោះពេលប្រកាសម៉ោង"),
                s("Voice and Phone TTS", "សំឡេង និង Phone TTS"),
                s("Reminders", "ការរំលឹក"),
                s("Permissions and background", "សិទ្ធិ និងដំណើរការផ្ទៃខាងក្រោយ"),
                s("Date and active hours", "កាលបរិច្ឆេទ និងម៉ោងសកម្ម"),
                s("Chimes and alarms", "សំឡេងជួង និងម៉ោងរោទ៍"),
                s("Troubleshooting and support", "ដោះស្រាយបញ្ហា និងជំនួយ"),
                s("Welcome messages and app appearance", "សារស្វាគមន៍ និងរូបរាងកម្មវិធី"),
                s("Volume Button Shortcuts", "ផ្លូវកាត់ប៊ូតុងសំឡេង")
        };
        final String[] lessons = new String[]{
                s("GETTING STARTED\n\n1. Open the app.\n2. Choose Speak Now to hear the current time.\n3. Choose Speak Date to hear the date.\n4. Open Settings to configure the app.",
                  "ការចាប់ផ្តើមប្រើប្រាស់\n\n១. បើកកម្មវិធី។\n២. ចុច «អានម៉ោងឥឡូវនេះ» ដើម្បីស្តាប់ម៉ោងបច្ចុប្បន្ន។\n៣. ចុច «អានកាលបរិច្ឆេទ» ដើម្បីស្តាប់ថ្ងៃខែឆ្នាំ។\n៤. ចូល «ការកំណត់» ដើម្បីរៀបចំកម្មវិធី។"),
                s("GENERAL SETTINGS\n\n1. Open Settings.\n2. Language changes the app menus.\n3. Time Format selects 12-hour AM/PM or 24-hour time.\n4. Speech Style selects “The time is” or “It is”.\n5. Select an option in each list; the app saves the selection automatically.",
                  "ការកំណត់ទូទៅ\n\n១. បើក «ការកំណត់»។\n២. Language សម្រាប់ប្តូរភាសាម៉ឺនុយកម្មវិធី។\n៣. Time Format ជ្រើសរើសទម្រង់ ១២ ម៉ោង AM/PM ឬ ២៤ ម៉ោង។\n៤. Speech Style ជ្រើសរើសពាក្យនាំមុខ «The time is» ឬ «It is»។\n៥. ជ្រើសរើសជម្រើសដែលចង់បាន។ កម្មវិធីរក្សាទុកដោយស្វ័យប្រវត្តិ។"),
                s("ANNOUNCEMENT INTERVAL\n\nDefault: 60 minutes. The first automatic announcement is scheduled after a full 60 minutes, not immediately when the app opens. It then repeats at the selected interval.\n\n1. Open Settings.\n2. Find Every Interval / Announcement Interval.\n3. Choose 1, 15, 30, 45 or 60 minutes, or Off.\n4. Off cancels automatic time announcements.\n\nThe selected interval is saved automatically.",
                  "ចន្លោះពេលប្រកាសម៉ោង\n\nលំនាំដើមគឺ ៦០ នាទី។ កម្មវិធីរង់ចាំឱ្យកន្លងផុត ៦០ នាទីសិន មិនប្រកាសភ្លាមៗពេលបើកកម្មវិធីទេ។ បន្ទាប់មកវាប្រកាសតាមចន្លោះពេលដែលបានជ្រើសរើស។\n\n១. បើក «ការកំណត់»។\n២. រកមើល Every Interval ឬ Announcement Interval។\n៣. ជ្រើសរើស ១, ១៥, ៣០, ៤៥ ឬ ៦០ នាទី។\n៤. ជ្រើសរើស Off ដើម្បីបិទការប្រកាសម៉ោងស្វ័យប្រវត្តិ។\n\nកម្មវិធីរក្សាទុកជម្រើសដោយស្វ័យប្រវត្តិ។"),
                s("VOICE AND PHONE TTS\n\n1. Open Settings and find Voice Engine.\n2. Choose the available engine.\n3. If you choose Phone TTS, select an installed TTS engine and a language supported by that engine.\n4. Adjust Speak Rate to change reading speed.\n5. Use the test/read button to check the voice. Available voices depend on installed voice data.",
                  "សំឡេង និង Phone TTS\n\n១. បើក «ការកំណត់» ហើយរក Voice Engine។\n២. ជ្រើសរើសម៉ាស៊ីនសំឡេងដែលមាន។\n៣. បើជ្រើស Phone TTS សូមជ្រើសម៉ាស៊ីន TTS ដែលបានដំឡើង និងភាសាដែលម៉ាស៊ីននោះគាំទ្រ។\n៤. កែ Speak Rate ដើម្បីបង្កើន ឬបន្ថយល្បឿនអាន។\n៥. សាកល្បងអាន ដើម្បីពិនិត្យសំឡេង។ សំឡេងដែលមានអាស្រ័យលើទិន្នន័យដែលបានដំឡើងក្នុងទូរស័ព្ទ។"),
                s("REMINDERS\n\n1. Open the Reminders section in Settings.\n2. Choose Add to create a reminder.\n3. Enter its time and message, then save.\n4. Check that the reminder is enabled.\n5. Use the available edit or delete controls to manage it. Battery reminders use the percentage and message you configure.",
                  "ការរំលឹក\n\n១. បើកផ្នែក Reminders ក្នុងការកំណត់។\n២. ចុច Add ដើម្បីបន្ថែមការរំលឹក។\n៣. បញ្ចូលម៉ោង និងសារដែលចង់ឱ្យអាន រួចរក្សាទុក។\n៤. ពិនិត្យថាការរំលឹកបានបើក។\n៥. ប្រើប៊ូតុងកែប្រែ ឬលុប ដើម្បីគ្រប់គ្រង។ ការរំលឹកថ្មប្រើភាគរយ និងសារដែលអ្នកបានកំណត់។"),
                s("PERMISSIONS AND BACKGROUND\n\n1. Open Settings > Background.\n2. Background Mode is an in-app control. Turn it ON to keep the app's persistent background service running. Turning it OFF stops that service only; it does not cancel your scheduled alarms or announcements.\n3. Allow Notifications and Exact Alarms when Android requests them. Review battery optimization if background work is delayed.\n4. If announcements still do not play, check the schedule, permissions and the phone's battery restrictions.",
                  "សិទ្ធិ និងដំណើរការផ្ទៃខាងក្រោយ\n\n១. បើក «ការកំណត់» > «Background»។\n២. Background Mode គឺជាការកំណត់នៅក្នុងកម្មវិធី។ បើកវា ដើម្បីឱ្យសេវាកម្មដំណើរការផ្ទៃខាងក្រោយបន្តដំណើរការ។ បើបិទវា វាបញ្ឈប់តែសេវាកម្មនោះប៉ុណ្ណោះ មិនលុបចោលម៉ោងរោទ៍ ឬការប្រកាសដែលបានកំណត់ទុកទេ។\n៣. អនុញ្ញាត Notifications និង Exact Alarms ប្រសិនបើ Android ស្នើសុំ។ ពិនិត្យ Battery Optimization ប្រសិនបើការដំណើរការផ្ទៃខាងក្រោយមានការយឺតយ៉ាវ។\n៤. បើនៅតែមិនឮសំឡេង សូមពិនិត្យកាលវិភាគ សិទ្ធិ និងការរឹតត្បិតថ្មរបស់ទូរស័ព្ទ."),
                s("DATE AND ACTIVE HOURS\n\n1. Open Settings > Date and Schedule.\n2. Choose Date Announcement Format.\n3. Scheduled Date Announcements is OFF by default. Turn it ON only when you want scheduled date announcements.\n4. Choose Automatic to select 1–24 announcements per day, spaced evenly from the selected start time. Choose Manual to add several exact times. In Manual mode, tap + Add time to add a time, or tap a saved time to remove it.\n5. Open Days of the Week and check only the days you want. All seven days are OFF by default. Save your selection.\n6. Set the start hour and minute for Automatic mode. Manual mode uses the exact times you added.\n7. Active Hours limits supported announcements to the selected start and end hours.",
                  "កាលបរិច្ឆេទ និងម៉ោងសកម្ម\n\n១. បើក ការកំណត់ > កាលបរិច្ឆេទ និងកាលវិភាគ។\n២. ជ្រើសរើសទម្រង់ការអានថ្ងៃខែឆ្នាំ។\n៣. Scheduled Date Announcements លំនាំដើមគឺបិទ។ បើកវាតែនៅពេលអ្នកចង់ឱ្យកម្មវិធីអានថ្ងៃខែឆ្នាំតាមកាលវិភាគ។\n៤. ជ្រើសរើស Automatic ដើម្បីកំណត់ចំនួន ១ ដល់ ២៤ ដងក្នុងមួយថ្ងៃ ហើយកម្មវិធីនឹងចែកម៉ោងឱ្យស្មើៗគ្នា។ ជ្រើសរើស Manual ដើម្បីបន្ថែមម៉ោងជាក់លាក់ច្រើនម៉ោង។ ចុច + Add time ដើម្បីបន្ថែមម៉ោង ឬចុចលើម៉ោងដែលបានរក្សាទុកដើម្បីលុប។\n៥. បើក Days of the Week ហើយធីកតែថ្ងៃដែលអ្នកចង់ឱ្យអាន។ ថ្ងៃទាំង ៧ លំនាំដើមគឺបិទ។ ចុច Save ដើម្បីរក្សាទុក។\n៦. កំណត់ម៉ោង និងនាទីចាប់ផ្ដើមសម្រាប់ Automatic។ របៀប Manual ប្រើម៉ោងជាក់លាក់ដែលអ្នកបានបន្ថែម។\n៧. Active Hours កំណត់ម៉ោងចាប់ផ្ដើម និងម៉ោងបញ្ចប់សម្រាប់ការប្រកាសដែលគាំទ្រ។"),
                s("CHIMES AND ALARMS\n\n1. Open the Chime or Alarm section.\n2. Select a sound from the available options.\n3. Use the Test button to listen before saving.\n4. Add an alarm and choose its time and repeat days.\n5. Confirm that the alarm is enabled. Use Edit or Delete to manage saved alarms.",
                  "សំឡេងជួង និងម៉ោងរោទ៍\n\n១. បើកផ្នែក Chime ឬ Alarm។\n២. ជ្រើសរើសសំឡេងពីជម្រើសដែលមាន។\n៣. ចុច Test ដើម្បីស្តាប់មុនពេលប្រើ។\n៤. បន្ថែមម៉ោងរោទ៍ ហើយកំណត់ម៉ោង និងថ្ងៃដែលត្រូវរោទ៍។\n៥. ពិនិត្យថាម៉ោងរោទ៍បានបើក។ ប្រើ Edit ឬ Delete ដើម្បីកែប្រែ ឬលុប។"),
                s("TROUBLESHOOTING AND SUPPORT\n\nIf an announcement does not play: check that the feature is enabled, its time is correct, and required Android permissions are granted. For Phone TTS, confirm that the engine and language data are installed. Battery restrictions may delay alarms. Open Settings > Troubleshooting > Diagnostic Log and choose Copy Log to share diagnostic details with support. Use Contact (Telegram) for project support. About shows the app version.",
                  "ដោះស្រាយបញ្ហា និងជំនួយ\n\nបើកម្មវិធីមិនអានសំឡេង សូមពិនិត្យថាមុខងារបានបើក ម៉ោងត្រឹមត្រូវ និងបានអនុញ្ញាតសិទ្ធិ Android ដែលត្រូវការ។ បើប្រើ Phone TTS សូមពិនិត្យម៉ាស៊ីន និងទិន្នន័យភាសាដែលបានដំឡើង។ ការរឹតត្បិតថ្មអាចធ្វើឱ្យម៉ោងរោទ៍យឺត។ ចូល Settings > Troubleshooting > Diagnostic Log រួចចុច Copy Log ដើម្បីចម្លងកំណត់ហេតុផ្ញើទៅក្រុមជំនួយ។ ប្រើ Contact (Telegram) ដើម្បីទាក់ទងជំនួយ។ About បង្ហាញលេខកំណែកម្មវិធី។"),
                s("WELCOME MESSAGES AND APP APPEARANCE\n\nWelcome messages appear immediately as text when the app opens. They follow your phone’s local time and the language selected in the app. No additional TTS greeting is played. From the home screen, press Back to view the thank-you message before confirming Exit. At night, the message includes a peaceful-night wish. The messages are displayed as text.\n\nOpen Settings and use the welcome and thank-you switches to turn each message on or off independently. Choose Automatic (by time), Light, or Dark for the app appearance. Automatic is the default and follows your phone’s local time. These options do not change alarms, announcement intervals, audio playback, or Background Mode.",
                  "សារស្វាគមន៍ និងរូបរាងកម្មវិធី\n\nសារស្វាគមន៍បង្ហាញជាអក្សរភ្លាមៗនៅពេលបើកកម្មវិធី។ វាផ្លាស់ប្តូរតាមម៉ោងក្នុងទូរសព្ទ និងភាសាដែលបានជ្រើសរើសក្នុងកម្មវិធី។ មិនមានសំឡេង TTS ស្វាគមន៍បន្ថែមទេ។ នៅទំព័រដើម ចុចប៊ូតុង Back ដើម្បីមើលសារអរគុណ មុនពេលបញ្ជាក់ការចាកចេញ។ នៅពេលយប់ សារនឹងបន្ថែមពាក្យជូនពរឱ្យមានរាត្រីសុខសាន្ត។ សារទាំងនេះបង្ហាញជាអក្សរប៉ុណ្ណោះ។\n\nចូល Settings ហើយប្រើប៊ូតុងបើក/បិទសារស្វាគមន៍ និងសារអរគុណដោយឡែកពីគ្នា។ ជ្រើសរើស Automatic (by time), Light ឬ Dark សម្រាប់ពណ៌កម្មវិធី។ Automatic ជាជម្រើសលំនាំដើម ហើយប្រើម៉ោងក្នុងទូរសព្ទ។ ជម្រើសទាំងនេះមិនប៉ះពាល់ដល់ម៉ោងរោទ៍ ចន្លោះពេលប្រកាស ការចាក់សំឡេង ឬ Background Mode ទេ."),
                s("VOLUME BUTTON SHORTCUTS\n\nUse the phone’s physical volume buttons to request an announcement without opening the app. Open Settings > Volume Button Shortcuts.\n\n1. Under Volume Up action, choose Speak current time. Under Volume Up press count, choose Double press (2 times). A double-press of Volume Up plays the chime and then announces the current time.\n2. Under Volume Down action, choose Speak current date. Under Volume Down press count, choose Double press (2 times). A double-press of Volume Down announces the current date, month and year.\n3. You may choose Triple press (3 times) instead. The two volume buttons can be configured independently. Changes are saved automatically.\n4. Choose Off for a button to disable its shortcut. A single press continues to control the phone’s normal volume.\n\nShortcuts are designed to work while the screen is on, locked or off, and do not require Background Mode to be ON. Android battery restrictions, force-stop, or system service limits may still interrupt background operation. If shortcuts stop working after a reboot, open the app once and check the phone’s battery restrictions.\n\nThe Vibrate setting is global for audio features: ON enables vibration for time and date announcements, reminders, and alarm sound cycles; OFF disables vibration for all of them. When an alarm starts, it plays the alarm tone twice and announces the time. It then repeats the alarm tone in pairs for up to one minute, unless the user wakes or unlocks the phone first.",
                  "ផ្លូវកាត់ប៊ូតុងសំឡេង\n\nអ្នកអាចប្រើប៊ូតុងសំឡេងពិតនៅលើទូរសព្ទ ដើម្បីបញ្ជាឱ្យកម្មវិធីអានព័ត៌មាន ដោយមិនចាំបាច់បើកកម្មវិធីជាមុន។ ចូល «ការកំណត់» > «ផ្លូវកាត់ប៊ូតុងសំឡេង»។\n\n១. នៅ Volume Up action ជ្រើស Speak current time។ នៅ Volume Up press count ជ្រើស Double press (ចុច ២ ដងជាប់គ្នា)។ ពេលចុច Volume Up ២ ដង កម្មវិធីនឹងចាក់សំឡេងជួង រួចប្រកាសម៉ោងបច្ចុប្បន្ន។\n២. នៅ Volume Down action ជ្រើស Speak current date។ នៅ Volume Down press count ជ្រើស Double press (ចុច ២ ដងជាប់គ្នា)។ ពេលចុច Volume Down ២ ដង កម្មវិធីនឹងប្រកាសថ្ងៃ ខែ និងឆ្នាំបច្ចុប្បន្ន។\n៣. អ្នកអាចជ្រើស Triple press (ចុច ៣ ដងជាប់គ្នា) ជំនួសបាន។ ប៊ូតុង Volume Up និង Volume Down អាចកំណត់ដោយឡែកពីគ្នា។ ការផ្លាស់ប្តូរត្រូវបានរក្សាទុកដោយស្វ័យប្រវត្តិ។\n៤. ជ្រើស Off ដើម្បីបិទផ្លូវកាត់របស់ប៊ូតុងនោះ។ ការចុចតែមួយដងនៅតែគ្រប់គ្រងសំឡេងទូរសព្ទតាមធម្មតា។\n\nផ្លូវកាត់ទាំងនេះត្រូវបានរៀបចំឱ្យប្រើបានពេលអេក្រង់បើក ពេលចាក់សោ ឬពេលបិទអេក្រង់ ហើយមិនចាំបាច់បើក Background Mode ទេ។ ទោះយ៉ាងណា ការរឹតត្បិតថ្ម ការបង្ខំបិទកម្មវិធី (Force stop) ឬការកំណត់សេវាកម្មរបស់ Android អាចរំខានដល់ការដំណើរការផ្ទៃខាងក្រោយ។ បើផ្លូវកាត់ឈប់ដំណើរការបន្ទាប់ពីបើកទូរសព្ទឡើងវិញ សូមបើកកម្មវិធីម្តង និងពិនិត្យការកំណត់ថ្មរបស់ទូរសព្ទ។\n\nជម្រើស «រំញ័រ» គឺជាការកំណត់រួមសម្រាប់មុខងារសំឡេងទាំងអស់៖ បើក (ON) នឹងធ្វើឱ្យទូរសព្ទរំញ័រពេលប្រកាសម៉ោង ថ្ងៃខែឆ្នាំ ការរំលឹក និងរាល់វដ្តសំឡេងម៉ោងរោ។ បិទ (OFF) នឹងបិទការរំញ័រទាំងអស់នេះ។ នៅពេលម៉ោងរោចាប់ផ្តើម វានឹងចាក់សំឡេងរោទ៍ ២ ដង រួចប្រកាសម៉ោង។ បន្ទាប់មក វានឹងបន្តចាក់សំឡេងរោទ៍ជាគូៗ រហូតដល់គ្រប់ ១ នាទី លុះត្រាតែអ្នកប្រើបើកអេក្រង់ ឬដោះសោទូរសព្ទមុននោះ។")
        };

        ScrollView listScroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(12), dp(16), dp(12));
        for (int i = 0; i < titles.length; i++) {
            final int index = i;
            Button topic = new Button(this);
            topic.setText((i + 1) + ". " + titles[i]);
            topic.setAllCaps(false);
            topic.setContentDescription(titles[i] + ". " + s("Open lesson", "បើកមេរៀន"));
            topic.setOnClickListener(v -> {
                ScrollView lessonScroll = new ScrollView(this);
                TextView lessonText = new TextView(this);
                lessonText.setText(lessons[index]);
                lessonText.setTextColor(Color.WHITE);
                lessonText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                lessonText.setLineSpacing(dp(7), 1.12f);
                lessonText.setPadding(dp(20), dp(18), dp(20), dp(22));
                lessonText.setContentDescription(lessons[index]);
                lessonScroll.addView(lessonText);
                new AlertDialog.Builder(this)
                        .setTitle(titles[index])
                        .setView(lessonScroll)
                        .setPositiveButton(s("Back to guide", "ត្រឡប់ទៅមគ្គុទ្ទេសក៍"), (d, w) -> showUserGuide())
                        .setNegativeButton(s("Close", "បិទ"), null)
                        .show();
            });
            list.addView(topic, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        listScroll.addView(list);
        new AlertDialog.Builder(this)
                .setTitle(s("User Guide — choose one lesson", "មគ្គុទ្ទេសក៍ — ជ្រើសរើសមេរៀន"))
                .setView(listScroll)
                .setNegativeButton(s("Close", "បិទ"), null)
                .show();
    }

    private void setAboutText() {
        if (aboutSingleLineText == null) return;
        String text = s(
                APP_BRAND_NAME + "\nVersion " + APP_VERSION_NAME
                        + "\n\nOUR PURPOSE\nKula Time Assistant is a time-management app with a talking clock, announcements and reminders created to make everyday information easier to access through sound. It is especially intended to support blind and low-vision people, while remaining useful to everyone."
                        + "\n\nOUR VISION\nA world where everyone can access essential time and date information easily, whether or not they can clearly see a screen."
                        + "\n\nOUR MISSION\nThis is an independent project created with a humanitarian purpose: to make spoken time information more accessible, encourage confidence and independence, and offer practical help in daily life."
                        + "\n\nMAIN FEATURES\n• Announces the current time and date.\n• Supports scheduled time announcements and daily or weekly alarms.\n• Provides custom voice reminders and battery alerts.\n• Offers settings for speech engine, language, speech rate, volume, chime and vibration."
                        + "\n\nTEN RECORDED VOICE PROFILES\nChoose from ten built-in recorded voice profiles: Rose, Alan, Anne, Bernadette, Chris, Kymberli, Paula, Richard, Ryan and Taffy. Select the voice you prefer for spoken time and date announcements. The app checks that each profile has its required core recordings before offering it in the voice selector."
                        + "\n\nKHMER LUNAR CALENDAR\nIncludes an offline Khmer lunar calendar using Cambodia time, with lunar dates, Buddhist observance days, and categorized Cambodian national, Buddhist and international holidays. Users can browse months, filter holiday categories, open date details and have selected information read aloud. Reminder settings are also available for supported observances."
                        + "\n\nACCESSIBILITY AND USER CHOICE\nThe app aims to present its controls and information clearly and consistently, with accessibility in mind. Users can choose one of the ten built-in recorded voice profiles, or use a supported phone text-to-speech engine and its installed languages."
                        + "\n\nA MESSAGE FROM THE CREATOR\nTime is valuable to everyone. We believe everyone should be able to receive time information easily, whether they can see the screen clearly or not. This app was made with care so that spoken information can become a helpful part of everyday life. We welcome feedback and ideas that can help us improve."
                        + "\n\nMade in Cambodia • 2026\n© Kula. All rights reserved.",
                APP_BRAND_NAME + "\nកំណែ " + APP_VERSION_NAME
                        + "\n\nគោលបំណងរបស់យើង\nKula Time Assistant គឺជាកម្មវិធីជំនួយការពេលវេលា ដែលមាននាឡិកានិយាយ ការប្រកាសម៉ោង និងការរំលឹក ដែលបង្កើតឡើងដើម្បីឱ្យមនុស្សគ្រប់រូបអាចទទួលព័ត៌មានប្រចាំថ្ងៃតាមរយៈសំឡេងបានកាន់តែងាយស្រួល។ កម្មវិធីនេះផ្តោតជាពិសេសលើការជួយអ្នកពិការភ្នែក និងអ្នកមានកម្រិតមើលឃើញ ប៉ុន្តែអ្នកគ្រប់រូបក៏អាចប្រើប្រាស់បានដែរ។"
                        + "\n\nចក្ខុវិស័យរបស់យើង\nយើងចង់ឃើញពិភពលោកមួយដែលមនុស្សគ្រប់រូបអាចទទួលព័ត៌មានអំពីម៉ោង និងកាលបរិច្ឆេទបានយ៉ាងងាយស្រួល មិនថាពួកគេអាចមើលឃើញអេក្រង់បានច្បាស់ ឬមិនអាចក៏ដោយ។"
                        + "\n\nបេសកកម្មរបស់យើង\nនេះជាគម្រោងឯករាជ្យមួយដែលបង្កើតឡើងដោយមានគោលបំណងមនុស្សធម៌ ដើម្បីលើកកម្ពស់ភាពងាយស្រួលក្នុងការទទួលព័ត៌មានតាមសំឡេង ជួយបង្កើនទំនុកចិត្ត និងឯករាជ្យភាព ព្រមទាំងផ្តល់ជំនួយជាក់ស្តែងក្នុងជីវិតប្រចាំថ្ងៃ។"
                        + "\n\nមុខងារសំខាន់ៗ\n• ប្រកាសម៉ោងបច្ចុប្បន្ន និងកាលបរិច្ឆេទ។\n• កំណត់ពេលប្រកាសម៉ោង និងម៉ោងរោទ៍ប្រចាំថ្ងៃ ឬប្រចាំសប្តាហ៍។\n• បង្កើតការរំលឹកដោយសំឡេងផ្ទាល់ខ្លួន និងការជូនដំណឹងអំពីថ្ម។\n• កំណត់ម៉ាស៊ីនអានសំឡេង ភាសា ល្បឿនអាន កម្រិតសំឡេង សំឡេងជួង និងការរំញ័រ។"
                        + "\n\nសំឡេងថតទុកចំនួន ១០ ប្រភេទ\nកម្មវិធីមានសំឡេងថតទុកក្នុងប្រព័ន្ធចំនួន ១០ ប្រភេទ ដែលអ្នកប្រើអាចជ្រើសរើសតាមចំណូលចិត្តបាន រួមមាន Rose, Alan, Anne, Bernadette, Chris, Kymberli, Paula, Richard, Ryan និង Taffy។ សំឡេងទាំងនេះប្រើសម្រាប់ការប្រកាសម៉ោង និងកាលបរិច្ឆេទ។ កម្មវិធីពិនិត្យឯកសារសំឡេងសំខាន់ៗរបស់ប្រភេទនីមួយៗ មុនបង្ហាញឱ្យជ្រើសរើស។"
                        + "\n\nប្រតិទិនចន្ទគតិខ្មែរ\nមានប្រតិទិនចន្ទគតិខ្មែរដែលអាចប្រើក្រៅបណ្ដាញ ដោយគិតតាមម៉ោងប្រទេសកម្ពុជា។ វាបង្ហាញកាលបរិច្ឆេទចន្ទគតិ ថ្ងៃសីល និងថ្ងៃបុណ្យដែលបែងចែកជាប្រភេទ ដូចជា ថ្ងៃបុណ្យជាតិខ្មែរ ថ្ងៃបុណ្យព្រះពុទ្ធសាសនា និងទិវាអន្តរជាតិ។ អ្នកប្រើអាចប្ដូរខែ ជ្រើសប្រភេទថ្ងៃបុណ្យ មើលព័ត៌មានលម្អិតតាមថ្ងៃ និងបញ្ជាឱ្យអានព័ត៌មានជាសំឡេង។ ក៏មានការកំណត់ការរំលឹកសម្រាប់ថ្ងៃបុណ្យ និងថ្ងៃសំខាន់ៗដែលកម្មវិធីគាំទ្រផងដែរ។"
                        + "\n\nភាពងាយស្រួលប្រើ និងសិទ្ធិជ្រើសរើសរបស់អ្នកប្រើ\nកម្មវិធីនេះត្រូវបានរៀបចំឱ្យប៊ូតុង និងព័ត៌មានបង្ហាញយ៉ាងច្បាស់ និងមានលំដាប់លំដោយ ដោយគិតគូរពីភាពងាយស្រួលក្នុងការប្រើប្រាស់។ អ្នកប្រើអាចជ្រើសរើសសំឡេងថតទុកក្នុងកម្មវិធីមួយក្នុងចំណោម ១០ ប្រភេទ ឬប្រើម៉ាស៊ីនអានអត្ថបទជាសំឡេង (TTS) របស់ទូរស័ព្ទ និងភាសាដែលម៉ាស៊ីននោះគាំទ្រ។"
                        + "\n\nសារពីអ្នកបង្កើត\nពេលវេលាមានតម្លៃសម្រាប់មនុស្សគ្រប់រូប។ យើងជឿថា មនុស្សគ្រប់គ្នាគួរតែអាចទទួលព័ត៌មានអំពីពេលវេលាបានដោយងាយស្រួល មិនថាពួកគេអាចមើលឃើញអេក្រង់បានច្បាស់ ឬមិនអាចមើលឃើញក៏ដោយ។ កម្មវិធីនេះត្រូវបានបង្កើតឡើងដោយក្តីយកចិត្តទុកដាក់ ដើម្បីឱ្យព័ត៌មានតាមសំឡេងក្លាយជាជំនួយដ៏មានប្រយោជន៍ក្នុងជីវិតប្រចាំថ្ងៃ។ យើងស្វាគមន៍មតិយោបល់ និងគំនិតថ្មីៗ ដើម្បីជួយកែលម្អកម្មវិធីនេះជាបន្តបន្ទាប់។"
                        + "\n\nផលិតនៅកម្ពុជា • ឆ្នាំ ២០២៦\n© Kula។ រក្សាសិទ្ធិគ្រប់យ៉ាង។"
        );
        aboutSingleLineText.setText(text);
        aboutSingleLineText.setContentDescription(text);
    }

    private void rebuildCustomRemindersUI() {
        if (customRemindersListContainer == null) return;
        customRemindersListContainer.removeAllViews();

        for (int i = 0; i < customReminders.size(); i++) {
            final int index = i;
            final ClockAlarmReceiver.CustomTtsReminderItem item = customReminders.get(i);

            LinearLayout rowCard = new LinearLayout(this);
            rowCard.setOrientation(LinearLayout.VERTICAL);
            rowCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            rowCard.setBackground(makeCardBg(Color.parseColor("#10243A"), Color.parseColor("#294A68"), 12));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rowLp.topMargin = dp(6);

            String stateTxt = item.enabled ? s("ON", "បើក") : s("OFF", "បិទ");
            String msgShow = item.message.trim().isEmpty()
                    ? s("(Empty message)", "(មិនទាន់មានពាក្យ)")
                    : item.message.trim();
            String summary = String.format(Locale.US, "%02d:%02d [%s] — %s", item.hour, item.minute, stateTxt, msgShow);

            TextView tv = new TextView(this);
            tv.setText(summary);
            tv.setContentDescription(s("Reminder", "ការរំលឹក") + ", " + summary);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setLineSpacing(dp(4), 1.2f);
            applyTextViewTypeface(tv, true);
            rowCard.addView(tv);

            LinearLayout actionsRow = new LinearLayout(this);
            actionsRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            actLp.topMargin = dp(8);

            Button toggleBtn = new Button(this);
            toggleBtn.setAllCaps(false);
            toggleBtn.setText(item.enabled ? s("Turn OFF", "បិទ") : s("Turn ON", "បើក"));
            toggleBtn.setContentDescription(s("Reminder", "ការរំលឹក") + " "
                    + String.format(Locale.US, "%02d:%02d", item.hour, item.minute) + ", "
                    + (item.enabled ? s("currently on. Turn off", "កំពុងបើក។ ចុចដើម្បីបិទ")
                    : s("currently off. Turn on", "កំពុងបិទ។ ចុចដើម្បីបើក")));
            toggleBtn.setTextColor(Color.WHITE);
            toggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            toggleBtn.setBackground(makeCardBg(Color.parseColor("#183650"), Color.parseColor("#37647A"), 10));
            applyTextViewTypeface(toggleBtn, true);
            toggleBtn.setOnClickListener(v -> {
                customReminders.set(index, new ClockAlarmReceiver.CustomTtsReminderItem(
                        item.id, item.hour, item.minute, item.message, item.language, !item.enabled
                ));
                autoApplyAndSave();
            });

            Button editBtn = new Button(this);
            editBtn.setAllCaps(false);
            editBtn.setText(s("Edit", "កែ"));
            editBtn.setContentDescription(s("Edit reminder", "កែសម្រួលការរំលឹក") + " "
                    + String.format(Locale.US, "%02d:%02d", item.hour, item.minute));
            editBtn.setTextColor(Color.parseColor("#F6C85F"));
            editBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            editBtn.setBackground(makeCardBg(Color.parseColor("#183650"), Color.parseColor("#37647A"), 10));
            applyTextViewTypeface(editBtn, true);
            LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            editLp.leftMargin = dp(6);
            editLp.rightMargin = dp(6);
            editBtn.setOnClickListener(v -> showEditCustomReminderDialog(index, item));

            Button delBtn = new Button(this);
            delBtn.setAllCaps(false);
            delBtn.setText(s("Delete", "លុប"));
            delBtn.setContentDescription(s("Delete reminder", "លុបការរំលឹក") + " "
                    + String.format(Locale.US, "%02d:%02d", item.hour, item.minute));
            delBtn.setTextColor(Color.parseColor("#FF9B9B"));
            delBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            delBtn.setBackground(makeCardBg(Color.parseColor("#321E2B"), Color.parseColor("#9C4650"), 10));
            applyTextViewTypeface(delBtn, true);
            delBtn.setOnClickListener(v -> {
                customReminders.remove(index);
                autoApplyAndSave();
            });

            actionsRow.addView(toggleBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            actionsRow.addView(editBtn, editLp);
            actionsRow.addView(delBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            rowCard.addView(actionsRow, actLp);
            customRemindersListContainer.addView(rowCard, rowLp);
        }
    }

    private void showEditCustomReminderDialog(int existingIndex, ClockAlarmReceiver.CustomTtsReminderItem existing) {
        final int[] selHour = {existing != null ? existing.hour : 8};
        final int[] selMin = {existing != null ? existing.minute : 0};
        final boolean[] selEnabled = {existing != null ? existing.enabled : true};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(8));

        final Button timePickBtn = new Button(this);
        timePickBtn.setAllCaps(false);
        timePickBtn.setTextColor(Color.WHITE);
        timePickBtn.setBackground(makeCardBg(Color.parseColor("#183650"), Color.parseColor("#37647A"), 10));
        Runnable refreshTimeBtn = () -> {
            String value = s("Time: ", "ម៉ោង: ") + String.format(Locale.US, "%02d:%02d", selHour[0], selMin[0]);
            timePickBtn.setText(value);
            timePickBtn.setContentDescription(s("Choose reminder time", "ជ្រើសរើសម៉ោងរំលឹក") + ". " + value);
        };
        refreshTimeBtn.run();
        timePickBtn.setOnClickListener(v -> {
            String[] hOpts = new String[24];
            for (int h = 0; h < 24; h++) hOpts[h] = formatHourOption(h);
            showDialogList(s("Hour", "ម៉ោង"), hOpts, selHour[0], hIdx -> {
                selHour[0] = hIdx;
                refreshTimeBtn.run();
                String[] mOpts = new String[12];
                for (int m = 0; m < 12; m++) mOpts[m] = formatMinuteOption(m * 5);
                showDialogList(s("Minute", "នាទី"), mOpts, selMin[0] / 5, mIdx -> {
                    selMin[0] = mIdx * 5;
                    refreshTimeBtn.run();
                });
            });
        });
        box.addView(timePickBtn);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setText(existing != null ? existing.message : "");
        input.setHint(s("Custom message (Khmer or English)", "ពាក្យជូនដំណឹងផ្ទាល់ខ្លួន (ខ្មែរ ឬអង់គ្លេស)"));
        input.setContentDescription(s("Enter the reminder message", "បញ្ចូលសាររំលឹក"));
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        inLp.topMargin = dp(10);
        box.addView(input, inLp);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(existing != null ? s("Edit Reminder", "កែ Reminder") : s("Add Reminder", "បន្ថែម Reminder"));
        b.setView(box);
        b.setPositiveButton(s("Save", "រក្សាទុក"), (d, w) -> {
            String msg = input.getText() != null ? input.getText().toString() : "";
            String id = (existing != null && existing.id != null) ? existing.id : ("rem_" + UUID.randomUUID());
            ClockAlarmReceiver.CustomTtsReminderItem updated = new ClockAlarmReceiver.CustomTtsReminderItem(
                    id, selHour[0], selMin[0], msg, ttsLanguage, selEnabled[0]
            );
            if (existingIndex >= 0 && existingIndex < customReminders.size()) {
                customReminders.set(existingIndex, updated);
            } else {
                customReminders.add(updated);
            }
            autoApplyAndSave();
            if (!PermissionHelper.canScheduleExactAlarms(this)) {
                showPermissionHelperDialog();
            }
        });
        b.setNegativeButton(s("Cancel", "បោះបង់"), null);
        b.show();
    }

    private void rebuildBatteryRemindersUI() {
        if (batteryRemindersListContainer == null) return;
        batteryRemindersListContainer.removeAllViews();

        for (int i = 0; i < batteryReminders.size(); i++) {
            final int index = i;
            final ClockAlarmReceiver.BatteryReminderItem item = batteryReminders.get(i);

            LinearLayout rowCard = new LinearLayout(this);
            rowCard.setOrientation(LinearLayout.VERTICAL);
            rowCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            rowCard.setBackground(makeCardBg(Color.parseColor("#10243A"), Color.parseColor("#294A68"), 12));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rowLp.topMargin = dp(6);

            String stateTxt = item.enabled ? s("ON", "បើក") : s("OFF", "បិទ");
            String msgShow = item.message.trim().isEmpty()
                    ? s("(Empty message)", "(មិនទាន់មានពាក្យ)")
                    : item.message.trim();
            String summary = String.format(Locale.US, "%d%% [%s] — %s", item.percentage, stateTxt, msgShow);

            TextView tv = new TextView(this);
            tv.setText(summary);
            tv.setContentDescription(s("Battery alert", "ការជូនដំណឹងអំពីថ្ម") + ", " + summary);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setLineSpacing(dp(4), 1.2f);
            applyTextViewTypeface(tv, true);
            rowCard.addView(tv);

            LinearLayout actionsRow = new LinearLayout(this);
            actionsRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            actLp.topMargin = dp(8);

            Button toggleBtn = new Button(this);
            toggleBtn.setAllCaps(false);
            toggleBtn.setText(item.enabled ? s("Turn OFF", "បិទ") : s("Turn ON", "បើក"));
            toggleBtn.setContentDescription(s("Battery alert", "ការជូនដំណឹងអំពីថ្ម") + " "
                    + item.percentage + "%, "
                    + (item.enabled ? s("currently on. Turn off", "កំពុងបើក។ ចុចដើម្បីបិទ")
                    : s("currently off. Turn on", "កំពុងបិទ។ ចុចដើម្បីបើក")));
            toggleBtn.setTextColor(Color.WHITE);
            toggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            toggleBtn.setBackground(makeCardBg(Color.parseColor("#183650"), Color.parseColor("#37647A"), 10));
            applyTextViewTypeface(toggleBtn, true);
            toggleBtn.setOnClickListener(v -> {
                batteryReminders.set(index, new ClockAlarmReceiver.BatteryReminderItem(
                        item.id, item.percentage, item.message, item.language, !item.enabled
                ));
                autoApplyAndSave();
            });

            Button editBtn = new Button(this);
            editBtn.setAllCaps(false);
            editBtn.setText(s("Edit", "កែ"));
            editBtn.setContentDescription(s("Edit battery alert", "កែសម្រួលការជូនដំណឹងអំពីថ្ម") + " " + item.percentage + "%");
            editBtn.setTextColor(Color.parseColor("#F6C85F"));
            editBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            editBtn.setBackground(makeCardBg(Color.parseColor("#183650"), Color.parseColor("#37647A"), 10));
            applyTextViewTypeface(editBtn, true);
            LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            editLp.leftMargin = dp(6);
            editLp.rightMargin = dp(6);
            editBtn.setOnClickListener(v -> showEditBatteryReminderDialog(index, item));

            Button delBtn = new Button(this);
            delBtn.setAllCaps(false);
            delBtn.setText(s("Delete", "លុប"));
            delBtn.setContentDescription(s("Delete battery alert", "លុបការជូនដំណឹងអំពីថ្ម") + " " + item.percentage + "%");
            delBtn.setTextColor(Color.parseColor("#FF9B9B"));
            delBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            delBtn.setBackground(makeCardBg(Color.parseColor("#321E2B"), Color.parseColor("#9C4650"), 10));
            applyTextViewTypeface(delBtn, true);
            delBtn.setOnClickListener(v -> {
                batteryReminders.remove(index);
                autoApplyAndSave();
            });

            actionsRow.addView(toggleBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            actionsRow.addView(editBtn, editLp);
            actionsRow.addView(delBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            rowCard.addView(actionsRow, actLp);
            batteryRemindersListContainer.addView(rowCard, rowLp);
        }
    }

    private void showEditBatteryReminderDialog(int existingIndex, ClockAlarmReceiver.BatteryReminderItem existing) {
        final int[] selPct = {existing != null ? existing.percentage : 20};
        final boolean[] selEnabled = {existing != null ? existing.enabled : true};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(8));

        final EditText pctInput = new EditText(this);
        pctInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        pctInput.setText(String.valueOf(selPct[0]));
        pctInput.setHint(s("Battery percentage (1 - 100)", "ភាគរយថ្ម (១ - ១០០)"));
        box.addView(pctInput);

        final EditText msgInput = new EditText(this);
        msgInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        msgInput.setText(existing != null ? existing.message : "");
        msgInput.setHint(s("Battery alert message (Khmer or English)", "ពាក្យជូនដំណឹងថ្ម (ខ្មែរ ឬអង់គ្លេស)"));
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        msgLp.topMargin = dp(10);
        box.addView(msgInput, msgLp);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(existing != null ? s("Edit Battery Alert", "កែ Battery Reminder Alert") : s("Add Battery Alert", "បន្ថែម Battery Reminder Alert"));
        b.setView(box);
        b.setPositiveButton(s("Save", "រក្សាទុក"), (d, w) -> {
            int parsed = 20;
            try {
                String rawP = pctInput.getText() != null ? pctInput.getText().toString().trim() : "20";
                parsed = Integer.parseInt(rawP);
            } catch (NumberFormatException ignored) {
            }
            parsed = Math.max(1, Math.min(100, parsed));
            String msg = msgInput.getText() != null ? msgInput.getText().toString() : "";
            String id = (existing != null && existing.id != null) ? existing.id : ("bat_" + UUID.randomUUID());
            ClockAlarmReceiver.BatteryReminderItem updated = new ClockAlarmReceiver.BatteryReminderItem(
                    id, parsed, msg, ttsLanguage, selEnabled[0]
            );
            if (existingIndex >= 0 && existingIndex < batteryReminders.size()) {
                batteryReminders.set(existingIndex, updated);
            } else {
                batteryReminders.add(updated);
            }
            autoApplyAndSave();
            if (!PermissionHelper.isBatteryUnrestricted(this)) {
                showPermissionHelperDialog();
            }
        });
        b.setNegativeButton(s("Cancel", "បោះបង់"), null);
        b.show();
    }

    private void applyLanguageAndValues() {
        refreshTypographyForCurrentLanguage();

        String onWord = s("ON", "បើក");
        String offWord = s("OFF", "បិទ");

        appTitleText.setText(s(APP_BRAND_NAME, "Kula Time Assistant"));
        openSettingsBtn.setText(s("Settings", "ការកំណត់"));
        openSettingsBtn.setContentDescription(s("Open settings", "បើកការកំណត់"));
        refreshSettingsSectionTitles();
        speakNowBtn.setText(s("ANNOUNCE TIME", "ប្រាប់ម៉ោងឥឡូវនេះ"));
        speakNowBtn.setContentDescription(s("Announce the current time", "ប្រកាសម៉ោងបច្ចុប្បន្ន"));
        speakDateBtn.setText(s("ANNOUNCE DATE", "ប្រាប់ថ្ងៃខែឆ្នាំ"));
        speakDateBtn.setContentDescription(s("Announce the current date", "ប្រកាសថ្ងៃខែឆ្នាំបច្ចុប្បន្ន"));
        khmerCalendarBtn.setText(s("KHMER CALENDAR", "ប្រតិទិនខ្មែរ"));
        khmerCalendarBtn.setContentDescription(s("Open Khmer lunar calendar", "បើកប្រតិទិនចន្ទគតិខ្មែរ"));
        testChimeBtn.setText(s("Test Chime", "សាកល្បងសំឡេងជួង"));
        testChimeBtn.setContentDescription(s("Play a test chime", "ចាក់សំឡេងជួងសាកល្បង"));
        testBeatBtn.setText(s("Test Alarm", "សាកល្បងសំឡេងម៉ោងរោទ៍"));
        testBeatBtn.setContentDescription(s("Play a test alarm sound", "ចាក់សំឡេងម៉ោងរោទ៍សាកល្បង"));

        lblLanguage.setText(s("Language", "ភាសា"));
        setOptionButtonText(btnLanguage, isKm() ? "ខ្មែរ" : "English");
        lblWelcomeSpeech.setText(s("Time-based welcome message (text only)", "សារស្វាគមន៍តាមពេលវេលា (បង្ហាញជាអក្សរ)"));
        setOptionButtonText(btnWelcomeSpeech, welcomeSpeechEnabled ? onWord : offWord);
        lblGoodbyeSpeech.setText(s("Thank-you message before exit (text only)", "សារអរគុណមុនចាកចេញ (បង្ហាញជាអក្សរ)"));
        setOptionButtonText(btnGoodbyeSpeech, goodbyeSpeechEnabled ? onWord : offWord);
        lblThemeMode.setText(s("App appearance", "រូបរាងកម្មវិធី"));
        setOptionButtonText(btnThemeMode, getThemeModeLabel());

        lblFormat.setText(s("Time Format", "ទម្រង់ម៉ោង"));
        String fmtVal = "24h".equals(timeFormat)
                ? s("24 Hours", "២៤ ម៉ោង")
                : s("12 Hours (AM / PM)", "១២ ម៉ោង (AM / PM)");
        setOptionButtonText(btnFormat, fmtVal);

        lblSpeechStyle.setText(s("Speech Style", "ទម្រង់ប្រយោគអាន"));
        setOptionButtonText(btnSpeechStyle, getSpeechStyleLabel(speechStyle));

        lblInterval.setText(s("Announcement Interval", "រយៈពេលប្រាប់ម៉ោង"));
        setOptionButtonText(btnInterval, getIntervalLabel(intervalMinutes));

        lblVoice.setText(s("Voice", "សំឡេង"));
        setOptionButtonText(btnVoice, getVoiceProfileLabel(voiceProfile));

        lblVoiceEngine.setText(s("Speech Engine", "ប្រភេទម៉ាស៊ីនអានសំឡេង"));
        setOptionButtonText(btnVoiceEngine, getVoiceEngineLabel(voiceEngine));

        boolean showPhoneTts = TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine);
        phoneTtsBox.setVisibility(showPhoneTts ? View.VISIBLE : View.GONE);

        lblSelectTtsEngine.setText(s("Preferred TTS Engine", "ជ្រើសរើសម៉ាស៊ីនអានសំឡេង"));
        setOptionButtonText(btnSelectTtsEngine, getSelectedTtsEngineDisplayLabel());

        lblTtsLanguage.setText(s("Speech Language", "ភាសាសម្រាប់អាន"));
        setOptionButtonText(btnTtsLanguage, getTtsLanguageLabel(ttsLanguage));

        lblTtsSpeechRate.setText(s("Speech Rate", "ល្បឿនការអាន (Speech Rate)"));
        setOptionButtonText(btnTtsSpeechRate, getSpeechRateLabel(ttsSpeechRate));

        customRemindersBox.setVisibility(View.VISIBLE);
        lblCustomReminders.setText(s("Custom Voice Reminders", "ការរំលឹកដោយសំឡេងផ្ទាល់ខ្លួន"));
        btnAddCustomReminder.setText(s("+ Add Reminder", "+ បន្ថែមការរំលឹក"));
        rebuildCustomRemindersUI();

        batteryRemindersBox.setVisibility(View.VISIBLE);
        lblBatteryReminders.setText(s("Battery Alerts", "ការជូនដំណឹងអំពីថ្ម"));
        btnAddBatteryReminder.setText(s("+ Add Battery Alert", "+ បន្ថែមការជូនដំណឹងអំពីថ្ម"));
        rebuildBatteryRemindersUI();

        lblPermissionHelper.setText(s("Alarm & Reminder Permissions", "សិទ្ធិម៉ោងរោទ៍ និងការរំលឹក"));
        setOptionButtonText(btnPermissionHelper, getPermissionHelperSummary());

        lblBackgroundMode.setText(s("Background Mode (App)", "Background Mode (កម្មវិធី)"));
        setOptionButtonText(btnBackgroundMode, backgroundEnabled
                ? s("ON — background operation enabled", "បើក — អនុញ្ញាតការដំណើរការផ្ទៃខាងក្រោយ")
                : s("OFF — alarms and reminders remain active", "បិទ — ម៉ោងរោទ៍ និងការរំលឹកនៅតែដំណើរការ"));
        lblDiagnosticLog.setText(s("Troubleshooting", "ពិនិត្យបញ្ហា"));
        setOptionButtonText(btnDiagnosticLog, s("Diagnostic Log", "កំណត់ហេតុ"));

        lblVolumeStream.setText(s("Audio Volume", "កម្រិតសំឡេង"));
        setOptionButtonText(btnVolumeStream, getVolumeStreamLabel(volumeStream));

        lblVibrate.setText(s("Vibrate", "រំញ័រ"));
        setOptionButtonText(btnVibrate, vibrateEnabled ? onWord : offWord);

        lblVolumeUpAction.setText(s("Volume Up action", "សកម្មភាពប៊ូតុង Volume Up"));
        setOptionButtonText(btnVolumeUpAction, getVolumeShortcutActionLabel(volumeUpAction));
        lblVolumeUpCount.setText(s("Volume Up press count", "ចំនួនចុចប៊ូតុង Volume Up"));
        setOptionButtonText(btnVolumeUpCount, getVolumeShortcutCountLabel(volumeUpCount));
        lblVolumeDownAction.setText(s("Volume Down action", "សកម្មភាពប៊ូតុង Volume Down"));
        setOptionButtonText(btnVolumeDownAction, getVolumeShortcutActionLabel(volumeDownAction));
        lblVolumeDownCount.setText(s("Volume Down press count", "ចំនួនចុចប៊ូតុង Volume Down"));
        setOptionButtonText(btnVolumeDownCount, getVolumeShortcutCountLabel(volumeDownCount));

        lblDateMode.setText(s("Date Announcement Format", "ទម្រង់ការប្រាប់ថ្ងៃខែឆ្នាំ"));
        setOptionButtonText(btnDateMode, getDateModeLabel(dateDisplayMode));
        lblDateScheduleEnabled.setText(s("Scheduled Date Announcements", "បើក/បិទការអានថ្ងៃខែឆ្នាំតាមកាលវិភាគ"));
        setOptionButtonText(btnDateScheduleEnabled, dateScheduleEnabled ? onWord : offWord);
        lblDateScheduleMode.setText(s("Date Schedule Mode", "របៀបកំណត់ពេលអានថ្ងៃខែឆ្នាំ"));
        setOptionButtonText(btnDateScheduleMode, "manual".equals(dateScheduleMode)
                ? s("Manual — selected times", "កំណត់ដោយដៃ — ម៉ោងដែលបានជ្រើស")
                : s("Automatic — evenly spaced", "ស្វ័យប្រវត្តិ — ចែកម៉ោងស្មើៗគ្នា"));
        lblDateScheduleDays.setText(s("Days of the Week", "ថ្ងៃក្នុងសប្ដាហ៍"));
        setOptionButtonText(btnDateScheduleDays, getDateScheduleDaysLabel());

        lblCombineTimeDate.setText(s("Combine Time and Date", "ផ្សំម៉ោង និងថ្ងៃខែឆ្នាំ"));
        setOptionButtonText(btnCombineTimeDate, combineTimeDate ? onWord : offWord);

        lblDateScheduleHour.setText(s("Date Announcement Hour", "ម៉ោងកំណត់ប្រាប់ថ្ងៃខែ (២៤ ម៉ោង)"));
        setOptionButtonText(btnDateScheduleHour, formatHourOption(dateScheduleHour));

        lblDateScheduleMinute.setText(s("Date Announcement Minute", "នាទីកំណត់ប្រាប់ថ្ងៃខែ"));
        setOptionButtonText(btnDateScheduleMinute, formatMinuteOption(dateScheduleMinute));

        lblDateScheduleTimes.setText(s("Daily Date Announcements", "ចំនួនដងប្រាប់ថ្ងៃខែក្នុងមួយថ្ងៃ"));
        setOptionButtonText(btnDateScheduleTimes, "manual".equals(dateScheduleMode)
                ? s(getManualDateTimes().size() + " custom time(s)", getManualDateTimes().size() + " ម៉ោងដែលបានកំណត់")
                : getDateScheduleTimesLabel(dateScheduleTimesPerDay));

        lblWindowMode.setText(s("Active Hours", "ម៉ោងដំណើរការ"));
        String winVal = activeWindowEnabled
                ? s("Custom Range", "កំណត់ម៉ោងផ្ទាល់")
                : s("24 Hours", "២៤ ម៉ោង");
        setOptionButtonText(btnWindowMode, winVal);

        customHoursBox.setVisibility(activeWindowEnabled ? View.VISIBLE : View.GONE);
        lblStartHour.setText(s("Start Hour", "ម៉ោងចាប់ផ្តើម"));
        setOptionButtonText(btnStartHour, formatHourOption(startHour));
        lblEndHour.setText(s("End Hour", "ម៉ោងបញ្ចប់"));
        setOptionButtonText(btnEndHour, formatHourOption(endHour));

        lblPreChime.setText(s("Pre-Announcement Chime", "សំឡេងជួងមុនការប្រកាស"));
        setOptionButtonText(btnPreChime, chimeEnabled ? onWord : offWord);

        lblChimeSound.setText(s("Chime Sound", "សំឡេងជួង"));
        setOptionButtonText(btnChimeSound, getChimeLabel(chimeSound));

        lblAlarmSound.setText(s("Alarm Sound", "សំឡេងម៉ោងរោទ៍"));
        setOptionButtonText(btnAlarmSound, getAlarmSoundLabel(alarmSound));

        lblCustomAlarms.setText(s("Daily / Weekly Alarm Schedules", "កាលវិភាគម៉ោងរោទ៍ប្រចាំសប្តាហ៍"));
        btnAddCustomAlarm.setText(s("+ Add alarm time", "+ បន្ថែមម៉ោងរោទ៍"));
        renderCustomAlarmsList();

        lblCreatorTelegram.setText(s("App Creator (Telegram)", "ទំនាក់ទំនងអ្នកបង្កើតកម្មវិធី (Telegram)"));
        String creatorTgVal = s("Contact Creator (@Kulaorgan)", "ទាក់ទងអ្នកបង្កើត (@Kulaorgan)");
        btnCreatorTelegram.setText(creatorTgVal);
        btnCreatorTelegram.setContentDescription(creatorTgVal);

        lblTeamGroupTelegram.setText(s("CBTA Team Community — Telegram Group", "សហគមន៍ក្រុមការងារ CBTA — Telegram Group"));
        String teamGroupTgVal = s("Join CBTA Community Group", "ចូលរួមក្រុមសហគមន៍ CBTA");
        btnTeamGroupTelegram.setText(teamGroupTgVal);
        btnTeamGroupTelegram.setContentDescription(teamGroupTgVal + ", Telegram Group");

        lblTeamChannelTelegram.setText(s("CBTA Updates — Telegram Channel", "ព័ត៌មានថ្មីៗពី CBTA — Telegram Channel"));
        String teamChannelTgVal = s("Follow Cambodian Blind Tech Access Channel", "តាមដាន Channel Cambodian Blind Tech Access");
        btnTeamChannelTelegram.setText(teamChannelTgVal);
        btnTeamChannelTelegram.setContentDescription(teamChannelTgVal + ", Telegram Channel");

        refreshSettingsSectionTitles();
        aboutTitleText.setText(s("About this app", "អំពីកម្មវិធីនេះ"));
        String guideLabel = s("User Guide / How to Use", "របៀបប្រើប្រាស់ និងការណែនាំ");
        btnUserGuide.setText(guideLabel);
        btnUserGuide.setContentDescription(guideLabel);
        setAboutText();
        updateStatusText();
    }

    private void bindListeners() {
        openSettingsBtn.setOnClickListener(v -> openSettingsView());

        backBtn.setOnClickListener(v -> {
            if (settingsCategoryIndex >= 0) showSettingsMenu();
            else closeSettingsView();
        });

        btnCreatorTelegram.setOnClickListener(v -> openTelegramLink(CREATOR_TELEGRAM_URL));
        btnTeamGroupTelegram.setOnClickListener(v -> openTelegramLink(TEAM_GROUP_TELEGRAM_URL));
        btnTeamChannelTelegram.setOnClickListener(v -> openTelegramLink(TEAM_CHANNEL_TELEGRAM_URL));
        btnUserGuide.setOnClickListener(v -> showUserGuide());

        btnWelcomeSpeech.setOnClickListener(v -> {
            welcomeSpeechEnabled = !welcomeSpeechEnabled;
            autoApplyAndSave();
        });
        btnGoodbyeSpeech.setOnClickListener(v -> {
            goodbyeSpeechEnabled = !goodbyeSpeechEnabled;
            autoApplyAndSave();
        });
        btnThemeMode.setOnClickListener(v -> {
            String[] opts = new String[]{s("Automatic (by time)", "ស្វ័យប្រវត្តិតាមពេលវេលា"), s("Light", "ពណ៌ស្រាល"), s("Dark", "ពណ៌ងងឹត")};
            int current = "light".equals(themeMode) ? 1 : ("dark".equals(themeMode) ? 2 : 0);
            showDialogList(lblThemeMode.getText().toString(), opts, current, idx -> {
                themeMode = idx == 1 ? "light" : (idx == 2 ? "dark" : "auto");
                lastAppliedThemeKey = "";
                applyAppTheme(Calendar.getInstance());
                autoApplyAndSave();
            });
        });

        btnLanguage.setOnClickListener(v -> {
            String[] opts = new String[]{"English", "ខ្មែរ"};
            showDialogList(lblLanguage.getText().toString(), opts, isKm() ? 1 : 0, idx -> {
                language = (idx == 1) ? "km" : "en";
                autoApplyAndSave();
            });
        });

        btnFormat.setOnClickListener(v -> {
            String[] opts = new String[]{
                    s("12 Hours (AM / PM)", "១២ ម៉ោង (AM / PM)"),
                    s("24 Hours", "២៤ ម៉ោង")
            };
            showDialogList(lblFormat.getText().toString(), opts, "24h".equals(timeFormat) ? 1 : 0, idx -> {
                timeFormat = (idx == 1) ? "24h" : "12h";
                autoApplyAndSave();
            });
        });

        btnSpeechStyle.setOnClickListener(v -> {
            List<String> styles = getAvailableSpeechStyleKeys();
            if (styles.isEmpty()) {
                Toast.makeText(this,
                        s("No recorded speech styles are available for this voice.",
                                "សំឡេងនេះមិនមានឃ្លាបើកការប្រកាសដែលអាចជ្រើសរើសបានទេ។"),
                        Toast.LENGTH_LONG).show();
                return;
            }
            String[] opts = new String[styles.size()];
            int cur = 0;
            for (int i = 0; i < styles.size(); i++) {
                opts[i] = getSpeechStyleLabel(styles.get(i));
                if (styles.get(i).equals(speechStyle)) cur = i;
            }
            showDialogList(lblSpeechStyle.getText().toString(), opts, cur, idx -> {
                if (idx >= 0 && idx < styles.size()) {
                    speechStyle = styles.get(idx);
                    autoApplyAndSave();
                }
            });
        });

        btnInterval.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getIntervalLabel(1),
                    getIntervalLabel(15),
                    getIntervalLabel(30),
                    getIntervalLabel(45),
                    getIntervalLabel(60),
                    getIntervalLabel(0)
            };
            int cur = 5;
            if (intervalMinutes == 1) cur = 0;
            else if (intervalMinutes == 15) cur = 1;
            else if (intervalMinutes == 30) cur = 2;
            else if (intervalMinutes == 45) cur = 3;
            else if (intervalMinutes == 60) cur = 4;
            else if (intervalMinutes == 0) cur = 5;

            showDialogList(lblInterval.getText().toString(), opts, cur, idx -> {
                if (idx == 0) intervalMinutes = 1;
                else if (idx == 1) intervalMinutes = 15;
                else if (idx == 2) intervalMinutes = 30;
                else if (idx == 3) intervalMinutes = 45;
                else if (idx == 4) intervalMinutes = 60;
                else intervalMinutes = 0;
                autoApplyAndSave();
            });
        });

        btnVoice.setOnClickListener(v -> {
            List<String> profiles = getAvailableVoiceProfiles();
            if (profiles.isEmpty()) {
                Toast.makeText(this,
                        s("No recorded voices are available.", "មិនមានសំឡេងថតទុកសម្រាប់ជ្រើសរើសទេ។"),
                        Toast.LENGTH_LONG).show();
                return;
            }
            String[] labels = new String[profiles.size()];
            int current = 0;
            for (int i = 0; i < profiles.size(); i++) {
                labels[i] = getVoiceProfileLabel(profiles.get(i));
                if (profiles.get(i).equals(voiceProfile)) current = i;
            }
            showDialogList(lblVoice.getText().toString(), labels, current, idx -> {
                if (idx >= 0 && idx < profiles.size()) {
                    // Stop the previous profile's announcement before switching
                    // the selected voice, preventing old/new voice overlap.
                    stopPlayback();
                    ClockAlarmReceiver.addDiagnostic(this,
                            "SOURCE=VOICE_PROFILE_CHANGE | STOP_OLD_PROFILE_PLAYBACK");
                    SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                    prefs.edit().putString("speechStyle_" + voiceProfile, speechStyle).apply();
                    voiceProfile = profiles.get(idx);
                    speechStyle = prefs.getString("speechStyle_" + voiceProfile, getDefaultSpeechStyle());
                    if (!getAvailableSpeechStyleKeys().contains(speechStyle)) {
                        speechStyle = getDefaultSpeechStyle();
                    }
                    autoApplyAndSave();
                }
            });
        });

        btnVoiceEngine.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getVoiceEngineLabel(TimeAudioPlayer.ENGINE_TIME_VOICE),
                    getVoiceEngineLabel(TimeAudioPlayer.ENGINE_PHONE_TTS)
            };
            int cur = TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine) ? 1 : 0;
            showDialogList(lblVoiceEngine.getText().toString(), opts, cur, idx -> {
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                String oldStyleKey = TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)
                        ? "speechStyle_phone_tts" : "speechStyle_" + voiceProfile;
                prefs.edit().putString(oldStyleKey, speechStyle).apply();

                voiceEngine = (idx == 1) ? TimeAudioPlayer.ENGINE_PHONE_TTS : TimeAudioPlayer.ENGINE_TIME_VOICE;
                String newStyleKey = TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)
                        ? "speechStyle_phone_tts" : "speechStyle_" + voiceProfile;
                speechStyle = prefs.getString(newStyleKey, TimeAudioPlayer.STYLE_THE_TIME_IS);
                if (!getAvailableSpeechStyleKeys().contains(speechStyle)) {
                    speechStyle = getDefaultSpeechStyle();
                }
                if (TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)) {
                    refreshInstalledTtsEnginesAsync();
                }
                autoApplyAndSave();
            });
        });

        btnSelectTtsEngine.setOnClickListener(v -> showInstalledTtsEnginePickerDialog());

        btnTtsLanguage.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getTtsLanguageLabel(TimeAudioPlayer.TTS_LANG_AUTO),
                    getTtsLanguageLabel(TimeAudioPlayer.TTS_LANG_KM),
                    getTtsLanguageLabel(TimeAudioPlayer.TTS_LANG_EN)
            };
            int cur = 0;
            if (TimeAudioPlayer.TTS_LANG_KM.equals(ttsLanguage)) cur = 1;
            else if (TimeAudioPlayer.TTS_LANG_EN.equals(ttsLanguage)) cur = 2;

            showDialogList(lblTtsLanguage.getText().toString(), opts, cur, idx -> {
                if (idx == 1) ttsLanguage = TimeAudioPlayer.TTS_LANG_KM;
                else if (idx == 2) ttsLanguage = TimeAudioPlayer.TTS_LANG_EN;
                else ttsLanguage = TimeAudioPlayer.TTS_LANG_AUTO;
                autoApplyAndSave();
            });
        });

        btnTtsSpeechRate.setOnClickListener(v -> showSpeechRatePickerDialog());

        btnAddCustomReminder.setOnClickListener(v -> showEditCustomReminderDialog(-1, null));

        btnAddBatteryReminder.setOnClickListener(v -> showEditBatteryReminderDialog(-1, null));

        btnPermissionHelper.setOnClickListener(v -> showPermissionHelperDialog());

        btnDiagnosticLog.setOnClickListener(v -> showDiagnosticLogDialog());

        btnBackgroundMode.setOnClickListener(v -> {
            backgroundEnabled = !backgroundEnabled;
            autoApplyAndSave();
            Toast.makeText(this, backgroundEnabled
                    ? s("Background mode ON. Scheduled announcements and reminders are enabled.", "បានបើក Background។ ការប្រកាស និងការរំលឹកតាមកាលវិភាគត្រូវបានបើក។")
                    : s("Background mode OFF. Persistent background mode is disabled; scheduled alarms and reminders continue.", "បានបិទ Background។ សេវាផ្ទៃខាងក្រោយជាប់លាប់ត្រូវបានបិទ ប៉ុន្តែម៉ោងរោទ៍ និងការរំលឹកតាមកាលវិភាគនៅតែដំណើរការ។"), Toast.LENGTH_LONG).show();
        });

        btnVolumeStream.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getVolumeStreamLabel(TimeAudioPlayer.VOLUME_ALARM),
                    getVolumeStreamLabel(TimeAudioPlayer.VOLUME_MEDIA)
            };
            String norm = TimeAudioPlayer.normalizeVolumeStream(volumeStream);
            int cur = TimeAudioPlayer.VOLUME_ALARM.equals(norm) ? 0 : 1;

            showDialogList(lblVolumeStream.getText().toString(), opts, cur, idx -> {
                volumeStream = (idx == 0)
                        ? TimeAudioPlayer.VOLUME_ALARM
                        : TimeAudioPlayer.VOLUME_MEDIA;
                autoApplyAndSave();
            });
        });

        btnVibrate.setOnClickListener(v -> {
            String[] opts = new String[]{s("ON", "បើក"), s("OFF", "បិទ")};
            showDialogList(lblVibrate.getText().toString(), opts, vibrateEnabled ? 0 : 1, idx -> {
                vibrateEnabled = (idx == 0);
                autoApplyAndSave();
            });
        });

        btnVolumeUpAction.setOnClickListener(v -> {
            String[] opts = new String[]{s("Off", "បិទ"), s("Speak current time", "អានម៉ោងបច្ចុប្បន្ន"), s("Speak current date", "អានថ្ងៃខែឆ្នាំបច្ចុប្បន្ន")};
            int cur = "time".equals(volumeUpAction) ? 1 : ("date".equals(volumeUpAction) ? 2 : 0);
            showDialogList(lblVolumeUpAction.getText().toString(), opts, cur, idx -> {
                volumeUpAction = idx == 1 ? "time" : (idx == 2 ? "date" : "off"); autoApplyAndSave();
                maybePromptVolumeShortcutBatteryExemption();
            });
        });
        btnVolumeUpCount.setOnClickListener(v -> {
            String[] opts = new String[]{s("Double press (2 times)", "ចុច ២ ដងជាប់គ្នា"), s("Triple press (3 times)", "ចុច ៣ ដងជាប់គ្នា")};
            showDialogList(lblVolumeUpCount.getText().toString(), opts, volumeUpCount == 3 ? 1 : 0, idx -> {
                volumeUpCount = idx == 1 ? 3 : 2; autoApplyAndSave();
            });
        });
        btnVolumeDownAction.setOnClickListener(v -> {
            String[] opts = new String[]{s("Off", "បិទ"), s("Speak current time", "អានម៉ោងបច្ចុប្បន្ន"), s("Speak current date", "អានថ្ងៃខែឆ្នាំបច្ចុប្បន្ន")};
            int cur = "time".equals(volumeDownAction) ? 1 : ("date".equals(volumeDownAction) ? 2 : 0);
            showDialogList(lblVolumeDownAction.getText().toString(), opts, cur, idx -> {
                volumeDownAction = idx == 1 ? "time" : (idx == 2 ? "date" : "off"); autoApplyAndSave();
                maybePromptVolumeShortcutBatteryExemption();
            });
        });
        btnVolumeDownCount.setOnClickListener(v -> {
            String[] opts = new String[]{s("Double press (2 times)", "ចុច ២ ដងជាប់គ្នា"), s("Triple press (3 times)", "ចុច ៣ ដងជាប់គ្នា")};
            showDialogList(lblVolumeDownCount.getText().toString(), opts, volumeDownCount == 3 ? 1 : 0, idx -> {
                volumeDownCount = idx == 1 ? 3 : 2; autoApplyAndSave();
            });
        });

        btnDateMode.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getDateModeLabel(TimeAudioPlayer.DATE_MODE_FULL),
                    getDateModeLabel(TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH),
                    getDateModeLabel(TimeAudioPlayer.DATE_MODE_DAY_DATE)
            };
            int cur = 0;
            if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH) cur = 1;
            else if (dateDisplayMode == TimeAudioPlayer.DATE_MODE_DAY_DATE) cur = 2;

            showDialogList(lblDateMode.getText().toString(), opts, cur, idx -> {
                if (idx == 1) dateDisplayMode = TimeAudioPlayer.DATE_MODE_DAY_DATE_MONTH;
                else if (idx == 2) dateDisplayMode = TimeAudioPlayer.DATE_MODE_DAY_DATE;
                else dateDisplayMode = TimeAudioPlayer.DATE_MODE_FULL;
                dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);
                autoApplyAndSave();
            });
        });

        btnDateScheduleEnabled.setOnClickListener(v -> {
            dateScheduleEnabled = !dateScheduleEnabled;
            autoApplyAndSave();
        });
        btnDateScheduleMode.setOnClickListener(v -> {
            String[] opts = new String[]{
                    s("Automatic — choose number of times per day", "ស្វ័យប្រវត្តិ — ជ្រើសចំនួនដងក្នុងមួយថ្ងៃ"),
                    s("Manual — choose exact times", "កំណត់ដោយដៃ — ជ្រើសម៉ោងជាក់លាក់")
            };
            showDialogList(lblDateScheduleMode.getText().toString(), opts, "manual".equals(dateScheduleMode) ? 1 : 0, idx -> {
                dateScheduleMode = idx == 1 ? "manual" : "auto";
                if ("manual".equals(dateScheduleMode)) dateScheduleTimesPerDay = Math.max(1, getManualDateTimes().size());
                autoApplyAndSave();
            });
        });
        btnDateScheduleDays.setOnClickListener(v -> showDateScheduleDaysDialog());

        btnDateScheduleTimes.setOnClickListener(v -> {
            if ("manual".equals(dateScheduleMode)) showManualDateTimesDialog();
            else showAutomaticDateTimesDialog();
        });

        btnCombineTimeDate.setOnClickListener(v -> {
            String[] opts = new String[]{s("OFF", "បិទ"), s("ON", "បើក")};
            showDialogList(lblCombineTimeDate.getText().toString(), opts, combineTimeDate ? 1 : 0, idx -> {
                combineTimeDate = (idx == 1);
                autoApplyAndSave();
            });
        });

        btnDateScheduleHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) {
                opts[h] = formatHourOption(h);
            }
            showDialogList(lblDateScheduleHour.getText().toString(), opts, dateScheduleHour, idx -> {
                dateScheduleHour = idx;
                autoApplyAndSave();
            });
        });

        btnDateScheduleMinute.setOnClickListener(v -> {
            String[] opts = new String[12];
            for (int m = 0; m < 12; m++) {
                opts[m] = formatMinuteOption(m * 5);
            }
            showDialogList(lblDateScheduleMinute.getText().toString(), opts, dateScheduleMinute / 5, idx -> {
                dateScheduleMinute = idx * 5;
                autoApplyAndSave();
            });
        });


        btnWindowMode.setOnClickListener(v -> {
            String[] opts = new String[]{
                    s("24 Hours", "២៤ ម៉ោង"),
                    s("Custom Range", "កំណត់ម៉ោងផ្ទាល់")
            };
            showDialogList(lblWindowMode.getText().toString(), opts, activeWindowEnabled ? 1 : 0, idx -> {
                activeWindowEnabled = (idx == 1);
                autoApplyAndSave();
            });
        });

        btnStartHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h);
            showDialogList(lblStartHour.getText().toString(), opts, startHour, idx -> {
                startHour = idx;
                autoApplyAndSave();
            });
        });

        btnEndHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h);
            showDialogList(lblEndHour.getText().toString(), opts, endHour, idx -> {
                endHour = idx;
                autoApplyAndSave();
            });
        });

        btnPreChime.setOnClickListener(v -> {
            String[] opts = new String[]{s("ON", "បើក"), s("OFF", "បិទ")};
            showDialogList(lblPreChime.getText().toString(), opts, chimeEnabled ? 0 : 1, idx -> {
                chimeEnabled = (idx == 0);
                autoApplyAndSave();
            });
        });

        btnChimeSound.setOnClickListener(v -> {
            String[] opts = new String[]{
                    s("Chime 1", "ជួង ១"),
                    s("Chime 2", "ជួង ២"),
                    s("Chime 3", "ជួង ៣")
            };
            String norm = normalizeChimeSoundFile(chimeSound);
            int cur = 0;
            if ("chime2.wav".equals(norm)) cur = 1;
            else if ("chime3.wav".equals(norm)) cur = 2;

            showDialogList(lblChimeSound.getText().toString(), opts, cur, idx -> {
                chimeSound = (idx == 1) ? "chime2.wav" : (idx == 2 ? "chime3.wav" : "chime1.wav");
                autoApplyAndSave();
            });
        });

        btnAlarmSound.setOnClickListener(v -> {
            String[] opts = new String[]{
                    getAlarmSoundLabel(TimeAudioPlayer.ALARM_ROOSTER),
                    getAlarmSoundLabel(TimeAudioPlayer.ALARM_BEEP)
            };
            int cur = TimeAudioPlayer.ALARM_BEEP.equals(alarmSound) ? 1 : 0;
            showDialogList(lblAlarmSound.getText().toString(), opts, cur, idx -> {
                alarmSound = (idx == 1) ? TimeAudioPlayer.ALARM_BEEP : TimeAudioPlayer.ALARM_ROOSTER;
                autoApplyAndSave();
            });
        });

        btnAddCustomAlarm.setOnClickListener(v -> showCustomAlarmDialog(null));

        speakNowBtn.setOnClickListener(v -> announceCurrentTime(chimeEnabled));

        speakDateBtn.setOnClickListener(v -> announceCurrentDate());
        khmerCalendarBtn.setOnClickListener(v -> showKhmerCalendarDialog());

        testChimeBtn.setOnClickListener(v -> {
            stopPlayback();
            ClockAlarmReceiver.addDiagnostic(this, "SOURCE=MANUAL_TEST_CHIME | START");
            if (timeAudioPlayer != null) {
                chimeSound = normalizeChimeSoundFile(chimeSound);
                int chimeNum = extractChimeNumber(chimeSound);
                updateStatusText();
                timeAudioPlayer.setDiagnosticContext("MANUAL_TEST_CHIME");
                timeAudioPlayer.playChime(this, chimeNum, () -> {
                    ClockAlarmReceiver.addDiagnostic(this, "SOURCE=MANUAL_TEST_CHIME | COMPLETED");
                    runOnUiThread(this::updateStatusText);
                });
            }
        });

        testBeatBtn.setOnClickListener(v -> {
            stopPlayback();
            ClockAlarmReceiver.addDiagnostic(this, "SOURCE=MANUAL_TEST_ALARM_SOUND | START");
            if (timeAudioPlayer != null) {
                String selectedAlarm = (alarmSound == null || alarmSound.trim().isEmpty())
                        ? TimeAudioPlayer.ALARM_ROOSTER
                        : alarmSound;
                updateStatusText();
                timeAudioPlayer.setDiagnosticContext("MANUAL_TEST_ALARM_SOUND");
                timeAudioPlayer.testAlarmSound(this, selectedAlarm, () -> {
                    ClockAlarmReceiver.addDiagnostic(this, "SOURCE=MANUAL_TEST_ALARM_SOUND | COMPLETED");
                    runOnUiThread(this::updateStatusText);
                });
            }
        });
    }

    private int extractChimeNumber(String soundFile) {
        String norm = normalizeChimeSoundFile(soundFile);
        if ("chime2.wav".equals(norm)) return 2;
        if ("chime3.wav".equals(norm)) return 3;
        return 1;
    }

    private void updateClockUI() {
        // Views may not be attached yet during early lifecycle callbacks.
        // Guard each optional view independently to avoid a startup crash.
        if (timeDisplayText == null && ampmDisplayText == null && dateDisplayText == null) {
            return;
        }

        Calendar now = Calendar.getInstance();
        int rawH = now.get(Calendar.HOUR_OF_DAY);
        int m = now.get(Calendar.MINUTE);
        int second = now.get(Calendar.SECOND);

        String welcomeText = getWelcomeMessage(now);
        if (welcomeMessageText != null) welcomeMessageText.setVisibility(welcomeSpeechEnabled ? View.VISIBLE : View.GONE);
        if (welcomeMessageText != null && !welcomeText.equals(lastWelcomeText)) {
            welcomeMessageText.setText(welcomeText);
            welcomeMessageText.setContentDescription(welcomeText);
            lastWelcomeText = welcomeText;
        }

        if (timeDisplayText != null) {
            String spokenTime;
            if ("12h".equals(timeFormat)) {
                int h12 = (rawH % 12 == 0) ? 12 : (rawH % 12);
                spokenTime = String.format(Locale.US, "%02d:%02d:%02d", h12, m, second);
            } else {
                spokenTime = String.format(Locale.US, "%02d:%02d:%02d", rawH, m, second);
            }
            timeDisplayText.setText(spokenTime);
            timeDisplayText.setContentDescription(s("Current time, ", "ម៉ោងបច្ចុប្បន្ន ") + spokenTime);
        }

        if (ampmDisplayText != null) {
            String ampmLabel = "12h".equals(timeFormat)
                    ? ((rawH >= 12) ? "PM" : "AM")
                    : "24H";
            ampmDisplayText.setText(ampmLabel);
            ampmDisplayText.setContentDescription("12h".equals(timeFormat)
                    ? s("Time period, ", "ពេល ") + ampmLabel : s("24-hour time format", "ទម្រង់ម៉ោង ២៤ ម៉ោង"));
        }

        applyAppTheme(now);

        if (dateDisplayText != null) {
            String dateKey = now.get(Calendar.YEAR)
                    + "-" + now.get(Calendar.DAY_OF_YEAR)
                    + "-" + language
                    + "-" + dateDisplayMode
                    + "-" + dateFullMode;
            if (!dateKey.equals(lastDisplayedDateKey)) {
                String formattedDate = formatCurrentDateForScreen(now);
                dateDisplayText.setText(formattedDate);
                dateDisplayText.setContentDescription(s("Current date, ", "កាលបរិច្ឆេទបច្ចុប្បន្ន ") + formattedDate);
                lastDisplayedDateKey = dateKey;
            }
        }
    }

    private String getThemeModeLabel() {
        if ("light".equals(themeMode)) return s("Light", "ពណ៌ស្រាល");
        if ("dark".equals(themeMode)) return s("Dark", "ពណ៌ងងឹត");
        return s("Automatic (by time)", "ស្វ័យប្រវត្តិតាមពេលវេលា");
    }

    private void applyAppTheme(Calendar now) {
        if (rootContainer == null) return;
        int hour = now.get(Calendar.HOUR_OF_DAY);
        String period;
        if (hour >= 5 && hour < 12) period = "morning";
        else if (hour == 12) period = "noon";
        else if (hour >= 13 && hour < 18) period = "afternoon";
        else if (hour >= 18 && hour < 21) period = "evening";
        else period = "night";
        String key = themeMode + ":" + period;
        if (key.equals(lastAppliedThemeKey)) return;
        lastAppliedThemeKey = key;

        int top;
        int bottom;
        if ("light".equals(themeMode)) {
            top = Color.parseColor("#FFF9EE"); bottom = Color.parseColor("#EAF2F8");
        } else if ("dark".equals(themeMode)) {
            top = Color.parseColor("#071426"); bottom = Color.parseColor("#0A1D32");
        } else if ("morning".equals(period)) {
            top = Color.parseColor("#FFF4D9"); bottom = Color.parseColor("#F4E8D5");
        } else if ("noon".equals(period)) {
            top = Color.parseColor("#E5F4FF"); bottom = Color.parseColor("#D8EAF7");
        } else if ("afternoon".equals(period)) {
            top = Color.parseColor("#FFE8D8"); bottom = Color.parseColor("#F5DCE0");
        } else if ("evening".equals(period)) {
            top = Color.parseColor("#29264A"); bottom = Color.parseColor("#171E3A");
        } else {
            top = Color.parseColor("#071426"); bottom = Color.parseColor("#0A1D32");
        }
        rootContainer.setBackground(makeGradientBg(top, bottom, Color.TRANSPARENT, 0));
        boolean darkSurface = "dark".equals(themeMode) || "evening".equals(period) || "night".equals(period);
        if (welcomeMessageText != null) welcomeMessageText.setTextColor(Color.parseColor(darkSurface ? "#F6C85F" : "#654B27"));
        if (mainScreen != null) mainScreen.setBackgroundColor(Color.TRANSPARENT);
        if (settingsScreen != null) settingsScreen.setBackgroundColor(Color.TRANSPARENT);
    }

    private String getWelcomeMessage(Calendar now) {
        int h = now.get(Calendar.HOUR_OF_DAY);
        if (isKm()) {
            if (h >= 5 && h < 12) return "អរុណសួស្តី! សូមស្វាគមន៍មកកាន់កម្មវិធីរបស់យើងខ្ញុំ។";
            if (h == 12) return "សួស្តីពេលថ្ងៃត្រង់! សូមស្វាគមន៍មកកាន់កម្មវិធីរបស់យើងខ្ញុំ។";
            if (h >= 13 && h < 18) return "សួស្តីពេលរសៀល! សូមស្វាគមន៍មកកាន់កម្មវិធីរបស់យើងខ្ញុំ។";
            if (h >= 18 && h < 21) return "សាយណ្ហសួស្តី! សូមស្វាគមន៍មកកាន់កម្មវិធីរបស់យើងខ្ញុំ។";
            return "រាត្រីសួស្តី! សូមស្វាគមន៍មកកាន់កម្មវិធីរបស់យើងខ្ញុំ។";
        }
        if (h >= 5 && h < 12) return "Good morning! Welcome to our application.";
        if (h == 12) return "Good afternoon! Welcome to our application.";
        if (h >= 13 && h < 18) return "Good afternoon! Welcome to our application.";
        if (h >= 18 && h < 21) return "Good evening! Welcome to our application.";
        return "Good evening! Welcome to our application.";
    }

    private String getGoodbyeMessage(Calendar now) {
        boolean night = now.get(Calendar.HOUR_OF_DAY) >= 21 || now.get(Calendar.HOUR_OF_DAY) < 5;
        if (isKm()) {
            return night
                    ? "សូមអរគុណដែលបានប្រើប្រាស់កម្មវិធីរបស់យើងខ្ញុំ។ សូមឱ្យអ្នកគេងលក់ស្រួល និងមានរាត្រីដ៏សុខសាន្ត។ រាត្រីសួស្តី!"
                    : "សូមអរគុណដែលបានប្រើប្រាស់កម្មវិធីរបស់យើងខ្ញុំ។ សូមជូនពរឱ្យអ្នកមានថ្ងៃដ៏ល្អ និងជួបតែសំណាងល្អ។ ជួបគ្នាម្តងទៀត!";
        }
        return night
                ? "Thank you for using our application. Sleep well and have a peaceful night. Good night!"
                : "Thank you for using our application. We wish you all the best. Have a wonderful day, and see you again!";
    }

    private void exitApplicationWithThanks() {
        if (exitDialogShowing || isFinishing()) return;
        if (!goodbyeSpeechEnabled) {
            stopPlayback();
            finish();
            return;
        }
        exitDialogShowing = true;
        new AlertDialog.Builder(this)
                .setTitle(s("Thank you!", "សូមអរគុណ!"))
                .setMessage(getGoodbyeMessage(Calendar.getInstance()))
                .setPositiveButton(s("Exit", "ចាកចេញ"), (dialog, which) -> {
                    stopPlayback();
                    finish();
                })
                .setNegativeButton(s("Stay", "បន្តប្រើកម្មវិធី"), (dialog, which) -> exitDialogShowing = false)
                .setOnCancelListener(dialog -> exitDialogShowing = false)
                .show();
    }

    private void updateStatusText() {
        if (statusDisplayText == null) return;
        statusDisplayText.setTextColor(Color.parseColor("#58D6D0"));

        String base = (intervalMinutes == 0)
                ? s("Every: OFF", "ប្រាប់ម៉ោង: បិទ")
                : (isKm()
                ? ("ប្រាប់ម៉ោងរាល់ " + intervalMinutes + " នាទី")
                : ("Every: " + intervalMinutes + " min"));

        if (activeWindowEnabled) {
            base = String.format(Locale.US, "%s (%02d:00-%02d:00)", base, startHour, endHour);
        }

        int enabledAlarmCount = 0;
        for (ClockAlarmReceiver.CustomAlarmItem item : customAlarms) {
            if (item != null && item.enabled && item.daysMask != 0) enabledAlarmCount++;
        }
        if (enabledAlarmCount > 0) {
            String alarmPart = s(
                    enabledAlarmCount + " alarm schedule(s) ON",
                    "បើកកាលវិភាគម៉ោងរោទ៍ " + enabledAlarmCount + " កាលវិភាគ"
            );
            statusDisplayText.setText(alarmPart + " | " + base);
        } else {
            statusDisplayText.setText(base);
        }
    }

    private void announceCurrentTime(boolean withChime) {
        stopPlayback();
        if (timeAudioPlayer == null) {
            ClockAlarmReceiver.addDiagnostic(this, "ERROR SOURCE=ANNOUNCE_TIME | audio player unavailable");
            return;
        }
        timeAudioPlayer.setDiagnosticContext("ANNOUNCE_TIME");
        ClockAlarmReceiver.addDiagnostic(this, "SOURCE=ANNOUNCE_TIME | START");
        chimeSound = normalizeChimeSoundFile(chimeSound);

        boolean is24Hour = "24h".equals(timeFormat);
        boolean includeIntro = true;
        int chimeNum = (withChime && chimeEnabled) ? extractChimeNumber(chimeSound) : 0;

        statusDisplayText.setTextColor(Color.parseColor("#58D6D0"));
        statusDisplayText.setText(s("Speaking...", "កំពុងប្រាប់ម៉ោង..."));
        if (chimeNum > 0) {
            timeAudioPlayer.playChimeAndSpeakTime(this, chimeNum, is24Hour, includeIntro, speechStyle, false, () -> {
                ClockAlarmReceiver.addDiagnostic(this, "SOURCE=ANNOUNCE_TIME | COMPLETED");
                runOnUiThread(this::updateStatusText);
            });
        } else {
            timeAudioPlayer.speakCurrentTime(this, is24Hour, includeIntro, speechStyle, () -> {
                ClockAlarmReceiver.addDiagnostic(this, "SOURCE=ANNOUNCE_TIME | COMPLETED");
                runOnUiThread(this::updateStatusText);
            });
        }
    }

    private void showKhmerCalendarDialog() {
        final LocalDate today = LocalDate.now(KhmerCalendarEngine.CAMBODIA_ZONE);
        final java.time.YearMonth[] shownMonth = {java.time.YearMonth.from(today)};
        final String[] selectedCategory = {"all"};

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(8));

        LinearLayout monthNavigation = new LinearLayout(this);
        monthNavigation.setOrientation(LinearLayout.HORIZONTAL);
        monthNavigation.setGravity(Gravity.CENTER_VERTICAL);
        Button previousMonth = new Button(this);
        previousMonth.setAllCaps(false);
        previousMonth.setText(s("Previous month", "ខែមុន"));
        previousMonth.setContentDescription(s("Show previous month", "បង្ហាញខែមុន"));
        monthNavigation.addView(previousMonth, new LinearLayout.LayoutParams(0, dp(52), 1f));
        TextView monthTitle = new TextView(this);
        monthTitle.setTextColor(Color.WHITE);
        monthTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        monthTitle.setTypeface(null, Typeface.BOLD);
        monthTitle.setGravity(Gravity.CENTER);
        monthTitle.setFocusable(true);
        monthTitle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        monthNavigation.addView(monthTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        Button nextMonth = new Button(this);
        nextMonth.setAllCaps(false);
        nextMonth.setText(s("Next month", "ខែបន្ទាប់"));
        nextMonth.setContentDescription(s("Show next month", "បង្ហាញខែបន្ទាប់"));
        monthNavigation.addView(nextMonth, new LinearLayout.LayoutParams(0, dp(52), 1f));
        content.addView(monthNavigation);

        Button reminderSettingsButton = new Button(this);
        reminderSettingsButton.setAllCaps(false);
        reminderSettingsButton.setText(s("Reminder settings", "ការកំណត់ការជូនដំណឹង"));
        reminderSettingsButton.setContentDescription(reminderSettingsButton.getText());
        content.addView(reminderSettingsButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        Button categoryButton = new Button(this);
        categoryButton.setAllCaps(false);
        categoryButton.setText(s("Holiday category: All", "ប្រភេទថ្ងៃបុណ្យ៖ ទាំងអស់"));
        categoryButton.setContentDescription(categoryButton.getText());
        content.addView(categoryButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        TextView instructions = new TextView(this);
        instructions.setText(s("Each date includes its Khmer lunar day. Choose a holiday category to show matching dates only. Select a date for details and Read aloud.",
                "ថ្ងៃនីមួយៗបង្ហាញថ្ងៃចន្ទគតិខ្មែរ។ ជ្រើសប្រភេទថ្ងៃបុណ្យដើម្បីបង្ហាញតែថ្ងៃដែលត្រូវនឹងប្រភេទនោះ។ ជ្រើសថ្ងៃដើម្បីមើលព័ត៌មាន និងអានជាសំឡេង។"));
        instructions.setTextColor(Color.LTGRAY);
        instructions.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        instructions.setPadding(dp(4), dp(8), dp(4), dp(8));
        content.addView(instructions);

        ScrollView monthScroll = new ScrollView(this);
        LinearLayout dayList = new LinearLayout(this);
        dayList.setOrientation(LinearLayout.VERTICAL);
        monthScroll.addView(dayList);
        content.addView(monthScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(390)));

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(s("Khmer Lunar Calendar and Holidays", "ប្រតិទិនចន្ទគតិខ្មែរ និងថ្ងៃបុណ្យ"))
                .setView(content)
                .setPositiveButton(s("Close", "បិទ"), null)
                .create();

        String[] categoryOptions = new String[]{
                s("All dates", "បង្ហាញគ្រប់ថ្ងៃ"),
                s("Cambodian national public holidays", "ថ្ងៃបុណ្យជាតិខ្មែរ"),
                s("Buddhist holidays and observances", "ថ្ងៃបុណ្យ និងថ្ងៃសីលព្រះពុទ្ធសាសនា"),
                s("International days and cultural celebrations", "ទិវាអន្តរជាតិ និងពិធីបុណ្យសកល")
        };
        String[] categoryKeys = {"all", KhmerCalendarEngine.CATEGORY_NATIONAL,
                KhmerCalendarEngine.CATEGORY_BUDDHIST, KhmerCalendarEngine.CATEGORY_INTERNATIONAL};

        Runnable renderMonth = () -> {
            java.time.YearMonth month = shownMonth[0];
            Locale dateLocale = isKm() ? new Locale("km", "KH") : Locale.US;
            monthTitle.setText(month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", dateLocale)));
            monthTitle.setContentDescription(s("Calendar month", "ខែប្រតិទិន") + " " + monthTitle.getText());
            dayList.removeAllViews();
            int shownCount = 0;
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                final LocalDate date = month.atDay(day);
                final KhmerCalendarEngine.DateInfo info = KhmerCalendarEngine.fromDate(date);
                boolean categoryMatch = "all".equals(selectedCategory[0])
                        || (KhmerCalendarEngine.CATEGORY_BUDDHIST.equals(selectedCategory[0]) && info.silDay);
                for (KhmerCalendarEngine.HolidayInfo holiday : info.holidays) {
                    if (holiday.category.equals(selectedCategory[0])) categoryMatch = true;
                }
                if (!categoryMatch) continue;
                shownCount++;

                LinearLayout dayRow = new LinearLayout(this);
                dayRow.setOrientation(LinearLayout.VERTICAL);
                dayRow.setGravity(Gravity.CENTER_VERTICAL);
                dayRow.setPadding(dp(12), dp(10), dp(12), dp(10));
                dayRow.setBackground(makeCardBg(
                        date.equals(today) ? Color.parseColor("#24523F") : Color.parseColor("#183047"),
                        date.equals(today) ? Color.parseColor("#77B88A") : Color.parseColor("#35536A"), 12));
                dayRow.setFocusable(true);
                dayRow.setClickable(true);

                String solar = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", dateLocale));
                TextView solarLine = new TextView(this);
                solarLine.setText(solar + (date.equals(today) ? " · " + s("Today", "ថ្ងៃនេះ") : ""));
                solarLine.setTextColor(Color.WHITE);
                solarLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                solarLine.setTypeface(null, Typeface.BOLD);
                dayRow.addView(solarLine);

                TextView lunarLine = new TextView(this);
                lunarLine.setText(info.toKhmerText());
                lunarLine.setTextColor(Color.parseColor("#D7E8E8"));
                lunarLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                lunarLine.setPadding(0, dp(4), 0, 0);
                dayRow.addView(lunarLine);

                StringBuilder eventText = new StringBuilder();
                if (info.silDay) eventText.append(KhmerCalendarEngine.getSilDayName(info.lunarDay));
                for (KhmerCalendarEngine.HolidayInfo holiday : info.holidays) {
                    if (eventText.length() > 0) eventText.append(" · ");
                    eventText.append(isKm() ? holiday.khmerName : holiday.englishName);
                }
                if (eventText.length() > 0) {
                    TextView eventLine = new TextView(this);
                    eventLine.setText(eventText.toString());
                    eventLine.setTextColor(Color.parseColor("#FFE08A"));
                    eventLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                    eventLine.setPadding(0, dp(4), 0, 0);
                    dayRow.addView(eventLine);
                }

                String accessible = solar + ". " + info.toKhmerText()
                        + (info.silDay ? ". " + KhmerCalendarEngine.getSilDayName(info.lunarDay) : "")
                        + (eventText.length() > 0 ? ". " + eventText : "");
                dayRow.setContentDescription(accessible);
                dayRow.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle(s("Date details", "ព័ត៌មានថ្ងៃ"))
                        .setMessage(accessible)
                        .setNegativeButton(s("Close", "បិទ"), null)
                        .setPositiveButton(s("Read aloud", "អានជាសំឡេង"), (detailDialog, which) -> {
                            if (timeAudioPlayer != null) {
                                timeAudioPlayer.setDiagnosticContext("KHMER_CALENDAR_SPEECH");
                                ClockAlarmReceiver.addDiagnostic(this, "SOURCE=KHMER_CALENDAR_SPEECH | DATE=" + date);
                                timeAudioPlayer.speakCustomReminderText(this, accessible, "km-KH", () ->
                                        ClockAlarmReceiver.addDiagnostic(this, "SOURCE=KHMER_CALENDAR_SPEECH | COMPLETED"));
                            } else {
                                Toast.makeText(this, s("Speech is unavailable", "មិនអាចអានជាសំឡេងបានទេ"), Toast.LENGTH_SHORT).show();
                            }
                        }).show());

                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.bottomMargin = dp(7);
                dayList.addView(dayRow, rowParams);
            }
            if (shownCount == 0) {
                TextView empty = new TextView(this);
                empty.setText(s("No entries in this category for this month.",
                        "មិនមានទិន្នន័យក្នុងប្រភេទនេះសម្រាប់ខែនេះទេ។"));
                empty.setTextColor(Color.WHITE);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                empty.setPadding(dp(12), dp(18), dp(12), dp(18));
                dayList.addView(empty);
            }
        };

        reminderSettingsButton.setOnClickListener(v -> showKhmerObservanceReminderSettingsDialog());

        categoryButton.setOnClickListener(v -> showDialogList(
                s("Choose holiday category", "ជ្រើសរើសប្រភេទថ្ងៃបុណ្យ"),
                categoryOptions,
                "all".equals(selectedCategory[0]) ? 0 :
                        (KhmerCalendarEngine.CATEGORY_NATIONAL.equals(selectedCategory[0]) ? 1 :
                        (KhmerCalendarEngine.CATEGORY_BUDDHIST.equals(selectedCategory[0]) ? 2 : 3)),
                idx -> {
                    selectedCategory[0] = categoryKeys[idx];
                    categoryButton.setText(s("Holiday category: ", "ប្រភេទថ្ងៃបុណ្យ៖ ") + categoryOptions[idx]);
                    categoryButton.setContentDescription(categoryButton.getText());
                    renderMonth.run();
                    monthScroll.scrollTo(0, 0);
                }));

        previousMonth.setOnClickListener(v -> {
            shownMonth[0] = shownMonth[0].minusMonths(1);
            renderMonth.run();
            monthScroll.scrollTo(0, 0);
        });
        nextMonth.setOnClickListener(v -> {
            shownMonth[0] = shownMonth[0].plusMonths(1);
            renderMonth.run();
            monthScroll.scrollTo(0, 0);
        });

        renderMonth.run();
        dialog.show();
    }

    private void showKhmerObservanceReminderSettingsDialog() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(8), dp(18), dp(8));

        CheckBox beforeEnabled = new CheckBox(this);
        beforeEnabled.setText(s("Remind me one day before", "ជូនដំណឹងមុនមួយថ្ងៃ"));
        beforeEnabled.setTextColor(Color.WHITE);
        beforeEnabled.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        beforeEnabled.setChecked(KhmerObservanceReminder.isDayBeforeEnabled(this));
        panel.addView(beforeEnabled);

        Button beforeTime = new Button(this);
        beforeTime.setAllCaps(false);
        panel.addView(beforeTime, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        CheckBox todayEnabled = new CheckBox(this);
        todayEnabled.setText(s("Remind me again on the event day", "ជូនដំណឹងម្ដងទៀតនៅថ្ងៃពិធីផ្ទាល់"));
        todayEnabled.setTextColor(Color.WHITE);
        todayEnabled.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        todayEnabled.setChecked(KhmerObservanceReminder.isEventDayEnabled(this));
        LinearLayout.LayoutParams todayParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        todayParams.topMargin = dp(14);
        panel.addView(todayEnabled, todayParams);

        Button todayTime = new Button(this);
        todayTime.setAllCaps(false);
        panel.addView(todayTime, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        TextView soundNote = new TextView(this);
        soundNote.setText(s("Notification sound: silent for now. Pinpeat sound can be added after you provide the short audio file.",
                "សំឡេងជូនដំណឹង៖ បច្ចុប្បន្ននៅស្ងាត់សិន។ យើងអាចបន្ថែមភ្លេងពិណពាទ្យបាន បន្ទាប់ពីអ្នកផ្ញើឯកសារសំឡេងខ្លីមក។"));
        soundNote.setTextColor(Color.LTGRAY);
        soundNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        soundNote.setPadding(0, dp(12), 0, dp(6));
        panel.addView(soundNote);

        Runnable refreshLabels = () -> {
            beforeTime.setText(s("Day-before reminder time: ", "ម៉ោងជូនដំណឹងមុនមួយថ្ងៃ៖ ")
                    + String.format(Locale.US, "%02d:%02d", KhmerObservanceReminder.getDayBeforeHour(this),
                    KhmerObservanceReminder.getDayBeforeMinute(this)));
            todayTime.setText(s("Event-day reminder time: ", "ម៉ោងជូនដំណឹងនៅថ្ងៃពិធី៖ ")
                    + String.format(Locale.US, "%02d:%02d", KhmerObservanceReminder.getEventDayHour(this),
                    KhmerObservanceReminder.getEventDayMinute(this)));
            beforeTime.setEnabled(beforeEnabled.isChecked());
            todayTime.setEnabled(todayEnabled.isChecked());
        };
        beforeEnabled.setOnCheckedChangeListener((button, checked) -> {
            KhmerObservanceReminder.setDayBefore(this, checked,
                    KhmerObservanceReminder.getDayBeforeHour(this), KhmerObservanceReminder.getDayBeforeMinute(this));
            refreshLabels.run();
        });
        todayEnabled.setOnCheckedChangeListener((button, checked) -> {
            KhmerObservanceReminder.setEventDay(this, checked,
                    KhmerObservanceReminder.getEventDayHour(this), KhmerObservanceReminder.getEventDayMinute(this));
            refreshLabels.run();
        });
        beforeTime.setOnClickListener(v -> new TimePickerDialog(this, (picker, hour, minute) -> {
            KhmerObservanceReminder.setDayBefore(this, beforeEnabled.isChecked(), hour, minute);
            refreshLabels.run();
        }, KhmerObservanceReminder.getDayBeforeHour(this), KhmerObservanceReminder.getDayBeforeMinute(this), true).show());
        todayTime.setOnClickListener(v -> new TimePickerDialog(this, (picker, hour, minute) -> {
            KhmerObservanceReminder.setEventDay(this, todayEnabled.isChecked(), hour, minute);
            refreshLabels.run();
        }, KhmerObservanceReminder.getEventDayHour(this), KhmerObservanceReminder.getEventDayMinute(this), true).show());
        refreshLabels.run();

        ScrollView scroll = new ScrollView(this);
        scroll.addView(panel);
        new AlertDialog.Builder(this)
                .setTitle(s("Khmer observance reminder settings", "ការកំណត់ការជូនដំណឹងថ្ងៃបុណ្យខ្មែរ"))
                .setView(scroll).setPositiveButton(s("Close", "បិទ"), null).show();
    }

    private void announceCurrentDate() {
        stopPlayback();
        if (timeAudioPlayer == null) {
            ClockAlarmReceiver.addDiagnostic(this, "ERROR SOURCE=ANNOUNCE_DATE | audio player unavailable");
            return;
        }
        timeAudioPlayer.setDiagnosticContext("ANNOUNCE_DATE");
        ClockAlarmReceiver.addDiagnostic(this, "SOURCE=ANNOUNCE_DATE | START");
        chimeSound = normalizeChimeSoundFile(chimeSound);
        int chimeNum = chimeEnabled ? extractChimeNumber(chimeSound) : 0;

        statusDisplayText.setTextColor(Color.parseColor("#58D6D0"));
        statusDisplayText.setText(s("Speaking date...", "កំពុងប្រាប់ថ្ងៃខែឆ្នាំ..."));
        timeAudioPlayer.speakCurrentDateWithChime(this, chimeNum, dateDisplayMode, () -> {
            ClockAlarmReceiver.addDiagnostic(this, "SOURCE=ANNOUNCE_DATE | COMPLETED");
            runOnUiThread(this::updateStatusText);
        });
    }

    private void stopPlayback() {
        if (timeAudioPlayer != null) {
            timeAudioPlayer.stop();
        }
    }

    private String getCustomAlarmDaysLabel(int daysMask) {
        String[] en = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        String[] km = {"ចន្ទ", "អង្គារ", "ពុធ", "ព្រហស្បតិ៍", "សុក្រ", "សៅរ៍", "អាទិត្យ"};
        int[] dayBits = {1, 2, 3, 4, 5, 6, 0};
        List<String> selected = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            if ((daysMask & (1 << dayBits[i])) != 0) selected.add(isKm() ? km[i] : en[i]);
        }
        if (selected.size() == 7) return s("Every day", "រាល់ថ្ងៃ");
        if (selected.isEmpty()) return s("No days", "មិនបានជ្រើសថ្ងៃ");
        return android.text.TextUtils.join(", ", selected);
    }

    private void renderCustomAlarmsList() {
        if (customAlarmsListContainer == null) return;
        customAlarmsListContainer.removeAllViews();
        if (customAlarms.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(s("No alarm times yet. Add one below.", "មិនទាន់មានម៉ោងរោទ៍ទេ។ សូមចុចបន្ថែមខាងក្រោម។"));
            empty.setTextColor(Color.LTGRAY);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            customAlarmsListContainer.addView(empty);
            return;
        }
        for (int i = 0; i < customAlarms.size(); i++) {
            final int index = i;
            ClockAlarmReceiver.CustomAlarmItem item = customAlarms.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(7), dp(4), dp(7));

            TextView detail = new TextView(this);
            String time = String.format(Locale.US, "%02d:%02d", item.hour, item.minute);
            detail.setText(time + "\n" + getCustomAlarmDaysLabel(item.daysMask));
            detail.setTextColor(Color.WHITE);
            detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            detail.setContentDescription(s("Alarm schedule", "កាលវិភាគម៉ោងរោទ៍") + ", " + time + ", " + getCustomAlarmDaysLabel(item.daysMask));
            detail.setGravity(Gravity.CENTER_VERTICAL);
            detail.setOnClickListener(v -> showCustomAlarmDialog(customAlarms.get(index)));
            row.addView(detail, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button toggle = new Button(this);
            toggle.setAllCaps(false);
            toggle.setText(item.enabled ? s("ON", "បើក") : s("OFF", "បិទ"));
            toggle.setContentDescription(s("Alarm", "ម៉ោងរោទ៍") + " " + time + ", "
                    + (item.enabled ? s("currently on. Turn off", "កំពុងបើក។ ចុចដើម្បីបិទ")
                    : s("currently off. Turn on", "កំពុងបិទ។ ចុចដើម្បីបើក")));
            toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            toggle.setPadding(dp(5), dp(4), dp(5), dp(4));
            toggle.setOnClickListener(v -> {
                ClockAlarmReceiver.CustomAlarmItem current = customAlarms.get(index);
                customAlarms.set(index, new ClockAlarmReceiver.CustomAlarmItem(
                        current.id, current.hour, current.minute, current.daysMask, !current.enabled
                ));
                autoApplyAndSave();
            });
            row.addView(toggle);

            Button delete = new Button(this);
            delete.setAllCaps(false);
            delete.setText(s("Delete", "លុប"));
            delete.setContentDescription(s("Delete alarm", "លុបម៉ោងរោទ៍") + " " + time);
            delete.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            delete.setPadding(dp(5), dp(4), dp(5), dp(4));
            delete.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage(s("Delete this alarm schedule?", "តើអ្នកចង់លុបកាលវិភាគម៉ោងរោទ៍នេះមែនទេ?"))
                    .setNegativeButton(s("Cancel", "បោះបង់"), null)
                    .setPositiveButton(s("Delete", "លុប"), (dialog, which) -> {
                        customAlarms.remove(index);
                        autoApplyAndSave();
                    }).show());
            row.addView(delete);
            customAlarmsListContainer.addView(row);
            View divider = new View(this);
            divider.setBackgroundColor(Color.parseColor("#334155"));
            customAlarmsListContainer.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
            ));
        }
    }

    private void showCustomAlarmDialog(ClockAlarmReceiver.CustomAlarmItem existing) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(8), dp(20), dp(4));

        TextView timeLabel = new TextView(this);
        timeLabel.setText(s("Enter hour (0-23) and minute (0-59)", "បញ្ចូលម៉ោង (0-23) និងនាទី (0-59)"));
        timeLabel.setTextColor(Color.WHITE);
        panel.addView(timeLabel);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText hourInput = new EditText(this);
        hourInput.setSingleLine(true);
        hourInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        hourInput.setHint(s("Hour", "ម៉ោង"));
        hourInput.setText(existing == null ? "7" : String.valueOf(existing.hour));
        hourInput.setContentDescription(s("Hour, 0 to 23", "ម៉ោង ពី 0 ដល់ 23"));
        timeRow.addView(hourInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        EditText minuteInput = new EditText(this);
        minuteInput.setSingleLine(true);
        minuteInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        minuteInput.setHint(s("Minute", "នាទី"));
        minuteInput.setText(existing == null ? "0" : String.valueOf(existing.minute));
        minuteInput.setContentDescription(s("Minute, 0 to 59", "នាទី ពី 0 ដល់ 59"));
        LinearLayout.LayoutParams minuteLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        minuteLp.leftMargin = dp(12);
        timeRow.addView(minuteInput, minuteLp);
        panel.addView(timeRow);

        TextView daysLabel = new TextView(this);
        daysLabel.setText(s("Repeat on these days", "ជ្រើសរើសថ្ងៃដែលត្រូវរោ"));
        daysLabel.setTextColor(Color.WHITE);
        daysLabel.setPadding(0, dp(12), 0, dp(4));
        panel.addView(daysLabel);

        String[] dayNames = isKm()
                ? new String[]{"ចន្ទ", "អង្គារ", "ពុធ", "ព្រហស្បតិ៍", "សុក្រ", "សៅរ៍", "អាទិត្យ"}
                : new String[]{"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        int[] dayBits = {1, 2, 3, 4, 5, 6, 0};
        CheckBox[] dayChecks = new CheckBox[7];
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout dayRow = new LinearLayout(this);
            dayRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 4; col++) {
                int day = rowIndex * 4 + col;
                if (day >= 7) break;
                CheckBox check = new CheckBox(this);
                dayChecks[day] = check;
                check.setText(dayNames[day]);
                check.setTextColor(Color.WHITE);
                check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                check.setChecked(existing == null ? true : (existing.daysMask & (1 << dayBits[day])) != 0);
                dayRow.addView(check, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            panel.addView(dayRow);
        }

        CheckBox enabledCheck = new CheckBox(this);
        enabledCheck.setText(s("Enable this alarm", "បើកម៉ោងរោទ៍នេះ"));
        enabledCheck.setContentDescription(s("Enable or disable this alarm", "បើក ឬបិទម៉ោងរោទ៍នេះ"));
        enabledCheck.setTextColor(Color.WHITE);
        enabledCheck.setChecked(existing == null || existing.enabled);
        panel.addView(enabledCheck);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? s("Add alarm schedule", "បន្ថែមកាលវិភាគម៉ោងរោទ៍")
                        : s("Edit alarm schedule", "កែសម្រួលកាលវិភាគម៉ោងរោទ៍"))
                .setView(panel)
                .setNegativeButton(s("Cancel", "បោះបង់"), null)
                .setPositiveButton(s("Save", "រក្សាទុក"), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int hour;
            int minute;
            try {
                hour = Integer.parseInt(hourInput.getText().toString().trim());
                minute = Integer.parseInt(minuteInput.getText().toString().trim());
            } catch (Throwable ex) {
                Toast.makeText(this, s("Enter a valid hour and minute.", "សូមបញ្ចូលម៉ោង និងនាទីឱ្យត្រឹមត្រូវ។"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
                Toast.makeText(this, s("Hour must be 0-23 and minute 0-59.", "ម៉ោងត្រូវនៅចន្លោះ 0-23 និងនាទី 0-59។"), Toast.LENGTH_SHORT).show();
                return;
            }
            int daysMask = 0;
            for (int day = 0; day < 7; day++) {
                if (dayChecks[day].isChecked()) daysMask |= (1 << dayBits[day]);
            }
            if (daysMask == 0) {
                Toast.makeText(this, s("Select at least one day.", "សូមជ្រើសរើសយ៉ាងហោចណាស់មួយថ្ងៃ។"), Toast.LENGTH_SHORT).show();
                return;
            }
            String id = existing == null ? UUID.randomUUID().toString() : existing.id;
            ClockAlarmReceiver.CustomAlarmItem saved = new ClockAlarmReceiver.CustomAlarmItem(
                    id, hour, minute, daysMask, enabledCheck.isChecked()
            );
            if (existing == null) customAlarms.add(saved);
            else {
                for (int i = 0; i < customAlarms.size(); i++) {
                    if (existing.id.equals(customAlarms.get(i).id)) {
                        customAlarms.set(i, saved);
                        break;
                    }
                }
            }
            dialog.dismiss();
            autoApplyAndSave();
            if (saved.enabled && !PermissionHelper.canScheduleExactAlarms(this)) {
                showPermissionHelperDialog();
            }
        }));
        dialog.show();
    }

    private void schedulePeriodicAlarm() {
        try {
            if (intervalMinutes > 0) {
                ClockAlarmReceiver.scheduleNextAlarm(this, intervalMinutes);
            } else {
                ClockAlarmReceiver.cancelAlarm(this);
            }
        } catch (Throwable ignored) {
        }
    }

    private void scheduleCustomAlarm() {
        try {
            ClockAlarmReceiver.scheduleAllCustomAlarms(this);
        } catch (Throwable ignored) {
        }
    }

    private void scheduleDateAnnouncementAlarm() {
        try {
            if (dateScheduleEnabled && dateScheduleDaysMask != 0 && ("manual".equals(dateScheduleMode) ? !getManualDateTimes().isEmpty() : dateScheduleTimesPerDay > 0)) {
                ClockAlarmReceiver.scheduleNextDateAnnouncement(this, dateScheduleHour, dateScheduleMinute, dateScheduleTimesPerDay, dateScheduleDaysMask, "manual".equals(dateScheduleMode) ? dateScheduleManualTimes : "");
            } else {
                ClockAlarmReceiver.cancelDateAnnouncement(this);
            }
        } catch (Throwable ignored) {
        }
    }

    private void scheduleCustomRemindersAlarm() {
        try {
            ClockAlarmReceiver.scheduleNextCustomTtsReminder(this);
        } catch (Throwable ignored) {
        }
    }
}
