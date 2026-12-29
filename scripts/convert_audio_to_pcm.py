#!/usr/bin/env python3
"""Convert every original MP3 asset to 44.1 kHz, signed 16-bit PCM WAV.

Original MP3 files are read-only inputs and are never changed or removed.
The generated directory is a build output, not committed source content.
"""
import json
import pathlib
import subprocess
import sys

SOURCE = pathlib.Path("android/app/src/main/assets/audio")
OUTPUT = pathlib.Path("android/app/build/generated/pcmAssets/audio")
REPORT = pathlib.Path("pcm-conversion-report.txt")
EXPECTED_FILES = 1241
TARGET_RATE = 44100

def run(args):
    return subprocess.run(args, check=True, capture_output=True, text=True)

def probe(path):
    result = run([
        "ffprobe", "-v", "error", "-select_streams", "a:0",
        "-show_entries", "stream=codec_name,sample_rate,channels,bits_per_sample",
        "-show_entries", "format=duration",
        "-of", "json", str(path)
    ])
    data = json.loads(result.stdout)
    stream = data["streams"][0]
    return stream, float(data["format"]["duration"])

def main():
    files = sorted(SOURCE.rglob("*.mp3"))
    if len(files) != EXPECTED_FILES:
        raise SystemExit(f"Expected {EXPECTED_FILES} original MP3 files; found {len(files)}")
    OUTPUT.mkdir(parents=True, exist_ok=True)
    rows = ["source\toutput\tchannels\tduration_seconds\tpcm_bytes"]
    total_bytes = 0
    for index, src in enumerate(files, 1):
        rel = src.relative_to(SOURCE)
        dst = (OUTPUT / rel).with_suffix(".wav")
        dst.parent.mkdir(parents=True, exist_ok=True)
        before, _duration_before = probe(src)
        channels = int(before["channels"])
        if channels not in (1, 2):
            raise SystemExit(f"Unsupported channel count {channels}: {src}")
        # Resample only. No gain, normalization, filtering, trimming, or dynamics processing.
        run([
            "ffmpeg", "-nostdin", "-v", "error", "-y", "-i", str(src),
            "-map", "0:a:0", "-vn", "-ac", str(channels),
            "-ar", str(TARGET_RATE), "-c:a", "pcm_s16le",
            "-map_metadata", "-1", str(dst)
        ])
        after, duration_after = probe(dst)
        if int(after["sample_rate"]) != TARGET_RATE:
            raise SystemExit(f"Wrong output sample rate: {dst}")
        if int(after["channels"]) != channels:
            raise SystemExit(f"Channel count changed: {dst}")
        if after.get("codec_name") != "pcm_s16le":
            raise SystemExit(f"Output is not signed 16-bit PCM: {dst}")
        # MP3 container duration is metadata and can differ materially from the
        # decoded sample duration because of encoder delay/padding. Do not use
        # container duration as a PCM integrity test. Require a non-empty output
        # and fully decode both source and output instead.
        if duration_after <= 0:
            raise SystemExit(f"Output duration is not positive: {dst}")
        run(["ffmpeg", "-v", "error", "-i", str(src), "-f", "null", "-"])
        # Decode the result fully to catch truncated or malformed WAV output.
        run(["ffmpeg", "-v", "error", "-i", str(dst), "-f", "null", "-"])
        size = dst.stat().st_size
        total_bytes += size
        rows.append(f"{rel}\t{dst.relative_to(OUTPUT)}\t{channels}\t{duration_after:.6f}\t{size}")
        if index % 100 == 0:
            print(f"Converted {index}/{len(files)}")
    rows += ["", f"FILES={len(files)}", f"OUTPUT_SAMPLE_RATE={TARGET_RATE}",
             "OUTPUT_CODEC=pcm_s16le", f"TOTAL_PCM_WAV_BYTES={total_bytes}",
             f"TOTAL_PCM_WAV_MIB={total_bytes / (1024 * 1024):.2f}",
             "ORIGINAL_MP3_FILES_MODIFIED=0"]
    REPORT.write_text("\n".join(rows) + "\n", encoding="utf-8")
    print("\n".join(rows[-7:]))

if __name__ == "__main__":
    main()
