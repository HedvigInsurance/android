package com.hedvig.android.feature.connect.payment

import androidx.navigation3.runtime.EntryProviderScope
import com.hedvig.android.feature.connect.payment.trustly.TrustlyViewModel
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyDestination
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyKey
import com.hedvig.android.navigation.common.HedvigNavKey
import com.hedvig.android.navigation.compose.Backstack
import dev.zacsweers.metrox.viewmodel.metroViewModel

fun EntryProviderScope<HedvigNavKey>.connectPaymentEntries(backstack: Backstack, changePaymentMethod: () -> Unit) {
  entry<TrustlyKey> { key ->
    val viewModel: TrustlyViewModel = metroViewModel()
    TrustlyDestination(
      viewModel = viewModel,
      showSuccessScreen = key.showSuccessScreen,
      navigateUp = backstack::navigateUp,
      finishTrustlyFlow = backstack::popBackstack,
      changePaymentMethod = changePaymentMethod,
      backstackKeys = { backstack.entries.toList() },
    )
  }
}
