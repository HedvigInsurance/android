package com.hedvig.android.feature.glass.showcase

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.hedvig.android.design.system.hedvig.HedvigTheme

/**
 * The AI gradient from the chat redesign board, read off its render. The board names the tokens
 * `prototype/ai-gradient/top` and `prototype/ai-gradient/bottom` but does not define dark ones, so the dark
 * values are a starting point to tune against.
 */
internal object AiGradient {
  private val lightTop = Color(0xFFFBE4DA)
  private val lightMiddle = Color(0xFFF4F1F3)
  private val lightBottom = Color(0xFFECE8F6)
  private val darkTop = Color(0xFF3A2925)
  private val darkMiddle = Color(0xFF151516)
  private val darkBottom = Color(0xFF221E34)

  val top: Color
    @Composable @ReadOnlyComposable get() = if (HedvigTheme.colorScheme.isLight) lightTop else darkTop

  val bottom: Color
    @Composable @ReadOnlyComposable get() = if (HedvigTheme.colorScheme.isLight) lightBottom else darkBottom

  @Composable
  @ReadOnlyComposable
  fun background(background: ShowcaseBackground): Brush = when (background) {
    ShowcaseBackground.AiGradient -> if (HedvigTheme.colorScheme.isLight) {
      Brush.verticalGradient(0f to lightTop, 0.45f to lightMiddle, 1f to lightBottom)
    } else {
      Brush.verticalGradient(0f to darkTop, 0.45f to darkMiddle, 1f to darkBottom)
    }

    ShowcaseBackground.Flat -> Brush.verticalGradient(
      listOf(HedvigTheme.colorScheme.backgroundPrimary, HedvigTheme.colorScheme.backgroundPrimary),
    )
  }

  /** The colour the top wash fades from: the gradient's top, or the plain background when it is off. */
  @Composable
  @ReadOnlyComposable
  fun washTop(background: ShowcaseBackground): Color = when (background) {
    ShowcaseBackground.AiGradient -> top
    ShowcaseBackground.Flat -> HedvigTheme.colorScheme.backgroundPrimary
  }

  @Composable
  @ReadOnlyComposable
  fun washBottom(background: ShowcaseBackground): Color = when (background) {
    ShowcaseBackground.AiGradient -> bottom
    ShowcaseBackground.Flat -> HedvigTheme.colorScheme.backgroundPrimary
  }
}

/** The fill a translucent control tints its backdrop with, before [GlassTuning.tintAlpha] is applied. */
internal val glassTintBase: Color
  @Composable @ReadOnlyComposable get() = if (HedvigTheme.colorScheme.isLight) Color.White else Color(0xFF2A2A2C)
