package com.hedvig.android.feature.change.mileage.data

import arrow.core.Either
import arrow.core.raise.either
import com.apollographql.apollo.ApolloClient
import com.hedvig.android.apollo.safeExecute
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.core.uidata.ItemCost
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import com.hedvig.android.ui.tiersandaddons.CostBreakdownEntry
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import octopus.feature.changemileage.ChangeMileageCreateIntentMutation
import octopus.feature.changemileage.ChangeMileageCreateIntentMutation.Data.ChangeMileageIntentChangeMileageCreateIntent
import octopus.feature.changemileage.ChangeMileageCreateIntentMutation.Data.OtherChangeMileageCreateIntent
import octopus.feature.changemileage.ChangeMileageCreateIntentMutation.Data.UserErrorChangeMileageCreateIntent

internal interface CreateMileageIntentUseCase {
  suspend fun invoke(contractId: String): Either<CreateMileageIntentError, ChangeMileageIntent>
}

@ContributesBinding(AppScope::class)
@Inject
internal class CreateMileageIntentUseCaseImpl(
  private val apolloClient: ApolloClient,
) : CreateMileageIntentUseCase {
  override suspend fun invoke(contractId: String): Either<CreateMileageIntentError, ChangeMileageIntent> = either {
    val output = apolloClient
      .mutation(ChangeMileageCreateIntentMutation(contractId))
      .safeExecute()
      .onLeft { logcat(LogPriority.WARN, it) { "Failed to create change mileage intent for $contractId" } }
      .mapLeft { CreateMileageIntentError.General }
      .bind()
      .changeMileageCreateIntent
    when (output) {
      is UserErrorChangeMileageCreateIntent -> {
        raise(CreateMileageIntentError.UserError(output.message))
      }

      is ChangeMileageIntentChangeMileageCreateIntent -> {
        ChangeMileageIntent(
          activationDate = output.activationDate,
          currentTotalCost = ItemCost.fromItemCostFragment(output.currentTotalCost),
          quotes = output.quotes.map { quote ->
            MileageQuote(
              id = quote.id,
              displayName = quote.displayName,
              isCurrent = quote.isCurrent,
              totalCost = ItemCost.fromItemCostFragment(quote.totalCost),
              costBreakdown = quote.costBreakdown.map { CostBreakdownEntry(it.displayName, it.displayValue) },
              displayItems = quote.displayItems.map {
                MileageDisplayItem(it.displayTitle, it.displayValue, it.previousDisplayValue)
              },
            )
          },
        )
      }

      is OtherChangeMileageCreateIntent -> {
        logcat(LogPriority.ERROR) { "Unknown changeMileageCreateIntent output: ${output.__typename}" }
        raise(CreateMileageIntentError.General)
      }
    }
  }
}
