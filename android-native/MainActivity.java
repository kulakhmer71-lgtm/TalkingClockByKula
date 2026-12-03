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

import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends BridgeActivity {

    private static final String PREFS_NAME = "TalkingClockPrefs";
    private static final String TELEGRAM_URL = "https://t.me/Kulaorgan";

    private static final int COLOR_BG_DARK = Color.parseColor("#070C16");
    private static final int COLOR_CARD_BG = Color.parseColor("#101A2E");
    private static final int COLOR_GROUP_BG = Color.parseColor("#0D1626");
    private static final int COLOR_BORDER = Color.parseColor("#243759");
    private static final int COLOR_GOLD = Color.parseColor("#FACC15");
    private static final int COLOR_CYAN = Color.parseColor("#7DD3FC");
    private static final int COLOR_ERROR = Color.parseColor("#F87171");
    private static final int COLOR_BTN_BG = Color.parseColor("#172642");
    private static final int COLOR_BTN_BORDER = Color.parseColor("#35507D");
    private static final int COLOR_TOP_BTN_BORDER = Color.parseColor("#385485");
    private static final int COLOR_AMPM_BG = Color.parseColor("#262212");
    private static final int COLOR_AMPM_BORDER = Color.parseColor("#665618");
    private static final int COLOR_LABEL = Color.parseColor("#CBD5E1");
    private static final int COLOR_ABOUT = Color.parseColor("#E2E8F0");

    private static final class PermissionHelper {
        private static final int REQ_RUNTIME_PERMISSIONS = 1001;

        private static void requestRuntimePermissionsIfNeeded(Activity activity) {
            if (activity == null) {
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
    private ScrollView mainScrollView;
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

    private TextView lblTelegram;
    private Button btnTelegram;

    private TextView aboutSummaryText;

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

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private TimeAudioPlayer timeAudioPlayer;
    private boolean isDestroyedState = false;

    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            if (isDestroyedState) {
                return;
            }
            updateClockUI();
            clockHandler.postDelayed(this, 1000L);
        }
    };

    private final Runnable startupTasksRunnable = new Runnable() {
        @Override
        public void run() {
            if (isDestroyedState || isFinishing()) {
                return;
            }
            PermissionHelper.requestRuntimePermissionsIfNeeded(MainActivity.this);
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
        }
    };

    private void attachNativeRootView() {
        if (rootContainer == null) {
            return;
        }
        ViewGroup parent = (ViewGroup) rootContainer.getParent();
        if (parent != null) {
            parent.removeView(rootContainer);
        }
        setContentView(rootContainer);
        rootContainer.bringToFront();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        isDestroyedState = false;
        try {
            loadPreferences();
            buildNativeUI();
            applyLanguageAndValues();
            updateClockUI();
        } catch (Throwable ignored) {
        }

        super.onCreate(savedInstanceState);

        try {
            if (rootContainer == null) {
                buildNativeUI();
            }
            attachNativeRootView();
            if (mainScrollView != null) {
                mainScrollView.setVisibility(View.VISIBLE);
            }
            if (mainScreen != null) {
                mainScreen.setVisibility(View.VISIBLE);
            }
            if (settingsScreen != null) {
                settingsScreen.setVisibility(View.GONE);
            }
            if (openSettingsBtn != null) {
                openSettingsBtn.setVisibility(View.VISIBLE);
            }
            if (speakNowBtn != null) {
                speakNowBtn.setVisibility(View.VISIBLE);
            }
            applyLanguageAndValues();
            updateClockUI();

            if (timeAudioPlayer == null) {
                timeAudioPlayer = new TimeAudioPlayer(this);
            }
            timeAudioPlayer.setVolumePercent(appVolumePercent);
            timeAudioPlayer.setDiagnosticListener((msg, isError) -> {
                if (isDestroyedState) {
                    return;
                }
                if (statusDisplayText != null) {
                    statusDisplayText.setText(msg);
                    statusDisplayText.setTextColor(isError ? COLOR_ERROR : COLOR_CYAN);
                }
                if (isError) {
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                }
            });

            savePreferences();
            clockHandler.removeCallbacks(startupTasksRunnable);
            clockHandler.postDelayed(startupTasksRunnable, 600L);
        } catch (Throwable t) {
            Toast.makeText(this, "Init error: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        isDestroyedState = false;
        try {
            attachNativeRootView();
            boolean inSettings = settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE;
            if (mainScrollView != null) {
                mainScrollView.setVisibility(inSettings ? View.GONE : View.VISIBLE);
            }
            if (mainScreen != null) {
                mainScreen.setVisibility(inSettings ? View.GONE : View.VISIBLE);
            }
            if (openSettingsBtn != null) {
                openSettingsBtn.setVisibility(View.VISIBLE);
            }
            if (speakNowBtn != null) {
                speakNowBtn.setVisibility(View.VISIBLE);
            }
            savePreferences();
            applyLanguageAndValues();
            updateClockUI();
            updateStatusText();
            clockHandler.removeCallbacks(clockRunnable);
            clockHandler.postDelayed(clockRunnable, 1000L);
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
            clockHandler.removeCallbacks(startupTasksRunnable);
            savePreferences();
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
        } catch (Throwable ignored) {
        }
    }

    private void openSettingsView() {
        if (settingsScreen == null || mainScrollView == null) {
            return;
        }
        applyLanguageAndValues();
        mainScrollView.setVisibility(View.GONE);
        if (mainScreen != null) {
            mainScreen.setVisibility(View.GONE);
        }
        settingsScreen.setVisibility(View.VISIBLE);
        settingsScreen.scrollTo(0, 0);
    }

    private void closeSettingsView() {
        if (settingsScreen == null || mainScrollView == null) {
            return;
        }
        settingsScreen.setVisibility(View.GONE);
        mainScrollView.setVisibility(View.VISIBLE);
        if (mainScreen != null) {
            mainScreen.setVisibility(View.VISIBLE);
        }
        if (openSettingsBtn != null) {
            openSettingsBtn.setVisibility(View.VISIBLE);
        }
        if (speakNowBtn != null) {
            speakNowBtn.setVisibility(View.VISIBLE);
        }
        autoApplyAndSave();
    }

    private void openTelegramLink() {
        boolean isKm = "km".equals(language);
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(
                    this,
                    isKm ? "មិនអាចបើក Telegram បានទេ" : "Unable to open Telegram",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE) {
            closeSettingsView();
            return;
        }
        stopPlayback();
        savePreferences();
        schedulePeriodicAlarm();
        scheduleCustomAlarm();
        super.onBackPressed();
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
        savePreferences();
        schedulePeriodicAlarm();
        scheduleCustomAlarm();
    }

    @Override
    public void onDestroy() {
        isDestroyedState = true;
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
        appVolumePercent = prefs.getInt("appVolumePercent", 50);
        if (appVolumePercent < 5 || appVolumePercent > 100) {
            appVolumePercent = 50;
        }

        intervalMinutes = prefs.getInt("intervalMinutes", 60);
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
    }

    private void savePreferences() {
        chimeSound = normalizeChimeSoundFile(chimeSound);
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
        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(COLOR_BG_DARK);
        rootContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        mainScrollView = new ScrollView(this);
        mainScrollView.setBackgroundColor(COLOR_BG_DARK);
        mainScrollView.setFillViewport(true);
        mainScrollView.setVerticalScrollBarEnabled(false);
        mainScrollView.setVisibility(View.VISIBLE);

        mainScreen = new LinearLayout(this);
        mainScreen.setOrientation(LinearLayout.VERTICAL);
        mainScreen.setPadding(dp(16), dp(16), dp(16), dp(24));
        mainScreen.setGravity(Gravity.FILL_HORIZONTAL);
        mainScreen.setVisibility(View.VISIBLE);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(14), dp(10), dp(14), dp(10));
        topBar.setBackground(makeCardBg(COLOR_CARD_BG, COLOR_BORDER, 16));

        appTitleText = new TextView(this);
        appTitleText.setText("Talking Clock by Kula");
        appTitleText.setTextColor(Color.WHITE);
        appTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        appTitleText.setTypeface(null, Typeface.BOLD);
        topBar.addView(appTitleText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        openSettingsBtn = new Button(this);
        openSettingsBtn.setAllCaps(false);
        openSettingsBtn.setTextColor(COLOR_GOLD);
        openSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        openSettingsBtn.setTypeface(null, Typeface.BOLD);
        openSettingsBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        openSettingsBtn.setBackground(makeCardBg(COLOR_BTN_BG, COLOR_TOP_BTN_BORDER, 12));
        openSettingsBtn.setVisibility(View.VISIBLE);
        topBar.addView(openSettingsBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        mainScreen.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout clockCard = new LinearLayout(this);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setGravity(Gravity.CENTER);
        clockCard.setPadding(dp(16), dp(24), dp(16), dp(24));
        clockCard.setBackground(makeCardBg(COLOR_CARD_BG, COLOR_BORDER, 22));
        LinearLayout.LayoutParams clockCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        clockCardLp.topMargin = dp(14);
        clockCardLp.bottomMargin = dp(14);

        timeDisplayText = new TextView(this);
        timeDisplayText.setText("--:--:--");
        timeDisplayText.setTextColor(Color.WHITE);
        timeDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 46);
        timeDisplayText.setTypeface(Typeface.DEFAULT_BOLD);
        timeDisplayText.setGravity(Gravity.CENTER);
        clockCard.addView(timeDisplayText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        ampmDisplayText = new TextView(this);
        ampmDisplayText.setText("AM");
        ampmDisplayText.setTextColor(COLOR_GOLD);
        ampmDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        ampmDisplayText.setTypeface(null, Typeface.BOLD);
        ampmDisplayText.setPadding(dp(16), dp(5), dp(16), dp(5));
        ampmDisplayText.setBackground(makeCardBg(COLOR_AMPM_BG, COLOR_AMPM_BORDER, 20));
        LinearLayout.LayoutParams ampmParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ampmParams.topMargin = dp(10);
        clockCard.addView(ampmDisplayText, ampmParams);

        statusDisplayText = new TextView(this);
        statusDisplayText.setText("Ready");
        statusDisplayText.setTextColor(COLOR_CYAN);
        statusDisplayText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusDisplayText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusParams.topMargin = dp(12);
        clockCard.addView(statusDisplayText, statusParams);

        mainScreen.addView(clockCard, clockCardLp);

        speakNowBtn = new Button(this);
        speakNowBtn.setAllCaps(false);
        speakNowBtn.setTextColor(COLOR_BG_DARK);
        speakNowBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        speakNowBtn.setTypeface(null, Typeface.BOLD);
        speakNowBtn.setBackground(makeCardBg(COLOR_GOLD, Color.TRANSPARENT, 22));
        speakNowBtn.setVisibility(View.VISIBLE);
        mainScreen.addView(speakNowBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(136)
        ));

        mainScrollView.addView(mainScreen, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        rootContainer.addView(mainScrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        settingsScreen = new ScrollView(this);
        settingsScreen.setBackgroundColor(COLOR_BG_DARK);
        settingsScreen.setFillViewport(true);
        settingsScreen.setVisibility(View.GONE);
        settingsScreen.setVerticalScrollBarEnabled(false);

        LinearLayout settingsBody = new LinearLayout(this);
        settingsBody.setOrientation(LinearLayout.VERTICAL);
        settingsBody.setPadding(dp(16), dp(16), dp(16), dp(36));

        LinearLayout settingsHeader = new LinearLayout(this);
        settingsHeader.setOrientation(LinearLayout.HORIZONTAL);
        settingsHeader.setGravity(Gravity.CENTER_VERTICAL);
        settingsHeader.setPadding(dp(4), dp(4), dp(4), dp(12));

        settingsTitleText = new TextView(this);
        settingsTitleText.setTextColor(COLOR_GOLD);
        settingsTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        settingsTitleText.setTypeface(null, Typeface.BOLD);
        settingsHeader.addView(settingsTitleText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));

        backBtn = new Button(this);
        backBtn.setAllCaps(false);
        backBtn.setTextColor(COLOR_GOLD);
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        backBtn.setTypeface(null, Typeface.BOLD);
        backBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        backBtn.setBackground(makeCardBg(COLOR_BTN_BG, COLOR_TOP_BTN_BORDER, 12));
        settingsHeader.addView(backBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        settingsBody.addView(settingsHeader, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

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
        testChimeBtn.setBackground(makeCardBg(COLOR_BTN_BG, COLOR_BTN_BORDER, 12));
        LinearLayout.LayoutParams testChimeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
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
        testBeatBtn.setBackground(makeCardBg(COLOR_BTN_BG, COLOR_BTN_BORDER, 12));
        LinearLayout.LayoutParams testBeatParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        );
        testBeatParams.topMargin = dp(10);
        alarmGroupCard.addView(testBeatBtn, testBeatParams);

        SelectorField fTelegram = addSettingBox(settingsBody);
        lblTelegram = fTelegram.label;
        btnTelegram = fTelegram.button;

        LinearLayout aboutCard = createGroupBox(settingsBody);
        aboutCard.setPadding(dp(16), dp(14), dp(16), dp(16));

        aboutSummaryText = new TextView(this);
        aboutSummaryText.setTextColor(COLOR_ABOUT);
        aboutSummaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aboutSummaryText.setLineSpacing(dp(4), 1.15f);
        aboutCard.addView(aboutSummaryText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        settingsScreen.addView(settingsBody, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        rootContainer.addView(settingsScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        attachNativeRootView();
        bindListeners();
    }

    private LinearLayout createGroupBox(LinearLayout parent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(12));
        box.setBackground(makeCardBg(COLOR_GROUP_BG, COLOR_BORDER, 16));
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
        box.setBackground(makeCardBg(COLOR_CARD_BG, COLOR_BORDER, 16));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        boxLp.topMargin = dp(8);

        TextView tv = new TextView(this);
        tv.setTextColor(COLOR_LABEL);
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
        b.setBackground(makeCardBg(COLOR_BTN_BG, COLOR_BTN_BORDER, 12));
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
        if (isDestroyedState || isFinishing()) {
            return;
        }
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

    private String formatHourOption(int h) {
        int h12 = (h % 12 == 0) ? 12 : (h % 12);
        String suf = (h >= 12) ? "PM" : "AM";
        return String.format(Locale.US, "%02d:00 (%02d:00 %s)", h, h12, suf);
    }

    private String getIntervalLabel(int mins, boolean isKm) {
        if (mins == 0) return isKm ? "បិទ (OFF)" : "OFF";
        return isKm ? (mins + " នាទី") : (mins + " min");
    }

    private String getChimeLabel(String file, boolean isKm) {
        String norm = normalizeChimeSoundFile(file);
        if ("chime2.mp3".equals(norm)) return isKm ? "ជួងទី ២" : "Chime 2";
        if ("chime3.mp3".equals(norm)) return isKm ? "ជួងទី ៣" : "Chime 3";
        return isKm ? "ជួងទី ១" : "Chime 1";
    }

    private String getSpeechStyleLabel(String style, boolean isKm) {
        if (TimeAudioPlayer.STYLE_IT_IS.equals(style)) {
            return isKm ? "វាជាម៉ោង (It is)" : "It is";
        }
        return isKm ? "ម៉ោងបច្ចុប្បន្នគឺ (The time is)" : "The time is";
    }

    private void applyAboutSection(boolean isKm) {
        if (aboutSummaryText == null) return;
        if (isKm) {
            aboutSummaryText.setText(
                    "អំពីកម្មវិធី៖ នាឡិកាប្រាប់ម៉ោង បង្កើតដោយ ChheuyKula នៅប្រទេសកម្ពុជា ឆ្នាំ ២០២៦ រក្សាសិទ្ធិគ្រប់យ៉ាង ដើម្បីជួយសម្រួលដល់បងប្អូនជនពិការភ្នែកក្នុងការស្តាប់ម៉ោង និងម៉ោងរោទ៍បានយ៉ាងច្បាស់។"
            );
        } else {
            aboutSummaryText.setText(
                    "About App: Talking Clock created by ChheuyKula, made in Cambodia, 2026, all rights reserved, designed to help blind and visually impaired users easily listen to the time and alarms."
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
        setDropDownAccessibility(btnStartHour, formatHourOption(startHour), isKm);
        lblEndHour.setText(isKm ? "ម៉ោងបញ្ចប់" : "End Hour");
        setDropDownAccessibility(btnEndHour, formatHourOption(endHour), isKm);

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

        lblTelegram.setText(isKm ? "ទាក់ទង និងស្នើមុខងារថ្មី (Telegram)" : "Contact & Feature Requests (Telegram)");
        String tgVal = isKm ? "បើក Telegram (@Kulaorgan)" : "Open Telegram (@Kulaorgan)";
        btnTelegram.setText(tgVal);
        btnTelegram.setContentDescription(tgVal + ", Telegram");

        applyAboutSection(isKm);
        updateStatusText();
    }

    private void bindListeners() {
        openSettingsBtn.setOnClickListener(v -> openSettingsView());

        backBtn.setOnClickListener(v -> closeSettingsView());

        btnTelegram.setOnClickListener(v -> openTelegramLink());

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
            String norm = normalizeChimeSoundFile(chimeSound);
            int cur = 0;
            if ("chime2.mp3".equals(norm)) cur = 1;
            else if ("chime3.mp3".equals(norm)) cur = 2;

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
                chimeSound = normalizeChimeSoundFile(chimeSound);
                timeAudioPlayer.setVolumePercent(appVolumePercent);
                int chimeNum = extractChimeNumber(chimeSound);
                statusDisplayText.setTextColor(COLOR_CYAN);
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
                statusDisplayText.setTextColor(COLOR_CYAN);
                statusDisplayText.setText("Testing " + selectedAlarm);
                timeAudioPlayer.testAlarmSound(this, selectedAlarm, () ->
                        runOnUiThread(this::updateStatusText)
                );
            }
        });
    }

    private int extractChimeNumber(String soundFile) {
        String norm = normalizeChimeSoundFile(soundFile);
        if ("chime2.mp3".equals(norm)) return 2;
        if ("chime3.mp3".equals(norm)) return 3;
        return 1;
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
        statusDisplayText.setTextColor(COLOR_CYAN);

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
        chimeSound = normalizeChimeSoundFile(chimeSound);
        timeAudioPlayer.setVolumePercent(appVolumePercent);

        boolean isKm = "km".equals(language);
        boolean is24Hour = "24h".equals(timeFormat);
        boolean includeIntro = true;
        int chimeNum = (withChime && chimeEnabled) ? extractChimeNumber(chimeSound) : 0;

        statusDisplayText.setTextColor(COLOR_CYAN);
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
