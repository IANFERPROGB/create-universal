"""Bloques de nave con ventanas y piezas que se mueven dentro (1.1.0-alpha.3.3).

- Laterales con ventana: se parte de los laterales que ya tiene el mod (marco de latón) y se vacía el panel, dejando un
  travesaño en cruz y escuadras en las esquinas; así se ve lo que gira dentro.
- Texturas de las piezas: latón, acero oscuro, orbe (blanco, se tiñe al dibujarlo) y halo (con transparencia).
- Modelos de las piezas (anillos, orbe, halo, turbina, aguja), que el juego dibuja girando con el bloque.
Uso: python tools/BlockParts.py <src/main/resources>
"""
import json
import math
import os
import random
import sys

from PIL import Image

STEEL = (52, 56, 66, 255)
STEEL_DARK = (30, 32, 40, 255)


def window(src, dst, porthole=False):
    img = Image.open(src).convert('RGBA')
    px = img.load()
    for y in range(2, 14):
        for x in range(2, 14):
            px[x, y] = (0, 0, 0, 0)
    if porthole:
        # Ojo de buey: un aro de latón con el centro vacío.
        for y in range(2, 14):
            for x in range(2, 14):
                d = math.hypot(x - 7.5, y - 7.5)
                if 4.6 <= d < 5.9:
                    px[x, y] = (201, 161, 74, 255) if (x + y) % 5 else (232, 199, 120, 255)
    else:
        # Solo escuadras en las esquinas: el centro, libre para ver lo que gira dentro.
        for a, b in ((2, 2), (13, 2), (2, 13), (13, 13)):
            px[a, b] = STEEL
            px[a + (1 if a == 2 else -1), b] = STEEL_DARK
            px[a, b + (1 if b == 2 else -1)] = STEEL_DARK
    img.save(dst)


def brass():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            base = (201, 161, 74) if y % 4 else (232, 199, 120)
            if y % 4 == 3:
                base = (138, 106, 44)
            n = ((x * 7 + y * 13) % 5) - 2
            px[x, y] = (base[0] + n * 3, base[1] + n * 3, base[2] + n * 2, 255)
    return img


def steel():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    rnd = random.Random(5)
    for y in range(16):
        for x in range(16):
            n = rnd.randint(-5, 5)
            c = 62 if (x + y) % 6 else 78
            px[x, y] = (c + n, c + 4 + n, c + 12 + n, 255)
    return img


def orb():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 6.0, y - 6.0) / 11.0
            v = int(255 * max(0.55, 1.0 - d * 0.6))
            px[x, y] = (v, v, v, 255)
    for x, y in ((4, 4), (5, 4), (4, 5)):
        px[x, y] = (255, 255, 255, 255)
    return img


def glow():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) / 8.0
            a = int(150 * max(0.0, 1.0 - d) ** 1.5)
            px[x, y] = (255, 255, 255, a)
    return img


def box(frm, to, tex, rot=None):
    e = {"from": frm, "to": to, "faces": {f: {"texture": tex} for f in ("north", "south", "east", "west", "up", "down")}}
    if rot:
        e["rotation"] = rot
    return e


def ring(r, tex="#0"):
    lo, hi = 8 - r, 8 + r
    w = 1.5
    bars = [
        box([lo, 7.25, lo], [hi, 8.75, lo + w], tex), box([lo, 7.25, hi - w], [hi, 8.75, hi], tex),
        box([lo, 7.25, lo + w], [lo + w, 8.75, hi - w], tex), box([hi - w, 7.25, lo + w], [hi, 8.75, hi - w], tex),
    ]
    rot = {"origin": [8, 8, 8], "axis": "y", "angle": 45}
    k = r * 0.82
    lo2, hi2 = 8 - k, 8 + k
    bars += [
        box([lo2, 7.6, lo2], [hi2, 8.4, lo2 + 0.8], tex, rot), box([lo2, 7.6, hi2 - 0.8], [hi2, 8.4, hi2], tex, rot),
        box([lo2, 7.6, lo2 + 0.8], [lo2 + 0.8, 8.4, hi2 - 0.8], tex, rot), box([hi2 - 0.8, 7.6, lo2 + 0.8], [hi2, 8.4, hi2 - 0.8], tex, rot),
    ]
    return bars


def model(textures, elements, render_type=None):
    m = {"textures": textures, "elements": elements}
    if render_type:
        m["render_type"] = render_type
    return m


def main():
    res = sys.argv[1]
    tex = os.path.join(res, 'assets', 'create_universal', 'textures', 'block')
    parts_tex = os.path.join(tex, 'parts')
    models = os.path.join(res, 'assets', 'create_universal', 'models', 'block')
    parts_models = os.path.join(models, 'parts')
    os.makedirs(parts_tex, exist_ok=True)
    os.makedirs(parts_models, exist_ok=True)

    # Laterales con ventana (desde los laterales actuales).
    for name in ('cruise_drive', 'orbital_stabilizer', 'ship_assistant', 'gravity_stabilizer'):
        src = os.path.join(tex, name + '_side.png')
        window(src, os.path.join(tex, name + '_window.png'))
    window(os.path.join(tex, 'gravity_stabilizer_front.png'), os.path.join(tex, 'gravity_stabilizer_porthole.png'), porthole=True)

    brass().save(os.path.join(parts_tex, 'brass.png'))
    steel().save(os.path.join(parts_tex, 'steel.png'))
    orb().save(os.path.join(parts_tex, 'orb.png'))
    glow().save(os.path.join(parts_tex, 'glow.png'))

    B = {"0": "create_universal:block/parts/brass", "particle": "create_universal:block/parts/brass"}
    S = {"0": "create_universal:block/parts/steel", "1": "create_universal:block/parts/brass",
         "particle": "create_universal:block/parts/steel"}
    O = {"0": "create_universal:block/parts/orb", "particle": "create_universal:block/parts/orb"}
    G = {"0": "create_universal:block/parts/glow", "particle": "create_universal:block/parts/glow"}

    def orb_elements(lo, hi, mid_lo, mid_hi, t="#0"):
        return [box([lo, mid_lo, mid_lo], [hi, mid_hi, mid_hi], t), box([mid_lo, lo, mid_lo], [mid_hi, hi, mid_hi], t),
                box([mid_lo, mid_lo, lo], [mid_hi, mid_hi, hi], t)]

    parts = {
        'ring_large': model(B, ring(6.5)),
        'ring_medium': model(B, ring(5.0)),
        'ring_small': model(B, ring(3.5)),
        'orb': model(O, orb_elements(5.5, 10.5, 6.5, 9.5)),
        'orb_small': model(O, orb_elements(6.5, 9.5, 7.0, 9.0)),
        'orb_glow': model(G, orb_elements(4.5, 11.5, 5.5, 10.5), "minecraft:translucent"),
        'rotor': model(S, [
            box([7, 6.5, 7], [9, 9.5, 9], "#1"),
            box([9, 7.5, 6.5], [14.5, 8.5, 9.5], "#0", {"origin": [8, 8, 8], "axis": "x", "angle": 22.5}),
            box([1.5, 7.5, 6.5], [7, 8.5, 9.5], "#0", {"origin": [8, 8, 8], "axis": "x", "angle": -22.5}),
            box([6.5, 7.5, 9], [9.5, 8.5, 14.5], "#0", {"origin": [8, 8, 8], "axis": "z", "angle": 22.5}),
            box([6.5, 7.5, 1.5], [9.5, 8.5, 7], "#0", {"origin": [8, 8, 8], "axis": "z", "angle": -22.5}),
        ]),
        'needle': model(B, [box([7.6, 7.6, 3], [8.4, 8.4, 13], "#0"), box([7.2, 7.2, 12], [8.8, 8.8, 13.5], "#0")]),
    }
    for name, m in parts.items():
        with open(os.path.join(parts_models, name + '.json'), 'w', encoding='utf-8', newline='\n') as f:
            json.dump(m, f, indent=2)
            f.write('\n')

    # Los bloques usan los laterales con ventana y se dibujan con recorte (los huecos, transparentes).
    for name in ('cruise_drive', 'orbital_stabilizer', 'ship_assistant'):
        p = os.path.join(models, name + '.json')
        with open(p, encoding='utf-8') as f:
            m = json.load(f)
        m['textures']['casing'] = 'create_universal:block/' + name + '_window'
        m['textures']['particle'] = 'create_universal:block/' + name + '_side'
        m['render_type'] = 'minecraft:cutout'
        with open(p, 'w', encoding='utf-8', newline='\n') as f:
            json.dump(m, f, indent=2)
            f.write('\n')
    p = os.path.join(models, 'gravity_stabilizer.json')
    with open(p, encoding='utf-8') as f:
        m = json.load(f)
    m['textures']['side'] = 'create_universal:block/gravity_stabilizer_window'
    m['textures']['front'] = 'create_universal:block/gravity_stabilizer_porthole'
    m['render_type'] = 'minecraft:cutout'
    with open(p, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(m, f, indent=2)
        f.write('\n')
    print('ok')


if __name__ == '__main__':
    main()
