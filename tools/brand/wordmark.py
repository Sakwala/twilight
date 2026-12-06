"""Make Twilight's brand pictures: the SVG files in docs/brand/ and the TV banner vector.

The wordmark "twilight" is drawn from the font the app already ships,
launcher/app/src/main/res/font/space_grotesk.ttf (Space Grotesk, variable,
SIL Open Font License 1.1), instantiated at weight 500 with letter spacing
-0.03 em. Its glyph outlines are written as path data, so the banner and the
README logo need no font at run time. Run it again after a change to the
design to regenerate every file it writes:

    python3 tools/brand/wordmark.py            # from the repository root

It needs fontTools (https://github.com/fonttools/fonttools, MIT licence),
which is deliberately not in any requirements file: install it in a throwaway
virtual environment (python3 -m venv /tmp/brandvenv; /tmp/brandvenv/bin/pip
install fonttools) and run the script with that interpreter. The design is
"Twilight v4a - Blue hour", chosen by the owner on 2026-12-07; see
docs/brand/README.md. The adaptive launcher icon (res/mipmap-anydpi and
res/drawable/ic_launcher_*.xml) has no lettering and is written by hand.
"""

import math
import os

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FONT = os.path.join(ROOT, 'launcher/app/src/main/res/font/space_grotesk.ttf')
BRAND = os.path.join(ROOT, 'docs/brand')
BANNER_XML = os.path.join(ROOT, 'launcher/app/src/main/res/drawable/banner.xml')

WORD = 'twilight'
WEIGHT = 500
SPACING_EM = -0.03

MOON = 'M32.04 23A12 12 0 1 1 55.96 23z'
MOON_FILL = '#EAF2FF'
TILE = (6, 26, 52, 28, 10)  # x, y, width, height, rx on the 64x64 grid
TILE_FILL = '#FF7A59'
ICON_STOPS = [('#0B2A80', 0), ('#123FA8', 0.45), ('#1A58C4', 0.78), ('#2A74D6', 1)]
BANNER_STOPS = [('#0B2A80', 0), ('#123FA8', 0.40), ('#1A58C4', 0.75), ('#2A74D6', 1)]
# (x, y) as fractions of the banner, and opacity
STARS = [(0.22, 0.14, 0.7), (0.31, 0.08, 0.5), (0.78, 0.12, 0.6), (0.88, 0.22, 0.55), (0.12, 0.40, 0.5)]
CLOUDS = [(0.30, 0.26, 0.16), (0.60, 0.20, 0.11), (0.80, 0.34, 0.18)]
INK_LIGHT, GROUND_LIGHT = '#2A1530', '#FFF3EA'
INK_DARK, GROUND_DARK = '#FFF3EA', '#16131F'


def num(v):
    s = f'{v:.2f}'.rstrip('0').rstrip('.')
    return '0' if s == '-0' else s


class Font:
    def __init__(self):
        font = instancer.instantiateVariableFont(TTFont(FONT), {'wght': WEIGHT})
        self.glyphs = font.getGlyphSet()
        self.cmap = font.getBestCmap()
        self.upem = font['head'].unitsPerEm
        self.ascent = font['hhea'].ascent
        self.descent = -font['hhea'].descent
        self.hmtx = font['hmtx']

    def width(self, size):
        """Width of the word at a font size, without spacing after the last letter."""
        units = sum(self.hmtx[self.cmap[ord(c)]][0] for c in WORD)
        return (units + SPACING_EM * self.upem * (len(WORD) - 1)) * size / self.upem

    def path(self, size, x, baseline):
        """Path data of the word at a font size, its left edge at x, its baseline at y=baseline (y down)."""
        scale = size / self.upem
        pen = SVGPathPen(self.glyphs, ntos=num)
        for c in WORD:
            name = self.cmap[ord(c)]
            self.glyphs[name].draw(TransformPen(pen, (scale, 0, 0, -scale, x, baseline)))
            x += (self.hmtx[name][0] + SPACING_EM * self.upem) * scale
        return pen.getCommands()

    def baseline(self, size, centre_y):
        """Baseline that centres the line box (hhea ascent and descent) on centre_y, as a CSS flex row does."""
        return centre_y + (self.ascent - self.descent) / 2 * size / self.upem


def mark_svg(x, y, size, moon=MOON_FILL, tile=TILE_FILL):
    """The mark's two shapes, its 64x64 grid placed at (x, y) and size wide."""
    tx, ty, tw, th, rx = TILE
    return (f'<g transform="translate({num(x)} {num(y)}) scale({num(size / 64)})">'
            f'<path fill="{moon}" d="{MOON}"/>'
            f'<rect fill="{tile}" x="{tx}" y="{ty}" width="{tw}" height="{th}" rx="{rx}"/></g>')


def lockup(font, width, height, scale):
    """Mark and wordmark centred in width x height: mark box 120*scale, gap 18*scale, font size 100*scale."""
    box, gap, size = 120 * scale, 18 * scale, 100 * scale
    total = box + gap + font.width(size)
    x = (width - total) / 2
    return x, (height - box) / 2, box, font.path(size, x + box + gap, font.baseline(size, height / 2))


def css_line(angle_deg, w, h):
    """Ends of a CSS linear-gradient line at angle_deg for a w x h box."""
    a = math.radians(angle_deg)
    dx, dy = math.sin(a), -math.cos(a)
    half = (abs(w * dx) + abs(h * dy)) / 2
    return w / 2 - dx * half, h / 2 - dy * half, w / 2 + dx * half, h / 2 + dy * half


def svg_stops(stops):
    return ''.join(f'<stop offset="{num(o * 100)}%" stop-color="{c}"/>' for c, o in stops)


def svg(width, height, body, title):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
            f'viewBox="0 0 {width} {height}" role="img" aria-label="{title}">'
            f'<title>{title}</title>{body}</svg>\n')


def banner_body(font, w, h):
    defs = (f'<defs><linearGradient id="sky" x1="0" y1="0" x2="0" y2="{h}" gradientUnits="userSpaceOnUse">'
            f'{svg_stops(BANNER_STOPS)}</linearGradient>'
            '<radialGradient id="cloud"><stop offset="0%" stop-color="#FFFFFF"/>'
            '<stop offset="100%" stop-color="#FFFFFF" stop-opacity="0"/></radialGradient></defs>')
    body = defs + f'<rect width="{w}" height="{h}" fill="url(#sky)"/>'
    for cx, cy, op in CLOUDS:
        body += (f'<ellipse cx="{num(cx * w)}" cy="{num(cy * h)}" rx="{num(0.15 * w)}" ry="{num(0.10 * h)}" '
                 f'fill="url(#cloud)" opacity="{op}"/>')
    for sx, sy, op in STARS:
        body += f'<circle cx="{num(sx * w)}" cy="{num(sy * h)}" r="1.5" fill="#FFFFFF" opacity="{op}"/>'
    x, y, box, word = lockup(font, w, h, h / 360)
    return body + mark_svg(x, y, box) + f'<path fill="#FFFFFF" d="{word}"/>'


def banner_vector(font):
    """res/drawable/banner.xml: the 640x360 banner as a 320x180 dp vector drawable."""
    w, h = 640, 360
    item = '\n'.join(f'                    <item android:color="{c}" android:offset="{num(o)}" />'
                     for c, o in BANNER_STOPS)
    out = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<!-- Generated by tools/brand/wordmark.py from docs/brand (design "Twilight v4a - Blue hour"); do not edit by hand.',
        '     A TV banner is 320x180 dp by definition, larger than lint\'s 200 dp advice for vector icons. -->',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    xmlns:aapt="http://schemas.android.com/aapt"',
        '    xmlns:tools="http://schemas.android.com/tools"',
        '    tools:ignore="VectorRaster"',
        '    android:width="320dp"', '    android:height="180dp"',
        f'    android:viewportWidth="{w}"', f'    android:viewportHeight="{h}">',
        f'    <path android:pathData="M0,0h{w}v{h}h-{w}z">',
        '        <aapt:attr name="android:fillColor">',
        f'            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="0" android:endY="{h}">',
        item, '            </gradient>', '        </aapt:attr>', '    </path>',
    ]
    rx, ry = 0.15 * w, 0.10 * h
    for cx, cy, op in CLOUDS:
        # A circle of radius rx with a radial gradient, squashed to ry by its group: a soft ellipse.
        out += [
            f'    <group android:translateX="{num(cx * w)}" android:translateY="{num(cy * h)}" android:scaleY="{num(ry / rx)}">',
            f'        <path android:fillAlpha="{op}" android:pathData="M-{num(rx)},0a{num(rx)},{num(rx)} 0 1,0 {num(2 * rx)},0a{num(rx)},{num(rx)} 0 1,0 -{num(2 * rx)},0z">',
            '            <aapt:attr name="android:fillColor">',
            f'                <gradient android:type="radial" android:centerX="0" android:centerY="0" android:gradientRadius="{num(rx)}"',
            '                    android:startColor="#FFFFFFFF" android:endColor="#00FFFFFF" />',
            '            </aapt:attr>', '        </path>', '    </group>',
        ]
    for sx, sy, op in STARS:
        x, y = sx * w, sy * h
        out.append(f'    <path android:fillColor="#FFFFFF" android:fillAlpha="{op}" '
                   f'android:pathData="M{num(x - 1.5)},{num(y)}a1.5,1.5 0 1,0 3,0a1.5,1.5 0 1,0 -3,0z" />')
    x, y, box, word = lockup(font, w, h, 1)
    tx, ty, tw, th, r = TILE
    out += [
        f'    <group android:translateX="{num(x)}" android:translateY="{num(y)}" android:scaleX="{num(box / 64)}" android:scaleY="{num(box / 64)}">',
        f'        <path android:fillColor="{MOON_FILL}" android:pathData="{MOON}" />',
        f'        <path android:fillColor="{TILE_FILL}" android:pathData="M{tx + r},{ty}h{tw - 2 * r}a{r},{r} 0 0,1 {r},{r}v{th - 2 * r}'
        f'a{r},{r} 0 0,1 -{r},{r}h-{tw - 2 * r}a{r},{r} 0 0,1 -{r},-{r}v-{th - 2 * r}a{r},{r} 0 0,1 {r},-{r}z" />',
        '    </group>',
        f'    <path android:fillColor="#FFFFFF" android:pathData="{word}" />',
        '</vector>', '',
    ]
    return '\n'.join(out)


def main():
    font = Font()
    files = {}
    files['twilight-mark.svg'] = svg(64, 64, mark_svg(0, 0, 64), 'Twilight')

    s = 512
    x1, y1, x2, y2 = css_line(165, s, s)
    size = 0.62 * s
    files['twilight-icon.svg'] = svg(s, s, (
        f'<defs><linearGradient id="ground" x1="{num(x1)}" y1="{num(y1)}" x2="{num(x2)}" y2="{num(y2)}" '
        f'gradientUnits="userSpaceOnUse">{svg_stops(ICON_STOPS)}</linearGradient></defs>'
        f'<rect width="{s}" height="{s}" rx="112" fill="url(#ground)"/>'
        + mark_svg((s - size) / 2, (s - size) / 2, size)), 'Twilight')

    files['twilight-banner.svg'] = svg(640, 360, banner_body(font, 640, 360), 'Twilight')

    w, h, r = 544, 140, 24
    x, y, box, word = lockup(font, w, h, 0.8)
    files['twilight-wordmark.svg'] = svg(w, h, mark_svg(x, y, box) + f'<path fill="#FFFFFF" d="{word}"/>', 'Twilight')
    for name, ink, ground in (('light', INK_LIGHT, GROUND_LIGHT), ('dark', INK_DARK, GROUND_DARK)):
        files[f'twilight-logo-{name}.svg'] = svg(w, h, (
            f'<rect width="{w}" height="{h}" rx="{r}" fill="{ground}"/>'
            + mark_svg(x, y, box, ink, ink) + f'<path fill="{ink}" d="{word}"/>'), 'Twilight')

    os.makedirs(BRAND, exist_ok=True)
    for name, text in files.items():
        with open(os.path.join(BRAND, name), 'w', encoding='utf-8') as f:
            f.write(text)
    with open(BANNER_XML, 'w', encoding='utf-8') as f:
        f.write(banner_vector(font))
    print('\n'.join(sorted(files)) + '\n' + os.path.relpath(BANNER_XML, ROOT))


if __name__ == '__main__':
    main()
