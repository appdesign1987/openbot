package run.openbot.assistant

import android.app.Activity
import android.os.Bundle

/**
 * Opened when the user taps the settings gear next to OpenBot in Android's Digital assistant app
 * settings. Forwards into OpenBot's in-app Digital assistant settings screen.
 */
class OpenBotAssistantSettingsActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val mainIntent = AssistantIntents.buildMainIntent(
      context = this,
      mode = MODE_SETTINGS,
      source = SOURCE_SETTINGS,
    )
    try {
      startActivity(mainIntent)
    } catch (_: Throwable) {
      // Ignore if MainActivity cannot be launched.
    }
    finish()
  }
}
