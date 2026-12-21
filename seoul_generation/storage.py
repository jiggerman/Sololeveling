"""Read saved block states from completed synthetic Seoul runs."""
import argparse
import os

from seoul_generation.probe import BUILD, MARKER, MODULE
from shadow_release.build_addon import compile_project, cp, run


def synthetic_region(name):
    build = BUILD.resolve()
    run_dir = (build / name).resolve()
    if run_dir.parent != build or not (run_dir / MARKER).is_file():
        raise ValueError(f"{name}: ожидается имя завершённого синтетического прогона")
    return run_dir / "saves/SeoulTest/region"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("first")
    parser.add_argument("second")
    parser.add_argument("chunks", type=int, nargs="+", help="Координаты чанков парами X Z")
    args = parser.parse_args()
    if len(args.chunks) % 2:
        parser.error("Нужны пары координат X Z")
    directories = [synthetic_region(name) for name in (args.first, args.second)]
    classes = BUILD / "storage-classes"
    compile_project(MODULE / "storage-src", classes)
    classpath = os.pathsep.join(map(str, [classes, *cp]))
    run("java", ["-cp", classpath, "local.seouldiagnostic.SavedChunkDiff", *directories, *args.chunks])
