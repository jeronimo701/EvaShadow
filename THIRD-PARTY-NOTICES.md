# Third-party components and model credits

- Dmitrii Kiselev ([amidexe](https://github.com/amidexe)): MIT AIDL recognition
  declarations from [govorun-lite at bd7bd92](https://github.com/amidexe/govorun-lite/tree/bd7bd92bb519588cd009a2c64847de1cc5ab0457).
  See the bundled app/src/main/assets/govorun-aidl-MIT.txt.
- [sherpa-onnx / k2-fsa](https://github.com/k2-fsa/sherpa-onnx):
  the local Android speech runtime. See its [Apache 2.0 license](https://github.com/k2-fsa/sherpa-onnx/blob/v2.0.3/LICENSE).
- [Sber / ai-sage GigaAM-v4](https://huggingface.co/ai-sage/GigaAM-v4) (MIT);
  [Altushkins](https://huggingface.co/Altushkins/GigaAM-v4-onnx) supplied the
  ONNX export, and [AndyShaman / BYDMate](https://github.com/AndyShaman/BYDMate/releases/tag/asr-gigaam-v4)
  packages that export. Speech weights are not bundled in the APK. See MODELS.md
  and the original model notices for downloads via sherpa-onnx.
- Dependencies, pinned versions and hashes: see BUILD-RELEASE.md, when present,
  and app/build.gradle. Dependency licenses apply to their own code and binaries.

These credits do not imply affiliation with or endorsement by any upstream author.

### Offline Wiki
- [zstd-jni 1.5.7-12](https://github.com/luben/zstd-jni/tree/v1.5.7-12), BSD-2-Clause.
  AAR SHA-256: d941f350817e48af4cc72f9f473a3ce400727e3e93c8d85a3f623d2907d99bf2.
- [XZ for Java 1.10](https://github.com/tukaani-project/xz-java/tree/v1.10), permissive [COPYING](https://github.com/tukaani-project/xz-java/blob/v1.10/COPYING).
  JAR SHA-256: 95c63c1a55b22dd6453890a419cc1a640f790bbf7d8ae82db1e30aefefb08888.
- [Kiwix](https://kiwix.org/) provides optional editions user-downloadable separately; no ZIM or Kiwix app code is bundled. Articles originate from Wikimedia projects; follow each article’s attribution/history and license. See https://foundation.wikimedia.org/wiki/Policy:Terms_of_Use for applicable content terms.

## Offline chat engine

[llama.cpp b13032](https://github.com/ggml-org/llama.cpp/tree/845648f8a0a74c018feeb2209df046b16cb7522a) under MIT. The bundled notice is in app/src/main/assets/llama.cpp-LICENSE.txt; native build settings and hashes are in LOCAL-CHAT.md. Model weights are downloaded separately and retain their own licenses.

## Fonts

Bundled fonts and their original license files are in app/src/main/assets/typefaces, app/src/main/assets/licenses and app/src/main/res/font. See the included OFL and Ubuntu Font Licence notices for the respective font families.
