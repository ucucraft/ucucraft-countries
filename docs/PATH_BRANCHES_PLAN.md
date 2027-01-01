# Path branches: plan

Status: built 2026-12-19, then redesigned on 2026-12-22. Each branch is now a skill tree (a root, two routes and a capstone), with a path point for every era from Copper to Netherite; see [PATHS.md](PATHS.md#the-tree). On 2027-01-01 the three trees of a path were joined into one. The grid and the capstone rule below are history. Today's reference is [PATHS.md](PATHS.md); this
page keeps the reasoning for turning paths from a line into a tree.

## The problem

A country's leader picks one of five paths once, and every citizen then gets the same three tiers
at the Copper, Golden and Netherite Ages. Two War countries end up identical, nobody makes a choice
after founding day, and the only thing between tiers is waiting for the next era.

## The shape

A path becomes a **trunk** with **three branches**, and the leader builds the country's way
through them.

- **Trunk** — what every country on the path shares: one small buff at Copper, Golden and
  Netherite, plus the path's big country ability (Warcry, Veil, Foundry, Caravan, Concord). This is
  today's path, slimmed down.
- **Branches** — three directions per path. A branch has one node per milestone, and at every
  milestone the leader picks **one node from any branch**. The node's buffs go to every citizen,
  or to the country itself (chunks, era costs), like today's tiers.
- **Milestones** — five eras instead of three: Copper (3rd era), Iron (5th), Golden (7th),
  Diamond (10th), Netherite (12th). Reaching the era opens the pick.
- **Capstone** — the Netherite node of a branch needs at least **two of the four earlier picks** in
  that branch. Four picks always leave at least one branch with two, so every country can reach a
  capstone; a country that spreads across all three branches has fewer capstones to choose from.
- **Title** — four or five picks in one branch shows that branch's name with the country: on the
  map, in `/country info` and in the tab list, for example `Kryvyi Rih · Vanguard`. Cosmetic only.

Three branches and five milestones give 3⁵ = 243 builds per path, fewer once the capstone rule
applies, so two War countries are unlikely to match. The menu shows the whole tree as a 3 × 5 grid.

```
                 Copper     Iron      Golden    Diamond   Netherite
Trunk            ●─────────────────────●─────────────────────●
Vanguard         ○ ──────── ○ ──────── ○ ──────── ○ ──────── ◆
Bulwark          ○ ──────── ○ ──────── ○ ──────── ○ ──────── ◆
Skirmisher       ○ ──────── ○ ──────── ○ ──────── ○ ──────── ◆
                 pick one   pick one   pick one   pick one   pick one (needs 2 earlier in its row)
```

Who picks follows `settings.leader-only`, as `/path choose` does today. Citizens see the tree and
the open picks, and get a message when the leader picks.

## Changing picks

- `/path respec` clears all of the country's branch picks; the path itself stays
  (`settings.allow-change` still decides that).
- Free once after each milestone the country opens. Otherwise it costs `respec.cost` (default 8
  diamonds, paid by whoever runs it) and has a `respec.cooldown-hours` (default 24) cooldown.
- No respec while the country is at war.
- A new country that is already past several milestones makes all of its open picks at once.
- Changing the path (where allowed) clears the picks and refunds the free respec.

## The trees

Numbers are starting values to tune in `paths.yml`, like everything else today. As a rule, one
branch node is worth about half of a current tier. A Netherite country ends up about as strong as
today's, but concentrated in one direction instead of spread thin.

### War — "hit harder, hold your land longer"

Trunk: Copper +2 armor on own land · Golden −50% explosion damage on own land · Netherite **Warcry** (country, at war).

| Branch | Copper | Iron | Golden | Diamond | Netherite |
|---|---|---|---|---|---|
| **Vanguard** (melee) | +1 attack damage | +0.4 attack speed | +10% melee damage on enemy land | Strength I for 5 s after a kill | **Charge**: Speed II + Strength I, 15 s (self, 4 min) |
| **Bulwark** (defence) | +2 hearts on own land | −10% damage taken with a shield | +20% knockback resistance | −15% damage taken on own land | **Hold the line**: Resistance II to citizens within 12 blocks, 15 s (10 min) |
| **Skirmisher** (ranged) | +10% projectile damage | +0.01 speed | +15% projectile damage at war | **Rally**: Strength I + Speed I to citizens within 24 blocks, 60 s (5 min, at war) | **Hunt**: Speed II + Jump Boost I, 20 s (self, 3 min) |

### Shadows — "fastest in the dark, deadliest on foreign soil"

Trunk: Copper intrusion alerts wait 20 s · Golden Night Vision at night · Netherite **Veil** (nearby).

| Branch | Copper | Iron | Golden | Diamond | Netherite |
|---|---|---|---|---|---|
| **Infiltrator** (stealth) | +0.3 sneaking speed | Alerts wait 25 s longer | +3 safe fall distance | Alerts wait 30 s longer | **Ghost**: invisible while sneaking on foreign land |
| **Cutthroat** (ambush) | +10% damage at night | +15% damage on enemy land | +0.4 attack speed while sneaking | Invisibility for 3 s after a kill | **Ambush**: Strength II, 6 s (self, 2 min) |
| **Smuggler** (sea) | Faster swimming at night | +2 oxygen (longer breath) | Dolphin's Grace in water | +1 luck on foreign land | **Riptide run**: Dolphin's Grace + Invisibility, 60 s (self, 10 min) |

### Industry — "more output per swing, cheaper ascensions"

Trunk: Copper Haste I on own land · Golden era costs −10% · Netherite **Foundry** (country).

| Branch | Copper | Iron | Golden | Diamond | Netherite |
|---|---|---|---|---|---|
| **Delver** (mining) | +25% ore yield | Haste II underground | +0.5 mining efficiency | Night Vision underground | **Deep vein**: +25% more ore yield, Haste III underground |
| **Builder** (building) | +1 block reach | +0.5 step height | +25% block break speed on own land | +3 safe fall distance | **Scaffold**: +2 more block reach, Haste II on own land |
| **Harvester** (farms, wood, fish) | +25% crop yield | +25% log yield | +1 luck (fishing loot) | Era costs −10% | **Feast**: Saturation + Regeneration to citizens within 16 blocks, 30 s (15 min) |

### Trade — "the widest borders and the fattest caravans"

Trunk: Copper +4 chunks, +1 per member · Golden era costs −10% · Netherite **Caravan** (country).

| Branch | Copper | Iron | Golden | Diamond | Netherite |
|---|---|---|---|---|---|
| **Settler** (land) | +4 chunks, +1 per member | +2 hearts in the wilderness | +6 more chunks, +1 more per member | +0.02 speed in the wilderness | **Charter**: +12 more chunks, +2 more per member |
| **Merchant** (villagers) | +1 luck | Hero of the Village I on own land | Era costs −10% | Hero of the Village II everywhere | **Market day**: Hero of the Village III to citizens within 24 blocks, 10 min (30 min) |
| **Navigator** (sea) | Faster swimming | +3 oxygen | Dolphin's Grace in water | Conduit Power in water | **Fair winds**: Dolphin's Grace + Speed II for every online citizen, 5 min (30 min) |

### Diplomacy — "a nation that wins by being hard to fight and easy to befriend"

Diplomacy works on other countries, not on bodies: social rating, alliances, raid shields and wars.
None of today's buff types reach those (they all change a player's body), so this tree needs the
new `standing`, `raid-terms` and `alliance` types below.

Trunk: Copper +1 rating per day at peace · Golden treaties give double rating · Netherite **Concord** (country and allies, at peace).

| Branch | Copper | Iron | Golden | Diamond | Netherite |
|---|---|---|---|---|---|
| **Envoy** (alliances) | +2 chunks per alliance (up to 3) | Alliance invites and peace offers last 10 min instead of 60 s | Allied citizens on your land get your at-peace buffs | Each alliance makes era costs −3% (up to 3) | **Summit**: Regeneration I + Hero of the Village I for every online citizen of yours and of your allies, 5 min (30 min) |
| **Neutral** (protection) | Raid shields last 50% longer | A war declared on you starts after 12 h notice | While at peace, only countries at war with you can raid you | War notice 24 h, and rating losses for raiding you double | **Sanctuary**: close your land for 2 h, even with citizens online (3 days, at peace) |
| **Herald** (reputation) | Your citizens lose 25% less rating | Intrusion alerts on your land name the intruder | Your citizens' rating never drops below Suspicious (20) | Your rating tier counts one higher for grace and shields | **Amnesty**: restore 15 rating to one citizen (7 days) |

## What the engine needs

Most nodes use today's buff types (attribute, potion, damage, drops, claim-limit, era-cost,
intrusion-stealth, ability). Newer vanilla attributes already work through `attribute`:
`WATER_MOVEMENT_EFFICIENCY`, `OXYGEN_BONUS`, `MINING_EFFICIENCY`, `BLOCK_INTERACTION_RANGE`,
`STEP_HEIGHT`, `SAFE_FALL_DISTANCE`, `JUMP_STRENGTH`. New pieces:

1. **`branches` in `paths.yml`.** Each path keeps `tiers` (now the trunk, so old files keep
   working) and gains `branches: <id>: { display, description, nodes: { <era-id>: { display,
   description, effects } } }`. `settings.milestones` lists the milestone eras,
   `settings.capstone-requires` (default 2) the capstone rule, `settings.respec` the cost and
   cooldown.
2. **Country picks** in `countries.yml`, next to `path`: `path-picks: { <era-id>: <branch-id> }`,
   `path-respec-free: <era-index>`, `path-respec-at: <millis>`. `PathManager.active()` merges the
   trunk tiers with the picked nodes.
3. **Per-player cooldowns for `self` abilities.** A country cooldown on Charge would let one
   citizen block everyone else's; `nearby` and `country` abilities keep the country cooldown.
4. **`on-kill`** effect: `potion`, `amplifier`, `seconds`, `victims: any|players|hostile`.
5. **New scopes:** `in-water`, `holding-shield`, `holding: [sword, axe, bow, crossbow, trident]`.
6. **Diplomacy types**, all country-wide:
   - `standing`: `daily-bonus`, `loss-multiplier`, `treaty-multiplier`, `floor`, `tier-bonus`, `named-alerts` (hooks `rating`).
   - `raid-terms`: `shield-multiplier`, `exempt: [neutral]`, `war-notice-hours`, `raider-loss-multiplier`, `offer-seconds` (hooks `raid` and `diplomacy`; war notice is new: a declared war is pending until the notice runs out, and peace can still be signed meanwhile).
   - `alliance`: `chunks-per-ally`, `era-cost-per-ally`, `max-allies-counted`, `share-buffs: at-peace` (allied citizens on your land get your buffs with that scope).
   - Ability actions beyond potions: `shield-hours` (close the land) and `restore-rating` (one citizen, chosen by name), and `include-allies: true` for potion abilities.
7. **Menu and commands:** `/path` opens the tree (a six-row chest: trunk on top, one row per
   branch, a column per milestone; picked nodes glint, open ones are coloured, locked ones grey,
   a capstone the country can't take says what it needs). `/path pick <era> <branch>` with a
   confirm click, `/path respec`, `/path tree [country]` to look at another country's build.
8. **Titles:** the branch title in `/country info`, on the Dynmap label and as a
   `%countries_path_title%` placeholder for the tab list.

## Migration

Existing countries keep their path. Today's tiers become the trunk plus the branches above, so
on upgrade a country past the Copper Age has open picks and none made yet. Leaders get "Your
country has N path picks to make" on login, and the menu opens on `/path`. Citizens keep the
trunk buffs meanwhile.

## Interplay

- **Skills classes** stay separate: a class is a player's profession, a branch is the country's
  direction. They stack where they meet (a Thief in an Infiltrator country delays alerts with both);
  the raid config's maximum alert delay caps the total.
- **Wars:** branch buffs use the same scopes as today, so at-war and enemy-land nodes only matter in
  a war.
- **Wiki:** a Paths page with one tree per path, generated from `paths.yml` like the era ladder.
