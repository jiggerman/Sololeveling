"""Build Seoul Visuals against the installed 1.21.1 dependency profile."""

from pathlib import Path
from tempfile import TemporaryDirectory

from shadow_release.build_addon import compile_project, make_jar

from seoul_visuals.assets import generate

MODULE = Path(__file__).resolve().parent
BUILD = MODULE / "build"
ADDON = BUILD / "seoulvisuals-0.1.0.jar"


def build_addon():
    BUILD.mkdir(exist_ok=True)
    with TemporaryDirectory(prefix="addon-", dir=BUILD) as temporary:
        work = Path(temporary)
        compile_project(MODULE / "src", work / "classes")
        generate(MODULE / "resources", work / "resources")
        make_jar(work / "classes", work / "resources", ADDON)


if __name__ == "__main__":
    build_addon()
