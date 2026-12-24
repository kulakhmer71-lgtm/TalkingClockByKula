# Khmer Calendar Engine

This source set is copied into the Android application by `scripts/setup-android-alarm.js`.

## Calculation

- Uses the Khmer lunar-calendar conversion implementation adapted from `kdamdev/khmerformat-java`.
- Runs offline; no network request is needed to calculate a date.
- Resolves the current civil date with `Asia/Phnom_Penh`.
- Includes leap-month and leap-day calculations from the upstream implementation.
- Retains the upstream MIT attribution in `NOTICE.md`.

## Holiday categories

The calendar screen has separate filters for:
1. Cambodian national public holidays.
2. Buddhist holy days and observances, including Meak Bochea, Visak Bochea, Asalha Puja, the start/end of Buddhist Lent, Kan Ben/Pchum Ben observances, and the Kathina season. Buddhist movable observances are derived from the calculated Khmer lunar day and month, so the same rules can be applied to future years supported by the lunar engine.
3. International observances and popular cultural celebrations, such as New Year's Day, Chinese Lunar New Year, Valentine's Day, World Health Day, Earth Day, World Environment Day, Halloween, and Christmas.

The daily list identifies all four recurring Khmer lunar Sil days: small Sil on 8 waxing and 8 waning; big Sil on 15 waxing (full moon) and the final waning day (14 or 15 waning, depending on month length). These are religious observance days, not national public holidays.

## Data coverage and accuracy

- Cambodian official public-holiday dates are explicitly entered for **2026 and 2027**. The 2027 schedule follows Sub-Decree No. 198 ANKr.BK. The official government annual holiday schedule for 2028 and later years has not yet been verified in this app; predicted dates from third-party calendars are not labeled as official public holidays.
- Buddhist festival dates and seasonal ranges are derived from lunar dates (Meak Bochea, Visak Bochea, Asalha Bochea, Chol Vossa, Kan Ben/Pchum Ben, Chenh Vossa, and Kathina). Reference checks include 2026–2030. Actual local observance programmes should still be checked with the pagoda. Movable religious dates should be checked against the official Khmer calendar and local pagoda announcements before being treated as ceremonial instructions.
- The international list is a curated set of widely recognized observances and popular cultural dates, not an exhaustive list of every country's national day, every religion's festival, or every local community event.
- Chinese Lunar New Year is explicitly listed for 2026–2030. Other movable dates are not extrapolated beyond the listed and checked years.
- A blank category for a future year means the date has not yet been verified and added; it does not mean no holiday exists that year.
- International observances are informational and are not represented as Cambodian public holidays unless they also appear in the national category.

## Validation

`KhmerCalendarEngineSelfTest` checks lunar reference dates for 2024 and 2026–2030, representative national and international events, lunar-derived Buddhist observances, and small/big Sil labels. Automated checks are a first validation layer, not a substitute for comparing the full lunar calendar against an authoritative Khmer calendar across leap years and month boundaries.

## User interface

The Khmer Calendar screen shows a month at a time in a TalkBack-friendly vertical date list. Users can filter All dates, Cambodian national public holidays, Buddhist holidays/observances, or international observances/cultural celebrations. Each date can be opened for details and read aloud using the app's existing TTS player. The month navigation and date conversion use the Cambodia time zone. The app schedules a silent, TalkBack-readable notification at 9:00 AM Cambodia time on the day before each Sil day or listed holiday/observance, for a rolling 400-day window. These reminders are restored after app launch, device reboot, app update, or time-zone/time changes. Android exact-alarm restrictions can delay delivery if permission is unavailable.
