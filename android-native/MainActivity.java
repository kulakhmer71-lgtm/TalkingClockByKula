package com.app.talkingclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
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
    private TextView lblTtsEnginePicker;
    private Button btnTtsEnginePicker;
    private TextView lblTtsLanguage;
    private Button btnTtsLanguage;
    private Button btnOpenTtsSettings;

    private LinearLayout customRemindersBox;
    private TextView lblCustomReminders;
    private LinearLayout customRemindersListContainer;
    private Button btnAddCustomReminder;

    private LinearLayout batteryRemindersBox;
    private TextView lblBatteryReminders;
    private LinearLayout batteryRemindersListContainer;
    private Button btnAddBatteryReminder;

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
        applyTextViewTypeface(lblTtsEnginePicker, true);
        applyTextViewTypeface(btnTtsEnginePicker, true);
        applyTextViewTypeface(lblTtsLanguage, true);
        applyTextViewTypeface(btnTtsLanguage, true);
        applyTextViewTypeface(btnOpenTtsSettings, true);
        applyTextViewTypeface(lblCustomReminders, true);
        applyTextViewTypeface(btnAddCustomReminder, true);
        applyTextViewTypeface(lblBatteryReminders, true);
        applyTextViewTypeface(btnAddBatteryReminder, true);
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
            if (hasEnabledBatteryReminderItems()) {
                ClockAlarmReceiver.registerBatteryMonitorIfNeeded(this);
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
        if (!TimeAudioPlayer.ENGINE_PHONE_TTS.equals(voiceEngine)) {
            return false;
        }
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
            boolean hasBat = hasEnabledBatteryReminderItems();
            if (hasBat) {
                ClockAlarmReceiver.registerBatteryMonitorIfNeeded(this);
            } else {
                ClockAlarmReceiver.unregisterBatteryMonitor();
            }

            if (intervalMinutes > 0
                    || alarmEnabled
                    || dateScheduleTimesPerDay > 0
                    || hasEnabledCustomReminderItems()
                    || hasBat) {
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
        applyLanguageAndValues();
        mainScreen.clearAnimation();
        settingsScreen.clearAnimation();
        mainScreen.setVisibility(View.GONE);
        settingsScreen.setVisibility(View.VISIBLE);
        settingsScreen.scrollTo(0, 0);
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

    private void openSystemTtsSettings() {
        Intent[] candidates = new Intent[]{
                new Intent("com.android.settings.TTS_SETTINGS"),
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        };
        for (Intent intent : candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            } catch (Throwable ignored) {
            }
        }
        Toast.makeText(
                this,
                s("Unable to open TTS Settings", "មិនអាចបើកការកំណត់ TTS បានទេ"),
                Toast.LENGTH_SHORT
        ).show();
    }

    private void showInstalledTtsEnginePickerDialog() {
        List<TimeAudioPlayer.TtsEngineOption> options = TimeAudioPlayer.getInstalledTtsEngines(this, isKm());
        String[] labels = new String[options.size()];
        int currentIdx = 0;
        for (int i = 0; i < options.size(); i++) {
            TimeAudioPlayer.TtsEngineOption opt = options.get(i);
            labels[i] = opt.packageName.isEmpty()
                    ? opt.label
                    : (opt.label + " (" + opt.packageName + ")");
            if (ttsEnginePackage != null && ttsEnginePackage.equals(opt.packageName)) {
                currentIdx = i;
            }
        }

        showDialogList(
                s("Select TTS Engine", "ជ្រើសរើសម៉ាស៊ីន TTS"),
                labels,
                currentIdx,
                idx -> {
                    if (idx >= 0 && idx < options.size()) {
                        ttsEnginePackage = options.get(idx).packageName;
                        autoApplyAndSave();
                        String chosenName = options.get(idx).label;
                        Toast.makeText(
                                this,
                                s("Selected TTS: ", "បានជ្រើសរើស TTS: ") + chosenName,
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
        );
    }

    private String getSelectedTtsEngineDisplayLabel() {
        if (ttsEnginePackage == null || ttsEnginePackage.trim().isEmpty()) {
            return s("System Default TTS", "លំនាំដើមរបស់ទូរសព្ទ (Default TTS)");
        }
        List<TimeAudioPlayer.TtsEngineOption> options = TimeAudioPlayer.getInstalledTtsEngines(this, isKm());
        for (TimeAudioPlayer.TtsEngineOption opt : options) {
            if (ttsEnginePackage.equals(opt.packageName)) {
                return opt.label;
            }
        }
        return ttsEnginePackage;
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
            updateStatusText();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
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

    private void loadPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String sysLang = Locale.getDefault().getLanguage();
        String defaultLang = (sysLang != null && sysLang.toLowerCase(Locale.US).startsWith("km")) ? "km" : "en";

        language = prefs.getString("language", defaultLang);
        if (!"km".equals(language) && !"en".equals(language)) {
            language = "en";
        }
        timeFormat = prefs.getString("timeFormat", "12h");
        if (!"24h".equals(timeFormat) && !"12h".equals(timeFormat)) {
            timeFormat = "12h";
        }
        speechStyle = prefs.getString("speechStyle", TimeAudioPlayer.STYLE_THE_TIME_IS);
        if (!TimeAudioPlayer.STYLE_THE_TIME_IS.equals(speechStyle) && !TimeAudioPlayer.STYLE_IT_IS.equals(speechStyle)) {
            speechStyle = TimeAudioPlayer.STYLE_THE_TIME_IS;
        }

        intervalMinutes = prefs.getInt("intervalMinutes", 60);
        voiceEngine = TimeAudioPlayer.normalizeVoiceEngine(
                prefs.getString(TimeAudioPlayer.KEY_VOICE_ENGINE, TimeAudioPlayer.ENGINE_TIME_VOICE)
        );
        String savedPkg = prefs.getString(TimeAudioPlayer.KEY_TTS_ENGINE_PACKAGE, "");
        ttsEnginePackage = (savedPkg != null) ? savedPkg.trim() : "";
        ttsLanguage = TimeAudioPlayer.normalizeTtsLanguage(
                prefs.getString(TimeAudioPlayer.KEY_TTS_LANGUAGE, TimeAudioPlayer.TTS_LANG_AUTO)
        );
        dateDisplayMode = TimeAudioPlayer.resolveDateDisplayMode(prefs);
        dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);

        volumeStream = TimeAudioPlayer.normalizeVolumeStream(
                prefs.getString(TimeAudioPlayer.KEY_VOLUME_STREAM, TimeAudioPlayer.VOLUME_MEDIA)
        );
        vibrateEnabled = prefs.getBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, true);
        combineTimeDate = prefs.getBoolean(TimeAudioPlayer.KEY_COMBINE_TIME_DATE, false);
        dateScheduleHour = Math.max(0, Math.min(23, prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_HOUR, 8)));
        dateScheduleMinute = Math.max(0, Math.min(55, (prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MINUTE, 0) / 5) * 5));
        dateScheduleTimesPerDay = Math.max(0, Math.min(4, prefs.getInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_TIMES_PER_DAY, 0)));
        activeWindowEnabled = prefs.getBoolean("activeWindowEnabled", false);
        startHour = Math.max(0, Math.min(23, prefs.getInt("startHour", 5)));
        endHour = Math.max(0, Math.min(23, prefs.getInt("endHour", 23)));
        chimeEnabled = prefs.getBoolean("chimeEnabled", true);
        chimeSound = normalizeChimeSoundFile(prefs.getString("chimeSound", "chime1.mp3"));
        alarmSound = prefs.getString("alarmSound", TimeAudioPlayer.ALARM_ROOSTER);
        if (!TimeAudioPlayer.ALARM_ROOSTER.equals(alarmSound) && !TimeAudioPlayer.ALARM_BEEP.equals(alarmSound)) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }
        alarmTime = prefs.getString("alarmTime", "07:00");
        alarmEnabled = prefs.getBoolean("alarmEnabled", false);

        customReminders = ClockAlarmReceiver.loadCustomReminders(prefs);
        batteryReminders = ClockAlarmReceiver.loadBatteryReminders(prefs);
    }

    private void savePreferences() {
        chimeSound = normalizeChimeSoundFile(chimeSound);
        volumeStream = TimeAudioPlayer.normalizeVolumeStream(volumeStream);
        voiceEngine = TimeAudioPlayer.normalizeVoiceEngine(voiceEngine);
        ttsLanguage = TimeAudioPlayer.normalizeTtsLanguage(ttsLanguage);
        dateFullMode = (dateDisplayMode == TimeAudioPlayer.DATE_MODE_FULL);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        ed.putString("language", language);
        ed.putString("timeFormat", timeFormat);
        ed.putString("speechStyle", speechStyle);
        ed.putInt("intervalMinutes", intervalMinutes);
        ed.putString("voiceProfile", voiceProfile);
        ed.putString(TimeAudioPlayer.KEY_VOICE_ENGINE, voiceEngine);
        ed.putString(TimeAudioPlayer.KEY_TTS_ENGINE_PACKAGE, ttsEnginePackage != null ? ttsEnginePackage : "");
        ed.putString(TimeAudioPlayer.KEY_TTS_LANGUAGE, ttsLanguage);
        ed.putInt(TimeAudioPlayer.KEY_DATE_DISPLAY_MODE, dateDisplayMode);
        ed.putString(TimeAudioPlayer.KEY_VOLUME_STREAM, volumeStream);
        ed.putBoolean(TimeAudioPlayer.KEY_VIBRATE_ENABLED, vibrateEnabled);
        ed.putBoolean(TimeAudioPlayer.KEY_DATE_FULL_MODE, dateFullMode);
        ed.putBoolean(TimeAudioPlayer.KEY_COMBINE_TIME_DATE, combineTimeDate);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_HOUR, dateScheduleHour);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_MINUTE, dateScheduleMinute);
        ed.putInt(ClockAlarmReceiver.KEY_DATE_SCHEDULE_TIMES_PER_DAY, dateScheduleTimesPerDay);
        ed.putBoolean("activeWindowEnabled", activeWindowEnabled);
        ed.putInt("startHour", startHour);
        ed.putInt("endHour", endHour);
        ed.putBoolean("chimeEnabled", chimeEnabled);
        ed.putString("chimeSound", chimeSound);
        ed.putString("alarmSound", alarmSound);
        ed.putString("alarmTime", alarmTime);
        ed.putBoolean("alarmEnabled", alarmEnabled);
        ed.apply();

        ClockAlarmReceiver.saveCustomReminders(prefs, customReminders);
        ClockAlarmReceiver.saveBatteryReminders(prefs, batteryReminders);
    }

    private void autoApplyAndSave() {
        savePreferences();
        applyLanguageAndValues();
        updateClockUI();
        bgExecutor.execute(this::syncBackgroundServicesAndAlarms);
    }

    private void buildNativeUI() {
        int bgDark = Color.parseColor("#070C16");
        int cardBg = Color.parseColor("#101A2E");
        int borderCol = Color.parseColor("#243759");
        int goldCol = Color.parseColor("#FACC15");
        int cyanCol = Color.parseColor("#7DD3FC");
        int btnBg = Color.parseColor("#172642");

        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(bgDark);

        mainScreen = new LinearLayout(this);
        mainScreen.setOrientation(LinearLayout.VERTICAL);
        mainScreen.setPadding(dp(16), dp(16), dp(16), dp(20));
        mainScreen.setGravity(Gravity.FILL_HORIZONTAL);
        mainScreen.setVisibility(View.VISIBLE);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(14), dp(12), dp(14), dp(12));
        topBar.setBackground(makeCardBg(cardBg, borderCol, 16));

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
        openSettingsBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#385485"), 12));
        LinearLayout.LayoutParams openSetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        openSetLp.leftMargin = dp(8);
        topBar.addView(openSettingsBtn, openSetLp);

        mainScreen.addView(topBar);

        LinearLayout clockCard = new LinearLayout(this);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setGravity(Gravity.CENTER);
        clockCard.setPadding(dp(16), dp(22), dp(16), dp(22));
        clockCard.setBackground(makeCardBg(cardBg, borderCol, 22));
        LinearLayout.LayoutParams clockCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clockCardLp.topMargin = dp(14);
        clockCardLp.bottomMargin = dp(14);

        timeDisplayText = new TextView(this);
        timeDisplayText.setText
