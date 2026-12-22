"""Run a synthetic Seoul client and capture naturally spawned ML traffic."""

import argparse
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import mkdtemp
import zipfile

from seoul_generation.build_fix import FIX, build_fix
from shadow_release.build_addon import base, compile_project, cp, dependency, deps, jar, jbin, lib, make_jar, out, profile, target, ver
from seoul_traffic.build_addon import ADDON, BUILD, MODULE, build_addon, verified_dependencies


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--targets", default="SONATA", help="Список вариантов для съёмки через запятую")
    parser.add_argument("--baseline", action="store_true", help="Запустить ML без адаптера и Blue Seoul")
    parser.add_argument("--visuals", type=Path, help="Сборка SOL-02 из 243fa7e")
    parser.add_argument("--measure", action="store_true", help="Два интервала по 60 секунд на камере остановки")
    parser.add_argument("--fixed-sample", action="store_true", help="Зафиксировать штатную сцену для сравнения рендера")
    parser.add_argument("--ride", action="store_true", help="Проверить штатную поездку на такси")
    parser.add_argument("--fixture-after", type=int, default=0,
                        help="Секунды ожидания перед контрольным созданием редкой машины на полосе ML")
    args = parser.parse_args()
    if args.fixed_sample and (not args.measure or args.baseline or args.ride):
        parser.error("--fixed-sample требует --measure с активным адаптером")
    if args.ride and (args.baseline or "TAXI" not in args.targets.split(",")):
        parser.error("--ride требует активного адаптера и TAXI в --targets")
    BUILD.mkdir(exist_ok=True)
    if shutil.disk_usage(BUILD).free < 3 * 1024**3:
        raise RuntimeError("Для синтетической пробы нужно 3 ГиБ свободного места")
    if not FIX.is_file():
        build_fix()
    build_addon()
    work = Path(mkdtemp(prefix="traffic-170079-", dir=BUILD))
    for folder in ("natives", "mods", "config", "resourcepacks"):
        (work / folder).mkdir()
    (work / "sol04-synthetic").touch()
    compile_project(MODULE / "probe-src", work / "classes", [*cp, ADDON])
    make_jar(work / "classes", MODULE / "probe-resources", work / "mods/sol04probe-0.1.0.jar")
    mods = [jar, FIX, out]
    if not args.baseline:
        mods.extend([ADDON, *verified_dependencies()])
    if args.visuals:
        mods.append(args.visuals.resolve())
    for mod in mods:
        shutil.copyfile(mod, work / "mods" / mod.name)

    pack = target / "resourcepacks/Monarchs-Legacy-RU-1.2.0.zip"
    installed = '["vanilla","mod_resources"]'
    if pack.is_file():
        shutil.copyfile(pack, work / "resourcepacks" / pack.name)
        installed = f'["vanilla","mod_resources","file/{pack.name}"]'
    (work / "options.txt").write_text(
        "lang:ru_ru\nguiScale:2\nfov:0.0\nrenderDistance:8\nsimulationDistance:6\n"
        "fullscreen:false\npauseOnLostFocus:false\nmaxFps:260\nenableVsync:false\n"
        f"resourcePacks:{installed}\n", "utf8")
    (work / "config/fml.toml").write_text("earlyWindowControl=false\nversionCheck=false\n", "ascii")
    natives = [dependency(item) for item in ver["libraries"]
               if item["name"].endswith(":natives-windows") and dependency(item).exists()]
    for path in natives:
        with zipfile.ZipFile(path) as archive:
            for name in archive.namelist():
                if name.endswith(".dll"):
                    (work / "natives" / name.rsplit("/", 1)[-1]).write_bytes(archive.read(name))
    replacements = {
        "library_directory": lib, "classpath_separator": os.pathsep,
        "classpath": os.pathsep.join(map(str, [*deps, *natives, target / (profile + ".jar")])),
        "natives_directory": work / "natives", "launcher_name": "Sol04Probe", "launcher_version": "1",
        "version_name": profile,
    }
    jvm = []
    for row in ver["arguments"]["jvm"]:
        entries = [row] if isinstance(row, str) else [] if row.get("rules") else row.get("values", row.get("value", []))
        for arg in ([entries] if isinstance(entries, str) else entries):
            for key, value in replacements.items():
                arg = arg.replace("${" + key + "}", str(value))
            jvm.append(arg)

    command = [jbin / "java.exe", "-Xmx4G", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
               f"-Dsol04.targets={args.targets}", f"-Dsol04.baseline={str(args.baseline).lower()}",
               f"-Dsol04.measure={str(args.measure).lower()}", f"-Dsol04.ride={str(args.ride).lower()}",
               f"-Dsol04.fixedSample={str(args.fixed_sample).lower()}",
               f"-Dsol04.fixture={args.fixture_after}", *jvm, ver["mainClass"], "--gameDir", str(work), "--version", profile,
               "--assetsDir", str(base / "assets"), "--assetIndex", "17", "--fml.neoForgeVersion", "21.1.262",
               "--fml.fmlVersion", "4.0.45", "--fml.mcVersion", "1.21.1", "--fml.neoFormVersion", "20240808.144430",
               "--launchTarget", "forgeclient", "--username", "Sol04Probe",
               "--uuid", "fc46fa18-3faa-4dcf-aa50-34c5ff1467fd", "--accessToken", "0",
               "--width", "1280", "--height", "720"]
    print(work, flush=True)
    logfile = work / "test.log"
    with logfile.open("wb") as stream:
        result = subprocess.run(command, cwd=work, stdout=stream, stderr=subprocess.STDOUT, timeout=360)
    log = logfile.read_text("utf8", errors="replace")
    print("\n".join(line for line in log.splitlines() if "SOL04_" in line))
    if result.returncode or "SOL04_PASS" not in log:
        print(log[-3500:])
        raise SystemExit("Проба не завершилась успешно")


if __name__ == "__main__":
    main()
