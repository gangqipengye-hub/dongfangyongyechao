"""Build just the Android pad monitor with SDK tools, no Maven or Android Gradle Plugin."""
import argparse
import os
import re
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as XML
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
UPSTREAM = "f8a211ce7fd776de9a2642b45d166016876eaa86"


def run(*args):
    subprocess.run([str(a) for a in args], check=True)


def controller_slice(file):
    # Compile the original recognition/mapping methods verbatim. The rest of the
    # Winlator controller class depends on Wine, vibration, JSON and AndroidX.
    text = file.read_text(encoding="utf-8")
    parts = ["// From brunodev85/winlator-app " + UPSTREAM + " (LGPL-2.1)",
             "package com.winlator.inputcontrols;",
             "import android.view.InputDevice;\nimport android.view.KeyEvent;\nimport android.view.MotionEvent;",
             "public class ExternalController {"]
    constants = re.findall(r"^    public static final byte IDX_BUTTON_.*?;", text, re.M)
    if len(constants) != 12:
        raise ValueError("Unexpected Winlator controller constants")
    parts.extend(constants)
    for signature in ("boolean isGameController", "boolean isJoystickDevice", "int getButtonIdxByKeyCode"):
        start = text.index("    public static " + signature + "(")
        stop = text.index("\n    }", start)
        parts.append(text[start:stop+6])
    return "\n".join(parts + ["}", ""])


def stage(win, work):
    raw = win / "app/src/main"
    source = raw / "java/com/winlator"
    dest = work / "src/com/winlator"
    for name in ("inputcontrols/TouhouGamepad.java", "inputcontrols/TouhouInput.java",
                 "inputcontrols/TouhouPadDialog.java", "inputcontrols/TouhouMotionFile.java",
                 "inputcontrols/TouhouTouchControls.java", "widget/TouhouTouchView.java",
                 "xserver/XKeycode.java"):
        (dest / name).parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source / name, dest / name)
    path = Path("inputcontrols/ExternalController.java")
    (dest / path).write_text(controller_slice(source / path), encoding="utf-8")
    shutil.copyfile(HERE / "PadCheckActivity.java", dest / "inputcontrols/PadCheckActivity.java")
    shutil.copytree(HERE / "res", work / "res")
    strings = work / "res/values"
    shutil.copyfile(raw / "res/values/th08_gamepad.xml", strings / "th08_gamepad.xml")
    labels = XML.Element("resources")
    for item in XML.parse(raw / "res/values/strings.xml").getroot():
        if item.get("name") in ("th08_focus", "th08_playing_mode", "th08_play_mode", "th08_touchpad"):
            labels.append(item)
    if len(labels) != 4:
        raise ValueError("Expected four TH08 touch controls")
    XML.ElementTree(labels).write(strings / "touch.xml", encoding="utf-8")
    shutil.copyfile(HERE / "AndroidManifest.xml", work / "AndroidManifest.xml")
    shutil.copyfile(ROOT / "LICENSE", work / "LICENSE")
    shutil.copyfile(HERE / "build.py", work / "build.py")


def build(args, work):
    sdk = Path(os.environ["ANDROID_HOME"])
    bt = sdk / "build-tools" / args.tools
    jar = sdk / "platforms/android-35/android.jar"
    if not jar.exists() or not bt.is_dir():
        raise SystemExit("Check ANDROID_HOME and the requested build-tools version")
    exe = ".exe" if os.name == "nt" else ""
    script = ".bat" if os.name == "nt" else ""
    if args.staged:
        for path in ("src", "res"):
            shutil.copytree(HERE / path, work / path)
        for path in ("AndroidManifest.xml", "LICENSE", "build.py"):
            shutil.copyfile(HERE / path, work / path)
    else:
        stage(args.winlator.resolve(), work)
    for part in ("assets", "generated", "classes", "dex"):
        (work / part).mkdir()
    with ZipFile(work / "assets/source.zip", "w", ZIP_DEFLATED) as z:
        for name in ("LICENSE", "build.py", "AndroidManifest.xml"):
            z.write(work / name, name)
        for part in ("src", "res"):
            for item in sorted((work / part).rglob("*")):
                if item.is_file():
                    z.write(item, item.relative_to(work))
    aapt = bt / ("aapt2" + exe)
    run(aapt, "compile", "--dir", work / "res", "-o", work / "res.zip")
    run(aapt, "link", "-I", jar, "--manifest", work / "AndroidManifest.xml",
        "--custom-package", "com.winlator", "--java", work / "generated", "-A", work / "assets",
        "-o", work / "raw.apk", work / "res.zip")
    files = sorted((work / "src").rglob("*.java")) + sorted((work / "generated").rglob("*.java"))
    run("javac", "-encoding", "UTF-8", "--release", "8", "-cp", jar, "-d", work / "classes", *files)
    run("jar", "cf", work / "classes.jar", "-C", work / "classes", ".")
    run(bt / ("d8" + script), "--min-api", 26, "--lib", jar, "--output", work / "dex", work / "classes.jar")
    with ZipFile(work / "raw.apk", "a", ZIP_DEFLATED) as z:
        z.write(work / "dex/classes.dex", "classes.dex")
    run(bt / ("zipalign" + exe), "-f", "4", work / "raw.apk", work / "aligned.apk")
    key = args.keystore or work / "test.jks"
    if not key.exists():
        key.parent.mkdir(parents=True, exist_ok=True)
        run("keytool", "-genkeypair", "-keystore", key, "-storepass", "android", "-keypass", "android",
            "-alias", "padcheck", "-keyalg", "RSA", "-keysize", "2048", "-validity", "3650",
            "-dname", "CN=TH08 PadCheck Test,O=Local Android Test")
    signer = bt / ("apksigner" + script)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    run(signer, "sign", "--ks", key, "--ks-key-alias", "padcheck", "--ks-pass", "pass:android",
        "--v4-signing-enabled", "false", "--out", args.output, work / "aligned.apk")
    run(signer, "verify", "--verbose", "--print-certs", args.output)
    run(bt / ("zipalign" + exe), "-c", "4", args.output)
    print("PadCheck only:", args.output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--winlator", type=Path, default=ROOT / ".build/winlator-app")
    parser.add_argument("--tools", default="34.0.0")
    parser.add_argument("--staged", action="store_true", help="Rebuild from extracted assets/source.zip")
    parser.add_argument("--output", type=Path, default=Path("TH08-PadCheck.apk"))
    parser.add_argument("--keystore", type=Path, help="Dedicated local test key only. Default is ephemeral.")
    options = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="padcheck-") as tmp:
        build(options, Path(tmp))
