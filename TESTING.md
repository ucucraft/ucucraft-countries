# Testing and known bugs

This file feeds the repo's GitHub issues. Each `###` entry under **Known bugs** becomes a Bug issue, and each one under **To test** a Testing issue. After adding entries, run `python3 scripts/sync_issues.py <path to this checkout>` from [ucucraft/.github](https://github.com/ucucraft/.github). It opens the missing issues and writes their numbers after the headings. When an issue is closed, remove its entry.

## Known bugs

No known bugs. Recent fixes covered menu icons facing the viewer, banners and heads on the overlay, and the player's own model behind an open menu.

## To test

### Countries, ranks and diplomacy · #5

**Kind:** Needs testing · **Environment:** scratch Paper 26.4 server, two or three real clients

- [ ] Create, invite (expires after 60 s), accept, leave, disband and rename, with a Ukrainian name and an apostrophe
- [ ] Promote, demote and kick follow rank permissions from `config.yml`
- [ ] Flags from a held banner and from `/country flag design`
- [ ] Diplomacy: war and peace change PvP on claimed land in `war-only` mode
- [ ] Invites and offers in chat have a button that works when clicked: ally invite, named alliance invite, peace offer, war notice
- [ ] `/country war` on an ally is refused with an [End alliance] button, and the War button on their page is off

### Land claims and protection · #6

**Kind:** Needs testing

- [ ] Claim, remote claim within `claim.remote-radius`, unclaim, the adjacency rule and the era-based chunk allowance
- [ ] Protection for building, containers, buckets, explosions, fire and mob griefing
- [ ] `/country map` and the Dynmap claims layer agree
- [ ] Releasing a chunk that would cut the homeland, an outpost or alliance land in two is refused, from chat and from the land map; edge chunks release as before

### Raids, breach charges and social rating · #7

**Kind:** Needs testing · **Environment:** two countries with real players

- [ ] Land opens to outsiders only while a non-AFK citizen is near and for 5 minutes after
- [ ] Chests stay locked; doors open; the intruder alert is anonymous and delayed by Shadows and Thief
- [ ] Grace for new countries, the shield after a raid, and damage restored 30 minutes later, also across a restart
- [ ] A breach charge opens closed land but never chests, and the owners hear it
- [ ] Social rating drops for griefing and recovers; `/country rating` and the placeholders show it

### Eras and paths · #8

**Kind:** Needs testing

- [ ] Era requirements: `/country` → Progress lists them; items put in the vault fill them, and Advance moves the country on when all are met
- [ ] As an operator: `/country admin setera <country> <era>` moves the country to any era; `/country admin complete <country> building:hut` counts the building the next era asks for, and `revoke` with the same words takes it back
- [ ] BlockShips ship recipes unlocking by era
- [ ] Each of the five paths: choose, buffs at Copper, Golden and Netherite, scopes such as own claims, night and sneaking, and `/path use`

### Path branches, war notice and diplomacy terms · #12

**Kind:** Needs testing · **Environment:** live server, two countries with real players

Tried on a local server from the console: `paths.yml` loads with no warnings, and `/country admin setpick` and `pathinfo` show the expected chunks, era costs, war notice, standing and title for Diplomacy and Trade builds.

The branches became skill trees on 2026-12-22. Tried on a local server with a bot player: 5 points at the Golden Age; `/path pick` refuses a node without its parent, above the era, or with no points left; the title message at five nodes in Vanguard; the capstone reached through one route; `/path tree`; a free respec; Edge raising attack damage by 1; and old picks (Vanguard, Vanguard, Bulwark) becoming Edge and Tempo with the orphaned Bulwark pick dropped. The menu was checked only in the offline renderer.

The Branches screen was redrawn on 2026-12-25 in the style of the class trees, with an icon on every node and a list that scrolls. Checked in the offline renderer and by the in-game self-test with a bot, not seen in a real client.

- [ ] `/path respec`: free once per tree column reached, then 8 diamonds and 24 hours, refused at war or with a war pending
- [ ] The point message on a real ascension (not `setera`), and the leader's reminder on login
- [ ] New attributes in play: faster swimming, oxygen, step height, block reach, mining efficiency, safe fall
- [ ] On-kill potions (Bloodrush, Fall Back) and per-player cooldowns for Charge, Hunt, Ambush, Ghost and Riptide Run
- [ ] War notice: `/country war` on a Neutral country is announced, starts after the notice, and `/country peace` before then calls it off
- [ ] Neutral Flag: outsiders not at war can't raid
- [ ] Herald: smaller losses, the rating floor at 20, named alerts, the tier bonus on shields; Amnesty with `/path use amnesty <player>`
- [ ] Envoy: chunks and era discounts per ally, allies getting at-peace buffs on your land, longer offers, Summit reaching allies

### Charter Hall menus · #9

**Kind:** Needs testing · **Environment:** real client with the Countries pack

- [ ] `/country`, the registry, the land map and the flag menu with mouse, keyboard and controller-like input
- [ ] `/country ui size` and leaving a menu by walking, taking damage or teleporting
- [ ] `/country admin uitest` ends with "All menu checks passed", also after switching to `/climate` and back
- [ ] The menu pack is required: a client that accepts it plays on, one that declines is disconnected with a clear reason
- [ ] Ranks in `/country`, on a citizen's page and on the ranks screen are coloured, with no `<gold>`-like tags in the text

### Era crafts and recipe pages in a real client · #10

**Kind:** Needs testing · **Environment:** live or scratch server with the menu pack loading, real client, English and Ukrainian

`/country admin uitest` on a local server drew every era page and the first and last recipe of each from the real recipes (3 to 14 crafts per era). On 2026-12-25 it passed with a copy of the live server's countries, after fixes to dark colours and to the row of ships. The menu itself was not seen: the local test client could not download the pack through the proxy.

- [ ] Craft icons on an era page show the item and, on hover, its name and "Click for the recipe"
- [ ] Clicking a craft opens its recipe; A / D and the arrows step through the era's crafts; sneak goes back
- [ ] Grids look right for a shaped recipe, a shapeless one, one that makes several (iron door × 3) and a smithing one (netherite gear)
- [ ] Ingredient names show in the client's language, with "or similar" / "чи подібне" for planks and the like
- [ ] The Netherite Age's name, the Shadows path name and the ships on the Iron, Golden and Diamond Age pages are easy to read

### Twelve eras: crafting gates and the redstone use gate · #11

**Kind:** Needs testing · **Environment:** live server, survival, a country moved with `/country admin setera`

Tried on a local server with a real client: in the Stone Age redstone dust was refused with "locked until the Age of Mechanisms", while a bow, a golden apple and rose gold armour could be used and worn; in the Netherite Age the dust placed. EC2's untouched `eras.yml` should upgrade to the new ladder on its own.

- [ ] The live server's `eras.yml` lists twelve eras after the update (or was customised and kept)
- [ ] Crafting a gated item (bow in the Stone Age, iron pickaxe before Iron, rose gold before Golden) is refused with the right era named; smithing netherite gear before Netherite too
- [ ] Netherite armour can't be smithed or worn in any era, and the message points to the blacksmith's Netherite Temper
- [ ] Looted or traded gear above the era works: wearing, hitting, eating, shooting
- [ ] Redstone parts can't be placed or clicked before the Age of Mechanisms, levers and hoppers found in the world included
- [ ] Era pages show families once ("Copper Lantern or similar") and custom items with their own icon and recipe
- [ ] Payments are reachable in every ore province: one option of each choice can be gathered locally


### Country shrine and relics · #13

**Kind:** Needs testing · **Environment:** real client on the Sundered Sea world with Natural Resources, Items and Mobs

`/country relic place`, `take` and `list` ran with a bot on the local test server: one slot in the Stone Age, no two relics of one kind, the 24-hour wait after taking one out, relics back on disband, and half-strength effects (Bog Lantern +3 chunks, Grove Antler era cost ×0.96). The screen and full strength have not been tried.

- [ ] `/country` → Shrine shows the slots, the relics you carry, the strength line and the next era that opens a slot; clicking places and takes relics
- [ ] A country whose land lies mostly in a poor region gets full strength (Bog Lantern +6 chunks and +1 per citizen)
- [ ] Iron Age opens a second slot and Gunpowder Age a third
- [ ] Prospector's Idol raises ore drops and Drowned Bell gives luck and water breathing in own claims, also for a country without a path
- [ ] Pale Censer's war notice adds to a path's notice
- [ ] Raids never touch the shrine

### Alliances, ally access and outposts · #14

**Kind:** Needs testing · **Environment:** scratch Paper 26.4 server with Dynmap, two or three real clients

Bots ran these on a local test server: every `/country ally access` level (build lets an ally place, doors refuses it, containers opens chests, build refuses chests); founding, invite, accept, leave, founder-only kick and dissolve of a named alliance, with members allied pairwise on joining; `/country ally disband` refused inside the alliance; alliance land claimed, refused to an outsider with the alliance message, open to members, released on dissolve; outposts locked before the Iron Age, founded, grown, capped at the era's count and chunks, and refused closer than `outposts.min-distance`; everything kept across a restart. The menu map, Dynmap, entry titles, PvP on alliance land and war on a fellow member were not tried in a client.

- [ ] `/country map` shows alliance land green for members and as foreign land for others, and offers far chunks as claimable only when an outpost would go through
- [ ] Dynmap draws alliance land with the alliance's name, and outposts in the country's colour
- [ ] Walking onto alliance land shows its title; PvP there follows `claim.protection.pvp`
- [ ] Breach charges, TNT, fire and creepers leave alliance land alone
- [ ] `/country war` on a fellow alliance member is refused
- [ ] An outpost on another island can be raided like the homeland, and allies with `build` access building there are not logged as raid damage

### Handing over a country · #15

**Kind:** Needs testing · **Environment:** real client, two players in one country

Tested with bots on a scratch server on 2026-12-23: the leave refusal, `/country transfer` with and without `confirm`, the refusals for non-leaders, yourself and non-citizens, and `/country admin setleader`.

- [ ] **Make leader** on a citizen's page opens the confirm dialog, hands the country over and returns to the hall; the Ukrainian label fits
- [ ] The clickable [Confirm] in chat works
- [ ] After a restart the new leader and the old leader's Noble rank are kept; the new leader can disband, rename, claim and pick path nodes, and the old one can't


### Raid loot, slow digging and breach charge limits · #16

**Kind:** Needs testing · **Environment:** scratch Paper 26.4 server, two real clients in two countries

Tested with a probe plugin on a scratch server on 2026-12-23: a charge cracks every container within 3 blocks (a chest of 640 cobblestone spilled 64, a shulker box inside stayed, a chest 6 blocks away was untouched), a second charge the same raid spills nothing more, and a fourth charge from the same country leaves the land alone.

- [ ] A raider on open foreign land mines about three times slower; the slowdown goes when they step off, when the land closes, and after a relog
- [ ] Defenders 7 chunks away keep their land open; at 8 they don't
- [ ] A third charge in one day is refused with the time until midnight and stays in the hand; a fourth on one country in one raid is refused naming the country
- [ ] Crafting: shift-click is refused, the fifth charge in a day has no result, and the count survives a restart
- [ ] Owners see "It cracked N container(s)" after the breach alert, in English and Ukrainian
- [ ] An admin with the bypass permission isn't capped

### Raids screen, hall tiles and raid status lines · #17

**Kind:** Needs testing

- [ ] `/country` shows a Raids tile whose subtitle follows the land's raid state; it opens the Raids screen
- [ ] The Raids screen's counts match `/country raid`, and the charge bars turn red at the cap
- [ ] A raider's boss bar shows their charges on that land and "digging at 33%"
- [ ] With Skills installed the hall has eight tiles in four rows and a Classes tile; disabling Skills removes it

### Era buildings and staff tickets · #18

**Kind:** Needs testing · **Environment:** scratch Paper 26.4 server with UcucraftTickets, two real clients in one country

`BuildingsTest` checks the room fill, door and bed counting, open roofs and doorways, foreign land, the stone share and that each building's blocks are craftable in time. Nothing was tried in game.

- [ ] A Stone Age country builds a closed 3 × 3 hut with a bed, a door and a crafting table; `/country building` counts it and Settlement follows when the rest is done
- [ ] A hole in the roof, an open doorway, or a wall on unclaimed land each give their own refusal; a missing block lists what's short
- [ ] The second Townhouse refuses the first room and counts a separate one
- [ ] The Town Hall check opens a Country progression ticket in the player's name with the counts and coordinates; a second check says it's already waiting
- [ ] `/country admin complete <country> building:town_hall` counts it and tells online citizens; `revoke` turns it down; tab completion offers both ids
- [ ] **Check building** replaces Advance on the era progress screen while a building is missing, and its toast shows the result; the Ukrainian label fits
- [ ] On the live server, an unchanged stock `eras.yml` is replaced by the new one with the buildings
- [ ] `/country` → Progress and every era page show items as icons with their amounts (needed resources, reserve caps, what the era unlocks); hovering an icon names it in the status bar
- [ ] Clicking a building requirement opens its page: what the room needs, which blocks count for the chosen line, and the rules; **Check building** there works like `/country building`

### Breach charges fizzle on closed land · #19

**Kind:** Needs testing · **Environment:** scratch Paper 26.4 server, two real clients in two countries

- [ ] With every citizen of the target offline, far away or AFK for 5 minutes, a charge on their land fizzles with "no one from … is around", stays in the hand and isn't counted against the daily or per-raid caps
- [ ] With a citizen nearby who isn't AFK, the charge blows as before; 5 minutes after they leave or go AFK it fizzles again
- [ ] `breach.closed-land: true` brings back charges on closed land

### Battles: siege ladders, camp, lives, white flag and prize · #20

**Kind:** Needs testing · **Environment:** scratch Paper 26.4 server, two countries at war, at least two real clients on each side

Tested with bots and one real client on a scratch server on 2026-12-25: arranging, the camp rules, the start, ladders, digging, TNT and charge caps, lives, respawns, the camp falling, every ending, a restart mid-battle, allies, an outpost battle, both prizes, a debt paid and a debt that cost an era. `/ticket battle` has its own entry in ucucraft-tickets.

- [ ] A full battle with people on both sides: is it fun, are 3 lives, 12-block ladders, 6 charges and 128 TNT the right numbers
- [ ] A TNT cannon outside the land breaks a wall inside it; nothing but TNT and charges breaks blocks
- [ ] Ways in that skip the walls: ender pearls, elytra, boats, tunnels dug from the band, water and lava buckets, pistons
- [ ] The defenders' own machines, beds and doors keep working during the battle
- [ ] A side in the middle of a fight sees the boss bar, titles and messages clearly, in English and Ukrainian
- [ ] The white flag can't leave its carrier through any container, bundle or trade
- [ ] The winner's leader offline at the end: they get the prize on joining, or random stacks after 10 minutes
- [ ] The siege ladder, camp banner and white flag use vanilla looks; models belong in ucucraft-items

### Path perks, path charter, border stones and harder eras · #21

**Kind:** Needs testing · **Environment:** live server with real players and the Items pack

Tried on a local server with a simulated player on 2026-12-31: vein mining, tree felling (a log pillar stays), the 3×3 tunnel, smelting, pocketed drops, replanting, no fall damage at home, Last Stand and its cooldown, the axe and arrow effects, monsters ignoring a sneaking player, half the levels kept, no natural monsters at home, glowing strangers, the border stone, the charter with its confirmation and its refusal at war, and a trophy payment taken from the vault.

- [ ] The other perks in play: combo, opener, shield bash and mark, arrow return, sculk silence, double loot, bounty, ore chime, refund, tool care, twins, thrift
- [ ] A shield bash and Last Stand feel fair in PvP and in a battle
- [ ] Border stone: every recipe crafts it, the limit in the land office rises, and the stone is refused at the era's cap
- [ ] Sneaking with a border stone draws the borders for ten seconds in a real client
- [ ] The charter: the leader sees the warning, a second use clears the path for the whole server to see, and sneaking gives only the picks back
- [ ] Trophies show with their icons in Progress and fill from the vault
- [ ] Armoury, Observatory and Sanctum: a sensible build passes, and the larger Citadel too

### One tree per path, new balance and a free change of path · new

**Kind:** Needs testing · **Environment:** live server with real players

Tried on a local server with a simulated player on 2027-01-01, on copies of the live countries: the four countries with a path got their points back and a free change, and kept everything else; picking from the root to a capstone, the second capstone refused, the change refused at war, used once and then locked, and the charter kept while the change is free. The menu passed the offline renderer in both languages and the in-game self-test, and was not seen in a real client.

- [ ] The uneven trees (2027-01-01: 12 to 14 nodes, 7 points, a title at 3 nodes): links that skip an era, branches that end early
- [ ] Paths in `/country`: each tree, its icons and links, clicking nodes and the three era perks at the bottom
- [ ] A player without a country opens Paths and looks through a tree; Choose is off and says why
- [ ] The leader of an existing country is told about the free change on joining, changes the path once, and the second try asks for a charter
- [ ] A country over its chunk limit after losing path chunks keeps its land and can't claim more
- [ ] Path of War: a lock picked or a chest cracked in a raid takes 3% off the next era once per victim in 3 days, a won battle 6%, and never more than 12% in all
- [ ] Path of War: `/country move` carries the land, the map and Dynmap follow, and the old land is open to all
- [ ] The new numbers feel fair in PvP, mining and farming; Ghost, Ambush and Charge in a fight
