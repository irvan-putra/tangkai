# Changelog

## 0.1.5

- The card count and the update time move out of the title row into the space to the right
  of the tabs, under Refresh and Pairing. Both stay at any text size, and the line only
  drops the time when the space is genuinely too short.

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
