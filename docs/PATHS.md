# Paths — configuration reference

A country's founder picks one path. The path's **trunk** grants **buffs** in **tiers**, each
unlocked by an era from `eras.yml`, and its **branches** are skill trees: the country earns a
**path point** at every era, and the leader spends them on nodes, each of which needs the node
before it (see [Branches](#branches)). Everything below lives in `plugins/Countries/paths.yml`
and is applied live with `/country admin reload` — adding, moving or retuning a path never
needs a code change.

Files involved:

| File | Holds |
| --- | --- |
| `paths.yml` | Paths, tiers, buffs, and the path settings block. |
| `lang/paths/<language>.yml` | Every path message shown to players. |
| `lang/paths/<language>.yml` → `prefix` | Chat prefix for those messages. The same file may translate path, tier and ability names by id (`path.<id>…`, `ability.<id>`). |
| `countries.yml` | Per-country `path`, `path-since`, `ability-cooldowns`. |

## File layout

```yaml
settings:
  ...                       # global switches, see below

paths:
  <path-id>:                # lowercase id used in commands
    display: "<red>Path of War</red>"
    description:            # shown by /path list and /path info
      - "<gray>One line of pitch."
    tiers:
      <era-id>:             # an id from eras.yml — this is the milestone
        display: "<gold>Foundation</gold>"
        description:
          - "<gray>What this tier gives, in words."
        effects:
          - type: attribute
            ...
    branches:
      <branch-id>:          # lowercase id
        display: "<red>Vanguard</red>"
        description:
          - "<gray>One line of pitch."
        nodes:
          <node-id>:        # lowercase id used by /path pick, unique in the path
            era: copper-age # the tree row: the node opens at this era
            requires: []    # node ids of this branch, any one of which must be taken; [] = root
            icon: IRON_SWORD # optional: the item drawn on the node in the Branches screen
            display: "<red>Edge</red>"
            description:
              - "<gray>What this node gives."
            effects:
              - type: attribute
                ...
```

A country with era index ≥ the tier's era index has that tier's buffs. Tiers are sorted by
era order automatically, so the key order in the file does not matter. A tier pointing at an
era id that does not exist is skipped with a warning in the server log.

## settings

| Key | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | Master switch. `false` = no buffs, no listeners, no buff task; `/path` answers "disabled". |
| `leader-only` | `true` | Only the leader may run `/path choose`. |
| `allow-change` | `false` | `false` = changing takes a Path Charter; `true` = `/path choose` may switch paths any time. |
| `announce-choice` | `true` | Broadcast the choice server-wide instead of a private confirmation. |
| `announce-unlock` | `true` | Message every online citizen when an ascension unlocks a tier. |
| `points-from` | `copper-age` | The first era that gives a path point; every era after it gives one more. |
| `title-picks` | `5` | Nodes taken in one branch that earn its title. |
| `respec.cost` | `["DIAMOND:8"]` | Items a paid `/path respec` takes from whoever runs it. |
| `respec.cooldown-hours` | `24` | Wait between paid respecs. |
| `effect-interval-ticks` | `40` | How often passive attribute/potion buffs are recomputed. Minimum 1; 20 ticks = 1s. |
| `potion.ambient` | `true` | Passive and ability potions use the "beacon" look. |
| `potion.particles` | `false` | Swirl particles on buffed players. |
| `potion.icon` | `true` | Show the effect icon in the HUD. |
| `underground-y` | `40` | Y level below which the `underground` scope is true. |

Lowering `effect-interval-ticks` makes scope changes (stepping on/off your land) snappier at
a small CPU cost; the value also drives the potion refresh length, so passive potions always
outlive one interval.

## Buff types

Every entry under a tier's `effects` needs a `type` and may carry a `scope` (next section).
Unknown types, attributes, potions, materials or damage causes are skipped with a warning —
the rest of the file still loads.

### `attribute`

```yaml
- type: attribute
  attribute: MAX_HEALTH        # any Bukkit attribute key
  amount: 4.0                  # 4.0 = 2 hearts
  operation: add_number        # add_number | add_scalar | multiply_scalar_1
  scope: own-claims
```

| Field | Default | Notes |
| --- | --- | --- |
| `attribute` | — | Registry key, e.g. `ATTACK_DAMAGE`, `ARMOR`, `MAX_HEALTH`, `ATTACK_SPEED`, `MOVEMENT_SPEED`, `SNEAKING_SPEED`, `KNOCKBACK_RESISTANCE`, `LUCK`, `BLOCK_BREAK_SPEED`. |
| `amount` | `0` | Amount `0` is treated as "no modifier". |
| `operation` | `add_number` | Vanilla semantics: flat, +% of base, ×. |

Applied as *transient* modifiers keyed `countries:path.<attribute>.<operation>`, so nothing is
left behind if the plugin is removed, and a player never accumulates duplicates.

### `potion`

```yaml
- type: potion
  potion: NIGHT_VISION
  amplifier: 0                 # 0 = level I
  scope: night
```

Kept refreshed while the scope holds and removed when it stops. A stronger or longer effect
from another source (a drunk potion, a beacon) is never overwritten.

### `damage`

```yaml
- type: damage
  direction: taken             # taken | dealt
  multiplier: 0.5
  causes: [ENTITY_EXPLOSION, BLOCK_EXPLOSION]   # omit for every cause
  scope: own-claims
```

`taken` scales damage the citizen receives, `dealt` scales damage they deal (melee and their
own projectiles). `causes` takes Bukkit `DamageCause` names.

### `drops`

```yaml
- type: drops
  multiplier: 1.25
  materials: [IRON_ORE, DEEPSLATE_IRON_ORE]     # omit for every block
```

`materials` filters on the **block that was broken**, not on the item dropped. Fractional
bonuses are a chance: `1.25` pays one extra item on roughly a quarter of the drops. Stacks
are never pushed past their maximum size.

### `perk`

```yaml
- type: perk
  perk: vein
  limit: 6
```

Changes what an action does. `chance` (0–1, default 1) is rolled each time.

| Perk | Fields | What it does |
| --- | --- | --- |
| `hit-effect` | `potion`, `amplifier`, `seconds` | A charged melee hit puts the effect on its victim |
| `arrow-effect`, `arrow-rush` | the same | An arrow that hits puts the effect on the victim, or on the shooter |
| `combo` | `limit`, `value` | Every `limit`-th charged hit in a row on one target deals `value` more (0.35 = 35%) |
| `opener` | `value` | A charged hit on a target at full health deals `value` more |
| `shield-bash` | `value` | A melee attacker who hits the raised shield is thrown back at that speed |
| `shield-mark` | `potion`, `amplifier`, `seconds` | Blocking a projectile puts the effect on whoever shot it |
| `last-stand` | `seconds` (cooldown) | A killing blow leaves one heart. Void, `/kill` and a held totem come first |
| `arrow-return` | `chance` | Plain arrows aren't used up, and can't be picked up |
| `sculk-silence` | | Sculk doesn't hear the player |
| `mob-truce` | `value` (max health) | Monsters up to that health don't pick the player by themselves; they still strike back |
| `double-loot` | `chance`, `victims: hostile\|animals` | The creature's plain drops double. Trophies and gear don't |
| `bounty` | `chance` | A killed monster also drops an emerald |
| `free-trade` | `chance` | A villager trade uses no stock |
| `vein` | `limit` | A pickaxe takes that many more touching ores of the kind. Off while sneaking |
| `tree` | `limit` | An axe fells touching logs of a tree with natural leaves. Off while sneaking |
| `tunnel` | | Sneaking, a pickaxe mines plain stone 3×3 |
| `smelt` | | Iron, copper and gold ore drop ingots |
| `ore-sense` | `limit` (range, up to 8), `seconds` | Mining plain stone chimes when a diamond or emerald ore is that near |
| `refund` | `chance` | Placed planks, wooden stairs and slabs, plain stone and glass aren't used up |
| `soft-landing` | | No fall damage |
| `magnet` | | Broken blocks go straight into the inventory |
| `tool-care` | `chance` | Pickaxes, axes, shovels and hoes don't wear |
| `replant` | | A ripe crop is planted again from its own seed |
| `twins` | `chance` | Bred animals have a second young |
| `thrift` | `chance` | Hunger doesn't drop |
| `keep-levels` | `value` | That share of the levels stays after death |
| `quiet-land` | | No natural monsters on the country's land. Ignores scope |
| `intruder-glow` | | Outsiders on the country's land glow, except allies and trusted players. Ignores scope |

`vein`, `tree` and `tunnel` break each block as the player, so claims, tool wear and drops apply as usual.

### `claim-limit`

```yaml
- type: claim-limit
  flat: 4
  per-member: 1
```

Added on top of the era's chunk allowance: `flat + per-member × members`. Country-wide, so it
ignores `scope`. No effect while the allowance is unlimited (`claim.base-limit: 0`).

### `era-cost`

```yaml
- type: era-cost
  multiplier: 0.9              # 10% cheaper
```

Scales every `resource` requirement of the next era — `/country era` shows the discounted
numbers and ascension consumes the discounted amount. Country-wide, so it ignores `scope`.
Each item stays at 1 minimum.

### `ability`

```yaml
- type: ability
  id: warcry                   # /path use warcry
  display: "<dark_red>Warcry</dark_red>"
  target: country              # self | nearby | country
  radius: 24                   # nearby only, in blocks
  cooldown-seconds: 3600
  broadcast: true
  scope: at-war                # conditions the user must satisfy
  effects:
    - potion: STRENGTH
      amplifier: 1
      seconds: 120
```

| `target` | Who gets the potions |
| --- | --- |
| `self` | The player who ran the command. |
| `nearby` | Online citizens of the same country within `radius` (always includes the user). |
| `country` | Every online citizen, anywhere. |

Cooldowns are **per country**, not per player, and are stored in `countries.yml`, so they
survive restarts. Changing a country's path clears them. `broadcast: true` announces the use
server-wide (`ability-broadcast`); recipients other than the user get `ability-received`.

### `intrusion-stealth`

```yaml
- type: intrusion-stealth
  delay-seconds: 20            # the alert waits this long after you step on foreign land
```

Delays the "someone is intruding" alert a citizen of this country sets off on someone else's
land ([raids](CONFIG.md#raids)). Breaking, placing or opening something still alerts at once,
and a breach charge always does. Delays from several tiers add up; the Thief class of the
Skills plugin adds its own. Respects `scope` at the moment the player steps on the land. The
shipped Shadows path gives 20, 45 and 90 seconds over its three tiers.

### `on-kill`

```yaml
- type: on-kill
  potion: STRENGTH
  amplifier: 0
  seconds: 5
  victims: hostile             # any | players | hostile (monsters and players)
```

A potion for the killer, given when the kill lands. A stronger effect already running is kept.

### `standing`

```yaml
- type: standing
  daily-bonus: 1.0             # rating per day on top of rating.gains.daily
  loss-multiplier: 0.75        # every rating loss of a citizen
  treaty-multiplier: 2.0       # the rating a treaty gives the citizens
  floor: 20                    # losses never take a citizen below this; 0 for none
  tier-bonus: 1                # the country's tier counts this much higher for grace and shields
  named-alerts: true           # intrusion alerts on the country's land name the intruder
  scope: at-peace
```

Social rating terms for every citizen. Country-wide: the scope may only use `at-war` and
`at-peace`. A rating already under the floor stays where it is; the floor only stops losses.

### `raid-terms`

```yaml
- type: raid-terms
  shield-multiplier: 1.5       # the shield the land gets after a raid
  enemies-only: true           # only countries at war with this one can raid it
  war-notice-hours: 24         # a war declared on the country starts this much later
  raider-loss-multiplier: 2.0  # rating raiders lose on this country's land
  offer-seconds: 600           # alliance invites and peace offers to or from the country
```

Country-wide, same scope rule as `standing`. **War notice:** `/country war` against such a
country announces the war and stores it as pending; it starts when the notice runs out
(checked every 10 seconds) and peace signed before then calls it off. Pending wars block
alliances between the two and a respec. The longest notice and offer time win; multipliers
multiply.

### `battle-terms`

```yaml
- type: battle-terms
  notice-multiplier: 0.5       # how far ahead the country arranges a battle (battle.notice-hours)
  cooldown-multiplier: 0.5     # the break before it attacks the same defenders (battle.cooldown-hours)
```

Country-wide, same scope rule as `standing`, and only for battles the country starts itself. The
Path of War has it from its first tier (Copper Age): 12 hours each with the shipped `config.yml`.
The defenders' answer with another time keeps the usual notice.

### `alliance`

```yaml
- type: alliance
  chunks-per-ally: 2
  era-cost-per-ally: 0.03      # 3% cheaper per alliance
  max-allies: 3                # alliances counted; 0 for no limit
  share-buffs: true
```

Country-wide. With `share-buffs`, citizens of an allied country standing on this country's land
get this country's buffs whose scope includes `at-peace` (the allied player still needs a path
of their own for buffs to be applied at all).

### More on `ability`

| Field | Default | Meaning |
| --- | --- | --- |
| `include-allies` | `false` | `nearby` and `country` also reach online citizens of allied countries. |
| `shield-hours` | `0` | Closes the country's land for that long, as a raid shield does. Refused while a raid is under way. |
| `restore-rating` | `0` | Gives that much rating to the citizen named in `/path use <id> <player>`. |

`self` abilities cool down per player, so one citizen's Charge never blocks another's; the rest
cool down per country.

## Scopes

Any buff takes `scope`, either one condition or a list — **all** listed conditions must hold:

```yaml
scope: own-claims
scope: [foreign-claims, sneaking]
```

| Condition | True when |
| --- | --- |
| `always` | Always (the default when `scope` is omitted). |
| `own-claims` | Standing on land your country owns. |
| `foreign-claims` | Standing on land owned by any other country. |
| `enemy-claims` | Standing on land owned by a country you are at war with. |
| `any-claims` | Standing on any claimed land. |
| `wilderness` | Standing on unclaimed land. |
| `at-war` | Your country has at least one active war. |
| `at-peace` | Your country has no active wars. |
| `day` / `night` | World time outside / inside 13000–23000. |
| `sneaking` | The player is sneaking. |
| `underground` | Player Y is below `settings.underground-y`. |
| `in-water` | The player is in water. |
| `holding-shield` | A shield in either hand. |
| `holding-sword`, `holding-axe`, `holding-bow`, `holding-crossbow`, `holding-trident` | That weapon in the main hand. |

`claim-limit` and `era-cost` are country-wide and ignore scopes.

## How buffs stack

Buffs from *all* unlocked tiers apply at once; nothing is replaced by a later tier.

| Type | Stacking |
| --- | --- |
| `attribute` | Summed per attribute and operation. |
| `potion` | Strongest amplifier wins. |
| `damage` | Multiplied (0.9 and 0.85 → 0.765). |
| `drops` | Multiplied. |
| `claim-limit` | Summed. |
| `era-cost` | Multiplied. |
| `ability` | Each id is its own ability with its own cooldown. |
| `intrusion-stealth` | Summed. |
| `on-kill` | Strongest amplifier wins. |
| `standing` | Bonuses and tier bonus summed, multipliers multiplied, highest floor wins. |
| `raid-terms` | Multipliers multiplied, longest notice and offer time win. |
| `battle-terms` | Multiplied. |
| `alliance` | Summed per kind. |

Branch nodes the country picked stack with the trunk tiers in exactly the same way.

## Branches

Each branch is a small skill tree. Its nodes sit at eras, the rows of the tree, and list the
nodes they need in `requires`: any one of them must be taken first, and a node with none is the
branch's root. The shipped trees all have the same shape:

```
Copper        Iron         Golden       Diamond       Netherite
            ┌ Tempo ────── Spearhead ── Bloodrush ───┐
Edge ───────┤                                        ├── Charge
            └ Heavy Hand ─ Cleave ───── Battle Fury ─┘
```

A root, two routes of three nodes, and a capstone that either route's last node opens: 8 nodes per
branch, 24 per path.

**Points.** The country earns one path point at `points-from` and one more at every later era, so
ten from Copper to Netherite. Picking a node spends one. Ten points fill a whole branch (eight)
and start another, or take a route in each of two branches and their capstones.

The leader (anyone, with `leader-only: false`) takes a node with `/path pick <node>` or the
Branches screen of the Charter Hall (Paths → your path → Branches), which draws each branch as a
tree growing from left to right by era and scrolls (wheel or W / S) between branches. A pick needs:

- the node's era reached;
- the node not taken yet;
- a root, or one of the nodes in its `requires` taken;
- a point left.

A node at an era the country has fallen below (an admin `setera` back) stays stored but grants
nothing until the era is reached again; it still counts as spent.

**Respec.** `/path respec` clears every node and gives the points back. It is free once after
each tree row (an era some node sits at) the country reaches; otherwise it costs `respec.cost`
and waits `respec.cooldown-hours`. Never while the country is at war or a war on it is pending.
Changing the path clears the nodes and the free respec. It takes a Path Charter (UCUCraft Items, `path-charter` in config.yml), which the leader uses twice within ten seconds; sneaking, it only gives the branch picks back. It is refused at war, with a war pending and during a raid. `allow-change: true` makes changing free.

**Title.** `title-picks` nodes in one branch show that branch as the country's title in
`/path`, `/path tree` and when it is earned (a server-wide message).

**Notices.** When an ascension earns a point, the leader is told to spend it and the citizens
that one is waiting; a leader who logs in with points to spend is reminded.

**The menu** draws a line between nodes only when the parent sits in the row just before the
child, which is how the shipped trees are built. A row may hold any number of nodes in a branch;
two fit the screen best.

**Before the trees.** Countries saved with the old picks (`path-picks`, one branch per milestone)
are moved onto the trees on the first start: each pick becomes the branch's node at that era,
root and first route first. A pick whose parent wasn't taken is dropped, and the country then gets
its free respec back. The log says how many countries were moved.

So a "+4 chunks" tier followed by a "+6 chunks" tier yields +10, and the tier text should say
"+6 **more** chunks" to stay honest.

## Recipes

**Add a path.** Copy an existing block under `paths`, change the id, `display` and tier
contents, `/country admin reload`. It shows up in `/path list` immediately.

```yaml
  faith:
    display: "<light_purple>Path of Faith</light_purple>"
    description:
      - "<gray>Slow to fight, hard to break."
    tiers:
      copper-age:
        display: "<gold>Foundation</gold>"
        description:
          - "<gray>Regeneration on your own land"
        effects:
          - type: potion
            potion: REGENERATION
            amplifier: 0
            scope: own-claims
```

**Move a milestone.** Rename the tier key: `gold-age:` → `iron-age:`. Countries already past
that era get the tier at once.

**Change the cadence.** The shipped ladder unlocks on `copper-age`, `gold-age`,
`netherite-age`, the third, seventh and twelfth eras. For a tier per era, give each path a tier for every era
id; for two milestones only, delete one tier from each path.

**Retune.** Every number — `amount`, `multiplier`, `flat`, `per-member`, `radius`,
`cooldown-seconds`, `seconds`, `amplifier` — is a plain edit plus a reload.

**Turn paths off.** `settings.enabled: false`. Countries keep their stored path but get no
buffs, and `/path` reports that paths are disabled.

**Let countries switch paths for free.** `settings.allow-change: true`.

**Translate.** Copy `lang/paths/en.yml` to `lang/paths/<language>.yml` and set `language` in
`config.yml`. Path and tier `display`/`description` text stays in `paths.yml` (same convention
as era displays in `eras.yml`).

## Commands and permissions

| Command | Who |
| --- | --- |
| `/path`, `/path list`, `/path info <path>` | Anyone (`/country path ...` is the same). |
| `/path choose <path>` | Leader, unless `settings.leader-only: false`. |
| `/path use <ability> [player]` | Any citizen of the country. |
| `/path pick <node>`, `/path respec` | Leader, unless `settings.leader-only: false`. |
| `/path tree [country]` | Anyone. |
| `/country admin setpick <country> <node> [off]`, `setpick <country> clear` | `ucucraft.countries.admin.setpath` — adds or removes nodes without the rules. |
| `/country admin pathinfo <country>` | `ucucraft.countries.admin.setpath` — picks, extra chunks, era cost factor, war notice, shield factor, standing, pending wars. |
| `/country admin setpath <country> <path\|none>` | `ucucraft.countries.admin.setpath` |
| `/country admin reload` | `ucucraft.countries.admin.reload` — re-reads `eras.yml`, `paths.yml` and all language files. |

Country names with spaces work in every command and tab-complete word by word.

## Storage

```yaml
countries:
  mali nalisniki:
    ...
    path: war
    path-since: 1785938504802
    path-nodes: [edge, tempo, heavy-hand]   # in the order they were taken
    path-respec-free-used: 4     # era index of the tree row whose free respec was spent
    path-respec-at: 1785939001233
    pending-wars:
      <other-country-uuid>: 1785990000000   # when a war under notice starts
    ability-cooldowns:
      warcry: 1785939001233
```

`path` is absent for a country that has not chosen — that is the default state for every new
country; no path is ever assigned automatically.

## Gotchas

- Tier keys must match era ids in `eras.yml` exactly (`gold-age`, not `golden-age`).
- Attribute and potion names are registry keys: `MAX_HEALTH` (not `GENERIC_MAX_HEALTH`),
  `HASTE` (not `FAST_DIGGING`), `STRENGTH` (not `INCREASE_DAMAGE`).
- The unlock announcement fires on a real ascension (`/country era advance` or an automatic
  one), not on `/country admin setera`.
- A `MAX_HEALTH` buff scoped to your own land drops the extra hearts the moment a player
  steps off it — expected, and the reason to keep such buffs modest.
- Warnings from a bad entry appear once at startup or reload in the server log, prefixed
  `[Countries]`; the rest of `paths.yml` still loads.
