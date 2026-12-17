#!/usr/bin/env python3
"""Fail CI if any Android merged manifest declares INTERNET permission."""
import pathlib
import sys
import xml.etree.ElementTree as ET

root = pathlib.Path(sys.argv[1])
candidates = [
    path for path in root.rglob("AndroidManifest.xml")
    if any(part in {"merged_manifest", "merged_manifests"} for part in path.parts)
]
if not candidates:
    raise SystemExit(f"FAIL: no merged AndroidManifest.xml found under {root}")

android = "{http://schemas.android.com/apk/res/android}"
violations = []
for path in candidates:
    try:
        manifest = ET.parse(path).getroot()
    except ET.ParseError as error:
        raise SystemExit(f"FAIL: cannot parse merged manifest {path}: {error}")
    for node in manifest.iter():
        if node.tag in {"uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"}:
            name = node.attrib.get(android + "name", "")
            if name == "android.permission.INTERNET":
                violations.append(f"{path}: {name}")
if violations:
    raise SystemExit("FAIL: INTERNET permission found:\n" + "\n".join(violations))
print(f"PASS: checked {len(candidates)} merged manifest(s); no INTERNET permission")
