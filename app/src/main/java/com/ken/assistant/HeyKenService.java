package com.ken.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;

public final class HeyKenService extends Service implements RecognitionListener {
    public static final String ACTION_START = "com.ken.assistant.action.START_HEY_KEN";
    public static final String ACTION_STOP = "com.ken.assistant.action.STOP_HEY_KEN";

    private static final String CHANNEL_ID = "hey_ken_listener";
    private static final String TAG = "HeyKenService";
    private static final int NOTIFICATION_ID = 5105;
    private static final long RESTART_DELAY_MS = 450L;
    private static final long SEGMENTED_SESSION_LENGTH_MS = 3_600_000L;
    private static final long COMMAND_WINDOW_MS = 18_000L;
    private static final Pattern WAKE_PHRASE = Pattern.compile(
            "(^|\\s)(?:hey|hi|okay|ok|a)\\s+"
                    + "(?:ken|can|kin|kane|came|king)(?:\\s|$)");

    private static volatile boolean running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private boolean listening;
    private boolean pausedForCommand;
    private boolean stopping;

    private final Runnable restartListening = this::startWakeListening;
    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        createNotificationChannel();
        startMicrophoneForeground(buildNotification(
                "Listening locally for \"Hey Ken\""));
        createRecognizer();
        handler.postDelayed(restartListening, 400L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopping = true;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!pausedForCommand && !listening) {
            handler.removeCallbacks(restartListening);
            handler.postDelayed(restartListening, 200L);
        }
        return START_STICKY;
    }

    private void createRecognizer() {
        try {
            recognizer = OfflineSpeechRecognizer.create(this);
            recognizer.setRecognitionListener(this);
        } catch (Exception exception) {
            recognizer = null;
            updateNotification("Offline wake listening is unavailable");
        }
    }

    private void startWakeListening() {
        if (stopping || pausedForCommand || listening || recognizer == null) {
            return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                Locale.getDefault().toLanguageTag());
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.putExtra(
                    RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                    RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS);
            intent.putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                    SEGMENTED_SESSION_LENGTH_MS);
        }
        try {
            listening = true;
            recognizer.startListening(intent);
        } catch (RuntimeException exception) {
            listening = false;
            scheduleRestart(1200L);
        }
    }

    private boolean containsWakePhrase(Bundle bundle) {
        if (bundle == null) {
            return false;
        }
        ArrayList<String> matches =
                bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null) {
            return false;
        }
        for (String match : matches) {
            String normalized = CommandProcessor.normalize(match);
            Log.i(TAG, "Wake candidate: " + normalized);
            if (WAKE_PHRASE.matcher(normalized).find()) {
                Log.i(TAG, "Wake phrase matched");
                return true;
            }
        }
        return false;
    }

    private void wakeKen() {
        if (pausedForCommand || stopping) {
            return;
        }
        pausedForCommand = true;
        listening = false;
        handler.removeCallbacks(restartListening);
        if (recognizer != null) {
            recognizer.cancel();
        }
        updateNotification("Ken is awake and listening for your command");

        Intent activityIntent = new Intent(this, MainActivity.class)
                .putExtra(MainActivity.EXTRA_START_LISTENING, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            startActivity(activityIntent);
        } catch (RuntimeException exception) {
            updateNotification("Tap here to speak to Ken");
        }

        handler.postDelayed(() -> {
            if (!stopping) {
                pausedForCommand = false;
                updateNotification("Listening locally for \"Hey Ken\"");
                scheduleRestart(RESTART_DELAY_MS);
            }
        }, COMMAND_WINDOW_MS);
    }

    private void scheduleRestart(long delayMs) {
        if (stopping || pausedForCommand) {
            return;
        }
        handler.removeCallbacks(restartListening);
        handler.postDelayed(restartListening, delayMs);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Hey Ken wake listening",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(
                "Shown while Ken listens locally for the wake phrase.");
        channel.setSound(null, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build());
        channel.enableVibration(false);
        getSystemService(NotificationManager.class)
                .createNotificationChannel(channel);
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, HeyKenService.class)
                .setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Hey Ken is on")
                .setContentText(text)
                .setContentIntent(openPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setDefaults(0)
                .setSound(null)
                .setVibrate(new long[]{0L})
                .addAction(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        "Turn off",
                        stopPendingIntent)
                .build();
    }

    private void startMicrophoneForeground(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void updateNotification(String text) {
        getSystemService(NotificationManager.class)
                .notify(NOTIFICATION_ID, buildNotification(text));
    }

    @Override
    public void onReadyForSpeech(Bundle params) {
    }

    @Override
    public void onBeginningOfSpeech() {
    }

    @Override
    public void onRmsChanged(float rmsdB) {
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
    }

    @Override
    public void onEndOfSpeech() {
    }

    @Override
    public void onError(int error) {
        listening = false;
        Log.i(TAG, "Wake recognition error: " + error);
        scheduleRestart(
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                        ? 1400L
                        : RESTART_DELAY_MS);
    }

    @Override
    public void onResults(Bundle results) {
        listening = false;
        if (containsWakePhrase(results)) {
            wakeKen();
        } else {
            scheduleRestart(RESTART_DELAY_MS);
        }
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        if (containsWakePhrase(partialResults)) {
            wakeKen();
        }
    }

    @Override
    public void onSegmentResults(Bundle segmentResults) {
        if (containsWakePhrase(segmentResults)) {
            wakeKen();
        }
    }

    @Override
    public void onEndOfSegmentedSession() {
        listening = false;
        scheduleRestart(RESTART_DELAY_MS);
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        stopping = true;
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
            recognizer = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
