#!/usr/bin/env bash
# Downloads the small English Vosk model into the app assets (bundled in the APK, ~68 MB unpacked).
set -euo pipefail
cd "$(dirname "$0")/.."
NAME=vosk-model-small-en-us-0.15
DEST=app/src/main/assets/model-en-us
if [[ -f "$DEST/uuid" ]]; then
  echo "Model already present in $DEST"
  exit 0
fi
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
# Resume on dropped connections; large downloads are flaky on some networks.
for _ in $(seq 1 20); do
  curl -fsSL -C - -o "$TMP/$NAME.zip" "https://alphacephei.com/vosk/models/$NAME.zip" && break
  sleep 1
done
unzip -q "$TMP/$NAME.zip" -d "$TMP"
rm -rf "$DEST"
mkdir -p "$(dirname "$DEST")"
mv "$TMP/$NAME" "$DEST"
# Vosk's StorageService re-copies the model to app storage whenever this uuid changes.
echo "$NAME" > "$DEST/uuid"
echo "Model installed in $DEST"
