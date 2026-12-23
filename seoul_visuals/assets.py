"""Generate the original 16 px materials and the matching 1.21.1 resources."""

import json
import shutil
import struct
import zlib

MOD = "seoulvisuals"
FACES = ("north", "east", "south", "west", "up", "down")

# Block IDs, display names, and vanilla ingredients. Each detail drops itself.
CATALOG = {
    "ceramic_trim": ("Керамическая накладка", "Ceramic trim", ("terracotta", "smooth_stone"), 4),
    "ribbed_trim": ("Рифлёная накладка", "Ribbed metal trim", ("iron_ingot", "gray_dye"), 4),
    "canopy": ("Полотняный козырёк", "Canvas canopy", ("green_wool", "stick"), 2),
    "blade_sign": ("Бирюзовая вывеска", "Turquoise blade sign", ("cyan_dye", "iron_ingot", "white_wool"), 2),
    "cafe_menu": ("Меню кафе", "Café menu", ("paper", "dark_oak_planks"), 2),
    "entry_light": ("Дежурный светильник", "Entrance light", ("glowstone_dust", "iron_ingot", "glass"), 2),
    "window_blind": ("Жалюзи с подсветкой", "Window blind", ("yellow_wool", "spruce_planks", "glowstone_dust"), 2),
    "tactile_tile": ("Тактильная плитка", "Tactile paving", ("yellow_terracotta", "smooth_stone"), 4),
    "wall_planter": ("Пристенное кашпо", "Wall planter", ("flower_pot", "oak_leaves"), 1),
    "intercom": ("Домофон", "Intercom", ("stone_button", "copper_ingot"), 2),
}

# Colors are ordered from seam/shadow to highlight. Coordinates use an upper-left origin.
ART = {
    "ceramic": ("899599 a2abad b2b9b8 bbc4c1 c6cdc8 d5d8ce", 3, (
        (0, 0, 15, 1, 5), (0, 1, 1, 15, 4), (15, 0, 16, 16, 0), (0, 15, 16, 16, 0),
        (2, 2, 8, 3, 4), (4, 4, 11, 6, 4), (9, 10, 15, 13, 2),
        (2, 13, 6, 15, 2), (10, 14, 15, 15, 1),
    )),
    "ribbed": ("232c31 38454b 45545b 55666d 63747a 77878a", 2, tuple(
        (x + dx, 0, x + dx + 1, 16, color)
        for x in range(0, 16, 4) for dx, color in [(0, 4), (2, 1), (3, 0)]
    ) + ((3, 0, 7, 1, 5), (7, 15, 12, 16, 0), (9, 5, 10, 9, 3))),
    "canvas": ("2c4b42 3e6654 577c61 799675 aab899 d7cbab e7daba", 2, (
        (0, 0, 3, 16, 1), (3, 0, 7, 16, 5), (3, 0, 4, 16, 6),
        (7, 0, 8, 16, 3), (10, 0, 14, 16, 5), (10, 0, 11, 16, 6),
        (14, 0, 16, 16, 1), (0, 14, 16, 15, 4), (0, 15, 16, 16, 0),
    )),
    "enamel": ("243744 345563 317278 458f89 6cb6aa 9dd0b9 e3e2be f0ccac", 2, (
        (0, 0, 16, 2, 4), (0, 14, 16, 16, 1), (14, 0, 16, 16, 1),
        (2, 4, 13, 12, 3), (3, 6, 12, 7, 6), (3, 7, 5, 10, 6),
        (10, 7, 12, 10, 6), (5, 9, 10, 10, 6), (3, 12, 12, 13, 7),
    )),
    "wood": ("473b36 61483b 765943 927155 ad8a62 bf9d73", 2, (
        (0, 0, 16, 2, 4), (0, 14, 16, 16, 0), (0, 2, 16, 5, 3), (2, 5, 9, 6, 3),
        (5, 8, 13, 9, 1), (0, 10, 16, 11, 1), (3, 11, 12, 12, 3), (4, 2, 8, 3, 5),
    )),
    "menu": ("433831 795a3f b29164 dec79d e8d5ae 648976 89705a", 0, (
        (3, 2, 13, 14, 3), (4, 3, 13, 8, 4), (4, 4, 8, 7, 5), (8, 4, 10, 6, 5),
        (5, 7, 8, 8, 1), (4, 9, 11, 10, 6), (4, 11, 10, 12, 6), (4, 13, 9, 14, 2),
    )),
    "light_off": ("38434a 616d70 978f7d a8a68f b5b29f", 0, (
        (0, 5, 16, 11, 1), (1, 6, 15, 10, 2), (1, 6, 15, 7, 4), (2, 7, 14, 9, 3),
    )),
    "light_on": ("3d484b 75766a ba7e48 e9b772 f7d599 ffe9b6", 0, (
        (0, 5, 16, 11, 1), (1, 6, 15, 10, 2), (1, 6, 15, 7, 4), (2, 7, 14, 9, 5),
        (1, 9, 15, 10, 3),
    )),
    "blind_off": ("353d3c 535a52 666b60 788073 969483", 1, (
        (0, 0, 16, 2, 0), (0, 2, 16, 3, 4), (0, 4, 16, 6, 2),
        (0, 8, 16, 10, 2), (0, 12, 16, 14, 2), (0, 14, 16, 16, 0),
        (1, 3, 2, 14, 3), (14, 3, 15, 14, 0),
    )),
    "blind_on": ("4e4b40 7e654e 9d845e c09b69 e7b779 f6cf91", 4, (
        (0, 0, 16, 2, 0), (0, 2, 16, 3, 3), (0, 4, 16, 6, 2),
        (0, 8, 16, 10, 2), (0, 12, 16, 14, 2), (0, 14, 16, 16, 0),
        (1, 2, 2, 14, 3), (14, 3, 15, 14, 1), (4, 6, 12, 8, 5),
        (6, 10, 12, 12, 5),
    )),
    "tactile": ("81592d aa7837 ba913e cc9e47 d9ad53 e8c671", 2, (
        (0, 0, 16, 1, 4), (0, 15, 16, 16, 1), (15, 0, 16, 16, 1),
    ) + tuple(
        (x, y, x + width, y + height, color)
        for x in (2, 6, 10, 14) for y in (1, 6, 11)
        for width, height, color in [(2, 4, 0), (1, 3, 3), (1, 1, 5)]
    )),
    "foliage": ("293f35 355545 496950 567f5b 729264 9bac74", 2, (
        (0, 0, 4, 5, 3), (2, 3, 6, 6, 4), (6, 0, 10, 4, 5),
        (8, 4, 13, 7, 3), (11, 0, 15, 3, 4), (2, 7, 5, 10, 1),
        (7, 8, 11, 11, 3), (0, 12, 6, 15, 1), (9, 12, 16, 16, 0),
        (12, 8, 16, 12, 1), (4, 13, 8, 16, 1),
    )),
    "intercom": ("283236 435254 687a76 919a88 71937d d0bea0", 2, (
        (4, 2, 12, 13, 1), (4, 2, 12, 3, 3), (4, 12, 12, 13, 0),
        (5, 4, 11, 7, 0), (6, 5, 10, 6, 4), (6, 8, 10, 9, 0),
        (6, 10, 8, 11, 0), (9, 10, 11, 11, 5),
    )),
}


def element(start, end, texture, sides=None):
    return {
        "from": start, "to": end,
        "faces": {face: {"texture": "#" + (sides or {}).get(face, texture)} for face in FACES},
    }


def meshes(lit):
    return {
        "ceramic_trim": [element((0, 0, 14), (16, 16, 16), "ceramic")],
        "ribbed_trim": [element((3, 0, 14), (13, 16, 16), "ribbed")],
        "canopy": [
            element((0, 10, 0), (16, 12, 5), "canvas"),
            element((0, 11, 5), (16, 13, 10), "canvas"),
            element((0, 12, 10), (16, 14, 14), "canvas"),
            element((0, 12, 14), (16, 15, 16), "ribbed"),
        ],
        "blade_sign": [
            element((7, 2, 4), (9, 13, 13), "ribbed", {"east": "enamel", "west": "enamel"}),
            element((7, 12, 13), (9, 14, 16), "ribbed"),
            element((7, 3, 13), (9, 5, 16), "ribbed"),
        ],
        "cafe_menu": [
            element((2, 2, 14), (14, 15, 16), "wood"), element((3, 2, 13), (13, 14, 14), "menu"),
        ],
        "entry_light": [
            element((0, 5, 12), (16, 11, 16), "ribbed", {"north": "light_" + lit, "down": "light_" + lit}),
        ],
        "window_blind": [
            element((0, 0, 13), (16, 16, 16), "wood", {"north": "blind_" + lit, "south": "blind_" + lit}),
        ],
        "tactile_tile": [element((0, 0, 0), (16, 1, 16), "tactile")],
        "wall_planter": [
            element((2, 1, 8), (14, 6, 16), "wood"),
            element((1, 6, 7), (15, 7, 16), "wood"),
            element((3, 7, 9), (8, 13, 15), "foliage"),
            element((8, 7, 8), (13, 11, 16), "foliage"),
        ],
        "intercom": [element((4, 3, 13), (12, 14, 16), "intercom")],
    }


def write_json(root, path, value):
    file = root / path
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", "utf-8")


def write_texture(path, art):
    palette, base, rectangles = art
    colors = [bytes.fromhex(color) for color in palette.split()]
    pixels = [[colors[base] for _ in range(16)] for _ in range(16)]
    for left, top, right, bottom, shade in rectangles:
        for row in pixels[top:bottom]:
            row[left:right] = [colors[shade]] * (right - left)
    rows = b"".join(b"\0" + b"".join(row) for row in pixels)

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))

    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 2, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))


def generate(src, destination):
    shutil.copytree(src, destination)
    assets = destination / "assets" / MOD
    data = destination / "data" / MOD
    for name, art in ART.items():
        write_texture(assets / "textures/block" / (name + ".png"), art)
    write_texture(assets / "textures/entity/brake.png", ("692b37 953c43 cc5050 f48171 f8b5a0", 2, (
        (0, 0, 16, 16, 1), (1, 2, 15, 13, 2), (1, 2, 15, 4, 3), (2, 4, 14, 8, 3),
        (3, 5, 11, 6, 4), (0, 13, 16, 16, 0),
    )))
    write_json(assets, "sounds.json", {
        "city": {"sounds": [{"name": f"{MOD}:city", "stream": True}]},
        "tyres": {"sounds": [{"name": f"{MOD}:tyres", "attenuation_distance": 25}]},
        "tyres_wet": {"sounds": [{"name": f"{MOD}:tyres_wet", "attenuation_distance": 25}]},
        "bus_stop": {"subtitle": f"subtitles.{MOD}.bus_stop", "sounds": [
            {"name": f"{MOD}:bus_stop", "attenuation_distance": 20}]},
        "crossing": {"subtitle": f"subtitles.{MOD}.crossing", "sounds": [
            {"name": f"{MOD}:crossing", "attenuation_distance": 12}]},
    })

    off_models = meshes("off")
    on_models = meshes("on")
    for name, (_, _, ingredients, count) in CATALOG.items():
        models = {"": off_models[name]}
        dynamic = name in ("entry_light", "window_blind")
        if dynamic:
            models["_on"] = on_models[name]
        for suffix, elements in models.items():
            used = {face["texture"][1:] for part in elements for face in part["faces"].values()}
            textures = {texture: f"{MOD}:block/{texture}" for texture in sorted(used)}
            textures["particle"] = textures[min(used)]
            write_json(assets, f"models/block/{name}{suffix}.json",
                       {"parent": "minecraft:block/block", "ambientocclusion": False,
                        "textures": textures, "elements": elements})
        variants = {}
        for facing, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for lit in ("false", "true"):
                suffix = "_on" if lit == "true" and dynamic else ""
                variants[f"facing={facing},lit={lit}"] = {"model": f"{MOD}:block/{name}{suffix}", "y": angle}
        write_json(assets, f"blockstates/{name}.json", {"variants": variants})
        write_json(assets, f"models/item/{name}.json", {"parent": f"{MOD}:block/{name}"})
        write_json(data, f"recipe/{name}.json", {"type": "minecraft:crafting_shapeless",
                   "ingredients": [{"item": f"minecraft:{item}"} for item in ingredients],
                   "result": {"id": f"{MOD}:{name}", "count": count}})
        write_json(data, f"loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [
            {"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
             "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}]}]})

    ui = {
        "ru_ru": ("Живой Сеул", "БОЛЬНИЦА", "АССОЦИАЦИЯ", "Вход", "Линия %s", "Конечная", "С", "В", "Ю", "З"),
        "en_us": ("Living Seoul", "HOSPITAL", "ASSOCIATION", "Entrance", "Line %s", "Terminus", "N", "E", "S", "W"),
    }
    for locale, (tab, hospital, association, entry, route, end, north, east, south, west) in ui.items():
        lang = {f"block.{MOD}.{key}": values[locale == "en_us"] for key, values in CATALOG.items()}
        lang.update({f"itemGroup.{MOD}.street": tab, f"sign.{MOD}.hospital": hospital,
                     f"sign.{MOD}.association": association, f"sign.{MOD}.entry": entry,
                     f"sign.{MOD}.route": route, f"sign.{MOD}.end": end})
        lang[f"sign.{MOD}.cafe"] = "КАФЕ" if locale == "ru_ru" else "CAFÉ"
        lang[f"sign.{MOD}.counter"] = "Меню у стойки" if locale == "ru_ru" else "Menu at counter"
        lang.update({f"sign.{MOD}.{key}": f"{short} %s" for key, short in
                     zip(("north", "east", "south", "west"), (north, east, south, west))})
        lang[f"subtitles.{MOD}.bus_stop"] = ("Шипение тормозов автобуса" if locale == "ru_ru" else "Bus brakes hiss")
        lang[f"subtitles.{MOD}.crossing"] = ("Сигнал у перехода" if locale == "ru_ru" else "Crossing signal")
        write_json(assets, f"lang/{locale}.json", lang)

    write_json(data, "tags/block/facades.json", {"values": ["minecraft:" + name for name in (
        "white_concrete", "light_gray_concrete", "gray_concrete", "white_terracotta", "light_gray_terracotta",
        "smooth_quartz", "quartz_block", "smooth_stone", "polished_andesite",
        "polished_diorite", "polished_granite", "bricks", "stone_bricks", "deepslate_bricks",
        "polished_deepslate", "smooth_sandstone", "calcite", "stripped_spruce_wood", "birch_planks",
    )]})
    write_json(data, "tags/block/windows.json", {"values": ["minecraft:" + name for name in (
        "glass", "glass_pane", "white_stained_glass", "white_stained_glass_pane", "gray_stained_glass",
        "gray_stained_glass_pane", "light_gray_stained_glass", "light_gray_stained_glass_pane",
        "light_blue_stained_glass", "light_blue_stained_glass_pane", "cyan_stained_glass",
        "cyan_stained_glass_pane", "brown_stained_glass_pane",
    )]})
    write_json(data, "tags/block/paving.json", {"values": ["minecraft:" + name for name in (
        "smooth_stone", "polished_andesite", "stone_bricks", "light_gray_concrete",
    )]})
    write_json(destination / "data/minecraft/tags/block/mineable", "pickaxe.json",
               {"replace": False, "values": [f"{MOD}:{name}" for name in (
                   "ceramic_trim", "ribbed_trim", "blade_sign", "entry_light", "tactile_tile", "intercom",
               )]})
    write_json(destination / "data/minecraft/tags/block/mineable", "axe.json",
               {"replace": False, "values": [f"{MOD}:{name}" for name in ("cafe_menu", "window_blind", "wall_planter")]})
