#!/bin/sh
# JDK17+ quick verifier (no game jar required). Execute from repository root.
set -eu
dest=$(mktemp -d)
trap 'rm -rf "$dest"' EXIT
base=src/main/java/dev/deadlockmc
javac --release 17 -d "$dest" "$base/api/WeaponProfile.java" "$base/combat/Gun.java" "$base/combat/CombatClock.java" "$base/combat/WeaponCatalog.java" "$base/combat/DamageMath.java" src/test/java/dev/deadlockmc/combat/CombatChecks.java
java -cp "$dest:src/main/resources" dev.deadlockmc.combat.CombatChecks
