# An app for another person's Instinct

This is the other half of [paired-feed-for-another-instinct.md](https://github.com/irvan-putra/tindak/blob/main/docs/paired-feed-for-another-instinct.md),
which covers the sealed file itself. This one takes you from a JSON document to a signed
APK, using the app in this repository as the template.

You get: an app that fetches one file over https, opens it with a key the phone made, shows
the document, keeps the last copy for offline, and carries a pair of screens for pairing.
No account, no server, no passphrase to type.

## 1. Write down your document

The app draws a tree of cards, a list of rows, and notes. Anything fits that shape. A
minimal document is:

```json
{
  "v": 1,
  "generated": "2026-12-21",
  "header": {"title": "Notes", "fact": "21 Dec 2026", "intro": "What this is."},
  "map": {"key": "root", "name": "You", "status": "", "emoji": "🙂", "children": [
    {"key": "a", "name": "An area", "status": "2 threads", "emoji": "🌱", "children": [
      {"key": "a1", "name": "A thread", "status": "Done", "emoji": "📌", "children": [
        {"key": "a11", "name": "A piece", "status": "what happened", "emoji": "·"}
      ]}
    ]}
  ]},
  "stand": [{"number": 1, "name": "Something", "detail": "Where it stands.", "value": "Open"}],
  "traits": [{"name": "How you work", "detail": "A sentence."}],
  "callout": {"title": "A read", "body": "Not a verdict."},
  "notes": {"title": "Notes", "intro": "The long form.", "closing": "Checked 21 Dec 2026.",
            "sections": [{"title": "Who", "blocks": [{"type": "p", "text": "A paragraph."},
                                                    {"type": "list", "items": ["One", "Two"]}]}]},
  "closing": "Mapped and checked."
}
```

Every field is optional except `map`, and the app copes with a missing one by showing
nothing there. If your document is a flat list, give it one area with one thread per item.

## 2. Scaffold the app

From a checkout of this repository:

    python3 tools/new_paired_app.py \
        --package com.example.notes \
        --label notes \
        --feed https://example.com/notes/feed/index.txt \
        --out ../notes-app

That writes a complete repository: the app under a new package and label, the feed address
in the reader and in the publisher, `site/feed/index.txt` holding `IFW0.awaiting-pairing`,
three workflows (build, publish the feed, release), and a README. The version starts at
`0.0.1 (1)`.

What it does not copy: this repository's demo site, its release notes, its patuh gate, and
its own README, because none of them belong to your app.

## 3. Change the document files

Three files carry everything document-specific. They are marked with a comment at the top
of each.

- `Payload.java` is the shape: it reads your JSON and exposes it. Rewrite it for your
  document. `MainActivity` uses `title`, `intro`, `fact`, `closing`, `map`, `stand`,
  `traits`, `calloutTitle`, `calloutBody`, `notesTitle`, `notesIntro`, `notesClosing`,
  `notes`, and `cardCount()`.
- `Outline.java` turns the document into the rows of the Text tab, as
  `Outline.rows(payload)` returning `Row(kind, area, text)`. Keep the kinds and the order
  rule and the tab reads as before.
- `MapView.java` draws `payload.map`. Keep it if you keep the tree; drop the Map tab by
  removing its `tabButton` line in `MainActivity` if you do not want a picture.

`Crypto`, `Json`, `FeedSync` and `Prefs` are the format and the store. Leave them alone:
they are what the phone on the other side already speaks.

## 4. Build it

The machine needs four things, and the first failure you will see names the missing one:

- **JDK 17.** With anything older the build stops with "Android Gradle plugin requires Java 17".
- **The Android SDK**, with `ANDROID_HOME` set or a `local.properties` naming it. Android Studio
  installs both; without it, `sdkmanager` from the command-line tools does the same.
- **`gh`**, the GitHub CLI, for the secrets in step 5 and the release.
- **`gpg`**, for the encrypted key backup.

    cd ../notes-app
    ./gradlew test assembleDebug

The tests that come with the scaffold cover the crypto against a known answer, the payload
reader and the layout, so a green run means the copy is intact.

## 5. Make the signing key

Do this once per app, before the first release. Without the same key, Android refuses every
update.

    python3 tools/signing.py new --alias notes \
        --name "CN=Your Name, O=example, C=ID" --out ~/keys/notes

It prints four `gh secret set` commands that read the values from files, so no password
reaches your terminal or your shell history. Run them against your repository.

Then, while the key still exists on this machine:

    python3 tools/signing.py backup --dir ~/keys/notes --out notes-signing-key-backup.txt

That is one ASCII-armored file encrypted with AES256 under the recovery password written to
`~/keys/notes/recovery.txt`. Put the backup somewhere outside the repository, put the
recovery password in a password manager, and delete the local copies of both. To come back
from a lost machine:

    python3 tools/signing.py restore --in notes-signing-key-backup.txt --out ~/keys/notes \
        --passphrase-file ~/recovery-password.txt

The certificate fingerprint must match the one the app was first published with, or the
release will install as a different app.

## 6. Release it, and install it

Run the release workflow once with a version, from the Actions tab or with `gh`:

    gh workflow run release.yml -f version_name=0.0.1 -f version_code=1

It stamps the version and the icon badge, runs the tests, signs with the four secrets and
publishes the APK as a GitHub release. Install that APK on the phone.

## 7. Pair, then publish

Open the app and press Pair. It makes a P-256 key on the phone and shows the public half. That
key is what the document is encrypted to, so this comes before any publish.

    python3 tools/publish_payload.py <public key from the app's pairing screen> < document.json

That writes one `IFW1.` line into `site/feed/index.txt`. Commit and push; the site workflow
checks the file with `--check` before it deploys, so a plaintext document cannot go out by
accident. Then **Refresh** in the app: it fetches `https://example.com/notes/feed/index.txt`,
which is the address the scaffold put in the app, and opens the document. Before the first
publish it says it is waiting, which is correct.

A repository that has never published needs Pages switched on once: **Settings → Pages → Build
and deployment → Source: GitHub Actions**. The scaffold's workflow asks GitHub to enable it as
well, but the setting is worth knowing when a first deploy fails.

The address in the build is only the default. **Pairing → Change address** stores a different
one on the phone and wins over it, so moving to another host later needs no new build; it has
to start with `https://` and name a host.

## What this deliberately leaves out

- **A passphrase-locked web page.** The app that started this pattern had one and it was
  removed on purpose: the phone holds the key, so there is nothing to type. If you want a
  page as well, that is tindak's page model, documented in
  [feed-on-pages.md](https://github.com/irvan-putra/tindak/blob/main/docs/feed-on-pages.md).
- **A patuh consistency gate.** This repository runs one because it belongs to a family of
  apps that share a registry. A new app does not need it, and the scaffold does not add it.
- **An in-app updater.** Releases are manual installs over the old app, same package, same
  signer.

## What is checked

`build.yml` scaffolds an app into a temporary directory with `tools/new_paired_app.py` and
builds it, so the template cannot rot: if a change here breaks the copy, that job fails.
`tests/test_signing.py` makes a keystore, backs it up and restores it, and compares the
keystore byte for byte.
