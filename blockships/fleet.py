#!/usr/bin/env python3
"""Regional prefab ships for the UCUCraft BlockShips fork.

Writes one BlockShips prefab model per design to out/config/prefab_ships/<id>.yml and the matching
`ships:` entries (recipe, controls, health) to out/ships.yml. merge_config.py splices those entries
into a server's plugins/BlockShips/config.yml. The ship IDs are also the keys of `blockships.eras`
in Countries config, which gates crafting, launching and the helm.

    python3 fleet.py                 # write out/ and check every block against the client jar
    python3 fleet.py --preview       # also draw out/preview/<id>.png and out/preview/fleet.png

Frame (same as the bundled Large Ship): x across, y up, z along, the bow points to -z and
initial-rotation yaw is 180. A block part is a unit cube [0,1]^3 under its 4x4 row-major matrix.
The main deck's top is y 1. BlockShips puts a part's shulker collider with its bottom centre at the
matrix translation + (0.5, 0, 0.5) + offset, so `box` computes the offset that centres the collider
on the part and lines its top up with the part's top. Only unrotated boxes get colliders.

Region kits use explicit ingredients, not wildcards. Then the kit carries no wood type and the
model keeps its regional woods (BlockShips swaps every wood-prefixed block for a wildcard's wood).
"""
from __future__ import annotations

import argparse
import io
import json
import math
import os
import sys
import zipfile
from dataclasses import dataclass, field

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "out")
DEFAULT_JAR = os.path.expanduser("~/Library/Application Support/minecraft/versions/26.4.1/26.4.1.jar")

FLIP = {"east": "west", "west": "east"}
SHAPE_FLIP = {"inner_left": "inner_right", "inner_right": "inner_left",
              "outer_left": "outer_right", "outer_right": "outer_left"}


def fmt(v: float) -> str:
    v = round(v, 4)
    if v == 0:
        v = 0.0
    s = f"{v:.4f}".rstrip("0")
    return s + "0" if s.endswith(".") else s


@dataclass
class Part:
    block: str
    m: list  # 12 numbers, rows of the 3x4 affine part
    props: dict = field(default_factory=dict)
    collide: bool = False
    csize: float = 1.0
    coffset: tuple = (0.0, 0.0, 0.0)
    seat: dict | None = None
    storage: dict | None = None
    lead: bool = False


@dataclass
class ItemPart:
    item: str
    m: list
    components: dict | None = None


def top_fraction(block: str, props: dict) -> tuple[float, float]:
    """Visible bottom and top of a block inside its unit cube."""
    b = block.lower()
    if b.endswith("_slab"):
        return (0.5, 1.0) if props.get("type") == "top" else (0.0, 1.0) if props.get("type") == "double" else (0.0, 0.5)
    if b.endswith("_carpet") or b == "moss_carpet":
        return 0.0, 0.0625
    if b.endswith("_trapdoor") and props.get("open") != "true":
        return (0.8125, 1.0) if props.get("half") == "top" else (0.0, 0.1875)
    if b.endswith("_pressure_plate"):
        return 0.0, 0.0625
    return 0.0, 1.0


class Ship:
    def __init__(self, ident: str, name: str, region: str, pivot=(0.0, 0.0)):
        self.id, self.name, self.region = ident, name, region
        self.pivot = pivot
        self.parts: list[Part] = []
        self.items: list[ItemPart] = []
        self.float_offset = -1.0

    # ---- primitives
    def box(self, block, x0, y0, z0, sx=1.0, sy=1.0, sz=1.0, props=None, collide=False, size=None,
            seat=None, storage=None, lead=False, mirror=False, ccentre=None):
        props = dict(props or {})
        for mx in ((False, True) if mirror else (False,)):
            p = dict(props)
            bx = x0
            if mx:
                bx = -(x0 + sx)
                if p.get("facing") in FLIP:
                    p["facing"] = FLIP[p["facing"]]
                if p.get("shape") in SHAPE_FLIP:
                    p["shape"] = SHAPE_FLIP[p["shape"]]
                if "type" in p and block.lower().endswith("chest") and p["type"] in ("left", "right"):
                    p["type"] = "right" if p["type"] == "left" else "left"
            part = Part(block.upper(), [sx, 0, 0, bx, 0, sy, 0, y0, 0, 0, sz, z0], p)
            if collide or seat or storage or lead:
                s = size if size is not None else 1.0
                lo, hi = top_fraction(block, p)
                top = y0 + hi * sy
                cx, cz = (bx + sx / 2, z0 + sz / 2) if ccentre is None else ccentre
                part.collide, part.csize = True, s
                part.coffset = (cx - (bx + 0.5), (top - s) - y0, cz - (z0 + 0.5))
            part.seat = dict(seat) if seat else None
            part.storage = dict(storage) if storage else None
            part.lead = lead
            self.parts.append(part)

    def beam(self, block, p0, p1, w, h, props=None, mirror=False, up=(0.0, 1.0, 0.0)):
        """A block stretched along p0->p1. w runs sideways (horizontal), h runs across the other way."""
        for mx in ((False, True) if mirror else (False,)):
            a = (-p0[0], p0[1], p0[2]) if mx else tuple(p0)
            b = (-p1[0], p1[1], p1[2]) if mx else tuple(p1)
            d = [b[i] - a[i] for i in range(3)]
            length = math.sqrt(sum(c * c for c in d))
            d = [c / length for c in d]
            u = list(up)
            if abs(sum(d[i] * u[i] for i in range(3))) > 0.98:
                u = [0.0, 0.0, 1.0] if abs(d[2]) < 0.9 else [1.0, 0.0, 0.0]
            x = [u[1] * d[2] - u[2] * d[1], u[2] * d[0] - u[0] * d[2], u[0] * d[1] - u[1] * d[0]]
            n = math.sqrt(sum(c * c for c in x))
            x = [c / n for c in x]
            y = [d[1] * x[2] - d[2] * x[1], d[2] * x[0] - d[0] * x[2], d[0] * x[1] - d[1] * x[0]]
            t = [a[i] - x[i] * w / 2 - y[i] * h / 2 for i in range(3)]
            m = []
            for r in range(3):
                m += [x[r] * w, y[r] * h, d[r] * length, t[r]]
            p = dict(props or {})
            if mx and p.get("facing") in FLIP:
                p["facing"] = FLIP[p["facing"]]
            self.parts.append(Part(block.upper(), m, p))

    def item(self, item, center, scale, yaw=0.0, components=None, mirror=False):
        for mx in ((False, True) if mirror else (False,)):
            cx = -center[0] if mx else center[0]
            c, s = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
            sx, sy, sz = scale
            m = [c * sx, 0, s * sz, cx, 0, sy, 0, center[1], -s * sx, 0, c * sz, center[2]]
            self.items.append(ItemPart(item.upper(), m, components))

    # ---- compound pieces
    def deck(self, block, rows, y0=0.0, props=None, collide=True):
        """rows: (z0, half_width) for each one-block row of deck tiles."""
        for r, (z0, hw) in enumerate(rows):
            n = int(round(hw * 2))
            end = r in (0, len(rows) - 1)
            i = 0
            while i < n:
                x = -hw + i
                if collide and not end and i + 1 < n:
                    # one size-2 shulker under a pair of tiles; it reaches half a block into the next rows
                    self.box(block, x, y0, z0, props=props, collide=True, size=2.0, ccentre=(x + 1.0, z0 + 0.5))
                    self.box(block, x + 1, y0, z0, props=props)
                    i += 2
                else:
                    self.box(block, x, y0, z0, props=props, collide=collide)
                    i += 1

    def strakes(self, outline, layers, thick=0.22):
        """outline: (half_width, z) points bow to stern; layers: (y_mid, height, inset, block, props)."""
        for y, h, inset, block, *rest in layers:
            props = rest[0] if rest else None
            pts = [(max(0.0, hw - inset * (1.0 if hw > inset else 0.0)), z) for hw, z in outline]
            # one beam per straight run: drop middle points whose neighbours share their width
            pts = [pt for i, pt in enumerate(pts)
                   if i in (0, len(pts) - 1) or not (pts[i - 1][0] == pt[0] == pts[i + 1][0])]
            for (w0, z0), (w1, z1) in zip(pts, pts[1:]):
                if w0 == 0 and w1 == 0:
                    continue
                self.beam(block, (w0 + thick / 2, y, z0), (w1 + thick / 2, y, z1), thick, h, props, mirror=True)

    # ---- output
    def model_yaml(self) -> str:
        px, pz = self.pivot
        out = io.StringIO()
        w = out.write
        w(f"# {self.name} | {self.region}. Generated by ucucraft-countries/blockships/fleet.py; edit that, not this.\n")
        w("# Bow points to -z. initial-rotation yaw 180 matches the bundled Large Ship.\n")
        w("initial-rotation: [180.0, 0.0, 0.0]\n")
        w(f"position-offset: [{fmt(-px)}, -1.25, {fmt(-pz)}]\n")
        w(f"collision-offset: [{fmt(0.5 - px)}, 0.75, {fmt(0.5 - pz)}]\n")
        w(f"water-float-offset: {fmt(self.float_offset)}\n\n")
        if self.items:
            w("items:\n")
            for it in self.items:
                w(f"- item: {it.item}\n")
                w(f"  transformation: [{', '.join(fmt(v) for v in it.m + [0, 0, 0, 1])}]\n")
                if it.components:
                    w("  components:\n")
                    for line in json_to_yaml(it.components, 4):
                        w(line + "\n")
            w("\n")
        w("blocks:\n")
        # BlockShips wants the driver seat first among the seats; a stable sort keeps the rest in order.
        for p in sorted(self.parts, key=lambda q: not (q.seat and q.seat.get("driver"))):
            w(f"- block: {p.block}\n")
            w(f"  transformation: [{', '.join(fmt(v) for v in p.m + [0, 0, 0, 1])}]\n")
            if p.props:
                w("  properties:\n")
                for k, v in p.props.items():
                    w(f"    {k}: '{v}'\n")
            w("  collision:\n")
            if p.collide:
                w("    enable: true\n")
                if p.csize != 1.0:
                    w(f"    size: {fmt(p.csize)}\n")
                if any(abs(c) > 1e-9 for c in p.coffset):
                    w(f"    offset: [{', '.join(fmt(c) for c in p.coffset)}]\n")
            else:
                w("    enable: false\n")
            if p.seat:
                w("  seat:\n")
                w(f"    is_driver: {'true' if p.seat.get('driver') else 'false'}\n")
                if p.seat.get("offset"):
                    w(f"    offset: [{', '.join(fmt(c) for c in p.seat['offset'])}]\n")
            if p.storage:
                w("  storage:\n")
                w(f"    type: {p.storage['type']}\n")
                w(f"    name: \"{p.storage['name']}\"\n")
            if p.lead:
                w("  leadable: true\n")
        return out.getvalue()


def json_to_yaml(obj, indent):
    pad = " " * indent
    lines = []
    if isinstance(obj, dict):
        for k, v in obj.items():
            if isinstance(v, (dict, list)):
                lines.append(f"{pad}{k}:")
                lines += json_to_yaml(v, indent + 2)
            else:
                lines.append(f"{pad}{k}: {v}")
    elif isinstance(obj, list):
        for v in obj:
            sub = json_to_yaml(v, indent + 2)
            first = sub[0].lstrip()
            lines.append(f"{pad}- {first}")
            lines += sub[1:]
    return lines


# =====================================================================================================
# Designs. Each returns (Ship, ships.yml entry). Heights: main deck top is y 1.
# =====================================================================================================

def outline_from_rows(rows, bow_tip, stern_tip=None):
    """Hull edge points from deck rows, closing to a stem at bow_tip (z) and optionally a stern post."""
    pts = [(0.0, bow_tip)]
    for z0, hw in rows:
        pts.append((hw, z0 + 0.5))
    if stern_tip is not None:
        pts.append((0.0, stern_tip))
    return pts


def mirewood_punt():
    s = Ship("mirewood_punt", "Mirewood Punt", "Mirewood mangrove swamp", pivot=(0.0, 0.0))
    rows = [(z, 1.0) for z in range(-2, 3)]
    s.deck("mangrove_slab", rows, props={"type": "bottom"})
    # raked square ends
    s.beam("mangrove_planks", (-1.0, 0.25, -2.0), (-1.0, 0.95, -3.0), 0.2, 0.25, up=(0, 0, -1))
    s.box("mangrove_planks", -1.0, 0.2, -3.05, 2.0, 0.85, 0.25)
    s.box("mangrove_planks", -1.0, 0.2, 2.8, 2.0, 0.85, 0.25)
    s.beam("mangrove_slab", (0.0, 0.05, -2.0), (0.0, 0.5, -2.95), 2.0, 0.3, {"type": "bottom"})
    s.beam("mangrove_slab", (0.0, 0.05, 3.0), (0.0, 0.5, 2.85), 2.0, 0.3, {"type": "bottom"})
    # sides, flared
    s.box("mangrove_planks", 1.0, -0.1, -2.8, 0.22, 1.0, 5.6, mirror=True)
    s.box("stripped_mangrove_log", 1.0, 0.85, -3.0, 0.3, 0.25, 6.05, {"axis": "z"}, mirror=True)
    s.box("mangrove_roots", 0.95, -0.35, -2.4, 0.35, 0.45, 4.8, mirror=True)
    # moss and a lily pad bow
    s.box("moss_carpet", -0.9, 0.5, -0.6, 1.8, 1.0, 1.2)
    s.box("moss_carpet", -0.7, 0.5, 1.4, 0.8, 1.0, 0.9)
    s.box("mangrove_roots", -0.6, 1.05, -3.4, 1.2, 0.6, 0.6)
    s.box("flowering_azalea_leaves", -0.4, 1.4, -3.3, 0.8, 0.5, 0.5)
    # crew: pole-man aft, passenger forward, cargo crate at the bow
    s.box("mangrove_slab", 0.0, 0.5, 1.5, props={"type": "bottom"}, seat={"driver": True}, size=0.9)
    s.box("mangrove_slab", -1.0, 0.5, 0.0, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
    s.box("chest", 0.05, 0.5, -1.95, 0.9, 0.85, 0.9, {"facing": "south"},
          storage={"type": "CHEST", "name": "Punt Crate"}, size=0.8)
    # lantern pole with a hanging lantern, punt pole across the gunwale
    s.box("mangrove_fence", -1.0, 1.05, 2.0, 1.0, 1.0, 1.0, lead=True, size=0.6)
    s.beam("mangrove_fence", (-0.5, 2.0, 2.5), (-0.5, 4.2, 2.5), 0.9, 0.9)
    s.beam("stripped_mangrove_log", (-0.5, 4.05, 2.6), (-0.5, 4.05, 1.4), 0.16, 0.16)
    s.box("lantern", -0.85, 3.3, 1.2, 0.7, 0.75, 0.7, {"hanging": "true"})
    s.beam("stripped_mangrove_log", (1.15, 1.25, 3.6), (1.15, 0.85, -4.6), 0.14, 0.14)
    entry = ship_entry(
        s, era="iron-age",
        recipe=(["R L", "MCM", "RMR"], {"R": ["MANGROVE_ROOTS"], "L": ["LANTERN"], "M": ["MANGROVE_PLANKS"], "C": ["CHEST"]}),
        controls=dict(speed=0.45, accel=0.02, rot=2.0, rot_acc=0.35), health=16, mass=60, camera=4.0)
    return s, entry


def fjord_longship():
    s = Ship("fjord_longship", "Fjord Longship", "Shiverfjord and Snowpine", pivot=(0.0, 0.5))
    rows = [(-6, 0.5), (-5, 1.0), (-4, 1.5)] + [(z, 1.5) for z in range(-3, 4)] + [(4, 1.5), (5, 1.0), (6, 0.5)]
    s.deck("spruce_planks", rows)
    out = outline_from_rows(rows, -7.2, 7.8)
    s.strakes(out, [
        (1.45, 0.42, -0.25, "spruce_planks"),
        (1.05, 0.42, -0.12, "stripped_spruce_log", {"axis": "z"}),
        (0.62, 0.42, 0.05, "spruce_planks"),
        (0.2, 0.42, 0.3, "stripped_spruce_log", {"axis": "z"}),
        (-0.22, 0.42, 0.62, "spruce_planks"),
    ])
    s.beam("stripped_dark_oak_log", (0, -0.6, -6.8), (0, -0.6, 7.4), 0.4, 0.4)
    # curled stem and stern posts with a carved head
    s.beam("stripped_spruce_log", (0, -0.4, -7.1), (0, 1.6, -7.6), 0.42, 0.42)
    s.beam("stripped_spruce_log", (0, 1.5, -7.6), (0, 3.0, -7.4), 0.38, 0.38)
    s.beam("stripped_spruce_log", (0, 2.9, -7.4), (0, 3.4, -6.8), 0.34, 0.34)
    s.box("dark_oak_planks", -0.25, 3.15, -7.35, 0.5, 0.5, 0.7)
    s.box("red_concrete", -0.27, 3.45, -7.25, 0.54, 0.1, 0.12)
    s.beam("stripped_spruce_log", (0, -0.4, 7.7), (0, 1.8, 8.1), 0.42, 0.42)
    s.beam("stripped_spruce_log", (0, 1.7, 8.1), (0, 3.2, 7.6), 0.36, 0.36)
    s.beam("stripped_spruce_log", (0, 3.1, 7.6), (0, 3.0, 7.0), 0.3, 0.3)
    # shields along the rail
    colours = ["red_wool", "white_wool", "yellow_wool", "red_wool", "white_wool", "yellow_wool"]
    for i, z in enumerate([-3.6, -2.4, -1.2, 1.0, 2.2, 3.4]):
        s.box(colours[i], 1.72, 1.15, z - 0.4, 0.08, 0.8, 0.8, mirror=True)
        s.box("iron_block", 1.78, 1.45, z - 0.1, 0.06, 0.2, 0.2, mirror=True)
    # rowing benches, the helmsman at the steering oar, the sea chest
    for z in (-3, -1, 2):
        s.box("spruce_slab", -1.5, 1.0, z, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
        s.box("spruce_slab", 0.5, 1.0, z, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
        s.box("spruce_slab", -0.5, 1.0, z, props={"type": "bottom"})
    s.box("spruce_stairs", -0.5, 1.0, 4.0, props={"facing": "south", "half": "bottom", "shape": "straight"},
          seat={"driver": True}, size=0.9)
    s.beam("stripped_spruce_log", (1.9, 2.2, 4.6), (2.0, -0.6, 5.6), 0.18, 0.18)
    s.box("dark_oak_planks", 1.92, -0.9, 5.3, 0.12, 0.9, 0.8)
    s.box("chest", -0.45, 1.0, 5.05, 0.9, 0.8, 0.9, {"facing": "north", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Sea Chest"}, size=0.8)
    s.box("spruce_fence", -0.5, 1.0, -5.0, lead=True, size=0.6)
    # mast, yard and a striped square sail
    s.beam("stripped_spruce_log", (0, 1.0, -0.3), (0, 10.2, -0.3), 0.5, 0.5)
    s.beam("stripped_spruce_log", (-4.2, 9.2, -0.55), (4.2, 9.2, -0.55), 0.3, 0.3)
    stripes = ["red_wool", "white_wool", "red_wool", "white_wool", "red_wool", "white_wool", "red_wool", "white_wool"]
    for i, c in enumerate(stripes):
        x = -4.0 + i
        bulge = 0.25 * math.cos((x + 0.5) / 4.0 * math.pi / 2)
        s.box(c, x, 3.4, -0.85 - bulge, 1.0, 5.7, 0.1)
    s.beam("brown_wool", (0, 10.0, -0.3), (0, 2.6, -7.3), 0.08, 0.08)
    s.beam("brown_wool", (0, 10.0, -0.3), (0, 3.0, 7.7), 0.08, 0.08)
    s.beam("brown_wool", (0, 9.8, -0.3), (1.6, 1.4, -0.3), 0.07, 0.07, mirror=True)
    entry = ship_entry(
        s, era="iron-age",
        recipe=(["RWR", "SCS", "LSL"], {"R": ["RED_WOOL"], "W": ["WHITE_WOOL"], "S": ["SPRUCE_PLANKS"],
                                        "C": ["CHEST"], "L": ["SPRUCE_LOG", "STRIPPED_SPRUCE_LOG"]}),
        controls=dict(speed=0.65, accel=0.022, rot=1.4, rot_acc=0.28), health=30, mass=110, camera=6.0)
    return s, entry


def dune_felucca():
    s = Ship("dune_felucca", "Dunesea Felucca", "Dunesea and Sunscar", pivot=(0.0, 0.5))
    rows = [(-4, 0.5), (-3, 1.0)] + [(z, 1.5) for z in range(-2, 3)] + [(3, 1.0), (4, 1.0)]
    s.deck("acacia_planks", rows)
    out = outline_from_rows(rows, -5.0, 5.3)
    s.strakes(out, [
        (1.35, 0.35, -0.2, "acacia_planks"),
        (0.98, 0.3, -0.1, "cyan_terracotta"),
        (0.6, 0.45, 0.05, "stripped_acacia_log", {"axis": "z"}),
        (0.12, 0.5, 0.35, "acacia_planks"),
        (-0.3, 0.4, 0.7, "stripped_acacia_log", {"axis": "z"}),
    ])
    s.beam("stripped_acacia_log", (0, -0.55, -4.8), (0, -0.55, 5.1), 0.35, 0.35)
    s.beam("stripped_acacia_log", (0, 0.0, -5.0), (0, 2.0, -5.7), 0.32, 0.32)
    s.beam("stripped_acacia_log", (0, 0.0, 5.25), (0, 1.9, 5.6), 0.32, 0.32)
    # awning over the cargo well
    for x in (-1.3, 1.0):
        for z in (0.2, 2.2):
            s.box("acacia_fence", x, 1.0, z, 0.3, 1.8, 0.3)
    s.box("white_wool", -1.6, 2.8, 0.0, 3.2, 0.08, 2.8)
    s.box("orange_wool", -1.65, 2.6, 0.0, 0.08, 0.25, 2.8, mirror=True)
    s.box("chest", -1.45, 1.0, 1.0, 0.9, 0.8, 0.9, {"facing": "east", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Felucca Hold"}, size=0.8)
    s.box("decorated_pot", 0.55, 1.0, 1.2, 0.7, 0.8, 0.7)
    s.box("decorated_pot", 0.6, 1.0, 0.35, 0.6, 0.7, 0.6)
    s.box("acacia_slab", -1.5, 1.0, -2.0, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
    s.box("acacia_slab", 0.5, 1.0, -2.0, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
    s.box("acacia_stairs", -0.5, 1.0, 3.0, props={"facing": "south", "half": "bottom", "shape": "straight"},
          seat={"driver": True}, size=0.9)
    s.beam("stripped_acacia_log", (0, 1.4, 3.3), (0, 1.15, 5.4), 0.12, 0.12)
    s.box("acacia_fence", -0.5, 1.0, -3.0, lead=True, size=0.6)
    # raked mast and a lateen sail under a long yard
    s.beam("stripped_acacia_log", (0, 1.0, -1.0), (0, 7.0, -1.6), 0.4, 0.4)
    tack, peak, clew = (0.0, 2.1, -4.6), (0.0, 11.5, 3.4), (0.0, 2.0, 3.2)
    s.beam("stripped_acacia_log", (0, 1.7, -5.4), (0, 11.9, 3.8), 0.22, 0.22)
    rows_y = [2.1 + i * 0.95 for i in range(10)]
    for y in rows_y:
        ty = (y - tack[1]) / (peak[1] - tack[1])
        z_luff = tack[2] + ty * (peak[2] - tack[2])
        lt = (y - clew[1]) / (peak[1] - clew[1])
        z_leech = clew[2] + lt * (peak[2] - clew[2])
        if z_leech - z_luff < 0.3:
            continue
        s.box("white_wool", 0.12, y, z_luff + 0.15, 0.08, 0.97, z_leech - z_luff - 0.1)
    s.beam("brown_wool", (0, 6.9, -1.6), (0, 1.2, 4.6), 0.07, 0.07)
    s.beam("brown_wool", (0, 2.0, 3.2), (0, 1.3, 4.3), 0.07, 0.07)
    entry = ship_entry(
        s, era="iron-age",
        recipe=([" WS", "WWS", "PCP"], {"W": ["WHITE_WOOL"], "S": ["STRING"], "P": ["ACACIA_PLANKS"], "C": ["CHEST"]}),
        controls=dict(speed=0.7, accel=0.025, rot=1.7, rot_acc=0.3), health=20, mass=80, camera=6.0)
    return s, entry


def verdigris_coaster():
    s = Ship("verdigris_coaster", "Verdigris Coaster", "Verdigris copper coast", pivot=(0.0, 0.5))
    rows = [(-6, 0.5), (-5, 1.0), (-4, 1.5)] + [(z, 2.0) for z in range(-3, 5)] + [(5, 2.0), (6, 1.5)]
    s.deck("spruce_planks", rows)
    out = outline_from_rows(rows, -7.0)
    out.append((1.5, 7.0))
    s.strakes(out, [
        (1.45, 0.45, -0.2, "waxed_oxidized_cut_copper"),
        (1.0, 0.45, -0.1, "spruce_planks"),
        (0.55, 0.45, 0.0, "waxed_oxidized_copper"),
        (0.1, 0.45, 0.25, "waxed_oxidized_cut_copper"),
        (-0.35, 0.45, 0.6, "waxed_oxidized_copper"),
    ])
    s.box("waxed_oxidized_cut_copper", -1.6, -0.6, 6.95, 3.2, 2.3, 0.3)
    s.box("waxed_copper_block", -1.6, 1.6, 6.9, 3.2, 0.15, 0.4)
    s.beam("waxed_oxidized_copper", (0, -0.7, -6.6), (0, -0.7, 6.9), 0.45, 0.45)
    s.beam("waxed_copper_block", (0, -0.2, -6.9), (0, 2.2, -7.4), 0.3, 0.3)
    # wheelhouse aft
    s.box("waxed_oxidized_copper", -1.6, 1.0, 3.2, 0.25, 2.2, 2.4, mirror=True)
    s.box("waxed_oxidized_copper_grate", -1.62, 2.0, 3.6, 0.27, 0.8, 1.6, mirror=True)
    s.box("waxed_oxidized_copper", -1.6, 1.0, 3.0, 3.2, 1.0, 0.25)
    s.box("waxed_oxidized_copper_grate", -1.0, 2.0, 3.0, 2.0, 0.9, 0.25)
    s.box("waxed_oxidized_cut_copper_slab", -1.85, 3.2, 2.8, 3.7, 1.0, 3.0, {"type": "bottom"})
    s.box("waxed_copper_lantern", -0.25, 2.55, 3.4, 0.5, 0.6, 0.5, {"hanging": "true"})
    s.box("spruce_stairs", -0.5, 1.0, 4.0, props={"facing": "south", "half": "bottom", "shape": "straight"},
          seat={"driver": True}, size=0.9)
    s.box("waxed_copper_block", -0.3, 1.0, 3.3, 0.6, 1.0, 0.25)
    s.beam("spruce_fence", (0, 2.0, 3.45), (0, 2.0, 3.6), 0.9, 0.9)
    # funnel and the copper mast with its lightning rod
    s.box("waxed_copper_block", -0.45, 1.0, 1.6, 0.9, 3.4, 0.9)
    s.box("waxed_exposed_copper", -0.5, 4.4, 1.55, 1.0, 0.25, 1.0)
    s.box("campfire", -0.35, 4.65, 1.7, 0.7, 0.4, 0.7, {"lit": "true"})
    s.beam("stripped_spruce_log", (0, 1.0, -1.5), (0, 9.5, -1.5), 0.45, 0.45)
    s.box("waxed_lightning_rod", -0.25, 9.5, -1.75, 0.5, 1.4, 0.5)
    s.beam("stripped_spruce_log", (-3.0, 8.0, -1.75), (3.0, 8.0, -1.75), 0.25, 0.25)
    for i, c in enumerate(["light_gray_wool", "white_wool", "light_gray_wool", "white_wool", "light_gray_wool", "white_wool"]):
        s.box(c, -3.0 + i, 3.7, -2.0, 1.0, 4.2, 0.1)
    s.beam("brown_wool", (0, 9.4, -1.5), (0, 2.0, -7.2), 0.08, 0.08)
    s.beam("waxed_copper_chain", (0, 9.2, -1.5), (2.1, 1.4, -1.5), 0.25, 0.25, mirror=True)
    # cargo, passengers, copper lamps at the bow
    s.box("waxed_oxidized_copper_chest", -1.95, 1.0, -0.6, 0.9, 0.85, 0.9, {"facing": "east", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Copper Hold Port"}, size=0.8)
    s.box("waxed_oxidized_copper_chest", 1.05, 1.0, -0.6, 0.9, 0.85, 0.9, {"facing": "west", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Copper Hold Starboard"}, size=0.8)
    for x, z in ((-1.5, 0.8), (0.5, 0.8), (-1.5, -3.0)):
        s.box("spruce_slab", x, 1.0, z, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
    s.box("waxed_copper_lantern", -0.25, 1.0, -5.0, 0.5, 0.6, 0.5)
    s.box("spruce_fence", 0.5, 1.0, -3.0, lead=True, size=0.6)
    entry = ship_entry(
        s, era="mechanism-age",
        recipe=(["RLR", "KCK", "PPP"], {"R": ["LIGHTNING_ROD"], "L": ["COPPER_LANTERN", "LANTERN"],
                                        "K": ["COPPER_BLOCK", "WAXED_COPPER_BLOCK"], "C": ["CHEST", "COPPER_CHEST"],
                                        "P": ["SPRUCE_PLANKS"]}),
        controls=dict(speed=0.5, accel=0.018, rot=1.2, rot_acc=0.25), health=60, mass=160, camera=8.0)
    return s, entry


def lanternport_cog():
    s = Ship("lanternport_cog", "Lanternport Cog", "Lanternport harbour", pivot=(0.0, 0.5))
    rows = [(-7, 1.0), (-6, 1.5), (-5, 2.0)] + [(z, 2.5) for z in range(-4, 5)] + [(5, 2.0), (6, 2.0), (7, 1.5)]
    s.deck("oak_planks", [r for r in rows if r[0] not in (-6, -5, 4, 5, 6, 7)])  # the castles cover the rest
    out = outline_from_rows(rows, -8.0)
    out.append((1.5, 8.0))
    s.strakes(out, [
        (1.55, 0.45, -0.3, "oak_planks"),
        (1.1, 0.45, -0.2, "stripped_dark_oak_log", {"axis": "z"}),
        (0.65, 0.45, -0.05, "oak_planks"),
        (0.2, 0.45, 0.2, "oak_planks"),
        (-0.25, 0.45, 0.55, "stripped_dark_oak_log", {"axis": "z"}),
        (-0.7, 0.4, 1.0, "oak_planks"),
    ])
    s.box("oak_planks", -1.7, -0.9, 7.9, 3.4, 2.7, 0.3)
    s.beam("stripped_dark_oak_log", (0, -1.0, -7.8), (0, -1.0, 7.9), 0.5, 0.5)
    s.beam("stripped_dark_oak_log", (0, -0.6, -8.0), (0, 3.4, -8.4), 0.45, 0.45)
    # aftcastle (z 4..7) and forecastle (z -7..-5), one block up, with half steps to climb
    s.deck("oak_planks", [(4, 2.0), (5, 2.0), (6, 2.0), (7, 1.5)], y0=1.0)
    s.deck("oak_planks", [(-6, 1.5), (-5, 2.0)], y0=1.0)
    s.box("oak_slab", -0.5, 1.0, 3.0, props={"type": "bottom"}, collide=True)
    s.box("oak_slab", -0.5, 1.0, -4.0, props={"type": "bottom"}, collide=True)
    for x in (-2.3, -1.3, -0.3, 0.7, 1.7):
        s.box("oak_planks", x, 2.0, 3.9, 0.6, 0.55, 0.25)
    s.box("spruce_planks", -2.4, 2.0, 4.0, 0.3, 0.7, 4.2, mirror=True)
    s.box("spruce_planks", -2.0, 2.0, -6.9, 0.3, 0.7, 2.0, mirror=True)
    s.box("spruce_planks", -1.6, 2.0, -7.2, 3.2, 0.7, 0.3)
    for x in (-1.6, -0.6, 0.4):
        s.box("oak_planks", x + 0.2, 2.0, -4.9, 0.6, 0.55, 0.25)
    # lanterns: castle corners, stern lamp, bowsprit lamp
    for x, z in ((-2.3, 3.95), (1.95, 3.95), (-1.9, -4.95), (1.55, -4.95)):
        s.box("oak_fence", x, 2.0, z, 0.35, 1.2, 0.35)
        s.box("lantern", x - 0.07, 3.2, z - 0.07, 0.5, 0.55, 0.5)
    s.beam("oak_fence", (0, 2.2, 8.2), (0, 3.6, 8.2), 0.4, 0.4)
    s.box("lantern", -0.35, 3.6, 7.85, 0.7, 0.8, 0.7)
    s.beam("stripped_oak_log", (0, 2.2, -7.0), (0, 4.2, -11.0), 0.35, 0.35)
    s.beam("iron_chain", (0, 4.0, -10.6), (0, 3.4, -10.6), 0.4, 0.4, {"axis": "y"})
    s.box("lantern", -0.3, 2.85, -10.9, 0.6, 0.6, 0.6, {"hanging": "true"})
    # helm on the aftcastle, passengers, a hold of chests and barrels
    s.box("oak_stairs", -0.5, 2.0, 6.0, props={"facing": "south", "half": "bottom", "shape": "straight"},
          seat={"driver": True}, size=0.9)
    s.box("oak_fence", -0.5, 2.0, 5.0, 1.0, 0.9, 0.3)
    for x, z in ((-2.0, 1.0), (1.0, 1.0), (-2.0, -2.0), (1.0, -2.0)):
        s.box("oak_slab", x, 1.0, z, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
    for i, z in enumerate((-0.6, 2.0)):
        s.box("chest", -2.4, 1.0, z, 0.9, 0.85, 0.9, {"facing": "east", "type": "single"},
              storage={"type": "DOUBLE_CHEST", "name": f"Port Hold {i + 1}"}, size=0.8)
    s.box("chest", 1.5, 1.0, -0.6, 0.9, 0.85, 0.9, {"facing": "west", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Starboard Hold"}, size=0.8)
    s.box("barrel", 1.55, 1.0, 2.0, 0.85, 0.9, 0.85, {"facing": "up"})
    s.box("carved_pumpkin", 1.65, 1.9, 2.15, 0.6, 0.6, 0.6, {"facing": "west"})
    s.box("barrel", 0.6, 1.0, 2.3, 0.8, 0.85, 0.8, {"facing": "up"})
    s.box("oak_fence", -0.5, 2.0, -6.0, lead=True, size=0.6)
    # one stout mast; the crafted banner is the sail
    s.beam("stripped_dark_oak_log", (0, 1.0, -0.5), (0, 12.5, -0.5), 0.6, 0.6)
    s.beam("stripped_dark_oak_log", (-4.0, 11.0, -0.85), (4.0, 11.0, -0.85), 0.32, 0.32)
    s.item("white_banner", (0.0, 6.0, -1.05), (6.0, 3.0, 1.2))
    s.box("oak_planks", -0.8, 12.0, -1.3, 1.6, 0.25, 1.6)
    s.box("oak_fence", -0.8, 12.25, -1.3, 1.6, 0.6, 0.12)
    s.box("oak_fence", -0.8, 12.25, 0.18, 1.6, 0.6, 0.12)
    s.beam("brown_wool", (0, 12.2, -0.5), (0, 4.0, -10.6), 0.08, 0.08)
    s.beam("brown_wool", (0, 12.2, -0.5), (0, 2.6, 7.9), 0.08, 0.08)
    s.beam("brown_wool", (0, 11.8, -0.5), (2.7, 1.6, -0.5), 0.08, 0.08, mirror=True)
    s.beam("brown_wool", (0, 11.8, -0.5), (2.6, 1.6, 1.8), 0.08, 0.08, mirror=True)
    entry = ship_entry(
        s, era="gold-age",
        recipe=(["LBL", "CPC", "PRP"], {"L": ["LANTERN"], "B": BANNERS, "C": ["CHEST"], "P": ["OAK_PLANKS"],
                                        "R": ["BARREL"]}),
        controls=dict(speed=0.45, accel=0.015, rot=1.0, rot_acc=0.2), health=55, mass=180, camera=9.0)
    return s, entry


def verdhollow_junk():
    s = Ship("verdhollow_junk", "Verdhollow Junk", "Verdhollow jungle rivers", pivot=(0.0, 0.5))
    rows = [(-6, 1.0), (-5, 1.5)] + [(z, 2.0) for z in range(-4, 5)] + [(5, 2.0), (6, 2.0)]
    s.deck("bamboo_planks", rows[:-2])  # the stern deck covers the last two rows
    out = [(0.9, -6.9)] + [(hw, z0 + 0.5) for z0, hw in rows] + [(2.0, 7.0)]
    s.strakes(out, [
        (1.5, 0.4, -0.25, "bamboo_mosaic"),
        (1.1, 0.4, -0.1, "stripped_bamboo_block", {"axis": "z"}),
        (0.68, 0.45, 0.05, "bamboo_planks"),
        (0.22, 0.45, 0.3, "jungle_planks"),
        (-0.25, 0.45, 0.65, "stripped_jungle_log", {"axis": "z"}),
    ])
    s.box("bamboo_mosaic", -1.1, -0.4, -7.1, 2.2, 2.2, 0.3)
    s.box("red_terracotta", -1.0, 1.0, -7.15, 2.0, 0.6, 0.12)
    s.box("white_concrete", 0.35, 1.15, -7.2, 0.4, 0.3, 0.1, mirror=True)
    s.box("black_concrete", 0.45, 1.2, -7.25, 0.2, 0.2, 0.1, mirror=True)
    s.beam("stripped_jungle_log", (0, -0.7, -6.6), (0, -0.7, 6.8), 0.45, 0.45)
    # high stern deck with a shelter
    s.deck("bamboo_planks", [(5, 2.0), (6, 2.0)], y0=1.0)
    s.box("bamboo_slab", -0.5, 1.0, 4.0, props={"type": "bottom"}, collide=True)
    s.box("bamboo_mosaic", -2.2, -0.2, 6.9, 4.4, 3.8, 0.3)
    s.box("stripped_bamboo_block", -2.25, 2.0, 5.0, 0.3, 1.2, 2.2, {"axis": "z"}, mirror=True)
    s.box("bamboo_fence", -2.1, 2.0, 5.0, 0.3, 2.2, 0.3, mirror=True)
    s.box("bamboo_mosaic_slab", -2.4, 4.2, 4.6, 4.8, 1.0, 2.8, {"type": "bottom"})
    s.box("ochre_froglight", -2.25, 3.4, 4.75, 0.35, 0.5, 0.35, mirror=True)
    s.box("bamboo_stairs", -0.5, 2.0, 5.5, props={"facing": "south", "half": "bottom", "shape": "straight"},
          seat={"driver": True}, size=0.9)
    s.beam("stripped_jungle_log", (0, 2.6, 6.2), (0, -0.8, 7.4), 0.2, 0.2)
    s.box("jungle_planks", -0.05, -1.4, 7.0, 0.1, 1.2, 0.9)
    # two masts with battened sails
    for mz, h, wid in ((-3.0, 9.0, 2.6), (1.5, 11.0, 3.2)):
        s.beam("stripped_jungle_log", (0, 1.0, mz), (0, h + 1.0, mz), 0.42, 0.42)
        top, bot = h, 3.0
        n = int((top - bot) / 1.2)
        for i in range(n + 1):
            y = bot + i * (top - bot) / n
            half = wid * (0.75 + 0.25 * i / n)
            s.beam("stripped_bamboo_block", (-half, y, mz - 0.3), (half, y, mz - 0.3), 0.16, 0.16, {"axis": "x"})
            if i < n:
                s.box("orange_wool" if i % 2 == 0 else "red_wool", -half, y, mz - 0.38, 2 * half,
                      (top - bot) / n, 0.08)
    s.beam("brown_wool", (0, 10.0, -3.0), (0, 1.5, -7.0), 0.08, 0.08)
    s.beam("brown_wool", (0, 12.0, 1.5), (0, 9.8, -3.0), 0.08, 0.08)
    # cargo and passengers
    s.box("chest", -1.95, 1.0, -1.2, 0.9, 0.85, 0.9, {"facing": "east", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Junk Hold Port"}, size=0.8)
    s.box("chest", 1.05, 1.0, -1.2, 0.9, 0.85, 0.9, {"facing": "west", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Junk Hold Starboard"}, size=0.8)
    for x, z in ((-1.5, 3.0), (0.5, 3.0), (-0.5, -5.0)):
        s.box("bamboo_slab", x, 1.0, z, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
    s.box("jungle_log", 1.2, 1.0, 0.3, 0.6, 0.6, 0.6, {"axis": "y"})
    s.box("cocoa", 1.25, 1.1, 0.9, 0.5, 0.5, 0.5, {"age": "2", "facing": "north"})
    s.box("bamboo_fence", -0.5, 1.0, -4.0, lead=True, size=0.6)
    entry = ship_entry(
        s, era="gold-age",
        recipe=(["OSO", "MCM", "JMJ"], {"O": ["ORANGE_WOOL", "RED_WOOL"], "S": ["BAMBOO"], "M": ["BAMBOO_PLANKS"],
                                        "C": ["CHEST"], "J": ["JUNGLE_LOG", "STRIPPED_JUNGLE_LOG"]}),
        controls=dict(speed=0.55, accel=0.018, rot=1.3, rot_acc=0.25), health=50, mass=150, camera=9.0)
    return s, entry


def marblehold_barge():
    s = Ship("marblehold_barge", "Marblehold State Barge", "Marblehold lapis quarries", pivot=(0.0, 0.5))
    rows = [(-6, 1.0), (-5, 2.0)] + [(z, 2.5) for z in range(-4, 6)] + [(6, 2.0)]
    s.deck("polished_calcite", rows)
    out = outline_from_rows(rows, -7.0)
    out.append((1.8, 7.0))
    s.strakes(out, [
        (1.42, 0.3, -0.2, "gold_block"),
        (1.05, 0.45, -0.12, "lapis_block"),
        (0.6, 0.45, 0.0, "polished_calcite"),
        (0.15, 0.45, 0.25, "calcite"),
        (-0.3, 0.4, 0.6, "polished_calcite"),
    ])
    s.box("polished_calcite", -1.9, -0.6, 6.95, 3.8, 2.3, 0.3)
    s.box("lapis_block", -1.9, 0.9, 7.0, 3.8, 0.35, 0.3)
    s.beam("polished_calcite", (0, -0.6, -6.8), (0, -0.6, 7.0), 0.5, 0.5)
    # gilded swan prow
    s.beam("gold_block", (0, 0.2, -6.9), (0, 2.6, -7.8), 0.35, 0.35)
    s.beam("gold_block", (0, 2.5, -7.8), (0, 3.4, -7.2), 0.3, 0.3)
    s.box("gold_block", -0.18, 3.2, -7.65, 0.36, 0.36, 0.6)
    s.beam("lapis_block", (0, 0.4, -7.0), (0, 1.4, -7.4), 0.5, 0.2)
    # canopy over the passenger benches
    for x in (-2.3, 1.9):
        for z in (-2.6, 0.6, 3.8):
            s.box("quartz_pillar", x, 1.0, z, 0.4, 2.8, 0.4, {"axis": "y"})
    s.box("blue_wool", -2.6, 3.8, -2.9, 5.2, 0.12, 7.2)
    s.box("light_blue_wool", -1.8, 3.92, -2.6, 3.6, 0.35, 6.6)
    s.box("gold_block", -2.62, 3.55, -2.92, 0.1, 0.25, 7.24, mirror=True)
    s.box("gold_block", -2.6, 3.55, -2.95, 5.2, 0.25, 0.1)
    s.box("gold_block", -2.6, 3.55, 4.25, 5.2, 0.25, 0.1)
    for z in (-2, -1, 1, 2):
        s.box("smooth_quartz_slab", -2.0, 1.0, z, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
        s.box("smooth_quartz_slab", 1.0, 1.0, z, props={"type": "bottom"}, seat={"driver": False}, size=0.9)
    s.box("blue_carpet", -1.0, 1.0, -2.5, 2.0, 1.0, 6.5)
    # helm aft under a lapis lamp, oars, the treasury chest and the country's flag
    s.box("quartz_stairs", -0.5, 1.0, 5.0, props={"facing": "south", "half": "bottom", "shape": "straight"},
          seat={"driver": True}, size=0.9)
    s.box("chest", -0.45, 1.0, -4.9, 0.9, 0.85, 0.9, {"facing": "south", "type": "single"},
          storage={"type": "DOUBLE_CHEST", "name": "Treasury"}, size=0.8)
    for z in (-3.4, -1.6, 0.2, 2.0, 3.8):
        s.beam("stripped_birch_log", (2.2, 1.4, z), (4.6, -0.6, z + 0.5), 0.14, 0.14, mirror=True)
        s.box("birch_planks", 4.45, -0.9, z + 0.2, 0.5, 0.5, 0.1, mirror=True)
    s.beam("quartz_pillar", (0, 1.0, 6.4), (0, 6.5, 6.4), 0.3, 0.3, {"axis": "y"})
    s.item("white_banner", (0.0, 5.6, 6.6), (1.8, 0.9, 0.5), yaw=0.0)
    s.box("sea_lantern", -0.3, 6.5, 6.1, 0.6, 0.6, 0.6)
    s.box("quartz_pillar", 2.1, 1.0, -5.0, 0.35, 1.0, 0.35, {"axis": "y"}, lead=True, size=0.6)
    entry = ship_entry(
        s, era="diamond-age",
        recipe=(["GBG", "QLQ", "QCQ"], {"G": ["GOLD_INGOT"], "B": BANNERS, "Q": ["CALCITE", "POLISHED_CALCITE", "QUARTZ_BLOCK"],
                                        "L": ["LAPIS_BLOCK"], "C": ["CHEST"]}),
        controls=dict(speed=0.5, accel=0.018, rot=1.2, rot_acc=0.25), health=45, mass=140, camera=8.0)
    return s, entry


BANNERS = [c + "_BANNER" for c in ("WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
                                   "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK")]
# The stock balloon texture; BlockShips swaps in the crafted balloon's colour on every player head.
BALLOON_HEAD = {"minecraft:profile": {"properties": [{
    "name": "textures",
    "value": "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTA2ZTZkODNjZjdlZDVjZjdiZjBlMDE4ZWNiNjAzOWIwNDZkOGRjNmRiNTU2OTAxNGZjYWIzN2I2MTdmMTM5OSJ9fX0="}]}}

DESIGNS = [mirewood_punt, fjord_longship, dune_felucca, verdigris_coaster, lanternport_cog, verdhollow_junk,
           marblehold_barge]


def ship_entry(s: Ship, era, recipe, controls, health, mass, camera, airship=False, name_template=None):
    pattern, ingredients = recipe
    return dict(id=s.id, name=s.name, region=s.region, era=era, airship=airship, pattern=pattern,
                ingredients=ingredients, controls=controls, health=health, mass=mass, camera=camera,
                result_name=name_template or f"{s.name} Kit")


def entry_yaml(e) -> str:
    c = e["controls"]
    lines = [f"  {e['id']}:",
             f"    # {e['name']} | {e['region']}. Countries era gate: {e['era']}."]
    if e["airship"]:
        lines.append("    type: airship")
    lines += [f"    model-path: prefab_ships/{e['id']}.yml",
              "    recipe:",
              "      pattern:"]
    lines += [f"        - \"{row}\"" for row in e["pattern"]]
    lines.append("      ingredients:")
    for k, v in e["ingredients"].items():
        lines.append(f"        {k}: [{', '.join(json.dumps(x) for x in v)}]")
    lines += [f"      result-name: \"{e['result_name']}\"",
              "      result-item: PLAYER_HEAD",
              "      result-texture-set: CRATES",
              "    collision-debug-glow: false",
              "    controls:",
              f"      max-speed: {c['speed']}",
              f"      acceleration: {c['accel']}",
              f"      active-deceleration: {round(c['accel'] * 1.25, 4)}",
              "      mounted-drag: 0.995",
              "      no-driver-drag: 0.98",
              "      min-movement-threshold: 0.01",
              f"      rotation-speed: {c['rot']}",
              f"      rotation-acceleration: {c['rot_acc']}",
              "      rotation-deceleration: 0.15"]
    if e["airship"]:
        lines += ["      lift-acceleration: 0.055",
                  "      descend-acceleration: 0.05",
                  "      max-vertical-speed: 0.3",
                  "      vertical-drag: 0.9",
                  "      vertical-forward-nudge: 0.011"]
    else:
        lines += ["      buoyancy-strength: 0.05",
                  "      buoyancy-damping: 0.5"]
    lines += [f"    max-health: {float(e['health'])}",
              "    health-regen-per-second: 1.0",
              "    collision:",
              f"      mass: {float(e['mass'])}",
              "      response-strength: 1.0",
              "      terrain-strength: 2.0",
              "      terrain-speed-multiplier: 10.0",
              "      min-penetration: 0.1",
              "      force-decay: 0.7",
              f"    camera-distance: {e['camera']}"]
    return "\n".join(lines) + "\n"


# =====================================================================================================
# Checks against the client jar
# =====================================================================================================

class Vanilla:
    def __init__(self, jar):
        self.zip = zipfile.ZipFile(jar)
        names = self.zip.namelist()
        self.blocks = {n.split("/")[-1][:-5] for n in names if n.startswith("assets/minecraft/blockstates/") and n.endswith(".json")}
        self.items = {n.split("/")[-1][:-5] for n in names if n.startswith("assets/minecraft/items/") and n.endswith(".json")}
        self._colour = {}

    def state_props(self, block):
        data = json.loads(self.zip.read(f"assets/minecraft/blockstates/{block}.json"))
        props = {}
        for key in data.get("variants", {}):
            for kv in filter(None, key.split(",")):
                k, v = kv.split("=")
                props.setdefault(k, set()).add(v)
        for part in data.get("multipart", []):
            whens = part.get("when", {})
            for w in whens.get("OR", [whens]) if "OR" in whens else [whens]:
                for k, v in w.items():
                    props.setdefault(k, set()).update(str(v).split("|"))
        return props

    def check(self, part: Part):
        b = part.block.lower()
        if b not in self.blocks:
            return [f"unknown block {b}"]
        known = self.state_props(b)
        errs = []
        entity_props = {"chest": {"facing", "type"}, "decorated_pot": {"facing"}}
        for b2 in list(entity_props):
            if b.endswith(b2):
                entity_props[b] = entity_props[b2]
        for k, v in part.props.items():
            if k in ("waterlogged",) or k in entity_props.get(b, set()):
                continue
            if not known:
                errs.append(f"{b} takes no visible property {k}")
            elif k not in known:
                if b.endswith("_log") or b.endswith("_block") or b.endswith("pillar"):
                    if k == "axis":
                        continue
                if k in ("hanging", "lit", "signal_fire", "age") and k in known:
                    continue
                errs.append(f"{b} has no property {k} (has {sorted(known)})")
            elif v not in known[k] and not (k in ("half", "shape", "facing") and v):
                errs.append(f"{b}[{k}={v}] is not a state")
        return errs

    def colour(self, block):
        if block in self._colour:
            return self._colour[block]
        rgb = (0.6, 0.6, 0.6)
        try:
            tex = self._texture(block)
            if tex:
                import matplotlib.image as mpimg
                img = mpimg.imread(io.BytesIO(self.zip.read(f"assets/minecraft/textures/{tex}.png")), format="png")
                img = img[:16, :16]
                if img.shape[-1] == 4:
                    mask = img[..., 3] > 0.5
                    px = img[..., :3][mask]
                else:
                    px = img.reshape(-1, 3)
                if len(px):
                    rgb = tuple(float(c) for c in px.mean(axis=0))
        except Exception:
            pass
        self._colour[block] = rgb
        return rgb

    def _texture(self, block):
        data = json.loads(self.zip.read(f"assets/minecraft/blockstates/{block}.json"))
        model = None
        if "variants" in data:
            v = next(iter(data["variants"].values()))
            model = (v[0] if isinstance(v, list) else v)["model"]
        elif "multipart" in data:
            a = data["multipart"][0]["apply"]
            model = (a[0] if isinstance(a, list) else a)["model"]
        textures = {}
        while model:
            name = model.split(":")[-1]
            try:
                m = json.loads(self.zip.read(f"assets/minecraft/models/{name}.json"))
            except KeyError:
                break
            for k, v in m.get("textures", {}).items():
                textures.setdefault(k, v)
            model = m.get("parent")
        for key in ("top", "all", "side", "end", "texture", "particle", "pattern", "cross", "lantern"):
            t = textures.get(key)
            for _ in range(5):
                if t and t.startswith("#"):
                    t = textures.get(t[1:])
            if t and not t.startswith("#"):
                return t.split(":")[-1]
        return None


def preview(ship: Ship, vanilla: Vanilla, path, ax=None):
    import numpy as np
    from mpl_toolkits.mplot3d.art3d import Poly3DCollection
    import matplotlib.pyplot as plt

    faces = [(0, 1, 3, 2), (4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (1, 3, 7, 5)]
    corners = np.array([[x, y, z] for x in (0, 1) for y in (0, 1) for z in (0, 1)], dtype=float)
    polys, cols = [], []

    def add(m, colour, unit=corners):
        M = np.array(m).reshape(3, 4)
        pts = unit @ M[:, :3].T + M[:, 3]
        for f in faces:
            polys.append([(p[0], p[2], p[1]) for p in pts[list(f)]])
            cols.append(colour)

    for p in ship.parts:
        lo, hi = top_fraction(p.block, p.props)
        unit = corners.copy()
        unit[:, 1] = lo + unit[:, 1] * (hi - lo)
        b = p.block.lower()
        if b.endswith(("_fence", "_chain", "lightning_rod")) and not b.endswith("gate"):
            unit[:, [0, 2]] = 0.375 + unit[:, [0, 2]] * 0.25  # posts are 4/16 wide
        elif b.endswith("lantern"):
            unit[:, [0, 2]] = 0.3125 + unit[:, [0, 2]] * 0.375
            unit[:, 1] *= 0.5625
        add(p.m, vanilla.colour(p.block.lower()), unit)
    for it in ship.items:
        if it.item.endswith("BANNER"):
            unit = (corners - 0.5) * np.array([1.0, 2.0, 0.08])
            add(it.m, (0.93, 0.93, 0.9), unit)
        elif it.item == "PLAYER_HEAD":
            unit = (corners - 0.5) * 0.5
            add(it.m, (0.95, 0.85, 0.85), unit)
    own = ax is None
    if own:
        fig = plt.figure(figsize=(14, 6))
        axes = [fig.add_subplot(1, 2, 1, projection="3d"), fig.add_subplot(1, 2, 2, projection="3d")]
        views = [(22, -50), (5, 0)]
    else:
        axes, views = [ax], [(22, -50)]
    allpts = np.array([pt for poly in polys for pt in poly])
    lo, hi = allpts.min(axis=0), allpts.max(axis=0)
    mid, span = (lo + hi) / 2, (hi - lo).max() / 2 + 0.5
    for a, (elev, azim) in zip(axes, views):
        a.add_collection3d(Poly3DCollection(polys, facecolors=cols, edgecolors=(0, 0, 0, 0.15), linewidths=0.2))
        a.set_xlim(mid[0] - span, mid[0] + span)
        a.set_ylim(mid[1] - span, mid[1] + span)
        a.set_zlim(mid[2] - span, mid[2] + span)
        a.set_box_aspect((1, 1, 1))
        a.view_init(elev=elev, azim=azim)
        a.set_axis_off()
    if own:
        fig.suptitle(f"{ship.name} ({ship.region}) - bow toward -z, {len(ship.parts)} blocks, "
                     f"{sum(p.collide for p in ship.parts)} colliders")
        fig.tight_layout()
        fig.savefig(path, dpi=110)
        plt.close(fig)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--jar", default=DEFAULT_JAR, help="Minecraft client jar used to check block names and draw previews")
    ap.add_argument("--preview", action="store_true", help="draw out/preview/*.png")
    args = ap.parse_args()

    built = [d() for d in DESIGNS]
    vanilla = Vanilla(args.jar) if os.path.exists(args.jar) else None
    problems = 0
    if vanilla is None:
        print(f"warning: {args.jar} not found, block names are not checked", file=sys.stderr)
    for ship, entry in built:
        drivers = sum(1 for p in ship.parts if p.seat and p.seat.get("driver"))
        if drivers != 1:
            print(f"{ship.id}: needs exactly one driver seat, has {drivers}")
            problems += 1
        for k, v in entry["ingredients"].items():
            for name in v:
                if vanilla and not name.startswith(("blockships:", "*")) and name.lower() not in vanilla.items:
                    print(f"{ship.id}: ingredient {name} is not an item")
                    problems += 1
        if vanilla:
            for p in ship.parts:
                for err in vanilla.check(p):
                    print(f"{ship.id}: {err}")
                    problems += 1
            for it in ship.items:
                if it.item.lower() not in vanilla.items:
                    print(f"{ship.id}: unknown item {it.item}")
                    problems += 1
        used = {ch for row in entry["pattern"] for ch in row if ch != " "}
        if used != set(entry["ingredients"]):
            print(f"{ship.id}: pattern keys {sorted(used)} differ from ingredients {sorted(entry['ingredients'])}")
            problems += 1
    patterns = {}
    for ship, entry in built:
        key = tuple(entry["pattern"])
        if key in patterns:
            print(f"{ship.id}: same pattern as {patterns[key]}")
            problems += 1
        patterns[key] = ship.id

    os.makedirs(os.path.join(OUT, "config", "prefab_ships"), exist_ok=True)
    for ship, _ in built:
        with open(os.path.join(OUT, "config", "prefab_ships", f"{ship.id}.yml"), "w") as f:
            f.write(ship.model_yaml())
    with open(os.path.join(OUT, "ships.yml"), "w") as f:
        f.write("# BEGIN ucucraft-fleet (generated by ucucraft-countries/blockships/fleet.py)\n")
        for _, entry in built:
            f.write(entry_yaml(entry))
            f.write("\n")
        f.write("# END ucucraft-fleet\n")
    with open(os.path.join(OUT, "eras.txt"), "w") as f:
        for _, e in built:
            f.write(f"{e['id']}: {e['era']}\n")

    for ship, entry in built:
        print(f"{ship.id:22} {entry['era']:14} {len(ship.parts):4} blocks {sum(p.collide for p in ship.parts):3} colliders "
              f"{sum(1 for p in ship.parts if p.seat):2} seats {sum(1 for p in ship.parts if p.storage)} stores")

    if args.preview and vanilla:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        os.makedirs(os.path.join(OUT, "preview"), exist_ok=True)
        for ship, _ in built:
            preview(ship, vanilla, os.path.join(OUT, "preview", f"{ship.id}.png"))
        fig = plt.figure(figsize=(16, 9))
        for i, (ship, _) in enumerate(built):
            ax = fig.add_subplot(2, 4, i + 1, projection="3d")
            preview(ship, vanilla, None, ax)
            ax.set_title(ship.name, fontsize=10)
        fig.tight_layout()
        fig.savefig(os.path.join(OUT, "preview", "fleet.png"), dpi=110)
        plt.close(fig)
    if problems:
        print(f"{problems} problem(s)")
        sys.exit(1)


if __name__ == "__main__":
    main()
