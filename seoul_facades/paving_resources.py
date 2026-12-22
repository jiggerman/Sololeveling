"""Generate the flush models for markings UrbanForma supplies as raised pieces."""
import json


NAMESPACE = "seoulfacades"
ASPHALT = "urbanforma_neo:block/ard"
GRANITE = "urbanforma_neo:block/sidewalk_granite_flame_gray"
PALE_GRANITE = "urbanforma_neo:block/platform_bj_ivory_granite_top"
GRAPHITE = "urbanforma_neo:block/sidewalk_border_paver_dark"


def write(folder, name, data):
    path = folder / f"{name}.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf8")


def top_rect(left, north, right, south, texture):
    return {
        "from": [left, 16, north], "to": [right, 16, south],
        "faces": {"up": {"uv": [left, north, right, south], "texture": texture, "cullface": "up"}},
    }


def marked_cube(background, marking, bands):
    # Bands split the top face into disjoint quads. There is no overlay or raised mesh.
    elements = [{
        "from": [0, 0, 0], "to": [16, 16, 16],
        "faces": {face: {"texture": "#background", "cullface": face}
                  for face in ("down", "north", "south", "west", "east")},
    }]
    for north, south, left, right in bands:
        if left:
            elements.append(top_rect(0, north, left, south, "#background"))
        if left < right:
            elements.append(top_rect(left, north, right, south, "#marking"))
        if right < 16:
            elements.append(top_rect(right, north, 16, south, "#background"))
    return {"parent": "minecraft:block/block", "textures": {
        "particle": background, "background": background, "marking": marking}, "elements": elements}


def single_top(top, side):
    return {"parent": "minecraft:block/cube_bottom_top", "textures": {"top": top, "side": side, "bottom": side}}


def generate(resources):
    assets = resources / "assets" / NAMESPACE
    arrow = marked_cube(ASPHALT, "minecraft:block/white_concrete",
        [(0, 2, 0, 0), (2, 3, 7, 9), (3, 4, 6, 10), (4, 5, 5, 11),
         (5, 6, 4, 12), (6, 7, 3, 13), (7, 14, 6, 10), (14, 16, 0, 0)])
    border = marked_cube(PALE_GRANITE, GRAPHITE, [(0, 2, 0, 16), (2, 16, 0, 0)])
    entries = {
        "granite_curb": (single_top(GRANITE, "urbanforma_neo:block/curb_granite_face"),
            False, "minecraft:polished_andesite", "Гранитный бордюр", "Granite curb"),
        "tactile_warning": (single_top("urbanforma_neo:block/tactile_warning", GRANITE),
            False, "minecraft:smooth_stone", "Предупреждающая тактильная плитка", "Tactile warning paving"),
        "tactile_guide": (single_top("urbanforma_neo:block/tactile_guiding", GRANITE),
            True, "minecraft:smooth_stone", "Направляющая тактильная плитка", "Tactile guide paving"),
        "granite_border": (border, True, "minecraft:smooth_stone", "Гранитная плита с окантовкой", "Bordered granite paving"),
        "road_arrow": (arrow, True, "minecraft:gray_concrete", "Асфальт со стрелкой", "Asphalt with painted arrow"),
    }
    languages = {"ru_ru": {}, "en_us": {}}
    for name, (model, directional, drop, russian, english) in entries.items():
        write(assets / "models/block", name, model)
        default = {"model": f"{NAMESPACE}:block/{name}"}
        variants = {"": default}
        if directional:
            variants = {f"facing={facing}": dict(default, y=i * 90)
                        for i, facing in enumerate(("north", "east", "south", "west"))}
        write(assets / "blockstates", name, {"variants": variants})
        write(resources / "data" / NAMESPACE / "loot_table/blocks", name, {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": drop}],
                "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        })
        languages["ru_ru"][f"block.{NAMESPACE}.{name}"] = russian
        languages["en_us"][f"block.{NAMESPACE}.{name}"] = english
    for locale, translation in languages.items():
        write(assets / "lang", locale, translation)
