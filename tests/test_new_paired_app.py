"""The scaffold has to produce a repository that is somebody else's, not this one renamed."""
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCRIPT = ROOT / "tools/new_paired_app.py"


class ScaffoldTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp(prefix="scaffold-"))
        self.out = self.tmp / "notes-app"

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def scaffold(self, *extra):
        subprocess.run([sys.executable, str(SCRIPT), "--package", "com.example.notes",
                        "--label", "notes", "--feed", "https://example.com/notes/feed/index.txt",
                        "--out", str(self.out), *extra],
                       check=True, capture_output=True, text=True)

    def text_files(self):
        for path in self.out.rglob("*"):
            if path.is_file() and path.suffix in {".java", ".gradle", ".xml", ".py", ".md",
                                                  ".yml", ".json", ".txt", ".cjs"}:
                yield path

    def test_writes_a_project_under_the_new_identity(self):
        self.scaffold()
        self.assertTrue((self.out / "app/src/main/java/com/example/notes/MainActivity.java").exists())
        self.assertTrue((self.out / "app/src/test/java/com/example/notes/PayloadTest.java").exists())
        self.assertTrue((self.out / "site/feed/index.txt").exists())
        self.assertTrue((self.out / "README.md").exists())
        for name in ("build.yml", "pages.yml", "release.yml"):
            self.assertTrue((self.out / ".github/workflows" / name).exists(), name)

    def test_no_trace_of_the_app_it_came_from(self):
        self.scaffold()
        for path in self.text_files():
            text = path.read_text(encoding="utf-8", errors="replace")
            self.assertNotIn("com.vanipy", text, path)
            self.assertNotIn("vanipy.com", text, path)
            self.assertIsNone(re.search(r"\btangkai\b", text, re.IGNORECASE), path)

    def test_the_generated_app_measures_its_own_classes(self):
        """The coverage gate reads appClasses, so the fileTree has to name the new package.

        A path left over from the app this scaffold came from matches no class file, and an empty
        class set is the shape that reads as a pass rather than as a failure.
        """
        self.scaffold()
        gradle = (self.out / "app/build.gradle").read_text(encoding="utf-8")
        self.assertIn("include 'com/example/notes/**'", gradle)
        self.assertTrue((self.out / "app/src/main/java/com/example/notes").is_dir())

    def test_address_label_and_versions_are_the_new_ones(self):
        self.scaffold()
        reader = (self.out / "app/src/main/java/com/example/notes/FeedSync.java").read_text(encoding="utf-8")
        self.assertIn("https://example.com/notes/feed/index.txt", reader)
        manifest = (self.out / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn('android:label="notes"', manifest)
        gradle = (self.out / "app/build.gradle").read_text(encoding="utf-8")
        self.assertIn("versionCode 1", gradle)
        self.assertIn("versionName '0.0.1'", gradle)
        self.assertIn("applicationId 'com.example.notes'", gradle)

    def test_the_payload_file_starts_as_the_placeholder(self):
        self.scaffold()
        self.assertEqual("IFW0.awaiting-pairing\n", (self.out / "site/feed/index.txt").read_text(encoding="utf-8"))
        check = subprocess.run([sys.executable, "tools/publish_payload.py", "--check"],
                               cwd=self.out, capture_output=True, text=True)
        self.assertEqual(0, check.returncode, check.stderr)

    @unittest.skipUnless(__import__("importlib").util.find_spec("PIL"), "needs Pillow")
    def test_the_icon_is_redrawn_at_the_new_version(self):
        self.scaffold()
        made = (self.out / "app/src/main/res/drawable/ic_launcher.png").read_bytes()
        source = (ROOT / "app/src/main/res/drawable/ic_launcher.png").read_bytes()
        self.assertNotEqual(source, made)

    def test_the_release_redraws_the_version_badge(self):
        self.scaffold()
        release = (self.out / ".github/workflows/release.yml").read_text(encoding="utf-8")
        self.assertIn("tools/version_icons.py", release)
        self.assertIn('"$IN_NAME"', release)

    def test_the_document_files_are_marked(self):
        self.scaffold()
        for name in ("Payload.java", "MapView.java", "Outline.java"):
            text = (self.out / "app/src/main/java/com/example/notes" / name).read_text(encoding="utf-8")
            self.assertTrue(text.startswith("//"), name)

    def test_refuses_an_address_that_is_not_https(self):
        with self.assertRaises(subprocess.CalledProcessError):
            subprocess.run([sys.executable, str(SCRIPT), "--package", "com.example.notes",
                            "--label", "notes", "--feed", "http://example.com/feed",
                            "--out", str(self.out)], check=True, capture_output=True, text=True)

    def test_refuses_a_directory_with_files_in_it(self):
        self.out.mkdir(parents=True)
        (self.out / "keep.txt").write_text("mine", encoding="utf-8")
        with self.assertRaises(subprocess.CalledProcessError):
            self.scaffold()


if __name__ == "__main__":
    unittest.main()
