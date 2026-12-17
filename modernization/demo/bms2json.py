import json, re, sys
def parse(path):
    text = open(path).read().split('\n')
    stmts, cur = [], ''
    for l in text:
        if l.startswith('*') or not l.strip(): continue
        body = l[:71]
        cont = len(l) > 71 and l[71] != ' '
        cur += body.rstrip() if not cur else body.strip()
        if not cont:
            stmts.append(cur); cur = ''
    fields = []
    for s in stmts:
        m = re.match(r'^(\S*)\s+DFHMDF\s+(.*)$', s)
        if not m: continue
        name, ops = m.group(1), m.group(2)
        pos = re.search(r'POS=\((\d+),(\d+)\)', ops); ln = re.search(r'LENGTH=(\d+)', ops)
        ini = re.search(r"INITIAL='((?:[^']|'')*)'", ops); col = re.search(r'COLOR=(\w+)', ops)
        at = re.search(r'ATTRB=\(([^)]*)\)|ATTRB=(\w+)', ops)
        fields.append({"name": name or None, "row": int(pos.group(1)), "col": int(pos.group(2)),
                       "len": int(ln.group(1)) if ln else 0, "color": col.group(1) if col else "GREEN",
                       "attrb": (at.group(1) or at.group(2)) if at else "", "initial": ini.group(1).replace("''", "'") if ini else ""})
    return fields
out = {p.split('/')[-1].split('.')[0]: parse(p) for p in sys.argv[1:]}
json.dump(out, open(__import__('os').path.join(__import__('os').path.dirname(__file__), 'maps.json'), 'w'), indent=1)
print({k: len(v) for k, v in out.items()})
