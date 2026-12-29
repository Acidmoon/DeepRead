#!/usr/bin/env python3
"""Build DeepRead's downloadable reader font subsets.

Two tiers are produced per family/weight:
  tier 1 — 通用规范汉字表一级字表（3500 常用字）+ ASCII/拉丁 + 标点符号
  tier 2 — 通用规范汉字表全部（一级+二级+三级）+ ASCII/拉丁 + 标点符号

The app downloads tier 1 first and upgrades to tier 2 when a book uses a
character outside tier 1 (see ReaderFontManager on the Android side).
Glyphs outside both tiers fall back to the system serif font.

Sources (personal use, no redistribution fee):
  * 仓耳今楷 02 W04/W05 — shipped in tw93/Kami (free for personal use)
  * 思源宋体 SC Regular/Medium — Adobe Source Han Serif (SIL OFL 1.1)

Usage:
  python3 tools/fonts/build_reader_fonts.py \
      --kai-dir /data/reference/Kami/assets/fonts \
      --song-dir /tmp/shs/OTF/SimplifiedChinese \
      --out build/reader-fonts
"""

from __future__ import annotations

import argparse
import hashlib
import json
import shutil
from datetime import datetime, timezone
from pathlib import Path

from fontTools import subset

REPO_ROOT = Path(__file__).resolve().parents[2]
CHARS_TIER1 = REPO_ROOT / "tools" / "fonts" / "chars_tier1.txt"
CHARS_TIER2 = REPO_ROOT / "tools" / "fonts" / "chars_tier2.txt"
ASSET_TIER1 = REPO_ROOT / "app" / "src" / "main" / "assets" / "fonts" / "tier1_chars.txt"

# family id -> (label, ext, {weight: (source filename in family dir)})
FAMILIES = {
    "kai": {
        "label": "仓耳今楷",
        "ext": "ttf",
        "weights": {"400": "TsangerJinKai02-W04.ttf", "500": "TsangerJinKai02-W05.ttf"},
    },
    "song": {
        "label": "思源宋体",
        "ext": "otf",
        "weights": {"400": "SourceHanSerifSC-Regular.otf", "500": "SourceHanSerifSC-Medium.otf"},
    },
}


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def subset_font(src: Path, dst: Path, text_file: Path) -> None:
    args = [
        str(src),
        f"--text-file={text_file}",
        f"--output-file={dst}",
        "--layout-features=*",
        "--name-IDs=*",
        "--notdef-outline",
        "--recommended-glyphs",
    ]
    subset.main(args)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kai-dir", required=True, type=Path)
    parser.add_argument("--song-dir", required=True, type=Path)
    parser.add_argument("--out", default=REPO_ROOT / "build" / "reader-fonts", type=Path)
    parser.add_argument(
        "--public-base-url",
        default="https://fitness.acidmoon.online/deepread/fonts",
    )
    args = parser.parse_args()

    source_dirs = {"kai": args.kai_dir, "song": args.song_dir}
    args.out.mkdir(parents=True, exist_ok=True)
    # Keep the app's tier-1 coverage list identical to what was actually subset.
    ASSET_TIER1.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(CHARS_TIER1, ASSET_TIER1)

    tiers = {"1": CHARS_TIER1, "2": CHARS_TIER2}
    manifest = {
        "schemaVersion": "1.0",
        "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "publicBaseUrl": args.public_base_url,
        "families": {},
    }

    for family, spec in FAMILIES.items():
        entry = {"label": spec["label"], "weights": {}}
        for weight, filename in spec["weights"].items():
            src = source_dirs[family] / filename
            if not src.is_file():
                raise SystemExit(f"missing source font: {src}")
            weight_entry = {}
            for tier, chars_file in tiers.items():
                name = f"{family}-{weight}-t{tier}.{spec['ext']}"
                dst = args.out / name
                subset_font(src, dst, chars_file)
                weight_entry[tier] = {
                    "file": name,
                    "bytes": dst.stat().st_size,
                    "sha256": sha256(dst),
                    "url": f"{args.public_base_url}/{name}",
                }
                print(f"{name}: {dst.stat().st_size / 1024 / 1024:.2f} MiB")
            entry["weights"][weight] = weight_entry
        manifest["families"][family] = entry

    (args.out / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(json.dumps(manifest, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()