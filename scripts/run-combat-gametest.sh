#!/usr/bin/env bash
# Standalone Fabric headless GameTest with only the combat module loaded.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
tmp=$(mktemp -d)
echo "QA workspace: $tmp" >&2
cp -r build.gradle settings.gradle gradle.properties gradle gradlew "$tmp/"
mkdir -p "$tmp/src/main/java/dev/deadlockmc" "$tmp/src/main/resources/data/minecraft/tags/damage_type"
cp -r src/main/java/dev/deadlockmc/{api,combat} "$tmp/src/main/java/dev/deadlockmc/"
cp -r qa/combat/java/dev/deadlockmc/combat/. "$tmp/src/main/java/dev/deadlockmc/combat/"
cp -r src/main/resources/data/deadlockmc "$tmp/src/main/resources/data/"
cp src/main/resources/data/minecraft/tags/damage_type/bypasses_cooldown.json "$tmp/src/main/resources/data/minecraft/tags/damage_type/"
cat > "$tmp/src/main/resources/fabric.mod.json" <<'JSON'
{"schemaVersion":1,"id":"deadlockmc","name":"Dev-only combat QA","version":"0.0.0-qa","environment":"*","entrypoints":{"fabric-gametest":["dev.deadlockmc.combat.LiveCombatProbe"]},"depends":{"fabricloader":">=0.16.10","fabric-api":"*","minecraft":"1.20.1"}}
JSON
cat >> "$tmp/build.gradle" <<'GRADLE'
loom { runs { combatGameTest { server(); name "Combat Game Test"; vmArg "-Dfabric-api.gametest"; vmArg "-Dfabric-api.gametest.report-file=${project.buildDir}/combat-live.xml"; runDir "run-combat-qa" } } }
GRADLE
cd "$tmp"
${GRADLE_BIN:-./gradlew} --console=plain --no-daemon runCombatGameTest -x downloadAssets "$@"
test -s build/combat-live.xml
echo "XML: $tmp/build/combat-live.xml"
