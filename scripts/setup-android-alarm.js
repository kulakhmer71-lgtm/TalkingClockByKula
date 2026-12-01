const fs = require("fs");
const path = require("path");

const pkgName = "com.app.talkingclock";
const appDisplayName = "Talking Clock by kula";
const javaDir = path.join("android", "app", "src", "main", "java", "com", "app", "talkingclock");
fs.mkdirSync(javaDir, { recursive: true });

for (const file of ["MainActivity.java", "ClockAlarmReceiver.java", "BootReceiver.java", "ClockAlarmPlugin.java"]) {
  fs.copyFileSync(path.join("android-native", file), path.join(javaDir, file));
}

const cppSrcDir = path.join("android-native", "cpp");
const cppDstDir = path.join("android", "app", "src", "main", "cpp");
fs.mkdirSync(cppDstDir, { recursive: true });
for (const cppFile of ["CMakeLists.txt", "native-lib.cpp"]) {
  const srcFile = path.join(cppSrcDir, cppFile);
  if (fs.existsSync(srcFile)) {
    fs.copyFileSync(srcFile, path.join(cppDstDir, cppFile));
  }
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

  if (!gradle.includes("abiFilters")) {
    const abiBlock = `
        ndk {
            abiFilters "armeabi-v7a", "arm64-v8a", "x86", "x86_64"
        }`;

    if (/defaultConfig\s*\{/.test(gradle)) {
      gradle = gradle.replace(/defaultConfig\s*\{/, `defaultConfig {${abiBlock}`);
    } else {
      gradle += `\nandroid {\n    defaultConfig {${abiBlock}\n    }\n}\n`;
    }
  }

  if (!gradle.includes("externalNativeBuild")) {
    const cmakeBlock = `
    externalNativeBuild {
        cmake {
            path "src/main/cpp/CMakeLists.txt"
            cmakeVersion "3.22.1"
        }
    }`;
    if (/android\s*\{/.test(gradle)) {
      gradle = gradle.replace(/android\s*\{/, `android {${cmakeBlock}`);
    }
  }

  if (!gradle.includes("useLegacyPackaging")) {
    const packagingBlock = `
    packagingOptions {
        jniLibs {
            useLegacyPackaging true
        }
    }`;
    if (/android\s*\{/.test(gradle)) {
      gradle = gradle.replace(/android\s*\{/, `android {${packagingBlock}`);
    }
  }

  fs.writeFileSync(appGradlePath, gradle, "utf8");
  console.log("Updated build.gradle with abiFilters, CMake native build, and useLegacyPackaging.");
}

console.log("Android alarm setup, app name, and 32/64-bit native library configuration completed.");
