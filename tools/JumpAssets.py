"""Texturas y modelos del salto interestelar (1.1.0-alpha.3): núcleos interestelares I, II y III, y las partículas del
salto (chispa, onda de choque y estela).

Pixel art de 16x16 dibujado aquí mismo (nada copiado de otros mods).
Uso: python tools/JumpAssets.py <src/main/resources>
"""
import json
import math
import os
import sys

from PIL import Image

BRASS = (201, 161, 74)
BRASS_LIGHT = (232, 199, 120)
BRASS_DARK = (128, 96, 40)


def core(tier, color, light):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    c = 7.5
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - c, y - c)
            a = math.atan2(y - c, x - c)
            if 5.3 <= d < 7.4:
                tooth = math.cos(a * 8) > 0.2
                if d < 6.4 or tooth:
                    shade = BRASS_LIGHT if (x + y) < 13 else BRASS if d < 6.4 else BRASS_DARK
                    px[x, y] = shade + (255,)
            elif d < 5.3:
                glow = max(0.0, 1.0 - d / 5.3)
                px[x, y] = tuple(int(color[i] * (0.45 + 0.55 * glow) + light[i] * glow * 0.4) for i in range(3)) + (255,)
    # Marcas del nivel: 1, 2 o 3 puntos claros abajo.
    for i in range(tier):
        x = 8 - tier + i * 2
        px[x, 12] = (255, 255, 255, 255)
    px[6, 6] = (255, 255, 255, 255)
    return img


def spark(frame):
    """Chispa de salto: una cruz de luz que se va cerrando (4 fotogramas)."""
    img = Image.new('RGBA', (8, 8), (0, 0, 0, 0))
    px = img.load()
    arm = 3 - frame
    for i in range(-arm, arm + 1):
        a = int(255 * (1.0 - abs(i) / (arm + 1.0)))
        px[4 + i, 4] = (255, 255, 255, max(a, 60))
        px[4, 4 + i] = (255, 255, 255, max(a, 60))
    px[3, 3] = px[5, 5] = px[3, 5] = px[5, 3] = (255, 255, 255, 90 if frame < 2 else 0)
    px[4, 4] = (255, 255, 255, 255)
    return img


def ring_particle():
    """Onda de choque: un aro fino con brillo por dentro."""
    img = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    px = img.load()
    for y in range(32):
        for x in range(32):
            d = math.hypot(x - 15.5, y - 15.5)
            a = 0.0
            if 12.5 <= d <= 15.5:
                a = 1.0 - abs(d - 14.0) / 1.6
            elif d < 12.5:
                a = 0.18 * (d / 12.5) ** 3
            if a > 0:
                px[x, y] = (255, 255, 255, int(255 * max(0.0, min(1.0, a))))
    return img


def streak():
    """Estela: un punto de luz blando (el juego lo estira en la dirección del movimiento)."""
    img = Image.new('RGBA', (8, 8), (0, 0, 0, 0))
    px = img.load()
    for y in range(8):
        for x in range(8):
            d = math.hypot(x - 3.5, y - 3.5) / 4.0
            a = max(0.0, 1.0 - d) ** 1.5
            px[x, y] = (255, 255, 255, int(255 * a))
    return img


def particles(res):
    tex = os.path.join(res, 'assets', 'create_universal', 'textures', 'particle')
    defs = os.path.join(res, 'assets', 'create_universal', 'particles')
    os.makedirs(tex, exist_ok=True)
    os.makedirs(defs, exist_ok=True)
    for f in range(4):
        spark(f).save(os.path.join(tex, 'warp_spark_%d.png' % f))
    ring_particle().save(os.path.join(tex, 'jump_ring.png'))
    streak().save(os.path.join(tex, 'star_streak.png'))
    for name, textures in (('warp_spark', ['create_universal:warp_spark_%d' % f for f in range(4)]),
                           ('jump_ring', ['create_universal:jump_ring']),
                           ('star_streak', ['create_universal:star_streak'])):
        with open(os.path.join(defs, name + '.json'), 'w', encoding='utf-8', newline='\n') as f:
            json.dump({"textures": textures}, f, indent=2)
            f.write('\n')


def model(name):
    return {"parent": "minecraft:item/generated", "textures": {"layer0": "create_universal:item/" + name}}


def main():
    res = sys.argv[1]
    tex = os.path.join(res, 'assets', 'create_universal', 'textures', 'item')
    models = os.path.join(res, 'assets', 'create_universal', 'models', 'item')
    os.makedirs(tex, exist_ok=True)
    os.makedirs(models, exist_ok=True)
    items = {
        'interstellar_core_1': core(1, (40, 190, 230), (200, 250, 255)),
        'interstellar_core_2': core(2, (150, 70, 220), (240, 200, 255)),
        'interstellar_core_3': core(3, (240, 180, 50), (255, 250, 220)),
    }
    for name, img in items.items():
        img.save(os.path.join(tex, name + '.png'))
        with open(os.path.join(models, name + '.json'), 'w', encoding='utf-8', newline='\n') as f:
            json.dump(model(name), f, indent=2)
            f.write('\n')
    particles(res)
    print('ok')


if __name__ == '__main__':
    main()
