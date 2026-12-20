#!/usr/bin/env bash
# Копирует тяжёлые артефакты sherpa-onnx (JNI .so + Piper-модели) из боевого
# Android-репо в KMP-проект. В git они не хранятся (см. .gitignore).
set -euo pipefail
SRC="${1:-/tmp/opencode/aichat-epa}"
DST="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$DST/shared/src/androidMain/kotlin/com/k2fsa/sherpa/onnx" \
         "$DST/shared/src/androidMain/jniLibs" "$DST/shared/src/androidMain/assets"
cp "$SRC/app/src/main/java/com/k2fsa/sherpa/onnx/Tts.kt" \
   "$DST/shared/src/androidMain/kotlin/com/k2fsa/sherpa/onnx/"
cp -r "$SRC/app/src/main/jniLibs/." "$DST/shared/src/androidMain/jniLibs/"
cp -r "$SRC/app/src/main/assets/tts" "$DST/shared/src/androidMain/assets/"
echo "synced: $(du -sh "$DST/shared/src/androidMain/jniLibs" "$DST/shared/src/androidMain/assets" | cut -f1 | tr '\n' ' ')"
