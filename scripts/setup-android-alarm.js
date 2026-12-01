const fs = require("fs");
const path = require("path");

const pkgName = "com.app.talkingclock";
const appDisplayName = "Talking Clock by kula";
const javaDir = path.join("android", "app", "src", "main", "java", "com", "app", "talkingclock");
fs.mkdirSync(javaDir, { recursive: true });

for (const file of ["MainActivity.java", "ClockAlarmReceiver.java", "BootReceiver.java", "ClockAlarmPlugin.java"]) {
  fs.copyFileSync(path.join("android-native", file), path.join(javaDir, file));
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
  fs.writeFileSync(stringsPath, stringsXml, "utf8");
}

const manifestPath = path.join("android", "app", "src", "main", "AndroidManifest.xml");
let manifest = fs.readFileSync(manifestPath, "utf8");

const permissions = [
  '<uses-permission android:name="android.permission.WAKE_LOCK" />',
  '<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />',
  '<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />',
  '<uses-permission android:name="android.permission.USE_EXACT_ALARM" />'
].join("\n    ");

for (const perm of permissions.split("\n    ")) {
  if (!manifest.includes(perm)) {
    manifest = manifest.replace(
      /(<uses-permission[^>]*>)/,
      `${permissions}\n    $1`
    );
  }
}

const receivers = `
        <receiver
            android:name="${pkgName}.ClockAlarmReceiver"
            android:enabled="true"
            android:exported="false" />

        <receiver
            android:name="${pkgName}.BootReceiver"
            android:enabled="true"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
            </intent-filter>
        </receiver>
`;

if (!manifest.includes("ClockAlarmReceiver")) {
  manifest = manifest.replace("</application>", `${receivers}\n    </application>`);
}

fs.writeFileSync(manifestPath, manifest, "utf8");

const appGradlePath = path.join("android", "app", "build.gradle");
if (fs.existsSync(appGradlePath)) {
  let gradle = fs.readFileSync(appGradlePath, "utf8");
  const abiBlock = `
        ndk {
            abiFilters "armeabi-v7a", "arm64-v8a", "x86", "x86_64"
        }`;

  if (!gradle.includes("abiFilters")) {
    gradle = gradle.replace(/defaultConfig\s*\{/, `defaultConfig {${abiBlock}`);
  }
  fs.writeFileSync(appGradlePath, gradle, "utf8");
}

console.log("Android alarm setup, app name, and 32/64-bit ABI configuration completed.");
