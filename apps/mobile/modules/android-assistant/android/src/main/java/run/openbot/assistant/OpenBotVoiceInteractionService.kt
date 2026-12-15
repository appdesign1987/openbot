package run.openbot.assistant

import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession

/**
 * Registers OpenBot as an Android digital assistant (RoleManager.ROLE_ASSISTANT).
 * Android binds this service while OpenBot is selected as the default digital assistant app.
 */
class OpenBotVoiceInteractionService : VoiceInteractionService() {
  override fun onLaunchVoiceAssistFromKeyguard() {
    showSession(Bundle(), VoiceInteractionSession.SHOW_WITH_ASSIST)
  }
}
