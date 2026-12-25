#!/usr/bin/env python3
"""Fails when a library that ships in the app has a licence we do not accept.

    python tools/check_licences.py          check licences and the About screen list
    python tools/check_licences.py --write  also refresh the About screen list

Accepted: Apache-2.0, MIT, BSD, MPL. GPL and AGPL are never allowed, LGPL needs
a decision first, and a licence that cannot be read counts as a failure.

MIT, BSD and MPL libraries also need their copyright notice on the About screen:
add it to app/src/main/assets/notices.txt under a `== group:artifact` line.
"""

import os
import subprocess
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RESOLVED = ROOT / "app" / "build" / "licences" / "runtime-libraries.txt"
ASSET = ROOT / "app" / "src" / "main" / "assets" / "libraries.tsv"
NOTICES = ROOT / "app" / "src" / "main" / "assets" / "notices.txt"
REPOSITORIES = (
    "https://dl.google.com/dl/android/maven2/",
    "https://repo1.maven.org/maven2/",
)
# Projects whose code must never be in the app, whatever their POM says.
BANNED_NAMES = ("newpipe", "rechord", "bitchord", "metrolist", "pulsemusic")
ACCEPTED = ("Apache-2.0", "MIT", "BSD", "MPL")


def classify(name, url=""):
    """Maps a licence name and URL from a POM to a short identifier."""
    text = f"{name} {url}".lower()
    if "affero" in text or "agpl" in text:
        return "AGPL"
    if "lesser general public" in text or "library general public" in text or "lgpl" in text:
        return "LGPL"
    if "general public license" in text or "gpl" in text:
        return "GPL"
    if "apache" in text:
        return "Apache-2.0"
    if "mozilla" in text or "mpl" in text:
        return "MPL"
    if "bsd" in text:
        return "BSD"
    if "mit license" in text or name.strip().lower() == "mit" or "licenses/mit" in text:
        return "MIT"
    return "UNKNOWN"


def problem_with(coordinate, licences):
    """Returns why a library is rejected, or None when it is fine."""
    lowered = coordinate.lower()
    for banned in BANNED_NAMES:
        if banned in lowered:
            return f"{banned} code must not be used"
    if not licences:
        return "no licence found in its POM"
    rejected = sorted({licence for licence in licences if licence not in ACCEPTED})
    if rejected:
        return "licence not accepted: " + ", ".join(rejected)
    return None


def noticed_libraries(notices):
    """The `group:artifact` names that have a `== ` section in the notices file."""
    return {line[3:].strip() for line in notices.splitlines() if line.startswith("== ")}


def missing_notice(coordinate, licences, noticed):
    """Returns why a library lacks its notice, or None when nothing is missing."""
    library = coordinate.rsplit(":", 1)[0]
    if set(licences) <= {"Apache-2.0"} or library in noticed:
        return None
    return "needs its copyright notice in " + NOTICES.name


def fetch_pom(group, artifact, version):
    path = f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.pom"
    for repository in REPOSITORIES:
        try:
            with urllib.request.urlopen(repository + path, timeout=60) as response:
                return ET.fromstring(response.read())
        except urllib.error.HTTPError as error:
            if error.code != 404:
                raise
    raise RuntimeError(f"POM not found for {group}:{artifact}:{version}")


def strip_namespace(element):
    for node in element.iter():
        node.tag = node.tag.rsplit("}", 1)[-1]
    return element


def licences_of(group, artifact, version, depth=0):
    """Returns (licence ids, project URL), following parent POMs when needed."""
    pom = strip_namespace(fetch_pom(group, artifact, version))
    url = (pom.findtext("url") or "").strip()
    found = [
        classify(node.findtext("name") or "", node.findtext("url") or "")
        for node in pom.findall("licenses/license")
    ]
    if found:
        return found, url
    parent = pom.find("parent")
    if parent is None or depth >= 5:
        return [], url
    inherited, parent_url = licences_of(
        parent.findtext("groupId"),
        parent.findtext("artifactId"),
        parent.findtext("version"),
        depth + 1,
    )
    return inherited, url or parent_url


def resolve_libraries():
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    command = [str(wrapper)] if os.name == "nt" else ["bash", str(wrapper)]
    subprocess.run(command + ["-q", ":app:listRuntimeLibraries"], cwd=ROOT, check=True)
    return [line for line in RESOLVED.read_text(encoding="utf-8").splitlines() if line]


def main(argv):
    write = "--write" in argv
    rows, failures = [], []
    noticed = noticed_libraries(NOTICES.read_text(encoding="utf-8"))
    for coordinate in resolve_libraries():
        group, artifact, version = coordinate.split(":")
        licences, url = licences_of(group, artifact, version)
        problem = problem_with(coordinate, licences) or missing_notice(coordinate, licences, noticed)
        if problem:
            failures.append(f"{coordinate}: {problem}")
        rows.append(f"{coordinate}\t{', '.join(sorted(set(licences)))}\t{url}")

    if failures:
        print("Licence check failed:")
        for failure in failures:
            print("  " + failure)
        return 1

    listing = "\n".join(rows) + "\n"
    if write:
        ASSET.parent.mkdir(parents=True, exist_ok=True)
        ASSET.write_text(listing, encoding="utf-8", newline="\n")
    elif not ASSET.exists() or ASSET.read_text(encoding="utf-8") != listing:
        print("The About screen library list is out of date.")
        print("Run: python tools/check_licences.py --write")
        return 1

    print(f"Licence check passed: {len(rows)} libraries.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
