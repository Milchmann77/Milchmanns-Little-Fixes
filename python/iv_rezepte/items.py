"""Alle Items der IV-Packs mit Registry-Namen, Stapelgroesse und Originalrezept (items.json fuer feat/generate).

Aufruf: python3 items.py packs.jsonl items.json
Registry-Name wie bei IV: mts:<packID>.<systemName><subName>; Stapelgroesse general.stackSize, ohne Angabe 1.
"""
import sys, os, json

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from load import iter_defs


def main(jsonl, out):
    items = {}
    for e in iter_defs(jsonl):
        if 'error' in e or not isinstance(e.get('d'), dict):
            continue
        d = e['d']
        g = d.get('general') if isinstance(d.get('general'), dict) else {}
        defs = [sd for sd in (d.get('definitions') or []) if isinstance(sd, dict)] or [{'subName': ''}]
        for sd in defs:
            reg = 'mts:%s.%s%s' % (e['packid'], e['system'], sd.get('subName', '') or '')
            extra = sd.get('extraMaterialLists') or ([sd['extraMaterials']] if sd.get('extraMaterials') else None)
            items[reg] = dict(typ=e['typ'], stack=g.get('stackSize') or 1, name=sd.get('name') or g.get('name'),
                              mats=g.get('materialLists') or ([g['materials']] if g.get('materials') else None),
                              extra=extra, path=e['path'], pack=e['packid'], sys=e['system'])
    json.dump(items, open(out, 'w'))
    print(len(items), 'IV-Items')


if __name__ == '__main__':
    main(*sys.argv[1:3])
