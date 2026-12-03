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
            if (rootContainer != null && rootContainer.getParent() == null) {
                setContentView(rootContainer);
            }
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
            if (rootContainer != null && rootContainer.getParent() == null) {
                setContentView(rootContainer);
            }
            if (mainScreen != null && (settingsScreen == null || settingsScreen.getVisibility() != View.VISIBLE)) {
                mainScreen.setVisibility(View.VISIBLE);
            }
            if (speakNowBtn != null) {
                speakNowBtn.setVisibility(View.VISIBLE);
            }
            savePreferences();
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
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        applyLanguageAndValues();
        mainScreen.setVisibility(View.GONE);
        settingsScreen.setVisibility(View.VISIBLE);
        settingsScreen.scrollTo(0, 0);
    }

    private void closeSettingsView() {
        if (settingsScreen == null || mainScreen == null) {
            return;
        }
        settingsScreen.setVisibility(View.GONE);
        mainScreen.setVisibility(View.VISIBLE);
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
        if (appVolumePercent < 5 || appVolumePercent > 10
