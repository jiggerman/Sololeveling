"""Run focused tests for the Seoul diagnostic."""
import os

from shadow_release.build_addon import compile_project, cp, run
from seoul_generation.probe import BUILD, MODULE


if __name__ == "__main__":
    classes = BUILD / "check-classes"
    compile_project(MODULE / "src", classes)
    compile_project(MODULE / "test", classes, [classes, *cp])
    run("java", ["-cp", os.pathsep.join(map(str, [classes, *cp])), "local.seouldiagnostic.Check"])
