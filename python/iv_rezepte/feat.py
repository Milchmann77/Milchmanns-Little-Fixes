"""Merkmale aller Fahrzeuge fuer milifis IV-Rezepte: Standardteile, Originalrezept, Variantenzuschlaege.

Aufruf: python3 feat.py packs.jsonl items.json fahrzeuge.json
"""
import sys, json, collections, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from load import iter_defs


def dget(d, k):
    v = d.get(k)
    return v if isinstance(v, dict) else {}


def part_kind(d, slot_types=()):
    """Art eines Teils: (art, unterart). art: engine, wheel, tread, skid, pontoon, seat, gun, propeller, effector,
    interactable, generic."""
    gen, g = dget(d, 'generic'), dget(d, 'general')
    t = str(gen.get('type') or g.get('type') or '').lower()
    st = ' '.join(slot_types).lower()
    if 'engine' in d or t.startswith('engine'):
        eng = dget(d, 'engine')
        fuel = str(eng.get('fuelType') or '').lower()
        sub = t[len('engine_'):] if t.startswith('engine_') else ''
        if fuel in ('electricity', 'electric') or str(eng.get('type') or '').lower() == 'electric' or 'electric' in sub:
            return 'engine', 'electric'
        if 'trolley' in sub or 'trolley' in st:
            return 'engine', 'electric'
        if (eng.get('jetPowerFactor') or 0) > 0 or 'jet' in sub or 'engine_jet' in st:
            return 'engine', 'jet'
        if 'heli' in sub or 'turboshaft' in sub or 'engine_heli' in st or 'turboshaft' in st:
            return 'engine', 'heli'
        if 'aircraft' in sub or 'plane' in sub or 'engine_aircraft' in st or 'engine_plane' in st:
            return 'engine', 'aircraft'
        if 'boat' in sub or 'engine_boat' in st:
            return 'engine', 'boat'
        if fuel in ('diesel', 'biodiesel'):
            return 'engine', 'diesel'
        return 'engine', 'otto'
    if 'ground' in d or t in ('wheel', 'tread', 'skid', 'pontoon') or t.startswith('ground'):
        gr = dget(d, 'ground')
        if gr.get('isTread') or 'tread' in t:
            return 'tread', ''
        if gr.get('isWheel') or 'wheel' in t:
            return 'wheel', ''
        if 'pontoon' in t or gr.get('canFloat'):
            return 'pontoon', ''
        if 'skid' in t:
            return 'skid', ''
        return 'wheel', ''
    if 'wheel' in d:
        return 'wheel', ''
    if 'tread' in d:
        return 'tread', ''
    if 'skid' in d:
        return 'skid', ''
    if 'pontoon' in d:
        return 'pontoon', ''
    if 'seat' in d or t.startswith('seat'):
        return 'seat', ''
    if 'gun' in d or t.startswith('gun'):
        return 'gun', t
    if 'propeller' in d or t.startswith('propeller'):
        return 'propeller', ''
    if 'effector' in d or t.startswith('effector'):
        return 'effector', ''
    if 'interactable' in d or t.startswith('interactable'):
        return 'interactable', ''
    return 'generic', t


def main(jsonl, items_json, out):
    items = {k.lower(): v for k, v in json.load(open(items_json)).items()}
    parts = {}
    vehicles = []
    for e in iter_defs(jsonl):
        if 'error' in e or not isinstance(e.get('d'), dict):
            continue
        if e['typ'] == 'parts':
            parts[(e['packid'].lower(), e['system'].lower())] = e['d']
        elif e['typ'] == 'vehicles':
            vehicles.append(e)

    def resolve(name):
        """'packid:systemName[subName]' -> Teiledefinition oder None"""
        if not isinstance(name, str) or ':' not in name:
            return None
        pack, rest = name.lower().split(':', 1)
        it = items.get('mts:%s.%s' % (pack, rest))
        if it:
            return parts.get((it['pack'].lower(), it['sys'].lower()))
        return parts.get((pack, rest))

    res = []
    unresolved = collections.Counter()
    for e in vehicles:
        d = e['d']
        g, mot = dget(d, 'general'), dget(d, 'motorized')
        slots = [p for p in (d.get('parts') or []) if isinstance(p, dict)]
        types = [t for p in slots for t in (p.get('types') or []) if isinstance(t, str)]
        defaults = []

        def walk(p):
            dp = p.get('defaultPart')
            if dp:
                pd = resolve(dp)
                if pd is None:
                    unresolved[dp] += 1
                    defaults.append(('?', '', dp))
                else:
                    k, sub = part_kind(pd, p.get('types') or [])
                    defaults.append((k, sub, dp))
            for key in ('additionalParts', 'additionalPart'):
                ap = p.get(key)
                for q in (ap if isinstance(ap, list) else [ap] if isinstance(ap, dict) else []):
                    if isinstance(q, dict):
                        walk(q)
        for p in slots:
            walk(p)
        defs = [sd for sd in (d.get('definitions') or []) if isinstance(sd, dict)]
        mats = g.get('materialLists') or ([g['materials']] if g.get('materials') else [])
        extras = []
        for sd in defs:
            em = sd.get('extraMaterialLists')
            if em is None and sd.get('extraMaterials'):
                em = [sd['extraMaterials']]
            extras.append((sd.get('subName', '') or '', em or []))
        res.append(dict(
            pack=e['packid'], sys=e['system'], path=e['path'], jar=e['jar'],
            name=(defs[0].get('name') if defs else None) or g.get('name') or e['system'],
            mass=mot.get('emptyMass') or g.get('emptyMass') or 0,
            air=bool(mot.get('isAircraft') or g.get('isAircraft')),
            blimp=bool(mot.get('isBlimp') or g.get('isBlimp') or str(g.get('type')).lower() == 'blimp'),
            trailer=bool(mot.get('isTrailer')), bigtruck=bool(mot.get('isBigTruck')),
            gtype=str(g.get('type') or '').lower(), wing=mot.get('wingSpan') or 0, fuel=mot.get('fuelCapacity') or 0,
            autopilot=bool(mot.get('hasAutopilot')), radionav=bool(mot.get('hasRadioNav')),
            instr=len(d.get('instruments') or mot.get('instruments') or []),
            types=types, nslots=len(slots), defaults=defaults, mats=mats, extras=extras))
    json.dump(res, open(out, 'w'))
    print(len(res), 'Fahrzeuge,', len(parts), 'Teiledefinitionen')
    print('nicht aufgeloeste Standardteile:', sum(unresolved.values()), unresolved.most_common(8))
    kinds = collections.Counter(k for v in res for k, s, n in v['defaults'])
    print('Standardteile nach Art:', kinds.most_common())
    eng = collections.Counter(s for v in res for k, s, n in v['defaults'] if k == 'engine')
    print('Motoren:', eng.most_common())


if __name__ == '__main__':
    main(*sys.argv[1:4])
