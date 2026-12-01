package com.app.talkingclock;

import android.content.Context;
import android.content.SharedPreferences;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "ClockAlarm")
public class ClockAlarmPlugin extends Plugin {

    @PluginMethod
    public void setSchedule(PluginCall call) {
        int intervalMinutes = call.getInt("intervalMinutes", 60);
        boolean chimeEnabled = call.getBoolean("chimeEnabled", true);
        String chimeSound = call.getString("chimeSound", "chime1.mp3");
        String timeFormat = call.getString("timeFormat", "12h");
        String language = call.getString("language", "km");
        String voiceProfile = call.getString("voiceProfile", "rose");
        boolean activeWindowEnabled = call.getBoolean("activeWindowEnabled", false);
        int startHour = call.getInt("startHour", 0);
        int endHour = call.getInt("endHour", 23);
        int appVolumePercent = call.getInt("appVolumePercent", 100);
        if (appVolumePercent < 5) appVolumePercent = 5;
        if (appVolumePercent > 100) appVolumePercent = 100;

        Context ctx = getContext();
        SharedPreferences.Editor editor = ctx.getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putInt(ClockAlarmReceiver.KEY_INTERVAL, intervalMinutes);
        editor.putBoolean(ClockAlarmReceiver.KEY_CHIME, chimeEnabled);
        editor.putString(ClockAlarmReceiver.KEY_CHIME_SOUND, chimeSound);
        editor.putString(ClockAlarmReceiver.KEY_TIME_FORMAT, timeFormat);
        editor.putString(ClockAlarmReceiver.KEY_LANGUAGE, language);
        editor.putString(ClockAlarmReceiver.KEY_VOICE_PROFILE, "rose");
        editor.putBoolean(ClockAlarmReceiver.KEY_ACTIVE_WINDOW_ENABLED, activeWindowEnabled);
        editor.putInt(ClockAlarmReceiver.KEY_START_HOUR, startHour);
        editor.putInt(ClockAlarmReceiver.KEY_END_HOUR, endHour);
        editor.putInt(ClockAlarmReceiver.KEY_APP_VOLUME, appVolumePercent);
        editor.apply();

        if (intervalMinutes > 0) {
            ClockAlarmReceiver.scheduleNextAlarm(ctx, intervalMinutes);
        } else {
            ClockAlarmReceiver.cancelAlarm(ctx);
        }

        JSObject ret = new JSObject();
        ret.put("ok", true);
        ret.put("intervalMinutes", intervalMinutes);
        ret.put("chimeEnabled", chimeEnabled);
        ret.put("chimeSound", chimeSound);
        ret.put("timeFormat", timeFormat);
        ret.put("language", language);
        ret.put("voiceProfile", "rose");
        ret.put("activeWindowEnabled", activeWindowEnabled);
        ret.put("startHour", startHour);
        ret.put("endHour", endHour);
        ret.put("appVolumePercent", appVolumePercent);
        call.resolve(ret);
    }

    @PluginMethod
    public void setCustomAlarm(PluginCall call) {
        boolean enabled = call.getBoolean("enabled", false);
        int hour = call.getInt("hour", 7);
        int minute = call.getInt("minute", 0);

        Context ctx = getContext();
        SharedPreferences.Editor editor = ctx.getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putBoolean(ClockAlarmReceiver.KEY_ALARM_ENABLED, enabled);
        editor.putInt(ClockAlarmReceiver.KEY_ALARM_HOUR, hour);
        editor.putInt(ClockAlarmReceiver.KEY_ALARM_MINUTE, minute);
        editor.apply();

        if (enabled) {
            ClockAlarmReceiver.scheduleCustomAlarm(ctx, hour, minute);
        } else {
            ClockAlarmReceiver.cancelCustomAlarm(ctx);
        }

        JSObject ret = new JSObject();
        ret.put("ok", true);
        ret.put("enabled", enabled);
        ret.put("hour", hour);
        ret.put("minute", minute);
        call.resolve(ret);
    }

    @PluginMethod
    public void speakNow(PluginCall call) {
        boolean chimeEnabled = call.getBoolean("chimeEnabled", false);
        ClockAlarmReceiver.playTimeSequence(getContext(), chimeEnabled, null);
        call.resolve();
    }

    @PluginMethod
    public void testChime(PluginCall call) {
        String chimeSound = call.getString("chimeSound", "chime1.mp3");
        ClockAlarmReceiver.playSingleChime(getContext(), chimeSound);
        call.resolve();
    }

    @PluginMethod
    public void testAlarmBeat(PluginCall call) {
        ClockAlarmReceiver.playCustomAlarmBeat(getContext(), null);
        call.resolve();
    }
}
