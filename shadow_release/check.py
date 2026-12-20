from shadow_release.build_addon import compile_project, cp, fresh, out, proj, run
import os

test = fresh('unit-') / 'classes'
compile_project(proj / 'test', test, [out, *cp])
run('java', ['-Xmx768M', '-Dfile.encoding=UTF-8', '-Djava.awt.headless=true', '-cp',
             os.pathsep.join(map(str, [test, out, *cp])), 'local.shadowrelease.Check'], cwd=test.parent)

