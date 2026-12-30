package com.kula.talkingclock;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

/** Streams 44.1 kHz, signed 16-bit WAV source assets through one AudioTrack. */
final class PcmAudioQueuePlayer {
    interface Callback { void onComplete(); void onError(String message); }

    private static final String TAG = "PcmAudioQueue";
    private static final int RATE = 44100;
    private static final int CHUNK = 8192;
    // Remove only near-digital-silence at recorded-word boundaries; keep 8 ms
    // of natural room tone on both sides so soft consonants are not clipped.
    private static final int VOICE_SILENCE_THRESHOLD = 64;
    private static final int VOICE_EDGE_PADDING_FRAMES = 352; // 8 ms at 44.1 kHz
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
            long framesWritten = 0L;
            byte[] bytes = new byte[CHUNK];
            for (int index = 0; index < paths.size() && !cancelled; index++) {
                String path = paths.get(index);
                try (InputStream raw = context.getAssets().open(path);
                     BufferedInputStream in = new BufferedInputStream(raw)) {
                    skipWavHeader(in);
                    byte[] segment = readPcmSegment(in, path);
                    int offset = 0;
                    while (!cancelled && offset < segment.length) {
                        int count = Math.min(bytes.length, segment.length - offset);
                        System.arraycopy(segment, offset, bytes, 0, count);
                        int writtenOffset = 0;
                        while (!cancelled && writtenOffset < count) {
                            int written = audio.write(bytes, writtenOffset, count - writtenOffset);
                            if (written < 0) throw new IOException("AudioTrack write error: " + written);
                            if (written == 0) continue;
                            writtenOffset += written;
                            framesWritten += written / 2;
                        }
                        offset += count;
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
                while (!cancelled) {
                    long playedFrames = audio.getPlaybackHeadPosition() & 0xffffffffL;
                    if (playedFrames >= framesWritten) break;
                    Thread.sleep(10);
                }
                if (!cancelled && audio.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) audio.stop();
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

    /**
     * Stream speech clips without the dead-air padding between recorded words.
     * Source WAV files are never modified; trimming happens only in playback memory.
     * Non-voice assets (chimes and alarms) are passed through byte-for-byte.
     */
    private static byte[] readPcmSegment(InputStream in, String path) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[CHUNK];
        int count;
        while ((count = in.read(buffer)) != -1) {
            if (count > 0) output.write(buffer, 0, count);
        }
        byte[] pcm = output.toByteArray();
        if (path == null || !path.startsWith("audio/voices/") || pcm.length < 4) {
            return pcm;
        }

        // The validated voice assets are mono, signed 16-bit PCM.
        int sampleCount = pcm.length / 2;
        int firstAudible = -1;
        int lastAudible = -1;
        for (int i = 0; i < sampleCount; i++) {
            int sample = (short) ((pcm[i * 2] & 0xff) | (pcm[i * 2 + 1] << 8));
            if (Math.abs(sample) >= VOICE_SILENCE_THRESHOLD) {
                if (firstAudible < 0) firstAudible = i;
                lastAudible = i;
            }
        }
        // Keep unusually quiet recordings intact rather than risk cutting speech.
        if (firstAudible < 0) return pcm;

        int startFrame = Math.max(0, firstAudible - VOICE_EDGE_PADDING_FRAMES);
        int endFrame = Math.min(sampleCount, lastAudible + 1 + VOICE_EDGE_PADDING_FRAMES);
        if (startFrame == 0 && endFrame == sampleCount) return pcm;

        int startByte = startFrame * 2;
        int endByte = endFrame * 2;
        Log.d(TAG, "Trimmed voice edge silence in playback only: " + path
                + " removedMs=" + ((pcm.length - (endByte - startByte)) / 2 * 1000L / RATE));
        return Arrays.copyOfRange(pcm, startByte, endByte);
    }

    private static long pauseAfter(int index, int[] indexes, long[] durations) {
        if (indexes == null || durations == null) return 0;
        for (int i = 0; i < indexes.length && i < durations.length; i++)
            if (indexes[i] == index) return Math.max(0, durations[i]);
        return 0;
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
