package com.hedvig.android.feature.forever.savings.data

import arrow.core.Either
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import com.hedvig.android.apollo.ErrorMessage
import com.hedvig.android.apollo.safeExecute
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.crosssells.CrossSellSheetData
import com.hedvig.android.crosssells.RecommendedCrossSell
import com.hedvig.android.data.contract.CrossSell
import com.hedvig.android.data.contract.ImageAsset
import com.hedvig.android.experiments.ExperimentProvider
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import octopus.SavingsCrossSellsQuery
import octopus.fragment.SavingsCrossSellFragment
import octopus.type.CrossSellExperimentInput
import octopus.type.CrossSellInput
import octopus.type.UserFlow

/** The insurances the bundle card's button offers, in the same sheet Home uses. */
internal interface GetSavingsCrossSellsUseCase {
  suspend fun invoke(): Either<ErrorMessage, CrossSellSheetData>
}

@Inject
@ContributesBinding(AppScope::class)
internal class GetSavingsCrossSellsUseCaseImpl(
  private val apolloClient: ApolloClient,
  private val experimentProvider: ExperimentProvider,
) : GetSavingsCrossSellsUseCase {
  override suspend fun invoke(): Either<ErrorMessage, CrossSellSheetData> {
    val input = CrossSellInput(
      // TODO: send UserFlow.SAVINGS once storefront serves it and the schema is downloaded again
      userFlow = UserFlow.HOME_X_SELL,
      flowSource = Optional.absent(),
      experiments = experimentProvider.activeExperiments().map {
        CrossSellExperimentInput(name = it.name, variant = it.variant)
      },
    )
    return apolloClient
      .query(SavingsCrossSellsQuery(input))
      .fetchPolicy(FetchPolicy.NetworkOnly)
      .safeExecute(::ErrorMessage)
      .map { data ->
        val crossSells = data.currentMember.crossSellV2
        CrossSellSheetData(
          recommendedCrossSell = crossSells.recommendedCrossSell?.let {
            RecommendedCrossSell(
              crossSell = it.crossSell.toCrossSell(),
              bannerText = it.bannerText,
              buttonText = it.buttonText,
              discountText = it.discountText,
              buttonDescription = it.buttonDescription,
              backgroundPillowImages = it.backgroundPillowImages?.let { images ->
                images.leftImage.src to images.rightImage.src
              },
              bundleProgress = null,
            )
          },
          otherCrossSells = crossSells.otherCrossSells.map { it.toCrossSell() },
          recommendedAddon = null,
        )
      }
  }
}

private fun SavingsCrossSellFragment.toCrossSell(): CrossSell = CrossSell(
  id = id,
  title = title,
  subtitle = description,
  storeUrl = storeUrl,
  pillowImageSmall = ImageAsset(
    id = pillowImageSmall.id,
    src = pillowImageSmall.src,
    description = pillowImageSmall.alt,
  ),
  pillowImageLarge = ImageAsset(
    id = pillowImageLarge.id,
    src = pillowImageLarge.src,
    description = pillowImageLarge.alt,
  ),
  buttonText = buttonTitle,
)
