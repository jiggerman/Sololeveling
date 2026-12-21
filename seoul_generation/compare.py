"""Compare normalized block states from two Seoul diagnostic runs."""
import argparse
from pathlib import Path


def load_report(path):
    world = None
    chunks = {}
    finished = False
    for line in path.read_text("utf8").splitlines():
        fields = line.split()
        if line.startswith("SEOUL_WORLD "):
            world = line
        elif line.startswith("SEOUL_CHUNK "):
            _, x, z, status, digest, *_ = fields
            chunk = int(x), int(z)
            if status != "minecraft:full" or chunk in chunks:
                raise ValueError(f"{path}: недопустимая запись чанка {chunk}")
            chunks[chunk] = digest
        elif line.startswith("SEOUL_SAMPLE_PASS "):
            finished = int(fields[1].removeprefix("chunks=")) == len(chunks)
    if world is None or not chunks or not finished:
        raise ValueError(f"{path}: неполный отчёт")
    return world, chunks


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("first", type=Path)
    parser.add_argument("second", type=Path)
    args = parser.parse_args()
    first_world, first = load_report(args.first)
    second_world, second = load_report(args.second)
    if first_world != second_world or first.keys() != second.keys():
        parser.exit(2, "Отчёты описывают разные миры или разные области.\n")
    differences = [chunk for chunk in sorted(first) if first[chunk] != second[chunk]]
    print(f"Чанки: {len(first)}. Различаются: {len(differences)}.")
    for x, z in differences:
        print(f"Чанк {x} {z}: {first[x, z]} -> {second[x, z]}")
    return bool(differences)


if __name__ == "__main__":
    raise SystemExit(main())
