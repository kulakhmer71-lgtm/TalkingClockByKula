const timeDisplay = document.getElementById("timeDisplay");
const ampmDisplay = document.getElementById("ampmDisplay");
const statusText = document.getElementById("statusText");
const speakNowBtn = document.getElementById("speakNowBtn");
const volumeSelect = document.getElementById("volumeSelect");
const intervalSelect = document.getElementById("intervalSelect");
const chimeToggleBtn = document.getElementById("chimeToggleBtn");
const formatBtn = document.getElementById("formatBtn");
const openSettingsBtn = document.getElementById("openSettingsBtn");
const closeSettingsBtn = document.getElementById("closeSettingsBtn");
const saveSettingsBtn = document.getElementById("saveSettingsBtn");
const settingsModal = document.getElementById("settingsModal");

const volumeSettingLabel = document.getElementById("volumeSettingLabel");
const intervalSettingLabel = document.getElementById("intervalSettingLabel");
const settingsTitle = document.getElementById("settingsTitle");
const langLabel = document.getElementById("langLabel");
const voiceLabel = document.getElementById("voiceLabel");
const formatLabel = document.getElementById("formatLabel");
const windowModeLabel = document.getElementById("windowModeLabel");
const windowHoursRow = document.getElementById("windowHoursRow");
const startHourLabel = document.getElementById("startHourLabel");
const endHourLabel = document.getElementById("endHourLabel");
const chimeLabel = document.getElementById("chimeLabel");
const alarmTimeLabel = document.getElementById("alarmTimeLabel");
const alarmStatusLabel = document.getElementById("alarmStatusLabel");

const languageSelect = document.getElementById("languageSelect");
const voiceProfileSelect = document.getElementById("voiceProfileSelect");
const timeFormatSelect = document.getElementById("timeFormatSelect");
const activeWindowSelect = document.getElementById("activeWindowSelect");
const startHourSelect = document.getElementById("startHourSelect");
const endHourSelect = document.getElementById("endHourSelect");
const chimeSoundSelect = document.getElementById("chimeSoundSelect");
const alarmTimeInput = document.getElementById("alarmTimeInput");
const alarmEnabledSelect = document.getElementById("alarmEnabledSelect");
const testChimeBtn = document.getElementById("testChimeBtn");
const testBeatBtn = document.getElementById("testBeatBtn");

const i18n = {
  km: {
    ready: "ត្រៀមរួចរាល់",
    volumeSettingLabel: "កម្រិតសំឡេងកម្មវិធី (5% - 100%)",
    volPrefix: "សំឡេង៖",
    intervalSettingLabel: "ជ្រើសរើសនាទីប្រាប់ម៉ោង",
    minsOption: "នាទី",
    offOption: "បិទ (OFF)",
    settingsBtn: "ការកំណត់",
    settingsTitle: "ការកំណត់ (Settings)",
    langLabel: "ភាសាផ្ទៃកម្មវិធី (UI Language)",
    voiceLabel: "សំឡេងអ្នកអាន (Voice)",
    voiceRose: "Rose (English)",
    formatLabel: "ទ្រង់ទ្រាយម៉ោង (12H / 24H)",
    windowModeLabel: "កំណត់ម៉ោងអាន (ចាប់ពីម៉ោង - ដល់ម៉ោង)",
    windowAll24: "អានពេញ 24 ម៉ោង (All 24 Hours)",
    windowCustom: "កំណត់ចន្លោះម៉ោង (Custom Start - End)",
    startHourLabel: "ចាប់ពីម៉ោង",
    endHourLabel: "ដល់ម៉ោង",
    chimeLabel: "ជ្រើសរើសសំឡេងជួង (៣ ជម្រើស)",
    testChime: "សាកសំឡេងជួង",
    alarmTimeLabel: "ម៉ោងរោទ៍ (សំឡេងប៊ីត៖ alarm_beat.mp3)",
    alarmStatusLabel: "ស្ថានភាពម៉ោងរោទ៍",
    alarmOff: "បិទម៉ោងរោទ៍ (OFF)",
    alarmOn: "បើកម៉ោងរោទ៍ (ON)",
    testBeat: "សាកសំឡេងប៊ីត",
    closeBtn: "បិទ",
    saveBtn: "រក្សាទុក",
    speakBtn: "ប្រាប់ម៉ោងឥឡូវ",
    intervalPrefix: "ប្រាប់រៀងរាល់៖",
    chimePrefix: "ជួងមុនអាន៖",
    on: "បើក",
    off: "បិទ",
    h24Label: "២៤ ម៉ោង"
  },
  en: {
    ready: "Ready",
    volumeSettingLabel: "App Volume (5% - 100%)",
    volPrefix: "Vol:",
    intervalSettingLabel: "Announcement Interval",
    minsOption: "m",
    offOption: "OFF",
    settingsBtn: "Settings",
    settingsTitle: "Settings",
    langLabel: "UI Language",
    voiceLabel: "Voice",
    voiceRose: "Rose (English)",
    formatLabel: "Clock Format (12H / 24H)",
    windowModeLabel: "Active Speaking Window (Start - End)",
    windowAll24: "All 24 Hours",
    windowCustom: "Custom Start - End Hour",
    startHourLabel: "Start Hour",
    endHourLabel: "End Hour",
    chimeLabel: "Pre-Chime Sound (3 Choices)",
    testChime: "Test Chime",
    alarmTimeLabel: "Alarm Time (Beat Sound: alarm_beat.mp3)",
    alarmStatusLabel: "Alarm Status",
    alarmOff: "Alarm OFF",
    alarmOn: "Alarm ON",
    testBeat: "Test Beat",
    closeBtn: "Close",
    saveBtn: "Save",
    speakBtn: "ANNOUNCE TIME",
    intervalPrefix: "Every:",
    chimePrefix: "Pre-Chime:",
    on: "ON",
    off: "OFF",
    h24Label: "24-HOUR"
  }
};

function detectSystemLanguage() {
  try {
    const sysLang = (navigator.language || (navigator.languages && navigator.languages[0]) || "km").toLowerCase();
    return sysLang.startsWith("en") ? "en" : "km";
  } catch (e) {
    return "km";
  }
}

function pad2(num) {
  return String(num).padStart(2, "0");
}

function formatHourOption(h24) {
  const h12 = h24 % 12 === 0 ? 12 : h24 % 12;
  const suffix = h24 >= 12 ? "PM" : "AM";
  return `${pad2(h24)}:00 (${pad2(h12)}:00 ${suffix})`;
}

function populateHourSelects() {
  startHourSelect.innerHTML = "";
  endHourSelect.innerHTML = "";
  for (let h = 0; h < 24; h++) {
    const optStart = document.createElement("option");
    optStart.value = String(h);
    optStart.textContent = formatHourOption(h);
    startHourSelect.appendChild(optStart);

    const optEnd = document.createElement("option");
    optEnd.value = String(h);
    optEnd.textContent = formatHourOption(h);
    endHourSelect.appendChild(optEnd);
  }
}

function populateVolumeSelect() {
  volumeSelect.innerHTML = "";
  for (let v = 5; v <= 100; v += 5) {
    const opt = document.createElement("option");
    opt.value = String(v);
    opt.textContent = `${v}%`;
    volumeSelect.appendChild(opt);
  }
}

populateHourSelects();
populateVolumeSelect();

const savedLang = localStorage.getItem("talkingClock_lang");
let appVolumePercent = 100;
let intervalMinutes = 60;
let chimeEnabled = true;
let chimeSound = "chime1.mp3";
let timeFormat = "12h";
let language = savedLang === "en" || savedLang === "km" ? savedLang : detectSystemLanguage();
const voiceProfile = "rose";
let activeWindowEnabled = false;
let startHour = 5;
let endHour = 23;
let alarmEnabled = false;
let alarmTime = "07:00";

function t() {
  return i18n[language] || i18n.km;
}

function getClockAlarmPlugin() {
  return window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.ClockAlarm
    ? window.Capacitor.Plugins.ClockAlarm
    : null;
}

function refreshIntervalDropdownLabels() {
  const dict = t();
  const minsVals = [15, 30, 45, 60];
  for (let i = 0; i < minsVals.length; i++) {
    intervalSelect.options[i].text = `${minsVals[i]} ${dict.minsOption}`;
  }
  intervalSelect.options[4].text = dict.offOption;
  intervalSelect.value = String(intervalMinutes);
}

function refreshChimeToggleLabel() {
  const dict = t();
  chimeToggleBtn.textContent = `${dict.chimePrefix} ${chimeEnabled ? dict.on : dict.off}`;
}

function toggleWindowHoursVisibility() {
  windowHoursRow.style.display = activeWindowSelect.value === "true" ? "block" : "none";
}

function applyLanguageUI() {
  const dict = t();
  document.title = "Talking Clock by kula";
  document.documentElement.lang = language;
  volumeSettingLabel.textContent = dict.volumeSettingLabel;
  intervalSettingLabel.textContent = dict.intervalSettingLabel;
  openSettingsBtn.textContent = dict.settingsBtn;
  settingsTitle.textContent = dict.settingsTitle;
  langLabel.textContent = dict.langLabel;
  voiceLabel.textContent = dict.voiceLabel;
  voiceProfileSelect.options[0].text = dict.voiceRose;
  formatLabel.textContent = dict.formatLabel;
  windowModeLabel.textContent = dict.windowModeLabel;
  activeWindowSelect.options[0].text = dict.windowAll24;
  activeWindowSelect.options[1].text = dict.windowCustom;
  startHourLabel.textContent = dict.startHourLabel;
  endHourLabel.textContent = dict.endHourLabel;
  chimeLabel.textContent = dict.chimeLabel;
  testChimeBtn.textContent = dict.testChime;
  alarmTimeLabel.textContent = dict.alarmTimeLabel;
  alarmStatusLabel.textContent = dict.alarmStatusLabel;
  alarmEnabledSelect.options[0].text = dict.alarmOff;
  alarmEnabledSelect.options[1].text = dict.alarmOn;
  testBeatBtn.textContent = dict.testBeat;
  closeSettingsBtn.textContent = dict.closeBtn;
  saveSettingsBtn.textContent = dict.saveBtn;
  speakNowBtn.textContent = dict.speakBtn;

  formatBtn.textContent = timeFormat === "12h" ? "12H" : "24H";
  refreshChimeToggleLabel();
  refreshIntervalDropdownLabels();

  volumeSelect.value = String(appVolumePercent);
  languageSelect.value = language;
  voiceProfileSelect.value = voiceProfile;
  timeFormatSelect.value = timeFormat;
}

function getStatusSummary() {
  const dict = t();
  const base = intervalMinutes === 0
    ? `${dict.intervalPrefix} ${dict.off}`
    : `${dict.intervalPrefix} ${intervalMinutes} ${dict.minsOption}`;

  const volPart = `${dict.volPrefix} ${appVolumePercent}%`;
  if (activeWindowEnabled) {
    return `${base} • ${volPart} (${pad2(startHour)}:00-${pad2(endHour)}:00)`;
  }
  return `${base} • ${volPart}`;
}

async function syncNativeSchedule() {
  const plugin = getClockAlarmPlugin();
  if (plugin) {
    try {
      await plugin.setSchedule({
        intervalMinutes,
        chimeEnabled,
        chimeSound,
        timeFormat,
        language,
        voiceProfile,
        activeWindowEnabled,
        startHour,
        endHour,
        appVolumePercent
      });
    } catch (err) {
      statusText.textContent = "Schedule update failed";
      return;
    }
  }
  statusText.textContent = getStatusSummary();
}

async function syncCustomAlarm() {
  const plugin = getClockAlarmPlugin();
  const parts = (alarmTime || "07:00").split(":");
  const hour = parseInt(parts[0] || "7", 10);
  const minute = parseInt(parts[1] || "0", 10);

  if (plugin) {
    try {
      await plugin.setCustomAlarm({
        enabled: alarmEnabled,
        hour,
        minute
      });
    } catch (err) {
      statusText.textContent = "Alarm update failed";
    }
  }
}

function updateClockUI() {
  const now = new Date();
  const rawH = now.getHours();
  const m = pad2(now.getMinutes());
  const s = pad2(now.getSeconds());

  if (timeFormat === "12h") {
    const ampm = rawH >= 12 ? "PM" : "AM";
    const h12 = rawH % 12 === 0 ? 12 : rawH % 12;
    timeDisplay.textContent = `${pad2(h12)}:${m}:${s}`;
    ampmDisplay.textContent = ampm;
  } else {
    timeDisplay.textContent = `${pad2(rawH)}:${m}:${s}`;
    ampmDisplay.textContent = t().h24Label;
  }
}

async function playAudioList(playlist) {
  const gain = Math.max(0.05, Math.min(1, appVolumePercent / 100));
  for (const src of playlist) {
    await new Promise((resolve, reject) => {
      const audio = new Audio(src);
      audio.volume = gain;
      audio.onended = () => resolve();
      audio.onerror = () => reject(new Error(`Failed: ${src}`));
      audio.play().catch(reject);
    });
  }
}

async function announceNow() {
  const plugin = getClockAlarmPlugin();
  if (plugin) {
    await plugin.speakNow({ chimeEnabled: false });
    return;
  }

  const now = new Date();
  const rawH = now.getHours();
  const mStr = pad2(now.getMinutes());
  const baseFolder = "audio/en/rose";

  let spokenH = rawH;
  let amPmFile = null;

  if (timeFormat === "12h") {
    amPmFile = rawH >= 12 ? `${baseFolder}/pm.mp3` : `${baseFolder}/am.mp3`;
    const h12 = rawH % 12 === 0 ? 12 : rawH % 12;
    spokenH = h12;
  }

  const playlist = [
    `${baseFolder}/prefix.mp3`,
    `${baseFolder}/hour_${pad2(spokenH)}.mp3`,
    `${baseFolder}/connector.mp3`,
    `${baseFolder}/min_${mStr}.mp3`
  ];
  if (amPmFile) playlist.push(amPmFile);
  playlist.push(`${baseFolder}/suffix.mp3`);

  await playAudioList(playlist);
}

async function testSelectedChime() {
  const selectedFile = chimeSoundSelect.value || chimeSound || "chime1.mp3";
  const plugin = getClockAlarmPlugin();
  if (plugin && typeof plugin.testChime === "function") {
    await plugin.testChime({ chimeSound: selectedFile });
    return;
  }
  await playAudioList([`audio/${selectedFile}`]);
}

async function testBeatSound() {
  const plugin = getClockAlarmPlugin();
  if (plugin && typeof plugin.testAlarmBeat === "function") {
    await plugin.testAlarmBeat();
    return;
  }
  await playAudioList(["audio/alarm_beat.mp3"]);
}

speakNowBtn.addEventListener("click", announceNow);

chimeToggleBtn.addEventListener("click", () => {
  chimeEnabled = !chimeEnabled;
  refreshChimeToggleLabel();
});

formatBtn.addEventListener("click", async () => {
  timeFormat = timeFormat === "12h" ? "24h" : "12h";
  applyLanguageUI();
  updateClockUI();
  await syncNativeSchedule();
});

activeWindowSelect.addEventListener("change", toggleWindowHoursVisibility);

openSettingsBtn.addEventListener("click", () => {
  volumeSelect.value = String(appVolumePercent);
  intervalSelect.value = String(intervalMinutes);
  languageSelect.value = language;
  voiceProfileSelect.value = voiceProfile;
  timeFormatSelect.value = timeFormat;
  activeWindowSelect.value = String(activeWindowEnabled);
  startHourSelect.value = String(startHour);
  endHourSelect.value = String(endHour);
  toggleWindowHoursVisibility();
  chimeSoundSelect.value = chimeSound;
  refreshChimeToggleLabel();
  alarmTimeInput.value = alarmTime;
  alarmEnabledSelect.value = String(alarmEnabled);
  settingsModal.style.display = "block";
});

closeSettingsBtn.addEventListener("click", () => {
  settingsModal.style.display = "none";
});

testChimeBtn.addEventListener("click", testSelectedChime);
testBeatBtn.addEventListener("click", testBeatSound);

saveSettingsBtn.addEventListener("click", async () => {
  appVolumePercent = parseInt(volumeSelect.value || "100", 10);
  intervalMinutes = parseInt(intervalSelect.value || "60", 10);
  language = languageSelect.value === "en" ? "en" : "km";
  localStorage.setItem("talkingClock_lang", language);
  timeFormat = timeFormatSelect.value;
  activeWindowEnabled = activeWindowSelect.value === "true";
  startHour = parseInt(startHourSelect.value || "0", 10);
  endHour = parseInt(endHourSelect.value || "23", 10);
  chimeSound = chimeSoundSelect.value;
  alarmTime = alarmTimeInput.value || "07:00";
  alarmEnabled = alarmEnabledSelect.value === "true";

  applyLanguageUI();
  updateClockUI();
  await syncNativeSchedule();
  await syncCustomAlarm();

  settingsModal.style.display = "none";
  statusText.textContent = alarmEnabled
    ? `${language === "km" ? "ម៉ោងរោទ៍បើក៖" : "Alarm ON:"} ${alarmTime}`
    : getStatusSummary();
});

applyLanguageUI();
setInterval(updateClockUI, 1000);
updateClockUI();
setTimeout(syncNativeSchedule, 500);
