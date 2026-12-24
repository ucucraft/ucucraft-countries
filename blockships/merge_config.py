#!/usr/bin/env python3
"""Splice out/ships.yml into a BlockShips config.yml, right under its top-level `ships:` key.

    python3 merge_config.py /path/to/plugins/BlockShips/config.yml            # print the merged file
    python3 merge_config.py /path/to/plugins/BlockShips/config.yml --write    # rewrite it in place

Running it again replaces the earlier block between the BEGIN/END ucucraft-fleet markers, so the stock
smallship, bigship and smallairship entries and any hand edits elsewhere are kept.
"""
import argparse
import os
import re
import sys

import yaml

HERE = os.path.dirname(os.path.abspath(__file__))
BEGIN, END = "# BEGIN ucucraft-fleet", "# END ucucraft-fleet"


def merge(config: str, block: str) -> str:
    lines = config.splitlines(keepends=True)
    out, skipping = [], False
    for line in lines:
        if line.startswith(BEGIN):
            skipping = True
            continue
        if skipping:
            if line.startswith(END):
                skipping = False
            continue
        out.append(line)
    if skipping:
        raise SystemExit(f"{BEGIN} has no matching {END}")
    for i, line in enumerate(out):
        if re.match(r"^ships:\s*(#.*)?$", line):
            return "".join(out[: i + 1]) + block + "".join(out[i + 1:])
    raise SystemExit("no top-level `ships:` key in that config.yml")


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("config")
    ap.add_argument("--block", default=os.path.join(HERE, "out", "ships.yml"))
    ap.add_argument("--write", action="store_true")
    args = ap.parse_args()
    with open(args.config) as f:
        config = f.read()
    with open(args.block) as f:
        block = f.read()
    merged = merge(config, block)
    data = yaml.safe_load(merged)
    fleet = yaml.safe_load("ships:\n" + block)["ships"]
    missing = [k for k in fleet if k not in data.get("ships", {})]
    if missing:
        raise SystemExit(f"merged file lost {missing}")
    if args.write:
        with open(args.config, "w") as f:
            f.write(merged)
        print(f"{args.config}: {len(data['ships'])} ship types ({', '.join(data['ships'])})", file=sys.stderr)
    else:
        sys.stdout.write(merged)


if __name__ == "__main__":
    main()
