#!/usr/bin/env bash
# Build installable development APKs and a standalone Android Studio consumer of the AAR.
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew :app:assembleDebug :sample:assembleDebug :sdk:assembleRelease :sdk:sourceReleaseJar
version=$(sed -n 's/^        version = "\([^"]*\)"/\1/p' sdk/build.gradle.kts)
app_version=$(sed -n 's/^        versionName = "\([^"]*\)"/\1/p' app/build.gradle.kts)
test -n "$version"
test -n "$app_version"

mkdir -p build
stage=$(mktemp -d "$PWD/build/reveal-kit.XXXXXXXX")
trap 'rm -rf "$stage"' EXIT
example="$stage/Reveal-Hi"
archive="$PWD/build/reveal-$app_version.zip"
mkdir -p "$example/sample/libs" "$stage/docs"
cp app/build/outputs/apk/debug/app-debug.apk "$stage/reveal-debug.apk"
cp sample/build/outputs/apk/debug/sample-debug.apk "$stage/reveal-hi-debug.apk"
cp sdk/build/outputs/aar/sdk-release.aar "$example/sample/libs/reveal-sdk-$version.aar"
cp sdk/build/intermediates/source_jar/release/release-sources.jar "$stage/reveal-sdk-$version-sources.jar"
cp README.md LICENSE "$stage/"
cp -R artwork "$stage/"
cp docs/{SDK,RELEASING,DESIGN}.md "$stage/docs/"

cp -R gradle gradlew gradlew.bat gradle.properties build.gradle.kts "$example/"
cp -R sample/src "$example/sample/"
sed -e 's/^rootProject.name = .*/rootProject.name = "Reveal Hi"/' \
    -e 's/^include(.*/include(":sample")/' settings.gradle.kts > "$example/settings.gradle.kts"
sed 's|implementation(project(":sdk"))|implementation(files("libs/reveal-sdk-'"$version"'.aar"))|' \
    sample/build.gradle.kts > "$example/sample/build.gradle.kts"

(
    cd "$stage"
    find . -type f ! -name SHA256SUMS ! -name .DS_Store -print | LC_ALL=C sort | while read -r file; do
        shasum -a 256 "$file"
    done > SHA256SUMS
    zip -q -r "$stage.zip" . -x '*.DS_Store'
)
mv "$stage.zip" "$archive"
echo "Built $archive"
shasum -a 256 "$archive"
