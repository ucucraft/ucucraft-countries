# Menus

`/country` opens the Charter Hall, fixed on the player's screen over the world, with a cursor
that follows the mouse. It is built from display entities that only that player can see and
placed on the screen by a small resource pack the server offers when they join; no datapack or
client mod is needed.

## Screen overlay

The overlay pack replaces four of the 26.4 client's core vertex shaders and three fragment
shaders. Nothing else in the game changes: other text, items and the HUD draw as before.

- `text.vsh`, `item.vsh` and `entity.vsh` recognise the menu's vertices by where they are
  (`entity.vsh` because banners, heads and other items with a special model are drawn by the
  entity pipeline even inside an item display). Every menu entity
  stands at the viewer's eye, and its transformation lifts it 100,000 blocks up (the cursor:
  200,000). Nothing real is ever drawn that high above a camera, so the shader cannot mistake
  world geometry for the menu. Those vertices are drawn in screen space instead: the panel is
  fitted into `view.safe-area` for the actual window shape, in front of the world, without fog
  or lighting.
- The cursor carries the view direction the menu opened with. The shader draws it where the
  current view meets a plane in front of that direction, so it moves with the mouse every
  frame, with no server round trip. The server does the same sum with the player's rotation to
  know what is hovered and clicked (`Overlay`, mirrored by the tests).
- `position_tex_color` hides the crosshair and the hotbar while a menu is open. It knows from
  the camera position: the seat is moved by under 1/32 of a block so the eye sits on a block
  fraction no standing player has.
- Third person is held at the eye (`camera_distance` set to 0) while the menu is open.
- `entity` and `item` (both halves) leave out anything drawn within 2.2 blocks of the camera
  while a menu is open: the player's own arm, held item and, in third person, body. Mouse
  movement reaches the server only as the player turning their head, so the view still turns
  behind the panel as the cursor moves; without this, the arm and body would swing with it.
  Pixels are cut one by one, so a mob standing at that distance is cut cleanly.

The plugin serves the pack on the game port itself, at the address each player joined with,
so no other port has to be open. `PackSniffer` sits first on every new connection: a Minecraft
client's first two bytes are a packet length and packet id 0, so a connection starting `GE` or
`HE` can only be a web request. It gets the pack (or 404) and is closed, and every other
connection passes on untouched. Set `overlay.pack.port` to a number to serve it on a separate
port instead, or upload the pack elsewhere and set `overlay.pack.url`.

The pack is offered with any other plugin's packs, not instead of them, and it is required: a
game that refuses it leaves the server. With `overlay.pack.required: false` players may refuse
and stay, but no menu opens for them. Menus open only once it is loaded. A player still
downloading it is asked to wait a moment; one who declined it, or whose download failed, is told
so and offered it again. Losing the pack while a menu is open
closes the menu. Only with `overlay.enabled: false` do menus open in the world, floating in
front of the player, for everyone. `/country admin uitest` prints the pack's hash, where it is
served from, and the sender's status.

The pack targets resource pack format 104 (26.4). Another pack that replaces `core/text.vsh`,
`core/item.vsh` or `core/position_tex_color` and loads above it turns the overlay off for that
player: menus are then invisible, so leave such packs below this one or disable
`overlay.enabled`. The shaders are built from `view.safe-area`, the panel size and
`overlay.pointer-reach`. Changing those, or anything under `overlay:`, needs a restart.

## Controls

| Input | Effect |
| --- | --- |
| Mouse | Moves the cursor (the diamond; the crosshair when menus are in the world). The thing under it lights up and the status bar shows what it does. |
| Left or right click | Presses the highlighted button. In the treasury right-click moves half a stack. |
| Hold right click | Drags the land map. The client repeats the click every 4 ticks while held; a drag lasts 7 ticks past the latest one. |
| Scroll wheel | Scrolls the list under the cursor, or the screen itself. The hotbar does not change. |
| W A S D | Moves the land map; A and D step through eras on an era page. Held keys repeat. |
| Jump | On the land map, jumps between your country's patches of land. |
| Sneak | Goes back: closes a confirmation, then the current screen, then the menu. |
| F (swap hands) | Closes the menu. |

The player sits on an invisible seat while the menu is open and is put back where they stood
when it closes. `/country ui size <0.5-1.5>` makes the panel smaller or larger for that player
only. The setting is kept between sessions.

## Screens

- **Charter Hall**: the viewer's country card (citizens, land allowance, era, next-era progress,
  path) and tiles leading to every other screen. Someone without a country sees tiles to found
  one, answer invitations, browse countries, view the map and look through the paths. Other plugins can add tiles (see
  below). With more than six tiles the grid gets a fourth row and each tile puts its icon
  beside the text instead of above it.
- **Raids**: on the left, your land's raid state (closed, grace, open, defended, shield), what
  it means, citizens near against the number that opens it, intruders, blocks waiting to be
  restored, the country rating and what a breach charge cracks. On the right, the viewer's
  breach charges: lit today and crafted by the country today against their caps (the bar
  turns red at the cap), when the counts start again, and the raids running now with the
  charges used in each. Someone without a country sees only their own charges.
- **Countries**: three-by-three cards (flag, name in its relation colour, citizens, land, era),
  with your own country first and the rest ordered by citizens. There is no search, filter or
  sort, because a server has few countries. Scroll for more.
- **Country**: the flag, name, era, path and figures, then the citizens list. Clicking a fellow
  citizen opens their card, where you can promote, demote, grant vault access or kick them.
  Your own country also has invite, treasury, flag, rename, and disband or leave. Another
  country has join (when invited), alliance, peace and war buttons. Buttons the viewer may not
  use are greyed out, and their tooltip says why.
- **Land**: a terrain map, north up, centred on the player. Each chunk is 2 × 2 squares, each
  the average map colour of the surface blocks in that quarter (shaded by slope, as on a
  vanilla map). Claims are tinted in their relation colour over the ground; unknown ground is
  a faint checker. Hold right click and move to drag, scroll to zoom (4 steps), WASD to pan.
  **My land** (or jump) cycles through the country's patches of land, largest first; **Center**
  returns to the player. The view stays within `menu.map.pan-range` chunks of the player or of
  any of the country's land. Clicking wild land claims it, clicking your own land asks before
  releasing it, clicking another country's land opens its record. Chunks beyond
  `claim.remote-radius` are dimmed.
- **Diplomacy**: offers waiting for an answer, allies and wars, and a link to every country.
- **Progress**: the era ladder, the current and next era, every requirement with its progress,
  what the next era unlocks, and the advance button. Every ladder icon and both era cards open
  that era's page. Items are drawn as icons, not named: a resource requirement shows each item
  with how many the vault holds of how many it takes ("One of" marks a choice), and the status
  bar names the item under the cursor. A building requirement shows the blocks it needs and
  opens the building's page.
- **Era**: one era in full: requirements (ticked for passed eras, live progress for the next
  one), what it unlocks (from `eras.yml`), ships (from `blockships.eras`), vault reserve caps as
  icons, land allowance and the path tiers it brings. Item requirements drop to the needed
  amounts where the row is too narrow for both numbers. Unlocked items are split into **Crafts**,
  those with a crafting or smithing recipe on the server, and **To place or use**, the rest.
  The icon rows fit the space left by the ships and perks and scroll when there are more. The
  arrows or A / D step through the ladder.
- **Building**: opened from a building requirement. On the left, everything the room must have:
  floor tiles, the share of stone, and each block group with its amount. Clicking a line (or
  W / S) shows on the right every block that counts for it, from `building-blocks` in `eras.yml`,
  over the rules: closed walls and roof, the most air a room may hold, own land, how many separate
  rooms, and whether staff look at it. **Check building** is there while the building belongs to
  the next era and doesn't count yet.
- **Recipe**: opened by clicking a craft on an era page. It shows the crafting grid (or the
  smithing table's template, base and addition) and the result with its count, for the
  server's own recipe: vanilla or a plugin's, preferring the one keyed like the item. An
  ingredient that accepts several items (any planks) shows the oak one and says "or similar".
  The arrows or A / D step through the era's crafts.
- **Treasury**: the vault page and the viewer's inventory side by side. Click moves a whole
  stack, right-click half. The era's reserve caps are icons under the inventory. The leader's Access button opens **Vault access**, a list of
  citizens where clicking one grants or revokes withdrawals.
- **Flag**: the banner preview, its layers, a dye palette and every banner pattern. The leader
  picks a base colour, adds up to 6 layers and raises it (`/country flag design`); "From hand"
  still takes the banner in the main hand. Other players see the flag read-only.
- **Paths**: your path, the next era perk, abilities with their cooldowns, and every path. Opening one
  shows its **whole tree**, also to someone who hasn't chosen it or has no country: a column per era, the
  root on the left and three branches forking off it. Clicking a node shows it in the strip below. The
  row at the bottom holds the path's three era perks, green once they are active. The leader picks nodes on the
  country's own tree and chooses the path on the others.

Every action runs the same `/country` subcommand that chat uses, with the same checks. What
the command would have printed appears in the status bar instead of chat. A risky action
(disband, leave, kick, war, release land, a final path choice) asks for confirmation first.
Text input such as a country name or a player to invite opens a vanilla dialog. The menu waits
behind it.

## What happens when the game interrupts

| Event | Default | Configurable as |
| --- | --- | --- |
| Opening an inventory, including from another plugin | The menu pauses and stays visible. Input is ignored. | `interruptions.inventory-open` |
| Closing that inventory | The menu resumes. | `interruptions.inventory-close` |
| A text dialog | The menu pauses until it is answered or cancelled. | — |
| Chat | Other players' messages are held back and delivered when the menu closes (`world.defer-chat`). Opening chat does not affect the menu. | — |
| A new potion effect | Nausea, blindness and darkness are hidden again on the player's screen. The FOV stays level. | `interruptions.effect-change`, `view.mask-effects` |
| Damage, teleport, world change, death, game mode change, leaving the seat | The menu closes and everything is given back. | `interruptions.*` |
| Logout, plugin disable or reload | The menu closes. Leftover entities are removed on the next start. | — |

The menu does not open in a vehicle, in water, while on fire, while gliding or falling, while
asleep, in spectator mode, or within `world.combat-seconds` of taking damage. The player gets a
message explaining why.

While a menu is open the player's hands are hidden on their own screen (except in creative),
masked effects are hidden on their client only, and a temporary speed modifier keeps speed and
slowness from changing the field of view. All of this is undone when the menu closes, and the
server keeps the effects the whole time.

## Customising

`plugins/Countries/ui.yml` holds the panel size, distance, safe screen area, input timing,
interruption policies, sounds, colours and calibration. `/country admin reload` reads it again.
Menus opened afterwards use the new values.

Text lives in `lang/<language>.yml` under the `ui-*` keys. Write those keys as plain text,
because the theme colours them. Keys shown as plain text, such as the empty-state messages,
must not contain MiniMessage tags. The test suite checks this.

### Colour tokens

Set any of these under `theme:` as `#RRGGBB` or `#AARRGGBB`.

| Token | Default | Used for |
| --- | --- | --- |
| `panel` / `panel-edge` | `#F01A2025` / `#FF3D4A52` | Panel fill and border |
| `header` / `footer` | `#FF232C32` / `#FF151A1E` | Title bar, status bar |
| `overlay` | `#B0080B0D` | Dimming behind confirmations |
| `surface`, `surface-hover`, `surface-active`, `surface-disabled`, `surface-sunken` | dark greys | Buttons, cards, lists |
| `accent`, `accent-hover`, `accent-text` | gold | Primary buttons, highlights, progress bars |
| `text`, `text-muted`, `text-dim`, `title` | cream to grey | Text levels |
| `success`, `warning`, `danger`, `danger-surface`, `danger-hover`, `info` | | States, risky buttons |
| `relation-own`, `relation-ally`, `relation-war`, `relation-neutral` | green, blue, red, gold | Country names and chips |
| `bar-track`, `bar-fill`, `bar-done` | | Progress bars |
| `map-own`, `map-claimable`, `map-ally`, `map-enemy`, `map-foreign`, `map-wild`, `map-closed`, `map-far`, `map-you`, `map-cursor` | | Land map |

Keep text readable: the tests fail when any text has a contrast below 3:1 against what is
drawn behind it, in every hover state.

### Calibration

The entity transformations assume the vanilla font (a space is 4 pixels and a line is 10) and
vanilla item models, drawn with the inventory (GUI) transform so flat items and blocks are the
same size (`gui-item-unit`; the old `item-unit` key is no longer read). The client's item display
turns every item half a turn before drawing it, which would show icons from behind (flat items
mirrored, heads from the back), so the panel turns them back; `item-flip: true` leaves the
client's turn in place for packs whose models face the other way. A resource pack that changes either can make backgrounds and text drift
apart. Change the `calibration:` values in that case, then confirm the result with
`/country admin uitest live`.

## Performance

- Each element is one display entity. The budget is 420 per screen. The land map is a
  `Pixels` grid drawn as one text entity per row: each square is a glyph from the pack's
  `countries:map` font (an 8 × 8 white square, then a −1 back-step so squares touch), coloured
  per run, so the whole map costs as many entities as it has rows. All entities are sent only to the viewer
  (`visibleByDefault = false`) and are never saved with the chunk.
- Screens are retained. Each redraw is diffed against what the client already has, and only
  changed entity fields are sent. Hovering a button changes one or two colours. Dragging or
  panning the map rewrites the row texts in place and spawns nothing.
- Map colours come from `MapColors`: for each chunk, the top blocks' `getMapColor()` averaged
  per quarter. At most 10 chunks are sampled per tick; generated chunks that are not loaded are
  loaded asynchronously, 4 at a time. Results are cached (60,000 chunks, fresh for 10 minutes).
- Redraws happen only when something changed: input, a result arriving or expiring, or a
  screen's refresh interval (the land map refreshes every second, other screens every two).
  An idle open menu costs one ray–plane intersection per tick. On the overlay the cursor is
  moved by the client's shader every frame and costs the server nothing.
- Colour and position changes fade on the client over `panel.animation-ticks`, which costs the
  server nothing.

## Testing

`sh gradlew build` runs the suite. No server is needed.

- **CoreTest**: font metrics, layout (grow, shrink, padding, grid, wrapping at the final width),
  stable keys, the diff, colours and the theme.
- **GeometryTest**: the panel stays inside the safe area and clear of the hotbar, health, XP,
  potion icons and boss bars. It checks 12 window sizes at every GUI scale, 0–2 boss bars and
  FOV 60–110, and that the largest player size (1.5) still stays on screen. It also checks that looking at any panel pixel puts the
  cursor on that pixel, that the entity rotation matches the panel frame, that rectangles cover
  exactly their bounds, and that FOV levelling works.
- **OverlayTest**: the overlay end to end, without a client. Draw ops go through the same
  entity placement the server sends, then through a Java copy of the overlay vertex shader.
  They must land where the layout put them (within a thousandth of the window, with float
  maths and the eye slightly off), fill the safe area without stretching on window shapes
  from 5:4 to 32:9, stack in layer order in front of the world with either depth convention,
  and put the cursor exactly over the pixel the server says is pointed at. It also checks that
  100,000 random world positions are never taken for the overlay, and that the camera flag is
  close and rarely set by chance.
- **OverlayPackTest**: the pack's files and stable hash, and that the halves which hide the
  player's own model agree on it. With `glslangValidator` installed, it compiles every shader
  in every variant the game uses, against stand-in includes and, when a
  26.4 client jar is on the machine, against the client's own.
- **PackServerTest**: the separate pack server serves the pack and nothing else, and
  connections that send nothing or too much cannot block downloads.
- **PackSnifferTest**: on the game port, web requests get the pack (also when they arrive in
  pieces) and are closed, while game handshakes, including ones whose first byte looks like
  `G` or `H`, and legacy pings reach the game byte for byte.
- **UiSessionTest**: inventory pause and resume, dialogs (also with an inventory opened during
  them), confirmations blocking the screen behind, effect remasking, closing on damage,
  teleport, death and every other close reason, click cooldown and disabled buttons. A fuzzer
  runs 300 random sequences of input and interruptions. After every step it checks that the
  client matches the frame, that input never acts while paused, and that closing leaves no
  entities and no lock behind.
- **ScreensTest**: every screen for a wanderer, a leader, a citizen and a stress case
  (24-character names, 99 citizens, 12 countries). Each is drawn from fixture data and the real
  `en.yml` and checked by `VisualLint`. The lint looks for text overflowing its box, overlapping
  or covered text, low contrast, colour tags printed as text, anything outside the panel, small or overlapping click
  targets, z-fighting, duplicate keys and the entity budget. The same checks run with every
  button hovered and after clicking every button (and confirming). It also tests that map
  panning stops at the range and that clicks claim or release the right chunk. It fails on
  missing lang keys.
- **Previews**: PNGs of every screen are written to `build/ui-previews`, including `-targets`
  versions that outline the click areas and two full-screen previews with the HUD drawn over
  them.
- **Golden snapshots**: `src/test/resources/ui-golden` holds a font-independent rendering of
  every screen, and any pixel change fails the build. After an intended change, run
  `sh gradlew test -Pui.updateGolden` and review the new images.

On a live server:

- `/country admin uitest` draws every screen from the server's real data for the sender (or the
  first online player), lints them, and counts menu entities that no open menu owns.
- `/country admin uitest live` also opens the sender's menu and steps through opening an
  inventory, closing it, receiving nausea, changing screens and closing. After each step it
  checks the menu state, that the entities match the frame, and that the seat and every entity
  are gone at the end.
- `/country admin uitest purge` removes leftover menu entities.
- `/country admin uitest open <player> [hub|land|countries]` opens a player's menu from the
  console and prints their overlay status. `/country admin uitest look <player> <yaw> <pitch>`
  turns their view by that many degrees, as the mouse would, and prints what is hovered.

The overlay was checked in a 26.4 client (Vulkan, macOS): the panel stays fixed while the view
turns, the cursor and the hover agree, the backdrop covers the window, crosshair and hotbar are
hidden, and icons and the land map draw at their layout sizes.

## Code map

| Package | Contents |
| --- | --- |
| `com.ucucraft.ui.core` | Node tree (`Box`, `Label`, `Paragraph`, `Icon`, `Shape`, `Pixels`, `Spacer`), `Layout`, draw ops, `Patch` diff, `Theme`, `FontMetrics`. No Bukkit. |
| `com.ucucraft.ui.session` | `UiSession` (screen stack, modal, results, interruptions), `Screen`, `Kit` widgets, `UiConfig`, viewport and panel maths. No Bukkit. |
| `com.ucucraft.ui.pack` | The overlay pack: its shaders (`OverlayShaders`), the zip (`OverlayPack`), the HTTP server (`PackServer`). No Bukkit. |
| `com.ucucraft.ui.paper` | Paper host: entities, seat, click box, input and event listener, effect masking, prompts, `ui.yml` loader, icon resolver, overlay pack offers (`OverlayPacks`). |
| `com.ucucraft.ui.lint`, `com.ucucraft.ui.preview` | `VisualLint`, `HudModel`, the PNG `Rasterizer`. |
| `com.ucucraft.countries.menu.screen` | The country screens. They read only `MenuData`. |
| `com.ucucraft.countries.menu` | `Menus` (entry points, treasury moves), `LiveMenuData`, `MapColors`, `MenuSelfTest`. |

To add a screen, extend `Screen`, build a node tree in `render` from `MenuData`, use `Kit` for
buttons, and push the screen from another screen with `ui.push(...)`. Give interactive nodes
stable `id`s. Then add the screen to `ScreensTest.screens()`, which lints it for every kind of
viewer.

## Sharing the menu host

A plugin with a classpath dependency on Countries can look up `MenuHost.class` through Bukkit's services manager. Call `openMenu(player, root)` on the server thread. It returns the player's shared `UiSession`, or null after explaining a blocked open. Check `canOpen(player)` first to show something simpler to players who are riding, swimming, gliding or recently hurt. The host handles pack checks, input, localisation of controls and teardown. Opening another root replaces the current stack.

Build screens with `ui.kit()` and use `ui.push(...)` for subpages. To put a tile on the Charter Hall, call `addTile(new MenuTile(plugin, id, icon, title, subtitle, tooltip, open))`. The title, subtitle and tooltip are worked out for each viewer, and `open` returns the screen the tile pushes. Countries removes a plugin's tiles when that plugin disables; `removeTile(id)` takes one off sooner. Skills adds a Classes tile this way. Before disabling a consumer, check `currentMenu(player)` and close its session only if the top screen belongs to that consumer. Weather uses this service for `/climate` and `/climate guide`.
