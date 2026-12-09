package com.hedvig.android.shared.foreverui.ui.data

import arrow.core.Either
import arrow.core.right
import com.hedvig.android.core.common.ErrorMessage
import dev.zacsweers.metro.Inject

@Inject
internal class GetForeverCampaignMessagesUseCaseDemo : GetForeverCampaignMessagesUseCase {
  override suspend fun invoke(): Either<ErrorMessage, List<ForeverCampaignMessage>> =
    emptyList<ForeverCampaignMessage>().right()
}
