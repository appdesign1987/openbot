package run.openbot.assistant

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

private const val ASSISTANT_LAUNCH_EVENT = "onAssistantLaunch"
private const val REQUEST_CODE_ROLE_ASSISTANT = 0x4F42

private data class AssistantLaunchPayload(
  val mode: String,
  val source: String,
  val query: String?,
  val action: String?,
)

/**
 * Bridges Android's default digital assistant role and assist launch intents to JavaScript.
 * Holds an incoming launch until JavaScript registers its listener so cold starts are not missed.
 */
class AndroidAssistantModule : Module() {
  private val lock = Any()
  private var listening = false
  private var pending: AssistantLaunchPayload? = null

  override fun definition() = ModuleDefinition {
    Name("OpenBotAndroidAssistant")

    Events(ASSISTANT_LAUNCH_EVENT)

    Function("isDefaultAssistant") {
      isDefaultAssistant()
    }

    Function("requestDefaultAssistant") {
      requestDefaultAssistant()
    }

    Function("openAssistantSettings") {
      openAssistantSettings()
    }

    Function("setAssistantConfig") { mode: String, agentName: String, glowColor: String, placeholder: String, avatarPath: String ->
      val context = appContext.reactContext ?: return@Function
      AssistantConfigStore.save(
        context = context,
        mode = mode,
        agentName = agentName,
        glowColorHex = glowColor,
        placeholder = placeholder,
        avatarPath = avatarPath,
      )
    }

    OnStartObserving {
      synchronized(lock) { listening = true }
      receive(appContext.currentActivity?.intent)
    }

    OnStopObserving {
      synchronized(lock) { listening = false }
    }

    OnActivityEntersForeground {
      receive(appContext.currentActivity?.intent)
    }

    OnNewIntent { intent ->
      receive(intent)
    }
  }

  private fun isDefaultAssistant(): Boolean {
    val context = appContext.reactContext ?: return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val roleManager = context.getSystemService(RoleManager::class.java)
      if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
        return roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
      }
    }
    if (VoiceInteractionService.isActiveService(context, ComponentName(context, OpenBotVoiceInteractionService::class.java))) {
      return true
    }
    val assistant = try {
      Settings.Secure.getString(context.contentResolver, "assistant")
    } catch (_: Throwable) {
      null
    } ?: return false
    val component = ComponentName.unflattenFromString(assistant)
    return component?.packageName == context.packageName
  }

  @Suppress("DEPRECATION")
  private fun requestDefaultAssistant(): Boolean {
    val activity = appContext.currentActivity ?: return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val roleManager = activity.getSystemService(RoleManager::class.java)
      if (
        roleManager != null &&
        roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
        !roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
      ) {
        try {
          val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
          activity.startActivityForResult(intent, REQUEST_CODE_ROLE_ASSISTANT)
          return true
        } catch (_: Throwable) {
          // Fall through to Android assistant settings if the ROM rejects the role prompt.
        }
      }
    }
    return openAssistantSettings()
  }

  private fun openAssistantSettings(): Boolean {
    val activity = appContext.currentActivity ?: return false
    val actions = listOf(
      Settings.ACTION_VOICE_INPUT_SETTINGS,
      Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
      Settings.ACTION_SETTINGS,
    )
    for (action in actions) {
      try {
        activity.startActivity(Intent(action))
        return true
      } catch (_: ActivityNotFoundException) {
        // Try next settings fallback.
      } catch (_: SecurityException) {
        // Try next settings fallback.
      }
    }
    return false
  }

  private fun receive(intent: Intent?) {
    val payload = synchronized(lock) {
      takePayload(intent)?.let { pending = it }
      if (!listening) return
      pending.also { pending = null }
    } ?: return
    val event = buildMap<String, Any> {
      put("mode", payload.mode)
      put("source", payload.source)
      if (payload.query != null) put("query", payload.query)
      if (payload.action != null) put("action", payload.action)
    }
    sendEvent(ASSISTANT_LAUNCH_EVENT, event)
  }

  private fun takePayload(intent: Intent?): AssistantLaunchPayload? {
    if (intent == null || intent.action != ACTION_ASSISTANT_LAUNCH) return null
    // Reopening the task from Recents replays its original launch intent. Ignore it.
    if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
    val mode = intent.getStringExtra(EXTRA_MODE) ?: return null
    val source = intent.getStringExtra(EXTRA_SOURCE) ?: SOURCE_ASSIST
    val query = intent.getStringExtra(EXTRA_QUERY)?.trim()?.takeIf { it.isNotEmpty() }
    val action = intent.getStringExtra(EXTRA_ACTION)?.trim()?.takeIf { it.isNotEmpty() }
    // Clear the extras so a later foreground or observer check cannot replay the same trigger.
    intent.removeExtra(EXTRA_MODE)
    intent.removeExtra(EXTRA_SOURCE)
    intent.removeExtra(EXTRA_QUERY)
    intent.removeExtra(EXTRA_ACTION)
    return AssistantLaunchPayload(mode = mode, source = source, query = query, action = action)
  }
}
