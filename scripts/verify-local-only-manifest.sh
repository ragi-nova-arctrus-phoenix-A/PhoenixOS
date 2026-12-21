#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 || ! -s "$1" ]]; then
  echo "Usage: $0 <AndroidManifest.xml>" >&2
  exit 2
fi

python3 - "$1" <<'PY'
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"
path = sys.argv[1]
root = ET.parse(path).getroot()
network_permissions = [
    element for element in root
    if element.tag in {"uses-permission", "uses-permission-sdk-23"}
    and element.attrib.get(ANDROID + "name") == "android.permission.INTERNET"
    and element.attrib.get(TOOLS + "node") != "remove"
]
if network_permissions:
    raise SystemExit(f"Forbidden INTERNET permission request found in {path}")

application = root.find("application")
if application is None:
    raise SystemExit(f"Manifest has no application element: {path}")

if application.attrib.get(ANDROID + "usesCleartextTraffic", "true").lower() == "true":
    raise SystemExit(f"Cleartext traffic is not explicitly disabled in {path}")

if application.attrib.get(ANDROID + "allowBackup", "true").lower() != "false":
    raise SystemExit(f"Android backup is not explicitly disabled in {path}")

print(f"Local-only manifest policy passed: {path}")
PY
