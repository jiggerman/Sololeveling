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
        for kind in ("facades", "windows"):
            tag = json.loads(addon.read(f"data/seoulvisuals/tags/block/{kind}.json"))
            assert tag["replace"] is False
            for identifier in tag["values"]:
                namespace, path = identifier.split(":", 1)
                assert f"assets/{namespace}/blockstates/{path}.json" in available, identifier
    classes = BUILD / "testclasses"
    compile_project(MODULE / "test", classes, [ADDON, *cp])
    classpath = os.pathsep.join(map(str, [classes, ADDON, *cp, target / (profile + ".jar")]))
    run("java", ["-cp", classpath, "local.seoulfacades.Check"], cwd=BUILD)


if __name__ == "__main__":
    main()
