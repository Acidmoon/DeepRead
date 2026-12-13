#!/usr/bin/env python3
"""Zero-dependency Tencent Cloud COS publisher for DeepRead OTA updates."""

from __future__ import annotations

import argparse
import hashlib
import hmac
import json
import os
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

DEFAULT_PREFIX = "deepread"
DEFAULT_GITHUB_REPO = "Acidmoon/DeepRead"
DEFAULT_PUBLIC_BASE_URL = "https://fitness.acidmoon.online"
APK_CACHE_CONTROL = "public, max-age=31536000, immutable"
MANIFEST_CACHE_CONTROL = "public, max-age=60, must-revalidate"
APK_CONTENT_TYPE = "application/vnd.android.package-archive"
JSON_CONTENT_TYPE = "application/json; charset=utf-8"
USER_AGENT = "DeepRead-COS-Publisher/1.0"


def parse_env_file(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    if not path.is_file():
        return values
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        key = key.strip()
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"'):
            value = value[1:-1]
        if key:
            values[key] = value
    return values


def resolve_config(env_path: Path, prefix: str) -> dict[str, str]:
    file_env = parse_env_file(env_path)

    def get_val(name: str, default: str = "") -> str:
        val = os.environ.get(name)
        if val is not None and val.strip():
            return val.strip()
        return file_env.get(name, default).strip()

    secret_id = get_val("COS_SECRET_ID")
    secret_key = get_val("COS_SECRET_KEY")
    bucket = get_val("COS_BUCKET")
    region = get_val("COS_REGION")
    public_base = get_val("COS_PUBLIC_BASE_URL", DEFAULT_PUBLIC_BASE_URL)
    clean_prefix = prefix.strip("/")

    missing = [
        k
        for k, v in (
            ("COS_SECRET_ID", secret_id),
            ("COS_SECRET_KEY", secret_key),
            ("COS_BUCKET", bucket),
            ("COS_REGION", region),
        )
        if not v
    ]
    if missing:
        raise SystemExit(f"缺少腾讯云 COS 配置：{', '.join(missing)}")

    origin_host = f"{bucket}.cos.{region}.myqcloud.com"
    normalized_public = normalize_public_origin(public_base or f"https://{origin_host}", clean_prefix)
    return {
        "secret_id": secret_id,
        "secret_key": secret_key,
        "bucket": bucket,
        "region": region,
        "origin_host": origin_host,
        "public_origin": normalized_public,
        "prefix": clean_prefix,
    }


def normalize_public_origin(public_base_url: str, prefix: str) -> str:
    trimmed = public_base_url.strip().rstrip("/")
    if not trimmed.startswith("https://"):
        raise SystemExit(f"COS_PUBLIC_BASE_URL 必须以 https:// 开头：{trimmed}")
    if prefix and trimmed.endswith(f"/{prefix}"):
        trimmed = trimmed[: -(len(prefix) + 1)]
    return trimmed


def encode_cos(text: str) -> str:
    return urllib.parse.quote(text, safe="-_.~")


def sign_cos_request(
    secret_id: str,
    secret_key: str,
    method: str,
    pathname: str,
    headers: dict[str, str],
    query: dict[str, str] | None = None,
    now_ts: int | None = None,
) -> str:
    now = int(time.time()) if now_ts is None else now_ts
    key_time = f"{now - 60};{now + 600}"
    sign_key = hmac.new(secret_key.encode("utf-8"), key_time.encode("utf-8"), hashlib.sha1).hexdigest()

    q_items = sorted(
        (encode_cos(k).lower(), encode_cos(str(v)))
        for k, v in (query or {}).items()
    )
    url_param_list = ";".join(k for k, _ in q_items)
    http_parameters = "&".join(f"{k}={v}" for k, v in q_items)

    h_items = sorted(
        (encode_cos(k.lower()), encode_cos(str(v).strip()))
        for k, v in headers.items()
    )
    header_list = ";".join(k for k, _ in h_items)
    http_headers = "&".join(f"{k}={v}" for k, v in h_items)

    http_string = f"{method.lower()}\n{pathname}\n{http_parameters}\n{http_headers}\n"
    http_sha1 = hashlib.sha1(http_string.encode("utf-8")).hexdigest()
    string_to_sign = f"sha1\n{key_time}\n{http_sha1}\n"
    signature = hmac.new(sign_key.encode("utf-8"), string_to_sign.encode("utf-8"), hashlib.sha1).hexdigest()

    return "&".join(
        [
            "q-sign-algorithm=sha1",
            f"q-ak={secret_id}",
            f"q-sign-time={key_time}",
            f"q-key-time={key_time}",
            f"q-header-list={header_list}",
            f"q-url-param-list={url_param_list}",
            f"q-signature={signature}",
        ]
    )


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def build_cdn_manifest(
    manifest: dict,
    public_apk_url: str,
    override_notes: list[str] | None = None,
) -> dict:
    updated = dict(manifest)
    updated["apkUrl"] = public_apk_url
    if override_notes:
        cleaned = [n.strip() for n in override_notes if n.strip()]
        if cleaned:
            updated["releaseNotes"] = cleaned
    return updated


def http_get_bytes(url: str, headers: dict[str, str] | None = None, timeout: int = 60) -> tuple[int, bytes]:
    req_headers = {"User-Agent": USER_AGENT}
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(url, headers=req_headers, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as err:
        return err.code, err.read()


def cos_put_object(
    cfg: dict[str, str],
    object_key: str,
    payload: bytes,
    content_type: str,
    cache_control: str,
    content_disposition: str | None = None,
) -> None:
    pathname = "/" + object_key.lstrip("/")
    host = cfg["origin_host"]
    origin_url = f"https://{host}{pathname}"

    def attempt(with_acl: bool) -> tuple[int, bytes]:
        sign_headers = {
            "host": host,
            "content-length": str(len(payload)),
            "content-type": content_type,
            "cache-control": cache_control,
        }
        if content_disposition:
            sign_headers["content-disposition"] = content_disposition
        if with_acl:
            sign_headers["x-cos-acl"] = "public-read"
        auth = sign_cos_request(
            secret_id=cfg["secret_id"],
            secret_key=cfg["secret_key"],
            method="PUT",
            pathname=pathname,
            headers=sign_headers,
        )
        req_headers = {
            "Host": host,
            "Authorization": auth,
            "Content-Type": content_type,
            "Cache-Control": cache_control,
            "Content-Length": str(len(payload)),
            "User-Agent": USER_AGENT,
        }
        if content_disposition:
            req_headers["Content-Disposition"] = content_disposition
        if with_acl:
            req_headers["x-cos-acl"] = "public-read"
        req = urllib.request.Request(origin_url, data=payload, headers=req_headers, method="PUT")
        try:
            with urllib.request.urlopen(req, timeout=180) as resp:
                return resp.status, resp.read()
        except urllib.error.HTTPError as err:
            return err.code, err.read()

    status, body = attempt(with_acl=True)
    if status == 403:
        status, body = attempt(with_acl=False)
    if status < 200 or status >= 300:
        detail = body.decode("utf-8", errors="replace")[:300]
        raise SystemExit(f"COS PUT 失败 ({object_key}, HTTP {status}): {detail}")


def fetch_github_release_assets(repo: str, tag: str, temp_dir: Path) -> tuple[Path, Path]:
    api_url = (
        f"https://api.github.com/repos/{repo}/releases/latest"
        if tag == "latest"
        else f"https://api.github.com/repos/{repo}/releases/tags/{urllib.parse.quote(tag)}"
    )
    headers = {
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token.strip()}"
    status, body = http_get_bytes(api_url, headers=headers, timeout=30)
    if status != 200:
        raise SystemExit(f"查询 GitHub Release 失败 ({tag}, HTTP {status})")
    release = json.loads(body.decode("utf-8"))
    if release.get("draft") or release.get("prerelease"):
        raise SystemExit(f"拒绝同步草稿或预发布版本：{release.get('tag_name')}")
    assets = [a for a in release.get("assets", []) if a.get("state") == "uploaded"]
    manifest_asset = next((a for a in assets if a.get("name") == "update.json"), None)
    if not manifest_asset:
        raise SystemExit("目标 GitHub Release 缺少 update.json")
    status, manifest_bytes = http_get_bytes(manifest_asset["browser_download_url"], timeout=30)
    if status != 200:
        raise SystemExit(f"下载 update.json 失败 (HTTP {status})")
    manifest = json.loads(manifest_bytes.decode("utf-8"))
    apk_name = manifest["apkAssetName"]
    apk_asset = next((a for a in assets if a.get("name") == apk_name), None)
    if not apk_asset:
        raise SystemExit(f"目标 GitHub Release 缺少 {apk_name}")
    status, apk_bytes = http_get_bytes(apk_asset["browser_download_url"], timeout=180)
    if status != 200:
        raise SystemExit(f"下载 {apk_name} 失败 (HTTP {status})")

    manifest_path = temp_dir / "update.json"
    apk_path = temp_dir / apk_name
    manifest_path.write_bytes(manifest_bytes)
    apk_path.write_bytes(apk_bytes)
    return apk_path, manifest_path


def publish(
    cfg: dict[str, str],
    apk_path: Path,
    manifest_path: Path,
    force_overwrite: bool = False,
    dry_run: bool = False,
    override_notes: list[str] | None = None,
) -> dict:
    if not apk_path.is_file():
        raise SystemExit(f"找不到 APK：{apk_path}")
    if not manifest_path.is_file():
        raise SystemExit(f"找不到清单：{manifest_path}")

    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    apk_bytes = apk_path.read_bytes()
    actual_sha = sha256_bytes(apk_bytes)
    expected_sha = str(manifest["sha256"]).strip().lower()
    expected_bytes = int(manifest["bytes"])
    apk_name = str(manifest["apkAssetName"]).strip()

    if len(apk_bytes) != expected_bytes:
        raise SystemExit(f"APK 体积与清单不一致：local={len(apk_bytes)}, manifest={expected_bytes}")
    if actual_sha != expected_sha:
        raise SystemExit(f"APK SHA-256 与清单不一致：local={actual_sha}, manifest={expected_sha}")

    prefix = cfg["prefix"]
    apk_key = f"{prefix}/releases/{apk_name}" if prefix else f"releases/{apk_name}"
    manifest_key = f"{prefix}/update.json" if prefix else "update.json"
    origin_apk_url = f"https://{cfg['origin_host']}/{apk_key}"
    public_apk_url = f"{cfg['public_origin']}/{apk_key}"
    public_manifest_url = f"{cfg['public_origin']}/{manifest_key}"

    cdn_manifest = build_cdn_manifest(manifest, public_apk_url, override_notes=override_notes)
    cdn_manifest_bytes = (json.dumps(cdn_manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")

    if dry_run:
        return {
            "status": "DRY_RUN",
            "versionCode": manifest["versionCode"],
            "versionName": manifest["versionName"],
            "apkKey": apk_key,
            "manifestKey": manifest_key,
            "apkUrl": public_apk_url,
            "manifestUrl": public_manifest_url,
            "bytes": len(apk_bytes),
            "sha256": actual_sha,
        }

    reused_apk = False
    probe_status, probe_body = http_get_bytes(origin_apk_url, timeout=60)
    if probe_status == 200:
        remote_sha = sha256_bytes(probe_body)
        if len(probe_body) == len(apk_bytes) and remote_sha == actual_sha:
            reused_apk = True
        elif not force_overwrite:
            raise SystemExit(
                f"远端已存在同名 APK 但哈希不一致（{origin_apk_url}），为避免污染 immutable 缓存拒绝覆盖；请递增版本号或传入 --force-overwrite"
            )

    if not reused_apk:
        cos_put_object(
            cfg=cfg,
            object_key=apk_key,
            payload=apk_bytes,
            content_type=APK_CONTENT_TYPE,
            cache_control=APK_CACHE_CONTROL,
            content_disposition=f'attachment; filename="{apk_name}"',
        )
        verify_status, verify_body = 0, b""
        for attempt_idx in range(4):
            verify_status, verify_body = http_get_bytes(public_apk_url, timeout=180)
            if verify_status != 404 or attempt_idx == 3:
                break
            time.sleep(4)
        if verify_status != 200:
            raise SystemExit(f"APK 公网回源校验失败 ({public_apk_url}, HTTP {verify_status})")
        if len(verify_body) != len(apk_bytes) or sha256_bytes(verify_body) != actual_sha:
            raise SystemExit("APK 公网回源内容与本地 SHA-256 不一致，已中止发布 update.json")

    cos_put_object(
        cfg=cfg,
        object_key=manifest_key,
        payload=cdn_manifest_bytes,
        content_type=JSON_CONTENT_TYPE,
        cache_control=MANIFEST_CACHE_CONTROL,
    )

    m_status, m_body = http_get_bytes(f"{public_manifest_url}?t={int(time.time())}", timeout=30)
    if m_status != 200:
        raise SystemExit(f"update.json 公网回源校验失败 ({public_manifest_url}, HTTP {m_status})")
    remote_manifest = json.loads(m_body.decode("utf-8"))
    if (
        remote_manifest.get("versionCode") != manifest["versionCode"]
        or remote_manifest.get("sha256") != actual_sha
        or remote_manifest.get("releaseNotes") != cdn_manifest["releaseNotes"]
    ):
        raise SystemExit("公网回查 update.json 与本次发布版本不一致")

    return {
        "status": "PUBLISHED",
        "versionCode": manifest["versionCode"],
        "versionName": manifest["versionName"],
        "reusedApk": reused_apk,
        "apkUrl": public_apk_url,
        "manifestUrl": public_manifest_url,
        "bytes": len(apk_bytes),
        "sha256": actual_sha,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, help="本地已签名 Release APK 路径")
    parser.add_argument("--manifest", type=Path, help="本地 update.json 路径")
    parser.add_argument("--from-github-release", help="从已发布的 GitHub Release 同步（如 v0.2.10 或 latest）")
    parser.add_argument("--github-repo", default=DEFAULT_GITHUB_REPO)
    parser.add_argument("--prefix", default=DEFAULT_PREFIX)
    parser.add_argument("--env-file", type=Path, default=Path(__file__).resolve().parents[2] / "cos.local.env")
    parser.add_argument("--note", action="append", default=[], help="覆盖 CDN update.json 中的更新说明（可多次指定）")
    parser.add_argument("--force-overwrite", action="store_true")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)

    cfg = resolve_config(args.env_file, args.prefix)
    override_notes = args.note or None
    if args.from_github_release:
        with tempfile.TemporaryDirectory(prefix="deepread-cdn-") as tmp:
            apk_path, manifest_path = fetch_github_release_assets(
                args.github_repo, args.from_github_release, Path(tmp)
            )
            result = publish(
                cfg,
                apk_path,
                manifest_path,
                args.force_overwrite,
                args.dry_run,
                override_notes=override_notes,
            )
    else:
        if not args.apk or not args.manifest:
            raise SystemExit("请指定 --apk 与 --manifest，或使用 --from-github-release <tag>")
        result = publish(
            cfg,
            args.apk,
            args.manifest,
            args.force_overwrite,
            args.dry_run,
            override_notes=override_notes,
        )

    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
