# Contributing to TapSkip

[Version française](CONTRIBUTING-fr_FR.md)

Thanks for helping! TapSkip depends on its contributors to keep working when YouTube changes its
interface. This guide explains how to report a problem, fix the markers and change the code.

Before anything else, read the [PRD](docs/PRD.md) (what TapSkip does and does not do) and, for
code, the [technical design](docs/TECHNICAL.md).

## Reporting a problem

Open an [issue](https://github.com/TapSkip/tapskip/issues) and include:

- TapSkip version and markers version (at the bottom of TapSkip's main screen, "About");
- YouTube version (Android settings → Apps → YouTube);
- Android version and phone model;
- YouTube's language;
- what happened and what you expected: button not tapped, sound not muted or not restored…

Never paste screenshots or logs that show your account, your history or the videos you watch.

## Fixing the markers

When YouTube changes its interface, TapSkip stops finding the "Skip" button. The fix is usually a
change to [`markers/markers.json`](markers/markers.json), with no code involved.

1. Install the **debug** build of TapSkip and play an ad on YouTube. The setup of the phone and
   of `adb` is described in [Testing on a phone](docs/DEVICE-TESTING.md).
2. Capture the screen with the debug notification action. Texts that are not known markers are
   replaced on the phone before anything is saved.
3. Retrieve the capture:

   ```sh
   adb exec-out run-as io.github.tapskip cat files/fixtures/<name>.json
   ```

4. Find the new view identifier of the element (`viewId`) and update `markers/markers.json`.
   Prefer view identifiers to labels: they work in every language.
5. Increase `markersVersion` by 1.
6. Add the capture as a fixture under `core/src/test/resources/fixtures/<youTubeVersion>/`, with
   the expected result.
7. Open a pull request (see below).

The file format and its limits are described in the [technical design](docs/TECHNICAL.md) §2.

## Changing the code

### Setup

The only tools you need are Git and Docker. Gradle always runs inside Docker:

```sh
# Full check: run it before every commit
docker compose run --rm build ./gradlew check koverVerify

# Debug APK
docker compose run --rm build ./gradlew assembleDebug

# Format Kotlin code
docker compose run --rm build ./gradlew ktlintFormat
```

### Branches

- `main`: released code.
- `dev`: integration branch, the target of every pull request.
- Work branches are created from `dev` and named `<type>/<key-words>`: a commit type, then
  lowercase words separated by hyphens. Examples: `feat/remote-markers`, `fix/mute-restore`.

### Commits

Commits follow the
[EU component library git conventions](https://ec.europa.eu/component-library/v1.15.0/eu/docs/conventions/git/):

```text
<type>(<scope>): <subject>

<body>

<footer>
```

- **Types:** `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `chore`, `build`
  (Gradle, Docker, dependencies), `ci` (GitHub Actions), `revert`.
- **Scopes** (optional): `core`, `app`, `tools`, `markers`, `ci`, `docs`, `build`. A new scope
  can be added when none fits.
- **Subject:** imperative present tense, no capital first letter, no final period.
- **Footer:** `Closes #<number>` when an issue exists, `BREAKING CHANGE: …` for a breaking change.
- 100 characters at most per line.
- One logical change per commit; every commit builds and passes the tests.

Example:

```text
fix(app): restore sound when youtube goes to picture-in-picture

The service only checked whether a YouTube window was visible, so the sound stayed muted when the
video moved to picture-in-picture. Treat picture-in-picture as leaving the foreground.

Closes #42
```

### Pull requests

- Target `dev`.
- The title is the header of the commit the pull request will be squashed into, e.g.
  `feat(core): add marker validation`.
- The description says what changes and why, how it was tested, and which manual tests on a phone
  are needed.
- Pull requests are squashed into `dev`. `dev` is merged into `main` at release time.
- Ask before adding a dependency, changing CI, signing, permissions or `markers/markers.json`
  structure: open an issue first.

### Code

- Code, identifiers, comments and commit messages are in English.
- [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html), 100 characters
  per line, checked by ktlint.
- KDoc on every public API; inside the code, comment the *why*, not the *what*.
- Every change to `core` comes with its tests; every bug fix with a test that reproduces it.
- Line coverage of `core` stays at 70 % or more.
- Nothing from the YouTube screen may end up in the logs: use `TapLog` only.

### Documentation

Every document exists in English and in French (`-fr_FR` suffix). Update both in the same pull
request. If you do not speak French, say so in the pull request and the maintainer will translate.

## Releases

The maintainer merges `dev` into `main` and creates the `vX.Y.Z` tag. CI then builds and signs the
APK, and prepares the release as a draft. The maintainer completes the release notes and publishes
it. See [docs/RELEASING.md](docs/RELEASING.md).

## License

TapSkip is under the [GPLv3](LICENSE). By contributing, you agree that your contribution is
published under the same license.
