#!/usr/bin/env python3
"""
Reverts the reversible non-commercial HD media overrides (media/pocus_hd/) in one command,
restoring the original CC BY-SA 3.0 ECHOpedia clips and regenerating media_registry.json
and ASSET_LICENSES.md for a commercial release.

Usage: python3 scripts/revert_noncommercial_hd.py
"""

from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
HD_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "media", "pocus_hd")
OVERRIDES = os.path.join(ROOT, "scripts", "media_overrides.json")
BUILDER = os.path.join(ROOT, "scripts", "build_media_registry.py")


def main() -> None:
    if os.path.isdir(HD_DIR):
        shutil.rmtree(HD_DIR)
        print(f"Removed {os.path.relpath(HD_DIR, ROOT)}")

    overrides = json.load(open(OVERRIDES, encoding="utf-8")) if os.path.exists(OVERRIDES) else {}
    replacements = {k: v for k, v in overrides.get("replacements", {}).items() if not v.startswith("media/pocus_hd/")}
    assets = [a for a in overrides.get("assets", []) if not a.get("path", "").startswith("media/pocus_hd/")]
    out = {
        "_comment": "Hand-maintained input for scripts/build_media_registry.py. 'replacements': original asset path -> substitute asset path (the app then loads the substitute). 'assets': registry entries for substitute files.",
        "replacements": replacements,
        "assets": assets,
    }
    with open(OVERRIDES, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
        f.write("\n")

    subprocess.run([sys.executable, BUILDER], check=True)
    print("Reverted non-commercial HD overrides and rebuilt media_registry.json.")


if __name__ == "__main__":
    main()
