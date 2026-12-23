# Releasing — TapSkip

[Version française](RELEASING-fr_FR.md)

How the maintainer creates the signing key, once, then publishes a version. The workflow
[release.yml](../.github/workflows/release.yml) builds and signs the APK when a `vX.Y.Z` tag is
pushed, and prepares the GitHub release as a draft. Nothing is public until you publish it.

## 1. Create the signing key (once)

Android installs an update only if it is signed with the same key as the installed version. **If
the key is lost, nobody can update TapSkip any more**: everyone has to uninstall it and install it
again. If it is stolen, someone else can sign fake updates.

1. Create the key in a folder outside the repository. The command asks for a password: choose a
   long one, from a password manager.

   ```sh
   docker compose build
   docker run --rm -it -v "${HOME}/tapskip-key:/key" tapskip-build keytool -genkeypair -keystore /key/tapskip-release.p12 -storetype PKCS12 -alias tapskip -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=TapSkip"
   ```

2. Display the SHA-256 fingerprint of its certificate, and write it down. It is public, and lets
   you check later that a version is signed with this key.

   ```sh
   docker run --rm -it -v "${HOME}/tapskip-key:/key" tapskip-build keytool -list -v -keystore /key/tapskip-release.p12
   ```

3. Save `tapskip-release.p12` and its password in two safe places, at least one of them away from
   this computer. GitHub never gives a secret back: it is not a backup.

## 2. Set up GitHub (once)

1. In the repository settings, **Environments**, create an environment named `release`:
   - **Required reviewers:** yourself. Leave "Prevent self-review" off, or you cannot approve your
     own releases.
   - **Deployment branches and tags:** "Selected branches and tags", with one tag rule: `v*`.
2. Add the four secrets **to this environment**, not to the repository. The last three commands
   ask for the value. The alias is `tapskip`; both passwords are the one of step 1.1, because a
   PKCS12 file has a single password.

   In PowerShell:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME/tapskip-key/tapskip-release.p12")) | gh secret set SIGNING_KEYSTORE_BASE64 --env release
   ```

   On macOS or Linux:

   ```sh
   base64 < ~/tapskip-key/tapskip-release.p12 | gh secret set SIGNING_KEYSTORE_BASE64 --env release
   ```

   Then, on any system:

   ```sh
   gh secret set SIGNING_KEY_ALIAS --env release
   gh secret set SIGNING_KEYSTORE_PASSWORD --env release
   gh secret set SIGNING_KEY_PASSWORD --env release
   ```

3. Recommended: in **Rules**, **Rulesets**, add a tag ruleset on `v*` that forbids updating and
   deleting tags, so that a published version cannot be replaced.

## 3. Prepare a version

1. In a pull request to `dev`, set `versionMajor`, `versionMinor` and `versionPatch` in
   [app/build.gradle.kts](../app/build.gradle.kts). Each version must be higher than the last one.
2. Go through the [checklist](#6-checklist-before-a-version) on a phone, with the debug build
   (see [DEVICE-TESTING.md](DEVICE-TESTING.md)).
3. Merge `dev` into `main` with a merge commit, and wait for its checks.

## 4. Publish it

1. Create the tag on `main` and push it:

   ```sh
   git switch main
   git pull
   git tag vX.Y.Z
   git push origin vX.Y.Z
   ```

2. In the **Actions** tab, open the "Release" run and approve it. It checks that the tag is on
   `main` and matches the version of the APK, runs the full check, then builds and signs.
3. In the log of the "Sign the APK" step, compare the "certificate SHA-256 digest" with the
   fingerprint of step 1.2 (same digits, without the colons).
4. Open the draft in **Releases**. Rewrite the notes, generated from the pull requests, for the
   users.
5. Download the APK of the draft and install it on a phone. A debug build has another key: uninstall
   it first. Check that an ad is skipped, and that the version installs over the previous one.
6. Publish the release, as the latest one. The phones announce it within a day.

## 5. If something fails

- **Before publishing:** delete the draft. If the code must change, fix it through a pull request
  and release a higher version rather than moving the tag.
- **"is not on main", "has version":** the tag is on the wrong commit, or the version was not
  changed in `app/build.gradle.kts`.
- **"is not set", "keystore password was incorrect":** a secret is missing from the `release`
  environment, or wrong.
- **After publishing:** publish a higher version with the fix. Deleting a release does not remove
  it from the phones, and Android refuses to go back to a lower version.

## 6. Checklist before a version

On a real phone, with the latest YouTube version. Note the phone, the Android version and the
YouTube version in the release notes. If an item fails, do not release.

**Ads**

- [ ] An ad with a "Skip" button is skipped, in portrait and in full screen. Over 20 ads, at least
      19 are.
- [ ] The sound is muted during the ad and comes back with the video, also after two ads in a row.
- [ ] An ad without a "Skip" button plays muted, and the sound comes back.
- [ ] Sound that you muted yourself before the ad stays muted after it.
- [ ] Leaving YouTube during an ad brings the sound back.
- [ ] Nothing is tapped or muted during a video without ads.

**App**

- [ ] After `adb shell pm clear io.github.tapskip`, the onboarding leads to a working service.
- [ ] Pausing from the app or from the tile stops the taps, and resuming starts them again.
- [ ] The tile opens the app when the service is off.
- [ ] Every setting keeps its value after a restart of the phone, and the service works again.
- [ ] The screens are readable in French and in English, in light and dark theme, with the largest
      font size, and can be used with TalkBack.
- [ ] With "Network connections" on, "About" shows the latest markers within a day.
