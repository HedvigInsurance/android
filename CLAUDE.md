# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Hedvig Android app - A modern Android application built with Jetpack Compose, Apollo GraphQL, and Kotlin. The app uses a highly modular architecture with 80+ modules organized into feature, data, and core layers.

Two foundations are newer than most of the codebase and are easy to get wrong if you assume the old patterns:

- **Dependency injection is Metro** (`dev.zacsweers.metro`), a compile-time DI framework. **Koin is gone.** If you find yourself writing a `module { }` or calling `get()`, stop — you are following a stale pattern.
- **Navigation is Navigation 3** (`androidx.navigation3`) on top of a single app-owned back stack. **There is no `NavController`, no `NavHost`, no route strings, no `navgraph`/`navdestination`.** Destinations are `@Serializable` keys; the back stack is a plain mutable list of keys.

A full narrative of *why* these look the way they do — the engineering decisions, the alternatives rejected, the invariants — lives in `docs/architecture/navigation-and-di.md`. Read it before making structural changes to navigation or DI. This file is the day-to-day quick reference.

The same app also runs as a desktop (JVM) application. If a feature fails to compile for JVM, `checkCommonMainImports` fails, you need something Android-only from `commonMain`, or you want to see a change on desktop, read "Desktop app" below.

## Essential Setup Commands

### Initial Setup
```bash
# 1. Download GraphQL schema (required before building)
./gradlew downloadOctopusApolloSchemaFromIntrospection

# 2. Download translations from Lokalise (required before building)
./gradlew downloadStrings

# 3. Build and sync the project
./gradlew build
```

**Prerequisites:**
- `lokalise.properties` file with credentials (from 1Password)
- `~/.gradle/gradle.properties` with GitHub Packages token (PAT with `read:packages` permission)
- See `scripts/ci-prebuild.sh` for reference

### Common Development Commands

```bash
# Build the app
./gradlew :app:assemble

# Run all unit tests (in a KMP module `test` runs `jvmTest` and any Android host tests)
./gradlew test

# Run tests for a specific module
./gradlew :feature-home:test

# Formatting
./gradlew ktlintCheck          # Check formatting
./gradlew ktlintFormat         # Auto-format files

# Linting
./gradlew lint

# Clean build
./gradlew clean

# Generate module dependency graph and summary (requires graphviz: brew install graphviz)
./gradlew :generateProjectDependencyGraph --no-configuration-cache

# Find unused resources
./gradlew :app:lint -Prur.lint.onlyUnusedResources
./gradlew :app:removeUnusedResourcesDebug
```

## Architecture

### Module Structure

The codebase is organized under `/app` with 80+ modules following a strict modularization pattern:

- **app/** - Android application module, a thin host of `:app-shell`. Owns the Android Metro `AppGraph` and the per-Activity `ActivityRetainedGraph`, `MainActivity`, back stack persistence, external deep links, and the Datadog view tracking effect.
- **app-shell/**: KMP module (JVM and Android) with the app shell shared by the Android and desktop hosts, mostly Compose UI: `HedvigApp` and its single `NavDisplay`, the back stack controller, session reconciliation, and the shared cross-feature navigation wiring (`hedvigEntryProvider`). A host implements `AppHost` and may pass a fallback entry for keys without one.
- **app-desktop/** - The desktop (JVM) host of `:app-shell`: `main()`, `DesktopGraph` and the desktop-only bindings. See "Desktop app".
- **feature/** - Feature modules (feature-home, feature-chat, feature-login, etc.)
- **feature/feature-{name}-navigation/** - Tiny modules holding *only* the public `@Serializable HedvigNavKey`s of a feature that another module must navigate to without depending on that feature. These are the one carve-out to the "features can't depend on features" rule. A feature's other keys live in the feature itself.
- **data/** - Data layer modules (data-contract, data-chat, data-addons, etc.)
- **core/** - Core utilities (core-common, core-datastore, core-resources, etc.)
- **apollo/** - GraphQL client modules (apollo-octopus-public, apollo-core, etc.)
- **navigation/** - Navigation infrastructure: `navigation-common` (KMP, UI-free: `HedvigNavKey` + marker interfaces, the `Backstack` interface, deep-link matching), `navigation-compose` (KMP, Compose UI only: scene strategies and decorators), `navigation-keys-processor` (KSP processor generating serializer registrations), `navigation-activity` (Android `ExternalNavigator`).
- **design-system/** - Design system components
- **ui/** - Shared UI components
- **auth/** - Authentication modules
- **database/** - Room database modules
- **language/** - Localization modules
- **Other utilities** - payment, tracking, logging, featureflags, etc.

**Critical architectural rule:** Feature modules CANNOT depend on other feature modules. This is enforced at build time by `hedvig.gradle.plugin` (`configureFeatureModuleGuidelines()`). The single exception: any module can depend on a `feature-{name}-navigation` module, because those exist precisely to be shared cross-feature.

### Module Naming Conventions

- `{name}-public` - Public APIs and interfaces (often KMP-compatible)
- `{name}-android` - Android-specific implementations
- `{name}-test` - Test utilities
- `feature-{name}-navigation` - Public navigation keys of a feature (cross-feature depend-able)
- No suffix for main implementation modules

If a module is KMP compatible, there is no need for the `-public` or `-android` suffix. The android-specific code lives inside the `androidMain` directory instead (see `:language-core`).

### Build Types

- **Release** (`com.hedvig.app`) - Production builds for Play Store
- **Staging** (`com.hedvig.app`) - Internal testing via Firebase App Distribution (staging backend)
- **Develop** (`com.hedvig.dev.app`) - Development builds (staging backend)

## Key Architectural Patterns

### MVI with Molecule

The app uses Molecule (Cash App's library) for reactive state management. This is unchanged by the Metro/Nav3 migration:

```kotlin
// ViewModels delegate to Presenters
class FeatureViewModel(
  useCase: FeatureUseCase,
) : MoleculeViewModel<FeatureEvent, FeatureUiState>(
    initialState = FeatureUiState.Loading,
    presenter = FeaturePresenter(useCase),
)

// Presenters contain presentation logic
class FeaturePresenter : MoleculePresenter<FeatureEvent, FeatureUiState> {
  @Composable
  override fun MoleculePresenterScope<FeatureEvent>.present(lastState: FeatureUiState): FeatureUiState {
    // Composable state management logic
  }
}
```

**Flow:** User Action → Event → Presenter → UiState → UI

### Dependency Injection (Metro)

Metro is a **compile-time** DI framework. There are two scopes: a global `AppScope` graph for the whole app, plus a per-Activity `ActivityRetainedScope` graph extension (`ActivityRetainedGraph`) created once per `MainActivity` for things that must be 1:1 with one Activity's back stack. Bindings are *contributed* from any module and merged into the graph at compile time.

**Core annotations you will actually use:**

- `@Inject` — constructor (or, on `MainActivity`/Application/Service, field) injection.
- `@SingleIn(AppScope::class)` — an app-wide singleton. Apply to anything that must have exactly one instance for the whole process (stateful services, caches). Put it *wherever the binding is declared*: on the `@Inject` constructor, or on the `@Provides` method when you can't annotate the constructor.
- `@SingleIn(ActivityRetainedScope::class)` — a per-Activity singleton bound in `ActivityRetainedGraph`. Used for things tied to one Activity's back stack (e.g. `SessionReconciler`). The `BackstackController` itself isn't annotated — it's built directly by `NavRetainedViewModel` (a retained `ViewModel`) and passed into the `ActivityRetainedGraph.Factory`, which binds it as `Backstack`. See `docs/architecture/navigation-and-di.md` §I.1 and §II.4.
- `@ContributesBinding(AppScope::class)` — on an implementation class, binds it to its interface in the graph. The standard way to provide an `Impl` for an interface.
- `@Provides` inside a `@ContributesTo(AppScope::class) interface` — for bindings you can't annotate a constructor on (framework types, builders, things needing configuration). See `ApplicationMetroProviders`.
- `@ContributesIntoSet` / `@ContributesIntoMap` — multibindings. Used for sets of `SerializersModule`, deep-link matcher providers, notification senders, and the ViewModel/worker maps.
- `@Multibinds(allowEmpty = true)` — declares a multibound collection on the graph even when no module contributes to it.
- `@AssistedInject` + `@AssistedFactory` — runtime parameters (e.g. a screen's `contractId`) combined with injected dependencies.

**The app graph** is declared once, in `:app`:

```kotlin
@DependencyGraph(AppScope::class)
internal interface AppGraph : ViewModelGraph {
  val workerFactory: MetroWorkerFactory
  @Multibinds(allowEmpty = true)
  val serializersModules: Set<SerializersModule>
  fun inject(activity: MainActivity)
  fun inject(application: HedvigApplication)
  @DependencyGraph.Factory
  interface Factory { fun create(@Provides applicationContext: Context): AppGraph }
}
```

**ViewModels are resolved through Metro, not `viewModel()`:** Inside an `entry<Key> { }` block use:

```kotlin
// No runtime args:
val vm: InsuranceViewModel = metroViewModel()

// With assisted (navigation) args:
val vm: ContractDetailViewModel =
  assistedMetroViewModel<ContractDetailViewModel, ContractDetailViewModel.Factory> {
    create(key.contractId)
  }
```

To register a ViewModel, mark it `@HedvigViewModel(scope)` plus its Metro constructor annotation. The `:viewmodel-processor` KSP processor generates the `@ViewModelKey` / `@ContributesIntoMap` / factory boilerplate — you never hand-write it. Almost every ViewModel is `ActivityRetainedScope` (it can inject the per-Activity `Backstack`):

```kotlin
@AssistedInject
@HedvigViewModel(ActivityRetainedScope::class)
internal class ContractDetailViewModel(
  @Assisted contractId: String,
  useCase: GetContractForContractIdUseCase,
) : MoleculeViewModel<...>(...)
```

A no-arg ViewModel uses `@Inject` + `@HedvigViewModel(ActivityRetainedScope::class)` instead. The rare `@HedvigViewModel(AppScope::class)` case is a ViewModel resolved by its own standalone Activity. The module must opt in with `viewModels()` in its `hedvig {}` block. A `MergedMetroViewModelFactory` (merging the app graph's and this Activity's `ActivityRetainedGraph` maps) is provided into the composition via `LocalMetroViewModelFactory` in `MainActivity` (read off `navRetainedViewModel.viewModelFactory`).

The code the processor generates is always `public`, even though the VM is usually `internal`. This is required: Metro only discovers cross-module contributions whose `metro/hints` marker is public, so an `internal` generated contribution is silently dropped from `:app`'s graph and surfaces at runtime as `IllegalArgumentException: Unknown model class …`. Don't "fix" the generated wrapper to be `internal` — see `docs/architecture/navigation-and-di.md` §I.3.1.

**Demo mode** is the one place we need two implementations of the same type. Extend `DemoSwitcher<T>` (always `@SingleIn(AppScope::class)`), which picks `demoImpl` vs `prodImpl` off `DemoManager`. The switcher implements `T` itself and forwards each member through `pick()` (suspend members) or `pickFlow { }` (Flow-returning members), so consumers inject the plain `T` and never learn demo mode exists:

```kotlin
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<GetHomeDataUseCase>())
internal class SwitchingGetHomeDataUseCase(
  override val demoManager: DemoManager,
  override val prodImpl: GetHomeDataUseCaseImpl,
  override val demoImpl: GetHomeDataUseCaseDemo,
) : GetHomeDataUseCase, DemoSwitcher<GetHomeDataUseCase>() {
  override fun invoke(forceNetworkFetch: Boolean) = pickFlow { it.invoke(forceNetworkFetch) }
}
```

**The `Switching` class carries the only `@ContributesBinding` for that type.** Neither the prod `Impl` nor the `Demo` is bound directly; binding either one too produces a duplicate binding in the graph.

**WorkManager** workers are built through `MetroWorkerFactory`, a multibound `Map<KClass<out ListenableWorker>, ChildWorkerFactory>`. A worker contributes an `@AssistedFactory` `ChildWorkerFactory` keyed with `@WorkerKey`.

**Required Gradle flag:** `metro.generateContributionProviders=true` in `gradle.properties`. The Metro compiler plugin is auto-applied to every module by `hedvig.gradle.plugin` (`configureMetro`), so module `build.gradle.kts` files never apply it manually.

### Navigation (Navigation 3)

There is **one** `NavDisplay`, in `HedvigApp`, rendering a **single back stack** that is a `SnapshotStateList<HedvigNavKey>`. There is no `NavController` and no route strings.

**Destinations are keys.** A destination is a `@Serializable` class/object implementing `HedvigNavKey`:

```kotlin
@Serializable
data object InsurancesKey : HedvigNavKey, CrossSellEligibleDestination, TopLevelTabRoot {
  override val topLevelTab = TopLevelTab.Insurances
}

@Serializable
internal data class InsuranceContractDetailKey(val contractId: String) : HedvigNavKey, DeepLinkAncestry, CrossSellEligibleDestination {
  override val owningTab = TopLevelTab.Insurances
  override val syntheticParents = emptyList<HedvigNavKey>()
}
```

A feature's keys live in the feature. Keys that `:app-shell` or a host names are public, the rest stay `internal`. A key moves to a separate `feature-{name}-navigation` module only when another module must navigate to that feature without depending on it.

**Marker interfaces** (in `navigation-common`) let the app shell reason about a key without depending on the feature:
- `TopLevelTabRoot` — this key is the root of a bottom-nav tab (exposes `topLevelTab`).
- `DeepLinkAncestry` — the synthetic back stack a deep link to this key lands on (exposes `owningTab` + `syntheticParents`).
- `CrossSellEligibleDestination` — the cross-sell sheet may appear here.
- `SuppressesChatPushNotification` — suppress chat push while this screen is shown.
- `DeliberateLogoutOrigin` — reaching logout from here is intentional; don't stash the session for restore.

**The back stack API.** Presenters and entries receive the `Backstack` interface (the app shell's `BackstackController` is bound to it). `entries` is the source of truth; helpers are extensions:

```kotlin
backstack.add(ChatKey(id))                              // push
backstack.popBackstack()                                 // pop one; at the root it finishes the app (Back/close exits)
backstack.popUpTo<TerminateInsuranceKey>(inclusive = true)
backstack.navigateAndPopUpTo<FooKey>(BarKey, inclusive = true)
backstack.navigateUp()                                   // pop one; no-op at the root; re-roots a foreign-hosted deep link
backstack.removeAllOf<InboxKey>()
```

Never hold a long-lived reference to `entries` snapshot contents; mutate through the controller/extensions so changes are observed and persisted.

**Critical navigation rule — `navigateUp` is reserved for the top app bar back button:**

`backstack.navigateUp()` may **only** be wired to the back arrow in a screen's top app bar. In every other case — "done"/"close"/"continue" buttons, success screens, dismissing a flow, programmatic pops after an action — call `backstack.popBackstack()` instead.

**Why:** the two differ where the stack runs out. At the root `popBackstack` finishes the app (Back/close exits) while `navigateUp` is a no-op (Up never exits the app). On a deep link standing alone in another app's task, `popBackstack` returns to that app while `navigateUp` relaunches us in our own task on the key's parent stack. Both are right for the top app bar's "up" affordance and wrong for an in-content button, which must behave like the system back gesture.

**How to apply:** When arranging the backstack for a flow, do it *at navigation time* (when navigating to a screen), so that a later plain `popBackstack()` and the system back gesture always land in the same place — never special-case the pop inside a button handler.

**Critical navigation rule — a key identifies a screen, the screen loads its own data:**

A `HedvigNavKey` carries only what identifies the destination (ids, and small parameters the previous screen already holds, such as `TerminationGraphParameters`). The destination's presenter runs its own query and owns the `Loading` / `Failure` (with retry) / `Content` states. The previous screen navigates immediately; it never fetches the next screen's data to pass it through the key.

**Why:** keys are serialized into the Activity's saved state, so data in them goes stale across process death, counts against the saved-state size limit, and can put member data (emails, addresses) into the saved state. A screen that loads its own data also handles its own loading and error states, instead of the previous screen showing a spinner and an error for data that isn't its own.

**How to apply:** when a destination needs data, add the query to that destination's presenter, not to the screen that navigates to it. When a destination needs more data, extend its own query. Some older flows still pass fetched data through keys (for example the termination survey's options in `TerminationSurveyFirstStepKey`); don't copy that pattern.

### Dependency Injection

**Registering destinations.** Each feature exposes a `fun EntryProviderScope<HedvigNavKey>.featureEntries(...)` that calls `entry<Key> { }` for each of its screens. `hedvigEntryProvider` in `:app-shell` calls all of them, for every host. Cross-feature navigation is done with `navigateToX` lambdas passed into each feature's entries function by `hedvigEntryProvider`. Features never import each other's keys.

```kotlin
fun EntryProviderScope<HedvigNavKey>.insuranceEntries(backstack: Backstack, /* navigateToX lambdas */) {
  entry<InsurancesKey>(metadata = NavSuiteSceneDecoratorStrategy.showNavBar()) {
    val vm: InsuranceViewModel = metroViewModel()
    InsuranceDestination(viewModel = vm, /* ... */)
  }
}
```

**Process-death survival is automatic but requires opt-in per module.** Add `navKeys()` to the module's `hedvig { }` block. The `navigation-keys-processor` KSP processor finds every concrete `@Serializable HedvigNavKey` in the module and generates a Metro `@ContributesIntoSet SerializersModule` provider registering them polymorphically. `:app` merges all contributed modules and uses them to (de)serialize the back stack into the Activity's `SavedStateRegistry`. **If you add a key but forget `navKeys()`, the app will crash on restore** with a missing polymorphic serializer.

**Multiple back stacks (tabs)** are handled by the "runs model" in `BackstackController`/`TopLevelRunLogic`: Home's run is always at the base of `entries`; side tabs are parked in `parkedRuns` when you switch away and restored when you switch back. Tab state (saveable state + ViewModels) of parked runs is kept alive by the retained `NavEntryDecorator`s, which consult `allLiveContentKeys`.

**Where the heavy logic lives** (read these, don't reinvent):
- `BackstackController.kt` (`:app-shell`): per-Activity controller (owned by `NavRetainedViewModel`, a retained `ViewModel`; survives config changes, dies with its Activity), owns all nav state, tab switching, login/logout stash, deep-link landing, Up.
- `NavigationStateBridge.kt` (`:app`): the single seam between Activity lifecycle and the controller (seed/restore/persist + escape-to-own-task handoff).
- `SessionReconciler.kt` (`:app-shell`): auth↔back-stack reconciliation; gates the splash via `isReady`; forced logout.
- `HedvigEntryProvider.kt` (`:app-shell`): all destination registration, for every host, and the shared cross-feature lambda wiring.

**Critical Metro KMP rule — never put a platform-overridable `@ContributesBinding` default in `commonMain`:**

If an interface needs a different implementation per platform, bind it **per-platform** with explicit `@Provides`/`@ContributesBinding` in each platform source set (`androidMain`, `iosMain`/`nativeMain`, `jvmMain`) — the way `:featureflags:feature-flags` binds `FeatureManager` (`UnleashFeatureFlagProvider` on Android, provided via `FeatureFlagsAndroidMetroProviders`). Do **not** annotate a `commonMain` default impl with `@ContributesBinding`.

**Why:** a `commonMain` `@ContributesBinding` contributes that binding to **every** target. A platform-specific impl (e.g. an `androidMain` class) that forgets its own contribution annotation is then **silently shadowed** by the common default at runtime — no compile error, just wrong behavior. This actually happened: `NoopPermissionManager` (commonMain, `isPermissionGranted` always `false`) shadowed the real `ActivityCompatPermissionManager` on Android, so every notification sender behaved as if `POST_NOTIFICATIONS` was never granted. With per-platform binding instead, a missing binding is a **compile-time** error (loud), not a silent fallback.

**How to apply:** When you see a `commonMain` interface with platform-specific impls, bind per-platform and keep `commonMain` free of the default binding. If you must keep a `commonMain` default (Metro 1.1.1 has no `rank`), the platform override **must** carry `@ContributesBinding(AppScope::class, replaces = [TheCommonDefault::class])` — but prefer the per-platform pattern, since `replaces` only protects the impls that exist today and silently re-breaks if a future platform impl forgets to contribute.

### Deep Links

Each feature builds `DeepLinkMatcher`s from its `HedvigDeepLinkContainer` patterns and contributes a `DeepLinkMatcherProvider` (`@ContributesIntoSet`). `:app` aggregates them into one `HedvigDeepLinkMatcher`. `MainActivity` forwards `ACTION_VIEW` intents as raw URI strings down a `deepLinkChannel`; `ExternalDeepLinkHandler` matches each to a key once the start scene is resolved and lands it through the controller. An external deep link replaces the stack. In our own task it lands on the key's synthetic ancestry (`syntheticStackFor`: Home, the owning tab root, the key's `DeepLinkAncestry` parents, the key), so Back and Up walk the path the member would have taken by hand. In another app's task (`isHostedInForeignTask`) it lands alone, so Back returns to that app and Up re-roots us in our own task. The task is checked once at landing; afterwards a stack not rooted at Home *is* the foreign-hosted case, and Up and the nav-bar chrome key off that shape. A link arriving while logged out is held as `pendingDeepLink`, with which task hosted it, and landed by the same rule after login. In-app link taps (`DeepLinkFirstUriHandler`) instead append onto the live stack.

### Data Layer

Data modules follow this structure when they are not KMP compatible:

```
data-{domain}/
├── data-{domain}-public/      # Interfaces/models
└── data-{domain}-android/     # Android implementation (optional)
```

And this structure when they are KMP compatible:

```
data-{domain}/
└── data-{domain}/             # Interfaces/models (KMP), androidMain for android-specific code
```

**Patterns:**
- Repository pattern with interfaces, bound via `@ContributesBinding(AppScope::class)`.
- Apollo GraphQL queries/mutations.
- Use cases for business logic, injected directly as typed dependencies.
- Room database for local persistence.

When a Presenter or ViewModel needs a use case, inject it directly as a typed dependency — never abstract it into an anonymous `suspend () -> T` lambda. If two separate operations are needed (e.g. payin vs payout setup), create two separate, dedicated use case classes and two separate presenters. Do not create a shared interface just to enable reuse through a single presenter.

**Critical architectural rule — never expose GraphQL types in public API:**

GraphQL is an implementation detail of the data layer. Apollo-generated types (anything from the `octopus` package — queries, mutations, fragments, their `.Data` shapes, generated input/enum types, etc.) **must not appear in the signatures of public interfaces, public functions, return types, or public data classes** that other modules consume.

Use cases and repositories should:
1. Run the GraphQL operation internally (`.query(...)`, `.mutation(...)`, `.safeExecute()`, `.safeFlow()`).
2. Map the response into a project-owned type (a plain Kotlin `data class`, sealed type, primitive, or `Unit` if only success/failure matters) before returning.
3. Keep the `octopus.*` import confined to the `internal` impl class only.

This applies even when the GraphQL type happens to be a perfect shape — wrap it. It keeps the rest of the project insulated from schema churn, makes the data source swappable, and prevents GraphQL types from leaking into KMP/iOS-facing APIs.

Example — wrong:
```kotlin
interface SetArticleRatingUseCase {
  // ❌ exposes Apollo-generated type
  suspend fun invoke(name: String, rating: Int): Either<ErrorMessage, PuppyGuideEngagementMutation.Data>
}
```

Example — right:
```kotlin
interface SetArticleRatingUseCase {
  // ✅ project-owned shape; Unit because callers only care about success/failure
  suspend fun invoke(name: String, rating: Int): Either<ErrorMessage, Unit>
}

internal class SetArticleRatingUseCaseImpl(...) : SetArticleRatingUseCase {
  override suspend fun invoke(...) = either {
    val data = apolloClient.mutation(PuppyGuideEngagementMutation(...)).safeExecute()
      .mapLeft { ErrorMessage() }.bind()
    ensure(data.puppyGuideEngagement.success) { ErrorMessage() }
  }
}
```

### Dates from the date picker

`HedvigDatePickerState`, `HedvigDatePickerImmutableState` and `HedvigSelectableDates.isSelectableDate` carry a
calendar day as epoch millis at **UTC midnight** (Material 3's convention, not configurable). Always convert with
`TimeZone.UTC`, both ways. Reading them with `TimeZone.currentSystemDefault()` returns the right day in Sweden and
the previous day on any phone set to a zone behind UTC, so the bug never shows in local testing. Use the device zone
only for "what is today" (`clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date`). The plan to replace
the millis with a `LocalDate` API is in `docs/plans/2026-11-06-date-picker-localdate-api.md`.

### Logging

All logging in the app goes through a single KMP entrypoint: the `logcat` function in `:logging-public`. **Never call Timber, `android.util.Log`, or `println` directly** — Timber is installed only as a set of trees (Crashlytics, Datadog breadcrumbs, debug `DebugTree`) at startup; `logcat` fans out to them on Android, and on iOS goes to the sink the iOS app installs with `IosLogcatLogger.install(sink, minimumPriority)` (to `NSLog` until one is installed).

**Setup:** add `implementation(projects.loggingPublic)` to the module's `build.gradle.kts`, then:

```kotlin
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
```

**API** (signature in `Logcat.kt`):

```kotlin
inline fun logcat(
  priority: LogPriority = LogPriority.INFO,   // VERBOSE, DEBUG, INFO, WARN, ERROR, ASSERT
  throwable: Throwable? = null,
  tag: String? = null,                        // null → caller's class name is used
  noinline message: () -> String,             // lazy; only evaluated if the log is emitted
)
```

The message is a lambda, so build strings inline without guarding on build type — it isn't evaluated unless the line is actually logged.

**Common patterns:**

```kotlin
logcat { "Plain info-level message" }                              // defaults to INFO
logcat(LogPriority.DEBUG) { "GraphQL ${operation.name()} START" }  // explicit priority
logcat(LogPriority.ERROR, throwable) { "Failed to load X: ${throwable.message}" }
logcat(LogPriority.INFO, tag = SOMETHING_DEBUG_TAG) { "…" }  // greppable custom tag
```

Tag is optional — for a one-off log, just omit it (the caller's class name is used). When you want a greppable trace that spans several call sites or files, a shared `const val SOMETHING_DEBUG_TAG = "…"` passed as `tag` everywhere is a handy tool. It's a convenience, not a requirement; don't introduce a const for a single isolated log.

There is also an Apollo overload, `logcat(priority, operationError: ApolloOperationError, tag, message)`, which auto-downgrades to at most `WARN` for unauthenticated errors. Use it when logging a failed `safeExecute`/`safeFlow` result.

**Don't log PII.** There is no automatic redaction. Log identifiers (contractId, operation names) over user content; never log credentials, tokens, or full GraphQL response bodies.

## Technology Stack

### UI
- **Jetpack Compose** - 100% Compose, no XML layouts
- **Navigation 3** (`androidx.navigation3`) - single `NavDisplay` over an app-owned back stack
- **Material 3** - Window size classes, theming. Only used internally by our design-system-internals
- **Coil** - Image loading (SVG, GIF, PDF support)
- **ExoPlayer** (Media3) - Video playback

### Networking & Data
- **Apollo GraphQL** (v4.x) - Primary data source (Octopus backend)
  - Normalized caching with `MemoryCacheFactory`
  - Response-based code generation
  - Client-side schema modifications
- **Ktor Client** - HTTP client with custom interceptors
- **Room Database** - Local persistence

### Async & Reactive
- **Kotlin Coroutines** - Asynchronous programming
- **Kotlin Flow** - Reactive streams
- **Molecule** - Reactive state management
- **Arrow** - Functional programming utilities (Either, raceN, etc.)

### Dependency Injection
- **Metro** (`dev.zacsweers.metro`) - compile-time DI, single `AppScope` graph
- **metro-viewmodel / metro-viewmodel-compose** - ViewModel resolution on Android

### Other
- **kotlinx.serialization** - JSON serialization, polymorphic back-stack persistence
- **Timber** - Logging backend (installed as trees only; always log through `logcat`, see the Logging section above)
- **Datadog** - Analytics and RUM
- **Firebase** - Crashlytics, Analytics, Messaging
- **Kotlin Multiplatform** - Many modules support KMP

## Build Configuration

### Convention Plugins (in build-logic/)

The project uses custom Gradle convention plugins for consistent configuration:

- **hedvig.gradle.plugin** - Base plugin with:
  - Feature module dependency enforcement (features can't depend on features, except `-navigation` modules)
  - Auto-application of the **Metro** compiler plugin to every Kotlin module
  - Auto-addition of metro-viewmodel deps to Android modules
  - Ktlint configuration
  - Common dependencies (Compose BOM, logging, tracking auto-injected)

- **hedvig.android.application** - Android app configuration
- **hedvig.android.library** - Android library configuration
- **hedvig.jvm.library** - Pure Kotlin (JVM) libraries
- **hedvig.multiplatform.library** - KMP module with a JVM target. Not exported to iOS.
- **hedvig.multiplatform.library.ios** - KMP module that compiles for iOS so `:umbrella` can export it, directly or transitively. Adds the iOS targets; every `expect` needs a `nativeMain` actual. A module keeps the plugin even while `:umbrella` does not currently reach it, so it stays exportable without a porting effort.
- **hedvig.multiplatform.library.android** - adds an android target to a KMP module when it needs android-specific code, Compose previews, resources, or the `navKeys()`/`viewModels()` processors.

### HedvigGradlePluginExtension DSL

Use this in module `build.gradle.kts` files:

```kotlin
plugins {
  id("hedvig.android.library")
  id("hedvig.gradle.plugin")
}

hedvig {
  apollo("octopus")     // Enable Apollo codegen with the given generated package
  compose()             // Enable Jetpack Compose
  serialization()       // Enable kotlinx.serialization
  androidResources()    // Enable Android resources
  room(false) { ... }   // Enable Room database
  navKeys()             // Wire the nav-keys KSP processor (REQUIRED if the module declares HedvigNavKeys)
}

dependencies {
  implementation(projects.coreCommonPublic)
  implementation(projects.navigationCompose)
  implementation(projects.designSystemHedvig)
}
```

## Code Style

### Formatting (ktlint)

Configuration in `.editorconfig`:
- Code style: `ktlint_official`
- Indent: 2 spaces
- Max line length: 120 characters
- Trailing commas: enabled
- No wildcard imports
- Function naming: Composables exempted from normal rules

**Always run `./gradlew ktlintFormat` before committing.**

### Naming Conventions

- **Composable functions:** PascalCase (e.g., `FeatureScreen()`)
- **Regular functions:** camelCase
- **ViewModels:** `{Feature}ViewModel`
- **Presenters:** `{Feature}Presenter`
- **Destinations / nav keys:** `{Feature}Key` (e.g. `InsurancesKey`, `ChatKey`)
- **Entry functions:** `{feature}Entries`
- **Use cases:** `{Action}{Domain}UseCase` (e.g., `GetHomeDataUseCase`)

### Imports

**Import the type, never the namespace.** An import may shorten a qualified reference only when the
short name still says what it is to someone reading that line cold, without scrolling to the import
list. Sealed subclasses, enum entries and other types pass that test. A member reached through a
receiver that carries the meaning does not.

Always allowed (this is the house style, ~1200 such imports exist):

```kotlin
import com.hedvig.android.feature.home.home.ui.HomeUiState.Success   // `is Success ->` reads fine
import com.hedvig.android.design.system.hedvig.TooltipDefaults.BeakDirection.TopEnd
import kotlin.time.Duration.Companion.seconds                        // enables the `5.seconds` idiom
```

Never allowed, because the receiver is the meaning:

```kotlin
import hedvig.resources.Res.string      // ❌ `stringResource(string.FOO)`  → use `Res.string.FOO`
import hedvig.resources.Res.drawable    // ❌ `painterResource(drawable.x)` → use `Res.drawable.x`
import kotlin.time.Clock.System         // ❌ `System.now()`               → use `Clock.System.now()`
import ...hedvig.TooltipDefaults.defaultStyle  // ❌ `defaultStyle` alone names nothing
```

`Res` and `Clock` are the two that come up most: 193 files import `hedvig.resources.Res` plainly and
that is the standard. `System.now()` additionally reads as `java.lang.System` to anyone skimming.

**Separately: never make an import-only change to a line you are not otherwise editing.** Converting
existing `HomeEvent.RefreshData` call sites to a bare `RefreshData` (or the reverse) is a whole-file
rewrite disguised as a diff. It buries the real change under churn and makes review and `git blame`
worse for no behavioural gain.

**Why:** both halves of this rule protect the reader. The first protects whoever reads the line
later, the second protects whoever reviews the PR now. PR #3100 was one screen refactor carrying 29
gratuitous new imports and ~60 rewritten call sites, and the formatting noise overshadowed the
actual work.

**How to apply:** if you are touching a line for a real reason, use the correct form. If you are not
touching it, leave its qualification exactly as it is. Import cleanups that are genuinely wanted go
in their own commit.

### Comments

Code comments and KDoc must describe the **current** code and stand on their own. A comment fails to earn its place in two ways: it tells the wrong kind of story, or it repeats what is already there. Before writing one, apply the test: *would this make sense to someone reading the file cold, with no knowledge of the PR, the conversation, or what was decided against?* If not, it does not belong in the source. Do not reference:

- **History / migration:** "Replaces Nav2…", "used to live in…".
- **Rejected alternatives:** "…not the iOS glass", "instead of the old Y".
- **Conversation / design-process state:** "pending design", "for now", "TBD".

When tempted to write "X instead of Y", drop the Y half and justify X on its own terms. If that leaves nothing, the code was self-explanatory, so delete the comment. Migration/history/process context belongs in the commit message.

**Say only what the code and its neighbours don't.** A comment must add information not already visible at its location. Do not restate a signature, a type, or a contract that a nearby or interface KDoc already documents; a paraphrase of something visible at the same spot is noise. Keep it to the non-obvious point (usually the *why*); if it grows into several lines re-describing mechanics that the code already shows, cut it back. If the same point already lives elsewhere (an interface's KDoc, a constant's own comment), state it once, at the spot that owns it, rather than repeating it at each use. Prefer no comment over a redundant or verbose one.

## Working with GraphQL

### Apollo Schema

```bash
# Download schema from backend
./gradlew downloadOctopusApolloSchemaFromIntrospection

# Generate GraphQL code (happens automatically on build)
./gradlew :feature-{name}:generateApolloSources
```

**Schema locations:**
- `app/apollo/apollo-octopus-public/src/commonMain/graphql/` - Main schema
- Client-side schema modifications supported via build plugin

### Writing GraphQL Queries

Place `.graphql` files in the module's `src/commonMain/graphql/` (`src/main/graphql/` in a module that is not KMP). Apollo generates type-safe Kotlin code automatically. Keep generated `octopus.*` types confined to internal impl classes (see the data layer rule above).

## Testing

```bash
# Run all unit tests (JVM, Android and KMP modules; in KMP modules `test` runs `jvmTest` and any Android host tests)
./gradlew test

# Run tests for a specific module
./gradlew :feature-home:test
./gradlew :data-contract:test

# Filter to specific tests (in a KMP module this is the same as :feature-home:jvmTest --tests ...)
./gradlew :feature-home:test --tests "*HomePresenterTest*"
```

**Test patterns:**
- Unit tests: `src/jvmTest/kotlin/` in KMP modules (Robolectric tests in `src/androidHostTest/kotlin/`), `src/test/kotlin/` in Android-only and plain JVM modules
- Android tests: `src/androidTest/kotlin/`
- Use Turbine for testing Flows
- Use test modules for shared test utilities
- Navigation invariants are covered by `ExhaustiveBackStackSerializationTest` (every `HedvigNavKey` round-trips through serialization) and `BackstackTest`. If you add a key, these guard process-death survival.

### Konsist rules

Several house rules from this file are enforced by [Konsist](https://docs.konsist.lemonappdev.com/) tests in
`:konsist-test` (`app/test/konsist-test`). They run with `./gradlew test`, so PR CI runs them; on their own:

```bash
./gradlew :konsist-test:test
```

| Test | Enforces |
|---|---|
| `LoggingTest` | Timber and `android.util.Log` only in `:logging-public`, Timber trees and the files that plant them; no `println`, `print` or `System.out` in shipped code |
| `ImportsTest` | no `import …Res.string` (any `Res.x`) and no `import …Clock.System`, tests included |
| `GraphQlTypesTest` | no `octopus.*` type in a public signature |
| `NavKeysTest` | every concrete `HedvigNavKey` is `@Serializable` and named `…Key` |
| `DemoSwitcherTest` | a `DemoSwitcher` subclass is `Switching…`, `@SingleIn(AppScope)` and `@ContributesBinding`; the prod and demo impls it wraps carry no binding |
| `NamingTest` | `…ViewModel`, `…Presenter`, use case implementations contain `UseCase`, entry functions end with `Entries` |

**Konsist reads source text and does not resolve types.** It sees names, annotations, imports and the types
written in signatures. A rule misses a type it only reaches through inference or a typealias declared elsewhere,
and it matches by simple name, so a check that seems to need resolution belongs in Android Lint instead.

**Fixing a failure.** Fix the code. When a declaration has a real reason to break a rule, put
`@Suppress("konsist.<test name>")` on the smallest declaration that needs it, the test name being the backticked
function name. `GraphQlTypesTest` instead lists the violations that predate it in `knownViolations`; it fails when
an entry is fixed but still listed, so remove the entry in the same change as the fix, and never add one.

**Writing a rule.** Add a test next to the existing ones and build it from the scopes in `Scopes.kt`:
`appScope` (every source set), `appProductionScope` (non-test source sets) or `shippedScope` (also without the
`-test`/`-fake` test-support modules). Pass `strict = true` to an assertion whose list should never be empty: an
empty list, such as one produced by a misspelled module or parent name, otherwise passes silently. Before trusting
a new rule, break it once in a throwaway file in some module and check that the test fails on exactly that file.

Rules about which module may depend on which stay in Gradle (`configureFeatureModuleGuidelines()`), and the
`commonMain` import rule stays in `checkCommonMainImports`: Konsist cannot see Gradle dependencies, and both
existing checks are cacheable Gradle tasks, while `:konsist-test` reruns on every build by design.

### Accessibility checks

Automated accessibility checks run through a single global task:

```bash
./gradlew accessibilityChecks
```

Android Studio has the same thing as the shared **Run accessibility checks** run configuration
(`.idea/runConfigurations/`, tracked in git next to "Run all unit tests").

The task runs the instrumented tests in `:accessibility-test` against a connected
device or emulator, so **one must be attached** — without it the task stops at
`No online devices found`. It is backed by the Accessibility Test Framework, the same engine behind
Accessibility Scanner and the Play Console pre-launch report, and covers content labelling, touch
target size, colour contrast and traversal order.

**The task never fails the build.** `ignoreFailures` is set on the connected test task, so
violations are reported rather than gating. They land, per failing case with the full ATF message,
in `app/design-system/accessibility-test/build/reports/androidTests/connected/release/index.html`,
whose path Gradle prints at the end of the run.

**Scope: design system components only.** `assertAccessible` and every accessibility test live
together in `:accessibility-test`, which depends on `:design-system-hedvig`. Design system components
are a library API and therefore `public`, so a sibling module can exercise all of them.

Feature screens are mostly `internal`, which a sibling module cannot reach, so covering them would
mean per-module `androidTest` source sets (a module's own test compilation is a friend of its main
one and does see `internal`) plus a `hedvig { accessibilityTests() }` handler to aggregate them. That
is deliberately not built, for two reasons worth knowing before anyone revisits it: AGP produces one
instrumentation APK per module with no way to merge them, so N covered modules means N installs and N
instrumentation startups on every run; and 19 of the 60 modules calling `compose()` are KMP with an
android target, which needs AGP's `withDeviceTestBuilder {}` rather than `src/androidTest` — a second
code path with no precedent in this repo.

**Adding coverage.** Write the test next to the existing ones in `:accessibility-test`. Nothing needs
registering: `AndroidJUnitRunner` discovers every `@Test` in the module's APK, and `accessibilityChecks`
already depends on it. To reach a `public` component owned by some other module, add it to the
`dependencies` block of `app/design-system/accessibility-test/build.gradle.kts` —
**that block is the only place that changes**:

```kotlin
androidTestImplementation(projects.featureHome)
```

The module is not named `feature-*`, so `configureFeatureModuleGuidelines()` exits early for it and
it may depend on feature modules directly.

`assertAccessible` cannot move into `:design-system-hedvig` to save the extra module: it pulls JUnit,
`compose-ui-test` and the Accessibility Test Framework, which would land on the production classpath
of every UI module. A dedicated `-test` module is how this repo already handles that everywhere else
(`molecule-test`, `core-common-test`, `logging-test`, and eight more).

Write tests through `assertAccessible(darkTheme) { ... }` from `AccessibilityAssertions.kt`, which
wraps the content in `HedvigTheme`, enables the checks and walks the tree. Parameterize over both
themes: contrast is measured off rendered pixels, so a component can pass in one and fail in the
other.

**Three things that will otherwise cost you an hour:**
- ATF checks require *instrumented* tests. They cannot run on Robolectric or the JVM, which is why
  this is the only part of the codebase needing a device.
- AGP 9 builds library modules release-only. The real task is `connectedReleaseAndroidTest`, there is
  no `assembleDebugAndroidTest`, and a `debugImplementation` line in this module does nothing.
- Use `androidx.compose.ui.test.junit4.v2.createAndroidComposeRule`. The non-`v2` one is deprecated
  and returns the identical type, so the swap is import-only.

## CI/CD

GitHub Actions workflows (in `.github/workflows/`):
- **pr.yml** - PR checks (lint, test, build, the iOS source sets compiled to klibs on Linux)
- **staging.yml** - Staging builds
- **upload-to-play-store.yml** - Production releases
- **graphql-schema.yml** - Schema updates
- **strings.yml** - Translation updates
- **unused-resources.yml** - Resource cleanup checks
- **umbrella.yml** - Publishes the iOS umbrella framework on weeknights, or on manual trigger, after ios-shared.yml passes (a manual run can skip it with `skip_ios_shared`)
- **ios-shared.yml** - Daily on macOS: iOS simulator tests of every iOS module, the release device framework link and its checks

## Important Files

- **build-logic/convention/** - Gradle convention plugins (Metro wiring, feature isolation, the `hedvig {}` DSL)
- **app/app/.../di/AppGraph.kt** - the global Metro graph; **app/app/.../di/ActivityRetainedGraph.kt** - the per-Activity graph extension (built by **app/app/.../navigation/NavRetainedViewModel.kt**)
- **app/app-shell/.../navigation/BackstackController.kt** - the per-Activity source of navigation truth
- **app/navigation/** - navigation infrastructure + KSP processor
- **docs/architecture/navigation-and-di.md** - the deep design spec for navigation + DI
- **settings.gradle.kts** - Module discovery and configuration
- **gradle.properties** - Project properties (`metro.generateContributionProviders=true` lives here)
- **.editorconfig** - Code style configuration

## Common Tasks

### Adding a New Feature Module

1. Create directory: `app/feature/feature-{name}/`
2. Add `build.gradle.kts`:
```kotlin
plugins {
  id("hedvig.multiplatform.library")
  id("hedvig.multiplatform.library.android")
  id("hedvig.gradle.plugin")
}

hedvig {
  compose()
  navKeys()          // if the module declares any HedvigNavKey
  viewModels()       // if the module declares any @HedvigViewModel
  apollo("octopus")  // if needed
}

kotlin {
  sourceSets {
    commonMain.dependencies {
      implementation(libs.jetbrains.compose.foundation)
      implementation(libs.jetbrains.compose.runtime)
      implementation(projects.coreCommonPublic)
      implementation(projects.designSystemHedvig)
      implementation(projects.navigationCommon)
    }
    jvmTest.dependencies {
      implementation(libs.assertK)
      implementation(libs.junit)
    }
  }
}
```
   Code goes in `src/commonMain/kotlin`, platform code behind a seam in `src/androidMain` and `src/jvmMain` (see "Desktop app"), tests in `src/jvmTest/kotlin`. Add `projects.navigationCompose` only if the entries use its scene strategies (`NavSuiteSceneDecoratorStrategy`, `BottomSheetSceneStrategy`).
3. Create standard structure: `ui/`, `navigation/`, `di/` (contributions live next to the classes they bind via Metro annotations, not in a central `di` module).
4. Define `@Serializable` `HedvigNavKey`s in the feature. Add a `feature-{name}-navigation` module only for keys another module must navigate to without depending on the feature.
5. Expose a `fun EntryProviderScope<HedvigNavKey>.{name}Entries(...)` and call it from `hedvigEntryProvider` in `:app-shell`; add the module to the dependencies of `:app-shell`, `:app` and `:app-desktop`.
6. Module will be auto-discovered by `settings.gradle.kts`.

### Adding a New Screen/Destination

1. Define `@Serializable {Name}Key : HedvigNavKey` (add marker interfaces as needed). It holds identifiers only; the screen loads its own data (see the navigation rule above).
2. Register it: `entry<{Name}Key> { key -> ... }` in the feature's entries function.
3. Resolve the ViewModel with `metroViewModel()` / `assistedMetroViewModel(...)`.
4. Ensure the module has `navKeys()` so the key survives process death.
5. For cross-feature entry, pass a `navigateToX` lambda in from `hedvigEntryProvider`, where the entries function is called, rather than importing the key.

### Adding a New GraphQL Query

1. Create a `.graphql` file in `src/commonMain/graphql/` (`src/main/graphql/` in a module that is not KMP).
2. Enable Apollo in `build.gradle.kts`: `hedvig { apollo("octopus") }`.
3. Build generates type-safe Kotlin code.
4. Use the generated query in an internal repository/use case impl; return a project-owned type.

### Working with Feature Flags

Feature flags are backed by Unleash. Before adding or changing a flag, read
`app/featureflags/feature-flags/FEATURE_FLAG_DEFAULTS.md` — it explains why we never use
the SDK's `defaultValue` parameter (Unleash Android SDK issue #141), how a flag's value is
resolved when Unleash has never been fetched, and when a never-fetched default is required.

To add a new flag:
1. Add the enum value to `Feature` (commonMain), named to mirror its Unleash key polarity
   (`ENABLE_X` for `enable_x`, `DISABLE_X` for `disable_x`), with a short explanation.
2. Map it to its raw Unleash key in `Feature.unleashKey` (commonMain).
3. `UnleashFeatureFlagProvider` needs no change — every flag resolves through
   `HedvigUnleashClient.valueOf(feature)`. At the read site, use the value directly for a
   positive flag, or invert it (`if (!disableX)`) for a kill switch.

**IMPORTANT — always reconsider the never-fetched default when adding a feature:** Decide
what the flag should resolve to when it has *never been fetched* (offline first launch /
fresh install before the first poll returns). If the natural polarity default is
acceptable, do nothing. If a rollout needs the opposite default, add an entry to
`neverFetchedDefaults` in `UnleashSettings.kt`. Never default an app-gating flag (e.g.
`UPDATE_NECESSARY`) into its blocking state — that can brick the app for offline users.

**Never pass `bootstrap` to `client.start(...)`.** It is the SDK's own seeding mechanism and
it looks like the right tool, but a bootstrapped toggle set makes the client report ready
before any real toggle data exists and permanently suppresses the on-disk backup, so every
flag without a bootstrap entry silently reads `false` at startup. `FEATURE_FLAG_DEFAULTS.md`
documents the mechanism.

### Working with Translations

```bash
# Download latest translations
./gradlew downloadStrings
```

**IMPORTANT:** String resource XML files (`strings.xml`) are fully managed by Lokalise and regenerated on every `./gradlew downloadStrings` run. **Never add new strings directly to any `strings.xml` file** — they will be overwritten and lost.

When new UI text is needed that does not yet exist as a string resource:
1. Hardcode the English string directly in the Kotlin/Compose code.
2. Add a `// TODO: Add "<English text>" / "<Swedish text>" to Lokalise` comment on the same line or the line above.

Example:
```kotlin
// TODO: Add "This is some text for feature X" / "Detta är lite text för feature X" to Lokalise
Text("This is some text for feature X")
```

**PR CI builds against the committed `strings.xml` files** and never downloads from Lokalise. A PR
that uses a key added to Lokalise since the last strings update must run `./gradlew downloadStrings`
and commit the regenerated files, or wait for the daily strings workflow to bring the key in.
Staging and Play Store builds still download the latest strings before building.

**Verifying whether a string key is "real" (already in Lokalise):** if you find a key in a
`strings.xml` and are unsure whether it actually exists in Lokalise or was hand-added, run
`./gradlew downloadStrings` and re-check the file. Because `downloadStrings` regenerates every
`strings.xml` from Lokalise, a key that **survives** the run exists in Lokalise; a key that
**disappears** was only added locally and would break the build once someone else syncs. Use this
before relying on (or committing code that references) a key you didn't personally add to Lokalise.

### Working with Datadog RUM metrics and SLOs

The `android.*` RUM metrics are generated from RUM events at ingestion, and the Android SLOs divide
one by another. Three rules and two mechanical traps, each learned by breaking one of them.

**A metric that filters on `@view.name` dies silently when navigation naming changes.** It keeps
reporting, it just stops matching, so nothing alerts. Dropping `NavigationViewTrackingEffect` in
the Nav3 migration left `ActivityViewTrackingStrategy` naming every view after the single Activity,
which broke all 18 view-filtered metrics for ten weeks before anyone noticed.
`Navigation3TrackingEffect` in `MainActivity`, composed right before `HedvigApp` and wired off `Backstack.entries`, is what keeps them
working. Monitor 124820537 now watches for a recurrence.

A destination that an analytics query names should implement `AnalyticsNamed` and pin the exact
string that query matches, so a rename is safe. `AnalyticsNameTest` fails when a pinned name
changes, which is a prompt to check the matching Datadog filter. Use an action (`@action.name`)
only to count an event rather than a screen, since a view is reported again on every resume.

**An SLO's numerator and denominator must be the same RUM event type.** A `resource` event and an
`error` event are different populations, so subtracting one from the other is not a failure rate.
Write the numerator as the denominator's filter plus `@resource.status_code:[500 TO 599]` and nothing
else, so failures are a subset of attempts by construction. `Claims flow (Android)` spent nineteen
days alerting at 93% because it divided failed CDN image loads by successful claim-chat calls.

**Never widen a `@view.name` filter to a package wildcard for chat or login.** The chat wildcard
`com.hedvig.android.feature.chat.navigation.*` also matches `Inbox` and inflates the denominator by
about 10%; login's would pull in `LoginKey`, `OtpInputKey` and `GenericAuthCredentialsInputKey`. Both
need explicit single-name filters. Claim flow is the exception where the wildcard is intended.

**Two mechanical traps.** `event_type` cannot be changed with `pup rum metrics update`: the PATCH
returns 200, applies the filter and silently discards the event type. It needs a delete and recreate,
and that does **not** purge the existing timeseries, so rebuilding under the same name leaves the SLO
dividing two definitions for a whole window. Create the replacement under a new name instead: a new
metric starts empty and is not retroactive, so the SLO reads correctly immediately. Separately, the
RUM query links embedded in a monitor's notification message are frozen copies of a filter that
nothing validates, so re-check them whenever the metric changes.

## Desktop app

Every feature module except `feature-impersonation` is KMP with its code in `commonMain`, and `:app-desktop` runs the shared `HedvigApp` as a desktop (JVM) app: `./gradlew :app-desktop:run` (staging; `-Phedvig.desktop.production=true` for production). What works there, the seams, the skips, the iOS debt and the recipe for converting a module are in `docs/superpowers/specs/2026-11-12-desktop-app-as-built.md`.

**The commonMain rule.** A module with only JVM and Android targets compiles `commonMain` against the JDK, so nothing stops it reaching code iOS cannot compile. `commonMain` may not use `java.*`, `javax.*`, `android.*`, Android-only `androidx` artifacts, libraries without iOS artifacts, or `hedvig.jvm.library` modules; such code goes behind a seam. `./gradlew checkCommonMainImports` (run by CI and by `./gradlew check`) fails on `java.*`, `javax.*`, `android.*` and Android-only `androidx` packages and declarations (such as `LocalContext`), imported or fully qualified. `config/commonMain-import-allowlist.txt` takes a file, or a file plus one forbidden name; keep feature code off it. A multiplatform port under an `androidx` path (such as JetBrains' `androidx.core.bundle`) is allowed by adding its sub-package to `allowedCommonMainSubPackages` in `CommonMainImportGuard.kt`. The guard does not check third-party libraries, and it misses members of a JDK type reached through a typealias, such as `Uuid.randomUUID()` on benasher's `Uuid` (`java.util.UUID` on the JVM) or `toLanguageTag()` on `CommonLocale`. Check those by hand; only an iOS compile catches them.

**Seams.** Declare a module-local `expect` next to its caller: the Android `actual` holds the Android code unchanged, the JVM `actual` the simplest honest desktop behaviour, plus a `nativeMain` actual if the module compiles for iOS. For an injected type, put the interface in `commonMain` and a `@ContributesBinding` in `androidMain` and in `jvmMain`, never a default in `commonMain` (see the Metro KMP rule), so a missing desktop binding fails to compile. A JVM binding that needs a file location takes `@DesktopDataDirectory`. Where desktop support would complicate `commonMain` and make the Android code worse, the desktop actual renders `NotAvailableOnDesktop()` (`design-system-hedvig` `jvmMain`) instead, never a crash or a silent no-op, and the as-built file records it.

**JVM graph tests.** `:app-desktop` `jvmTest` catches what the Android build cannot: `DesktopGraphTest` builds every ViewModel and factory from the real desktop graph, so a missing JVM binding fails there, and `DesktopEntryProviderTest` checks that `hedvigEntryProvider` registers every serializable key exactly once. Most modules with JVM bindings also have a `Jvm<Name>BindingsTest` or `Jvm<Name>GraphTest` building a small graph from their JVM contributions.

**Build rule.** A `feature-*` module must not depend on `:app-shell`; `configureFeatureModuleGuidelines()` in `hedvig.gradle.plugin` fails the build. Take a `navigateToX` lambda in the entries function instead.

## Reads for the iOS app

The iOS app calls shared Kotlin through `:umbrella`. A feature that serves iOS writes a `FooService` class of plain
`@NativeCoroutines suspend fun x() = iosReadOrThrow { ... }` reads, contributes an `AppScope` component exposing it,
adds an extension `IosGraphHolder.fooService()` that returns it via `component<...>()`, and adds its module to
`projectsToExport` in `app/umbrella/build.gradle.kts`. Name the class for what it serves, never `...Reads` or
`...Client`: the client is the iOS app's `FooClientOctopus`, which wraps the service behind the feature's client
protocol. A read made before login injects `@PublicApolloClient ApolloClient`. The iOS Apollo clients keep no
normalized cache, so `watch`, `safeWatch` and `apolloStore` are not available there. The worked example is the
`IosGraphHolder` KDoc in `:ios-data-bridge`.

### Export a module or annotate a type

A type does not need its module exported to be usable from Swift. Kotlin adds every type that an exported API mentions
in a signature to the framework header, wherever it lives. The only difference is the name: a type from a module that is
not exported gets the module name as a prefix (`Core_datastore_publicDeviceIdFetcher`). Two ways to give it a clean name:

- **Export the module** (`projectsToExport`). Its whole public API goes into the header, the linker keeps all of it and
  everything it reaches, and all of it becomes callable from Swift. Right for a module whose purpose is to serve iOS,
  such as one holding reads.
- **Annotate the type** with `@ObjCName(name = "HedvigSharedX", swiftName = "X", exact = true)`. Only that type comes
  in. Right for the odd type Swift has to name or implement from a module that otherwise has nothing for iOS
  (`Flavor`, `DeviceIdFetcher`, `AccessTokenFetcher`). The `HedvigShared` prefix on the Objective-C name avoids clashes,
  since Objective-C has no namespaces.

Decide by what the module's public API reaches, not by its size: exporting `network-clients` cost about 2.9 MB because it
reaches Apollo, Arrow and Okio, while a small leaf module costs close to nothing. When unsure, measure the shipped
framework both ways. The budget is 20 MB, so prefer whichever reads better unless the export is expensive.

## Debugging

### Seeing a composable without a device

Neither path needs an emulator, a device, Android Studio or an app install. Pick by the question:

- **"Does what I built look right?"** Render its `@Preview` with the `render-previews` skill, in
  any module, Android-only ones included. This is the check to run before calling a UI change done.
- **"Which of these candidates?"** In a KMP module with a JVM target, the
  `render-composables-on-jvm` skill composes throwaway variants side by side without touching
  committed code; its text shaping is Skia's, so the winner is confirmed through its preview. In an
  Android-only module, `render-previews` with one edit per candidate.

### Network traffic on a device

Debug builds (`com.hedvig.dev.app`) record every call made through the main Ktor client, with full
request and response bodies, in Chucker's on-device database. When debugging anything that involves
backend data on a device or emulator (a screen showing wrong data, an unexpected error, whether a
call happened at all), read what was actually sent and received with the `inspect-network-traffic`
skill instead of inferring it from the code.

### Common Issues

**Build fails with "Cannot find schema":**
```bash
./gradlew downloadOctopusApolloSchemaFromIntrospection
```

**Missing translations:**
```bash
./gradlew downloadStrings
```

**App crashes on process-death restore / "polymorphic serializer not found":**
- The module declaring the key is missing `navKeys()` in its `hedvig {}` block, or the key isn't `@Serializable`.

**Metro "cannot find binding" / duplicate binding errors:**
- Check the type is contributed (`@ContributesBinding`/`@Provides`/`@ContributesIntoMap`) into `AppScope`.
- Confirm `metro.generateContributionProviders=true` is present in `gradle.properties`.

**Runtime crash `IllegalArgumentException: Unknown model class …ViewModel` (at `MetroViewModelFactory`):**
- The VM's contribution wasn't merged into `:app`'s graph. The usual cause is an `internal` generated contribution producing an `internal` (cross-module-invisible) `metro/hints` marker. The `:viewmodel-processor` must generate it `public`. See `docs/architecture/navigation-and-di.md` §I.3.1.
- To diagnose, compile `:app` and read the generated graph class. AGP compiles Kotlin itself, so the classes are under `build/intermediates/built_in_kotlinc/<variant>/compile<Variant>Kotlin/classes/`. Use the `release` variant: library modules are release-only, so it is the one variant every module has.
  ```bash
  JAVA_HOME=$(/usr/libexec/java_home) ./gradlew :app:compileReleaseKotlin
  javap -p -c 'app/app/build/intermediates/built_in_kotlinc/release/compileReleaseKotlin/classes/com/hedvig/android/app/di/AppGraph$Impl$ActivityRetainedGraphImpl.class'
  ```
  Check the VM's class is a key of the map `getViewModelProviders()` builds. `:app:compileReleaseKotlin` is cacheable, so verify it actually executed (not `FROM-CACHE`) before trusting the output.

**Dependency resolution failures:**
- Check `~/.gradle/gradle.properties` has GitHub PAT with `read:packages`.

**Ktlint formatting errors:**
```bash
./gradlew ktlintFormat
```

## Module Discovery

Modules are auto-discovered via `settings.gradle.kts`:
- All directories under `app/` with `build.gradle.kts` are included
- Micro-apps under `micro-apps/` are manually included
- No need to manually register new modules

## Performance

- **Build cache** enabled via Gradle Develocity
- **Configuration cache** enabled (incubating)
- **Type-safe project accessors** for faster builds
- **Parallel builds** supported
- **Dependency analysis** plugin monitors dependency health
