package com.rafastuffrooms.island;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Foreground speech recognition gated by a spoken "Island". Call on the main thread. */
final class IslandVoice {
    enum State { OFF, LISTENING, WAITING_FOR_REQUEST, UNAVAILABLE, ERROR }

    interface Callback {
        void onRequest(String text);
        void onStatus(State state);
    }

    private static final long WAKE_WINDOW = 8_000;
    private static final long LISTEN_TIMEOUT = 25_000;
    private static final long DECODE_TIMEOUT = 8_000;
    private static final int MAX_FAILURES = 4;
    private static final String TAG = "IslandVoice";
    private static final Pattern TOKEN = Pattern.compile(
        "[\\p{Z}\\s\\p{P}]*([\\p{L}\\p{M}]+)(?=$|[\\p{Z}\\s\\p{P}])");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern WAKE = Pattern.compile("(?:i|ai|ais|e)i?s?land[ei]?");
    private static final Pattern SEPARATORS = Pattern.compile("^[\\p{Z}\\s\\p{P}]+");

    private final Context context;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable listenAgain = this::listen;
    private final Runnable watchdog = this::handleTimeout;
    private final Runnable expireWake = this::expireWake;
    private SpeechRecognizer recognizer;
    private State state = State.OFF;
    private boolean enabled;
    private boolean active;
    private boolean ready;
    private boolean heardSpeech;
    private boolean onDevice;
    private boolean useSystemRecognizer;
    private boolean allowNetworkRecognition;
    private boolean checkedLegacyService;
    private boolean followUpStarted;
    private ComponentName legacyService;
    private int generation;
    private int failures;
    private int spokenMisses;
    private long wakeUntil;

    IslandVoice(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    void start() {
        if (enabled) return;
        enabled = true;
        useSystemRecognizer = false;
        allowNetworkRecognition = false;
        checkedLegacyService = false;
        legacyService = null;
        failures = 0;
        spokenMisses = 0;
        listen();
    }

    void stop() {
        finish(State.OFF);
    }

    private void listen() {
        if (!enabled || active) return;
        try {
            if (recognizer == null && !openRecognizer()) {
                Log.w(TAG, "No Android recognition service on API " + Build.VERSION.SDK_INT);
                finish(State.UNAVAILABLE);
                return;
            }
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !allowNetworkRecognition);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            followUpStarted = false;
            ready = false;
            heardSpeech = false;
            active = true;
            recognizer.startListening(intent);
            main.postDelayed(watchdog, LISTEN_TIMEOUT);
        } catch (SecurityException denied) {
            Log.w(TAG, "Android denied speech recognition access");
            finish(State.ERROR);
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "Could not start " + mode() + " recognizer: " + unavailable.getClass().getSimpleName());
            recreate();
            if (!tryBroaderRecognition()) retry();
        }
    }

    private boolean openRecognizer() {
        onDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            && !useSystemRecognizer && SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
        if (onDevice) {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
        } else {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) return false;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !checkedLegacyService) {
                checkedLegacyService = true;
                legacyService = legacyServiceWhenDefaultMissing();
            }
            recognizer = legacyService == null ? SpeechRecognizer.createSpeechRecognizer(context)
                : SpeechRecognizer.createSpeechRecognizer(context, legacyService);
        }
        recognizer.setRecognitionListener(new Session(++generation));
        return true;
    }

    private void handleResults(Bundle results) {
        boolean followUp = followUpStarted || waitingForFollowUp();
        endListening();
        failures = 0;
        spokenMisses = 0;
        ArrayList<String> recognized = results == null ? null
            : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (recognized != null && !recognized.isEmpty() && recognized.get(0) != null) {
            String spoken = recognized.get(0).trim();
            String request = afterWakeWord(spoken);
            if (request != null && request.isEmpty()) {
                wakeUntil = SystemClock.elapsedRealtime() + WAKE_WINDOW;
                main.removeCallbacks(expireWake);
                main.postDelayed(expireWake, WAKE_WINDOW);
                show(State.WAITING_FOR_REQUEST);
            } else if ((request != null && !request.isEmpty()) || (followUp && !spoken.isEmpty())) {
                clearWake();
                callback.onRequest(request == null ? spoken : request);
            }
        }
        schedule(300);
    }

    private void handleError(int error) {
        boolean started = ready;
        endListening();
        boolean languageError = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
            || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE;
        if (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH) {
            boolean missedSpeech = error == SpeechRecognizer.ERROR_NO_MATCH && heardSpeech;
            if ((!started || (missedSpeech && ++spokenMisses >= 2)) && tryBroaderRecognition()) {
                Log.w(TAG, "Trying broader recognition after Android speech error " + error);
                return;
            }
            failures = 0;
            schedule(600);
            return;
        }
        Log.w(TAG, "Android speech error " + error + " (" + mode() + ")");
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            finish(State.ERROR);
        } else if ((languageError || error == SpeechRecognizer.ERROR_CLIENT
            || error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
            || error == SpeechRecognizer.ERROR_SERVER) && tryBroaderRecognition()) {
            return;
        } else if (languageError) {
            finish(State.UNAVAILABLE);
        } else {
            recreate();
            retry();
        }
    }

    private boolean tryBroaderRecognition() {
        if (onDevice) {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) return false;
            useSystemRecognizer = true;
        } else if (!allowNetworkRecognition) {
            allowNetworkRecognition = true;
        } else {
            return false;
        }
        spokenMisses = 0;
        recreate();
        schedule(650);
        return true;
    }

    private String mode() {
        if (onDevice) return "on-device";
        return allowNetworkRecognition ? "Android standard" : "Android offline preferred";
    }

    private ComponentName legacyServiceWhenDefaultMissing() {
        String selected;
        try {
            selected = Settings.Secure.getString(context.getContentResolver(), "voice_recognition_service");
        } catch (SecurityException denied) {
            return null;
        }
        ComponentName configured = selected == null ? null : ComponentName.unflattenFromString(selected);
        ComponentName candidate = null;
        boolean multiple = false;
        Intent services = new Intent(RecognitionService.SERVICE_INTERFACE);
        for (ResolveInfo resolution : context.getPackageManager().queryIntentServices(services, 0)) {
            ServiceInfo service = resolution.serviceInfo;
            if (service == null || !service.enabled || !service.exported || service.applicationInfo == null
                || !service.applicationInfo.enabled || (service.permission != null
                && context.checkSelfPermission(service.permission) != PackageManager.PERMISSION_GRANTED)) {
                continue;
            }
            ComponentName component = new ComponentName(service.packageName, service.name);
            if (component.equals(configured)) return null;
            int flags = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
            if ((service.applicationInfo.flags & flags) != 0) {
                if (candidate == null) candidate = component;
                else if (!candidate.equals(component)) multiple = true;
            }
        }
        if (candidate != null && !multiple) {
            Log.i(TAG, "Using the available system speech service because Android's default is missing");
            return candidate;
        }
        Log.w(TAG, "No usable default recognition service; available system service is "
            + (multiple ? "ambiguous" : "missing"));
        return null;
    }

    private void handleTimeout() {
        if (!enabled || !active) return;
        Log.w(TAG, "Speech recognizer timed out (" + mode() + ")");
        recreate();
        if (!tryBroaderRecognition()) retry();
    }

    private void expireWake() {
        wakeUntil = 0;
        if (enabled && !followUpStarted) show(State.LISTENING);
    }

    private boolean waitingForFollowUp() {
        return SystemClock.elapsedRealtime() < wakeUntil;
    }

    private void schedule(long delay) {
        if (!enabled) return;
        main.removeCallbacks(listenAgain);
        main.postDelayed(listenAgain, delay);
    }

    private void retry() {
        if (++failures >= MAX_FAILURES) {
            finish(State.ERROR);
            return;
        }
        schedule(700L << (failures - 1));
    }

    private void endListening() {
        active = false;
        followUpStarted = false;
        main.removeCallbacks(watchdog);
    }

    private void clearWake() {
        wakeUntil = 0;
        main.removeCallbacks(expireWake);
    }

    private void recreate() {
        endListening();
        generation++;
        if (recognizer != null) {
            SpeechRecognizer previous = recognizer;
            recognizer = null;
            try {
                previous.destroy();
            } catch (IllegalArgumentException unregistered) {
                Log.w(TAG, "Android recognition service was not bound during cleanup");
            }
        }
    }

    private void finish(State end) {
        enabled = false;
        main.removeCallbacks(listenAgain);
        clearWake();
        recreate();
        show(end);
    }

    private void show(State next) {
        if (state == next) return;
        state = next;
        callback.onStatus(next);
    }

    static String afterWakeWord(String text) {
        Matcher matches = TOKEN.matcher(text);
        if (!matches.lookingAt()) return null;
        String token = plain(matches.group(1));
        if (!WAKE.matcher(token).matches()) {
            int firstEnd = matches.end();
            matches.region(firstEnd, text.length());
            if (!matches.lookingAt() || matches.start(1) == firstEnd
                || !WAKE.matcher(token + plain(matches.group(1))).matches()) {
                return null;
            }
        }
        return SEPARATORS.matcher(text.substring(matches.end())).replaceFirst("").trim();
    }

    private static String plain(String value) {
        return MARKS.matcher(Normalizer.normalize(value, Normalizer.Form.NFD))
            .replaceAll("").toLowerCase(Locale.ROOT);
    }

    private final class Session implements RecognitionListener {
        private final int token;

        Session(int token) { this.token = token; }

        private boolean current() {
            return enabled && active && token == generation;
        }

        @Override public void onReadyForSpeech(Bundle params) {
            if (!current()) return;
            ready = true;
            show(waitingForFollowUp() ? State.WAITING_FOR_REQUEST : State.LISTENING);
        }

        @Override public void onBeginningOfSpeech() {
            if (!current()) return;
            ready = true;
            heardSpeech = true;
            followUpStarted = waitingForFollowUp();
        }

        @Override public void onEndOfSpeech() {
            if (!current()) return;
            main.removeCallbacks(watchdog);
            main.postDelayed(watchdog, DECODE_TIMEOUT);
        }

        @Override public void onError(int error) {
            if (current()) handleError(error);
        }

        @Override public void onResults(Bundle results) {
            if (current()) handleResults(results);
        }

        @Override public void onRmsChanged(float rmsdB) {}
        @Override public void onBufferReceived(byte[] audio) {}
        @Override public void onPartialResults(Bundle results) {}
        @Override public void onEvent(int type, Bundle extras) {}
    }
}
