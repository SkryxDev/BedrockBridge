#!/usr/bin/env python3
"""Writes legal/libraries.txt: the libraries inside the apps and the texts of their licenses.

To be run again when the dependencies change. First the list, one line per library (name, version,
license and, if it is only there, the system, separated by tabs), then, after an empty line, the
texts, each one only once.
"""

import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TARGETS = {"android": "aarch64-linux-android", "ios": "aarch64-apple-ios"}
NAMES = re.compile(r"^(un)?licen[cs]e|^copying|^notice|^copyright", re.I)
# What does not come through Cargo.
OTHERS = [
    ("Jetpack Compose", "2026.12.00", "Apache-2.0", "android"),
    ("AndroidX", "", "Apache-2.0", "android"),
    ("Kotlin", "2.5.0", "Apache-2.0", "android"),
    ("kotlinx.coroutines", "", "Apache-2.0", "android"),
    ("JNA", "5.19.1", "Apache-2.0", "android"),
    ("JetBrains Mono", "2.304", "OFL-1.1", ""),
]


def bundled(target):
    """The packages compiled into the app, without what is only needed to build it."""
    command = ["cargo", "metadata", "--format-version", "1", "--locked", "--filter-platform", target]
    data = json.loads(subprocess.run(command, cwd=ROOT, check=True, capture_output=True).stdout)
    packages = {package["id"]: package for package in data["packages"]}
    nodes = {node["id"]: node for node in data["resolve"]["nodes"]}
    todo = [p["id"] for p in packages.values() if p["name"] == "bridge-ffi"]
    seen = {}
    while todo:
        package = packages[todo.pop()]
        macro = any("proc-macro" in kind["kind"] for kind in package["targets"])
        if package["id"] in seen or macro:
            continue
        seen[package["id"]] = package
        todo += [
            dep["pkg"] for dep in nodes[package["id"]]["deps"]
            if any(kind["kind"] is None for kind in dep["dep_kinds"])
        ]
    return [package for package in seen.values() if package["source"]]


def texts(package):
    folder = Path(package["manifest_path"]).parent
    for path in sorted(folder.iterdir()):
        if path.is_file() and NAMES.match(path.name):
            yield path.read_text(errors="replace").replace("\r\n", "\n").strip("\n")


def main():
    crates, places = {}, {}
    for system, target in TARGETS.items():
        for package in bundled(target):
            key = (package["name"], package["version"])
            crates[key] = package
            places.setdefault(key, []).append(system)
    rows = [
        (*key, package["license"], places[key][0] if len(places[key]) == 1 else "")
        for key, package in crates.items()
    ]
    rows = sorted(rows + OTHERS, key=lambda row: row[0].lower())
    found = {}
    for (name, _), package in sorted(crates.items()):
        for text in texts(package):
            entry = found.setdefault(re.sub(r"\W+", "", text).lower(), (text, []))
            if name not in entry[1]:
                entry[1].append(name)
    font = (ROOT / "legal/JetBrainsMono-OFL.txt").read_text().strip("\n")
    blocks = [f"JetBrains Mono\n\n{font}"]
    blocks += [f"{', '.join(names)}\n\n{text}" for text, names in found.values()]
    listing = "\n".join("\t".join(row).rstrip("\t") for row in rows)
    (ROOT / "legal/libraries.txt").write_text(listing + "\n\n" + "\n\n".join(blocks) + "\n")
    print(f"{len(rows)} libraries, {len(blocks)} texts")


main()
