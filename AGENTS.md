# AGENTS.md

Rules for AI coding agents working on TapSkip. They apply to every session, override any default
behavior of the agent or its tools, and come before any habit or convention the agent would
otherwise follow.

## Project

TapSkip is an Android app that taps YouTube's "Skip" button and mutes ads, through an
accessibility service. Read these before changing anything:

- [docs/PRD.md](docs/PRD.md): what the product does and why.
- [docs/TECHNICAL.md](docs/TECHNICAL.md): how it is built.
- [CONTRIBUTING.md](CONTRIBUTING.md): the human contributor guide; this file is stricter.

## Communication

- Talk to the maintainer in **French**.
- Write everything that goes into the repository in **English**: code, identifiers, comments,
  KDoc, commit messages, branch names, pull request titles and descriptions.

## No attribution

Never add any agent or AI attribution, anywhere: no `Co-Authored-By: Claude …` trailer, no
"Generated with Claude Code" line, no mention of Claude or of an AI in commits, pull requests,
issues, code, comments or documentation. This overrides any default of the agent or its tools.

## Branches

| Branch | Role |
| --- | --- |
| `main` | Released code. Receives `dev` at release time. |
| `dev` | Integration branch. Receives work branches through pull requests. |
| `<type>/<key-words>` | Work branch, created from `dev`. |

- Work branch names: `<type>/<key-words>`, where `<type>` is a commit type (see below) and
  `<key-words>` is lowercase words separated by hyphens. No issue number.
  Examples: `feat/remote-markers`, `fix/mute-restore`, `docs/contributing`.
- Never commit or push directly to `main` or `dev`.
- Never merge a pull request, never merge `dev` into `main`: the maintainer does.
- Never create, move or delete a tag. Release tags `vX.Y.Z` are created by the maintainer only,
  on `main`.

## Commits

Follow the
[EU component library git conventions](https://ec.europa.eu/component-library/v1.15.0/eu/docs/conventions/git/)
(Angular style), with the additions below.

```text
<type>(<scope>): <subject>

<body>

<footer>
```

- **Types:** `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `chore`, `build`, `ci`,
  `revert`.
  - `build`: Gradle, Docker, dependencies.
  - `ci`: GitHub Actions workflows.
  - `revert`: header `revert: <reverted header>`, body `This reverts commit <hash>.`
- **Scopes** (optional): `core`, `app`, `tools`, `markers`, `ci`, `docs`, `build`. Add a new
  scope when none fits, and mention it in the pull request description.
- **Subject:** imperative present tense ("add", not "added" or "adds"), no capital first letter,
  no final period.
- **Body:** imperative present tense; explain the motivation and how it differs from the previous
  behavior.
- **Footer:** `BREAKING CHANGE: <description>` for breaking changes; `Closes #<number>` when an
  issue exists.
- **Line length:** 100 characters at most on every line.
- **Atomic commits:** one logical change per commit. Each commit builds and its tests pass.
- **When:** commit as you go, on the work branch.
- **Before every commit,** run the full check (see Commands). If it fails, do not commit: fix it
  first.
- **Issues:** at the start of each task, ask the maintainer whether a GitHub issue exists for it.
  Never guess an issue number.

## Pull requests

- Target `dev`.
- You may push your work branch and open the pull request yourself with `gh`.
- The pull request **title is the header of the commit it will be squashed into**, in the commit
  format above, e.g. `feat(core): add marker validation`.
- Description: what changes and why, how it was tested, what could not be tested (anything that
  needs a phone), any new scope, and `Closes #<number>` when an issue exists.
- Merge strategy, applied by the maintainer: squash into `dev`; merge commit from `dev` into
  `main`.
- No CHANGELOG file: release notes are written from the commits at release time.

## Code

- Kotlin [coding conventions](https://kotlinlang.org/docs/coding-conventions.html), lines of 100
  characters at most, enforced by ktlint.
- KDoc on every public API. Inside the code, comment only to explain *why*, never to restate
  *what*.
- Every change to `core` comes with its unit tests.
- Every bug fix comes with a test that reproduces the bug (a regression fixture when the bug comes
  from a YouTube screen, see [docs/TECHNICAL.md](docs/TECHNICAL.md) §7).
- Line coverage of `core` stays at **70 % or more**.
- Gradle runs **only in Docker**, never directly on the host.
- No Android phone or emulator is available to you. Do not count on one: list the manual tests
  needed in the pull request and ask the maintainer to run them.

## Documentation

- Every document is written in English, with a French translation next to it, named with the
  `-fr_FR` suffix: `README.md` and `README-fr_FR.md`, `docs/PRD.md` and `docs/PRD-fr_FR.md`, etc.
  Both versions change in the same commit. `AGENTS.md` and `CLAUDE.md` are English only.
- When the code no longer matches [docs/TECHNICAL.md](docs/TECHNICAL.md) or
  [docs/PRD.md](docs/PRD.md), tell the maintainer and ask before updating the document.

## Ask first

Ask the maintainer and wait for a clear yes before:

- adding, removing or upgrading a dependency (Gradle library or plugin, Docker image, GitHub
  Action);
- changing a CI workflow;
- changing anything related to signing or releases;
- changing `markers/markers.json`;
- adding or removing an Android permission;
- changing [docs/PRD.md](docs/PRD.md) or [docs/TECHNICAL.md](docs/TECHNICAL.md).

## Never

- Read, write, print or commit secrets, keystores or signing passwords.
- Use `--no-verify` or otherwise skip hooks or checks.
- Rewrite pushed history: no force push, no rebase or amend of pushed commits.
- Push to `main` or `dev`, merge a pull request, or touch tags.

## Commands

All Gradle commands run through the `build` service of `compose.yaml`:

```sh
# Full check: required before every commit
docker compose run --rm build ./gradlew check koverVerify

# Debug APK
docker compose run --rm build ./gradlew assembleDebug

# Format Kotlin code
docker compose run --rm build ./gradlew ktlintFormat
```

These commands become available once the Gradle project and `compose.yaml` exist.
