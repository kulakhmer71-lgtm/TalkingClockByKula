# Khmer Calendar Engine

This source set is copied into the Android application by `scripts/setup-android-alarm.js`.

## Calculation

- Uses the Khmer lunar-calendar conversion implementation adapted from `kdamdev/khmerformat-java`.
- Runs offline; no network request is needed to calculate a date.
- Resolves the current civil date with `Asia/Phnom_Penh`.
- Includes leap-month and leap-day calculations from the upstream implementation.
- Retains the upstream MIT attribution in `NOTICE.md`.

## Public holidays

The bundled official public-holiday table currently covers **Cambodia's 2026 schedule only**, based on Sub-Decree No. 167 and the published annual schedule. Other years intentionally return no official-holiday label until their official calendar data is added and checked. Do not copy a year's dates forward into another year.

## Validation

`KhmerCalendarEngineSelfTest` checks two reference dates and a Sil-day classification. These automated checks are a first validation layer, not a substitute for checking the full lunar calendar against an authoritative Khmer calendar across leap years and month boundaries.

## User interface

The Khmer Calendar screen shows a month at a time in a TalkBack-friendly vertical date list. Each date can be opened for details and read aloud using the app's existing TTS player. The month navigation and date conversion use the Cambodia time zone.
