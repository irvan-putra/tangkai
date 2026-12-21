# tangkai

An interactive profile mind map, with one fictional person at the center and five color-coded areas branching into 21 threads and 32 details.

Live: <https://vanipy.com/tangkai/> (GitHub Pages from this repo).

All profile names, places, projects and activities are invented. This is not a renamed or redacted real profile. The public implementation was written independently, with no private profile data, images or asset bundles.

## Explore

- Drag to pan, pinch or scroll to zoom.
- Use **+**, **−**, **Fit whole map**, or **Reading size**.
- Choose an area from **Explore a branch** or the five branch cards.
- Focus the map and use arrow keys to pan, `+` / `-` to zoom, or `0` to fit.
- The full text outline works without navigating the map. JavaScript is required to render the map and outline.

Fit view is an overview, not a reading view, especially on phones. Reading size centers the profile at 100%; pan from there to read individual cards.

## The app

`com.vanipy.tangkai`, the Android app in `app/`, reads the sealed payload and shows the map and the notes. It pairs once: the app makes a P-256 key, shows the public key, and the payload is encrypted to that key, so it opens without a passphrase and nothing on the web can read it. A new key replaces the old one and clears the copy on the phone. The last decrypted document stays on the phone and opens without a network.

Screens: the map drawn natively (pinch, drag, tap a card to read it), the text outline, and the notes with where things stand and how you work.

## The feed

`pages-base/feed/index.txt` is one line of ciphertext, not a page: `IFW1.<payload>`, the same wire format the rest of the family uses (ephemeral ECDH over P-256, HKDF-SHA256, AES-256-GCM). Before the first publish it holds `IFW0.awaiting-pairing`. The plaintext document and the private key never come near this repository, and nothing under `feed/` renders in a browser.

## Run locally

The site lives in `pages-base/`. Serve that folder with any static HTTP server, for example `python3 -m http.server 8000`. Open the local address it prints. No build step, account, analytics or remote runtime dependency is needed. Do not open `index.html` directly as a file, since browsers restrict JavaScript modules on file URLs.

## Edit

The fictional profile is in `data.js`. Layout and interaction are in `app.js`, styling in `style.css`. Positions are deterministic rather than a moving force simulation, so zooming and panning do not rearrange the map.

## Publishing the payload

```sh
python3 tools/publish_payload.py PUBKEY_B64URL < payload.json
python3 tools/publish_payload.py --check
git add pages-base/feed/index.txt && git commit -m 'feed: publish' && git push
```

The encryptor is `tools/encrypt_feed.py`, shared with the rest of the family, so the wire format stays `IFW1`. `--check` runs in the publish workflow, so a plaintext document committed by mistake stops the deploy.

## Test

```sh
npm ci
npx playwright install chromium
npm test                      # the site
./gradlew testDebugUnitTest   # the app: crypto, payload, layout
```

`npm test` runs a Node check of the sealed payload (one payload line, no readable text, no page under `feed/`), then the Chromium smoke test.

The app tests check that the app opens a payload produced by the Python encryptor, that a wrong key does not open it, that the document parses, and that the map lays out every card without two cards touching.

The Chromium smoke test checks 320, 390 and 1280px layouts, 59 cards / 58 connections, card collisions, text overflow, page overflow, zoom, pointer drag, keyboard pan, fit, branch focus, multi-touch pinch, and the text outline. It saves screenshots for visual review. These tests do not establish compatibility with every mobile browser or a physical device.

The publish workflow runs the site checks, verifies the feed is ciphertext, and deploys `pages-base/` to GitHub Pages. The build workflow compiles the app and runs its tests on every push; the signed APK comes from the release workflow, run by hand.

## Roadmap

Ideas, not built yet.

- **Focus a card, not only the map (idea).** [Endless Paper](https://vanipy.com/kaji/endless-paper/) keeps everything on one infinite canvas and lets a detail come forward while the whole stays a gesture away. This map already is a canvas with a reading size; the open question is whether focusing a single card is the next step, and whether free placement is worth taking at all, since this layout is deterministic on purpose. Nothing built. Tracked as [issue #1](https://github.com/irvan-putra/tangkai/issues/1).

## License

AGPL-3.0-or-later. See `LICENSE`.

---

Built with AI assistance (Instinct and others). Not everything has been reviewed by Irvan.
