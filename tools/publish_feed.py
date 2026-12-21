#!/usr/bin/env python3
"""Put an encrypted feed payload where the Pages site serves it.

The feed is one plain file: pages-base/feed/index.txt, published as
https://vanipy.com/tindak/feed/index.txt by the "publish site" workflow (that
workflow republishes whenever a push touches pages-base/). The file holds a
single line, IFW1.<payload>, and nothing else. It is ciphertext for one paired
phone; the plaintext feed and the private key never come near this repository.

Usage, from the repository root:

    python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json | python3 tools/publish_feed.py

That runs the existing encryptor (which stamps a fresh generated_at, so the
phone accepts the new list) and writes its output straight into the site.

    python3 tools/publish_feed.py --check

checks the committed file instead of writing it: exactly one payload, no
plaintext, nothing appended. The publish-site workflow runs this before it
deploys, so a plaintext feed committed by mistake stops the deploy.

Before the first real publish the file holds IFW0.awaiting-pairing, which the
app already understands as "your list has not been published yet".

Only the payload is written. Nothing here reads or prints the plaintext.
"""
import re
import sys
from pathlib import Path

DEFAULT_PATH = Path("pages-base/feed/index.txt")
URL = "https://vanipy.com/tindak/feed/index.txt"
AWAITING = "IFW0.awaiting-pairing"
# 40+ base64url characters is the reader's own minimum; the real payload is ~30 KB.
PAYLOAD = re.compile(r"^IFW1\.[A-Za-z0-9_-]{40,}$")
MAX_BYTES = 4 * 1024 * 1024  # the app refuses a body larger than this


def fail(message):
    sys.stderr.write("publish_feed: %s\n" % message)
    raise SystemExit(1)


def as_payload(text, source):
    """Return the one payload line in text, refusing anything that is not just that."""
    stripped = text.strip()
    if not stripped:
        fail("no payload on %s" % source)
    if "\n" in stripped or "\r" in stripped:
        fail("%s holds more than one line; the feed file is one payload and nothing else" % source)
    if stripped == AWAITING:
        return stripped
    if stripped.startswith("IFW0."):
        fail("%s is an IFW0 placeholder other than %s" % (source, AWAITING))
    if not stripped.startswith("IFW1."):
        # The encryptor prints the bare payload; the file needs the prefix.
        if "{" in stripped or '"' in stripped or "sections" in stripped:
            fail("%s looks like plaintext feed JSON, not ciphertext; refusing to publish it" % source)
        stripped = "IFW1." + stripped
    if not PAYLOAD.match(stripped):
        fail("%s is not a single IFW1 payload (base64url characters only)" % source)
    if len(stripped) > MAX_BYTES:
        fail("%s is larger than the reader's %d-byte body limit" % (source, MAX_BYTES))
    return stripped


def check(path):
    if not path.exists():
        fail("%s is missing; publish a feed first" % path)
    payload = as_payload(path.read_text(encoding="utf-8"), str(path))
    state = "awaiting-pairing placeholder" if payload == AWAITING else "one IFW1 payload"
    sys.stdout.write("publish_feed: %s holds %s (%d bytes) served at %s\n"
                     % (path, state, len(payload), URL))
    return 0


def write(path, allow_awaiting):
    payload = as_payload(sys.stdin.read(), "stdin")
    if payload == AWAITING and not allow_awaiting:
        fail("stdin is the awaiting-pairing placeholder; pass --awaiting-pairing to write that on purpose")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(payload + "\n", encoding="utf-8")
    sys.stdout.write("publish_feed: wrote %s (%d bytes)\n"
                     "  served at %s after the site republishes\n"
                     "  commit and push pages-base/feed/index.txt, then wait for the publish-site run\n"
                     "  (GitHub Pages caches for up to 10 minutes, so the phone may need two syncs)\n"
                     % (path, len(payload) + 1, URL))
    return 0


def main(argv):
    args = argv[1:]
    if args and args[0] == "--check":
        path = Path(args[1]) if len(args) > 1 else DEFAULT_PATH
        return check(path)
    if args and args[0] == "--awaiting-pairing":
        return write(DEFAULT_PATH, True)
    if args:
        fail("usage: publish_feed.py [--check [PATH]] [--awaiting-pairing] (payload on stdin)")
    return write(DEFAULT_PATH, False)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
