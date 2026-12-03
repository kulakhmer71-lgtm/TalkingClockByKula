package com.app.talkingclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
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
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.BridgeActivity;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends BridgeActivity {

    private static final String PREFS_NAME = "TalkingClockPrefs";

    private static final class PermissionHelper {
        private static final int REQ_RUNTIME_PERMISSIONS = 1001;
        private static boolean permissionPromptShownThisSession = false;

        private static void requestAllNeededPermissions(Activity activity) {
            if (activity == null || permissionPromptShownThisSession) {
                return;
            }
            permissionPromptShownThisSession = true;

            if (requestRuntimePermissions(activity)) {
                return;
            }
            if (!requestExactAlarmPermissionIfNeeded(activity)) {
                requestIgnoreBatteryOptimizationIfNeeded(activity);
            }
        }

        private static boolean requestRuntimePermissions(Activity activity) {
            if (activity == null) {
                return false;
            }
            List<String> needed = new ArrayList<>();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    needed.add(Manifest.permission.POST_NOTIFICATIONS);
                }
            }

            if (!needed.isEmpty()) {
                ActivityCompat.requestPermissions(
                        activity,
                        needed.toArray(new String[0]),
                        REQ_RUNTIME_PERMISSIONS
                );
                return true;
            }
            return false;
        }

        private static boolean canScheduleExactAlarms(Context context) {
            if (context == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                return alarmManager != null && alarmManager.canScheduleExactAlarms();
            }
            return true;
        }

        private static boolean requestExactAlarmPermissionIfNeeded(Context context) {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return false;
            }
            if (!canScheduleExactAlarms(context)) {
                try {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    intent.setData(Uri.parse("package:" + context.getPackageName()));
                    if (!(context instanceof Activity)) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    }
                    context.startActivity(intent);
                    return true;
                } catch (Throwable ignored) {
                }
            }
            return false;
        }

        private static boolean isIgnoringBatteryOptimizations(Context context) {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                return true;
            }
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isIgnoringBatteryOptimizations(context.getPackageName());
        }

        private static boolean requestIgnoreBatteryOptimizationIfNeeded(Context context) {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                return false;
            }
            if (!isIgnoringBatteryOptimizations(context)) {
                try {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    intent.setData(Uri.parse("package:" + context.getPackageName()));
                    if (!(context instanceof Activity)) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    }
                    context.startActivity(intent);
                    return true;
                } catch (Throwable ignored) {
                }
            }
            return false;
        }
    }

    private FrameLayout rootContainer;
    private LinearLayout mainScreen;
    private ScrollView settingsScreen;

    private TextView appTitleText;
    private Button openSettingsBtn;
    private TextView timeDisplayText;
    private TextView ampmDisplayText;
    private TextView statusDisplayText;
    private Button speakNowBtn;

    private TextView settingsTitleText;
    private Button backBtn;

    private TextView lblLanguage;
    private Button btnLanguage;

    private TextView lblFormat;
    private Button btnFormat;

    private TextView lblSpeechStyle;
    private Button btnSpeechStyle;

    private TextView lblVolume;
    private Button btnVolume;

    private TextView lblInterval;
    private Button btnInterval;

    private TextView lblVoice;
    private Button btnVoice;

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

    private TextView aboutTitleText;
    private TextView aboutCreatorText;
    private TextView aboutOriginText;
    private TextView aboutYearText;
    private TextView aboutRightsText;
    private TextView aboutDescText;

    private String language = "en";
    private String timeFormat = "12h";
    private String speechStyle = TimeAudioPlayer.STYLE_THE_TIME_IS;
    private int appVolumePercent = 50;
    private int intervalMinutes = 60;
    private final String voiceProfile = "rose";
    private boolean activeWindowEnabled = false;
    private int startHour = 5;
    private int endHour = 23;
    private boolean chimeEnabled = true;
    private String chimeSound = "chime1.mp3";
    private String alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
    private String alarmTime = "07:00";
    private boolean alarmEnabled = false;

    private boolean isExitingApp = false;
    private boolean isTransitioningSettings = false;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private TimeAudioPlayer timeAudioPlayer;

    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            updateClockUI();
            clockHandler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        try {
            loadPreferences();
            buildNativeUI();
            applyLanguageAndValues();
            updateClockUI();
        } catch (Throwable ignored) {
        }

        super.onCreate(savedInstanceState);

        try {
            if (rootContainer != null && rootContainer.getParent() == null) {
                setContentView(rootContainer);
            }
            if (timeAudioPlayer == null) {
                timeAudioPlayer = new TimeAudioPlayer(this);
            }
            timeAudioPlayer.setDiagnosticListener((msg, isError) -> {
                if (statusDisplayText != null) {
                    statusDisplayText.setText(msg);
                    statusDisplayText.setTextColor(
                            isError ? Color.parseColor("#F87171") : Color.parseColor("#7DD3FC")
                    );
                }
                if (isError) {
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                }
            });
            timeAudioPlayer.setVolumePercent(appVolumePercent);

            clockHandler.postDelayed(() -> {
                schedulePeriodicAlarm();
                scheduleCustomAlarm();
                PermissionHelper.requestAllNeededPermissions(MainActivity.this);
            }, 650L);
        } catch (Throwable t) {
            Toast.makeText(this, "Init error: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        try {
            isExitingApp = false;
            if (rootContainer != null) {
                rootContainer.animate().cancel();
                rootContainer.setAlpha(1f);
                rootContainer.setScaleX(1f);
                rootContainer.setScaleY(1f);
                rootContainer.setTranslationY(0f);
                rootContainer.setTranslationX(0f);
            }
            clockHandler.removeCallbacks(clockRunnable);
            clockHandler.post(clockRunnable);
            updateStatusText();
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        try {
            clockHandler.removeCallbacks(clockRunnable);
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
        } catch (Throwable ignored) {
        }
    }

    private void openSettingsWithAnimation() {
        if (isTransitioningSettings || settingsScreen == null || mainScreen == null) {
            return;
        }
        isTransitioningSettings = true;
        applyLanguageAndValues();

        settingsScreen.setAlpha(0f);
        settingsScreen.setTranslationX(dp(28));
        settingsScreen.setVisibility(View.VISIBLE);
        settingsScreen.scrollTo(0, 0);

        mainScreen.animate()
                .alpha(0f)
                .translationX(-dp(20))
                .setDuration(150)
                .withEndAction(() -> {
                    mainScreen.setVisibility(View.GONE);
                    mainScreen.setAlpha(1f);
                    mainScreen.setTranslationX(0f);
                })
                .start();

        settingsScreen.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(180)
                .withEndAction(() -> isTransitioningSettings = false)
                .start();
    }

    private void closeSettingsWithAnimation() {
        if (isTransitioningSettings || settingsScreen == null || mainScreen == null) {
            return;
        }
        isTransitioningSettings = true;
        autoApplyAndSave();

        mainScreen.setAlpha(0f);
        mainScreen.setTranslationX(-dp(20));
        mainScreen.setVisibility(View.VISIBLE);

        settingsScreen.animate()
                .alpha(0f)
                .translationX(dp(28))
                .setDuration(150)
                .withEndAction(() -> {
                    settingsScreen.setVisibility(View.GONE);
                    settingsScreen.setAlpha(1f);
                    settingsScreen.setTranslationX(0f);
                })
                .start();

        mainScreen.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(180)
                .withEndAction(() -> isTransitioningSettings = false)
                .start();
    }

    private void exitAppWithAnimation() {
        if (isExitingApp) {
            return;
        }
        isExitingApp = true;
        stopPlayback();
        schedulePeriodicAlarm();
        scheduleCustomAlarm();

        View target = (rootContainer != null) ? rootContainer : getWindow().getDecorView();
        target.animate()
                .alpha(0f)
                .scaleX(0.94f)
                .scaleY(0.94f)
                .translationY(dp(16))
                .setDuration(170)
                .withEndAction(() -> {
                    try {
                        moveTaskToBack(true);
                    } catch (Throwable ignored) {
                    }
                    try {
                        finish();
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    } catch (Throwable ignored) {
                    }
                })
                .start();
    }

    @Override
    public void onBackPressed() {
        if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
            closeSettingsWithAnimation();
            return;
        }
        exitAppWithAnimation();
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
            if (!PermissionHelper.requestExactAlarmPermissionIfNeeded(this)) {
                PermissionHelper.requestIgnoreBatteryOptimizationIfNeeded(this);
            }
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        updateStatusText();
        schedulePeriodicAlarm();
        scheduleCustomAlarm();
    }

    @Override
    public void onDestroy() {
        stopPlayback();
        clockHandler.removeCallbacksAndMessages(null);
        if (timeAudioPlayer != null) {
            timeAudioPlayer.release();
        }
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
        appVolumePercent = prefs.getInt("appVolumePercent", 50);
        if (appVolumePercent < 5 || appVolumePercent > 100) {
            appVolumePercent = 50;
        }

        intervalMinutes = prefs.getInt("intervalMinutes", 60);
        activeWindowEnabled = prefs.getBoolean("activeWindowEnabled", false);
        startHour = Math.max(0, Math.min(23, prefs.getInt("startHour", 5)));
        endHour = Math.max(0, Math.min(23, prefs.getInt("endHour", 23)));
        chimeEnabled = prefs.getBoolean("chimeEnabled", true);
        chimeSound = prefs.getString("chimeSound", "chime1.mp3");
        alarmSound = prefs.getString("alarmSound", TimeAudioPlayer.ALARM_ROOSTER);
        if (!TimeAudioPlayer.ALARM_ROOSTER.equals(alarmSound) && !TimeAudioPlayer.ALARM_BEEP.equals(alarmSound)) {
            alarmSound = TimeAudioPlayer.ALARM_ROOSTER;
        }
        alarmTime = prefs.getString("alarmTime", "07:00");
        alarmEnabled = prefs.getBoolean("alarmEnabled", false);
    }

    private void savePreferences() {
        SharedPreferences.Editor ed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
        ed.putString("language", language);
        ed.putString("timeFormat", timeFormat);
        ed.putString("speechStyle", speechStyle);
        ed.putInt("appVolumePercent", appVolumePercent);
        ed.putInt("intervalMinutes", intervalMinutes);
        ed.putString("voiceProfile", voiceProfile);
        ed.putBoolean("activeWindowEnabled", activeWindowEnabled);
        ed.putInt("startHour", startHour);
        ed.putInt("endHour", endHour);
        ed.putBoolean("chimeEnabled", chimeEnabled);
        ed.putString("chimeSound", chimeSound);
        ed.putString("alarmSound", alarmSound);
        ed.putString("alarmTime", alarmTime);
        ed.putBoolean("alarmEnabled", alarmEnabled);
        ed.apply();
    }

    private void autoApplyAndSave() {
        savePreferences();
        if (timeAudioPlayer != null) {
            timeAudioPlayer.setVolumePercent(appVolumePercent);
        }
        applyLanguageAndValues();
        updateClockUI();
        schedulePeriodicAlarm();
        scheduleCustomAlarm();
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
        mainScreen.setPadding(dp(18), dp(20), dp(18), dp(24));
        mainScreen.setGravity(Gravity.FILL_HORIZONTAL);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(12), dp(16), dp(12));
        topBar.setBackground(makeCardBg(cardBg, borderCol, 16));

        appTitleText = new TextView(this);
        appTitleText.setText("Talking Clock by Kula");
        appTitleText.setTextColor(Color.WHITE);
        appTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        appTitleText.setTypeface(null, Typeface.BOLD);
        topBar.addView(appTitleText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        openSettingsBtn = new Button(this);
        openSettingsBtn.setAllCaps(false);
        openSettingsBtn.setTextColor(goldCol);
        openSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        openSettingsBtn.setTypeface(null, Typeface.BOLD);
        openSettingsBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        openSettingsBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#385485"), 12));
        topBar.addView(openSettingsBtn);

        mainScreen.addView(topBar);

        LinearLayout centerWrap = new LinearLayout(this);
        centerWrap.setOrientation(LinearLayout.VERTICAL);
        centerWrap.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams centerWrapParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        );
        centerWrapParams.topMargin = dp(18);
        centerWrapParams.bottomMargin = dp(18);

        LinearLayout clockCard = new LinearLayout(this);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setGravity(Gravity.CENTER);
        clockCard.setPadding(dp(18), dp(36), dp(18), dp(36));
        clockCard.setBackground(makeCardBg(cardBg, borderCol, 24));

        timeDisplayText = new TextView(this);
        timeDisplayText.setText("--:--:--");
        timeDisplayText.setTextColor(Color.WHITE);
        timeDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 52);
        timeDisplayText.setTypeface(Typeface.DEFAULT_BOLD);
        timeDisplayText.setGravity(Gravity.CENTER);
        clockCard.addView(timeDisplayText);

        ampmDisplayText = new TextView(this);
        ampmDisplayText.setText("AM");
        ampmDisplayText.setTextColor(goldCol);
        ampmDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        ampmDisplayText.setTypeface(null, Typeface.BOLD);
        ampmDisplayText.setPadding(dp(16), dp(5), dp(16), dp(5));
        ampmDisplayText.setBackground(makeCardBg(Color.parseColor("#262212"), Color.parseColor("#665618"), 20));
        LinearLayout.LayoutParams ampmParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ampmParams.topMargin = dp(12);
        clockCard.addView(ampmDisplayText, ampmParams);

        statusDisplayText = new TextView(this);
        statusDisplayText.setText("Ready");
        statusDisplayText.setTextColor(cyanCol);
        statusDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusDisplayText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusParams.topMargin = dp(14);
        clockCard.addView(statusDisplayText, statusParams);

        centerWrap.addView(clockCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        mainScreen.addView(centerWrap, centerWrapParams);

        speakNowBtn = new Button(this);
        speakNowBtn.setAllCaps(false);
        speakNowBtn.setTextColor(bgDark);
        speakNowBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        speakNowBtn.setTypeface(null, Typeface.BOLD);
        speakNowBtn.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 24));
        mainScreen.addView(speakNowBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(156)
        ));

        rootContainer.addView(mainScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        settingsScreen = new ScrollView(this);
        settingsScreen.setBackgroundColor(bgDark);
        settingsScreen.setVisibility(View.GONE);

        LinearLayout settingsBody = new LinearLayout(this);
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
        settingsHeader.addView(settingsTitleText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));

        backBtn = new Button(this);
        backBtn.setAllCaps(false);
        backBtn.setTextColor(goldCol);
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        backBtn.setTypeface(null, Typeface.BOLD);
        backBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        backBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#385485"), 12));
        settingsHeader.addView(backBtn);

        settingsBody.addView(settingsHeader);

        SelectorField fLang = addSettingBox(settingsBody);
        lblLanguage = fLang.label;
        btnLanguage = fLang.button;

        SelectorField fFmt = addSettingBox(settingsBody);
        lblFormat = fFmt.label;
        btnFormat = fFmt.button;

        SelectorField fStyle = addSettingBox(settingsBody);
        lblSpeechStyle = fStyle.label;
        btnSpeechStyle = fStyle.button;

        SelectorField fVol = addSettingBox(settingsBody);
        lblVolume = fVol.label;
        btnVolume = fVol.button;

        SelectorField fInt = addSettingBox(settingsBody);
        lblInterval = fInt.label;
        btnInterval = fInt.button;

        SelectorField fVoice = addSettingBox(settingsBody);
        lblVoice = fVoice.label;
        btnVoice = fVoice.button;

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

        settingsBody.addView(customHoursBox, pairParams);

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
        testChimeBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#35507D"), 12));
        LinearLayout.LayoutParams testChimeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)
        );
        testChimeParams.topMargin = dp(10);
        chimeGroupCard.addView(testChimeBtn, testChimeParams);

        LinearLayout alarmGroupCard = createGroupBox(settingsBody);
        SelectorField fAlarmSound = addSettingBox(alarmGroupCard);
        lblAlarmSound = fAlarmSound.label;
        btnAlarmSound = fAlarmSound.button;

        SelectorField fAlarmTime = addSettingBox(alarmGroupCard);
        lblAlarmTime = fAlarmTime.label;
        btnAlarmTime = fAlarmTime.button;

        SelectorField fAlarmStatus = addSettingBox(alarmGroupCard);
        lblAlarmStatus = fAlarmStatus.label;
        btnAlarmStatus = fAlarmStatus.button;

        testBeatBtn = new Button(this);
        testBeatBtn.setAllCaps(false);
        testBeatBtn.setTextColor(Color.WHITE);
        testBeatBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        testBeatBtn.setTypeface(null, Typeface.BOLD);
        testBeatBtn.setBackground(makeCardBg(btnBg, Color.parseColor("#35507D"), 12));
        LinearLayout.LayoutParams testBeatParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)
        );
        testBeatParams.topMargin = dp(10);
        alarmGroupCard.addView(testBeatBtn, testBeatParams);

        LinearLayout aboutCard = createGroupBox(settingsBody);
        aboutCard.setPadding(dp(16), dp(14), dp(16), dp(16));

        aboutTitleText = new TextView(this);
        aboutTitleText.setTextColor(goldCol);
        aboutTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        aboutTitleText.setTypeface(null, Typeface.BOLD);
        aboutTitleText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        aboutCard.addView(aboutTitleText);

        aboutCreatorText = new TextView(this);
        aboutCreatorText.setTextColor(Color.WHITE);
        aboutCreatorText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aboutCreatorText.setTypeface(null, Typeface.BOLD);
        aboutCreatorText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams creatorLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        creatorLp.topMargin = dp(8);
        aboutCard.addView(aboutCreatorText, creatorLp);

        aboutOriginText = new TextView(this);
        aboutOriginText.setTextColor(cyanCol);
        aboutOriginText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aboutOriginText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams originLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        originLp.topMargin = dp(4);
        aboutCard.addView(aboutOriginText, originLp);

        aboutYearText = new TextView(this);
        aboutYearText.setTextColor(Color.parseColor("#E2E8F0"));
        aboutYearText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aboutYearText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams yearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        yearLp.topMargin = dp(4);
        aboutCard.addView(aboutYearText, yearLp);

        aboutRightsText = new TextView(this);
        aboutRightsText.setTextColor(goldCol);
        aboutRightsText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        aboutRightsText.setTypeface(null, Typeface.BOLD);
        aboutRightsText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams rightsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rightsLp.topMargin = dp(4);
        aboutCard.addView(aboutRightsText, rightsLp);

        aboutDescText = new TextView(this);
        aboutDescText.setTextColor(Color.parseColor("#CBD5E1"));
        aboutDescText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aboutDescText.setLineSpacing(dp(4), 1.15f);
        aboutDescText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        descLp.topMargin = dp(8);
        aboutCard.addView(aboutDescText, descLp);

        settingsScreen.addView(settingsBody);

        rootContainer.addView(settingsScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        bindListeners();
    }

    private LinearLayout createGroupBox(LinearLayout parent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(12));
        box.setBackground(makeCardBg(Color.parseColor("#0D1626"), Color.parseColor("#243759"), 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(10);
        parent.addView(box, lp);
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
        box.setBackground(makeCardBg(Color.parseColor("#101A2E"), Color.parseColor("#243759"), 16));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        boxLp.topMargin = dp(8);

        TextView tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#CBD5E1"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        tvLp.bottomMargin = dp(6);
        box.addView(tv, tvLp);

        Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTypeface(null, Typeface.BOLD);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setBackground(makeCardBg(Color.parseColor("#172642"), Color.parseColor("#35507D"), 12));
        b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)
        );
        box.addView(b, bLp);

        parent.addView(box, boxLp);
        return new SelectorField(tv, b);
    }

    private void setDropDownAccessibility(Button btn, String valueText, boolean isKm) {
        String suffix = isKm ? "បញ្ជីជម្រើស" : "drop down list";
        btn.setText(valueText + "  v");
        btn.setContentDescription(valueText + ", " + suffix);
    }

    private interface ChoiceCallback {
        void onSelected(int index);
    }

    private void showDialogList(String title, String[] labels, int currentIndex, final ChoiceCallback cb) {
        boolean isKm = "km".equals(language);
        int safeIdx = Math.max(0, Math.min(labels.length - 1, currentIndex));
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(title);
        builder.setSingleChoiceItems(labels, safeIdx, (dialog, which) -> {
            cb.onSelected(which);
            dialog.dismiss();
        });
        builder.setNegativeButton(isKm ? "បិទ" : "Close", null);
        builder.show();
    }

    private String formatHourOption(int h, boolean isKm) {
        int h12 = (h % 12 == 0) ? 12 : (h % 12);
        String suf = (h >= 12) ? "PM" : "AM";
        return String.format(Locale.US, "%02d:00 (%02d:00 %s)", h, h12, suf);
    }

    private String getIntervalLabel(int mins, boolean isKm) {
        if (mins == 0) return isKm ? "បិទ (OFF)" : "OFF";
        return isKm ? (mins + " នាទី") : (mins + " min");
    }

    private String getChimeLabel(String file, boolean isKm) {
        if ("chime2.mp3".equals(file)) return isKm ? "ជួងទី ២" : "Chime 2";
        if ("chime3.mp3".equals(file)) return isKm ? "ជួងទី ៣" : "Chime 3";
        return isKm ? "ជួងទី ១" : "Chime 1";
    }

    private String getSpeechStyleLabel(String style, boolean isKm) {
        if (TimeAudioPlayer.STYLE_IT_IS.equals(style)) {
            return isKm ? "វាជាម៉ោង (It is)" : "It is";
        }
        return isKm ? "ម៉ោងបច្ចុប្បន្នគឺ (The time is)" : "The time is";
    }

    private void applyAboutSection(boolean isKm) {
        if (aboutTitleText == null) return;
        if (isKm) {
            aboutTitleText.setText("អំពីកម្មវិធី");
            aboutCreatorText.setText("បង្កើតដោយ ChheuyKula");
            aboutOriginText.setText("បង្កើតឡើងនៅប្រទេសកម្ពុជា");
            aboutYearText.setText("ឆ្នាំ៖ ២០២៦");
            aboutRightsText.setText("រក្សាសិទ្ធិគ្រប់យ៉ាង");
            aboutDescText.setText(
                    "កម្មវិធីនាឡិកាប្រាប់ម៉ោងនេះ ត្រូវបានបង្កើតឡើងដើម្បីជួយសម្រួលដល់បងប្អូនជនពិការភ្នែក "
                            + "ឱ្យងាយស្រួលក្នុងការផ្ទៀងផ្ទាត់ និងស្តាប់ម៉ោងបានយ៉ាងច្បាស់ "
                            + "តាមរយៈសំឡេងប្រាប់ម៉ោង និងម៉ោងរោទ៍។"
            );
        } else {
            aboutTitleText.setText("About App");
            aboutCreatorText.setText("Created by ChheuyKula");
            aboutOriginText.setText("Made in Cambodia");
            aboutYearText.setText("2026");
            aboutRightsText.setText("All rights reserved");
            aboutDescText.setText(
                    "This talking clock app is designed to help blind and visually impaired users "
                            + "easily check and listen to the time with clear voice announcements and alarms."
            );
        }
    }

    private void applyLanguageAndValues() {
        boolean isKm = "km".equals(language);
        String onWord = isKm ? "បើក (ON)" : "ON";
        String offWord = isKm ? "បិទ (OFF)" : "OFF";

        appTitleText.setText(isKm ? "នាឡិកាប្រាប់ម៉ោង ដោយ Kula" : "Talking Clock by Kula");
        openSettingsBtn.setText(isKm ? "ការកំណត់" : "Settings");
        backBtn.setText(isKm ? "ត្រឡប់" : "Back");
        settingsTitleText.setText(isKm ? "ការកំណត់" : "Settings");
        speakNowBtn.setText(isKm ? "ប្រាប់ម៉ោងឥឡូវនេះ" : "ANNOUNCE TIME");
        testChimeBtn.setText(isKm ? "តេស្តសំឡេងជួង" : "Test Chime");
        testBeatBtn.setText(isKm ? "តេស្តសំឡេងរោទ៍" : "Test Alarm");

        lblLanguage.setText(isKm ? "ភាសា" : "Language");
        setDropDownAccessibility(btnLanguage, isKm ? "ខ្មែរ (Khmer)" : "English", isKm);

        lblFormat.setText(isKm ? "ទម្រង់ម៉ោង" : "Time Format");
        String fmtVal = "24h".equals(timeFormat)
                ? (isKm ? "២៤ ម៉ោង (24H)" : "24 Hours")
                : (isKm ? "១២ ម៉ោង (AM / PM)" : "12 Hours (AM / PM)");
        setDropDownAccessibility(btnFormat, fmtVal, isKm);

        lblSpeechStyle.setText(isKm ? "ទម្រង់ពាក្យប្រាប់ម៉ោង" : "Speech Style");
        setDropDownAccessibility(btnSpeechStyle, getSpeechStyleLabel(speechStyle, isKm), isKm);

        lblVolume.setText(isKm ? "កម្រិតសំឡេងកម្មវិធី (5% - 100%)" : "App Volume (5% - 100%)");
        setDropDownAccessibility(btnVolume, appVolumePercent + "%", isKm);

        lblInterval.setText(isKm ? "ប្រាប់ម៉ោងរៀងរាល់" : "Announcement Interval");
        setDropDownAccessibility(btnInterval, getIntervalLabel(intervalMinutes, isKm), isKm);

        lblVoice.setText(isKm ? "សំឡេងអាន" : "Voice");
        setDropDownAccessibility(btnVoice, "Rose", isKm);

        lblWindowMode.setText(isKm ? "ម៉ោងដំណើរការ" : "Active Window");
        String winVal = activeWindowEnabled
                ? (isKm ? "កំណត់ម៉ោងជាក់លាក់" : "Custom Range")
                : (isKm ? "ពេញ ២៤ ម៉ោង" : "24 Hours");
        setDropDownAccessibility(btnWindowMode, winVal, isKm);

        customHoursBox.setVisibility(activeWindowEnabled ? View.VISIBLE : View.GONE);
        lblStartHour.setText(isKm ? "ម៉ោងចាប់ផ្តើម" : "Start Hour");
        setDropDownAccessibility(btnStartHour, formatHourOption(startHour, isKm), isKm);
        lblEndHour.setText(isKm ? "ម៉ោងបញ្ចប់" : "End Hour");
        setDropDownAccessibility(btnEndHour, formatHourOption(endHour, isKm), isKm);

        lblPreChime.setText(isKm ? "សំឡេងជួងមុនប្រាប់ម៉ោង" : "Pre-Chime");
        setDropDownAccessibility(btnPreChime, chimeEnabled ? onWord : offWord, isKm);

        lblChimeSound.setText(isKm ? "ជ្រើសរើសសំឡេងជួង" : "Chime Sound");
        setDropDownAccessibility(btnChimeSound, getChimeLabel(chimeSound, isKm), isKm);

        lblAlarmSound.setText(isKm ? "សំឡេងម៉ោងរោទ៍" : "Alarm Sound");
        setDropDownAccessibility(btnAlarmSound, alarmSound, isKm);

        lblAlarmTime.setText(isKm ? "ម៉ោងរោទ៍" : "Alarm Time");
        setDropDownAccessibility(btnAlarmTime, alarmTime, isKm);

        lblAlarmStatus.setText(isKm ? "ស្ថានភាពម៉ោងរោទ៍" : "Alarm");
        setDropDownAccessibility(btnAlarmStatus, alarmEnabled ? onWord : offWord, isKm);

        applyAboutSection(isKm);
        updateStatusText();
    }

    private void bindListeners() {
        openSettingsBtn.setOnClickListener(v -> openSettingsWithAnimation());

        backBtn.setOnClickListener(v -> closeSettingsWithAnimation());

        btnLanguage.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[]{"English", "ខ្មែរ (Khmer)"};
            showDialogList(lblLanguage.getText().toString(), opts, isKm ? 1 : 0, idx -> {
                language = (idx == 1) ? "km" : "en";
                autoApplyAndSave();
            });
        });

        btnFormat.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = isKm
                    ? new String[]{"១២ ម៉ោង (AM / PM)", "២៤ ម៉ោង (24H)"}
                    : new String[]{"12 Hours (AM / PM)", "24 Hours"};
            showDialogList(lblFormat.getText().toString(), opts, "24h".equals(timeFormat) ? 1 : 0, idx -> {
                timeFormat = (idx == 1) ? "24h" : "12h";
                autoApplyAndSave();
            });
        });

        btnSpeechStyle.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = isKm
                    ? new String[]{"ម៉ោងបច្ចុប្បន្នគឺ (The time is)", "វាជាម៉ោង (It is)"}
                    : new String[]{"The time is", "It is"};
            int cur = TimeAudioPlayer.STYLE_IT_IS.equals(speechStyle) ? 1 : 0;

            showDialogList(lblSpeechStyle.getText().toString(), opts, cur, idx -> {
                speechStyle = (idx == 1) ? TimeAudioPlayer.STYLE_IT_IS : TimeAudioPlayer.STYLE_THE_TIME_IS;
                autoApplyAndSave();
            });
        });

        btnVolume.setOnClickListener(v -> {
            String[] opts = new String[20];
            int cur = 9;
            for (int i = 0; i < 20; i++) {
                int val = (i + 1) * 5;
                opts[i] = val + "%";
                if (val == appVolumePercent) cur = i;
            }
            showDialogList(lblVolume.getText().toString(), opts, cur, idx -> {
                appVolumePercent = (idx + 1) * 5;
                autoApplyAndSave();
            });
        });

        btnInterval.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = isKm
                    ? new String[]{"១៥ នាទី", "៣០ នាទី", "៤៥ នាទី", "៦០ នាទី", "បិទ (OFF)"}
                    : new String[]{"15 min", "30 min", "45 min", "60 min", "OFF"};
            int cur = 3;
            if (intervalMinutes == 15) cur = 0;
            else if (intervalMinutes == 30) cur = 1;
            else if (intervalMinutes == 45) cur = 2;
            else if (intervalMinutes == 60) cur = 3;
            else if (intervalMinutes == 0) cur = 4;

            showDialogList(lblInterval.getText().toString(), opts, cur, idx -> {
                if (idx == 0) intervalMinutes = 15;
                else if (idx == 1) intervalMinutes = 30;
                else if (idx == 2) intervalMinutes = 45;
                else if (idx == 3) intervalMinutes = 60;
                else intervalMinutes = 0;
                autoApplyAndSave();
            });
        });

        btnVoice.setOnClickListener(v -> showDialogList(
                lblVoice.getText().toString(),
                new String[]{"Rose"},
                0,
                idx -> autoApplyAndSave()
        ));

        btnWindowMode.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = isKm
                    ? new String[]{"ពេញ ២៤ ម៉ោង", "កំណត់ម៉ោងជាក់លាក់"}
                    : new String[]{"24 Hours", "Custom Range"};
            showDialogList(lblWindowMode.getText().toString(), opts, activeWindowEnabled ? 1 : 0, idx -> {
                activeWindowEnabled = (idx == 1);
                autoApplyAndSave();
            });
        });

        btnStartHour.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h, isKm);
            showDialogList(lblStartHour.getText().toString(), opts, startHour, idx -> {
                startHour = idx;
                autoApplyAndSave();
            });
        });

        btnEndHour.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h, isKm);
            showDialogList(lblEndHour.getText().toString(), opts, endHour, idx -> {
                endHour = idx;
                autoApplyAndSave();
            });
        });

        btnPreChime.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = isKm ? new String[]{"បើក (ON)", "បិទ (OFF)"} : new String[]{"ON", "OFF"};
            showDialogList(lblPreChime.getText().toString(), opts, chimeEnabled ? 0 : 1, idx -> {
                chimeEnabled = (idx == 0);
                autoApplyAndSave();
            });
        });

        btnChimeSound.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = isKm
                    ? new String[]{"ជួងទី ១", "ជួងទី ២", "ជួងទី ៣"}
                    : new String[]{"Chime 1", "Chime 2", "Chime 3"};
            int cur = 0;
            if ("chime2.mp3".equals(chimeSound)) cur = 1;
            else if ("chime3.mp3".equals(chimeSound)) cur = 2;

            showDialogList(lblChimeSound.getText().toString(), opts, cur, idx -> {
                chimeSound = (idx == 1) ? "chime2.mp3" : (idx == 2 ? "chime3.mp3" : "chime1.mp3");
                autoApplyAndSave();
            });
        });

        btnAlarmSound.setOnClickListener(v -> {
            String[] opts = new String[]{TimeAudioPlayer.ALARM_ROOSTER, TimeAudioPlayer.ALARM_BEEP};
            int cur = TimeAudioPlayer.ALARM_BEEP.equals(alarmSound) ? 1 : 0;
            showDialogList(lblAlarmSound.getText().toString(), opts, cur, idx -> {
                alarmSound = (idx == 1) ? TimeAudioPlayer.ALARM_BEEP : TimeAudioPlayer.ALARM_ROOSTER;
                autoApplyAndSave();
            });
        });

        btnAlarmTime.setOnClickListener(v -> {
            String[] opts = new String[288];
            int cur = 84;
            int k = 0;
            for (int h = 0; h < 24; h++) {
                for (int m = 0; m < 60; m += 5) {
                    String val = String.format(Locale.US, "%02d:%02d", h, m);
                    int h12 = (h % 12 == 0) ? 12 : (h % 12);
                    String suf = (h >= 12) ? "PM" : "AM";
                    opts[k] = String.format(Locale.US, "%d:%02d %s (%s)", h12, m, suf, val);
                    if (val.equals(alarmTime)) cur = k;
                    k++;
                }
            }
            showDialogList(lblAlarmTime.getText().toString(), opts, cur, idx -> {
                int ah = idx / 12;
                int am = (idx % 12) * 5;
                alarmTime = String.format(Locale.US, "%02d:%02d", ah, am);
                autoApplyAndSave();
            });
        });

        btnAlarmStatus.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = isKm ? new String[]{"បិទ (OFF)", "បើក (ON)"} : new String[]{"OFF", "ON"};
            showDialogList(lblAlarmStatus.getText().toString(), opts, alarmEnabled ? 1 : 0, idx -> {
                alarmEnabled = (idx == 1);
                autoApplyAndSave();
            });
        });

        speakNowBtn.setOnClickListener(v -> announceCurrentTime(chimeEnabled));

        testChimeBtn.setOnClickListener(v -> {
            stopPlayback();
            if (timeAudioPlayer != null) {
                timeAudioPlayer.setVolumePercent(appVolumePercent);
                int chimeNum = extractChimeNumber(chimeSound);
                statusDisplayText.setTextColor(Color.parseColor("#7DD3FC"));
                statusDisplayText.setText("Playing " + chimeSound);
                timeAudioPlayer.playChime(this, chimeNum, () ->
                        runOnUiThread(this::updateStatusText)
                );
            }
        });

        testBeatBtn.setOnClickListener(v -> {
            stopPlayback();
            if (timeAudioPlayer != null) {
                timeAudioPlayer.setVolumePercent(appVolumePercent);
                String selectedAlarm = (alarmSound == null || alarmSound.trim().isEmpty())
                        ? TimeAudioPlayer.ALARM_ROOSTER
                        : alarmSound;
                statusDisplayText.setTextColor(Color.parseColor("#7DD3FC"));
                statusDisplayText.setText("Testing " + selectedAlarm);
                timeAudioPlayer.testAlarmSound(this, selectedAlarm, () ->
                        runOnUiThread(this::updateStatusText)
                );
            }
        });
    }

    private int extractChimeNumber(String soundFile) {
        if (soundFile == null) return 1;
        String digits = soundFile.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return 1;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private void updateClockUI() {
        Calendar now = Calendar.getInstance();
        int rawH = now.get(Calendar.HOUR_OF_DAY);
        int m = now.get(Calendar.MINUTE);
        int s = now.get(Calendar.SECOND);

        if ("12h".equals(timeFormat)) {
            String ampm = (rawH >= 12) ? "PM" : "AM";
            int h12 = (rawH % 12 == 0) ? 12 : (rawH % 12);
            timeDisplayText.setText(String.format(Locale.US, "%02d:%02d:%02d", h12, m, s));
            ampmDisplayText.setText(ampm);
        } else {
            timeDisplayText.setText(String.format(Locale.US, "%02d:%02d:%02d", rawH, m, s));
            ampmDisplayText.setText("24H");
        }
    }

    private void updateStatusText() {
        if (statusDisplayText == null) return;
        boolean isKm = "km".equals(language);
        statusDisplayText.setTextColor(Color.parseColor("#7DD3FC"));

        if (alarmEnabled) {
            statusDisplayText.setText(
                    isKm ? ("ម៉ោងរោទ៍បើក៖ " + alarmTime + " (" + alarmSound + ")")
                         : ("Alarm ON: " + alarmTime + " (" + alarmSound + ")")
            );
            return;
        }
        String base = (intervalMinutes == 0)
                ? (isKm ? "រៀងរាល់៖ បិទ" : "Every: OFF")
                : (isKm ? ("រៀងរាល់៖ " + intervalMinutes + " នាទី") : ("Every: " + intervalMinutes + " min"));
        String volPart = (isKm ? "សំឡេង៖ " : "Vol: ") + appVolumePercent + "%";
        if (activeWindowEnabled) {
            statusDisplayText.setText(String.format(Locale.US, "%s • %s (%02d:00-%02d:00)", base, volPart, startHour, endHour));
        } else {
            statusDisplayText.setText(base + " • " + volPart);
        }
    }

    private void announceCurrentTime(boolean withChime) {
        stopPlayback();
        if (timeAudioPlayer == null) return;
        timeAudioPlayer.setVolumePercent(appVolumePercent);

        boolean isKm = "km".equals(language);
        boolean is24Hour = "24h".equals(timeFormat);
        boolean includeIntro = true;
        int chimeNum = (withChime && chimeEnabled) ? extractChimeNumber(chimeSound) : 0;

        statusDisplayText.setTextColor(Color.parseColor("#7DD3FC"));
        statusDisplayText.setText(isKm ? "កំពុងប្រាប់ម៉ោង..." : "Speaking...");
        if (chimeNum > 0) {
            timeAudioPlayer.playChimeAndSpeakTime(this, chimeNum, is24Hour, includeIntro, speechStyle, () ->
                    runOnUiThread(this::updateStatusText)
            );
        } else {
            timeAudioPlayer.speakCurrentTime(this, is24Hour, includeIntro, speechStyle, () ->
                    runOnUiThread(this::updateStatusText)
            );
        }
    }

    private void stopPlayback() {
        if (timeAudioPlayer != null) {
            timeAudioPlayer.stop();
        }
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
            if (alarmEnabled && alarmTime != null && alarmTime.contains(":")) {
                String[] parts = alarmTime.split(":");
                int hour = Integer.parseInt(parts[0].trim());
                int minute = Integer.parseInt(parts[1].trim());
                ClockAlarmReceiver.scheduleCustomAlarm(this, hour, minute);
            } else {
                ClockAlarmReceiver.cancelCustomAlarm(this);
            }
        } catch (Throwable ignored) {
        }
    }
}
