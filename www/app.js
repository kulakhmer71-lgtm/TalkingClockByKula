
const timeDisplay = document.getElementById("timeDisplay");
const statusText = document.getElementById("statusText");
const speakNowBtn = document.getElementById("speakNowBtn");
const intervalBtn = document.getElementById("intervalBtn");
const chimeBtn = document.getElementById("chimeBtn");

const intervals = [60, 30, 15, 0];
let intervalIndex = 0;
let chimeEnabled = true;

function pad2(num) {
  return String(num).padStart(2, "0");
}

function getIntervalLabel(mins) {
  return mins === 0 ? "OFF" : `${mins}m`;
}

function getClockAlarmPlugin() {
  return window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.ClockAlarm
    ? window.Capacitor.Plugins.ClockAlarm
    : null;
}

async function syncNativeSchedule() {
  const plugin = getClockAlarmPlugin();
  const intervalMinutes = intervals[intervalIndex];
  if (plugin) {
    try {
      await plugin.setSchedule({
        intervalMinutes,
        chimeEnabled
      });
      statusText.textContent = `Scheduled: ${getIntervalLabel(intervalMinutes)}`;
    } catch (err) {
      statusText.textContent = "Schedule update failed";
    }
  } else {
    statusText.textContent = `Mode: ${getIntervalLabel(intervalMinutes)}`;
  }
}

function updateClockUI() {
  const now = new Date();
  const h = pad2(now.getHours());
  const m = pad2(now.getMinutes());
  const s = pad2(now.getSeconds());
  timeDisplay.textContent = `${h}:${m}:${s}`;
}

async function announceNow() {
  const plugin = getClockAlarmPlugin();
  if (plugin) {
    await plugin.speakNow({ chimeEnabled: false });
    return;
  }

  const now = new Date();
  const hStr = pad2(now.getHours());
  const mStr = pad2(now.getMinutes());
  const playlist = [
    "audio/prefix.mp3",
    `audio/hour_${hStr}.mp3`,
    "audio/connector.mp3",
    `audio/min_${mStr}.mp3`,
    "audio/suffix.mp3"
  ];

  for (const src of playlist) {
    await new Promise((resolve, reject) => {
      const audio = new Audio(src);
      audio.onended = () => resolve();
      audio.onerror = () => reject(new Error(`Failed: ${src}`));
      audio.play().catch(reject);
    });
  }
}

speakNowBtn.addEventListener("click", announceNow);

intervalBtn.addEventListener("click", async () => {
  intervalIndex = (intervalIndex + 1) % intervals.length;
  intervalBtn.textContent = `Auto Interval: ${getIntervalLabel(intervals[intervalIndex])}`;
  await syncNativeSchedule();
});

chimeBtn.addEventListener("click", async () => {
  chimeEnabled = !chimeEnabled;
  chimeBtn.textContent = `Pre-Chime: ${chimeEnabled ? "ON" : "OFF"}`;
  await syncNativeSchedule();
});

setInterval(updateClockUI, 1000);
updateClockUI();
setTimeout(syncNativeSchedule, 500);
