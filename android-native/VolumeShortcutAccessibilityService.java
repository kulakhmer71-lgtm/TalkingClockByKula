package com.kula.talkingclock;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Detects configured multi-press volume shortcuts through Android's
 * Accessibility key-event filter. Returning false leaves normal volume
 * adjustment to Android.
 */
public class VolumeShortcutAccessibilityService extends AccessibilityService {
    public static final String KEY_UP_ACTION = "volumeShortcutUpAction";
    public static final String KEY_UP_COUNT = "volumeShortcutUpCount";
    public static final String KEY_DOWN_ACTION = "volumeShortcutDownAction";
    public static final String KEY_DOWN_COUNT = "volumeShortcutDownCount";
    private static final long MULTI_PRESS_WINDOW_MS = 650L;

    private int lastKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    private int pressCount = 0;
    private long lastPressAt = 0L;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            setServiceInfo(info);
        }
        ClockAlarmReceiver.addDiagnostic(this,
                "VOLUME_SHORTCUT_ACCESSIBILITY_CONNECTED keyFilter=true");
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        if (event == null || event.getAction() != KeyEvent.ACTION_DOWN
                || event.getRepeatCount() != 0) return false;

        int keyCode = event.getKeyCode();
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP
                && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false;

        boolean up = keyCode == KeyEvent.KEYCODE_VOLUME_UP;
        SharedPreferences prefs = getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, MODE_PRIVATE);
        String action = prefs.getString(up ? KEY_UP_ACTION : KEY_DOWN_ACTION, "off");
        if (!"time".equals(action) && !"date".equals(action)) {
            lastKeyCode = KeyEvent.KEYCODE_UNKNOWN;
            pressCount = 0;
            lastPressAt = 0L;
            return false;
        }

        int required = prefs.getInt(up ? KEY_UP_COUNT : KEY_DOWN_COUNT, 2) == 3 ? 3 : 2;
        long now = SystemClock.uptimeMillis();
        if (lastKeyCode == keyCode && now - lastPressAt <= MULTI_PRESS_WINDOW_MS) {
            pressCount++;
        } else {
            lastKeyCode = keyCode;
            pressCount = 1;
        }
        lastPressAt = now;

        ClockAlarmReceiver.addDiagnostic(this, "VOLUME_SHORTCUT_KEY_EVENT key="
                + (up ? "UP" : "DOWN") + " count=" + pressCount + " required=" + required);

        if (pressCount >= required) {
            pressCount = 0;
            lastKeyCode = KeyEvent.KEYCODE_UNKNOWN;
            lastPressAt = 0L;
            ClockAlarmReceiver.addDiagnostic(this,
                    "VOLUME_SHORTCUT_KEY_TRIGGER action=" + action);
            TalkingClockForegroundService.requestVolumeShortcutAnnouncement(this, action);
        }
        // Do not consume the event: physical volume buttons still adjust volume normally.
        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }
}
