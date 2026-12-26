from shadow_release.build_addon import base, build, compile_project, cp, dependency, deps, fresh, jar, jbin, lib, make_jar, out, profile, proj, target, ver
import json
import os
import shutil
import subprocess as sp
import sys
import zipfile

work = fresh('probe-')
for name in ['config', 'mods', 'natives']:
    (work / name).mkdir()
(work / 'config/fml.toml').write_text('earlyWindowControl=false\nversionCheck=false\ndisableConfigWatcher=true\n', 'utf8')
client = '--client' in sys.argv
system_ui = '--system-ui' in sys.argv
cinema = '--cinema-estates' in sys.argv
if cinema:
    if not client:
        raise RuntimeError('The Cinema estate fixture requires --client')
    profile = 'Solo Leveling Cinema'
    target = base / 'versions' / profile
    ver = json.loads((target / (profile + '.json')).read_text('utf-8-sig'))
    deps = [dependency(row) for row in ver['libraries'] if 'artifact' in row
            and dependency(row).exists() and 'natives-' not in row['name']]
language = 'en_us' if '--english' in sys.argv else 'ru_ru'
housing_restart = '--housing-restart' in sys.argv
housing = '--housing' in sys.argv or '--housing-baseline' in sys.argv or housing_restart
baseline = '--housing-baseline' in sys.argv
butler = '--butler' in sys.argv
inventory_sort = '--inventory-sort' in sys.argv
fixture = '--fixture' in sys.argv or cinema or system_ui or housing or butler or inventory_sort
world = None
if not client:
    compile_project(proj / 'probe-src', work / 'classes')
    make_jar(work / 'classes', proj / 'probe-resources', work / 'mods/releaseprobe-1.0.jar')
else:
    (work / 'shadow-test-profile').touch()
    if fixture:
        compile_project(proj / 'fixture-src', work / 'classes', [out, *cp])
        make_jar(work / 'classes', proj / 'fixture-resources', work / 'mods/shadowfixture-1.0.jar')
    if housing_restart and '--world-from' not in sys.argv:
        raise RuntimeError('Housing restart requires a completed --housing probe profile')
    if '--world-from' in sys.argv:
        source = (build / sys.argv[sys.argv.index('--world-from') + 1]).resolve()
        if source.parent != build or not (source / 'shadow-test-profile').is_file():
            raise RuntimeError('Expected an isolated profile created by this script')
        worlds = [path for path in (source / 'saves').iterdir() if (path / 'level.dat').is_file()]
        if len(worlds) != 1:
            raise RuntimeError('Expected one synthetic test world')
        world = worlds[0].name
        shutil.copytree(worlds[0], work / 'saves' / world, ignore=shutil.ignore_patterns('session.lock'))
for source in ([jar] if baseline else [jar, out]):
    shutil.copyfile(source, work / 'mods' / source.name)

if cinema:
    for mod in sorted((target / 'mods').glob('*.jar')):
        if mod.name not in (jar.name, out.name):
            shutil.copyfile(mod, work / 'mods' / mod.name)

natives = [dependency(item) for item in ver['libraries']
           if item['name'].endswith(':natives-windows') and dependency(item).exists()]
if client:
    for source in natives:
        with zipfile.ZipFile(source) as native:
            for name in native.namelist():
                if name.endswith('.dll'):
                    (work / 'natives' / name.rsplit('/', 1)[-1]).write_bytes(native.read(name))
    (work / 'resourcepacks').mkdir()
    pack = target / 'resourcepacks/Monarchs-Legacy-RU-1.2.0.zip'
    if pack.is_file():
        shutil.copyfile(pack, work / 'resourcepacks' / pack.name)
    packs = ['vanilla', 'mod_resources']
    if language == 'ru_ru' and pack.is_file():
        packs.append('file/' + pack.name)
    (work / 'options.txt').write_text(
        f'lang:{language}\nguiScale:2\nrenderDistance:5\nsimulationDistance:5\ntutorialStep:none\n'
        f'resourcePacks:{json.dumps(packs)}\n', 'utf8')
replacements = {
    'library_directory': lib,
    'classpath_separator': os.pathsep,
    'classpath': os.pathsep.join(map(str, [*deps, *natives, target / (profile + '.jar')])),
    'natives_directory': work / 'natives',
    'launcher_name': 'ShadowReleaseTest',
    'launcher_version': '1',
    'version_name': profile,
}
jargs = []
for row in ver['arguments']['jvm']:
    if isinstance(row, str):
        entries = [row]
    elif row.get('rules'):
        continue
    else:
        entries = row.get('values', row.get('value', []))
        if isinstance(entries, str):
            entries = [entries]
    for arg in entries:
        for key, value in replacements.items():
            arg = arg.replace('${' + key + '}', str(value))
        jargs.append(arg)
args = [jbin / 'java.exe', '-Xmx3800m' if cinema else '-Xmx2400m', '-Dfile.encoding=UTF-8', *jargs, ver['mainClass'],
        '--gameDir', str(work), '--version', profile, '--assetsDir', str(base / 'assets'), '--assetIndex', '17',
        '--fml.neoForgeVersion', '21.1.262', '--fml.fmlVersion', '4.0.45', '--fml.mcVersion', '1.21.1',
        '--fml.neoFormVersion', '20240808.144430', '--launchTarget', 'forgeclient']
if client:
    args.extend(['--username', 'ShadowTest', '--uuid', 'df2a5a01-db59-4cfd-a746-49dce77b8835', '--accessToken', '0',
                 '--width', '1280' if cinema or housing or butler or inventory_sort else '1024', '--height', '720' if cinema or housing or butler or inventory_sort else '640'])
    if cinema:
        args[1:1] = ['-Dshadowrelease.fixture.cinemaEstates=true']
    if fixture:
        args[1:1] = ['-Dshadowrelease.fixture=true']
    if housing:
        args[1:1] = ['-Dshadowrelease.fixture.housing=true']
    if housing_restart:
        args[1:1] = ['-Dshadowrelease.fixture.housing.restart=true']
    if inventory_sort:
        args[1:1] = ['-Dshadowrelease.fixture.inventorySort=true']
    if butler:
        args[1:1] = ['-Dshadowrelease.fixture.butler=true']
    if baseline:
        args[1:1] = ['-Dshadowrelease.fixture.housing.baseline=true']
    if system_ui:
        args[1:1] = ['-Dshadowrelease.fixture.systemui=true']
    if world:
        args.extend(['--quickPlaySingleplayer', world])
else:
    args[1:1] = ['-Djava.awt.headless=true', '-Dmixin.debug.export=true', '-Dmixin.debug.export.decompile=false',
                 '-Dmixin.debug.export.filter=com.monarchslegacy.**']
print(work, flush=True)
with (work / 'test.log').open('wb') as log:
    if client:
        startup = sp.STARTUPINFO()
        startup.dwFlags |= sp.STARTF_USESHOWWINDOW
        startup.wShowWindow = 1 if cinema else 0
        process = sp.Popen(args, cwd=work, stdout=log, stderr=sp.STDOUT, startupinfo=startup)
        print(f'Synthetic client process {process.pid}')
        sys.exit(0)
    result = sp.run(args, cwd=work, stdout=log, stderr=sp.STDOUT, timeout=100)
log = (work / 'test.log').read_text('utf8', errors='replace')
print('\n'.join(line for line in log.splitlines() if 'SHADOWRELEASE' in line))
if 'SHADOWRELEASE_PROBE_PASS' not in log or result.returncode:
    print(log[-7500:])
    raise RuntimeError('NeoForge probe failed')

