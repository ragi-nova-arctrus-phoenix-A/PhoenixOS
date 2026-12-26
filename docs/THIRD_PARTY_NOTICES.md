# Third-party notices

## llama.cpp

PhoenixOS bundles native inference code from [ggml-org/llama.cpp](https://github.com/ggml-org/llama.cpp), pinned as a Git submodule at commit `b8cf501a3b19f7c474770e1af8dc87d58af4f9de`.

License: MIT. The full license text is included in the application assets at `app/src/main/assets/licenses/llama.cpp-MIT.txt` and is also present in the upstream submodule's `LICENSE` file.

The JNI bridge is adapted for PhoenixOS. Changes include prompt/message log suppression, bounded context and batch defaults, native cancellation checks, corrected prompt token accounting, and guarded native cleanup. Keep the upstream copyright and license notice with source and binary distributions.

The APK also includes `app/src/main/assets/licenses/llama.cpp-third-party-notices.txt`, which preserves notices for the vendored nlohmann/json, cpp-httplib, xxHash, SHA implementations, rotate-bits, sheredom/subprocess.h, Wuffs and miniaudio components referenced by the pinned upstream source tree. Re-check the exact link map and upstream notices whenever the pinned llama.cpp commit changes.


## Qwen3-0.6B LiteRT-LM model companion

PhoenixOS selects Qwen3-0.6B.litertlm from https://huggingface.co/litert-community/Qwen3-0.6B, pinned at revision e6687177e00897731e7716267eebd4eba0dde7c2. The companion model is distributed separately from the APK and is not committed to this repository. The model repository declares Apache-2.0. The full Apache-2.0 text is included at app/src/main/assets/licenses/Apache-2.0.txt.

## sherpa-onnx Android runtime

PhoenixOS includes the official sherpa-onnx-2.0.4.aar runtime from https://github.com/k2-fsa/sherpa-onnx, downloaded by scripts/fetch-sherpa-onnx-runtime.sh and checked against its pinned SHA-256. License: Apache-2.0. The full upstream license text is included at app/src/main/assets/licenses/Apache-2.0.txt.

## OpenAI Whisper Tiny multilingual model companion

The user-imported Whisper Tiny int8 ONNX files are derived from OpenAI Whisper and are distributed separately from the APK. The accepted model ZIP includes the exact upstream MIT licence at LICENSE; the same text is retained at app/src/main/assets/licenses/OpenAI-Whisper-MIT.txt. The ZIP also carries a SHA-256 manifest and is independently verified by the app before installation.
