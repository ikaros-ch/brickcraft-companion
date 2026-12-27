"""Makes the two lists Companion turns part numbers into LDraw's (BrickCraft's) file names with, in app/src/main/assets:

ldraw-parts.txt   every part LDraw has, one a line
ldraw-names.txt   "<number> <LDraw file name>" for parts LDraw calls differently; "a+b" when LDraw only has the pieces

    python tools/ldraw_names.py part_relationships.csv.gz inventory_parts.csv.gz <LDraw parts folder> [<another>...]

The first folder is the library BrickCraft downloads. Names only the others have (unofficial parts) are used where it has none.
The two files are Rebrickable's free downloads. BrickLink's numbers (what a scan gives) and more of Rebrickable's stand in the
!KEYWORDS lines of LDraw's own parts. The first rule is that of BrickCraft's set palettes (sets.rs, ldraw_file).
"""
import csv, gzip, os, re, sys
from collections import defaultdict

rel, inv, *folders = sys.argv[1:]
have, more, said = set(), set(), {'rebrickable': defaultdict(list), 'bricklink': defaultdict(list)}
for d in folders:
    into = have if d == folders[0] else more
    for f in sorted(os.listdir(d)):
        if not f.lower().endswith('.dat'): continue
        n = f.lower()[:-4]
        if n in have or n in more: continue
        with open(os.path.join(d, f), encoding='utf8', errors='replace') as t: text = t.read(6000)
        title = text.split('\n', 1)[0][2:].strip()
        into.add(n)
        for line in re.findall(r'^0 !KEYWORDS (.*)$', text, re.M):
            for site, num in re.findall(r'(?:^|,)\s*(BrickLink|Rebrickable) ([^\s,]+)\s*(?=,|$)', line, re.I):
                said[site.lower()][num.lower()].append((title, n))

def rows(path):
    with gzip.open(path, 'rt', encoding='utf8', newline='') as f: yield from csv.DictReader(f)

parent, other, pieces = {}, defaultdict(list), defaultdict(list)
for r in rows(rel):
    child, par = r['child_part_num'].lower(), r['parent_part_num'].lower()
    if r['rel_type'] in 'PMA': parent.setdefault(child, par)
    if r['rel_type'] in 'MA': other[par].append(child)
    if r['rel_type'] == 'B': pieces[par].append(child)
used = {}
for r in rows(inv): used[r['part_num'].lower()] = used.get(r['part_num'].lower(), 0) + 1

def ldraw(part, have=have):
    name = part
    for _ in range(3):
        for s in ('', 'b', 'a', 'c', 'd'):
            if name + s in have: return name + s
        if name not in parent: return None
        name = parent[name]

def told(site, part):
    """The part whose own file says that [site] calls it this. Obsolete, moved and doubled ones ("~", "=", "_") last."""
    l = [x for x in said[site].get(part, []) if x[1] in have] or said[site].get(part, [])
    if len(l) > 1 and ('stk' in part or 'sticker' in l[0][0].lower()): return None  # a sheet: each sticker is a file
    return min(l, key=lambda x: (x[0][:1] in '~=_', len(x[1]), x[1]))[1] if l else None

def one(part): return ldraw(part) or told('rebrickable', part) or next((o for o in map(ldraw, other[part]) if o), None) or told('bricklink', part)

def split(part):
    """The pieces of a part that is several to LDraw, the one with the set's own number first."""
    l = [one(p) for p in sorted(pieces.get(part, []), key=lambda p: (not part.startswith(p), p))]
    return '+'.join(dict.fromkeys(l)) if l and all(l) else None

both = have | more
every = set(used) | set(said['rebrickable']) | set(said['bricklink'])
found = {p: one(p) or split(p) or ldraw(p, both) for p in every if ' ' not in p}
assets = os.path.join(os.path.dirname(__file__), '../app/src/main/assets')
def write(name, lines):
    with open(os.path.join(assets, name), 'w', encoding='utf8', newline='\n') as f: f.write('\n'.join(lines) + '\n')
lines = [f'{p} {f}' for p, f in sorted(found.items()) if f and p not in have]
write('ldraw-names.txt', lines)
write('ldraw-parts.txt', sorted(have))
n = sum(used.values())
print(len(lines), 'names; of what is in sets, LDraw has under the same number', round(sum(c for p, c in used.items() if p in have) / n * 100, 1), '%, with the list', round(sum(c for p, c in used.items() if found.get(p)) / n * 100, 1), '%')
