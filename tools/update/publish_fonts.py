#!/usr/bin/env python3
"""Upload built reader font subsets (and manifest) to Tencent COS.

The Android app downloads these files on demand and caches them locally, so
they are uploaded once per font build rather than per app release.

Usage:
  python3 tools/update/publish_fonts.py \
      --dir build/reader-fonts \
      --env-file /tmp/deepread-cos.env \
      [--dry-run] [--force-overwrite]
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import publish_cos  # noqa: E402

FONT_CACHE_CONTROL = "public, max-age=31536000, immutable"
MANIFEST_CACHE_CONTROL = "public, max-age=300, must-revalidate"
FONT_CONTENT_TYPES = {
    ".ttf": "font/ttf",
    ".otf": "font/otf",
}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dir", required=True, type=Path, help="build output directory")
    parser.add_argument("--env-file", default=Path("/tmp/deepread-cos.env"), type=Path)
    parser.add_argument("--prefix", default="deepread")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--force-overwrite", action="store_true")
    args = parser.parse_args()

    fonts_dir: Path = args.dir
    manifest_path = fonts_dir / "manifest.json"
    if not manifest_path.is_file():
        raise SystemExit(f"找不到字体清单：{manifest_path}")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))

    cfg = publish_cos.resolve_config(args.env_file, args.prefix)
    prefix = cfg["prefix"]
    remote_prefix = f"{prefix}/fonts" if prefix else "fonts"

    uploads: list[tuple[Path, str, str, str]] = []
    for family in manifest["families"].values():
        for weight in family["weights"].values():
            for tier in weight.values():
                path = fonts_dir / tier["file"]
                if not path.is_file():
                    raise SystemExit(f"找不到字体文件：{path}")
                if path.stat().st_size != int(tier["bytes"]):
                    raise SystemExit(f"{path.name} 体积与清单不一致")
                if sha256_file(path) != str(tier["sha256"]).lower():
                    raise SystemExit(f"{path.name} SHA-256 与清单不一致")
                uploads.append(
                    (path, f"{remote_prefix}/{tier['file']}", FONT_CONTENT_TYPES[path.suffix], FONT_CACHE_CONTROL)
                )
    uploads.append(
        (manifest_path, f"{remote_prefix}/manifest.json", "application/json; charset=utf-8", MANIFEST_CACHE_CONTROL)
    )

    public_origin = cfg["public_origin"]
    result = {
        "status": "DRY_RUN" if args.dry_run else "PUBLISHED",
        "prefix": remote_prefix,
        "files": [
            {
                "key": key,
                "bytes": path.stat().st_size,
                "url": f"{public_origin}/{key}",
            }
            for path, key, _, _ in uploads
        ],
    }
    if args.dry_run:
        print(json.dumps(result, ensure_ascii=False, indent=2))
        return

    for path, key, content_type, cache_control in uploads:
        payload = path.read_bytes()
        origin_url = f"https://{cfg['origin_host']}/{key}"
        status, body = publish_cos.http_get_bytes(origin_url, timeout=60)
        if status == 200 and hashlib.sha256(body).hexdigest() == hashlib.sha256(payload).hexdigest():
            continue
        if status == 200 and not args.force_overwrite and path.suffix != ".json":
            raise SystemExit(f"远端已存在同名文件但内容不同，拒绝覆盖：{origin_url}（用 --force-overwrite 强制）")
        publish_cos.cos_put_object(
            cfg=cfg,
            object_key=key,
            payload=payload,
            content_type=content_type,
            cache_control=cache_control,
        )
        print(f"uploaded {key} ({len(payload)} bytes)", file=sys.stderr)

    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()