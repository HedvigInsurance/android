@file:OptIn(ExperimentalObjCRefinement::class)

package com.hedvig.android.data.forever.ios

import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.data.forever.ForeverCampaignMessage
import com.hedvig.android.data.forever.GetForeverCampaignMessagesUseCaseImpl
import com.hedvig.android.iosdata.bridge.IosGraphHolder
import com.hedvig.android.iosdata.bridge.component
import com.hedvig.android.iosdata.bridge.iosReadOrThrow
import com.rickclephas.kmp.nativecoroutines.NativeCoroutines
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Inject
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC

/**
 * The Forever screen's reads for the iOS app. The iOS app picks a demo client of its own in demo mode, so this always
 * reads from the network.
 */
@Inject
class ForeverService internal constructor(
  private val getForeverCampaignMessages: GetForeverCampaignMessagesUseCaseImpl,
) {
  /** The member's campaign messages for the Forever screen, in the order the backend sends them. */
  @NativeCoroutines
  suspend fun campaignMessages(): List<ForeverCampaignMessageItem> = iosReadOrThrow {
    getForeverCampaignMessages.invoke().bind().map { it.toItem() }
  }
}

class ForeverCampaignMessageItem(
  val id: String,
  val message: String,
  val link: ForeverCampaignMessageLinkItem?,
)

class ForeverCampaignMessageLinkItem(
  val url: String,
  val buttonText: String,
)

private fun ForeverCampaignMessage.toItem() = ForeverCampaignMessageItem(
  id = id,
  message = message,
  link = link?.let { ForeverCampaignMessageLinkItem(url = it.url, buttonText = it.buttonText) },
)

@HiddenFromObjC
@ContributesTo(AppScope::class)
interface ForeverServiceComponent {
  val foreverService: ForeverService
}

fun IosGraphHolder.foreverService(): ForeverService = component<ForeverServiceComponent>().foreverService
