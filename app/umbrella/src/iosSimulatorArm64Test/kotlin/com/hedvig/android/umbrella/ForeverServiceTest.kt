package com.hedvig.android.umbrella

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.hedvig.android.core.tracking.RumLogger
import com.hedvig.android.data.forever.ForeverCampaignMessage
import com.hedvig.android.data.forever.ForeverCampaignMessage.Link
import com.hedvig.android.data.forever.ios.foreverService
import com.hedvig.android.iosdata.bridge.ReadFailure
import com.hedvig.android.iosdata.bridge.ReadFailureKind
import com.hedvig.android.iosdata.bridge.iosGraphHolder
import com.hedvig.android.logger.IosLogcatLogger
import com.hedvig.android.logger.LogcatLogger
import io.ktor.http.HttpHeaders
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** The Forever campaign messages read, reached through the holder as the iOS app reaches it. */
class ForeverServiceTest {
  @BeforeTest
  fun installLoggers() {
    IosLogcatLogger.install()
    RumLogger.install(LogcatRumLogger)
  }

  @AfterTest
  fun uninstallLoggers() {
    LogcatLogger.uninstall()
    RumLogger.uninstall()
  }

  @Test
  fun `the read returns the campaign messages as the use case model`() {
    val graph = testGraph()
    graph.httpClient.answerWith(CAMPAIGN_MESSAGES_JSON)

    val delivered = iosGraphHolder { graph }.foreverService().campaignMessagesNative().await()

    assertThat(delivered.value.orEmpty()).containsExactly(
      ForeverCampaignMessage("1", "Invite a friend", Link("https://example.test", "Read more")),
      ForeverCampaignMessage("2", "No link", null),
    )
  }

  @Test
  fun `the read sends the member's token and the app's language`() {
    val graph = testGraph()
    val sentAuthenticated = graph.httpClient.answerWith(CAMPAIGN_MESSAGES_JSON)
    val sentPublic = graph.baseHttpClient.answerWith(CAMPAIGN_MESSAGES_JSON)

    iosGraphHolder { graph }.foreverService().campaignMessagesNative().await()

    val headers = sentAuthenticated.single()
    assertThat(headers[HttpHeaders.Authorization]).isEqualTo("Bearer test-access-token")
    assertThat(headers[HttpHeaders.AcceptLanguage]).isEqualTo("en-SE")
    assertThat(headers["hedvig-language"]).isEqualTo("en-SE")
    assertThat(sentPublic).isEmpty()
  }

  @Test
  fun `a failed read reaches Swift as a ReadFailure in the error`() {
    val graph = testGraph()
    graph.httpClient.answerWith(null)

    val delivered = iosGraphHolder { graph }.foreverService().campaignMessagesNative().await()

    assertThat(delivered.value).isNull()
    val failure = delivered.error?.userInfo?.get("KotlinException") as? ReadFailure
    assertThat(failure?.kind).isEqualTo(ReadFailureKind.OTHER)
  }
}

private val CAMPAIGN_MESSAGES_JSON = """
  {"data": {"currentMember": {"__typename": "Member", "id": "member-1", "campaignMessages": [
    {"__typename": "MemberCampaignMessage", "id": "1", "message": "Invite a friend",
     "linkInfo": {"__typename": "LinkInfo", "url": "https://example.test", "buttonText": "Read more"}},
    {"__typename": "MemberCampaignMessage", "id": "2", "message": "No link", "linkInfo": null}
  ]}}}
""".trimIndent()
