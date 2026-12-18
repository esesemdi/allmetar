#!/usr/bin/env python3
"""Print the centre "x y" of a node in a uiautomator dump. Used by tools/smoke.sh.

usage: ui_find.py ui.xml ATTR VALUE [CLASS_SUFFIX] [INDEX] [bounds]
ATTR is text, content-desc, class or resource-id; the match is exact unless VALUE starts with "~"
(contains, ignoring case) or "/" (regular expression that must match the whole value).
With "bounds" the node's "x1 y1 x2 y2" is printed instead of its centre.

       ui_find.py ui.xml ATTR VALUE CLASS_SUFFIX INDEX word REGEX DENSITY
prints where the first word of the node's text that matches REGEX sits, for a report shown in the
app's 13 sp monospace type with 9 dp above and below it (DENSITY: pixels per dp, e.g. 2.625).
"""
import re
import sys


def main():
    path, attr, value = sys.argv[1], sys.argv[2], sys.argv[3]
    cls = sys.argv[4] if len(sys.argv) > 4 and sys.argv[4] != "-" else None
    index = int(sys.argv[5]) if len(sys.argv) > 5 else 0
    want_bounds = len(sys.argv) > 6 and sys.argv[6] == "bounds"
    want_word = sys.argv[7] if len(sys.argv) > 8 and sys.argv[6] == "word" else None
    density = float(sys.argv[8]) if want_word else 1.0
    xml = open(path, encoding="utf-8", errors="replace").read()
    hits = []
    for node in re.findall(r"<node [^>]*>", xml):
        m = re.search(r'\b%s="([^"]*)"' % re.escape(attr), node)
        if not m:
            continue
        got = m.group(1).replace("&amp;", "&").replace("&#10;", "\n")
        if value.startswith("~"):
            ok = value[1:].lower() in got.lower()
        elif value.startswith("/"):
            ok = re.fullmatch(value[1:], got) is not None
        else:
            ok = got == value
        if not ok:
            continue
        if cls and not re.search(r'class="[^"]*%s"' % re.escape(cls), node):
            continue
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            hits.append((x1, y1, x2, y2, got))
    if len(hits) <= index:
        sys.exit(1)
    x1, y1, x2, y2, text = hits[index]
    if want_word:
        at = word_at(text, want_word, x1, y1, x2, y2, density)
        if at is None:
            sys.exit(1)
        print("%d %d" % at)
    elif want_bounds:
        print("%d %d %d %d" % (x1, y1, x2, y2))
    else:
        print("%d %d" % ((x1 + x2) // 2, (y1 + y2) // 2))


def wrap(text, per_line):
    """Lines of (word, column) as a monospace paragraph breaks at spaces."""
    lines = []
    for paragraph in text.split("\n"):
        line, col = [], 0
        for word in paragraph.split(" "):
            if not word:
                col += 1
                continue
            if line and col + len(word) > per_line:
                # a group like M01/M07 is broken after its stroke when only its first half fits
                cut = max((k + 1 for k, ch in enumerate(word[:-1])
                           if ch == "/" and not word[k + 1].isdigit() and col + k + 1 <= per_line), default=0)
                if cut:
                    line.append((word, col, cut))
                    lines.append(line)
                    line, col = [], len(word) - cut + 1
                    continue
                lines.append(line)
                line, col = [], 0
            line.append((word, col, len(word)))
            col += len(word) + 1
        lines.append(line)
    return lines


def word_at(text, pattern, x1, y1, x2, y2, density):
    pad = 9 * density
    advance = 13 * density * 0.6          # a monospace letter is six tenths of the type size wide
    line_height = 13 * density * 1.17 * 1.15
    shown = max(1, round((y2 - y1 - 2 * pad) / line_height))
    guess = int((x2 - x1) / advance)
    lines = None
    # the letters may be a touch wider or narrower than reckoned: take the wrap that gives the lines seen
    for per_line in (guess, guess - 1, guess + 1, guess - 2, guess + 2):
        tried = wrap(text, per_line)
        if len(tried) == shown:
            lines = tried
            break
    if lines is None:
        lines = wrap(text, guess)
    for n, line in enumerate(lines):
        for word, col, shown_here in line:
            if re.fullmatch(pattern, word):
                x = x1 + (col + shown_here / 2.0) * advance
                y = y1 + pad + (n + 0.5) * (y2 - y1 - 2 * pad) / len(lines)
                return int(x), int(y)
    return None


if __name__ == "__main__":
    main()
