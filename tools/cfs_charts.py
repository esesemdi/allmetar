#!/usr/bin/env python3
"""Builds an AllMetar chart pack from your own copy of the Canada Flight Supplement (PDF).

The pack is a zip with one picture per aerodrome sketch and per page of every VFR terminal
procedures chart, plus pack.json saying which pictures belong to which aerodrome. Import it in
the app (Aerodrome tab > Import CFS charts). The CFS is NAV CANADA's publication: the pack is for
your own use on your own devices; do not publish it or add it to this repository.

usage:  python3 tools/cfs_charts.py "Canada Flight Supplement.pdf" allmetar-cfs-charts.zip
needs:  pip install pymupdf pillow

How it reads the CFS (digital edition layout, checked against the 29 Oct 2026 edition):
- every directory entry starts with a tiny white index marker, e.g. "MBCYWG" (province + ident)
  or "ABVTPC-CALGARY" for a terminal procedures chart;
- aerodrome names are large bold red text, section labels bold blue;
- the aerodrome sketch sits in a thin black frame (or a white box) at the top of the entry.
A new edition with a changed layout will need this script adjusted; it prints what it found.
"""
import collections
import io
import json
import re
import sys
import zipfile

import pymupdf
from PIL import Image, ImageChops

RED, BLUE, WHITE = 0xEE2E29, 0x3A51A3, 0xFFFFFF
PROVS = ["AB", "BC", "MB", "NB", "NL", "NS", "NT", "NU", "ON", "PE", "QC", "SK", "YT"]
VTPC = re.compile(r"VFR\s+TERMINAL\s+PROCEDURES?\s+CHARTS?", re.I)
TOP = 84.0        # page header ends here (points)
BOTTOM = 748.0    # page footer starts here
MAX_SKETCH_WIDTH = 1200
MAX_ZOOM = 5.0
PAGE_ZOOM = 3.0
GREYS = 8


def directory_pages(doc):
    """First and last page of the aerodrome / facility directory."""
    first = last = None
    for n in range(len(doc)):
        head = doc[n].get_text("text", clip=pymupdf.Rect(0, 0, 612, TOP))
        if "AERODROME/FACILITY DIRECTORY" in head:
            if first is None:
                first = n
            last = n
    if first is None:
        sys.exit("No AERODROME/FACILITY DIRECTORY pages found: is this the CFS?")
    return first, last


def edition(doc, page):
    head = doc[page].get_text("text", clip=pymupdf.Rect(0, 0, 612, TOP))
    m = re.search(r"Effective\s+\d{4}Z\s+(\d{1,2}\s+\w+\s+\d{4})\s+to\s+\d{4}Z\s+(\d{1,2}\s+\w+\s+\d{4})", head)
    return "CFS %s to %s" % (m.group(1), m.group(2)) if m else "CFS"


def parse(doc, first, last):
    """Splits the directory into entries: marker, where it starts, its text spans and frames."""
    entries = []
    cur = None
    lefts = {}
    for pno in range(first, last + 1):
        pg = doc[pno]
        spans = []
        for b in pg.get_text("dict")["blocks"]:
            for line in b.get("lines", []):
                for s in line["spans"]:
                    if s["text"].strip():
                        s["dir"] = line.get("dir", (1, 0))
                        spans.append(s)
        xs = [s["bbox"][0] for s in spans
              if s["color"] == WHITE and s["size"] < 7 and re.match(r"^[A-Z]{2}C|^XREF|^[A-Z]{2,4}VTPC", s["text"])]
        xs += [s["bbox"][0] for s in spans if s["color"] == BLUE and "Bold" in s["font"]]
        left = min(xs) if xs else None
        lefts[pno] = left
        frames = []
        for d in pg.get_drawings():
            r = d["rect"]
            if 90 < r.width < 420 and 55 < r.height < 660 and d["items"] and d["items"][0][0] == "re":
                if d["type"] == "s" and d.get("color") and sum(d["color"]) < 1.0:
                    frames.append(("s", r))
                elif d["type"] in ("f", "fs") and d.get("fill") and sum(d["fill"]) > 2.9 and len(d["items"]) == 1:
                    frames.append(("f", r))
        recs = []
        for s in spans:
            x0, y0, x1, y1 = s["bbox"]
            if y0 < TOP:
                continue
            if left is not None and (x0 > left + 395 or x0 < left - 6):
                continue  # thumb tabs and margin notes
            c, sz, bold = s["color"], s["size"], "Bold" in s["font"]
            kind = "body"
            if c == WHITE and sz < 7:
                kind = "marker"
            elif c == RED and bold and sz > 11:
                kind = "name"
            elif c == RED and bold and 9.3 < sz < 10.5:
                kind = "prov"
            elif c == RED and bold and 8.2 < sz < 8.9:
                kind = "ident"
            elif c == BLUE and bold:
                kind = "label"
            elif c == RED and bold and sz < 8.2:
                kind = "sub"
            recs.append((round((y0 + y1) / 2, 1), x0, kind, s["text"], (x0, y0, x1, y1), s["dir"]))
        recs.sort(key=lambda r: (r[0], r[1]))
        marks = []
        for y, x, kind, text, bb, direction in recs:
            if kind == "marker":
                cur = dict(marker=text.strip(), page=pno, y=bb[1], items=[], frames=[])
                entries.append(cur)
                marks.append((bb[1], cur))
            elif cur is not None:
                cur["items"].append((pno, y, x, kind, text, bb, direction))
        for typ, r in frames:
            owner = None
            for my, e in marks:
                if my <= r.y0 + 12:
                    owner = e
            if owner is None:  # belongs to the entry continuing from the page before
                idx = entries.index(marks[0][1]) - 1 if marks else len(entries) - 1
                owner = entries[idx] if idx >= 0 else None
            if owner is not None:
                owner["frames"].append((pno, typ, [r.x0, r.y0, r.x1, r.y1]))
    return entries, lefts


def aerodromes(entries):
    """Entries that are aerodromes: ident, name, kind and the frame holding the sketch."""
    out = []
    for e in entries:
        m = re.match(r"^([A-Z]{2})(C[A-Z0-9]{3})$", e["marker"])
        items = e["items"]
        if not m or not items:
            continue
        labelled = [i[2] for i in items if i[3] in ("label", "name")]
        left = min(labelled) if labelled else 112
        on_page = [f for f in e["frames"] if f[0] == e["page"]]
        stroked = [f for f in on_page if f[1] == "s" and f[2][1] - e["y"] < 60]
        filled = [f for f in on_page if f[1] == "f" and abs(f[2][0] - (left + 58)) > 8 and f[2][1] - e["y"] < 60]
        area = lambda f: (f[2][2] - f[2][0]) * (f[2][3] - f[2][1])
        diag = max(stroked, key=area) if stroked else max(filled, key=area) if filled else None
        first_label = next((k for k, i in enumerate(items) if i[3] == "label"), len(items))
        seen = []
        for i in items[:first_label]:
            t = i[4].strip()
            if i[3] in ("name", "prov") and "Cont" not in t and t not in seen:
                seen.append(t)
        header = re.sub(r"\s+", " ", " ".join(seen)).strip()
        idents = [i[4].strip() for i in items[:first_label] if i[3] == "ident"]
        ident = idents[0] if idents else m.group(2)
        hm = re.match(r"^(.*?)\s+(" + "|".join(PROVS) + r"|FRANCE|WA USA)((?:\s*\((?:H[eé]li\s*|water aerodrome)\))*)$",
                      header, re.I)
        name = hm.group(1) if hm else header
        tail = hm.group(3).lower() if hm else ""
        kind = "water" if "water" in tail else "heli" if tail.strip() else "land"
        out.append(dict(ident=ident, name=name, kind=kind, prov=hm.group(2).upper() if hm else m.group(1),
                        page=e["page"], y=e["y"], diag=diag, entry=e))
    return out


def trimmed(im, margin=6):
    box = ImageChops.difference(im, Image.new("L", im.size, 255)).getbbox()
    if not box:
        return None
    return im.crop((max(box[0] - margin, 0), max(box[1] - margin, 0),
                    min(box[2] + margin, im.width), min(box[3] + margin, im.height)))


def encode(im):
    q = im.quantize(colors=GREYS, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    b = io.BytesIO()
    q.save(b, "PNG", optimize=True)
    return b.getvalue()


def render(doc, page, rect, zoom):
    pm = doc[page].get_pixmap(matrix=pymupdf.Matrix(zoom, zoom), clip=rect, alpha=False, colorspace=pymupdf.csGRAY)
    return Image.open(io.BytesIO(pm.tobytes("png"))).convert("L")


def sketch(doc, a):
    page, typ, (x0, y0, x1, y1) = a["diag"]
    zoom = min(MAX_ZOOM, MAX_SKETCH_WIDTH / max(1.0, x1 - x0))
    # a white box ends on the rule of the table row below it: leave that rule out
    rect = pymupdf.Rect(x0 - 1, y0 - 1, x1 + 1, y1 + 1) if typ == "s" else pymupdf.Rect(x0 - 1, y0 - 1, x1 + 1, y1 - 1.2)
    im = trimmed(render(doc, page, rect, zoom))
    return encode(im) if im is not None and im.width > 80 and im.height > 60 else None


def chart_title(text):
    t = re.sub(r"\s+", " ", text).strip(" -")
    t = re.sub(r"\(\s*Cont.d\s*\)", "(CONT'D)", t, flags=re.I)
    return t.upper()


def sideways(page, rect):
    """True when the lettering inside rect runs up the page.

    Chart lettering is drawn as outlines, so there is no text to ask. Letters of a word sit next
    to each other: looking at which way each small filled shape's nearest neighbour lies tells
    which way the words run.
    """
    points = []
    for d in page.get_drawings():
        if d["type"] not in ("f", "fs") or len(d["items"]) < 6:
            continue
        r = d["rect"]
        if 2 <= min(r.width, r.height) and max(r.width, r.height) < 10 and rect.contains(r):
            points.append(((r.x0 + r.x1) / 2, (r.y0 + r.y1) / 2))
    points = points[:1500]
    across = up = 0
    for i, (x, y) in enumerate(points):
        best = None
        nearest = 15.0 ** 2
        for j, (x2, y2) in enumerate(points):
            if i != j:
                dd = (x - x2) ** 2 + (y - y2) ** 2
                if dd < nearest:
                    nearest = dd
                    best = (x2 - x, y2 - y)
        if best:
            if abs(best[0]) > abs(best[1]) * 1.5:
                across += 1
            elif abs(best[1]) > abs(best[0]) * 1.5:
                up += 1
    return up > 100 and up > 2 * across


def lines_of(spans):
    """Text of spans line by line. A large initial letter sits lower than its line: go by the baseline."""
    lines = []
    for i in sorted(spans, key=lambda i: (i[5][3], i[5][0])):
        if lines and abs(lines[-1][0] - i[5][3]) < 5:
            lines[-1][1].append(i)
        else:
            lines.append([i[5][3], [i]])
    out = []
    for _, group in lines:
        text = ""
        for i in sorted(group, key=lambda i: i[5][0]):
            piece = i[4].strip()
            # a large initial letter is its own span right before the rest of the word
            text += piece if len(text) == 1 else (" " if text else "") + piece
        out.append(re.sub(r"\s+", " ", text).strip())
    return out


def heading_of(spans):
    return " ".join(lines_of(spans))


def procedures(doc, entries, lefts, last):
    """Every terminal procedures chart: its place name and one picture per page it covers."""
    charts = []
    for k, e in enumerate(entries):
        names = [i for i in e["items"] if i[3] == "name"]
        heading = heading_of([i for i in names if i[0] == e["page"] and abs(i[1] - names[0][1]) < 30]) if names else ""
        if "VTPC" not in e["marker"].upper() and not (names and VTPC.search(heading)):
            continue
        if not VTPC.search(heading):
            continue
        nxt = entries[k + 1] if k + 1 < len(entries) else None
        end_page = nxt["page"] if nxt else last
        end_y = nxt["y"] if nxt else BOTTOM
        place = VTPC.split(heading)[0].strip(" -/")
        pictures = []
        for page in range(e["page"], end_page + 1):
            left = lefts.get(page) or 112.0
            top = e["y"] - 2 if page == e["page"] else TOP + 2
            bottom = end_y - 3 if page == end_page else BOTTOM
            if bottom - top < 40:
                continue
            here = [i for i in e["items"] if i[0] == page and i[3] == "name"]
            joined = " ".join(lines_of(here))
            if VTPC.search(joined):
                title = chart_title(joined)
                top = max(top, max(i[5][3] for i in here) + 2)  # the app shows the title itself
            else:
                title = chart_title(heading) + " (CONT'D)"
            rect = pymupdf.Rect(left - 4, top, left + 384, bottom)
            im = trimmed(render(doc, page, rect, PAGE_ZOOM), 10)
            if im is None or im.width < 200 or im.height < 120:
                continue
            if sideways(doc[page], rect):
                im = im.rotate(-90, expand=True)  # printed with its top towards the binding
            pictures.append((title, encode(im)))
        if pictures:
            charts.append(dict(place=place, heading=chart_title(heading), page=e["page"], pictures=pictures,
                               heli=bool(re.search(r"\bHELI\b", heading, re.I))))
    return charts


def plain(s, loose=False):
    s = s.upper().replace("É", "E").replace("È", "E").replace("Î", "I").replace("Ô", "O").replace("’", "'")
    s = re.sub(r"\((?:%s)\)" % "|".join(PROVS), " ", s)
    if loose:
        s = s.replace("M.-C.I.", " ")
        s = re.sub(r"\b(INTL|TCA|HELI|REGIONAL|MUNI)\b", " ", s)
    return re.sub(r"[^A-Z0-9]+", " ", s).strip()


def owners(chart, fields):
    """Aerodromes a chart is shown with.

    The aerodrome of exactly that name if there is one; otherwise every aerodrome of the place
    (or places) the chart is named after, e.g. all Calgary aerodromes for the Calgary chart.
    """
    place = chart["place"]
    province = re.search(r"\((%s)\)" % "|".join(PROVS), place)
    if province:  # "TRENTON (ON)": not the Trenton in Nova Scotia
        fields = [a for a in fields if a["prov"] == province.group(1)]
    # helicopter procedures at an aeroplane aerodrome are filed under "<NAME> HELI"
    for wanted in (place, re.sub(r"\s+HELI$", "", place, flags=re.I)):
        exact = [a for a in fields if plain(a["name"]) == plain(wanted)]
        if exact:
            return exact
    kinds = ("heli",) if chart["heli"] else ("land", "water")
    pools = [[a for a in fields if a["kind"] in kinds], fields]
    parts = [place] + [p for p in re.split(r"\s*(?:/|&| - )\s*", place) if p.strip()]
    hyphen = [p for p in place.split("-") if p.strip()]
    words = plain(place, True).split()
    shorter = [" ".join(words[:k]) for k in range(len(words) - 1, 0, -1)]

    def of_place(keys, pool, loose):
        found = []
        for key in keys:
            key = plain(key, loose)
            for a in pool:
                name = plain(a["name"], loose)
                if key and (name == key or name.startswith(key + " ")) and a not in found:
                    found.append(a)
        return found

    for keys in (parts, hyphen, shorter):
        for loose in (False, True):
            for pool in pools:
                found = of_place(keys, pool, loose)
                if found:
                    return found
    key = plain(place, True)
    return [a for a in fields if key and key in plain(a["name"], True)]


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    doc = pymupdf.open(sys.argv[1])
    first, last = directory_pages(doc)
    name = edition(doc, first)
    print("directory pages %d-%d, %s" % (first + 1, last + 1, name))
    entries, lefts = parse(doc, first, last)
    fields = aerodromes(entries)
    print("entries %d, aerodromes %d %s" % (len(entries), len(fields),
                                           dict(collections.Counter(a["kind"] for a in fields))))
    pack = collections.OrderedDict()
    files = {}
    missing = []
    for a in fields:
        data = sketch(doc, a) if a["diag"] else None
        if data is None:
            missing.append(a["ident"])
            continue
        fname = "S-%s.png" % a["ident"]
        files[fname] = data
        pack.setdefault(a["ident"], []).append([fname, "AERODROME SKETCH"])
    print("sketches %d, none for %d: %s" % (len(files), len(missing), " ".join(missing[:60])))
    charts = procedures(doc, entries, lefts, last)
    unowned = []
    n = 0
    for c in charts:
        who = owners(c, fields)
        if not who:
            unowned.append(c["heading"])
            continue
        names = []
        for title, data in c["pictures"]:
            n += 1
            fname = "V-%04d.png" % n
            files[fname] = data
            names.append([fname, title])
        for a in who:
            pack.setdefault(a["ident"], []).extend(names)
        print("  %-70s p%-5d %d pic  -> %s" % (c["heading"][:70], c["page"] + 1, len(c["pictures"]),
                                               " ".join(a["ident"] for a in who)))
    print("procedure charts %d (%d pictures), not matched to an aerodrome %d:" % (len(charts), n, len(unowned)))
    for u in unowned:
        print("   ", u)
    with zipfile.ZipFile(sys.argv[2], "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("pack.json", json.dumps({"edition": name, "charts": pack}, separators=(",", ":")))
        for fname, data in files.items():
            z.writestr(fname, data)
    total = sum(len(d) for d in files.values())
    print("wrote %s: %d aerodromes, %d pictures, %.1f MB" % (sys.argv[2], len(pack), len(files), total / 1e6))


if __name__ == "__main__":
    main()
