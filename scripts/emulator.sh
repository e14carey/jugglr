#!/usr/bin/env bash
# Starts the Pixel8_API_37 emulator with the host microphone and waits for boot.
set -euo pipefail
export ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
AVD="${1:-Pixel8_API_37}"
"$ANDROID_HOME/emulator/emulator" -avd "$AVD" -allow-host-audio >/dev/null 2>&1 &
"$ANDROID_HOME/platform-tools/adb" wait-for-device
until [[ "$("$ANDROID_HOME/platform-tools/adb" shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do sleep 2; done
echo "Emulator $AVD booted"
