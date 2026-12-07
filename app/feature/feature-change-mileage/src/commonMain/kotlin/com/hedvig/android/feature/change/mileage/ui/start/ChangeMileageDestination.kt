package com.hedvig.android.feature.change.mileage.ui.start

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.datasource.CollectionPreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hedvig.android.core.uidata.ItemCost
import com.hedvig.android.core.uidata.UiCurrencyCode
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.data.contract.ContractGroup
import com.hedvig.android.design.system.hedvig.ButtonDefaults.ButtonSize.Large
import com.hedvig.android.design.system.hedvig.DropdownDefaults.DropdownSize.Small
import com.hedvig.android.design.system.hedvig.DropdownDefaults.DropdownStyle.Label
import com.hedvig.android.design.system.hedvig.DropdownItem.SimpleDropdownItem
import com.hedvig.android.design.system.hedvig.DropdownWithDialog
import com.hedvig.android.design.system.hedvig.EmptyState
import com.hedvig.android.design.system.hedvig.EmptyStateDefaults.EmptyStateButtonStyle.NoButton
import com.hedvig.android.design.system.hedvig.EmptyStateDefaults.EmptyStateIconStyle.INFO
import com.hedvig.android.design.system.hedvig.HedvigBottomSheet
import com.hedvig.android.design.system.hedvig.HedvigButton
import com.hedvig.android.design.system.hedvig.HedvigErrorSection
import com.hedvig.android.design.system.hedvig.HedvigFullScreenCenterAlignedLinearProgress
import com.hedvig.android.design.system.hedvig.HedvigMultiScreenPreview
import com.hedvig.android.design.system.hedvig.HedvigNotificationCard
import com.hedvig.android.design.system.hedvig.HedvigPreview
import com.hedvig.android.design.system.hedvig.HedvigScaffold
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTextButton
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.HighlightLabel
import com.hedvig.android.design.system.hedvig.HighlightLabelDefaults.HighLightSize
import com.hedvig.android.design.system.hedvig.HighlightLabelDefaults.HighlightColor
import com.hedvig.android.design.system.hedvig.HighlightLabelDefaults.HighlightShade.MEDIUM
import com.hedvig.android.design.system.hedvig.HorizontalItemsWithMaximumSpaceTaken
import com.hedvig.android.design.system.hedvig.Icon
import com.hedvig.android.design.system.hedvig.IconButton
import com.hedvig.android.design.system.hedvig.NotificationDefaults
import com.hedvig.android.design.system.hedvig.RadioGroup
import com.hedvig.android.design.system.hedvig.RadioGroupStyle
import com.hedvig.android.design.system.hedvig.RadioOption
import com.hedvig.android.design.system.hedvig.RadioOptionId
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.a11y.accessibilityForDropdown
import com.hedvig.android.design.system.hedvig.a11y.getPerMonthDescription
import com.hedvig.android.design.system.hedvig.icon.Close
import com.hedvig.android.design.system.hedvig.icon.HedvigIcons
import com.hedvig.android.design.system.hedvig.rememberHedvigBottomSheetState
import com.hedvig.android.design.system.hedvig.show
import com.hedvig.android.feature.change.mileage.data.MileageContract
import com.hedvig.android.feature.change.mileage.data.MileageDisplayItem
import com.hedvig.android.feature.change.mileage.data.MileageQuote
import com.hedvig.android.feature.change.mileage.ui.ContractHeader
import com.hedvig.android.feature.change.mileage.ui.MileageCard
import hedvig.resources.CHANGE_MILEAGE_CURRENT_LABEL
import hedvig.resources.CHANGE_MILEAGE_INFO_BUTTON
import hedvig.resources.CHANGE_MILEAGE_INFO_TEXT
import hedvig.resources.CHANGE_MILEAGE_LABEL
import hedvig.resources.CHANGE_MILEAGE_LOADING_STATE
import hedvig.resources.CHANGE_MILEAGE_NOTICE
import hedvig.resources.CHANGE_MILEAGE_OPTION_TITLE
import hedvig.resources.CHANGE_MILEAGE_PICKER_SUBTITLE
import hedvig.resources.CHANGE_MILEAGE_SCREEN_SUBTITLE
import hedvig.resources.GENERAL_CONFIRM
import hedvig.resources.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION
import hedvig.resources.Res
import hedvig.resources.TIER_FLOW_PREVIOUS_PRICE
import hedvig.resources.TIER_FLOW_TOTAL
import hedvig.resources.general_cancel_button
import hedvig.resources.general_close_button
import hedvig.resources.general_continue_button
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChangeMileageDestination(
  viewModel: ChangeMileageViewModel,
  navigateUp: () -> Unit,
  popBackstack: () -> Unit,
) {
  val uiState: ChangeMileageUiState by viewModel.uiState.collectAsStateWithLifecycle()
  ChangeMileageScreen(
    uiState = uiState,
    navigateUp = navigateUp,
    popBackstack = popBackstack,
    reload = { viewModel.emit(ChangeMileageEvent.Reload) },
    onSelectQuote = { viewModel.emit(ChangeMileageEvent.SelectQuote(it)) },
    onContinue = { viewModel.emit(ChangeMileageEvent.Continue) },
  )
}

@Composable
private fun ChangeMileageScreen(
  uiState: ChangeMileageUiState,
  navigateUp: () -> Unit,
  popBackstack: () -> Unit,
  reload: () -> Unit,
  onSelectQuote: (quoteIndex: Int) -> Unit,
  onContinue: () -> Unit,
) {
  when (uiState) {
    ChangeMileageUiState.Loading -> {
      HedvigFullScreenCenterAlignedLinearProgress(title = stringResource(Res.string.CHANGE_MILEAGE_LOADING_STATE))
    }

    ChangeMileageUiState.Failure -> {
      HedvigScaffold(navigateUp = navigateUp) {
        HedvigErrorSection(onButtonClick = reload, modifier = Modifier.weight(1f))
      }
    }

    is ChangeMileageUiState.UserError -> {
      HedvigScaffold(navigateUp = navigateUp) {
        Spacer(Modifier.weight(1f))
        EmptyState(
          text = uiState.message,
          description = null,
          iconStyle = INFO,
          buttonStyle = NoButton,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.weight(1f))
        HedvigTextButton(
          text = stringResource(Res.string.general_close_button),
          onClick = popBackstack,
          buttonSize = Large,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(16.dp))
      }
    }

    is ChangeMileageUiState.Success -> {
      ChangeMileageSuccessScreen(
        uiState = uiState,
        navigateUp = navigateUp,
        popBackstack = popBackstack,
        onSelectQuote = onSelectQuote,
        onContinue = onContinue,
      )
    }
  }
}

@Composable
private fun ChangeMileageSuccessScreen(
  uiState: ChangeMileageUiState.Success,
  navigateUp: () -> Unit,
  popBackstack: () -> Unit,
  onSelectQuote: (quoteIndex: Int) -> Unit,
  onContinue: () -> Unit,
) {
  val howFarDoIDriveSheetState = rememberHedvigBottomSheetState<Unit>()
  HedvigBottomSheet(howFarDoIDriveSheetState) {
    HedvigText(
      text = stringResource(Res.string.CHANGE_MILEAGE_INFO_BUTTON),
      modifier = Modifier.semantics { heading() },
    )
    HedvigText(
      text = stringResource(Res.string.CHANGE_MILEAGE_INFO_TEXT),
      color = HedvigTheme.colorScheme.textSecondary,
    )
    Spacer(Modifier.height(24.dp))
    HedvigTextButton(
      text = stringResource(Res.string.general_close_button),
      buttonSize = Large,
      onClick = { howFarDoIDriveSheetState.dismiss() },
      modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
  }
  HedvigScaffold(
    navigateUp = navigateUp,
    topAppBarText = "",
    topAppBarActions = {
      IconButton(
        modifier = Modifier.size(24.dp),
        onClick = popBackstack,
        content = {
          Icon(
            imageVector = HedvigIcons.Close,
            contentDescription = stringResource(Res.string.general_close_button),
          )
        },
      )
    },
  ) {
    Spacer(Modifier.height(8.dp))
    HedvigText(
      text = stringResource(Res.string.CHANGE_MILEAGE_OPTION_TITLE),
      style = HedvigTheme.typography.headlineMedium,
      modifier = Modifier.padding(horizontal = 16.dp),
    )
    HedvigText(
      text = stringResource(Res.string.CHANGE_MILEAGE_SCREEN_SUBTITLE),
      style = HedvigTheme.typography.headlineMedium.copy(
        lineBreak = LineBreak.Heading,
        color = HedvigTheme.colorScheme.textSecondary,
      ),
      modifier = Modifier.padding(horizontal = 16.dp),
    )
    Spacer(Modifier.weight(1f))
    Spacer(Modifier.height(16.dp))
    MileageCustomizationCard(
      uiState = uiState,
      onSelectQuote = onSelectQuote,
      modifier = Modifier.padding(horizontal = 16.dp),
    )
    Spacer(Modifier.height(16.dp))
    HedvigButton(
      text = stringResource(Res.string.general_continue_button),
      buttonSize = Large,
      enabled = !uiState.isCurrentSelected,
      onClick = onContinue,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    )
    Spacer(Modifier.height(8.dp))
    HedvigTextButton(
      text = stringResource(Res.string.CHANGE_MILEAGE_INFO_BUTTON),
      buttonSize = Large,
      onClick = { howFarDoIDriveSheetState.show() },
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    )
    Spacer(Modifier.height(16.dp))
  }
}

@Composable
private fun MileageCustomizationCard(
  uiState: ChangeMileageUiState.Success,
  onSelectQuote: (quoteIndex: Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  MileageCard(modifier) {
    ContractHeader(
      contractGroup = uiState.contract.contractGroup,
      displayName = uiState.contract.displayName,
      subtitle = uiState.contract.exposureDisplayName,
    )
    Spacer(Modifier.height(16.dp))
    val label = stringResource(Res.string.CHANGE_MILEAGE_LABEL)
    DropdownWithDialog(
      dialogProperties = DialogProperties(usePlatformDefaultWidth = false),
      style = Label(
        label = label,
        items = uiState.quotes.map { SimpleDropdownItem(it.displayName) },
      ),
      size = Small,
      hintText = label,
      chosenItemIndex = uiState.quotes.indexOf(uiState.selectedQuote),
      containerColor = HedvigTheme.colorScheme.surfacePrimary,
      modifier = Modifier.accessibilityForDropdown(
        labelText = label,
        selectedValue = uiState.selectedQuote.displayName,
        isEnabled = true,
      ),
    ) { onDismissRequest ->
      MileagePickerDialogContent(
        quotes = uiState.quotes,
        initiallySelectedQuoteIndex = uiState.selectedQuoteIndex,
        onConfirm = { quoteIndex ->
          onSelectQuote(quoteIndex)
          onDismissRequest()
        },
        onCancel = onDismissRequest,
      )
    }
    if (uiState.isLowerThanCurrentSelected) {
      Spacer(Modifier.height(4.dp))
      HedvigNotificationCard(
        message = stringResource(Res.string.CHANGE_MILEAGE_NOTICE),
        priority = NotificationDefaults.NotificationPriority.Info,
        style = NotificationDefaults.InfoCardStyle.Default,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    Spacer(Modifier.height(16.dp))
    val newPrice = uiState.selectedQuote.totalCost.monthlyNet
    HorizontalItemsWithMaximumSpaceTaken(
      startSlot = {
        HedvigText(
          text = stringResource(Res.string.TIER_FLOW_TOTAL),
          style = HedvigTheme.typography.bodySmall,
        )
      },
      spaceBetween = 8.dp,
      endSlot = {
        val description = newPrice.getPerMonthDescription()
        HedvigText(
          text = stringResource(Res.string.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION, newPrice),
          textAlign = TextAlign.End,
          style = HedvigTheme.typography.bodySmall,
          modifier = Modifier.semantics { contentDescription = description },
        )
      },
    )
    if (!uiState.isCurrentSelected) {
      val previousPrice = uiState.currentTotalCost.monthlyNet
      val voiceDescription = stringResource(Res.string.TIER_FLOW_PREVIOUS_PRICE, previousPrice.getPerMonthDescription())
      HedvigText(
        text = stringResource(
          Res.string.TIER_FLOW_PREVIOUS_PRICE,
          stringResource(Res.string.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION, previousPrice),
        ),
        textAlign = TextAlign.End,
        style = HedvigTheme.typography.label,
        color = HedvigTheme.colorScheme.textSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .semantics { contentDescription = voiceDescription },
      )
    }
  }
}

@Composable
private fun MileagePickerDialogContent(
  quotes: List<MileageQuote>,
  initiallySelectedQuoteIndex: Int,
  onConfirm: (quoteIndex: Int) -> Unit,
  onCancel: () -> Unit,
) {
  var selectedQuoteIndex by rememberSaveable { mutableIntStateOf(initiallySelectedQuoteIndex) }
  Column(Modifier.verticalScroll(rememberScrollState())) {
    Spacer(Modifier.height(16.dp))
    HedvigText(
      text = stringResource(Res.string.CHANGE_MILEAGE_LABEL),
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .semantics { heading() },
    )
    HedvigText(
      text = stringResource(Res.string.CHANGE_MILEAGE_PICKER_SUBTITLE),
      color = HedvigTheme.colorScheme.textSecondary,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(24.dp))
    val currentLabel = stringResource(Res.string.CHANGE_MILEAGE_CURRENT_LABEL)
    RadioGroup(
      options = quotes.mapIndexed { index, quote ->
        RadioOption(
          id = RadioOptionId(index.toString()),
          text = quote.displayName,
          label = currentLabel.takeIf { quote.isCurrent },
        )
      },
      selectedOption = RadioOptionId(selectedQuoteIndex.toString()),
      onRadioOptionSelected = { selectedQuoteIndex = it.id.toInt() },
      style = RadioGroupStyle.LeftAligned,
      textEndContent = { id ->
        val quote = quotes[id.id.toInt()]
        HighlightLabel(
          labelText = stringResource(Res.string.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION, quote.totalCost.monthlyNet),
          size = HighLightSize.Small,
          color = HighlightColor.Grey(MEDIUM),
          modifier = Modifier.wrapContentSize(Alignment.TopEnd),
        )
      },
    )
    Spacer(Modifier.height(16.dp))
    HedvigButton(
      text = stringResource(Res.string.GENERAL_CONFIRM),
      enabled = true,
      onClick = { onConfirm(selectedQuoteIndex) },
      modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    HedvigTextButton(
      text = stringResource(Res.string.general_cancel_button),
      buttonSize = Large,
      onClick = onCancel,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@HedvigMultiScreenPreview
@Composable
private fun PreviewChangeMileageScreen(
  @PreviewParameter(ChangeMileageUiStateProvider::class) uiState: ChangeMileageUiState,
) {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      ChangeMileageScreen(uiState, {}, {}, {}, {}, {})
    }
  }
}

@Composable
@HedvigPreview
private fun PreviewMileagePickerDialogContent() {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      MileagePickerDialogContent(previewQuotes, 0, {}, {})
    }
  }
}

private class ChangeMileageUiStateProvider : CollectionPreviewParameterProvider<ChangeMileageUiState>(
  listOf(
    previewSuccessState.copy(selectedQuoteIndex = 1),
    previewSuccessState.copy(selectedQuoteIndex = 0),
    previewSuccessState.copy(selectedQuoteIndex = 2),
    ChangeMileageUiState.Loading,
    ChangeMileageUiState.Failure,
    ChangeMileageUiState.UserError("Körsträckan kan inte ändras för den här bilen just nu."),
  ),
)

private fun previewCost(amount: Double): ItemCost {
  val money = UiMoney(amount, UiCurrencyCode.SEK)
  return ItemCost(monthlyNet = money, monthlyGross = money, discounts = emptyList())
}

internal val previewQuotes: List<MileageQuote> = listOf(
  "1 000 mil" to 371.0,
  "1 500 mil" to 412.0,
  "2 000 mil" to 449.0,
  "2 500 mil" to 486.0,
  "Över 2 500 mil" to 529.0,
).mapIndexed { index, (name, price) ->
  MileageQuote(
    id = if (index == 1) null else "$index",
    displayName = name,
    isCurrent = index == 1,
    totalCost = previewCost(price),
    displayItems = listOf(
      MileageDisplayItem("Körsträcka per år", name, if (index == 1) null else "1 500 mil"),
      MileageDisplayItem("Registreringsnummer", "ABC 123", null),
      MileageDisplayItem("Skyddsnivå", "Helförsäkring", null),
    ),
  )
}

private val previewSuccessState = ChangeMileageUiState.Success(
  contract = MileageContract(
    id = "contractId",
    displayName = "Bilförsäkring Helförsäkring",
    exposureDisplayName = "ABC 123 • Volvo XC40",
    contractGroup = ContractGroup.CAR,
  ),
  activationDate = LocalDate(2026, 11, 17),
  currentTotalCost = previewCost(412.0),
  quotes = previewQuotes,
  selectedQuoteIndex = 1,
)
