"""Builds the licence seed folder that compose.yaml mounts as /seed (MD_SEED in .env).

Usage: python3 docker/make-licence-seed.py <MagicDraw user folder> <seed folder>

The MagicDraw user folder is the 2026x folder of `.magic.cyber.systems.engineer` on a machine where
MagicDraw already has its floating licence. The seed gets a copy of its mdmain.ini, and a global.opt
that keeps only the FLOATING group of options: the other groups hold accounts and personal settings.
"""
import shutil
import sys
from pathlib import Path

# MagicDraw writes global.opt with tabs: a group of options starts and ends at this depth. The file
# declares no namespace for its xmi: attributes, so an XML parser refuses it; lines are enough.
GROUP_START = "\t\t<mdElement"
GROUP_END = "\t\t</mdElement>"
KEPT_GROUP = "<name>FLOATING</name>"


def floating_only(lines):
    kept = []
    group = None
    for line in lines:
        if group is None and line.startswith(GROUP_START):
            group = [line]
        elif group is not None:
            group.append(line)
            if line.rstrip("\r\n") == GROUP_END:
                # The group's own name is the first <name> in it.
                names = [entry.strip() for entry in group if "<name>" in entry]
                if names and names[0] == KEPT_GROUP:
                    kept.extend(group)
                group = None
        else:
            kept.append(line)
    return kept


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    user_folder = Path(sys.argv[1]).expanduser()
    seed = Path(sys.argv[2]).expanduser()
    (seed / "data").mkdir(parents=True, exist_ok=True)
    shutil.copyfile(user_folder / "mdmain.ini", seed / "mdmain.ini")

    with open(user_folder / "data" / "global.opt", encoding="utf-8", newline="") as source:
        lines = floating_only(source.readlines())
    if not any(KEPT_GROUP in line for line in lines):
        sys.exit("No FLOATING group in global.opt: does this MagicDraw have its floating licence?")
    with open(seed / "data" / "global.opt", "w", encoding="utf-8", newline="") as target:
        target.writelines(lines)
    print(f"Seed written to {seed}: mdmain.ini and data/global.opt (FLOATING group only).")


main()
