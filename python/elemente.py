"""Bilder, Modelle, Blockzustaende und Sprachzeilen fuer die chemischen Elemente von milifi.

Die Daten kommen aus src/main/java/net/milchmann77/milifi/element/Element.java - dort steht das
Periodensystem; dieses Skript liest es nur. Aufruf aus dem Ordner python:

    python elemente.py            schreibt nach ../src/main/resources
    python elemente.py <ordner>   schreibt nach <ordner> (darin assets/milifi/...)

Die Bilder sind graue Vorlagen: das Spiel faerbt sie mit der Farbe des Elements ein (Ebene 0).
Das Gestein der Erze bleibt, wie es ist. Ob etwas radioaktiv ist, steht nur im Tooltip. Braucht Pillow.
"""
import json
import math
import os
import random
import re
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.join(HERE, '..', 'src', 'main', 'java', 'net', 'milchmann77', 'milifi', 'element', 'Element.java')
ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', 'src', 'main', 'resources')
JAVA = sys.argv[2] if len(sys.argv) > 2 else JAVA
ASSETS = os.path.join(ROOT, 'assets', 'milifi')

MARK_BEGIN = '# Chemische Elemente (python/elemente.py)'
MARK_END = '# Ende chemische Elemente'


# --------------------------------------------------------------------------
# Daten aus Element.java
# --------------------------------------------------------------------------

def unescape(s):
    return re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), s)


def elements():
    pattern = re.compile(r'^\s+([A-Z]+)\s*\(\s*(\d+),\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)",\s*(\w+),\s*(\w+),'
                         r'\s*([0-9.E+-]+),\s*(\w+),\s*(\w+),\s*0x([0-9A-Fa-f]{6})\)')
    out = []
    with open(JAVA, encoding='utf-8') as f:
        for line in f:
            m = pattern.match(line)
            if m:
                out.append({'enum': m.group(1), 'z': int(m.group(2)), 'symbol': m.group(3), 'name': m.group(4),
                            'german': unescape(m.group(5)), 'phase': m.group(6), 'kind': m.group(7),
                            'ppm': float(m.group(8)), 'origin': m.group(9), 'radiation': m.group(10),
                            'color': int(m.group(11), 16)})
    if len(out) != 118:
        raise SystemExit('Element.java: %d statt 118 Elemente gelesen' % len(out))
    for e in out:
        addable = e['origin'] != 'VANILLA'
        solid = e['phase'] == 'SOLID'
        e['key'] = e['name'].lower()
        e['ingot'] = addable and solid and e['kind'] == 'METAL'
        e['dust'] = addable and solid
        e['block'] = addable and solid
        e['ore'] = addable and solid and e['origin'] == 'ORE'
        e['fluid'] = addable and not solid
    return out


# --------------------------------------------------------------------------
# Bilder
# --------------------------------------------------------------------------

def gray(v, a=255):
    v = max(0, min(255, int(round(v))))
    return (v, v, v, a)


def save(img, *path):
    p = os.path.join(ASSETS, 'textures', *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def inside(poly, x, y):
    """Punkt im Vieleck (Pixelmitte)."""
    px, py = x + 0.5, y + 0.5
    n = len(poly)
    hit = False
    for i in range(n):
        x1, y1 = poly[i]
        x2, y2 = poly[(i + 1) % n]
        if (y1 > py) != (y2 > py) and px < (x2 - x1) * (py - y1) / (y2 - y1) + x1:
            hit = not hit
    return hit


def ingot():
    """Ein Barren schraeg von vorn: helle Oberseite, mittlere Front, dunkle Stirnseite."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    top = [(4, 4), (14, 4), (11, 8), (1, 8)]
    front = [(1, 8), (11, 8), (11, 12), (1, 12)]
    side = [(11, 8), (14, 4), (14, 8), (11, 12)]
    shape = set()
    for y in range(16):
        for x in range(16):
            if inside(top, x, y):
                v = 238 if y > 4 else 252
                v -= (x - 7) * 1.5
                img.putpixel((x, y), gray(v))
                shape.add((x, y))
            elif inside(front, x, y):
                v = 196 - (y - 8) * 10
                img.putpixel((x, y), gray(v))
                shape.add((x, y))
            elif inside(side, x, y):
                img.putpixel((x, y), gray(150 - (y - 5) * 4))
                shape.add((x, y))
    # Glanzstreifen auf der Oberseite, Kante zwischen Oberseite und Front
    for x in range(4, 10):
        if (x, 5) in shape:
            img.putpixel((x, 5), gray(255))
    for x in range(1, 11):
        if (x, 8) in shape:
            img.putpixel((x, 8), gray(214))
    outline(img, shape, 72)
    return img


def outline(img, shape, value):
    for (x, y) in list(shape):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if 0 <= nx < 16 and 0 <= ny < 16 and (nx, ny) not in shape:
                img.putpixel((nx, ny), gray(value))


def dust():
    """Ein Haeufchen Pulver: unten breit, oben spitz, kornig."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    rnd = random.Random(21)
    shape = set()
    rows = {7: (7, 8), 8: (6, 9), 9: (5, 10), 10: (4, 11), 11: (3, 12), 12: (2, 13), 13: (2, 13), 14: (3, 12)}
    for y, (a, b) in rows.items():
        for x in range(a, b + 1):
            shape.add((x, y))
    for (x, y) in shape:
        v = 150 + (14 - y) * 8 + rnd.randint(-18, 26) - abs(x - 7.5) * 3
        img.putpixel((x, y), gray(v))
    # verstreute Koerner daneben
    for (x, y) in ((1, 14), (14, 13), (5, 6), (11, 7)):
        img.putpixel((x, y), gray(180))
        shape.add((x, y))
    outline(img, {p for p in shape if p not in ((1, 14), (14, 13), (5, 6), (11, 7))}, 70)
    return img


def metal_block():
    """Speicherblock aus Metall: Rahmen, Fase, gebuerstete Flaeche, vier Nieten."""
    img = Image.new('RGBA', (16, 16))
    rnd = random.Random(7)
    for y in range(16):
        for x in range(16):
            v = 205 + rnd.randint(-6, 6) + (1 if (x + y) % 3 == 0 else 0) * 4
            img.putpixel((x, y), gray(v))
    for i in range(16):
        img.putpixel((i, 0), gray(240))
        img.putpixel((0, i), gray(240))
        img.putpixel((i, 15), gray(120))
        img.putpixel((15, i), gray(120))
    for i in range(1, 15):
        img.putpixel((i, 1), gray(226))
        img.putpixel((1, i), gray(226))
        img.putpixel((i, 14), gray(158))
        img.putpixel((14, i), gray(158))
    for (x, y) in ((3, 3), (12, 3), (3, 12), (12, 12)):
        img.putpixel((x, y), gray(250))
        img.putpixel((x + 1, y + 1) if x < 12 else (x - 1, y + 1), gray(140))
    return img


def powder_block():
    """Speicherblock aus Pulver (Phosphor, Iod ...): gepresst, kornig, weicher Rand."""
    img = Image.new('RGBA', (16, 16))
    rnd = random.Random(34)
    for y in range(16):
        for x in range(16):
            v = 196 + rnd.randint(-34, 30)
            if x in (0, 15) or y in (0, 15):
                v -= 34
            img.putpixel((x, y), gray(v))
    return img


def ore_overlay():
    """Erzkoerner auf durchsichtigem Grund - das Gestein darunter kommt aus dem Modell."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    grains = [[(2, 2), (3, 2), (2, 3)], [(9, 1), (10, 1), (10, 2), (11, 2)], [(5, 6), (6, 6), (6, 7), (5, 7), (7, 7)],
              [(12, 6), (13, 6), (13, 7)], [(1, 10), (2, 10), (2, 11)], [(8, 10), (9, 10), (9, 11), (10, 11)],
              [(4, 13), (5, 13), (5, 14)], [(12, 12), (13, 12), (12, 13), (13, 13), (14, 13)]]
    for grain in grains:
        for i, (x, y) in enumerate(grain):
            img.putpixel((x, y), gray(255 if i == 0 else 214))
        cells = set(grain)
        for (x, y) in grain:
            for dx, dy in ((1, 0), (0, 1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and (nx, ny) not in cells and img.getpixel((nx, ny))[3] == 0:
                    img.putpixel((nx, ny), gray(110))
    return img


def fluid(frames, liquid, flowing):
    """Graue, bewegte Flaeche - Tanks und Eimer faerben sie mit der Farbe des Elements."""
    img = Image.new('RGBA', (16, 16 * frames))
    for f in range(frames):
        t = f / frames * 2 * math.pi
        for y in range(16):
            for x in range(16):
                if liquid:
                    v = 200 + 22 * math.sin((x + y * 0.5) / 2.5 + t) + 14 * math.sin((x * 0.7 - y) / 3.0 - t)
                else:
                    v = 222 + 16 * math.sin(x / 2.8 + t) * math.cos(y / 3.4 - t) + 10 * math.sin((x + y) / 4.0 + 2 * t)
                if flowing:
                    v += 10 * math.sin((y + f * 2) / 2.0)
                img.putpixel((x, y + 16 * f), gray(v))
    return img


def write_textures():
    save(ingot(), 'items', 'element_ingot.png')
    save(dust(), 'items', 'element_dust.png')
    save(metal_block(), 'blocks', 'element_block.png')
    save(powder_block(), 'blocks', 'element_powder.png')
    save(ore_overlay(), 'blocks', 'element_ore.png')
    for name, liquid, flowing in (('gas_still', False, False), ('gas_flow', False, True),
                                  ('liquid_still', True, False), ('liquid_flow', True, True)):
        save(fluid(8, liquid, flowing), 'blocks', 'element_' + name + '.png')
        meta = os.path.join(ASSETS, 'textures', 'blocks', 'element_' + name + '.png.mcmeta')
        with open(meta, 'w', newline='\r\n') as f:
            f.write(json.dumps({'animation': {'frametime': 3 if flowing else 4}}, indent=2) + '\n')


# --------------------------------------------------------------------------
# Modelle und Blockzustaende
# --------------------------------------------------------------------------

FACES = ('down', 'up', 'north', 'south', 'west', 'east')


def cube(texture, tint):
    faces = {}
    for face in FACES:
        entry = {'uv': [0, 0, 16, 16], 'texture': texture, 'cullface': face}
        if tint:
            entry['tintindex'] = 0
        faces[face] = entry
    return {'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': faces}


def write_json(data, *path):
    p = os.path.join(ASSETS, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    text = json.dumps(data, indent=2)
    # Zahlenlisten wie "from": [0, 0, 0] in einer Zeile
    text = re.sub(r'\[\s+([-0-9.,\s]+?)\s+\]', lambda m: '[' + ', '.join(v.strip() for v in m.group(1).split(',')) + ']', text)
    with open(p, 'w', encoding='utf-8', newline='\r\n') as f:
        f.write(text + '\n')


def write_models():
    for form in ('ingot', 'dust'):
        write_json({'parent': 'item/generated', 'textures': {'layer0': 'milifi:items/element_' + form}},
                   'models', 'item', 'element_%s.json' % form)
    for name, texture in (('element_block', 'block'), ('element_powder', 'powder')):
        tex = 'milifi:blocks/element_' + texture
        write_json({'parent': 'block/block', 'textures': {'particle': tex, 'all': tex},
                    'elements': [cube('#all', True)]}, 'models', 'block', name + '.json')
    ore = {'particle': 'minecraft:blocks/stone', 'stone': 'minecraft:blocks/stone',
           'grains': 'milifi:blocks/element_ore'}
    write_json({'parent': 'block/block', 'textures': ore,
                'elements': [cube('#stone', False), cube('#grains', True)]}, 'models', 'block', 'element_ore.json')


def write_blockstates(data):
    by_z = {e['z']: e for e in data}
    groups = (max(e['z'] for e in data) >> 4) + 1
    ore_groups = (max(e['z'] for e in data if e['ore']) >> 4) + 1
    for group in range(groups):
        variants = {}
        for meta in range(16):
            e = by_z.get((group << 4) | meta)
            model = 'milifi:element_block'
            if e is not None and e['block'] and e['kind'] != 'METAL':
                model = 'milifi:element_powder'
            variants['element=%d' % meta] = {'model': model}
        write_json({'variants': variants}, 'blockstates', 'element_block_%d.json' % group)
    for group in range(ore_groups):
        variants = {'element=%d' % meta: {'model': 'milifi:element_ore'} for meta in range(16)}
        write_json({'variants': variants}, 'blockstates', 'element_ore_%d.json' % group)


# --------------------------------------------------------------------------
# Sprachdateien
# --------------------------------------------------------------------------

FORMS = {
    'de': {'ore': '%serz', 'ingot': '%sbarren', 'dust': '%sstaub', 'block': '%sblock'},
    'en': {'ore': '%s Ore', 'ingot': '%s Ingot', 'dust': '%s Dust', 'block': 'Block of %s'},
}
TAB = {'de': 'Elemente', 'en': 'Elements'}


def lang_block(data, language):
    lines = [MARK_BEGIN, 'itemGroup.milifi_elements=' + TAB[language]]
    for form in ('ore', 'ingot', 'dust', 'block'):
        lines.append('milifi.element.form.%s=%s' % (form, FORMS[language][form]))
    for e in data:
        name = e['german'] if language == 'de' else e['name']
        lines.append('milifi.element.%s=%s' % (e['key'], name))
    for e in data:
        if e['fluid']:
            name = e['german'] if language == 'de' else e['name']
            lines.append('fluid.milifi.%s=%s' % (e['key'], name))
    lines.append(MARK_END)
    return lines


def write_lang(data):
    for file, language in (('de_de.lang', 'de'), ('de_at.lang', 'de'), ('en_us.lang', 'en')):
        p = os.path.join(ASSETS, 'lang', file)
        with open(p, 'rb') as f:
            raw = f.read().decode('utf-8')
        newline = '\r\n' if '\r\n' in raw else '\n'
        lines = raw.split(newline)
        if lines and lines[-1] == '':
            lines.pop()
        if MARK_BEGIN in lines:
            start = lines.index(MARK_BEGIN)
            end = lines.index(MARK_END, start)
            del lines[start:end + 1]
            if start > 0 and lines[start - 1] == '' and (start >= len(lines) or lines[start] == ''):
                del lines[start - 1]
        while lines and lines[-1] == '':
            lines.pop()
        lines.append('')
        lines.extend(lang_block(data, language))
        with open(p, 'wb') as f:
            f.write((newline.join(lines) + newline).encode('utf-8'))


if __name__ == '__main__':
    data = elements()
    write_textures()
    write_models()
    write_blockstates(data)
    write_lang(data)
    print('%d Elemente: Bilder, Modelle, Blockzustaende und Sprachzeilen geschrieben nach %s' % (len(data), ASSETS))
