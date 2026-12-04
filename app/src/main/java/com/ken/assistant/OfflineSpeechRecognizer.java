package com.ken.assistant;

import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.speech.SpeechRecognizer;

final class OfflineSpeechRecognizer {
    private OfflineSpeechRecognizer() {
    }

    static SpeechRecognizer create(Context context) throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
        }

        ComponentName offlineService = new ComponentName(
                "com.google.android.as",
                "com.google.android.apps.miphone.aiai.app.AiAiSpeechRecognitionService");
        context.getPackageManager().getServiceInfo(offlineService, 0);
        return SpeechRecognizer.createSpeechRecognizer(context, offlineService);
    }
}

