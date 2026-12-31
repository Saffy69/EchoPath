#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
classes="$(mktemp -d)"
trap 'rm -rf "$classes"' EXIT
src=app/src/main/java/org/echopath/spatial
javac -encoding UTF-8 -d "$classes" "$src/Room.java" "$src/Box.java" tests/RoomTest.java
java -cp "$classes" org.echopath.spatial.RoomTest
