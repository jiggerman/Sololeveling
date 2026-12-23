"""Verify the classifier, shell geometry, tag contract and locked assets."""
import argparse
import json
import os
from pathlib import Path
import zipfile

from seoul_facades.build_addon import ADDON
from seoul_facades.dependencies import BUILD, MODULE, files
from shadow_release.build_addon import compile_project, cp, jar, profile, run, target


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dependencies", type=Path, default=BUILD / "dependencies")
    args = parser.parse_args()
    available = set()
    for path in (jar, *files(args.dependencies)):
        with zipfile.ZipFile(path) as archive:
            available.update(archive.namelist())
    with zipfile.ZipFile(ADDON) as addon:
        available.update(addon.namelist())
        for kind in ("facades", "windows", "paving"):
            tag = json.loads(addon.read(f"data/seoulvisuals/tags/block/{kind}.json"))
            assert tag["replace"] is False
            for identifier in tag["values"]:
                namespace, path = identifier.split(":", 1)
                assert f"assets/{namespace}/blockstates/{path}.json" in available, identifier
        # Every texel of each marked top has one face. Catch holes and coplanar overlaps.
        for name in ("road_arrow", "granite_border"):
            model = json.loads(addon.read(f"assets/seoulfacades/models/block/{name}.json"))
            pixels = [(x, z) for part in model["elements"] if "up" in part["faces"]
                      for x in range(part["from"][0], part["to"][0])
                      for z in range(part["from"][2], part["to"][2])]
            assert len(pixels) == len(set(pixels)) == 256, name
    classes = BUILD / "testclasses"
    compile_project(MODULE / "test", classes, [ADDON, *cp])
    classpath = os.pathsep.join(map(str, [classes, ADDON, *cp, target / (profile + ".jar")]))
    run("java", ["-cp", classpath, "local.seoulfacades.Check"], cwd=BUILD)


if __name__ == "__main__":
    main()
