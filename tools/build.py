from pathlib import Path
from zipfile import ZipFile, ZIP_STORED
import hashlib
import os
import subprocess

root = Path.cwd()
work = root / "work"
project = root / "outputs/intMEDroid14/app/src/main"
stage = work / "v14-build"
stage.mkdir(exist_ok=True)
java = next((work / "jdk21").glob("jdk-*")) / "bin"
os.environ["JAVA_HOME"] = str(java.parent)
android = work / "android/platforms/android-35/android.jar"
tools = work / "android/build-tools/35.0.0"
classes = stage / "classes"
classes.mkdir(exist_ok=True)

def run(*args):
    subprocess.run([str(a) for a in args], check=True)

manifest = stage / "AndroidManifest.xml"
manifest.write_text((project / "AndroidManifest.xml").read_text(encoding="utf-8").replace("<manifest ", '<manifest package="app.intmedroid" '), encoding="utf-8")
jars = []

run(java / "javac.exe", "--release", "8", "-encoding", "UTF-8", "-cp", os.pathsep.join(map(str, [android, *jars])), "-d", classes, *project.glob("java/**/*.java"))
dex = stage / "dex.zip"
run(java / "java.exe", "-Xmx1024m", "-cp", work / "r8.jar", "com.android.tools.r8.D8", "--lib", android, "--min-api", 24, "--output", dex, *classes.rglob("*.class"), *jars)
package = stage / "unsigned.apk"
run(tools / "aapt2.exe","compile","--dir",project / "res","-o",stage / "res.zip")
run(tools / "aapt2.exe", "link",stage / "res.zip", "-I", android, "--manifest", manifest, "--min-sdk-version", 28, "--target-sdk-version", 34, "--version-code", 15, "--version-name", "14.0", "-o", package)
with ZipFile(package, "a", compression=ZIP_STORED) as apk:
    for asset in sorted((project/"assets").iterdir()):
        apk.write(asset,"assets/"+asset.name,compresslevel=1,compress_type=8 if asset.suffix in {".db",".tsv",".txt"} else ZIP_STORED)
    with ZipFile(dex) as data:
        for name in data.namelist():
            if name.endswith(".dex"):
                apk.writestr(name, data.read(name))
    for library in sorted((project/"jniLibs").glob("*/*.so")):
        apk.write(library,"lib/"+library.parent.name+"/"+library.name)
aligned = stage / "aligned.apk"
run(tools / "zipalign.exe", "-P", 16, "-f", 4, package, aligned)
key = work / "intmedroid-debug.keystore"
if not key.exists():
    run(java / "keytool.exe", "-genkeypair", "-keystore", key, "-storepass", "android", "-keypass", "android", "-alias", "androiddebugkey", "-dname", "CN=Android Debug,O=Android,C=US", "-keyalg", "RSA", "-keysize", 2048, "-validity", 10000)
apk = root / "outputs/intMEDroid-14.0.apk"
run(java / "java.exe", "-jar", tools / "lib/apksigner.jar", "sign", "--v4-signing-enabled", "false", "--ks", key, "--ks-pass", "pass:android", "--out", apk, aligned)
run(java / "java.exe", "-jar", tools / "lib/apksigner.jar", "verify", "--verbose", apk)
run(tools / "aapt.exe", "dump", "badging", apk)





