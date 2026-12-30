import json
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from package_release import JARS, LOCK, package, prepare


class ReleaseTest(unittest.TestCase):
    def test_synthetic_install(self):
        with TemporaryDirectory() as folder:
            root = Path(folder) / 'Тест 1'
            package(root / 'release.zip')
            with ZipFile(root / 'release.zip') as archive:
                self.assertEqual(set(archive.namelist()), {
                    'README.md', 'LICENSE', 'Install.ps1', 'Install.cmd',
                    'cinema.json', *('addons/' + Path(path).name for path in JARS),
                    *(name for name in LOCK['files'] if name.startswith('settings/'))})
                archive.extractall(root)

            prepare(root, root / 'prepared')
            self.assertEqual(len(list((root / 'prepared').rglob('*.nbt'))), 7)
            game = root / '.minecraft'
            profile = game / 'versions/SoloLeveling-Cinema-1.1.0'
            script = root / 'Install.ps1'

            def install():
                return subprocess.run(
                    ['powershell.exe', '-NoProfile', '-ExecutionPolicy', 'Bypass',
                     '-File', str(script), '-NoLaunch'], env=dict(os.environ, APPDATA=str(root)),
                    input='', text=True, capture_output=True, errors='replace')

            # A pre-existing profile must be left alone, even if incomplete.
            profile.mkdir(parents=True)
            marker = profile / 'marker'
            marker.write_text('keep')
            self.assertEqual(install().returncode, 0)
            self.assertEqual(marker.read_text(), 'keep')
            self.assertEqual(list(profile.iterdir()), [marker])
            marker.unlink()
            profile.rmdir()

            # Exercise the real conversion and publishing logic with local fixtures.
            def lib(name):
                return dict(name=name, downloads=dict(artifact=dict(path='lib.jar')))

            base = dict(id='1.21.1', mainClass='vanilla',
                        arguments=dict(game=['--gameDir', '${game_directory}'],
                                       jvm=[dict(value='flag', rules=[dict(action='allow')])]),
                        libraries=[lib('x:y:1'), lib('a:b:1:natives-windows')])
            neo = dict(id='neoforge-21.1.262', inheritsFrom='1.21.1', mainClass='bootstrap',
                       arguments=dict(game=['--fml.neoForgeVersion', '21.1.262'], jvm=['-p']),
                       libraries=[lib('x:y:2')])
            for data in base, neo:
                path = root / 'fixture/versions' / data['id']
                path.mkdir(parents=True)
                (path / (data['id'] + '.json')).write_text(json.dumps(data))
            (root / 'fixture/versions/1.21.1/1.21.1.jar').write_bytes(b'client')
            client = Path('libraries/net/neoforged/neoforge/21.1.262/neoforge-21.1.262-client.jar')
            (root / 'fixture' / client).parent.mkdir(parents=True)
            (root / 'fixture' / client).write_bytes(b'patched')
            (game / 'libraries').mkdir()
            (game / 'libraries/keep.jar').write_bytes(b'original')
            (root / 'fixture/libraries/keep.jar').write_bytes(b'replacement')

            source = script.read_text()
            # Stand in for Modrinth only. Keep hash checks on the packaged settings.
            fake = r'''
    function Get-VerifiedFile($Url, $Path, $Digest) {
        [IO.File]::WriteAllText($Path, 'fixture')
    }
'''
            source = source.replace('    foreach ($item in $lock.downloads)',
                                    fake + '    foreach ($item in $lock.downloads)')
            before = source.index('    $java =')
            after = source.index('    if (![IO.File]::Exists("$mc')
            stub = r'''
    $mc = "$work\mc"
    Copy-Item -LiteralPath "$PSScriptRoot\fixture" -Destination $mc -Recurse
    [IO.File]::WriteAllText("$profile\mods\monarchslegacy-1.2.0.jar", "fixture")
'''
            failure = r'''
        Confirm-FileHash "$profile\options.txt" 'bad'
'''
            script.write_text(source[:before] + failure + source[after:])
            failed = install()
            self.assertIn('Checksum mismatch', failed.stderr)
            self.assertFalse(profile.exists())
            self.assertFalse(list(game.glob('sl-*')))
            script.write_text(source[:before] + stub + source[after:])
            result = install()
            self.assertEqual(result.returncode, 0, result.stderr)
            output = json.loads((profile / (profile.name + '.json')).read_text('utf-8'))
            self.assertEqual(output['mainClass'], 'bootstrap')
            self.assertEqual(output['arguments']['game'][1]['values'], [str(profile.resolve())])
            self.assertEqual(output['arguments']['jvm'][0]['rules'], [{'action': 'allow'}])
            self.assertEqual([lib['name'] for lib in output['libraries']],
                             ['x:y:2', 'a:b:1:natives-windows'])
            self.assertEqual((game / client).read_bytes(), b'patched')
            self.assertEqual((game / 'libraries/keep.jar').read_bytes(), b'original')
            self.assertEqual(len(list((profile / 'mods').glob('*.jar'))), 17)
            options = (profile / 'options.txt').read_text('utf8').splitlines()
            self.assertIn('lang:ru_ru', options)
            self.assertIn('resourcePacks:["vanilla","mod_resources","file/Monarchs-Legacy-RU-1.2.0.zip"]', options)
            with ZipFile(profile / 'resourcepacks/Monarchs-Legacy-RU-1.2.0.zip') as ru:
                self.assertEqual(len(json.loads(ru.read('assets/monarchslegacy/lang/ru_ru.json'))), 14473)
            self.assertTrue((profile / 'shaderpacks/ComplementaryReimagined_r5.10.1.zip').is_file())
            mts = json.loads((profile / 'config/mtsconfig.json').read_bytes())
            self.assertEqual(mts['general']['joinedPlayers']['value'], [])
            with ZipFile(profile / 'mods/shadowrelease-1.1.0.jar') as addon:
                data = [name for name in addon.namelist() if name.startswith('data/shadowrelease/')]
                self.assertEqual(len(data), 14)
                self.assertEqual(len({Path(name).stem for name in data}), 7)
            self.assertFalse(list(game.glob('sl-*')))
