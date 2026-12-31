#!/usr/bin/env python3
"""Generate GitHub Release notes from CHANGELOG.md."""
from __future__ import annotations

import argparse
from pathlib import Path


def read_changelog_section(changelog: Path, version_name: str) -> list[tuple[str | None, list[str]]]:
    if not changelog.is_file():
        return []
    groups: list[tuple[str | None, list[str]]] = []
    in_section = False
    for raw in changelog.read_text(encoding="utf-8").splitlines():
        if raw.startswith("## "):
            title = raw[3:].strip()
            if in_section:
                break
            if title == version_name or title.startswith(version_name + " "):
                in_section = True
            continue
        if not in_section:
            continue
        if raw.startswith("### "):
            groups.append((raw[4:].strip(), []))
            continue
        stripped = raw.strip()
        if not stripped.startswith(("- ", "* ")):
            continue
        note = stripped[2:].strip()
        if not note:
            continue
        if not groups:
            groups.append((None, []))
        groups[-1][1].append(note)
    return [(heading, notes) for heading, notes in groups if notes]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--version-code", required=True, type=int)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--repo", required=True)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--previous-tag", default="")
    parser.add_argument("--changelog", type=Path, default=Path("CHANGELOG.md"))
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()

    groups = read_changelog_section(args.changelog, args.version_name)
    if not groups:
        raise SystemExit(
            f"no changelog entries found for {args.version_name} in {args.changelog}; "
            f"add a '## {args.version_name}' section before tagging"
        )

    lines = [
        "### 版本信息",
        "",
        "| 项目 | 内容 |",
        "| --- | --- |",
        f"| 版本 | `{args.version_name}`（`versionCode {args.version_code}`） |",
        f"| 提交 | `{args.commit}` |",
        "| 签名 | 正式 Release 签名 |",
        "",
        "### 更新内容",
        "",
    ]
    for heading, notes in groups:
        if heading:
            lines.append(f"#### {heading}")
            lines.append("")
        lines.extend(f"- {note}" for note in notes)
        lines.append("")

    apk_name = f"PetitDiary-{args.version_name}-arm64-v8a.apk"
    lines.extend(
        [
            "### 下载",
            "",
            "| 文件 | 说明 |",
            "| --- | --- |",
            f"| `{apk_name}` | Android 10+ / `arm64-v8a` 安装包 |",
            "| `SHA256SUMS.txt` | APK 的 SHA-256 校验值 |",
            "",
            "> 安装后可在「设置 → 检查更新」获取后续版本。",
            "> 手动安装请核对 SHA-256；签名不同的旧版或测试包请先卸载。",
        ]
    )
    if args.previous_tag:
        lines.extend(
            [
                "",
                f"**完整变更**：[{args.previous_tag}...{args.tag}]"
                f"(https://github.com/{args.repo}/compare/{args.previous_tag}...{args.tag})",
            ]
        )
    else:
        lines.extend(
            [
                "",
                f"**完整提交**：[{args.tag}](https://github.com/{args.repo}/commits/{args.tag})",
            ]
        )

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
