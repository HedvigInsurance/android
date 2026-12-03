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
  suspend fun campaignMessages(): List<ForeverCampaignMessage> = iosReadOrThrow {
    getForeverCampaignMessages.invoke().bind()
  }
}

@HiddenFromObjC
@ContributesTo(AppScope::class)
interface ForeverServiceComponent {
  val foreverService: ForeverService
}

fun IosGraphHolder.foreverService(): ForeverService = component<ForeverServiceComponent>().foreverService
