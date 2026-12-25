# Match platform · 0.1 alpha

**Target:** Fabric 1.20.1, Yarn build 10, Fabric API 0.92.2+1.20.1, Java 17+, Gradle 8.10.2. The release includes no Minecraft JAR, ripped models or audio. Put the remapped mod JAR and Fabric API on server and clients. This is a separate match in the cursed apple dimension, not a survival overhaul.

## Play

Press **F6** or use `/deadlock` to open the server-backed hero draft. Choose a hero with arrows/scroll, cycle the team button, then enter the match. English and Russian are supported.

- `/deadlock heroes` lists actual playable kits, with clickable names. A catalog entry is not a playable kit unless its module exposes it.
- `/deadlock play abrams` starts a solo match or joins a running one. You do not need to be an operator for this command. A new human can replace an AI teammate on a full side. Current human team counts determine auto assignment.
- The patrons are the Hidden King (amber) and the Archmother (sapphire), matching the [official Old Gods, New Blood update](https://www.playdeadlock.com/oldgods). To pick sides before a duel: `/deadlock join amber abrams` and `/deadlock join sapphire kelvin`, then host `/deadlock start` or either participant `/deadlock play <chosen hero>`.
- `/deadlock hero <id>` changes roles in the lobby only; `/deadlock status` prints phase, time, team sizes and winner. `/deadlock leave` restores the enrollment stash and original location; last human leaving closes a human match.
- Operator `/deadlock exhibition` starts a bot-only match; `/deadlock stop` safely ends any match. No default overworld fallback for a missing arena.

## Integration

`DeadlockMod` creates one server-thread-owned ArenaServer, registers MatchAccess and loads subsystem initializers in combat → movement → heroes → items → world order. A missing subsystem is logged; a present initializer throwing fails startup visibly. Client bootstrap loads the matching client modules only. Half-second compact S2C snapshot is not trusted as input. Gameplay and account balances are server authoritative.

Hero actors and ordinary NPCs have separate registries. Only live enrolled heroes in the match dimension qualify as participants. Bots use stable UUIDs per round/team/slot so re-registering a respawned hero preserves their balance. World module owns non-hero objectives and win condition. On first start and true server resume, WorldHooks.onMatchStart is called once per server binding. Clean stop calls onMatchStop before dropping the roster.

The 36 boon thresholds are the numeric `level_info` values independently checked across all **44 selectable release heroes** in the [public structured hero snapshot](https://assets.deadlock-api.com/v2/heroes) on 2026-12-24. The 600 starting wallet is not earned XP. Four thresholds (0 / 500 / 1400 / 3200 extra souls) award skill unlocks rather than upgrade points; the 32 other boons award one AP each, from 200 to 48,600 earned. The hero module, not this progression aggregate, decides actual ability availability. Shop refunds do not count as earnings. Kill bounty (150 + 10 × victim level), passive income (4 per 5 s) and spawn delays are first-build adaptation tuning, not exact original game figures.

During an enrolled match the client renders health in Deadlock units (40 per engine HP), temporary shields from actual absorption, two team kill counts with live hero pips, match clock, and knockout/victory state. Vanilla survival bars and spectator toolbar are hidden only inside this match; chat, debug screens and unrelated dimensions retain vanilla behavior. In the combined release register `deadlockmc.platform.client.mixins.json` as a client-only mixin config. The optional module is omitted from the standalone branch's metadata until integration.

A protected death from a claimed Rejuvenator revives the hero after 60 ticks without a normal kill, death or bounty, matching the [documented Valve mechanic](https://forums.playdeadlock.com/threads/07-29-2025-update.72760/). Human death coordinates are persisted across reconnect and validated on return: a solid, hazardous or unsupported position falls back to the base. Crystal distribution/claim rules and bot re-placement belong to the world module.

## Build

On a machine with a Java 17/21 JDK, `./gradlew test build` (Windows: `gradlew.bat test build`). The distributable is the non-sources JAR under `build/libs`. `./gradlew runClient` runs the dev client. Standard public Loom is used; there is no platform-specific binary patch in the release tree. Isolated environments may not support Loom's optional Unix socket IPC.

## Isolation and persistence

Inventory/armor/offhand, selection, status effects, HP, XP, game mode, hunger and return coordinates are stashed in the world's local persistent state when entering play. The arena uses adventure movement; a downed hero spectates until respawn. Saved data is per Minecraft server, does not traverse unrelated saves, and is never transmitted to GitHub. On disconnect stashes stay in the save; on round finish the former player is restored at next login. Save/teleport operations are not a transactional storage engine: use a disposable save or backup before alpha testing.

## Standalone platform integration smoke

`./gradlew -PplatformGameTest runPlatformGameTest` launches Fabric’s headless GameTest server with a **test-only flat dimension**, entirely separate from the actual city/AI gameplay test. Run on the standalone platform branch. The release JAR contains neither the smoke test nor its test dimension.
