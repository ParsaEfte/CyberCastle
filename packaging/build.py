#!/usr/bin/env python3
"""Build a self-contained desktop package on its target OS and architecture."""
import argparse
import hashlib
import os
from pathlib import Path
import platform
import re
import shutil
import struct
import subprocess
import tarfile
import tempfile
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
POM = ET.parse(ROOT / "pom.xml").getroot()
VERSION = POM.findtext("{*}version")
INPUT = ROOT / "target/desktop-input"
MAIN_JAR = f"tank3d-{VERSION}.jar"
HOST = platform.system()
ARCH = {"arm64": "arm64", "aarch64": "arm64", "x86_64": "x64", "AMD64": "x64"}.get(platform.machine())
MODULES = "java.se,jdk.unsupported,jdk.crypto.ec,jdk.zipfs,jdk.localedata"
RUNTIME_ENV = ("JAVA_HOME", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH")


def run(*arguments, **kwargs):
    return subprocess.run([str(arg) for arg in arguments], check=True, **kwargs)


def jdk_tool(name):
    exe = name + (".exe" if HOST == "Windows" else "")
    return Path(os.environ["JAVA_HOME"]) / "bin" / exe


def prepare_input(destination):
    destination.mkdir()
    lib = destination / "lib"
    shutil.copy2(INPUT / MAIN_JAR, destination)
    shutil.copytree(INPUT / "lib", lib)
    with zipfile.ZipFile(destination / MAIN_JAR) as jar:
        entries = set(jar.namelist())
        missing = [str(path) for path in (ROOT / "src/main/resources").rglob("*")
                   if path.is_file() and not path.name.startswith(".")
                   and path.relative_to(ROOT / "src/main/resources").as_posix() not in entries]
        if missing or jar.read("cybercastle-build.properties").decode().strip() != f"version={VERSION}":
            raise ValueError(f"Stale or incomplete game JAR: {missing}")
    native = {"Windows": "windows", "Darwin": "macos", "Linux": "linux"}[HOST]
    if ARCH == "arm64":
        native += "-arm64"
    for module in ("lwjgl", "lwjgl-glfw", "lwjgl-jemalloc", "lwjgl-openal", "lwjgl-opengl"):
        if not list(lib.glob(f"{module}-[0-9]*-natives-{native}.jar")):
            raise ValueError(f"Missing native library {module} for {native}")
    notices = destination / "licenses"
    notices.mkdir()
    shutil.copy2(ROOT / "packaging/THIRD_PARTY_NOTICES.md", notices)
    for dependency in lib.glob("*.jar"):
        with zipfile.ZipFile(dependency) as jar:
            for entry in jar.namelist():
                if entry.endswith("/") or not re.match(r"(LICENSE|NOTICE|COPYING|COPYRIGHT)([._-]|$)", Path(entry).name, re.I):
                    continue
                target = notices / dependency.stem / entry.replace("/", "_")
                target.parent.mkdir(exist_ok=True)
                target.write_bytes(jar.read(entry))
    for path in (ROOT / "packaging/licenses").glob("*"):
        shutil.copy2(path, notices)


def launcher(root):
    if HOST == "Darwin":
        return root / "Contents/MacOS/Cyber Castle"
    if HOST == "Windows":
        return root / "Cyber Castle.exe"
    return root / "bin/CyberCastle"


def verify_launch(command, work, start=False, extra_env=None):
    report = work / "smoke-result.txt"
    report.unlink(missing_ok=True)
    environment = {k: v for k, v in os.environ.items() if k not in RUNTIME_ENV}
    environment["CYBERCASTLE_SMOKE_REPORT"] = str(report)
    if extra_env:
        environment.update(extra_env)
    run(*command, "--verify-startup" if start else "--verify-runtime", env=environment, cwd=work, timeout=100)
    result = report.read_text(encoding="utf-8").strip()
    state, machine, vm, vendor = result.split(" | ")
    expected = "STARTUP" if start else "RUNTIME"
    if state != f"{expected} {VERSION}" or machine not in (
            ("aarch64", "arm64") if ARCH == "arm64" else ("amd64", "x86_64")) or not vm.startswith("21."):
        raise ValueError(f"Unexpected launcher report: {result}")
    print(f"{Path(command[0]).name}: {result}", flush=True)


def packaged_file(folder, suffix, destination):
    matches = list(folder.glob(f"*{suffix}"))
    if len(matches) != 1 or matches[0].stat().st_size == 0:
        raise ValueError(f"Expected one nonempty {suffix} in {folder}, got {matches}")
    shutil.copy2(matches[0], destination)
    return destination


def mac_package(app, work, prefix, output, graphical):
    packages = work / "dmg"
    run(jdk_tool("jpackage"), "--type", "dmg", "--name", "Cyber Castle", "--app-version", VERSION,
        "--app-image", app, "--icon", ROOT / "packaging/icons/CyberCastle.icns", "--dest", packages)
    dmg = packaged_file(packages, ".dmg", output / f"{prefix}.dmg")
    mount = work / "mounted package"
    mount.mkdir()
    run("hdiutil", "attach", "-readonly", "-nobrowse", "-mountpoint", mount, dmg)
    try:
        staged = work / "Installed Cyber Castle é" / app.name
        staged.parent.mkdir()
        run("ditto", mount / app.name, staged)
        plist = staged / "Contents/Info.plist"
        import plistlib
        if plistlib.loads(plist.read_bytes()).get("CFBundleShortVersionString") != VERSION:
            raise ValueError("Invalid macOS bundle version")
        verify_launch([launcher(staged)], work, graphical)
    finally:
        run("hdiutil", "detach", mount)
    return [dmg]


def windows_package(app, work, prefix, output, graphical):
    packages = work / "installer"
    intermediate = work / "windows-build"
    run(jdk_tool("jpackage"), "--type", "exe", "--name", "Cyber Castle", "--app-version", VERSION,
        "--app-image", app, "--icon", ROOT / "packaging/icons/CyberCastle.ico", "--dest", packages,
        "--temp", intermediate,
        "--win-menu", "--win-menu-group", "Cyber Castle", "--win-shortcut-prompt", "--win-dir-chooser",
        "--win-per-user-install", "--win-upgrade-uuid", "6e6081b9-2cf3-4f66-87fb-e303155f088e")
    installer = packaged_file(packages, ".exe", output / f"{prefix}.exe")
    with installer.open("rb") as stream:
        if stream.read(2) != b"MZ":
            raise ValueError("Invalid Windows installer header")
        stream.seek(60)
        stream.seek(struct.unpack("<I", stream.read(4))[0])
        if stream.read(6) != b"PE\0\0\x64\x86":
            raise ValueError("Windows installer is not x64")
    installed = work / "Installed Cyber Castle é"
    payloads = list(intermediate.rglob("*.msi"))
    if len(payloads) != 1:
        raise ValueError(f"Unable to identify Windows installer payload: {payloads}")
    run("msiexec.exe", "/a", payloads[0], "/qn", f"TARGETDIR={installed}", timeout=150)
    launchers = list(installed.rglob("Cyber Castle.exe"))
    if len(launchers) != 1:
        raise ValueError(f"Unable to identify Windows MSI launcher: {launchers}")
    verify_launch(launchers, work, graphical)
    return [installer]


def linux_package(app, work, prefix, output, graphical, tool):
    packages = work / "deb"
    run(jdk_tool("jpackage"), "--type", "deb", "--name", "CyberCastle", "--app-version", VERSION,
        "--app-image", app, "--icon", ROOT / "packaging/icons/CyberCastle.png", "--dest", packages,
        "--linux-package-name", "cybercastle", "--linux-shortcut", "--linux-app-category", "Game",
        "--linux-package-deps", "libgl1, libx11-6, libxrandr2, libxi6, libxcursor1, libxxf86vm1, libxinerama1, libasound2",
        "--install-dir", "/opt")
    deb = packaged_file(packages, ".deb", output / f"{prefix}.deb")
    for key, values in (("Package", ("cybercastle",)), ("Architecture", ("amd64",)),
                        ("Version", (VERSION, f"{VERSION}-1"))):
        field = subprocess.check_output(["dpkg-deb", "-f", deb, key], text=True).strip()
        if field not in values:
            raise ValueError(f"Unexpected DEB {key}: {field}")
    extracted = work / "Installed Cyber Castle é"
    run("dpkg-deb", "-x", deb, extracted)
    launchers = list((extracted / "opt").glob("*/bin/CyberCastle"))
    if len(launchers) != 1:
        raise ValueError(f"Unable to identify DEB launcher: {launchers}")
    verify_launch(launchers, work, graphical)
    if tool is not None:
        appdir = work / "CyberCastle.AppDir"
        shutil.copytree(app, appdir / "usr/lib/CyberCastle")
        shutil.copy2(ROOT / "packaging/icons/CyberCastle.png", appdir / "CyberCastle.png")
        shutil.copy2(appdir / "CyberCastle.png", appdir / ".DirIcon")
        (appdir / "CyberCastle.desktop").write_text(
            "[Desktop Entry]\nType=Application\nName=Cyber Castle\nExec=CyberCastle\n"
            "Icon=CyberCastle\nCategories=Game;ActionGame;\nTerminal=false\n", encoding="utf-8")
        apprun = appdir / "AppRun"
        apprun.write_text('#!/bin/sh\nroot=$(dirname "$(readlink -f "$0")")\n'
                          'exec "$root/usr/lib/CyberCastle/bin/CyberCastle" "$@"\n', encoding="utf-8")
        apprun.chmod(0o755)
        portable = output / f"{prefix}.AppImage"
        run(tool, appdir, portable, env={**os.environ, "ARCH": "x86_64", "APPIMAGE_EXTRACT_AND_RUN": "1"})
        portable.chmod(0o755)
        verify_launch([portable], work, graphical, {"APPIMAGE_EXTRACT_AND_RUN": "1"})
    else:
        portable = output / f"{prefix}.tar.gz"
        with tarfile.open(portable, "w:gz") as archive:
            archive.add(app, arcname=app.name)
        unpack = work / "portable extracted"
        unpack.mkdir()
        run("tar", "-xzf", portable, "-C", unpack)
        verify_launch([launcher(unpack / app.name)], work, graphical)
    return [deb, portable]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--target", required=True, choices=["Windows-x64", "macOS-arm64", "macOS-x64", "Linux-x64"])
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--graphical", action="store_true", help="Require a rendered menu and clean shutdown")
    parser.add_argument("--appimagetool", type=Path, help="Verified upstream tool. Linux defaults to tar.gz without it.")
    args = parser.parse_args()
    target = f"{ {'Darwin': 'macOS'}.get(HOST, HOST) }-{ARCH}"
    if args.target != target:
        parser.error(f"Cannot build {args.target} on {target}")
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    prefix = f"CyberCastle-{VERSION}-{target}"
    with tempfile.TemporaryDirectory(prefix="cc-") as directory:
        work = Path(directory).resolve()
        source = work / "input"
        prepare_input(source)
        runtime = work / "runtime"
        run(jdk_tool("jlink"), "--add-modules", MODULES, "--output", runtime,
            "--strip-debug", "--no-man-pages", "--no-header-files")
        java = runtime / "bin" / ("java.exe" if HOST == "Windows" else "java")
        modules = subprocess.check_output([java, "--list-modules"], text=True)
        for module in ("java.desktop", "java.logging", "java.management", "jdk.unsupported"):
            if not re.search(rf"^{re.escape(module)}@21", modules, re.M):
                raise ValueError(f"Bundled runtime is missing Java 21 module {module}")
        if not (runtime / "legal/java.base/LICENSE").is_file():
            raise ValueError("Bundled runtime has no java.base license")
        options = ["--java-options", "--enable-native-access=ALL-UNNAMED"]
        if HOST == "Darwin":
            options += ["--java-options", "-XstartOnFirstThread", "--mac-package-name", "Cyber Castle",
                        "--mac-package-identifier", "io.github.parsaefte.cybercastle"]
        name = "CyberCastle" if HOST == "Linux" else "Cyber Castle"
        icon = {"Linux": "png", "Windows": "ico", "Darwin": "icns"}[HOST]
        images = work / "images"
        run(jdk_tool("jpackage"), "--type", "app-image", "--input", source, "--main-jar", MAIN_JAR,
            "--name", name, "--app-version", VERSION, "--vendor", "Cyber Castle",
            "--description", "First-person tank action RPG", "--dest", images, "--runtime-image", runtime,
            "--icon", ROOT / f"packaging/icons/CyberCastle.{icon}", *options)
        app = images / (name + ".app" if HOST == "Darwin" else name)
        verify_launch([launcher(app)], work)
        if HOST == "Darwin":
            artifacts = mac_package(app, work, prefix, output, args.graphical)
        elif HOST == "Windows":
            artifacts = windows_package(app, work, prefix, output, args.graphical)
        else:
            tool = args.appimagetool.resolve() if args.appimagetool else None
            artifacts = linux_package(app, work, prefix, output, args.graphical, tool)
        with (output / "SHA256SUMS.txt").open("w", encoding="ascii", newline="\n") as checksums:
            for artifact in sorted(artifacts):
                with artifact.open("rb") as stream:
                    digest = hashlib.file_digest(stream, "sha256").hexdigest()
                print(f"{digest}  {artifact.name}", file=checksums)
                print(f"{artifact.name}: {artifact.stat().st_size} bytes, SHA-256 {digest}", flush=True)


if __name__ == "__main__":
    main()
