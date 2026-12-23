package com.kula.talkingclock;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;
import java.util.UUID;

public final class WelcomeSpeech {
    private TextToSpeech tts;
    private boolean ready = false;
    private boolean failed = false;
    private String language = "en";
    private String pendingText;
    private Runnable pendingCompletion;

    public WelcomeSpeech(Context context, String enginePackage) {
        Context app = context.getApplicationContext();
        try {
            if (enginePackage != null && !enginePackage.trim().isEmpty()) {
                tts = new TextToSpeech(app, status -> onInitialized(status), enginePackage.trim());
            } else {
                tts = new TextToSpeech(app, this::onInitialized);
            }
        } catch (Throwable error) {
            failed = true;
        }
    }

    private void onInitialized(int status) {
        if (status != TextToSpeech.SUCCESS || tts == null) {
            failed = true;
            runPendingCompletion();
            return;
        }
        ready = true;
        configureLanguage();
        if (pendingText != null) {
            String text = pendingText;
            Runnable completion = pendingCompletion;
            pendingText = null;
            pendingCompletion = null;
            speak(text, completion);
        }
    }

    public void setLanguage(String appLanguage) {
        language = "km".equals(appLanguage) ? "km" : "en";
        if (ready) configureLanguage();
    }

    private boolean configureLanguage() {
        if (tts == null) return false;
        try {
            Locale locale = "km".equals(language) ? new Locale("km", "KH") : Locale.US;
            int result = tts.setLanguage(locale);
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                return false;
            }
            tts.setSpeechRate(1.0f);
            return true;
        } catch (Throwable error) {
            return false;
        }
    }

    public void speak(String text, Runnable completion) {
        if (text == null || text.trim().isEmpty()) {
            if (completion != null) completion.run();
            return;
        }
        if (!ready && !failed) {
            pendingText = text;
            pendingCompletion = completion;
            return;
        }
        if (failed || tts == null || !configureLanguage()) {
            if (completion != null) completion.run();
            return;
        }
        try {
            String id = "welcome-" + UUID.randomUUID();
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                private void complete() {
                    if (completion != null) completion.run();
                }
                @Override public void onStart(String utteranceId) { }
                @Override public void onDone(String utteranceId) { complete(); }
                @Override public void onError(String utteranceId) { complete(); }
                @Override public void onError(String utteranceId, int errorCode) { complete(); }
            });
            int result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id);
            if (result == TextToSpeech.ERROR && completion != null) completion.run();
        } catch (Throwable error) {
            if (completion != null) completion.run();
        }
    }

    private void runPendingCompletion() {
        Runnable callback = pendingCompletion;
        pendingText = null;
        pendingCompletion = null;
        if (callback != null) callback.run();
    }

    public void shutdown() {
        try {
            if (tts != null) tts.shutdown();
        } catch (Throwable ignored) { }
        tts = null;
    }
}
