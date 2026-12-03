package com.hedvig.android.feature.cross.sell.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withStateAtLeast
import coil3.ImageLoader
import com.hedvig.android.compose.ui.dropUnlessResumed
import com.hedvig.android.crosssells.CrossSellSheetData
import com.hedvig.android.data.contract.CrossSell
import com.hedvig.android.design.system.hedvig.rememberHedvigBottomSheetState
import com.hedvig.android.feature.cross.sell.sheet.CrossSellSheetState.Content
import com.hedvig.android.feature.cross.sell.sheet.CrossSellSheetState.DontShow
import com.hedvig.android.feature.cross.sell.sheet.CrossSellSheetState.Error
import com.hedvig.android.feature.cross.sell.sheet.CrossSellSheetState.Loading
import com.hedvig.android.logger.logcat
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun CrossSellSheet(
  isInScreenEligibleForCrossSells: Boolean,
  onCrossSellClick: (String) -> Boolean,
  onRecommendedAddonClick: (deepLink: String) -> Unit,
  onAddonClick: (eligibleInsuranceIds: List<String>) -> Unit,
  imageLoader: ImageLoader,
) {
  val viewModel: CrossSellSheetViewModel = metroViewModel()
  if (isInScreenEligibleForCrossSells) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sheetState = rememberHedvigBottomSheetState<CrossSellSheetData>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(uiState, lifecycle) {
      @Suppress("NAME_SHADOWING")
      when (val uiState = uiState) {
        is Content -> {
          lifecycle.withStateAtLeast(Lifecycle.State.RESUMED) {
            logcat { "CrossSellSheet showing after a succesful flow" }
            sheetState.show(uiState.crossSellSheetData)
          }
        }

        DontShow,
        is Error,
        Loading,
        -> {
        }
      }
    }
    @Suppress("NAME_SHADOWING")
    when (uiState) {
      Loading,
      DontShow,
      is Error,
      -> {
      }

      is Content -> {
        LaunchedEffect(sheetState, viewModel) {
          snapshotFlow { sheetState.isVisible }
            .distinctUntilChanged()
            .collect { isVisible ->
              if (isVisible) {
                viewModel.emit(CrossSellSheetEvent.CrossSellSheetShown)
              }
            }
        }
      }
    }
    com.hedvig.android.crosssells.CrossSellBottomSheet(
      state = sheetState,
      onCrossSellShown = { offerId, offerUrl ->
        viewModel.emit(CrossSellSheetEvent.CrossSellShown(offerId, offerUrl))
      },
      onCrossSellClick = dropUnlessResumed { crossSell: CrossSell ->
        if (onCrossSellClick(crossSell.storeUrl)) {
          viewModel.emit(CrossSellSheetEvent.CrossSellClicked(crossSell.id, crossSell.storeUrl))
        }
      },
      onRecommendedAddonClick = onRecommendedAddonClick,
      onAddonClick = onAddonClick,
      imageLoader = imageLoader,
    )
  }
}
