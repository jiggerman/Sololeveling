"""Verify or fetch the exact external files used by the SOL-03 profiles."""
import argparse
import hashlib
import json
from pathlib import Path
from tempfile import NamedTemporaryFile
from urllib.request import Request, urlopen

MODULE = Path(__file__).resolve().parent
BUILD = MODULE / "build"
LOCK = json.loads((MODULE / "dependencies.json").read_text("utf8"))
STAGES = (0, 1, 4, 7)


def verify(path, entry):
    with path.open("rb") as stream:
        if path.stat().st_size != entry["size"] or hashlib.file_digest(stream, "sha512").hexdigest() != entry["sha512"]:
            raise ValueError(f"Контрольная сумма не совпала: {path.name}")


def files(source, stage=3, dedicated=False):
    for entry in LOCK["files"][:STAGES[stage]]:
        if dedicated and entry["side"] == "client":
            continue
        path = source / entry["file"]
        verify(path, entry)
        yield path


def fetch(destination):
    destination.mkdir(parents=True, exist_ok=True)
    for entry in LOCK["files"]:
        path = destination / entry["file"]
        if path.is_file():
            verify(path, entry)
            continue
        request = Request(entry["url"], headers={"User-Agent": "jiggerman/Sololeveling (SOL-03 verification)"})
        temp = None
        try:
            with urlopen(request, timeout=90) as response:
                with NamedTemporaryFile(dir=destination, suffix=".tmp", delete=False) as stream:
                    temp = Path(stream.name)
                    for chunk in iter(lambda: response.read(256 * 1024), b""):
                        stream.write(chunk)
            verify(temp, entry)
            temp.replace(path)
        finally:
            if temp is not None:
                temp.unlink(missing_ok=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dir", type=Path, default=BUILD / "dependencies")
    parser.add_argument("--fetch", action="store_true")
    args = parser.parse_args()
    if args.fetch:
        fetch(args.dir)
    for path in files(args.dir):
        print(path.name)
