"""Build the SDK-only Android front end and sign it with a persistent local development key."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

root = Path(__file__).resolve().parent
project = root.parent
args = argparse.ArgumentParser()
args.add_argument('--lib', type=Path, required=True)
args.add_argument('--out', type=Path, required=True)
args.add_argument('--key', type=Path, required=True)
args.add_argument('--personal',type=Path,help='private build with the owner’s game files')
args.add_argument('--title',type=Path,help='private folder of the extracted title assets')
options = args.parse_args()
sdk = Path(os.environ['ANDROID_HOME'])
tools = sdk / 'build-tools' / '36.0.0'
jar = sdk / 'platforms' / 'android-36' / 'android.jar'
java = Path(os.environ['JAVA_HOME']) / 'bin'
version = 'com.zun.th08.touch'


def run(*parts):
    subprocess.run([str(p) for p in parts], check=True)


def android_tool(name, *parts):
    # Invoke the SDK's Java entry points directly so paths with spaces are handled consistently.
    run(java / 'java.exe', '-Xmx2g', '-cp', tools / 'lib' / (name + '.jar'),
        'com.android.tools.r8.D8' if name == 'd8' else 'com.android.apksigner.ApkSignerTool', *parts)


if not options.lib.is_file():
    raise FileNotFoundError(options.lib)
options.key.parent.mkdir(parents=True, exist_ok=True)
if not options.key.exists():
    run(java / 'keytool.exe', '-genkeypair', '-keystore', options.key,
        '-storepass', 'android', '-keypass', 'android', '-alias', 'th08debug',
        '-keyalg', 'RSA', '-keysize', '3072', '-validity', '10000', '-dname', 'CN=Touch Local')
options.out.parent.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory(dir=project / '.build', prefix='android-') as build:
    build = Path(build)
    classes = build / 'classes'
    classes.mkdir()
    aapt = tools / 'aapt2.exe'
    resource_dir = root / 'res'
    if options.personal:
        resource_dir = build / 'res'
        shutil.copytree(root / 'res',resource_dir)
        if not options.title:
            raise ValueError('--title is required for personal builds')
        if (options.title / 'icon.png').is_file():
            shutil.copyfile(options.title / 'icon.png', resource_dir / 'drawable' / 'original_icon.png')
            (resource_dir / 'drawable' / 'moon.xml').unlink()
    run(aapt, 'compile', '--dir', resource_dir, '-o', build / 'resources.zip')
    unsigned = build / 'base.apk'
    manifest = (root / 'AndroidManifest.xml').read_text(encoding='utf8')
    if options.personal and (options.title / 'icon.png').is_file():
        manifest = manifest.replace('@drawable/moon','@drawable/original_icon')
    (build / 'AndroidManifest.xml').write_text(manifest, encoding='utf8')
    run(aapt, 'link', '-I', jar, '--manifest', build / 'AndroidManifest.xml',
        '-o', unsigned, build / 'resources.zip')
    run(java / 'javac.exe', '-encoding', 'UTF-8', '--release', '11', '-classpath', jar,
        '-d', classes, *sorted((root / 'src').rglob('*.java')))
    android_tool('d8', '--release', '--lib', jar, '--min-api', '26', '--output', build,
                 *sorted(classes.rglob('*.class')))
    with zipfile.ZipFile(unsigned, 'a') as app:
        app.write(options.lib, 'lib/arm64-v8a/libth08.so', zipfile.ZIP_STORED)
        app.write(build / 'classes.dex', 'classes.dex', zipfile.ZIP_DEFLATED)
        if options.personal:
            # Never include score.dat, settings, replays, DLLs or the Windows executable.
            for item in ('th08.dat','thbgm.dat'):
                app.write(options.personal / item,'assets/' + item,zipfile.ZIP_STORED)
            for item in ('title00.png','select00.png','layer0.png','layer1.png','se_select00.wav','se_cancel00.wav','se_ok00.wav'):
                app.write(options.title / item,'assets/title/' + item,zipfile.ZIP_STORED)
    aligned = build / 'aligned.apk'
    run(tools / 'zipalign.exe', '-P', '16', '-f', '4', unsigned, aligned)
    signed = build / 'signed.apk'
    android_tool('apksigner', 'sign', '--ks', options.key, '--ks-key-alias', 'th08debug',
                 '--ks-pass', 'pass:android', '--key-pass', 'pass:android',
                 '--v4-signing-enabled', 'false', '--out', signed, aligned)
    run(tools / 'zipalign.exe', '-c', '-P', '16', '4', signed)
    android_tool('apksigner', 'verify', signed)
    shutil.copyfile(signed, options.out)
print(f'{version}  {options.out}  {options.out.stat().st_size} bytes')
