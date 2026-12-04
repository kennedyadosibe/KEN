package com.ken.assistant;

import android.os.Bundle;
import android.service.voice.VoiceInteractionService;

public final class KenVoiceInteractionService extends VoiceInteractionService {
    @Override
    public void onLaunchVoiceAssistFromKeyguard() {
        showSession(new Bundle(), 0);
    }
}

