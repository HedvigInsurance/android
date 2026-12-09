package com.hedvig.android.feature.insurances.insurancedetail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.MutableWindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import com.hedvig.android.compose.ui.animateContentHeight
import com.hedvig.android.compose.ui.plus
import com.hedvig.android.core.uidata.UiCurrencyCode
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.data.contract.ChipIdState
import com.hedvig.android.data.contract.ContractGroup
import com.hedvig.android.data.contract.ContractGroup.PAYMENT_PROTECTION
import com.hedvig.android.data.contract.ContractGroup.RENTAL
import com.hedvig.android.data.contract.ContractId
import com.hedvig.android.data.contract.ContractType
import com.hedvig.android.data.contract.ContractType.SE_APARTMENT_RENT
import com.hedvig.android.data.productvariant.AddonVariant
import com.hedvig.android.data.productvariant.InsuranceVariantDocument
import com.hedvig.android.data.productvariant.ProductVariant
import com.hedvig.android.design.system.hedvig.HedvigBottomSheetPriceBreakdown
import com.hedvig.android.design.system.hedvig.HedvigErrorSection
import com.hedvig.android.design.system.hedvig.HedvigPreview
import com.hedvig.android.design.system.hedvig.HedvigTabRow
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.InsuranceCard
import com.hedvig.android.design.system.hedvig.InsuranceCardPlaceholder
import com.hedvig.android.design.system.hedvig.PriceInfoForBottomSheet
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.TabDefaults.TabSize.Small
import com.hedvig.android.design.system.hedvig.TabDefaults.TabStyle.Filled
import com.hedvig.android.design.system.hedvig.TopAppBarWithBack
import com.hedvig.android.design.system.hedvig.hedvigDropShadow
import com.hedvig.android.design.system.hedvig.rememberHedvigBottomSheetState
import com.hedvig.android.design.system.hedvig.rememberHedvigTabRowState
import com.hedvig.android.design.system.hedvig.rememberPreviewImageLoader
import com.hedvig.android.feature.insurances.data.Addon
import com.hedvig.android.feature.insurances.data.AvailableAddon
import com.hedvig.android.feature.insurances.data.CancelInsuranceData
import com.hedvig.android.feature.insurances.data.InsuranceAgreement
import com.hedvig.android.feature.insurances.data.InsuranceAgreement.CreationCause.NEW_CONTRACT
import com.hedvig.android.feature.insurances.data.InsuranceContract
import com.hedvig.android.feature.insurances.data.InsuranceContract.EstablishedInsuranceContract
import com.hedvig.android.feature.insurances.data.MonthlyCost
import com.hedvig.android.feature.insurances.insurancedetail.ContractDetailsUiState.Success
import com.hedvig.android.feature.insurances.insurancedetail.coverage.CoverageTab
import com.hedvig.android.feature.insurances.insurancedetail.documents.DocumentsTab
import com.hedvig.android.feature.insurances.insurancedetail.yourinfo.YourInfoTab
import com.hedvig.android.feature.insurances.ui.createChips
import com.hedvig.android.feature.insurances.ui.createPainter
import com.hedvig.android.feature.insurances.ui.imageContentScale
import hedvig.resources.CONTRACT_DETAILS_ERROR
import hedvig.resources.MY_DOCUMENTS_INSURANCE_CERTIFICATE
import hedvig.resources.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION
import hedvig.resources.Res
import hedvig.resources.general_back_button
import hedvig.resources.insurance_details_view_tab_1_title
import hedvig.resources.insurance_details_view_tab_2_title
import hedvig.resources.insurance_details_view_tab_3_title
import hedvig.resources.insurance_details_view_title
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ContractDetailDestination(
  viewModel: ContractDetailViewModel,
  initialTab: ContractDetailTab,
  onEditCoInsuredClick: (String) -> Unit,
  onEditCoOwnersClick: (String) -> Unit,
  onMissingCoInsuredInfoClick: (String) -> Unit,
  onMissingCoOwnersInfoClick: (String) -> Unit,
  onChangeTierClick: (contractId: String, isPaymentProtection: Boolean) -> Unit,
  onChangeMileageClick: (contractId: String) -> Unit,
  onChangeAddressClick: () -> Unit,
  onCancelInsuranceClick: (cancelInsuranceData: CancelInsuranceData) -> Unit,
  onNavigateToNewConversation: () -> Unit,
  openUrl: (String) -> Unit,
  navigateUp: () -> Unit,
  navigateBack: () -> Unit,
  imageLoader: ImageLoader,
  navigateToRemoveAddon: (ContractId?, AddonVariant?) -> Unit,
  navigateToUpgradeAddon: (ContractId?, AddonVariant?) -> Unit,
  navigateToAddAddon: (AvailableAddon) -> Unit,
  navigateToChipIdScreen: (String) -> Unit,
) {
  val uiState: ContractDetailsUiState by viewModel.uiState.collectAsStateWithLifecycle()
  ContractDetailScreen(
    uiState = uiState,
    initialTab = initialTab,
    imageLoader = imageLoader,
    retry = { viewModel.emit(ContractDetailsEvent.RetryLoadingContract) },
    onEditCoInsuredClick = onEditCoInsuredClick,
    onEditCoOwnersClick = onEditCoOwnersClick,
    onMissingCoInsuredInfoClick = onMissingCoInsuredInfoClick,
    onMissingCoOwnersInfoClick = onMissingCoOwnersInfoClick,
    onChangeAddressClick = onChangeAddressClick,
    onCancelInsuranceClick = onCancelInsuranceClick,
    onNavigateToNewConversation = onNavigateToNewConversation,
    openUrl = openUrl,
    navigateUp = navigateUp,
    navigateBack = navigateBack,
    onChangeTierClick = onChangeTierClick,
    onChangeMileageClick = onChangeMileageClick,
    navigateToAddAddon = navigateToAddAddon,
    navigateToRemoveAddon = navigateToRemoveAddon,
    navigateToUpgradeAddon = navigateToUpgradeAddon,
    navigateToChipIdScreen = navigateToChipIdScreen,
  )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ContractDetailScreen(
  uiState: ContractDetailsUiState,
  initialTab: ContractDetailTab,
  imageLoader: ImageLoader,
  retry: () -> Unit,
  onEditCoInsuredClick: (String) -> Unit,
  onEditCoOwnersClick: (String) -> Unit,
  onMissingCoInsuredInfoClick: (String) -> Unit,
  onMissingCoOwnersInfoClick: (String) -> Unit,
  onChangeTierClick: (contractId: String, isPaymentProtection: Boolean) -> Unit,
  onChangeMileageClick: (contractId: String) -> Unit,
  onChangeAddressClick: () -> Unit,
  onCancelInsuranceClick: (cancelInsuranceData: CancelInsuranceData) -> Unit,
  navigateUp: () -> Unit,
  navigateBack: () -> Unit,
  onNavigateToNewConversation: () -> Unit,
  openUrl: (String) -> Unit,
  navigateToRemoveAddon: (ContractId?, AddonVariant?) -> Unit,
  navigateToUpgradeAddon: (ContractId?, AddonVariant?) -> Unit,
  navigateToChipIdScreen: (String) -> Unit,
  navigateToAddAddon: (AvailableAddon) -> Unit,
) {
  Column(Modifier.fillMaxSize()) {
    val costBreakdownBottomSheetState = rememberHedvigBottomSheetState<PriceInfoForBottomSheet>()
    HedvigBottomSheetPriceBreakdown(
      costBreakdownBottomSheetState,
    )
    TopAppBarWithBack(
      title = stringResource(Res.string.insurance_details_view_title),
      onClick = navigateUp,
    )
    val pagerState = rememberPagerState(initialPage = initialTab.ordinal, pageCount = {
      ContractDetailTab.entries.size
    })
    AnimatedContent(
      targetState = uiState,
      contentKey = { uiState ->
        when (uiState) {
          ContractDetailsUiState.Error -> "Error"
          ContractDetailsUiState.NoContractFound -> "NoContractFound"
          ContractDetailsUiState.Loading -> "Loading"
          is Success -> "Success"
        }
      },
      label = "contract detail screen fade animated content",
      modifier = Modifier.weight(1f),
      transitionSpec = { fadeIn() togetherWith fadeOut() },
    ) { state ->
      when (state) {
        ContractDetailsUiState.Error -> {
          HedvigErrorSection(
            onButtonClick = retry,
            modifier = Modifier
              .fillMaxSize()
              .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
              ),
          )
        }

        ContractDetailsUiState.Loading -> {
          Column(
            Modifier
              .fillMaxSize()
              .padding(
                WindowInsets
                  .safeDrawing
                  .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                  .asPaddingValues()
                  .plus(PaddingValues(top = 16.dp)),
              ),
          ) {
            InsuranceCardPlaceholder(
              imageLoader = imageLoader,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }

        ContractDetailsUiState.NoContractFound -> {
          HedvigErrorSection(
            subTitle = stringResource(Res.string.CONTRACT_DETAILS_ERROR),
            buttonText = stringResource(Res.string.general_back_button),
            onButtonClick = navigateBack,
            modifier = Modifier
              .fillMaxSize()
              .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
              ),
          )
        }

        is Success -> {
          val contract = state.insuranceContract
          val cost = contract.cost
          val consumedWindowInsets = remember { MutableWindowInsets() }
          LazyColumn(
            contentPadding = WindowInsets
              .safeDrawing
              .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
              .exclude(consumedWindowInsets)
              .asPaddingValues()
              .plus(PaddingValues(top = 16.dp)),
            modifier = Modifier
              .fillMaxSize()
              .onConsumedWindowInsetsChanged { consumedWindowInsets.insets = it },
          ) {
            item(
              key = 1,
              contentType = "InsuranceCard",
            ) {
              InsuranceCard(
                chips = contract.createChips(),
                topText = contract.productVariant.displayName,
                bottomText = contract.exposureDisplayName,
                imageLoader = imageLoader,
                isLoading = false,
                modifier = Modifier.padding(horizontal = 16.dp)
                  .hedvigDropShadow(),
                fallbackPainter = contract.createPainter(),
                imageContentScale = contract.imageContentScale(),
              )
            }
            item(key = 2, contentType = "space") { Spacer(Modifier.height(16.dp)) }
            stickyHeader(key = 3, contentType = "PagerSelector") {
              Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
                PagerSelector(
                  pagerState = pagerState,
                  modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                )
              }
            }
            item(
              key = 4,
              contentType = "Pager",
            ) {
              HorizontalPager(
                state = pagerState,
                key = { it },
                flingBehavior = PagerDefaults.flingBehavior(
                  state = pagerState,
                  snapAnimationSpec = horizontalPagerSpringSpec(),
                ),
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                  .padding(top = 8.dp)
                  .animateContentHeight(spring(stiffness = Spring.StiffnessLow)),
              ) { pageIndex ->
                when (pageIndex) {
                  0 -> {
                    val priceInfoForBottomSheet = if (cost != null) {
                      PriceInfoForBottomSheet(
                        displayItems = buildList {
                          add(
                            contract.displayName to stringResource(
                              Res.string.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION,
                              contract.basePremium.toString(),
                            ),
                          )
                          contract.addons?.forEach { addon ->
                            add(
                              addon.addonVariant.displayName
                                to stringResource(
                                  Res.string.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION,
                                  addon.premium.toString(),
                                ),
                            )
                          }
                          cost.discounts.forEach { discount ->
                            add(discount.displayName to discount.displayValue)
                          }
                        },
                        totalGross = cost.monthlyGross,
                        totalNet = cost.monthlyNet,
                      )
                    } else {
                      null
                    }
                    val isPaymentProtection = contract.productVariant.contractGroup == PAYMENT_PROTECTION
                    YourInfoTab(
                      contractId = contract.id,
                      coverageItems = contract.displayItems,
                      coInsured = contract.coInsured,
                      coOwners = contract.coOwners,
                      allowChangeAddress = contract.supportsAddressChange,
                      allowWithdrawal = contract.supportsWithdrawal,
                      allowTerminatingInsurance = state.allowTerminatingInsurance,
                      allowEditCoInsured = contract.supportsEditCoInsured,
                      allowEditCoOwners = contract.supportsEditCoOwners,
                      allowChangeTier = contract.supportsTierChange,
                      isPaymentProtection = isPaymentProtection,
                      allowRemovingAddon = contract.supportsRemovingAddon,
                      allowChangeMileage = contract.supportsChangeMileage,
                      onChangeMileageClick = {
                        onChangeMileageClick(contract.id)
                      },
                      onChangeTierClick = {
                        onChangeTierClick(contract.id, isPaymentProtection)
                      },
                      isDecommissioned = contract.productVariant.contractType == ContractType.SE_CAR_DECOMMISSIONED,
                      upcomingChangesInsuranceAgreement = contract.upcomingInsuranceAgreement,
                      onEditCoInsuredClick = {
                        onEditCoInsuredClick(contract.id)
                      },
                      onEditCoOwnersClick = {
                        onEditCoOwnersClick(contract.id)
                      },
                      onMissingCoInsuredInfoClick = {
                        onMissingCoInsuredInfoClick(contract.id)
                      },
                      onMissingCoOwnersInfoClick = {
                        onMissingCoOwnersInfoClick(contract.id)
                      },
                      onChangeAddressClick = onChangeAddressClick,
                      onNavigateToNewConversation = onNavigateToNewConversation,
                      openUrl = openUrl,
                      onCancelInsuranceClick = {
                        onCancelInsuranceClick(
                          CancelInsuranceData(
                            contractId = contract.id,
                          ),
                        )
                      },
                      isTerminated = contract.isTerminated,
                      contractHolderDisplayName = contract.contractHolderDisplayName,
                      contractHolderSSN = contract.contractHolderSSN,
                      priceToShow = cost?.monthlyNet,
                      showPriceInfoIcon = cost != null && (
                        cost.monthlyNet != cost.monthlyGross ||
                          contract.basePremium != cost.monthlyNet
                      ),
                      onInfoIconClick = {
                        if (priceInfoForBottomSheet != null) {
                          costBreakdownBottomSheetState.show(priceInfoForBottomSheet)
                        }
                      },
                      existingAddons = contract.existingAddons,
                      availableAddons = contract.availableAddons,
                      navigateToAddAddon = navigateToAddAddon,
                      navigateToRemoveAddon = navigateToRemoveAddon,
                      navigateToUpgradeAddon = navigateToUpgradeAddon,
                      chipIdState = contract.chipId,
                      onFillChipId = {
                        navigateToChipIdScreen(contract.id)
                      },
                      showPolicyHolderRow = contract.shouldShowInsuredPeople(),
                    )
                  }

                  1 -> {
                    CoverageTab(
                      contract.productVariant.insurableLimits,
                      contract.productVariant.perils,
                      contract.addons,
                    )
                  }

                  2 -> {
                    DocumentsTab(
                      documents = when (contract) {
                        is InsuranceContract.PendingInsuranceContract -> contract.productVariant.documents
                        is EstablishedInsuranceContract -> contract.getAllDocuments()
                      },
                      onDocumentClicked = openUrl,
                      addons = contract.addons,
                    )
                  }

                  else -> {}
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun <T> horizontalPagerSpringSpec(visibilityThreshold: T? = null) = spring(
  stiffness = Spring.StiffnessMediumLow,
  visibilityThreshold = visibilityThreshold,
)

@Composable
private fun EstablishedInsuranceContract.getAllDocuments(): List<InsuranceVariantDocument> = buildList {
  addAll(currentInsuranceAgreement.productVariant.documents)
  if (currentInsuranceAgreement.certificateUrl != null) {
    val certificate = InsuranceVariantDocument(
      stringResource(Res.string.MY_DOCUMENTS_INSURANCE_CERTIFICATE),
      url = currentInsuranceAgreement.certificateUrl,
      type = InsuranceVariantDocument.InsuranceDocumentType.PRE_SALE_INFO_EU_STANDARD,
    )
    add(certificate)
  }
}

@Composable
private fun PagerSelector(pagerState: PagerState, modifier: Modifier = Modifier) {
  HedvigTabRow(
    tabTitles = listOf(
      stringResource(Res.string.insurance_details_view_tab_1_title),
      stringResource(Res.string.insurance_details_view_tab_2_title),
      stringResource(Res.string.insurance_details_view_tab_3_title),
    ),
    tabRowState = rememberHedvigTabRowState(pagerState),
    selectIndicatorAnimationSpec = horizontalPagerSpringSpec(IntOffset.VisibilityThreshold),
    modifier = modifier.fillMaxWidth(),
    tabSize = Small,
    tabStyle = Filled,
  )
}

private fun InsuranceContract.shouldShowInsuredPeople(): Boolean {
  val allowsCoInsured = supportsEditCoInsured || supportsEditCoOwners
  val isException = productVariant.contractGroup == PAYMENT_PROTECTION
  return allowsCoInsured || isException
}

@HedvigPreview
@Composable
private fun PreviewContractDetailScreen() {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      ContractDetailScreen(
        uiState = Success(
          EstablishedInsuranceContract(
            "1",
            "Test123",
            tierName = "Premium",
            exposureDisplayName = "Test exposure",
            inceptionDate = LocalDate.fromEpochDays(200),
            terminationDate = LocalDate.fromEpochDays(400),
            currentInsuranceAgreement = InsuranceAgreement(
              activeFrom = LocalDate.fromEpochDays(240),
              activeTo = LocalDate.fromEpochDays(340),
              displayItems = listOf(),
              productVariant = ProductVariant(
                displayName = "Variant",
                contractGroup = RENTAL,
                contractType = SE_APARTMENT_RENT,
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
              creationCause = NEW_CONTRACT,
              addons = listOf(
                Addon(
                  AddonVariant(
                    termsVersion = "TRAVEL PLUS 60",
                    displayName = "Travel Plus 60",
                    product = "product",
                    documents = listOf(
                      InsuranceVariantDocument(
                        "Terms and conditions",
                        url = "irl",
                        type = InsuranceVariantDocument.InsuranceDocumentType.GENERAL_TERMS,
                      ),
                    ),
                    perils = listOf(),
                  ),
                  UiMoney(19.0, UiCurrencyCode.SEK),
                ),
              ),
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
            contractHolderDisplayName = "Hugo Linder",
            contractHolderSSN = "199101131093",
            supportsTierChange = true,
            supportsChangeMileage = false,
            existingAddons = emptyList(),
            availableAddons = emptyList(),
            chipId = ChipIdState.Missing,
            supportsTermination = true,
            supportsWithdrawal = false,
          ),
          true,
        ),
        initialTab = ContractDetailTab.Overview,
        imageLoader = rememberPreviewImageLoader(),
        retry = {},
        onEditCoInsuredClick = {},
        onEditCoOwnersClick = {},
        onChangeAddressClick = {},
        onCancelInsuranceClick = {
        },
        navigateUp = {},
        navigateBack = {},
        onNavigateToNewConversation = {},
        onMissingCoInsuredInfoClick = {},
        onMissingCoOwnersInfoClick = {},
        openUrl = {},
        onChangeTierClick = { _, _ -> },
        onChangeMileageClick = {},
        navigateToAddAddon = {},
        navigateToRemoveAddon = { _, _ -> },
        navigateToUpgradeAddon = { _, _ -> },
        navigateToChipIdScreen = {},
      )
    }
  }
}

@HedvigPreview
@Composable
private fun PreviewContractDetailScreenFailure() {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      ContractDetailScreen(
        uiState = ContractDetailsUiState.Error,
        initialTab = ContractDetailTab.Overview,
        imageLoader = rememberPreviewImageLoader(),
        retry = {},
        onEditCoInsuredClick = {},
        onEditCoOwnersClick = {},
        onChangeAddressClick = {},
        onCancelInsuranceClick = {
        },
        navigateUp = {},
        navigateBack = {},
        onNavigateToNewConversation = {},
        onMissingCoInsuredInfoClick = {},
        onMissingCoOwnersInfoClick = {},
        openUrl = {},
        onChangeTierClick = { _, _ -> },
        onChangeMileageClick = {},
        navigateToAddAddon = {},
        navigateToRemoveAddon = { _, _ -> },
        navigateToUpgradeAddon = { _, _ -> },
        navigateToChipIdScreen = {},
      )
    }
  }
}
