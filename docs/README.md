# Countries

A Paper (26.4) plugin for creating and managing countries.

## Commands

| Command | Description |
| --- | --- |
| `/country create <name>` | Found a new country (you become the leader). |
| `/country` | Open the Charter Hall menu. |
| `/country invite <player>` | Invite an online, country-less player (valid 60s). Needs the `invite` rank permission. |
| `/accept <player>` | Accept a pending invite from that inviter. |
| `/country leave` | Leave your country (a leader must hand it over or disband first). |
| `/country disband` | Disband your country (leader only). |
| `/country rename <name>` | Rename your country (leader only). |
| `/country info [name]` | Show name, leader, members and land. |
| `/country list [page]` | Browse all countries in chat, 10 per page. |
| `/country registry` | Open the list of countries. |
| `/country promote <player>` | Raise a lower-ranked citizen one rank. |
| `/country demote <player>` | Lower a lower-ranked citizen one rank. |
| `/country kick <player>` | Exile a lower-ranked citizen. |
| `/country transfer <player> [confirm]` | Hand the country to another citizen (leader only). Without `confirm` it asks first, with a clickable [Confirm]. You take the rank just below leader (Noble by default). The member screen's **Make leader** button does the same after a confirm dialog. |
| `/country flag` | Make the banner in your main hand the country flag (leader only). |
| `/country flag design <base dye> [pattern:dye]...` | Set the flag from a base colour and up to 6 pattern layers, e.g. `white stripe_top:red border:black` (leader only; the flag menu uses this). |
| `/country era` | Show era progress and requirements. |
| `/country building` | Check the building you stand in against the next era's building (also **Check building** on the era progress screen). |
| `/country building info` | What the next era's buildings need. |
| `/path` | Show your path, its tiers and abilities. |
| `/path list` | List every path with a short pitch. |
| `/path info <path>` | Show all tiers and buffs of a path. |
| `/path choose <path>` | Pick the country's path (leader only, final by default). |
| `/path pick <node>` | Spend a path point on a node of your path's tree (leader only). |
| `/path respec` | Clear every node (free once per tree column reached, otherwise it costs diamonds). |
| `/path tree [country]` | Show a country's tree and picks. |
| `/path use <ability> [player]` | Fire an unlocked path ability (Amnesty names a citizen). |
| `/country claim [x z]` | Claim the chunk you are standing in, or the given chunk within `claim.remote-radius`. |
| `/country unclaim [x z]` | Release the chunk you are standing in, or the given chunk. Refused when it would cut the homeland or an outpost in two. |
| `/country map` | Open the land map. |
| `/country ally <invite\|accept\|disband\|list> [country]` | Propose, accept, end or list two-country alliances (leader only, except `list`). |
| `/country ally access [country] [none\|doors\|build\|containers]` | Without arguments, list what each ally may do on your land; with them, set it for one ally (leader only). |
| `/country alliance create <name>` | Found a named alliance of several countries (leader only). |
| `/country alliance invite <country>` / `accept [alliance]` | Invite a country in (lasts `alliances.invite-seconds`) / join one that invited you. Joining allies you with every member (leaders only). |
| `/country alliance leave` / `kick <country>` / `disband` | Leave; the founding country may also remove a member or disband. Below two members the alliance dissolves and its land goes wild. |
| `/country alliance info [alliance]` / `list` | Members and common land / every alliance. |
| `/country move [confirm]` | Nomads only (Path of War): carry the homeland, in its shape, to where the leader stands. Every 3 days, never at war or during a raid. |
| `/country alliance claim [x z]` / `unclaim [x z]` | Claim or release common alliance land (needs the `claim` rank permission). |
| `/country war <country>` / `/country peace <country>` | Declare war / offer or accept peace (leader only). |
| `/country raid` | Whether your land can be raided right now: state, grace or shield time left, defenders, intruders, damage waiting to be restored. Then your breach charges: lit today, crafted by your country today, when the counts start again, and your charges in each raid running now. The Raids tile in `/country` shows the same. |
| `/country battle [prize]` | Your country's planned or running battle: start, camp, fighters, your lives, charges and TNT used, and any debt from a lost one. `prize` opens the winner's choice. |
| `/country rating [player]` | A player's social rating and their country's. |
| `/country ui size <0.5-1.5>` | Make your own menu panel smaller or larger. |

`/c` is an alias for `/country`. `/path ...` and `/accept` are short forms of
`/country path ...` and `/country accept`. `/country help` lists every command. Country names
may contain spaces and tab-complete word by word.
By default a name is 3–32 Latin or Ukrainian letters, digits, underscores and spaces, with an
apostrophe (`'`, `’` or `ʼ`) allowed between two letters, as in Подвір'я
(`country.name-pattern` and `country.name-max-length` in `config.yml`). The three apostrophes
count as one, so Подвір'я and Подвір’я are the same country.

Admin: `/country admin <complete|revoke|setera|setleader|setpath|setpick|pathinfo|reload|uitest|rating|grace|shield|breach> ...`,
from the console too. `uitest` checks the menus on the live server (see [UI.md](UI.md#testing)).

## Permissions

| Permission | Default | Grants |
| --- | --- | --- |
| `ucucraft.countries.use` | everyone | Player commands. |
| `ucucraft.countries.admin` | op | Everything below. |
| `ucucraft.countries.admin.criteria` | op | `/country admin complete` and `revoke` (admin era criteria, and `building:<id>` to approve or turn down a building that waits for staff). |
| `ucucraft.countries.admin.setera` | op | `/country admin setera`. |
| `ucucraft.countries.admin.setleader` | op | `/country admin setleader <country> <player>`: make a citizen the leader, for a country whose leader is gone. The old leader becomes Noble. |
| `ucucraft.countries.admin.setpath` | op | `/country admin setpath`. |
| `ucucraft.countries.admin.reload` | op | `/country admin reload` and `uitest`. |
| `ucucraft.countries.admin.raids` | op | `/country admin rating`, `grace`, `shield`, `breach` and `battle`. |
| `ucucraft.countries.admin.bypassclaim` | op | Build, fight and open containers on any land; never counts as an intruder. |

What a citizen may do inside their own country (invite, claim, withdraw…) is set by rank
permissions in `config.yml` (`ranks:`), not by server permissions.

## Messages

Every message lives in `lang/<language>.yml` (country, land, raids, menus),
`lang/eras/<language>.yml` (eras, vault, admin) and `lang/paths/<language>.yml` (paths and
abilities). English (`en`) and Ukrainian (`uk`) ship; `language:` in `config.yml` picks one.
Each file starts with its chat prefix: `[Countries]` in aqua, `[Eras]` in gold, `[Paths]` in
light purple (`[Країни]`, `[Епохи]`, `[Шляхи]` in Ukrainian). New keys are added to the server's
files on start, so edits are kept.

Names written in the configs are English. A language file may translate them by id:
`era.<id>` (eras file), `path.<id>.display` / `.description` / `.tiers.<era>.display` /
`.tiers.<era>.description` and `ability.<id>` (paths file), `rank.<id>`, `rating-tier.<id>`
and `requirement.<id>` (main file). The bundled `uk` files translate all of them.

| Where | What |
| --- | --- |
| Chat | Commands, invites, diplomacy, raid alerts, era and path news. |
| Title | The country or wilderness name on crossing a border (`titles:` in `config.yml`). |
| Boss bar | During a raid: citizens see "Raid on your land" with the intruder count (red, drains after a breach charge); raiders in open land see whose land it is and, with no defender near, how long it stays open (yellow). `raid.alerts.boss-bar: false` turns it off. |
| Menus | The floating Charter Hall menus (`/country`). |

## Configuration

- `config.yml` — language, invite and diplomacy timings, name rules, ranks,
  announcements, page size, vault size, claim limits and protection, titles, placeholders,
  dynmap and the land map range (full reference: [CONFIG.md](CONFIG.md)).
- `ui.yml` — menu panel size, distance, controls, interruption rules, sounds and colours
  (full reference: [UI.md](UI.md)).
- `eras.yml` — the twelve-era ladder, its requirements and what each era unlocks. An era
  unlocks crafting: a vanilla item (`IRON_INGOT`), a family (`"*COPPER_LANTERN"`) or a UCUCraft
  Items custom item (`item:rose_gold_ingot`). Looted gear works for anyone; only the items in
  `settings.gate.use-and-place` (the redstone parts) also wait for their era to be placed or used.
  Items in `settings.gate.never` (netherite armour) can't be made or worn in any era; a blacksmith
  with Netherite Temper in the Skills plugin gets that protection from diamond armour instead.
  Seven eras also need a building (`buildings` at the end of the file, see [Era buildings](#era-buildings)).
- `paths.yml` — the paths, the eras that unlock their tiers and every buff number
  (full reference: [PATHS.md](PATHS.md)).
- `lang/<language>.yml`, `lang/eras/<language>.yml`, `lang/paths/<language>.yml` —
  every player-facing message (MiniMessage formatted).

Countries persist to `countries.yml`, land to `claims.yml` (`claims`, `outposts` and
`alliance-claims`), named alliances to `alliances.yml`; invites live in memory only.

### Land claims

A country's chunk allowance comes from its era when that era defines one
(`base-chunk-limit + additional-chunks-per-player × members` in `eras.yml`), otherwise from
`claim.base-limit + claim.per-member-bonus × members` in `config.yml`; path `claim-limit`
buffs are added on top. A base limit of `0` means unlimited. With `claim.require-adjacent`
enabled the first claim can go anywhere and every later one must touch existing land.

#### Outposts

A claim that touches neither the homeland nor an outpost founds an **outpost**, such as a fort on
another island. Outposts have an allowance of their own: the highest era under `outposts.by-era`
that the country has reached sets how many separate outposts it may hold (`count`) and how many
chunks they may have between them (`chunks`); a new outpost must also be `outposts.min-distance`
chunks from the homeland. Claims touching an outpost grow it; claims touching the homeland count
against the main allowance even when they also touch an outpost. A country that releases its whole
homeland founds a new one with its next free-standing claim. Outposts are country land in every
other way: protected, raidable and shown in the country's colour.

#### Alliances and shared land

Allies may act on each other's land as far as the land's owner allows:
`alliances.default-access` (`build` out of the box: doors, blocks and buckets, but no chests) until
the leader sets a level per ally with `/country ally access`. Allies never count as raiders.

A **named alliance** (`/country alliance`) groups several countries; joining it allies a country
with every member, and members can't break off from each other with `/country ally disband` while
in it. With `alliances.land.min-members` members it may claim **common land**, up to
`alliances.land.chunks-per-member` × members. The first chunk can go anywhere; later ones must
touch alliance land or a member's land. Citizens of every member country may build and open chests
there, and no one else may; it is never raided, breach charges don't harm it, explosions, fire and
mob griefing are blocked, and PvP follows `claim.protection.pvp`. Alliance land shows on the land
map (blue for members, like an ally's), on Dynmap and as an entry title. An alliance left with one member
dissolves and its land goes back to the wild; a disbanded country leaves its alliance.

Claimed land is protected out of the box (`claim.protection.*`: building, containers,
buckets, explosions, fire, mob griefing, and PvP in `war-only` mode by default) and the same
data is exposed through the API: another plugin asks `CountriesAPI#canBuild` whether a player may
build at a spot before it changes blocks there.

### Raids

Land is closed (fully protected) unless its citizens are around: while one who isn't AFK is
on it or within 7 chunks, and for 5 minutes after the last one leaves, outsiders may break and
place blocks (three times slower than usual) and use doors. Chests stay locked. Citizens get an anonymous "someone is
intruding" alert when an outsider steps on their land; the Shadows path and the Thief class
delay it. New countries get 24 hours of grace, a raided country a 2-hour shield, and raid
damage comes back 30 minutes after the raid. A crafted **breach charge** breaks blocks on open
land, where plain TNT does nothing, but never chests, and the owners hear it. On closed land, with
every citizen away or AFK, it fizzles. Chests within 3 blocks crack instead and
spill a tenth of what they hold, which the raiders keep. Charges are capped: 3 per raid on one
country, 2 per player and 4 crafted per country each day. A **social rating** drops for griefing
(more for the War path) and comes back with time, defending and peace; it lengthens or
shortens grace and shields and colours names through placeholders. Full reference:
[CONFIG.md](CONFIG.md#raids).

### Battles

Two countries at war can also fight an arranged **battle** for the homeland or an outpost: a camp,
siege ladders, capped explosives, three lives each, a white flag to give up, and a prize for the
winner. Leaders arrange them with `/ticket battle` (UcucraftTickets). See [CONFIG.md](CONFIG.md#battles).

### Paths

The leader picks one path for the country (`/path choose <path>`) after looking through any of their
trees in the menu; changing it later takes a Path Charter. Every country on a path gets its three **era
perks** (Copper, Golden and Netherite by default). The path's **tree** starts at one root in the Copper Age
and forks into three branches of different shapes, 12 to 14 nodes in all: some run to a Netherite capstone,
some end early. A country holds only one of the path's two capstones. It earns a **path point** at seven eras
(Copper, Iron, Golden, Gunpowder, Diamond, Relic, Netherite), and the leader spends one per node with
`/path pick <node>` or on the tree in the menu, which buys about half of it. Three nodes in one branch
earn its title. `/path respec` clears every node: free once after each tree column the country reaches,
otherwise 8 diamonds and a 24-hour wait, and never during a war.

| Path | Branches |
| --- | --- |
| War | Vanguard (melee), Bulwark (defence), Skirmisher (ranged) |
| Shadows | Infiltrator (stealth), Cutthroat (ambush), Smuggler (sea) |
| Industry | Delver (mining), Builder (building), Harvester (farms, wood, fish) |
| Trade | Settler (land), Merchant (bounties, cheaper eras), Navigator (sea) |
| Diplomacy | Envoy (alliances), Neutral (protection, war notice), Herald (rating) |

New countries have **no path** until the leader picks one; nothing is assigned automatically.

Five paths ship by default: War, Shadows, Industry, Trade and Diplomacy. Adding a sixth is a
`paths.yml` edit — no code. Each tier lists `effects`, and every effect type is generic:

| Type | Effect |
| --- | --- |
| `attribute` | Any Bukkit attribute (attack damage, armor, max health, sneaking speed, ...). |
| `potion` | A potion effect kept up while the scope holds. |
| `damage` | Multiplies damage dealt or taken, optionally only for listed damage causes. |
| `drops` | Multiplies block yields, optionally only for listed blocks. |
| `claim-limit` | Extra chunks, flat and per member. |
| `era-cost` | Multiplies the resource requirements of the next era. |
| `nomad` | No buildings for the earlier eras, and `/country move`. |
| `plunder` | Raids and won battles make the next era cheaper. |
| `ability` | Activated buff on a cooldown, fired with `/path use <id>`. |
| `intrusion-stealth` | Delays the intrusion alert the player sets off on foreign land. |
| `on-kill` | A potion for a few seconds after a kill. |
| `standing` | Social rating terms: daily bonus, smaller losses, a floor, treaty bonus, tier bonus, named alerts. |
| `raid-terms` | Longer raid shields, raids only by enemies at war, notice before a war starts, longer offers. |
| `battle-terms` | Battles the country starts: shorter notice, shorter break before the same defenders. |
| `alliance` | Chunks and era discounts per ally; allies on your land share your at-peace buffs. |

Every effect takes an optional `scope` — one condition or a list that must all hold:
`always`, `own-claims`, `foreign-claims`, `enemy-claims`, `any-claims`, `wilderness`,
`at-war`, `at-peace`, `day`, `night`, `sneaking`, `underground`, `in-water`, `holding-shield`,
`holding-sword`, `holding-axe`, `holding-bow`, `holding-crossbow`, `holding-trident`. That is how "+2 hearts on
your own land" or "invisible while sneaking on foreign soil" are expressed without code.

Admins can override a choice with `/country admin setpath <country> <path|none>`, set or
remove nodes without the rules with `/country admin setpick <country> <node> [off]` (or
`setpick <country> clear`), and see what a country's path adds up to with
`/country admin pathinfo <country>`. `/country admin reload` re-reads `paths.yml` live.

**Full configuration reference: [PATHS.md](PATHS.md)** — every setting, every effect field and
its default, stacking rules, and recipes for adding a path or moving a node.

### Server land

`server-land` in `config.yml` names chunks that belong to the server: the five camps at the starting places.
Nobody can claim, build, break, burn, raid or place a war camp there, explosions and pistons spare it, and
fighting is off (`pvp`). Chests, doors and workstations are open to everyone. Operators (`ucucraft.countries.admin.bypassclaim`)
may build. Each place has a name, a colour and a list of chunks; it is drawn on Dynmap and on the land map.

### Location titles

Entering a country's land, an alliance's land or a server camp shows its name across the screen, the
country's in the colour of its rating. The same happens on login. Leaving for open land shows the
wilderness title; disable it with `titles.wilderness.enabled: false`. The same land's title comes back
after `titles.repeat-seconds` (60) at the earliest, so pacing across a border does not spam.

If the separate `Titles` plugin (`../ucucraft-titles`) is installed and this plugin was built with it, Titles
handles movement detection, the cooldown and the animation instead.

Texts live in `lang/<language>.yml` (`title-country`, `subtitle-country`,
`title-wilderness`, `subtitle-wilderness`). `config.yml` picks which style Titles renders
them with (`titles.style`, default `country`) and the priority used when another plugin
names the same spot. Animations, timings and the cooldown live in `plugins/Titles/config.yml`
— see `../ucucraft-titles/README.md`.

## PlaceholderAPI

Installed automatically when PlaceholderAPI is present. The namespace is
configurable via `placeholders.identifier` (default `country`).

| Placeholder | Value |
| --- | --- |
| `%country%` / `%country_name%` | Country name, or `placeholder-no-country`. |
| `%country_leader%` | Leader's name. |
| `%country_members%` | Member count. |
| `%country_member_names%` | Comma-separated member names. |
| `%country_allies%` / `%country_wars%` | Ally / enemy count. |
| `%country_era%` / `%country_era_index%` | Current era display / index. |
| `%country_path%` / `%country_path_id%` | Chosen path display / id. |
| `%country_path_tiers%` | Number of unlocked path tiers. |
| `%country_chunks%` / `%country_chunk_limit%` | Homeland chunks / allowance. |
| `%country_outposts%` / `%country_outpost_chunks%` | Separate outposts / chunks they hold. |
| `%country_alliance%` | Name of the country's named alliance, or none. |
| `%country_here%` | Country owning the chunk the player stands in. |
| `%country_has_country%` | `true` / `false`. |
| `%country_tag%` | `Name ` with a trailing space for a member, the name in the colour of the country's rating (red bad, yellow neutral, green good); empty otherwise, for chat formats (LPC on the live server). |
| `%country_rank%` | The player's rank in their country. |
| `%country_rating%` / `%country_rating_exact%` | The player's rating, rounded / to one decimal. Works without a country. |
| `%country_rating_tier%` / `%country_rating_tier_display%` | Tier id (`hostile` … `revered`) / coloured tier name. |
| `%country_rating_color%` | The tier's colour as a legacy code, for colouring names in tab. |
| `%country_country_rating%` and `_exact`, `_tier`, `_tier_display`, `_color` | The same for the player's country. |
| `%country_raid_state%` / `%country_raid_state_display%` | `open`, `closed`, `grace` or `shield` for the player's country / its display text. |
| `%country_grace_left%` / `%country_shield_left%` | Time left, such as `2h 5m`; empty when there is none. |
| `%country_intruders%` / `%country_defenders%` | Intruders spotted on the player's land / citizens keeping it open. |
| `%country_here_state%` | Raid state of the land the player stands on; empty in the wilderness. |
| `%country_afk%` | Whether Countries counts the player as AFK. |

Output uses legacy colour codes, so it drops straight into tab, scoreboard and
chat plugins. For example, a TAB name format of `%country_rating_color%%player%` colours each
name by its rating tier.

## API

Other plugins read country and chunk data through `CountriesAPI`. Add
`depend: [Countries]` to your `plugin.yml` and grab the service:

```java
CountriesAPI api = CountriesProvider.get();

api.getCountryOf(player).ifPresent(country ->
        getLogger().info(player.getName() + " leads " + country.claims().size() + " chunks"));

// Who owns the ground under the player?
String owner = api.getCountryAt(player.getLocation())
        .map(CountryView::name)
        .orElse("wilderness");

// Protection hook
if (!api.canBuild(player, event.getBlock().getLocation())) {
    event.setCancelled(true);
}

Relation relation = api.getRelation(attacker, victim); // SELF / ALLY / WAR / NEUTRAL

double rating = api.getRating(player.getUniqueId());   // 0..100
String tier = api.getRatingTier(player.getUniqueId()); // hostile .. revered
String colour = api.getRatingColor(player.getUniqueId()); // dark_red, yellow, #hex ...
String tagColour = api.getCountryRatingColor(country.id()); // the same for a whole country
String state = api.getRaidState(countryId);            // open / closed / grace / shield
boolean away = api.isAfk(player);
boolean battle = api.isBattleZone(location);           // raid rules rest here
boolean open = api.isOpenFor(player, location);        // may this player raid here now

// Era gates keyed by stable era id (Fishing checks rods this way)
boolean reached = api.getCountryOf(player).map(CountryView::eraIndex).orElse(0)
        >= api.eraIndexOf("iron-age");                 // -1 when no era has that id
```

`canBuild` answers for the land's owners only (wilderness or your own country): it does not
know about open land. To soften intrusion alerts from another plugin, register an
`IntrusionStealth` with the `ServicesManager`; Countries adds up every provider's delay. The
Skills plugin registers one for the Thief class.

Three more hooks serve the sibling plugins; each is null in older builds:

- `api.locks()` (`LockService`): whether a container is locked for a player, why its lock can't be
  picked now, and what a try and a picked lock cost. UcucraftSkills runs the lockpick on it.
- `api.battles()` (`BattleService`): arrange, answer, move and cancel battles. What happens in one
  arrives as a `BattleEvent`; `last()` marks the final event of a battle. UcucraftTickets uses both.
- `LeaderCheck`, registered with the `ServicesManager`: asked before a leader declares war while
  battles are on. It returns what the leader still has to do, or null.

`CountriesProvider.get()` is a thin wrapper over the Bukkit `ServicesManager`, so
`Bukkit.getServicesManager().getRegistration(CountriesAPI.class)` works too.
Every `CountryView` collection is unmodifiable — the API is read-only.

## Building

Requires JDK 25 (the Gradle toolchain auto-provisions it if it isn't already installed).
To include the optional location-title adapter, place the Titles checkout in `../ucucraft-titles` before building. Gradle includes it as a composite build when present, and `runServer` installs its jar into the test server.

```
./gradlew build
```

The jar is produced at `build/libs/countries-<version>.jar`. Drop it into a
Paper server's `plugins/` folder, together with
`../ucucraft-titles/build/libs/ucucraft-titles-<version>.jar` if you want location titles.

### Note: non-ASCII project path

If the project path contains non-ASCII characters (e.g. Cyrillic), the
`gradlew` / `gradlew.bat` launcher scripts fail to resolve the wrapper
classpath. Build with a relative classpath instead:

```
java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain build
```

Or clone the project to an ASCII-only path.

## Testing on a live server

```
java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain runServer
```

`run-paper` downloads and launches Paper 26.4 with the plugin installed.

## Charter Hall menus

`/country` opens the Charter Hall on your screen, over the world. Move the mouse to point at a
button and click it, sneak to go back, and press F to close. Menus need the small resource pack
sent on joining, which players have to accept (`overlay.pack.required` in `ui.yml`). Screens: the hall, the list of countries,
each country's record and citizens, a draggable land map for claiming, diplomacy, era progress
with a page for every era (its crafts open their recipes), the treasury, the flag designer and paths. Buttons run the same
checks as the chat commands, and what a command would have said shows in the panel's status
bar.

The plugin serves that pack on the game port, so no other port has to be open. No datapack is
needed. Controls, what happens when an inventory, a dialog,
chat or a potion effect interrupts the menu, how to customise it, and how it is tested are
described in [UI.md](UI.md).

- **Treasury**: the vault page on the left, your own inventory on the right. Click a vault
  stack to take it, right-click to take half; click one of your stacks to store it,
  right-click to store half. The wheel turns vault pages. Era reserve caps still apply. The
  leader's Access button opens vault access, where clicking a citizen grants or revokes
  withdrawals.

The optional datapack (`build/distributions/countries-dialogs.zip`) now only carries the
regional enchanting-table recipe; the menus no longer need it.

Current era payments and the regional enchanting-table recipe are in the [progression guide](../../ucucraft-map/PROGRESSION.md).

## BlockShips fleet access

Use the UCUCraft BlockShips build with DefCoreLib. The mapping under `blockships.eras` in Countries config applies to player recipes, claimed crafters, launch, assembly and piloting. Wilderness crafters and players without a country use the first era. Unknown configured era IDs lock their entries. Passengers can ride at any era. [Fleet tiers](https://github.com/ucucraft/ucucraft-map/blob/main/PROGRESSION.md#ships-on-the-current-ladder)

## Era buildings

Seven eras ask for a building as one of their requirements (`type: building` in `eras.yml`); the
other five ask for none. A citizen stands inside it and runs `/country building`, or presses
**Check building** on the era progress screen. Clicking the building there, or on any era's page,
shows what its room needs and every block that counts.

The check fills the room from where the player stands, through open blocks. Doors, glass and
furniture are solid, so they close a room off, and rooms joined by open doorways count as one
building. A room with more air than `settings.buildings.max-volume` (4000) counts as open to the
sky. Every column of the room must be on the country's own land. What the room holds is every block
in it plus every solid block touching it; a door or bed counts once. Floor tiles are the columns
the room covers, furniture included. The stone share is taken over the full wall, floor and roof
blocks only.

| To reach | Building | Needs | Checked |
|---|---|---|---|
| Settlement | Hut | 6 floor tiles, bed, door, crafting table | at once |
| Foundry Age | Workshop | crafting table, 2 furnaces, a work station, 2 glass, 2 lights | at once |
| Iron Age | Forge | blast furnace, smithing table, grindstone, 60% stone or brick | at once |
| Age of Mechanisms | Townhouse ×2 | each: 24 floor tiles, 2 beds, 4 glass, chest or barrel | at once |
| Golden Age | Town Hall | 48 floor tiles, bell, 2 banners, 6 glass, 50% stone or brick | by staff |
| Age of Gunpowder | Library | 15 bookshelves, lectern, enchanting table | by staff |
| Netherite Age | Citadel | 96 floor tiles, heavy core, enchanting table, 15 bookshelves, brewing stand, ender chest, 70% stone or brick | by staff |

A building with `review: auto` counts the moment it passes. One with `review: staff` must pass the
same check first; then the player runs `settings.buildings.ticket-command`
(`ticket create country {message}`), so a Country progression ticket opens in their name with the
country, the counts and the coordinates. Staff look at it and run
`/country admin complete <country> building:<id>` to count it or
`/country admin revoke <country> building:<id>` to turn it down; online citizens are told either
way. Without UcucraftTickets, online staff with `ucucraft.countries.admin.criteria` get a chat line
and the console logs it.

Counted buildings are saved per country under `buildings.<id>` as the spot the check ran from.
A second Townhouse must be a room that doesn't hold that spot. Buildings are not checked again
later. `BuildingsTest` checks that each building's blocks can be crafted in the era before the
one it opens.
