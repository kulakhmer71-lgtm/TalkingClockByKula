package com.kula.talkingclock;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Retained only for preference-key compatibility with earlier app versions.
 * Volume keys are now handled by the temporary MediaSession in
 * TalkingClockForegroundService; this AccessibilityService does not filter keys.
 */
public class VolumeShortcutAccessibilityService extends AccessibilityService {
    public static final String KEY_UP_ACTION = "volumeShortcutUpAction";
    public static final String KEY_UP_COUNT = "volumeShortcutUpCount";
    public static final String KEY_DOWN_ACTION = "volumeShortcutDownAction";
    public static final String KEY_DOWN_COUNT = "volumeShortcutDownCount";

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_ACCESSIBILITY_CONNECTED keyFilter=false mediaSessionHandlesKeys=true");
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }
}
