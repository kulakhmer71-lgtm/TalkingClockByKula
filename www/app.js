const timeDisplay = document.getElementById("timeDisplay");
const ampmDisplay = document.getElementById("ampmDisplay");
const statusText = document.getElementById("statusText");
const speakNowBtn = document.getElementById("speakNowBtn");
const intervalBtn = document.getElementById("intervalBtn");
const chimeBtn = document.getElementById("chimeBtn");
const formatBtn = document.getElementById("formatBtn");
const openSettingsBtn = document.getElementById("openSettingsBtn");
const closeSettingsBtn = document.getElementById("closeSettingsBtn");
const saveSettingsBtn = document.getElementById("saveSettingsBtn");
const settingsModal = document.getElementById("settingsModal");

const settingsTitle = document.getElementById("settingsTitle");
const langLabel = document.getElementById("langLabel");
const voiceLabel = document.getElementById("voiceLabel");
const formatLabel = document.getElementById("formatLabel");
const chimeLabel = document.getElementById("chimeLabel");
const alarmTimeLabel = document.getElementById("alarmTimeLabel");
const alarmStatusLabel = document.getElementById("alarmStatusLabel");

const languageSelect = document.getElementById("languageSelect");
const voiceProfileSelect = document.getElementById("voiceProfileSelect");
const timeFormatSelect = document.getElementById("timeFormatSelect");
const chimeSoundSelect = document.getElementById("chimeSoundSelect");
const alarmTimeInput = document.getElementById("alarmTimeInput");
const alarmEnabledSelect = document.getElementById("alarmEnabledSelect");
const testChimeBtn = document.getElementById("testChimeBtn");
const testBeatBtn = document.getElementById("testBeatBtn");

const i18n = {
  km: {
    ready: "ត្រៀមរួចរាល់",
    formatPrefix: "ទម្រង់៖",
    settingsBtn: "ការកំណត់",
    settingsTitle: "ការកំណត់ (Settings)",
    langLabel: "ភាសាផ្ទៃកម្មវិធី (UI Language)",
    voiceLabel: "សំឡេងអ្នកអាន (Voice)",
    voiceRose: "Rose (English)",
    formatLabel: "ទ្រង់ទ្រាយម៉ោង (12H / 24H)",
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
    intervalPrefix: "ប្រាប់ស្វ័យប្រវត្តិ៖",
    chimePrefix: "ជួងមុនអាន៖",
    on: "បើក",
    off: "បិទ",
    h24Label: "២៤ ម៉ោង",
    minsUnit: "នាទី"
  },
  en: {
    ready: "Ready",
    formatPrefix: "Format:",
    settingsBtn: "Settings",
    settingsTitle: "Settings",
    langLabel: "UI Language",
    voiceLabel: "Voice",
    voiceRose: "Rose (English)",
    formatLabel: "Clock Format (12H / 24H)",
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
    intervalPrefix: "Auto Interval:",
    chimePrefix: "Pre-Chime:",
    on: "ON",
    off: "OFF",
    h24Label: "24-HOUR",
    minsUnit: "m"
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

const savedLang = localStorage.getItem("talkingClock_lang");
const intervals = [60, 30, 15, 0];
let intervalIndex = 0;
let chimeEnabled = true;
let chimeSound = "chime1.mp3";
let timeFormat = "12h";
let language = savedLang === "en" || savedLang === "km" ? savedLang : detectSystemLanguage();
const voiceProfile = "rose";
let alarmEnabled = false;
let alarmTime = "07:00";

function pad2(num) {
  return String(num).padStart(2, "0");
}

function t() {
  return i18n[language] || i18n.km;
}

function getIntervalLabel(mins) {
  if (mins === 0) return t().off;
  return `${mins}${t().minsUnit}`;
}

function getClockAlarmPlugin() {
  return window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.ClockAlarm
    ? window.Capacitor.Plugins.ClockAlarm
    : null;
}

function applyLanguageUI() {
  const dict = t();
  document.title = "Talking Clock by kula";
  document.documentElement.lang = language;
  openSettingsBtn.textContent = dict.settingsBtn;
  settingsTitle.textContent = dict.settingsTitle;
  langLabel.textContent = dict.langLabel;
  voiceLabel.textContent = dict.voiceLabel;
  voiceProfileSelect.options[0].text = dict.voiceRose;

  formatLabel.textContent = dict.formatLabel;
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

  formatBtn.textContent = `${dict.formatPrefix} ${timeFormat === "12h" ? "12H" : "24H"}`;
  intervalBtn.textContent = `${dict.intervalPrefix} ${getIntervalLabel(intervals[intervalIndex])}`;
  chimeBtn.textContent = `${dict.chimePrefix} ${chimeEnabled ? dict.on : dict.off}`;

  languageSelect.value = language;
  voiceProfileSelect.value = voiceProfile;
  timeFormatSelect.value = timeFormat;
}

async function syncNativeSchedule() {
  const plugin = getClockAlarmPlugin();
  const intervalMinutes = intervals[intervalIndex];
  if (plugin) {
    try {
      await plugin.setSchedule({
        intervalMinutes,
        chimeEnabled,
        chimeSound,
        timeFormat,
        language,
        voiceProfile
      });
      statusText.textContent = `${t().intervalPrefix} ${getIntervalLabel(intervalMinutes)}`;
    } catch (err) {
      statusText.textContent = "Schedule update failed";
    }
  } else {
    statusText.textContent = `${t().intervalPrefix} ${getIntervalLabel(intervalMinutes)}`;
  }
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
  for (const src of playlist) {
    await new Promise((resolve, reject) => {
      const audio = new Audio(src);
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

intervalBtn.addEventListener("click", async () => {
  intervalIndex = (intervalIndex + 1) % intervals.length;
  applyLanguageUI();
  await syncNativeSchedule();
});

chimeBtn.addEventListener("click", async () => {
  chimeEnabled = !chimeEnabled;
  applyLanguageUI();
  await syncNativeSchedule();
});

formatBtn.addEventListener("click", async () => {
  timeFormat = timeFormat === "12h" ? "24h" : "12h";
  applyLanguageUI();
  updateClockUI();
  await syncNativeSchedule();
});

openSettingsBtn.addEventListener("click", () => {
  languageSelect.value = language;
  voiceProfileSelect.value = voiceProfile;
  timeFormatSelect.value = timeFormat;
  chimeSoundSelect.value = chimeSound;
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
  language = languageSelect.value === "en" ? "en" : "km";
  localStorage.setItem("talkingClock_lang", language);
  timeFormat = timeFormatSelect.value;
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
    : `${language === "km" ? "បានរក្សាទុក" : "Saved"} (${language.toUpperCase()}, Rose)`;
});

applyLanguageUI();
setInterval(updateClockUI, 1000);
updateClockUI();
setTimeout(syncNativeSchedule, 500);
