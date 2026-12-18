package com.hedvig.android.feature.glass.showcase

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.Icon
import com.hedvig.android.design.system.hedvig.icon.ArrowUp
import com.hedvig.android.design.system.hedvig.icon.Checkmark
import com.hedvig.android.design.system.hedvig.icon.Close
import com.hedvig.android.design.system.hedvig.icon.HedvigIcons
import com.hedvig.android.design.system.hedvig.icon.InfoFilled
import com.hedvig.android.design.system.hedvig.icon.Plus
import com.hedvig.android.design.system.hedvig.icon.Settings
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private val HeaderHeight = 76.dp
private val BottomChromeHeight = 152.dp

/** Member and specialist bubbles: rounder than a card, but not a pill, since bubbles often run several lines. */
private val ChatBubbleShape = RoundedCornerShape(24.dp)

/**
 * Wraps [content] in the Hedvig theme, and also tells the platform configuration it is in dark mode, since
 * Haze's glass reads the system appearance from it.
 */
@Composable
internal fun FrameTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
  val configuration = LocalConfiguration.current
  val themedConfiguration = remember(configuration, darkTheme) {
    Configuration(configuration).apply {
      val night = if (darkTheme) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
      uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    }
  }
  CompositionLocalProvider(LocalConfiguration provides themedConfiguration) {
    HedvigTheme(darkTheme = darkTheme, content = content)
  }
}

/**
 * The chat screen from the redesign's final proposal, with its glass drawn as [variant] draws it.
 *
 * @param systemInsets space the status and navigation bars take, so the header and input sit below and above
 * them while the messages still scroll underneath.
 * @param subtitle the header's second line.
 * @param onClose the header's close button; the canvas leaves it inert, focus mode uses it to leave.
 * @param onTune the leading header button, shown only when not null.
 */
@Composable
internal fun ChatFrame(
  variant: GlassVariant,
  systemInsets: PaddingValues,
  subtitle: String,
  onClose: (() -> Unit)?,
  onTune: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val tuning = LocalGlassTuning.current
  val hazeState = rememberHazeState()
  val layerBackdrop = rememberLayerBackdrop()
  val backdrops = remember(hazeState, layerBackdrop) { FrameBackdrops(hazeState, layerBackdrop) }
  val top = systemInsets.calculateTopPadding()
  val bottom = systemInsets.calculateBottomPadding()
  CompositionLocalProvider(LocalFrameBackdrops provides backdrops) {
    Box(modifier.background(HedvigTheme.colorScheme.backgroundPrimary)) {
      val chromeTop = top + HeaderHeight
      val chromeBottom = bottom + BottomChromeHeight
      Messages(
        contentPadding = if (variant.scrollsUnderChrome) {
          PaddingValues(top = chromeTop + 8.dp, bottom = chromeBottom + 8.dp)
        } else {
          PaddingValues(top = 8.dp, bottom = 8.dp)
        },
        modifier = Modifier
          .fillMaxSize()
          .then(
            if (variant.scrollsUnderChrome) {
              Modifier
            } else {
              Modifier.padding(top = chromeTop, bottom = chromeBottom)
            },
          )
          .then(if (variant.usesHaze) Modifier.hazeSource(hazeState) else Modifier)
          .then(if (variant == GlassVariant.KyantLens) Modifier.layerBackdrop(layerBackdrop) else Modifier)
          .background(AiGradient.background(tuning.background)),
      )
      Header(
        variant = variant,
        topInset = top,
        subtitle = subtitle,
        onClose = onClose,
        onTune = onTune,
        modifier = Modifier.align(Alignment.TopCenter),
      )
      BottomChrome(
        variant = variant,
        bottomInset = bottom,
        modifier = Modifier.align(Alignment.BottomCenter),
      )
    }
  }
}

@Composable
private fun Header(
  variant: GlassVariant,
  topInset: Dp,
  subtitle: String,
  onClose: (() -> Unit)?,
  onTune: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val tuning = LocalGlassTuning.current
  Box(modifier.fillMaxWidth()) {
    if (variant.scrollsUnderChrome) {
      Box(
        Modifier
          .fillMaxWidth()
          .height(topInset + tuning.edgeHeight.dp)
          .topScrollEdge(variant, solidHeight = topInset + HeaderHeight),
      )
    } else {
      Box(
        Modifier
          .fillMaxWidth()
          .height(topInset + HeaderHeight)
          .background(HedvigTheme.colorScheme.backgroundPrimary)
          .border(0.5.dp, HedvigTheme.colorScheme.borderPrimary),
      )
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .padding(top = topInset)
        .height(HeaderHeight)
        .padding(horizontal = 16.dp),
    ) {
      if (onTune != null) {
        GlassIconButton(variant, HedvigIcons.Settings, "Tune", onTune, size = 44.dp)
      } else {
        Spacer(Modifier.size(44.dp))
      }
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
      ) {
        HedvigText("Support", style = HedvigTheme.typography.bodySmall)
        HedvigText(
          subtitle,
          style = HedvigTheme.typography.finePrint,
          color = HedvigTheme.colorScheme.textSecondary,
          maxLines = 1,
        )
      }
      GlassIconButton(variant, HedvigIcons.Close, "Close", onClose, size = 44.dp)
    }
  }
}

@Composable
private fun BottomChrome(variant: GlassVariant, bottomInset: Dp, modifier: Modifier = Modifier) {
  Box(modifier.fillMaxWidth().heightIn(min = BottomChromeHeight + bottomInset)) {
    Box(
      Modifier
        .matchParentSize()
        .then(
          if (variant.scrollsUnderChrome) {
            Modifier.bottomScrollEdge(variant, fadeHeight = 20.dp)
          } else {
            Modifier
              .background(HedvigTheme.colorScheme.backgroundPrimary)
              .border(0.5.dp, HedvigTheme.colorScheme.borderPrimary)
          },
        ),
    )
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .padding(horizontal = 16.dp)
        .padding(top = 24.dp, bottom = 8.dp + bottomInset),
    ) {
      StatusBanner()
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(variant, HedvigIcons.Plus, "Attach", onClick = {}, size = 48.dp)
        InputCapsule(variant, Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun InputCapsule(variant: GlassVariant, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(percent = 50)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .height(48.dp)
      .glassControl(variant, shape)
      .clip(shape)
      .padding(start = 18.dp, end = 6.dp),
  ) {
    HedvigText(
      "Write here...",
      color = HedvigTheme.colorScheme.textSecondary,
      modifier = Modifier.weight(1f),
    )
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(36.dp)
        .background(HedvigTheme.colorScheme.fillPrimary, CircleShape),
    ) {
      Icon(
        HedvigIcons.ArrowUp,
        contentDescription = "Send",
        tint = HedvigTheme.colorScheme.fillNegative,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun GlassIconButton(
  variant: GlassVariant,
  icon: ImageVector,
  contentDescription: String,
  onClick: (() -> Unit)?,
  size: Dp,
) {
  val shape = RoundedCornerShape(percent = 50)
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(size)
      .glassControl(variant, shape)
      .clip(shape)
      .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
  ) {
    Icon(icon, contentDescription, tint = HedvigTheme.colorScheme.fillPrimary, modifier = Modifier.size(22.dp))
  }
}

@Composable
private fun StatusBanner() {
  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .background(HedvigTheme.colorScheme.signalBlueFill, RoundedCornerShape(12.dp))
      .padding(12.dp),
  ) {
    Icon(
      HedvigIcons.InfoFilled,
      contentDescription = null,
      tint = HedvigTheme.colorScheme.signalBlueElement,
      modifier = Modifier.size(18.dp),
    )
    HedvigText(
      "It can take up to 2 working days to get a reply. Quick answers are in our Help Center.",
      style = HedvigTheme.typography.finePrint,
      color = HedvigTheme.colorScheme.signalBlueText,
      modifier = Modifier.weight(1f),
    )
    Icon(
      HedvigIcons.Close,
      contentDescription = null,
      tint = HedvigTheme.colorScheme.signalBlueText,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun Messages(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
  val scrollState = rememberScrollState()
  LaunchedEffect(scrollState.maxValue) {
    if (scrollState.value == 0) scrollState.scrollTo(scrollState.maxValue)
  }
  Box(modifier) {
    Column(
      verticalArrangement = Arrangement.spacedBy(24.dp),
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(scrollState)
        .padding(contentPadding)
        .padding(horizontal = 16.dp),
    ) {
      AutomationMessage(
        "Thanks for reaching out! I can help with most questions about your insurance, and you don't need " +
          "to sign anything else to get started.",
        "Automated message · 09:47",
      )
      MemberMessage("Is my apartment insurance active yet?", "09:47 · Delivered")
      AutomationMessage(
        "Worth noting, though, is that your insurance doesn't have a start date yet and therefore isn't " +
          "active. If you'd like help choosing a start date and activating the insurance, I can connect you " +
          "with a colleague. Would you like me to do that?\n\nWe're here if you have any more questions!",
        "Automated message · 09:49",
      )
      AiNotice()
      MemberPhoto()
      MemberMessage("I want to talk to a person", "09:50 · Delivered")
      AutomationMessage(
        "We're connecting you with one of our specialists, who will contact you here in the chat shortly.",
        "Automated message · 09:50",
      )
      HandoffDivider()
      SpecialistMessage("Hi! I've read the conversation. Let's get your claim started.", "Specialist · 09:52")
      MemberMessage("Great, thanks! What do you need from me?", "09:53 · Delivered")
      SpecialistMessage(
        "A photo of the damage and the date it happened. You can attach the photo with the plus button below.",
        "Specialist · 09:54",
      )
    }
  }
}

@Composable
private fun AutomationMessage(text: String, meta: String) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    HedvigText(text, style = HedvigTheme.typography.bodySmall)
    Meta(meta)
  }
}

@Composable
private fun MemberMessage(text: String, meta: String) {
  Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
    HedvigText(
      text,
      style = HedvigTheme.typography.bodySmall,
      modifier = Modifier
        .widthIn(max = 280.dp)
        .background(HedvigTheme.colorScheme.surfacePrimary, ChatBubbleShape)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    )
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Meta(meta)
      Spacer(Modifier.width(4.dp))
      Icon(HedvigIcons.Checkmark, null, tint = HedvigTheme.colorScheme.fillPrimary, modifier = Modifier.size(14.dp))
    }
  }
}

/** A vivid attachment, so refraction and colour bleed have something to bend. */
@Composable
private fun MemberPhoto() {
  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Box(
      Modifier
        .size(width = 220.dp, height = 150.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(
          Brush.linearGradient(listOf(Color(0xFF1F6FEB), Color(0xFF7C3AED), Color(0xFFF97316), Color(0xFFFACC15))),
        ),
    ) {
      Box(
        Modifier
          .padding(start = 24.dp, top = 28.dp)
          .size(56.dp)
          .background(Color.White.copy(alpha = 0.85f), CircleShape),
      )
      Box(
        Modifier
          .align(Alignment.BottomEnd)
          .padding(16.dp)
          .size(width = 110.dp, height = 18.dp)
          .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp)),
      )
    }
  }
}

@Composable
private fun SpecialistMessage(text: String, meta: String) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    HedvigText(
      text,
      style = HedvigTheme.typography.bodySmall,
      modifier = Modifier
        .widthIn(max = 300.dp)
        .background(HedvigTheme.colorScheme.backgroundPrimary, ChatBubbleShape)
        .border(1.dp, HedvigTheme.colorScheme.borderPrimary, ChatBubbleShape)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    )
    Meta(meta)
  }
}

@Composable
private fun AiNotice() {
  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .background(HedvigTheme.colorScheme.backgroundPrimary.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
      .border(1.dp, HedvigTheme.colorScheme.borderPrimary, RoundedCornerShape(16.dp))
      .padding(16.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(
        HedvigIcons.InfoFilled,
        null,
        tint = HedvigTheme.colorScheme.fillSecondary,
        modifier = Modifier.size(18.dp),
      )
      Column {
        HedvigText("We use AI for faster service", style = HedvigTheme.typography.finePrint)
        HedvigText(
          "If necessary, you'll be automatically connected to our service team.",
          style = HedvigTheme.typography.finePrint,
          color = HedvigTheme.colorScheme.textSecondary,
        )
      }
    }
    HedvigText(
      "Read more",
      style = HedvigTheme.typography.finePrint,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .background(HedvigTheme.colorScheme.surfacePrimary, RoundedCornerShape(percent = 50))
        .padding(vertical = 8.dp),
    )
  }
}

@Composable
private fun HandoffDivider() {
  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f).height(1.dp).background(HedvigTheme.colorScheme.borderPrimary))
      HedvigText(
        "Conversation sent to our service team",
        style = HedvigTheme.typography.finePrint,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 12.dp),
      )
      Box(Modifier.weight(1f).height(1.dp).background(HedvigTheme.colorScheme.borderPrimary))
    }
    HedvigText(
      "We will get back to you as soon as possible. In the meantime you can close the app.",
      style = HedvigTheme.typography.finePrint,
      color = HedvigTheme.colorScheme.textSecondary,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun Meta(text: String) {
  HedvigText(text, style = HedvigTheme.typography.finePrint, color = HedvigTheme.colorScheme.textSecondary)
}
