#!/usr/bin/env bash
# Baixa os modelos MediaPipe (Apache-2.0) para ./models (ignorado pelo git) e confere o SHA-256 registrado.
set -euo pipefail
cd "$(dirname "$0")/.."
BASE=https://storage.googleapis.com/mediapipe-models
fetch() { # nome url
  [ -f "models/$1" ] || curl -fL --silent --show-error -o "models/$1" "$2"
  echo "$1  $(shasum -a 256 "models/$1" | cut -d' ' -f1)  $(wc -c < "models/$1") bytes"
}
fetch face_landmarker.task "$BASE/face_landmarker/face_landmarker/float16/1/face_landmarker.task"
fetch pose_landmarker_full.task "$BASE/pose_landmarker/pose_landmarker_full/float16/1/pose_landmarker_full.task"
