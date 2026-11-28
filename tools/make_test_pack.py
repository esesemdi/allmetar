#!/usr/bin/env python3
"""CI only: writes a small made-up chart pack so the emulator test can exercise the import.

The pictures are drawn here from nothing (two crossing lines and a frame); they are not charts
of any real aerodrome. usage: make_test_pack.py OUT.zip
"""
import json
import struct
import sys
import zipfile
import zlib


def png(width, height, pixels):
    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + bytes(pixels[y * width:(y + 1) * width]) for y in range(height))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 0, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def line(pixels, width, height, x0, y0, x1, y1, thickness):
    steps = max(abs(x1 - x0), abs(y1 - y0), 1)
    for i in range(steps + 1):
        x = x0 + (x1 - x0) * i // steps
        y = y0 + (y1 - y0) * i // steps
        for dy in range(-thickness, thickness + 1):
            for dx in range(-thickness, thickness + 1):
                px, py = x + dx, y + dy
                if 0 <= px < width and 0 <= py < height:
                    pixels[py * width + px] = 0


def drawing(width, height, runways):
    pixels = bytearray(b"\xff" * (width * height))
    for a, b, c, d in ((0, 0, width - 1, 0), (0, height - 1, width - 1, height - 1),
                       (0, 0, 0, height - 1), (width - 1, 0, width - 1, height - 1)):
        line(pixels, width, height, a, b, c, d, 2)
    for x0, y0, x1, y1, t in runways:
        line(pixels, width, height, int(x0 * width), int(y0 * height), int(x1 * width), int(y1 * height), t)
    return png(width, height, pixels)


def main():
    out = sys.argv[1]
    pack = {
        "edition": "Test pack - made-up drawings, not real charts",
        "charts": {
            "CYWG": [["TEST-SKETCH.png", "AERODROME SKETCH"], ["TEST-PROCEDURES.png", "VFR TERMINAL PROCEDURES"]],
        },
    }
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("pack.json", json.dumps(pack))
        z.writestr("TEST-SKETCH.png", drawing(700, 600, [(0.45, 0.1, 0.5, 0.9, 7), (0.15, 0.35, 0.8, 0.8, 7),
                                                         (0.6, 0.55, 0.75, 0.55, 2), (0.75, 0.55, 0.75, 0.7, 2)]))
        z.writestr("TEST-PROCEDURES.png", drawing(600, 780, [(0.5, 0.2, 0.5, 0.8, 3), (0.2, 0.5, 0.8, 0.5, 3),
                                                             (0.2, 0.2, 0.8, 0.8, 1), (0.8, 0.2, 0.2, 0.8, 1)]))
        z.writestr("../evil.png", b"not a picture")       # must be flattened to a harmless name or skipped
        z.writestr("notes.txt", b"ignored by the import")
    print("wrote", out)


if __name__ == "__main__":
    main()
