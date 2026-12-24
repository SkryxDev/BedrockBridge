#!/usr/bin/env python3
"""Tells whether a new Minecraft version changes something BedrockBridge relies on.

Mojang publishes a description of every packet for every version, previews included. This compares
the last version we tried with the newest ones, looking only at the packets of our small server
(crates/bridge-core/src/handshake.rs, where the last version we tried is written too), and ends with 1 if one of them changed.

    tools/minecraft.py                          the newest release and the newest preview
    tools/minecraft.py v1.26.60 v1.26.71        any two versions

What it can't see: LAN discovery on port 7551 and what consoles demand from HTTPS are not described
there. Those need a real console: docs/FIELD_TEST.md.
"""

import json
import re
import subprocess
import sys
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from functools import cache
from pathlib import Path

HANDSHAKE = Path(__file__).resolve().parent.parent / "crates/bridge-core/src/handshake.rs"
REPOSITORY = "Mojang/bedrock-protocol-docs"
GUIDE = "additional_docs/NetherNetOnboardingGuide.md"
SENT = {
    2: "PlayStatusPacket",
    6: "ResourcePacksInfoPacket",
    7: "ResourcePackStackPacket",
    11: "StartGamePacket",
    70: "ChunkRadiusUpdatedPacket",
    85: "TransferPacket",
    143: "NetworkSettingsPacket",
    145: "CreativeContentPacket",
    162: "ItemRegistryPacket",
    313: "JigsawStructureDataPacket",
    337: "VoxelShapesPacket",
}
READ = {
    8: "ResourcePackClientResponsePacket",
    193: "RequestNetworkSettingsPacket",
}
# These say which version the file belongs to, or explain: they change nothing on the wire.
NOISE = {"$id", "$schema", "description", "x-format-version", "x-minecraft-version", "x-protocol-version"}


@cache
def fetch(address):
    request = urllib.request.Request(address, headers={"User-Agent": "version-check"})
    try:
        with urllib.request.urlopen(request, timeout=20) as answer:
            return answer.read().decode()
    except urllib.error.HTTPError as error:
        if error.code == 404:
            return None
        raise


def source(version, path):
    return fetch(f"https://raw.githubusercontent.com/{REPOSITORY}/{version}/{path}")


def versions():
    """The newest release and the newest preview, the latter only if it comes after the release."""
    # Through git, because GitHub's API only allows a few anonymous requests an hour.
    command = ["git", "ls-remote", "--tags", "--refs", f"https://github.com/{REPOSITORY}"]
    lines = subprocess.run(command, check=True, capture_output=True, text=True, timeout=30).stdout.split()
    tags = [line.removeprefix("refs/tags/") for line in lines if line.startswith("refs/tags/v")]
    order = lambda tag: [int(number) for number in re.findall(r"\d+", tag)]
    release = max((tag for tag in tags if re.fullmatch(r"v[\d.]+", tag)), key=order)
    previews = [tag for tag in tags if "preview" in tag and order(tag)[:3] > order(release)[:3]]
    return [release, *([max(previews, key=order)] if previews else [])]


def clean(node):
    if isinstance(node, dict):
        return {key: clean(value) for key, value in node.items() if key not in NOISE}
    return [clean(value) for value in node] if isinstance(node, list) else node


def references(node):
    if isinstance(node, dict):
        if isinstance(node.get("$ref"), str) and node["$ref"].endswith(".json"):
            yield node["$ref"].rsplit("/", 1)[-1]
        for value in node.values():
            yield from references(value)
    elif isinstance(node, list):
        for value in node:
            yield from references(value)


def describe(version, packets):
    """Every file these packets are made of, one level of references at a time."""
    found, todo = {}, {f"{name}.json" for name in packets}
    with ThreadPoolExecutor(12) as pool:
        while todo:
            names = sorted(todo)
            for name, text in zip(names, pool.map(lambda name: source(version, f"json/{name}"), names)):
                found[name] = json.loads(text) if text else None
            todo = {name for file in found.values() if file for name in references(file)} - found.keys()
    return found


def differences(before, after, path=""):
    if path.endswith("ClientNetworkVersion"):
        return  # the protocol number itself, which changes every time
    if path == "required" and before and after:
        for name in sorted(set(before) ^ set(after)):
            yield f"{'now' if name in after else 'no longer'} always present: {name}"
    elif isinstance(before, dict) and isinstance(after, dict):
        for key in sorted(before.keys() | after.keys()):
            here = f"{path} > {key}" if path else key
            if key not in before:
                yield f"added    {here}"
            elif key not in after:
                yield f"removed  {here}"
            else:
                yield from differences(before[key], after[key], here)
    elif before != after:
        yield f"changed  {path}: {json.dumps(before)[:90]} -> {json.dumps(after)[:90]}"


def belongs(files, packet):
    """The files a single packet is made of."""
    seen, todo = set(), [f"{packet}.json"]
    while todo:
        name = todo.pop()
        if name not in seen:
            seen.add(name)
            todo.extend(references(files.get(name)))
    return seen


def compare(old, new):
    packets = SENT | READ
    before, after = describe(old, packets.values()), describe(new, packets.values())
    protocol = lambda files: files["TransferPacket.json"]["x-protocol-version"]
    print(f"\n{old} (protocol {protocol(before)}) -> {new} (protocol {protocol(after)})")
    touched = False
    for number, name in sorted(packets.items()):
        lines = []
        for files, version in ((before, old), (after, new)):
            file = files[f"{name}.json"]
            if file is None:
                lines.append(f"missing  from {version}")
            elif file["$metaProperties"]["[cereal:packet]"] != number:
                lines.append(f"number   {file['$metaProperties']['[cereal:packet]']} in {version}, {number} in our code")
        for file in sorted(belongs(before, name) | belongs(after, name)):
            title, sides = file.removesuffix(".json"), (before.get(file), after.get(file))
            if not all(sides):
                lines.append(f"{'removed' if sides[0] else 'added'}    the type {title}")
            else:
                lines += [f"{line}   ({title})" for line in differences(*map(clean, sides))]
        if lines:
            touched = True
            print(f"  {name} ({number}), {'which we send' if number in SENT else 'which we read'}")
            print("\n".join(f"    {line}" for line in lines))
    if source(old, GUIDE) != source(new, GUIDE):
        touched = True
        print(f"  The guide for servers changed: https://github.com/{REPOSITORY}/blob/{new}/{GUIDE}")
    if not touched:
        print("  Nothing we use has changed.")
    return touched


def main():
    if len(sys.argv) == 3:
        return compare(*sys.argv[1:])
    if len(sys.argv) != 1:
        sys.exit(__doc__)
    tried = re.search(r"NEWEST_TRIED: u32 = \d+; // (v\S+)", HANDSHAKE.read_text())[1]
    newest = [version for version in versions() if version != tried]
    print(f"Last version tried with a real console: {tried}")
    if not newest:
        print("There is nothing newer.")
    return any([compare(tried, version) for version in newest])


if __name__ == "__main__":
    sys.exit(main())
