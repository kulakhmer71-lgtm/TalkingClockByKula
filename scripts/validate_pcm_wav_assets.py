#!/usr/bin/env python3
"""Validate the project's existing PCM WAV assets.

This script only validates existing WAV files and never modifies or converts audio.
The repository source tree is WAV-only; the build packages these files directly.
"""
from pathlib import Path
import wave

SOURCE = Path("android/app/src/main/assets/audio")
EXPECTED_FILES = 1241
TARGET_RATE = 44100
EXPECTED_SAMPLE_WIDTH = 2
EXPECTED_CHANNELS = 1

def main():
    if not SOURCE.is_dir():
        raise SystemExit(f"Audio source directory is missing: {SOURCE}")
    wav_files = sorted(SOURCE.rglob("*.wav"))
    mp3_files = sorted(SOURCE.rglob("*.mp3"))
    if len(wav_files) != EXPECTED_FILES:
        raise SystemExit(f"Expected {EXPECTED_FILES} WAV assets; found {len(wav_files)}")
    if mp3_files:
        raise SystemExit(f"Found {len(mp3_files)} MP3 assets; source assets must be WAV-only")
    total_bytes = 0
    for index, path in enumerate(wav_files, 1):
        try:
            with wave.open(str(path), "rb") as audio:
                if audio.getframerate() != TARGET_RATE:
                    raise SystemExit(f"Wrong sample rate {audio.getframerate()} Hz: {path}")
                if audio.getsampwidth() != EXPECTED_SAMPLE_WIDTH:
                    raise SystemExit(f"Expected signed 16-bit PCM WAV: {path}")
                if audio.getnchannels() != EXPECTED_CHANNELS:
                    raise SystemExit(f"Expected mono PCM WAV for seamless AudioTrack playback; found {audio.getnchannels()} channels: {path}")
                if audio.getnframes() <= 0:
                    raise SystemExit(f"Empty WAV asset: {path}")
        except (wave.Error, EOFError) as error:
            raise SystemExit(f"Invalid PCM WAV asset {path}: {error}")
        total_bytes += path.stat().st_size
        if index % 200 == 0:
            print(f"Validated {index}/{len(wav_files)} WAV assets")
    print(f"FILES={len(wav_files)}")
    print(f"MP3_FILES={len(mp3_files)}")
    print(f"OUTPUT_SAMPLE_RATE={TARGET_RATE}")
    print("OUTPUT_CODEC=pcm_s16le")
    print(f"OUTPUT_CHANNELS={EXPECTED_CHANNELS}")
    print(f"TOTAL_PCM_WAV_BYTES={total_bytes}")
    print(f"TOTAL_PCM_WAV_MIB={total_bytes / (1024 * 1024):.2f}")

if __name__ == "__main__":
    main()
