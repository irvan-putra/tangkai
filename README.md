# tangkai

An interactive profile mind map, with one fictional person at the center and five color-coded
areas branching into 21 threads and 32 details. The demo site is public. The same repository
holds an Android app that reads a sealed payload, and the publisher that writes it, so a real
map can live behind a public file that only one phone can open.

All profile names, places, projects and activities in the demo are invented. It is not a
renamed or redacted real profile. The public implementation was written independently, with no
private profile data, images or asset bundles.

## What is in this repository

| Path | What it is |
| --- | --- |
| `pages-base/` | the demo site (`index.html`, `app.js`, `data.js`, `style.css`) and `feed/index.txt`, the sealed payload |
| `app/` and the Gradle files at the root | the Android app, `com.vanipy.tangkai` |
| `tools/` | the publishers (`encrypt_feed.py`, `publish_payload.py`), the launcher icon generator |
| `tests/` | the payload check and the Chromium smoke test for the site |
| `docs/releases/` | one note per release, which the release workflow publishes |
| `.github/workflows/` | the site deploy, the app build, the patuh gate, the release |

## The demo site

Live: <https://vanipy.com/tangkai/> (GitHub Pages from `pages-base/`).

- Drag to pan, pinch or scroll to zoom.
- Use **+**, **−**, **Fit whole map**, or **Reading size**.
- Choose an area from **Explore a branch** or the five branch cards.
- Focus the map and use arrow keys to pan, `+` / `-` to zoom, or `0` to fit.
- The full text outline works without navigating the map. JavaScript is required to render the
  map and outline.

Fit view is an overview, not a reading view, especially on phones. Reading size centers the
profile at 100%; pan from there to read individual cards.

The fictional profile is in `data.js`. Layout and interaction are in `app.js`, styling in
`style.css`. Positions are deterministic rather than a moving force simulation, so zooming and
panning do not rearrange the map.

To run it locally, serve `pages-base/` with any static HTTP server, for example
`python3 -m http.server 8000`, and open the address it prints. No build step, account, analytics
or remote runtime dependency is needed. Do not open `index.html` directly as a file, since
browsers restrict JavaScript modules on file URLs.

## The app

`com.vanipy.tangkai`, in `app/`, reads the sealed payload and shows the map and the notes. It
pairs once: on first run it makes a P-256 key, shows the public key with **Copy key** and
**New key**, and the payload is encrypted to that key, so it opens with no passphrase typed and
nothing on the web can read it. The feed address defaults to
<https://vanipy.com/tangkai/feed/index.txt> and **Change address** replaces it.

Screens: the map drawn natively (pinch, drag, tap a card to read it) and the text outline,
which opens with the five areas, each one tappable to jump to its section, the threads under
them and the pieces under those, then the notes on where things stand and how you work.

A new key replaces the old one and clears the copy on the phone, and nothing opens until the
payload is published to the new key. The last decrypted document stays on the phone and opens
with no network.

Install the signed APK from [Releases](https://github.com/irvan-putra/tangkai/releases) on
Android 8.0 or later. Updates are manual: install the new APK over the old one, same package and
signer. That keeps the pairing key and the stored copy, and it was proven on 21 December 2026:
he installed one release over the previous one on his phone and the app opened with his map and
notes already there. That is one upgrade on one device, and this repository still has no
automated upgrade proof of the kind tindak runs. There is no in-app updater.

## The sealed feed

`pages-base/feed/index.txt` is one line of ciphertext, not a page: `IFW1.<payload>`, the same
wire format the rest of the family uses (ephemeral ECDH over P-256, HKDF-SHA256, AES-256-GCM).
Before the first publish it holds `IFW0.awaiting-pairing`. The plaintext document and the
private key never come near this repository, and nothing under `feed/` renders in a browser: a
browser asking for the file gets text it cannot use.

Every published version of the ciphertext stays in this repository's history and anyone can
fetch it, so a leaked key would open the older documents too, not only the current one.

### Publishing the payload

```sh
python3 tools/publish_payload.py PUBKEY_B64URL < payload.json
python3 tools/publish_payload.py --check
git add pages-base/feed/index.txt && git commit -m 'feed: publish' && git push
```

`--check` runs in the publish workflow, so a plaintext document committed by mistake stops the
deploy. `--awaiting-pairing` writes the placeholder on purpose. The encryptor is
`tools/encrypt_feed.py`, shared with the rest of the family, so the wire format stays `IFW1`;
the app's `Crypto.java` is the other half of that format.

GitHub Pages can serve the previous copy for up to ten minutes after a publish, so a fresh
payload can take one or two checks in the app to appear.

To publish for someone else's phone, in their own repository and on their own host, see
[For another Instinct](#for-another-instinct).

## For another Instinct

This repository is a template as well as an app. Another Instinct can put its own document on
its own phone, served from its own host, without reading any of this code:

- [docs/paired-app-for-another-instinct.md](docs/paired-app-for-another-instinct.md) walks from
  a JSON document to a signed APK, and says what is deliberately left out.
- [`tools/new_paired_app.py`](tools/new_paired_app.py) copies this app into a new repository
  under a new package, label and feed address, so only the document files need writing.
- [`tools/signing.py`](tools/signing.py) makes the signing key, writes the encrypted backup that
  keeps the app updatable and recoverable, and restores it.
- The feed format itself is tindak's
  [docs/paired-feed-for-another-instinct.md](https://github.com/irvan-putra/tindak/blob/main/docs/paired-feed-for-another-instinct.md).

`build.yml` scaffolds an app from this repository on every push and builds it, so the copy
cannot rot without the build failing.

## Test

```sh
npm ci
npx playwright install chromium
npm test                      # the site
./gradlew testDebugUnitTest   # the app: crypto, payload, layout, outline
```

`npm test` runs a Node check of the sealed payload (one payload line, no readable text, no page
under `feed/`), then the Chromium smoke test.

The app tests check that the app opens a payload produced by the Python encryptor, that a wrong
key does not open it, that the document parses, that the text outline groups every card, and
that the map lays out every card without two cards touching.

The Chromium smoke test checks 320, 390 and 1280px layouts, 59 cards / 58 connections, card
collisions, text overflow, page overflow, zoom, pointer drag, keyboard pan, fit, branch focus,
multi-touch pinch, and the text outline. It saves screenshots for visual review. These tests do
not establish compatibility with every mobile browser or a physical device.

## Checks and releases

- **On every push to `main`:** `build.yml` runs the app's JVM tests and builds a debug APK;
  `pages.yml` runs `npm test`, checks the payload is ciphertext, and deploys `pages-base/`;
  `patuh-gate.yml` runs the family consistency gate on the pushed tree.
- **Release:** `.github/workflows/release.yml`, manual, two inputs (`version_name`, `version_code`
  above both the checked-in version and the published tag). It runs the patuh gate, stamps the
  version into `app/build.gradle`, redraws the icon badge from it with `tools/version_icons.py`,
  commits the stamp before the tag, runs the unit tests, builds unsigned, signs with the
  keystore held only in Actions secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`,
  `KEY_PASSWORD`), verifies the package, version and label in the built APK, and publishes one
  GitHub Release with the APK and the notes from `docs/releases/<version>.md`. Then patuh
  verifies the live release.

There is no candidate-bytes gate before publishing here, unlike tindak: the built APK is checked
for package, version and label, and patuh checks the published release afterwards.

## Roadmap

Ideas and open items.

- **Focus a card, not only the map (idea).** [Endless Paper](https://vanipy.com/kaji/endless-paper/)
  keeps everything on one infinite canvas and lets a detail come forward while the whole stays a
  gesture away. This map already is a canvas with a reading size; the open question is whether
  focusing a single card is the next step, and whether free placement is worth taking at all,
  since this layout is deterministic on purpose. Nothing built. Tracked as
  [issue #1](https://github.com/irvan-putra/tangkai/issues/1).
- **A scaffolded app's own release (a judgment for whoever scaffolds next, not a defect).** The
  release workflow a new repository gets publishes the APK with a one-line note and nothing that
  proves the new build upgrades the installed one. That is a choice to make when scaffolding, not
  something this repository gets wrong: the scaffolded app is a starting point, and its first
  release is its owner's to describe.
- **Coverage from the browser run that already exists.** The smoke run drives the map at three
  viewports, and the ranges it touches are now measured rather than guessed. What is open is the
  gate that reads the figure. Tracked as
  [issue #3](https://github.com/irvan-putra/tangkai/issues/3).
- **Mutation testing (phase 2 of the plan).** The page scripts go under Stryker, and the app under PIT on its JVM unit tests: every push mutates only the changed lines, a weekly run reports over the whole tree, and the floor only rises. Tracked as
  [issue #4](https://github.com/irvan-putra/tangkai/issues/4).
- [Mutation testing: PIT on the JVM unit tests, the gate and the first measurement](https://github.com/irvan-putra/tangkai/issues/5)
- [Three reds on tangkai: the scaffold carries the origin package, the unit half is at 82%, and the emulator never came up](https://github.com/irvan-putra/tangkai/issues/8)

## Development

After cloning, run `sh ci/install-hooks.sh` once, so the identity check runs
before every commit.

- [`app/`](app/): the Android app. JDK 17, Android SDK 34, `./gradlew assembleDebug` and
  `./gradlew testDebugUnitTest`.
- [`tools/`](tools/): `encrypt_feed.py` (the encryptor), `publish_payload.py` (writes and checks
  the site file), `version_icons.py` (the launcher icon and its version strip).
- [`tests/`](tests/): `feed.cjs` (the payload check) and `smoke.cjs` (the browser smoke test).
- [`docs/releases/`](docs/releases/): the notes the release workflow publishes.
- [`AGENTS.md`](AGENTS.md): how to work in this repository.
- [`SOURCES.md`](SOURCES.md): the external links Irvan sent that belong to this repo's subject.
- [`CHANGELOG.md`](CHANGELOG.md): version by version.

## License

AGPL-3.0-or-later. See `LICENSE`.

---

Built with AI assistance (Instinct and others). Not everything has been reviewed by Irvan.
