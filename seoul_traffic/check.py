"""Check package identity, selected assets, and stable assignment without Minecraft."""

import json
from pathlib import PurePosixPath
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from shadow_release.build_addon import run
from seoul_traffic.build_addon import BUILD, MODULE, verified_dependencies

PACK = "assets/blue_seoul_vehicles/"
FLEET = (
    ("vehicles/car/hyundai_sonata_new_rise", "_silver", 4),
    ("vehicles/car/kia_k5", "_silver", 4),
    ("vehicles/car/hyundai_sonata_new_rise", "_orange", 4),
    ("vehicles/transit/bus/hyundai_eleccity", "_blue", 6),
    ("vehicles/car/hyundai_santafe_tm", "_gray", 4),
    ("vehicles/car/hyundai_grandeur_gn7", "_black", 4),
    ("vehicles/transit/bus/hyundai_new_county_transit", "", 6),
)


def check_assets(path):
    with ZipFile(path) as archive:
        files = set(archive.namelist())
        parts = {}
        for file in sorted(files):
            if file.startswith(PACK + "jsondefs/parts/") and file.endswith(".json"):
                # MTS accepts whole-line comments in content definitions.
                lines = archive.read(file).decode("utf-8-sig").splitlines()
                definition = json.loads("\n".join(line for line in lines if not line.lstrip().startswith("//")))
                stem = PurePosixPath(file).stem
                for variant in definition.get("definitions", []):
                    parts[stem + variant["subName"]] = (
                        file.removeprefix(PACK + "jsondefs/").removesuffix(".json"),
                        variant,
                        definition,
                    )

        def verify_model(name, variant):
            folder, stem = name.rsplit("/", 1)
            model = f"{PACK}objmodels/{folder}/{variant.get('modelName') or stem}.obj"
            texture = variant.get("textureNames", [variant.get("textureName") or stem + variant["subName"]])[0]
            assert model in files, model
            assert f"{PACK}textures/{folder}/{texture}.png" in files, texture

        for name, suffix, wheel_count in FLEET:
            body = json.loads(archive.read(f"{PACK}jsondefs/{name}.json"))
            variant = next(option for option in body["definitions"] if option["subName"] == suffix)
            verify_model(name, variant)
            constants = set(variant.get("constants", []))
            included = []
            wheels = 0
            for slot in body["parts"]:
                part = next((value for condition, value in slot.get("conditionalDefaultParts", {}).items()
                             if condition in constants), slot.get("defaultPart"))
                if (not part or part == "mts:invisible_seat"
                        or any(role.startswith("engine_") for role in slot.get("types", []))):
                    continue
                namespace, key = part.split(":")
                assert namespace == "blue_seoul_vehicles", part
                model, option, definition = parts[key]
                verify_model(model, option)
                included.append(key)
                wheels += bool(definition.get("ground", {}).get("isWheel"))
            assert wheels == wheel_count, (name, wheels)
            assert ("taxi_roofsign_seoul" in included) == (suffix == "_orange"), included
            if suffix == "_orange":
                assert included.count("license_plate_euro_business") == 2, included
            print(f"SOL04_ASSETS_PASS {name}{suffix} parts={len(included)} wheels={wheels}")


if __name__ == "__main__":
    _, blue_seoul = verified_dependencies()
    check_assets(blue_seoul)
    with TemporaryDirectory(prefix="selection-", dir=BUILD) as directory:
        run("javac", ["--release", "21", "-d", directory,
                      MODULE / "src/local/seoultraffic/TrafficSelection.java",
                      MODULE / "src/local/seoultraffic/RoadPose.java",
                      MODULE / "test/local/seoultraffic/SelectionCheck.java"])
        run("java", ["-cp", directory, "local.seoultraffic.SelectionCheck"])
