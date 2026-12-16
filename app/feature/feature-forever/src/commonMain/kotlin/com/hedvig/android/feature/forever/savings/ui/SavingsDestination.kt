package com.hedvig.android.feature.forever.savings.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import com.hedvig.android.core.uidata.UiCurrencyCode.SEK
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.crosssells.CrossSellBottomSheet
import com.hedvig.android.crosssells.CrossSellSheetData
import com.hedvig.android.data.contract.CrossSell
import com.hedvig.android.design.system.hedvig.ButtonDefaults.ButtonSize
import com.hedvig.android.design.system.hedvig.ButtonDefaults.ButtonStyle
import com.hedvig.android.design.system.hedvig.HedvigButton
import com.hedvig.android.design.system.hedvig.HedvigCard
import com.hedvig.android.design.system.hedvig.HedvigErrorSection
import com.hedvig.android.design.system.hedvig.HedvigFullScreenCenterAlignedProgressDebounced
import com.hedvig.android.design.system.hedvig.HedvigNotificationCard
import com.hedvig.android.design.system.hedvig.HedvigPreview
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.HighlightLabel
import com.hedvig.android.design.system.hedvig.HighlightLabelDefaults.HighLightSize
import com.hedvig.android.design.system.hedvig.HighlightLabelDefaults.HighlightColor
import com.hedvig.android.design.system.hedvig.HighlightLabelDefaults.HighlightShade
import com.hedvig.android.design.system.hedvig.HorizontalItemsWithMaximumSpaceTaken
import com.hedvig.android.design.system.hedvig.NotificationDefaults.NotificationPriority
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.rememberHedvigBottomSheetState
import com.hedvig.android.design.system.hedvig.rememberPreviewImageLoader
import com.hedvig.android.feature.forever.savings.data.BundleState
import com.hedvig.android.feature.forever.savings.data.CampaignRow
import com.hedvig.android.feature.forever.savings.data.SavingsOverview
import com.hedvig.android.shared.foreverui.ui.ui.ForeverCampaignMessageCards
import hedvig.resources.DISCOUNTS_LABEL_ACTIVE
import hedvig.resources.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION
import hedvig.resources.Res
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SavingsDestination(
  viewModel: SavingsViewModel,
  imageLoader: ImageLoader,
  openUrl: (String) -> Unit,
  openCrossSellUrl: (String) -> Boolean,
  navigateToForeverPage: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  LifecycleResumeEffect(viewModel) {
    viewModel.emit(SavingsEvent.Reload)
    onPauseOrDispose {}
  }
  SavingsScreen(
    uiState = uiState,
    imageLoader = imageLoader,
    retry = { viewModel.emit(SavingsEvent.Retry) },
    openUrl = openUrl,
    onBundleCardClick = { viewModel.emit(SavingsEvent.BundleCardClicked) },
    onCrossSellShown = { offerId, offerUrl -> viewModel.emit(SavingsEvent.CrossSellShown(offerId, offerUrl)) },
    onCrossSellClick = { crossSell ->
      if (openCrossSellUrl(crossSell.storeUrl)) {
        viewModel.emit(SavingsEvent.CrossSellClicked(crossSell.id, crossSell.storeUrl))
      }
    },
    onInviteCardClick = {
      viewModel.emit(SavingsEvent.InviteCardClicked)
      navigateToForeverPage()
    },
  )
}

@Composable
private fun SavingsScreen(
  uiState: SavingsUiState,
  imageLoader: ImageLoader,
  retry: () -> Unit,
  openUrl: (String) -> Unit,
  onBundleCardClick: () -> Unit,
  onCrossSellShown: (offerId: String, offerUrl: String) -> Unit,
  onCrossSellClick: (CrossSell) -> Unit,
  onInviteCardClick: () -> Unit,
) {
  Surface(color = HedvigTheme.colorScheme.backgroundPrimary, modifier = Modifier.fillMaxSize()) {
    when (uiState) {
      SavingsUiState.Loading -> HedvigFullScreenCenterAlignedProgressDebounced()

      SavingsUiState.Error -> HedvigErrorSection(onButtonClick = retry, modifier = Modifier.fillMaxSize())

      is SavingsUiState.Content -> SavingsContent(
        uiState = uiState,
        imageLoader = imageLoader,
        openUrl = openUrl,
        onBundleCardClick = onBundleCardClick,
        onCrossSellShown = onCrossSellShown,
        onCrossSellClick = onCrossSellClick,
        onInviteCardClick = onInviteCardClick,
      )
    }
  }
}

@Composable
private fun SavingsContent(
  uiState: SavingsUiState.Content,
  imageLoader: ImageLoader,
  openUrl: (String) -> Unit,
  onBundleCardClick: () -> Unit,
  onCrossSellShown: (offerId: String, offerUrl: String) -> Unit,
  onCrossSellClick: (CrossSell) -> Unit,
  onInviteCardClick: () -> Unit,
) {
  val crossSellSheetState = rememberHedvigBottomSheetState<CrossSellSheetData>()
  CrossSellBottomSheet(
    state = crossSellSheetState,
    onCrossSellShown = onCrossSellShown,
    onCrossSellClick = onCrossSellClick,
    onRecommendedAddonClick = {},
    onAddonClick = {},
    imageLoader = imageLoader,
  )
  val overview = uiState.overview
  Column(
    Modifier
      .verticalScroll(rememberScrollState())
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
      .padding(horizontal = 16.dp),
  ) {
    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
    HedvigText(
      text = savingsTabTitle(),
      style = HedvigTheme.typography.headlineSmall,
      modifier = Modifier
        .height(64.dp)
        .padding(top = 16.dp)
        .semantics { heading() },
    )
    ForeverCampaignMessageCards(messages = uiState.campaignMessages, openUrl = openUrl)
    Spacer(Modifier.height(32.dp))
    SavingsHeadline(overview)
    Spacer(Modifier.height(32.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      SavingsBreakdown(overview)
      val bundleCard = @Composable {
        BundleCard(
          bundle = overview.bundle,
          hasCrossSells = uiState.crossSells != null,
          onButtonClick = {
            onBundleCardClick()
            uiState.crossSells?.let { crossSellSheetState.show(it) }
          },
        )
      }
      val inviteCard = @Composable { InviteCard(overview.perFriendDiscount, onInviteCardClick) }
      if (overview.inviteCardFirst) {
        inviteCard()
        bundleCard()
      } else {
        bundleCard()
        inviteCard()
      }
      if (overview.yearlyTotal != null) {
        HedvigNotificationCard(
          // TODO: Add "Discounts are deducted automatically. You see them on every charge under Payments. The yearly
          //  amount is based on your discounts today and can change, for example when an insurance renews." /
          //  "Rabatterna dras automatiskt. Du ser dem på varje dragning under Betalningar. Årsbeloppet bygger på dina
          //  rabatter idag och kan ändras, till exempel när en försäkring förnyas." to Lokalise
          message = "Discounts are deducted automatically. You see them on every charge under Payments. " +
            "The yearly amount is based on your discounts today and can change, for example when an insurance renews.",
          priority = NotificationPriority.InfoInline,
        )
      }
    }
    Spacer(Modifier.height(16.dp))
    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
  }
}

@Composable
private fun SavingsHeadline(overview: SavingsOverview) {
  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
    // TODO: Add "You save" / "Du sparar" to Lokalise
    HedvigText(
      text = "You save",
      style = HedvigTheme.typography.displaySmall,
      color = HedvigTheme.colorScheme.textSecondary,
      textAlign = TextAlign.Center,
    )
    HedvigText(
      text = overview.monthlyTotal.perMonth(),
      style = HedvigTheme.typography.displaySmall,
      textAlign = TextAlign.Center,
    )
    if (overview.yearlyTotal != null) {
      Spacer(Modifier.height(16.dp))
      // TODO: Add "%1$s per year" / "%1$s per år" to Lokalise
      HighlightLabel(
        labelText = "${overview.yearlyTotal.rounded()} per year",
        size = HighLightSize.Small,
        color = HighlightColor.Green(HighlightShade.LIGHT),
      )
    }
  }
}

@Composable
private fun SavingsBreakdown(overview: SavingsOverview) {
  val bundle = overview.bundle as? BundleState.Active
  val showFriends = overview.friendCount > 0
  if (bundle == null && !showFriends && overview.campaigns.isEmpty()) return
  HedvigCard(modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      // TODO: Add "Bundle discount" / "Samlingsrabatt" and "Friend discount, %1$d friends" /
      //  "Vänrabatt, %1$d vänner" to Lokalise
      val bundleRow = @Composable {
        if (bundle != null) {
          BreakdownRow(HedvigTheme.colorScheme.signalGreenElement, "Bundle discount", bundle.monthly.perMonth())
        }
      }
      val friendsRow = @Composable {
        if (showFriends) {
          BreakdownRow(
            dotColor = HedvigTheme.colorScheme.signalBlueElement,
            label = "Friend discount, ${overview.friendCount} " + if (overview.friendCount ==
              1
            ) {
              "friend"
            } else {
              "friends"
            },
            amount = overview.friendsMonthly.perMonth(),
          )
        }
      }
      if (overview.inviteCardFirst) {
        friendsRow()
        bundleRow()
      } else {
        bundleRow()
        friendsRow()
      }
      for (campaign in overview.campaigns) {
        CampaignDiscountRow(campaign)
      }
    }
  }
}

@Composable
private fun BreakdownRow(dotColor: Color, label: String, amount: String) {
  HorizontalItemsWithMaximumSpaceTaken(
    startSlot = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(dotColor, CircleShape))
        Spacer(Modifier.size(8.dp))
        HedvigText(label)
      }
    },
    endSlot = {
      HedvigText(
        text = amount,
        color = HedvigTheme.colorScheme.textSecondary,
        textAlign = TextAlign.End,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    spaceBetween = 8.dp,
  )
}

/** A time-limited discount, listed for information. It is never part of the amounts above it. */
@Composable
private fun CampaignDiscountRow(campaign: CampaignRow) {
  HorizontalItemsWithMaximumSpaceTaken(
    startSlot = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(HedvigTheme.colorScheme.fillTertiary, CircleShape))
        Spacer(Modifier.size(8.dp))
        HedvigText(campaign.description)
      }
    },
    endSlot = {
      HedvigText(
        text = campaign.statusDescription,
        color = HedvigTheme.colorScheme.textSecondary,
        textAlign = TextAlign.End,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    spaceBetween = 8.dp,
  )
}

@Composable
private fun BundleCard(bundle: BundleState, hasCrossSells: Boolean, onButtonClick: () -> Unit) {
  HedvigCard(modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp)) {
      HorizontalItemsWithMaximumSpaceTaken(
        startSlot = {
          Column {
            // TODO: Add "Bundle discount" / "Samlingsrabatt" and "15% off when you have 2+ insurances" /
            //  "15% när du har 2+ försäkringar" to Lokalise
            HedvigText("Bundle discount")
            HedvigText(
              text = (bundle as? BundleState.Pending)?.explanation ?: "15% off when you have 2+ insurances",
              style = HedvigTheme.typography.label,
              color = HedvigTheme.colorScheme.textSecondary,
            )
          }
        },
        endSlot = {
          Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            when (bundle) {
              is BundleState.Active -> {
                HighlightLabel(
                  labelText = stringResource(Res.string.DISCOUNTS_LABEL_ACTIVE),
                  size = HighLightSize.Small,
                  color = HighlightColor.Green(HighlightShade.LIGHT),
                )
              }

              // TODO: Add "On its way" / "På väg" to Lokalise
              is BundleState.Pending -> {
                HighlightLabel(
                  labelText = "On its way",
                  size = HighLightSize.Small,
                  color = HighlightColor.Amber(HighlightShade.LIGHT),
                )
              }

              BundleState.None -> {}
            }
          }
        },
        spaceBetween = 8.dp,
      )
      if (hasCrossSells) {
        Spacer(Modifier.height(16.dp))
        HedvigButton(
          // TODO: Add "Explore insurances" / "Utforska försäkringar" and "See more insurances" /
          //  "Se fler försäkringar" to Lokalise
          text = if (bundle == BundleState.None) "Explore insurances" else "See more insurances",
          onClick = onButtonClick,
          enabled = true,
          buttonStyle = ButtonStyle.Secondary,
          buttonSize = ButtonSize.Medium,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun InviteCard(perFriendDiscount: UiMoney?, onClick: () -> Unit) {
  HedvigCard(modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp)) {
      // TODO: Add "Invite friends" / "Bjud in vänner" and "%1$s for every friend with Forever" /
      //  "%1$s för varje vän med Forever" to Lokalise
      HedvigText("Invite friends")
      if (perFriendDiscount != null) {
        HedvigText(
          text = "${perFriendDiscount.perMonth()} for every friend with Forever",
          style = HedvigTheme.typography.label,
          color = HedvigTheme.colorScheme.textSecondary,
        )
      }
      Spacer(Modifier.height(16.dp))
      HedvigButton(
        // TODO: Add "Read more" / "Läs mer" to Lokalise
        text = "Read more",
        onClick = onClick,
        enabled = true,
        buttonSize = ButtonSize.Medium,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun UiMoney.perMonth(): String = stringResource(
  Res.string.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION,
  rounded().toString(),
)

private fun UiMoney.rounded(): UiMoney = copy(amount = kotlin.math.round(amount))

@HedvigPreview
@Composable
private fun PreviewSavingsContent(
  @PreviewParameter(SavingsOverviewProvider::class) overview: SavingsOverview,
) {
  HedvigTheme {
    SavingsScreen(
      uiState = SavingsUiState.Content(overview, emptyList(), crossSells = null),
      imageLoader = rememberPreviewImageLoader(),
      retry = {},
      openUrl = {},
      onBundleCardClick = {},
      onCrossSellShown = { _, _ -> },
      onCrossSellClick = {},
      onInviteCardClick = {},
    )
  }
}

private class SavingsOverviewProvider : PreviewParameterProvider<SavingsOverview> {
  private fun sek(amount: Int) = UiMoney(amount.toDouble(), SEK)

  private val nothing = SavingsOverview(
    monthlyTotal = sek(0),
    yearlyTotal = null,
    bundle = BundleState.None,
    friendsMonthly = sek(0),
    friendCount = 0,
    perFriendDiscount = sek(10),
    campaigns = emptyList(),
    inviteCardFirst = false,
  )

  override val values = sequenceOf(
    nothing,
    nothing.copy(monthlyTotal = sek(30), yearlyTotal = sek(360), friendsMonthly = sek(30), friendCount = 3),
    nothing.copy(
      monthlyTotal = sek(137),
      yearlyTotal = sek(1644),
      bundle = BundleState.Active(sek(107)),
      friendsMonthly = sek(30),
      friendCount = 3,
      inviteCardFirst = true,
    ),
    nothing.copy(
      bundle = BundleState.Pending("Your bundle discount starts when your new insurance starts"),
      campaigns = listOf(CampaignRow("50% student discount", "Valid until 31 Mar 2027")),
      inviteCardFirst = true,
    ),
  )
}
