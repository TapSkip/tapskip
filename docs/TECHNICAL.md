# Technical design — TapSkip

> Status: draft v0.1 — December 14, 2026
> Complements the [PRD](PRD.md): the PRD says what and why, this document says how. References F1
> to F9 point to the PRD requirements. French version: [TECHNICAL-fr_FR.md](TECHNICAL-fr_FR.md).

## 1. Architecture

### 1.1 Gradle modules

| Module | Type | Content |
| --- | --- | --- |
| `core` | Pure Kotlin JVM, no Android dependency | Marker model and validation, matching, state machine, delay and tap point sampling, version comparison |
| `app` | Android application | Accessibility service, muting, tile, WorkManager, DataStore, Compose Material 3 UI (dynamic colors, light or dark theme following the system) |
| `tools` | Kotlin JVM | Build tasks: validation of `markers/markers.json`, permission check of the merged manifest |

`app` and `tools` depend on `core`. `core` depends on nothing but the Kotlin standard library and
the JSON library (§9).

### 1.2 Identifiers

- `applicationId` and Kotlin package: `io.github.tapskip`.
- Repository: [TapSkip/tapskip](https://github.com/TapSkip/tapskip).
- `versionName` in semver (`1.2.3`); `versionCode = major × 10000 + minor × 100 + patch`.

### 1.3 Principle: the core decides, Android executes

`core` never sees an Android object. The service turns the screen into a data snapshot
(`ScreenSnapshot`), passes it to the state machine, and executes the decision it returns: a list
of actions, and the time of the next scan. The clock and the random generator are injected: in
tests, everything is deterministic.

```text
AccessibilityEvent or wake-up ─► app: tree scan ─► ScreenSnapshot
                                                          │
                                                          ▼
                              core: AdStateMachine.onSnapshot(snapshot, now)
                                                          │
                                                          ▼
           Decision: actions (Tap, Mute, Unmute, RecordSkip, RecordMuted) + wakeUpAtMs
                                                          │
                                                          ▼
                     app: dispatchGesture, AudioManager, DataStore, one Handler timer
```

The app keeps a single timer, set to `wakeUpAtMs` by every decision (`null` cancels it). When it
fires, the app scans the screen and passes the snapshot to the machine, even without an event. All
the timing rules of §4 therefore live in `core`. Pause and settings changes are inputs too
(`onPausedChanged`, `onSettingsChanged`) and return a decision.

## 2. Markers (`markers.json`)

### 2.1 Locations

- Single source in the repository: `markers/markers.json`.
- A Gradle task (`copyMarkers`) copies it on every build into a generated directory under
  `app/build/`, added to the assets of every variant: the file bundled in the APK is always the
  repository's, and no generated file sits in the source tree.
- Remote URL, fixed in the code:
  `https://raw.githubusercontent.com/TapSkip/tapskip/main/markers/markers.json`.
  Any file merged into `main` is therefore published: CI validates it first (§8.2).

### 2.2 Schema (version 1)

```json
{
  "schemaVersion": 1,
  "markersVersion": 12,
  "minAppVersionCode": 10000,
  "minYouTubeVersionCode": 0,
  "elements": {
    "skipButton": [
      { "viewId": "skip_ad_button" },
      { "contentDescription": { "match": "startsWith", "values": ["Ignorer", "Skip"] } }
    ],
    "adActive": [
      { "viewId": "ad_badge" },
      { "text": { "match": "equals", "values": ["Annonce", "Sponsorisé", "Ad", "Sponsored"] } }
    ],
    "adCountdown": [
      { "viewId": "ad_countdown" }
    ]
  }
}
```

The identifiers and labels above are examples: the real values are collected from YouTube (§7).

| Field | Type | Rule |
| --- | --- | --- |
| `schemaVersion` | integer | Must be a version the app supports (currently `1`) |
| `markersVersion` | integer | ≥ 1; increases on every change to the file |
| `minAppVersionCode` | integer | ≥ 0; file ignored if the installed app is older |
| `minYouTubeVersionCode` | 64-bit integer | ≥ 0; file ignored if the installed YouTube is older; `0` = all |
| `elements` | object | Known keys only (table below) |

| Element | Required | Meaning |
| --- | --- | --- |
| `skipButton` | yes | The tappable "Skip" button |
| `adActive` | yes | A sign that an ad is playing ("Ad" badge, countdown…) |
| `adCountdown` | no | The node that shows the ad's remaining time |

Each element is a list of **criteria**; a node matches the element if it meets at least one
criterion. A criterion has exactly one of these keys:

- `viewId`: compared to the part of `viewIdResourceName` after `:id/`, exactly;
- `text` or `contentDescription`: `{ "match": "equals" | "startsWith" | "contains", "values": [...] }`.

Texts are normalized on both sides before comparison: Unicode NFC, non-breaking spaces replaced
by spaces, leading and trailing spaces removed, lowercase (`Locale.ROOT`).

Prefer `viewId` criteria: they work whatever YouTube's language. Text criteria, in French and
English, are only a fallback for when an identifier changes. Each required element should have
at least one `viewId` criterion.

### 2.3 Validation

The validator, in `core`, is shared by the app, CI and tests. A file is rejected as a whole at the
first deviation:

- size > 64 KiB (reading stops at 64 KiB + 1 byte, without loading the rest);
- invalid UTF-8, invalid JSON (strict: no comments, no trailing commas, no unquoted keys);
- unknown key, unexpected type, missing required field;
- integer not written as a JSON integer (`"1"`, `1.0` and `1e0` are rejected), or out of the
  range given in the table above;
- unsupported `schemaVersion`, checked before the other keys: a file written for a newer schema
  is reported as such rather than as having unknown keys;
- empty required element (the optional `adCountdown` may be absent or an empty list);
- criterion without exactly one key;
- more than 32 criteria per element, more than 16 values per criterion, empty `values` list (the
  criterion would match nothing);
- empty string, string longer than 128 characters (counted in UTF-16 code units), or string
  containing a control character;
- text value that is empty once normalized (§2.2): with `contains` or `startsWith`, it would match
  every node.

The rejection reason gives the location of the first deviation, for example
`elements.skipButton[0].text.values[1]: must not be blank`. It quotes nothing from the file but
key names and numbers.

The format allows no regular expression, no code and no URL: there is no field to carry one.

### 2.4 Choosing the active marker set

When the service starts and after every successful download:

1. load the bundled file (always valid: CI checked it);
2. load the cached remote file (`filesDir/markers.json`), if it exists and is still valid;
3. keep the remote file only if its `markersVersion` is higher than the bundled one and if
   `minAppVersionCode` and `minYouTubeVersionCode` are met; otherwise the bundled one. If the
   YouTube version cannot be read, only `minYouTubeVersionCode = 0` is met.

With neither file, the service scans nothing.

The YouTube version comes from `PackageManager.getPackageInfo`, which requires declaring
`<queries><package android:name="com.google.android.youtube" /></queries>` in the manifest.
This is not a permission.

### 2.5 Download (F6)

- 24 h `PeriodicWorkRequest`, `NetworkType.CONNECTED` constraint, unique name, `KEEP` policy.
  Scheduled when the service starts and when the main screen opens, that is after
  the onboarding.
- `HttpURLConnection`, HTTPS only, 10 s connect and read timeouts, `If-None-Match` header with
  the previous ETag: a `304` response costs almost nothing. The ETag is sent only if the
  downloaded file still exists: otherwise a `304` would leave nothing to use.
- Redirects are not followed. The `User-Agent` is `TapSkip`: Android's default one names the phone
  model and the system version.
- Valid file: written to a temporary file then renamed (atomic write), ETag saved, service and
  main screen notified. Invalid file: ignored, the previous cache stays.
- Nothing happens if the "Network connections" setting is off: the work is cancelled and the
  worker also checks the setting when it starts.
- At most one connection a day: a failed check is not retried before the next day. The date
  (`markersCheckedAt`) is saved at every attempt, even a failed one, and sets the initial delay of
  the work: turning the setting off and on again does not connect a second time the same day.

## 3. Reading the screen

### 3.1 Service configuration

`res/xml/accessibility_service.xml`:

| Attribute | Value |
| --- | --- |
| `packageNames` | `com.google.android.youtube` |
| `accessibilityEventTypes` | `typeWindowStateChanged \| typeWindowContentChanged \| typeWindowsChanged` |
| `accessibilityFlags` | `flagReportViewIds \| flagRetrieveInteractiveWindows` |
| `canRetrieveWindowContent` | `true` |
| `canPerformGestures` | `true` |
| `notificationTimeout` | `100` (ms) |

`flagRetrieveInteractiveWindows` gives the list of displayed windows (`getWindows`), used to know
whether YouTube is in the foreground (§3.2). For other windows, the service reads only the package
name, never their content.

### 3.2 Scan

- Triggered by an event, at most once every 100 ms (later events are coalesced).
- **Foreground:** YouTube is in the foreground if the active application window
  (`AccessibilityWindowInfo.TYPE_APPLICATION`, `isActive`) belongs to
  `com.google.android.youtube` and is not in picture-in-picture
  (`isInPictureInPictureMode == false`). Otherwise, no traversal: the snapshot is
  `youTubeForeground = false`.
- Breadth-first traversal of the YouTube window, bounded to 40 levels (the root is level 1) and
  2,000 nodes per scan. The traversal is done by `core` (`ScreenScanner`) through the
  `ScreenNode` interface, which the app implements on top of `AccessibilityNodeInfo`: the
  regression fixtures (§7) go through the same code. Reading a child costs a call to the system,
  so no more children are read than the scan can still visit.
- Each node is turned into a `NodeView` (view id, text, description, bounds, visible, enabled),
  handed to `core` for classification, then dropped. Nothing is kept between two scans.
- Classification rules:
  - a node that is not visible matches no element;
  - `skipButton` also requires the node to be enabled; if several nodes match, the first one in
    breadth-first order wins;
  - `viewId` criteria are compared to the part after `:id/`, or to the whole view id if it has
    no `:id/`; texts are normalized (§2.2) only when a text criterion needs them;
  - `remainingMs` is read from the text of the `adCountdown` node, or from its description when
    the text has none; a matching node with no readable time does not stop the search for
    another one.
- The traversal stops once `skipButton`, `adActive` and a readable `adCountdown` have all been
  found (without `adCountdown` when the marker set has no `adCountdown` criteria), otherwise at
  the end of the tree or at the bounds. Stopping before reading `adCountdown` would lose the
  remaining time, and the time saved (F7) would fall back to the 10 s estimate.

The scan produces a `ScreenSnapshot`:

```kotlin
data class ScreenSnapshot(
    val youTubeForeground: Boolean,   // YouTube in the foreground, not in picture-in-picture
    val adActive: Boolean,
    val skipButton: Rect?,            // only if visible and enabled
    val remainingMs: Long?,           // read from adCountdown, null if missing or unreadable
)
```

`remainingMs` is extracted by `core` code: the last `m:ss` or `mm:ss` pattern in the text. A
pattern stuck to other digits or colons, such as the end of `h:mm:ss`, gives no value rather than
a wrong one. No parsing rule comes from the remote file.

### 3.3 Watching outside events

The `packageNames` filter keeps the service from receiving other apps' events: it does not always
see YouTube leave. During an ad, the machine asks for a scan at least every second
(`wakeUpAtMs`, §1.3); each scan re-reads the window list and produces a
`youTubeForeground = false` snapshot if YouTube is no longer in the foreground (another app, home
screen, picture-in-picture). Outside an ad, the machine asks for no wake-up.

## 4. State machine

### 4.1 States

```mermaid
stateDiagram-v2
    [*] --> OutsideYouTube
    OutsideYouTube --> Video : YouTube in foreground
    Video --> Ad : adActive
    Ad --> TapScheduled : skipButton still for 2 scans
    TapScheduled --> TapSent : delay elapsed, button unchanged
    TapScheduled --> TapScheduled : button moved (new attempt)
    TapScheduled --> GaveUp : button moved, attempt 2 done
    TapScheduled --> Ad : button gone at tap time
    TapSent --> Ad : button gone (skip recorded)
    TapSent --> TapScheduled : button still there after 1 s, attempt 2
    TapSent --> GaveUp : button still there after 1 s, attempt 2 done
    GaveUp --> Video : ad ends
    Ad --> Video : ad ends
    TapScheduled --> Video : ad ends
    TapSent --> Video : ad ends
    Video --> OutsideYouTube : YouTube leaves the foreground
```

From every state, `YouTube leaves the foreground` leads to `OutsideYouTube` and pausing leads to
`Paused` (not drawn); resuming leads to `OutsideYouTube`, and the next scan puts the machine back
in place.

| State | Meaning |
| --- | --- |
| `OutsideYouTube` | YouTube not in the foreground: another app, home screen, picture-in-picture |
| `Video` | YouTube displayed, no ad |
| `Ad` | Ad playing, "Skip" button absent (not yet shown, or never) |
| `TapScheduled` | Delay drawn, tap pending |
| `TapSent` | Gesture sent, waiting for the button to disappear |
| `GaveUp` | Two attempts with no effect, nothing more until the next ad |
| `Paused` | Service paused: no tap, no muting |

### 4.2 Rules

- **End of ad:** `adActive` absent for 500 ms in a row. The delay avoids muting and unmuting
  between two back-to-back ads.
- **Ad type:** YouTube does not announce whether an ad will be skippable; the button appears after
  a variable time. The machine therefore does not classify ads: it stays in `Ad` until the button
  appears or the ad ends.
- **Wake-ups:** during an ad, the machine asks for a scan at the next of these times: the end of
  the ad (500 ms after the last ad sign), the still-button check, the tap, the check after a tap,
  and in any case one second later (§3.3). A time already passed that waits for another condition
  (such as an ad sign at tap time) is left to the one-second scan.
- **Still button:** the button may appear with an animation. The machine moves to `TapScheduled`
  only when two successive scans give the same bounds. On first sight, it asks for a check scan
  150 ms later, without waiting for a new event. This wait counts toward the drawn delay: the tap
  is due at the first sight of the button plus the delay, so it stays within the configured
  range. If standing still took longer than the delay, the tap happens at once.
- **Tap:** on entering `TapScheduled`, the machine draws the delay and the gesture (§5) and asks
  for a scan when the tap is due. At that scan: button gone → back to `Ad`; button moved → the
  attempt counts and a new one is scheduled with a new delay from now; otherwise it returns
  `Tap(action, bounds)` and moves to `TapSent`.
- **After a tap:** button gone → `RecordSkip` (§4.4) and back to `Ad`, where the end of the ad is
  awaited; button still there 1 s after the tap → new attempt, or `GaveUp` after the second.
- **Attempts:** at most 2 per ad. An attempt is a gesture or, if `dispatchGesture` returns
  `false` or calls `onCancelled`, an `ACTION_CLICK` on the node: the fallback is done by the app
  within the same attempt. A successful skip resets the attempts: the next ad of the same ad
  period (back-to-back ads) gets its own two.
- **Click target:** the app looks for the first visible node, in breadth-first order and within
  the scan bounds, whose bounds equal the button's; if it is not clickable, its closest clickable
  ancestor, up to 4 levels up, and otherwise the node itself. A click that fails leaves the button
  on the screen: the check 1 s after the tap counts it as a failed attempt.
- **Never tap outside an ad:** a tap is scheduled only if `adActive` is true in the current
  snapshot, and `Tap` is returned only if it is still true in the snapshot taken when the tap is
  due; otherwise the machine waits for the ad sign or for the end of the ad.

### 4.3 Muting (F3)

Muting is decided from the state and the settings:

- "Mute sound" option off, or `Paused`: never;
- on entering `Ad`: mute;
- the sound stays muted until the ad ends (back to `Video` or `OutsideYouTube`), including while
  tapping "Skip". Between two back-to-back ads, it is not restored (§4.2, end of ad);
- turning the option off during an ad restores the sound at once; turning it on mutes at once;
- pausing or leaving YouTube during an ad restores the sound.

Execution in `app` (`MuteController`):

1. Before muting, read `AudioManager.isStreamMute(STREAM_MUSIC)`. Already muted by the user: do
   nothing and record nothing.
2. Save `mutedByTapSkip = true` in DataStore, **then** call `ADJUST_MUTE`. If the process dies in
   between, the restore at the next start has no effect.
3. To restore: if `mutedByTapSkip` is `true`, `ADJUST_UNMUTE` then `mutedByTapSkip = false`.
   If the stream is no longer muted, the user restored it: only `mutedByTapSkip = false`.
4. If the user restores the sound during the ad, TapSkip forgets the muting and does not mute
   again before the next ad.
5. `onServiceConnected` (including after a phone restart): if `mutedByTapSkip` is `true`,
   restore. Same in `onUnbind` and `onDestroy`.

### 4.4 Statistics (F7)

- `RecordSkip(savedMs)` when the button disappears after a tap: `savedMs = remainingMs` read at
  tap time, or 10,000 ms if it was missing.
- `RecordMuted` at the end of an ad period whose sound was muted by TapSkip and that had no
  successful skip: an ad without a "Skip" button, or whose button could not be tapped, played
  silently. The machine does not know whether `MuteController` actually muted: the app counts
  `RecordMuted` only if it did during this ad period, not when the user had muted already.
- Nothing is recorded when YouTube leaves the foreground or the service is paused during an ad.
- Counters are integers in DataStore; no screen data is attached to them.

## 5. Algorithms

### 5.1 Delay before the tap (F2)

Beta distribution with parameters (2, 5), scaled to the configured range:

```text
delay = min + (max − min) × X,   X ~ Beta(2, 5)
```

- Mode at 20 % of the range, mean at 29 %: most taps are quick, a few slower, like a human
  reaction time. With the default range (0.4 – 1.5 s): mode 0.62 s, mean 0.71 s.
- Sampling without a library: for integer parameters, Beta(2, 5) is the 2nd smallest of 6 uniform
  draws on [0, 1].
- If `min = max`, the delay is `min`.

### 5.2 Gesture point and duration

- Allowed area: the button's bounds shrunk by 25 % on each side (the central quarter of its area).
- On each axis, the mean of two uniform draws within the area: triangular distribution, denser in
  the center.
- Duration: uniform integer from 40 to 120 ms.
- Gesture: a `Path` reduced to one point (`moveTo`), a `StrokeDescription(path, 0, duration)`.
- Button smaller than 8 px on a side: no gesture, `ACTION_CLICK` directly.

### 5.3 Version comparison (F8)

Semver `major.minor.patch` compared numerically. A release tag that does not exactly follow the
`vX.Y.Z` format is ignored.

## 6. Android components

### 6.1 Settings and state (DataStore Preferences)

| Key | Type | Default | Role |
| --- | --- | --- | --- |
| `paused` | boolean | `false` | Pause (F5), kept across restarts |
| `muteEnabled` | boolean | `true` | F3 |
| `delayMinMs`, `delayMaxMs` | integer | 400, 1500 | Delay range, 0 – 5000 |
| `networkEnabled` | boolean | `true` | F6 and F8 |
| `updateNotifications` | boolean | `true` | F8 |
| `mutedByTapSkip` | boolean | `false` | F3, restore after a crash |
| `statSkipped`, `statMuted`, `statSavedMs` | long | 0 | F7 |
| `markersEtag`, `markersCheckedAt` | string, long | — | F6 |
| `updateCheckedAt` | long | — | F8 |
| `updateLatestTag` | string | — | F8, banner |
| `updateNotifiedTag` | string | — | F8, one notification per version |
| `onboardingDone` | boolean | `false` | Onboarding |

The service observes the DataStore flow: a settings change applies without a restart.

### 6.2 Tile (F5)

- `TileService` in active mode (`META_DATA_ACTIVE_TILE`), declared toggleable
  (`META_DATA_TOGGLEABLE_TILE`). The accessibility service requests an update with
  `requestListeningState` when it starts or stops, and on every change of the settings it
  observes, `paused` included, whether it comes from the tile or from the app's screen.
- States: active, paused, unavailable (service disabled in accessibility settings). In the last
  case, a tap opens the app on the status screen, after unlocking if the phone is locked.
  "Unavailable" is shown as an inactive tile with its own subtitle, not as
  `Tile.STATE_UNAVAILABLE`: Android ignores taps on such a tile.
- Pausing: `paused = true`; the machine moves to `Paused`, which cancels the scheduled tap and
  restores sound muted by TapSkip.

### 6.3 Update check (F8)

- 24 h `PeriodicWorkRequest`, same constraints as §2.5, and same rules: no retry before the next
  day, date (`updateCheckedAt`) saved at every attempt, redirects not followed. It is a work of
  its own: with the markers, TapSkip connects at most twice a day.
- `GET https://api.github.com/repos/TapSkip/tapskip/releases/latest` (the API itself excludes
  drafts and prereleases), headers `Accept: application/vnd.github+json` and
  `User-Agent: TapSkip/<versionName>`, no authentication.
- Only `tag_name` is read, and an answer over 1 MB is ignored. The opened URL is built by the app:
  `https://github.com/TapSkip/tapskip/releases/tag/<tag>`, after validating the tag format. The
  app follows no URL provided by the response.
- The latest tag is saved in `updateLatestTag`. The main screen shows a banner while it is higher
  than the installed version, even when the notifications are refused.
- "Updates" notification channel, default importance; a single notification per version. The tag
  is saved in `updateNotifiedTag` only if the notification could be sent: when the user allows
  the notifications later, the next check announces the version.

### 6.4 Onboarding

- Service state: does `AccessibilityManager.getEnabledAccessibilityServiceList` contain TapSkip's
  component.
- Shown on launch until it is completed (`onboardingDone`), then the main screen. Five steps:
  welcome, restricted settings, activation, notifications, final check; each step after the first
  has a "Back" button.
- Restricted settings: the app cannot read this state, nor whether the service can be enabled. It
  opens the App info screen (`ACTION_APPLICATION_DETAILS_SETTINGS`) with explanations; the check
  is the one of the activation step, whose failure message points back to this step.
- Activation: `ACTION_ACCESSIBILITY_SETTINGS`, then a state check in `onResume`. Still disabled
  on return: the step says so and offers to retry. The user may also go on without enabling it
  ("Later"); the final check then says that ads will not be skipped and offers to go back, or to
  finish anyway, and the main screen shows the service as disabled.
- Notifications: `POST_NOTIFICATIONS` is requested at the dedicated onboarding step, skipped if
  already granted. A refusal is accepted without insisting; the in-app banner (F8) still shows.

### 6.5 Permissions

| Permission | Origin | Use |
| --- | --- | --- |
| `INTERNET` | declared | F6, F8 |
| `POST_NOTIFICATIONS` | declared | F8, requested at runtime |
| `BIND_ACCESSIBILITY_SERVICE` | protects the service | F1 |
| `BIND_QUICK_SETTINGS_TILE` | protects the tile | F5 |
| `ACCESS_NETWORK_STATE` | WorkManager | Network constraint |
| `RECEIVE_BOOT_COMPLETED` | WorkManager | Rescheduling after a restart |
| `WAKE_LOCK` | WorkManager | Running the work |
| `FOREGROUND_SERVICE` | WorkManager | Removed (`tools:node="remove"`) |
| `<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX Core | Removed (`tools:node="remove"`), with its `<permission>` declaration: only used before Android 13 |

The `app:checkPermissions` task, run by `check`, reads the release's merged manifest through the
variant API and fails if its `uses-permission` list differs from the declared and library
permissions of this table, removed ones excepted, or if it declares a `<permission>`. It lives
in `app` rather than `tools` because it needs the app's merged manifest artifact.

### 6.6 Logs

A single entry point, `TapLog`, which accepts only an enumerated event type (state transition,
scan duration, gesture result, marker version). There is no function to log a free string: no
screen text can end up in the logs.

## 7. Regression fixtures

### 7.1 Capture

- Feature present **only in the debug variant**: the "Capture in 3 s" action of the debug
  notification records the YouTube application window 3 s later, which leaves time to close the
  notification shade. The tree is copied within the bounds of a scan (§3.2).
- Anonymization happens on the phone, before anything is written: texts and descriptions that
  match no text criterion of the known markers (for their own field) are replaced with `"…"`,
  followed by the `m:ss` times they contained, so that an ad countdown keeps its remaining time:
  `"Ad · 0:12"` becomes `"… 0:12"`. View ids, classes, bounds and states are kept. Until a marker
  file exists, every text is masked.
- The file, named `capture-<date>-<time>.json`, is written to the app's private storage, then
  retrieved with `adb exec-out run-as io.github.tapskip cat files/fixtures/<name>.json`.
- The release variant does not contain the feature.

### 7.2 Format

`core/src/test/resources/fixtures/<youTubeVersion>/<case>.json`:

```json
{
  "youTubeVersion": "20.49.37",
  "case": "skippable-button-visible",
  "tree": { "viewId": "…", "className": "…", "text": "…", "contentDescription": "…",
            "bounds": [0, 0, 1080, 2400], "visible": true, "enabled": true,
            "children": [] },
  "expected": { "adActive": true, "skipButton": true, "remainingMs": 12000 }
}
```

- `bounds` is `[left, top, right, bottom]`; null node fields and empty `children` are left out.
- A fresh capture has `"expected": null`: the contributor fills it in, and renames `case` and the
  file, before adding the fixture.

The test loads each fixture, scans it with the markers from `markers/markers.json` and compares
the result with `expected`. Every fixed bug adds its fixture.

## 8. Build, CI and releases

### 8.1 Local build in Docker

- `compose.yaml`, `build` service: image with the JDK required by the chosen Android Gradle Plugin
  version (set when the project is created) and the Android SDK (cmdline-tools, platform and
  build-tools for `compileSdk`), repository mounted at `/workspace`, Gradle cache in a named
  volume.
- Debug signing key: `ANDROID_USER_HOME` points to a second named volume, `android-user-home`,
  where the Android Gradle Plugin creates the key once. Every debug APK is signed with the same
  key and installs over the previous one; a new container would otherwise create a new key.
  Release signing is not affected (§8.3).
- Command: `docker compose run --rm build ./gradlew assembleDebug`.
- `compileSdk` and `targetSdk`: latest stable API; `minSdk`: 33. Versions pinned in
  `gradle/libs.versions.toml`.

### 8.2 CI (GitHub Actions)

On every pull request and every push to `dev` and `main`, in the same Docker image:

1. `./gradlew check`: `core` unit tests (fixtures included), Android lint, style (ktlint);
2. `core` coverage (Kover): at least 70 % of lines, otherwise failure;
3. `tools:validateMarkers`: `markers/markers.json` is valid and, if the file changed,
   `markersVersion` is higher than in the reference version: the target branch for a pull
   request, the previous commit (`HEAD~1`) for a push;
4. `app:checkPermissions` (§6.5).

Steps 3 and 4 run inside `check`, so a local check runs them too. The build image has no git: the
workflow checks out the whole history, extracts the reference marker file into `build/` and
passes its path in `MARKERS_REFERENCE`. Without that variable, as in a local check,
`validateMarkers` only checks validity.

Instrumented tests (service start, gesture on a test screen, tile) run on an emulator in a
separate job.

### 8.3 Releases

Triggered by a `vX.Y.Z` tag, after the maintainer approves the run:

1. check that the tag is on `main`;
2. `./gradlew check koverVerify assembleRelease`, without any secret;
3. check that the package and the version read from the APK match the tag;
4. signing with `apksigner`, in a container of its own, without network, after the Gradle build:
   the key is decoded from the `SIGNING_KEYSTORE_BASE64` secret in memory only (tmpfs), with
   `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. No plugin or library
   can read it, and it disappears with the container;
5. `apksigner verify`;
6. **draft** GitHub release with the APK, its SHA-256 checksum and generated release notes. The
   maintainer rewrites the notes, tests the APK and publishes it by hand: until then, the update
   check (§6.3) does not see it.

The four secrets belong to a `release` GitHub environment, limited to `v*` tags: a workflow run from
a branch cannot read them. No cache is used, since another workflow could have written to it. The
scripts are in `scripts/release/`, and the steps for the maintainer in [RELEASING.md](RELEASING.md).

## 9. Proposed dependencies

None is installed until it is approved.

| Dependency | Module | Reason |
| --- | --- | --- |
| Kotlin, Android Gradle Plugin | all | Language and build |
| kotlinx.serialization (JSON) | `core` | Strict reading of `markers.json` and of the GitHub response |
| Jetpack Compose (BOM), Material 3, Activity Compose | `app` | UI |
| AndroidX DataStore Preferences | `app` | Settings, state, statistics |
| AndroidX WorkManager | `app` | Daily checks |
| JUnit 5 | `core`, `tools` | Unit tests |
| ktlint (Gradle plugin) | all | Kotlin style, checked in CI |
| Kover | `core` | Coverage measurement, 70 % threshold |
| AndroidX Test, Espresso | `app` | Instrumented tests |
| Android emulator action for GitHub Actions | CI | Instrumented tests in CI |

No HTTP client (`HttpURLConnection` is enough), no dependency injection, no logging library.
