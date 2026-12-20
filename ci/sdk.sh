#!/usr/bin/env bash
set -euo pipefail
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}
jar="$sdk/platforms/android-35/android.jar"
d8="$sdk/build-tools/35.0.0/d8"
if [[ ! -x "$d8" || ! -f "$jar" ]]; then
  manager="$sdk/cmdline-tools/latest/bin/sdkmanager"
  if [[ ! -x "$manager" ]]; then
    manager=$(find "$sdk/cmdline-tools" -type f -name sdkmanager | sort -V | tail -1)
  fi
  [[ -x "$manager" ]] || { echo "Android SDK command line tools unavailable under $sdk"; exit 1; }
  "$manager" --sdk_root="$sdk" 'platforms;android-35' 'build-tools;35.0.0'
fi
test -f "$jar"
for tool in d8 zipalign apksigner aapt; do
  test -x "$sdk/build-tools/35.0.0/$tool"
done
echo "RETWITCH_ANDROID_JAR=$jar" >> "$GITHUB_ENV"
echo "RETWITCH_D8=$d8" >> "$GITHUB_ENV"
