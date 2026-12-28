import os, shutil, subprocess, zipfile

ROOT = r"c:\Users\zxc\Desktop\刷機"
PARKER = os.path.join(ROOT, "PenCheck", "Parker")
JDK_BIN = os.path.join(PARKER, "jdk-17.0.21.1+2", "bin")
JAVAC = os.path.join(JDK_BIN, "javac.exe")
JAVA = os.path.join(JDK_BIN, "java.exe")
ANDROID_JAR = os.path.join(PARKER, "android-35", "android.jar")
AAPT2 = os.path.join(PARKER, "android-15", "aapt2.exe")
D8_JAR = os.path.join(PARKER, "android-15", "lib", "d8.jar")
ZIPALIGN = os.path.join(PARKER, "android-15", "zipalign.exe")
APKSIGNER_JAR = os.path.join(PARKER, "android-15", "lib", "apksigner.jar")
KEYSTORE = os.path.join(PARKER, "Global", "ink.jks")
STOREPASS = open(os.path.join(PARKER, "Global", "pw.txt"), encoding="utf-8").read().strip()

SRC_DIR = os.path.join(ROOT, "WeatherLite")
BUILD = r"C:\Users\zxc\.gemini\antigravity\brain\c49ab0f6-7c7d-4100-bbd9-ddaf92afd178\scratch\weatherlite_build"
if os.path.exists(BUILD):
    shutil.rmtree(BUILD)
os.makedirs(BUILD)

def run(cmd):
    print(">>", " ".join(cmd))
    r = subprocess.run(cmd, capture_output=True)
    out = r.stdout.decode("utf-8", "replace").strip()
    err = r.stderr.decode("utf-8", "replace").strip()
    if out: print(out)
    if err: print(err)
    if r.returncode != 0:
        raise RuntimeError(f"Command failed ({r.returncode}): {cmd[0]}")

# Copy resources and manifest to ASCII path for aapt2
ascii_jar = os.path.join(BUILD, "android.jar")
ascii_manifest = os.path.join(BUILD, "AndroidManifest.xml")
ascii_res = os.path.join(BUILD, "res")
shutil.copy2(ANDROID_JAR, ascii_jar)
shutil.copy2(os.path.join(SRC_DIR, "AndroidManifest.xml"), ascii_manifest)
shutil.copytree(os.path.join(SRC_DIR, "res"), ascii_res)

# 1. Compile resources with aapt2
compiled_zip = os.path.join(BUILD, "res.zip")
run([AAPT2, "compile", "--dir", ascii_res, "-o", compiled_zip])

gen_dir = os.path.join(BUILD, "gen")
os.makedirs(gen_dir)
raw_apk = os.path.join(BUILD, "raw.apk")
run([AAPT2, "link", "-I", ascii_jar, "--manifest", ascii_manifest,
     "--java", gen_dir, "-o", raw_apk, compiled_zip])

# 2. Compile Java sources + generated R.java
cls_dir = os.path.join(BUILD, "cls")
dex_dir = os.path.join(BUILD, "dex")
os.makedirs(cls_dir); os.makedirs(dex_dir)

java_files = []
for base in [os.path.join(SRC_DIR, "src"), gen_dir]:
    for dp, _, fns in os.walk(base):
        for fn in fns:
            if fn.endswith(".java"):
                java_files.append(os.path.join(dp, fn))

run([JAVAC, "--release", "11", "-encoding", "UTF-8", "-cp", ascii_jar, "-d", cls_dir] + java_files)

class_files = [os.path.join(dp, fn) for dp, _, fns in os.walk(cls_dir) for fn in fns if fn.endswith(".class")]
run([JAVA, "-cp", D8_JAR, "com.android.tools.r8.D8", "--min-api", "31", "--lib", ascii_jar, "--output", dex_dir] + class_files)

# 3. Package, zipalign, sign
with zipfile.ZipFile(raw_apk, "a", compression=zipfile.ZIP_DEFLATED) as zf:
    zf.write(os.path.join(dex_dir, "classes.dex"), "classes.dex")

aligned_apk = os.path.join(BUILD, "aligned.apk")
signed_apk = os.path.join(ROOT, "WeatherLite-v1.0.apk")
run([ZIPALIGN, "-p", "-f", "4", raw_apk, aligned_apk])
run([JAVA, "-jar", APKSIGNER_JAR, "sign",
     "--ks", KEYSTORE, "--ks-key-alias", "ink",
     "--ks-pass", "pass:" + STOREPASS, "--key-pass", "pass:" + STOREPASS,
     "--out", signed_apk, aligned_apk])
run([JAVA, "-jar", APKSIGNER_JAR, "verify", "--print-certs", signed_apk])
shutil.copy2(signed_apk, os.path.join(SRC_DIR, "WeatherLite-v1.0.apk"))
print(f"\nBuilt signed APK: {signed_apk} ({os.path.getsize(signed_apk)} bytes)")
