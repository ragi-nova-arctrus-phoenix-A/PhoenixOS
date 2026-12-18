# Third-party notices

## llama.cpp

PhoenixOS bundles native inference code from [ggml-org/llama.cpp](https://github.com/ggml-org/llama.cpp), pinned as a Git submodule at commit `b8cf501a3b19f7c474770e1af8dc87d58af4f9de`.

License: MIT. The full license text is included in the application assets at `app/src/main/assets/licenses/llama.cpp-MIT.txt` and is also present in the upstream submodule's `LICENSE` file.

The JNI bridge is adapted for PhoenixOS. Changes include prompt/message log suppression, bounded context and batch defaults, native cancellation checks, corrected prompt token accounting, and guarded native cleanup. Keep the upstream copyright and license notice with source and binary distributions.
