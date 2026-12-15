package run.openbot.assistant

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

internal const val ACTION_ASSISTANT_LAUNCH = "run.openbot.mobile.DIGITAL_ASSISTANT"
internal const val EXTRA_MODE = "run.openbot.mobile.DIGITAL_ASSISTANT_MODE"
internal const val EXTRA_SOURCE = "run.openbot.mobile.DIGITAL_ASSISTANT_SOURCE"
internal const val EXTRA_QUERY = "run.openbot.mobile.DIGITAL_ASSISTANT_QUERY"

internal const val MODE_ASSIST = "assist"
internal const val MODE_SETTINGS = "settings"

internal const val SOURCE_VOICE_INTERACTION = "voice_interaction"
internal const val SOURCE_ASSIST = "assist_intent"
internal const val SOURCE_VOICE_ASSIST = "voice_assist_intent"
internal const val SOURCE_SETTINGS = "settings"

private const val MAX_QUERY_LENGTH = 4_000

internal object AssistantIntents {
  fun resolveMainActivity(context: Context): ComponentName {
    val launcher = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
    if (launcher != null) {
      val target = try {
        context.packageManager.getActivityInfo(launcher, 0).targetActivity
      } catch (_: PackageManager.NameNotFoundException) {
        null
      }
      if (!target.isNullOrEmpty()) {
        val className = if (target.startsWith(".")) "${context.packageName}$target" else target
        return ComponentName(context.packageName, className)
      }
      return launcher
    }
    return ComponentName(context.packageName, "${context.packageName}.MainActivity")
  }

  fun buildMainIntent(
    context: Context,
    mode: String,
    source: String,
    query: String? = null,
  ): Intent =
    Intent(ACTION_ASSISTANT_LAUNCH)
      .setComponent(resolveMainActivity(context))
      .putExtra(EXTRA_MODE, mode)
      .putExtra(EXTRA_SOURCE, source)
      .apply {
        if (!query.isNullOrBlank()) putExtra(EXTRA_QUERY, query)
      }
      .addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or
          Intent.FLAG_ACTIVITY_SINGLE_TOP or
          Intent.FLAG_ACTIVITY_CLEAR_TOP,
      )

  fun extractQuery(intent: Intent?): String? {
    if (intent == null) return null
    val raw = intent.getStringExtra(SearchManager.QUERY)
      ?: intent.getStringExtra(Intent.EXTRA_TEXT)
      ?: return null
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return if (trimmed.length > MAX_QUERY_LENGTH) trimmed.substring(0, MAX_QUERY_LENGTH) else trimmed
  }
}
