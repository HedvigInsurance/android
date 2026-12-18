package com.hedvig.android.feature.glass.showcase

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * A design exploration of glass effects on the chat redesign, for comparing what each API level can draw. Only
 * debug and staging builds contain it.
 */
class GlassShowcaseActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    setContent {
      GlassShowcase(onExit = ::finish)
    }
  }
}

private data class FocusTarget(val variant: GlassVariant, val darkTheme: Boolean)

@Composable
private fun GlassShowcase(onExit: () -> Unit) {
  val tuning = remember { GlassTuning() }
  val transform = remember { CanvasTransform() }
  var focus by remember { mutableStateOf<FocusTarget?>(null) }
  var tuningOpen by remember { mutableStateOf(false) }
  CompositionLocalProvider(LocalGlassTuning provides tuning) {
    FrameTheme(darkTheme = false) {
      Box(Modifier.fillMaxSize()) {
        val currentFocus = focus
        if (currentFocus == null) {
          ShowcaseCanvas(
            transform = transform,
            onFocus = { variant, darkTheme -> focus = FocusTarget(variant, darkTheme) },
            onTune = { tuningOpen = true },
          )
        } else {
          FocusPager(
            initial = currentFocus,
            onPageChange = { focus = currentFocus.copy(variant = it) },
            onExit = { focus = null },
            onTune = { tuningOpen = true },
          )
        }
        if (tuningOpen) {
          TuningPanel(
            darkTheme = currentFocus?.darkTheme,
            onDarkThemeChange = { dark -> focus = focus?.copy(darkTheme = dark) },
            onDismiss = { tuningOpen = false },
          )
        }
      }
      BackHandler {
        when {
          tuningOpen -> tuningOpen = false
          focus != null -> focus = null
          else -> onExit()
        }
      }
    }
  }
}

/** One variant at a time at real size, edge to edge like the real app. Swipe sideways to switch variant. */
@Composable
private fun FocusPager(
  initial: FocusTarget,
  onPageChange: (GlassVariant) -> Unit,
  onExit: () -> Unit,
  onTune: () -> Unit,
) {
  val pagerState = rememberPagerState(initialPage = initial.variant.ordinal) { GlassVariant.entries.size }
  LaunchedEffect(pagerState.settledPage) {
    onPageChange(GlassVariant.entries[pagerState.settledPage])
  }
  val systemInsets = WindowInsets.systemBars.asPaddingValues()
  FrameTheme(darkTheme = initial.darkTheme) {
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
      val variant = GlassVariant.entries[page]
      ChatFrame(
        variant = variant,
        systemInsets = systemInsets,
        subtitle = variant.title,
        onClose = onExit,
        onTune = onTune,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}
