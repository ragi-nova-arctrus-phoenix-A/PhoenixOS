#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "Usage: $0 <standalone-arm64.apk> <thinking-enabled-litertlm-model> <whisper-tiny-multilingual-int8.zip>" >&2
  exit 2
fi

APK="$1"
MAIN_MODEL="$2"
# The previous No-Think pin is disabled until a reasoning-capable artifact passes release gates.
WHISPER_ZIP="$3"

for file in "$APK" "$MAIN_MODEL" "$WHISPER_ZIP"; do
  [[ -s "$file" ]] || { echo "Missing or empty delivery file: $file" >&2; exit 1; }
done

main_name="$(basename "$MAIN_MODEL")"
case "$main_name" in
  qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm)
    echo "Rejected: the No-Think Qwen3 artifact cannot be the PhoenixOS main assistant; reasoning is required." >&2
    exit 1
    ;;
  qwen3_0.6b_q4_block32_ekv1280.litertlm|Qwen3-0.6B.litertlm)
    echo "Rejected: this thinking-enabled candidate is not yet release-approved. Resolve prompt/template compatibility, pin exact revision/size/SHA-256, and pass reasoning plus target-device memory tests first." >&2
    exit 1
    ;;
  *)
    echo "Rejected: no reasoning-enabled model artifact is currently pinned and approved for PhoenixOS release delivery." >&2
    exit 1
    ;;
esac

command -v python3 >/dev/null
python3 - "$WHISPER_ZIP" <<'PY'
import hashlib
import sys
import zipfile

archive_path = sys.argv[1]
expected = {
    "tiny-encoder.int8.onnx": (12_937_772, "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"),
    "tiny-decoder.int8.onnx": (89_855_401, "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"),
    "tiny-tokens.txt": (816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
    "LICENSE": (1_063, "b5d65a59060e68c4ff940e1eddfa6f94b2d68fdf58ed7f4dd57721c997e35e9d"),
}
manifest_name = "SHA256SUMS"
expected_entries = set(expected) | {manifest_name}
max_total = 125 * 1024 * 1024

def digest_stream(stream):
    digest = hashlib.sha256()
    size = 0
    while True:
        chunk = stream.read(1024 * 1024)
        if not chunk:
            break
        size += len(chunk)
        digest.update(chunk)
    return size, digest.hexdigest()

try:
    with zipfile.ZipFile(archive_path) as archive:
        entries = [item for item in archive.infolist() if not item.is_dir()]
        if len(entries) != len(expected_entries):
            raise ValueError("Whisper ZIP must contain exactly three model files, LICENSE and SHA256SUMS.")
        if sum(item.file_size for item in entries) > max_total:
            raise ValueError("Whisper ZIP expands beyond 125 MiB.")
        found = {}
        for item in entries:
            if item.file_size > 0 and (item.compress_size <= 0 or item.file_size > item.compress_size * 500):
                raise ValueError(f"Unsafe compression ratio for {item.filename}")
            name = item.filename.replace("\\", "/")
            if name != name.rsplit("/", 1)[-1] or name.startswith("/") or ".." in name.split("/") or ":" in name:
                raise ValueError("Whisper ZIP must contain safe root-level filenames only.")
            if name not in expected_entries or name in found:
                raise ValueError(f"Unexpected or duplicate Whisper ZIP entry: {name}")
            found[name] = item
        if set(found) != expected_entries:
            raise ValueError("Whisper ZIP is missing one or more required entries.")

        for name, (expected_size, expected_hash) in expected.items():
            item = found[name]
            if item.file_size != expected_size:
                raise ValueError(f"Whisper file size mismatch for {name}: expected {expected_size}, got {item.file_size}.")
            with archive.open(item) as stream:
                actual_size, actual_hash = digest_stream(stream)
            if actual_size != expected_size or actual_hash != expected_hash:
                raise ValueError(f"Whisper file integrity check failed for {name}.")

        if found[manifest_name].file_size > 16_384:
            raise ValueError("Whisper SHA256SUMS manifest is too large.")
        manifest = archive.read(manifest_name).decode("ascii")
        parsed = {}
        for line in manifest.splitlines():
            if not line.strip():
                continue
            pieces = line.split()
            if len(pieces) != 2 or len(pieces[0]) != 64:
                raise ValueError("Whisper SHA256SUMS manifest is malformed.")
            digest, name = pieces
            if name in parsed:
                raise ValueError(f"Duplicate checksum entry: {name}")
            parsed[name] = digest.lower()
        if parsed != {name: digest for name, (_, digest) in expected.items()}:
            raise ValueError("Whisper SHA256SUMS manifest does not match the pinned model files and license.")
except (OSError, UnicodeError, zipfile.BadZipFile, ValueError) as error:
    print(f"Whisper model validation failed: {error}", file=sys.stderr)
    sys.exit(1)
PY

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [[ -f "$SCRIPT_DIR/verify-apk.sh" ]]; then
  bash "$SCRIPT_DIR/verify-apk.sh" "$APK"
else
  echo "Cannot find scripts/verify-apk.sh; refusing to mark the APK verified." >&2
  exit 1
fi

echo "PhoenixOS APK + model companion integrity manifest"
echo "Generated (UTC): $(date -u +'%Y-%m-%dT%H:%M:%SZ')"
sha256sum "$APK" "$MAIN_MODEL" "$WHISPER_ZIP"
