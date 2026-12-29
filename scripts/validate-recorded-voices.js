#!/usr/bin/env node
"use strict";

const fs = require("fs");
const path = require("path");

const root = path.join(process.cwd(), "android", "app", "src", "main", "assets", "audio", "voices");
const profiles = ["rose", "alan", "anne", "bernadette", "chris", "kymberli", "paula", "richard", "ryan", "taffy"];
const weekdays = ["monday.wav", "tuesday.wav", "wednesday.wav", "thursday.wav", "friday.wav", "saturday.wav", "sunday.wav"];
const months = ["january.wav", "february.wav", "march.wav", "april.wav", "may.wav", "june.wav", "july.wav", "august.wav", "september.wav", "october.wav", "november.wav", "december.wav"];
const ordinals = ["first.wav", "second.wav", "third.wav", "fourth.wav", "fifth.wav", "sixth.wav", "seventh.wav", "eighth.wav", "ninth.wav", "tenth.wav", "eleventh.wav", "twelfth.wav", "thirteenth.wav", "fourteenth.wav", "fifteenth.wav", "sixteenth.wav", "seventeenth.wav", "eighteenth.wav", "nineteenth.wav", "twentieth.wav", "twentyfirst.wav", "twentysecond.wav", "twentythird.wav", "twentyfourth.wav", "twentyfifth.wav", "twentysixth.wav", "twentyseventh.wav", "twentyeighth.wav", "twentyninth.wav", "thirtieth.wav", "thirtyfirst.wav"];
const required = [
  ...Array.from({ length: 60 }, (_, n) => n + ".wav"),
  "thousand.wav", "today is.wav", "the date is.wav", "the time is.wav",
  "hours.wav", "minutes.wav", "on.wav", "o'clock.wav", "oh.wav", "am.wav", "pm.wav",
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
  const wavFiles = fs.readdirSync(folder).filter(name => name.toLowerCase().endsWith(".wav"));
  const files = new Set(wavFiles);
  const lowerNames = new Map(wavFiles.map(name => [name.toLowerCase(), name]));
  const missing = required.filter(name => !files.has(name));
  const wrongCase = required.filter(name => !files.has(name) && lowerNames.has(name.toLowerCase()))
    .map(name => name + " (found as " + lowerNames.get(name.toLowerCase()) + ")");
  const emptyFiles = wavFiles.filter(name => {
    try { return fs.statSync(path.join(folder, name)).size === 0; }
    catch (_) { return true; }
  });
  const invalidwavFiles = wavFiles.filter(name => {
    try {
      const fd = fs.openSync(path.join(folder, name), "r");
      try {
        const header = Buffer.alloc(12);
        const bytesRead = fs.readSync(fd, header, 0, header.length, 0);
        return bytesRead !== 12
          || header.toString("ascii", 0, 4) !== "RIFF"
          || header.toString("ascii", 8, 12) !== "WAVE";
      } finally {
        fs.closeSync(fd);
      }
    } catch (_) {
      return true;
    }
  });
  const forbiddenHundred = wavFiles.filter(name => name.toLowerCase() === "hundred.wav");
  if (forbiddenHundred.length) {
    console.error("FAIL " + profile + ": forbidden hundred.wav is present (" + forbiddenHundred.join(", ") + ")");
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
    console.error("FAIL " + profile + ": empty wav files: " + emptyFiles.join(", "));
    failed = true;
  }
  if (invalidwavFiles.length) {
    console.error("FAIL " + profile + ": files without a valid RIFF/WAVE header: " + invalidwavFiles.join(", "));
    failed = true;
  }
  if (!missing.length && !wrongCase.length && !emptyFiles.length && !invalidwavFiles.length && !forbiddenHundred.length) {
    console.log("PASS " + profile + ": " + wavFiles.length + " wav files passed frame-header checks; core time/date/year assets complete; no hundred.wav");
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
  ["year remainder built from selected voice number clip", 'items.add(voiceFolder + "/" + remainder + ".wav")'],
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
  ["12-hour AM and PM recordings are selected", 'String amPm = (rawHour >= 12) ? "pm.wav" : "am.wav";'],
  ["minute recording is appended to the time queue", 'items.add(voiceFolder + "/" + minute + ".wav");']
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
  ["only existing time-is phrase offered", 'hasVoicePhrase("the time is.wav")'],
  ["only existing it-is phrase offered", 'hasVoicePhrase("it is.wav")'],
  ["only existing it-is-now phrase offered", 'hasVoicePhrase("itIsNow.wav")'],
  ["only existing its phrase offered", 'hasVoicePhrase("its.wav")'],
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
  ["prewarm decodes only wav assets", 'name.toLowerCase(java.util.Locale.US).endsWith(".wav")'],
  ["composed cache key includes app update timestamp", '"app-update:" + appUpdateTime']
], "RecordedVoiceComposer");

if (failed) process.exit(1);
console.log("PASS: all 10 recorded voice profiles and runtime regression checks passed.");
