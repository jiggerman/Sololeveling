"""Build the standalone Seoul facade add-on with the pinned local toolchain."""
import hashlib
from pathlib import Path
from tempfile import TemporaryDirectory

from shadow_release.build_addon import compile_project, jar, make_jar
from seoul_facades.dependencies import BUILD, MODULE

ADDON = BUILD / "seoulfacades-0.1.0.jar"
MONARCHS_SHA1 = "f9332356141c05a05f7944aab5f3de023b33fce5"


def build_addon():
    with jar.open("rb") as stream:
        if jar.stat().st_size != 50488972 or hashlib.file_digest(stream, "sha1").hexdigest() != MONARCHS_SHA1:
            raise ValueError("JAR Monarchs Legacy 1.2.0 не совпадает с проверенной целью mixin")
    BUILD.mkdir(exist_ok=True)
    with TemporaryDirectory(prefix="facades-", dir=BUILD) as build:
        classes = Path(build) / "classes"
        compile_project(MODULE / "src", classes)
        make_jar(classes, MODULE / "resources", ADDON)


if __name__ == "__main__":
    build_addon()
