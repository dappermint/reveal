# Building Reveal

Use the repository Gradle wrapper with JDK 21 and Android SDK platform 37.0. Set `ANDROID_HOME` to the SDK. Install build tools 36.0.0 and 36.1.0, plus platform tools for ADB. The standalone helper and packaging scripts expect a Unix shell, `zip` and `shasum`.

```sh
./gradlew testDebugUnitTest build lint :sdk:publishToMavenLocal
./scripts/build-helper.sh
bash scripts/build-toolkit.sh
```

The toolkit ZIP under `build/` contains both debug APKs, the SDK release AAR, SDK sources, a standalone Android Studio project and checksums. After extracting it, verify the files before building the independent example.

```sh
shasum -a 256 -c SHA256SUMS
cd Reveal-Hi
./gradlew :sample:assembleDebug :sample:testDebugUnitTest
```

`helper/build/reveal-helper.dex` is for renderer development. The usual ADB command reads the installed host APK and requires no separate dex. After any change to privileged renderer code, increment the renderer implementation revision and verify the optimized APK retains `com.hilight.core.RevealHelper` and `com.hilight.studio.HiLightUserService`.

## Signing

The toolkit is intended for development. `./gradlew :app:assembleRelease :sample:assembleRelease` builds unsigned APKs on a clean checkout. The host supports a local `key.properties` file or `REVEAL_STORE_FILE`, `REVEAL_STORE_PASSWORD`, `REVEAL_KEY_ALIAS` and `REVEAL_KEY_PASSWORD`. Keep the keystore and passwords outside version control. Use a separate, stable signing identity for this fork. Android requires a consistent signer for updates.

For the host, `scripts/build-signed-release.sh` verifies the configured lowercase SHA-256 certificate digest in `REVEAL_CERT_SHA256` and copies the verified APK outside the checkout. It can retrieve missing passwords from Android Studio’s macOS Keychain entries. The script only signs the host. Sign the companion separately using Android Studio or Android SDK signing tools. Changing the companion signer requires fresh access in Reveal.

Before distributing a build, perform the [on-device checks](SDK.md#on-device-checks) on a supported Pixel. The unit and Robolectric suites exercise the protocol and software renderer. Physical output, firmware timing, thermal behavior and system interactions need device observation.
