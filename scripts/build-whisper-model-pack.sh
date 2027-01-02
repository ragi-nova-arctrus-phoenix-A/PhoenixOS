#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <extracted-sherpa-whisper-tiny-directory> <output.zip>" >&2
  exit 2
fi

SOURCE_DIR="$(cd "$1" && pwd)"
OUTPUT_ZIP="$(realpath -m "$2")"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
LICENSE_SOURCE="$ROOT_DIR/app/src/main/assets/licenses/OpenAI-Whisper-MIT.txt"
STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT

declare -A EXPECTED_SHA=(
  ["tiny-encoder.int8.onnx"]="d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"
  ["tiny-decoder.int8.onnx"]="d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"
  ["tiny-tokens.txt"]="b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"
  ["LICENSE"]="b5d65a59060e68c4ff940e1eddfa6f94b2d68fdf58ed7f4dd57721c997e35e9d"
)
declare -A EXPECTED_SIZE=(
  ["tiny-encoder.int8.onnx"]="12937772"
  ["tiny-decoder.int8.onnx"]="89855401"
  ["tiny-tokens.txt"]="816730"
  ["LICENSE"]="1063"
)

for name in tiny-encoder.int8.onnx tiny-decoder.int8.onnx tiny-tokens.txt; do
  [[ -s "$SOURCE_DIR/$name" ]] || { echo "Missing model file: $SOURCE_DIR/$name" >&2; exit 1; }
  cp "$SOURCE_DIR/$name" "$STAGE/$name"
done
[[ -s "$LICENSE_SOURCE" ]] || { echo "Missing pinned OpenAI Whisper MIT license: $LICENSE_SOURCE" >&2; exit 1; }
cp "$LICENSE_SOURCE" "$STAGE/LICENSE"

for name in "${!EXPECTED_SHA[@]}"; do
  size="$(stat -c '%s' "$STAGE/$name")"
  sha="$(sha256sum "$STAGE/$name" | awk '{print $1}')"
  [[ "$size" == "${EXPECTED_SIZE[$name]}" ]] || { echo "Unexpected size for $name: $size" >&2; exit 1; }
  [[ "$sha" == "${EXPECTED_SHA[$name]}" ]] || { echo "SHA-256 mismatch for $name" >&2; exit 1; }
done

cat > "$STAGE/SHA256SUMS" <<'EOF'
d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434  tiny-encoder.int8.onnx
d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925  tiny-decoder.int8.onnx
b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126  tiny-tokens.txt
b5d65a59060e68c4ff940e1eddfa6f94b2d68fdf58ed7f4dd57721c997e35e9d  LICENSE
EOF

mkdir -p "$(dirname "$OUTPUT_ZIP")"
rm -f "$OUTPUT_ZIP"
(
  cd "$STAGE"
  zip -0 -j -q "$OUTPUT_ZIP" tiny-encoder.int8.onnx tiny-decoder.int8.onnx tiny-tokens.txt LICENSE SHA256SUMS
)

echo "Created verified Whisper Tiny multilingual int8 pack: $OUTPUT_ZIP"
sha256sum "$OUTPUT_ZIP"
