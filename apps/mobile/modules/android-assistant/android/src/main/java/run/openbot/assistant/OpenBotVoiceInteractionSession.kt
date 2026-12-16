package run.openbot.assistant

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.view.View
import android.view.WindowManager

/**
 * Handles system assist triggers (power button hold, corner swipe, headset assist).
 * In overlay mode, displays the floating agent pill over the current app; tapping an action
 * forwards straight to OpenBot's existing MainActivity without spawning a second task.
 */
class OpenBotVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
  private var overlayView: AssistantOverlayView? = null
  private var showingOverlay = true

  override fun onPrepareShow(args: Bundle?, showFlags: Int) {
    super.onPrepareShow(args, showFlags)
    val config = AssistantConfigStore.load(context)
    showingOverlay = config.mode == MODE_OVERLAY
    setUiEnabled(showingOverlay)
  }

  override fun onCreateContentView(): View {
    val view = AssistantOverlayView(
      context = context,
      onAction = { action, query -> launchAndHide(action, query) },
      onDismiss = { hide() },
    )
    view.applyConfig(AssistantConfigStore.load(context))
    overlayView = view
    return view
  }

  override fun onShow(args: Bundle?, showFlags: Int) {
    super.onShow(args, showFlags)
    val config = AssistantConfigStore.load(context)
    if (config.mode != MODE_OVERLAY) {
      launchAndHide(config.mode, null)
      return
    }
    configureTransparentWindow()
    overlayView?.applyConfig(config)
    overlayView?.animateIn()
  }

  override fun onHide() {
    overlayView?.stopAnimation()
    super.onHide()
  }

  override fun onComputeInsets(outInsets: Insets) {
    super.onComputeInsets(outInsets)
    outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_FRAME
  }

  private fun configureTransparentWindow() {
    val win = window?.window ?: return
    win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    win.setDimAmount(0f)
    win.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
  }

  private fun launchAndHide(action: String, query: String?) {
    val intent = AssistantIntents.buildMainIntent(
      context = context,
      mode = MODE_ASSIST,
      source = SOURCE_VOICE_INTERACTION,
      query = query,
      action = action,
    )
    try {
      context.startActivity(intent)
    } catch (_: Throwable) {
      // Ignore if the system blocks activity startup in the current state.
    }
    hide()
  }
}
