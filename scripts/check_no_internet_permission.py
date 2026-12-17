#!/usr/bin/env python3
import sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
android = "{http://schemas.android.com/apk/res/android}"
for node in root.findall("uses-permission"):
 name = node.attrib.get(android + "name", "")
 if name in {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"}:
  raise SystemExit("FAIL: network permission present in merged manifest: " + name)
print("PASS: merged manifest has no INTERNET or ACCESS_NETWORK_STATE permission")