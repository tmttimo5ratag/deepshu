#!/usr/bin/env python3
"""Regression tests for the VectorDrawable validator used by the Phase 03 verifier.

The validator must reject a VectorDrawable with no paths, one with an empty android:pathData,
and malformed XML, and accept a valid one. Element tags are unnamespaced; only attributes carry
the android namespace, so the path lookup is `.//path`.
"""
from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from verify_integration_v1_1 import validate_vector_drawable  # noqa: E402

NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def vector(body: str) -> str:
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        f'<vector {NS} android:width="24dp" android:height="24dp" '
        'android:viewportWidth="24" android:viewportHeight="24">\n'
        f"{body}\n</vector>\n"
    )


class VectorDrawableValidatorTest(unittest.TestCase):
    def test_valid_vector_passes(self):
        ok, info = validate_vector_drawable(vector(
            '  <path android:fillColor="#FFFFFF" android:pathData="M0,0 L24,0 L24,24 Z" />'
        ))
        self.assertTrue(ok, info)
        self.assertEqual(info["path_count"], 1)
        self.assertEqual(info["fills"], ["#FFFFFF"])

    def test_vector_without_path_fails(self):
        ok, info = validate_vector_drawable(vector(""))
        self.assertFalse(ok)
        self.assertIn("no <path> elements", " ".join(info["errors"]))

    def test_empty_path_data_fails(self):
        ok, info = validate_vector_drawable(vector(
            '  <path android:fillColor="#FFFFFF" android:pathData="" />'
        ))
        self.assertFalse(ok)
        self.assertIn("empty android:pathData", " ".join(info["errors"]))

    def test_whitespace_path_data_fails(self):
        ok, info = validate_vector_drawable(vector(
            '  <path android:fillColor="#FFFFFF" android:pathData="   " />'
        ))
        self.assertFalse(ok)
        self.assertIn("empty android:pathData", " ".join(info["errors"]))

    def test_malformed_xml_fails(self):
        ok, info = validate_vector_drawable("<vector><path></vector>")
        self.assertFalse(ok)
        self.assertIn("malformed XML", " ".join(info["errors"]))

    def test_wrong_root_tag_fails(self):
        ok, info = validate_vector_drawable(
            '<shape xmlns:android="http://schemas.android.com/apk/res/android" />'
        )
        self.assertFalse(ok)
        self.assertEqual(info["root_tag"], "shape")

    def test_unnamespaced_path_lookup_finds_paths(self):
        # Regression: `.//{android}path` returns 0; `.//path` must find the element.
        ok, info = validate_vector_drawable(vector(
            '  <path android:fillColor="#FFFFFF" android:pathData="M0,0 L1,1 Z" />'
        ))
        self.assertTrue(ok, info)
        self.assertGreater(info["path_count"], 0)

    def test_oversize_path_data_fails(self):
        huge_path = "M0,0 " + ("L1,1 " * 6500) + "Z"
        self.assertGreaterEqual(len(huge_path), 32000)
        ok, info = validate_vector_drawable(vector(
            f'  <path android:fillColor="#FFFFFF" android:pathData="{huge_path}" />'
        ))
        self.assertFalse(ok)
        self.assertIn("STRING_TOO_LARGE", " ".join(info["errors"]))


if __name__ == "__main__":
    unittest.main()
