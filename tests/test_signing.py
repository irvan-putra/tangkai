"""A key nobody can restore is an app nobody can update, so the backup has to come back."""
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCRIPT = ROOT / "tools/signing.py"


def have(tool):
    return shutil.which(tool) is not None


@unittest.skipUnless(have("keytool") and have("gpg"), "needs keytool and gpg")
class SigningTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp(prefix="signing-"))
        self.keys = self.tmp / "keys"

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def run_tool(self, *args, check=True):
        return subprocess.run([sys.executable, str(SCRIPT), *args],
                              capture_output=True, text=True, check=check)

    def test_a_new_key_can_be_backed_up_and_restored(self):
        made = self.run_tool("new", "--alias", "notes",
                             "--name", "CN=Notes, O=example, C=ID", "--out", str(self.keys))
        self.assertIn("KEYSTORE_BASE64", made.stdout)
        self.assertIn("certificate SHA-256", made.stdout)
        keystore = self.keys / "keystore.jks"
        self.assertTrue(keystore.exists())

        backup = self.tmp / "notes-signing-key-backup.txt"
        self.run_tool("backup", "--dir", str(self.keys), "--out", str(backup))
        self.assertTrue(backup.read_text(encoding="utf-8").startswith("-----BEGIN PGP MESSAGE-----"))

        restored = self.tmp / "restored"
        self.run_tool("restore", "--in", str(backup), "--out", str(restored),
                      "--passphrase-file", str(self.keys / "recovery.txt"))
        self.assertEqual(keystore.read_bytes(), (restored / "notes.jks").read_bytes())
        self.assertIn("store password", (restored / "password.txt").read_text(encoding="utf-8"))

    def test_the_backup_does_not_open_with_the_wrong_password(self):
        self.run_tool("new", "--alias", "notes", "--name", "CN=Notes, O=example, C=ID",
                      "--out", str(self.keys))
        backup = self.tmp / "backup.txt"
        self.run_tool("backup", "--dir", str(self.keys), "--out", str(backup))
        wrong = self.tmp / "wrong.txt"
        wrong.write_text("not-the-password\n", encoding="utf-8")
        result = self.run_tool("restore", "--in", str(backup), "--out", str(self.tmp / "nope"),
                               "--passphrase-file", str(wrong), check=False)
        self.assertNotEqual(0, result.returncode)
        self.assertFalse((self.tmp / "nope" / "notes.jks").exists())

    def test_no_password_is_printed(self):
        made = self.run_tool("new", "--alias", "notes", "--name", "CN=Notes, O=example, C=ID",
                             "--out", str(self.keys))
        for secret_file in ("storepass.txt", "keypass.txt", "recovery.txt"):
            value = (self.keys / secret_file).read_text(encoding="utf-8").strip()
            self.assertNotIn(value, made.stdout, secret_file)

    def test_the_secret_files_are_private(self):
        self.run_tool("new", "--alias", "notes", "--name", "CN=Notes, O=example, C=ID",
                      "--out", str(self.keys))
        for name in ("storepass.txt", "keypass.txt", "recovery.txt", "keystore.jks",
                     "keystore.jks.b64", "alias.txt"):
            mode = (self.keys / name).stat().st_mode & 0o777
            self.assertEqual(0o600, mode, name)


if __name__ == "__main__":
    unittest.main()
