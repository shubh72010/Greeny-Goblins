#!/usr/bin/env python3
"""Hierarchy-driven Wear UI automation: tap real buttons, never guessed coordinates.

One command per button press, e.g.:
    scripts/wear_ui.py tap "Browse"
    scripts/wear_ui.py tap --desc "Pause"
    scripts/wear_ui.py wait "Wi-Fi unavailable" --timeout 60
    scripts/wear_ui.py shot /tmp/opencode/wear.png
    scripts/wear_ui.py dump

How it works: `uiautomator dump` -> find the node whose text / content-desc /
resource-id matches -> tap the center of its real bounds -> re-dump and
require the target to be gone (retrying through Wear ambient wake taps,
which consume the first tap). Exit codes: 0 ok, 2 tap target still present
after all attempts, 3 wait timed out.
"""

import argparse
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

DEFAULT_PACKAGE = "com.jusdots.jusplayer.debug"
DEFAULT_ACTIVITY = "moe.rukamori.archivetune.WearActivity"
DUMP_PATH = "/sdcard/window_dump.xml"


def adb(args, device=None, timeout=60):
    cmd = ["adb"]
    if device:
        cmd += ["-s", device]
    cmd += args
    return subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)


def dump_nodes(device=None):
    adb(["shell", "uiautomator", "dump", DUMP_PATH], device)
    out = adb(["exec-out", "cat", DUMP_PATH], device)
    if not out.stdout.strip().startswith("<?xml"):
        return []
    root = ET.fromstring(out.stdout)
    nodes = []
    for el in root.iter("node"):
        bounds = el.get("bounds", "")
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
        if not m:
            continue
        x1, y1, x2, y2 = (int(v) for v in m.groups())
        nodes.append(
            {
                "text": el.get("text", ""),
                "desc": el.get("content-desc", ""),
                "id": el.get("resource-id", ""),
                "package": el.get("package", ""),
                "clickable": el.get("clickable") == "true",
                "center": ((x1 + x2) // 2, (y1 + y2) // 2),
                "bounds": bounds,
            }
        )
    return nodes


def find(nodes, text=None, desc=None, rid=None, index=0):
    def matches(n):
        if text and text.lower() not in n["text"].lower():
            return False
        if desc and desc.lower() not in n["desc"].lower():
            return False
        if rid and rid.lower() not in n["id"].lower():
            return False
        return True

    hits = [n for n in nodes if matches(n)]

    def rank(n):
        exact = (text and n["text"].lower() == text.lower()) or (
            desc and n["desc"].lower() == desc.lower()
        )
        return (0 if n["clickable"] else 1, 0 if exact else 1, len(n["text"]))

    # Prefer real clickable targets, then exact text/desc over substrings
    # (so "Library" hits the header, not "…from your library.").
    hits.sort(key=rank)
    if 0 <= index < len(hits):
        return hits[index]
    return None


def poll_find(args, timeout):
    """Poll dumps until the target appears (dumps can be transiently incomplete)."""
    deadline = time.time() + timeout
    while True:
        node = find(dump_nodes(args.device), args.text, args.desc, args.rid, args.index)
        if node or time.time() >= deadline:
            return node
        time.sleep(1)


def foreground_package(device=None):
    out = adb(["shell", "dumpsys", "activity", "activities"], device)
    m = re.search(r"topResumedActivity=\S+\s+(\S+)/", out.stdout)
    return m.group(1) if m else ""


def launch(package, activity, device=None, timeout=30):
    adb(["shell", "am", "start", "-n", f"{package}/{activity}"], device)
    deadline = time.time() + timeout
    while time.time() < deadline:
        out = adb(["shell", "dumpsys", "activity", "activities"], device).stdout
        top = out.split("topResumedActivity=")[-1].splitlines()[0] if "topResumedActivity=" in out else ""
        if activity in top:
            return True
        time.sleep(1)
    return False


def ensure_foreground(package, activity, device):
    if foreground_package(device) != package:
        launch(package, activity, device)


def describe(node):
    return (
        f"text={node['text']!r} desc={node['desc']!r} id={node['id']!r} "
        f"clickable={node['clickable']} bounds={node['bounds']} center={node['center']}"
    )


def cmd_dump(args):
    ensure_foreground(args.package, args.activity, args.device)
    nodes = dump_nodes(args.device)
    for i, n in enumerate(nodes):
        label = n["text"] or n["desc"] or n["id"]
        if label:
            print(f"{i}: {describe(n)}")
    return 0


def cmd_wait(args):
    ensure_foreground(args.package, args.activity, args.device)
    node = poll_find(args, args.timeout)
    if node:
        print(f"found: {describe(node)}")
        return 0
    print("wait timed out", file=sys.stderr)
    return 3


def cmd_tap(args):
    ensure_foreground(args.package, args.activity, args.device)
    deadline = time.time() + args.timeout
    attempt = 0
    last_node = None
    while attempt <= args.attempts and time.time() < deadline:
        remaining = max(1, int(deadline - time.time()))
        node = poll_find(args, min(10, remaining))
        if not node:
            if attempt == 0:
                print("target not found; dump follows", file=sys.stderr)
                for i, n in enumerate(dump_nodes(args.device)):
                    if n["text"] or n["desc"] or n["id"]:
                        print(f"{i}: {describe(n)}", file=sys.stderr)
                return 3
            print(f"tapped and gone: {describe(last_node)}")
            return 0
        last_node = node
        x, y = node["center"]
        print(f"attempt {attempt + 1}: tapping {describe(node)}")
        adb(["shell", "input", "tap", str(x), str(y)], args.device)
        attempt += 1
        time.sleep(2)
        # Ambient wake consumes the first tap: loop until the target is gone.
    print("target still present after all attempts", file=sys.stderr)
    return 2


def cmd_launch(args):
    ok = launch(args.package, args.activity, args.device, timeout=args.timeout)
    print("launched" if ok else "launch timed out", file=sys.stderr if not ok else sys.stdout)
    return 0 if ok else 3


def cmd_shot(args):
    cmd = ["adb"]
    if args.device:
        cmd += ["-s", args.device]
    cmd += ["exec-out", "screencap", "-p"]
    with open(args.path, "wb") as f:
        subprocess.run(cmd, stdout=f, timeout=60)
    print(args.path)
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", default=None, help="adb serial (default: the only device)")
    parser.add_argument("--package", default=DEFAULT_PACKAGE)
    parser.add_argument("--activity", default=DEFAULT_ACTIVITY)
    sub = parser.add_subparsers(dest="cmd", required=True)

    p = sub.add_parser("dump")
    p.set_defaults(fn=cmd_dump)

    for name, fn in [("wait", cmd_wait), ("tap", cmd_tap)]:
        p = sub.add_parser(name)
        p.add_argument("text", nargs="?", default=None, help="substring of node text")
        p.add_argument("--desc", default=None, help="substring of content-desc")
        p.add_argument("--id", dest="rid", default=None, help="substring of resource-id")
        p.add_argument("--index", type=int, default=0, help="which match to use")
        p.add_argument("--timeout", type=int, default=30)
        if name == "tap":
            p.add_argument("--attempts", type=int, default=3)
        p.set_defaults(fn=fn)

    p = sub.add_parser("launch")
    p.add_argument("--timeout", type=int, default=30)
    p.set_defaults(fn=cmd_launch)

    p = sub.add_parser("shot")
    p.add_argument("path")
    p.set_defaults(fn=cmd_shot)

    args = parser.parse_args()
    return args.fn(args)


if __name__ == "__main__":
    sys.exit(main())
