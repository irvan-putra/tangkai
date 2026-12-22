#!/usr/bin/env python3
"""Make, back up and restore the signing key for a paired-feed app.

An app is only updatable while its signing key stays the same, and only recoverable while
that key exists somewhere other than the machine that made it. This does the three steps
once per app:

    python3 tools/signing.py new --alias notes --name "CN=Your Name, O=example, C=ID" \\
        --out ~/keys/notes

    # put the four values it prints into the repository's Actions secrets, then
    python3 tools/signing.py backup --dir ~/keys/notes --out notes-signing-key-backup.txt

    # later, on another machine
    python3 tools/signing.py restore --in notes-signing-key-backup.txt --out ~/keys/notes

The backup is one ASCII-armored file encrypted with AES256 under the recovery password that
`new` writes into the directory. Keep the backup outside the repository and keep the
recovery password somewhere you can reach without that file, or the backup is no use.

Nothing here ever prints a password. The keystore, its passwords and the recovery password
are written to the directory with owner-only permissions.
"""
import argparse
import base64
import os
import secrets
import shutil
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

SECRETS = ("KEYSTORE_BASE64", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")


def run(*args, **kwargs):
    return subprocess.run(args, check=True, capture_output=True, text=True, **kwargs)


def keytool():
    path = shutil.which("keytool")
    if path is None:
        sys.exit("keytool not found; install a JDK")
    return path


def gpg():
    path = shutil.which("gpg")
    if path is None:
        sys.exit("gpg not found; install gnupg")
    return path


def write_private(path, text):
    path.write_text(text, encoding="utf-8")
    path.chmod(0o600)


def fingerprint(keystore, alias, storepass_file):
    out = run(keytool(), "-list", "-v", "-keystore", str(keystore), "-alias", alias,
              "-storepass:file", str(storepass_file)).stdout
    for line in out.splitlines():
        if "SHA256:" in line:
            return line.split("SHA256:", 1)[1].strip()
    return ""


def bundle(dir_path, alias, store_password, key_password):
    bundle_dir = dir_path / "bundle"
    if bundle_dir.exists():
        shutil.rmtree(bundle_dir)
    bundle_dir.mkdir()
    shutil.copy2(dir_path / "keystore.jks", bundle_dir / ("%s.jks" % alias))
    shutil.copy2(dir_path / "cert.pem", bundle_dir / "cert.pem")
    write_private(bundle_dir / "password.txt",
                  "store password: %s\nkey password: %s\nalias: %s\n" % (store_password, key_password, alias))
    write_private(bundle_dir / "README.txt",
                  "Signing key for the %s app.\n\n"
                  "Restore: extract this bundle, then run\n"
                  "  keytool -list -v -keystore %s.jks\n"
                  "with the store password above. The certificate SHA-256 must match the one in\n"
                  "the repository's Actions secrets, or Android will refuse the update.\n" % (alias, alias))
    archive = dir_path / "bundle.tar.gz"
    with tarfile.open(archive, "w:gz") as tar:
        for item in sorted(bundle_dir.iterdir()):
            tar.add(item, arcname=item.name)
    archive.chmod(0o600)
    return archive


def cmd_new(args):
    out = Path(args.out).expanduser().resolve()
    if out.exists() and any(out.iterdir()):
        sys.exit("%s already has files in it" % out)
    out.mkdir(parents=True, exist_ok=True)
    store_password = secrets.token_urlsafe(24)
    key_password = store_password
    recovery = secrets.token_urlsafe(32)

    write_private(out / "storepass.txt", store_password + "\n")
    write_private(out / "keypass.txt", key_password + "\n")
    write_private(out / "recovery.txt", recovery + "\n")

    run(keytool(), "-genkeypair", "-keystore", str(out / "keystore.jks"), "-alias", args.alias,
        "-keyalg", "RSA", "-keysize", "4096", "-validity", "10000", "-storetype", "JKS",
        "-dname", args.name, "-storepass:file", str(out / "storepass.txt"),
        "-keypass:file", str(out / "keypass.txt"))
    (out / "keystore.jks").chmod(0o600)

    pem = run(keytool(), "-exportcert", "-rfc", "-keystore", str(out / "keystore.jks"),
              "-alias", args.alias, "-storepass:file", str(out / "storepass.txt")).stdout
    write_private(out / "cert.pem", pem)

    archive = bundle(out, args.alias, store_password, key_password)
    encoded = base64.b64encode((out / "keystore.jks").read_bytes()).decode()

    write_private(out / "keystore.jks.b64", encoded + "\n")
    write_private(out / "alias.txt", args.alias + "\n")

    print("keystore:  %s" % (out / "keystore.jks"))
    print("certificate SHA-256: %s" % fingerprint(out / "keystore.jks", args.alias, out / "storepass.txt"))
    print("")
    print("Set the four repository secrets by reading them from these files, so no password")
    print("lands in your terminal or your shell history:")
    print("")
    for name, source in (("KEYSTORE_BASE64", out / "keystore.jks.b64"),
                         ("KEYSTORE_PASSWORD", out / "storepass.txt"),
                         ("KEY_ALIAS", out / "alias.txt"),
                         ("KEY_PASSWORD", out / "keypass.txt")):
        print("  gh secret set %-18s --repo OWNER/REPO < %s" % (name, source))
    print("")
    print("Then, before you delete anything:")
    print("  python3 tools/signing.py backup --dir %s --out %s-signing-key-backup.txt"
          % (out, args.alias))
    print("The recovery password is in %s. Move it to a password manager, keep it apart from"
          % (out / "recovery.txt"))
    print("the backup, and then delete the file. The bundle to encrypt is %s." % archive)


def cmd_backup(args):
    dir_path = Path(args.dir).expanduser().resolve()
    recovery = dir_path / "recovery.txt"
    if not recovery.exists():
        sys.exit("%s has no recovery.txt; run `new` here or restore a backup into it" % dir_path)
    archive = dir_path / "bundle.tar.gz"
    if not archive.exists():
        sys.exit("%s has no bundle.tar.gz; run `new` here first" % dir_path)
    out = Path(args.out).expanduser().resolve()
    run(gpg(), "--batch", "--yes", "--symmetric", "--cipher-algo", "AES256", "--armor",
        "--pinentry-mode", "loopback", "--passphrase-file", str(recovery),
        "--output", str(out), str(archive))
    out.chmod(0o600)
    print("wrote %s (%d bytes, AES256, ASCII-armored)" % (out, out.stat().st_size))
    print("It needs the recovery password from %s to open. Keep the two apart." % recovery)


def cmd_restore(args):
    source = Path(args.infile).expanduser().resolve()
    out = Path(args.out).expanduser().resolve()
    out.mkdir(parents=True, exist_ok=True)
    recovery = Path(args.passphrase_file).expanduser().resolve()
    with tempfile.NamedTemporaryFile(suffix=".tar.gz", delete=False) as handle:
        temp = Path(handle.name)
    try:
        run(gpg(), "--batch", "--yes", "--decrypt", "--pinentry-mode", "loopback",
            "--passphrase-file", str(recovery), "--output", str(temp), str(source))
        with tarfile.open(temp, "r:gz") as tar:
            tar.extractall(out)
    finally:
        temp.unlink(missing_ok=True)
    keystores = list(out.glob("*.jks"))
    if not keystores:
        sys.exit("the bundle held no .jks file")
    print("restored %s" % ", ".join(str(path) for path in keystores))
    if (out / "password.txt").exists():
        print("the store and key passwords are in %s" % (out / "password.txt"))
    print("check it with: keytool -list -v -keystore %s" % keystores[0])


def cmd_check(args):
    keystore = Path(args.keystore).expanduser().resolve()
    print("subject and certificate:")
    out = run(keytool(), "-list", "-v", "-keystore", str(keystore), "-alias", args.alias,
              "-storepass:file", str(Path(args.storepass_file).expanduser().resolve())).stdout
    for line in out.splitlines():
        if line.strip().startswith(("Owner:", "Valid from:", "SHA256:")):
            print("  " + line.strip())


def main():
    parser = argparse.ArgumentParser(description="Signing key for a paired-feed app: make, back up, restore.")
    sub = parser.add_subparsers(dest="command", required=True)

    new = sub.add_parser("new", help="make a keystore, its passwords and a recovery password")
    new.add_argument("--alias", required=True)
    new.add_argument("--name", required=True, help='dname, e.g. "CN=Your Name, O=example, C=ID"')
    new.add_argument("--out", required=True)
    new.set_defaults(func=cmd_new)

    backup = sub.add_parser("backup", help="write the encrypted, ASCII-armored backup")
    backup.add_argument("--dir", required=True)
    backup.add_argument("--out", required=True)
    backup.set_defaults(func=cmd_backup)

    restore = sub.add_parser("restore", help="open a backup into a directory")
    restore.add_argument("--in", dest="infile", required=True)
    restore.add_argument("--out", required=True)
    restore.add_argument("--passphrase-file", required=True)
    restore.set_defaults(func=cmd_restore)

    check = sub.add_parser("check", help="print a keystore's subject and fingerprint")
    check.add_argument("--keystore", required=True)
    check.add_argument("--alias", required=True)
    check.add_argument("--storepass-file", required=True)
    check.set_defaults(func=cmd_check)

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
