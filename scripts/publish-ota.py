#!/usr/bin/env python3
"""Publishes the signed release APK and ota-manifest.json to the single-commit orphan `ota` branch.

Works identically both on Antigravity Cloud VMs and inside GitHub Actions on every push to `main`.
Reads the exact compiled `versionCode` and `versionName` from AGP's `output-metadata.json`.
"""
import datetime
import json
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
BUILD_GRADLE = REPO_ROOT / "app" / "build.gradle.kts"
RELEASE_DIR = REPO_ROOT / "app" / "build" / "outputs" / "apk" / "release"
DEFAULT_APK = RELEASE_DIR / "app-release.apk"
OUTPUT_METADATA = RELEASE_DIR / "output-metadata.json"


def run(cmd: list[str], input_text: str | None = None) -> str:
    return subprocess.check_output(cmd, cwd=REPO_ROOT, input=input_text, text=True).strip()


def extract_build_info() -> tuple[int, str, str]:
    gradle_text = BUILD_GRADLE.read_text(encoding="utf-8")
    repo_match = re.search(r'GITHUB_REPO",\s*"\\"([^"]+)\\""', gradle_text)
    github_repo = repo_match.group(1) if repo_match else os.environ.get("GITHUB_REPOSITORY", "cekay79/hoshi-hopper")

    if OUTPUT_METADATA.exists():
        meta = json.loads(OUTPUT_METADATA.read_text(encoding="utf-8"))
        elem = (meta.get("elements") or [{}])[0]
        vc = int(elem.get("versionCode", 101))
        vn = str(elem.get("versionName", f"0.2.{vc}"))
        return vc, vn, github_repo

    commit_count = int(run(["git", "rev-list", "--count", "HEAD"]) or "1")
    vc = int(os.environ.get("OTA_VERSION_CODE", str(100 + commit_count)))
    vn = os.environ.get("OTA_VERSION_NAME", f"0.2.{vc}")
    return vc, vn, github_repo


def ensure_git_identity() -> None:
    try:
        name = run(["git", "config", "user.name"])
    except subprocess.CalledProcessError:
        name = ""
    if not name:
        subprocess.check_call(["git", "config", "user.name", "github-actions[bot]"], cwd=REPO_ROOT)
        subprocess.check_call(
            ["git", "config", "user.email", "41898282+github-actions[bot]@users.noreply.github.com"],
            cwd=REPO_ROOT,
        )


def main() -> None:
    notes = sys.argv[1] if len(sys.argv) > 1 else run(["git", "log", "-1", "--pretty=%s (%h)"])
    apk_path = Path(sys.argv[2]) if len(sys.argv) > 2 else DEFAULT_APK
    if not apk_path.exists():
        raise SystemExit(f"Release APK not found at {apk_path}")

    ensure_git_identity()
    version_code, version_name, github_repo = extract_build_info()
    slug = github_repo.split("/")[-1]
    apk_name = f"{slug}.apk"
    apk_size = apk_path.stat().st_size
    title = f"Build #{version_code} (v{version_name})"

    apk_blob = run(["git", "hash-object", "-w", str(apk_path)])
    manifest = {
        "versionCode": version_code,
        "versionName": version_name,
        "title": title,
        "notes": notes,
        "apkFileName": apk_name,
        "apkSizeBytes": apk_size,
        "apkDownloadUrl": f"https://github.com/{github_repo}/raw/ota/{apk_name}",
        "publishedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    }
    with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as tmp:
        json.dump(manifest, tmp, indent=2, ensure_ascii=False)
        tmp_path = tmp.name
    try:
        manifest_blob = run(["git", "hash-object", "-w", tmp_path])
    finally:
        os.unlink(tmp_path)

    tree_sha = run(
        ["git", "mktree"],
        input_text=f"100644 blob {apk_blob}\t{apk_name}\n100644 blob {manifest_blob}\tota-manifest.json\n",
    )
    commit_sha = run(["git", "commit-tree", tree_sha, "-m", f"OTA {title}: {notes}"])
    subprocess.check_call(["git", "push", "-f", "origin", f"{commit_sha}:refs/heads/ota"], cwd=REPO_ROOT)
    print(f"Published {title} ({apk_size // 1024} KB) -> https://github.com/{github_repo}/raw/ota/{apk_name}")


if __name__ == "__main__":
    main()
