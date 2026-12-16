package run.openbot.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.io.File
import kotlin.math.max
import kotlin.math.min

private const val PILL_CONTAINER_HEIGHT = 112

/**
 * Floating bottom assistant pill overlay with the chosen agent's avatar and a dynamic
 * two-tone glow derived from the agent's accent color.
 */
internal class AssistantOverlayView(
  context: Context,
  private val onAction: (String, String?) -> Unit,
  private val onDismiss: () -> Unit,
) : FrameLayout(context) {

  private val density = context.resources.displayMetrics.density
  private val scrimView: View
  private val glowContainer: GlowPillContainer
  private val avatarView: CircularAgentAvatarView
  private val promptField: EditText
  private val micButton: MicIconButton
  private val voiceButton: VoiceWaveButton
  private var navBarBottomInset = 0

  init {
    isClickable = true
    isFocusable = true
    clipChildren = false
    clipToPadding = false
    setOnClickListener { onDismiss() }

    scrimView = View(context).apply {
      background = GradientDrawable(
        GradientDrawable.Orientation.BOTTOM_TOP,
        intArrayOf(0x59000000, 0x1F000000, 0x00000000),
      )
      isClickable = false
    }
    addView(
      scrimView,
      LayoutParams(LayoutParams.MATCH_PARENT, dp(160), Gravity.BOTTOM),
    )

    glowContainer = GlowPillContainer(context)
    val pillRow = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(11), dp(8), dp(10), dp(8))
      isClickable = true
      setOnClickListener { focusInput() }
    }

    avatarView = CircularAgentAvatarView(context).apply {
      contentDescription = DEFAULT_AGENT_NAME
      setOnClickListener { onAction(ACTION_ASK, null) }
    }
    pillRow.addView(avatarView, LinearLayout.LayoutParams(dp(42), dp(42)))

    promptField = EditText(context).apply {
      hint = DEFAULT_PLACEHOLDER
      setHintTextColor(0xA6D6DAE4.toInt())
      setTextColor(0xFFD6DAE4.toInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      background = null
      setPadding(0, 0, 0, 0)
      isSingleLine = true
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
      imeOptions = EditorInfo.IME_ACTION_SEND
      setOnEditorActionListener { _, actionId, event ->
        val pressedEnter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
        if (actionId == EditorInfo.IME_ACTION_SEND || pressedEnter) {
          submitTypedQuery()
          true
        } else {
          false
        }
      }
    }
    pillRow.addView(
      promptField,
      LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
        marginStart = dp(12)
        marginEnd = dp(8)
      },
    )

    micButton = MicIconButton(context).apply {
      contentDescription = "Dictate"
      setOnClickListener { onAction(ACTION_DICTATE, null) }
    }
    pillRow.addView(micButton, LinearLayout.LayoutParams(dp(42), dp(42)))

    voiceButton = VoiceWaveButton(context).apply {
      contentDescription = "Voice conversation"
      setOnClickListener { onAction(ACTION_VOICE, null) }
    }
    pillRow.addView(
      voiceButton,
      LinearLayout.LayoutParams(dp(42), dp(42)).apply {
        marginStart = dp(6)
      },
    )

    glowContainer.addView(
      pillRow,
      LayoutParams(LayoutParams.MATCH_PARENT, dp(62)),
    )

    val containerParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(PILL_CONTAINER_HEIGHT), Gravity.BOTTOM).apply {
      marginStart = dp(4)
      marginEnd = dp(4)
      bottomMargin = dp(8)
    }
    addView(glowContainer, containerParams)

    setOnApplyWindowInsetsListener { _, insets ->
      navBarBottomInset = extractBottomInset(insets)
      updateBottomMargin()
      insets
    }
  }

  fun applyConfig(config: AssistantConfig) {
    val (primaryGlow, companionGlow) = deriveGlowPalette(config.glowColor)
    glowContainer.setGlowColors(primaryGlow, companionGlow)
    avatarView.update(config.agentName, config.avatarFile, primaryGlow, companionGlow)
    promptField.hint = config.placeholder
    promptField.contentDescription = config.placeholder
    voiceButton.setColors(primaryGlow, companionGlow)
  }

  fun focusInput() {
    promptField.requestFocus()
    promptField.post {
      val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
      manager?.showSoftInput(promptField, InputMethodManager.SHOW_IMPLICIT)
    }
  }

  private fun submitTypedQuery() {
    val query = promptField.text?.toString()?.trim().orEmpty()
    if (query.isEmpty()) return
    promptField.setText("")
    onAction(ACTION_ASK, query)
  }

  fun animateIn() {
    scrimView.alpha = 0f
    scrimView.animate()
      .alpha(1f)
      .setDuration(200L)
      .start()

    glowContainer.alpha = 0f
    glowContainer.translationY = dp(36).toFloat()
    glowContainer.animate()
      .alpha(1f)
      .translationY(0f)
      .setDuration(240L)
      .setInterpolator(DecelerateInterpolator(2.2f))
      .start()

    glowContainer.startPulse()
    focusInput()
  }

  fun stopAnimation() {
    glowContainer.stopPulse()
    scrimView.animate().cancel()
    glowContainer.animate().cancel()
  }

  private fun updateBottomMargin() {
    val params = glowContainer.layoutParams as? LayoutParams ?: return
    params.bottomMargin = navBarBottomInset + dp(8)
    glowContainer.layoutParams = params
  }

  @Suppress("DEPRECATION")
  private fun extractBottomInset(insets: WindowInsets): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val navigation = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
      val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
      max(navigation, keyboard)
    } else {
      insets.systemWindowInsetBottom
    }
  }

  private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

  private fun deriveGlowPalette(baseColor: Int): Pair<Int, Int> {
    val hsv = FloatArray(3)
    Color.colorToHSV(baseColor, hsv)
    // Keep the chosen agent's exact hue, ensuring vivid glow visibility on dark glass.
    val primaryHsv = floatArrayOf(
      hsv[0],
      max(hsv[1], 0.58f),
      max(hsv[2], 0.84f),
    )
    val companionHsv = floatArrayOf(
      (hsv[0] + 32f) % 360f,
      max(hsv[1], 0.62f),
      min(max(hsv[2] + 0.08f, 0.86f), 1f),
    )
    return Color.HSVToColor(primaryHsv) to Color.HSVToColor(companionHsv)
  }

  private inner class GlowPillContainer(context: Context) : FrameLayout(context) {
    private val padH = dp(16)
    private val padTop = dp(24)
    private val padBottom = dp(26)
    private val glowLayer: GlowBackdropView
    private val pillBackground: PillSurfaceView
    private var pulseAnimator: ValueAnimator? = null

    init {
      clipChildren = false
      clipToPadding = false
      setPadding(padH, padTop, padH, padBottom)

      glowLayer = GlowBackdropView(context)
      addView(glowLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

      pillBackground = PillSurfaceView(context)
      addView(pillBackground, LayoutParams(LayoutParams.MATCH_PARENT, dp(62)))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
      super.onMeasure(widthMeasureSpec, heightMeasureSpec)
      // Let glowLayer span the full padded container so the blur never clips at the pill edge.
      val fullW = MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY)
      val fullH = MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY)
      glowLayer.measure(fullW, fullH)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
      super.onLayout(changed, left, top, right, bottom)
      glowLayer.layout(0, 0, right - left, bottom - top)
    }

    fun setGlowColors(primary: Int, companion: Int) {
      glowLayer.setGlowColors(primary, companion)
      pillBackground.setGlowColors(primary, companion)
    }

    fun startPulse() {
      stopPulse()
      pulseAnimator = ValueAnimator.ofFloat(0.76f, 1.0f).apply {
        duration = 1600L
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener { animator ->
          glowLayer.alpha = animator.animatedValue as Float
        }
        start()
      }
    }

    fun stopPulse() {
      pulseAnimator?.cancel()
      pulseAnimator = null
      glowLayer.alpha = 1f
    }

    private inner class GlowBackdropView(context: Context) : View(context) {
      private val glowRect = RectF()
      private val innerRect = RectF()
      private var primaryGlow = DEFAULT_GLOW_COLOR
      private var companionGlow = 0xFF9D4EDD.toInt()

      private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(dp(20).toFloat(), BlurMaskFilter.Blur.NORMAL)
      }
      private val innerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(dp(10).toFloat(), BlurMaskFilter.Blur.NORMAL)
      }

      init {
        // Software layer ensures BlurMaskFilter renders a true Gaussian glow on every GPU.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
      }

      fun setGlowColors(primary: Int, companion: Int) {
        primaryGlow = primary
        companionGlow = companion
        updateShaders(width.toFloat())
        invalidate()
      }

      override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateShaders(w.toFloat())
      }

      private fun updateShaders(w: Float) {
        if (w <= 0f) return
        val left = padH.toFloat()
        val right = w - padH.toFloat()
        outerGlowPaint.shader = LinearGradient(
          left,
          0f,
          right,
          0f,
          intArrayOf(
            withAlpha(primaryGlow, 0xA8),
            withAlpha(companionGlow, 0xC4),
            withAlpha(primaryGlow, 0xA8),
          ),
          floatArrayOf(0f, 0.5f, 1f),
          Shader.TileMode.CLAMP,
        )
        innerGlowPaint.shader = LinearGradient(
          left,
          0f,
          right,
          0f,
          intArrayOf(
            withAlpha(primaryGlow, 0xD8),
            withAlpha(companionGlow, 0xE8),
            withAlpha(primaryGlow, 0xD8),
          ),
          floatArrayOf(0f, 0.5f, 1f),
          Shader.TileMode.CLAMP,
        )
      }

      override fun onDraw(canvas: Canvas) {
        val left = padH.toFloat()
        val top = padTop.toFloat()
        val right = (width - padH).toFloat()
        val bottom = (height - padBottom).toFloat()
        if (right <= left || bottom <= top) return

        val radius = (bottom - top) / 2f
        glowRect.set(left - dp(2), top + dp(2), right + dp(2), bottom + dp(6))
        canvas.drawRoundRect(glowRect, radius + dp(4), radius + dp(4), outerGlowPaint)

        innerRect.set(left, top + dp(1), right, bottom + dp(2))
        canvas.drawRoundRect(innerRect, radius, radius, innerGlowPaint)
      }
    }

    private inner class PillSurfaceView(context: Context) : View(context) {
      private val pillRect = RectF()
      private var primaryGlow = DEFAULT_GLOW_COLOR
      private var companionGlow = 0xFF9D4EDD.toInt()

      private val pillFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xF2151820.toInt()
      }
      private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
      }

      fun setGlowColors(primary: Int, companion: Int) {
        primaryGlow = primary
        companionGlow = companion
        updateBorderShader(width.toFloat())
        invalidate()
      }

      override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBorderShader(w.toFloat())
      }

      private fun updateBorderShader(w: Float) {
        if (w <= 0f) return
        pillBorderPaint.shader = LinearGradient(
          0f,
          0f,
          w,
          0f,
          intArrayOf(
            withAlpha(primaryGlow, 0xCC),
            withAlpha(companionGlow, 0xEE),
            withAlpha(primaryGlow, 0xCC),
          ),
          floatArrayOf(0f, 0.5f, 1f),
          Shader.TileMode.CLAMP,
        )
      }

      override fun onDraw(canvas: Canvas) {
        val inset = pillBorderPaint.strokeWidth / 2f
        if (width <= inset * 2 || height <= inset * 2) return
        pillRect.set(inset, inset, width - inset, height - inset)
        val radius = pillRect.height() / 2f
        canvas.drawRoundRect(pillRect, radius, radius, pillFillPaint)
        canvas.drawRoundRect(pillRect, radius, radius, pillBorderPaint)
      }
    }
  }

  private inner class CircularAgentAvatarView(context: Context) : View(context) {
    private var bitmap: Bitmap? = null
    private var currentPath: String? = null
    private var currentModified: Long = 0L
    private var initial: String = "O"
    private var primaryGlow = DEFAULT_GLOW_COLOR
    private var companionGlow = 0xFF9D4EDD.toInt()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 1.6f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val shaderMatrix = Matrix()

    fun update(agentName: String, avatarFile: File?, primary: Int, companion: Int) {
      initial = agentName.trim().firstOrNull()?.uppercase() ?: "O"
      contentDescription = agentName
      primaryGlow = primary
      companionGlow = companion
      ringPaint.color = withAlpha(primaryGlow, 0xD8)

      val filePath = avatarFile?.absolutePath
      val modified = avatarFile?.lastModified() ?: 0L
      if (filePath != currentPath || modified != currentModified) {
        currentPath = filePath
        currentModified = modified
        val decoded = if (filePath != null) {
          try {
            BitmapFactory.decodeFile(filePath)
          } catch (_: Throwable) {
            null
          }
        } else {
          null
        }
        val old = bitmap
        bitmap = decoded
        if (old != null && old != decoded && !old.isRecycled) {
          old.recycle()
        }
        rebuildBitmapShader()
      }
      updateFallbackShader()
      invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      rebuildBitmapShader()
      updateFallbackShader()
    }

    private fun updateFallbackShader() {
      if (width <= 0 || height <= 0) return
      bgPaint.shader = LinearGradient(
        0f,
        0f,
        width.toFloat(),
        height.toFloat(),
        primaryGlow,
        companionGlow,
        Shader.TileMode.CLAMP,
      )
    }

    private fun rebuildBitmapShader() {
      val bmp = bitmap
      if (bmp == null || bmp.isRecycled || width <= 0 || height <= 0) {
        bitmapPaint.shader = null
        return
      }
      val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
      val scale = max(width.toFloat() / bmp.width.toFloat(), height.toFloat() / bmp.height.toFloat())
      val dx = (width - bmp.width * scale) / 2f
      val dy = (height - bmp.height * scale) / 2f
      shaderMatrix.reset()
      shaderMatrix.setScale(scale, scale)
      shaderMatrix.postTranslate(dx, dy)
      shader.setLocalMatrix(shaderMatrix)
      bitmapPaint.shader = shader
    }

    override fun onDraw(canvas: Canvas) {
      val cx = width / 2f
      val cy = height / 2f
      val radius = min(cx, cy) - ringPaint.strokeWidth
      if (radius <= 0f) return

      val bmp = bitmap
      if (bmp != null && !bmp.isRecycled && bitmapPaint.shader != null) {
        // Soft tinted base behind transparent PNG edges (like Bloub plush avatars).
        bgPaint.alpha = 52
        canvas.drawCircle(cx, cy, radius, bgPaint)
        bgPaint.alpha = 255
        canvas.drawCircle(cx, cy, radius, bitmapPaint)
      } else {
        canvas.drawCircle(cx, cy, radius, bgPaint)
        textPaint.textSize = radius * 0.92f
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(initial, cx, baseline, textPaint)
      }
      canvas.drawCircle(cx, cy, radius, ringPaint)
    }
  }

  private inner class MicIconButton(context: Context) : View(context) {
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = 0x1AFFFFFF
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = 0xFFE6EAF2.toInt()
      strokeWidth = 2f * density
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
    private val capsuleRect = RectF()
    private val arcRect = RectF()

    init {
      isClickable = true
      isFocusable = true
    }

    override fun drawableStateChanged() {
      super.drawableStateChanged()
      bgPaint.color = if (isPressed) 0x33FFFFFF else 0x16FFFFFF
      invalidate()
    }

    override fun onDraw(canvas: Canvas) {
      val cx = width / 2f
      val cy = height / 2f
      val radius = min(cx, cy) - dp(1)
      canvas.drawCircle(cx, cy, radius, bgPaint)

      val unit = min(width, height) / 42f
      // Mic capsule
      capsuleRect.set(cx - 3.6f * unit, cy - 9.2f * unit, cx + 3.6f * unit, cy + 1.4f * unit)
      canvas.drawRoundRect(capsuleRect, 3.6f * unit, 3.6f * unit, strokePaint)

      // Pickup arc
      arcRect.set(cx - 7.2f * unit, cy - 5.5f * unit, cx + 7.2f * unit, cy + 5.6f * unit)
      canvas.drawArc(arcRect, 0f, 180f, false, strokePaint)

      // Stand stem + base
      canvas.drawLine(cx, cy + 5.6f * unit, cx, cy + 9.4f * unit, strokePaint)
      canvas.drawLine(cx - 3.6f * unit, cy + 9.4f * unit, cx + 3.6f * unit, cy + 9.4f * unit, strokePaint)
    }
  }

  private inner class VoiceWaveButton(context: Context) : View(context) {
    private var primaryGlow = DEFAULT_GLOW_COLOR
    private var companionGlow = 0xFF9D4EDD.toInt()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = Color.WHITE
      strokeWidth = 2.4f * density
      strokeCap = Paint.Cap.ROUND
    }

    init {
      isClickable = true
      isFocusable = true
    }

    fun setColors(primary: Int, companion: Int) {
      primaryGlow = primary
      companionGlow = companion
      updateShader()
      invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      updateShader()
    }

    override fun drawableStateChanged() {
      super.drawableStateChanged()
      alpha = if (isPressed) 0.82f else 1f
    }

    private fun updateShader() {
      if (width <= 0 || height <= 0) return
      bgPaint.shader = LinearGradient(
        0f,
        0f,
        width.toFloat(),
        height.toFloat(),
        primaryGlow,
        companionGlow,
        Shader.TileMode.CLAMP,
      )
    }

    override fun onDraw(canvas: Canvas) {
      val cx = width / 2f
      val cy = height / 2f
      val radius = min(cx, cy) - dp(1)
      canvas.drawCircle(cx, cy, radius, bgPaint)

      val unit = min(width, height) / 42f
      val offsets = floatArrayOf(-6.6f, -2.2f, 2.2f, 6.6f)
      val halfHeights = floatArrayOf(3.8f, 7.6f, 5.4f, 3.2f)
      for (i in offsets.indices) {
        val x = cx + offsets[i] * unit
        val h = halfHeights[i] * unit
        canvas.drawLine(x, cy - h, x, cy + h, barPaint)
      }
    }
  }

  private fun withAlpha(color: Int, alpha: Int): Int =
    Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
