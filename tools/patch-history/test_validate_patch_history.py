#!/usr/bin/env python3
"""Tes positif dan negatif untuk validate_patch_history.py."""

import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import validate_patch_history as v


VALID_SAMPLE = {
    "schemaVersion": 1,
    "component": "deepshu-apk",
    "entries": [
        {
            "id": "e1",
            "component": "deepshu-apk",
            "version": "0.25.0",
            "versionCode": 2500,
            "date": "2026-12-26",
            "status": "QA",
            "stage": "committed",
            "summary": "Ringkasan uji.",
            "tests": {"passed": [], "failed": [], "notRun": [], "blocked": []},
            "artifacts": [
                {"name": "app.apk", "target": "debug", "sha256": "a" * 64},
            ],
        }
    ],
}


class ValidatePatchHistoryTest(unittest.TestCase):
    def test_valid_catalog_passes(self) -> None:
        errors = v.validate_catalog(json.dumps(VALID_SAMPLE), expected_version="0.25.0", changelog_text="0.25.0")
        self.assertEqual(errors, [])

    def test_rejects_bad_status(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["status"] = "PRODUCTION_READY"
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("status tidak valid" in e for e in errors))

    def test_rejects_stable_before_released(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["status"] = "STABLE"
        bad["entries"][0]["stage"] = "committed"
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("STABLE tidak boleh" in e for e in errors))

    def test_rejects_bad_sha256(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["artifacts"][0]["sha256"] = "not-a-hash"
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("sha256" in e for e in errors))

    def test_rejects_secret_marker(self) -> None:
        raw = json.dumps(VALID_SAMPLE).replace("Ringkasan uji.", "ghp_" + "A" * 24)
        errors = v.validate_catalog(raw)
        self.assertTrue(any("rahasia" in e for e in errors))

    def test_rejects_version_mismatch(self) -> None:
        errors = v.validate_catalog(json.dumps(VALID_SAMPLE), expected_version="0.26.0")
        self.assertTrue(any("Tidak ada entri yang cocok" in e for e in errors))

    def test_repo_asset_passes(self) -> None:
        repo_root = Path(__file__).resolve().parents[2]
        asset = repo_root / "app/src/main/assets/patch_history.json"
        gradle = (repo_root / "app/build.gradle.kts").read_text(encoding="utf-8")
        match = v.GRADLE_VERSION_RE.search(gradle)
        self.assertIsNotNone(match)
        errors = v.validate_catalog(asset.read_text(encoding="utf-8"), expected_version=match.group(1))
        self.assertEqual(errors, [])


if __name__ == "__main__":
    unittest.main()
