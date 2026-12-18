#!/usr/bin/env python3
"""Parity diff artifacts: unified, byte-level and field-level diffs of one output file.

Called by tools/parity.py --diff-dir for every output file that differs from its golden
copy (after the approved normalisations). For each such file it writes, under
<diff-dir>/<case>/:

  <file>.diff         unified diff of the records (what changed, in context)
  <file>.bytes.txt    byte-level: record number, offset inside the record, absolute offset,
                      golden and migrated byte in hex and as a character, grouped into runs
  <file>.fields.txt   field-level (only when a layout matches the file): the COBOL field,
                      its PIC, offset and length, and both values, for every differing field

Layouts come from parity.config.json, key "layouts" (a list, first match wins):

  {"file": "FEES*.DAT", "mapping": "modernization/data/FEE.mapping.json", "encoding": "cp037"}
  {"file": "REPORT.TXT", "fields": [{"name": "RPT-COUNT", "offset": 20, "length": 6, "picture": "ZZZ,ZZ9"}]}

"mapping" is a copybook-mapping/v1 file from phase 4 (fields with cobol_name, picture,
byte_offset, byte_length); "fields" declares the layout inline. "encoding" (default
latin-1) only changes how characters are displayed; the comparison is on bytes.

Output is deterministic: same inputs, same bytes. Limits keep artifacts readable: the
first 200 differing byte runs and the first 100 differing records are listed, with totals.

Standalone use (one pair of files):
  python3 tools/parity_diff.py --golden golden/c1/OUT.DAT --actual migrated-out/c1/OUT.DAT \
      --out modernization/parity/diffs/c1 [--record-length 60] [--config parity.config.json]
"""
import argparse
import codecs
import difflib
import fnmatch
import json
import os
import sys

MAX_BYTE_RUNS = 200
MAX_FIELD_RECORDS = 100


def load_layouts(config_path, root="."):
    if not config_path or not os.path.isfile(config_path):
        return []
    with open(config_path, encoding="utf-8") as f:
        cfg = json.load(f)
    out = []
    for entry in cfg.get("layouts", []):
        fields = entry.get("fields")
        if entry.get("mapping"):
            path = entry["mapping"] if os.path.isabs(entry["mapping"]) else os.path.join(root, entry["mapping"])
            with open(path, encoding="utf-8") as f:
                doc = json.load(f)
            fields = [{"name": x.get("cobol_name") or x.get("column"), "picture": x.get("picture", ""),
                       "offset": int(x["byte_offset"]), "length": int(x["byte_length"])} for x in doc.get("fields", [])]
        if not fields:
            raise ValueError(f"layout for {entry.get('file')!r} has neither 'mapping' nor 'fields'")
        enc = entry.get("encoding", "latin-1")
        codecs.lookup(enc)
        out.append({"file": entry["file"], "encoding": enc,
                    "fields": sorted(({"name": x["name"], "picture": x.get("picture", ""), "offset": int(x["offset"]),
                                       "length": int(x["length"])} for x in fields), key=lambda x: (x["offset"], x["name"]))})
    return out


def layout_for(name, layouts):
    for lay in layouts:
        if fnmatch.fnmatchcase(name, lay["file"]):
            return lay
    return None


def show(b, encoding):
    text = b.decode(encoding, errors="replace")
    return "".join(c if c.isprintable() and c != "\ufffd" else "." for c in text)


def byte_runs(g, a):
    """Runs of differing byte offsets [(start, end_exclusive)] between two byte strings, length difference included."""
    runs, start = [], None
    for i in range(max(len(g), len(a))):
        diff = i >= len(g) or i >= len(a) or g[i] != a[i]
        if diff and start is None:
            start = i
        elif not diff and start is not None:
            runs.append((start, i))
            start = None
    if start is not None:
        runs.append((start, max(len(g), len(a))))
    return runs


def write_diffs(case, name, golden_records, actual_records, out_dir, encoding="latin-1", layout=None, record_length=0):
    """Write the diff artifacts for one file; returns {"unified", "bytes", "fields"?} relative names and counts."""
    os.makedirs(out_dir, exist_ok=True)
    enc = layout["encoding"] if layout else encoding
    written = {}

    uni = list(difflib.unified_diff([show(r.encode("latin-1"), enc) for r in golden_records],
                                    [show(r.encode("latin-1"), enc) for r in actual_records],
                                    f"golden/{case}/{name}", f"migrated/{case}/{name}", n=2, lineterm=""))
    path = os.path.join(out_dir, name + ".diff")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(uni) + "\n")
    written["unified"] = path

    lines = [f"# byte-level diff: case {case}, file {name}",
             f"# records: golden {len(golden_records)}, migrated {len(actual_records)}"
             + (f", fixed length {record_length}" if record_length else ", newline-delimited"),
             "# record offset-in-record absolute-offset length golden-hex migrated-hex golden-text migrated-text"]
    total_runs, shown, diff_records = 0, 0, []
    absolute = 0
    for idx in range(max(len(golden_records), len(actual_records))):
        g = golden_records[idx].encode("latin-1") if idx < len(golden_records) else b""
        a = actual_records[idx].encode("latin-1") if idx < len(actual_records) else b""
        if g != a:
            diff_records.append((idx, g, a))
            for s, e in byte_runs(g, a):
                total_runs += 1
                if shown < MAX_BYTE_RUNS:
                    shown += 1
                    lines.append(f"{idx + 1} {s} {absolute + s} {e - s} {g[s:e].hex() or '-'} {a[s:e].hex() or '-'} "
                                 f"{show(g[s:e], enc)!r} {show(a[s:e], enc)!r}")
        absolute += len(g) + (0 if record_length else 1)
    lines.append(f"# {total_runs} differing byte run(s) in {len(diff_records)} record(s)"
                 + (f"; first {MAX_BYTE_RUNS} listed" if total_runs > MAX_BYTE_RUNS else ""))
    path = os.path.join(out_dir, name + ".bytes.txt")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    written["bytes"] = path

    if layout:
        lines = [f"# field-level diff: case {case}, file {name} (layout {layout['file']}, display encoding {enc})",
                 "# record field picture offset length golden migrated"]
        counts = {}
        for n, (idx, g, a) in enumerate(diff_records):
            for fd in layout["fields"]:
                s, e = fd["offset"], fd["offset"] + fd["length"]
                if g[s:e] != a[s:e]:
                    counts[fd["name"]] = counts.get(fd["name"], 0) + 1
                    if n < MAX_FIELD_RECORDS:
                        lines.append(f"{idx + 1} {fd['name']} {fd['picture'] or '-'} {s} {fd['length']} "
                                     f"{show(g[s:e], enc)!r}[{g[s:e].hex()}] {show(a[s:e], enc)!r}[{a[s:e].hex()}]")
            end = max((fd["offset"] + fd["length"] for fd in layout["fields"]), default=0)
            if g[end:] != a[end:]:
                counts["(after last field)"] = counts.get("(after last field)", 0) + 1
        lines.append("# differing records per field: " + (", ".join(f"{k} {v}" for k, v in sorted(counts.items())) or "none"))
        if len(diff_records) > MAX_FIELD_RECORDS:
            lines.append(f"# first {MAX_FIELD_RECORDS} of {len(diff_records)} differing records listed")
        path = os.path.join(out_dir, name + ".fields.txt")
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")
        written["fields"] = path
    written["differing_records"] = len(diff_records)
    written["differing_byte_runs"] = total_runs
    return written


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--golden", required=True)
    ap.add_argument("--actual", required=True)
    ap.add_argument("--out", required=True, help="directory for the diff artifacts")
    ap.add_argument("--record-length", type=int, default=0)
    ap.add_argument("--config", help="parity.config.json with approved normalisations and layouts")
    ap.add_argument("--case", default="single")
    a = ap.parse_args()
    from parity import load_rules, records
    rules = load_rules(a.config)
    try:
        layouts = load_layouts(a.config)
    except (OSError, ValueError, LookupError) as e:
        print(f"bad layout in {a.config}: {e}", file=sys.stderr)
        return 2
    name = os.path.basename(a.golden)
    g, x = records(a.golden, a.record_length, rules), records(a.actual, a.record_length, rules)
    w = write_diffs(a.case, name, g, x, a.out, layout=layout_for(name, layouts), record_length=a.record_length)
    print(json.dumps({k: (os.path.relpath(v) if isinstance(v, str) else v) for k, v in w.items()}, sort_keys=True))
    return 0 if g == x else 1


if __name__ == "__main__":
    sys.exit(main())
