package com.kula.talkingclock;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Pass-through for recorded announcement audio.
 *
 * Keep every original MP3 asset intact and let the playback layer play each
 * MP3 directly. Do not decode to PCM, join clips, resample, trim silence,
 * encode, or create WAV files. Leading and trailing silence are preserved.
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

    /** No pre-decoding or PCM cache is needed for direct MP3 playback. */
    static void prewarm(Context context) {
        // Intentionally empty.
    }

    /**
     * Preserve the original playback queue and pause positions exactly.
     * No MP3-to-PCM or MP3-to-WAV conversion is performed.
     */
    static Result compose(Context context, List<String> original, int[] pauseIndexes,
                          long[] pauseDurations, File cacheDir) {
        List<String> unchangedQueue = original == null
                ? new ArrayList<String>()
                : new ArrayList<String>(original);
        int[] unchangedPauseIndexes = pauseIndexes == null ? new int[0] : pauseIndexes.clone();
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
