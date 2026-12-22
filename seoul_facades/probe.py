"""Run SOL-01's synthetic client with the selected SOL-03 profile."""
import argparse
import contextlib
import json
import math
import os
from pathlib import Path
import shutil

from seoul_generation import probe
from seoul_facades.build_addon import ADDON
from seoul_facades.dependencies import BUILD, MODULE, files


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("seed", type=int)
    parser.add_argument("--dependencies", type=Path, default=BUILD / "dependencies")
    parser.add_argument("--stage", type=int, choices=range(4), default=3)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--facades", action="store_true")
    mode.add_argument("--control", action="store_true", help="Загрузить аддон, но создать мир без облицовки")
    parser.add_argument("--paving-control", action="store_true", help="Сохранить фасады и штатное покрытие улиц в новом мире")
    parser.add_argument("--visuals", type=Path, help="Собранный отдельно JAR SOL-02")
    parser.add_argument("--extra-mod", type=Path, action="append", default=[])
    parser.add_argument("--shader", type=Path)
    parser.add_argument("--time", type=int, default=6000)
    parser.add_argument("--weather", choices=("clear", "rain"), default="clear")
    parser.add_argument("--reopen")
    parser.add_argument("--reverse", action="store_true")
    parser.add_argument("--legacy", action="store_true")
    parser.add_argument("--preset", default="monarchslegacy:seoul", choices=("monarchslegacy:seoul", "minecraft:normal"))
    parser.add_argument("--area", action="append", type=probe.coordinates(4), default=[])
    parser.add_argument("--point", action="append", type=probe.coordinates(3), default=[])
    parser.add_argument("--traffic", type=probe.coordinates(3), help="Проверить движение штатных такси и автобуса")
    parser.add_argument("--camera", action="append", default=[])
    parser.add_argument("--stand", action="store_true")
    parser.add_argument("--audit", action="store_true")
    parser.add_argument("--distance", type=int, default=5, choices=range(2, 33))
    parser.add_argument("--verify-templates", action="store_true")
    parser.add_argument("--preservation", action="store_true")
    args = parser.parse_args()
    if (args.facades or args.control) and args.stage != 3:
        parser.error("Облицовка и контроль с аддоном требуют --stage 3")
    if args.paving_control and (not args.facades or args.reopen):
        parser.error("--paving-control требует свежий мир с --facades")
    if args.stand and (not args.facades or args.reopen):
        parser.error("Для стенда нужен свежий мир с --facades")
    if args.traffic and (args.camera or args.stand or not args.facades):
        parser.error("--traffic требует --facades в прогоне без камер и стенда")
    if args.stand and not args.camera:
        args.camera = [f"{10029 + 48 * i},251,9976,30,-10" for i in range(4)]
    for camera in args.camera:
        try:
            coords = tuple(map(float, camera.split(",")))
        except ValueError:
            coords = ()
        if len(coords) != 5 or not all(map(math.isfinite, coords)):
            parser.error("--camera требует X,Y,Z,yaw,pitch")
    mods = list(files(args.dependencies, args.stage))
    if args.facades or args.control:
        mods.append(ADDON)
    if args.visuals:
        mods.append(args.visuals)
    mods.extend(args.extra_mod)
    args.fix = args.shadow = args.russian = True
    cameras = args.camera
    args.camera = None
    args.stay = bool(cameras or args.traffic)
    probe.BUILD = BUILD / "runs"
    work = probe.fresh_run(args)
    print(work.relative_to(MODULE.parent), flush=True)
    for path in mods:
        shutil.copyfile(path, work / "mods" / path.name)
    if args.control:
        (work / "config/seoulfacades-common.toml").write_text("facadesForNewWorlds = false\n", "utf8")
    if args.paving_control:
        (work / "config/seoulfacades-common.toml").write_text("pavingForNewWorlds = false\n", "utf8")
    if args.shader:
        (work / "shaderpacks").mkdir()
        shutil.copyfile(args.shader, work / "shaderpacks" / args.shader.name)
        (work / "config/iris.properties").write_text(
            f"enableShaders=true\nshaderPack={args.shader.name}\n", "utf8")
    config = {"shader": args.shader.name if args.shader else None, "cameras": cameras,
              "time": args.time, "weather": args.weather, "stand": args.stand,
              "reopen": bool(args.reopen), "reverse": args.reverse, "preservation": args.preservation,
              "paving_control": args.paving_control, "traffic": args.traffic}
    (work / "facades-probe.json").write_text(json.dumps(config), "utf8")
    probe.compile_project(probe.MODULE / "src", work / "classes")
    from shadow_release.build_addon import cp
    probe.compile_project(MODULE / "probe-src", work / "classes", [work / "classes", *cp])
    probe.make_jar(work / "classes", probe.MODULE / "resources", work / "mods/seouldiagnostic-1.0.jar")
    with audit_option(args.audit):
        probe.launch(work, args, timeout=360 + 100 * len(cameras), omit_prefixes=(
            "SEOUL_CHUNK ", "SEOUL_FACADE\t", "SEOUL_FACADE_PLOT\t", "SEOUL_PAVING\t", "SEOUL_VISIBLE_BLOCK ",
        ))
    if cameras and not (work / "facades-cameras.ok").is_file():
        raise RuntimeError(f"Камеры не завершили захват: {work / 'test.log'}")
    if args.preservation and "SEOUL_FACADE_INVENTORY_PASS" not in (work / "report.txt").read_text("utf8"):
        raise RuntimeError(f"Контрольный инвентарь не подтверждён: {work / 'test.log'}")
    if args.traffic and "SEOUL_PAVING_TRAFFIC_PASS" not in (work / "report.txt").read_text("utf8"):
        raise RuntimeError(f"Движение такси и автобуса не подтверждено: {work / 'test.log'}")


@contextlib.contextmanager
def audit_option(enabled):
    option = "JAVA_TOOL_OPTIONS"
    previous = os.environ.get(option)
    if enabled:
        os.environ[option] = (previous or "") + " -Dseoulfacades.audit=true"
    try:
        yield
    finally:
        if enabled and previous is None:
            os.environ.pop(option, None)
        elif enabled:
            os.environ[option] = previous


if __name__ == "__main__":
    main()
