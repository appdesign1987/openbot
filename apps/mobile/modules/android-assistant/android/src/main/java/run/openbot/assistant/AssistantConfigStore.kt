package run.openbot.assistant

import android.content.Context
import android.graphics.Color
import android.net.Uri
import java.io.File

internal const val MODE_OVERLAY = "overlay"
internal const val DEFAULT_GLOW_COLOR = 0xFF6C63FF.toInt()
internal const val DEFAULT_AGENT_NAME = "OpenBot"
internal const val DEFAULT_PLACEHOLDER = "Ask OpenBot..."

internal data class AssistantConfig(
  val mode: String,
  val agentName: String,
  val glowColor: Int,
  val placeholder: String,
  val avatarFile: File?,
)

internal object AssistantConfigStore {
  private const val PREFS_NAME = "openbot_android_assistant"
  private const val KEY_MODE = "mode"
  private const val KEY_AGENT_NAME = "agent_name"
  private const val KEY_GLOW_COLOR = "glow_color"
  private const val KEY_PLACEHOLDER = "placeholder"
  private const val KEY_AVATAR_SOURCE = "avatar_source"
  private const val AVATAR_FILE_NAME = "assistant_avatar.png"

  fun save(
    context: Context,
    mode: String,
    agentName: String,
    glowColorHex: String,
    placeholder: String,
    avatarPath: String,
  ) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val previousAgent = prefs.getString(KEY_AGENT_NAME, null)
    val previousSource = prefs.getString(KEY_AVATAR_SOURCE, null)
    val parsedColor = parseColorOrDefault(glowColorHex)
    val cleanMode = mode.trim().ifEmpty { MODE_OVERLAY }
    val cleanName = agentName.trim().ifEmpty { DEFAULT_AGENT_NAME }
    val cleanPlaceholder = placeholder.trim().ifEmpty { DEFAULT_PLACEHOLDER }
    val cleanPath = avatarPath.trim()

    val avatarDest = File(context.filesDir, AVATAR_FILE_NAME)
    var savedSource = previousSource ?: ""

    if (cleanPath.isNotEmpty()) {
      if (cleanPath != previousSource || !avatarDest.exists() || avatarDest.length() == 0L) {
        if (copyAvatarFile(cleanPath, avatarDest)) {
          savedSource = cleanPath
        }
      }
    } else if (previousAgent != null && previousAgent != cleanName) {
      // Agent changed and the new avatar is not yet ready; clear the previous agent's avatar.
      try {
        avatarDest.delete()
      } catch (_: Throwable) {
        // Ignore cleanup failure.
      }
      savedSource = ""
    }

    prefs.edit()
      .putString(KEY_MODE, cleanMode)
      .putString(KEY_AGENT_NAME, cleanName)
      .putInt(KEY_GLOW_COLOR, parsedColor)
      .putString(KEY_PLACEHOLDER, cleanPlaceholder)
      .putString(KEY_AVATAR_SOURCE, savedSource)
      .apply()
  }

  fun load(context: Context): AssistantConfig {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val mode = prefs.getString(KEY_MODE, MODE_OVERLAY) ?: MODE_OVERLAY
    val agentName = prefs.getString(KEY_AGENT_NAME, DEFAULT_AGENT_NAME) ?: DEFAULT_AGENT_NAME
    val glowColor = prefs.getInt(KEY_GLOW_COLOR, DEFAULT_GLOW_COLOR)
    val placeholder = prefs.getString(KEY_PLACEHOLDER, DEFAULT_PLACEHOLDER) ?: DEFAULT_PLACEHOLDER
    val avatarFile = File(context.filesDir, AVATAR_FILE_NAME).takeIf { it.exists() && it.length() > 0L }
    return AssistantConfig(
      mode = mode,
      agentName = agentName,
      glowColor = glowColor,
      placeholder = placeholder,
      avatarFile = avatarFile,
    )
  }

  private fun parseColorOrDefault(hex: String): Int {
    val trimmed = hex.trim()
    if (trimmed.isEmpty()) return DEFAULT_GLOW_COLOR
    return try {
      Color.parseColor(trimmed)
    } catch (_: Throwable) {
      DEFAULT_GLOW_COLOR
    }
  }

  private fun copyAvatarFile(sourcePath: String, destination: File): Boolean {
    return try {
      val resolvedPath = if (sourcePath.startsWith("file://")) {
        Uri.parse(sourcePath).path ?: sourcePath.removePrefix("file://")
      } else {
        sourcePath
      }
      val sourceFile = File(resolvedPath)
      if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() == 0L) return false
      val temp = File(destination.parentFile, "${destination.name}.tmp")
      sourceFile.inputStream().use { input ->
        temp.outputStream().use { output ->
          input.copyTo(output)
        }
      }
      if (!temp.renameTo(destination)) {
        temp.copyTo(destination, overwrite = true)
        temp.delete()
      }
      true
    } catch (_: Throwable) {
      false
    }
  }
}
