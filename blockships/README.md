# Regional ships

Seven prefab ship kits for the UCUCraft BlockShips fork. Each one is based on a map region and is crafted from that region's goods. They are added next to the stock Small Ship, Large Ship and Small Airship. BlockShips needs no code change for them, only its own config files. Countries gates them by era like the stock kits.

![The fleet](out/preview/fleet.png)

| Kit | Region | Era | Recipe (rows, top to bottom) | Seats | Cargo | Speed | Health |
|---|---|---|---|---:|---|---:|---:|
| Mirewood Punt | Mirewood | Iron | roots · _ · lantern / mangrove planks · chest · mangrove planks / roots · mangrove planks · roots | 2 | chest | 0.45 | 16 |
| Fjord Longship | Shiverfjord, Snowpine | Iron | red wool · white wool · red wool / spruce planks · chest · spruce planks / spruce log · spruce planks · spruce log | 7 | double chest | 0.65 | 30 |
| Dunesea Felucca | Dunesea, Sunscar | Iron | _ · white wool · string / white wool · white wool · string / acacia planks · chest · acacia planks | 3 | double chest | 0.70 | 20 |
| Verdigris Coaster | Verdigris | Mechanism | lightning rod · copper lantern · lightning rod / copper block · chest · copper block / spruce planks ×3 | 4 | 2 double chests | 0.50 | 60 |
| Lanternport Cog | Lanternport | Golden | lantern · banner · lantern / chest · oak planks · chest / oak planks · barrel · oak planks | 5 | 3 double chests | 0.45 | 55 |
| Verdhollow Junk | Verdhollow | Golden | orange wool · bamboo · orange wool / bamboo planks · chest · bamboo planks / jungle log · bamboo planks · jungle log | 4 | 2 double chests | 0.55 | 50 |
| Marblehold State Barge | Marblehold | Diamond | gold ingot · banner · gold ingot / calcite · lapis block · calcite / calcite · chest · calcite | 9 | double chest | 0.50 | 45 |

The stock kits are 0.55 speed with 20 and 50 health, and the stock airship is 0.4 speed with 25 health. Some slots take alternatives. The longship takes stripped spruce logs. The coaster takes waxed copper, a plain lantern or a copper chest. The junk takes red wool and stripped jungle logs. The barge takes polished calcite or quartz blocks. A banner can be any colour. The cog's banner becomes its mainsail and the barge's flies from its stern, as the Large Ship does with its banner. The seven always keep their regional woods and stones.

## Install on a server

1. `python3 fleet.py` writes `out/`. It checks every block, state and ingredient against the 26.4.1 client jar (pass `--jar` for another path) and exits non-zero on a problem.
2. Copy `out/config/prefab_ships/*.yml` to `plugins/BlockShips/config/prefab_ships/`. BlockShips reads a model from `config/` before the jar, and it reads models named in `config.yml` even when the jar has no such file.
3. `python3 merge_config.py plugins/BlockShips/config.yml --write` adds the seven `ships:` entries under the BEGIN/END ucucraft-fleet markers. Run it again after regenerating, and the old block is replaced. The stock entries are left alone.
4. Deploy the Countries jar with the new `blockships.eras` entries, or add them to the server's Countries `config.yml` (`out/eras.txt` lists them). An ID missing from that list is not gated, so it could be crafted at any era.
5. Restart, or run `/blockships reload` and then `/country admin reload`. The log should report `11 prefab ships`. Recipes unlock with the stock rule (the Acquire Hardware advancement), and `/blockships recipes <player>` unlocks them for a player.

## Editing a design

Each design is a function in `fleet.py`. Units are blocks. The bow points to −z, and the main deck's top is y 1. `box` places a block stretched from a corner, and `mirror=True` adds the port twin with east and west swapped. `beam` stretches a block between two points, for masts, yards, stays and the hull's planking. `deck` lays deck tiles with colliders, and `strakes` runs planking along the hull's outline. Only unrotated `box` parts can carry a collider, seat, chest or lead point. The tool puts the collider's top level with the block's top. Every design needs exactly one driver seat.

`python3 fleet.py --preview` draws `out/preview/<id>.png` (two views) and `fleet.png`. These matplotlib previews only approximate the shapes. Banners and balloon heads are drawn as plain boxes.

Keep displays and colliders near the current counts. Every block part is a display entity and every collider is a shulker. The largest design, the cog, has 227 displays and 57 colliders. The stock Large Ship has 55 and about 45.

The frame copies the stock Large Ship: yaw 180, position offset y −1.25, collision offset = position offset + (0.5, 2, 0.5), water-float offset −1.0. That relation was derived from the stock models, not measured in game. See TESTING.md.
