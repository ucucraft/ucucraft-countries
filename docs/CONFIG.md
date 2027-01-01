# `config.yml` — configuration reference

Everything the country layer itself reads. Era progression lives in `eras.yml` (documented by
its own header comments) and paths in `paths.yml` ([PATHS.md](PATHS.md)); message texts live in
the language files.

| File | Holds |
| --- | --- |
| `config.yml` | Everything on this page. |
| `eras.yml` | The era ladder, requirements, material gating, per-era chunk limits. |
| `paths.yml` | Paths, tiers, buffs — see [PATHS.md](PATHS.md). |
| `lang/<language>.yml` | Country, claim, diplomacy and title texts. |
| `lang/eras/<language>.yml` | Era, vault and admin texts. |
| `lang/paths/<language>.yml` | Path and ability texts. |

Keys added by a newer plugin version are merged into an existing `config.yml` on startup, so
upgrading never loses comments-free defaults. Missing keys always fall back to the defaults
listed below.

`/country admin reload` re-reads `config.yml`, `eras.yml`, `paths.yml` and every language file.
Raid, breach and rating settings reload too, including the breach recipe. Values read once at startup need a **restart**: the invite sweep interval, the dynmap update
interval, the path buff interval, and whether the PlaceholderAPI / dynmap / Titles hooks are
registered at all.

## Language

```yaml
language: en
```

| Key | Default | Meaning |
| --- | --- | --- |
| `language` | `en` | Which `lang/<language>.yml` (and `lang/eras/`, `lang/paths/`) to load: `en` or `uk` ship. A language the plugin does not bundle falls back to English for missing keys. |

Chat prefixes are the `prefix` key at the top of each language file (an empty string means
none). They apply to `send`/`broadcast` messages, not to list headers and info lines, so
tables stay clean. Language files may also translate era, path, rank and rating tier names
by id; see [README.md](README.md#messages).

## Country names and membership

```yaml
country:
  name-min-length: 3
  name-max-length: 32
  name-pattern: "^(?:[A-Za-z0-9_ АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]*[A-Za-zАБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]['’ʼ](?=[A-Za-zАБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]))*[A-Za-z0-9_ АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]+$"
```

| Key | Default | Meaning |
| --- | --- | --- |
| `country.name-min-length` | `3` | Rejected below this with `name-too-short`. |
| `country.name-max-length` | `32` | Rejected above this with `name-too-long`. |
| `country.name-pattern` | Latin and Ukrainian letters, digits, `_`, space, and an apostrophe between two letters | Java regex the whole name must match. The space is what allows multi-word names; drop it from both character classes to force single words. The apostrophes `'`, `’` and `ʼ` count as one character when names are compared. Configs still holding the old `^[A-Za-z0-9_ ]+$` (or a max length of `24`) are moved to the new defaults on startup. |

Names are unique case-insensitively. Multi-word names work in every command and tab-complete
word by word; quotes (`/country info "Mali Nalisniki"`) are accepted but not required.

## Ranks

```yaml
ranks:
  - id: leader
    display: "<gold>Leader</gold>"
  - id: noble
    display: "<light_purple>Noble</light_purple>"
    permissions: [invite, kick, promote, claim, withdraw]
  - id: citizen
    display: "<aqua>Citizen</aqua>"
    permissions: [invite]
  - id: rookie
    display: "<gray>Rookie</gray>"
    permissions: []
```

The list runs from the top of the hierarchy down. The first rank is the leader's alone and has
every permission whatever it lists; new members join at the last rank. At least two ranks are
needed, otherwise a plain leader/member pair is used.

| Permission | Allows |
| --- | --- |
| `invite` | `/country invite`. |
| `kick` | `/country kick` on citizens ranked below. |
| `promote` | `/country promote` / `demote` on citizens ranked below, up to one rank under your own. |
| `claim` | `/country claim` / `unclaim` and the land office map. |
| `withdraw` | Taking items out of the vault. Per-member access from `/country vault trust` still applies on top. |

Diplomacy, era advancement, renaming, the flag and disbanding stay with the leader. A member
whose stored rank was removed from the list falls back to the last rank. Members of countries
created before ranks existed start at the last rank; promote them to restore any rights they had
through the old `country.invite-leader-only` or `claim.leader-only` switches, which are no longer read.

## Invites

```yaml
invite:
  duration-seconds: 60
  sweep-seconds: 20
```

| Key | Default | Meaning |
| --- | --- | --- |
| `invite.duration-seconds` | `60` | How long `/accept <player>` stays possible. |
| `invite.sweep-seconds` | `20` | How often expired invites and diplomacy offers are purged. Restart to change. |

Invites live in memory only — a restart drops them.

## Diplomacy

```yaml
diplomacy:
  invite-duration-seconds: 60
```

| Key | Default | Meaning |
| --- | --- | --- |
| `diplomacy.invite-duration-seconds` | `60` | Lifetime of a pending alliance invite or peace offer. |

Wars and alliances themselves are permanent until `/country peace` or `/country ally disband`.
Allies can't declare war on each other: the alliance has to end first. Named alliances and what allies may do
on your land are under [Alliances](#alliances).

## Announcements

```yaml
announce:
  created: true
  disbanded: true
  renamed: true
  alliance: true
  war: true
  peace: true
```

Each flag switches one server-wide broadcast. Setting it to `false` does not silence the
event — the acting player still gets a private confirmation instead.

Era ascension broadcasts are separate (`settings.broadcast` in `eras.yml`), as are path
choice and ability broadcasts (`settings.announce-choice` in `paths.yml`, `broadcast` per
ability).

## Country list

```yaml
list:
  page-size: 10
```

| Key | Default | Meaning |
| --- | --- | --- |
| `list.page-size` | `10` | Entries per page in `/country list`, also used for `/country era list`. |

## Vault

```yaml
vault:
  pages: 3
  rows: 5
```

| Key | Default | Meaning |
| --- | --- | --- |
| `vault.pages` | `3` | Vault pages per country. Minimum 1. |
| `vault.rows` | `5` | Content rows per page, clamped to 1–5; a navigation row is added below them. |

Total slots are `pages × rows × 9`. **Shrinking either value drops the items stored in the
slots that disappear** — increase freely, decrease only on an empty vault.

The vault is what era `resource` requirements are paid from, and path `era-cost` buffs
discount those requirements.

## Land claims

```yaml
claim:
  base-limit: 16
  per-member-bonus: 4
  remote-radius: 7
  require-adjacent: true
  disabled-worlds: []
```

| Key | Default | Meaning |
| --- | --- | --- |
| `claim.base-limit` | `16` | Fallback chunk allowance. `0` or less = unlimited. |
| `claim.per-member-bonus` | `4` | Fallback extra chunks per member. |
| `claim.full-members` | `10` | Members who bring the era's full `additional-chunks-per-player`. Each one past this brings one chunk less, but at least one. |
| `border-stone.item`, `chunks` | `border_stone`, `1` | The UCUCraft Items item that raises a country's limit for good, and by how much. |
| `border-stone.per-era`, `max` | `2`, `24` | Stones a country may set: this many for every era reached, up to the maximum. Saved as `border-stones` in `countries.yml`. |
| `path-charter.item` | `path_charter` | The item that clears a country's path. See [PATHS.md](PATHS.md). |
| `claim.remote-radius` | `7` | How many chunks from where you stand the land office map (and `/country claim <x> <z>`) may reach. |
| `claim.require-adjacent` | `true` | Every claim after the first must touch land you already own, and no release may cut the homeland, an outpost or alliance land in two. |
| `claim.disabled-worlds` | `[]` | World names where claiming is refused. |

**Allowance formula.** The era wins when it defines a limit:

```
era.base-chunk-limit >= 0  ->  era.base-chunk-limit + era.additional-chunks-per-player × members (one less each past claim.full-members)
otherwise                  ->  claim.base-limit      + claim.per-member-bonus          × members
plus the path claim-limit buffs (flat + per-member × members)
```

A base of `0` on either side means unlimited, and then path bonuses no longer matter. The
shipped `eras.yml` defines a limit for every era, so the `claim.*` numbers act as a safety net
for eras that leave `base-chunk-limit: -1`.

### Protection

These switches say what claimed land is protected from while it is **closed**. Land opens to
raids while its citizens are around; see [Raids](#raids) for what outsiders may do then.

```yaml
claim:
  protection:
    enabled: true
    build: true
    containers: true
    buckets: true
    explosions: true
    fire: true
    mob-griefing: true
```

| Key | Default | Blocks outsiders from |
| --- | --- | --- |
| `protection.enabled` | `true` | Master switch for everything below. |
| `protection.build` | `true` | Breaking/placing blocks, and breaking paintings, item frames and armor stands. |
| `protection.containers` | `true` | Opening containers and using doors, trapdoors, gates, buttons, plates, levers. |
| `protection.buckets` | `true` | Placing or collecting water and lava. |
| `protection.explosions` | `true` | Any explosion damaging claimed blocks (creepers, TNT, beds). |
| `protection.fire` | `true` | Igniting, burning and fire spreading onto claimed land. |
| `protection.mob-griefing` | `true` | Mobs changing claimed blocks (endermen, ravagers, sheep). |

Members of the owning country are never restricted, and `ucucraft.countries.admin.bypassclaim`
(op by default) ignores protection entirely. Explosions, fire and mob griefing are blocked on
claimed land regardless of who triggered them.

### PvP

```yaml
claim:
  protection:
    pvp:
      enabled: true
      mode: war-only
      friendly-fire: false
```

| Key | Default | Meaning |
| --- | --- | --- |
| `pvp.enabled` | `true` | `false` = claims never restrict PvP. |
| `pvp.mode` | `war-only` | `war-only` — only countries at war may fight on claimed land; `always-blocked` — no PvP on claimed land; `always-allowed` — claims never block PvP. |
| `pvp.friendly-fire` | `false` | Whether members of the same country may fight on their own land. |

Only the **defender's** chunk matters, and unclaimed land is never restricted. Path `damage`
buffs apply on top of whatever survives these rules.

## Outposts

```yaml
outposts:
  enabled: true
  min-distance: 6
  by-era:
    iron-age: {count: 1, chunks: 9}
    gold-age: {count: 2, chunks: 20}
    gunpowder-age: {count: 3, chunks: 32}
    diamond-age: {count: 3, chunks: 45}
    netherite-age: {count: 4, chunks: 64}
```

| Key | Default | Meaning |
| --- | --- | --- |
| `outposts.enabled` | `true` | Whether claims away from the homeland may found outposts. Off, such claims fail as "must touch your land". |
| `outposts.min-distance` | `6` | Fewest chunks (the larger of the x and z gaps) between a new outpost and the nearest homeland chunk. |
| `outposts.by-era.<era>.count` | see above | Separate outposts a country may hold from that era on. The highest listed era the country has reached applies; before the first, none. |
| `outposts.by-era.<era>.chunks` | see above | Chunks all its outposts may hold between them. Separate from the homeland allowance in [Land claims](#land-claims). |

Outposts only exist with `claim.require-adjacent: true`; without it every claim counts as homeland.
A claim touching the homeland is homeland, one touching an outpost grows that outpost, and one
touching neither founds a new outpost. Releasing chunks can split an outpost in two; that counts as
two outposts for the next new one.

## Alliances

```yaml
alliances:
  default-access: build
  name-max-length: 24
  invite-seconds: 300
  land:
    enabled: true
    chunks-per-member: 6
    min-members: 2
```

| Key | Default | Meaning |
| --- | --- | --- |
| `alliances.default-access` | `build` | What an ally's citizens may do on a country's land until its leader sets a level with `/country ally access`: `none`, `doors` (doors, trapdoors, gates, buttons, levers), `build` (doors, blocks, buckets, frames and stands) or `containers` (build and chests). |
| `alliances.name-max-length` | `24` | Longest named-alliance name. The minimum length and allowed letters are the country ones (`country.name-*`). |
| `alliances.invite-seconds` | `300` | How long an invitation into a named alliance stays open. Memory-only. |
| `alliances.land.enabled` | `true` | Whether named alliances may hold common land. |
| `alliances.land.chunks-per-member` | `6` | Common chunks an alliance may hold per member country. |
| `alliances.land.min-members` | `2` | Members an alliance needs before it may claim. |

Alliance land is protected like closed country land at all times: only citizens of member countries
may build or open containers, it never opens to raids, and breach charges, explosions, fire and mob
griefing leave it alone. PvP on it follows `claim.protection.pvp`. A setting of the same level as
`default-access` is stored as "default", so changing `default-access` later moves those allies too.

## Raids

Land is **closed** (the protection above applies in full) unless it is **open**. It opens while
at least `defenders.min` citizens who aren't AFK stand on it or within `defenders.radius-chunks`
chunks of its nearest claimed chunk, and stays open for `linger-seconds` after the last of them
leaves, logs out or goes AFK. Outsiders may raid open land within the `allow` switches. Allies
standing on the land don't open it.

```yaml
raid:
  enabled: true
  defenders:
    min: 1
    radius-chunks: 7
  linger-seconds: 300
  break-speed: 0.33
  exempt: [ally]
  allow:
    break: true
    place: true
    containers: false
    break-containers: false
    doors: true
    buckets: false
    fire: false
    explosions: false
    entities: true
  alerts:
    cooldown-seconds: 180
    sound: "minecraft:block.bell.use"
    volume: 1.0
    state-changes: true
    boss-bar: true
  afk:
    minutes: 5
    use-afk-plugins: true
  grace:
    hours: 24
    ends-on-raid: true
  shield:
    hours: 2
  restore:
    enabled: true
    delay-minutes: 30
    blocks-per-tick: 8
    breach: true
```

| Key | Default | Meaning |
| --- | --- | --- |
| `raid.enabled` | `true` | `false` keeps all land closed, as before raids existed. |
| `raid.defenders.min` | `1` | Citizens needed near the land to open it. |
| `raid.defenders.radius-chunks` | `7` | How far from the nearest claimed chunk a citizen still counts (0–16). |
| `raid.linger-seconds` | `300` | How long land stays open after the last defender leaves, logs out or goes AFK. `0` closes it at once. |
| `raid.break-speed` | `0.33` | Raiders on open land break blocks at this share of their normal speed, so a charge or a lockpick is the quick way in. `1` is normal speed. Instant-break blocks stay instant. |
| `raid.exempt` | `[ally]` | Who can never raid a country: `ally` (its allies), `neutral` (anyone not at war with it, so only enemies raid), `countryless` (players without a country). |
| `raid.allow.break` / `place` | `true` | Breaking and placing blocks on open land. |
| `raid.allow.containers` | `false` | Opening chests, barrels, furnaces. A Thief's lockpick (Skills plugin) still works. |
| `raid.allow.break-containers` | `false` | Breaking containers. Off so a raider can't spill a chest by breaking it. |
| `raid.allow.doors` | `true` | Doors, trapdoors, gates, buttons, levers, plates. |
| `raid.allow.buckets` / `fire` | `false` | Buckets; lighting fires with flint and steel. |
| `raid.allow.explosions` | `false` | Vanilla TNT, creepers and beds on open land. The breach charge has its own rules. |
| `raid.allow.entities` | `true` | Item frames, armour stands, paintings. |
| `raid.alerts.cooldown-seconds` | `180` | One intruder alerts the same country at most this often. |
| `raid.alerts.sound` / `volume` | bell | Played to each citizen with the alert; empty for silence. |
| `raid.alerts.state-changes` | `true` | Tell citizens when their land opens and closes. |
| `raid.alerts.boss-bar` | `true` | Boss bar for citizens while their land is raided and for raiders standing in open land. |
| `raid.afk.minutes` | `5` | A citizen who hasn't turned their view or done anything on purpose for this long is AFK and doesn't keep land open. `0` turns AFK detection off. |
| `raid.afk.use-afk-plugins` | `true` | Also trust AntiAFKPlus or EssentialsX AFK status when installed. |
| `raid.grace.hours` | `24` | A new country is closed this long after founding, times its rating tier's `multiplier`. Countries founded before raids existed have no grace. |
| `raid.grace.ends-on-raid` | `true` | Damaging someone else's land (or detonating a charge on it) ends your own grace. |
| `raid.shield.hours` | `2` | After a raid in which the land was damaged, it stays closed this long, times the rating factor. |
| `raid.restore.enabled` | `true` | Put raid damage back. While on, raid breaks drop nothing, so restored blocks can't duplicate items. |
| `raid.restore.delay-minutes` | `30` | Time from the end of the raid to the first restored block. |
| `raid.restore.blocks-per-tick` | `8` | Restore speed. Only loaded chunks are touched; the rest wait until they load. |
| `raid.restore.breach` | `true` | Also restore breach charge craters. |

**Intrusion alerts.** An outsider stepping onto a country's land sends every online citizen
"Someone is intruding on <country> land." Intruders whose rating tier has `named-alerts`
are named. Land under founding protection or a shield sends none, since nobody can raid it.
Breaking, placing or opening something sends the alert at once. Stealth delays it:
the Shadows path's `intrusion-stealth` buff ([PATHS.md](PATHS.md#intrusion-stealth)) and the
Thief class of the Skills plugin (`thief.stealth` in its config, silent from level 5).

**Raids, shields and restore.** A raid runs while the land is open or a breach charge went off
(or was lit) on it in the last `linger-seconds` (at least a minute). If the land was damaged, the end of
the raid starts the shield, schedules the restore and gives every citizen who was online
during it the `defend-raid` rating. Opening doors alone doesn't count as a raid.

**AFK detection.** Paper's idle timer resets on movement, which AFK pools fake. Countries also
counts a player as AFK when their view hasn't turned and they haven't chatted, run a command,
broken, placed, used a block or attacked for `afk.minutes`.

## Breach charge

A crafted TNT that lights the moment it is placed and breaks into claimed land, closed or open.
It never breaks containers or `immune` blocks, and fizzles on land in grace or under a shield.
The owners get an alert at once naming the raider's country; stealth doesn't apply. A
dispenser refuses to fire it.

**Cracked containers.** Every container within `loot.radius` blocks of the blast, on land the
charge may damage, cracks: `loot.percent` of its items spill out next to it, picked at random
item by item, so a big stack loses more than a lone item. Each container cracks once per raid.
Items in `loot.never` stay inside. Restore doesn't put spilled items back: they are the raiders'
take. Each half of a double chest cracks on its own. The owners are told how many cracked.

**Limits.** A charge over a limit fizzles and stays in the hand, with a message naming the limit.
`per-raid` counts charges by the placer's country (or the placer, without one) on one country's
land in one raid; a charge counts against the land it was lit on and against any other land its
blast reaches. Days start at midnight server time, and the day's counts are kept in
`breach-limits.yml`, so a restart doesn't reset them. Crafting a charge is one at a time
(shift-click is refused), so the craft cap can't be passed in one click. Players with
`ucucraft.countries.admin.bypassclaim` aren't capped.

```yaml
breach:
  enabled: true
  fuse-ticks: 60
  power: 2.0
  immune: [BEDROCK, OBSIDIAN, CRYING_OBSIDIAN, REINFORCED_DEEPSLATE, RESPAWN_ANCHOR, BARRIER, END_PORTAL_FRAME]
  loot:
    percent: 10
    radius: 3
    never: ["*SHULKER_BOX", "*BUNDLE"]
  limits:
    per-raid: 3
    per-player-day: 2
    craft-per-country-day: 4
  era: gunpowder-age
  recipe:
    shape: ["TBT", "IOI", "TBT"]
    ingredients: { T: TNT, B: BLAZE_POWDER, I: IRON_BLOCK, O: OBSIDIAN }
```

| Key | Default | Meaning |
| --- | --- | --- |
| `breach.enabled` | `true` | `false` stops crafting and placing it. |
| `breach.fuse-ticks` | `60` | Ticks from placing to the blast (3 s). |
| `breach.power` | `2.0` | Explosion power, 0.5–8. Vanilla TNT is 4. |
| `breach.closed-land` | `false` | `false`: a charge only works on open land and fizzles on closed land, so AFK or absent owners are safe. `true`: it breaks into closed land too. |
| `breach.immune` | see above | Blocks it never breaks. |
| `breach.loot.percent` | `10` | Share of a cracked container's items that spills out, 0–100. `0` turns cracking off. |
| `breach.loot.radius` | `3` | Containers this many blocks from the blast crack, 0–8. |
| `breach.loot.never` | shulker boxes, bundles | Items that never spill. `*NAME` matches every material ending in `NAME`. |
| `breach.limits.per-raid` | `3` | Charges one country may light on one country's land per raid. `0` for no cap. |
| `breach.limits.per-player-day` | `2` | Charges one player may light per day. |
| `breach.limits.craft-per-country-day` | `4` | Charges one country may craft per day. |
| `breach.era` | `gunpowder-age` | Era id the crafter's country must have reached, the one that unlocks TNT. Empty for none. |
| `breach.recipe` | see above | Shaped recipe: up to three rows and a letter for each material. |

Admins hand charges out with `/country admin breach [player] [amount]`.

## Battles

A battle is a fight between two countries at war, over the defenders' homeland or one of their
outposts, at an hour both sides know. `battle.enabled: false` turns battles off. The attackers' leader
arranges it with `/ticket battle` (UcucraftTickets), and the defenders' leader may answer once with
another time. Staff can arrange, move and stop battles with `/country admin battle`. The design is in
[RAIDS_V2_PLAN.md](RAIDS_V2_PLAN.md).

**Before.** Both sides are told at once and reminded before the start. The attackers place a **camp
banner** in the wilderness near the land and build around it; no camp in time calls the battle off
and costs them part of their vault. Peace calls it off too. The land and the camp can't be claimed
or released, and neither country can disband.

**The zone** is the land, a band around it and the camp. Land of other countries and alliances is
left out. Only the two sides, and countries staff named as allies, may be inside; others are put
back outside. Raid rules rest there: no intrusion alerts, restore, rating or open and closed land.

**Fighting.** Attackers can't dig, build or open anything on the land. They climb with **siege
ladders** (right-click a wall: a whole column goes up) and break in with TNT and breach charges, up
to a cap. Containers never break or crack. Defenders build as usual. The damage stays. Deaths and
logouts in the zone cost a life; out of lives, a player can't come back in. Attackers come back to
life at their camp until the defenders break its banner, defenders on their land unless they have a bed.

**The end.** A side loses when nobody of it with lives left has been in the zone for
`empty-seconds`, when it never came, or when its leader places the **white flag** twice. The flag is
handed out at the start and can't be dropped or stored; while the leader is offline, the
highest-ranked citizen in the battle carries it. A restart pauses the battle.

**The prize.** The winner's leader takes items from the loser's vault, or turns some of the loser's
edge chunks into wilderness (`/country battle prize`, opened by itself after the battle). The loser's
vault is sealed meanwhile. The vault share is never less than `floor-percent` of what the loser paid
for its era; what the vault lacks of those materials becomes a debt, shown in `/country info`. A
debt is paid from whatever the loser puts into its vault. Unpaid in time, it costs one era.

| Key | Default | Meaning |
| --- | --- | --- |
| `battle.enabled` | `true` | Battles, their items and recipes. |
| `battle.notice-hours`, `max-ahead-days` | `24`, `7` | How far ahead a battle is arranged. Staff aren't bound by it, nor by the hours, cooldown, grace or debt. |
| `battle.counter.hours`, `within-hours` | `12`, `48` | How soon the defenders' leader must answer with another time, and how far from the first time it may be. It keeps the same rules as the first. |
| `battle.hours.from`, `to`, `time-zone` | `18:00`, `23:00`, `Europe/Kyiv` | When a battle may start. |
| `battle.cooldown-hours` | `24` | How long an attacked country is left alone: from the end of one battle to the start of the next one against it. From the Golden Age the Path of War halves this and `notice-hours` for the attacker (`battle-terms` in paths.yml). |
| `battle.reminder-minutes` | `[60, 10, 1]` | Reminders before the start. |
| `battle.lives` | `3` | Lives per player. |
| `battle.show-up-minutes`, `empty-seconds`, `max-minutes` | `15`, `120`, `180` | A side that never came, a side that left, and the time limit, which is a draw. |
| `battle.zone-band-chunks` | `2` | Chunks around the land that belong to the zone. |
| `battle.doors` | `false` | Whether attackers may use doors, gates and buttons. |
| `battle.allies` | `true` | Whether staff may add other countries to a side. |
| `battle.max-side-ratio` | `0` | Most fighters of a side, as a multiple of the other country's citizens. `0` for no limit. |
| `battle.camp.hours-before` | `24` | When the camp must stand. At shorter notice, half the time there is. |
| `battle.camp.min-chunks`, `max-chunks` | `2`, `6` | Distance from the land. |
| `battle.camp.min-blocks` | `30` | Blocks the attackers must place in the camp's chunk. |
| `battle.camp.rank` | `noble` | Lowest rank that may place the banner. |
| `battle.camp.forfeit-percent` | `3` | Share of the attackers' vault paid when there is no camp. |
| `battle.ladder.height` | `12` | Blocks one siege ladder covers. |
| `battle.camp.recipe`, `ladder.recipe` | see the file | Shaped recipes. |
| `battle.limits.charges` | `6` | Breach charges per side. The raid and daily limits don't count here. |
| `battle.limits.tnt` | `128` | TNT explosions that break blocks on each side's land. |
| `battle.flag.linger-minutes` | `30` | How long a placed white flag stands. |
| `battle.prize.choice` | `one` | `one`: vault or land. `both`: vault and land. |
| `battle.prize.vault-percent`, `floor-percent` | `15`, `10` | The vault share and its floor. |
| `battle.prize.free-chunks-percent`, `free-chunks-max` | `10`, `8` | Chunks the winner may free. The loser always keeps one. |
| `battle.prize.min-scale` | `0.25` | A winner who fielded more players gets losers ÷ winners of the prize, at least this much. If the losers never came, all their citizens count. |
| `battle.prize.minutes` | `10` | Time to choose; then random stacks fill the vault share. |
| `battle.prize.debt-days` | `7` | Time to pay a debt. |

Staff commands (`ucucraft.countries.admin.raids`): `/country admin battle create <attacker> vs <defender>
<minutes> [homeland|outpost1]`, `list`, `start <id>`, `stop <id>`, `move <id> <minutes>`, `nocamp <id>`
(no camp needed), `ally <id> <attack|defend> <country>`, `give <player> <camp|ladder> [amount]`.

## Crown

The Crown of UCUCraft Items marks a country's leader and gives no boosts. Only the leader can wear it: on anyone else it goes back to the inventory, also the moment a leader hands the country over. `crown.particles` shows gold glints over a leader wearing it as a helmet. Worn in the wardrobe, it follows the same rule, checked by UCUCraft Items.

## Social rating

Every player has a rating from 0 to `max`, starting at `start`. A country's rating is the
average of its citizens'. It is public: `/country rating`, `/country info`, placeholders and
the dynmap label.

```yaml
rating:
  enabled: true
  start: 50
  max: 100
  losses:
    block: 0.1
    block-cap-per-raid: 5
    breach: 3
    kill-defender: 2
    small-target: { ratio: 0.5, multiplier: 2 }
  gains:
    daily: 1
    defend-kill: 2
    defend-raid: 1
    treaty: 3
    treaty-cooldown-days: 7
  path-multiplier:
    war: 1.5
    none: 1.0
  tiers:
    - { id: hostile, from: 0, display: "<dark_red>Hostile</dark_red>", color: dark_red, multiplier: 0.25, named-alerts: true }
    - { id: suspicious, from: 20, display: "<red>Suspicious</red>", color: red, multiplier: 0.5 }
    - { id: neutral, from: 40, display: "<yellow>Neutral</yellow>", color: yellow, multiplier: 1.0 }
    - { id: honourable, from: 70, display: "<green>Honourable</green>", color: green, multiplier: 1.25 }
    - { id: revered, from: 90, display: "<dark_green>Revered</dark_green>", color: dark_green, multiplier: 1.5 }
```

| Key | Default | Meaning |
| --- | --- | --- |
| `losses.block` | `0.1` | Each block broken or placed on foreign land. |
| `losses.block-cap-per-raid` | `5` | Most one player loses for blocks in one raid on one country (scaled like the losses). |
| `losses.breach` | `3` | Each breach charge that damages foreign land. |
| `losses.kill-defender` | `2` | Killing a citizen on their own land. |
| `losses.small-target` | `0.5`, `×2` | Raiding a country with fewer than `ratio` × your country's citizens multiplies losses. |
| `gains.daily` | `1` | Per real day without any loss, up to `max`. |
| `gains.defend-kill` | `2` | Killing an intruder on your own land. |
| `gains.defend-raid` | `1` | Every citizen online during a raid on their land, when it ends. |
| `gains.treaty` | `3` | Every citizen of both countries when peace or an alliance is signed, once per pair per `treaty-cooldown-days`. |
| `path-multiplier.<path>` | war `1.5` | Multiplies the losses of a raider whose country follows that path. `none` covers no path and no country. |
| `tiers[].multiplier` | | Scales the country's grace and shield length. |
| `tiers[].named-alerts` | | Intrusion alerts name intruders of this tier. |
| `tiers[].color` | | Colour name or `#hex`, given out by the `_color` placeholders for tab colouring. |

Players hear when they move to another tier. Admins set a rating with
`/country admin rating <player> [value]`.

## Location titles

Requires the separate `Titles` plugin; without it this section is ignored and a note is logged
at startup.

```yaml
titles:
  enabled: true
  style: country
  priority: 0
  sounds:
    default: ""
    volume: 1.0
    pitch: 1.0
    by-country: {}
  wilderness:
    enabled: true
    style: wilderness
    priority: -100
    sound: ""
```

| Key | Default | Meaning |
| --- | --- | --- |
| `titles.enabled` | `true` | Hand claimed land to the Titles plugin at all. |
| `titles.style` | `country` | Which style section Titles renders country land with. |
| `titles.priority` | `0` | Wins over another plugin's area with a lower priority on the same spot. |
| `titles.sounds.default` | `""` | Sound key played on entering a country with no entry of its own; empty = silent. |
| `titles.sounds.volume` / `.pitch` | `1.0` | Playback of those sounds. |
| `titles.sounds.by-country` | `{}` | `Country Name: "sound:key"` map, matched ignoring case. Vanilla keys work as-is; custom ones need a resource pack. |
| `titles.wilderness.enabled` | `true` | Show a title when leaving claimed land. |
| `titles.wilderness.style` | `wilderness` | Style section for open land. |
| `titles.wilderness.priority` | `-100` | Negative, so a named place from another plugin wins. |
| `titles.wilderness.sound` | `""` | Sound key for wilderness; empty = silent. |

The texts are `title-country`, `subtitle-country`, `title-wilderness`, `subtitle-wilderness` in
`lang/<language>.yml`. Animations, timings, the repeat cooldown and `show-on-join` belong to
the Titles plugin (`plugins/Titles/config.yml`), not here.

## PlaceholderAPI

```yaml
placeholders:
  enabled: true
  identifier: country
```

| Key | Default | Meaning |
| --- | --- | --- |
| `placeholders.enabled` | `true` | Register the expansion when PlaceholderAPI is installed. Restart to change. |
| `placeholders.identifier` | `country` | Namespace: `country` yields `%country%`, `%country_era%`, `%country_path%`, … |

## Dynmap

```yaml
dynmap:
  enabled: true
  markerset-id: "countries.claims"
  markerset-label: "Countries"
  update-interval-seconds: 30
  label-format: "{country}"
  style:
    line-weight: 2
    line-opacity: 0.8
    fill-opacity: 0.35
```

| Key | Default | Meaning |
| --- | --- | --- |
| `dynmap.enabled` | `true` | Draw claims on the web map when Dynmap is installed. Restart to change. |
| `dynmap.markerset-id` | `countries.claims` | Marker set id; also the key Dynmap stores its own per-set settings under. |
| `dynmap.markerset-label` | `Countries` | Layer name in the map's layer control. |
| `dynmap.update-interval-seconds` | `30` | Redraw period, minimum 5. Restart to change. |
| `dynmap.label-format` | `{country}` | Hover label; `{country}` is the country's name, `{rating}` and `{tier}` its rating. |
| `dynmap.style.line-weight` | `2` | Border thickness. |
| `dynmap.style.line-opacity` | `0.8` | Border opacity. |
| `dynmap.style.fill-opacity` | `0.35` | Fill opacity. |

## Menus

```yaml
menu:
  map:
    pan-range: 128
```

| Key | Default | Meaning |
| --- | --- | --- |
| `menu.map.pan-range` | `128` | How far the land map scrolls from the player or any of your own claims, in chunks (0–1024). Claims still need `claim.remote-radius`. |

The look and behaviour of the menus (screen overlay and its pack server, panel size,
distance, controls, interruption rules, sounds, colours) live in `ui.yml`. Their text lives under the `ui-*` keys of
`lang/<language>.yml`. Both are described in [UI.md](UI.md).

## Storage files

| File | Contents |
| --- | --- |
| `countries.yml` | One block per country: id, name, leader, members, trusted, `ranks` (member → rank id, lowest rank omitted), `flag` (Base64 item), allies, `ally-access` (ally id → level, only where it differs from the default), wars, completed criteria, `era`, `era-since`, `path`, `path-since`, `ability-cooldowns`, `founded`, `grace-ended`, `shield-until`. |
| `claims.yml` | `claims`: chunks per country id; `outposts`: which of those chunks are outposts; `alliance-claims`: common land per alliance id. |
| `alliances.yml` | Named alliances: name, founding country, creation time and member country ids. |
| `vaults.yml` | Vault contents per country id. |
| `ratings.yml` | Each player's rating and the time its daily growth counts from; when each pair of countries last signed a treaty. Saved every 5 minutes and on shutdown. |
| `battles.yml` | Planned and running battles, prizes being chosen, debts, what each country paid for its era, and white flags still standing. Saved on every change and each minute during a battle. |
| `restore.yml` | Raid damage waiting to be restored. Saved every 5 minutes and on shutdown; pending blocks get a restore time on the next start. |

The first three are written on every relevant change and on shutdown, so editing them by hand is
only safe while the server is stopped. Invites and diplomacy offers are memory-only.
