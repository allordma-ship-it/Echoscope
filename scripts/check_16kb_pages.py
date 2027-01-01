#!/usr/bin/env python3
"""
Checks that every 64-bit native library in an APK supports 16 KB memory pages (Google Play
requirement for apps targeting Android 15+): ELF LOAD segments and, for uncompressed libraries,
the position inside the APK must be aligned to 16 KB. Exits with 1 when one is not.

Usage: python3 scripts/check_16kb_pages.py <apk>
"""

from __future__ import annotations

import struct
import sys
import zipfile

PAGE = 16 * 1024
ABIS = ("lib/arm64-v8a/", "lib/x86_64/")


def min_load_alignment(elf: bytes) -> int:
    """Smallest p_align of the PT_LOAD segments of a little-endian ELF64 file."""
    if elf[:4] != b"\x7fELF" or elf[4] != 2:
        raise SystemExit("not an ELF64 library")
    phoff = struct.unpack_from("<Q", elf, 32)[0]
    phentsize, phnum = struct.unpack_from("<HH", elf, 54)
    aligns = []
    for i in range(phnum):
        off = phoff + i * phentsize
        if struct.unpack_from("<I", elf, off)[0] == 1:
            aligns.append(struct.unpack_from("<Q", elf, off + 48)[0])
    return min(aligns)


def main() -> None:
    path = sys.argv[1]
    bad = 0
    with zipfile.ZipFile(path) as apk, open(path, "rb") as raw:
        libs = [i for i in apk.infolist() if i.filename.startswith(ABIS) and i.filename.endswith(".so")]
        for info in libs:
            align = min_load_alignment(apk.read(info))
            raw.seek(info.header_offset + 26)
            name_len, extra_len = struct.unpack("<HH", raw.read(4))
            data = info.header_offset + 30 + name_len + extra_len
            stored = info.compress_type == zipfile.ZIP_STORED
            ok = align >= PAGE and (not stored or data % PAGE == 0)
            bad += not ok
            print(f"{'ok ' if ok else 'BAD'} {info.filename}  LOAD align {align}"
                  + (f", APK offset {'aligned' if data % PAGE == 0 else 'NOT aligned'}" if stored else ", compressed"))
    print(f"{len(libs)} native 64-bit libraries, {bad} not 16 KB compatible")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
