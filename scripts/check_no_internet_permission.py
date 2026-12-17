#!/usr/bin/env python3
"""Fail CI if any Android merged manifest declares network permissions."""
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
    manifest = ET.parse(path).getroot()
    for node in manifest.iter():
        if node.tag in {"uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"}:
            permission = node.attrib.get(android + "name")
            if permission in {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"}:
                violations.append(f"{path}: {permission}")
if violations:
    raise SystemExit("FAIL: network permission found:\n" + "\n".join(violations))
print(f"PASS: checked {len(candidates)} merged manifest(s); no INTERNET or ACCESS_NETWORK_STATE permissions")
