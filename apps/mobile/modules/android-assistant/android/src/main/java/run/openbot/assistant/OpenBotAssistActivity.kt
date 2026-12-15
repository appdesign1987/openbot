package run.openbot.assistant

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Handles direct ACTION_ASSIST and ACTION_VOICE_ASSIST intents by forwarding them to MainActivity.
 */
class OpenBotAssistActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val source = if (intent?.action == Intent.ACTION_VOICE_ASSIST) SOURCE_VOICE_ASSIST else SOURCE_ASSIST
    val query = AssistantIntents.extractQuery(intent)
    val mainIntent = AssistantIntents.buildMainIntent(
      context = this,
      mode = MODE_ASSIST,
      source = source,
      query = query,
    )
    try {
      startActivity(mainIntent)
    } catch (_: Throwable) {
      // Ignore if MainActivity cannot be launched.
    }
    finish()
  }
}
