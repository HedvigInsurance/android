package com.hedvig.android.feature.forever.navigation

import androidx.navigation3.runtime.EntryProviderScope
import coil3.ImageLoader
import com.hedvig.android.feature.forever.savings.ui.SavingsDestination
import com.hedvig.android.feature.forever.savings.ui.SavingsViewModel
import com.hedvig.android.navigation.common.HedvigNavKey
import com.hedvig.android.navigation.compose.Backstack
import com.hedvig.android.navigation.compose.NavSuiteSceneDecoratorStrategy
import com.hedvig.android.navigation.compose.add
import com.hedvig.android.shared.foreverui.ui.ui.ForeverDestination
import com.hedvig.android.shared.foreverui.ui.ui.ForeverViewModel
import dev.zacsweers.metrox.viewmodel.metroViewModel

/**
 * [isSavingsTabShown] is read while composing, so both screens follow the member's A/B group live: when the group
 * arrives while the member is on the tab, the screen behind the same key swaps and the back stack stays as it is.
 */
fun EntryProviderScope<HedvigNavKey>.foreverEntries(
  backstack: Backstack,
  imageLoader: ImageLoader,
  openUrl: (String) -> Unit,
  openCrossSellUrl: (String) -> Boolean,
  isSavingsTabShown: () -> Boolean,
) {
  entry<ForeverKey>(metadata = NavSuiteSceneDecoratorStrategy.showNavBar()) {
    if (isSavingsTabShown()) {
      val viewModel: SavingsViewModel = metroViewModel()
      SavingsDestination(
        viewModel = viewModel,
        imageLoader = imageLoader,
        openUrl = openUrl,
        openCrossSellUrl = openCrossSellUrl,
        navigateToForeverPage = { backstack.add(InviteFriendsKey) },
      )
    } else {
      val viewModel: ForeverViewModel = metroViewModel()
      ForeverDestination(viewModel = viewModel, openUrl = openUrl)
    }
  }

  entry<InviteFriendsKey> {
    val viewModel: ForeverViewModel = metroViewModel()
    val navigateUp: () -> Unit = { backstack.navigateUp() }
    ForeverDestination(
      viewModel = viewModel,
      openUrl = openUrl,
      navigateUp = navigateUp.takeIf { isSavingsTabShown() },
    )
  }
}
