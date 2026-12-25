"""TellMe-Export (config/tellme/items-csv_*.csv) -> JSON mit allen Items und OreDict-Namen fuer generate.py.

Aufruf: python3 tellme.py <items-csv> tellme.json
"""
import csv, sys, json, collections
F = sys.argv[1]
rows = []
ore = collections.defaultdict(list)
with open(F, newline='', encoding='utf-8', errors='replace') as f:
    r = csv.reader(f)
    head = next(r)
    for row in r:
        if len(row) < 7: continue
        mod, reg, iid, meta, sub, name, keys = row[:7]
        rows.append((mod, reg, meta, name, keys))
        for k in keys.split(','):
            k = k.strip()
            if k: ore[k].append((reg, meta, name, mod))
json.dump({'rows': rows, 'ore': ore}, open(sys.argv[2], 'w'))
print(len(rows), 'items,', len(ore), 'oredict keys')
