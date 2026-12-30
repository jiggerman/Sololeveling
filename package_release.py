from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent
JARS = ('shadow_release/shadowrelease-1.1.0.jar',
        'seoul_generation/build/seoulgenfix-0.1.0.jar')


def package(target):
    for jar in JARS:
        with ZipFile(ROOT / jar) as addon:
            if addon.testzip() or 'META-INF/neoforge.mods.toml' not in addon.namelist():
                raise ValueError(jar)
            if any(name.startswith('data/shadowrelease/monarchslegacy/') for name in addon.namelist()):
                raise ValueError('Private Cinema resources detected')
    target.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(target, 'w', ZIP_DEFLATED) as archive:
        for name in ('Install.cmd', 'Install.ps1', 'README.md', 'LICENSE'):
            archive.write(ROOT / name, name)
        for jar in JARS:
            archive.write(ROOT / jar, 'addons/' + Path(jar).name)


if __name__ == '__main__':
    package(ROOT / 'build/SoloLeveling.zip')
