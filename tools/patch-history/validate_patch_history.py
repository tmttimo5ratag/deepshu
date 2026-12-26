#!/usr/bin/env python3
"""Validator ringan untuk kontrak SHU Patch History & Release Notes v1.0 (DeepSHU APK)."""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

VALID_STATUSES = {"WIP", "QA", "PARTIAL", "BLOCKED", "FAIL", "STABLE"}
VALID_STAGES = {"committed", "pushed", "tested", "released"}
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
GRADLE_VERSION_RE = re.compile(r'System\.getenv\("DSH_VERSION_NAME"\)\?\.takeIf\s*\{\s*it\.isNotBlank\(\)\s*\}\s*\?:\s*"([^"]+)"')
SECRET_PATTERNS = (
    re.compile(r"ghp_[A-Za-z0-9]{20,}"),
    re.compile(r"github_pat_[A-Za-z0-9_]{20,}"),
    re.compile(r"sk-[A-Za-z0-9]{20,}"),
    re.compile(r"AIza[0-9A-Za-z\-_]{30,}"),
    re.compile(r"(?i)bearer\s+[A-Za-z0-9\-_.]{20,}"),
    re.compile(r"(?i)(TODO_SHA256|SELF_HASH|REPLACE_WITH_HASH)"),
)


def compute_version_code(version_name: str) -> int:
    parts = [int(p) for p in version_name.split("-")[0].split(".") if p.isdigit()]
    major = parts[0] if len(parts) > 0 else 0
    minor = parts[1] if len(parts) > 1 else 0
    patch = parts[2] if len(parts) > 2 else 0
    return max(1, major * 10_000 + minor * 100 + patch)


def validate_catalog(raw_text: str, expected_version: str | None = None, changelog_text: str | None = None) -> list[str]:
    errors: list[str] = []

    for pat in SECRET_PATTERNS:
        if pat.search(raw_text):
            errors.append(f"Pola terlarang/rahasia terdeteksi pada patch_history.json: {pat.pattern}")

    try:
        data = json.loads(raw_text)
    except json.JSONDecodeError as exc:
        return [f"JSON tidak valid: {exc}"]

    if not isinstance(data, dict):
        return ["Root patch_history.json harus berupa object JSON."]
    if data.get("schemaVersion") != 1:
        errors.append(f"schemaVersion harus 1, aktual: {data.get('schemaVersion')!r}")
    if data.get("component") != "deepshu-apk":
        errors.append(f"component harus 'deepshu-apk', aktual: {data.get('component')!r}")

    entries = data.get("entries")
    if not isinstance(entries, list) or not entries:
        errors.append("entries harus berupa array JSON yang tidak kosong.")
        return errors

    seen_ids: set[str] = set()
    matched_expected = False
    for idx, entry in enumerate(entries):
        prefix = f"entries[{idx}]"
        if not isinstance(entry, dict):
            errors.append(f"{prefix} harus berupa object.")
            continue
        entry_id = entry.get("id", "")
        if not isinstance(entry_id, str) or not entry_id.strip():
            errors.append(f"{prefix}.id wajib non-kosong.")
        elif entry_id in seen_ids:
            errors.append(f"{prefix}.id duplikat: {entry_id}")
        else:
            seen_ids.add(entry_id)

        version = entry.get("version")
        if not isinstance(version, str) or not version.strip():
            errors.append(f"{prefix}.version wajib non-kosong.")
        version_code = entry.get("versionCode")
        if version_code is not None and (not isinstance(version_code, int) or isinstance(version_code, bool) or version_code <= 0):
            errors.append(f"{prefix}.versionCode harus bilangan bulat positif.")
        if expected_version and version == expected_version:
            expected_code = compute_version_code(expected_version)
            if version_code == expected_code:
                matched_expected = True

        date_val = entry.get("date", "")
        if not isinstance(date_val, str) or not DATE_RE.match(date_val):
            errors.append(f"{prefix}.date harus berformat YYYY-MM-DD, aktual: {date_val!r}")

        status = entry.get("status")
        if status not in VALID_STATUSES:
            errors.append(f"{prefix}.status tidak valid: {status!r} (pilihan: {sorted(VALID_STATUSES)})")

        stage = entry.get("stage")
        if stage not in VALID_STAGES:
            errors.append(f"{prefix}.stage tidak valid: {stage!r} (pilihan: {sorted(VALID_STAGES)})")

        if status == "STABLE" and stage != "released":
            errors.append(f"{prefix}: status STABLE tidak boleh dipakai sebelum stage='released'.")

        if not isinstance(entry.get("summary"), str) or not entry["summary"].strip():
            errors.append(f"{prefix}.summary wajib non-kosong.")

        tests = entry.get("tests")
        if not isinstance(tests, dict):
            errors.append(f"{prefix}.tests harus berupa object.")
        else:
            for k in ("passed", "failed", "notRun", "blocked"):
                if not isinstance(tests.get(k, []), list):
                    errors.append(f"{prefix}.tests.{k} harus berupa array.")

        artifacts = entry.get("artifacts", [])
        if not isinstance(artifacts, list):
            errors.append(f"{prefix}.artifacts harus berupa array.")
        else:
            for a_idx, artifact in enumerate(artifacts):
                if not isinstance(artifact, dict) or not artifact.get("name"):
                    errors.append(f"{prefix}.artifacts[{a_idx}] wajib memiliki name.")
                    continue
                digest = artifact.get("sha256", "")
                if digest and (not isinstance(digest, str) or not SHA256_RE.match(digest)):
                    errors.append(f"{prefix}.artifacts[{a_idx}].sha256 harus 64 hex lowercase.")

    if expected_version and not matched_expected:
        errors.append(
            f"Tidak ada entri yang cocok dengan versi default app/build.gradle.kts "
            f"({expected_version} / versionCode {compute_version_code(expected_version)})."
        )

    if changelog_text is not None:
        if "feat/patch-history-release-notes" not in changelog_text and expected_version not in changelog_text:
            errors.append("CHANGELOG.md belum memuat referensi versi atau kandidat patch history saat ini.")

    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Validasi kontrak patch_history.json DeepSHU APK.")
    parser.add_argument("--repo-root", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--asset", type=Path, default=None)
    parser.add_argument("--check-gradle", action="store_true")
    parser.add_argument("--check-changelog", action="store_true")
    args = parser.parse_args()

    asset_path = args.asset or (args.repo_root / "app/src/main/assets/patch_history.json")
    if not asset_path.is_file():
        print(f"ERROR: file tidak ditemukan: {asset_path}", file=sys.stderr)
        return 1

    expected_version: str | None = None
    if args.check_gradle:
        gradle_path = args.repo_root / "app/build.gradle.kts"
        gradle_text = gradle_path.read_text(encoding="utf-8")
        match = GRADLE_VERSION_RE.search(gradle_text)
        if not match:
            print("ERROR: gagal membaca versi default DSH_VERSION_NAME dari app/build.gradle.kts", file=sys.stderr)
            return 1
        expected_version = match.group(1)

    changelog_text: str | None = None
    if args.check_changelog:
        changelog_path = args.repo_root / "CHANGELOG.md"
        changelog_text = changelog_path.read_text(encoding="utf-8")

    errors = validate_catalog(
        asset_path.read_text(encoding="utf-8"),
        expected_version=expected_version,
        changelog_text=changelog_text,
    )
    if errors:
        print("VALIDATION FAILED:", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1
    print(f"OK: {asset_path} lolos validasi kontrak SHU Patch History v1.0.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
