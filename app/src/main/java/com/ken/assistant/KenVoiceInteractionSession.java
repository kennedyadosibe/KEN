package com.ken.assistant;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.service.voice.VoiceInteractionSession;

final class KenVoiceInteractionSession extends VoiceInteractionSession {
    KenVoiceInteractionSession(Context context) {
        super(context);
        setUiEnabled(false);
    }

    @Override
    public void onShow(Bundle args, int showFlags) {
        super.onShow(args, showFlags);
        Intent intent = new Intent(getContext(), MainActivity.class)
                .putExtra(MainActivity.EXTRA_START_LISTENING, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startAssistantActivity(intent);
    }
}

