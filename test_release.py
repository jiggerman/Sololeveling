import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from package_release import package


class ReleaseTest(unittest.TestCase):
    def test_synthetic_install(self):
        with TemporaryDirectory() as folder:
            root = Path(folder) / 'Тест 1'
            package(root / 'release.zip')
            with ZipFile(root / 'release.zip') as archive:
                self.assertEqual(set(archive.namelist()), {
                    'README.md', 'LICENSE', 'Install.ps1', 'Install.cmd',
                    'addons/shadowrelease-1.1.0.jar', 'addons/seoulgenfix-0.1.0.jar'})
                archive.extractall(root)
            mod = root / 'monarchslegacy-1.2.0.jar'
            mod.write_bytes(b'wrong')

            def install(answer='n'):
                return subprocess.run(
                    ['powershell.exe', '-NoProfile', '-ExecutionPolicy', 'Bypass',
                     '-File', str(root / 'Install.ps1')], env=dict(os.environ, APPDATA=str(root)),
                    input=answer + '\n', text=True, capture_output=True, errors='replace')

            self.assertNotEqual(install().returncode, 0)
            self.assertFalse((root / 'mods').exists())
            # Replace only the expected digest in the temporary installer.
            import hashlib
            import re
            script = root / 'Install.ps1'
            script.write_text(re.sub('[A-F0-9]{64}', hashlib.sha256(mod.read_bytes()).hexdigest(),
                                     script.read_text()))
            profile = root / '.minecraft/versions/SoloLeveling'
            profile.mkdir(parents=True)
            (profile / 'SoloLeveling.json').write_text(
                '{"arguments":{"game":["--fml.neoForgeVersion","21.1.262","--fml.mcVersion","1.21.1"]}}')
            result = install('y')
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual(len(list((profile / 'mods').glob('*.jar'))), 3)
            installed = profile / 'mods' / mod.name
            installed.write_bytes(b'keep')
            self.assertEqual(install('y').returncode, 0)
            self.assertEqual(installed.read_bytes(), b'keep')
            self.assertEqual((root / 'mods' / mod.name).read_bytes(), b'wrong')
            self.assertNotEqual(install().returncode, 0)
