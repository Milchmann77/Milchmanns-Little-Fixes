"""Erzeugt milifis Rezepttabelle fuer Immersive Vehicles: Etappe 1 Fahrzeuge, Etappe 2 Teile von IV-Vanity, Etappe 3
Teile aller uebrigen Packs.

Ablauf mit einem Arbeitsordner A (Python 3, Java 8, gson aus den Minecraft-Bibliotheken):
  1. javac -cp gson-2.8.0.jar PackDump.java
     java -cp .:gson-2.8.0.jar PackDump <mods-Ordner> A/packs.jsonl   (alle Pack-JSONs, so nachsichtig wie IV)
  2. python3 tellme.py <TellMe items-csv> A/tellme.json                (Items und OreDict des Modpacks)
  3. python3 items.py A/packs.jsonl A/items.json
  4. python3 feat.py A/packs.jsonl A/items.json A/fahrzeuge.json
  5. python3 generate.py A A/tellme.json src/main/resources/assets/milifi/iv/rezepte.txt A/uebersicht.csv
     (schreibt ausserdem A/teile.json fuer den Test der Java-Seite)
Kategorien und Mengen der Fahrzeuge stehen in vorlagen.py, die der Teile, Munition, Instrumente, Items und Deko in
vorlagen_teile.py (IV-Vanity, Zuordnung in teile.py) und vorlagen3.py (uebrige Packs, Zuordnung in teile3.py), die
Werkstoffe in catalog.py. uebersicht.csv zeigt jedes Rezept lesbar
(Excel: Trennzeichen Semikolon), was beim Einpassen ins Inventar wegfiel und was ohne Rezept bleibt.
"""
import sys, os, json, re, math, csv, collections, datetime

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from catalog import M, Zutat, KAPPE
from vorlagen import KATEGORIEN, NAMEN, BASIS, ELEKTRIK, ANTRIEB, SONDER
from vorlagen import JE_RAD, JE_RAD_LEICHT, JE_KETTE, JE_KUFE, JE_SITZ, JE_WAFFE, JE_PROPELLER
from load import iter_defs
from feat import part_kind
import teile as tl

PLAETZE = 34  # Inventar 36, zwei Plaetze bleiben frei
MAX_SLOTS_BAUTEIL = 4  # Bauteile aus dem Originalrezept: hoechstens so viele Plaetze vor dem Kuerzen
# Verschiedene Zutaten je Rezept samt denen der Variante: die Werkbaenke von IV (Vehicle Bench, 3D-Drucker von
# IV-Vanity) zeigen 14 auf einmal (2 x 7) und blaettern sonst alle 5 s weiter, JEI zeigt hoechstens 21.
MAX_ZUTATEN = 14
MIN_VORLAGE = 3  # so viele Zeilen der Vorlagen bleiben mindestens neben den Bauteilen des Packs
# Bauteile des Packs, die bei zu vielen zuerst wegfallen: Instrumente, Items, Deko, dann Teile
RANG_BAUTEIL = {'instruments': 0, 'items': 1, 'bullets': 1, 'decors': 2, 'parts': 3}

MIL_PACKS = {'unumilitary', 'auweschvebm', 'w44'}
ALT_PACKS = {'unucivil', 'unumilitary', 'unuparts', 'dkzcivilianpack', 'dkzpartspack', 'osog_city_car', 'w44',
             'auweschveb', 'auweschvebh'}
ANTIK = {'bleriot', 'benzmotorwagen', 'flocken_elektrowagen', 'trimotor', 'ft17', 'pzlp11'}
ZIVIL = {'bell47g', 'villagerheli'}  # Waffenplaetze, aber zivile Maschinen
WAFFEN_ZIVIL = re.compile(r'^gun_(hand_|nos|fire_extinguisher|handbrake|horn)')  # keine Waffen


def text(v):
    return ('%s %s %s' % (v['path'], v['sys'], re.sub(r'§.', '', v['name'] or ''))).lower()


def mil_waffen(v):
    return [t for t in v['types'] if t.startswith('gun') and not WAFFEN_ZIVIL.match(t)]


def ist_militaer(v):
    p, pack = text(v), v['pack'].lower()
    if v['sys'].lower() in ZIVIL:
        return False
    if pack in MIL_PACKS or mil_waffen(v):
        return True
    if pack == 'auweschvebh' and 'obj' in v['sys']:
        return True
    if pack == 'auweschvebx' and 'obj' in v['sys']:
        return True
    if pack == 'potatpacc' and v['sys'] != 'bleriot':
        return True
    return bool(re.search(r'military|millitary|militia|army|caiman|fmtv|snowlion|pinzgauer|6 - military', p))


def kategorie(v):
    p, pack, types = text(v), v['pack'].lower(), ' '.join(v['types']).lower()
    n_rad = sum(1 for t in v['types'] if 'wheel' in t)
    d = collections.Counter(k for k, s, n in v['defaults'])
    if re.search(r'pallet|lift_twopost|dynometer|others/mat|engine_stand|bbq|haybale|5_memes/rock', p):
        return 'KLEIN'
    if re.search(r'bicycle|fahrrad', p) or 'engine_bike_invisible' in types:
        return 'FAHRRAD'
    if 'satellite' in v['sys'].lower():
        return 'FLUG'
    if pack == 'unuparts' and 'zframes/' in v['path']:
        return 'RAHMEN'
    if v['blimp'] or 'airship' in p:
        return 'LUFTSCHIFF'
    heli = bool(re.search(r'heli|turboshaft|rotor', types)) or bool(re.search(r'heli|uh-6', p))
    flug = v['air'] or bool(re.search(r'/planes?/|aircraft|plane_unu|_plane_', p)) or \
        ('propeller' in types and n_rad <= 3 and not re.search(r'boat|amphib', p))
    if flug or (heli and v['air']):
        mil = ist_militaer(v)
        if heli:
            return 'HELI_MIL' if mil else 'HELI'
        return 'FLUG_MIL' if mil else 'FLUG'
    if re.search(r'engine_boat|jetski', types) or re.search(r'boats?/|_boat_|barge|cruise|dingy|salmon|seagull 36', p):
        return 'BOOT'
    if re.search(r'rollingstock|shunter|locomotive|tram|\bloco', p):
        return 'SCHIENE'
    landw = pack == 'randallag' or re.search(r'(?<!con)tractor|harvest|plow|planter|spreader|carryall|gizzard', p)
    if v['trailer']:
        if landw:
            return 'AGRAR'
        if mil_waffen(v) or pack == 'unumilitary':
            return 'MIL_RAD'
        return 'ANHAENGER'
    if landw:
        return 'AGRAR'
    if not any(t.startswith('engine') for t in v['types']) and not v['defaults']:
        return 'ANHAENGER' if n_rad else 'KLEIN'
    kette = d['tread'] > 0 or 'tread' in types
    mil = ist_militaer(v)
    if kette and not mil and ((v['mass'] or 0) <= 450 or re.search(r'husky|snowmobil', p)):
        return 'ZWEIRAD'
    if kette:
        return 'PANZER' if mil else 'SCHWER'
    if mil:
        return 'MIL_RAD'
    if re.search(r'lrt|crane|catd3|bulldoz|excavat|alligator|pheonix', p):
        return 'SCHWER'
    if not re.search(r'motorwagen', p) and (
            (n_rad and n_rad <= 3 and (v['mass'] or 0) <= 450) or
            re.search(r'moto|bike|scooter|barista|canyon|husky|eleanor|motostrut|motorrad|kobold', p)):
        return 'ZWEIRAD'
    if re.search(r'bus\b|_bus|coach|urbino|lion.s|scarab|jupiter|minibus|trolleybus', p) or d['seat'] >= 12:
        return 'BUS'
    if v['bigtruck'] or re.search(
            r'truck|lorry|semi|tanker|dump|bolter|transortus|tormador|juggernaut|capro|burro|camel|groundhog|'
            r'solenodon|turtle|mack|peterbilt|brigadier|gmcbrig|rooster|stork|owl\b|fire.?engine|firetruck|flugar|'
            r'unimog|w50|chelovek|hooker|cator|fortier|rv_truck|hecon|bultizorg', p):
        return 'LKW'
    if (v['mass'] or 0) >= 5000 and pack not in ("general's_general_vehicles",):
        return 'LKW'
    return 'PKW'


def epoche(v):
    s = v['sys'].lower()
    if s in ANTIK:
        return 'antik'
    pack = v['pack'].lower()
    if pack in ALT_PACKS or (pack == 'mtsofficialpack' and s in ('bell47g', 'scout')):
        return 'alt'
    return 'modern'


def sonder(v, kat):
    p = text(v)
    s = []
    if re.search(r'police|polizei|sheriff|undercover', p):
        s.append('polizei')
    if re.search(r'fire_?dep|fire.?truck|fire.?engine|firetruck|khleb_fire|feuerwehr|flugar|fire department', p):
        s.append('feuerwehr')
    if re.search(r'ambulan', p):
        s.append('rettung')
    if re.search(r'\btow|towing|hooker|tormador|wrecker|fortier', p):
        s.append('abschlepp')
    if re.search(r'c - high end|3 luxury|_limo\b|director|banker|s65|one.?77|rv_truck|fleetwood', p) or \
            v['pack'].lower() == 'ipg':
        s.append('luxus')
    if v['pack'].lower() in ('ipg', 'craftspeed') or 'gun_nos' in v['types'] or re.search(
            r'gt-?r|nsx|supra|porsche|ferrari|lamborghini|pagani|zonda|mustang|camaro|charger|rx-?[78]|skyline|'
            r'\bevo|lancer|350z|400z|nismo|sportcoupe|sportsedan|competition|speedplane|formula', p):
        s.append('sport')
    if re.search(r'crane|lrt|bucket|contractorxl|lift_?truck', p):
        s.append('kran')
    if re.search(r'tanker|tank_trailer|trailer_unu_tank|refuel|camel2', p):
        s.append('tank')
    if re.search(r'harvest', p):
        s.append('ernte')
    if re.search(r'plow|chisel|planter|spreader', p):
        s.append('pflug')
    if re.search(r'cator|catering|reefer|foodtruck', p):
        s.append('kuehl')
    if re.search(r'matrix_sign|trafficcontrol', p):
        s.append('schild')
    if 'lift_twopost' in p:
        s.append('hebebuehne')
    if 'dynometer' in p:
        s.append('pruefstand')
    if 'pallet' in p:
        s.append('palette')
    if 'bbq' in p:
        s.append('grill')
    if 'bbq_txs' in p:
        s.append('elektro_klein')
    if epoche(v) == 'antik':
        s.append('antik')
    if 'satellite' in v['sys'].lower():
        s.append('satellit')
    if 'haybale' in p:
        s.append('heu')
    if '5_memes/rock' in p:
        s.append('stein')
    return s


def elektrik_stufe(v, kat, ep, mods):
    mil = kat in ('PANZER', 'MIL_RAD', 'FLUG_MIL', 'HELI_MIL') or (kat == 'BOOT' and ist_militaer(v))
    if kat == 'FAHRRAD':
        return None
    if ep == 'antik':
        return 'antik'
    if mil:
        return 'mil_alt' if ep == 'alt' else 'mil'
    if ep == 'alt':
        return 'alt' if kat not in ('ANHAENGER', 'RAHMEN', 'KLEIN') else None
    if kat in ('FLUG', 'HELI', 'SCHIENE'):
        return 3
    if kat in ('BUS', 'LKW', 'LUFTSCHIFF') or set(mods) & {'polizei', 'feuerwehr', 'rettung', 'luxus', 'sport'}:
        return 2
    if kat == 'AGRAR' and not any(t.startswith('engine') for t in v['types']):
        return 'anh'
    if kat in ('PKW', 'ZWEIRAD', 'BOOT', 'SCHWER', 'AGRAR'):
        return 1
    if kat == 'ANHAENGER':
        return 'anh'
    return None


# Ersatz fuer Werkstoffe, die es vor etwa 1970 nicht gab: (Ersatz, Mengenfaktor)
ERSATZ_ALT = {'plastik': ('holz', 0.5), 'hdpe': ('leder', 0.5), 'carbonplatte': ('stahlplatte', 1),
              'carbonfaser': ('leder', 0.5), 'legierung': ('stahlplatte', 1)}

# gibt es bei alten Fahrzeugen nicht (Panzer des Zweiten Weltkriegs ohne Uranpanzerung)
NUR_NEU = {'uran'}

ELEKTRIK['anh'] = [('kupferkabel', 16, 0.5, 1), ('lv_spule', 2, 0.5, 2), ('gallium', 1, 0, 3)]


class Rezept:
    def __init__(self):
        self.z = collections.OrderedDict()  # schluessel -> [menge, prio, herkunft]

    def add(self, key, menge, prio, herkunft, summe=True):
        menge = int(math.ceil(menge))
        if menge <= 0:
            return
        if key in self.z:
            e = self.z[key]
            e[0] = e[0] + menge if summe else max(e[0], menge)
            e[1] = min(e[1], prio)
        else:
            self.z[key] = [menge, prio, herkunft]


def menge(base, t, e):
    return max(1, int(round(base * (t ** e))))


def stapel_von(key):
    return M[key].stapel


def kappe(key, q, bauteil_slots=None):
    z = M[key]
    if bauteil_slots:
        return min(q, z.stapel * bauteil_slots)
    return min(q, z.stapel, KAPPE[z.seltenheit])


def slots(rez):
    return sum(int(math.ceil(e[0] / float(stapel_von(k)))) for k, e in rez.z.items())


def entferne(rez, prio, budget, schritte, nur_vorlagen=False):
    """Entfernt Zeilen einer Prioritaet, bis das Rezept passt. Es wird reihum aus der Herkunft mit den meisten
    Kandidaten gestrichen (jeweils die zuletzt hinzugefuegte Zeile), damit kein Bereich ganz wegfaellt."""
    gruppen = collections.OrderedDict()
    for k, e in rez.z.items():
        if e[1] == prio and not (nur_vorlagen and e[2] == 'pack'):
            gruppen.setdefault(e[2], []).append(k)
    while slots(rez) > budget and any(gruppen.values()):
        h = max((h for h in gruppen if gruppen[h]), key=lambda h: len(gruppen[h]))
        key = gruppen[h].pop()
        del rez.z[key]
        schritte.append('-' + key)


def exotisch(key):
    """seltene Werkstoffe und milifis Elemente - von ihnen bleiben beim Begrenzen immer ein paar"""
    z = M[key]
    return z.seltenheit >= 1 or (z.mod == 'milifi' and z.iv.startswith('oredict:ingot'))


def begrenzen(rez, n_max, schritte, rang=lambda key: 9):
    """Hoechstens n_max verschiedene Zutaten. Die Bauteile des Packs bleiben (bei zu vielen fallen die mit dem
    kleinsten Rang weg, damit MIN_VORLAGE Zeilen der Vorlagen bleiben); von den Vorlagen bleiben bis zu drei
    exotische Werkstoffe und reihum je Bereich (Karosserie, Antrieb, Elektrik ...) die wichtigsten Zeilen. Die
    uebrigen Zeilen der Vorlagen mit mehr als einem Stueck bekommen dafuer mehr Menge (bis zum Doppelten)."""
    keys = list(rez.z)
    vorher = len(keys)
    if vorher <= n_max:
        return
    pack = [k for k in keys if rez.z[k][2] == 'pack']
    rest = [k for k in keys if rez.z[k][2] != 'pack']
    mindest = min(len(rest), MIN_VORLAGE)
    while pack and len(pack) > max(0, n_max - mindest):
        k = min(reversed(pack), key=rang)
        pack.remove(k)
        del rez.z[k]
        schritte.append('-' + k)
    budget = n_max - len(pack)
    quote = 3 if budget >= 10 else 2 if budget >= 6 else 1 if budget >= 3 else 0
    exo = sorted((k for k in rest if exotisch(k)), key=lambda k: (rez.z[k][1], -M[k].seltenheit, keys.index(k)))
    gewaehlt = exo[:quote][:budget]
    gruppen = collections.OrderedDict()
    for k in rest:
        gruppen.setdefault(rez.z[k][2], []).append(k)
    for prio in (1, 2, 3):
        weiter = True
        while weiter and len(gewaehlt) < budget:
            weiter = False
            for ks in gruppen.values():
                k = next((k for k in ks if rez.z[k][1] == prio and k not in gewaehlt), None)
                if k is not None and len(gewaehlt) < budget:
                    gewaehlt.append(k)
                    weiter = True
    for k in rest:
        if k not in gewaehlt:
            del rez.z[k]
            schritte.append('-' + k)
    f = min(2.0, (vorher / float(len(rez.z))) ** 0.5)
    for k, e in rez.z.items():
        if e[2] != 'pack' and e[0] >= 2:  # Einzelstuecke (Lichtmaschine, Kuehler, seltene Elemente) bleiben einzeln
            e[0] = kappe(k, int(math.ceil(e[0] * f)))


def variantenzeilen(listen):
    """groesste Zahl Zutaten in einer Liste der Varianten (alle Alternativen; auch leere Eintraege der Packs
    belegen ein Feld)"""
    return max([len(l or []) for l in listen] or [0])


def einpassen(rez, budget, schritte, name):
    """Passt ein Rezept in das Inventar: Zugaben weg, Bauteile auf weniger Plaetze, wichtige Zeilen weg, notfalls
    Kernzeilen der Vorlagen (nie die Bauteile des Packs)."""
    # a) Zugaben (Prio 3) entfernen
    entferne(rez, 3, budget, schritte)
    # b) Bauteile mit mehreren Plaetzen auf einen Platz kuerzen (groesste zuerst)
    while slots(rez) > budget:
        multi = [(int(math.ceil(e[0] / float(stapel_von(k)))), k) for k, e in rez.z.items()
                 if e[0] > stapel_von(k)]
        if not multi:
            break
        n, key = max(multi)
        rez.z[key][0] = stapel_von(key) * (n - 1)
        schritte.append('~' + key)
    # c) wichtige Zeilen (Prio 2) entfernen
    entferne(rez, 2, budget, schritte)
    # d) notfalls auch Kernzeilen der Vorlagen (nie die Bauteile des Packs)
    entferne(rez, 1, budget, schritte, nur_vorlagen=True)
    if slots(rez) > budget:
        raise SystemExit('passt nicht: %s (%d > %d)' % (name, slots(rez), budget))


class Ctx:
    """Was teile.py braucht"""
    PLAETZE = PLAETZE
    MAX_SLOTS_BAUTEIL = MAX_SLOTS_BAUTEIL
    Rezept = None

    def __init__(self, **kw):
        self.__dict__.update(kw)
        self.Rezept = Rezept
        self.kappe = kappe
        self.menge = menge
        self.einpassen = einpassen
        self.begrenzen = begrenzen
        self.variantenzeilen = variantenzeilen
        self.MAX_ZUTATEN = MAX_ZUTATEN


def zyklen(abh):
    """abh: Definition -> Definitionen, die ihr Rezept verlangt. Liefert einen Zyklus oder None."""
    farbe = {}
    for start in abh:
        if farbe.get(start):
            continue
        stapel = [(start, iter(sorted(abh.get(start, ()))))]
        farbe[start] = 1
        pfad = [start]
        while stapel:
            knoten, it = stapel[-1]
            nxt = next(it, None)
            if nxt is None:
                farbe[knoten] = 2
                stapel.pop()
                pfad.pop()
                continue
            if farbe.get(nxt) == 1:
                return pfad[pfad.index(nxt):] + [nxt]
            if not farbe.get(nxt) and nxt in abh:
                farbe[nxt] = 1
                stapel.append((nxt, iter(sorted(abh.get(nxt, ())))))
                pfad.append(nxt)
    return None


def main(work, tellme, out_txt, out_csv):
    V = json.load(open(os.path.join(work, 'fahrzeuge.json')))
    items = {k.lower(): v for k, v in json.load(open(os.path.join(work, 'items.json'))).items()}
    parts = {}
    for e in iter_defs(os.path.join(work, 'packs.jsonl')):
        if e['typ'] == 'parts' and isinstance(e.get('d'), dict):
            parts[(e['packid'].lower(), e['system'].lower())] = e['d']
    tm = json.load(open(tellme))
    have = {(reg, meta) for mod, reg, meta, name, keys in tm['rows']}
    ore = tm['ore']
    # Katalog pruefen
    for key, z in M.items():
        p = z.iv.split(':')
        ok = p[1] in ore if p[0] == 'oredict' else (
            items.get((p[0] + ':' + p[1]).lower()) is not None if p[0] == 'mts' else (p[0] + ':' + p[1], p[2]) in have)
        if not ok:
            raise SystemExit('Katalogeintrag fehlt im Modpack: %s %s' % (key, z.iv))

    nach_iv = {z.iv.lower(): k for k, z in M.items()}

    def bauteil(reg):
        """mts-Bauteil aus einem Originalrezept -> Katalogschluessel (wird bei Bedarf angelegt) und Teileart"""
        it = items.get(reg)
        if it is None:
            return None, None
        key = nach_iv.get(reg + ':0', 'pack:' + reg)
        if key not in M:
            name = re.sub(r'§.', '', it['name'] or reg).strip()
            M[key] = Zutat(reg + ':0', name, it['pack'], int(it['stack'] or 1), 0)
        art = None
        if it['typ'] == 'parts':
            pd = parts.get((it['pack'].lower(), it['sys'].lower()))
            if pd is not None:
                art = part_kind(pd)[0]
        return key, art

    im_spiel = {reg.lower() for mod, reg, meta, name, keys in tm['rows'] if reg.startswith('mts:')}
    tm_namen = {}
    for mod, reg, meta, name, keys in tm['rows']:
        tm_namen.setdefault((reg.lower(), meta), name)

    def bauteil_iv(reg):
        """wie bauteil, auch fuer IV-Grundausstattung (mts:mts.key ...), die IV per Vanilla-Rezept herstellt"""
        key, art = bauteil(reg)
        if key is None and reg in im_spiel:
            key = 'pack:' + reg
            if key not in M:
                M[key] = Zutat(reg + ':0', tm_namen.get((reg, '0'), reg), 'Immersive Vehicles', 1, 0)
        return key

    fehlende = collections.Counter()

    def rang_bauteil(key):
        """Rang eines Bauteils des Packs beim Begrenzen (RANG_BAUTEIL; Grundausstattung von IV bleibt)"""
        it = items.get(':'.join(M[key].iv.lower().split(':')[:2]))
        return RANG_BAUTEIL.get(it['typ'], 9) if it else 9

    # --- Etappen 2 und 3: Teile, Munition, Instrumente, Items, Deko, Strassen und Pfosten (tl.PACKS) -----------
    ctx = Ctx(items=items, nach_iv=nach_iv, fehlende=fehlende, bauteil_iv=bauteil_iv, rang_bauteil=rang_bauteil,
              ore_lower={k.lower(): (v[0][2], 'oredict:' + k) for k, v in ore.items() if v},
              have_lower={(reg.lower(), meta): name for (reg, meta), name in tm_namen.items()})
    tdefs, gesehen, doppelt_t = [], set(), 0
    # derselbe Systemname mit mehreren Arten (Fahrzeug und Teil ...) braeuchte Schluessel mit /subName
    arten_je_name = collections.defaultdict(set)
    for e in iter_defs(os.path.join(work, 'packs.jsonl')):
        if e['packid'].lower() in tl.PACKS and isinstance(e.get('d'), dict):
            arten_je_name[(e['packid'].lower(), e['system'].lower())].add(e['typ'])
    for e in iter_defs(os.path.join(work, 'packs.jsonl')):
        if e['packid'].lower() not in tl.PACKS or e['typ'] == 'vehicles' or not isinstance(e.get('d'), dict):
            continue
        d = e['d']
        subs = [sd for sd in (d.get('definitions') or []) if isinstance(sd, dict)] or [{'subName': ''}]
        regs = [('mts:%s.%s%s' % (e['packid'], e['system'], sd.get('subName', '') or '')).lower() for sd in subs]
        if not any(r in im_spiel for r in regs):
            continue
        name = (e['packid'].lower(), e['system'].lower())
        if len(arten_je_name[name]) > 1:
            raise SystemExit('Systemname doppelt im Pack, Schluessel mit /subName noetig: %s:%s' % name)
        if name in gesehen:  # dieselbe Definition in zwei Ordnern: im Spiel ein Item
            doppelt_t += 1
            continue
        gesehen.add(name)
        tdefs.append((e['packid'], e['typ'], e['path'], e['system'], d))
    tdefs.sort(key=lambda x: (x[0].lower() != tl.PACKS[0], x[0].lower(), x[1], x[2]))
    # fuer den Test der Java-Seite (IvRecipesTest): Definitionen mit Originalrezept und Varianten wie bei IV
    dump = []
    for pack, typ, path, sys_, d in tdefs:
        g = d.get('general') if isinstance(d.get('general'), dict) else {}
        subs = [sd for sd in (d.get('definitions') or []) if isinstance(sd, dict)] or [{'subName': ''}]
        dump.append(dict(pack=pack, sys=sys_, typ=typ,
                         mats=g.get('materialLists') or ([g['materials']] if g.get('materials') is not None else None),
                         extras=[[sd.get('subName', '') or '', sd.get('extraMaterialLists') or
                                  ([sd['extraMaterials']] if sd.get('extraMaterials') is not None else None)]
                                 for sd in subs]))
    json.dump(dump, open(os.path.join(work, 'teile.json'), 'w'))
    teil_rezepte, gesperrt = tl.Teile(ctx).erzeuge(tdefs)
    milifi_regs = {r.lower() for x in teil_rezepte for r in x['regs']}

    # --- Etappe 1: Fahrzeuge ---------------------------------------------------------------------------------------
    # doppelte Systemnamen in einem Pack (gleicher Name in verschiedenen Ordnern)
    namen = collections.Counter((v['pack'].lower(), v['sys'].lower()) for v in V)
    zeilen, uebersicht = [], []
    stat = collections.Counter()
    abh_roh = {}  # Definition -> (eigene Registry-Namen, Zutaten) fuer die Pruefung auf Kreise
    fahrzeug_regs = {('mts:%s.%s%s' % (v['pack'], v['sys'], sub)).lower() for v in V for sub, em in v['extras']}
    schluessel_da = set()
    for v in sorted(V, key=lambda v: (v['pack'].lower(), v['sys'].lower(), v['path'])):
        # nur Fahrzeuge, die es im Spiel gibt (Aktivator-Ordner der Packs, siehe load.py)
        regs = ['mts:%s.%s%s' % (v['pack'], v['sys'], sub) for sub, em in v['extras']] or \
            ['mts:%s.%s' % (v['pack'], v['sys'])]
        if not any(r.lower() in im_spiel for r in regs):
            stat['nicht im Spiel'] += 1
            continue
        kat = kategorie(v)
        ref, tmin, tmax = KATEGORIEN[kat]
        t = min(tmax, max(tmin, (v['mass'] or ref) / float(ref)))
        ep = epoche(v)
        mods = sonder(v, kat)
        rez = Rezept()
        # 1. Bauteile aus dem Originalrezept (erste Alternative)
        arten = collections.Counter()
        for s in (v['mats'][0] if v['mats'] else []):
            if not isinstance(s, str):
                continue
            p = s.strip().split(':')
            if p[0] != 'mts' or len(p) < 2:
                continue
            reg = (p[0] + ':' + p[1]).lower()
            key, art = bauteil(reg)
            if key is None:
                fehlende[reg] += 1
                continue
            rezept_im_pack = (items[reg]['mats'] or []) + (items[reg]['extra'] or [])
            if reg not in fahrzeug_regs and reg not in milifi_regs and not any(l for l in rezept_im_pack):
                fehlende[reg + ' (ohne Rezept im Pack)'] += 1  # niemand koennte es herstellen
                continue
            q = int(p[-1]) if len(p) >= 4 and p[-1].isdigit() else 1
            arten[art] += q
            prio = 3 if 'metal_pile' in reg else 1
            rez.add(key, kappe(key, q, MAX_SLOTS_BAUTEIL), prio, 'pack', summe=False)
        # 2. Grundvorlage der Kategorie
        for key, q, e, prio in BASIS[kat]:
            if ep in ('alt', 'antik') and key in ERSATZ_ALT:
                key, f = ERSATZ_ALT[key]
                q = max(1, q * f)
            if ep in ('alt', 'antik') and key in NUR_NEU:
                continue
            rez.add(key, kappe(key, menge(q, t, e)), prio, 'basis', summe=False)
        # 3. Antrieb aus Standardmotoren, wenn das Originalrezept keinen Motor verlangt
        motoren = collections.Counter()
        obus = 'trolley' in ' '.join(v['types']).lower()
        for k, sub, name in v['defaults']:
            if k == 'engine':
                a = {'otto': 'otto', 'diesel': 'diesel', 'electric': 'obus' if obus else 'elektro', 'jet': 'jet',
                     'heli': 'heli', 'aircraft': 'aircraft', 'boat': 'boot'}.get(sub, 'otto')
                if kat in ('LKW', 'BUS', 'SCHWER', 'AGRAR', 'SCHIENE', 'PANZER', 'MIL_RAD') and a == 'otto':
                    a = 'diesel'
                if kat in ('FLUG', 'FLUG_MIL') and a == 'otto':
                    a = 'aircraft'
                if kat == 'BOOT' and a == 'otto':
                    a = 'boot'
                motoren[a] += 1
        if not arten['engine'] and kat != 'FAHRRAD':
            for a, n in motoren.items():
                f = n ** 0.8
                for key, q, e, prio in ANTRIEB[a]:
                    if ep in ('alt', 'antik') and key in ('platin', 'rhodium', 'cer', 'zirkon', 'gallium'):
                        continue
                    rez.add(key, kappe(key, menge(q * f, t, e * 0.5)), prio, 'antrieb')
        # 4. Zuschlaege fuer Raeder, Ketten, Kufen, Sitze, Waffen, Propeller
        dk = collections.Counter(k for k, s, n in v['defaults'])
        gun_defaults = sum(1 for k, s, n in v['defaults']
                           if k == 'gun' and not WAFFEN_ZIVIL.match(s if (s or '').startswith('gun') else 'gun_' + s))
        leicht = kat in ('FLUG', 'FLUG_MIL', 'HELI', 'HELI_MIL', 'ZWEIRAD') or 'sport' in mods
        zuschlag = []
        if not arten['wheel']:
            zuschlag.append((JE_RAD_LEICHT if leicht else JE_RAD, dk['wheel']))
        if not arten['tread']:
            zuschlag.append((JE_KETTE, dk['tread']))
        zuschlag.append((JE_KUFE, dk['skid'] + dk['pontoon']))
        if not arten['seat']:
            zuschlag.append((JE_SITZ, dk['seat']))
        if kat in ('PANZER', 'MIL_RAD', 'FLUG_MIL', 'HELI_MIL', 'BOOT') and not arten['gun']:
            zuschlag.append((JE_WAFFE, gun_defaults))
        if not arten['propeller']:
            zuschlag.append((JE_PROPELLER, dk['propeller']))
        for liste, n in zuschlag:
            if n <= 0 or kat in ('KLEIN', 'FAHRRAD'):
                continue
            for key, q, prio in liste:
                if ep in ('alt', 'antik') and key == 'carbonplatte':
                    key = 'holz' if ep == 'antik' else 'aluplatte'
                rez.add(key, kappe(key, q * n), prio, 'zuschlag')
        # 5. Elektrik
        stufe = elektrik_stufe(v, kat, ep, mods)
        if stufe is not None:
            for key, q, e, prio in ELEKTRIK[stufe]:
                rez.add(key, kappe(key, menge(q, t, e)), prio, 'elektrik', summe=False)
        # 6. Sonderausstattung
        for s in mods:
            for key, q, e, prio in SONDER[s]:
                rez.add(key, kappe(key, menge(q, t, e)), prio, s)
        # Mengen nach dem Zusammenfuehren noch einmal begrenzen
        for key, e in rez.z.items():
            e[0] = kappe(key, e[0], MAX_SLOTS_BAUTEIL if key.startswith('pack:') else None)
        # 7. In das Inventar einpassen: Platz fuer die Variantenzutaten lassen
        extra = 0
        for sub, em in v['extras']:
            n = 0
            for s in (em[0] if em else []):
                p = s.split(':') if isinstance(s, str) else []
                if len(p) < 3:
                    continue
                q = int(p[-1]) if p[-1].isdigit() else 1
                st = 64
                if p[0] == 'mts':
                    it = items.get((p[0] + ':' + p[1]).lower())
                    st = int(it['stack'] or 1) if it else 1
                n += int(math.ceil(q / float(st)))
            extra = max(extra, n)
        budget = PLAETZE - extra
        schritte = []
        # hoechstens MAX_ZUTATEN verschiedene Zutaten samt denen der Variante (eine Seite der Werkbank)
        zeilen_var = max([variantenzeilen(em or []) for sub, em in v['extras']] or [0])
        begrenzen(rez, MAX_ZUTATEN - zeilen_var, schritte, rang_bauteil)
        einpassen(rez, budget, schritte, '%s:%s' % (v['pack'], v['sys']))
        # Ausgabe
        teile = ['%s:%d' % (M[k].iv, e[0]) for k, e in rez.z.items()]
        ivs = [M[k].iv.lower() for k in rez.z]
        if len(set(ivs)) != len(ivs):
            raise SystemExit('doppelte Zutat in %s:%s' % (v['pack'], v['sys']))
        if namen[(v['pack'].lower(), v['sys'].lower())] > 1:
            erste = v['extras'][0][0] if v['extras'] else ''
            schluessel = '%s:%s/%s' % (v['pack'], v['sys'], erste)
        else:
            schluessel = '%s:%s' % (v['pack'], v['sys'])
        if schluessel.lower() in schluessel_da:  # gleiche Definition in zwei Aktivator-Ordnern
            stat['doppelt'] += 1
            continue
        schluessel_da.add(schluessel.lower())
        zeilen.append('%s=%s' % (schluessel, ';'.join(teile)))
        abh_roh[schluessel.lower()] = (regs, [M[k].iv for k in rez.z])
        uebersicht.append(dict(
            pack=v['pack'], system=v['sys'], name=re.sub(r'§.', '', v['name'] or ''), kategorie=NAMEN[kat],
            epoche=ep, sonder=' '.join(mods), masse=v['mass'], faktor='%.2f' % t, zutaten=len(rez.z),
            plaetze=slots(rez), varianten_plaetze=extra,
            rezept='; '.join('%d %s' % (e[0], M[k].name) for k, e in rez.z.items()),
            gekuerzt=' '.join(schritte)))
        stat[kat] += 1

    # Etappen 2 und 3 ausgeben
    teil_zeilen, tstat = [], collections.Counter()
    for x in teil_rezepte:
        rez = x['rez']
        ivs = [M[k].iv.lower() for k in rez.z]
        if len(set(ivs)) != len(ivs):
            raise SystemExit('doppelte Zutat in %s:%s' % (x['pack'], x['sys']))
        schluessel = '%s:%s' % (x['pack'], x['sys'])
        teil_zeilen.append('%s=%s' % (schluessel, ';'.join('%s:%d' % (M[k].iv, e[0]) for k, e in rez.z.items())))
        abh_roh[schluessel.lower()] = (x['regs'], [M[k].iv for k in rez.z])
        uebersicht.append(dict(
            pack=x['pack'], system=x['sys'], name=x['name'], kategorie=tl.T[x['art']]['name'], epoche='',
            sonder=x['art'], masse=x['masse'], faktor='%.2f' % x['t'], zutaten=len(rez.z), plaetze=slots(rez),
            varianten_plaetze=x['extra'], rezept='; '.join('%d %s' % (e[0], M[k].name) for k, e in rez.z.items()),
            gekuerzt=' '.join(x['schritte'])))
        tstat[x['typ']] += 1
    for pack, sys_, grund in gesperrt:
        uebersicht.append(dict(pack=pack, system=sys_, name='', kategorie='ohne Rezept (gesperrt)', epoche='',
                               sonder='', masse='', faktor='', zutaten='', plaetze='', varianten_plaetze='',
                               rezept=grund, gekuerzt=''))
    # keine Kreise: kein Rezept darf (ueber andere milifi-Rezepte) sich selbst verlangen
    def_von = {r.lower(): d for d, (regs, z) in abh_roh.items() for r in regs}
    abh = {d: {def_von[':'.join(iv.lower().split(':')[:2])] for iv in z
               if ':'.join(iv.lower().split(':')[:2]) in def_von} for d, (regs, z) in abh_roh.items()}
    kreis = zyklen(abh)
    if kreis:
        raise SystemExit('Rezepte im Kreis: ' + ' -> '.join(kreis))

    datum = datetime.date.today().isoformat()
    with open(out_txt, 'w', encoding='utf-8', newline='\n') as f:
        f.write('# milifi - Rezepte fuer Immersive Vehicles: %d Fahrzeuge; %d Teile, Munition, Instrumente, Items, '
                'Deko, Strassen und Pfosten aus %d Packs\n'
                % (len(zeilen), len(teil_zeilen), len({x['pack'] for x in teil_rezepte})))
        f.write('# Erzeugt von python/iv_rezepte/generate.py am %s - nicht von Hand bearbeiten.\n' % datum)
        f.write('# Format: packID:systemName=Zutat;Zutat;...  (packID:systemName/subName, wenn ein Systemname im\n')
        f.write('# Pack mehrfach vorkommt). Zutaten wie in IV: domain:name:meta:anzahl oder oredict:name:anzahl.\n')
        f.write('# --- Fahrzeuge\n')
        for z in zeilen:
            f.write(z + '\n')
        pack = None
        for x, z in zip(teil_rezepte, teil_zeilen):
            if x['pack'] != pack:
                pack = x['pack']
                f.write('# --- %s: Teile, Munition, Instrumente, Items, Deko, Strassen und Pfosten\n' % pack)
            f.write(z + '\n')
    with open(out_csv, 'w', encoding='utf-8-sig', newline='') as f:
        w = csv.DictWriter(f, fieldnames=list(uebersicht[0].keys()), delimiter=';')
        w.writeheader()
        w.writerows(uebersicht)
    print(len(zeilen), 'Fahrzeug-Rezepte:', dict(stat))
    print(len(teil_zeilen), 'Teile-Rezepte:', dict(tstat), '- ohne Rezept:', len(gesperrt), '- doppelt:', doppelt_t)
    zs = [u['zutaten'] for u in uebersicht if u['zutaten'] != '']
    ps = [u['plaetze'] for u in uebersicht if u['plaetze'] != '']
    print('Zutaten je Rezept: min %d, Median %d, max %d' % (min(zs), sorted(zs)[len(zs) // 2], max(zs)))
    print('Inventarplaetze: min %d, Median %d, max %d' % (min(ps), sorted(ps)[len(ps) // 2], max(ps)))
    if fehlende:
        print('Bauteile aus Originalrezepten, die es nicht gibt (weggelassen):', dict(fehlende))
    return uebersicht


if __name__ == '__main__':
    main(*sys.argv[1:5])
