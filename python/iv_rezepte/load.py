"""Liest die mit Gson (lenient, wie IV) umgewandelten Pack-Definitionen aus packs.jsonl.

Pfade wie bei IV: assets/<packID>/jsondefs/<typ>/... oder, mit Aktivator-Ordnern aus packdefinition.json,
assets/<packID>/<jsondefs...>/jsondefs/<typ>/... (z. B. IV-Vanity: jsondefsivv, jsondefscs; UNU Parts: jsondefs).
Ob ein Aktivator-Ordner im Spiel geladen ist, entscheidet generate.py ueber die TellMe-Liste.
"""
import json, re

AKTIVATOR = re.compile(r'assets/([^/]+)/(jsondefs[^/]*)/jsondefs/(.*)\.json$')
EINFACH = re.compile(r'assets/([^/]+)/jsondefs/(.*)\.json$')


def iter_defs(jsonl):
    with open(jsonl, encoding='utf-8') as f:
        for line in f:
            e = json.loads(line)
            m = AKTIVATOR.match(e['entry'])
            if m:
                packid, ordner, rest = m.groups()
            else:
                m = EINFACH.match(e['entry'])
                if not m:
                    continue
                (packid, rest), ordner = m.groups(), ''
            parts = rest.split('/')
            r = dict(jar=e['jar'], packid=packid, ordner=ordner, typ=parts[0], path='/'.join(parts[1:]),
                     system=parts[-1])
            if 'error' in e:
                r['error'] = e['error']
            else:
                r['d'] = e['d']
            yield r
