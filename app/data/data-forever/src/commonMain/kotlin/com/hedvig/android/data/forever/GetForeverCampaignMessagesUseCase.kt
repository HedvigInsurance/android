@file:OptIn(ExperimentalObjCRefinement::class)

package com.hedvig.android.data.forever

import arrow.core.Either
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import com.hedvig.android.apollo.ErrorMessage
import com.hedvig.android.apollo.safeExecute
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import dev.zacsweers.metro.Inject
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import octopus.ForeverCampaignMessagesQuery

/**
 * The promotional messages shown on the Forever screen. Fetched apart from the referral data, as they come from
 * another backend service and the screen must work without them.
 */
@HiddenFromObjC
interface GetForeverCampaignMessagesUseCase {
  suspend fun invoke(): Either<ErrorMessage, List<ForeverCampaignMessage>>
}

@HiddenFromObjC
data class ForeverCampaignMessage(
  val id: String,
  val message: String,
  val link: Link?,
) {
  data class Link(val url: String, val buttonText: String)
}

@Inject
internal class GetForeverCampaignMessagesUseCaseImpl(
  private val apolloClient: ApolloClient,
) : GetForeverCampaignMessagesUseCase {
  override suspend fun invoke(): Either<ErrorMessage, List<ForeverCampaignMessage>> = apolloClient
    .query(ForeverCampaignMessagesQuery())
    .fetchPolicy(FetchPolicy.NetworkOnly)
    .safeExecute(::ErrorMessage)
    .map { data ->
      data.currentMember.campaignMessages.map { campaignMessage ->
        ForeverCampaignMessage(
          id = campaignMessage.id,
          message = campaignMessage.message,
          link = campaignMessage.linkInfo?.let { linkInfo ->
            if (linkInfo.url.isBlank() || linkInfo.buttonText.isBlank()) {
              logcat(LogPriority.WARN) {
                "Forever campaign message ${campaignMessage.id} has a link with a blank url or button text"
              }
              null
            } else {
              ForeverCampaignMessage.Link(url = linkInfo.url, buttonText = linkInfo.buttonText)
            }
          },
        )
      }
    }
}
