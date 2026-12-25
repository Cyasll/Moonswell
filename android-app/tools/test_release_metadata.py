"""Host-independent contract tests. Run from android-app with python3 -B -m unittest discover tools."""
import hashlib
import subprocess
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from release_metadata import inspect_apk


class MetadataTests(unittest.TestCase):
    def setUp(self):
        workspace = tempfile.TemporaryDirectory()
        self.addCleanup(workspace.cleanup)
        self.root = Path(workspace.name)
        self.file = self.root / "Moonswell-v1.0.3.apk"
        self.file.write_bytes(b"synthetic release")
        self.badging = "package: name='com.moonswell.app' versionCode='21' versionName='1.0.3' compileSdkVersion='36'"

    @patch("release_metadata.subprocess.run")
    @patch("release_metadata.subprocess.check_output")
    def test_complete(self, dump, verify):
        dump.return_value = self.badging
        meta = inspect_apk(self.file, self.root)
        verify.assert_called_once_with([self.root / "apksigner", "verify", "--min-sdk-version", "30", self.file], check=True)
        self.assertEqual(meta, dict(schema=1, packageName="com.moonswell.app", apk=self.file.name,
                                    versionName="1.0.3", versionCode=21, size=17,
                                    sha256=hashlib.sha256(self.file.read_bytes()).hexdigest()))

    @patch("release_metadata.subprocess.check_output")
    def test_not_a_distribution(self, dump):
        for invalid in [
            "", self.badging + "\napplication-debuggable", self.badging + "\ntestOnly='-1'",
            self.badging + " split='config'", self.badging.replace("21", "0"),
            self.badging.replace("moonswell", "other"),
        ]:
            dump.return_value = invalid
            with self.assertRaises(ValueError):
                inspect_apk(self.file, self.root)
        with self.assertRaises(ValueError):
            inspect_apk(self.root / "Mac.dmg", self.root)

    @patch("release_metadata.subprocess.run", side_effect=subprocess.CalledProcessError(1, "apksigner"))
    @patch("release_metadata.subprocess.check_output")
    def test_signature_validation_is_required(self, dump, _verify):
        dump.return_value = self.badging
        with self.assertRaises(subprocess.CalledProcessError):
            inspect_apk(self.file, self.root)
