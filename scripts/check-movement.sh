#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac --release 17 -d "$out" src/main/java/dev/deadlockmc/movement/physics/*.java src/test/java/dev/deadlockmc/movement/physics/MovementChecks.java
java -cp "$out:src/main/resources" dev.deadlockmc.movement.physics.MovementChecks
