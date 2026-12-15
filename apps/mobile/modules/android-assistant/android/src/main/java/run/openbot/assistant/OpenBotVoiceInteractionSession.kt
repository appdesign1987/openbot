package run.openbot.assistant

import android.content.Context
import android.os.Bundle
import android.service.voice.VoiceInteractionSession

/**
 * Hands off system assist triggers (power button hold, corner swipe, headset assist) straight to
 * OpenBot's MainActivity without flashing an empty overlay window.
 */
class OpenBotVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
  override fun onPrepareShow(args: Bundle?, showFlags: Int) {
    super.onPrepareShow(args, showFlags)
    setUiEnabled(false)
  }

  override fun onShow(args: Bundle?, showFlags: Int) {
    super.onShow(args, showFlags)
    val intent = AssistantIntents.buildMainIntent(
      context = context,
      mode = MODE_ASSIST,
      source = SOURCE_VOICE_INTERACTION,
    )
    try {
      startAssistantActivity(intent)
    } catch (_: Throwable) {
      try {
        context.startActivity(intent)
      } catch (_: Throwable) {
        // Ignore if the system blocks activity startup in the current state.
      }
    }
    hide()
  }
}
