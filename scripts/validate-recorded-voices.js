#!/usr/bin/env node
"use strict";

const fs = require("fs");
const path = require("path");

const root = path.join(process.cwd(), "android", "app", "src", "main", "assets", "audio", "voices");
const profiles = ["rose", "alan", "anne", "bernadette", "chris", "kymberli", "paula", "richard", "ryan", "taffy"];
const weekdays = ["monday.mp3", "tuesday.mp3", "wednesday.mp3", "thursday.mp3", "friday.mp3", "saturday.mp3", "sunday.mp3"];
const months = ["january.mp3", "february.mp3", "march.mp3", "april.mp3", "may.mp3", "june.mp3", "july.mp3", "august.mp3", "september.mp3", "october.mp3", "november.mp3", "december.mp3"];
const ordinals = ["first.mp3", "second.mp3", "third.mp3", "fourth.mp3", "fifth.mp3", "sixth.mp3", "seventh.mp3", "eighth.mp3", "ninth.mp3", "tenth.mp3", "eleventh.mp3", "twelfth.mp3", "thirteenth.mp3", "fourteenth.mp3", "fifteenth.mp3", "sixteenth.mp3", "seventeenth.mp3", "eighteenth.mp3", "nineteenth.mp3", "twentieth.mp3", "twentyfirst.mp3", "twentysecond.mp3", "twentythird.mp3", "twentyfourth.mp3", "twentyfifth.mp3", "twentysixth.mp3", "twentyseventh.mp3", "twentyeighth.mp3", "twentyninth.mp3", "thirtieth.mp3", "thirtyfirst.mp3"];
const required = [
  ...Array.from({ length: 60 }, (_, n) => n + ".mp3"),
  "thousand.mp3", "today is.mp3", "the date is.mp3", "the time is.mp3",
  "hours.mp3", "minutes.mp3", "on.mp3", "o'clock.mp3", "oh.mp3", "am.mp3", "pm.mp3",
  ...weekdays, ...months, ...ordinals
];

if (!fs.existsSync(root)) {
  console.error("FAIL: recorded voice asset directory does not exist: " + root);
  process.exit(1);
}

let failed = false;
for (const profile of profiles) {
  const folder = path.join(root, profile);
  if (!fs.existsSync(folder) || !fs.statSync(folder).isDirectory()) {
    console.error("FAIL " + profile + ": profile folder is missing");
    failed = true;
    continue;
  }
  const mp3Files = fs.readdirSync(folder).filter(name => name.toLowerCase().endsWith(".mp3"));
  const files = new Set(mp3Files);
  const lowerNames = new Map(mp3Files.map(name => [name.toLowerCase(), name]));
  const missing = required.filter(name => !files.has(name));
  const wrongCase = required.filter(name => !files.has(name) && lowerNames.has(name.toLowerCase()))
    .map(name => name + " (found as " + lowerNames.get(name.toLowerCase()) + ")");
  const emptyFiles = mp3Files.filter(name => {
    try { return fs.statSync(path.join(folder, name)).size === 0; }
    catch (_) { return true; }
  });
  const invalidMp3Files = mp3Files.filter(name => {
    try {
      const fd = fs.openSync(path.join(folder, name), "r");
      try {
        const buffer = Buffer.alloc(65536);
        const bytesRead = fs.readSync(fd, buffer, 0, buffer.length, 0);
        for (let i = 0; i + 3 < bytesRead; i++) {
          // MPEG audio frame sync plus non-reserved version, layer,
          // bitrate, and sample-rate fields. ID3 tags may precede frames.
          if (buffer[i] !== 0xff || (buffer[i + 1] & 0xe0) !== 0xe0) continue;
          const version = (buffer[i + 1] >> 3) & 0x03;
          const layer = (buffer[i + 1] >> 1) & 0x03;
          const bitrateIndex = (buffer[i + 2] >> 4) & 0x0f;
          const sampleRateIndex = (buffer[i + 2] >> 2) & 0x03;
          // Reject a header if any required MPEG field is reserved or invalid.
          if (version === 0x01 || layer === 0 || bitrateIndex === 0
              || bitrateIndex === 0x0f || sampleRateIndex === 0x03) continue;
          return false;
        }
        return true;
      } finally {
        fs.closeSync(fd);
      }
    } catch (_) {
      return true;
    }
  });
  const forbiddenHundred = mp3Files.filter(name => name.toLowerCase() === "hundred.mp3");
  if (forbiddenHundred.length) {
    console.error("FAIL " + profile + ": forbidden hundred.mp3 is present (" + forbiddenHundred.join(", ") + ")");
    failed = true;
  }
  if (missing.length) {
    console.error("FAIL " + profile + ": missing " + missing.join(", "));
    failed = true;
  }
  if (wrongCase.length) {
    console.error("FAIL " + profile + ": filename case mismatch: " + wrongCase.join(", "));
    failed = true;
  }
  if (emptyFiles.length) {
    console.error("FAIL " + profile + ": empty MP3 files: " + emptyFiles.join(", "));
    failed = true;
  }
  if (invalidMp3Files.length) {
    console.error("FAIL " + profile + ": files without a valid MPEG audio frame header: " + invalidMp3Files.join(", "));
    failed = true;
  }
  if (!missing.length && !wrongCase.length && !emptyFiles.length && !invalidMp3Files.length && !forbiddenHundred.length) {
    console.log("PASS " + profile + ": " + mp3Files.length + " MP3 files passed frame-header checks; core time/date/year assets complete; no hundred.mp3");
  }
}

// Static regression checks keep the runtime whole-announcement fallback and
// per-profile phrase picker connected to the asset rules validated above.
const timePlayerPath = path.join(process.cwd(), "android", "app", "src", "main", "java",
  "com", "kula", "talkingclock", "TimeAudioPlayer.java");
const activityPath = path.join(process.cwd(), "android-native", "MainActivity.java");
function checkSource(sourcePath, checks, label) {
  if (!fs.existsSync(sourcePath)) {
    console.error("FAIL: " + label + " source file is missing: " + sourcePath);
    failed = true;
    return;
  }
  const source = fs.readFileSync(sourcePath, "utf8");
  const missingChecks = checks.filter(([description, snippet]) => !source.includes(snippet))
    .map(([description]) => description);
  if (missingChecks.length) {
    console.error("FAIL: " + label + " regression checks: " + missingChecks.join("; "));
    failed = true;
  } else {
    console.log("PASS: " + label + " regression checks (" + checks.length + ")");
  }
}
checkSource(timePlayerPath, [
  ["replacement announcement stops every active player including current instance", "private static void stopAllPlayersForAnnouncement(TimeAudioPlayer current)"],
  ["replacement announcement stops current player before new token", "player.stop();"],
  ["year built from selected voice thousands clip", 'items.add(voiceFolder + "/" + FILE_THOUSAND)'],
  ["year remainder built from selected voice number clip", 'items.add(voiceFolder + "/" + remainder + ".mp3")'],
  ["date queue checked before recorded playback", "String missingDateAsset = findMissingAsset(resolved, queue)"],
  ["date fallback speaks the complete date", "String spokenDate = buildTtsDateText(resolved, Calendar.getInstance(), dateMode)"],
  ["time/date queue checked before recorded playback", "String missingVoiceAsset = findMissingAsset(resolved, queue)"],
  ["time/date fallback speaks the complete announcement", "buildTtsTimeAndDateText("],
  ["chime time/date queue checked before playback", "findMissingAsset(resolved, voiceQueue)"],
  ["profile-specific audio folder refreshed from preferences", "this.voiceFolder = resolveVoiceFolder(this.context)"],
  ["time/date replacement path used by time announcement", "stopAllPlayersForAnnouncement(this);"],
  ["24-hour clock branch is implemented", "if (is24Hour) {"],
  ["24-hour midnight uses zero-hour recording", "if (rawHour == 0) {"],
  ["24-hour hour unit recording is included", "items.add(voiceFolder + \"/\" + FILE_HOURS);"],
  ["24-hour minute separator recording is included", "items.add(voiceFolder + \"/\" + FILE_ON);"],
  ["12-hour clock converts midnight and noon to 12", "int hour12 = rawHour % 12;"],
  ["12-hour zero-minute phrase is included", "if (minute == 0) {"],
  ["12-hour short-minute pronunciation uses oh", "items.add(voiceFolder + \"/\" + FILE_OH);"],
  ["12-hour AM and PM recordings are selected", 'String amPm = (rawHour >= 12) ? "pm.mp3" : "am.mp3";'],
  ["minute recording is appended to the time queue", 'items.add(voiceFolder + "/" + minute + ".mp3");']
], "TimeAudioPlayer");
function checkOccurrenceCount(sourcePath, snippet, expected, label) {
  if (!fs.existsSync(sourcePath)) {
    console.error("FAIL: " + label + " source file is missing: " + sourcePath);
    failed = true;
    return;
  }
  const source = fs.readFileSync(sourcePath, "utf8");
  const actual = source.split(snippet).length - 1;
  if (actual !== expected) {
    console.error("FAIL: " + label + " expected " + expected + " occurrences, found " + actual);
    failed = true;
  } else {
    console.log("PASS: " + label + " (" + actual + " occurrences)");
  }
}
checkOccurrenceCount(timePlayerPath, "stopAllPlayersForAnnouncement(this);", 3,
  "time/date announcement entry points use exclusive playback");

checkSource(activityPath, [
  ["old announcement stopped before voice profile switch", "stopPlayback();"],
  ["voice profile switch diagnostic is recorded", "SOURCE=VOICE_PROFILE_CHANGE | STOP_OLD_PROFILE_PLAYBACK"],
  ["only existing time-is phrase offered", 'hasVoicePhrase("the time is.mp3")'],
  ["only existing it-is phrase offered", 'hasVoicePhrase("it is.mp3")'],
  ["only existing it-is-now phrase offered", 'hasVoicePhrase("itIsNow.mp3")'],
  ["only existing its phrase offered", 'hasVoicePhrase("its.mp3")'],
  ["voice-specific speech style preference", '"speechStyle_" + voiceProfile'],
  ["selected voice profile saved to preferences", 'ed.putString("voiceProfile", voiceProfile)'],
  ["selected voice profile restored from preferences", 'prefs.getString(TimeAudioPlayer.KEY_VOICE_PROFILE, "rose")'],
  ["voice profile refreshes audio player after settings save", "timeAudioPlayer.refreshVoiceProfile(this)"]
], "MainActivity");

const composerPath = path.join(process.cwd(), "android", "app", "src", "main", "java",
  "com", "kula", "talkingclock", "RecordedVoiceComposer.java");
checkSource(composerPath, [
  ["decoded PCM cache has a 24 MiB memory budget", "MAX_DECODE_CACHE_BYTES = 24L * 1024L * 1024L"],
  ["decoded cache evicts least-recently-used completed entries", "Collections.sort(completedKeys, (left, right) ->"],
  ["in-flight decodes are not evicted", "if (!task.isDone()) continue;"],
  ["current decoded asset is protected during cache trimming", "if (protectedAsset.equals(key)) continue;"],
  ["prewarm checks selected profile before decoding each clip", "if (!profile.equals(activeProfile)) return;"],
  ["prewarm decodes only MP3 assets", 'name.toLowerCase(java.util.Locale.US).endsWith(".mp3")'],
  ["composed cache key includes app update timestamp", '"app-update:" + appUpdateTime']
], "RecordedVoiceComposer");

if (failed) process.exit(1);
console.log("PASS: all 10 recorded voice profiles and runtime regression checks passed.");
