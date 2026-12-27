"""Makes app/src/main/assets/ldraw-names.txt: "<Rebrickable number> <LDraw file name>" for parts that LDraw calls differently.

    python tools/ldraw_names.py part_relationships.csv.gz inventory_parts.csv.gz <LDraw parts folder>...

The two files are Rebrickable's free downloads. The rules are those of BrickCraft's set palettes (sets.rs, ldraw_file).
"""
import csv, gzip, os, sys

rel, inv, *folders = sys.argv[1:]
have = {f.lower()[:-4] for d in folders for f in os.listdir(d) if f.lower().endswith('.dat')}

def rows(path):
    with gzip.open(path, 'rt', encoding='utf8', newline='') as f: yield from csv.DictReader(f)

parent = {}
for r in rows(rel):
    if r['rel_type'] in 'PMA': parent.setdefault(r['child_part_num'].lower(), r['parent_part_num'].lower())
used = {}
for r in rows(inv): used[r['part_num'].lower()] = used.get(r['part_num'].lower(), 0) + 1

def ldraw(part):
    name = part
    for _ in range(3):
        for s in ('', 'b', 'a', 'c', 'd'):
            if name + s in have: return name + s
        if name not in parent: return None
        name = parent[name]

found = {p: ldraw(p) for p in used}
out = os.path.join(os.path.dirname(__file__), '../app/src/main/assets/ldraw-names.txt')
lines = [f'{p} {f}' for p, f in sorted(found.items()) if f and f != p]
with open(out, 'w', encoding='utf8', newline='\n') as f: f.write('\n'.join(lines) + '\n')
n = sum(used.values())
print(len(lines), 'names; of what is in sets, LDraw has under the same number', round(sum(c for p, c in used.items() if p in have) / n * 100, 1), '%, with the list', round(sum(c for p, c in used.items() if found[p]) / n * 100, 1), '%')
