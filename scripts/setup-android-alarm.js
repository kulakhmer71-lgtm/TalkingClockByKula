const fs = require("fs");
const path = require("path");

const pkgName = "com.kula.talkingclock";
const appDisplayName = "Kula Time Assistant";
// Keep these defaults aligned with the release workflow in .github/workflows/build-apk.yml.
const appVersionCode = 38;
const appVersionName = "1.28";

function findFilesByName(dir, targetName, results = []) {
  if (!fs.existsSync(dir)) return results;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      findFilesByName(fullPath, targetName, results);
    } else if (entry.name === targetName) {
      results.push(fullPath);
    }
  }
  return results;
}

function getPackageFromJavaPath(javaFilePath, javaRoot) {
  const relDir = path.relative(javaRoot, path.dirname(javaFilePath));
  if (!relDir || relDir.startsWith("..")) return pkgName;
  return relDir.split(path.sep).join(".");
}

const srcMainActivityPath = path.join("android-native", "MainActivity.java");
const javaRoot = path.join("android", "app", "src", "main", "java");
fs.mkdirSync(javaRoot, { recursive: true });

if (fs.existsSync(srcMainActivityPath)) {
  const rawMainActivity = fs.readFileSync(srcMainActivityPath, "utf8");
  const existingMainActivities = findFilesByName(javaRoot, "MainActivity.java");
  const targetPath = path.join(javaRoot, "com", "kula", "talkingclock", "MainActivity.java");

  // Remove any generated or stale MainActivity copies from the previous package.
  for (const existingPath of existingMainActivities) {
    if (path.resolve(existingPath) !== path.resolve(targetPath)) {
      fs.rmSync(existingPath, { force: true });
    }
  }

  fs.mkdirSync(path.dirname(targetPath), { recursive: true });
  const customized = rawMainActivity.replace(
    /^package\\s+[a-zA-Z0-9_.]+\\s*;/m,
    `package ${pkgName};`
  );
  fs.writeFileSync(targetPath, customized, "utf8");
  console.log(`Injected MainActivity into: ${targetPath} (package ${pkgName})`);
}

const javaDir = path.join(javaRoot, "com", "kula", "talkingclock");
fs.mkdirSync(javaDir, { recursive: true });

for (const file of ["ClockAlarmReceiver.java", "KhmerObservanceReminder.java", "WelcomeSpeech.java", "VolumeShortcutAccessibilityService.java"]) {
  const srcJava = path.join("android-native", file);
  if (fs.existsSync(srcJava)) {
    fs.copyFileSync(srcJava, path.join(javaDir, file));
  }
}

const khmerCalendarSourceRoot = path.join("android-native", "khmer-calendar-lib", "src", "main", "java");
function copyKhmerCalendarSources(sourceDir, targetRoot) {
  if (!fs.existsSync(sourceDir)) return;
  for (const entry of fs.readdirSync(sourceDir, { withFileTypes: true })) {
    const sourcePath = path.join(sourceDir, entry.name);
    if (entry.isDirectory()) {
      copyKhmerCalendarSources(sourcePath, targetRoot);
    } else if (entry.isFile() && entry.name.endsWith(".java")) {
      const relativePath = path.relative(khmerCalendarSourceRoot, sourcePath);
      const targetPath = path.join(targetRoot, relativePath);
      fs.mkdirSync(path.dirname(targetPath), { recursive: true });
      fs.copyFileSync(sourcePath, targetPath);
    }
  }
}
copyKhmerCalendarSources(khmerCalendarSourceRoot, javaRoot);
const khmerCalendarEngineSource = path.join("android-native", "KhmerCalendarEngine.java");
if (fs.existsSync(khmerCalendarEngineSource)) {
  fs.copyFileSync(khmerCalendarEngineSource, path.join(javaDir, "KhmerCalendarEngine.java"));
}

const shortcutXmlSource = path.join("android-native", "res", "xml", "volume_shortcut_accessibility_service.xml");
const shortcutXmlTarget = path.join("android", "app", "src", "main", "res", "xml", "volume_shortcut_accessibility_service.xml");
if (fs.existsSync(shortcutXmlSource)) {
  fs.mkdirSync(path.dirname(shortcutXmlTarget), { recursive: true });
  fs.copyFileSync(shortcutXmlSource, shortcutXmlTarget);
}

const stringsPath = path.join("android", "app", "src", "main", "res", "values", "strings.xml");
if (fs.existsSync(stringsPath)) {
  let stringsXml = fs.readFileSync(stringsPath, "utf8");
  stringsXml = stringsXml.replace(
    /<string name="app_name">[^<]*<\/string>/,
    `<string name="app_name">${appDisplayName}</string>`
  );
  stringsXml = stringsXml.replace(
    /<string name="title_activity_main">[^<]*<\/string>/,
    `<string name="title_activity_main">${appDisplayName}</string>`
  );
  if (!stringsXml.includes('name="volume_shortcut_accessibility_description"')) {
    stringsXml = stringsXml.replace(
      /<\/resources>/,
      '    <string name="volume_shortcut_accessibility_description">Detects configured double or triple volume button presses for Talking Clock announcements. Volume buttons continue to control device volume.</string>\n</resources>'
    );
  }
  fs.writeFileSync(stringsPath, stringsXml, "utf8");
}

const manifestPath = path.join("android", "app", "src", "main", "AndroidManifest.xml");
if (fs.existsSync(manifestPath)) {
  let manifest = fs.readFileSync(manifestPath, "utf8");

  const permissions = [
    '<uses-permission android:name="android.permission.WAKE_LOCK" />',
    '<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />',
    '<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />',
    '<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />',
    '<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />',
    '<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />'
  ].join("\n    ");

  // Add each required permission independently; never duplicate the whole block.
  for (const perm of permissions.split("\n    ")) {
    const match = perm.match(/android:name="([^"]+)"/);
    if (match && !manifest.includes(`android:name="${match[1]}"`)) {
      manifest = manifest.replace(
        /(<application\b)/,
        `${perm}\n\n    $1`
      );
    }
  }

  // The main manifest normally already declares this receiver. If it does not,
  // add a valid receiver with the boot/update actions needed to restore alarms.
  if (!manifest.includes(`${pkgName}.ClockAlarmReceiver`)) {
    const receiver = `
        <receiver
            android:name="${pkgName}.ClockAlarmReceiver"
            android:enabled="true"
            android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
            </intent-filter>
        </receiver>
`;
    manifest = manifest.replace("</application>", `${receiver}\n    </application>`);
  }

  if (!manifest.includes(`${pkgName}.KhmerObservanceReminder`)) {
    const receiver = `
        <receiver
            android:name="${pkgName}.KhmerObservanceReminder"
            android:enabled="true"
            android:exported="false" />
`;
    manifest = manifest.replace("</application>", `${receiver}\\n    </application>`);
  }

  fs.writeFileSync(manifestPath, manifest, "utf8");
}

const appGradlePath = path.join("android", "app", "build.gradle");
if (fs.existsSync(appGradlePath)) {
  let gradle = fs.readFileSync(appGradlePath, "utf8");

  gradle = gradle.replace(/cmakeVersion\s+["'][^"']+["']/g, 'version "3.22.1"');
  gradle = gradle.replace(/versionCode\s+\d+/, `versionCode ${appVersionCode}`);
  gradle = gradle.replace(/versionName\s+"[^"]*"/, `versionName "${appVersionName}"`);

  // Keep both Android ARM ABIs in sync, even if a partial ndk block already exists.
  const armAbiConfig = 'ndk { abiFilters "armeabi-v7a", "arm64-v8a" }';
  if (/ndk\s*\{[^}]*abiFilters[^}]*\}/s.test(gradle)) {
    gradle = gradle.replace(/ndk\s*\{[^}]*abiFilters[^}]*\}/s, armAbiConfig);
  } else if (/ndk\s*\{[^}]*\}/s.test(gradle)) {
    gradle = gradle.replace(/ndk\s*\{[^}]*\}/s, armAbiConfig);
  } else {
    gradle = gradle.replace(/(defaultConfig\s*\{)/, `$1\n        ${armAbiConfig}`);
  }
  if (!gradle.includes(armAbiConfig)) {
    throw new Error("Could not enforce ARM32 and ARM64 ABI filters in android/app/build.gradle");
  }

  fs.writeFileSync(appGradlePath, gradle, "utf8");
  console.log(`Updated build.gradle: versionCode=${appVersionCode}, versionName=${appVersionName}`);
}

console.log("Android setup completed.");
