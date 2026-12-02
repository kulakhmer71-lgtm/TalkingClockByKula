const fs = require("fs");
const path = require("path");

const pkgName = "com.app.talkingclock";
const appDisplayName = "Talking Clock by kula";
const appVersionCode = 5;
const appVersionName = "1.4";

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

  const defaultTarget = path.join(javaRoot, "com", "app", "talkingclock", "MainActivity.java");
  if (!existingMainActivities.includes(defaultTarget)) {
    existingMainActivities.push(defaultTarget);
  }

  for (const destPath of existingMainActivities) {
    fs.mkdirSync(path.dirname(destPath), { recursive: true });
    const actualPkg = getPackageFromJavaPath(destPath, javaRoot);
    const customized = rawMainActivity.replace(
      /^package\s+[a-zA-Z0-9_.]+\s*;/m,
      `package ${actualPkg};`
    );
    fs.writeFileSync(destPath, customized, "utf8");
    console.log(`Injected MainActivity into: ${destPath} (package ${actualPkg})`);
  }
}

const javaDir = path.join(javaRoot, "com", "app", "talkingclock");
fs.mkdirSync(javaDir, { recursive: true });

for (const file of ["ClockAlarmReceiver.java", "BootReceiver.java", "ClockAlarmPlugin.java"]) {
  const srcJava = path.join("android-native", file);
  if (fs.existsSync(srcJava)) {
    fs.copyFileSync(srcJava, path.join(javaDir, file));
  }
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
if (fs.existsSync(manifestPath)) {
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
}

const appGradlePath = path.join("android", "app", "build.gradle");
if (fs.existsSync(appGradlePath)) {
  let gradle = fs.readFileSync(appGradlePath, "utf8");

  gradle = gradle.replace(/cmakeVersion\s+["'][^"']+["']/g, 'version "3.22.1"');
  gradle = gradle.replace(/versionCode\s+\d+/, `versionCode ${appVersionCode}`);
  gradle = gradle.replace(/versionName\s+"[^"]*"/, `versionName "${appVersionName}"`);

  if (!gradle.includes("abiFilters")) {
    const abiBlock = `
        ndk {
            abiFilters "armeabi-v7a", "arm64-v8a", "x86", "x86_64"
        }`;
    if (/defaultConfig\s*\{/.test(gradle)) {
      gradle = gradle.replace(/defaultConfig\s*\{/, `defaultConfig {${abiBlock}`);
    }
  }

  if (!gradle.includes("externalNativeBuild")) {
    const cmakeBlock = `
    externalNativeBuild {
        cmake {
            path "src/main/cpp/CMakeLists.txt"
            version "3.22.1"
        }
    }`;
    if (/^[ \t]*android\s*\{/m.test(gradle)) {
      gradle = gradle.replace(/^[ \t]*android\s*\{/m, (match) => `${match}\n${cmakeBlock}`);
    }
  }

  fs.writeFileSync(appGradlePath, gradle, "utf8");
  console.log(`Updated build.gradle: versionCode=${appVersionCode}, versionName=${appVersionName}`);
}

console.log("Android setup completed.");
