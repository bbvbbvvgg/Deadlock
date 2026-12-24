# Curiosity shop: alpha implementation

**Target:** the normal 6v6 Curiosity Shop, not the Holiday Broker, Street Brawl, or a vanilla inventory. All catalog facts are an offline projection of the public, versioned [upgrade definitions at build 6956](https://api.deadlock-api.com/v1/assets/items/by-type/upgrade?language=english&client_version=6956), checked 2026-12-24. No network request happens at runtime; original icons, meshes, text, sounds and music are not included. The [client-version list](https://api.deadlock-api.com/v1/assets/client-versions) and [normal shop roster](https://deadlock.wiki/Items) were checked independently. The [seasonal Broker event](https://store.steampowered.com/news/app/1422450/view/675140507765047883) has a different free timing/inventory system, not an ordinary row in this store.

## Play

- Join a live match, return to a friendly open store, then press **B** or type `/dlshop`. You may browse from the battlefield but the server rejects trading away from a store. Purchasing is only available to participants; ordinary survival is not modified.
- Click a category and item, then **buy**. Search and scroll the list. The **owned** filter and bottom inventory strip select a purchased item. The right panel explains its category, sourced innate numbers, component costs, and implemented active action.
- The first four acquired active items use **Z, C, N, M**, all remappable. The HUD shows the keys and remaining cooldown. Command equivalents: `/dlshop buy extended_magazine`, `/dlshop sell Titanic Magazine`, `/dlshop use cold_front`. Participants have no permission bypass; every action is validated server-side.
- A walker kill unlocks a slot for the attacking side: nine base, three objective slots maximum; at most four active items. See [Valve's rule change](https://forums.playdeadlock.com/threads/11-21-2025-update.90383/).
- Price is recomputed by the server, not sent by the client. A 1,600 Titanic Magazine costs 800 more when upgrading a held 800 Extended Magazine. Recipes can contain multiple children or receive credit for earlier transitive ingredients. Full inventory can still upgrade in-place. Duplicate items, a fifth active, and insufficient wallets are refused atomically.
- Selling during the original shopping visit can refund the amount spent. After leaving, sale value is half. If a previously discounted component is upgraded, instant resale cannot mint money. Refunds do not count as new earnings or grant hero points. Reselling and immediately buying a cooldown item does not reset its timer.
- Flat Deadlock health/damage is converted at 40 source HP = 1 Minecraft HP. Percentage stat fields are fractions through the shared `StatsProvider`. Investment bonuses are recalculated from *currently owned* weapon/spirit/vitality item values rather than lifetime spending. See [investment thresholds](https://deadlock.wiki/Items#Investment_bonuses).
- Normal shop inventory and cooldowns persist in arena world data keyed by match-round id and actor UUID. Death/respawn keeps a build; a fresh round starts empty. Short-lived combat effects and queued ticks are not serialized over a server process restart.

## Coverage, not a parity claim

| Category | T1 / 800 | T2 / 1600 | T3 / 3200 | T4 / 6400 |
|---|---:|---:|---:|---:|
| Weapon | 7 | 16 | 19 | 11 |
| Vitality | 8 | 15 | 14 | 17 |
| Spirit | 8 | 12 | 13 | 16 |
| Total | 23 | 43 | 46 | 44 |

156 purchasable catalog entries; 61 recipes with components; 44 active entries. Purchasing any entry changes its category investment. Common innate fields modify underlying hero/weapon/movement stats through shared services; not every special conditional effect or imbue maps 1:1 to Valve's implementation. Source fields are displayed for reference even where an external consumer does not yet support them. The 156 icons are a category-colored, authored engraved-pixel atlas, not ripped Valve icons.

Active implementations are Minecraft-scale adaptations, not replays of Valve physics. For example, Cold Front deals an area spirit hit and slow, Arctic Blast adds a freeze, Slowing Hex locks dash, Knockdown resolves after a delay, Warp Stone checks collision along its destination, Grit applies a barrier, Guardian Ward can protect another hero, Healing Rite heals over time, Dispel Magic clears negative statuses and heals, and Refresher goes through the hero cooldown service. Some cast shapes, buff visuals, channel/pull movement, particle timing, stacking rules and damage formulas are simplified. Untested in-game combinations are not implied by the unit tests.

In this checkpoint **41 of 44** active entries have an activation handler. Three entries explicitly decline activation rather than fake it: Echo Shard, Restorative Locket, Cultist Sacrifice. Golden Goose Egg grows by 80 souls per live minute above 400; successfully channeling the hatch consumes the item, credits the wallet, and permanently grants a boon per 80 earned. The ten reward types and hatch-time tier breakpoints follow the [published reward table](https://deadlock.wiki/Golden_Goose_Egg#Buffs_Granted); a personal weighted 20-ticket bag approximates the distribution; it is not Valve’s RNG. Egg life, the deck and earned bonuses are saved per round. Their inventory/investment/innate portions remain available. Unique passive support is incomplete: hit hooks implement representative healing shots, headshots, range bonuses, melee lifesteal/spirit strikes, chain hits, debuffs and silences; other unique passives need additional tracked events (casts, parry, dash-jump, assists, etc.).

## Verification

- The independent Java 17-compatible purchase kernel successfully purchased all 156 items, using all 61 recipes.
- Fifteen JUnit tests cover per-attacker exposure, rolling spirit-burn thresholds, independent debuff expiries, egg payouts/tiers/weights, bounds, ordering, item IDs, storefront validity, insufficient funds, full inventory upgrades, active limits, cooldown carry, component discounts, selling/round restoration and investment recomputation.
- The complete client/server module was independently compiled with actual named Minecraft 1.20.1/Yarn build.10, remapped Fabric API 0.92.2, Fabric Loader 0.16.10, and Mojang's dependencies (`javac --release 17`). This is not a claim that every effect was played or every final mod integration passed.
- Rebuild the numbers with `python3 scripts/import_item_catalog.py`; keep the pinned build or re-audit normal versus festival membership before changing it. The icon generator `python3 scripts/draw_shop_icons.py` has no external data dependencies.
