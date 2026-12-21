#!/bin/bash
# Builds the mod and opens the persistent Winter world. If the game is already open,
# the new build launches as soon as it closes.
set -euo pipefail
cd "$(dirname "$0")"
./gradlew build --offline -q
if [ ! -d play/saves/Winter ]; then
  rm -rf build/run/clientGameTest/saves/Winter
  COLD_SETUP=1 ./gradlew runClientGameTest --offline -q
  mkdir -p play/saves
  cp -R build/run/clientGameTest/saves/Winter play/saves/Winter
fi
while lsof -t play/logs/latest.log >/dev/null 2>&1; do sleep 3; done
nohup ./gradlew runPlay --offline > play/launch.log 2>&1 &
