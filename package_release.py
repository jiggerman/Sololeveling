from hashlib import sha256
import argparse
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent
JARS = ('shadow_release/shadowrelease-1.1.0.jar',
        'seoul_generation/build/seoulgenfix-0.1.0.jar',
        'seoul_facades/build/seoulfacades-0.3.1.jar',
        'seoul_traffic/build/seoultraffic-0.1.0.jar',
        'seoul_visuals/build/seoulvisuals-0.1.0.jar')
LOCK = json.loads((ROOT / 'cinema.json').read_text('utf8'))


def package(target):
    assets = {k.removeprefix('assets/'): v for k, v in LOCK['files'].items()
              if k.startswith('assets/')}
    settings = {}
    for name, digest in LOCK['files'].items():
        if name.startswith('settings/'):
            data = (ROOT / 'build/cinema' / name).read_bytes()
            if sha256(data).hexdigest() != digest:
                raise ValueError(name)
            settings[name] = data
    for jar in JARS:
        with ZipFile(ROOT / jar) as addon:
            if addon.testzip() or 'META-INF/neoforge.mods.toml' not in addon.namelist():
                raise ValueError(jar)
            if jar == JARS[0]:
                actual = {n: sha256(addon.read(n)).hexdigest() for n in addon.namelist()
                          if n.startswith('data/shadowrelease/')}
                if actual != assets or len(actual) != 14:
                    raise ValueError('Build ShadowRelease with the approved Cinema catalog')
    target.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(target, 'w', ZIP_DEFLATED) as archive:
        for name in ('Install.cmd', 'Install.ps1', 'README.md', 'LICENSE', 'cinema.json'):
            archive.write(ROOT / name, name)
        for jar in JARS:
            archive.write(ROOT / jar, 'addons/' + Path(jar).name)
        for name, data in settings.items():
            archive.writestr(name, data)


def prepare(source, target):
    """Read only approved resources from an unpacked Cinema release."""
    with ZipFile(source / 'addons' / Path(JARS[0]).name) as addon:
        for name, digest in LOCK['files'].items():
            data = (addon.read(name.removeprefix('assets/')) if name.startswith('assets/')
                    else (source / name).read_bytes())
            if sha256(data).hexdigest() != digest:
                raise ValueError(name)
            dest = target / name
            dest.parent.mkdir(exist_ok=True, parents=True)
            dest.write_bytes(data)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--prepare', action='store_true')
    if parser.parse_args().prepare:
        prepare(ROOT / 'build/input', ROOT / 'build/cinema')
    else:
        package(ROOT / 'build/SoloLeveling.zip')
