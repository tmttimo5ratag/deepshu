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
VALID_DISTRIBUTIONS = {"github", "play"}
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
COMMIT_SHA_RE = re.compile(r"^[0-9a-f]{40}$")
GRADLE_DEFAULT_VERSION_RE = re.compile(r'val\s+dshDefaultVersionName\s*=\s*"([^"]+)"')
GRADLE_FALLBACK_VERSION_RE = re.compile(r'System\.getenv\("DSH_VERSION_NAME"\)\?\.takeIf\s*\{\s*it\.isNotBlank\(\)\s*\}\s*\?:\s*"([^"]+)"')
GRADLE_BUILD_ID_RE = re.compile(r'val\s+dshDefaultBuildCandidateId\s*=\s*"([^"]+)"')
PREMATURE_CHANGELOG_STABLE_RE = re.compile(r"Status:\s*STABLE\s*\|\s*Tahap:\s*(committed|pushed|tested)")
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


def extract_gradle_defaults(gradle_text: str) -> tuple[str | None, str | None]:
    ver_match = GRADLE_DEFAULT_VERSION_RE.search(gradle_text) or GRADLE_FALLBACK_VERSION_RE.search(gradle_text)
    build_match = GRADLE_BUILD_ID_RE.search(gradle_text)
    return (
        ver_match.group(1) if ver_match else None,
        build_match.group(1) if build_match else None,
    )


def validate_catalog(
    raw_text: str,
    expected_version: str | None = None,
    expected_build_id: str | None = None,
    changelog_text: str | None = None,
) -> list[str]:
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
    seen_build_ids: set[str] = set()
    matched_entries: list[dict] = []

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
        if not isinstance(version_code, int) or isinstance(version_code, bool) or version_code <= 0:
            errors.append(f"{prefix}.versionCode wajib bilangan bulat positif untuk deepshu-apk.")

        build_id = entry.get("buildId", "")
        if not isinstance(build_id, str) or not build_id.strip():
            errors.append(f"{prefix}.buildId wajib non-kosong untuk membedakan kandidat.")
        elif build_id.strip() in seen_build_ids:
            errors.append(f"{prefix}.buildId duplikat: {build_id}")
        else:
            seen_build_ids.add(build_id.strip())

        distributions = entry.get("distributions")
        if not isinstance(distributions, list) or not distributions:
            errors.append(f"{prefix}.distributions wajib array non-kosong (github/play).")
        else:
            normalized_dists = [d.strip().lower() for d in distributions if isinstance(d, str) and d.strip()]
            if len(normalized_dists) != len(distributions) or len(set(normalized_dists)) != len(normalized_dists):
                errors.append(f"{prefix}.distributions tidak boleh berisi duplikat atau nilai kosong.")
            invalid_dists = set(normalized_dists) - VALID_DISTRIBUTIONS
            if invalid_dists:
                errors.append(f"{prefix}.distributions memuat flavor tidak dikenal: {sorted(invalid_dists)}")

        app_ids = entry.get("applicationIds")
        if app_ids is not None:
            if not isinstance(app_ids, list) or not all(isinstance(a, str) and a.strip() for a in app_ids):
                errors.append(f"{prefix}.applicationIds jika ada wajib berupa array string package ID non-kosong.")

        commit_sha = entry.get("commitSha", "")
        if commit_sha:
            if not isinstance(commit_sha, str) or not COMMIT_SHA_RE.match(commit_sha):
                errors.append(f"{prefix}.commitSha harus 40 hex lowercase atau kosong.")

        if expected_version and expected_build_id:
            expected_code = compute_version_code(expected_version)
            if version == expected_version and version_code == expected_code and isinstance(build_id, str) and build_id.strip() == expected_build_id:
                matched_entries.append(entry)
        elif expected_version:
            expected_code = compute_version_code(expected_version)
            if version == expected_version and version_code == expected_code:
                matched_entries.append(entry)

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
            if status == "STABLE" and tests.get("failed"):
                errors.append(f"{prefix}: status STABLE dilarang jika tests.failed tidak kosong.")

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

    if expected_version and expected_build_id:
        if len(matched_entries) != 1:
            errors.append(
                f"Entri aktif yang cocok dengan app/build.gradle.kts "
                f"({expected_version} / {compute_version_code(expected_version)} / {expected_build_id}) "
                f"harus tepat 1, aktual: {len(matched_entries)}."
            )
    elif expected_version and not matched_entries:
        errors.append(
            f"Tidak ada entri yang cocok dengan versi default app/build.gradle.kts "
            f"({expected_version} / versionCode {compute_version_code(expected_version)})."
        )

    if changelog_text is not None:
        for pat in SECRET_PATTERNS:
            if pat.search(changelog_text):
                errors.append(f"Pola terlarang/rahasia terdeteksi pada CHANGELOG.md: {pat.pattern}")
        if PREMATURE_CHANGELOG_STABLE_RE.search(changelog_text):
            errors.append("CHANGELOG.md memakai Status: STABLE sebelum Tahap: released.")
        if expected_version and expected_version not in changelog_text:
            errors.append(f"CHANGELOG.md belum memuat versi aktif {expected_version}.")
        if expected_build_id and expected_build_id not in changelog_text:
            errors.append(f"CHANGELOG.md belum memuat buildId aktif {expected_build_id}.")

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
    expected_build_id: str | None = None
    if args.check_gradle:
        gradle_path = args.repo_root / "app/build.gradle.kts"
        gradle_text = gradle_path.read_text(encoding="utf-8")
        expected_version, expected_build_id = extract_gradle_defaults(gradle_text)
        if not expected_version:
            print("ERROR: gagal membaca versi default DSH_VERSION_NAME dari app/build.gradle.kts", file=sys.stderr)
            return 1
        if not expected_build_id:
            print("ERROR: gagal membaca dshDefaultBuildCandidateId dari app/build.gradle.kts", file=sys.stderr)
            return 1

    changelog_text: str | None = None
    if args.check_changelog:
        changelog_path = args.repo_root / "CHANGELOG.md"
        changelog_text = changelog_path.read_text(encoding="utf-8")

    errors = validate_catalog(
        asset_path.read_text(encoding="utf-8"),
        expected_version=expected_version,
        expected_build_id=expected_build_id,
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
