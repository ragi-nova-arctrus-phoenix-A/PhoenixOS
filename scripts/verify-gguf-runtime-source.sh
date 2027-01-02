#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KOTLIN="$ROOT/app/src/main/java/app/socialos/intelligence/GgufNativeRuntime.kt"
CPP="$ROOT/app/src/main/cpp/phoenix_llama.cpp"
CMAKE="$ROOT/app/src/main/cpp/CMakeLists.txt"
MANIFEST="$ROOT/app/src/main/AndroidManifest.xml"
LICENSE="$ROOT/app/src/main/assets/licenses/llama.cpp-MIT.txt"
VENDOR_NOTICES="$ROOT/app/src/main/assets/licenses/llama.cpp-third-party-notices.txt"

python3 - "$KOTLIN" "$CPP" "$CMAKE" "$MANIFEST" "$LICENSE" "$VENDOR_NOTICES" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

kotlin_path, cpp_path, cmake_path, manifest_path, license_path, vendor_path = map(Path, sys.argv[1:])
kotlin = kotlin_path.read_text(encoding="utf-8")
cpp = cpp_path.read_text(encoding="utf-8")
cmake = cmake_path.read_text(encoding="utf-8")
manifest = manifest_path.read_text(encoding="utf-8")

declared = set(re.findall(r"private\s+external\s+fun\s+(native[A-Za-z0-9_]+)\s*\(", kotlin))
exported = set(re.findall(r"Java_app_socialos_intelligence_GgufNativeRuntime_(native[A-Za-z0-9_]+)\s*\(", cpp))
if not declared:
    raise SystemExit("No GGUF JNI native methods were found in Kotlin.")
if declared != exported:
    missing = sorted(declared - exported)
    extra = sorted(exported - declared)
    raise SystemExit(f"GGUF JNI declarations/exports differ. Missing exports: {missing}; extra exports: {extra}")

sensitive_log_values = (
    "common_token_to_piece",
    "user_prompt",
    "system_prompt",
    "assistant_ss",
    "cached_token_chars",
    "new_token_chars",
    "formatted_prompt",
    "model_path",
)
log_calls = re.findall(r"\bLOG[ivdwe]\s*\((.*?)\);", cpp, flags=re.DOTALL)
for call in log_calls:
    for value in sensitive_log_values:
        if value in call:
            raise SystemExit(f"Native conversation-content logging risk found in LOG call: {value}")

required_flags = (
    "GGML_RPC OFF",
    "GGML_BACKEND_DL OFF",
    "GGML_CPU_KLEIDIAI ON",
    "LLAMA_OPENSSL OFF",
    "LLAMA_BUILD_SERVER OFF",
    "LLAMA_SUBPROCESS OFF",
)
for flag in required_flags:
    if flag not in cmake:
        raise SystemExit(f"Required local-only/native build setting is missing: {flag}")

# The app manifest intentionally contains tools:node="remove" directives
# for INTERNET declarations contributed by transitive Android libraries.
# A literal substring check incorrectly treated those removal directives as
# an active permission request. Parse declarations and honor the merger rule.
ANDROID = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"
manifest_root = ET.fromstring(manifest)
active_network_permissions = [
    node for node in manifest_root
    if node.tag in {"uses-permission", "uses-permission-sdk-23"}
    and node.attrib.get(ANDROID + "name") == "android.permission.INTERNET"
    and node.attrib.get(TOOLS + "node") != "remove"
]
if active_network_permissions:
    raise SystemExit("AndroidManifest.xml actively requests INTERNET permission.")
if not any(
    node.attrib.get(ANDROID + "name") == "android.permission.INTERNET"
    and node.attrib.get(TOOLS + "node") == "remove"
    for node in manifest_root
    if node.tag in {"uses-permission", "uses-permission-sdk-23"}
):
    raise SystemExit("AndroidManifest.xml is missing INTERNET permission-removal directives.")
if not license_path.is_file() or not vendor_path.is_file():
    raise SystemExit("Required llama.cpp license notices are missing from app assets.")

print(f"Verified {len(declared)} GGUF JNI methods, prompt-log suppression, local-only build flags, manifest permissions and license assets.")
PY
