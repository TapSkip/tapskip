# PRD — TapSkip

> Status: draft v0.1 — December 14, 2026
> Personal open source project. The technical design is described in
> [TECHNICAL.md](TECHNICAL.md). French version: [PRD-fr_FR.md](PRD-fr_FR.md).

## 1. Summary

TapSkip is an Android app that automatically skips ads in the official YouTube app. As soon as
the "Skip" button appears, it taps it after a random delay, as a person would. During each ad, it
mutes the sound, then restores it when the video resumes. The user turns it on once and has
nothing else to do.

TapSkip does not modify the YouTube app, intercepts no traffic and does not require root.

## 2. Problem

YouTube ads interrupt videos. Existing solutions all require a trade-off:

| Solution | Trade-off |
| --- | --- |
| YouTube Premium | Paid. |
| ReVanced | Modified app to repatch on every update, Google sign-in through GmsCore. |
| NewPipe and similar | No Google account, no recommendations. |
| DNS filtering | No longer works on YouTube. |

Some users want to keep the official app, their account and its updates, and simply stop having
to tap "Skip".

## 3. Goals and non-goals

### Goals

1. Skip every skippable ad with no user action.
2. Mute every ad and restore the sound when the video resumes.
3. Stay usable for several months without a new version, thanks to remotely updated markers.
4. Collect no data: everything stays on the phone.

### Non-goals

- Blocking or hiding ads (impossible without modifying YouTube).
- Skipping ads before the "Skip" button appears.
- Acting in picture-in-picture (PiP): YouTube does not show the "Skip" button there. Switching to
  picture-in-picture counts as leaving YouTube (F3).
- Covering YouTube Music, YouTube Kids, YouTube on the web or other apps.
- iOS (no equivalent API).
- Publishing on the Play Store (Google forbids this use of accessibility).
- Skipping sponsored segments embedded in videos (SponsorBlock's domain).

## 4. Users

- **Main user:** someone comfortable installing an APK, who keeps the official YouTube app.
- **Contributor:** developer who fixes the markers when YouTube changes its interface.

## 5. User journeys

### 5.1 Installation and first launch

1. The user downloads the APK from the GitHub releases and installs it.
2. On first launch, a guided onboarding:
   1. explains what TapSkip does and what it reads: the content of the YouTube screen, and the
      names of the other displayed apps to know whether YouTube is still in the foreground;
   2. explains how to allow "restricted settings" (Android 13 and later block enabling
      accessibility for a manually installed APK): App info screen → ⋮ menu → "Allow restricted
      settings";
   3. opens the accessibility settings to enable the TapSkip service;
   4. asks for permission to send notifications, explaining that it is only used to announce a
      new version; a refusal does not stop TapSkip from working;
   5. checks on return that the service is active and shows "All set".
3. If a step fails, the onboarding says so and offers to retry the step.

### 5.2 Everyday use

1. The user watches YouTube as usual.
2. An ad starts: TapSkip mutes the sound. YouTube does not say in advance whether the ad will be
   skippable.
3. If the "Skip" button appears (after a variable time: 5 s, 10 s, 20 s…), TapSkip taps it after
   a random delay. The video resumes with sound.
4. Otherwise, TapSkip restores the sound as soon as the ad ends.

### 5.3 Quick pause

The user adds the "TapSkip" tile to the quick settings. A tap pauses the service (nothing is
tapped, the sound is never muted) or resumes it. The state is visible on the tile and in the app.

## 6. Functional requirements

### F1 — Ad detection

- The accessibility service observes **only** the official YouTube app, and only when it is in
  the foreground.
- It detects:
  - the "Skip" button, visible and enabled;
  - the "ad playing" state ("Ad" badge, countdown…).
- Detection relies on a list of **markers**: first, the internal identifiers of the YouTube
  screen elements, which do not depend on the language; as a fallback, labels and descriptions in
  French and English. If YouTube is in another language, only the identifiers work.
- Markers come from a data file (see F6); the matching logic contains no hard-coded label.
- Detection works in full-screen and portrait playback. In the miniplayer, it works if YouTube
  shows the "Skip" button there.

### F2 — Simulated tap

- Random delay before the tap, drawn within the range set by the user (default: **0.4 s to
  1.5 s**, possible bounds 0 s to 5 s). Non-uniform distribution: more quick taps than slow ones,
  to look like a human reaction time.
- The tap is a simulated touch gesture, at a random point in the button's area, away from its
  edges, with a random duration of 40 to 120 ms. If the gesture fails, TapSkip activates the
  button through accessibility.
- The tap is scheduled only once the button is still: if it appears with an animation, TapSkip
  waits for the movement to end.
- Before tapping, check again that the button is still displayed and in the same place.
- A single tap per appearance of the button; at most 2 attempts, then give up until the next ad.
- Never tap outside a detected ad.

### F3 — Muting

- Option on by default, can be turned off.
- Mute the phone's media sound as soon as an ad is detected, skippable or not: YouTube only tells
  when the "Skip" button appears, after a variable delay.
- Restore the sound as soon as the ad ends, YouTube leaves the foreground (another app, home
  screen, switch to picture-in-picture), or the service is paused or stopped.
- Never restore a sound the user had muted themselves before the ad.
- Muting does not depend on the audio output: same behavior on the speaker, wired or Bluetooth
  headphones, with no dedicated option.
- The "muted by TapSkip" state is saved: if the service is killed, it restores the sound at the
  next start.

### F4 — Settings

- Turn muting on or off.
- Random delay range (two-handle slider).
- Pause or resume the service.
- "Network connections": when off, TapSkip never connects to the Internet again (no remote
  markers, no update check).
- Turn the new version notification (F8) on or off.
- Service state (active, paused, disabled in accessibility settings) with a button to fix it.
- Version of the markers in use and date of the last update.
- Links: source code, report an issue, license.

### F5 — Quick pause

- Quick settings tile with three states:
  - **active**: a tap pauses;
  - **paused**: a tap resumes;
  - **unavailable**: the service is disabled in accessibility settings; a tap opens the app on the
    status screen to re-enable it.
- The pause is kept across phone restarts.
- Pausing during an ad muted by TapSkip restores the sound immediately and cancels any pending
  tap.

### F6 — Remote markers

- A marker file is bundled with the app and used by default.
- At most once a day, and only when a network is available, the app downloads the marker file
  from the [TapSkip/tapskip](https://github.com/TapSkip/tapskip) repository (HTTPS, address fixed
  in the code).
- The file contains **only data**: format version, markers version, minimum TapSkip and YouTube
  versions concerned, lists of identifiers and labels. Never code, arbitrary regular expressions or
  URLs.
- Strict validation: maximum size (64 KB), format, text length. An invalid file is ignored and the
  app keeps the last valid version.
- The remote file is kept only if its version is higher than the bundled one.

### F7 — Statistics

- Stored on the phone only.
- Totals: skipped ads, ads without a "Skip" button played silently, estimated time saved.
- Time saved: remaining ad duration at tap time, if YouTube shows it; otherwise a fixed estimate
  of **10 s**.
- "Reset" button with confirmation.

### F8 — Update check

- At most once a day, ask GitHub for the latest published release of the `TapSkip/tapskip`
  repository, excluding prereleases (address fixed in the code).
- If a newer version exists: in-app banner and notification (can be turned off, F4).
- A tap opens the release page in the browser. TapSkip never downloads or installs an APK itself.
- Nothing is checked if "Network connections" is off (F4).

### F9 — Languages

- UI in French and English, following the phone's language; English by default for any other
  language.
- Markers (F1) are independent of TapSkip's UI language. They work in every YouTube language
  through identifiers, and in French and English through labels.

## 7. Non-functional requirements

### Privacy and security

- No telemetry, no ads, no trackers, no account.
- The service reads the content of YouTube's windows only and keeps nothing of that content: no
  video title, no channel, no displayed text. Only the F7 counters are saved.
- To know whether YouTube is still in the foreground, the service also reads the names of the
  other displayed apps, never their content.
- No screen data in the logs, even in debug mode.
- Exception reserved for the debug build, meant for contributors: a deliberate capture of the
  YouTube screen can be saved to create a test case. Texts that are not known markers are replaced
  before saving. This feature does not exist in the published build.
- Only network connections: F6 and F8, to GitHub. They reveal the IP address to GitHub: say so in
  the README and in the onboarding.
- Permissions: Internet access, notifications, accessibility service, and those required by the
  daily checks (network state, restart after a phone reboot). Nothing else; the exact list is in
  the technical design and checked automatically.

### Performance

- Tap within the configured delay range, ±100 ms.
- Processing of an accessibility event in under 5 ms on average; screen reading bounded and only
  when YouTube is in the foreground.
- Negligible battery impact: no background work outside YouTube, apart from the two daily checks.

### Compatibility

- Android **13** minimum, latest stable version targeted.
- YouTube versions: the two latest major versions at release time, tested.

### UI and accessibility

- Material You UI: dynamic colors, light and dark theme following the system.
- The settings screen is itself accessible: TalkBack labels, contrast, system font sizes.
- TapSkip does not interfere with TalkBack or other accessibility services.

## 8. Delivery constraints

- All decision logic can be tested automatically, without a phone.
- The build is reproducible: the same on a contributor's machine and in CI.
- The APK signing key is never in the repository.
- Any added dependency is proposed before it is installed.

Details are in [TECHNICAL.md](TECHNICAL.md).

## 9. Tests

- **Unit:** marker matching, state transitions (skippable ad, non-skippable ad, two back-to-back
  ads, leaving YouTube during an ad, service killed while muted), delay sampling (bounds,
  distribution), marker file validation (valid, invalid, too large, lower version).
- **Regression:** real YouTube screens captured (anonymized), one per YouTube version and per
  case; every fixed bug adds its own.
- **On device:** service start, simulated gesture on a test screen, tile.
- **Manual before release:** checklist on a real phone with the latest YouTube version.

## 10. Distribution and license

- Code on GitHub in the [TapSkip/tapskip](https://github.com/TapSkip/tapskip) repository,
  **GPLv3** license.
- Signed APKs in GitHub releases, with release notes.
- README (English) and README-fr_FR: purpose, limits, installation, restricted settings, privacy,
  contributing markers.
- Name and icon without the YouTube brand or logo. The README states that TapSkip is not
  affiliated with Google.

## 11. Success metrics

No telemetry, so indirect measures:

- More than 95 % of skippable ads skipped on the manual checklist.
- Delay between a YouTube interface change and the markers update: under 7 days.
- "Doesn't work anymore" GitHub issues closed in under 7 days.

## 12. Risks

| Risk | Effect | Mitigation |
| --- | --- | --- |
| YouTube changes its identifiers or labels | No ad skipped anymore | Remote markers (F6), real test cases, several markers per element |
| YouTube moves to server-side inserted ads | Harder detection | Detection through several signals (badge, countdown) |
| Android further restricts accessibility for manually installed APKs | Harder activation | Onboarding updated for each Android version |
| Play Protect flags the app | Worried users | Open code, explanation in the README |
| Takedown request from Google | Repository removed | No YouTube brand, no Google code, no modification of YouTube |
| Sound left muted after a crash | Bad experience | Persistent state, restore at restart (F3) |
