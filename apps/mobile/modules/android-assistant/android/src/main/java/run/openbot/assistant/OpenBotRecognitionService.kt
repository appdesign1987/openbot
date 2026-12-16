package run.openbot.assistant

import android.content.Intent
import android.os.RemoteException
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Companion RecognitionService required by AOSP VoiceInteractionServiceInfo validation so Android
 * recognizes OpenBot as a full VoiceInteractionService assistant. OpenBot runs its own speech
 * pipeline inside the app rather than acting as a system-wide speech-to-text backend for other apps.
 */
class OpenBotRecognitionService : RecognitionService() {
  override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
    try {
      listener?.error(SpeechRecognizer.ERROR_CLIENT)
    } catch (_: RemoteException) {
      // Caller disconnected before receiving the error.
    }
  }

  override fun onCancel(listener: Callback?) = Unit

  override fun onStopListening(listener: Callback?) = Unit
}
