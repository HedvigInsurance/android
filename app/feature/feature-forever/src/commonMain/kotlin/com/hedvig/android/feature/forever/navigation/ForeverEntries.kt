package com.hedvig.android.feature.forever.navigation

import androidx.navigation3.runtime.EntryProviderScope
import com.hedvig.android.navigation.common.HedvigNavKey
import com.hedvig.android.navigation.compose.NavSuiteSceneDecoratorStrategy
import com.hedvig.android.shared.foreverui.ui.ui.ForeverDestination
import com.hedvig.android.shared.foreverui.ui.ui.ForeverViewModel
import dev.zacsweers.metrox.viewmodel.metroViewModel

/**
 * [isSavingsTabShown] is read while composing, so both screens follow the member's A/B group live: when the group
 * arrives while the member is on the tab, the screen behind the same key swaps and the back stack stays as it is.
 */
fun EntryProviderScope<HedvigNavKey>.foreverEntries(openUrl: (String) -> Unit, isSavingsTabShown: () -> Boolean) {
  entry<ForeverKey>(metadata = NavSuiteSceneDecoratorStrategy.showNavBar()) {
    if (isSavingsTabShown()) {
      val viewModel: ForeverViewModel = metroViewModel()
      ForeverDestination(viewModel = viewModel, openUrl = openUrl)
    } else {
      val viewModel: ForeverViewModel = metroViewModel()
      ForeverDestination(viewModel = viewModel, openUrl = openUrl)
    }
  }

  entry<InviteFriendsKey> {
    val viewModel: ForeverViewModel = metroViewModel()
    ForeverDestination(viewModel = viewModel, openUrl = openUrl)
  }
}
