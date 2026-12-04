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
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static MediaPlayer currentPlayer;
    private static PowerManager.WakeLock playWakeLock;
    private static boolean isPlayingQueue = false;

    public static void speakCurrentTime(Context context) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();

        MAIN_HANDLER.post(() -> {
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
            if (queue.isEmpty()) {
                return;
            }

            stopCurrentPlaybackInternal();
            acquireShortWakeLock(appCtx);

            synchronized (LOCK) {
                isPlayingQueue = true;
            }

            playNextInQueue(appCtx, queue, 0, fastChain);
        });
    }

    public static void stopPlayback(Context context) {
        MAIN_HANDLER.post(() -> {
            stopCurrentPlaybackInternal();
            synchronized (LOCK) {
                isPlayingQueue = false;
            }
            releaseWakeLockSafely();
        });
    }

    private static List<String> buildAudioQueue(Context ctx, int hour24, int minute, boolean chimeEnabled) {
        List<String> queue = new ArrayList<>();

        // ១. សំឡេងកណ្ដឹងមុនអាន
        if (chimeEnabled) {
            addFirstExistingAsset(ctx, queue,
                    "audio/chime.mp3",
                    "audio/chime.wav",
                    "audio/chime.ogg",
                    "audio/km/chime.mp3"
            );
        }

        // ២. សំឡេងប្រកាសម៉ោង (គាំទ្រឈ្មោះ file ជាច្រើនទម្រង់)
        String hPad = String.format("%02d", hour24);
        addFirstExistingAsset(ctx, queue,
                "audio/hour_" + hour24 + ".mp3",
                "audio/hour_" + hPad + ".mp3",
                "audio/h_" + hour24 + ".mp3",
                "audio/h_" + hPad + ".mp3",
                "audio/" + hour24 + ".mp3",
                "audio/" + hPad + ".mp3",
                "audio/hour_" + hour24 + ".wav",
                "audio/km/hour_" + hour24 + ".mp3"
        );

        // ៣. សំឡេងប្រកាសនាទី (ប្រសិនបើនាទី > ០)
        if (minute > 0) {
            String mPad = String.format("%02d", minute);
            addFirstExistingAsset(ctx, queue,
                    "audio/minute_" + minute + ".mp3",
                    "audio/minute_" + mPad + ".mp3",
                    "audio/m_" + minute + ".mp3",
                    "audio/m_" + mPad + ".mp3",
                    "audio/min_" + minute + ".mp3",
                    "audio/min_" + mPad + ".mp3",
                    "audio/minute_" + minute + ".wav",
                    "audio/km/minute_" + minute + ".mp3"
            );
        }

        return queue;
    }

    private static void addFirstExistingAsset(Context ctx, List<String> queue, String... candidates) {
        if (candidates == null) return;
        for (String path : candidates) {
            if (assetExists(ctx, path)) {
                queue.add(path);
                return;
            }
        }
    }

    public static boolean assetExists(Context context, String assetPath) {
        if (context == null || assetPath == null || assetPath.trim().isEmpty()) {
            return false;
        }
        try (AssetFileDescriptor afd = context.getAssets().openFd(assetPath)) {
            return afd != null && afd.getLength() > 0;
        } catch (Exception ignored) {
            // រំលងដោយស្ងាត់ៗ ប្រសិនបើរក file មិនឃើញ
            return false;
        }
    }

    private static void playNextInQueue(final Context ctx, final List<String> queue, final int index, final boolean fastChain) {
        synchronized (LOCK) {
            if (!isPlayingQueue || index >= queue.size()) {
                isPlayingQueue = false;
                releasePlayerLocked();
                releaseWakeLockSafely();
                return;
            }
            releasePlayerLocked();
        }

        final String assetPath = queue.get(index);
        if (!assetExists(ctx, assetPath)) {
            advanceQueue(ctx, queue, index + 1, fastChain);
            return;
        }

        try {
            AssetFileDescriptor afd = ctx.getAssets().openFd(assetPath);
            MediaPlayer mp = new MediaPlayer();

            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());

            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            try {
                afd.close();
            } catch (Exception ignored) {
            }

            mp.setOnPreparedListener(preparedMp -> {
                try {
                    preparedMp.start();
                } catch (Exception ignored) {
                    advanceQueue(ctx, queue, index + 1, fastChain);
                }
            });

            mp.setOnCompletionListener(finishedMp -> {
                try {
                    finishedMp.stop();
                } catch (Exception ignored) {
                }
                try {
                    finishedMp.reset();
                    finishedMp.release();
                } catch (Exception ignored) {
                }
                synchronized (LOCK) {
                    if (currentPlayer == finishedMp) {
                        currentPlayer = null;
                    }
                }
                advanceQueue(ctx, queue, index + 1, fastChain);
            });

            mp.setOnErrorListener((errMp, what, extra) -> {
                try {
                    errMp.reset();
                    errMp.release();
                } catch (Exception ignored) {
                }
                synchronized (LOCK) {
                    if (currentPlayer == errMp) {
                        currentPlayer = null;
                    }
                }
                // ត្រឡប់ true ដើម្បីកុំឱ្យលោត error / crash ហើយបន្តទៅ file បន្ទាប់ភ្លាម
                advanceQueue(ctx, queue, index + 1, fastChain);
                return true;
            });

            synchronized (LOCK) {
                currentPlayer = mp;
            }

            mp.prepareAsync();
        } catch (Exception ignored) {
            advanceQueue(ctx, queue, index + 1, fastChain);
        }
    }

    private static void advanceQueue(final Context ctx, final List<String> queue, final int nextIndex, final boolean fastChain) {
        synchronized (LOCK) {
            if (!isPlayingQueue) {
                releaseWakeLockSafely();
                return;
            }
        }

        long delayMs = fastChain ? 0L : 100L;
        if (delayMs <= 0L) {
            MAIN_HANDLER.post(() -> playNextInQueue(ctx, queue, nextIndex, fastChain));
        } else {
            MAIN_HANDLER.postDelayed(() -> playNextInQueue(ctx, queue, nextIndex, fastChain), delayMs);
        }
    }

    private static void stopCurrentPlaybackInternal() {
        synchronized (LOCK) {
            releasePlayerLocked();
        }
    }

    private static void releasePlayerLocked() {
        if (currentPlayer != null) {
            try {
                if (currentPlayer.isPlaying()) {
                    currentPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                currentPlayer.reset();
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
                        playWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:AudioWakeLock");
                        playWakeLock.setReferenceCounted(false);
                    }
                }
                if (playWakeLock != null && !playWakeLock.isHeld()) {
                    playWakeLock.acquire(25_000L);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void releaseWakeLockSafely() {
        synchronized (LOCK) {
            try {
                if (playWakeLock != null && playWakeLock.isHeld()) {
                    playWakeLock.release();
                }
            } catch (Exception ignored) {
            }
        }
    }
}
