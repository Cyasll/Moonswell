"""Create optional manifest-only fixtures for UpdateDeviceTest, never for distribution.

Run with Python 3 after assembleDebug, with ANDROID_HOME and ANDROID_USER_HOME set.
The latter should be the isolated debug user directory used for the build.
"""
import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory


def run(*command):
    subprocess.run(list(map(str, command)), check=True)


def main():
    module = Path(__file__).resolve().parents[1] / "app"
    config = (module / "build.gradle.kts").read_text(encoding="utf-8")
    current = int(re.search(r"versionCode\s*=\s*([0-9]+)", config).group(1))
    package = re.search(r'applicationId\s*=\s*"([\w.]+)"', config).group(1)
    home = Path(os.environ["ANDROID_HOME"])
    debug = Path(os.environ["ANDROID_USER_HOME"]) / "debug.keystore"
    if not debug.is_file():
        raise SystemExit("Build the debug APK in an isolated ANDROID_USER_HOME first.")
    tools = home / "build-tools" / "35.0.0"
    dest = module / "build/generated/updateTestAssets/update-fixtures"
    dest.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=module / "build") as scratch:
        work = Path(scratch)
        other = work / "synthetic.p12"
        run("keytool", "-genkeypair", "-keystore", other, "-alias", "test",
            "-storepass", "android", "-keypass", "android", "-keyalg", "RSA",
            "-dname", "CN=Local Fixture", "-validity", "3", "-noprompt")
        manifest = work / "AndroidManifest.xml"
        for name, app, code, key in [
            ("next", package, current + 1, debug),
            ("older", package, current - 1, debug),
            ("other", package + ".other", current + 1, debug),
            ("wrong-signer", package, current + 1, other),
        ]:
            manifest.write_text(
                f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{app}" '
                f'android:versionCode="{code}" android:versionName="1.0.3-test">'
                '<uses-sdk android:minSdkVersion="30" android:targetSdkVersion="35" />'
                '<application android:hasCode="false" android:testOnly="true" /></manifest>',
                encoding="utf-8")
            unsigned = work / f"{name}.apk"
            run(tools / "aapt2", "link", "-I", home / "platforms/android-36/android.jar",
                "--manifest", manifest, "-o", unsigned)
            run(tools / "apksigner", "sign", "--ks", key, "--ks-pass", "pass:android",
                "--v4-signing-enabled", "false", "--out", dest / f"{name}.apk", unsigned)
    print("Generated four test-only APKs under", dest)


if __name__ == "__main__":
    main()
