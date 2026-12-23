# Testing on a phone — TapSkip

[Version française](DEVICE-TESTING-fr_FR.md)

How to install the debug build of TapSkip on an Android phone, capture YouTube screens for the
regression fixtures, and try a marker file before it is merged. The build itself runs in Docker
(see [CONTRIBUTING.md](../CONTRIBUTING.md)); the phone is reached with `adb`.

## 1. What you need

- An Android 13 (API 33) or newer phone with the official YouTube app.
- A USB cable, or the phone and the computer on the same Wi-Fi network.
- The debug APK, built with:

  ```sh
  docker compose run --rm build ./gradlew assembleDebug
  ```

  It is written to `app/build/outputs/apk/debug/app-debug.apk`.

## 2. Install adb

`adb` (Android Debug Bridge) is part of Google's Platform-Tools. Install it on the computer
itself, not in Docker: the rule "Gradle runs only in Docker" is about the build, and Docker Desktop
cannot pass a USB device to a container on Windows or macOS.

| System | Command |
| --- | --- |
| Windows | `winget install Google.PlatformTools` |
| macOS | `brew install --cask android-platform-tools` |
| Debian, Ubuntu | `sudo apt install adb` |
| Fedora | `sudo dnf install android-tools` |

Without a package manager, download "SDK Platform-Tools" from
<https://developer.android.com/tools/releases/platform-tools>, unzip it and add the
`platform-tools` folder to the `PATH`. Open a new terminal, then check:

```sh
adb version
```

## 3. Prepare the phone

1. Settings → About phone → tap **Build number** 7 times to enable the developer options.
2. Settings → System → Developer options → enable **USB debugging**. The menu names vary a little
   between phone makers.
3. Connect the phone with the cable and accept the **Allow USB debugging?** prompt.
4. Check that the phone is listed as `device` (not `unauthorized`):

   ```sh
   adb devices
   ```

Without a cable, use **Wireless debugging** in the developer options: **Pair device with pairing
code** shows an address and a code for `adb pair <address>`, then `adb connect <address>` with the
address shown on the Wireless debugging screen.

## 4. Install the debug build

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug signing key is created once and kept in the `android-user-home` Docker volume, so
every debug APK you build installs over the previous one. If the install fails with
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the APK was signed with another key than the installed one:
built on another computer, or after the volume was deleted. Uninstall first, which also clears the
app's data and turns its accessibility service off:

```sh
adb uninstall io.github.tapskip
```

An APK installed with `adb` is not subject to Android's restricted settings. An APK opened from a
file manager is: before its accessibility service can be enabled, open App info → TapSkip → ⋮ menu
→ **Allow restricted settings**.

## 5. Enable the service

1. Settings → Accessibility → TapSkip → enable it and accept the warning.
2. For the debug capture, allow notifications: App info → TapSkip → Notifications. Without them,
   the capture notification does not show.

The debug build shows a permanent "TapSkip debug" notification while the service runs. If it is
swiped away, or if notifications are allowed later, it comes back as soon as YouTube is on screen.

## 6. Capture YouTube screens

1. Play a video on YouTube until an ad starts.
2. Pull down the notification shade and tap **Capture in 3 s** on the "TapSkip debug"
   notification, then close the shade: the screen is captured 3 seconds later.
3. A message gives the file name, such as `capture-20261218-203000.json`.

Useful cases: an ad before its "Skip" button appears, an ad with the button shown, an ad without
a button, and a video without any ad to compare.

A capture holds the tree of the YouTube window: view ids, class names, bounds and states. Texts
that do not match a known marker are replaced with `…` on the phone before anything is saved;
only the `m:ss` times are kept. Read a capture before sharing it anyway.

## 7. Retrieve the captures

Captures are in the app's private storage, readable only through `run-as`, which works with the
debug build.

```sh
# List the captures
adb shell run-as io.github.tapskip ls files/fixtures

# Copy one to the computer
adb exec-out run-as io.github.tapskip cat files/fixtures/<name>.json > <name>.json
```

On Windows, PowerShell re-encodes what goes through `>` and can damage characters such as `…`.
Run the copy in `cmd`, or go through the phone's temporary folder and `adb pull`, which copies the
bytes as they are:

```sh
adb shell "run-as io.github.tapskip cat files/fixtures/<name>.json > /data/local/tmp/capture.json"
adb pull /data/local/tmp/capture.json <name>.json
adb shell rm /data/local/tmp/capture.json
```

To make a regression fixture out of a capture, see [TECHNICAL.md](TECHNICAL.md) §7.

## 8. Try a marker file

The service uses the marker file bundled in the APK, or a downloaded copy kept at
`files/markers.json` when it is newer ([TECHNICAL.md](TECHNICAL.md) §2.4). With neither, it does
nothing. To try a file before it is merged, put it in place of the downloaded copy:

```sh
adb push markers.json /data/local/tmp/markers.json
adb shell run-as io.github.tapskip cp /data/local/tmp/markers.json files/markers.json
```

The file must be valid ([TECHNICAL.md](TECHNICAL.md) §2.3) and its `markersVersion` higher than
the bundled one's, if any. The file is read when the service starts: turn the service off and on
again in the accessibility settings.

To remove it:

```sh
adb shell run-as io.github.tapskip rm files/markers.json
```

## 9. When you are done

- Turn off USB debugging, or the developer options, if you do not need them anymore.
- If the sound stays muted after a test, raise the media volume: TapSkip also restores it the next
  time the service starts.
