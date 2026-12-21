"""Build the Seoul template compatibility addon."""
from pathlib import Path
from tempfile import TemporaryDirectory

from shadow_release.build_addon import compile_project, make_jar

MODULE = Path(__file__).resolve().parent
FIX = MODULE / "build/seoulgenfix-0.1.0.jar"


def build_fix():
    FIX.parent.mkdir(exist_ok=True)
    with TemporaryDirectory(prefix="fix-", dir=FIX.parent) as work:
        classes = Path(work) / "classes"
        compile_project(MODULE / "fix-src", classes)
        make_jar(classes, MODULE / "fix-resources", FIX)


if __name__ == "__main__":
    build_fix()
