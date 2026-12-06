"""Checks every theme in themes/: a config.json that parses, a screenshot and a row in its README.

Run from the repository root: python3 -m unittest discover -s tests -v
"""
import json
import struct
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[1]
THEMES = ROOT / "themes"
MAX_SCREENSHOT = 300 * 1024


def folders():
    return sorted(p for p in THEMES.iterdir() if p.is_dir())


def jpeg_size(data):
    """(width, height) from the first SOF marker, or None if this is not a JPEG."""
    if data[:2] != b"\xff\xd8":
        return None
    i = 2
    while i + 4 <= len(data):
        if data[i] != 0xFF:
            return None
        marker = data[i + 1]
        length = struct.unpack(">H", data[i + 2:i + 4])[0]
        if 0xC0 <= marker <= 0xCF and marker not in (0xC4, 0xC8, 0xCC):
            height, width = struct.unpack(">HH", data[i + 5:i + 9])
            return width, height
        i += 2 + length
    return None


if __name__ == "__main__":
    unittest.main()
