#!/usr/bin/env bash
set -euo pipefail

VERSION="2.0.4"
FILE_NAME="sherpa-onnx-${VERSION}.aar"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/v${VERSION}/${FILE_NAME}"
EXPECTED_SHA256="1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc"
DEST_DIR="app/libs"
DEST="${DEST_DIR}/${FILE_NAME}"
TMP="${DEST}.download"

mkdir -p "${DEST_DIR}"
trap 'rm -f "${TMP}"' EXIT
curl --fail --location --silent --show-error "${URL}" --output "${TMP}"
echo "${EXPECTED_SHA256}  ${TMP}" | sha256sum --check --status
mv "${TMP}" "${DEST}"
echo "Verified official sherpa-onnx ${VERSION} AAR at ${DEST}"
