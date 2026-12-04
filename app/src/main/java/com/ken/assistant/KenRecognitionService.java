package com.ken.assistant;

import android.content.Intent;
import android.os.Bundle;
import android.os.RemoteException;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;

public final class KenRecognitionService extends RecognitionService {
    private SpeechRecognizer delegate;

    @Override
    protected void onStartListening(Intent recognizerIntent, Callback callback) {
        releaseDelegate();
        try {
            delegate = OfflineSpeechRecognizer.create(this);
            delegate.setRecognitionListener(new ForwardingListener(callback));
            delegate.startListening(recognizerIntent);
        } catch (Exception exception) {
            releaseDelegate();
            sendError(callback, SpeechRecognizer.ERROR_CLIENT);
        }
    }

    @Override
    protected void onCancel(Callback callback) {
        if (delegate != null) {
            delegate.cancel();
        }
        releaseDelegate();
    }

    @Override
    protected void onStopListening(Callback callback) {
        if (delegate != null) {
            delegate.stopListening();
        }
    }

    @Override
    public void onDestroy() {
        releaseDelegate();
        super.onDestroy();
    }

    private void releaseDelegate() {
        if (delegate != null) {
            delegate.destroy();
            delegate = null;
        }
    }

    private void sendError(Callback callback, int error) {
        try {
            callback.error(error);
        } catch (RemoteException ignored) {
        }
    }

    private final class ForwardingListener implements RecognitionListener {
        private final Callback callback;

        ForwardingListener(Callback callback) {
            this.callback = callback;
        }

        @Override
        public void onReadyForSpeech(Bundle params) {
            try {
                callback.readyForSpeech(params);
            } catch (RemoteException ignored) {
            }
        }

        @Override
        public void onBeginningOfSpeech() {
            try {
                callback.beginningOfSpeech();
            } catch (RemoteException ignored) {
            }
        }

        @Override
        public void onRmsChanged(float rmsdB) {
            try {
                callback.rmsChanged(rmsdB);
            } catch (RemoteException ignored) {
            }
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
            try {
                callback.bufferReceived(buffer);
            } catch (RemoteException ignored) {
            }
        }

        @Override
        public void onEndOfSpeech() {
            try {
                callback.endOfSpeech();
            } catch (RemoteException ignored) {
            }
        }

        @Override
        public void onError(int error) {
            sendError(callback, error);
            releaseDelegate();
        }

        @Override
        public void onResults(Bundle results) {
            try {
                callback.results(results);
            } catch (RemoteException ignored) {
            }
            releaseDelegate();
        }

        @Override
        public void onPartialResults(Bundle partialResults) {
            try {
                callback.partialResults(partialResults);
            } catch (RemoteException ignored) {
            }
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
            // RecognitionService.Callback has no equivalent custom-event API.
        }
    }
}
