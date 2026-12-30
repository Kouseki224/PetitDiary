#!/usr/bin/env python3
"""Generate latest.json for GitHub Releases based remote updates."""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import re
from pathlib import Path


def read_notes(changelog: Path, version_name: str) -> list[str]:
    if not changelog.is_file():
        return [f"更新至 {version_name}"]
    lines = changelog.read_text(encoding="utf-8").splitlines()
    in_section = False
    notes: list[str] = []
    for line in lines:
        if line.startswith("## "):
            title = line[3:].strip()
            if in_section:
                break
            if title == version_name or title.startswith(version_name + " "):
                in_section = True
            continue
        if not in_section:
            continue
        stripped = line.strip()
        if stripped.startswith(("- ", "* ")):
            note = stripped[2:].strip()
            if note:
                note = note.replace("`", "").replace("**", "")
                notes.append(note)
    return notes[:12] or [f"更新至 {version_name}"]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--version-code", required=True, type=int)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--repo", required=True)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--changelog", type=Path, default=Path("CHANGELOG.md"))
    parser.add_argument("--channel", default="stable")
    parser.add_argument("--min-supported", type=int, default=0)
    parser.add_argument("--force", action="store_true")
    args = parser.parse_args()

    data = args.apk.read_bytes()
    sha256 = hashlib.sha256(data).hexdigest()
    apk_name = args.apk.name
    manifest = {
        "channel": args.channel,
        "versionCode": args.version_code,
        "versionName": args.version_name,
        "apkUrl": f"https://github.com/{args.repo}/releases/download/{args.tag}/{apk_name}",
        "size": len(data),
        "sha256": sha256,
        "minSupportedVersionCode": args.min_supported,
        "force": bool(args.force),
        "publishedAt": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "notes": read_notes(args.changelog, args.version_name),
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {args.out}: versionCode={args.version_code} versionName={args.version_name} sha256={sha256}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
