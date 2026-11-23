# Old details (pre-2026-11-23 refresh)

Archived on 2026-11-23 before the repo-details refresh. Current details are in
README.md and the repo metadata.

## About description (before)

A fictional life, branching outward. Interactive profile mind-map demo.

## Website field (before)

(none)

## README.md (before)

```markdown
# tangkai

An interactive profile mind map, with one fictional person at the center and five color-coded areas branching into 21 threads and 32 details.

All profile names, places, projects and activities are invented. This is not a renamed or redacted real profile. The public implementation was written independently, with no private profile data, images or asset bundles.

## Explore

- Drag to pan, pinch or scroll to zoom.
- Use **+**, **−**, **Fit whole map**, or **Reading size**.
- Choose an area from **Explore a branch** or the five branch cards.
- Focus the map and use arrow keys to pan, `+` / `-` to zoom, or `0` to fit.
- The full text outline works without navigating the map. JavaScript is required to render the map and outline.

Fit view is an overview, not a reading view, especially on phones. Reading size centers the profile at 100%; pan from there to read individual cards.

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

The Chromium smoke test checks 320, 390 and 1280px layouts, 59 cards / 58 connections, card collisions, text overflow, page overflow, zoom, pointer drag, keyboard pan, fit, branch focus, multi-touch pinch, and the text outline. It saves screenshots for visual review. These tests do not establish compatibility with every mobile browser or a physical device.

The Pages workflow runs these tests, uploads seven-day screenshots, and publishes only the four static site files. Set GitHub Pages to GitHub Actions.

## License

AGPL-3.0-or-later. See `LICENSE`.

```
