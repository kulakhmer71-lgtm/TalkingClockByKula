package com.app.talkingclock;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(ClockAlarmPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
