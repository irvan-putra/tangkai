# Working in this repository

For an agent or a person making a change here. Read the tree before you describe it, and run the
checks that cover the part you touched.

## What this repository is

A public demo site (a fictional profile drawn as a mind map), an Android app (`com.vanipy.tangkai`)
that opens a sealed payload, and the publisher that writes that payload. The README is the
user-facing account; this file is the working one.

## Ground rules

- **Commit identity:** author and committer `irvan-putra <irvan.putra@gmail.com>`. No other
  address, no `agent@` or `vanipy.com` placeholder; patuh fails a repository whose default branch
  carries one.
- **Branch:** `main` only. No side branches left behind.
- **No new repositories** without his explicit approval.
- **No secrets, ever**, in the repo, a workflow file, a log, an artifact, a commit message or an
  agent message: keystore, passwords, the payload's private key, the plaintext document.
- **Don't claim what you did not check.** Say which check ran and which did not.

## Checks

```sh
npm ci && npx playwright install chromium
npm test                                   # payload check + Chromium smoke test
./gradlew testDebugUnitTest                # the app (JDK 17 + Android SDK 34)
python3 tools/publish_payload.py --check   # the committed payload is one line of ciphertext
```

CI runs all three of the first set on every push: `build.yml` (JVM tests and a debug APK),
`pages.yml` (`npm test`, the payload check, then the deploy), and `patuh-gate.yml` (family
consistency on the pushed tree). `release.yml` is manual. The browser smoke test is a desktop
Chromium check: it does not establish behaviour on a real phone or in every mobile browser, and
neither does the JVM suite.

## Measuring the unit half somewhere other than CI

The gate is `./gradlew :app:coverageGate`; it prints the figure and fails below 100 on all four
measures. It needs JDK 17 and Android SDK 34, which the Gradle build will not download for you.

Keep `GRADLE_USER_HOME` on local disk (the default under your home, or `/tmp`). Pointing it at a
network or object-store mount looks fine and then hangs for minutes with no output after "Daemon
will be stopped at the end of the build", which reads like a broken build and is not one. Nothing
else about the invocation matters: `--no-daemon -Dorg.gradle.jvmargs=-Xmx700m` is enough on a
one-core box.

## A workflow step that needs a shell

The emulator action (`reactivecircus/android-emulator-runner`) does not run its `script:` input as
one shell script. It runs each line as its own `sh -c`, one `[command]/usr/bin/sh -c ...` line per
command in the log, so nothing survives from one line to the next: a variable set on line 1 is
empty on line 2, and a `for` loop written across lines reaches a shell that never saw its `do`.

Run 52510517029 is what that looks like. The connected tests finished `BUILD SUCCESSFUL in 1m 42s`
and the step then died with `/usr/bin/sh: 1: Syntax error: end of file unexpected` and exit 2,
because the loop's continuation line was handed to a fresh shell.

So a step that needs a loop, a variable or a conditional calls a script in `ci/` on a single line,
and the script does the work. `ci/device-tests-and-gate.sh` is the pattern: the workflow runs
`sh ci/device-tests-and-gate.sh`, and the script runs the connected tests, counts the tests that
started against the tests the JUnit XML records, and only then calls the coverage gate. Keeping the
logic in a file also means it can be tested against a stub `gradlew` with fixtures, which is how
the four cases behind it were checked.

## The payload

`pages-base/feed/index.txt` is written only by `tools/publish_payload.py`, which refuses anything
that is not exactly one `IFW1.<payload>` line, and `pages.yml` runs its `--check` before
deploying. The plaintext document and the private key never enter the repository. Every
published version stays in git history, so a leaked key opens the older documents too; say that
when explaining the feed.

The app and the publisher have to agree on two things: the wire format (`IFW1`, ECIES over
P-256 with HKDF-SHA256 and AES-256-GCM, in `app/src/main/java/com/vanipy/tangkai/Crypto.java`
and `tools/encrypt_feed.py`) and the document keys `Payload.java` reads. Change one without the
other and an installed app stops opening a freshly published file.

## The release path

`.github/workflows/release.yml`, manual, two inputs: `version_name` (dotted numeric) and
`version_code` (above the checked-in one and above the published tag).

1. The patuh gate runs on the tree being released.
2. The version is stamped into `app/build.gradle` and `tools/version_icons.py` redraws the icon
   badge from it; that commit lands before the tag, so every tag's source reproduces its binary.
3. The unit tests run, the APK is built unsigned, signed with the keystore from Actions secrets
   (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), and the package,
   version and label are read back out of the signed APK.
4. One GitHub Release is published with the APK and the notes from `docs/releases/<version>.md`,
   then patuh verifies the live release.

Two differences from tindak worth knowing before you assume otherwise: there is no
candidate-bytes patuh gate before publishing (the signed APK is checked by name, version and
label instead), and this repository has no `key-backup.yml` workflow, so the encrypted keystore
backup in the private `cadang` repo is not produced from here.

What a release must not carry: a ZIP, a `.sha256` or `SHA256SUMS` sidecar, an in-app updater, or
notes for another version. Write `docs/releases/<version>.md` before the run; the workflow
reads it.

## What not to touch

- **`pages-base/feed/index.txt`:** the publisher writes it. Never edit it by hand, never commit
  a plaintext document there, and never add a page under `feed/`.
- **The launcher icon PNGs:** drawn by `tools/version_icons.py` at release time from
  `versionName`. Edit the generator, not the images.
- **The patuh pin:** the workflow SHA in `patuh-gate.yml` and `release.yml` is moved for every
  repo by one script. Do not bump it by hand.
- **`pages-base/data.js`:** invented content for the public demo. Do not replace it with a real
  person's data; the real map travels only as ciphertext.
- **`SOURCES.md`:** links Irvan sent, with the date and where the repo uses them. Add to it, do
  not rewrite it.

## Where the docs live

- `README.md`: the demo, the app, the payload, the tests, the release path.
- `CHANGELOG.md`: one entry per version.
- `docs/releases/<version>.md`: the notes the release workflow publishes.
- `AGENTS.md`: this file.
- `SOURCES.md`: every external link Irvan sent that belongs to this repo's subject.
- `AI-DECLARATION.md`: what the AI disclosure covers, and what it does not.
- For the general shape of a sealed feed for another phone, tindak's
  `docs/paired-feed-for-another-instinct.md`.
