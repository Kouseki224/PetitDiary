#!/usr/bin/env python3
"""Repository verification: model/data hashes, notice sync, UTF-8/LF hygiene."""
from __future__ import annotations

import argparse
import hashlib
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

ASSET_DIGESTS = {
    "app/src/main/assets/model/ppocr/det.onnx": "d5608df1f49e7bce2373266127c0171cfb55bcd97d2937ef46db17eeabf5c2f6",
    "app/src/main/assets/model/ppocr/rec.onnx": "3095a0b67a50723faaa977eda5694e1c560fa472d3f4972787dff6943986fdd9",
    "app/src/main/assets/model/ppocr/keys.txt": "769e7fa79bb297b5f18d8dbd149e364a45bc61f2b3f574e5ea836f0b261c23a6",
    "app/src/main/assets/model/beach/beachcombing_det_int8.onnx": "124a77bafd56f586640c2c97a89e3fa2cd95b32cc332da3d6e1d1d6ac17e7042",
    "app/src/main/assets/model/hud/hud_icon_tiny.bin": "9c3c945223c7920556268b715d231d2795114743d3064ba8087cc3e31d06931f",
    "app/src/main/assets/model/icon/backpack_item_int8.onnx": "946108e290619d41f34371af0ea7262e8f48eb00fc7ebbd7c80a256f5a2ab940",
    "app/src/main/assets/model/icon/backpack_item_bank.bin": "0c734c11ea14fcc274edc52f756fffc141419e3248316f06b1cd56a3ba941e2d",
    "app/src/main/assets/catalog/catalog.json": "3eabc9568e5e6a17386b447177ecc2b3f17819a47919d3349b4597a8dd3ea53d",
    "app/src/main/assets/catalog/prices.json": "a87484079d63ddeb4279e66c033b4420e637a5807d0089ba6415a1853b483804",
}

REQUIRED_NOTICES = [
    "app/src/main/assets/model/ppocr/NOTICE.txt",
    "app/src/main/assets/model/beach/NOTICE.txt",
    "app/src/main/assets/model/hud/NOTICE.txt",
    "app/src/main/assets/model/icon/NOTICE.txt",
]

TEXT_EXTENSIONS = {
    "kt", "kts", "java", "xml", "json", "md", "txt", "yml", "yaml",
    "toml", "properties", "gradle", "py", "gitattributes",
}
SKIP_DIRS = {".git", ".gradle", ".kotlin", "build", "dist", ".idea", "captures"}


def verify_assets(root: Path) -> int:
    errors: list[str] = []
    notice_file = root / "THIRD_PARTY_NOTICES.md"
    notice = notice_file.read_text(encoding="utf-8") if notice_file.is_file() else ""
    if not notice_file.is_file():
        errors.append("missing THIRD_PARTY_NOTICES.md")
    for rel, expected in ASSET_DIGESTS.items():
        path = root / rel
        if not path.is_file():
            errors.append(f"missing asset: {rel}")
            continue
        actual = hashlib.sha256(path.read_bytes()).hexdigest()
        if actual != expected:
            errors.append(f"hash mismatch: {rel} expected={expected} actual={actual}")
        if expected not in notice:
            errors.append(f"THIRD_PARTY_NOTICES.md missing hash for {rel} ({expected})")
    for rel in REQUIRED_NOTICES:
        path = root / rel
        if not path.is_file() or not path.read_text(encoding="utf-8").strip():
            errors.append(f"missing or empty notice: {rel}")
    license_path = root / "LICENSE"
    if not license_path.is_file() or "GNU AFFERO GENERAL PUBLIC LICENSE" not in license_path.read_text(encoding="utf-8"):
        errors.append("missing AGPL LICENSE")
    for rel in ["licenses/PaddleOCR-Apache-2.0.txt", "licenses/MaaCommonAssets-MIT.txt", "licenses/OnnxRuntime-MIT.txt"]:
        if not (root / rel).is_file():
            errors.append(f"missing license text: {rel}")
    if errors:
        print("verifyAssets failed:", file=sys.stderr)
        for e in errors:
            print(" -", e, file=sys.stderr)
        return 1
    print(f"verifyAssets OK ({len(ASSET_DIGESTS)} assets + {len(REQUIRED_NOTICES)} notices)")
    return 0


def verify_text(root: Path) -> int:
    errors: list[str] = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for name in filenames:
            path = Path(dirpath) / name
            rel = path.relative_to(root).as_posix()
            ext = path.suffix.lower().lstrip(".")
            if ext not in TEXT_EXTENSIONS and path.name not in {"gradlew", ".gitattributes", ".gitignore"}:
                continue
            data = path.read_bytes()
            if data.startswith(b"\xef\xbb\xbf"):
                errors.append(f"UTF-8 BOM found: {rel}")
    if errors:
        print("verifyText failed:", file=sys.stderr)
        for e in errors:
            print(" -", e, file=sys.stderr)
        return 1
    print("verifyText OK")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--assets", action="store_true")
    parser.add_argument("--text", action="store_true")
    args = parser.parse_args()
    if not args.assets and not args.text:
        args.assets = args.text = True
    code = 0
    if args.assets:
        code |= verify_assets(ROOT)
    if args.text:
        code |= verify_text(ROOT)
    return code


if __name__ == "__main__":
    raise SystemExit(main())
