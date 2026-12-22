# Glass in the chat screen

Bring the Haze glass look chosen in the glass showcase (`feat/glass-showcase`, module
`feature-glass-showcase`) into the real chat in `feature-chat`.

## The look we are building

- **Header and bottom area:** the messages scroll underneath them. A progressive Haze blur (`hazeBlur`)
  under a soft wash of the background colour, easing out over 48dp centred on the bar's inner edge.
- **Floating controls** (close, attach and option buttons, text field): Haze glass (`hazeGlass`) with
  Haze's own defaults, tinted at 0.35.
- **Per Android version:** refraction on API 33+, blur on 31-32, an opaque fill below 31.

The values come from the showcase's tuning panel ("Copy values").

## Step 0: drop the API checks, in the showcase first

The showcase picks the look per API level itself (`blurAvailable`, `refractionAvailable`, which read
`Build.VERSION`). `feature-chat` is shared code (Android and desktop), where `Build.VERSION` is not
available, and Haze can make that choice itself:

- `hazeGlass` picks its renderer per device: full glass on 33+, a blurred fallback on 31-32, and below 31
  a scrim in `GlassStyle.fallbackColor`. Its docs say callers need no capability check.
- `hazeBlur` draws a scrim in `HazeBlurStyle.fallbackColorEffect` below 31, shaped by the same
  progressive mask as the blur.

So in the showcase:

1. Remove `blurAvailable`, `refractionAvailable`, `tintFallback` and the solid fallback wash.
2. Set `fallbackColor` on the glass style and `fallbackColorEffect` on the bar blur.
3. Check the result on API 24, API 32 and the Pixel.

What may change:

- **API 31-32 controls:** they get Haze glass's own blur instead of the blur preset.
- **API 24 bars:** the scrim fades out where the blur does, around the header's bottom edge. Today the
  showcase keeps it solid behind the whole header. If text shows through behind the subtitle, make the
  fallback colour opaque and shift the blur's fade lower.

If the result is acceptable, nothing in the chat needs an API check. If not, keep a small `expect`/`actual`
for the one place that needs it.

## Step 1: layered layout, no visible change

Today the chat stacks everything in Columns, so nothing ever sits over the messages:

- `ChatScreen` (`ChatDestination.kt`): `Column { ChatTopAppBar; Box(weight 1f) { states } }`
- `ChatLoadedScreen` (`ChatLoadedScreen.kt`): `Column { ChatLazyColumn(weight 1f); InChatCrossSellCard;
  ChatBanner; Box { ChatInput } }`, plus a floating `ErrorSnackbar`.

Change both to a `Box`:

- The message list fills the whole screen.
- The top bar aligns to the top.
- A bottom `Column` (cross-sell card, banner, input) aligns to the bottom.
- The list's `contentPadding` takes the measured heights of both. The list is `reverseLayout`, so its
  bottom padding is where the newest message rests.

The top bar is already measured (`topAppBarHeight`). Measure the bottom `Column` the same way, since it
changes height a lot:

- The cross-sell card and the banner animate in and out.
- The text field grows with long messages.
- The keyboard lifts the whole area (the input's `safeDrawing` padding includes the IME).

Keep the solid backgrounds and divider lines in this step, so the screen looks exactly as it does today.
That keeps the step reviewable on its own: any visual difference is a bug.

Check:

- `ChatFollowsNewestMessageTest` still passes: the list follows the newest message when the padding
  changes.
- On a device: the keyboard opens and closes, the banner is dismissed, the cross-sell card animates, a
  long message grows the field, and older pages load when scrolling up.
- The error snackbar still floats over the bottom area.

## Step 2: glass

- **Dependencies:** add `haze-blur` and `haze-glass` to `feature-chat` `commonMain`. Haze publishes
  Android, JVM and iOS artifacts. `haze-blur-materials` is not needed once step 0 drops the preset.
- **Source:** `hazeSource` on the message list.
- **Bars:** port `topScrollEdge` and `bottomScrollEdge` from the showcase, with fixed values instead of
  the tuning state. Remove the bars' solid backgrounds and the divider lines.
- **Controls:** replace the solid `surfacePrimary` fill and outline with glass:
  - the text field's `Surface`
  - the chevron that expands the options
  - the three option squares (camera, images, files)

  The blue send button stays solid.
- **Where the helpers live:** `internal` in `feature-chat` for now. Move them to the design system when a
  second screen needs glass.
- **Desktop:** run `./gradlew :app-desktop:run` and open a chat. Haze's JVM artifacts should render it.
  `checkCommonMainImports` must pass.

## Step 3: the redesigned header

The design replaces the back-arrow `TopAppBar` with a centred title and subtitle and a glass close
button. The design-system `TopAppBar` draws its own opaque `Surface`, so the chat gets its own header
composable rather than a transparency option on the shared one.

The close button pops the back stack with `backstack.popBackstack()`, like the system back gesture.
`navigateUp` stays reserved for a top app bar's back arrow (see CLAUDE.md).

## Branches and PRs

- Work on a `feat/` branch from `develop`, separate from `feat/glass-showcase`.
- The PR titles need the Notion ID of the chat redesign item: find it before opening the first PR.
- Each step is its own PR. Step 1 is a refactor with no visible change, so it reviews quickly.
- Decide separately whether the showcase ships in staging builds or stays a local tool.

## Open questions for design

- Does the AI-gradient background from the showcase belong to the real chat, and in which conversations?
- The 24dp bubble corners and the new bubble padding were only applied in the showcase. Are they part
  of this work?
- Should the cross-sell card and the banner be glass too, or stay solid cards that float over the
  messages?
