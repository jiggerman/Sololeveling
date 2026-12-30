from pathlib import Path
import json
import os
import subprocess as sp
import tempfile
import zipfile as z

profile = 'Monarchs Legacy RU 1.2.0'
base = Path(os.environ['APPDATA']) / '.minecraft'
target = base / 'versions' / profile
lib = base / 'libraries'
jbin = base / 'runtime/java-runtime-delta/windows/java-runtime-delta/bin'
proj = Path(__file__).resolve().parent
ver = json.loads((target / (profile + '.json')).read_text('utf-8-sig'))
jar = target / 'mods/monarchslegacy-1.2.0.jar'

def dependency(library):
    path = library['artifact']['path']
    return (base if path.startswith('libraries/') else lib) / path

deps = [dependency(item) for item in ver['libraries']
        if 'artifact' in item and dependency(item).exists() and 'natives-' not in item['name']]
neo = lib / 'net/neoforged/neoforge/21.1.262'
mc = lib / 'net/minecraft/client/1.21.1-20240808.144430'
cp = [jar, neo / 'neoforge-21.1.262-client.jar', neo / 'neoforge-21.1.262-universal.jar',
      mc / 'client-1.21.1-20240808.144430-srg.jar', *deps]
out = proj / 'shadowrelease-1.1.0.jar'
build = proj / 'build'
build.mkdir(exist_ok=True)

def fresh(prefix):
    return Path(tempfile.mkdtemp(prefix=prefix, dir=build))

def run(tool, argv, check=True, cwd=None):
    result = sp.run([jbin / (tool + '.exe'), *map(str, argv)], check=False, cwd=cwd)
    if check and result.returncode:
        raise SystemExit(f'{tool} exited with code {result.returncode}')
    return result

def compile_project(src, output, classpath=cp):
    output.mkdir(exist_ok=True, parents=True)
    run('javac', ['-encoding', 'UTF-8', '-proc:none', '--release', '21', '-classpath',
                  os.pathsep.join(map(str, classpath)), '-d', output, *sorted(src.rglob('*.java'))])

def make_jar(classes, resources, destination, private_resources=None):
    temp = classes.parent / (destination.name + '.tmp')
    with z.ZipFile(temp, 'w', z.ZIP_DEFLATED) as dest:
        module = destination.name.split('-')[0]
        dest.writestr('META-INF/MANIFEST.MF', f'Manifest-Version: 1.0\r\nAutomatic-Module-Name: {module}\r\n\r\n')
        folders = (classes, resources) if private_resources is None else (classes, resources, private_resources)
        seen = set()
        for folder in folders:
            for file in sorted(folder.rglob('*')):
                if file.is_file():
                    entry = file.relative_to(folder).as_posix()
                    if entry in seen:
                        raise ValueError(f'Duplicate JAR resource: {entry}')
                    seen.add(entry)
                    dest.write(file, entry)
    with z.ZipFile(temp) as dest:
        if dest.testzip() is not None:
            raise RuntimeError('Invalid JAR')
    temp.replace(destination)
    print(destination)

if __name__ == '__main__':
    classes = fresh('release-') / 'classes'
    compile_project(proj / 'src', classes)
    private_assets = os.environ.get('SHADOW_CINEMA_ESTATE_RESOURCES')
    assets = Path(private_assets).resolve(strict=True) if private_assets else None
    if assets is not None and not (assets / 'data/shadowrelease/monarchslegacy/residence_tier').is_dir():
        raise ValueError('Cinema estate resources do not contain the catalog')
    make_jar(classes, proj / 'resources', out, assets)

