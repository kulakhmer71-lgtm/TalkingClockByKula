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

        Context ctx = getContext();
        SharedPreferences.Editor editor = ctx.getSharedPreferences(ClockAlarmReceiver.PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putInt(ClockAlarmReceiver.KEY_INTERVAL, intervalMinutes);
        editor.putBoolean(ClockAlarmReceiver.KEY_CHIME, chimeEnabled);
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
        call.resolve(ret);
    }

    @PluginMethod
    public void speakNow(PluginCall call) {
        boolean chimeEnabled = call.getBoolean("chimeEnabled", false);
        ClockAlarmReceiver.playTimeSequence(getContext(), chimeEnabled, null);
        call.resolve();
    }
}
