package com.example.talkingclock;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class TimeAudioPlayer {

    private static final String ROSE_BASE_PATH = "audio/voices/rose/";
    private static final String ALARM_BASE_PATH = "audio/alarm/";
    private static final String CHIMES_BASE_PATH = "audio/chimes/";

    public static final String ALARM_ROOSTER = "Rooster.mp3";
    public static final String ALARM_BEEP = "Beep.mp3";

    private MediaPlayer mediaPlayer;
    private boolean isPlaying = false;

    public interface OnPlaybackCompleteListener {
        void onComplete();
    }

    public void playChimeAndSpeakTime(Context context, int chimeNumber, boolean is24Hour, boolean includePrefix, OnPlaybackCompleteListener listener) {
        Calendar cal = Calendar.getInstance();
        int hourOfDay = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        List<String> queue = new ArrayList<>();
        if (chimeNumber > 0) {
            queue.add(CHIMES_BASE_PATH + "chime" + chimeNumber + ".mp3");
        }
        queue.addAll(buildTimeAudioQueue(hourOfDay, minute, is24Hour, includePrefix));
        playQueue(context, queue, listener);
    }

    public void speakCurrentTime(Context context, boolean is24Hour, boolean includePrefix, OnPlaybackCompleteListener listener) {
        Calendar cal = Calendar.getInstance();
        int hourOfDay = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        List<String> queue = buildTimeAudioQueue(hourOfDay, minute, is24Hour, includePrefix);
        playQueue(context, queue, listener);
    }

    public void testAlarmSound(Context context, String alarmFileName, OnPlaybackCompleteListener listener) {
        String selected = (alarmFileName == null || alarmFileName.trim().isEmpty())
                ? ALARM_ROOSTER
                : alarmFileName.trim();
        playAlarm(context, selected, false, listener);
    }

    public void playAlarm(Context context, String alarmFileName, boolean looping, OnPlaybackCompleteListener listener) {
        stop();

        String fileName = (alarmFileName == null || alarmFileName.trim().isEmpty())
                ? ALARM_ROOSTER
                : alarmFileName.trim();

        playSingleAsset(context, ALARM_BASE_PATH + fileName, looping, listener);
    }

    public void playChime(Context context, int chimeNumber, OnPlaybackCompleteListener listener) {
        stop();
        playSingleAsset(context, CHIMES_BASE_PATH + "chime" + chimeNumber + ".mp3", false, listener);
    }

    public List<String> buildTimeAudioQueue(int hourOfDay, int minute, boolean is24Hour, boolean includePrefix) {
        List<String> files = new ArrayList<>();

        if (includePrefix) {
            files.add(ROSE_BASE_PATH + "thetimeis.mp3");
        }

        if (is24Hour) {
            int displayHour24 = (hourOfDay == 0) ? 12 : hourOfDay;
            files.add(ROSE_BASE_PATH + displayHour24 + ".mp3");
            files.add(ROSE_BASE_PATH + "hour.mp3");

            if (minute == 0) {
                files.add(ROSE_BASE_PATH + "on.mp3");
                files.add(ROSE_BASE_PATH + "oclock.mp3");
            } else {
                files.add(ROSE_BASE_PATH + "on.mp3");
                files.add(ROSE_BASE_PATH + minute + ".mp3");
                files.add(ROSE_BASE_PATH + (minute == 1 ? "minute.mp3" : "minutes.mp3"));
            }
        } else {
            boolean isPM = hourOfDay >= 12;
            int hour12 = hourOfDay % 12;
            if (hour12 == 0) {
                hour12 = 12;
            }

            files.add(ROSE_BASE_PATH + hour12 + ".mp3");

            if (minute == 0) {
                files.add(ROSE_BASE_PATH + "oclock.mp3");
            } else if (minute >= 1 && minute <= 9) {
                files.add(ROSE_BASE_PATH + "o.mp3");
                files.add(ROSE_BASE_PATH + minute + ".mp3");
            } else {
                files.add(ROSE_BASE_PATH + minute + ".mp3");
            }

            files.add(ROSE_BASE_PATH + (isPM ? "pm.mp3" : "am.mp3"));
        }

        return files;
    }

    private void playSingleAsset(Context context, String assetPath, boolean looping, OnPlaybackCompleteListener listener) {
        try {
            AssetFileDescriptor afd = context.getAssets().openFd(assetPath);
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();

            mediaPlayer.setLooping(looping);
            isPlaying = true;

            mediaPlayer.setOnCompletionListener(mp -> {
                if (!looping) {
                    releasePlayer();
                    isPlaying = false;
                    if (listener != null) listener.onComplete();
                }
            });

            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                releasePlayer();
                isPlaying = false;
                if (listener != null) listener.onComplete();
                return true;
            });

            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (IOException e) {
            releasePlayer();
            isPlaying = false;
            if (listener != null) listener.onComplete();
        }
    }

    private void playQueue(Context context, List<String> queue, OnPlaybackCompleteListener listener) {
        stop();

        if (queue == null || queue.isEmpty()) {
            if (listener != null) listener.onComplete();
            return;
        }

        isPlaying = true;
        playAtIndex(context, queue, 0, listener);
    }

    private void playAtIndex(Context context, List<String> queue, int index, OnPlaybackCompleteListener listener) {
        if (!isPlaying || index >= queue.size()) {
            releasePlayer();
            isPlaying = false;
            if (listener != null) listener.onComplete();
            return;
        }

        String assetPath = queue.get(index);
        try {
            AssetFileDescriptor afd = context.getAssets().openFd(assetPath);
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();

            mediaPlayer.setOnCompletionListener(mp -> {
                mp.reset();
                mp.release();
                mediaPlayer = null;
                playAtIndex(context, queue, index + 1, listener);
            });

            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                mp.reset();
                mp.release();
                mediaPlayer = null;
                playAtIndex(context, queue, index + 1, listener);
                return true;
            });

            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (IOException e) {
            playAtIndex(context, queue, index + 1, listener);
        }
    }

    public void stop() {
        isPlaying = false;
        releasePlayer();
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.reset();
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }
}
