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

## The locked page

`/locked/` is a second, independent page. It asks for a passphrase, fetches `feed/index.txt`, and decrypts it in the browser with WebCrypto (PBKDF2-SHA-256 over the passphrase, AES-256-GCM over the payload). One ciphertext serves both the page and the app. The repository holds only the ciphertext; the passphrase is kept outside it, and a wrong one fails closed with nothing rendered. The demo at `/` is unaffected and needs no passphrase.

## Run locally

Serve this folder with any static HTTP server, for example `python3 -m http.server 8000`. Open the local address it prints. No build step, account, analytics or remote runtime dependency is needed. Do not open `index.html` directly as a file, since browsers restrict JavaScript modules on file URLs.

## Edit

The fictional profile is in `data.js`. Layout and interaction are in `app.js`, styling in `style.css`. Positions are deterministic rather than a moving force simulation, so zooming and panning do not rearrange the map.

## Test

```sh
npm ci
npx playwright install chromium
npm test
```

`npm test` runs two checks: a Node check of the encryption module and of the sealed file (round trip, wrong passphrase rejected, no readable text in the page or the envelope), then the Chromium smoke test.

The Chromium smoke test checks 320, 390 and 1280px layouts, 59 cards / 58 connections, card collisions, text overflow, page overflow, zoom, pointer drag, keyboard pan, fit, branch focus, multi-touch pinch, and the text outline. It saves screenshots for visual review. These tests do not establish compatibility with every mobile browser or a physical device.

The Pages workflow runs these tests, uploads seven-day screenshots, and publishes only the four static site files. Set GitHub Pages to GitHub Actions.

## Roadmap

Ideas, not built yet.

- **Focus a card, not only the map (idea).** [Endless Paper](https://vanipy.com/kaji/endless-paper/) keeps everything on one infinite canvas and lets a detail come forward while the whole stays a gesture away. This map already is a canvas with a reading size; the open question is whether focusing a single card is the next step, and whether free placement is worth taking at all, since this layout is deterministic on purpose. Nothing built. Tracked as [issue #1](https://github.com/irvan-putra/tangkai/issues/1).

## License

AGPL-3.0-or-later. See `LICENSE`.

---

Built with AI assistance (Instinct and others). Not everything has been reviewed by Irvan.
