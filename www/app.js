const mainScreen = document.getElementById("mainScreen");
const settingsScreen = document.getElementById("settingsScreen");
const backBtn = document.getElementById("backBtn");

const timeDisplay = document.getElementById("timeDisplay");
const ampmDisplay = document.getElementById("ampmDisplay");
const statusText = document.getElementById("statusText");
const speakNowBtn = document.getElementById("speakNowBtn");
const volumeSelect = document.getElementById("volumeSelect");
const intervalSelect = document.getElementById("intervalSelect");
const chimeEnabledSelect = document.getElementById("chimeEnabledSelect");
const openSettingsBtn = document.getElementById("openSettingsBtn");
const closeSettingsBtn = document.getElementById("closeSettingsBtn");
const saveSettingsBtn = document.getElementById("saveSettingsBtn");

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
const chimeStateLabel = document.getElementById("chimeStateLabel");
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
const alarmTimeSelect = document.getElementById("alarmTimeSelect");
const alarmEnabledSelect = document.getElementById("alarmEnabledSelect");
const testChimeBtn = document.getElementById("testChimeBtn");
const testBeatBtn = document.getElementById("testBeatBtn");

const i18n = {
  en: {
    ready: "Ready",
    volumeSettingLabel: "App Volume (5% - 100%)",
    volPrefix: "Vol:",
    intervalSettingLabel: "Announcement Interval",
    minsOption: "min",
    offOption: "OFF",
    settingsBtn: "Settings",
    backBtn: "Back",
    settingsTitle: "Settings",
    langLabel: "Language",
    voiceLabel: "Voice",
    voiceRose: "Rose",
    formatLabel: "Time Format",
    format12h: "12 Hours (AM / PM)",
    format24h: "24 Hours",
    windowModeLabel: "Active Window",
    windowAll24: "24 Hours",
    windowCustom: "Custom Range",
    startHourLabel: "Start Hour",
    endHourLabel: "End Hour",
    chimeStateLabel: "Pre-Chime",
    chimeLabel: "Chime Sound",
    chime1: "Chime 1",
    chime2: "Chime 2",
    chime3: "Chime 3",
    testChime: "Test Chime",
    alarmTimeLabel: "Alarm Time",
    alarmStatusLabel: "Alarm",
    alarmOff: "OFF",
    alarmOn: "ON",
    testBeat: "Test Beat",
    closeBtn: "Cancel",
    saveBtn: "Save",
    speakBtn: "ANNOUNCE TIME",
    intervalPrefix: "Every:",
    on: "ON",
    off: "OFF",
    h24Label: "24H",
    alarmActivePrefix: "Alarm ON:"
  },
  km: {
    ready: "ត្រៀមរួចរាល់",
    volumeSettingLabel: "កម្រិតសំឡេងកម្មវិធី (5% - 100%)",
    volPrefix: "សំឡេង៖",
    intervalSettingLabel: "រយៈពេលប្រាប់ម៉ោង",
    minsOption: "នាទី",
    offOption: "បិទ",
    settingsBtn: "ការកំណត់",
    backBtn: "ត្រឡប់",
    settingsTitle: "ការកំណត់",
    langLabel: "ភាសា",
    voiceLabel: "សំឡេងអ្នកអាន",
    voiceRose: "Rose",
    formatLabel: "ទម្រង់ម៉ោង",
    format12h: "12 ម៉ោង (AM / PM)",
    format24h: "24 ម៉ោង",
    windowModeLabel: "ចន្លោះម៉ោងអាន",
    windowAll24: "ពេញ 24 ម៉ោង",
    windowCustom: "កំណត់ម៉ោងផ្ទាល់ខ្លួន",
    startHourLabel: "ចាប់ពីម៉ោង",
    endHourLabel: "ដល់ម៉ោង",
    chimeStateLabel: "ជួងមុនអាន",
    chimeLabel: "សំឡេងជួង",
    chime1: "ជួងទី ១",
    chime2: "ជួងទី ២",
    chime3: "ជួងទី ៣",
    testChime: "សាកសំឡេងជួង",
    alarmTimeLabel: "ម៉ោងរោទ៍",
    alarmStatusLabel: "ម៉ោងរោទ៍",
    alarmOff: "បិទ",
    alarmOn: "បើក",
    testBeat: "សាកសំឡេងប៊ីត",
    closeBtn: "បោះបង់",
    saveBtn: "រក្សាទុក",
    speakBtn: "ប្រាប់ម៉ោងឥឡូវ",
    intervalPrefix: "រៀងរាល់៖",
    on: "បើក",
    off: "បិទ",
    h24Label: "24H",
    alarmActivePrefix: "ម៉ោងរោទ៍បើក៖"
  }
};

function detectSystemLanguage() {
  try {
    const sysLang = (navigator.language || (navigator.languages && navigator.languages[0]) || "en").toLowerCase();
    return sysLang.startsWith("km") ? "km" : "en";
  } catch (e) {
    return "en";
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

function populateAlarmTimeSelect() {
  alarmTimeSelect.innerHTML = "";
  for (let h = 0; h < 24; h++) {
    for (let m = 0; m < 60; m += 5) {
      const val = `${pad2(h)}:${pad2(m)}`;
      const h12 = h % 12 === 0 ? 12 : h % 12;
      const suffix = h >= 12 ? "PM" : "AM";
      const opt = document.createElement("option");
      opt.value = val;
      opt.textContent = `${h12}:${pad2(m)} ${suffix} (${val})`;
      alarmTimeSelect.appendChild(opt);
    }
  }
}

populateHourSelects();
populateVolumeSelect();
populateAlarmTimeSelect();

const savedLang = localStorage.getItem("talkingClock_lang");
let appVolumePercent = 50;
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
  return i18n[language] || i18n.en;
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
  backBtn.textContent = dict.backBtn;
  settingsTitle.textContent = dict.settingsTitle;
  langLabel.textContent = dict.langLabel;
  voiceLabel.textContent = dict.voiceLabel;
  voiceProfileSelect.options[0].text = dict.voiceRose;

  formatLabel.textContent = dict.formatLabel;
  timeFormatSelect.options[0].text = dict.format12h;
  timeFormatSelect.options[1].text = dict.format24h;

  windowModeLabel.textContent = dict.windowModeLabel;
  activeWindowSelect.options[0].text = dict.windowAll24;
  activeWindowSelect.options[1].text = dict.windowCustom;

  startHourLabel.textContent = dict.startHourLabel;
  endHourLabel.textContent = dict.endHourLabel;

  chimeStateLabel.textContent = dict.chimeStateLabel;
  chimeEnabledSelect.options[0].text = dict.on;
  chimeEnabledSelect.options[1].text = dict.off;

  chimeLabel.textContent = dict.chimeLabel;
  chimeSoundSelect.options[0].text = dict.chime1;
  chimeSoundSelect.options[1].text = dict.chime2;
  chimeSoundSelect.options[2].text = dict.chime3;
  testChimeBtn.textContent = dict.testChime;

  alarmTimeLabel.textContent = dict.alarmTimeLabel;
  alarmStatusLabel.textContent = dict.alarmStatusLabel;
  alarmEnabledSelect.options[0].text = dict.alarmOff;
  alarmEnabledSelect.options[1].text = dict.alarmOn;
  testBeatBtn.textContent = dict.testBeat;

  closeSettingsBtn.textContent = dict.closeBtn;
  saveSettingsBtn.textContent = dict.saveBtn;
  speakNowBtn.textContent = dict.speakBtn;

  refreshIntervalDropdownLabels();

  volumeSelect.value = String(appVolumePercent);
  chimeEnabledSelect.value = String(chimeEnabled);
  languageSelect.value = language;
  voiceProfileSelect.value = voiceProfile;
  timeFormatSelect.value = timeFormat;
  alarmTimeSelect.value = alarmTime;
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
      statusText.textContent = language === "km" ? "កំណត់កាលវិភាគមិនបាន" : "Schedule update failed";
      return;
    }
  }
  statusText.textContent = alarmEnabled
    ? `${t().alarmActivePrefix} ${alarmTime}`
    : getStatusSummary();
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
      statusText.textContent = language === "km" ? "កំណត់ម៉ោងរោទ៍មិនបាន" : "Alarm update failed";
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

function showSettingsScreen() {
  volumeSelect.value = String(appVolumePercent);
  intervalSelect.value = String(intervalMinutes);
  languageSelect.value = language;
  voiceProfileSelect.value = voiceProfile;
  timeFormatSelect.value = timeFormat;
  activeWindowSelect.value = String(activeWindowEnabled);
  startHourSelect.value = String(startHour);
  endHourSelect.value = String(endHour);
  toggleWindowHoursVisibility();
  chimeEnabledSelect.value = String(chimeEnabled);
  chimeSoundSelect.value = chimeSound;
  alarmTimeSelect.value = alarmTime;
  alarmEnabledSelect.value = String(alarmEnabled);

  mainScreen.style.display = "none";
  settingsScreen.style.display = "block";
  window.scrollTo(0, 0);
}

function showMainScreen() {
  settingsScreen.style.display = "none";
  mainScreen.style.display = "flex";
  window.scrollTo(0, 0);
}

speakNowBtn.addEventListener("click", announceNow);
activeWindowSelect.addEventListener("change", toggleWindowHoursVisibility);
openSettingsBtn.addEventListener("click", showSettingsScreen);
backBtn.addEventListener("click", showMainScreen);
closeSettingsBtn.addEventListener("click", showMainScreen);
testChimeBtn.addEventListener("click", testSelectedChime);
testBeatBtn.addEventListener("click", testBeatSound);

saveSettingsBtn.addEventListener("click", async () => {
  appVolumePercent = parseInt(volumeSelect.value || "50", 10);
  intervalMinutes = parseInt(intervalSelect.value || "60", 10);
  language = languageSelect.value === "km" ? "km" : "en";
  localStorage.setItem("talkingClock_lang", language);
  timeFormat = timeFormatSelect.value;
  activeWindowEnabled = activeWindowSelect.value === "true";
  startHour = parseInt(startHourSelect.value || "0", 10);
  endHour = parseInt(endHourSelect.value || "23", 10);
  chimeEnabled = chimeEnabledSelect.value === "true";
  chimeSound = chimeSoundSelect.value;
  alarmTime = alarmTimeSelect.value || "07:00";
  alarmEnabled = alarmEnabledSelect.value === "true";

  applyLanguageUI();
  updateClockUI();
  await syncNativeSchedule();
  await syncCustomAlarm();

  showMainScreen();
  statusText.textContent = alarmEnabled
    ? `${t().alarmActivePrefix} ${alarmTime}`
    : getStatusSummary();
});

applyLanguageUI();
setInterval(updateClockUI, 1000);
updateClockUI();
setTimeout(syncNativeSchedule, 500);
