#!/usr/bin/env bash
# Builds the debug APK and installs + launches it on a device or emulator.
# Usage: scripts/deploy.sh [adb-serial]   (defaults to the only connected device)
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
ADB="$ANDROID_HOME/platform-tools/adb"
if [[ -z "${JAVA_HOME:-}" && -d "$HOME/.local/share/mise/installs/java/17" ]]; then
  export JAVA_HOME="$HOME/.local/share/mise/installs/java/17"
fi
[[ -f app/src/main/assets/model-en-us/uuid ]] || scripts/fetch-model.sh
./gradlew :app:assembleDebug
SERIAL_ARGS=()
[[ $# -ge 1 ]] && SERIAL_ARGS=(-s "$1")
"$ADB" "${SERIAL_ARGS[@]}" install -r app/build/outputs/apk/debug/app-debug.apk
"$ADB" "${SERIAL_ARGS[@]}" shell am start -n com.jugglr.app/.MainActivity
