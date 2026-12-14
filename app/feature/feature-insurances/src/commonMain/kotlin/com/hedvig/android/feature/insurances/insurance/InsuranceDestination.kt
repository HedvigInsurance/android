package com.hedvig.android.feature.insurances.insurance

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.datasource.CollectionPreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import arrow.core.nonEmptyListOf
import coil3.ImageLoader
import com.hedvig.android.compose.ui.dropUnlessResumed
import com.hedvig.android.compose.ui.preview.BooleanCollectionPreviewParameterProvider
import com.hedvig.android.compose.ui.preview.PreviewContentWithProvidedParametersAnimatedOnClick
import com.hedvig.android.core.uidata.UiCurrencyCode
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.crosssells.AddonsSection
import com.hedvig.android.crosssells.CrossSellItemPlaceholder
import com.hedvig.android.crosssells.CrossSellShownReporter
import com.hedvig.android.crosssells.CrossSellsSection
import com.hedvig.android.crosssells.rememberCrossSellShownReporter
import com.hedvig.android.data.addons.data.AddonBannerInfo
import com.hedvig.android.data.addons.data.FlowType
import com.hedvig.android.data.contract.ChipIdState
import com.hedvig.android.data.contract.ContractGroup
import com.hedvig.android.data.contract.ContractId
import com.hedvig.android.data.contract.ContractType
import com.hedvig.android.data.contract.CrossSell
import com.hedvig.android.data.contract.ImageAsset
import com.hedvig.android.data.productvariant.ProductVariant
import com.hedvig.android.design.system.hedvig.ButtonDefaults.ButtonSize
import com.hedvig.android.design.system.hedvig.EmptyState
import com.hedvig.android.design.system.hedvig.HedvigCard
import com.hedvig.android.design.system.hedvig.HedvigErrorSection
import com.hedvig.android.design.system.hedvig.HedvigMultiScreenPreview
import com.hedvig.android.design.system.hedvig.HedvigPreview
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.InsuranceCard
import com.hedvig.android.design.system.hedvig.InsuranceCardPlaceholder
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.hedvigDropShadow
import com.hedvig.android.design.system.hedvig.rememberPreviewImageLoader
import com.hedvig.android.feature.insurances.data.InsuranceAgreement
import com.hedvig.android.feature.insurances.data.InsuranceContract
import com.hedvig.android.feature.insurances.data.InsuranceContract.EstablishedInsuranceContract
import com.hedvig.android.feature.insurances.data.MonthlyCost
import com.hedvig.android.feature.insurances.insurance.presentation.InsuranceScreenEvent
import com.hedvig.android.feature.insurances.insurance.presentation.InsuranceUiState
import com.hedvig.android.feature.insurances.insurance.presentation.InsuranceViewModel
import com.hedvig.android.feature.insurances.ui.createChips
import com.hedvig.android.feature.insurances.ui.createPainter
import com.hedvig.android.feature.insurances.ui.imageContentScale
import com.hedvig.android.pullrefresh.PullRefreshDefaults
import com.hedvig.android.pullrefresh.PullRefreshIndicator
import com.hedvig.android.pullrefresh.PullRefreshState
import com.hedvig.android.pullrefresh.pullRefresh
import com.hedvig.android.pullrefresh.rememberPullRefreshState
import hedvig.resources.A11Y_VIEW_DETAILS
import hedvig.resources.DASHBOARD_SCREEN_TITLE
import hedvig.resources.INSURANCES_NO_ACTIVE
import hedvig.resources.Res
import hedvig.resources.insurances_tab_terminated_insurance_subtitile
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun InsuranceDestination(
  viewModel: InsuranceViewModel,
  onInsuranceCardClick: (contractId: String) -> Unit,
  onCrossSellClick: (String) -> Boolean,
  navigateToCancelledInsurances: () -> Unit,
  imageLoader: ImageLoader,
  onNavigateToAddonPurchaseFlow: (List<ContractId>) -> Unit,
) {
  val uiState: InsuranceUiState by viewModel.uiState.collectAsStateWithLifecycle()
  InsuranceScreen(
    uiState = uiState,
    reload = { viewModel.emit(InsuranceScreenEvent.RetryLoading) },
    onInsuranceCardClick = onInsuranceCardClick,
    onCrossSellShown = { offerId, offerUrl -> viewModel.emit(InsuranceScreenEvent.CrossSellShown(offerId, offerUrl)) },
    onCrossSellClick = dropUnlessResumed { crossSell: CrossSell ->
      if (onCrossSellClick(crossSell.storeUrl)) {
        viewModel.emit(InsuranceScreenEvent.CrossSellClicked(crossSell.id, crossSell.storeUrl))
      }
    },
    navigateToCancelledInsurances = navigateToCancelledInsurances,
    imageLoader = imageLoader,
    onNavigateToAddonPurchaseFlow = onNavigateToAddonPurchaseFlow,
  )
}

@Composable
private fun InsuranceScreen(
  uiState: InsuranceUiState,
  reload: () -> Unit,
  onInsuranceCardClick: (contractId: String) -> Unit,
  onCrossSellShown: (offerId: String, offerUrl: String) -> Unit,
  onCrossSellClick: (CrossSell) -> Unit,
  navigateToCancelledInsurances: () -> Unit,
  imageLoader: ImageLoader,
  onNavigateToAddonPurchaseFlow: (List<ContractId>) -> Unit,
) {
  val crossSellShownReporter = rememberCrossSellShownReporter(onCrossSellShown)
  val isRetrying = uiState.isRetrying
  val systemBarInsetTopDp = with(LocalDensity.current) {
    WindowInsets.systemBars.getTop(this).toDp()
  }
  val pullRefreshState = rememberPullRefreshState(
    refreshing = isRetrying,
    onRefresh = reload,
    refreshingOffset = PullRefreshDefaults.RefreshingOffset + systemBarInsetTopDp,
  )
  Surface(Modifier.fillMaxSize(), color = HedvigTheme.colorScheme.backgroundPrimary) {
    Box(propagateMinConstraints = true) {
      AnimatedContent(
        targetState = uiState,
        transitionSpec = {
          fadeIn() togetherWith fadeOut()
        },
        contentKey = { it.hasError },
        label = "uiState",
      ) { state ->
        if (state.hasError) {
          Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
            Spacer(Modifier.weight(1f))
            HedvigErrorSection(
              onButtonClick = reload,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            )
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
          }
        } else {
          InsuranceScreenContent(
            uiState = state,
            imageLoader = imageLoader,
            quantityOfCancelledInsurances = state.quantityOfCancelledInsurances,
            onInsuranceCardClick = onInsuranceCardClick,
            crossSellShownReporter = crossSellShownReporter,
            onCrossSellClick = onCrossSellClick,
            navigateToCancelledInsurances = navigateToCancelledInsurances,
            modifier = Modifier.fillMaxSize(),
            pullRefreshState = pullRefreshState,
            onNavigateToAddonPurchaseFlow = onNavigateToAddonPurchaseFlow,
          )
        }
      }
      PullRefreshIndicator(
        refreshing = isRetrying,
        state = pullRefreshState,
        scale = true,
        modifier = Modifier.wrapContentSize(Alignment.TopCenter),
      )
    }
  }
}

@Composable
private fun InsuranceScreenContent(
  uiState: InsuranceUiState,
  imageLoader: ImageLoader,
  pullRefreshState: PullRefreshState,
  quantityOfCancelledInsurances: Int,
  onInsuranceCardClick: (contractId: String) -> Unit,
  crossSellShownReporter: CrossSellShownReporter,
  onCrossSellClick: (CrossSell) -> Unit,
  navigateToCancelledInsurances: () -> Unit,
  onNavigateToAddonPurchaseFlow: (List<ContractId>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()
  var scrollViewportCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
  Column(
    modifier = modifier
      .fillMaxSize()
      .pullRefresh(pullRefreshState)
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
      .onPlaced { scrollViewportCoordinates = it }
      .verticalScroll(scrollState),
  ) {
    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .height(64.dp)
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .semantics(mergeDescendants = true) {
          heading()
        },
    ) {
      HedvigText(
        text = stringResource(Res.string.DASHBOARD_SCREEN_TITLE),
        style = HedvigTheme.typography.headlineSmall,
      )
    }
    Spacer(Modifier.height(16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      if (uiState.isLoading) {
        InsuranceCardPlaceholder(
          imageLoader = imageLoader,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
        CrossSellItemPlaceholder(
          imageLoader,
          Modifier.padding(horizontal = 16.dp),
        )
      } else {
        Column {
          ContractsSection(
            imageLoader = imageLoader,
            onInsuranceCardClick = onInsuranceCardClick,
            contracts = uiState.contracts + uiState.pendingContracts,
            scrollState = scrollState,
            scrollViewportCoordinates = { scrollViewportCoordinates },
          )
          if (uiState.crossSells.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            CrossSellsSection(
              crossSells = uiState.crossSells,
              shownReporter = crossSellShownReporter,
              onCrossSellClick = onCrossSellClick,
              modifier = Modifier.padding(horizontal = 16.dp),
              onSheetDismissed = {},
              imageLoader = imageLoader,
              buttonSize = ButtonSize.Small,
            )
          }
          if (uiState.addonBannerInfoList.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            AddonsSection(
              addons = uiState.addonBannerInfoList,
              onAddonClick = { eligibleInsuranceIds ->
                onNavigateToAddonPurchaseFlow(eligibleInsuranceIds.map(::ContractId))
              },
              imageLoader = imageLoader,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }
        if (quantityOfCancelledInsurances > 0) {
          TerminatedContractsButton(
            text = pluralStringResource(
              Res.plurals.insurances_tab_terminated_insurance_subtitile,
              quantityOfCancelledInsurances,
              quantityOfCancelledInsurances,
            ),
            onClick = navigateToCancelledInsurances,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }
    }
    Spacer(Modifier.height(8.dp))
    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
  }
}

@Composable
private fun ContractsSection(
  contracts: List<InsuranceContract>,
  imageLoader: ImageLoader,
  onInsuranceCardClick: (contractId: String) -> Unit,
  scrollState: ScrollState,
  scrollViewportCoordinates: () -> LayoutCoordinates?,
  modifier: Modifier = Modifier,
) {
  Box(modifier) {
    if (contracts.isEmpty()) {
      EmptyState(
        text = stringResource(Res.string.INSURANCES_NO_ACTIVE),
        description = null,
      )
    } else if (contracts.size == 1) {
      InsuranceCardWrapper(
        contract = contracts[0],
        imageLoader = imageLoader,
        onClick = { onInsuranceCardClick(contracts[0].id) },
      )
    } else {
      InsuranceCardsPile(
        contracts = contracts,
        imageLoader = imageLoader,
        onInsuranceCardClick = onInsuranceCardClick,
        scrollState = scrollState,
        scrollViewportCoordinates = scrollViewportCoordinates,
      )
    }
  }
}

@Composable
private fun InsuranceCardsPile(
  contracts: List<InsuranceContract>,
  imageLoader: ImageLoader,
  onInsuranceCardClick: (contractId: String) -> Unit,
  scrollState: ScrollState,
  scrollViewportCoordinates: () -> LayoutCoordinates?,
) {
  val peekTopPadding = 10.dp
  val peekBottomPadding = 16.dp
  val textSpacer = 4.dp
  val expandedSpacing = 8.dp

  var expanded by rememberSaveable { mutableStateOf(false) }
  val progress = remember { Animatable(if (expanded) 1f else 0f) }
  val pileLayout = remember { PileLayout() }
  val coroutineScope = rememberCoroutineScope()
  val density = LocalDensity.current
  val scrollTargetTopPx = WindowInsets.safeDrawing.getTop(density) + with(density) { 16.dp.roundToPx() }

  fun expandAndScrollTo(index: Int) {
    expanded = true
    coroutineScope.launch {
      val viewport = scrollViewportCoordinates()
      val pile = pileLayout.coordinates
      val startScroll = scrollState.value
      val targetScroll = if (viewport?.isAttached == true && pile?.isAttached == true) {
        val pileTopInViewport = viewport.localPositionOf(pile, Offset.Zero).y.roundToInt()
        startScroll + pileTopInViewport + pileLayout.expandedY[index] - scrollTargetTopPx
      } else {
        startScroll
      }
      // Scrolling in step with the expansion keeps the tapped card moving in one motion. The content grows as the
      // pile expands, so the scroll position is clamped by the current height on every frame.
      progress.animateTo(1f, tween(durationMillis = 500, easing = FastOutSlowInEasing)) {
        scrollState.dispatchRawDelta(lerp(startScroll.toFloat(), targetScroll.toFloat(), value) - scrollState.value)
      }
    }
  }

  Layout(
    contents = listOf(
      {
        contracts.forEachIndexed { index, contract ->
          key(contract.id) {
            InsuranceCardWrapper(
              contract = contract,
              imageLoader = imageLoader,
              onClick = {
                if (expanded) onInsuranceCardClick(contract.id) else expandAndScrollTo(index)
              },
            )
          }
        }
      },
      {
        // Measured only, to know how far each collapsed card peeks out below the one above it. Never placed.
        for (contract in contracts.drop(1)) {
          key(contract.id) {
            Column(Modifier.padding(horizontal = 32.dp)) {
              Spacer(Modifier.height(peekTopPadding))
              HedvigText(contract.topText())
              Spacer(Modifier.height(textSpacer))
              HedvigText(contract.exposureDisplayName)
              Spacer(Modifier.height(peekBottomPadding))
            }
          }
        }
      },
    ),
    modifier = Modifier
      .fillMaxWidth()
      .onPlaced { pileLayout.coordinates = it },
  ) { (cardMeasurables, peekMeasurables), constraints ->
    val expandedSpacingPx = expandedSpacing.roundToPx()
    val cardPlaceables = cardMeasurables.map { it.measure(constraints) }
    val peekHeights = peekMeasurables.map { it.measure(constraints).height }

    val firstCardHeight = cardPlaceables[0].height

    // Y position of each card when collapsed into a pile (only the first card is fully visible,
    // the rest peek out below it).
    val collapsedY = IntArray(contracts.size)
    var peekAccumulated = 0
    for (i in 1 until contracts.size) {
      peekAccumulated += peekHeights[i - 1]
      collapsedY[i] = firstCardHeight + peekAccumulated - cardPlaceables[i].height
    }
    val collapsedHeight = firstCardHeight + peekHeights.sum()

    // Y position of each card when expanded into a column with [expandedSpacing] between cards.
    val expandedY = IntArray(contracts.size)
    var expandedAccumulated = 0
    for (i in contracts.indices) {
      expandedY[i] = expandedAccumulated
      expandedAccumulated += cardPlaceables[i].height + expandedSpacingPx
    }
    val expandedHeight = (expandedAccumulated - expandedSpacingPx).coerceAtLeast(0)
    pileLayout.expandedY = expandedY

    val totalHeight = lerp(collapsedHeight, expandedHeight, progress.value)

    layout(constraints.maxWidth, totalHeight) {
      for (i in contracts.indices) {
        val y = lerp(collapsedY[i], expandedY[i], progress.value)
        cardPlaceables[i].placeRelative(0, y, zIndex = (contracts.size - i).toFloat())
      }
    }
  }
}

private class PileLayout {
  var coordinates: LayoutCoordinates? = null
  var expandedY: IntArray = IntArray(0)
}

private fun InsuranceContract.topText(): String = when (this) {
  is EstablishedInsuranceContract -> currentInsuranceAgreement.productVariant.displayName
  is InsuranceContract.PendingInsuranceContract -> displayName
}

@Composable
private fun InsuranceCardWrapper(
  contract: InsuranceContract,
  imageLoader: ImageLoader,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .hedvigDropShadow()
      .clip(HedvigTheme.shapes.cornerXLarge),
  ) {
    val description = stringResource(Res.string.A11Y_VIEW_DETAILS)
    InsuranceCard(
      chips = contract.createChips(),
      topText = contract.topText(),
      bottomText = contract.exposureDisplayName,
      imageLoader = imageLoader,
      isLoading = false,
      fallbackPainter = contract.createPainter(),
      imageContentScale = contract.imageContentScale(),
      modifier = Modifier
        .clickable(
          role = Role.Button,
          onClickLabel = description,
        ) {
          onClick()
        },
    )
  }
}

@Composable
private fun TerminatedContractsButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  HedvigCard(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
  ) {
    HedvigText(text, Modifier.padding(16.dp))
  }
}

@HedvigMultiScreenPreview
@Composable
private fun PreviewInsuranceScreen(
  @PreviewParameter(BooleanCollectionPreviewParameterProvider::class) withContracts: Boolean,
) {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      InsuranceScreen(
        InsuranceUiState(
          contracts = if (withContracts) {
            listOf(previewInsurance)
          } else {
            listOf()
          },
          crossSells = List(2) { index ->
            CrossSell(
              id = index.toString(),
              title = "Pet#$index",
              subtitle = "Unlimited FirstVet calls#$index",
              storeUrl = "",
              ImageAsset("", "", ""),
              ImageAsset("", "", ""),
              buttonText = "button",
            )
          },
          quantityOfCancelledInsurances = 1,
          hasError = false,
          isLoading = false,
          isRetrying = false,
          addonBannerInfoList = listOf(
            AddonBannerInfo(
              "Title",
              "description",
              eligibleInsurancesIds = nonEmptyListOf(""),
              labels = listOf("Great"),
              flowType = FlowType.APP_CAR_PLUS,
            ),
          ),
          pendingContracts = listOf(previewPendingContract),
        ),
        {},
        {},
        { _, _ -> },
        {},
        {},
        rememberPreviewImageLoader(),
        {},
      )
    }
  }
}

@HedvigPreview
@Composable
private fun PreviewInsuranceDestinationAnimation() {
  val values = InsuranceUiStateProvider().values.toList()
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      PreviewContentWithProvidedParametersAnimatedOnClick(
        parametersList = values,
        content = { insuranceUiState ->
          InsuranceScreen(
            uiState = insuranceUiState,
            imageLoader = rememberPreviewImageLoader(),
            reload = {},
            onInsuranceCardClick = {},
            onCrossSellShown = { _, _ -> },
            onCrossSellClick = {},
            navigateToCancelledInsurances = {},
            onNavigateToAddonPurchaseFlow = {},
          )
        },
      )
    }
  }
}

private class InsuranceUiStateProvider : CollectionPreviewParameterProvider<InsuranceUiState>(
  listOf(
    InsuranceUiState(
      contracts = listOf(),
      crossSells = listOf(),
      hasError = true,
      isLoading = false,
      isRetrying = false,
      quantityOfCancelledInsurances = 0,
      addonBannerInfoList = emptyList(),
      pendingContracts = listOf(previewPendingContract),
    ),
    InsuranceUiState(
      contracts = listOf(),
      crossSells = listOf(),
      hasError = false,
      isLoading = true,
      isRetrying = false,
      quantityOfCancelledInsurances = 0,
      addonBannerInfoList = emptyList(),
      pendingContracts = listOf(previewPendingContract),
    ),
    InsuranceUiState(
      contracts =
        listOf(previewInsurance),
      crossSells = listOf(
        CrossSell(
          id = "1",
          title = "Pet",
          subtitle = "Unlimited FirstVet calls",
          storeUrl = "",
          ImageAsset("", "", ""),
          ImageAsset("", "", ""),
          buttonText = "button",
        ),
      ),
      quantityOfCancelledInsurances = 1,
      hasError = false,
      isLoading = false,
      isRetrying = false,
      addonBannerInfoList = listOf(
        AddonBannerInfo(
          title = "Travel Plus",
          description = "Extended travel insurance with extra coverage for your travels",
          labels = listOf("Popular"),
          eligibleInsurancesIds = nonEmptyListOf("id"),
          flowType = FlowType.APP_TRAVEL_PLUS_SELL_OR_UPGRADE,
        ),
      ),
      pendingContracts = listOf(),
    ),
    InsuranceUiState(
      contracts = listOf(),
      crossSells = listOf(),
      hasError = false,
      isLoading = true,
      isRetrying = false,
      quantityOfCancelledInsurances = 0,
      addonBannerInfoList = emptyList(),
      pendingContracts = listOf(previewPendingContract),
    ),
    InsuranceUiState(
      contracts = listOf(),
      crossSells = listOf(
        CrossSell(
          id = "1",
          title = "Home",
          subtitle = "Unlimited home",
          storeUrl = "",
          ImageAsset("", "", ""),
          ImageAsset("", "", ""),
          buttonText = "button",
        ),
        CrossSell(
          id = "2",
          title = "Pet",
          subtitle = "Unlimited FirstVet calls".repeat(2),
          storeUrl = "",
          ImageAsset("", "", ""),
          ImageAsset("", "", ""),
          buttonText = "button",
        ),
      ),
      hasError = false,
      isLoading = false,
      isRetrying = false,
      quantityOfCancelledInsurances = 0,
      addonBannerInfoList = emptyList(),
      pendingContracts = listOf(previewPendingContract),
    ),
    InsuranceUiState(
      contracts = listOf(),
      crossSells = listOf(),
      hasError = false,
      isLoading = true,
      isRetrying = false,
      quantityOfCancelledInsurances = 0,
      addonBannerInfoList = emptyList(),
      pendingContracts = listOf(previewPendingContract),
    ),
    InsuranceUiState(
      contracts = listOf(),
      crossSells = listOf(),
      hasError = true,
      isLoading = false,
      isRetrying = false,
      quantityOfCancelledInsurances = 0,
      addonBannerInfoList = emptyList(),
      pendingContracts = listOf(previewPendingContract),
    ),
  ),
)

private val previewPendingContract = InsuranceContract.PendingInsuranceContract(
  "1",
  "Test",
  displayName = "Test pending display name",
  exposureDisplayName = "Pending street",
  contractHolderSSN = null,
  contractHolderDisplayName = "Pending holder name",
  productVariant = ProductVariant(
    displayName = "",
    contractGroup = ContractGroup.RENTAL,
    contractType = ContractType.SE_APARTMENT_RENT,
    partner = null,
    perils = listOf(),
    insurableLimits = listOf(),
    documents = listOf(),
    displayTierName = "Standard",
    tierDescription = "Our most standard coverage",
    termsVersion = "SE_DOG_STANDARD-20230330-HEDVIG-null",
  ),
  displayItems = listOf(),
  addons = emptyList(),
  basePremium = UiMoney(89.0, UiCurrencyCode.SEK),
  cost = MonthlyCost(
    UiMoney(89.0, UiCurrencyCode.SEK),
    UiMoney(89.0, UiCurrencyCode.SEK),
    discounts = emptyList(),
  ),
  chipId = ChipIdState.NotRequired,
  supportsTermination = true,
  supportsWithdrawal = false,
)

private val previewInsurance = EstablishedInsuranceContract(
  "1",
  "Test123",
  exposureDisplayName = "",
  inceptionDate = LocalDate.fromEpochDays(200),
  terminationDate = LocalDate.fromEpochDays(400),
  currentInsuranceAgreement = InsuranceAgreement(
    activeFrom = LocalDate.fromEpochDays(240),
    activeTo = LocalDate.fromEpochDays(340),
    displayItems = listOf(),
    productVariant = ProductVariant(
      displayName = "",
      contractGroup = ContractGroup.RENTAL,
      contractType = ContractType.SE_APARTMENT_RENT,
      partner = null,
      perils = listOf(),
      insurableLimits = listOf(),
      documents = listOf(),
      displayTierName = "Standard",
      tierDescription = "Our most standard coverage",
      termsVersion = "SE_DOG_STANDARD-20230330-HEDVIG-null",
    ),
    certificateUrl = null,
    coInsured = listOf(),
    coOwners = listOf(),
    creationCause = InsuranceAgreement.CreationCause.NEW_CONTRACT,
    addons = null,
    basePremium = UiMoney(89.0, UiCurrencyCode.SEK),
    cost = MonthlyCost(
      UiMoney(89.0, UiCurrencyCode.SEK),
      UiMoney(89.0, UiCurrencyCode.SEK),
      discounts = emptyList(),
    ),
  ),
  upcomingInsuranceAgreement = null,
  renewalDate = LocalDate.fromEpochDays(500),
  supportsAddressChange = false,
  supportsEditCoInsured = true,
  supportsEditCoOwners = false,
  isTerminated = false,
  contractHolderDisplayName = "Hhhhh Hhhhh",
  contractHolderSSN = "19910913-1893",
  tierName = "Bas",
  supportsTierChange = true,
  supportsChangeMileage = false,
  existingAddons = emptyList(),
  availableAddons = emptyList(),
  chipId = ChipIdState.Missing,
  supportsTermination = true,
  supportsWithdrawal = false,
)
