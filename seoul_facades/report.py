"""Summarize actual facade writes and compare saved synthetic chunks."""
import argparse
from collections import Counter
import csv
import json
import os
from pathlib import Path
import re
import subprocess

from seoul_facades.dependencies import BUILD
from seoul_generation.probe import MARKER, MODULE as DIAGNOSTIC
from shadow_release.build_addon import compile_project, cp, jbin

FIELDS = ("seed", "dimension", "design", "building_key", "building_type", "front", "style", "section",
          "role", "position", "source_state", "target_state", "result")
TARGET = re.compile(r"Block\{([^}]+)}")


def load_run(name):
    root = (BUILD / "runs").resolve()
    directory = (root / name).resolve()
    if directory.parent != root or not (directory / MARKER).is_file():
        raise ValueError(f"{name}: ожидается имя завершённого прогона SOL-03")
    return directory


def report(directory):
    states = {}
    paving = {}
    with (directory / "report.txt").open(encoding="utf8") as lines:
        for line in lines:
            if line.startswith("SEOUL_FACADE\t"):
                row = dict(zip(FIELDS, line.rstrip().split("\t")[1:], strict=True))
                states[row["position"]] = row
            elif line.startswith("SEOUL_PAVING\t"):
                _, seed, surface, pos, before, after = line.rstrip().split("\t")
                paving[pos] = (seed, surface, pos, before, after)
    settings = json.loads((directory / "facades-probe.json").read_text("utf8"))
    with (directory / "facades.tsv").open("w", encoding="utf8", newline="") as out:
        writer = csv.DictWriter(out, (*FIELDS, "skip_reason", "chunk_order", "after_reload"), delimiter="\t")
        writer.writeheader()
        for row in states.values():
            writer.writerow(dict(row, skip_reason="" if row["result"] == "applied" else "unresolved",
                chunk_order="reverse" if settings["reverse"] else "forward", after_reload=settings["reopen"]))
    print("Стили", dict(Counter(row["style"] for row in states.values())))
    print("Поставщики", dict(Counter(TARGET.search(row["target_state"])[1].split(":")[0] for row in states.values())))
    print("Корпуса", dict(Counter(kind for _, kind in {
        (row["building_key"], row["building_type"]) for row in states.values()})))
    print("Исходы", dict(Counter(row["result"] for row in states.values())))
    with (directory / "paving.tsv").open("w", encoding="utf8", newline="") as out:
        writer = csv.writer(out, delimiter="\t")
        writer.writerow(("seed", "surface", "position", "source_state", "target_state"))
        writer.writerows(paving.values())
    print("Покрытие", dict(Counter((surface, TARGET.search(after)[1]) for _, surface, _, _, after in paving.values())))
    return states


def sampled(directory):
    return {tuple(map(int, row.split()[1:3])) for row in (directory / "report.txt").read_text("utf8").splitlines()
            if row.startswith("SEOUL_CHUNK ")}


def compare(first, second):
    chunks = sorted(sampled(first) & sampled(second))
    if not chunks:
        raise ValueError("Нет общих проверенных чанков")
    classes = BUILD / "storage-classes"
    compile_project(DIAGNOSTIC / "storage-src", classes)
    classpath = os.pathsep.join(map(str, [classes, *cp]))
    log = second / f"saved-vs-{first.name}.txt"
    with log.open("wb") as stream:
        subprocess.run([jbin / "java.exe", "-Dfile.encoding=UTF-8", "-cp", classpath,
                        "local.seouldiagnostic.SavedChunkDiff",
                        first / "saves/SeoulTest/region", second / "saves/SeoulTest/region",
                        "--all", *(str(n) for chunk in chunks for n in chunk)], stdout=stream, check=True)
    print(f"{len(chunks)} проверенных чанков, {log}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run")
    parser.add_argument("--against", help="Имя контрольного прогона")
    args = parser.parse_args()
    current = load_run(args.run)
    report(current)
    if args.against:
        compare(load_run(args.against), current)
