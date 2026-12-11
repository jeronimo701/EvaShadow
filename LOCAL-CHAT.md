# Offline chat
Runs locally in process. No remote API or local HTTP service. History is in memory only.
The download prompts for permission and installs only a verified GGUF into app-private no-backup storage.
Five models are independently selectable. Hardware advice is computed on the device without a benchmark or analytics; physical RAM, available RAM, available internal storage, ABI and SoC are used. The 4B is a manual option. Speech recognition is separate.

Native build: llama.cpp b13032 (845648f8a0a74c018feeb2209df046b16cb7522a), MIT license included in assets; reviewed tag archive SHA-256 d04b34b4d27a98f77182373fbaf1ee096c04c39d239a140fd019efbd571a3ce4.
Use Android NDK r28c and CMake + Ninja. For each ABI (arm64-v8a, x86_64):
```sh
cmake -S app/src/main/cpp -B build-$ABI -G Ninja -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-33 -DANDROID_STL=c++_static \
  -DEVA_LLAMA_SRC="$LLAMA_SRC"
cmake --build build-$ABI --target eva_shadow_llm
mkdir -p app/src/main/jniLibs/$ABI
"$LLVM_STRIP" --strip-unneeded -o app/src/main/jniLibs/$ABI/libeva_shadow_llm.so build-$ABI/libeva_shadow_llm.so
```
GGUFs are not packaged. The Qwen3.5 model source is Alibaba Qwen under Apache 2.0. Separate conversion repos, exact immutable revisions, GGUF filenames, bytes and SHA-256 are pinned in OfflineLlmModels.java.

Local import: pick the same version in the chat, then select the exact pinned GGUF through "Из файла". Both download and import verify byte count and SHA-256 before installation.
No response, prompt or history is uploaded. A model downloaded for this chat is separate from the speech-recognition model.
```
arm64-v8a stripped: a59792db8541e853c6e3524679fe162af5719ac10bc6f2a66915dbf3be41e9fd
x86_64 stripped:    23d1fe6b18888ff44a675f3b0a9db170563ffee6e30bce3bb7d42bfd94f9e538
```
QA replay: on the dedicated offline Android 15 emulator, compile `assembleDebug assembleDebugAndroidTest`, install both, then run:
```
adb shell am instrument -w -e ui yes -e llm light ru.nanospora.evashadow2.test/ru.nanospora.evashadow2.Shadow2Checks
```
For real inference, install the verified 0.8B catalog file, enable airplane mode and disable Wi-Fi, and pass `-e llm real` instead. The test does not use user files, application notes, or personal conversations.

Liquid AI models: [LFM2-350M](https://huggingface.co/LiquidAI/LFM2-350M-GGUF/blob/8fdc9d526b7ed346b19257551b05816c7912ecc2/LICENSE) and [LFM2.5-1.2B](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/8ed288026e23958ad9dfa92d53ed773a8eee7125/LICENSE), LFM Open License. Weights are downloaded directly from upstream on request; not distributed in the APK.
