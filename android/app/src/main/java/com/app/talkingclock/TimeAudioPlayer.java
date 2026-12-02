package com.app.talkingclock;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class TimeAudioPlayer {

    private static final String TAG = "TimeAudioPlayer";

    private static final String BASE_AUDIO_PATH = "audio";
    private static final String CHIMES_DIR = BASE_AUDIO_PATH + "/chimes";
    private static final String ALARM_DIR = BASE_AUDIO_PATH + "/alarm";
    private static final String DEFAULT_VOICE = "rose";

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private MediaPlayer currentPlayer;
    private boolean isStopped = false;

    public interface PlaybackCallback {
        void onComplete();
        void onError(String message);
    }

    public TimeAudioPlayer(Context context) {
        this.appContext = context.getApplicationContext();
    }

    /**
     * ចាក់ file សំឡេងតែមួយពី assets/audio/...
     * ឧទាហរណ៍៖ "audio/chimes/chime1.mp3" ឬ "audio/alarm/Rooster.mp3"
     */
    public void playAsset(String assetPath, PlaybackCallback callback) {
        playSequence(Arrays.asList(assetPath), AudioAttributes.USAGE_MEDIA, callback);
    }

    /**
     * ចាក់សំឡេងរោទិ៍ (Rooster.mp3 ឬ Beep.mp3 ក្នុង audio/alarm/)
     */
    public void playAlarmSound(String fileName, PlaybackCallback callback) {
        String cleanName = ensureMp3(fileName);
        String path = ALARM_DIR + "/" + cleanName;
        playSequence(Arrays.asList(path), AudioAttributes.USAGE_ALARM, callback);
    }

    /**
     * ចាក់ chime មួយ រួចបន្តចាក់សំឡេងប្រកាសម៉ោង/សំឡេងផ្សេងៗតាមលំដាប់
     * @param chimeFileName ឧទាហរណ៍ "chime1.mp3" (ឬ null / "" បើមិនចង់ចាក់ chime)
     * @param voiceName ឧទាហរណ៍ "rose" (បើ null នឹងប្រើ "rose")
     * @param voiceFileNames បញ្ជីឈ្មោះ file ក្នុង audio/voices/<voice>/ ឧទាហរណ៍ ["thetimeis.mp3", "10.mp3", "hour.mp3"]
     */
    public void playChimeAndVoice(String chimeFileName, String voiceName, List<String> voiceFileNames, PlaybackCallback callback) {
        List<String> queue = new ArrayList<>();

        if (chimeFileName != null && !chimeFileName.trim().isEmpty()) {
            queue.add(CHIMES_DIR + "/" + ensureMp3(chimeFileName.trim()));
        }

        String voiceFolder = (voiceName == null || voiceName.trim().isEmpty())
                ? DEFAULT_VOICE
                : voiceName.trim();

        if (voiceFileNames != null) {
            for (String f : voiceFileNames) {
                if (f != null && !f.trim().isEmpty()) {
                    queue.add(BASE_AUDIO_PATH + "/voices/" + voiceFolder + "/" + ensureMp3(f.trim()));
                }
            }
        }

        playSequence(queue, AudioAttributes.USAGE_MEDIA, callback);
    }

    /**
     * ចាក់បញ្ជី asset paths ជាបន្តបន្ទាប់រហូតដល់ចប់
     */
    public void playSequence(List<String> assetPaths, int usageType, PlaybackCallback callback) {
        stop();
        isStopped = false;

        if (assetPaths == null || assetPaths.isEmpty()) {
            notifyComplete(callback);
            return;
        }

        playAtIndex(assetPaths, 0, usageType, callback);
    }

    private void playAtIndex(final List<String> paths, final int index, final int usageType, final PlaybackCallback callback) {
        if (isStopped) {
            return;
        }

        if (index >= paths.size()) {
            releasePlayer();
            notifyComplete(callback);
            return;
        }

        final String assetPath = paths.get(index);
        releasePlayer();

        try {
            AssetFileDescriptor afd = appContext.getAssets().openFd(assetPath);
            MediaPlayer player = new MediaPlayer();
            player.setAudioAttributes(
                    new AudioAttributes.Builder()
                            .setUsage(usageType)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
            );

            player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();

            player.setOnCompletionListener(mp -> {
                mp.release();
                if (currentPlayer == mp) {
                    currentPlayer = null;
                }
                if (!isStopped) {
                    playAtIndex(paths, index + 1, usageType, callback);
                }
            });

            player.setOnErrorListener((mp, what, extra) -> {
                Log.e(TAG, "MediaPlayer error on " + assetPath + " (what=" + what + ", extra=" + extra + ")");
                mp.release();
                if (currentPlayer == mp) {
                    currentPlayer = null;
                }
                if (!isStopped) {
                    // បន្តទៅ file បន្ទាប់ ដើម្បីកុំឲ្យជាប់គាំងបើ file ណាមួយខ្វះ
                    playAtIndex(paths, index + 1, usageType, callback);
                }
                return true;
            });

            currentPlayer = player;
            player.prepare();
            player.start();

        } catch (IOException | IllegalStateException e) {
            Log.e(TAG, "Failed to play asset: " + assetPath, e);
            if (!isStopped) {
                playAtIndex(paths, index + 1, usageType, callback);
            } else {
                notifyError(callback, e.getMessage());
            }
        }
    }

    public boolean isPlaying() {
        try {
            return currentPlayer != null && currentPlayer.isPlaying();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public void stop() {
        isStopped = true;
        releasePlayer();
    }

    private void releasePlayer() {
        if (currentPlayer != null) {
            try {
                if (currentPlayer.isPlaying()) {
                    currentPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            try {
                currentPlayer.reset();
                currentPlayer.release();
            } catch (Exception ignored) {
            }
            currentPlayer = null;
        }
    }

    private String ensureMp3(String name) {
        if (name.toLowerCase().endsWith(".mp3")) {
            return name;
        }
        return name + ".mp3";
    }

    private void notifyComplete(final PlaybackCallback callback) {
        if (callback != null) {
            mainHandler.post(callback::onComplete);
        }
    }

    private void notifyError(final PlaybackCallback callback, final String message) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(message != null ? message : "Audio playback error"));
        }
    }
}
