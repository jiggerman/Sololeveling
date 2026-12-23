"""Verify the dedicated NeoForge bootstrap in an isolated synthetic profile."""
import argparse
from pathlib import Path
import shutil
import subprocess
from tempfile import mkdtemp
from time import monotonic, sleep

from seoul_facades.build_addon import ADDON
from seoul_facades.dependencies import BUILD, files
from seoul_generation import probe
from seoul_generation.build_fix import FIX
from shadow_release.build_addon import jar, jbin, out


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--neo", type=Path, required=True, help="Сервер NeoForge, подготовленный в build")
    parser.add_argument("--dependencies", type=Path, default=BUILD / "dependencies")
    parser.add_argument("--mode", choices=("base", "materials", "facades"), required=True)
    parser.add_argument("--scratch", type=Path, default=BUILD, help="Каталог для синтетического серверного прогона")
    parser.add_argument("--accept-eula", action="store_true", help="Подтвердить Minecraft EULA для этой копии")
    parser.add_argument("--connect", action="store_true", help="Подключить отдельный тестовый клиент к loopback")
    parser.add_argument("--omit-provider", choices=("urbanforma_neo", "chipped", "connectedglass"),
                        help="Отрицательная проверка отсутствующей обязательной зависимости")
    args = parser.parse_args()
    if args.connect and (not args.accept_eula or args.mode != "facades"):
        parser.error("--connect требует --accept-eula и --mode facades")
    if args.omit_provider and (args.connect or args.mode != "facades"):
        parser.error("--omit-provider требует --mode facades без --connect")
    mods = [jar, FIX, out]
    if args.mode != "base":
        mods.extend(files(args.dependencies, dedicated=True))
    if args.mode == "facades":
        mods.append(ADDON)
    work = Path(mkdtemp(prefix=f"server-{args.mode}-", dir=args.scratch.resolve()))
    print(work, flush=True)
    (work / "mods").mkdir()
    shutil.copytree(args.neo.resolve() / "libraries", work / "libraries")
    for mod in mods:
        if args.omit_provider and mod.name.startswith(args.omit_provider + "-"):
            continue
        shutil.copyfile(mod, work / "mods" / mod.name)
    (work / "server.properties").write_text(
        "server-ip=127.0.0.1\nserver-port=25803\nonline-mode=false\n"
        "level-seed=170079\nlevel-type=monarchslegacy:seoul\nview-distance=5\nsimulation-distance=5\n", "utf8")
    if args.accept_eula:
        (work / "eula.txt").write_text("eula=true\n", "utf8")
    log_path = work / "bootstrap.log"
    command = [jbin / "java.exe", "-Xmx2500m", "-Djava.awt.headless=true", "-Dfile.encoding=UTF-8",
               "@libraries/net/neoforged/neoforge/21.1.262/win_args.txt", "nogui"]
    with log_path.open("wb") as stream, subprocess.Popen(command, cwd=work, stdout=stream,
            stderr=subprocess.STDOUT, stdin=subprocess.PIPE, text=True) as process:
        started = False
        deadline = monotonic() + 180
        try:
            while process.poll() is None and monotonic() < deadline:
                log = log_path.read_text("utf8", errors="replace")
                if "Done (" in log:
                    started = True
                    try:
                        if args.connect:
                            connect(args, process, log_path)
                    finally:
                        process.stdin.write("sg seoul\nforceload add 176 -1472 207 -1433\nsave-all flush\nstop\n")
                        process.stdin.flush()
                    break
                sleep(0.5)
            code = process.wait(timeout=45)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()
            raise RuntimeError(f"Выделенный профиль не завершился: {log_path}")
    log = log_path.read_text("utf8", errors="replace")
    for line in log.splitlines():
        if any(marker in line for marker in ("ERROR", "Caused by:", "EULA", "SOL-03", "Done (", "joined the game")):
            print(line)
    if args.omit_provider:
        if (not started and not (work / "world").exists() and args.omit_provider in log
                and "Missing or unsupported mandatory dependencies" in log):
            print(f"SEOUL_FACADE_MISSING_PASS mod={args.omit_provider}")
            return
        raise RuntimeError(f"Отсутствующий поставщик не выявлен до открытия мира: {log_path}")
    if code or args.accept_eula and not started:
        raise SystemExit(code or 1)


def connect(args, server, log_path):
    profile = argparse.Namespace(seed=170079, reopen=None, legacy=False, preset="monarchslegacy:seoul",
        reverse=False, area=[], point=[], preservation=False, camera=None, stay=False, distance=5,
        russian=True, fix=True, shadow=True)
    probe.BUILD = BUILD / "network-client"
    work = probe.fresh_run(profile)
    for mod in (ADDON, *files(args.dependencies)):
        shutil.copyfile(mod, work / "mods" / mod.name)
    command = [*probe.client_command(work, profile), "--quickPlayMultiplayer", "127.0.0.1:25803"]
    with (work / "client.log").open("wb") as stream, subprocess.Popen(command, cwd=work, stdout=stream,
            stderr=subprocess.STDOUT) as client:
        try:
            deadline = monotonic() + 120
            while client.poll() is None and monotonic() < deadline:
                if "SeoulTest joined the game" in log_path.read_text("utf8", errors="replace"):
                    server.stdin.write("tp SeoulTest 188.5 70 -1448.5\n")
                    server.stdin.flush()
                    sleep(3)
                    server.stdin.write("kick SeoulTest SOL-03 probe complete\n")
                    server.stdin.flush()
                    sleep(1)
                    print("SEOUL_FACADE_NETWORK_PASS client=SeoulTest loopback=true")
                    return
                sleep(0.5)
            raise RuntimeError(f"Клиент не вошёл в синтетический сервер: {work / 'client.log'}")
        finally:
            if client.poll() is None:
                client.terminate()
                client.wait(timeout=15)


if __name__ == "__main__":
    main()
