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
            "buildId": "deepshu-0.25.0-c1",
            "distributions": ["github", "play"],
            "commitSha": "",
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
        errors = v.validate_catalog(
            json.dumps(VALID_SAMPLE),
            expected_version="0.25.0",
            expected_build_id="deepshu-0.25.0-c1",
            changelog_text="0.25.0 deepshu-0.25.0-c1",
        )
        self.assertEqual(errors, [])

    def test_accepts_three_candidates_sharing_version_and_code_when_build_ids_distinct(self) -> None:
        multi = json.loads(json.dumps(VALID_SAMPLE))
        second = json.loads(json.dumps(VALID_SAMPLE["entries"][0]))
        second["id"] = "e2"
        second["buildId"] = "deepshu-0.25.0-c2"
        second["distributions"] = ["github"]
        third = json.loads(json.dumps(VALID_SAMPLE["entries"][0]))
        third["id"] = "e3"
        third["buildId"] = "deepshu-0.25.0-c3"
        multi["entries"].extend([second, third])
        errors = v.validate_catalog(
            json.dumps(multi),
            expected_version="0.25.0",
            expected_build_id="deepshu-0.25.0-c2",
            changelog_text="0.25.0 deepshu-0.25.0-c2",
        )
        self.assertEqual(errors, [])

    def test_rejects_duplicate_build_id(self) -> None:
        dup = json.loads(json.dumps(VALID_SAMPLE))
        second = json.loads(json.dumps(VALID_SAMPLE["entries"][0]))
        second["id"] = "e2"
        dup["entries"].append(second)
        errors = v.validate_catalog(json.dumps(dup))
        self.assertTrue(any("buildId duplikat" in e for e in errors))

    def test_rejects_missing_build_id_or_distributions(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        del bad["entries"][0]["buildId"]
        bad["entries"][0]["distributions"] = []
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("buildId wajib" in e for e in errors))
        self.assertTrue(any("distributions wajib" in e for e in errors))

    def test_rejects_unknown_distribution_and_bad_commit_sha(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["distributions"] = ["github", "fdroid"]
        bad["entries"][0]["commitSha"] = "abc123"
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("flavor tidak dikenal" in e for e in errors))
        self.assertTrue(any("commitSha" in e for e in errors))

    def test_rejects_bad_status(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["status"] = "PRODUCTION_READY"
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("status tidak valid" in e for e in errors))

    def test_rejects_stable_before_released_or_with_failed_tests(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["status"] = "STABLE"
        bad["entries"][0]["stage"] = "committed"
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("STABLE tidak boleh" in e for e in errors))

        bad_failed = json.loads(json.dumps(VALID_SAMPLE))
        bad_failed["entries"][0]["status"] = "STABLE"
        bad_failed["entries"][0]["stage"] = "released"
        bad_failed["entries"][0]["tests"]["failed"] = ["SomeTest#fails"]
        errors_failed = v.validate_catalog(json.dumps(bad_failed))
        self.assertTrue(any("tests.failed" in e for e in errors_failed))

    def test_rejects_bad_sha256(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["artifacts"][0]["sha256"] = "not-a-hash"
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("sha256" in e for e in errors))

    def test_rejects_secret_marker(self) -> None:
        raw = json.dumps(VALID_SAMPLE).replace("Ringkasan uji.", "ghp_" + "A" * 24)
        errors = v.validate_catalog(raw)
        self.assertTrue(any("rahasia" in e for e in errors))

    def test_rejects_version_or_build_id_mismatch_and_bad_changelog(self) -> None:
        errors = v.validate_catalog(
            json.dumps(VALID_SAMPLE),
            expected_version="0.26.0",
            expected_build_id="deepshu-0.26.0",
        )
        self.assertTrue(any("Entri aktif" in e for e in errors))

        changelog_errors = v.validate_catalog(
            json.dumps(VALID_SAMPLE),
            expected_version="0.25.0",
            expected_build_id="deepshu-0.25.0-c1",
            changelog_text="## [0.25.0] Status: STABLE | Tahap: tested",
        )
        self.assertTrue(any("Status: STABLE" in e for e in changelog_errors))
        self.assertTrue(any("buildId aktif" in e for e in changelog_errors))

    def test_rejects_invalid_application_ids(self) -> None:
        bad = json.loads(json.dumps(VALID_SAMPLE))
        bad["entries"][0]["applicationIds"] = [""]
        errors = v.validate_catalog(json.dumps(bad))
        self.assertTrue(any("applicationIds" in e for e in errors))

    def test_repo_asset_and_gradle_and_changelog_pass(self) -> None:
        repo_root = Path(__file__).resolve().parents[2]
        asset = repo_root / "app/src/main/assets/patch_history.json"
        gradle_text = (repo_root / "app/build.gradle.kts").read_text(encoding="utf-8")
        changelog_text = (repo_root / "CHANGELOG.md").read_text(encoding="utf-8")
        expected_version, expected_build_id = v.extract_gradle_defaults(gradle_text)
        self.assertIsNotNone(expected_version)
        self.assertIsNotNone(expected_build_id)
        errors = v.validate_catalog(
            asset.read_text(encoding="utf-8"),
            expected_version=expected_version,
            expected_build_id=expected_build_id,
            changelog_text=changelog_text,
        )
        self.assertEqual(errors, [])


if __name__ == "__main__":
    unittest.main()
