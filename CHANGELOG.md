# Changelog

## 0.1.12

- The whole screen keeps clear of the status bar, the navigation bar and any display cutout: the
  layout is padded by the system insets, so nothing the app draws can sit under them.

## 0.1.11

- The map opens at 100%, where a card title is 16 pixels and about five cards fit across, instead
  of fitted to the whole graph where a title is about two pixels. Pinching out still reaches the
  whole graph.
- The tab row marks the current tab with the accent colour and an underline. Map, Text and Notes
  all stay at full ink, so the two that are not current read as available rather than switched off,
  and every tab keeps the same weight so choosing one cannot nudge the row.

## 0.1.10

- The update time is never cut. When the text size leaves no room for it beside Map, Text and
  Notes, it takes a line of its own underneath, right-aligned.

## 0.1.9

- The card count sits with the actions at the right end of the title row, next to Refresh, instead
  of floating in the gap after the version.
- The title row breaks onto a second line when the text size leaves no room for everything: the
  title and the version stay on the first line, and the count, Refresh and Pairing move to the next
  one, right-aligned. Nothing is squeezed out of the header at any text size.

## 0.1.8

- The version shows beside the title: v0.1.8, small and muted, on the same line as the card
  count. It is read from the build, so each release shows its own number.

## 0.1.7

- The feed address can be changed on the phone, without a new build: **Pairing → Change
  address** stores it and wins over the address the build carries. The field now refuses
  anything that is not `https://` with a host, instead of saving it and failing on the next
  fetch.

## 0.1.6

- The update stamp shows the date and the zone as well as the time: 21 Dec 2026 22:57 WIB.

## 0.1.5

- The card count stays on the title row beside tangkai; the update time moves to the right
  end of the tab row, under Refresh and Pairing.
- Both lines sit in fixed slots decided in the code, so nothing is measured at runtime and
  nothing flips between forms. An overflow at a large text size truncates in place.

## 0.1.4

- Fixed the crash on the way back from pairing: the kept map view was added to the new
  screen without being detached from the old one first.
- The header line has a fixed width of its own now, so the count and the time show at a
  normal text size and the label no longer flickers between the two forms.
- The pairing screen rebuilds after Check now, so its status line shows the result.

## 0.1.3

- The footer bar is removed. Every tab runs to the bottom edge.
- The header carries the card count and the time of the last refresh, small and quiet,
  beside the title. At a large text size the time drops before the count so the header
  stays one row.
- The zoom and pan hint is removed.
- The pairing screen gets a Back control, and the system back gesture returns to the
  tab you came from instead of leaving the app.

## 0.1.2

- The footer no longer overlaps the content. Every tab reserves the footer's measured
  height at the end of its scroll content, the map is held above it, and the footer is
  opaque.

## 0.1.1

- The Text screen leads with the five areas, each one tappable to jump to its
  section; the threads follow with the pieces beneath them.
- The site's caption about + and − and Fit whole map is gone from the Text screen.
  The map footer carries a hint for the phone instead: pinch to zoom, drag to pan,
  tap a card, with the fetch state after it.

## 0.1.0

- The app exists: pairing with a P-256 public key, the sealed payload at
  `pages-base/feed/index.txt`, the map drawn natively, the text outline, the notes,
  and the last copy kept on the phone for offline reading.
- The site keeps only the fictional demo. The earlier web gate is gone.
