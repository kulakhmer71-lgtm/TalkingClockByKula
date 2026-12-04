package com.app.talkingclock;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class TimeAudioPlayer {
    private static final Object LOCK = new Object();
    private static MediaPlayer currentPlayer;
    private static PowerManager.WakeLock playWakeLock;

    // ហៅទាំងពេលរោទ៍ស្វ័យប្រវត្តិ (១៥/៣០/៤៥/៦០ នាទី) និងពេលចុចស្តាប់ផ្ទាល់
    public static void speakCurrentTime(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();

        SharedPreferences prefs = appCtx.getSharedPreferences("talking_clock_prefs", Context.MODE_PRIVATE);
        boolean chimeEnabled = prefs.getBoolean("chime", true);
        boolean fastChain = prefs.getBoolean("fastChain", true);
        boolean quietHours = prefs.getBoolean("quietHours", false);

        Calendar cal = Calendar.getInstance();
        int hour24 = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        if (quietHours && (hour24 >= 22 || hour24 < 6)) {
            return;
        }

        List<String> queue = buildAudioQueue(appCtx, hour24, minute, chimeEnabled);
        if (queue.isEmpty()) return;

        acquireShortWakeLock(appCtx);
        playNextInQueue(appCtx, queue, 0, fastChain);
    }

    private static List<String> buildAudioQueue(Context ctx, int hour24, int minute, boolean chimeEnabled) {
        List<String> list = new ArrayList<>();

        // លេងសំឡេងកណ្ដឹងមុនអាន ទាំងពេលរោទ៍ស្វ័យប្រវត្តិ និងពេលចុចស្ដាប់ (ប្រសិនបើបើក chime)
        if (chimeEnabled) {
            addFirstExistingAsset(ctx, list, "audio/chime.mp3", "audio/chime.wav", "audio/chime.ogg");
        }

        addFirstExistingAsset(ctx, list,
                "audio/hour_" + hour24 + ".mp3",
                "audio/h_" + hour24 + ".mp3",
                "audio/hour_" + hour24 + ".wav");

        if (minute > 0) {
            addFirstExistingAsset(ctx, list,
                    "audio/minute_" + minute + ".mp3",
                    "audio/m_" + minute + ".mp3",
                    "audio/minute_" + minute + ".wav");
        }

        return list;
    }

    // ពិនិត្យដោយស្ងាត់ៗ៖ បន្ថែមតែ file ដែលមានពិតប្រាកដ មិនលោត error ពេលរកមិនឃើញ
    private static void addFirstExistingAsset(Context ctx, List<String> out, String... candidates) {
        for (String path : candidates) {
            if (assetExists(ctx, path)) {
                out.add(path);
                return;
            }
        }
    }

    public static boolean assetExists(Context context, String assetPath) {
        if (context == null || assetPath == null || assetPath.isEmpty()) {
            return false;
        }
        try (AssetFileDescriptor afd = context.getAssets().openFd(assetPath)) {
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void playNextInQueue(Context ctx, List<String> queue, int index, boolean fastChain) {
        synchronized (LOCK) {
            releasePlayerLocked();

            if (index >= queue.size()) {
                releaseWakeLockLocked();
                return;
            }

            String assetPath = queue.get(index);
            try {
                AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
                MediaPlayer mp = new MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build());
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();

                mp.setOnCompletionListener(finished -> {
                    try {
                        finished.release();
                    } catch (Exception ignored) {
                    }
                    if (fastChain) {
                        playNextInQueue(ctx, queue, index + 1, true);
                    } else {
                        new Handler(Looper.getMainLooper())
                                .postDelayed(() -> playNextInQueue(ctx, queue, index + 1, false), 120);
                    }
                });

                mp.setOnErrorListener((errMp, what, extra) -> {
                    try {
                        errMp.reset();
                        errMp.release();
                    } catch (Exception ignored) {
                    }
                    playNextInQueue(ctx, queue, index + 1, fastChain);
                    return true;
                });

                currentPlayer = mp;
                mp.prepare();
                mp.start();
            } catch (Exception e) {
                playNextInQueue(ctx, queue, index + 1, fastChain);
            }
        }
    }

    private static void releasePlayerLocked() {
        if (currentPlayer != null) {
            try {
                if (currentPlayer.isPlaying()) currentPlayer.stop();
                currentPlayer.release();
            } catch (Exception ignored) {
            }
            currentPlayer = null;
        }
    }

    private static void acquireShortWakeLock(Context ctx) {
        synchronized (LOCK) {
            try {
                if (playWakeLock == null) {
                    PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                    if (pm != null) {
                        playWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:SpeakLock");
                        playWakeLock.setReferenceCounted(false);
                    }
                }
                if (playWakeLock != null && !playWakeLock.isHeld()) {
                    playWakeLock.acquire(20_000L);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void releaseWakeLockLocked() {
        try {
            if (playWakeLock != null && playWakeLock.isHeld()) {
                playWakeLock.release();
            }
        } catch (Exception ignored) {
        }
    }
}
