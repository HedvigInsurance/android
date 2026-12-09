package com.hedvig.android.app.urihandler

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.hedvig.android.app.navigation.BackstackController
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyKey
import com.hedvig.android.feature.home.home.navigation.HomeKey
import com.hedvig.android.logger.TestLogcatLoggingRule
import com.hedvig.android.navigation.compose.HedvigDeepLinkMatcher
import com.hedvig.android.navigation.compose.uriDeepLinkMatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The backend sends Trustly the bare deep-link host (`https://link.hedvig.com`) as `ReturnToAppURL`, so that is the
 * link BankID opens once the member has signed.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
internal class TrustlyReturnDeepLinkTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val returnToAppUrl = "https://link.hedvig.com"

  // The Home pattern as HomeDeepLinkMatcherProvider registers it: the bare deep-link host.
  private val matcher = HedvigDeepLinkMatcher(uriDeepLinkMatchers(listOf(returnToAppUrl), HomeKey.serializer()))

  @Test
  fun `the return url matches the Home deep link`() {
    assertThat(matcher.match(returnToAppUrl)).isEqualTo(HomeKey)
  }

  @Ignore("Fails today: the return link replaces the stack with Home. Needs a dedicated return path.")
  @Test
  fun `returning from BankID keeps the Trustly checkout on top`() = runTest {
    val controller = BackstackController(
      mutableStateListOf(HomeKey, TrustlyKey()),
      mutableStateMapOf(),
      mutableStateOf(null),
      mutableStateOf(null),
    )
    val handler = ExternalDeepLinkHandler(
      matcher = matcher,
      backstackController = controller,
      readySignal = MutableStateFlow(true),
      deepLinkHosts = listOf("link.hedvig.com"),
    )

    handler.handle(returnToAppUrl) { false }

    assertThat(controller.entries.toList()).containsExactly(HomeKey, TrustlyKey())
  }
}
