# Raids v2 and battles: plan

Status: all five steps of the build order (section 4) are built. Battles (`battle.enabled`) and lockpicks
(`thief.lockpick.enabled` in UcucraftSkills) are on by default. Builds on [RAIDS_PLAN.md](RAIDS_PLAN.md) (open and closed land,
breach charge, rating, restore), which stays as it is unless a section below changes it.

Today a raid costs the defenders almost nothing (restore puts every block back) and gives the
raiders nothing either. This plan keeps the light raid, gives it loot, and adds a second, arranged
kind of fight: the battle.

| | Raid | Battle |
| --- | --- | --- |
| When | Any time the land is open | At an hour arranged 24 h ahead through `/ticket` |
| Who | Anyone not exempt | Citizens of two countries at war |
| Blocks | Break and place by hand (slow), restored | No hand breaking or placing; siege ladders; damage stays |
| Explosives | Breach charges, capped | Breach charges and TNT cannons, capped |
| Containers | Never break. Charges crack 10 % out; lockpicks steal | Never break, no loot |
| Death | Normal | 3 lives each, items drop |
| Ends | When the land closes | One side out of lives, or a white flag |
| Prize | What you carry out | Loot from the loser's vault, or freeing some of their land |

## 1. Raids

### 1.1 Land opens from 7 chunks away

`raid.defenders.radius-chunks` goes from 3 to 7. A citizen within 7 chunks (112 blocks) of their
land keeps it open, so a raid no longer needs the defenders standing on it. Nothing else about
open, closed, AFK, grace or shield changes. The check already runs from online players only, so the
bigger radius costs nothing.

### 1.2 Breaking by hand is slow

A raider on open foreign land gets a `minecraft:block_break_speed` attribute modifier, so mining
takes three times as long (`raid.break-speed: 0.33`). The modifier goes on in the per-second tick
when the raider stands on open foreign land and comes off when they leave or the land closes.
Instant-break blocks (torches, crops) stay instant. The point is that a charge or a lockpick is the
quick way in and digging is the slow one.

### 1.3 Breach charges crack containers

Breach charges still never break containers. A container within `breach.loot.radius` (3) blocks
of the blast is **cracked** instead: part of what is inside spills out next to it. The radius is
its own setting because the blast itself (power 2) only reaches a chest right next to the charge.

- **How much:** `breach.loot.percent` (default 10) of the item count, counted item by item and
  rounded with a random remainder. A chest holding 640 items spills about 64, picked at random from
  all its slots, so a chest of cobblestone with one diamond block mostly spills cobblestone.
- **Once per raid:** a container cracks at most once per raid. Another charge on the same chest
  that raid spills nothing.
- **Never spilled:** `breach.loot.never` (default: shulker boxes, bundles), since one shulker box
  could hold a whole storage room.
- **Real loss:** restore does not put the items back. This is the raiders' reward and the defenders'
  cost. The spilled items are removed from the container, so nothing is duplicated.
- The owners' alert names the raider's country, as charges already do, and adds
  "N containers cracked".

Containers in battles never crack (section 2.6).

### 1.4 Limits on breach charges

Charges are the strong tool, so they are capped in three places. Every number is in `config.yml`.

| Limit | Key | Default |
| --- | --- | --- |
| Charges one country may detonate on one target per raid | `breach.limits.per-raid` | 3 |
| Charges one player may detonate per real day | `breach.limits.per-player-day` | 2 |
| Charges one country may craft per real day | `breach.limits.craft-per-country-day` | 4 |

A charge over a limit fizzles like one on shielded land and stays in the hand, with a message
saying which limit and when it resets. The craft limit stops a country from building a stockpile
of hundreds before its first raid. Battles have their own caps (section 2.6).

### 1.5 Lockpicks for everyone, Thieves do it better

The lockpick (ucucraft-items) works for anyone, not just the Thief. It works only on **open** land,
like any other raid action, instead of today's "a citizen stands in this chunk" rule.

Picking no longer opens the whole container. On success a **loot menu** shows a few random stacks
from inside, and the picker takes some of them. What they take leaves the container for good.

For a player who isn't a Thief it is nearly hopeless, a last resort. A Thief gets better in two
ways that alternate by level: the lock gets easier (levels 1, 2, 4) and the haul gets bigger
(levels 3, 4, 5).

| | Not a Thief | Thief 1 | Thief 2 | Thief 3 | Thief 4 | Thief 5+ |
| --- | --- | --- | --- | --- | --- | --- |
| Minigame (sequence length, time shown) | 6–7, 0.6 s | 4, 1.2 s | 2–3, 1.5 s | 2–3, 1.5 s | 2, 1.8 s | 2, 1.8 s |
| Stacks offered | 3 | 3 | 4 | 5 | 6 | 7 |
| Taken | 1 stack, at most 4 items | 1 whole stack | 1 | 2 | 3 | 4 |
| Lockpick on failure | Breaks | Breaks | Breaks | Breaks | Breaks half the time | Kept |
| Cooldown after a try | 60 s | 0 | 0 | 0 | 0 | 0 |

The Thief columns live under `thief.lockpick.levels` in the Skills config, and the first column
under `thief.lockpick.untrained`.

Other rules:

- One container can be picked once per raid, by anyone.
- The loud sound stays for everyone (the Quiet Picks skill silences it), and every try sets off an
  alert with coordinates ("someone is picking a lock near x, z"), at most once a minute per lock. A
  Thief with the Ghost skill hides the coordinates.
- The pick is in the lock during the try, so logging out doesn't save it. An answer takes at most
  15 seconds. Shulker boxes and bundles are never offered. Own and allied chests just open.
- Lockpicking is off during battles.
- Picking costs rating like a broken block (−0.1, under the same per-raid cap).

Code: Skills keeps the minigame and the menu. Countries exposes `isOpenFor(player, location)` and a
`LockService` in its API: whether the land is open, once per raid, the alert and the rating.

### 1.6 What the raider gets, summed up

Spilled charge loot (up to 10 % of a few containers), lockpicked stacks, and whatever they took
from dead defenders. Blocks they mine still drop nothing, because restore puts them back.

## 2. Battles

A battle is a fight at an hour both sides know about. Blocks can't be dug by hand; the attackers
come in over walls with siege ladders and through them with explosives. Everyone has three lives.
It ends when one side runs out of lives or its leader raises the white flag.

### 2.1 War

Only a country's leader may declare war (`/country war`), as today, on any other country. War alone
changes nothing on the land except what `raid.exempt` already does. Its use is that **two countries
at war can arrange battles**. The war-notice hours from paths and relics still delay when the war
starts.

### 2.2 Arranging a battle with /ticket

The attacking country's leader opens a battle ticket:

```
/ticket battle <country> <dd.MM> <HH:mm> [homeland|outpost name]
```

Checks, done by Countries through its API:

- The two countries are at war.
- The attacking leader is verified on Telegram (section 2.3).
- The start is at least `battle.notice-hours` (24) and at most `battle.max-ahead-days` (7) away,
  and inside `battle.hours` (default 18:00–23:00 server time, so nobody is called up at 4 a.m.).
- The defender is not in grace, and the battle starts at least `battle.cooldown-hours` (24) after its last one as the defender.
- No other battle between the two is pending.
- The loser of an earlier battle with unpaid debt (section 2.8) can't start a new one.

The defenders' leader may answer once within 12 hours with another time
(`/ticket battle counter <id> <dd.MM> <HH:mm>`), which must keep the same rules and fall within
48 hours of the first proposal. Without an answer, the first time stands. Staff can move or cancel
any battle from the ticket (`/ticket battle move|cancel <id>`), from game or Telegram.

The ticket is the battle's record: proposal, counter, camp placed, start, result, prize. It closes
itself once the prize is settled.

### 2.3 Talking it over in the ticket

There is no group chat. A battle ticket has two owners, the two leaders, instead of one. Anything
either leader or staff writes on it reaches the other two, the same way a staff reply reaches a
ticket's owner today:

- In game, as ticket comments (`/ticket view`, `/ticket comment`).
- In Telegram, in each leader's private chat with the tickets bot. Replying to the bot's message
  about `#<id>` adds a comment, as for any ticket.

The ticket's own events (counter-proposal, camp placed, battle start, result) are posted on it the
same way, so both leaders get them in Telegram.

**Telegram verification is mandatory** for the leader who opens a battle ticket and for the leader
who declares war. Verified means two things: the leader linked their Minecraft account through
UcucraftAuth, and they started the tickets bot (a bot can only message people who started it). The
tickets bot recognises them through `AuthApi.accountsOf` when they press Start, and remembers that
they can be reached. `/ticket battle` tells an unverified leader exactly which step is missing.

The defending leader is not required to verify, so a country can't avoid battles by never linking.
If they haven't, they get the ticket in game only and are reminded on every join until the battle.

Changes to Tickets: tickets get a list of owners instead of a single owner (old tickets load with
their one owner), and the bot keeps the set of Telegram users who started it.

### 2.4 The camp

The attackers must set up a camp **at least 24 hours before the battle**: their leader or a noble
places a **camp banner** (a custom item) in the wilderness, within `battle.camp.max-chunks` (6) of
the defenders' border and no closer than 1 chunk to it.

- The banner protects a 1-chunk camp around it as the attackers' land until the battle ends.
- The camp must also hold `battle.camp.min-blocks` (default 30) blocks the attackers placed, so
  it is a camp and not a lone banner. Set it to 0 to skip.
- No camp standing by T−24 h cancels the battle, and the attackers pay the defenders a small
  forfeit from their vault (`battle.no-camp-forfeit-percent`, 3).
- During the battle the camp is where the attackers respawn. The banner is the one attacker block
  defenders may break in a battle; once it falls, attackers respawn at their own country's spawn.
- After the battle the protection lifts and the camp becomes ordinary wilderness.

The defenders get the same day to prepare: build walls, set traps, call in allies.

### 2.5 The battle zone

From the start until the battle ends, the **zone** is the chosen land (the homeland, or the named
outpost) plus a 2-chunk band around it, plus the camp. Inside it:

- Only citizens of the two countries take part. Others are pushed out of the zone at its edge.
  Allies can join if they were named in the ticket (`battle.allies: true`).
- PvP is on between the two sides, off within a side.
- Normal raid rules, shields and the open/closed state are suspended in the zone until the end.

A boss bar shows each side's players still in the fight and your own lives left.

### 2.6 Blocks, ladders and explosives

- **No hand breaking or placing** on the defenders' land for the attackers. Defenders may build and
  break on their own land as usual, so they can patch a hole.
- **Siege ladder:** a custom item. Right-click a wall on enemy land during a battle and it places a
  ladder column up to `battle.ladder.height` (12) blocks, stopping at the first obstacle. It works
  only for attackers in a battle. Defenders can break siege ladders. Proposed recipe: 7 ladders and
  2 iron ingots.
- **Breach charges** work, at most `battle.limits.charges` (6) per side per battle.
- **Vanilla TNT works**, including cannons and dispensers. A battle allows at most
  `battle.limits.tnt` (128) TNT explosions on each side's land; past that, TNT still hurts and
  knocks players back but breaks no blocks. Counting explosions by whose land they hit avoids
  having to know who lit the TNT, which a redstone cannon doesn't tell us.
- **Containers never break**, and immune blocks stay immune. Nothing cracks, nothing spills, no
  lockpicks.
- **The damage stays.** Battles are not restored: holes in walls, craters and siege ladders remain
  until the owners repair them. Blocks broken by explosions drop as vanilla TNT drops them, since
  nothing is put back that could duplicate them. The TNT cap above is what keeps a battle from
  levelling a town.

### 2.7 Lives, retreat and the end

Everyone has `battle.lives` (3). Any death in the zone during the battle costs one, whatever caused it.
Logging out costs one too. Items drop on death as usual. After the last life the player is out: they
respawn at their own spawn and the zone edge pushes them back until the end.

The battle ends in one of three ways:

- **A side runs out:** no player of that side with lives left has been in the zone for
  `battle.empty-seconds` (120). This covers being killed off, logging out and running away. The other
  side wins.
- **White flag:** at the start each leader gets a **white flag**, a banner that exists only during the
  battle. Placing it anywhere (in the zone or not, even after its holder is out of lives) is that
  side's retreat, and the other side wins. To stop accidents, the first placement only asks;
  placing again within 5 seconds confirms. The flag can't be dropped, stored or moved into a
  container, doesn't drop on death, and disappears from inventories when the battle ends. A placed
  flag stays standing for `battle.flag.linger-minutes` (30), then vanishes; broken before that, it
  drops nothing. If the leader isn't online
  at the start or logs out, the flag passes to the highest-ranked citizen of that side who is in the
  battle.
- **No-show:** a side with nobody in the zone in the first `battle.show-up-minutes` (15) has retreated.

There is also a safety limit: after `battle.max-minutes` (180) the battle ends as a draw with no prize.

### 2.8 The prize

The winner's leader chooses one of two prizes in a menu that opens when the battle ends
(`battle.prize.choice`; set it to `both` to let them have both):

**Vault loot.** The winner sees the loser's vault and takes items up to
`battle.prize.vault-percent` (15) of its item count. They have 10 minutes; what's left of the share
is filled with random stacks. Items move straight to the winner's vault.

**Freeing land.** The winner picks up to `battle.prize.free-chunks-percent` (10 %) of the loser's
claimed chunks on the land map, at most `battle.prize.free-chunks-max` (8). They become wilderness;
the blocks on them stay. Only edge chunks can be freed, each must leave the rest of the claim
connected, and the chunk with the country's spawn never goes.

**When the vault can't pay.** The vault share has a floor: `battle.prize.floor-percent` (10 %) of the
items the loser paid to reach its current era. If the loser's vault holds less than the floor, the
winner gets the difference anyway, in the same materials the loser paid for that era. The loser now
owes it:

- The debt shows in `/country info` and on the treasury page as the exact items still owed.
- Anything those materials put into the vault goes to the debt first, and is passed to the winner's
  vault.
- With debt unpaid after `battle.debt.days` (7), the loser drops back one era (era unlocks and claim
  limits with it) and the debt is cleared. Reaching the next era again pays as usual.
- A country in debt can't start a battle (section 2.2), but can still be attacked.

**Uneven sides.** Every prize shrinks when the winner fielded more players than the loser:
multiplied by loser's players ÷ winner's players, no lower than `battle.prize.min-scale` (0.25).
"Fielded" counts everyone who entered the zone during the battle. So ten players beating three take
30 % of the prize. A hard cap on numbers is also available but off by default
(`battle.max-side-ratio: 0`; 2 would let one side field at most twice the other's citizens).

Rating: deaths and kills in a battle don't change rating. It was arranged and agreed, so it is not
griefing.

## 3. Where the code goes

| Piece | Plugin |
| --- | --- |
| Radius, break speed, crack loot, charge limits | Countries (`raid/`) |
| Battles: schedule, camp, zone, lives, white flag, prize, debt, siege ladder | Countries, new `battle/` package |
| Era drop-back for unpaid debt | Countries (`era/`) |
| `BattleService` and `isOpenFor` in the public API | Countries (`api/`) |
| Lockpick for everyone, loot menu, level table | Skills (`thief/`) |
| `/ticket battle`, the `battle` type, tickets with two owners, who started the bot | Tickets, compiled against the Countries API like Skills |
| Camp banner, white flag and siege ladder models | ucucraft-items, then rerun the wiki workflow |

Battles and debts are kept in `battles.yml` so they survive restarts. A restart during a battle
resumes it where it was.

## 4. Build order

1. Raid changes in Countries: radius 7, break speed, charge limits, cracked containers.
2. Lockpick v2 in Skills, with `isOpenFor` in the Countries API.
3. Battles in Countries with an admin command to arrange them (`/country admin battle`), so they can
   be tested without Tickets: camp, zone, lives, white flag, end conditions.
4. Prize, debt and era drop-back.
5. `/ticket battle` in Tickets: two owners, Telegram verification, comments to both leaders.

Each step builds, passes its tests and gets a section in `docs/CONFIG.md`, `docs/README.md` and the
TESTING.md entry for what is left to try on a live server.

## 5. Later

- A shared Telegram group per battle. The Bot API can't create groups, so this would need a pool of
  groups made in advance with the bot as admin. Left out for now; the two-owner ticket covers it.

