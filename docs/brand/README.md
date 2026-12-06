# Twilight brand

Design "Twilight v4a · Blue hour", chosen on 2026-12-07. Tagline: **Where the evening begins.**

## Files

| File | What it is |
|---|---|
| [`twilight-mark.svg`](twilight-mark.svg) | The mark alone on a 64x64 grid, transparent ground: a pale half moon rising behind a wide rounded tile. |
| [`twilight-icon.svg`](twilight-icon.svg) | App icon, 512x512 rounded square: the mark (62% of the width) centred on the blue-hour ground at 165 degrees. |
| [`twilight-banner.svg`](twilight-banner.svg) | TV banner, 640x360 (shown at 320x180): mark and wordmark centred on the blue-hour ground straight down, with five stars and three soft clouds. |
| [`twilight-wordmark.svg`](twilight-wordmark.svg) | Mark and wordmark in white on a transparent ground, 544x140, for dark pages. |
| [`twilight-logo-light.svg`](twilight-logo-light.svg) | One colour, `#2A1530` on `#FFF3EA`, 544x140 with 24 px corners. |
| [`twilight-logo-dark.svg`](twilight-logo-dark.svg) | One colour, `#FFF3EA` on `#16131F`, 544x140 with 24 px corners. |

In the app the banner is `launcher/app/src/main/res/drawable/banner.xml` (a vector drawable made
from the same numbers) and the launcher icon is the adaptive icon
`launcher/app/src/main/res/mipmap-anydpi/ic_launcher.xml`, with its ground in
`drawable/ic_launcher_background.xml` and the mark (its 64-unit grid 52 of 108 dp wide) in
`drawable/ic_launcher_foreground.xml`.

## Mark

On a 64x64 grid, drawn in this order:

- Moon: path `M32.04 23A12 12 0 1 1 55.96 23z`, fill `#EAF2FF`.
- Tile: rect `x=6 y=26 width=52 height=28 rx=10`, fill `#FF7A59`. Its top edge sits 3 units below the moon's flat edge.

## Ground: blue hour

| Colour | Icon stop (165 degrees) | Banner stop (straight down) |
|---|---|---|
| `#0B2A80` | 0% | 0% |
| `#123FA8` | 45% | 40% |
| `#1A58C4` | 78% | 75% |
| `#2A74D6` | 100% | 100% |

The 165-degree gradient is the CSS angle: it runs from the top, a little to the left, to the
bottom, a little to the right. Banner stars: white dots of 1.5 px radius at 22%/14%, 31%/8%,
78%/12%, 88%/22% and 12%/40% of width/height, opacity 0.5 to 0.7. Banner clouds: white ellipses
30% wide and 20% high, centred at 30%/26%, 60%/20% and 80%/34%, opacity 0.11 to 0.18 at the
centre fading to nothing at the edge.

## Wordmark

`twilight` in lower case, Space Grotesk at weight 500, letter spacing -0.03 em, white on the
ground (or the one ink colour). In the banner the mark is one third of the height (120 of 360),
then a gap of 18, then the wordmark at a font size of 100, the pair centred both ways.

Space Grotesk is copyright 2020 The Space Grotesk Project Authors and licensed under the SIL Open
Font License 1.1 (`launcher/licenses/SpaceGrotesk-OFL.txt`); the app already ships it as
`launcher/app/src/main/res/font/space_grotesk.ttf`. The letters in these files are that font's
own outlines, so no font is needed to show them.

## Regenerating

[`tools/brand/wordmark.py`](../../tools/brand/wordmark.py) instantiates the font at weight 500
with fontTools, writes the outlines of `twilight` as path data with the letter spacing applied,
and writes every SVG here and the banner drawable. fontTools is not in any requirements file;
the script's docstring says how to run it in a throwaway virtual environment.
