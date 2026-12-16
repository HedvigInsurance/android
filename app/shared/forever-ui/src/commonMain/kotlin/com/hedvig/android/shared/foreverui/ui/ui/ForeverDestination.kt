package com.hedvig.android.shared.foreverui.ui.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.datasource.CollectionPreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hedvig.android.compose.ui.withoutPlacement
import com.hedvig.android.core.uidata.UiCurrencyCode.SEK
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.design.system.hedvig.ButtonDefaults.ButtonSize.Large
import com.hedvig.android.design.system.hedvig.HedvigBigCard
import com.hedvig.android.design.system.hedvig.HedvigButton
import com.hedvig.android.design.system.hedvig.HedvigErrorSection
import com.hedvig.android.design.system.hedvig.HedvigShortMultiScreenPreview
import com.hedvig.android.design.system.hedvig.HedvigSnackbar
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTextButton
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.Icon
import com.hedvig.android.design.system.hedvig.IconButton
import com.hedvig.android.design.system.hedvig.NotificationDefaults.NotificationPriority
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.TopAppBarWithBack
import com.hedvig.android.design.system.hedvig.a11y.getDescription
import com.hedvig.android.design.system.hedvig.api.HedvigBottomSheetState
import com.hedvig.android.design.system.hedvig.icon.Copy
import com.hedvig.android.design.system.hedvig.icon.HedvigIcons
import com.hedvig.android.design.system.hedvig.icon.InfoOutline
import com.hedvig.android.design.system.hedvig.placeholder.hedvigPlaceholder
import com.hedvig.android.design.system.hedvig.placeholder.shimmer
import com.hedvig.android.design.system.hedvig.rememberHedvigBottomSheetState
import com.hedvig.android.placeholder.PlaceholderHighlight
import com.hedvig.android.pullrefresh.PullRefreshDefaults
import com.hedvig.android.pullrefresh.PullRefreshIndicator
import com.hedvig.android.pullrefresh.PullRefreshState
import com.hedvig.android.pullrefresh.pullRefresh
import com.hedvig.android.pullrefresh.rememberPullRefreshState
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage
import com.hedvig.android.shared.foreverui.ui.data.ForeverData
import com.hedvig.android.shared.foreverui.ui.data.Referral
import com.hedvig.android.shared.foreverui.ui.data.ReferralState
import com.hedvig.android.shared.foreverui.ui.data.ReferralState.ACTIVE
import com.hedvig.android.shared.foreverui.ui.data.ReferredByInfo
import com.hedvig.android.shared.foreverui.ui.ui.ForeverUiState.Loading
import com.hedvig.android.shared.foreverui.ui.ui.ForeverUiState.Success
import hedvig.resources.FOREVER_TAB_MONTHLY_DISCOUNT
import hedvig.resources.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION
import hedvig.resources.REFERRALS_INFO_BUTTON_CONTENT_DESCRIPTION
import hedvig.resources.REFERRAL_SMS_MESSAGE
import hedvig.resources.Res
import hedvig.resources.TAB_REFERRALS_TITLE
import hedvig.resources.TALKBACK_YOUR_REFERRAL_DISCOUNT
import hedvig.resources.referrals_change_change_code
import hedvig.resources.referrals_change_code_changed
import hedvig.resources.referrals_empty_body
import hedvig.resources.referrals_empty_code_headline
import hedvig.resources.referrals_empty_share_code_button
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource

/**
 * [navigateUp] is set when Forever is shown as a page under the Spara tab: it then gets a back arrow and no pie chart,
 * since the savings overview lives on Spara.
 */
@Composable
fun ForeverDestination(viewModel: ForeverViewModel, openUrl: (String) -> Unit, navigateUp: (() -> Unit)? = null) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val shareText = rememberShareHandler()
  val coroutineScope = rememberCoroutineScope()
  val resourceEnvironment = rememberResourceEnvironment()
  ForeverScreen(
    uiState = uiState,
    navigateUp = navigateUp,
    reload = { viewModel.emit(ForeverEvent.RetryLoadReferralData) },
    openUrl = openUrl,
    onSubmitCode = { viewModel.emit(ForeverEvent.SubmitNewReferralCode(it)) },
    showedReferralCodeSubmissionError = { viewModel.emit(ForeverEvent.ShowedReferralCodeSubmissionError) },
    showedReferralCodeSuccessfulChangeMessage = {
      viewModel.emit(ForeverEvent.ShowedReferralCodeSuccessfulChangeMessage)
    },
    onShareCodeClick = { code: String, incentive: UiMoney ->
      coroutineScope.launch {
        val string = getString(
          resourceEnvironment,
          Res.string.REFERRAL_SMS_MESSAGE,
          incentive.toString(),
          viewModel.referralShareUrl(code),
        )
        shareText(string)
      }
    },
  )
}

@Composable
private fun ForeverScreen(
  uiState: ForeverUiState,
  navigateUp: (() -> Unit)?,
  reload: () -> Unit,
  openUrl: (String) -> Unit,
  onSubmitCode: (String) -> Unit,
  showedReferralCodeSubmissionError: () -> Unit,
  showedReferralCodeSuccessfulChangeMessage: () -> Unit,
  onShareCodeClick: (String, UiMoney) -> Unit,
) {
  val systemBarInsetTopDp = with(LocalDensity.current) {
    WindowInsets.systemBars.getTop(this).toDp()
  }
  val pullRefreshState = rememberPullRefreshState(
    refreshing = (uiState as? Success)?.reloading == true,
    onRefresh = reload,
    refreshingOffset = PullRefreshDefaults.RefreshingOffset + systemBarInsetTopDp,
  )
  Column(Modifier.fillMaxSize()) {
    AnimatedContent(
      targetState = uiState,
      label = "forever_ui_state",
      transitionSpec = { fadeIn() togetherWith fadeOut() },
      contentKey = { uiState ->
        when (uiState) {
          ForeverUiState.Error -> "Error"
          Loading -> "Loading"
          is Success -> "Success"
        }
      },
    ) { uiStateAnimated ->
      when (uiStateAnimated) {
        ForeverUiState.Error -> {
          Column(Modifier.fillMaxSize()) {
            if (navigateUp != null) {
              TopAppBarWithBack(onClick = navigateUp, title = stringResource(Res.string.TAB_REFERRALS_TITLE))
            }
            HedvigErrorSection(
              onButtonClick = reload,
              modifier = Modifier.weight(1f),
            )
          }
        }

        Loading -> {
          LoadingForeverContent(navigateUp)
        }

        is Success -> {
          ForeverContent(
            uiState = uiStateAnimated,
            navigateUp = navigateUp,
            pullRefreshState = pullRefreshState,
            openUrl = openUrl,
            onShareCodeClick = onShareCodeClick,
            onSubmitCode = onSubmitCode,
            showedReferralCodeSubmissionError = showedReferralCodeSubmissionError,
            showedReferralCodeSuccessfulChangeMessage = showedReferralCodeSuccessfulChangeMessage,
          )
        }
      }
    }
  }
}

@Composable
internal fun LoadingForeverContent(navigateUp: (() -> Unit)? = null) {
  Column(
    Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
  ) {
    if (navigateUp != null) {
      TopAppBarWithBack(onClick = navigateUp, title = stringResource(Res.string.TAB_REFERRALS_TITLE))
      Spacer(Modifier.weight(1f))
      return@Column
    }
    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
    Row(
      horizontalArrangement = Arrangement.SpaceBetween,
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
        text = stringResource(Res.string.TAB_REFERRALS_TITLE),
        style = HedvigTheme.typography.headlineSmall,
      )
    }
    Spacer(Modifier.height(16.dp))
    HedvigText(
      text = "-",
      textAlign = TextAlign.Center,
      color = HedvigTheme.colorScheme.textSecondary,
      modifier = Modifier
        .withoutPlacement()
        .fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))
    DiscountPieChart(
      totalPrice = 0f,
      totalExistingDiscount = 0f,
      incentive = 0f,
      modifier = Modifier
        .padding(horizontal = 16.dp)
        .fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .clip(CircleShape)
        .size(215.dp)
        .hedvigPlaceholder(
          visible = true,
          shape = CircleShape,
          highlight = PlaceholderHighlight.shimmer(),
        ),
    )
    Spacer(Modifier.weight(1f))
  }
}

@Composable
internal fun ForeverContent(
  uiState: Success,
  navigateUp: (() -> Unit)?,
  pullRefreshState: PullRefreshState,
  openUrl: (String) -> Unit,
  onShareCodeClick: (code: String, incentive: UiMoney) -> Unit,
  onSubmitCode: (String) -> Unit,
  showedReferralCodeSubmissionError: () -> Unit,
  showedReferralCodeSuccessfulChangeMessage: () -> Unit,
) {
  LaunchedEffect(uiState.showReferralCodeSuccessfullyChangedMessage) {
    if (uiState.showReferralCodeSuccessfullyChangedMessage) {
      delay(3.seconds)
      showedReferralCodeSuccessfulChangeMessage()
    }
  }

  val referralCodeBottomSheetState = rememberHedvigBottomSheetState<String>()
  EditCodeBottomSheet(
    sheetState = referralCodeBottomSheetState,
    referralCodeUpdateError = uiState.referralCodeErrorMessage,
    showedReferralCodeSubmissionError = showedReferralCodeSubmissionError,
    referralCodeSuccessfullyChanged = uiState.showReferralCodeSuccessfullyChangedMessage,
    onSubmitCode = onSubmitCode,
    isLoading = uiState.referralCodeLoading,
  )

  val referralExplanationBottomSheetState = rememberHedvigBottomSheetState<UiMoney>()
  ForeverExplanationBottomSheet(referralExplanationBottomSheetState)
  Box(Modifier.fillMaxSize()) {
    ForeverScrollableContent(
      uiState = uiState,
      navigateUp = navigateUp,
      pullRefreshState = pullRefreshState,
      referralExplanationBottomSheetState = referralExplanationBottomSheetState,
      referralCodeBottomSheetState = referralCodeBottomSheetState,
      openUrl = openUrl,
      onShareCodeClick = onShareCodeClick,
      modifier = Modifier.matchParentSize(),
    )
    PullRefreshIndicator(
      refreshing = uiState.reloading == true,
      state = pullRefreshState,
      scale = true,
      modifier = Modifier.align(Alignment.TopCenter),
    )
    HedvigSnackbar(
      snackbarText = stringResource(Res.string.referrals_change_code_changed),
      showSnackbar = uiState.showReferralCodeSuccessfullyChangedMessage,
      showedSnackbar = showedReferralCodeSuccessfulChangeMessage,
      priority = NotificationPriority.Info,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(16.dp),
    )
  }
}

@Composable
private fun ForeverScrollableContent(
  uiState: Success,
  navigateUp: (() -> Unit)?,
  pullRefreshState: PullRefreshState,
  referralExplanationBottomSheetState: HedvigBottomSheetState<UiMoney>,
  referralCodeBottomSheetState: HedvigBottomSheetState<String>,
  openUrl: (String) -> Unit,
  onShareCodeClick: (code: String, incentive: UiMoney) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier
      .pullRefresh(pullRefreshState)
      .verticalScroll(rememberScrollState())
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
  ) {
    if (navigateUp != null) {
      TopAppBarWithBack(onClick = navigateUp, title = stringResource(Res.string.TAB_REFERRALS_TITLE))
    } else {
      Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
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
          text = stringResource(Res.string.TAB_REFERRALS_TITLE),
          style = HedvigTheme.typography.headlineSmall,
        )
        if (uiState.foreverData?.incentive != null) {
          IconButton(
            onClick = { referralExplanationBottomSheetState.show(uiState.foreverData.incentive) },
            modifier = Modifier.size(40.dp),
          ) {
            Icon(
              imageVector = HedvigIcons.InfoOutline,
              contentDescription = stringResource(Res.string.REFERRALS_INFO_BUTTON_CONTENT_DESCRIPTION),
              modifier = Modifier.size(24.dp),
            )
          }
        }
      }
    }
    ForeverCampaignMessageCards(
      messages = uiState.campaignMessages,
      openUrl = openUrl,
      modifier = Modifier.padding(horizontal = 16.dp),
    )
    val discount = uiState.foreverData?.currentDiscount
    if (discount != null) {
      val yourDiscountDescription = stringResource(Res.string.TALKBACK_YOUR_REFERRAL_DISCOUNT)
      val discountUiMoneyDescription = discount.getDescription()
      Spacer(Modifier.height(16.dp))
      HedvigText(
        text = discount.toDiscountText(),
        textAlign = TextAlign.Center,
        color = HedvigTheme.colorScheme.textSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .semantics {
            contentDescription = yourDiscountDescription + discountUiMoneyDescription
          },
      )
    }
    if (navigateUp == null) {
      Spacer(Modifier.height(16.dp))
      DiscountPieChart(
        totalPrice = uiState.foreverData?.currentGrossCost?.amount?.toFloat() ?: 0f,
        totalExistingDiscount = uiState.foreverData?.currentDiscount?.amount?.toFloat() ?: 0f,
        incentive = uiState.foreverData?.incentive?.amount?.toFloat() ?: 0f,
        modifier = Modifier
          .padding(horizontal = 16.dp)
          .fillMaxWidth()
          .wrapContentWidth(Alignment.CenterHorizontally),
      )
    }
    Spacer(Modifier.height(24.dp))
    val noReferrals = uiState.foreverData?.referrals?.isEmpty() == true &&
      uiState.foreverData.referredBy == null
    if (noReferrals && uiState.foreverData.incentive != null) {
      HedvigText(
        text = stringResource(
          Res.string.referrals_empty_body,
          uiState.foreverData.incentive.toString(),
        ),
        style = HedvigTheme.typography.bodySmall.copy(
          textAlign = TextAlign.Center,
          lineBreak = LineBreak.Heading,
        ),
        color = HedvigTheme.colorScheme.textSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
      )
    } else {
      HedvigText(
        text = stringResource(Res.string.FOREVER_TAB_MONTHLY_DISCOUNT),
        textAlign = TextAlign.Center,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
      )
      val discountValue = uiState.foreverData?.currentDiscount
        ?: UiMoney(0.0, uiState.foreverData?.currentGrossCost?.currencyCode ?: SEK)
      val discountText = stringResource(
        Res.string.OFFER_COST_AND_PREMIUM_PERIOD_ABBREVIATION,
        discountValue.toDiscountText(),
      )
      HedvigText(
        text = discountText,
        textAlign = TextAlign.Center,
        color = HedvigTheme.colorScheme.textSecondary,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    Spacer(Modifier.weight(1f))
    if (uiState.foreverData?.campaignCode != null) {
      Spacer(Modifier.height(16.dp))
      ReferralCodeCard(
        campaignCode = uiState.foreverData.campaignCode,
        modifier = Modifier.padding(horizontal = 16.dp),
      )
    }
    if (uiState.foreverData?.incentive != null && uiState.foreverData.campaignCode != null) {
      Spacer(Modifier.height(16.dp))
      HedvigButton(
        text = stringResource(Res.string.referrals_empty_share_code_button),
        enabled = true,
        onClick = {
          onShareCodeClick(
            uiState.foreverData.campaignCode,
            uiState.foreverData.incentive,
          )
        },
        modifier = Modifier
          .padding(horizontal = 16.dp)
          .fillMaxWidth(),
      )
      Spacer(Modifier.height(8.dp))
      HedvigTextButton(
        text = stringResource(Res.string.referrals_change_change_code),
        onClick = { referralCodeBottomSheetState.show(uiState.foreverData.campaignCode) },
        buttonSize = Large,
        modifier = Modifier
          .padding(horizontal = 16.dp)
          .fillMaxWidth(),
      )
    }
    if (uiState.foreverData?.referrals?.isNotEmpty() == true || uiState.foreverData?.referredBy != null) {
      Spacer(Modifier.height(16.dp))
      ReferralList(
        referrals = uiState.foreverData.referrals,
        referredByInfo = uiState.foreverData.referredBy,
        grossPriceAmount = uiState.foreverData.currentGrossCost,
        currentNetAmount = uiState.foreverData.currentNetCost,
        modifier = Modifier.padding(horizontal = 16.dp),
      )
    }
    Spacer(Modifier.height(16.dp))
    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
  }
}

@Composable
internal fun ReferralCodeCard(campaignCode: String, modifier: Modifier = Modifier) {
  val copyToClipboard = rememberCopyToClipboard()
  HedvigBigCard(
    onClick = {
      copyToClipboard(campaignCode)
    },
    enabled = true,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .heightIn(min = 72.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
      Column {
        HedvigText(
          text = stringResource(Res.string.referrals_empty_code_headline),
          style = HedvigTheme.typography.label.copy(color = HedvigTheme.colorScheme.textSecondary),
        )
        HedvigText(
          text = campaignCode,
          style = HedvigTheme.typography.headlineSmall,
        )
      }
      Spacer(modifier = Modifier.weight(1f))
      Icon(
        imageVector = HedvigIcons.Copy,
        contentDescription = "Copy",
        modifier = Modifier
          .align(Alignment.Bottom)
          .padding(bottom = 8.dp),
      )
    }
  }
}

@HedvigShortMultiScreenPreview
@Composable
private fun PreviewForeverContent(
  @PreviewParameter(ForeverUiStateProvider::class) foreverUiState: ForeverUiState,
) {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      ForeverScreen(
        foreverUiState,
        navigateUp = null,
        onShareCodeClick = { _, _ -> },
        reload = {},
        openUrl = {},
        onSubmitCode = {},
        showedReferralCodeSubmissionError = {},
        showedReferralCodeSuccessfulChangeMessage = {},
      )
    }
  }
}

private class ForeverUiStateProvider : CollectionPreviewParameterProvider<ForeverUiState>(
  listOf(
    ForeverUiState.Error,
    Success(
      foreverData = ForeverData(
        referredBy = ReferredByInfo(
          name = "Sladan",
          state = ACTIVE,
          activeDiscount = UiMoney(10.0, SEK),
        ),
        referrals = listOf(
          Referral("Name#1", ACTIVE, UiMoney(10.0, SEK)),
          Referral("Name#2", ReferralState.IN_PROGRESS, null),
          Referral("Name#3", ReferralState.TERMINATED, null),
          Referral("Name#4", ReferralState.TERMINATED, null),
          Referral("Name#5", ReferralState.TERMINATED, null),
          Referral("Name#6", ReferralState.TERMINATED, null),
          Referral("Name#7", ReferralState.TERMINATED, null),
        ),
        campaignCode = "HEDV1G",
        incentive = null,
        currentNetCost = null,
        currentDiscount = null,
        currentGrossCost = null,
      ),
      referralCodeLoading = false,
      referralCodeErrorMessage = null,
      reloading = false,
      showReferralCodeSuccessfullyChangedMessage = true,
    ),
    Success(
      foreverData = ForeverData(
        referredBy = ReferredByInfo(
          name = "Sladan",
          state = ReferralState.TERMINATED,
          activeDiscount = null,
        ),
        referrals = listOf(),
        campaignCode = "HEDV1G",
        incentive = null,
        currentNetCost = null,
        currentDiscount = null,
        currentGrossCost = null,
      ),
      referralCodeLoading = false,
      referralCodeErrorMessage = null,
      reloading = false,
      showReferralCodeSuccessfullyChangedMessage = true,
    ),
    Success(
      foreverData = ForeverData(
        referredBy = null,
        referrals = listOf(
          Referral("Name#1", ACTIVE, UiMoney(10.0, SEK)),
          Referral("Name#2", ReferralState.IN_PROGRESS, null),
          Referral("Name#3", ReferralState.TERMINATED, null),
          Referral("Name#4", ReferralState.TERMINATED, null),
          Referral("Name#5", ReferralState.TERMINATED, null),
          Referral("Name#6", ReferralState.TERMINATED, null),
          Referral("Name#7", ReferralState.TERMINATED, null),
        ),
        campaignCode = "HEDV1G",
        incentive = null,
        currentNetCost = null,
        currentDiscount = null,
        currentGrossCost = null,
      ),
      referralCodeLoading = false,
      referralCodeErrorMessage = null,
      reloading = false,
      showReferralCodeSuccessfullyChangedMessage = true,
    ),
    Success(
      foreverData = ForeverData(
        referrals = emptyList(),
        referredBy = null,
        campaignCode = "HEDV1G",
        incentive = UiMoney(10.0, SEK),
        currentNetCost = UiMoney(80.0, SEK),
        currentDiscount = UiMoney(20.0, SEK),
        currentGrossCost = UiMoney(100.0, SEK),
      ),
      referralCodeLoading = false,
      referralCodeErrorMessage = null,
      reloading = false,
      showReferralCodeSuccessfullyChangedMessage = true,
    ),
    campaignPreviewState(
      ForeverCampaignMessage(
        id = "with-button",
        message = "Invite a friend before 31 December and you both get double the discount.",
        link = ForeverCampaignMessage.Link(url = "https://www.hedvig.com", buttonText = "Read more"),
      ),
    ),
    campaignPreviewState(
      ForeverCampaignMessage(
        id = "without-button",
        message = "Invite a friend before 31 December and you both get double the discount.",
        link = null,
      ),
    ),
    campaignPreviewState(
      ForeverCampaignMessage(
        id = "long",
        message = "For a limited time, every friend who signs up with your code gives you both a doubled monthly " +
          "discount for a whole year. The offer applies to home, car, pet and accident insurance, and it stacks " +
          "with the discounts you already have, so the more friends you invite the less you pay.",
        link = ForeverCampaignMessage.Link(url = "https://www.hedvig.com", buttonText = "Read the full terms"),
      ),
      ForeverCampaignMessage(
        id = "second",
        message = "Your friends also get their first month for free.",
        link = null,
      ),
    ),
    Loading,
  ),
)

private fun campaignPreviewState(vararg campaignMessages: ForeverCampaignMessage) = Success(
  foreverData = ForeverData(
    referrals = emptyList(),
    referredBy = null,
    campaignCode = "HEDV1G",
    incentive = UiMoney(10.0, SEK),
    currentNetCost = UiMoney(80.0, SEK),
    currentDiscount = UiMoney(20.0, SEK),
    currentGrossCost = UiMoney(100.0, SEK),
  ),
  referralCodeLoading = false,
  referralCodeErrorMessage = null,
  reloading = false,
  showReferralCodeSuccessfullyChangedMessage = false,
  campaignMessages = campaignMessages.toList(),
)
