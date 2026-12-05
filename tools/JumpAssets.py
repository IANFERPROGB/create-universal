"""Texturas y modelos del salto interestelar (1.1.0-alpha.3): célula de salto y núcleos interestelares I, II y III.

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
GLASS = (170, 205, 225)
GLASS_DARK = (95, 125, 150)


def jump_cell():
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    # Tapas de latón arriba y abajo.
    for x in range(5, 11):
        px[x, 1] = BRASS_LIGHT
        px[x, 2] = BRASS
        px[x, 13] = BRASS
        px[x, 14] = BRASS_DARK
    # Cuerpo de vidrio con el núcleo brillante.
    for y in range(3, 13):
        for x in range(4, 12):
            edge = x in (4, 11)
            if edge:
                px[x, y] = GLASS_DARK
                continue
            d = abs(x - 7.5) / 3.5
            glow = 1.0 - d
            pulse = 0.85 + 0.15 * math.sin(y * 1.3)
            r = int(40 + 60 * glow * pulse)
            g = int(170 + 80 * glow * pulse)
            b = int(200 + 55 * glow)
            px[x, y] = (min(255, r), min(255, g), min(255, b), 255)
    for y in range(4, 12, 3):
        px[5, y] = (235, 250, 255, 255)
    return img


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


def model(name):
    return {"parent": "minecraft:item/generated", "textures": {"layer0": "create_universal:item/" + name}}


def main():
    res = sys.argv[1]
    tex = os.path.join(res, 'assets', 'create_universal', 'textures', 'item')
    models = os.path.join(res, 'assets', 'create_universal', 'models', 'item')
    os.makedirs(tex, exist_ok=True)
    os.makedirs(models, exist_ok=True)
    items = {
        'jump_cell': jump_cell(),
        'interstellar_core_1': core(1, (40, 190, 230), (200, 250, 255)),
        'interstellar_core_2': core(2, (150, 70, 220), (240, 200, 255)),
        'interstellar_core_3': core(3, (240, 180, 50), (255, 250, 220)),
    }
    for name, img in items.items():
        img.save(os.path.join(tex, name + '.png'))
        with open(os.path.join(models, name + '.json'), 'w', encoding='utf-8', newline='\n') as f:
            json.dump(model(name), f, indent=2)
            f.write('\n')
    print('ok')


if __name__ == '__main__':
    main()
