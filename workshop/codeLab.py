"""Lets the inventor read Minecraft's own code, and compiles and checks the code it writes.

The first time, this downloads Minecraft's server from Mojang and turns it into readable code. That takes a minute or
two and about 250 MB of disk space. It uses the Java that comes with Minecraft."""

import base64
import hashlib
import os
import re
import shutil
import ssl
import subprocess
import sys
import tempfile
import urllib.request
import zipfile
from pathlib import Path

import truststore

minecraftVersion = "26.4.1"
neededJavaVersion = 25
mavenAddress = "https://repo1.maven.org/maven2/"
# Each download is only used if it has exactly the expected fingerprint.
downloads = {
    "server.jar": (
        "https://piston-data.mojang.com/v1/objects/20079a472e74225dc17f924ae69eb7710b372f58/server.jar",
        "sha1", "20079a472e74225dc17f924ae69eb7710b372f58",
    ),
    "vineflower.jar": (
        mavenAddress + "org/vineflower/vineflower/1.12.0/vineflower-1.12.0.jar",
        "sha256", "1dfcfe974395734fa467ce620661c7623d05ba83670de0529b1fbd63ff548b9d",
    ),
    "asm.jar": (
        mavenAddress + "org/ow2/asm/asm/9.11.1/asm-9.11.1.jar",
        "sha256", "ae4e6e10d59d0a1500317764b21881ad883f8550e33c66e6142f7032c6fb566c",
    ),
    "asm-tree.jar": (
        mavenAddress + "org/ow2/asm/asm-tree/9.11.1/asm-tree-9.11.1.jar",
        "sha256", "2b15c3c1b288a9fad3bb2cd6d988ba9521554914ed1f2a2029141fa3f483154a",
    ),
    "asm-commons.jar": (
        mavenAddress + "org/ow2/asm/asm-commons/9.11.1/asm-commons-9.11.1.jar",
        "sha256", "6a5095ec53726156a78b2cd2efd45bc4e877754eca7c234f61224a53d6bfa661",
    ),
}

repositoryFolder = Path(__file__).resolve().parent.parent
modFile = repositoryFolder / "download" / "inventionmod-0.1.0.jar"
modSourceFolder = repositoryFolder / "mod" / "src" / "main" / "java"
# The parts of the mod that an invention's code can use.
readableModFiles = [
    "inventionmod/code/InventionCode.java",
    "inventionmod/code/InventionEvent.java",
    "inventionmod/code/HookCall.java",
    "inventionmod/code/Before.java",
    "inventionmod/code/After.java",
    "inventionmod/entity/InventedEntity.java",
    "inventionmod/block/InventedBlockEntity.java",
    "inventionmod/window/WindowContent.java",
    "inventionmod/window/WindowElement.java",
]

highestMatchCount = 60
highestLineCount = 400
longestLine = 240
longestCompileSeconds = 60


class CodeLabProblem(Exception):
    pass


def listJavaFolders():
    """The places where a suitable Java can be, starting with the one that Minecraft brings along."""
    home = Path.home()
    runtimeFolders = [
        home / "Library" / "Application Support" / "minecraft" / "runtime",
        home / ".minecraft" / "runtime",
        Path(os.environ.get("APPDATA", home)) / ".minecraft" / "runtime",
        Path(os.environ.get("LOCALAPPDATA", home)) / "Packages" / "Microsoft.4297127D64EC6_8wekyb3d8bbwe"
        / "LocalCache" / "Local" / "runtime",
    ]
    folders = []
    if "JAVA_HOME" in os.environ:
        folders.append(Path(os.environ["JAVA_HOME"]))
    for runtimeFolder in runtimeFolders:
        for javaFolder in sorted(runtimeFolder.glob("java-runtime-*/*/java-runtime-*"), reverse=True):
            folders.append(javaFolder)
            folders.append(javaFolder / "jre.bundle" / "Contents" / "Home")
    installedCompiler = shutil.which("javac")
    if installedCompiler is not None:
        folders.append(Path(installedCompiler).resolve().parent.parent)
    return folders


def isSuitableJava(folder):
    ending = ".exe" if os.name == "nt" else ""
    compiler = folder / "bin" / ("javac" + ending)
    if not compiler.exists():
        return False
    answer = subprocess.run([str(compiler), "-version"], capture_output=True, text=True)
    version = re.search(r"javac (\d+)", answer.stdout + answer.stderr)
    return version is not None and int(version.group(1)) >= neededJavaVersion


def findJava():
    for folder in listJavaFolders():
        if isSuitableJava(folder):
            return folder
    raise CodeLabProblem(
        f"Java {neededJavaVersion} was not found. Start Minecraft {minecraftVersion} once on this computer, because it "
        "brings a suitable Java, or install a Java Development Kit."
    )


def download(folder, name):
    address, fingerprintKind, fingerprint = downloads[name]
    file = folder / name
    if file.exists():
        return
    # Python on a Mac often does not know which websites it can trust, so this asks the computer instead.
    security = truststore.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
    with urllib.request.urlopen(address, timeout=60, context=security) as response:
        content = response.read()
    if hashlib.new(fingerprintKind, content).hexdigest() != fingerprint:
        raise CodeLabProblem(f"The download of {name} is not the expected file.")
    file.write_bytes(content)


class CodeLab:
    def __init__(self, folder):
        self.folder = Path(folder)
        self.sourceFolder = self.folder / "source"
        self.libraryFolder = self.folder / "libraries"
        self.javaFolder = None
        self.sources = {}

    def prepare(self):
        """Has to run once before anything else. Only the first time takes long."""
        self.javaFolder = findJava()
        if not modFile.exists():
            raise CodeLabProblem(f"The file {modFile} is missing.")
        self.folder.mkdir(parents=True, exist_ok=True)
        for name in downloads:
            download(self.folder, name)
        self.unpackServer()
        self.makeSource()
        self.readSources()

    def runJava(self, program, arguments, seconds):
        command = [str(self.javaFolder / "bin" / program)] + arguments
        try:
            return subprocess.run(
                command, capture_output=True, text=True, timeout=seconds, encoding="utf-8", errors="replace"
            )
        except subprocess.TimeoutExpired:
            raise CodeLabProblem(f"{program} took more than {seconds} seconds.")

    def unpackServer(self):
        self.libraryFolder.mkdir(exist_ok=True)
        with zipfile.ZipFile(self.folder / "server.jar") as server:
            for name in server.namelist():
                file = self.libraryFolder / Path(name).name
                if name.endswith(".jar") and not file.exists():
                    file.write_bytes(server.read(name))

    def makeSource(self):
        if self.sourceFolder.exists():
            return
        print("Turning Minecraft's server into readable code. This happens only once.", flush=True)
        minecraftFile = self.libraryFolder / f"server-{minecraftVersion}.jar"
        unfinishedFolder = self.folder / "unfinishedSource"
        shutil.rmtree(unfinishedFolder, ignore_errors=True)
        arguments = ["-Xmx3g", "-jar", str(self.folder / "vineflower.jar"), "--silent"]
        for library in sorted(self.libraryFolder.glob("*.jar")):
            if library != minecraftFile:
                arguments.append(f"-e={library}")
        answer = self.runJava("java", arguments + [str(minecraftFile), str(unfinishedFolder)], 1800)
        if answer.returncode != 0 or not (unfinishedFolder / "net").exists():
            raise CodeLabProblem("Minecraft's code could not be made readable: " + answer.stderr[-500:])
        unfinishedFolder.rename(self.sourceFolder)

    def readSources(self):
        for file in sorted(self.sourceFolder.rglob("*.java")):
            name = file.relative_to(self.sourceFolder).as_posix()
            self.sources[name] = file.read_text(encoding="utf-8")
        for name in readableModFiles:
            self.sources[name] = (modSourceFolder / name).read_text(encoding="utf-8")

    def searchCode(self, pattern, folder=""):
        """Finds lines, like the program grep. The names of files count too."""
        try:
            expression = re.compile(pattern)
        except re.error as problem:
            return f"That is not a valid regular expression: {problem}"
        found = []
        matchCount = 0
        wantedFolder = folder.replace("\\", "/")
        if not wantedFolder.endswith(".java"):
            wantedFolder = wantedFolder.replace(".", "/")
        if not any(name.startswith(wantedFolder) for name in self.sources):
            return f"There is no folder or file called {folder}."
        for name, source in self.sources.items():
            if not name.startswith(wantedFolder):
                continue
            if expression.search(name):
                matchCount += 1
                found.append(name)
            if not expression.search(source):
                continue
            for lineNumber, line in enumerate(source.splitlines(), 1):
                if expression.search(line):
                    matchCount += 1
                    if len(found) < highestMatchCount:
                        found.append(f"{name}:{lineNumber}: {line.strip()[:longestLine]}")
        if not found:
            return "Nothing was found."
        text = "\n".join(found[:highestMatchCount])
        if matchCount > highestMatchCount:
            text += f"\nThese are the first {highestMatchCount} of {matchCount}. Search for something more exact."
        return text

    def readCode(self, className, firstLine=1):
        """Gives the source of one class, a few hundred lines at a time."""
        name = className.removesuffix(".java").replace(".", "/").split("$")[0] + ".java"
        if name not in self.sources:
            endings = [other for other in self.sources if other.endswith("/" + name.split("/")[-1])]
            if len(endings) != 1:
                return "There is no such class. " + ("Similar ones: " + ", ".join(endings[:10]) if endings else "")
            name = endings[0]
        lines = self.sources[name].splitlines()
        start = max(1, int(firstLine))
        end = min(len(lines), start + highestLineCount - 1)
        numberedLines = [f"{number}: {lines[number - 1]}" for number in range(start, end + 1)]
        return f"{name}, lines {start} to {end} of {len(lines)}\n" + "\n".join(numberedLines)

    def compile(self, source):
        """Returns a list of problems, and the finished class files as text by class name."""
        with tempfile.TemporaryDirectory() as temporaryFolder:
            sourceFile = Path(temporaryFolder) / "Code.java"
            classFolder = Path(temporaryFolder) / "classes"
            classFolder.mkdir()
            sourceFile.write_text(source, encoding="utf-8")
            libraries = [str(library) for library in sorted(self.libraryFolder.glob("*.jar"))] + [str(modFile)]
            answer = self.runJava("javac", [
                "-proc:none", "-nowarn", "-encoding", "UTF-8", "-Xmaxerrs", "20", "-Xlint:none",
                "--release", str(neededJavaVersion), "-parameters",
                "-classpath", os.pathsep.join(libraries), "-d", str(classFolder), str(sourceFile),
            ], longestCompileSeconds)
            if answer.returncode != 0:
                errorText = answer.stderr.replace(temporaryFolder + os.sep, "")
                errorLines = [line for line in errorText.splitlines() if not line.startswith("Picked up")]
                return ["The code does not compile:\n" + "\n".join(errorLines)[:6000]], {}

            tools = [str(self.folder / name) for name in downloads if name.startswith("asm")]
            answer = self.runJava("java", [
                "-classpath", os.pathsep.join(tools + libraries), "inventionmod.code.CodeChecker", str(classFolder),
            ], longestCompileSeconds)
            if answer.returncode != 0:
                raise CodeLabProblem("The checker failed: " + answer.stderr[-1000:])
            problems = [line for line in answer.stdout.splitlines() if line.strip()]
            if problems:
                return problems, {}

            compiledCode = {}
            for file in sorted(classFolder.rglob("*.class")):
                name = file.relative_to(classFolder).as_posix().removesuffix(".class")
                compiledCode[name] = base64.b64encode(file.read_bytes()).decode("ascii")
            return [], compiledCode


def makeCodeLab():
    """Returns a ready code lab, or None if this computer cannot have one."""
    codeLab = CodeLab(os.environ.get("WORKSHOP_CODE_FOLDER", "minecraftCode"))
    try:
        codeLab.prepare()
    except (CodeLabProblem, OSError) as problem:
        print(f"Inventions can only use scripts and not their own code for now: {problem}", file=sys.stderr, flush=True)
        return None
    print("Inventions can use their own code.", flush=True)
    return codeLab
