package com.kula.talkingclock;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Streams generated 44.1 kHz, signed 16-bit WAV assets through one AudioTrack. */
final class PcmAudioQueuePlayer {
    interface Callback { void onComplete(); void onError(String message); }

    private static final String TAG = "PcmAudioQueue";
    private static final int RATE = 44100;
    private static final int CHUNK = 8192;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private volatile AudioTrack track;
    private Thread worker;

    PcmAudioQueuePlayer(Context context) {
        this.context = context.getApplicationContext();
    }

    synchronized void play(List<String> paths, int[] pauseIndexes, long[] pauseMs,
                           Runnable onStarted, Callback callback) {
        cancel();
        cancelled = false;
        worker = new Thread(() -> runQueue(paths, pauseIndexes, pauseMs, onStarted, callback),
                "Kula-PcmAudioQueue");
        worker.start();
    }

    private void runQueue(List<String> paths, int[] pauseIndexes, long[] pauseMs,
                          Runnable onStarted, Callback callback) {
        AudioTrack audio = null;
        try {
            int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            int buffer = Math.max(min, CHUNK * 4);
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
            AudioFormat format = new AudioFormat.Builder().setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
            audio = new AudioTrack(attrs, format, buffer, AudioTrack.MODE_STREAM,
                    android.media.AudioManager.AUDIO_SESSION_ID_GENERATE);
            track = audio;
            if (audio.getState() != AudioTrack.STATE_INITIALIZED) {
                throw new IOException("AudioTrack initialization failed");
            }
            audio.play();
            boolean started = false;
            byte[] bytes = new byte[CHUNK];
            for (int index = 0; index < paths.size() && !cancelled; index++) {
                String path = toWavPath(paths.get(index));
                try (InputStream raw = context.getAssets().open(path);
                     BufferedInputStream in = new BufferedInputStream(raw)) {
                    skipWavHeader(in);
                    int count;
                    while (!cancelled && (count = in.read(bytes)) != -1) {
                        if (count == 0) continue;
                        int offset = 0;
                        while (!cancelled && offset < count) {
                            int written = audio.write(bytes, offset, count - offset);
                            if (written < 0) throw new IOException("AudioTrack write error: " + written);
                            if (written == 0) continue;
                            offset += written;
                        }
                    }
                }
                if (!started && !cancelled) {
                    started = true;
                    if (onStarted != null) main.post(onStarted);
                }
                long pause = pauseAfter(index, pauseIndexes, pauseMs);
                if (pause > 0 && index + 1 < paths.size()) Thread.sleep(pause);
            }
            if (!cancelled) {
                while (audio.getPlaybackHeadPosition() < audio.getBufferSizeInFrames()
                        && audio.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                    // Playback head wraps only after several hours; queues are short.
                    if (audio.getPlaybackHeadPosition() == 0) break;
                    Thread.sleep(10);
                    if (audio.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) break;
                    // Queue drain is finalized by pause/flush below after all PCM writes.
                    break;
                }
                if (audio.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                    audio.stop();
                }
                main.post(callback::onComplete);
            }
        } catch (Throwable error) {
            Log.e(TAG, "PCM queue playback failed", error);
            if (!cancelled) main.post(() -> callback.onError(
                    error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage()));
        } finally {
            track = null;
            if (audio != null) {
                try { audio.release(); } catch (Throwable ignored) {}
            }
        }
    }

    private static long pauseAfter(int index, int[] indexes, long[] durations) {
        if (indexes == null || durations == null) return 0;
        for (int i = 0; i < indexes.length && i < durations.length; i++)
            if (indexes[i] == index) return Math.max(0, durations[i]);
        return 0;
    }

    private static String toWavPath(String path) {
        if (path == null) return null;
        return path.toLowerCase(java.util.Locale.US).endsWith(".mp3")
                ? path.substring(0, path.length() - 4) + ".wav" : path;
    }

    private static void skipWavHeader(InputStream in) throws IOException {
        if (readFour(in) != 0x52494646) throw new IOException("Invalid WAV RIFF header");
        readIntLE(in);
        if (readFour(in) != 0x57415645) throw new IOException("Invalid WAV WAVE header");
        while (true) {
            int id = readFour(in);
            int size = readIntLE(in);
            if (id == 0x64617461) {
                if (size < 0) throw new IOException("Invalid WAV data size");
                return;
            }
            long skipped = 0;
            while (skipped < (size & 0xffffffffL)) {
                long n = in.skip((size & 0xffffffffL) - skipped);
                if (n <= 0) { if (in.read() < 0) throw new IOException("Truncated WAV chunk"); n = 1; }
                skipped += n;
            }
            if ((size & 1) != 0) in.read();
        }
    }

    private static int readFour(InputStream in) throws IOException {
        int a=in.read(), b=in.read(), c=in.read(), d=in.read();
        if ((a|b|c|d) < 0) throw new IOException("Truncated WAV header");
        return (a<<24)|(b<<16)|(c<<8)|d;
    }
    private static int readIntLE(InputStream in) throws IOException {
        int a=in.read(), b=in.read(), c=in.read(), d=in.read();
        if ((a|b|c|d) < 0) throw new IOException("Truncated WAV header");
        return a|(b<<8)|(c<<16)|(d<<24);
    }

    synchronized void cancel() {
        cancelled = true;
        AudioTrack current = track;
        if (current != null) {
            try { current.pause(); current.flush(); } catch (Throwable ignored) {}
        }
        Thread t = worker;
        if (t != null) t.interrupt();
        worker = null;
    }
}
