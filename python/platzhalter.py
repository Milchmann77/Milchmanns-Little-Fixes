#!/usr/bin/env python3
r"""
Platzhaltermuenzen fuer Milchmanns Little Fixes.

Legt fuer jede Kryptowaehrung aus coins.txt, die noch kein Bild hat, eine
Platzhaltermuenze an (32x32, Farbe aus der Liste, Kuerzel darauf) - und das
Item-Modell dazu, falls es fehlt. Vorhandene Bilder und Modelle werden nie
ueberschrieben; ein echtes Bild bleibt also, wo es ist.

Aufruf im Ordner D:\MCP\python:
    python platzhalter.py
Braucht Pillow:
    pip install pillow
"""
import colorsys
import math
import os
import sys

try:
    from PIL import Image
except ImportError:
    sys.exit("Pillow fehlt:  pip install pillow")

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "milifi")
COINS = os.path.join(ASSETS, "coins.txt")
TEXTURES = os.path.join(ASSETS, "textures", "items", "crypto")
MODELS = os.path.join(ASSETS, "models", "item")

SIZE = 32
R_ALLOW = 14.2   # Schrift darf bis in den Muenzrand reichen, nicht bis an die Kontur

# Grundfarbe der Muenze je Minecraft-Farbcode aus coins.txt
BASE = {
    "0": "2B2B2B", "1": "2440B0", "2": "23913A", "3": "17908F", "4": "A32626", "5": "8C2FA3",
    "6": "F0A020", "7": "9A9A9A", "8": "5A5A5A", "9": "4A60F0", "a": "4CC94C", "b": "3CC3D6",
    "c": "E04848", "d": "D65CD6", "e": "E6CF3A", "f": "D8D8D8",
}

F35 = {
 'A':"010 101 111 101 101", 'B':"110 101 110 101 110", 'C':"011 100 100 100 011",
 'D':"110 101 101 101 110", 'E':"111 100 110 100 111", 'F':"111 100 110 100 100",
 'G':"011 100 101 101 011", 'H':"101 101 111 101 101", 'I':"111 010 010 010 111",
 'J':"001 001 001 101 010", 'K':"101 110 100 110 101", 'L':"100 100 100 100 111",
 'M':"10001 11011 10101 10001 10001", 'N':"1001 1101 1011 1001 1001", 'O':"111 101 101 101 111",
 'P':"110 101 110 100 100", 'Q':"010 101 101 110 011", 'R':"110 101 110 101 101",
 'S':"011 100 010 001 110", 'T':"111 010 010 010 010", 'U':"101 101 101 101 111",
 'V':"101 101 101 101 010", 'W':"10001 10001 10101 11011 10001", 'X':"101 101 010 101 101",
 'Y':"101 101 010 010 010", 'Z':"111 001 010 100 111",
 '0':"010 101 101 101 010", '1':"010 110 010 010 111", '2':"110 001 010 100 111",
 '3':"110 001 010 001 110", '4':"101 101 111 001 001", '5':"111 100 110 001 110",
 '6':"011 100 110 101 010", '7':"111 001 010 010 010", '8':"010 101 010 101 010",
 '9':"010 101 011 001 110",
}
F57 = {
 'A':"01110 10001 10001 11111 10001 10001 10001", 'B':"11110 10001 10001 11110 10001 10001 11110",
 'C':"01110 10001 10000 10000 10000 10001 01110", 'D':"11100 10010 10001 10001 10001 10010 11100",
 'E':"11111 10000 10000 11110 10000 10000 11111", 'F':"11111 10000 10000 11110 10000 10000 10000",
 'G':"01110 10001 10000 10111 10001 10001 01111", 'H':"10001 10001 10001 11111 10001 10001 10001",
 'I':"01110 00100 00100 00100 00100 00100 01110", 'J':"00111 00010 00010 00010 00010 10010 01100",
 'K':"10001 10010 10100 11000 10100 10010 10001", 'L':"10000 10000 10000 10000 10000 10000 11111",
 'M':"10001 11011 10101 10101 10001 10001 10001", 'N':"10001 10001 11001 10101 10011 10001 10001",
 'O':"01110 10001 10001 10001 10001 10001 01110", 'P':"11110 10001 10001 11110 10000 10000 10000",
 'Q':"01110 10001 10001 10001 10101 10010 01101", 'R':"11110 10001 10001 11110 10100 10010 10001",
 'S':"01111 10000 10000 01110 00001 00001 11110", 'T':"11111 00100 00100 00100 00100 00100 00100",
 'U':"10001 10001 10001 10001 10001 10001 01110", 'V':"10001 10001 10001 10001 10001 01010 00100",
 'W':"10001 10001 10001 10101 10101 10101 01010", 'X':"10001 10001 01010 00100 01010 10001 10001",
 'Y':"10001 10001 10001 01010 00100 00100 00100", 'Z':"11111 00001 00010 00100 01000 10000 11111",
 '0':"01110 10001 10011 10101 11001 10001 01110", '1':"00100 01100 00100 00100 00100 00100 01110",
 '2':"01110 10001 00001 00010 00100 01000 11111", '3':"11111 00010 00100 00010 00001 10001 01110",
 '4':"00010 00110 01010 10010 11111 00010 00010", '5':"11111 10000 11110 00001 00001 10001 01110",
 '6':"00110 01000 10000 11110 10001 10001 01110", '7':"11111 00001 00010 00100 01000 01000 01000",
 '8':"01110 10001 10001 01110 10001 10001 01110", '9':"01110 10001 10001 01111 00001 00010 01100",
}


def clamp01(v):
    return max(0.0, min(1.0, v))


def shade(rgb, dl):
    h, l, s = colorsys.rgb_to_hls(*(c / 255.0 for c in rgb))
    return tuple(int(round(c * 255)) for c in colorsys.hls_to_rgb(h, clamp01(l + dl), s))


def luminance(rgb):
    def ch(c):
        c /= 255.0
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (ch(c) for c in rgb)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def glyph_w(font, ch):
    return len(font[ch].split()[0])


def font_h(font):
    return len(next(iter(font.values())).split())


def line_w(line, font, scale, gap):
    return sum(glyph_w(font, c) * scale for c in line) + (len(line) - 1) * gap


def candidates(sym):
    n = len(sym)
    one = lambda f, s, g: [[(sym, f, s, g)]]
    if n <= 2:
        opts = one(F35, 3, 3) + one(F35, 2, 2) + one(F57, 1, 1) + one(F35, 1, 1)
    elif n == 3:
        opts = one(F35, 2, 2) + one(F57, 1, 1) + one(F35, 1, 1)
    elif n == 4:
        opts = one(F57, 1, 1) + one(F35, 1, 1)
    elif n <= 6:
        opts = one(F35, 1, 1)
    else:
        opts = []
    cut = (n + 1) // 2
    opts.append([(sym[:cut], F35, 1, 1), (sym[cut:], F35, 1, 1)])
    return opts


def fits(block):
    heights = [font_h(f) * s for (_, f, s, _) in block]
    total_h = sum(heights) + 2 * (len(block) - 1) + 1
    y0 = (SIZE - total_h + 1) // 2
    y = y0
    for (line, f, s, g), h in zip(block, heights):
        w = line_w(line, f, s, g) + 1
        dy = max(abs(y - 16), abs(y + h + 1 - 16))
        if dy >= R_ALLOW or w > 2 * math.sqrt(R_ALLOW ** 2 - dy ** 2):
            return None
        y += h + 2
    return y0, heights


def choose(sym):
    for block in candidates(sym):
        r = fits(block)
        if r:
            return block, r
    block = candidates(sym)[-1]
    return block, ((SIZE - 13) // 2, [5, 5])


def render(sym, base):
    h, l, s = colorsys.rgb_to_hls(*(c / 255.0 for c in base))
    base = tuple(int(round(c * 255)) for c in colorsys.hls_to_rgb(h, min(max(l, 0.24), 0.78), s))
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    outline, groove = shade(base, -0.30), shade(base, -0.13)
    for y in range(SIZE):
        for x in range(SIZE):
            dx, dy = x + 0.5 - 16, y + 0.5 - 16
            d = math.hypot(dx, dy)
            if d >= 15.9:
                continue
            light = (-dx - dy) / (math.sqrt(2) * 16)
            if d >= 14.9:
                c = outline
            elif d >= 13.4:
                c = shade(base, 0.10 + round(light * 0.12 / 0.04) * 0.04)
            elif d >= 12.4:
                c = groove
            else:
                c = shade(base, round(light * 0.10 / 0.035) * 0.035)
            px[x, y] = c + (255,)

    dark_text = luminance(base) > 0.45
    ink = (34, 34, 34) if dark_text else (255, 255, 255)
    ink_shadow = shade(base, 0.16) if dark_text else shade(base, -0.24)
    block, (y0, heights) = choose(sym)
    for (line, font, scale, gap), hgt in zip(block, heights):
        x0 = (SIZE - (line_w(line, font, scale, gap) + 1) + 1) // 2
        for colour, off in ((ink_shadow, 1), (ink, 0)):
            cx = x0
            for ch in line:
                for gy, row in enumerate(font[ch].split()):
                    for gx, on in enumerate(row):
                        if on != "1":
                            continue
                        for sy in range(scale):
                            for sx in range(scale):
                                X, Y = cx + gx * scale + sx + off, y0 + gy * scale + sy + off
                                if 0 <= X < SIZE and 0 <= Y < SIZE and px[X, Y][3]:
                                    px[X, Y] = colour + (255,)
                cx += glyph_w(font, ch) * scale + gap
        y0 += hgt + 2
    return img


MODEL = ('{\r\n    "parent": "item/generated",\r\n    "textures": {\r\n'
         '        "layer0": "milifi:items/crypto/%s"\r\n    }\r\n}')


def main():
    if not os.path.isfile(COINS):
        sys.exit("coins.txt nicht gefunden: " + os.path.normpath(COINS))
    os.makedirs(TEXTURES, exist_ok=True)
    os.makedirs(MODELS, exist_ok=True)
    made_png = made_json = 0
    with open(COINS, encoding="utf-8-sig") as f:
        lines = f.read().splitlines()
    for raw in lines:
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 3:
            print("uebersprungen:", line)
            continue
        sym = parts[0].strip().upper()
        if not sym.isalnum() or not all(c in F35 for c in sym):
            print("uebersprungen (nur A-Z und 0-9):", sym)
            continue
        cid = sym.lower()
        color = parts[2].strip().lower()
        base = BASE.get(color, "D8D8D8")
        png = os.path.join(TEXTURES, cid + ".png")
        if not os.path.exists(png):
            render(sym, tuple(int(base[i:i + 2], 16) for i in (0, 2, 4))).save(png, optimize=True)
            made_png += 1
            print("Platzhalter:", cid + ".png")
        model = os.path.join(MODELS, cid + ".json")
        if not os.path.exists(model):
            with open(model, "w", encoding="ascii", newline="") as f:
                f.write(MODEL % cid)
            made_json += 1
            print("Modell:     ", cid + ".json")
    print("Fertig: %d Bilder und %d Modelle neu angelegt." % (made_png, made_json))


if __name__ == "__main__":
    main()
