"""Verify resource references, native assets, and the light schedule."""

import json
import struct
from tempfile import TemporaryDirectory
from pathlib import Path
import zipfile

from shadow_release.build_addon import cp, compile_project, run
from seoul_visuals.assets import CATALOG, MOD
from seoul_visuals.build_addon import ADDON, BUILD, MODULE


def resources():
    with zipfile.ZipFile(ADDON) as addon:
        assert addon.testzip() is None
        files = set(addon.namelist())
        payload = {name: json.loads(addon.read(name)) for name in files if name.endswith(".json")}
        assets = f"assets/{MOD}"
        data = f"data/{MOD}"
        for name in CATALOG:
            variants = payload[f"{assets}/blockstates/{name}.json"]["variants"]
            assert variants.keys() == {f"facing={facing},lit={lit}" for facing in
                                       ("north", "east", "south", "west") for lit in ("false", "true")}
            for entry in variants.values():
                namespace, path = entry["model"].split(":", 1)
                assert f"assets/{namespace}/models/{path}.json" in payload, entry
            assert payload[f"{assets}/models/item/{name}.json"]["parent"] == f"{MOD}:block/{name}"
            assert payload[f"{data}/recipe/{name}.json"]["result"]["id"] == f"{MOD}:{name}"
            pools = payload[f"{data}/loot_table/blocks/{name}.json"]["pools"]
            assert pools[0]["entries"][0]["name"] == f"{MOD}:{name}" and pools[0]["rolls"] == 1
            for locale in ("en_us", "ru_ru"):
                assert payload[f"{assets}/lang/{locale}.json"][f"block.{MOD}.{name}"]

        for name, value in payload.items():
            if not name.startswith(f"{assets}/models/block/"):
                continue
            textures = value["textures"]
            for texture in textures.values():
                namespace, path = texture.split(":", 1)
                header = addon.read(f"assets/{namespace}/textures/{path}.png")[:26]
                assert header[:8] == b"\x89PNG\r\n\x1a\n" and struct.unpack(">IIBB", header[16:26]) == (16, 16, 8, 2)
            for part in value["elements"]:
                assert all(0 <= low < high <= 16 for low, high in zip(part["from"], part["to"]))
                assert all(face["texture"][1:] in textures for face in part["faces"].values())

        for event in payload[f"{assets}/sounds.json"].values():
            for sound in event["sounds"]:
                namespace, path = sound["name"].split(":", 1)
                audio = addon.read(f"assets/{namespace}/sounds/{path}.ogg")
                index = audio.index(b"\x01vorbis")
                assert audio.startswith(b"OggS") and audio[index + 11] == 1
                assert struct.unpack_from("<I", audio, index + 12)[0] == 22050
                assert len(audio) > 4000


def main():
    resources()
    with TemporaryDirectory(prefix="check-", dir=BUILD) as directory:
        classes = Path(directory) / "classes"
        compile_project(MODULE / "test", classes, [*cp, ADDON])
        import os
        run("java", ["-cp", os.pathsep.join(map(str, [classes, ADDON, *cp])), "local.seoulvisuals.Check"])
    print(f"VISUAL_RESOURCES_PASS blocks={len(CATALOG)}")


if __name__ == "__main__":
    main()
