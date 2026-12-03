package com.app.talkingclock;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private TimeAudioPlayer timeAudioPlayer;
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        timeAudioPlayer = new TimeAudioPlayer(this);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        rootLayout.setPadding(pad, pad, pad, pad);

        statusText = new TextView(this);
        statusText.setText("Talking Clock Ready");
        statusText.setTextSize(18f);
        statusText.setPadding(0, 0, 0, pad);
        rootLayout.addView(statusText);

        Button btnRequestPermissions = new Button(this);
        btnRequestPermissions.setText("Request Permissions");
        btnRequestPermissions.setOnClickListener(v -> {
            PermissionHelper.requestAllNeededPermissions(this);
            updateStatusText();
        });
        rootLayout.addView(btnRequestPermissions);

        Button btnTestNow = new Button(this);
        btnTestNow.setText("Test Chime & Speak Now");
        btnTestNow.setOnClickListener(v -> {
            statusText.setText("Playing chime and time...");
            timeAudioPlayer.playChimeAndSpeakTime(
                    this,
                    1,
                    false,
                    true,
                    TimeAudioPlayer.STYLE_THE_TIME_IS,
                    () -> statusText.setText("Playback finished.")
            );
        });
        rootLayout.addView(btnTestNow);

        Button btnSchedule1Min = new Button(this);
        btnSchedule1Min.setText("Schedule Alarm in 1 Min");
        btnSchedule1Min.setOnClickListener(v -> {
            if (!PermissionHelper.canScheduleExactAlarms(this)) {
                PermissionHelper.requestExactAlarmPermissionIfNeeded(this);
            }
            long triggerAtMillis = System.currentTimeMillis() + 60_000L;
            TalkingClockAlarmReceiver.scheduleExactAlarmAt(
                    this,
                    triggerAtMillis,
                    1,
                    false,
                    true,
                    TimeAudioPlayer.STYLE_THE_TIME_IS,
                    100
            );
            statusText.setText("Alarm scheduled for 1 minute from now.");
            Toast.makeText(this, "Alarm set for 1 minute later", Toast.LENGTH_SHORT).show();
        });
        rootLayout.addView(btnSchedule1Min);

        setContentView(rootLayout);

        PermissionHelper.requestAllNeededPermissions(this);
        updateStatusText();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusText();
    }

    private void updateStatusText() {
        boolean exactOk = PermissionHelper.canScheduleExactAlarms(this);
        boolean batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(this);
        statusText.setText(
                "Exact Alarm: " + (exactOk ? "Allowed" : "Needs Permission")
                        + "\nBattery Optimization: " + (batteryOk ? "Ignored (Good)" : "Optimized")
        );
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
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        updateStatusText();
    }

    @Override
    protected void onDestroy() {
        if (timeAudioPlayer != null) {
            timeAudioPlayer.release();
        }
        super.onDestroy();
    }
}
