"""Write moonswell-android.json beside a final, signed Android release APK. No network access."""
from argparse import ArgumentParser
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile


def inspect_apk(apk: Path, build_tools: Path):
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._+-]{0,150}\.apk", apk.name):
        raise ValueError("Use a plain Android release asset name ending in .apk.")
    if not apk.is_file() or not 0 < apk.stat().st_size <= 512 * 1024 * 1024:
        raise ValueError("Missing or unsupported APK size.")
    badging = subprocess.check_output(
        [build_tools / "aapt2", "dump", "badging", apk], encoding="utf-8")
    if "application-debuggable" in badging or "testOnly=" in badging:
        raise ValueError("Debug or test APKs cannot be published.")
    match = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'(.*)$",
                      badging, flags=re.MULTILINE)
    if not match or match[1] != "com.moonswell.app" or " split=" in match[4]:
        raise ValueError("Expected a standalone com.moonswell.app APK.")
    if not 0 < int(match[2]) <= 2_100_000_000 or not re.fullmatch("[0-9][0-9A-Za-z.+_-]{0,70}", match[3]):
        raise ValueError("Invalid version in package.")
    subprocess.run([build_tools / "apksigner", "verify", "--min-sdk-version", "30", apk], check=True)
    digest = hashlib.sha256()
    with apk.open("rb") as source:
        for chunk in iter(lambda: source.read(256 * 1024), b""):
            digest.update(chunk)
    return dict(schema=1, packageName=match[1], versionCode=int(match[2]), versionName=match[3],
                apk=apk.name, size=apk.stat().st_size, sha256=digest.hexdigest())


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--build-tools", type=Path)
    parser.add_argument("--notes", type=Path, help="Optional UTF-8 release notes. Defaults to GitHub release body.")
    parser.add_argument("--bridge-protocol", type=int, help="Only set if this release ships a compatible adapter.")
    args = parser.parse_args()
    try:
        tools = args.build_tools or Path(os.environ["ANDROID_HOME"]) / "build-tools" / "35.0.0"
        apk = args.apk.resolve(strict=True)
        info = inspect_apk(apk, tools)
        if args.bridge_protocol is not None:
            if not 1 <= args.bridge_protocol <= 2_147_483_647:
                raise ValueError("Bridge protocol must be a positive integer.")
            info["bridgeProtocol"] = args.bridge_protocol
        if args.notes is not None:
            notes = args.notes.read_text(encoding="utf-8").strip()
            if len(notes) > 4000:
                raise ValueError("Release notes are limited to 4,000 characters.")
            info["notes"] = notes
        dest = apk.parent / "moonswell-android.json"
        content = json.dumps(info, ensure_ascii=False, indent=2) + "\n"
        with tempfile.TemporaryDirectory(dir=apk.parent) as work:
            staged = Path(work) / dest.name
            staged.write_text(content, encoding="utf-8")
            staged.replace(dest)
        print(dest)
    except (KeyError, OSError, ValueError, subprocess.CalledProcessError) as exc:
        parser.error(str(exc))


if __name__ == "__main__":
    main()
