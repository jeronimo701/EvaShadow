# Eva Shadow 0.3.15: source snapshot

Own application, not a Govorun Lite fork. The MIT Govorun Lite AIDL declarations remain under their original notice in app/src/main/assets/govorun-aidl-MIT.txt. Other components have their own licenses. Original application source and documentation are licensed under MIT (LICENSE). Artwork and branding have separate terms in ASSET-NOTICE.md.

Build with JDK 17, Android SDK 35 and Gradle 8.11.1. Install the pinned libraries in app/libs as described in README.md; the pinned dependencies are included in this source snapshot. After setting ANDROID_HOME, run: gradle :app:assembleRelease. That task generates an unsigned APK. Never add the private signing key to the repository.

The public v0.3.15 release uses the verified publication-kit APK without rebuilding or re-signing. Its signing certificate matches the companion MemoryOfShadow v0.2.4 APK. Install the companion apps from this release set. Signing keys are not distributed.

Model weights are not in the standard APK or source archive. The GigaAM-v4 APK includes the separately licensed model; see GigaAM-v4-LICENSE.txt and the bundled notice. See MODELS.md for upstream credits, license and downloads.

## SHA-256 for app/libs
293d80f54b536b74095dcd7ea3cf0a29bbfc3402519281332495f4420d370d16  commons-compress-1.27.1.jar
f41f7baacd716896447ace9758621f62c1c6b0a91d89acee488da26fc477c84f  commons-io-2.16.1.jar
08709dd74d602b705ce4017d26544210056a4ba583d5b20c09373406fe7a00f8  commons-lang3-3.16.0.jar
263bdc679e1f62012db7b091796279b6d71cf36f4797a98ff1ace05835f201c8  kotlin-stdlib.jar
7744a3a8f08f017d59c2d8ed8d9b700345561f5abe9f4e06dc6eaef3a0b977b4  sherpa-onnx.aar
