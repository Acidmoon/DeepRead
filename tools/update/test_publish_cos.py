import json
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import sys
sys.path.insert(0, str(Path(__file__).resolve().parent))
import publish_cos


class PublishCosTest(unittest.TestCase):
    def test_normalize_public_origin_deduplicates_prefix(self) -> None:
        self.assertEqual(
            "https://fitness.acidmoon.online",
            publish_cos.normalize_public_origin("https://fitness.acidmoon.online/", "deepread"),
        )
        self.assertEqual(
            "https://fitness.acidmoon.online",
            publish_cos.normalize_public_origin("https://fitness.acidmoon.online/deepread/", "deepread"),
        )
        with self.assertRaises(SystemExit):
            publish_cos.normalize_public_origin("http://fitness.acidmoon.online", "deepread")

    def test_sign_cos_request_format_is_deterministic(self) -> None:
        auth = publish_cos.sign_cos_request(
            secret_id="AKIDTEST",
            secret_key="SECRETKEY",
            method="PUT",
            pathname="/deepread/update.json",
            headers={"Host": "bucket.cos.ap-nanjing.myqcloud.com", "Content-Type": "application/json"},
            now_ts=1700000000,
        )
        self.assertIn("q-sign-algorithm=sha1", auth)
        self.assertIn("q-ak=AKIDTEST", auth)
        self.assertIn("q-sign-time=1699999940;1700000600", auth)
        self.assertIn("q-header-list=content-type;host", auth)
        self.assertIn("q-signature=", auth)

    def test_publish_uploads_apk_first_then_manifest_and_verifies(self) -> None:
        apk_data = b"signed-apk-content"
        sha = publish_cos.sha256_bytes(apk_data)
        manifest = {
            "schemaVersion": "1.0",
            "versionCode": 15,
            "versionName": "0.2.10",
            "minSupportedVersionCode": 8,
            "apkAssetName": "DeepRead-0.2.10.apk",
            "sha256": sha,
            "bytes": len(apk_data),
            "releaseNotes": ["CDN test"],
            "publishedAt": "2026-12-13T17:50:00+08:00",
            "mandatory": False,
        }
        cfg = {
            "secret_id": "id",
            "secret_key": "key",
            "bucket": "bkt-1250000000",
            "region": "ap-nanjing",
            "origin_host": "bkt-1250000000.cos.ap-nanjing.myqcloud.com",
            "public_origin": "https://fitness.acidmoon.online",
            "prefix": "deepread",
        }
        uploaded: list[tuple[str, bytes]] = []
        requested_urls: list[str] = []

        def fake_put(cfg, object_key, payload, **_kwargs):
            uploaded.append((object_key, payload))

        def fake_get(url, **_kwargs):
            requested_urls.append(url)
            if url.startswith("https://bkt-1250000000.cos.ap-nanjing.myqcloud.com/"):
                return 404, b""
            if url.endswith("DeepRead-0.2.10.apk"):
                return 200, apk_data
            if "update.json" in url:
                return 200, uploaded[-1][1]
            return 404, b""

        with tempfile.TemporaryDirectory() as td:
            td_path = Path(td)
            apk_path = td_path / "DeepRead-0.2.10.apk"
            manifest_path = td_path / "update.json"
            apk_path.write_bytes(apk_data)
            manifest_path.write_text(json.dumps(manifest), encoding="utf-8")

            with mock.patch.object(publish_cos, "cos_put_object", side_effect=fake_put), \
                 mock.patch.object(publish_cos, "http_get_bytes", side_effect=fake_get):
                res = publish_cos.publish(
                    cfg,
                    apk_path,
                    manifest_path,
                    override_notes=["新说明一", "新说明二"],
                )

        self.assertEqual("PUBLISHED", res["status"])
        self.assertFalse(res["reusedApk"])
        self.assertTrue(requested_urls[0].startswith("https://bkt-1250000000.cos.ap-nanjing.myqcloud.com/"))
        self.assertEqual(
            ["deepread/releases/DeepRead-0.2.10.apk", "deepread/update.json"],
            [k for k, _ in uploaded],
        )
        written_manifest = json.loads(uploaded[1][1].decode("utf-8"))
        self.assertEqual(
            "https://fitness.acidmoon.online/deepread/releases/DeepRead-0.2.10.apk",
            written_manifest["apkUrl"],
        )
        self.assertEqual(["新说明一", "新说明二"], written_manifest["releaseNotes"])

    def test_publish_refuses_to_overwrite_different_apk_hash(self) -> None:
        apk_data = b"new-apk-bytes"
        sha = publish_cos.sha256_bytes(apk_data)
        manifest = {
            "schemaVersion": "1.0",
            "versionCode": 15,
            "versionName": "0.2.10",
            "minSupportedVersionCode": 8,
            "apkAssetName": "DeepRead-0.2.10.apk",
            "sha256": sha,
            "bytes": len(apk_data),
            "releaseNotes": ["CDN test"],
            "publishedAt": "2026-12-13T17:50:00+08:00",
            "mandatory": False,
        }
        cfg = {
            "secret_id": "id",
            "secret_key": "key",
            "bucket": "bkt-1250000000",
            "region": "ap-nanjing",
            "origin_host": "bkt-1250000000.cos.ap-nanjing.myqcloud.com",
            "public_origin": "https://fitness.acidmoon.online",
            "prefix": "deepread",
        }
        with tempfile.TemporaryDirectory() as td:
            td_path = Path(td)
            apk_path = td_path / "DeepRead-0.2.10.apk"
            manifest_path = td_path / "update.json"
            apk_path.write_bytes(apk_data)
            manifest_path.write_text(json.dumps(manifest), encoding="utf-8")

            with mock.patch.object(publish_cos, "http_get_bytes", return_value=(200, b"different-old-apk")):
                with self.assertRaises(SystemExit):
                    publish_cos.publish(cfg, apk_path, manifest_path)


if __name__ == "__main__":
    unittest.main()
