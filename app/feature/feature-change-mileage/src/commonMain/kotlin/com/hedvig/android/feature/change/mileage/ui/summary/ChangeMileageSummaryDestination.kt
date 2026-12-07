package com.hedvig.android.feature.change.mileage.ui.summary

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import com.hedvig.android.core.uidata.ItemCost
import com.hedvig.android.core.uidata.ItemCostDiscount
import com.hedvig.android.core.uidata.UiCurrencyCode
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.data.contract.ContractGroup
import com.hedvig.android.design.system.hedvig.ButtonDefaults.ButtonSize.Large
import com.hedvig.android.design.system.hedvig.DialogDefaults.DialogStyle.Buttons
import com.hedvig.android.design.system.hedvig.HedvigAlertDialog
import com.hedvig.android.design.system.hedvig.HedvigButton
import com.hedvig.android.design.system.hedvig.HedvigDialog
import com.hedvig.android.design.system.hedvig.HedvigFullScreenCenterAlignedLinearProgress
import com.hedvig.android.design.system.hedvig.HedvigMultiScreenPreview
import com.hedvig.android.design.system.hedvig.HedvigScaffold
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTextButton
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.Icon
import com.hedvig.android.design.system.hedvig.IconButton
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.icon.Close
import com.hedvig.android.design.system.hedvig.icon.HedvigIcons
import com.hedvig.android.design.system.hedvig.rememberHedvigDateTimeFormatter
import com.hedvig.android.feature.change.mileage.data.MileageQuote
import com.hedvig.android.feature.change.mileage.navigation.ChangeMileageSummaryParameters
import com.hedvig.android.feature.change.mileage.ui.start.previewQuotes
import com.hedvig.android.ui.tiersandaddons.CostBreakdownEntry
import com.hedvig.android.ui.tiersandaddons.QuoteCard
import com.hedvig.android.ui.tiersandaddons.QuoteDisplayItem
import hedvig.resources.CONFIRM_CHANGES_SUBTITLE
import hedvig.resources.CONTRACT_ADD_COINSURED_STARTS_FROM
import hedvig.resources.GENERAL_ARE_YOU_SURE
import hedvig.resources.GENERAL_CONFIRM
import hedvig.resources.GENERAL_NO
import hedvig.resources.GENERAL_PROGRESS_WILL_BE_LOST_ALERT
import hedvig.resources.GENERAL_YES
import hedvig.resources.Res
import hedvig.resources.SUMMARY_TOTAL_PRICE_SUBTITLE
import hedvig.resources.TIER_FLOW_COMMIT_PROCESSING_LOADING_TITLE
import hedvig.resources.TIER_FLOW_SUMMARY_CONFIRM_BUTTON
import hedvig.resources.TIER_FLOW_SUMMARY_TITLE
import hedvig.resources.general_cancel_button
import hedvig.resources.general_close_button
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChangeMileageSummaryDestination(
  viewModel: ChangeMileageSummaryViewModel,
  navigateUp: () -> Unit,
  onExitFlow: () -> Unit,
) {
  val uiState: ChangeMileageSummaryUiState by viewModel.uiState.collectAsStateWithLifecycle()
  ChangeMileageSummaryScreen(
    uiState = uiState,
    navigateUp = navigateUp,
    onConfirm = { viewModel.emit(ChangeMileageSummaryEvent.Submit) },
    onExitFlow = onExitFlow,
  )
}

@Composable
private fun ChangeMileageSummaryScreen(
  uiState: ChangeMileageSummaryUiState,
  navigateUp: () -> Unit,
  onConfirm: () -> Unit,
  onExitFlow: () -> Unit,
) {
  if (uiState.isSubmitting) {
    HedvigFullScreenCenterAlignedLinearProgress(
      title = stringResource(Res.string.TIER_FLOW_COMMIT_PROCESSING_LOADING_TITLE),
    )
    return
  }
  var showExitDialog by rememberSaveable { mutableStateOf(false) }
  val dateFormatter = rememberHedvigDateTimeFormatter()
  if (showExitDialog) {
    HedvigDialog(
      onDismissRequest = { showExitDialog = false },
      style = Buttons(
        onDismissRequest = { showExitDialog = false },
        dismissButtonText = stringResource(Res.string.GENERAL_NO),
        onConfirmButtonClick = dropUnlessResumed {
          showExitDialog = false
          onExitFlow()
        },
        confirmButtonText = stringResource(Res.string.GENERAL_YES),
      ),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HedvigText(
          text = stringResource(Res.string.GENERAL_ARE_YOU_SURE),
          textAlign = TextAlign.Center,
        )
        HedvigText(
          text = stringResource(Res.string.GENERAL_PROGRESS_WILL_BE_LOST_ALERT),
          textAlign = TextAlign.Center,
          color = HedvigTheme.colorScheme.textSecondary,
        )
      }
    }
  }
  var showConfirmationDialog by rememberSaveable { mutableStateOf(false) }
  if (showConfirmationDialog) {
    HedvigAlertDialog(
      title = stringResource(Res.string.TIER_FLOW_SUMMARY_CONFIRM_BUTTON),
      text = stringResource(
        Res.string.CONFIRM_CHANGES_SUBTITLE,
        dateFormatter.format(uiState.params.activationDate),
      ),
      onDismissRequest = { showConfirmationDialog = false },
      onConfirmClick = {
        showConfirmationDialog = false
        onConfirm()
      },
      confirmButtonLabel = stringResource(Res.string.GENERAL_CONFIRM),
      dismissButtonLabel = stringResource(Res.string.general_cancel_button),
    )
  }
  HedvigScaffold(
    navigateUp = navigateUp,
    topAppBarText = stringResource(Res.string.TIER_FLOW_SUMMARY_TITLE),
    topAppBarActions = {
      IconButton(onClick = { showExitDialog = true }) {
        Icon(
          imageVector = HedvigIcons.Close,
          contentDescription = stringResource(Res.string.general_close_button),
          modifier = Modifier.size(24.dp),
        )
      }
    },
  ) {
    SummaryCard(
      params = uiState.params,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    )
    Spacer(Modifier.weight(1f))
    Spacer(Modifier.height(16.dp))
    HedvigText(
      text = stringResource(
        Res.string.SUMMARY_TOTAL_PRICE_SUBTITLE,
        dateFormatter.format(uiState.params.activationDate),
      ),
      style = HedvigTheme.typography.label,
      color = HedvigTheme.colorScheme.textSecondary,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    )
    Spacer(Modifier.height(16.dp))
    HedvigButton(
      text = stringResource(Res.string.TIER_FLOW_SUMMARY_CONFIRM_BUTTON),
      buttonSize = Large,
      enabled = true,
      onClick = { showConfirmationDialog = true },
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    )
    Spacer(Modifier.height(8.dp))
    HedvigTextButton(
      text = stringResource(Res.string.general_cancel_button),
      buttonSize = Large,
      onClick = { showExitDialog = true },
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    )
    Spacer(Modifier.height(16.dp))
  }
}

@Composable
private fun SummaryCard(params: ChangeMileageSummaryParameters, modifier: Modifier = Modifier) {
  val totalCost = params.quote.totalCost
  QuoteCard(
    displayName = params.contractDisplayName,
    contractGroup = params.contractGroup,
    insurableLimits = emptyList(),
    documents = emptyList(),
    subtitle = stringResource(
      Res.string.CONTRACT_ADD_COINSURED_STARTS_FROM,
      rememberHedvigDateTimeFormatter().format(params.activationDate),
    ),
    premium = totalCost.monthlyNet,
    previousPremium = totalCost.monthlyGross.takeIf { it != totalCost.monthlyNet },
    costBreakdown = params.quote.costBreakdown,
    displayItems = params.quote.displayItems.map {
      QuoteDisplayItem(it.title, it.value, subtitle = null, previousValue = it.previousValue)
    },
    modifier = modifier,
  )
}

@HedvigMultiScreenPreview
@Composable
private fun PreviewChangeMileageSummaryScreen() {
  PreviewSummary(previewQuotes[0])
}

@HedvigMultiScreenPreview
@Composable
private fun PreviewChangeMileageSummaryScreenWithDiscount() {
  PreviewSummary(
    previewQuotes[0].copy(
      totalCost = ItemCost(
        monthlyNet = UiMoney(297.0, UiCurrencyCode.SEK),
        monthlyGross = UiMoney(371.0, UiCurrencyCode.SEK),
        discounts = listOf(
          ItemCostDiscount(
            campaignCode = "BUNDLE",
            displayName = "Bundle discount 20%",
            displayValue = "-74 kr/mo",
            explanation = "",
          ),
        ),
      ),
      costBreakdown = listOf(
        CostBreakdownEntry("Bilförsäkring Helförsäkring", "371 kr/mån"),
        CostBreakdownEntry("Bundle discount 20%", "-74 kr/mån"),
      ),
    ),
  )
}

@Composable
private fun PreviewSummary(quote: MileageQuote) {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      ChangeMileageSummaryScreen(
        uiState = ChangeMileageSummaryUiState(
          params = ChangeMileageSummaryParameters(
            contractId = "contractId",
            contractDisplayName = "Bilförsäkring Helförsäkring",
            contractGroup = ContractGroup.CAR,
            activationDate = LocalDate(2026, 11, 17),
            currentMonthlyCost = UiMoney(412.0, UiCurrencyCode.SEK),
            quote = quote,
          ),
          isSubmitting = false,
        ),
        navigateUp = {},
        onConfirm = {},
        onExitFlow = {},
      )
    }
  }
}
