"""Launch a synthetic Seoul world in a fresh Mojang/NeoForge client directory."""

import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

from shadow_release.build_addon import base, compile_project, dependency, deps, jar, jbin, lib, make_jar, out, profile, target, ver
from seoul_visuals.build_addon import ADDON, BUILD, MODULE


MARKER = "seoul-visuals-test"
SAVE = "VisualTest"
PACK = "Monarchs-Legacy-RU-1.2.0.zip"


def prepare(args):
    BUILD.mkdir(exist_ok=True)
    work = Path(tempfile.mkdtemp(prefix=f"probe-{args.seed}-", dir=BUILD))
    for folder in ("natives", "mods", "config", "resourcepacks", "shaderpacks"):
        (work / folder).mkdir()
    (work / MARKER).write_text(str(args.seed), "ascii")
    if args.reopen:
        source = (BUILD / args.reopen).resolve()
        if source.parent != BUILD.resolve() or not (source / MARKER).is_file():
            raise ValueError("--reopen требует каталог успешного синтетического теста SOL-02")
        if (source / MARKER).read_text("ascii") != str(args.seed) or not (source / "passed").is_file():
            raise ValueError("Для повтора используйте тот же сид и завершившийся прогон")
        shutil.copytree(source / "saves" / SAVE, work / "saves" / SAVE, ignore=shutil.ignore_patterns("session.lock"))
    compile_project(MODULE / "probe-src", work / "classes")
    make_jar(work / "classes", MODULE / "probe-resources", work / "mods/seoulvisualprobe-0.1.0.jar")
    files = [jar]
    if not args.baseline:
        files.append(ADDON)
    if args.fix:
        files.append(target / "mods/seoulgenfix-0.1.0.jar")
    if args.shadow:
        files.append(out)
    for file in files:
        shutil.copyfile(file, work / "mods" / file.name)
    pack = target / "resourcepacks" / PACK
    packs = ["vanilla", "mod_resources"]
    if pack.is_file():
        shutil.copyfile(pack, work / "resourcepacks" / PACK)
        packs.append(f"file/{PACK}")
    (work / "options.txt").write_text(
        'lang:ru_ru\nguiScale:2\nfov:0.0\nrenderDistance:' + str(args.distance)
        + '\nsimulationDistance:6\nfullscreen:false\npauseOnLostFocus:false\nmaxFps:'
        + str(args.max_fps) + '\nenableVsync:false\n'
        + 'resourcePacks:' + json.dumps(packs) + '\n', "utf8")
    (work / "config/fml.toml").write_text("earlyWindowControl=false\nversionCheck=false\ndisableConfigWatcher=true\n", "utf8")
    (work / "config/seoulvisuals-common.toml").write_text(
        "decorateNewChunks = " + ("false" if args.no_decor else "true") + "\n", "utf8")
    (work / "config/monarchslegacy-common.toml").write_text(
        f"[streets]\nvehiclesPerDistrict = {args.vehicles}\ntrafficDistance = 64.0\n"
        f"passersby = {args.passersby}\nerrands = true\n", "utf8")
    if args.shots:
        shutil.copyfile(args.shots, work / "shots.csv")
    if args.graphics:
        graphics(work, args)
    return work


def graphics(work, args):
    presets = json.loads((MODULE / "graphics.json").read_text("utf8"))
    selected = presets["profiles"][args.graphics]
    files = {version["id"]: version for version in presets["versions"]}
    from hashlib import sha512

    def install(version_id, folder):
        dependency = files[version_id]
        source = args.graphics_dir / dependency["filename"]
        if sha512(source.read_bytes()).hexdigest() != dependency["sha512"]:
            raise ValueError(f"Контрольная сумма файла {source.name} не совпала")
        shutil.copyfile(source, work / folder / source.name)
        return source.name

    for version_id in selected["mods"]:
        install(version_id, "mods")
    shader = selected.get("shader")
    name = install(shader, "shaderpacks") if shader else ""
    (work / "config/iris.properties").write_text(
        f"enableShaders={str(bool(shader)).lower()}\nshaderPack={name}\n", "ascii")
    if name and selected.get("settings"):
        (work / "shaderpacks" / (name + ".txt")).write_text(
            "\n".join(f"{key}={value}" for key, value in selected["settings"].items()) + "\n", "ascii")


def run(work, args):
    natives = [dependency(item) for item in ver["libraries"]
               if item["name"].endswith(":natives-windows") and dependency(item).exists()]
    for file in natives:
        with zipfile.ZipFile(file) as native:
            for entry in native.namelist():
                if entry.endswith(".dll"):
                    (work / "natives" / Path(entry).name).write_bytes(native.read(entry))
    replacements = {
        "library_directory": lib, "classpath_separator": os.pathsep,
        "classpath": os.pathsep.join(map(str, [*deps, *natives, target / (profile + ".jar")])),
        "natives_directory": work / "natives", "launcher_name": "SeoulVisualProbe",
        "launcher_version": "1", "version_name": profile,
    }
    game = [
        jbin / "java.exe", "-Xmx4G", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
        f"-Dseoulvisualprobe.seed={args.seed}", f"-Dseoulvisualprobe.survey={str(args.survey).lower()}",
        f"-Dseoulvisualprobe.legacy={str(args.legacy).lower()}",
        f"-Dseoulvisualprobe.stay={str(args.stay).lower()}",
        f"-Dseoulvisualprobe.preview={str(args.preview).lower()}",
        f"-Dseoulvisualprobe.background={str(args.background).lower()}",
        f"-Dseoulvisualprobe.measure={args.measure}",
        f"-Dseoulvisualprobe.expectDecor={str(not (args.baseline or args.no_decor or args.legacy)).lower()}",
    ]
    for row in ver["arguments"]["jvm"]:
        if isinstance(row, str):
            entries = [row]
        elif row.get("rules"):
            continue
        else:
            entries = row.get("values", row.get("value", []))
            if isinstance(entries, str):
                entries = [entries]
        for entry in entries:
            for key, value in replacements.items():
                entry = entry.replace("${" + key + "}", str(value))
            game.append(entry)
    game.extend([
        ver["mainClass"], "--gameDir", str(work), "--version", profile, "--assetsDir", str(base / "assets"),
        "--assetIndex", "17", "--fml.neoForgeVersion", "21.1.262", "--fml.fmlVersion", "4.0.45",
        "--fml.mcVersion", "1.21.1", "--fml.neoFormVersion", "20240808.144430", "--launchTarget", "forgeclient",
        "--username", "VisualTest", "--uuid", "61334f44-20d2-406f-acf3-30a8da4a73fc", "--accessToken", "0",
        "--width", str(args.width), "--height", str(args.height),
    ])
    try:
        with (work / "test.log").open("wb") as stream:
            code = subprocess.run(game, cwd=work, stdout=stream, stderr=subprocess.STDOUT,
                                  timeout=None if args.stay else args.timeout).returncode
    except subprocess.TimeoutExpired:
        code = None
    log = (work / "test.log").read_text("utf8", errors="replace")
    lines = [line for line in log.splitlines() if line.startswith("VISUAL_")]
    (work / "observations.txt").write_text("\n".join(lines) + "\n", "utf8")
    print("\n".join(lines))
    if code is None:
        raise SystemExit(f"Клиент не завершился за {args.timeout} секунд. Наблюдения сохранены в {work.name}")
    if code or "VISUAL_PASS" not in lines:
        print(log[-6000:])
        raise SystemExit(f"Синтетический клиент завершился без успешной проверки ({code})")
    (work / "passed").touch()
    if args.compact:
        for copy in (work / "mods").glob("*.jar"):
            copy.unlink()
        for copy in (work / "shaderpacks").glob("*.zip"):
            copy.unlink()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("seed", type=int)
    parser.add_argument("--baseline", action="store_true")
    parser.add_argument("--no-decor", action="store_true")
    parser.add_argument("--fix", action="store_true")
    parser.add_argument("--shadow", action="store_true")
    parser.add_argument("--legacy", action="store_true")
    parser.add_argument("--survey", action="store_true")
    parser.add_argument("--stay", action="store_true")
    parser.add_argument("--preview", action="store_true", help="Оставить тестовый мир открытым у больницы вечером")
    parser.add_argument("--background", action="store_true", help="Скрыть окно после загрузки меню")
    parser.add_argument("--compact", action="store_true", help="Удалить копии зависимостей завершившегося теста")
    parser.add_argument("--reopen")
    parser.add_argument("--shots", type=Path)
    parser.add_argument("--graphics", choices=["sodium", "loader", "makeup", "balance", "cinema"])
    parser.add_argument("--graphics-dir", type=Path, default=BUILD / "graphics")
    parser.add_argument("--distance", type=int, default=10, choices=range(3, 25), metavar="3–24")
    parser.add_argument("--width", type=int, default=1024)
    parser.add_argument("--height", type=int, default=640)
    parser.add_argument("--timeout", type=int, default=480)
    parser.add_argument("--max-fps", type=int, default=120, choices=range(30, 261), metavar="30–260")
    parser.add_argument("--measure", type=int, default=0, help="Секунды замера на каждой камере после прогрева")
    parser.add_argument("--vehicles", type=int, default=3, choices=range(13), metavar="0–12")
    parser.add_argument("--passersby", type=int, default=4, choices=range(25), metavar="0–24")
    args = parser.parse_args()
    if args.width < 320 or args.height < 240 or args.timeout < 30 or args.measure < 0:
        parser.error("Нужно разрешение от 320×240 и время теста от 30 секунд")
    if args.preview and args.background:
        parser.error("--preview требует видимого окна")
    if args.preview:
        args.stay = True
    work = prepare(args)
    print(work.relative_to(MODULE.parent), flush=True)
    run(work, args)


if __name__ == "__main__":
    main()
