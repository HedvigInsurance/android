package com.hedvig.android.shared.foreverui.ui.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage.Link
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class ForeverCampaignMessageCardsTest {
  @Test
  fun `clicking a campaign card's button opens its url`() = runComposeUiTest {
    val opened = mutableListOf<String>()
    setContent {
      HedvigTheme(darkTheme = false) {
        ForeverCampaignMessageCards(
          messages = listOf(
            ForeverCampaignMessage("1", "Invite a friend", Link("https://www.hedvig.com/se/forever", "Read more")),
          ),
          openUrl = { opened += it },
        )
      }
    }

    onNodeWithText("Read more").performClick()

    assertThat(opened).containsExactly("https://www.hedvig.com/se/forever")
  }

  @Test
  fun `a campaign message without a link has no button`() = runComposeUiTest {
    setContent {
      HedvigTheme(darkTheme = false) {
        ForeverCampaignMessageCards(
          messages = listOf(ForeverCampaignMessage("1", "Invite a friend", null)),
          openUrl = {},
        )
      }
    }

    onNodeWithText("Invite a friend").assertExists()
    onAllNodes(hasClickAction()).assertCountEquals(0)
  }

  @Test
  fun `several campaign messages are all shown`() = runComposeUiTest {
    setContent {
      HedvigTheme(darkTheme = false) {
        ForeverCampaignMessageCards(
          messages = listOf(
            ForeverCampaignMessage("1", "First", Link("https://a", "Open A")),
            ForeverCampaignMessage("2", "Second", null),
          ),
          openUrl = {},
        )
      }
    }

    onNodeWithText("First").assertExists()
    onNodeWithText("Second").assertExists()
    assertThat(
      onNodeWithText("First").getBoundsInRoot().top < onNodeWithText("Second").getBoundsInRoot().top,
    ).isEqualTo(true)
  }

  @Test
  fun `no campaign messages take no space`() = runComposeUiTest {
    setContent {
      HedvigTheme(darkTheme = false) {
        Column(Modifier.testTag("container")) {
          ForeverCampaignMessageCards(messages = emptyList(), openUrl = {})
        }
      }
    }

    val bounds = onNodeWithTag("container").getBoundsInRoot()
    assertThat(bounds.bottom - bounds.top).isEqualTo(0.dp)
  }
}
