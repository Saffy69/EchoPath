#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
src=app/build/tmp/kotlin-classes/debug
if [ ! -f "$src/org/echopath/spatial/Sonar.class" ]; then
    echo 'Build with ./gradlew :app:assembleDebug first.' >&2
    exit 1
fi
cache="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib"
stdlib=$(find "$cache" -name 'kotlin-stdlib-2.*.jar' ! -name '*sources*' ! -name '*javadoc*' | sort | tail -1)
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
javac -proc:none -d "$classes" -cp "$src:$stdlib" tests/AudioTests.java
java -ea -cp "$classes:$src:$stdlib" org.echopath.spatial.AudioTests
