package com.kula.talkingclock;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps recorded voice clips in their original encoded form.
 *
 * Earlier versions decoded consecutive MP3 clips, downmixed them to mono,
 * resampled them to 48 kHz with linear interpolation, and joined them into
 * generated WAV files. That changed the playback characteristics of the
 * original recordings. The player now receives the original asset paths and
 * plays each MP3 directly through MediaPlayer.
 *
 * Chimes and explicit pause positions remain handled by TimeAudioPlayer.
 * Original MP3 assets are never converted to WAV or otherwise re-encoded.
 */
final class RecordedVoiceComposer {
    static final class Result {
        final List<String> queue;
        final int[] pauseIndexes;
        final long[] pauseDurations;
        final List<File> files;
        final String error;

        Result(List<String> queue, int[] pauseIndexes, long[] pauseDurations,
               List<File> files, String error) {
            this.queue = queue;
            this.pauseIndexes = pauseIndexes;
            this.pauseDurations = pauseDurations;
            this.files = files;
            this.error = error;
        }
    }

    /**
     * No PCM prewarming is needed: original MP3 assets are decoded by
     * Android's MediaPlayer at playback time without rewriting the assets.
     */
    static void prewarm(Context context) {
        // Intentionally empty. Do not decode or transform the source recordings.
    }

    /**
     * Pass the queue through unchanged. This preserves each original MP3
     * bitstream, sample rate, channel layout, and encoded dynamics.
     */
    static Result compose(Context context, List<String> original, int[] pauseIndexes,
                          long[] pauseDurations, File cacheDir) {
        List<String> unchangedQueue = original == null
                ? new ArrayList<String>()
                : new ArrayList<>(original);
        int[] unchangedPauseIndexes = pauseIndexes == null
                ? new int[0] : pauseIndexes.clone();
        long[] unchangedPauseDurations = pauseDurations == null
                ? new long[0] : pauseDurations.clone();

        return new Result(
                unchangedQueue,
                unchangedPauseIndexes,
                unchangedPauseDurations,
                new ArrayList<File>(),
                null
        );
    }
}
