"""Bloques teñidos del suelo de los planetas generados (1.1.0-alpha.4).

Hace las texturas grises (a partir de las de la Luna: se quitan los colores y se sube el brillo medio, para que el tinte de
cada planeta salga con su color), los modelos con tinte, los estados, el botín, las herramientas y los nombres.
Uso: python tools/PlanetBlocks.py (desde la carpeta del proyecto).
"""
import json
import os

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "create_universal")
DATA = os.path.join(ROOT, "data")

BLOCKS = {
    # nombre: (textura de la Luna de partida, brillo medio, es suelo suelto)
    "planet_soil": ("lunar_regolith", 0.80, True),
    "planet_soil_dark": ("lunar_mare_regolith", 0.66, True),
    "planet_rock": ("lunar_rock", 0.74, False),
    "planet_rock_dark": ("lunar_basalt", 0.56, False),
}
NAMES = {
    "planet_soil": ("Suelo de planeta", "Planet soil"),
    "planet_soil_dark": ("Suelo oscuro de planeta", "Dark planet soil"),
    "planet_rock": ("Roca de planeta", "Planet rock"),
    "planet_rock_dark": ("Roca oscura de planeta", "Dark planet rock"),
}


def gray_texture(src, dst, mean):
    img = Image.open(src).convert("RGBA")
    px = img.load()
    w, h = img.size
    lum = []
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            lum.append(0.299 * r + 0.587 * g + 0.114 * b)
    avg = sum(lum) / len(lum)
    k = mean * 255.0 / max(1.0, avg)
    for y in range(h):
        for x in range(w):
            v = max(0, min(255, round(lum[y * w + x] * k)))
            px[x, y] = (v, v, v, 255)
    img.save(dst)


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def add_tag(path, names):
    with open(path, encoding="utf-8") as f:
        tag = json.load(f)
    for n in names:
        if n not in tag["values"]:
            tag["values"].append(n)
    write(path, tag)


def add_lang(path, entries):
    with open(path, encoding="utf-8") as f:
        lang = json.load(f)
    lang.update(entries)
    write(path, lang)


def main():
    tex = os.path.join(ASSETS, "textures", "block")
    for name, (src, mean, soil) in BLOCKS.items():
        gray_texture(os.path.join(tex, src + ".png"), os.path.join(tex, name + ".png"), mean)
        write(os.path.join(ASSETS, "models", "block", name + ".json"), {
            "parent": "minecraft:block/block",
            "textures": {"all": "create_universal:block/" + name, "particle": "create_universal:block/" + name},
            "elements": [{
                "from": [0, 0, 0], "to": [16, 16, 16],
                "faces": {d: {"uv": [0, 0, 16, 16], "texture": "#all", "tintindex": 0, "cullface": d}
                          for d in ("down", "up", "north", "south", "west", "east")},
            }],
        })
        write(os.path.join(ASSETS, "models", "item", name + ".json"), {"parent": "create_universal:block/" + name})
        model = "create_universal:block/" + name
        write(os.path.join(ASSETS, "blockstates", name + ".json"), {
            "variants": {"": [{"model": model}, {"model": model, "y": 90}, {"model": model, "y": 180}, {"model": model, "y": 270}]}
        })
        write(os.path.join(DATA, "create_universal", "loot_table", "blocks", name + ".json"), {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "create_universal:" + name}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        })
    tags = os.path.join(DATA, "minecraft", "tags", "block", "mineable")
    add_tag(os.path.join(tags, "shovel.json"), ["create_universal:" + n for n, v in BLOCKS.items() if v[2]])
    add_tag(os.path.join(tags, "pickaxe.json"), ["create_universal:" + n for n, v in BLOCKS.items() if not v[2]])
    lang = os.path.join(ASSETS, "lang")
    add_lang(os.path.join(lang, "es_es.json"), {"block.create_universal." + n: v[0] for n, v in NAMES.items()})
    add_lang(os.path.join(lang, "en_us.json"), {"block.create_universal." + n: v[1] for n, v in NAMES.items()})
    print("hecho")


if __name__ == "__main__":
    main()
