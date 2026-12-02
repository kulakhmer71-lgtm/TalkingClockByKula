package com.app.talkingclock;

import android.app.AlarmManager;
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
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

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
    private Spinner spLanguage;

    private TextView lblFormat;
    private Spinner spFormat;

    private TextView lblVolume;
    private Spinner spVolume;

    private TextView lblInterval;
    private Spinner spInterval;

    private TextView lblVoice;
    private Spinner spVoice;

    private TextView lblWindowMode;
    private Spinner spWindowMode;

    private LinearLayout customHoursBox;
    private TextView lblStartHour;
    private Spinner spStartHour;
    private TextView lblEndHour;
    private Spinner spEndHour;

    private TextView lblPreChime;
    private Spinner spPreChime;

    private TextView lblChimeSound;
    private Spinner spChimeSound;
    private Button testChimeBtn;

    private TextView lblAlarmTime;
    private Spinner spAlarmTime;

    private TextView lblAlarmStatus;
    private Spinner spAlarmStatus;
    private Button testBeatBtn;

    private Button cancelSettingsBtn;
    private Button saveSettingsBtn;

    private String language = "en";
    private String timeFormat = "12h";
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
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            loadPreferences();
            buildNativeUI();
            applyLanguageAndValues();
            updateClockUI();
            schedulePeriodicAlarm();
            scheduleCustomAlarm();
        } catch (Exception e) {
            Toast.makeText(this, "Init error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            clockHandler.removeCallbacks(clockRunnable);
            clockHandler.post(clockRunnable);
        } catch (Exception ignored) {}
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            clockHandler.removeCallbacks(clockRunnable);
        } catch (Exception ignored) {}
    }

    @Override
    protected void onDestroy() {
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

    private void safeSetSelection(Spinner spinner, int index) {
        if (spinner == null || spinner.getAdapter() == null) return;
        int count = spinner.getAdapter().getCount();
        if (count <= 0) return;
        int bounded = Math.max(0, Math.min(count - 1, index));
        spinner.setSelection(bounded);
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
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(appTitleText, titleParams);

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
        LinearLayout.LayoutParams speakParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(156)
        );
        mainScreen.addView(speakNowBtn, speakParams);

        rootContainer.addView(mainScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        settingsScreen = new ScrollView(this);
        settingsScreen.setBackgroundColor(bgDark);
        settingsScreen.setVisibility(View.GONE);

        LinearLayout settingsBody = new LinearLayout(this);
        settingsBody.setOrientation(LinearLayout.VERTICAL);
        settingsBody.setPadding(dp(18), dp(18), dp(18), dp(36));

        LinearLayout settingsHeader = new LinearLayout(this);
        settingsHeader.setOrientation(LinearLayout.HORIZONTAL);
        settingsHeader.setGravity(Gravity.CENTER_VERTICAL);
        settingsHeader.setPadding(0, 0, 0, dp(14));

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

        lblLanguage = addSectionLabel(settingsBody);
        spLanguage = addStyledSpinner(settingsBody);

        lblFormat = addSectionLabel(settingsBody);
        spFormat = addStyledSpinner(settingsBody);

        lblVolume = addSectionLabel(settingsBody);
        spVolume = addStyledSpinner(settingsBody);

        lblInterval = addSectionLabel(settingsBody);
        spInterval = addStyledSpinner(settingsBody);

        lblVoice = addSectionLabel(settingsBody);
        spVoice = addStyledSpinner(settingsBody);

        lblWindowMode = addSectionLabel(settingsBody);
        spWindowMode = addStyledSpinner(settingsBody);

        customHoursBox = new LinearLayout(this);
        customHoursBox.setOrientation(LinearLayout.HORIZONTAL);
        customHoursBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams pairParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        pairParams.topMargin = dp(8);

        LinearLayout startCol = new LinearLayout(this);
        startCol.setOrientation(LinearLayout.VERTICAL);
        lblStartHour = addSectionLabel(startCol);
        spStartHour = addStyledSpinner(startCol);
        LinearLayout.LayoutParams colLeftParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLeftParams.rightMargin = dp(6);
        customHoursBox.addView(startCol, colLeftParams);

        LinearLayout endCol = new LinearLayout(this);
        endCol.setOrientation(LinearLayout.VERTICAL);
        lblEndHour = addSectionLabel(endCol);
        spEndHour = addStyledSpinner(endCol);
        LinearLayout.LayoutParams colRightParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colRightParams.leftMargin = dp(6);
        customHoursBox.addView(endCol, colRightParams);

        settingsBody.addView(customHoursBox, pairParams);

        lblPreChime = addSectionLabel(settingsBody);
        spPreChime = addStyledSpinner(settingsBody);

        lblChimeSound = addSectionLabel(settingsBody);
        spChimeSound = addStyledSpinner(settingsBody);

        testChimeBtn = new Button(this);
        testChimeBtn.setAllCaps(false);
        testChimeBtn.setTextColor(Color.WHITE);
        testChimeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        testChimeBtn.setTypeface(null, Typeface.BOLD);
        testChimeBtn.setBackground(makeCardBg(btnBg, borderCol, 14));
        LinearLayout.LayoutParams testChimeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        );
        testChimeParams.topMargin = dp(8);
        settingsBody.addView(testChimeBtn, testChimeParams);

        lblAlarmTime = addSectionLabel(settingsBody);
        spAlarmTime = addStyledSpinner(settingsBody);

        lblAlarmStatus = addSectionLabel(settingsBody);
        spAlarmStatus = addStyledSpinner(settingsBody);

        testBeatBtn = new Button(this);
        testBeatBtn.setAllCaps(false);
        testBeatBtn.setTextColor(Color.WHITE);
        testBeatBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        testBeatBtn.setTypeface(null, Typeface.BOLD);
        testBeatBtn.setBackground(makeCardBg(btnBg, borderCol, 14));
        LinearLayout.LayoutParams testBeatParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        );
        testBeatParams.topMargin = dp(8);
        settingsBody.addView(testBeatBtn, testBeatParams);

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bottomRowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bottomRowParams.topMargin = dp(22);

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

    private TextView addSectionLabel(LinearLayout parent) {
        TextView tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(6);
        parent.addView(tv, lp);
        return tv;
    }

    private Spinner addStyledSpinner(LinearLayout parent) {
        Spinner sp = new Spinner(this, Spinner.MODE_DROPDOWN);
        sp.setBackground(makeCardBg(Color.parseColor("#101A2E"), Color.parseColor("#2E456E"), 14));
        sp.setPopupBackgroundDrawable(makeCardBg(Color.parseColor("#14223D"), Color.parseColor("#3A578A"), 12));
        sp.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        );
        parent.addView(sp, lp);
        return sp;
    }

    private ArrayAdapter<String> makeSpinnerAdapter(List<String> items) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(Color.WHITE);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                    tv.setTypeface(null, Typeface.BOLD);
                }
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(Color.WHITE);
                    tv.setBackgroundColor(Color.parseColor("#14223D"));
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                    tv.setPadding(dp(16), dp(14), dp(16), dp(14));
                }
                return v;
            }
        };
    }

    private void applyLanguageAndValues() {
        boolean isKm = "km".equals(language);

        openSettingsBtn.setText(isKm ? "ការកំណត់" : "Settings");
        backBtn.setText(isKm ? "ត្រឡប់" : "Back");
        settingsTitleText.setText(isKm ? "ការកំណត់" : "Settings");
        speakNowBtn.setText(isKm ? "ប្រាប់ម៉ោងឥឡូវ" : "ANNOUNCE TIME");
        testChimeBtn.setText(isKm ? "សាកសំឡេងជួង" : "Test Chime");
        testBeatBtn.setText(isKm ? "សាកសំឡេងប៊ីត" : "Test Beat");
        cancelSettingsBtn.setText(isKm ? "បោះបង់" : "Cancel");
        saveSettingsBtn.setText(isKm ? "រក្សាទុក" : "Save");

        lblLanguage.setText(isKm ? "ភាសា" : "Language");
        lblFormat.setText(isKm ? "ទម្រង់ម៉ោង" : "Time Format");
        lblVolume.setText(isKm ? "កម្រិតសំឡេងកម្មវិធី (5% - 100%)" : "App Volume (5% - 100%)");
        lblInterval.setText(isKm ? "រយៈពេលប្រាប់ម៉ោង" : "Announcement Interval");
        lblVoice.setText(isKm ? "សំឡេងអ្នកអាន" : "Voice");
        lblWindowMode.setText(isKm ? "ចន្លោះម៉ោងអាន" : "Active Window");
        lblStartHour.setText(isKm ? "ចាប់ពីម៉ោង" : "Start Hour");
        lblEndHour.setText(isKm ? "ដល់ម៉ោង" : "End Hour");
        lblPreChime.setText(isKm ? "ជួងមុនអាន" : "Pre-Chime");
        lblChimeSound.setText(isKm ? "សំឡេងជួង" : "Chime Sound");
        lblAlarmTime.setText(isKm ? "ម៉ោងរោទ៍" : "Alarm Time");
        lblAlarmStatus.setText(isKm ? "ម៉ោងរោទ៍" : "Alarm");

        List<String> langItems = new ArrayList<>();
        langItems.add("English");
        langItems.add("ភាសាខ្មែរ");
        spLanguage.setAdapter(makeSpinnerAdapter(langItems));
        safeSetSelection(spLanguage, isKm ? 1 : 0);

        List<String> fmtItems = new ArrayList<>();
        fmtItems.add(isKm ? "12 ម៉ោង (AM / PM)" : "12 Hours (AM / PM)");
        fmtItems.add(isKm ? "24 ម៉ោង" : "24 Hours");
        spFormat.setAdapter(makeSpinnerAdapter(fmtItems));
        safeSetSelection(spFormat, "24h".equals(timeFormat) ? 1 : 0);

        List<String> volItems = new ArrayList<>();
        int volIdx = 9;
        int idxCounter = 0;
        for (int v = 5; v <= 100; v += 5) {
            volItems.add(v + "%");
            if (v == appVolumePercent) volIdx = idxCounter;
            idxCounter++;
        }
        spVolume.setAdapter(makeSpinnerAdapter(volItems));
        safeSetSelection(spVolume, volIdx);

        List<String> intItems = new ArrayList<>();
        String minWord = isKm ? "នាទី" : "min";
        String offWord = isKm ? "បិទ" : "OFF";
        String onWord = isKm ? "បើក" : "ON";
        intItems.add("15 " + minWord);
        intItems.add("30 " + minWord);
        intItems.add("45 " + minWord);
        intItems.add("60 " + minWord);
        intItems.add(offWord);
        spInterval.setAdapter(makeSpinnerAdapter(intItems));
        int intIdx = 3;
        if (intervalMinutes == 15) intIdx = 0;
        else if (intervalMinutes == 30) intIdx = 1;
        else if (intervalMinutes == 45) intIdx = 2;
        else if (intervalMinutes == 60) intIdx = 3;
        else if (intervalMinutes == 0) intIdx = 4;
        safeSetSelection(spInterval, intIdx);

        List<String> voiceItems = new ArrayList<>();
        voiceItems.add("Rose");
        spVoice.setAdapter(makeSpinnerAdapter(voiceItems));
        safeSetSelection(spVoice, 0);

        List<String> winItems = new ArrayList<>();
        winItems.add(isKm ? "ពេញ 24 ម៉ោង" : "24 Hours");
        winItems.add(isKm ? "កំណត់ម៉ោងផ្ទាល់ខ្លួន" : "Custom Range");
        spWindowMode.setAdapter(makeSpinnerAdapter(winItems));
        safeSetSelection(spWindowMode, activeWindowEnabled ? 1 : 0);
        customHoursBox.setVisibility(activeWindowEnabled ? View.VISIBLE : View.GONE);

        List<String> hourItems = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            int h12 = (h % 12 == 0) ? 12 : (h % 12);
            String suf = (h >= 12) ? "PM" : "AM";
            hourItems.add(String.format(Locale.US, "%02d:00 (%02d:00 %s)", h, h12, suf));
        }
        spStartHour.setAdapter(makeSpinnerAdapter(hourItems));
        safeSetSelection(spStartHour, startHour);
        spEndHour.setAdapter(makeSpinnerAdapter(hourItems));
        safeSetSelection(spEndHour, endHour);

        List<String> preChimeItems = new ArrayList<>();
        preChimeItems.add(onWord);
        preChimeItems.add(offWord);
        spPreChime.setAdapter(makeSpinnerAdapter(preChimeItems));
        safeSetSelection(spPreChime, chimeEnabled ? 0 : 1);

        List<String> chimeItems = new ArrayList<>();
        chimeItems.add(isKm ? "ជួងទី ១" : "Chime 1");
        chimeItems.add(isKm ? "ជួងទី ២" : "Chime 2");
        chimeItems.add(isKm ? "ជួងទី ៣" : "Chime 3");
        spChimeSound.setAdapter(makeSpinnerAdapter(chimeItems));
        int chimeIdx = 0;
        if ("chime2.mp3".equals(chimeSound)) chimeIdx = 1;
        else if ("chime3.mp3".equals(chimeSound)) chimeIdx = 2;
        safeSetSelection(spChimeSound, chimeIdx);

        List<String> alarmTimeItems = new ArrayList<>();
        int alarmIdx = 84;
        int aCounter = 0;
        for (int h = 0; h < 24; h++) {
            for (int m = 0; m < 60; m += 5) {
                String val = String.format(Locale.US, "%02d:%02d", h, m);
                int h12 = (h % 12 == 0) ? 12 : (h % 12);
                String suf = (h >= 12) ? "PM" : "AM";
                alarmTimeItems.add(String.format(Locale.US, "%d:%02d %s (%s)", h12, m, suf, val));
                if (val.equals(alarmTime)) alarmIdx = aCounter;
                aCounter++;
            }
        }
        spAlarmTime.setAdapter(makeSpinnerAdapter(alarmTimeItems));
        safeSetSelection(spAlarmTime, alarmIdx);

        List<String> alarmStatusItems = new ArrayList<>();
        alarmStatusItems.add(offWord);
        alarmStatusItems.add(onWord);
        spAlarmStatus.setAdapter(makeSpinnerAdapter(alarmStatusItems));
        safeSetSelection(spAlarmStatus, alarmEnabled ? 1 : 0);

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

        spWindowMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                customHoursBox.setVisibility(position == 1 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        speakNowBtn.setOnClickListener(v -> announceCurrentTime(false));

        testChimeBtn.setOnClickListener(v -> {
            int pos = spChimeSound.getSelectedItemPosition();
            String file = (pos == 1) ? "chime2.mp3" : (pos == 2 ? "chime3.mp3" : "chime1.mp3");
            int vol = (spVolume.getSelectedItemPosition() + 1) * 5;
            List<String> list = new ArrayList<>();
            list.add("public/audio/" + file);
            playAssetPlaylist(list, vol);
        });

        testBeatBtn.setOnClickListener(v -> {
            int vol = (spVolume.getSelectedItemPosition() + 1) * 5;
            List<String> list = new ArrayList<>();
            list.add("public/audio/alarm_beat.mp3");
            playAssetPlaylist(list, vol);
        });

        saveSettingsBtn.setOnClickListener(v -> {
            language = (spLanguage.getSelectedItemPosition() == 1) ? "km" : "en";
            timeFormat = (spFormat.getSelectedItemPosition() == 1) ? "24h" : "12h";
            appVolumePercent = (spVolume.getSelectedItemPosition() + 1) * 5;

            int intPos = spInterval.getSelectedItemPosition();
            if (intPos == 0) intervalMinutes = 15;
            else if (intPos == 1) intervalMinutes = 30;
            else if (intPos == 2) intervalMinutes = 45;
            else if (intPos == 3) intervalMinutes = 60;
            else intervalMinutes = 0;

            activeWindowEnabled = (spWindowMode.getSelectedItemPosition() == 1);
            startHour = spStartHour.getSelectedItemPosition();
            endHour = spEndHour.getSelectedItemPosition();
            chimeEnabled = (spPreChime.getSelectedItemPosition() == 0);

            int cPos = spChimeSound.getSelectedItemPosition();
            chimeSound = (cPos == 1) ? "chime2.mp3" : (cPos == 2 ? "chime3.mp3" : "chime1.mp3");

            int aIdx = spAlarmTime.getSelectedItemPosition();
            int ah = aIdx / 12;
            int am = (aIdx % 12) * 5;
            alarmTime = String.format(Locale.US, "%02d:%02d", ah, am);

            alarmEnabled = (spAlarmStatus.getSelectedItemPosition() == 1);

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
        playlist.add(folder + "/prefix.mp3");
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
        } catch (Exception e) {
            audioHandler.post(() -> playNextAsset(paths, index + 1, gain, gen));
        }
    }

    private void stopPlayback() {
        playGeneration++;
        if (activePlayer != null) {
            try {
                if (activePlayer.isPlaying()) activePlayer.stop();
                activePlayer.release();
            } catch (Exception ignored) {}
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
        } catch (Exception ignored) {}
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
        } catch (Exception ignored) {}
    }
}
