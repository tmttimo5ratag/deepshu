#!/usr/bin/env python3
"""Validasi strings.xml semua locale: XML well-formed, tanpa duplikat,
placeholder identik dengan sumber, apostrof ter-escape."""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path("app/src/main/res")
LOCALES = ["ar", "bn", "es", "fr", "hi", "in", "pt", "ru", "th", "ur", "zh-rCN"]

def phs(v: str) -> list:
    """Placeholder format Android. `%%` adalah persen literal, bukan placeholder."""
    return sorted(PH.findall(v.replace("%%", "")))


PH = re.compile(r"%(?:\d+\$)?[sdfx]")


def strings_of(path: Path) -> dict:
    tree = ET.parse(path)
    out = {}
    dup = []
    for el in tree.getroot().iter("string"):
        n = el.get("name")
        if n in out:
            dup.append(n)
        out[n] = "".join(el.itertext())
    return out, dup


src, src_dup = strings_of(ROOT / "values/strings.xml")
src_tr = {
    mm.group(1)
    for mm in re.finditer(r'<string name="([^"]+)"([^>]*)>', (ROOT / "values/strings.xml").read_text(encoding="utf-8"), re.S)
    if 'translatable="false"' not in mm.group(2)
}

fails = []
for loc in LOCALES:
    p = ROOT / f"values-{loc}/strings.xml"
    try:
        d, dup = strings_of(p)
    except ET.ParseError as e:
        fails.append(f"{loc}: XML TIDAK VALID: {e}")
        continue
    if dup:
        fails.append(f"{loc}: duplikat {dup}")
    missing = sorted(src_tr - set(d))
    if missing:
        fails.append(f"{loc}: masih missing {missing[:5]} ({len(missing)})")
    for k in src_tr & set(d):
        a = phs(src[k])
        b = phs(d[k])
        if a != b:
            fails.append(f"{loc}.{k}: placeholder beda src={a} loc={b}")
    # apostrof tak ter-escape di luar pasangan kutip -> aapt error
    raw = p.read_text(encoding="utf-8")
    for m in re.finditer(r">([^<]*)<", raw):
        body = m.group(1)
        if "'" in body.replace("\\'", ""):
            fails.append(f"{loc}: apostrof tak ter-escape: {body[:60]!r}")
            break

print(f"locale diperiksa: {len(LOCALES)}")
print(f"string wajib (translatable): {len(src_tr)}")
if src_dup:
    print(f"PERINGATAN duplikat di sumber: {src_dup}")
if fails:
    print("GAGAL:")
    for f in fails:
        print("  -", f)
    sys.exit(1)
print("VALIDASI XML: PASS (well-formed, 0 duplikat, placeholder identik, apostrof aman)")
