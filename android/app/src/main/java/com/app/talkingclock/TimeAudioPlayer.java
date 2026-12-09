package com.app.talkingclock;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class TimeAudioPlayer {
    private static final String TAG = "TimeAudioPlayer";

    public static final String PREFS_NAME = "CapacitorStorage";
    public static final String KEY_VOICE_MODE = "voiceMode"; // "audio" or "tts"
    public static final String KEY_TTS_ENGINE = "ttsEngine";
    public static final String KEY_TTS_LANG = "ttsLang"; // "auto", "km", "en"
    public static final String KEY_TTS_SPEECH_RATE = "ttsSpeechRate";
    public static final String KEY_APP_LANG = "appLang";
    public static final String KEY_CHIME_ENABLED = "chimeEnabled";
    public static final String KEY_CHIME_SOUND = "chimeSound";
    public static final String KEY_AUDIO_STREAM = "audioStream"; // "media", "alarm", "ring"
    public static final String KEY_SPEAK_TIME = "speakTime";
    public static final String KEY_SPEAK_DATE = "speakDate";

    private static final String TTS_LANG_KM = "km";
    private static final String TTS_LANG_EN = "en";

    private static final String[] KHMER_MONTHS = {
            "មករា", "កុម្ភៈ", "មីនា", "មេសា", "ឧសភា", "មិថុនា",
            "កក្កដា", "សីហា", "កញ្ញា", "តុលា", "វិច្ឆិកា", "ធ្នូ"
    };

    private static final String[] KHMER_WEEKDAYS = {
            "អាទិត្យ", "ចន្ទ", "អង្គារ", "ពុធ", "ព្រហស្បតិ៍", "សុក្រ", "សៅរ៍"
    };

    private static final String[] ENGLISH_MONTHS = {
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
    };

    private static final String[] ENGLISH_WEEKDAYS = {
            "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
    };

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static MediaPlayer currentPlayer = null;
    private static AudioManager.OnAudioFocusChangeListener currentFocusListener = null;
    private static AudioFocusRequest currentFocusRequest = null;
    private static Runnable pendingTtsFallback = null;

    private static TextToSpeech ttsEngine = null;
    private static boolean ttsReady = false;
    private static String activeTtsEnginePkg = null;
    private static final List<Runnable> pendingTtsTasks = new ArrayList<>();

    public static class TtsEngineInfo {
        public final String packageName;
        public final String label;

        public TtsEngineInfo(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
        }

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("packageName", packageName);
                obj.put("label", label);
            } catch (Exception ignored) {
            }
            return obj;
        }
    }

    public static List<TtsEngineInfo> getInstalledTtsEngines(Context context) {
        Map<String, TtsEngineInfo> uniqueEngines = new LinkedHashMap<>();
        if (context == null) return new ArrayList<>();

        Context appCtx = context.getApplicationContext();
        PackageManager pm = appCtx.getPackageManager();

        try {
            TextToSpeech probe = new TextToSpeech(appCtx, status -> {});
            List<TextToSpeech.EngineInfo> engineInfos = probe.getEngines();
            if (engineInfos != null) {
                for (TextToSpeech.EngineInfo info : engineInfos) {
                    if (info == null || info.name == null || info.name.trim().isEmpty()) continue;
                    String pkg = info.name.trim();
                    if (!isPackageInstalled(pm, pkg)) continue;
                    String label = (info.label != null && !info.label.trim().isEmpty())
                            ? info.label.trim()
                            : resolveAppLabel(pm, pkg);
                    uniqueEngines.put(pkg, new TtsEngineInfo(pkg, label));
                }
            }
            try {
                probe.shutdown();
            } catch (Exception ignored) {
            }
        } catch (Exception e) {
            Log.w(TAG, "probe.getEngines() failed, falling back to queryIntentServices", e);
        }

        try {
            Intent ttsIntent = new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE);
            List<ResolveInfo> services = pm.queryIntentServices(ttsIntent, PackageManager.MATCH_ALL);
            if (services != null) {
                for (ResolveInfo resolveInfo : services) {
                    if (resolveInfo == null || resolveInfo.serviceInfo == null) continue;
                    String pkg = resolveInfo.serviceInfo.packageName;
                    if (pkg == null || pkg.trim().isEmpty()) continue;
                    pkg = pkg.trim();
                    if (!isPackageInstalled(pm, pkg)) continue;
                    if (!uniqueEngines.containsKey(pkg)) {
                        String label = resolveServiceOrAppLabel(pm, resolveInfo, pkg);
                        uniqueEngines.put(pkg, new TtsEngineInfo(pkg, label));
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "queryIntentServices for TTS failed", e);
        }

        return new ArrayList<>(uniqueEngines.values());
    }

    public static String getInstalledTtsEnginesJson(Context context) {
        JSONArray arr = new JSONArray();
        List<TtsEngineInfo> engines = getInstalledTtsEngines(context);
        for (TtsEngineInfo info : engines) {
            arr.put(info.toJson());
        }
        return arr.toString();
    }

    private static boolean isPackageInstalled(PackageManager pm, String packageName) {
        if (pm == null || packageName == null || packageName.trim().isEmpty()) return false;
        try {
            pm.getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static String resolveServiceOrAppLabel(PackageManager pm, ResolveInfo resolveInfo, String pkg) {
        try {
            if (resolveInfo != null && resolveInfo.serviceInfo != null) {
                CharSequence svcLabel = resolveInfo.serviceInfo.loadLabel(pm);
                if (svcLabel != null && svcLabel.toString().trim().length() > 0) {
                    return svcLabel.toString().trim();
                }
            }
        } catch (Exception ignored) {
        }
        return resolveAppLabel(pm, pkg);
    }

    private static String resolveAppLabel(PackageManager pm, String pkg) {
        try {
            if (pm != null && pkg != null) {
                return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().trim();
            }
        } catch (Exception ignored) {
        }
        return pkg;
    }

    public static SharedPreferences getPrefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getVoiceMode(Context context) {
        String mode = getPrefs(context).getString(KEY_VOICE_MODE, "audio");
        return ("tts".equalsIgnoreCase(mode)) ? "tts" : "audio";
    }

    public static boolean isTtsMode(Context context) {
        return "tts".equals(getVoiceMode(context));
    }

    public static String getSelectedTtsEngine(Context context) {
        String raw = getPrefs(context).getString(KEY_TTS_ENGINE, "");
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || "default".equalsIgnoreCase(trimmed) || "auto".equalsIgnoreCase(trimmed)) {
            return "";
        }
        if (!isPackageInstalled(context.getApplicationContext().getPackageManager(), trimmed)) {
            return "";
        }
        return trimmed;
    }

    public static float getSpeechRate(Context context) {
        SharedPreferences prefs = getPrefs(context);
        float rate = 1.0f;
        try {
            Object raw = prefs.getAll().get(KEY_TTS_SPEECH_RATE);
            if (raw instanceof Number) {
                rate = ((Number) raw).floatValue();
            } else if (raw instanceof String) {
                rate = Float.parseFloat(((String) raw).trim());
            }
        } catch (Exception ignored) {
        }
        if (Float.isNaN(rate) || Float.isInfinite(rate) || rate <= 0.1f) {
            rate = 1.0f;
        }
        if (rate < 0.25f) rate = 0.25f;
        if (rate > 3.0f) rate = 3.0f;
        return rate;
    }

    public static void setSpeechRate(Context context, float rate) {
        float clamped = rate;
        if (Float.isNaN(clamped) || Float.isInfinite(clamped) || clamped <= 0.1f) {
            clamped = 1.0f;
        }
        if (clamped < 0.25f) clamped = 0.25f;
        if (clamped > 3.0f) clamped = 3.0f;

        getPrefs(context).edit().putFloat(KEY_TTS_SPEECH_RATE, clamped).apply();
        if (ttsEngine != null && ttsReady) {
            try {
                ttsEngine.setSpeechRate(clamped);
            } catch (Exception ignored) {
            }
        }
    }

    public static boolean isChimeEnabled(Context context) {
        SharedPreferences prefs = getPrefs(context);
        Object raw = prefs.getAll().get(KEY_CHIME_ENABLED);
        if (raw instanceof Boolean) return (Boolean) raw;
        if (raw instanceof String) return "true".equalsIgnoreCase((String) raw) || "1".equals(raw);
        return true;
    }

    public static String getChimeSound(Context context) {
        String chime = getPrefs(context).getString(KEY_CHIME_SOUND, "chime1");
        if (chime == null || chime.trim().isEmpty()) return "chime1";
        return chime.trim();
    }

    public static int getAudioStreamType(Context context) {
        String stream = getPrefs(context).getString(KEY_AUDIO_STREAM, "media");
        if ("alarm".equalsIgnoreCase(stream)) {
            return AudioManager.STREAM_ALARM;
        } else if ("ring".equalsIgnoreCase(stream) || "notification".equalsIgnoreCase(stream)) {
            return AudioManager.STREAM_RING;
        }
        return AudioManager.STREAM_MUSIC;
    }

    public static int getAudioUsage(Context context) {
        String stream = getPrefs(context).getString(KEY_AUDIO_STREAM, "media");
        if ("alarm".equalsIgnoreCase(stream)) {
            return AudioAttributes.USAGE_ALARM;
        } else if ("ring".equalsIgnoreCase(stream) || "notification".equalsIgnoreCase(stream)) {
            return AudioAttributes.USAGE_NOTIFICATION_RINGTONE;
        }
        return AudioAttributes.USAGE_MEDIA;
    }

    public static int getContentType(Context context) {
        String stream = getPrefs(context).getString(KEY_AUDIO_STREAM, "media");
        if ("alarm".equalsIgnoreCase(stream)) {
            return AudioAttributes.CONTENT_TYPE_SONIFICATION;
        }
        return AudioAttributes.CONTENT_TYPE_SPEECH;
    }

    public static boolean containsKhmer(String text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u1780' && c <= '\u17FF') {
                return true;
            }
        }
        return false;
    }

    public static String resolveEffectiveTtsLang(Context context, String explicitLang, String sampleText) {
        if (explicitLang != null && !explicitLang.trim().isEmpty() && !"auto".equalsIgnoreCase(explicitLang.trim())) {
            String norm = explicitLang.trim().toLowerCase(Locale.ROOT);
            if (norm.startsWith("km")) return TTS_LANG_KM;
            if (norm.startsWith("en")) return TTS_LANG_EN;
        }

        if (containsKhmer(sampleText)) {
            return TTS_LANG_KM;
        }

        SharedPreferences prefs = getPrefs(context);
        String prefTtsLang = prefs.getString(KEY_TTS_LANG, "auto");
        if (prefTtsLang != null && !prefTtsLang.trim().isEmpty() && !"auto".equalsIgnoreCase(prefTtsLang.trim())) {
            String norm = prefTtsLang.trim().toLowerCase(Locale.ROOT);
            if (norm.startsWith("km")) return TTS_LANG_KM;
            if (norm.startsWith("en")) return TTS_LANG_EN;
        }

        String appLang = prefs.getString(KEY_APP_LANG, "");
        if (appLang != null && appLang.toLowerCase(Locale.ROOT).startsWith("km")) {
            return TTS_LANG_KM;
        }

        return TTS_LANG_EN;
    }

    private static Locale toLocaleForTts(String langCode) {
        if (TTS_LANG_KM.equals(langCode)) {
            return new Locale("km", "KH");
        }
        return Locale.US;
    }

    private static void applyTtsLanguage(TextToSpeech engine, String langCode) {
        if (engine == null) return;
        try {
            if (TTS_LANG_KM.equals(langCode)) {
                Locale kmKh = new Locale("km", "KH");
                int res = engine.setLanguage(kmKh);
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Locale kmOnly = new Locale("km");
                    int res2 = engine.setLanguage(kmOnly);
                    if (res2 == TextToSpeech.LANG_MISSING_DATA || res2 == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Locale kmTag = Locale.forLanguageTag("km-KH");
                        engine.setLanguage(kmTag);
                    }
                }
            } else {
                int res = engine.setLanguage(Locale.US);
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.ENGLISH);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "applyTtsLanguage error for " + langCode, e);
        }
    }

    private static void applyTtsAudioAttributes(Context context, TextToSpeech engine) {
        if (engine == null) return;
        try {
            int usage = getAudioUsage(context);
            int contentType = getContentType(context);
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(contentType)
                    .build();
            engine.setAudioAttributes(attrs);
        } catch (Exception e) {
            Log.w(TAG, "applyTtsAudioAttributes error", e);
        }
    }

    private static synchronized void ensureTtsEngine(Context context, Runnable onReadyCallback) {
        Context appCtx = context.getApplicationContext();
        String desiredPkg = getSelectedTtsEngine(appCtx);
        float rate = getSpeechRate(appCtx);

        boolean needRecreate = (ttsEngine == null) ||
                (!safeEquals(activeTtsEnginePkg, desiredPkg) && ttsReady);

        if (needRecreate) {
            if (ttsEngine != null) {
                try {
                    ttsEngine.stop();
                    ttsEngine.shutdown();
                } catch (Exception ignored) {
                }
                ttsEngine = null;
                ttsReady = false;
            }
            activeTtsEnginePkg = desiredPkg;
            pendingTtsTasks.clear();

            TextToSpeech.OnInitListener initListener = status -> {
                mainHandler.post(() -> {
                    synchronized (TimeAudioPlayer.class) {
                        if (status == TextToSpeech.SUCCESS && ttsEngine != null) {
                            ttsReady = true;
                            applyTtsAudioAttributes(appCtx, ttsEngine);
                            try {
                                ttsEngine.setSpeechRate(getSpeechRate(appCtx));
                            } catch (Exception ignored) {
                            }
                            List<Runnable> tasks = new ArrayList<>(pendingTtsTasks);
                            pendingTtsTasks.clear();
                            for (Runnable task : tasks) {
                                try {
                                    task.run();
                                } catch (Exception e) {
                                    Log.e(TAG, "Error running queued TTS task", e);
                                }
                            }
                        } else {
                            ttsReady = false;
                            List<Runnable> tasks = new ArrayList<>(pendingTtsTasks);
                            pendingTtsTasks.clear();
                            for (Runnable task : tasks) {
                                try {
                                    task.run();
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    }
                });
            };

            try {
                if (desiredPkg != null && !desiredPkg.isEmpty()) {
                    ttsEngine = new TextToSpeech(appCtx, initListener, desiredPkg);
                } else {
                    ttsEngine = new TextToSpeech(appCtx, initListener);
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to init engine '" + desiredPkg + "', falling back to default", e);
                activeTtsEnginePkg = "";
                ttsEngine = new TextToSpeech(appCtx, initListener);
            }
        }

        if (ttsReady && ttsEngine != null) {
            applyTtsAudioAttributes(appCtx, ttsEngine);
            try {
                ttsEngine.setSpeechRate(rate);
            } catch (Exception ignored) {
            }
            if (onReadyCallback != null) {
                onReadyCallback.run();
            }
        } else if (onReadyCallback != null) {
            pendingTtsTasks.add(onReadyCallback);
        }
    }

    private static boolean safeEquals(String a, String b) {
        String na = (a == null) ? "" : a;
        String nb = (b == null) ? "" : b;
        return na.equals(nb);
    }

    public static void speakText(Context context, String text, String explicitLang, Runnable onComplete) {
        if (context == null || text == null || text.trim().isEmpty()) {
            if (onComplete != null) mainHandler.post(onComplete);
            return;
        }

        Context appCtx = context.getApplicationContext();
        String cleanText = text.trim();
        String resolvedLang = resolveEffectiveTtsLang(appCtx, explicitLang, cleanText);
        float rate = getSpeechRate(appCtx);

        if (pendingTtsFallback != null) {
            mainHandler.removeCallbacks(pendingTtsFallback);
            pendingTtsFallback = null;
        }

        requestNonBlockingAudioFocus(appCtx);

        ensureTtsEngine(appCtx, () -> {
            if (ttsEngine == null || !ttsReady) {
                abandonNonBlockingAudioFocus(appCtx);
                if (onComplete != null) onComplete.run();
                return;
            }

            applyTtsAudioAttributes(appCtx, ttsEngine);
            applyTtsLanguage(ttsEngine, resolvedLang);
            try {
                ttsEngine.setSpeechRate(rate);
            } catch (Exception ignored) {
            }

            String utteranceId = "utt_" + UUID.randomUUID().toString();
            final boolean[] completedOnce = {false};
            final Runnable finishOnce = () -> {
                if (completedOnce[0]) return;
                completedOnce[0] = true;
                if (pendingTtsFallback != null) {
                    mainHandler.removeCallbacks(pendingTtsFallback);
                    pendingTtsFallback = null;
                }
                abandonNonBlockingAudioFocus(appCtx);
                if (onComplete != null) {
                    mainHandler.post(onComplete);
                }
            };

            ttsEngine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String id) {
                }

                @Override
                public void onDone(String id) {
                    if (utteranceId.equals(id)) {
                        finishOnce.run();
                    }
                }

                @Override
                public void onError(String id) {
                    if (utteranceId.equals(id)) {
                        finishOnce.run();
                    }
                }
            });

            long estimatedMs = Math.max(4000L, Math.min(25000L, (long) (cleanText.length() * 140L / Math.max(0.5f, rate)) + 2500L));
            pendingTtsFallback = finishOnce;
            mainHandler.postDelayed(pendingTtsFallback, estimatedMs);

            Bundle params = new Bundle();
            params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
            int speakResult = ttsEngine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId);
            if (speakResult == TextToSpeech.ERROR) {
                finishOnce.run();
            }
        });
    }

    public static void playChimeOnly(Context context, Runnable onComplete) {
        if (context == null) {
            if (onComplete != null) mainHandler.post(onComplete);
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (!isChimeEnabled(appCtx)) {
            if (onComplete != null) mainHandler.post(onComplete);
            return;
        }
        String chimeName = getChimeSound(appCtx);
        playAssetSound(appCtx, "audio/" + chimeName + ".mp3", onComplete);
    }

    public static void announceDateOnly(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        Calendar now = Calendar.getInstance();

        Runnable speakDateAction = () -> {
            if (isTtsMode(appCtx)) {
                String lang = resolveEffectiveTtsLang(appCtx, null, "ថ្ងៃ");
                String dateText = buildDateText(now, lang);
                speakText(appCtx, dateText, lang, null);
            } else {
                playDateAudioFiles(appCtx, now, null);
            }
        };

        if (isChimeEnabled(appCtx)) {
            playChimeOnly(appCtx, speakDateAction);
        } else {
            speakDateAction.run();
        }
    }

    public static void playTimeAndDate(Context context, boolean includeDate, boolean playChimeIfEnabled) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        Calendar now = Calendar.getInstance();

        Runnable mainSpeakAction = () -> {
            if (isTtsMode(appCtx)) {
                String lang = resolveEffectiveTtsLang(appCtx, null, includeDate ? "ម៉ោង ថ្ងៃ" : "ម៉ោង");
                String speech = buildTimeText(now, lang);
                if (includeDate) {
                    speech = speech + "។ " + buildDateText(now, lang);
                }
                speakText(appCtx, speech, lang, null);
            } else {
                if (includeDate) {
                    playTimeAudioFiles(appCtx, now, () -> playDateAudioFiles(appCtx, now, null));
                } else {
                    playTimeAudioFiles(appCtx, now, null);
                }
            }
        };

        if (playChimeIfEnabled && isChimeEnabled(appCtx)) {
            playChimeOnly(appCtx, mainSpeakAction);
        } else {
            mainSpeakAction.run();
        }
    }

    public static String buildTimeText(Calendar cal, String langCode) {
        int hour24 = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        if (TTS_LANG_KM.equals(langCode)) {
            String period;
            int displayHour;
            if (hour24 == 0) {
                period = "យប់រំលងអធ្រាត្រ";
                displayHour = 12;
            } else if (hour24 < 12) {
                period = "ព្រឹក";
                displayHour = hour24;
            } else if (hour24 == 12) {
                period = "ថ្ងៃត្រង់";
                displayHour = 12;
            } else if (hour24 < 18) {
                period = "រសៀល";
                displayHour = hour24 - 12;
            } else {
                period = "ល្ងាច";
                displayHour = hour24 - 12;
            }

            if (minute == 0) {
                return "ម៉ោង " + displayHour + " " + period + " គត់";
            }
            return "ម៉ោង " + displayHour + " " + period + " " + minute + " នាទី";
        } else {
            String amPm = (hour24 < 12) ? "AM" : "PM";
            int hour12 = hour24 % 12;
            if (hour12 == 0) hour12 = 12;
            if (minute == 0) {
                return "The time is " + hour12 + " o'clock " + amPm;
            }
            String minStr = (minute < 10) ? ("oh " + minute) : String.valueOf(minute);
            return "The time is " + hour12 + " " + minStr + " " + amPm;
        }
    }

    public static String buildDateText(Calendar cal, String langCode) {
        int dayOfWeekIdx = cal.get(Calendar.DAY_OF_WEEK) - 1;
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        int monthIdx = cal.get(Calendar.MONTH);
        int year = cal.get(Calendar.YEAR);

        if (TTS_LANG_KM.equals(langCode)) {
            String wd = (dayOfWeekIdx >= 0 && dayOfWeekIdx < KHMER_WEEKDAYS.length) ? KHMER_WEEKDAYS[dayOfWeekIdx] : "";
            String mo = (monthIdx >= 0 && monthIdx < KHMER_MONTHS.length) ? KHMER_MONTHS[monthIdx] : "";
            return "ថ្ងៃ" + wd + " ទី " + dayOfMonth + " ខែ" + mo + " ឆ្នាំ " + year;
        } else {
            String wd = (dayOfWeekIdx >= 0 && dayOfWeekIdx < ENGLISH_WEEKDAYS.length) ? ENGLISH_WEEKDAYS[dayOfWeekIdx] : "";
            String mo = (monthIdx >= 0 && monthIdx < ENGLISH_MONTHS.length) ? ENGLISH_MONTHS[monthIdx] : "";
            return "Today is " + wd + ", " + mo + " " + dayOfMonth + ", " + year;
        }
    }

    private static void playTimeAudioFiles(Context context, Calendar cal, Runnable onDone) {
        int hour24 = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);
        List<String> queue = new ArrayList<>();

        queue.add("audio/the_time_is.mp3");
        String minStr = String.format(Locale.US, "%02d", minute);
        queue.add("audio/hour_" + hour24 + ".mp3");
        if (minute > 0) {
            queue.add("audio/min_" + minStr + ".mp3");
        }
        queue.add(hour24 < 12 ? "audio/am.mp3" : "audio/pm.mp3");

        playAssetQueue(context, queue, 0, onDone);
    }

    private static void playDateAudioFiles(Context context, Calendar cal, Runnable onDone) {
        int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        int month = cal.get(Calendar.MONTH) + 1;
        int year = cal.get(Calendar.YEAR);

        List<String> queue = new ArrayList<>();
        queue.add("audio/today_is.mp3");
        queue.add("audio/weekday_" + dayOfWeek + ".mp3");
        queue.add("audio/month_" + month + ".mp3");
        queue.add("audio/day_" + dayOfMonth + ".mp3");
        queue.add("audio/year_" + year + ".mp3");

        playAssetQueue(context, queue, 0, onDone);
    }

    private static void playAssetQueue(Context context, List<String> queue, int index, Runnable onDone) {
        if (queue == null || index >= queue.size()) {
            if (onDone != null) mainHandler.post(onDone);
            return;
        }
        String assetPath = queue.get(index);
        playAssetSound(context, assetPath, () -> playAssetQueue(context, queue, index + 1, onDone));
    }

    public static void playAssetSound(Context context, String assetPath, Runnable onComplete) {
        if (context == null || assetPath == null || assetPath.isEmpty()) {
            if (onComplete != null) mainHandler.post(onComplete);
            return;
        }

        Context appCtx = context.getApplicationContext();
        stopCurrentMediaPlayerOnly();
        requestNonBlockingAudioFocus(appCtx);

        try {
            AssetFileDescriptor afd = appCtx.getAssets().openFd(assetPath);
            MediaPlayer mp = new MediaPlayer();
            currentPlayer = mp;

            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(getAudioUsage(appCtx))
                    .setContentType(getContentType(appCtx))
                    .build());

            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();

            mp.setOnCompletionListener(player -> {
                releasePlayer(player);
                abandonNonBlockingAudioFocus(appCtx);
                if (onComplete != null) mainHandler.post(onComplete);
            });

            mp.setOnErrorListener((player, what, extra) -> {
                Log.w(TAG, "MediaPlayer error on " + assetPath + " what=" + what + " extra=" + extra);
                releasePlayer(player);
                abandonNonBlockingAudioFocus(appCtx);
                if (onComplete != null) mainHandler.post(onComplete);
                return true;
            });

            mp.prepare();
            mp.start();
        } catch (IOException e) {
            Log.w(TAG, "Asset not found or IOException: " + assetPath, e);
            stopCurrentMediaPlayerOnly();
            abandonNonBlockingAudioFocus(appCtx);
            if (onComplete != null) mainHandler.post(onComplete);
        } catch (Exception e) {
            Log.e(TAG, "Failed playing asset: " + assetPath, e);
            stopCurrentMediaPlayerOnly();
            abandonNonBlockingAudioFocus(appCtx);
            if (onComplete != null) mainHandler.post(onComplete);
        }
    }

    private static void stopCurrentMediaPlayerOnly() {
        if (currentPlayer != null) {
            try {
                if (currentPlayer.isPlaying()) {
                    currentPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            releasePlayer(currentPlayer);
            currentPlayer = null;
        }
    }

    private static void releasePlayer(MediaPlayer mp) {
        if (mp == null) return;
        try {
            mp.reset();
            mp.release();
        } catch (Exception ignored) {
        }
        if (currentPlayer == mp) {
            currentPlayer = null;
        }
    }

    private static void requestNonBlockingAudioFocus(Context context) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;

            if (currentFocusListener == null) {
                currentFocusListener = focusChange -> {
                    // Do not abort TTS or announcement when TalkBack / Screen Reader adjusts focus
                };
            }

            int streamType = getAudioStreamType(context);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (currentFocusRequest == null) {
                    AudioAttributes attrs = new AudioAttributes.Builder()
                            .setUsage(getAudioUsage(context))
                            .setContentType(getContentType(context))
                            .build();
                    currentFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                            .setAudioAttributes(attrs)
                            .setAcceptsDelayedFocusGain(true)
                            .setOnAudioFocusChangeListener(currentFocusListener, mainHandler)
                            .build();
                }
                am.requestAudioFocus(currentFocusRequest);
            } else {
                am.requestAudioFocus(currentFocusListener, streamType, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            }
        } catch (Exception e) {
            Log.w(TAG, "requestNonBlockingAudioFocus error", e);
        }
    }

    private static void abandonNonBlockingAudioFocus(Context context) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && currentFocusRequest != null) {
                am.abandonAudioFocusRequest(currentFocusRequest);
            } else if (currentFocusListener != null) {
                am.abandonAudioFocus(currentFocusListener);
            }
        } catch (Exception ignored) {
        }
    }

    public static String formatDebugTimestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
    }
}
