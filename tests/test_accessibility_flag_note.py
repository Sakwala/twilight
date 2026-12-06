"""Markdown readers shared with other test modules.

This module used to pin the note about the accessibility helper whose global flag is off (#1047),
against `ServiceRepair.java` of cleanyourtv's Java launcher. That launcher and its key helpers were
removed on 2026-12-06 (Twilight has no key helper), so those tests went with it. What is left are the
bullet and section readers: tests/test_readme_wireless_debugging.py imports `section` from here.

Run from the repository root: python3 -m unittest discover -s tests -v
"""
import unittest


START = "- **The list still names the helper but"


def bullet(text, start):
    """The markdown bullet that begins with `start`, its continuation lines and any indented block."""
    lines = text.split("\n")
    first = next(i for i, line in enumerate(lines) if line.startswith(start))
    out = [lines[first]]
    for line in lines[first + 1:]:
        if line.startswith("- **") or line.startswith("## "):
            break
        out.append(line)
    return "\n".join(out)


def section(text, heading):
    """The body under a `## ` heading, up to the next `## `."""
    lines = text.split("\n")
    start = next(i for i, line in enumerate(lines) if line.startswith(heading))
    out = []
    for line in lines[start + 1:]:
        if line.startswith("## "):
            break
        out.append(line)
    return "\n".join(out)


class ReaderTest(unittest.TestCase):
    def test_bullet_extraction_stops_at_the_next_bullet(self):
        sample = "\n".join([START + " one", "  two", "- **Next** three"])
        self.assertEqual(bullet(sample, START), START + " one\n  two")

    def test_bullet_extraction_stops_at_the_next_heading(self):
        sample = "\n".join([START + " one", "  two", "## Next section", "text"])
        self.assertEqual(bullet(sample, START), START + " one\n  two")

    def test_bullet_extraction_keeps_an_indented_block(self):
        sample = "\n".join([START + " one", "", "  ```sh", "  tools/tv.py 'x'", "  ```", "", "prose"])
        self.assertIn("tools/tv.py 'x'", bullet(sample, START))

    def test_section_extraction_stops_at_the_next_heading(self):
        sample = "\n".join(["## One", "body", "## Two", "other"])
        self.assertEqual(section(sample, "## One"), "body")


if __name__ == "__main__":
    unittest.main()
