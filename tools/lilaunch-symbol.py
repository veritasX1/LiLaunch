#!/usr/bin/env python3
"""LiLaunch: App-Symbol nach Apple HIG erzeugen (Vektoren + PNGs aus einer Geometrie).

    tools/lilaunch-symbol.py [vorschau.png]

Bildidee: Home-Bildschirm – vier Symbole im Raster über einem Dock, weiß auf Indigo-Verlauf mit
Licht von oben. HIG „App icons“: eine Bildidee, keine Schrift, kein Foto, Fläche ganz gefüllt,
Ecken macht die Maske (nie ins Bild malen), Ebenen für Tiefe, einfarbige Fassung für „Eingefärbt“.
Ecken der Kacheln als kontinuierliche Kurve wie iOS (PaintCode-Näherung).

Schreibt (Raster 108, sichtbar 18..90 wie Android adaptive icons):
  res/drawable/ic_launcher_home_background.xml, …_foreground.xml
  lawnchair/res/drawable/ic_launcher_home_monochrome.xml
  res/mipmap-*/ic_launcher_home.png (Squircle) und …_round.png (Kreis)
  ic_launcher_home-playstore.png (512, voll), lawnchair/res/drawable/ic_launcher_home_comp.png (Über)
Werte nur hier ändern und neu erzeugen.
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

REPO = Path(__file__).resolve().parent.parent

TOP = (0x7D, 0x7A, 0xFF)      # Indigo hell (Apple systemIndigo dunkel)
BOTTOM = (0x4A, 0x45, 0xD8)   # Indigo kräftig
TILE = 13.5
GAP = 4.5
R = 3.1                        # ≈ 0,23 × Kachel wie die iOS-Symbolecke
SHADOW_DY = 1.2
SHADOW = (0x1E, 0x1A, 0x80, 0x2E)
DOCK_H = 7.0
DOCK_GAP = 5.0
DOCK_PAD = 2.5
DOCK_ALPHA = 0x73
ICON_CORNER = 0.2237           # Maskenecke der Vorschau-PNGs (iOS)

# Kontinuierliche Ecke: Abstände in Vielfachen des Radius
K = [1.52866, 1.08849, 0.86840, 0.63149, 0.37282, 0.16853, 0.07491, 0.02236]


def tiles():
    sx = 54 - (2 * TILE + GAP) / 2
    sy = 54 - (2 * TILE + GAP + DOCK_GAP + DOCK_H) / 2
    for row in range(2):
        for col in range(2):
            yield sx + col * (TILE + GAP), sy + row * (TILE + GAP)


def dock():
    w = 2 * TILE + GAP + 2 * DOCK_PAD
    y = 54 + (2 * TILE + GAP + DOCK_GAP + DOCK_H) / 2 - DOCK_H
    return 54 - w / 2, y, w, DOCK_H


def squircle(x, y, w, h, r):
    """Abgerundetes Rechteck mit kontinuierlichen Ecken als [(befehl, punkte)]."""
    a, b, c, d, e, f, g, i = [k * r for k in K]
    return [
        ("M", [(x + a, y)]), ("L", [(x + w - a, y)]),
        ("C", [(x + w - b, y), (x + w - c, y + i), (x + w - d, y + g)]),
        ("C", [(x + w - e, y + f), (x + w - f, y + e), (x + w - g, y + d)]),
        ("C", [(x + w - i, y + c), (x + w, y + b), (x + w, y + a)]),
        ("L", [(x + w, y + h - a)]),
        ("C", [(x + w, y + h - b), (x + w - i, y + h - c), (x + w - g, y + h - d)]),
        ("C", [(x + w - f, y + h - e), (x + w - e, y + h - f), (x + w - d, y + h - g)]),
        ("C", [(x + w - c, y + h - i), (x + w - b, y + h), (x + w - a, y + h)]),
        ("L", [(x + a, y + h)]),
        ("C", [(x + b, y + h), (x + c, y + h - i), (x + d, y + h - g)]),
        ("C", [(x + e, y + h - f), (x + f, y + h - e), (x + g, y + h - d)]),
        ("C", [(x + i, y + h - c), (x, y + h - b), (x, y + h - a)]),
        ("L", [(x, y + a)]),
        ("C", [(x, y + b), (x + i, y + c), (x + g, y + d)]),
        ("C", [(x + f, y + e), (x + e, y + f), (x + d, y + g)]),
        ("C", [(x + c, y + i), (x + b, y), (x + a, y)]),
    ]


def tile_shapes(dy=0.0):
    return [squircle(x, y + dy, TILE, TILE, R) for x, y in tiles()]


def dock_shape():
    x, y, w, h = dock()
    return squircle(x, y, w, h, h / 2 / K[0])


def path_data(segs):
    return "".join(cmd + " ".join(f"{px:.2f},{py:.2f}" for px, py in pts) for cmd, pts in segs) + "Z"


def polygon(segs, scale, off, steps=16):
    pts, cur = [], None
    for cmd, p in segs:
        if cmd in "ML":
            cur = p[0]
            pts.append(cur)
            continue
        for s in range(1, steps + 1):
            t = s / steps
            u = 1 - t
            pts.append(tuple(u ** 3 * cur[k] + 3 * u * u * t * p[0][k] + 3 * u * t * t * p[1][k]
                             + t ** 3 * p[2][k] for k in range(2)))
        cur = p[2]
    return [((px - off) * scale, (py - off) * scale) for px, py in pts]


def argb(rgb, alpha=0xFF):
    return f"#{alpha:02X}" + "".join(f"{v:02X}" for v in rgb)


HEADER = """<?xml version="1.0" encoding="utf-8"?>
<!-- LiLaunch-Symbol nach Apple HIG. Erzeugt von tools/lilaunch-symbol.py – dort ändern. -->
"""
VECTOR = """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
"""


def path_xml(color, segs):
    return f'    <path\n        android:fillColor="{color}"\n        android:pathData="{path_data(segs)}" />\n'


def write_vectors():
    background = HEADER + f"""<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="54"
                android:startY="18"
                android:endX="54"
                android:endY="90"
                android:startColor="{argb(TOP)}"
                android:endColor="{argb(BOTTOM)}" />
        </aapt:attr>
    </path>
</vector>
"""
    foreground = HEADER + VECTOR + path_xml(argb((255, 255, 255), DOCK_ALPHA), dock_shape())
    foreground += "".join(path_xml(argb(SHADOW[:3], SHADOW[3]), s) for s in tile_shapes(SHADOW_DY))
    foreground += "".join(path_xml("#FFFFFFFF", s) for s in tile_shapes()) + "</vector>\n"
    monochrome = HEADER + VECTOR + "".join(
        path_xml("#FFFFFFFF", s) for s in tile_shapes() + [dock_shape()]) + "</vector>\n"
    (REPO / "res/drawable/ic_launcher_home_background.xml").write_text(background)
    (REPO / "res/drawable/ic_launcher_home_foreground.xml").write_text(foreground)
    (REPO / "lawnchair/res/drawable/ic_launcher_home_monochrome.xml").write_text(monochrome)


def render(px, mask):
    """Ganzes Symbol, sichtbarer Bereich 18..90 auf px Pixel; mask: 'squircle', 'circle' oder None."""
    ss = 4
    size = px * ss
    scale = size / 72.0
    off = 18.0
    img = Image.new("RGBA", (size, size))
    d = ImageDraw.Draw(img)
    for yy in range(size):
        t = yy / (size - 1)
        d.line([(0, yy), (size, yy)], fill=tuple(round(TOP[k] + (BOTTOM[k] - TOP[k]) * t) for k in range(3)))

    def layer(shapes, fill, blur=0.0):
        nonlocal img
        lay = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        ld = ImageDraw.Draw(lay)
        for s in shapes:
            ld.polygon(polygon(s, scale, off), fill=fill)
        if blur:
            lay = lay.filter(ImageFilter.GaussianBlur(blur * scale))
        img = Image.alpha_composite(img, lay)

    layer([dock_shape()], (255, 255, 255, DOCK_ALPHA))
    layer(tile_shapes(SHADOW_DY), SHADOW, blur=0.6)
    layer(tile_shapes(), (255, 255, 255, 255))
    if mask:
        m = Image.new("L", (size, size), 0)
        md = ImageDraw.Draw(m)
        if mask == "circle":
            md.ellipse([0, 0, size - 1, size - 1], fill=255)
        else:
            md.polygon(polygon(squircle(0, 0, 72, 72, 72 * ICON_CORNER), scale, 0), fill=255)
        img.putalpha(m)
    return img.resize((px, px), Image.LANCZOS)


def write_pngs():
    for density, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        folder = REPO / f"res/mipmap-{density}"
        render(px, "squircle").save(folder / "ic_launcher_home.png", optimize=True)
        render(px, "circle").save(folder / "ic_launcher_home_round.png", optimize=True)
    render(512, None).convert("RGB").save(REPO / "ic_launcher_home-playstore.png", optimize=True)
    render(512, "squircle").save(REPO / "lawnchair/res/drawable/ic_launcher_home_comp.png", optimize=True)


if __name__ == "__main__":
    write_vectors()
    write_pngs()
    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (3 * 276 + 12, 288), (242, 242, 247, 255))
        for n, mask in enumerate(["squircle", "circle", None]):
            sheet.alpha_composite(render(256, mask), (12 + n * 276, 16))
        sheet.save(sys.argv[1])
