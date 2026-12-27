#!/usr/bin/env python3
"""Inventory and reconstruct a verified, application-only LRT release."""
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import struct
import sys
import tarfile
import tempfile
import zipfile

CONFIG = {
    "compose.yaml", ".dockerignore",
    "deploy/docker/application-container.yml",
    "deploy/docker/Dockerfile.backend",
    "deploy/docker/Dockerfile.web", "deploy/docker/nginx.conf",
}
JAR = "artifacts/backend.jar"
REQUIRED = CONFIG | {JAR, "artifacts/web/index.html"}
BLOCK = 4 * 1024 * 1024
HEX = re.compile(r"[0-9a-f]{64}")


def valid_path(name):
    if not isinstance(name, str) or "\\" in name or any(ord(c) < 32 for c in name):
        return False
    p = PurePosixPath(name)
    return (str(p) == name and not p.is_absolute() and ".." not in p.parts
            and (name in CONFIG or name == JAR or name.startswith("artifacts/web/")))


def checked(root, name):
    """Reject symbolic links in the release tree."""
    p = root
    for part in PurePosixPath(name).parts:
        p = p / part
        if p.is_symlink():
            raise ValueError("Symbolic link in release path: " + name)
    return p


def digest(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def boundaries(path):
    size = path.stat().st_size
    points = {0, size}
    with zipfile.ZipFile(path) as z, path.open("rb") as f:
        points.add(z.start_dir)
        for entry in z.infolist():
            offset = entry.header_offset
            f.seek(offset)
            header = f.read(30)
            if len(header) != 30 or header[:4] != b"PK\x03\x04":
                raise ValueError("Invalid ZIP local header")
            n, x = struct.unpack_from("<HH", header, 26)
            data = offset + 30 + n + x
            if not 0 <= offset < data <= z.start_dir:
                raise ValueError("Invalid ZIP boundary")
            points.update((offset, data))
    return sorted(points)


def jar_chunks(path):
    try:
        points = boundaries(path)
    except (OSError, ValueError, zipfile.BadZipFile, struct.error):
        points = [0, path.stat().st_size]
    result = {}
    with path.open("rb") as f:
        for start, end in zip(points, points[1:]):
            for offset in range(start, end, BLOCK):
                f.seek(offset)
                data = f.read(min(BLOCK, end - offset))
                h = hashlib.sha256(data).hexdigest()
                result.setdefault(h, {"sha256": h, "offset": offset, "size": len(data)})
    return list(result.values())


def inventory(root):
    files = []
    names = set(REQUIRED)
    web = checked(root, "artifacts/web")
    if web.is_dir():
        for parent, dirs, filenames in os.walk(web):
            for name in dirs + filenames:
                p = Path(parent) / name
                if p.is_symlink():
                    raise ValueError("Symbolic link in web artifacts")
            names.update((Path(parent) / name).relative_to(root).as_posix() for name in filenames)
    for name in sorted(names):
        if not valid_path(name):
            raise ValueError("Unexpected release path")
        p = checked(root, name)
        if p.is_file():
            files.append({"path": name, "size": p.stat().st_size, "sha256": digest(p)})
    jar = checked(root, JAR)
    return {"version": 1, "files": files, "jar_chunks": jar_chunks(jar) if jar.is_file() else []}


def unpack(archive, dest):
    with tarfile.open(archive, "r:gz") as tar:
        seen = set()
        for m in tar.getmembers():
            p = PurePosixPath(m.name)
            name = str(p)
            if p.is_absolute() or ".." in p.parts or not (m.isfile() or m.isdir()):
                raise ValueError("Unsafe delta archive entry")
            ok = (name in (".", "manifest.json", "jar.plan.tsv", "payload", "chunks")
                  or name.startswith("payload/") or name.startswith("chunks/"))
            if not ok or (m.isfile() and name in seen):
                raise ValueError("Unexpected or duplicate archive entry")
            if m.isfile():
                seen.add(name)
        tar.extractall(dest, filter="data")


def rebuild_jar(old, delta, output, expected_size):
    total = 0
    with old.open("rb") as baseline, output.open("wb") as out:
        for line in (delta / "jar.plan.tsv").read_text(encoding="ascii").splitlines():
            h, length, offset = line.split("\t")
            length, offset = int(length), int(offset)
            if not HEX.fullmatch(h) or not 0 < length <= BLOCK or offset < -1:
                raise ValueError("Invalid JAR chunk")
            if total + length > expected_size:
                raise ValueError("JAR reconstruction exceeds expected size")
            if offset >= 0:
                baseline.seek(offset)
                data = baseline.read(length)
            else:
                data = (delta / "chunks" / h).read_bytes()
            if len(data) != length or hashlib.sha256(data).hexdigest() != h:
                raise ValueError("JAR baseline or uploaded chunk changed; rerun deployment")
            out.write(data)
            total += length
    if total != expected_size:
        raise ValueError("Incomplete reconstructed JAR")


def apply(archive, root, incoming):
    with tempfile.TemporaryDirectory(prefix=".delta-", dir=incoming) as temp:
        delta = Path(temp)
        unpack(archive, delta)
        manifest = json.loads((delta / "manifest.json").read_text(encoding="utf-8-sig"))
        if manifest.get("version") != 1 or type(manifest.get("jar_delta")) is not bool:
            raise ValueError("Unsupported delta format")
        files = manifest["files"]
        by_name = {}
        for entry in files:
            name, h, size = entry["path"], entry["sha256"], entry["size"]
            if (not valid_path(name) or name in by_name or not HEX.fullmatch(h)
                    or type(size) is not int or size < 0):
                raise ValueError("Invalid release manifest")
            by_name[name] = entry
        if not REQUIRED <= by_name.keys():
            raise ValueError("Incomplete release manifest")
        if manifest["jar_delta"] and (delta / "payload" / JAR).exists():
            raise ValueError("Conflicting JAR payload")
        for name, entry in by_name.items():
            output = checked(incoming, name)
            output.parent.mkdir(parents=True, exist_ok=True)
            old = checked(root, name)
            uploaded = checked(delta / "payload", name)
            if name == JAR and manifest["jar_delta"]:
                rebuild_jar(old, delta, output, entry["size"])
            else:
                source = uploaded if uploaded.is_file() else old
                if not source.is_file():
                    raise ValueError("Missing baseline file: " + name)
                shutil.copyfile(source, output)
            if output.stat().st_size != entry["size"] or digest(output) != entry["sha256"]:
                raise ValueError("Release hash mismatch: " + name + "; rerun deployment")
        print("Verified all release files by SHA-256 before switching containers.")


if __name__ == "__main__":
    try:
        if sys.argv[1] == "inventory":
            print(json.dumps(inventory(Path(sys.argv[2])), separators=(",", ":")))
        elif sys.argv[1] == "apply":
            apply(*map(Path, sys.argv[2:5]))
        else:
            raise ValueError("Unknown delta operation")
    except Exception as exc:
        sys.exit("Release delta error: " + str(exc))
