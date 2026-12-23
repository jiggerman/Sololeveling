"""Build the client-side Seoul traffic adapter from pinned local dependencies."""

from hashlib import file_digest
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from shadow_release.build_addon import compile_project, cp, make_jar

MODULE = Path(__file__).resolve().parent
BUILD = MODULE / "build"
ADDON = BUILD / "seoultraffic-0.1.0.jar"


def verified_dependencies():
    manifest = json.loads((MODULE / "dependencies.json").read_text("utf8"))
    files = []
    for entry in manifest:
        path = BUILD / "deps" / entry["filename"]
        with path.open("rb") as stream:
            actual = file_digest(stream, "sha512").hexdigest()
        if actual != entry["sha512"]:
            raise ValueError(f"Контрольная сумма не совпала: {path.name}")
        files.append(path)
    return files


def build_addon():
    mts, _ = verified_dependencies()
    with TemporaryDirectory(prefix="addon-", dir=BUILD) as directory:
        classes = Path(directory) / "classes"
        compile_project(MODULE / "src", classes, [*cp, mts])
        make_jar(classes, MODULE / "resources", ADDON)


if __name__ == "__main__":
    build_addon()
