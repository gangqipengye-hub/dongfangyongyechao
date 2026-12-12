"""Repeat the input tests against the exact source bundled in our PadCheck APK."""
import argparse
import io
import os
import subprocess
import tempfile
from pathlib import Path
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]


def run(*args, cwd=None):
    subprocess.run([str(a) for a in args], check=True, cwd=cwd)


def test(args, work):
    sdk = Path(os.environ["ANDROID_HOME"])
    android = sdk / "platforms/android-35/android.jar"
    aapt = sdk / "build-tools" / args.tools / ("aapt2.exe" if os.name == "nt" else "aapt2")
    with ZipFile(args.apk) as apk, ZipFile(io.BytesIO(apk.read("assets/source.zip"))) as sources:
        sources.extractall(work)
    # Only extract the newly added sources. No Winlator download or game files are needed.
    run("git", "apply", "--include=app/src/test/java/com/winlator/inputcontrols/Touhou*Test.java",
        "--include=app/src/main/java/com/winlator/inputcontrols/Touhou*.java",
        "--include=app/src/main/java/com/winlator/widget/TouhouTouchView.java",
        ROOT / "winlator.patch", cwd=work)
    prod = work / "app/src/main/java"
    shared = sorted(prod.rglob("Touhou*.java"))
    if len(shared) != 6:
        raise ValueError("Unexpected number of shared sources")
    for path in shared:
        if path.read_bytes() != (work / "src" / path.relative_to(prod)).read_bytes():
            raise ValueError("APK and patch sources differ for " + path.name)
    print("Matched six shared input files in APK and patch", flush=True)
    out = work / "classes"
    out.mkdir()
    sim = work / "sim"
    sim.mkdir()
    (work / "gen").mkdir()
    run(aapt, "compile", "--dir", work / "res", "-o", work / "res.zip")
    run(aapt, "link", "-I", android, "--manifest", work / "AndroidManifest.xml",
        "--custom-package", "com.winlator", "--java", work / "gen", "-o", work / "res.apk", work / "res.zip")
    cp = os.pathsep.join(map(str, [out, android, args.junit, args.hamcrest]))
    java = ["javac", "-encoding", "UTF-8", "--release", "8", "-cp", cp]
    tests = HERE / "tests"
    run(*java, "-d", out, *sorted((work / "src").rglob("*.java")), *sorted((work / "gen").rglob("*.java")),
        *sorted((work / "app/src/test").rglob("*.java")), tests / "TestLog.java")
    run("java", "-cp", cp, "TestLog", "com.winlator.inputcontrols.TouhouInputTest",
        "com.winlator.inputcontrols.TouhouTouchControlsTest")
    # Android fakes are loaded only in the host-side simulation JVM.
    run(*java, "-d", sim, *sorted((tests / "sim").rglob("*.java")))
    run("java", "-cp", str(sim) + os.pathsep + cp, "TestLog", "com.winlator.inputcontrols.PadBridgeTest")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, default=ROOT / "dist/TH08-PadCheck.apk")
    parser.add_argument("--tools", default="34.0.0")
    parser.add_argument("--junit", type=Path, required=True, help="JUnit 4.13.2 jar")
    parser.add_argument("--hamcrest", type=Path, required=True, help="Hamcrest Core 1.3 jar")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="padtest-") as directory:
        test(args, Path(directory))
