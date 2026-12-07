# Third-party components and model credits

- Dmitrii Kiselev ([amidexe](https://github.com/amidexe)): MIT AIDL recognition
  declarations from [govorun-lite at bd7bd92](https://github.com/amidexe/govorun-lite/tree/bd7bd92bb519588cd009a2c64847de1cc5ab0457).
  See the bundled app/src/main/assets/govorun-aidl-MIT.txt.
- [sherpa-onnx / k2-fsa](https://github.com/k2-fsa/sherpa-onnx):
  the local Android speech runtime. See its [Apache 2.0 license](https://github.com/k2-fsa/sherpa-onnx/blob/v2.0.3/LICENSE).
- [Sber / ai-sage GigaAM-v4](https://huggingface.co/ai-sage/GigaAM-v4) (MIT);
  [Altushkins](https://huggingface.co/Altushkins/GigaAM-v4-onnx) supplied the
  ONNX export, and [AndyShaman / BYDMate](https://github.com/AndyShaman/BYDMate/releases/tag/asr-gigaam-v4)
  packages that export. Speech weights are not bundled in the standard APK; the GigaAM-v4 APK includes the model under its MIT license (GigaAM-v4-LICENSE.txt). See MODELS.md
  and the original model notices for downloads via sherpa-onnx.
- Dependencies, pinned versions and hashes: see BUILD-RELEASE.md, when present,
  and app/build.gradle. Dependency licenses apply to their own code and binaries.

These credits do not imply affiliation with or endorsement by any upstream author.

