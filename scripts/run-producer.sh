#!/usr/bin/env bash

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PRODUCER_DIR="$ROOT_DIR/log-producer"
BUILD_DIR="$PRODUCER_DIR/build/classes"

cd "$PRODUCER_DIR"

mkdir -p "$BUILD_DIR" runtime

javac --release 21 -d "$BUILD_DIR" $(find src/main/java -name '*.java')
cp -r src/main/resources/. "$BUILD_DIR"/

exec java -cp "$BUILD_DIR" com.example.logproducer.Main
