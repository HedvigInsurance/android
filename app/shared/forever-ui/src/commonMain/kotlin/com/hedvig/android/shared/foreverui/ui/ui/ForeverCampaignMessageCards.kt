package com.hedvig.android.shared.foreverui.ui.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hedvig.android.design.system.hedvig.HedvigNotificationCard
import com.hedvig.android.design.system.hedvig.NotificationDefaults.InfoCardStyle
import com.hedvig.android.design.system.hedvig.NotificationDefaults.NotificationPriority
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage
import hedvig.resources.Res
import hedvig.resources.TALKBACK_OPEN_EXTERNAL_LINK
import org.jetbrains.compose.resources.stringResource

/**
 * One campaign card per message, stacked, growing in when the messages arrive after the rest of the screen. With no
 * messages it takes no space at all.
 */
@Composable
internal fun ForeverCampaignMessageCards(
  messages: List<ForeverCampaignMessage>,
  openUrl: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var lastShownMessages by remember { mutableStateOf(messages) }
  LaunchedEffect(messages) {
    if (messages.isNotEmpty()) lastShownMessages = messages
  }
  AnimatedVisibility(
    visible = messages.isNotEmpty(),
    enter = fadeIn() + expandVertically(),
    exit = fadeOut() + shrinkVertically(),
    modifier = modifier,
  ) {
    val linkClickLabel = stringResource(Res.string.TALKBACK_OPEN_EXTERNAL_LINK)
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      for (message in messages.ifEmpty { lastShownMessages }) {
        key(message.id) {
          HedvigNotificationCard(
            message = message.message,
            priority = NotificationPriority.Campaign,
            withIcon = true,
            modifier = Modifier.fillMaxWidth(),
            style = message.link?.let { link ->
              InfoCardStyle.Button(
                buttonText = link.buttonText,
                onButtonClick = { openUrl(link.url) },
                onButtonClickLabel = linkClickLabel,
              )
            } ?: InfoCardStyle.Default,
          )
        }
      }
    }
  }
}
