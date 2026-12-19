#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "Usage: $0 <standalone-arm64.apk> <main-model.litertlm|main-model.gguf> <whisper-tiny-multilingual-int8.zip>" >&2
  exit 2
fi

APK="$1"
MAIN_MODEL="$2"
WHISPER_ZIP="$3"

for file in "$APK" "$MAIN_MODEL" "$WHISPER_ZIP"; do
  [[ -s "$file" ]] || { echo "Missing or empty delivery file: $file" >&2; exit 1; }
done

[[ "$MAIN_MODEL" == *.litertlm || "$MAIN_MODEL" == *.gguf ]] || {
  echo "Main model must be a .litertlm or .gguf file." >&2
  exit 1
}

main_bytes="$(stat -c '%s' "$MAIN_MODEL")"
(( main_bytes >= 1048576 && main_bytes <= 2147483648 )) || {
  echo "Main model must be between 1 MiB and 2 GiB." >&2
  exit 1
}

command -v python3 >/dev/null
python3 - "$WHISPER_ZIP" <<'PY'
import sys
import zipfile

archive_path = sys.argv[1]
required = {
    "tiny-encoder.int8.onnx": (1 * 1024 * 1024, 20 * 1024 * 1024),
    "tiny-decoder.int8.onnx": (50 * 1024 * 1024, 95 * 1024 * 1024),
    "tiny-tokens.txt": (100 * 1024, 2 * 1024 * 1024),
}
max_total = 125 * 1024 * 1024

try:
    with zipfile.ZipFile(archive_path) as archive:
        entries = [item for item in archive.infolist() if not item.is_dir()]
        if len(entries) > 32:
            raise ValueError("Whisper archive contains more than 32 files.")
        total = sum(item.file_size for item in entries)
        if total > max_total:
            raise ValueError("Whisper archive expands beyond 125 MiB.")

        found = {}
        for item in entries:
            name = item.filename.replace("\\", "/")
            if name.startswith("/") or ".." in name.split("/") or ":" in name:
                raise ValueError("Whisper archive contains an unsafe path.")
            basename = name.rsplit("/", 1)[-1]
            if basename in required:
                if basename in found:
                    raise ValueError(f"Duplicate Whisper model file: {basename}")
                found[basename] = item.file_size

        if set(found) != set(required):
            missing = sorted(set(required) - set(found))
            raise ValueError("Whisper archive is missing: " + ", ".join(missing))
        for name, (minimum, maximum) in required.items():
            if not minimum <= found[name] <= maximum:
                raise ValueError(f"Whisper model file has an invalid size: {name}")
except (OSError, zipfile.BadZipFile, ValueError) as error:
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
