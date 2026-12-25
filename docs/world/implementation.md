# The Cursed Apple: world subsystem

**Status: original, playable Minecraft-scale adaptation; not an import of the exact official map.** Three hand-planned routes run from base to base through a newly authored city. The map compresses distances/camp counts, and its layout, meshes, color palettes and balance are intentionally independent. No extracted Valve maps, models, audio, dialogue, screenshots or textures are packaged. City materials are runtime references to existing Minecraft blocks.

## Play / test

Use the complete integrated Fabric 1.20.1 mod in a disposable world. `/deadlock play abrams` from the default platform starts a player match; a second player can join the opposite side. `/deadlock exhibition` (operator) fills both teams with bots. `/dlworld status` and `/dlworld map` show progress and orientation. `/deadlock stop` removes the round's actors and releases its chunk tickets. Incomplete feature checkouts are not substitutes for the integrated mod.

The generator refuses all worlds except `deadlockmc:cursed_apple`. It builds the spawn floors synchronously, then limits geometry placement per tick. The arena keeps a generation version, cleared objectives and the owning match round in persistent world state. Reopening the **same running match** restores the objective graph and rebuilds transient actors (waves, neutral timers, damage and transient effects are not an exact replay). It does not create buildings in the overworld or touch normal drops. Use a fresh world when comparing major arena revisions. There is no global keep-alive timer outside an active match.

| feature | implementation |
|---|---|
| city | 159 × 215-block footprint; floor Y80, spawns (0,81,−100)/(0,81,100). York: exchange/port/factories. Broadway: stepped towers, signage and central bridge over the pit. Greenwich: university/park/elm/brownstones. Four side districts interpreted in blocks; elevated cross streets, roofs, alley cover. |
| transit | 3 colored routes, 6 team rail polylines. 15 boarding landings, wires at y89.5, vertical chains on skyscrapers. Destroying a Guardian opens more forward rail along that lane. Four squat-activated portal pads form two pairs. |
| economy | two base shops, six side stalls; allied side shop closes with its Guardian. Real souls, purchases, kill credit, scaling, four ability slots and ammunition are **other integrated services**, not a second economy. A minion kill awards a nearby/last-hitting hero and releases a separate shootable soul that can be secured or denied. Missing full ground-orb/share simulation noted below. |
| siege | Guardian → Walker → both base guardians in one lane → two shrines → patron form I → weakened patron → match victory. Other lanes need not all be destroyed. All actors are server-side, protected objectives are invulnerable, Walker destruction publishes extra shop slots, objective bounties go to the attacking team. |
| actors | rotating waves (ranged, melee bruiser, medic), neutral respawns, mid-boss, timed rejuvenators, urn pickup/drop/cross-lane contested delivery. Original block-item sculptures of guardians, gates, Walkers, shrines, both patrons/forms and the mid-boss use one display entity per body, not a pile of armor stands. |
| bots | fill team slots not occupied by humans up to 6v6. Actual server entities fire/reload/melee, cast skills via hero service, buy from real shops, retreat/heal, rotate/defend, clear nearby camps, or carry the urn. Street-level BFS uses the authored collision footprint, no teleporting to goals. Bot IDs are stable by round, team and slot across respawns. There is no claim of human-quality positioning or meta-accurate AI. |
| bounded work | batches of ≤2400 block writes/tick. Gated actor budget, 5 Hz NPC decisions, title/persistence scoped by dimension+round. Existing externally forced chunks are not unforced on shutdown. |

## Selected sources and status, checked 2026-12-24

- [Valve: City Never Sleeps](https://www.playdeadlock.com/cityneversleeps/) is the primary reference for three named lanes, nine landmark areas, four districts, the bell tower, plazas, vents and Haunt themes. The official images are references only and **not** contained here.
- [Valve developer announcement](https://forums.playdeadlock.com/threads/09-29-2026.166726/) records the city rework.
- [Valve's 2026 spring gameplay notes](https://store.steampowered.com/news/posts/?appids=1422450&enddate=1782840135&feed=steam_community_announcements) cover side/middle lane shrine upgrades, reinforced minion waves on base guardian pairs and 25-to-20-second late wave cadence.
- [Official 22 May update thread](https://forums.playdeadlock.com/threads/05-22-2026-update.135477/) records repeated urn changes; current in-mod timings/health/soul values are **adaptation tuning**, not a claim of exact live values.
- [Official regenerating/ground orb changes](https://store.steampowered.com/news/app/1422450/view/608676906483582637) informed economy distinctions. This prototype's automatic near-hero share does **not** reproduce every ground capture/share/last-hit rule.

## Known scope

The eight camp locations and their placeholder vanilla hostile bodies are not the complete haunt roster. Some landmark interiors, bell/plaza/vent behaviors, objective timing/resist curves, Rejuvenator stealing/credits, heroic audio, exact neutral item drops, and authored full hero-bot animation are not one-to-one. The arena supplies true meshes for siege objectives; their living hit core is smaller than the outer decorative silhouette. No claim has been made of competitive balance or performant public 12-client networking. Full silhouettes, side asymmetry, live patch parity and human play have to be judged in person.

## Regression commands

Standalone geometry/logic proof (JDK17+):

```sh
mkdir -p build/world-proof
javac --release 17 -d build/world-proof src/main/java/dev/deadlockmc/world/{CityLayout,CityBlocks,StreetGraph,Siege}.java qa/world/WorldProof.java
java -cp build/world-proof dev.deadlockmc.world.WorldProof build/world-proof/topdown.png
```

With the integrated Gradle project, run `./gradlew -PworldGameTest runWorldGameTest`. Optional `-PworldLongTest` observes an extended autonomous match; directed objective tests are explicitly separated in the log. This is a true Minecraft Fabric GameTest server. The **test-only** vanilla flat preset explicitly references the production cursed-apple dimension because Mojang's GameTest bootstrap does not discover arbitrary preset dimensions. A GameTest is not a client screenshot, FPS test or real human play session.

The production mid-boss drops three team-contestable crystals. A completed hero heavy melee claims one personal, non-stacking revive credit (saved for this round). The same capture keeps the temporary team regeneration and soul bounty. A protected hero KO consumes the credit, gives no kill bounty and schedules return in 60 ticks; blocked/unsafe return positions fall back to base. An ordinary KO uses the platform respawn schedule rather than a separate bot timer. The optional `./gradlew -PworldGameTest -PworldRejuvTest runWorldGameTest` checks the actual drop, real charged melee, one protected death and the following ordinary death, with directed setup on a disposable test platform.
