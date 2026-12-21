"""Run an isolated NeoForge client that samples a synthetic world with the Seoul preset."""
import argparse
import json
import math
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import zipfile

from shadow_release.build_addon import (
    base, compile_project, dependency, deps, jar, jbin, lib, make_jar, out, profile, target, ver,
)

MODULE = Path(__file__).resolve().parent
BUILD = MODULE / "build"
MARKER = "seoul-test-result.json"
PACK = "Monarchs-Legacy-RU-1.2.0.zip"


def fresh_run(args):
    build = BUILD.resolve()
    build.mkdir(exist_ok=True)
    source = None
    if args.reopen:
        source = (build / args.reopen).resolve()
        if source.parent != build or not (source / MARKER).is_file():
            raise ValueError("Укажите имя завершённого прогона из seoul_generation/build")
        recorded = json.loads((source / MARKER).read_text("utf8"))
        if recorded != {"seed": args.seed, "legacy": args.legacy}:
            raise ValueError("Совпадение сида и эпохи обязательно для повторного прогона")
    work = Path(tempfile.mkdtemp(prefix=f"world-{args.seed}-", dir=build))
    (work / "seoul-test-profile").touch()
    if source:
        shutil.copytree(source / "saves/SeoulTest", work / "saves/SeoulTest",
                        ignore=shutil.ignore_patterns("session.lock"))
    for name in ("config", "mods", "natives", "resourcepacks"):
        (work / name).mkdir()
    (work / "config/fml.toml").write_text(
        "earlyWindowControl=false\nversionCheck=false\ndisableConfigWatcher=true\n", "utf8")
    (work / "options.txt").write_text(
        f"lang:ru_ru\nguiScale:2\nrenderDistance:{args.distance}\nsimulationDistance:5\n"
        "fullscreen:false\npauseOnLostFocus:false\nmaxFps:30\n"
        + (f'resourcePacks:["vanilla","mod_resources","file/{PACK}"]\n' if args.russian else ""), "utf8")
    if args.russian:
        shutil.copyfile(target / "resourcepacks" / PACK, work / "resourcepacks" / PACK)
    shutil.copyfile(jar, work / "mods" / jar.name)
    if args.shadow:
        if not out.is_file():
            subprocess.run([sys.executable, "-m", "shadow_release.build_addon"], check=True, cwd=MODULE.parent)
        shutil.copyfile(out, work / "mods" / out.name)
    return work


def launch(work, args):
    natives = [dependency(item) for item in ver["libraries"]
               if item["name"].endswith(":natives-windows") and dependency(item).exists()]
    for path in natives:
        with zipfile.ZipFile(path) as archive:
            for name in archive.namelist():
                if name.endswith(".dll"):
                    (work / "natives" / name.rsplit("/", 1)[-1]).write_bytes(archive.read(name))
    replacements = {
        "library_directory": lib,
        "classpath_separator": os.pathsep,
        "classpath": os.pathsep.join(map(str, [*deps, *natives, target / (profile + ".jar")])),
        "natives_directory": work / "natives",
        "launcher_name": "SeoulDiagnostic",
        "launcher_version": "1",
        "version_name": profile,
    }
    jvm = []
    for row in ver["arguments"]["jvm"]:
        if isinstance(row, str):
            entries = [row]
        elif row.get("rules"):
            continue
        else:
            entries = row.get("values", row.get("value", []))
            if isinstance(entries, str):
                entries = [entries]
        for arg in entries:
            for key, value in replacements.items():
                arg = arg.replace("${" + key + "}", str(value))
            jvm.append(arg)

    properties = {
        "enabled": "true",
        "seed": args.seed,
        "reverse": str(args.reverse).lower(),
        "reload": str(bool(args.reopen)).lower(),
        "legacy": str(args.legacy).lower(),
        "camera": args.camera or "",
        "stay": str(args.stay).lower(),
    }
    command = [
        jbin / "java.exe", "-Xmx3200m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
        *(f"-Dseouldiagnostic.{name}={value}" for name, value in properties.items()), *jvm, ver["mainClass"],
        "--gameDir", str(work), "--version", profile, "--assetsDir", str(base / "assets"), "--assetIndex", "17",
        "--fml.neoForgeVersion", "21.1.262", "--fml.fmlVersion", "4.0.45", "--fml.mcVersion", "1.21.1",
        "--fml.neoFormVersion", "20240808.144430", "--launchTarget", "forgeclient",
        "--username", "SeoulTest", "--uuid", "acbe207c-5508-4358-bdce-19afbcca09ac", "--accessToken", "0",
        "--width", "1024", "--height", "640",
    ]
    logfile = work / "test.log"
    exit_code = None
    try:
        with logfile.open("wb") as stream:
            exit_code = subprocess.run(command, cwd=work, stdout=stream, stderr=subprocess.STDOUT,
                                       timeout=None if args.stay else 360).returncode
    except subprocess.TimeoutExpired:
        pass
    log = logfile.read_text("utf8", errors="replace")
    report = "\n".join(line for line in log.splitlines() if line.startswith("SEOUL_"))
    (work / "report.txt").write_text(report + "\n", "utf8")
    print("\n".join(line for line in report.splitlines() if not line.startswith("SEOUL_CHUNK ")))
    stage = "reload" if args.reopen else "fresh"
    screenshots = [work / "screenshots" / f"seoul-{stage}{suffix}.png" for suffix in ("", "-rebuild")]
    success = "SEOUL_SAMPLE_PASS " in report and (not args.camera or all(image.is_file() for image in screenshots))
    if exit_code is None:
        raise RuntimeError(f"Клиент не завершился за 360 секунд. Отчёт и журнал сохранены: {work}")
    if exit_code or not success:
        print(log[-5500:])
        raise RuntimeError(f"Проба не завершилась успешно ({exit_code}): {logfile}")
    (work / MARKER).write_text(json.dumps({"seed": args.seed, "legacy": args.legacy}), "utf8")


def main():
    sys.stdout.reconfigure(errors="backslashreplace")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("seed", type=int)
    parser.add_argument("--reverse", action="store_true", help="Загрузить контрольные точки в обратном порядке")
    parser.add_argument("--reopen", help="Скопировать сохранение завершённого синтетического прогона")
    parser.add_argument("--shadow", action="store_true", help="Включить собранный ShadowRelease 1.1.0")
    parser.add_argument("--russian", action="store_true", help="Включить локальный русский ресурс-пак")
    parser.add_argument("--legacy", action="store_true", help="Синтетическая эпоха LEGACY в 1.2.0")
    parser.add_argument("--distance", type=int, default=5, choices=range(2, 33), metavar="2–32")
    parser.add_argument("--camera", help="Снимок в точке X,Y,Z,yaw,pitch")
    parser.add_argument("--stay", action="store_true", help="Оставить синтетический клиент открытым до ручного выхода")
    args = parser.parse_args()
    if args.camera:
        try:
            camera = [float(value) for value in args.camera.split(",")]
            if len(camera) != 5 or not all(math.isfinite(value) for value in camera):
                raise ValueError()
        except ValueError:
            parser.error("--camera требует пять конечных чисел через запятую")
    work = fresh_run(args)
    print(work.relative_to(MODULE.parent), flush=True)
    compile_project(MODULE / "src", work / "classes")
    make_jar(work / "classes", MODULE / "resources", work / "mods/seouldiagnostic-1.0.jar")
    launch(work, args)


if __name__ == "__main__":
    main()
