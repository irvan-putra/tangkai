#!/usr/bin/env python3
"""Scaffold a paired-feed app for another repository, from this one.

The app in app/ is the reference implementation of the paired feed: one sealed file on a
static host, a key the phone makes and never sends, and no passphrase to type. This script
copies that app into a new repository under a new identity, so the only thing left to write
is the document itself.

    python3 tools/new_paired_app.py \
        --package com.example.notes \
        --label notes \
        --feed https://example.com/notes/feed/index.txt \
        --out ../notes-app

What it changes: the package name everywhere, the launcher label, the feed address, the
repository name, and the page path the publisher writes to (site/feed/index.txt). What it
leaves alone: the crypto, the feed reader, the store, the map and the outline, which are
the parts that already work.

Three files carry the document and are the ones to rewrite:

    app/src/main/java/<package>/Payload.java   the shape of your JSON
    app/src/main/java/<package>/MapView.java   the picture, if you want one
    app/src/main/java/<package>/Outline.java   the list of rows in the Text tab

Nothing here needs this repository's host, owner or Pages site.
"""
import argparse
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# What a new repository needs and nothing else. The demo site, this app's release notes,
# its README and its workflows are all specific to the app that lives here.
COPY = [
    "app",
    "build.gradle",
    "settings.gradle",
    "gradle.properties",
    "gradlew",
    "gradlew.bat",
    "gradle",
    ".gitignore",
    "tools/encrypt_feed.py",
    "tools/publish_payload.py",
    "tools/version_icons.py",
    "tools/signing.py",
    "tools/assets",
    "tests/feed.cjs",
]

TEXT_SUFFIXES = {".java", ".gradle", ".xml", ".py", ".cjs", ".js", ".md", ".yml", ".yaml", ".json", ".txt", ".properties"}

OLD_PACKAGE = "com.vanipy.tangkai"
# The package is named in three shapes in this repository, and a rewrite that knows one of them
# leaves the other two behind: the dotted package, the slash form in app/build.gradle's appClasses
# fileTree, and the bare root in a comment. A scaffolded app whose appClasses matches no class file
# measures nothing, and an empty class set reads as a pass, so all three are rewritten.
OLD_PACKAGE_PATH = OLD_PACKAGE.replace(".", "/")
OLD_PACKAGE_ROOT = ".".join(OLD_PACKAGE.split(".")[:2])
OLD_SLUG = "tangkai"
OLD_FEED = "https://vanipy.com/tangkai/feed/index.txt"
OLD_PAGE_DIR = "pages-base"

BUILD_WORKFLOW = """name: build

on:
  push:
    branches: [main]
  pull_request:

jobs:
  test:
    runs-on: ubuntu-latest
    timeout-minutes: 20
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - name: Unit tests
        run: ./gradlew --no-daemon test
      - name: Build the app
        run: ./gradlew --no-daemon assembleDebug
"""

PAGES_WORKFLOW = """name: publish the feed

on:
  push:
    branches: [main]
    paths: ['site/**']
  workflow_dispatch:

permissions:
  contents: read
  pages: write
  id-token: write

concurrency:
  group: pages
  cancel-in-progress: false

jobs:
  publish:
    runs-on: ubuntu-latest
    environment:
      name: github-pages
      url: ${{ steps.deploy.outputs.page_url }}
    steps:
      - uses: actions/checkout@v4
      - name: Check the payload file
        run: python3 tools/publish_payload.py --check
      - uses: actions/configure-pages@v5
        with:
          # A repository that has never published has Pages off; this turns it on.
          enablement: true
      - uses: actions/upload-pages-artifact@v3
        with:
          path: site
      - id: deploy
        uses: actions/deploy-pages@v4
"""

RELEASE_WORKFLOW = """name: release

# Signed release. The keystore and its passwords live only in this repository's Actions
# secrets, set once with tools/signing.py; the encrypted recovery copy lives outside the
# repository. Manual trigger only, so the tag and the binary always match the inputs.

on:
  workflow_dispatch:
    inputs:
      version_name:
        description: 'versionName, dotted numeric, e.g. 0.1.0'
        required: true
      version_code:
        description: 'versionCode, positive integer, must exceed the current one'
        required: true

permissions:
  contents: write

concurrency:
  group: release
  cancel-in-progress: false

jobs:
  build:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - name: Prepare the version badge
        run: python3 -m pip install Pillow==12.3.0
      - name: Validate and stamp the version
        env:
          IN_NAME: ${{ inputs.version_name }}
          IN_CODE: ${{ inputs.version_code }}
        run: |
          set -euo pipefail
          [[ "$IN_NAME" =~ ^[0-9]+\\.[0-9]+\\.[0-9]+$ ]] || { echo "bad versionName: $IN_NAME"; exit 1; }
          [[ "$IN_CODE" =~ ^[0-9]+$ ]] && [ "$IN_CODE" -gt 0 ] || { echo "bad versionCode: $IN_CODE"; exit 1; }
          cur_name=$(grep -oP "versionName '\\\\K[^']+" app/build.gradle)
          cur_code=$(grep -oP 'versionCode \\K[0-9]+' app/build.gradle)
          [ "$IN_CODE" -gt "$cur_code" ] || { echo "versionCode $IN_CODE not above current $cur_code"; exit 1; }
          [ "$IN_NAME" != "$cur_name" ] || { echo "versionName unchanged ($cur_name)"; exit 1; }
          sed -i "s/versionName '.*'/versionName '$IN_NAME'/" app/build.gradle
          sed -i "s/versionCode .*/versionCode $IN_CODE/" app/build.gradle
          python3 tools/version_icons.py "$IN_NAME"
          git config user.name "$GITHUB_ACTOR"
          git config user.email "$GITHUB_ACTOR@users.noreply.github.com"
          git commit -am "release: stamp v$IN_NAME ($IN_CODE)" || true
          git push origin HEAD:main
      - name: Unit tests
        run: ./gradlew --no-daemon test
      - name: Build the unsigned release
        run: ./gradlew --no-daemon assembleRelease
      - name: Sign, then verify the signature
        env:
          KEYSTORE_BASE64: ${{ secrets.KEYSTORE_BASE64 }}
          KEYSTORE_PASSWORD: ${{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: |
          set -euo pipefail
          echo "$KEYSTORE_BASE64" | base64 -d > "$RUNNER_TEMP/release.jks"
          UNSIGNED=$(ls app/build/outputs/apk/release/*-unsigned.apk | head -1)
          OUT="$RUNNER_TEMP/app-release.apk"
          BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
          "$BT/zipalign" -f -p 4 "$UNSIGNED" "$RUNNER_TEMP/aligned.apk"
          "$BT/apksigner" sign --ks "$RUNNER_TEMP/release.jks" --ks-pass "pass:$KEYSTORE_PASSWORD" \\
            --ks-key-alias "$KEY_ALIAS" --key-pass "pass:$KEY_PASSWORD" \\
            --out "$OUT" "$RUNNER_TEMP/aligned.apk"
          "$BT/apksigner" verify --print-certs "$OUT" | head -3
          echo "APK=$OUT" >> "$GITHUB_ENV"
      - name: Publish the release
        env:
          GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}
          NAME: ${{ inputs.version_name }}
        run: |
          set -euo pipefail
          gh release create "v$NAME" "$APK" --title "v$NAME" --notes "Signed release $NAME."
"""

README = """# {label}

An app that reads one sealed file: {feed}

The document it shows is yours. The key that opens it is made on the phone and never leaves
it, so there is no passphrase to type and nothing to log in to.

## What to change

Three files carry the document:

- `app/src/main/java/{pkgpath}/Payload.java` the shape of your JSON
- `app/src/main/java/{pkgpath}/MapView.java` the picture, if you want one
- `app/src/main/java/{pkgpath}/Outline.java` the rows in the Text tab

## Build and release

Needs JDK 17 and the Android SDK (`ANDROID_HOME` or `local.properties`), plus `gh` and `gpg`
for the release and the key backup.

    ./gradlew test assembleDebug

The launcher icon carries the version in its badge. The release workflow redraws it for the
version you release; to do it by hand, `python3 tools/version_icons.py <version>` with
Pillow installed.

A signed release comes from the release workflow. Create the key once with
`python3 tools/signing.py new --alias <name> --name "CN=..., O=..., C=..." --out ~/keys/<name>`,
set the four secrets it prints, and keep its encrypted backup somewhere outside this
repository.

## Pair, then publish

Install the release, open the app and press Pair. It shows a public key; that key is what the
document is encrypted to.

    python3 tools/publish_payload.py <public key from the app> < document.json

writes `site/feed/index.txt` as one `IFW1.` line; commit and push, and the site workflow
publishes it. Before the first publish the file holds `IFW0.awaiting-pairing`.

The address above is only the default the build carries. To point an installed app somewhere
else, open **Pairing** in the app and use **Change address**: it is stored on the phone and
wins over the default, so moving hosts needs no new build. An address has to start with
`https://` and name a host.
"""


def copy_tree(source, target, out):
    if source.is_dir():
        target.mkdir(parents=True, exist_ok=True)
        for child in sorted(source.iterdir()):
            if child.name in {"node_modules", ".git"}:
                continue
            copy_tree(child, target / child.name, out)
    else:
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(source, target)


def rewrite(path, package, label, feed, name):
    if path.suffix not in TEXT_SUFFIXES:
        return
    try:
        text = path.read_text(encoding="utf-8")
    except UnicodeDecodeError:
        return
    original = text
    text = text.replace(OLD_FEED, feed)
    text = text.replace(OLD_PACKAGE, package)
    text = text.replace(OLD_PACKAGE_PATH, package.replace(".", "/"))
    text = text.replace(OLD_PACKAGE_ROOT, ".".join(package.split(".")[:2]))
    text = text.replace(OLD_PAGE_DIR, "site")
    text = text.replace(OLD_SLUG, label)
    text = text.replace("TANGKAI", label.upper())
    text = text.replace("rootProject.name = '" + label + "'", "rootProject.name = '" + name + "'")
    if text != original:
        path.write_text(text, encoding="utf-8")


def mark_document_files(out, package):
    pkgpath = package.replace(".", "/")
    notes = {
        "Payload.java": "// THE DOCUMENT: this file decides the shape of the JSON your feed carries.\n"
                        "// Rewrite it for your own document; MainActivity reads what it exposes.\n",
        "MapView.java": "// THE PICTURE: draw your document here, or leave this file alone and keep the map.\n",
        "Outline.java": "// THE ROWS: this is the Text tab, the document as a list.\n",
    }
    for name, note in notes.items():
        path = out / "app/src/main/java" / pkgpath / name
        if path.exists():
            text = path.read_text(encoding="utf-8")
            if not text.startswith(note):
                path.write_text(note + text, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description="Scaffold a paired-feed app for another repository.")
    parser.add_argument("--package", required=True, help="application id, e.g. com.example.notes")
    parser.add_argument("--label", required=True, help="name under the icon, e.g. notes")
    parser.add_argument("--feed", required=True, help="https address the payload will be served at")
    parser.add_argument("--name", default=None, help="repository name; defaults to the label")
    parser.add_argument("--out", required=True, help="directory to write into; must not exist or be empty")
    args = parser.parse_args()

    if not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", args.package):
        sys.exit("package must look like com.example.notes")
    if not args.feed.startswith("https://"):
        sys.exit("the feed address must be https; the app refuses anything else")
    if not re.fullmatch(r"[a-z0-9-]+", args.label):
        sys.exit("label must be lowercase letters, digits or dashes")

    out = Path(args.out).expanduser().resolve()
    if out.exists() and any(out.iterdir()):
        sys.exit("%s already has files in it" % out)
    out.mkdir(parents=True, exist_ok=True)
    name = args.name or args.label

    for item in COPY:
        source = ROOT / item
        if not source.exists():
            sys.exit("missing %s; run this from a checkout of the app repository" % item)
        copy_tree(source, out / item, out)

    # the package directory carries the name, so move it before rewriting the text
    for tree in ("app/src/main/java", "app/src/test/java"):
        old = out / tree / OLD_PACKAGE.replace(".", "/")
        new = out / tree / args.package.replace(".", "/")
        if old.exists():
            new.parent.mkdir(parents=True, exist_ok=True)
            old.rename(new)

    for path in sorted(out.rglob("*")):
        if path.is_file():
            rewrite(path, args.package, args.label, args.feed, name)

    mark_document_files(out, args.package)

    # the icon carries the version in its badge, so a copied app must not wear this one's
    icons = subprocess.run([sys.executable, "tools/version_icons.py", "0.0.1"], cwd=out,
                           capture_output=True, text=True)
    if icons.returncode != 0:
        print("note: could not redraw the launcher icon; the release workflow does it with the")
        print("      version you release")

    # a new app starts at its own version, not the one this repository is on
    gradle = out / "app/build.gradle"
    text = gradle.read_text(encoding="utf-8")
    text = re.sub(r"versionCode \d+", "versionCode 1", text)
    text = re.sub(r"versionName '[^']*'", "versionName '0.0.1'", text)
    gradle.write_text(text, encoding="utf-8")

    # the placeholder payload, so the app has something to read before the first publish
    feed_file = out / "site/feed/index.txt"
    feed_file.parent.mkdir(parents=True, exist_ok=True)
    feed_file.write_text("IFW0.awaiting-pairing\n", encoding="utf-8")

    workflows = out / ".github/workflows"
    workflows.mkdir(parents=True, exist_ok=True)
    (workflows / "build.yml").write_text(BUILD_WORKFLOW, encoding="utf-8")
    (workflows / "pages.yml").write_text(PAGES_WORKFLOW, encoding="utf-8")
    (workflows / "release.yml").write_text(RELEASE_WORKFLOW, encoding="utf-8")

    (out / "README.md").write_text(
        README.format(label=args.label, feed=args.feed, pkgpath=args.package.replace(".", "/")),
        encoding="utf-8",
    )

    print("wrote %s" % out)
    print("  package %s, label %s, feed %s" % (args.package, args.label, args.feed))
    print("  next: rewrite Payload.java, then MapView.java and Outline.java, then")
    print("        cd %s && ./gradlew test assembleDebug" % out)


if __name__ == "__main__":
    main()
