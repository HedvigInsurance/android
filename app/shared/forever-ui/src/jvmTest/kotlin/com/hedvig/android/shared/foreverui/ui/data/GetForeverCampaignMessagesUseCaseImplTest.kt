package com.hedvig.android.shared.foreverui.ui.data

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.annotations.ApolloExperimental
import com.apollographql.apollo.api.Error
import com.apollographql.apollo.testing.enqueueTestNetworkError
import com.apollographql.apollo.testing.enqueueTestResponse
import com.hedvig.android.apollo.octopus.test.OctopusFakeResolver
import com.hedvig.android.apollo.test.TestApolloClientRule
import com.hedvig.android.core.common.test.isLeft
import com.hedvig.android.core.common.test.isRight
import com.hedvig.android.logger.TestLogcatLoggingRule
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage.Link
import kotlinx.coroutines.test.runTest
import octopus.ForeverCampaignMessagesQuery
import octopus.builder.Data
import octopus.builder.buildLinkInfo
import octopus.builder.buildMember
import octopus.builder.buildMemberCampaignMessage
import org.junit.Rule
import org.junit.Test

@OptIn(ApolloExperimental::class)
class GetForeverCampaignMessagesUseCaseImplTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  @get:Rule
  val testApolloClientRule = TestApolloClientRule()
  private val apolloClient: ApolloClient
    get() = testApolloClientRule.apolloClient

  private val query = ForeverCampaignMessagesQuery()

  @Test
  fun `campaign messages are mapped in order, with and without a link`() = runTest {
    apolloClient.enqueueTestResponse(
      query,
      ForeverCampaignMessagesQuery.Data(OctopusFakeResolver) {
        currentMember = buildMember {
          campaignMessages = listOf(
            buildMemberCampaignMessage {
              id = "1"
              message = "Invite a friend this month"
              linkInfo = buildLinkInfo {
                url = "https://www.hedvig.com/se/forever"
                buttonText = "Read more"
              }
            },
            buildMemberCampaignMessage {
              id = "2"
              message = "No link here"
              linkInfo = null
            },
          )
        }
      },
    )

    val result = GetForeverCampaignMessagesUseCaseImpl(apolloClient).invoke()

    assertThat(result).isRight().containsExactly(
      ForeverCampaignMessage("1", "Invite a friend this month", Link("https://www.hedvig.com/se/forever", "Read more")),
      ForeverCampaignMessage("2", "No link here", null),
    )
  }

  @Test
  fun `a link without a url or button text is dropped and the message kept`() = runTest {
    apolloClient.enqueueTestResponse(
      query,
      ForeverCampaignMessagesQuery.Data(OctopusFakeResolver) {
        currentMember = buildMember {
          campaignMessages = listOf(
            buildMemberCampaignMessage {
              id = "1"
              message = "Blank url"
              linkInfo = buildLinkInfo {
                url = ""
                buttonText = "Read more"
              }
            },
            buildMemberCampaignMessage {
              id = "2"
              message = "Blank button"
              linkInfo = buildLinkInfo {
                url = "https://www.hedvig.com"
                buttonText = " "
              }
            },
          )
        }
      },
    )

    val result = GetForeverCampaignMessagesUseCaseImpl(apolloClient).invoke()

    assertThat(result).isRight().containsExactly(
      ForeverCampaignMessage("1", "Blank url", null),
      ForeverCampaignMessage("2", "Blank button", null),
    )
  }

  @Test
  fun `no campaign messages is an empty list`() = runTest {
    apolloClient.enqueueTestResponse(
      query,
      ForeverCampaignMessagesQuery.Data(OctopusFakeResolver) {
        currentMember = buildMember { campaignMessages = emptyList() }
      },
    )

    assertThat(GetForeverCampaignMessagesUseCaseImpl(apolloClient).invoke()).isRight().isEmpty()
  }

  @Test
  fun `a network error is a failure`() = runTest {
    apolloClient.enqueueTestNetworkError()

    assertThat(GetForeverCampaignMessagesUseCaseImpl(apolloClient).invoke()).isLeft()
  }

  @Test
  fun `a backend that does not know the field is a failure`() = runTest {
    apolloClient.enqueueTestResponse(
      query,
      data = null,
      errors = listOf(Error.Builder("Cannot query field \"campaignMessages\" on type \"Member\".").build()),
    )

    assertThat(GetForeverCampaignMessagesUseCaseImpl(apolloClient).invoke()).isLeft()
  }
}
