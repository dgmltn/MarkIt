#!/usr/bin/env bash
# Rebuilds app/src/main/assets/emoji.tsv (glyph<TAB>name<TAB>keyword|keyword|...) from Unicode's
# emoji-test.txt and the English CLDR annotations: fully-qualified emoji only, without skin-tone
# variants. Runs on a developer machine; needs curl and python3.
#
# The data is Unicode's, under the Unicode License v3 (https://www.unicode.org/license.txt).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
out="$root/app/src/main/assets/emoji.tsv"
emoji_version="18.0.0"
cldr_tag="release-49"
emoji_url="https://unicode.org/Public/$emoji_version/emoji/emoji-test.txt"
cldr_url="https://raw.githubusercontent.com/unicode-org/cldr/$cldr_tag/common"

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
curl -fsSL "$emoji_url" -o "$work/emoji-test.txt"
curl -fsSL "$cldr_url/annotations/en.xml" -o "$work/annotations.xml"
curl -fsSL "$cldr_url/annotationsDerived/en.xml" -o "$work/derived.xml"

mkdir -p "$(dirname "$out")"
python3 -I - "$work" "$out" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

work, out = sys.argv[1], sys.argv[2]
VS16 = "\uFE0F"
SKIN_TONE = re.compile(r"^[^;]*\b1F3F[B-F]\b")
LINE = re.compile(r"^[^#]*# (\S+) E[0-9.]+ (.*)$")


def keywords(path):
    """CLDR keys omit U+FE0F, so the map is keyed without it."""
    found = {}
    for node in ET.parse(path).getroot().iter("annotation"):
        if node.get("type") == "tts" or not node.text:
            continue
        words = [w.strip() for w in node.text.split("|") if w.strip()]
        found[node.get("cp").replace(VS16, "")] = words
    return found


derived = keywords(f"{work}/derived.xml")
annotated = keywords(f"{work}/annotations.xml")
count = 0
with open(f"{work}/emoji-test.txt", encoding="utf-8") as src, open(out, "w", encoding="utf-8") as dst:
    for number, line in enumerate(src, start=1):
        if "; fully-qualified" not in line or SKIN_TONE.match(line):
            continue
        match = LINE.match(line)
        if match is None:
            sys.exit(f"emoji-test.txt line {number} is not in the expected form: {line.rstrip()!r}")
        glyph, name = match.groups()
        key = glyph.replace(VS16, "")
        words = annotated.get(key) or derived.get(key) or []
        dst.write(f"{glyph}\t{name}\t{'|'.join(words)}\n")
        count += 1
print(f"Wrote {count} emoji to {out}")
PY
