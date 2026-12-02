package com.app.talkingclock;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.getcapacitor.BridgeActivity;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends BridgeActivity {

    private static final String PREFS_NAME = "TalkingClockPrefs";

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

    private TextView lblAlarmTime;
    private Button btnAlarmTime;

    private TextView lblAlarmStatus;
    private Button btnAlarmStatus;
    private Button testBeatBtn;

    private Button cancelSettingsBtn;
    private Button saveSettingsBtn;

    private String language = "en";
    private String timeFormat = "12h";
    private String speechStyle = "the_time_is";
    private int appVolumePercent = 50;
    private int intervalMinutes = 60;
    private final String voiceProfile = "rose";
    private boolean activeWindowEnabled = false;
    private int startHour = 5;
    private int endHour = 23;
    private boolean chimeEnabled = true;
    private String chimeSound = "chime1.mp3";
    private String alarmTime = "07:00";
    private boolean alarmEnabled = false;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Handler audioHandler = new Handler(Looper.getMainLooper());
    private MediaPlayer activePlayer;
    private int playGeneration = 0;

    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            updateClockUI();
            clockHandler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            loadPreferences();
            buildNativeUI();
            applyLanguageAndValues();
            updateClockUI();
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
        } catch (Throwable t) {
            Toast.makeText(this, "Init: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        try {
            clockHandler.removeCallbacks(clockRunnable);
            clockHandler.post(clockRunnable);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onPause() {
        super.onPause();
        try {
            clockHandler.removeCallbacks(clockRunnable);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onDestroy() {
        stopPlayback();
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
        speechStyle = prefs.getString("speechStyle", "the_time_is");
        if (!"the_time_is".equals(speechStyle) && !"it_is".equals(speechStyle)) {
            speechStyle = "the_time_is";
        }
        appVolumePercent = prefs.getInt("appVolumePercent", 50);
        if (appVolumePercent < 5 || appVolumePercent > 100) appVolumePercent = 50;

        intervalMinutes = prefs.getInt("intervalMinutes", 60);
        activeWindowEnabled = prefs.getBoolean("activeWindowEnabled", false);
        startHour = Math.max(0, Math.min(23, prefs.getInt("startHour", 5)));
        endHour = Math.max(0, Math.min(23, prefs.getInt("endHour", 23)));
        chimeEnabled = prefs.getBoolean("chimeEnabled", true);
        chimeSound = prefs.getString("chimeSound", "chime1.mp3");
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
        ed.putString("alarmTime", alarmTime);
        ed.putBoolean("alarmEnabled", alarmEnabled);
        ed.apply();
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
        appTitleText.setText("Talking Clock by kula");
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

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bottomRowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bottomRowParams.topMargin = dp(20);

        cancelSettingsBtn = new Button(this);
        cancelSettingsBtn.setAllCaps(false);
        cancelSettingsBtn.setTextColor(Color.WHITE);
        cancelSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        cancelSettingsBtn.setTypeface(null, Typeface.BOLD);
        cancelSettingsBtn.setBackground(makeCardBg(btnBg, borderCol, 14));
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(0, dp(52), 1f);
        cancelParams.rightMargin = dp(6);
        bottomRow.addView(cancelSettingsBtn, cancelParams);

        saveSettingsBtn = new Button(this);
        saveSettingsBtn.setAllCaps(false);
        saveSettingsBtn.setTextColor(bgDark);
        saveSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        saveSettingsBtn.setTypeface(null, Typeface.BOLD);
        saveSettingsBtn.setBackground(makeCardBg(goldCol, Color.TRANSPARENT, 14));
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(0, dp(52), 1f);
        saveParams.leftMargin = dp(6);
        bottomRow.addView(saveSettingsBtn, saveParams);

        settingsBody.addView(bottomRow, bottomRowParams);
        settingsScreen.addView(settingsBody);

        rootContainer.addView(settingsScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setContentView(rootContainer);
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
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)
        );
        box.addView(b, bLp);

        parent.addView(box, boxLp);
        return new SelectorField(tv, b);
    }

    private interface ChoiceCallback {
        void onSelected(int index);
    }

    // សម្រាប់មុខងារខ្លី៖ បញ្ជីទម្លាក់ចុះនៅក្រោមប៊ូតុង (Drop-down list)
    private void showDropDownList(View anchor, String[] labels, int currentIndex, final ChoiceCallback cb) {
        int safeIdx = Math.max(0, Math.min(labels.length - 1, currentIndex));
        ListPopupWindow popup = new ListPopupWindow(this);
        popup.setAnchorView(anchor);
        popup.setModal(true);
        popup.setBackgroundDrawable(makeCardBg(Color.parseColor("#14223B"), Color.parseColor("#47679E"), 12));

        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView row = (TextView) super.getView(position, convertView, parent);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                row.setTypeface(null, position == safeIdx ? Typeface.BOLD : Typeface.NORMAL);
                row.setTextColor(position == safeIdx ? Color.parseColor("#FACC15") : Color.WHITE);
                row.setBackgroundColor(position == safeIdx ? Color.parseColor("#1F3357") : Color.TRANSPARENT);
                return row;
            }
        };
        popup.setAdapter(adapter);
        popup.setWidth(anchor.getWidth());

        popup.setOnItemClickListener((parent, view, position, id) -> {
            popup.dismiss();
            cb.onSelected(position);
        });
        popup.show();
    }

    // សម្រាប់មុខងារដែលមានជម្រើសវែង/ច្រើន៖ ប្រអប់ជម្រើសលោតឡើង (Dialog list)
    private void showDialogList(String title, String[] labels, int currentIndex, final ChoiceCallback cb) {
        int safeIdx = Math.max(0, Math.min(labels.length - 1, currentIndex));
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(title);
        builder.setSingleChoiceItems(labels, safeIdx, (dialog, which) -> {
            cb.onSelected(which);
            dialog.dismiss();
        });
        builder.setNegativeButton("km".equals(language) ? "បិទ" : "Close", null);
        builder.show();
    }

    private String formatHourOption(int h) {
        int h12 = (h % 12 == 0) ? 12 : (h % 12);
        String suf = (h >= 12) ? "PM" : "AM";
        return String.format(Locale.US, "%02d:00 (%02d:00 %s)", h, h12, suf);
    }

    private String getIntervalLabel(int mins, boolean isKm) {
        if (mins == 0) return isKm ? "បិទ" : "OFF";
        return mins + (isKm ? " នាទី" : " min");
    }

    private String getChimeLabel(String file, boolean isKm) {
        if ("chime2.mp3".equals(file)) return isKm ? "ជួងទី ២" : "Chime 2";
        if ("chime3.mp3".equals(file)) return isKm ? "ជួងទី ៣" : "Chime 3";
        return isKm ? "ជួងទី ១" : "Chime 1";
    }

    private String getSpeechStyleLabel(String style, boolean isKm) {
        if ("it_is".equals(style)) return "It is";
        return "The time is";
    }

    private void applyLanguageAndValues() {
        boolean isKm = "km".equals(language);
        String onWord = isKm ? "បើក" : "ON";
        String offWord = isKm ? "បិទ" : "OFF";

        openSettingsBtn.setText(isKm ? "ការកំណត់" : "Settings");
        backBtn.setText(isKm ? "ត្រឡប់" : "Back");
        settingsTitleText.setText(isKm ? "ការកំណត់" : "Settings");
        speakNowBtn.setText(isKm ? "ប្រាប់ម៉ោងឥឡូវ" : "ANNOUNCE TIME");
        testChimeBtn.setText(isKm ? "សាកសំឡេងជួង" : "Test Chime");
        testBeatBtn.setText(isKm ? "សាកសំឡេងប៊ីត" : "Test Beat");
        cancelSettingsBtn.setText(isKm ? "បោះបង់" : "Cancel");
        saveSettingsBtn.setText(isKm ? "រក្សាទុក" : "Save");

        lblLanguage.setText(isKm ? "ភាសា" : "Language");
        btnLanguage.setText((isKm ? "ភាសាខ្មែរ" : "English") + "  ▼");

        lblFormat.setText(isKm ? "ទម្រង់ម៉ោង" : "Time Format");
        btnFormat.setText(("24h".equals(timeFormat) ? (isKm ? "24 ម៉ោង" : "24 Hours") : (isKm ? "12 ម៉ោង (AM / PM)" : "12 Hours (AM / PM)")) + "  ▼");

        lblSpeechStyle.setText(isKm ? "ស្តាយនិយាយ" : "Speech Style");
        btnSpeechStyle.setText(getSpeechStyleLabel(speechStyle, isKm) + "  ▼");

        lblVolume.setText(isKm ? "កម្រិតសំឡេងកម្មវិធី (5% - 100%)" : "App Volume (5% - 100%)");
        btnVolume.setText(appVolumePercent + "%  ▼");

        lblInterval.setText(isKm ? "រយៈពេលប្រាប់ម៉ោង" : "Announcement Interval");
        btnInterval.setText(getIntervalLabel(intervalMinutes, isKm) + "  ▼");

        lblVoice.setText(isKm ? "សំឡេងអ្នកអាន" : "Voice");
        btnVoice.setText("Rose  ▼");

        lblWindowMode.setText(isKm ? "ចន្លោះម៉ោងអាន" : "Active Window");
        btnWindowMode.setText((activeWindowEnabled ? (isKm ? "កំណត់ម៉ោងផ្ទាល់ខ្លួន" : "Custom Range") : (isKm ? "ពេញ 24 ម៉ោង" : "24 Hours")) + "  ▼");

        customHoursBox.setVisibility(activeWindowEnabled ? View.VISIBLE : View.GONE);
        lblStartHour.setText(isKm ? "ចាប់ពីម៉ោង" : "Start Hour");
        btnStartHour.setText(formatHourOption(startHour) + "  ▼");
        lblEndHour.setText(isKm ? "ដល់ម៉ោង" : "End Hour");
        btnEndHour.setText(formatHourOption(endHour) + "  ▼");

        lblPreChime.setText(isKm ? "ជួងមុនអាន" : "Pre-Chime");
        btnPreChime.setText((chimeEnabled ? onWord : offWord) + "  ▼");

        lblChimeSound.setText(isKm ? "សំឡេងជួង" : "Chime Sound");
        btnChimeSound.setText(getChimeLabel(chimeSound, isKm) + "  ▼");

        lblAlarmTime.setText(isKm ? "ម៉ោងរោទ៍" : "Alarm Time");
        btnAlarmTime.setText(alarmTime + "  ▼");

        lblAlarmStatus.setText(isKm ? "ម៉ោងរោទ៍" : "Alarm");
        btnAlarmStatus.setText((alarmEnabled ? onWord : offWord) + "  ▼");

        updateStatusText();
    }

    private void bindListeners() {
        openSettingsBtn.setOnClickListener(v -> {
            applyLanguageAndValues();
            mainScreen.setVisibility(View.GONE);
            settingsScreen.setVisibility(View.VISIBLE);
            settingsScreen.scrollTo(0, 0);
        });

        backBtn.setOnClickListener(v -> {
            settingsScreen.setVisibility(View.GONE);
            mainScreen.setVisibility(View.VISIBLE);
        });

        cancelSettingsBtn.setOnClickListener(v -> {
            settingsScreen.setVisibility(View.GONE);
            mainScreen.setVisibility(View.VISIBLE);
        });

        // ខ្លី -> Drop-down
        btnLanguage.setOnClickListener(v -> {
            String[] opts = new String[]{"English", "ភាសាខ្មែរ"};
            showDropDownList(v, opts, "km".equals(language) ? 1 : 0, idx -> {
                language = (idx == 1) ? "km" : "en";
                applyLanguageAndValues();
            });
        });

        // ខ្លី -> Drop-down
        btnFormat.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[]{
                    isKm ? "12 ម៉ោង (AM / PM)" : "12 Hours (AM / PM)",
                    isKm ? "24 ម៉ោង" : "24 Hours"
            };
            showDropDownList(v, opts, "24h".equals(timeFormat) ? 1 : 0, idx -> {
                timeFormat = (idx == 1) ? "24h" : "12h";
                applyLanguageAndValues();
                updateClockUI();
            });
        });

        // ខ្លី -> Drop-down
        btnSpeechStyle.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[]{
                    getSpeechStyleLabel("the_time_is", isKm),
                    getSpeechStyleLabel("it_is", isKm)
            };
            int cur = "it_is".equals(speechStyle) ? 1 : 0;

            showDropDownList(v, opts, cur, idx -> {
                speechStyle = (idx == 1) ? "it_is" : "the_time_is";
                applyLanguageAndValues();
            });
        });

        // វែង (20 ជម្រើស) -> ប្រអប់លោតឡើង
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
                applyLanguageAndValues();
            });
        });

        // ខ្លី -> Drop-down
        btnInterval.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String minWord = isKm ? " នាទី" : " min";
            String[] opts = new String[]{
                    "15" + minWord,
                    "30" + minWord,
                    "45" + minWord,
                    "60" + minWord,
                    isKm ? "បិទ" : "OFF"
            };
            int cur = 3;
            if (intervalMinutes == 15) cur = 0;
            else if (intervalMinutes == 30) cur = 1;
            else if (intervalMinutes == 45) cur = 2;
            else if (intervalMinutes == 60) cur = 3;
            else if (intervalMinutes == 0) cur = 4;

            showDropDownList(v, opts, cur, idx -> {
                if (idx == 0) intervalMinutes = 15;
                else if (idx == 1) intervalMinutes = 30;
                else if (idx == 2) intervalMinutes = 45;
                else if (idx == 3) intervalMinutes = 60;
                else intervalMinutes = 0;
                applyLanguageAndValues();
            });
        });

        // ខ្លី -> Drop-down
        btnVoice.setOnClickListener(v -> showDropDownList(
                v,
                new String[]{"Rose"},
                0,
                idx -> applyLanguageAndValues()
        ));

        // ខ្លី -> Drop-down
        btnWindowMode.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[]{
                    isKm ? "ពេញ 24 ម៉ោង" : "24 Hours",
                    isKm ? "កំណត់ម៉ោងផ្ទាល់ខ្លួន" : "Custom Range"
            };
            showDropDownList(v, opts, activeWindowEnabled ? 1 : 0, idx -> {
                activeWindowEnabled = (idx == 1);
                applyLanguageAndValues();
            });
        });

        // វែង (24 ជម្រើស) -> ប្រអប់លោតឡើង
        btnStartHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h);
            showDialogList(lblStartHour.getText().toString(), opts, startHour, idx -> {
                startHour = idx;
                applyLanguageAndValues();
            });
        });

        // វែង (24 ជម្រើស) -> ប្រអប់លោតឡើង
        btnEndHour.setOnClickListener(v -> {
            String[] opts = new String[24];
            for (int h = 0; h < 24; h++) opts[h] = formatHourOption(h);
            showDialogList(lblEndHour.getText().toString(), opts, endHour, idx -> {
                endHour = idx;
                applyLanguageAndValues();
            });
        });

        // ខ្លី -> Drop-down
        btnPreChime.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[]{isKm ? "បើក" : "ON", isKm ? "បិទ" : "OFF"};
            showDropDownList(v, opts, chimeEnabled ? 0 : 1, idx -> {
                chimeEnabled = (idx == 0);
                applyLanguageAndValues();
            });
        });

        // ខ្លី -> Drop-down
        btnChimeSound.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[]{
                    isKm ? "ជួងទី ១" : "Chime 1",
                    isKm ? "ជួងទី ២" : "Chime 2",
                    isKm ? "ជួងទី ៣" : "Chime 3"
            };
            int cur = 0;
            if ("chime2.mp3".equals(chimeSound)) cur = 1;
            else if ("chime3.mp3".equals(chimeSound)) cur = 2;

            showDropDownList(v, opts, cur, idx -> {
                chimeSound = (idx == 1) ? "chime2.mp3" : (idx == 2 ? "chime3.mp3" : "chime1.mp3");
                applyLanguageAndValues();
            });
        });

        // វែង (288 ជម្រើស) -> ប្រអប់លោតឡើង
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
                applyLanguageAndValues();
            });
        });

        // ខ្លី -> Drop-down
        btnAlarmStatus.setOnClickListener(v -> {
            boolean isKm = "km".equals(language);
            String[] opts = new String[]{isKm ? "បិទ" : "OFF", isKm ? "បើក" : "ON"};
            showDropDownList(v, opts, alarmEnabled ? 1 : 0, idx -> {
                alarmEnabled = (idx == 1);
                applyLanguageAndValues();
            });
        });

        speakNowBtn.setOnClickListener(v -> announceCurrentTime(false));

        testChimeBtn.setOnClickListener(v -> {
            List<String> list = new ArrayList<>();
            list.add("public/audio/" + chimeSound);
            playAssetPlaylist(list, appVolumePercent);
        });

        testBeatBtn.setOnClickListener(v -> {
            List<String> list = new ArrayList<>();
            list.add("public/audio/alarm_beat.mp3");
            playAssetPlaylist(list, appVolumePercent);
        });

        saveSettingsBtn.setOnClickListener(v -> {
            savePreferences();
            applyLanguageAndValues();
            updateClockUI();
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
            settingsScreen.setVisibility(View.GONE);
            mainScreen.setVisibility(View.VISIBLE);
        });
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
        boolean isKm = "km".equals(language);
        if (alarmEnabled) {
            statusDisplayText.setText((isKm ? "ម៉ោងរោទ៍បើក៖ " : "Alarm ON: ") + alarmTime);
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

    private String resolvePrefixAssetPath(String folder) {
        String candidate = folder + "/prefix_" + speechStyle + ".mp3";
        try {
            AssetFileDescriptor afd = getAssets().openFd(candidate);
            afd.close();
            return candidate;
        } catch (Throwable ignored) {
            return folder + "/prefix.mp3";
        }
    }

    private void announceCurrentTime(boolean withChime) {
        Calendar now = Calendar.getInstance();
        int rawH = now.get(Calendar.HOUR_OF_DAY);
        int m = now.get(Calendar.MINUTE);
        String folder = "public/audio/en/rose";

        int spokenH = rawH;
        String amPmFile = null;
        if ("12h".equals(timeFormat)) {
            amPmFile = (rawH >= 12) ? (folder + "/pm.mp3") : (folder + "/am.mp3");
            spokenH = (rawH % 12 == 0) ? 12 : (rawH % 12);
        }

        List<String> playlist = new ArrayList<>();
        if (withChime && chimeEnabled) {
            playlist.add("public/audio/" + chimeSound);
        }
        playlist.add(resolvePrefixAssetPath(folder));
        playlist.add(String.format(Locale.US, "%s/hour_%02d.mp3", folder, spokenH));
        playlist.add(folder + "/connector.mp3");
        playlist.add(String.format(Locale.US, "%s/min_%02d.mp3", folder, m));
        if (amPmFile != null) {
            playlist.add(amPmFile);
        }
        playlist.add(folder + "/suffix.mp3");

        playAssetPlaylist(playlist, appVolumePercent);
    }

    private void playAssetPlaylist(List<String> assetPaths, int volumePercent) {
        stopPlayback();
        final int gen = ++playGeneration;
        final float gain = Math.max(0.05f, Math.min(1.0f, volumePercent / 100.0f));
        playNextAsset(assetPaths, 0, gain, gen);
    }

    private void playNextAsset(final List<String> paths, final int index, final float gain, final int gen) {
        if (gen != playGeneration || index >= paths.size()) {
            return;
        }
        try {
            AssetFileDescriptor afd = getAssets().openFd(paths.get(index));
            activePlayer = new MediaPlayer();
            activePlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            activePlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            activePlayer.setVolume(gain, gain);
            activePlayer.setOnCompletionListener(mp -> {
                mp.release();
                activePlayer = null;
                audioHandler.post(() -> playNextAsset(paths, index + 1, gain, gen));
            });
            activePlayer.setOnErrorListener((mp, what, extra) -> {
                mp.release();
                activePlayer = null;
                audioHandler.post(() -> playNextAsset(paths, index + 1, gain, gen));
                return true;
            });
            activePlayer.prepare();
            activePlayer.start();
        } catch (Throwable e) {
            audioHandler.post(() -> playNextAsset(paths, index + 1, gain, gen));
        }
    }

    private void stopPlayback() {
        playGeneration++;
        if (activePlayer != null) {
            try {
                if (activePlayer.isPlaying()) activePlayer.stop();
                activePlayer.release();
            } catch (Throwable ignored) {}
            activePlayer = null;
        }
    }

    private void schedulePeriodicAlarm() {
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;

            Intent intent = new Intent(this, ClockAlarmReceiver.class);
            intent.setAction("com.app.talkingclock.PERIODIC_SPEAK");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(this, 1001, intent, flags);
            am.cancel(pi);

            if (intervalMinutes <= 0) return;

            Calendar next = Calendar.getInstance();
            next.set(Calendar.SECOND, 0);
            next.set(Calendar.MILLISECOND, 0);
            int curMin = next.get(Calendar.MINUTE);
            int rem = curMin % intervalMinutes;
            int addMins = (rem == 0) ? intervalMinutes : (intervalMinutes - rem);
            next.add(Calendar.MINUTE, addMins);

            long triggerAt = next.getTimeInMillis();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Throwable ignored) {}
    }

    private void scheduleCustomAlarm() {
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;

            Intent intent = new Intent(this, ClockAlarmReceiver.class);
            intent.setAction("com.app.talkingclock.CUSTOM_ALARM");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(this, 1002, intent, flags);
            am.cancel(pi);

            if (!alarmEnabled) return;

            String[] parts = alarmTime.split(":");
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);

            Calendar target = Calendar.getInstance();
            target.set(Calendar.HOUR_OF_DAY, hour);
            target.set(Calendar.MINUTE, minute);
            target.set(Calendar.SECOND, 0);
            target.set(Calendar.MILLISECOND, 0);

            if (target.getTimeInMillis() <= System.currentTimeMillis()) {
                target.add(Calendar.DAY_OF_YEAR, 1);
            }

            long triggerAt = target.getTimeInMillis();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Throwable ignored) {}
    }
}
