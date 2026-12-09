# Contributing to Respawn

Thanks for helping out! Bug reports, ideas and pull requests are all welcome. For anything bigger than a small fix,
please open an issue first so we can agree on the approach before you spend time on it.

## Project layout

- `respawn/`: the library (Kotlin Multiplatform, all code in `commonMain`)
- `respawn-lint/`: Android Lint checks, bundled into the library's AAR
- `sample/`: a Compose Multiplatform sample app for Android, iOS, desktop and web

## Building and testing

You need JDK 17 or newer to start Gradle; Gradle downloads the JDK it builds with by itself. iOS needs a Mac with Xcode.

Run all checks, the same ones CI runs:

```bash
./gradlew :respawn:check :respawn-lint:check
```

This runs the JVM, JS and Wasm tests, the lint rule tests and the public API check. On a Mac, also run the iOS tests:

```bash
./gradlew :respawn:iosSimulatorArm64Test
```

To try a change in a real app, run one of the samples (see the [README](README.MD#running-the-sample-application)).

## Making changes

- **Add tests.** Library tests live in `respawn/src/commonTest` and run on every platform. Lint rules have their own
  tests in `respawn-lint/src/test`.
- **Public API is explicit.** The library uses Kotlin's explicit API mode, so new public declarations need a
  `public` modifier and KDoc.
- **Update the API dump.** If you change the public API on purpose, run `./gradlew :respawn:updateKotlinAbi` and commit
  the changed files in `respawn/api/`. `check` fails when the API changes without them, so unintended changes are
  caught. Avoid breaking changes unless they've been agreed in an issue.
- **Keep dependency versions low.** The `respawn-*` versions in `gradle/libs.versions.toml` are the minimum versions the
  library supports, not the latest ones. Only raise them when the library needs a newer API; the comments there explain
  each one.
- **Update the README** when behavior or usage changes.

## Pull requests

Keep pull requests focused on one change and describe what it does and why. CI must pass before merging.

## Releases

Releases are made by the maintainer by pushing a version tag, which publishes the library to Maven Central and the API
docs to GitHub Pages.
