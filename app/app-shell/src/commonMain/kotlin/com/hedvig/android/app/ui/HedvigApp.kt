package com.hedvig.android.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import coil3.ImageLoader
import com.hedvig.android.app.AppHost
import com.hedvig.android.app.GlobalHedvigSnackBar
import com.hedvig.android.app.crosssell.GetMemberAuthorizationCodeUseCase
import com.hedvig.android.app.navigation.BackstackController
import com.hedvig.android.app.navigation.CurrentDestinationHolder
import com.hedvig.android.app.navigation.ScreenParameterExtractor
import com.hedvig.android.app.navigation.hedvigEntryProvider
import com.hedvig.android.app.navigation.screenName
import com.hedvig.android.app.navigation.shouldFadeThrough
import com.hedvig.android.app.navigation.withHedvigContentKeys
import com.hedvig.android.app.urihandler.AuthorizationCodeUriHandler
import com.hedvig.android.app.urihandler.DeepLinkFirstUriHandler
import com.hedvig.android.app.urihandler.openRecommendedAddon
import com.hedvig.android.auth.AuthStatus
import com.hedvig.android.auth.AuthTokenService
import com.hedvig.android.auth.LogoutUseCase
import com.hedvig.android.auth.MemberIdService
import com.hedvig.android.compose.ui.LocalSharedTransitionScope
import com.hedvig.android.core.appreview.WaitUntilAppReviewDialogShouldBeOpenedUseCase
import com.hedvig.android.core.buildconstants.HedvigBuildConstants
import com.hedvig.android.core.demomode.DemoManager
import com.hedvig.android.core.tracking.EventTrackingClient
import com.hedvig.android.data.addons.data.AddonBannerSource
import com.hedvig.android.data.settings.datastore.SettingsDataStore
import com.hedvig.android.design.system.hedvig.DemoModeLabel
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.motion.MotionDefaults
import com.hedvig.android.design.system.hedvig.rememberGlobalSnackBarState
import com.hedvig.android.experiments.ExperimentProvider
import com.hedvig.android.experiments.SavingsTabExperiment
import com.hedvig.android.feature.addon.purchase.navigation.AddonPurchaseKey
import com.hedvig.android.feature.cross.sell.sheet.CrossSellSheet
import com.hedvig.android.feature.home.home.navigation.HomeKey
import com.hedvig.android.feature.onboarding.data.ResetOnboardingSeenUseCase
import com.hedvig.android.feature.onboarding.gate.OnboardingGate
import com.hedvig.android.feature.onboarding.navigation.OnboardingKey
import com.hedvig.android.featureflags.FeatureManager
import com.hedvig.android.language.LanguageService
import com.hedvig.android.logger.logcat
import com.hedvig.android.logger.memberData
import com.hedvig.android.logger.withoutUrlQueries
import com.hedvig.android.navigation.activity.ExternalNavigator
import com.hedvig.android.navigation.common.HedvigNavKey
import com.hedvig.android.navigation.common.TopLevelTab
import com.hedvig.android.navigation.common.TopLevelTabRoot
import com.hedvig.android.navigation.compose.BottomSheetSceneStrategy
import com.hedvig.android.navigation.compose.HedvigDeepLinkMatcher
import com.hedvig.android.navigation.compose.add
import com.hedvig.android.navigation.compose.entryDecorators
import com.hedvig.android.notification.badge.data.payment.PaymentsNotificationBadgeService
import com.hedvig.android.ui.force.upgrade.ForceUpgradeBlockingScreen
import hedvig.resources.EXIT_DEMO_MODE_BUTTON
import hedvig.resources.Res
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/**
 * The app's root composable, rendered by each host.
 *
 * The shared entry provider registers every destination. [fallbackEntry] renders a key without a registered entry;
 * without it such a key throws, which is Navigation 3's default.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HedvigApp(
  backstackController: BackstackController,
  deepLinkReadySignal: StateFlow<Boolean>,
  windowSizeClass: WindowSizeClass,
  settingsDataStore: SettingsDataStore,
  featureManager: FeatureManager,
  experimentProvider: ExperimentProvider,
  authTokenService: AuthTokenService,
  demoManager: DemoManager,
  memberIdService: MemberIdService,
  deepLinkMatcher: HedvigDeepLinkMatcher,
  imageLoader: ImageLoader,
  languageService: LanguageService,
  hedvigBuildConstants: HedvigBuildConstants,
  waitUntilAppReviewDialogShouldBeOpenedUseCase: WaitUntilAppReviewDialogShouldBeOpenedUseCase,
  appHost: AppHost,
  externalNavigator: ExternalNavigator,
  logoutUseCase: LogoutUseCase,
  getMemberAuthorizationCodeUseCase: GetMemberAuthorizationCodeUseCase,
  paymentsNotificationBadgeService: PaymentsNotificationBadgeService,
  currentDestinationHolder: CurrentDestinationHolder,
  eventTrackingClient: EventTrackingClient,
  screenParameterExtractor: ScreenParameterExtractor,
  onboardingGate: OnboardingGate,
  resetOnboardingSeenUseCase: ResetOnboardingSeenUseCase,
  fallbackEntry: ((HedvigNavKey) -> NavEntry<HedvigNavKey>)? = null,
) {
  ReportCurrentDestinationEffect(backstackController, currentDestinationHolder)
  TrackScreenViewEffect(backstackController, eventTrackingClient, screenParameterExtractor)
  val hedvigAppState = rememberHedvigAppState(
    backstackController = backstackController,
    windowSizeClass = windowSizeClass,
    settingsDataStore = settingsDataStore,
    featureManager = featureManager,
    experimentProvider = experimentProvider,
    demoManager = demoManager,
    paymentsNotificationBadgeService = paymentsNotificationBadgeService,
  )
  TrackSavingsTabOpenedEffect(backstackController, hedvigAppState, eventTrackingClient)
  val darkTheme = hedvigAppState.darkTheme
  HedvigTheme(darkTheme = darkTheme) {
    SystemBarsEffect(appHost, darkTheme)
    val mustForceUpdate by hedvigAppState.mustForceUpdate.collectAsStateWithLifecycle()
    if (mustForceUpdate) {
      ForceUpgradeBlockingScreen(
        goToPlayStore = externalNavigator::tryOpenPlayStore,
      )
    } else {
      TryShowAppStoreReviewDialogEffect(
        authTokenService,
        waitUntilAppReviewDialogShouldBeOpenedUseCase,
        backstackController,
        appHost::tryShowAppStoreReviewDialog,
      )
      TryShowOnboardingEffect(
        authTokenService = authTokenService,
        onboardingGate = onboardingGate,
        backstackController = backstackController,
      )
      val scope = rememberCoroutineScope()
      val deepLinkFirstUriHandler = remember(deepLinkMatcher, backstackController, appHost) {
        DeepLinkFirstUriHandler(
          matcher = deepLinkMatcher,
          backstackController = backstackController,
          delegate = appHost.uriHandler,
        )
      }
      val authorizationCodeUriHandler = remember(getMemberAuthorizationCodeUseCase, deepLinkFirstUriHandler, scope) {
        AuthorizationCodeUriHandler(
          getMemberAuthorizationCodeUseCase = getMemberAuthorizationCodeUseCase,
          delegate = deepLinkFirstUriHandler,
          scope = scope,
        )
      }
      val openRecommendedAddon: (deepLink: String, attributedTo: AddonBannerSource) -> Unit = { deepLink, source ->
        backstackController.openRecommendedAddon(
          deepLink,
          source,
          deepLinkMatcher::match,
          authorizationCodeUriHandler::openUri,
        )
      }
      CrossSellSheet(
        isInScreenEligibleForCrossSells = hedvigAppState.isInScreenEligibleForCrossSells,
        onCrossSellClick = authorizationCodeUriHandler::tryOpenUri,
        onRecommendedAddonClick = { openRecommendedAddon(it, AddonBannerSource.AFTER_FINISHING_SUCCESSFUL_FLOW) },
        onAddonClick = { eligibleInsuranceIds ->
          backstackController.add(
            AddonPurchaseKey(
              insuranceIds = eligibleInsuranceIds,
              preselectedAddonDisplayName = null,
              source = AddonBannerSource.AFTER_FINISHING_SUCCESSFUL_FLOW,
            ),
          )
        },
        imageLoader,
      )
      SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
          LocalUriHandler provides authorizationCodeUriHandler,
          LocalSharedTransitionScope provides this,
        ) {
          val globalSnackBarState = rememberGlobalSnackBarState()
          val sceneDecoratorStrategies = rememberHedvigChromeStrategy(
            hedvigAppState = hedvigAppState,
            sharedTransitionScope = this@SharedTransitionLayout,
          )
          val sceneStrategies = remember {
            listOf(
              BottomSheetSceneStrategy<HedvigNavKey>(),
              DialogSceneStrategy<HedvigNavKey>(),
              SinglePaneSceneStrategy(),
            )
          }
          val density = LocalDensity.current
          val popSpec = hedvigPopTransitionSpec(backstackController, density)
          // Hold the first frame on the themed background until SessionReconciler resolves the start
          // scene. NavDisplay would otherwise render the seeded LoginKey root for a few frames before
          // reconcile flips it — invisible behind the OS splash on a normal cold start, but exposed
          // when launched via an App Link into another app's task (no splash is shown there).
          val isReady by deepLinkReadySignal.collectAsStateWithLifecycle()
          Box(Modifier.fillMaxSize()) {
            Surface(
              color = com.hedvig.android.design.system.hedvig.HedvigTheme.colorScheme.backgroundPrimary,
              contentColor = com.hedvig.android.design.system.hedvig.HedvigTheme.colorScheme.textPrimary,
            ) {
              Box(propagateMinConstraints = true, modifier = Modifier.fillMaxSize()) {
                GlobalHedvigSnackBar(globalSnackBarState = globalSnackBarState)
                if (isReady) {
                  NavDisplay(
                    backStack = backstackController.entries,
                    onBack = backstackController::popBackstack,
                    entryDecorators = entryDecorators { backstackController.allLiveContentKeys },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    sceneStrategies = sceneStrategies,
                    sceneDecoratorStrategies = sceneDecoratorStrategies,
                    transitionSpec = hedvigTransitionSpec(backstackController, density),
                    popTransitionSpec = popSpec,
                    predictivePopTransitionSpec = { popSpec() },
                    entryProvider = withHedvigContentKeys(
                      entryProviderWithFallback(fallbackEntry) {
                        hedvigEntryProvider(
                          backstack = backstackController,
                          scope = scope,
                          windowSizeClass = windowSizeClass,
                          memberIdService = memberIdService,
                          globalSnackBarState = globalSnackBarState,
                          externalNavigator = externalNavigator,
                          appHost = appHost,
                          openUrl = authorizationCodeUriHandler::openUri,
                          openCrossSellUrl = authorizationCodeUriHandler::tryOpenUri,
                          openRecommendedAddon = openRecommendedAddon,
                          imageLoader = imageLoader,
                          languageService = languageService,
                          hedvigBuildConstants = hedvigBuildConstants,
                          resetOnboardingSeenUseCase = resetOnboardingSeenUseCase,
                          isSavingsTabShown = { hedvigAppState.isSavingsTabShown.value },
                        )
                      },
                    ),
                  )
                }
              }
            }
            DemoModeOverlay(demoManager, logoutUseCase)
          }
        }
      }
    }
  }
}

/** Builds the entry provider with [fallbackEntry], or with Navigation 3's default fallback when it is null. */
private fun entryProviderWithFallback(
  fallbackEntry: ((HedvigNavKey) -> NavEntry<HedvigNavKey>)?,
  builder: EntryProviderScope<HedvigNavKey>.() -> Unit,
): (HedvigNavKey) -> NavEntry<HedvigNavKey> = if (fallbackEntry == null) {
  entryProvider(builder = builder)
} else {
  entryProvider(fallback = fallbackEntry, builder = builder)
}

private fun hedvigTransitionSpec(
  backstack: BackstackController,
  density: Density,
): AnimatedContentTransitionScope<Scene<HedvigNavKey>>.() -> ContentTransform = {
  val fromTab = backstack.owningTopLevelTabForContentKey(initialState.entries.lastOrNull()?.contentKey)
  val toTab = backstack.owningTopLevelTabForContentKey(targetState.entries.lastOrNull()?.contentKey)
  if (shouldFadeThrough(fromTab, toTab)) {
    MotionDefaults.fadeThroughEnter togetherWith MotionDefaults.fadeThroughExit
  } else {
    MotionDefaults.sharedXAxisEnter(density) togetherWith MotionDefaults.sharedXAxisExit(density)
  }
}

private fun hedvigPopTransitionSpec(
  backstack: BackstackController,
  density: Density,
): AnimatedContentTransitionScope<Scene<HedvigNavKey>>.() -> ContentTransform = {
  val fromTab = backstack.owningTopLevelTabForContentKey(initialState.entries.lastOrNull()?.contentKey)
  val toTab = backstack.owningTopLevelTabForContentKey(targetState.entries.lastOrNull()?.contentKey)
  if (shouldFadeThrough(fromTab, toTab)) {
    MotionDefaults.fadeThroughEnter togetherWith MotionDefaults.fadeThroughExit
  } else {
    MotionDefaults.sharedXAxisPopEnter(density) togetherWith MotionDefaults.sharedXAxisPopExit(density)
  }
}

/**
 * Demo-mode affordance overlaid on top of the app content. Reads `isDemoMode` itself so the read
 * stays scoped here and doesn't recompose the hosted [NavDisplay].
 */
@Composable
private fun BoxScope.DemoModeOverlay(demoManager: DemoManager, logoutUseCase: LogoutUseCase) {
  val isDemoMode by demoManager.isDemoMode().collectAsState(false)
  if (isDemoMode) {
    DemoModeLabel(
      stringResource(Res.string.EXIT_DEMO_MODE_BUTTON),
      onButtonClick = { logoutUseCase.invoke() },
      modifier = Modifier
        .padding(start = 16.dp, end = 32.dp, bottom = 86.dp)
        .align(Alignment.BottomEnd)
        .windowInsetsPadding(WindowInsets.systemBars),
    )
  }
}

/**
 * Mirrors the destination on top of the rendered stack into [CurrentDestinationHolder] so non-Composable
 * consumers (e.g. the FCM-thread [com.hedvig.android.app.notification.senders.ChatNotificationSender]) can
 * read it. Kept non-persistent on purpose: a process death wipes it, which is the desired behavior.
 */
@Composable
private fun ReportCurrentDestinationEffect(
  backstackController: BackstackController,
  currentDestinationHolder: CurrentDestinationHolder,
) {
  LaunchedEffect(backstackController, currentDestinationHolder) {
    snapshotFlow { backstackController.currentDestination }.collect { destination ->
      logcat {
        "Navigated to destination:${memberData(destination, destination.toString().withoutUrlQueries())}"
      }
      currentDestinationHolder.update(destination)
    }
  }
}

/**
 * Sends a Firebase `screen_view` whenever the destination on top of the rendered stack changes, deriving the screen
 * name via [screenName] and the parameters from [ScreenParameterExtractor]. Parameters ride along the single
 * `screen_view` event keyed by screen name, acting as breakdown dimensions rather than fragmenting a screen into
 * separate entries.
 *
 * Only reports while the Activity is resumed, so a back stack change the member never saw is not counted as a
 * screen they visited. A forced logout on an expired token, for instance, swaps the root while the app sits in the
 * background. Returning to the app re-reports the current screen, matching how Firebase's own automatic screen
 * tracking behaves.
 */
@Composable
private fun TrackScreenViewEffect(
  backstackController: BackstackController,
  eventTrackingClient: EventTrackingClient,
  screenParameterExtractor: ScreenParameterExtractor,
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  LaunchedEffect(backstackController, eventTrackingClient, screenParameterExtractor, lifecycleOwner) {
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      snapshotFlow { backstackController.currentDestination }
        .filterNotNull()
        .collect { destination ->
          eventTrackingClient.trackScreen(
            name = destination.screenName(),
            screenClass = destination::class.qualifiedName ?: destination::class.simpleName,
            parameters = screenParameterExtractor.parametersFor(destination),
          )
        }
    }
  }
}

/**
 * Sends `savings_tab_opened` each time the member lands on the third tab's root, with the variant the app actually
 * showed rather than the one Unleash assigned, which is what the savings tab test compares.
 */
@Composable
private fun TrackSavingsTabOpenedEffect(
  backstackController: BackstackController,
  hedvigAppState: HedvigAppState,
  eventTrackingClient: EventTrackingClient,
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  LaunchedEffect(backstackController, hedvigAppState, eventTrackingClient, lifecycleOwner) {
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      snapshotFlow { (backstackController.currentDestination as? TopLevelTabRoot)?.topLevelTab == TopLevelTab.Forever }
        .distinctUntilChanged()
        .filter { it }
        .collect {
          val variant = if (hedvigAppState.isSavingsTabShown.value) {
            SavingsTabExperiment.SAVINGS
          } else {
            SavingsTabExperiment.FOREVER
          }
          eventTrackingClient.trackEvent("savings_tab_opened", mapOf("variant" to variant))
        }
    }
  }
}

/**
 * Temporary measure as both design systems need to live side-by-side.
 * When everything can come from com.hedvig.android.design.system.hedvig, then this can potentially be removed.
 */
@Composable
private fun HedvigTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
  com.hedvig.android.design.system.hedvig.HedvigTheme(darkTheme = darkTheme) {
    content()
  }
}

/**
 * Calls [AppHost.SystemBarsEffect] from a restart scope of its own, so the reads inside it never recompose
 * [HedvigApp].
 */
@Composable
private fun SystemBarsEffect(appHost: AppHost, darkTheme: Boolean) {
  appHost.SystemBarsEffect(darkTheme)
}

@Composable
private fun TryShowAppStoreReviewDialogEffect(
  authTokenService: AuthTokenService,
  waitUntilAppReviewDialogShouldBeOpenedUseCase: WaitUntilAppReviewDialogShouldBeOpenedUseCase,
  backstackController: BackstackController,
  tryShowAppStoreReviewDialog: () -> Unit,
) {
  val reviewDialogDelay = 2.seconds
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      authTokenService.authStatus.first { it is AuthStatus.LoggedIn }
      waitUntilAppReviewDialogShouldBeOpenedUseCase.invoke()
      // Hold rather than return: awaiting above has already consumed the member's earned prompt, so
      // giving up here would spend it on nothing. A flow completed inside onboarding still deserves
      // the prompt, just once the member is out of onboarding and not mid-flow.
      snapshotFlow { backstackController.suppressesAppStoreReviewRequest }.first { !it }
      delay(reviewDialogDelay)
      tryShowAppStoreReviewDialog()
    }
  }
}

/**
 * Once logged in, asks the [OnboardingGate] whether the onboarding flow should be shown and, if so,
 * pushes [OnboardingKey] on top of an idle Home root. Guards: never while onboarding is already up
 * (the root [OnboardingKey] is always present while any step is showing, since steps are pushed on
 * top of it), and only over Home with no pending deep link, so a deep-linked or in-progress flow is
 * never interrupted.
 */
@Composable
private fun TryShowOnboardingEffect(
  authTokenService: AuthTokenService,
  onboardingGate: OnboardingGate,
  backstackController: BackstackController,
) {
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      authTokenService.authStatus.first { it is AuthStatus.LoggedIn }
      // Already showing (e.g. resumed mid-flow, incl. after process death): just re-arm the
      // dismissal observer so leaving the flow in any way marks it seen.
      if (backstackController.entries.any { it is OnboardingKey }) {
        onboardingGate.markSeenWhenOnboardingDismissed()
        return@repeatOnLifecycle
      }
      if (!onboardingGate.shouldShowOnboarding()) return@repeatOnLifecycle
      // Only interrupt an idle Home root, never a deep-linked or in-progress flow.
      snapshotFlow { backstackController.currentDestination to backstackController.pendingDeepLink }
        .first { (currentDestination, pendingDeepLink) ->
          currentDestination is HomeKey && pendingDeepLink == null
        }
      backstackController.add(OnboardingKey)
      onboardingGate.markSeenWhenOnboardingDismissed()
    }
  }
}
