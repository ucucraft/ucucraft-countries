# Raids, breach charges and social rating: plan

Status: built on the `raids` branch (Countries) and `raid-stealth` (Skills). The settings
reference is [CONFIG.md](CONFIG.md#raids); this page keeps the reasoning. This replaces the all-or-nothing claim protection with
land that is only raidable while its people are around, plus a costly charge for breaking in
while they are away, and a public rating that tracks who griefs.

## 1. Open and closed land

A country's land is **closed** (today's full protection) unless it is **open**.

Land opens while at least `raid.defenders.min` members (default 1) are inside the territory or
within `raid.defenders.radius-chunks` chunks of its nearest claimed chunk (default 3), and are
not AFK (section 3). Allies standing on the land don't count.

When the last defender leaves, logs out or goes AFK, the land stays open for
`raid.linger-seconds` (default 300; 0 closes it at once).

Land never opens while the country is in **grace** or under a **shield** (section 6).

The state is computed every second per country from online players only. No chunk loads.

### Who can raid

Anyone who is not a member of the owning country. `raid.exempt` lists who can never raid: default
`[ally]`. `neutral` limits raiding to enemies at war, `countryless` shuts out players without a
country. `ucucraft.countries.admin.bypassclaim`
keeps ignoring protection.

### What raiders may do on open land

Each switch under `raid.allow` is configurable:

| Key | Default | Notes |
| --- | --- | --- |
| `break` | `true` | Any block except containers. |
| `place` | `true` | Ladders, pillars, bridges. |
| `containers` | `false` | Opening chests, barrels, shulkers, furnaces. A Thief's lockpick still works. |
| `break-containers` | `false` | Kept off so a raider can't spill a chest by breaking it. |
| `doors` | `true` | Doors, trapdoors, gates, buttons, levers, plates. |
| `buckets` | `false` | |
| `fire` | `false` | |
| `explosions` | `false` | Vanilla TNT, creepers and beds. The breach charge has its own rules. |
| `entities` | `true` | Item frames, armour stands, paintings. |

Closed land behaves exactly like `claim.protection.*` today. Explosions, fire and mob griefing
from non-players stay blocked on all claimed land.

## 2. Intrusion alerts

An outsider stepping onto a country's land sends every online member a chat message:
"Someone is intruding on <country> land." The message carries no name, except for intruders
with a `hostile` rating (section 5). The same intruder alerts the same country at most once
per `alerts.cooldown-seconds` (default 180). There is an optional sound.

Stealth weakens the alert:

- **Shadows path:** a new path buff `intrusion-stealth` with `delay-seconds`. The alert waits
  that long after entry, and fires early if the intruder breaks, places or opens something.
  Shipped values: tier 1 +20 s, tier 2 +45 s, tier 3 +90 s.
- **Thief class (Skills plugin):** the Thief adds 3 seconds per level, up to 60. From
  `thief.stealth.silent-level` (default 5) there is no alert on entry at all, only when the
  Thief breaks, places or opens something. Countries defines a small `IntrusionStealth`
  service interface, and Skills registers a provider. Without Skills, nothing changes.
- **No stealth for charges:** a breach charge always alerts at once and names the country of
  whoever placed it.

## 3. AFK detection

A defender who is AFK doesn't keep the land open.

- **Built in:** Paper's `Player.getIdleDuration()`. Vanilla resets it on movement, chat and
  interaction. AFK pools and water streams move the player without input, which fools it.
  So a member also counts as AFK when the view direction hasn't changed for
  `afk.minutes` (default 5) and they did nothing deliberate (chat, command, break, place,
  interact, attack) in that time.
- **Optional hooks:** if AntiAFKPlus or EssentialsX is installed, its own AFK flag is used as
  well (either one saying AFK is enough). Neither is required.
- `afk.minutes: 0` turns AFK detection off.

## 4. Breach charge

A custom TNT item, crafted with a hard recipe and unlocked by era (proposed: from
`iron-age`; final cost decided at build time). It's a TNT item tagged in its PDC, with its
own name and model.

- **Lighting:** placing it never leaves a block. It becomes lit TNT with a
  `breach.fuse-ticks` fuse (default 60, 3 s), enough to step back.
- **Explosion:** a small blast, `breach.power` (default 2.0; vanilla TNT is 4).
- **Where it works:** on closed and open land alike. Placing it is allowed through protection.
- **What it never breaks:** containers, and anything in `breach.immune` (default: bedrock,
  obsidian, crying obsidian, reinforced deepslate, respawn anchors). It does nothing on land
  in grace or under a shield, and fizzles with a message.
- **Cost:** the owners get an instant, named alert. The placer loses rating (section 5) and,
  if their own country is in grace, that grace ends.

## 5. Social rating

Every player has a rating from 0 to 100, starting at 50. A country's rating is the average of
its members'. Both are public.

**Losses**, multiplied by the loser's path (`rating.path-multiplier`):

| Action | Default |
| --- | --- |
| Block broken or placed on foreign land | −0.1, at most −5 per raid |
| Breach charge detonated on foreign land | −3 |
| Killing a member on their own land | −2 |
| Raiding a country under half your country's size | the losses above ×2 |

Path multipliers: `war: 1.5` (a war civ earns a warlike name; its path buffs pay for
it), the other paths `1.0`. All are configurable.

**Gains:**

| Action | Default |
| --- | --- |
| Time | +1 per real day with no losses, up to 100 |
| Defending | +2 for killing an intruder on your own land, +1 for each restored raid that you were online for |
| Peace | +3 to every member of both countries when peace or an alliance is signed, at most once per pair per 7 days |

**Tiers**, used by placeholders, alerts and effects. The thresholds and colours are configurable:

| Tier | Range | Colour |
| --- | --- | --- |
| `hostile` | below 20 | dark red |
| `suspicious` | 20–40 | red |
| `neutral` | 40–70 | grey |
| `honourable` | 70–90 | green |
| `revered` | 90 and up | gold |

**Effects:**

- **Grace and shield length** are multiplied by the country's current tier: hostile ×0.25,
  suspicious ×0.5, neutral ×1, honourable ×1.25, revered ×1.5.
- **Named alerts:** alerts about a `hostile` intruder name them.
- **Display:** the tier is shown in `/country info` and on the web map popup.

## 6. Grace and shields

- **Grace:** a new country is closed for `grace.hours` (default 24), multiplied by its
  current tier, so griefing while in grace also shortens it. Grace ends early when the country raids someone (breaks or places on
  foreign land, or detonates a charge) while `grace.ends-on-raid` is `true` (default).
- **Shield:** after a raid ends (the land closes after being raided), the land stays closed for
  `shield.hours` (default 2, multiplied by tier). This stops the same base from being farmed
  in waves.

## 7. Restoring raid damage

With `restore.enabled` (default `true`), every block a raider breaks or places on foreign land
is recorded. After `restore.delay-minutes` (default 30) from the end of the raid, it is put
back gradually, a few blocks per tick, only in loaded chunks, resuming when a chunk loads.

- While restore is on, raid breaks drop nothing, so restored blocks can't duplicate items.
- Blocks the owners changed since the raid are left alone.
- The record is kept in `restore.yml`, so it survives restarts. Sign text and similar block
  data come back only within the same server session.
- Breach charge craters are restored the same way (`restore.breach`, default `true`).

## 8. PlaceholderAPI

New placeholders, all under the existing `country` identifier:

| Placeholder | Value |
| --- | --- |
| `%country_rank%` | Player's rank display. |
| `%country_rating%` / `%country_rating_tier%` / `%country_rating_color%` | Player's rating, tier id, legacy colour code for tab colouring. |
| `%country_rating_tier_display%` | Tier display text. |
| `%country_country_rating%` / `%country_country_rating_tier%` / `%country_country_rating_color%` | Same, for the player's country. |
| `%country_raid_state%` | `open`, `closed`, `grace` or `shield`, for the player's country. |
| `%country_grace_left%` / `%country_shield_left%` | Time left, formatted. |
| `%country_intruders%` | Outsiders currently on the player's land. Stealthed intruders don't count until they are announced. |
| `%country_afk%` | Whether the player counts as AFK. |
| `%country_here_state%` | Raid state of the land the player stands on. |

All of them are also exposed through `CountriesAPI` for other plugins.

## 9. Rank rename

The top rank becomes `id: leader`, `display: "<gold>Leader</gold>"`. The other ranks are
gender-neutral already (Noble, Citizen, Rookie). Saved data and existing configs that still
use `king` load as `leader`, and the config file is rewritten on the next save.

## Build order

1. Rank rename and the existing-placeholder additions (`rank`). Small, independent.
2. Open/closed land, allow switches, AFK detection, alerts, grace and shield, raid-state
   placeholders.
3. Breach charge.
4. Restore.
5. Social rating, its effects and placeholders.
6. Stealth: the Shadows buff in Countries, and the Thief provider in the Skills repo.

Each step builds, passes tests and gets a section in `docs/CONFIG.md` and `docs/README.md`.
