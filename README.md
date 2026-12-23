# TapSkip

[Version française](README-fr_FR.md)

TapSkip automatically taps the "Skip" button of ads in the official YouTube app for Android, and
mutes ads while they play. You keep the official app, your Google account and its updates.

> **Status:** first versions. TapSkip has only been tested on a few YouTube versions and phones so
> far: if something does not work, please [report it](https://github.com/TapSkip/tapskip/issues).

## What it does

- As soon as the "Skip" button appears, TapSkip taps it after a short random delay, as a person
  would.
- During every ad, TapSkip mutes the sound, then restores it when the video resumes.
- A quick settings tile pauses or resumes TapSkip in one tap.
- Markers (how TapSkip recognizes YouTube's screen) are updated from this repository, so TapSkip
  keeps working when YouTube changes without needing a new version.

## What it does not do

- It does not block ads: they still load, and you still see them until the "Skip" button appears.
- It does not work in picture-in-picture, where YouTube shows no "Skip" button.
- It does not cover YouTube Music, YouTube Kids or YouTube in a browser.
- It does not modify YouTube, intercept traffic or need root.
- It is not on the Play Store: Google does not allow this use of accessibility services.

## Requirements

- Android 13 or later.
- The official YouTube app.

## Installation

1. Download the APK from the [latest release](https://github.com/TapSkip/tapskip/releases/latest)
   and install it.
2. Open TapSkip and follow the onboarding. Android 13 and later block accessibility services for
   apps installed outside the Play Store, so you will need to allow them:
   Settings → Apps → TapSkip → ⋮ menu → **Allow restricted settings**.
3. Enable the TapSkip service in Settings → Accessibility.

Play Protect may warn about TapSkip because it uses an accessibility service. The source code is
open: you can check what it does.

## Privacy

- No account, no telemetry, no ads, no trackers.
- TapSkip reads the YouTube screen to find the "Skip" button and the ad badge. It keeps nothing of
  it: no video title, no channel, no displayed text. Only counters (ads skipped, time saved) are
  stored, on your phone.
- To know whether YouTube is still in the foreground, TapSkip also reads the names of the other
  apps on screen, never their content.
- TapSkip connects only to GitHub, at most twice a day: once to fetch updated markers, once to
  check for a new version. These connections reveal your IP address to GitHub. You can turn
  them off in the settings ("Network connections").

## Contributing

YouTube changes its interface regularly. The quickest way to help is to report what stops working
and to fix the markers. See [CONTRIBUTING.md](CONTRIBUTING.md).

Documentation:

- [Product requirements](docs/PRD.md)
- [Technical design](docs/TECHNICAL.md)

## License

[GPLv3](LICENSE).

TapSkip is an independent project. It is not affiliated with, endorsed by or sponsored by Google
or YouTube. YouTube is a trademark of Google LLC.
