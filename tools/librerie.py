#!/usr/bin/env python3
"""Scrive legal/librerie.txt: le librerie dentro le app e i testi delle loro licenze.

Va rilanciato quando cambiano le dipendenze. Prima l'elenco, una riga per libreria (nome, versione e
licenza separati da tabulazioni), poi, dopo una riga vuota, i testi, ciascuno una volta sola.
"""

import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TARGETS = ["aarch64-linux-android", "aarch64-apple-ios"]
NAMES = re.compile(r"^(un)?licen[cs]e|^copying|^notice|^copyright", re.I)
# Ciò che non passa da Cargo.
OTHERS = [
    ("Jetpack Compose", "2026.12.00", "Apache-2.0"),
    ("AndroidX", "", "Apache-2.0"),
    ("Kotlin", "2.5.0", "Apache-2.0"),
    ("kotlinx.coroutines", "", "Apache-2.0"),
    ("JNA", "5.19.1", "Apache-2.0"),
    ("JetBrains Mono", "2.304", "OFL-1.1"),
]


def bundled(target):
    """I pacchetti compilati dentro l'app, senza ciò che serve solo a costruirla."""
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
    crates = {(p["name"], p["version"]): p for target in TARGETS for p in bundled(target)}
    rows = [(name, version, package["license"]) for (name, version), package in crates.items()]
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
    listing = "\n".join("\t".join(row) for row in rows)
    (ROOT / "legal/librerie.txt").write_text(listing + "\n\n" + "\n\n".join(blocks) + "\n")
    print(f"{len(rows)} librerie, {len(blocks)} testi")


main()
