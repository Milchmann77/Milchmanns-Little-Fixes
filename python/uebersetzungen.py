#!/usr/bin/env python3
r"""
Texte fuer andere Mods, die selbst keine (vollstaendigen) mitbringen - auf Deutsch und in
weiteren Sprachen (--sprache, Standard de_de; Norwegisch Bokmaal heisst in Minecraft 1.12 no_no).

Milifi liefert dafuer je Sprache eine einzige Sprachdatei aus:

    src/main/resources/assets/minecraft/lang/de_de.lang    (no_no.lang ...)

Sie steht absichtlich im Namensraum "minecraft". Den liest das Spiel als ersten, gleich nach
Minecraft selbst und noch vor allen Mods; was spaeter kommt, gewinnt. Bringt ein Mod (oder ein
Ressourcenpaket) einen Text selbst auf Deutsch mit, sieht man deshalb immer dessen Fassung -
auch wenn er ihn erst in einer spaeteren Version bekommt. Milifi fuellt nur die Luecken.
Texte, die Minecraft selbst hat (uebersetzungen/_vanilla.txt), fasst das Skript nie an.

IC2 liest seine Texte nicht aus .lang-Dateien, sondern aus lang_ic2/*.properties. Fuer IC2
schreibt das Skript deshalb zusaetzlich assets/ic2/lang_ic2/de_de.properties.

Die Uebersetzungen selbst stehen in python/uebersetzungen/<namensraum>.lang - eine Datei je
Namensraum (der Ordner unter assets/ im Mod), fuer IC2 in uebersetzungen/ic2.properties; fuer
andere Sprachen in einem Unterordner mit ihrem Namen (python/uebersetzungen/no_no/...). Jede
Zeile wie in der Sprachdatei des Mods, darueber als Kommentar der englische Text, aus dem sie
entstanden ist:

    # en: Basic Capacitor
    item.item_basic_capacitor.name=Einfacher Kondensator

Escapes, Platzhalter und Farbcodes (\n, %s, %1$s, {0}, \u00a7a ...) schreibt man genau so wie
im englischen Text des Mods. Steht dort spaeter ein anderer englischer Text, meldet das Skript
die Zeile als veraltet und laesst sie weg, bis jemand sie anpasst. Eine Zeile, die gleich dem
Englischen ist, heisst "bleibt so" (Eigennamen, Abkuerzungen); sie landet nicht in der Ausgabe,
gilt aber als erledigt.

Manche Mods fragen nach Schluesseln, die sie selbst gar nicht mitbringen - Tinkers' Construct zum
Beispiel nach material.iron.prefix, um aus "Eisen Hacke" eine "Eisen-Hacke" zu machen. So einen
zusaetzlichen Text leitet statt "# en:" die Zeile "# neu: <wozu>" ein.

Manche Mods haben in ihrer eigenen Datei der Zielsprache Texte stehen lassen, die noch englisch
sind - ganze Handbuecher. Was ein Mod selbst mitbringt, gewinnt aber gegen jede Sprachdatei von
milifi. Diese Texte tauscht deshalb milifi beim Laden aus (client/ReplacedTexts), aus

    src/main/resources/assets/milifi/ersatztexte/de_de.lang    (no_no.lang ...)

und nur, solange der Mod noch genau den Text mitbringt, den dieses Skript gesehen hat (sein
Hashwert steht vor dem Schluessel): Uebersetzt ihn der Mod in einer neuen Version selbst, gilt
wieder seiner. Uebersetzt werden sie wie alle anderen in python/uebersetzungen/<namensraum>.lang.
Steht in der Datei des Mods nicht der heutige englische Text, sondern ein anderer (oft der einer
aelteren Version), nennt ihn eine zweite Zeile, sonst bleibt der Text des Mods:

    # en: Smelts ores twice as fast.
    # statt: Smelts ores.
    tile.example.desc=Schmilzt Erze doppelt so schnell.

Aufruf im Ordner D:\MCP\python:

    python uebersetzungen.py               baut die Sprachdateien aus den Uebersetzungen
    python uebersetzungen.py --bericht     zeigt je Mod, wie viele Texte noch fehlen
    python uebersetzungen.py --offen       schreibt die fehlenden Texte nach uebersetzungen/offen/

    --mods <ordner>     wo die Mods liegen (mehrfach moeglich); Standard: MODS unten
    --sprache <code>    Zielsprache wie in Minecraft, z.B. no_no (Standard: de_de)
    --kurz <n>          bis zu so vielen Woertern gilt ein Text als kurz (Bericht, --offen)

Braucht nur Python 3.6 oder neuer, keine weiteren Pakete.
"""
import argparse
import io
import json
import os
import re
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
MODS = [r"D:\MultiMC\instances\Revelation--\.minecraft\mods"]
VANILLA = os.path.join(HERE, "uebersetzungen", "_vanilla.txt")
RESOURCES = os.path.join(HERE, "..", "src", "main", "resources")
IC2_MEMORY = "ic2.properties"

# Die Zielsprache und was an ihr haengt - gesetzt von use_language (Standard: Deutsch).
LANG = None
MEMORY = TODO = OUTPUT = OUTPUT_IC2 = OUTPUT_REPLACED = None

# So heissen die Sprachen in den Kopfzeilen der erzeugten Dateien.
LANG_NAMES = {"de_de": "Deutsche", "no_no": "Norwegische (Bokmaal)"}

# Andere Codes derselben Sprache, die das Spiel fuer diese Sprache nicht laedt: Mods fuer neuere
# Minecraft-Versionen bringen Norwegisch (Bokmaal) als nb_no mit, 1.12 kennt nur no_no. Ihre
# Texte nimmt das Skript wie eine falsch geschriebene Datei (Scan.unloaded).
OTHER_CODES = {"no_no": ("nb_no",)}


def use_language(lang):
    """Zielsprache setzen: Deutsch wie bisher direkt in uebersetzungen/, andere Sprachen in
    uebersetzungen/<code>/."""
    global LANG, MEMORY, TODO, OUTPUT, OUTPUT_IC2, OUTPUT_REPLACED
    LANG = lang
    MEMORY = os.path.join(HERE, "uebersetzungen") if lang == "de_de" else os.path.join(HERE, "uebersetzungen", lang)
    TODO = os.path.join(MEMORY, "offen")
    OUTPUT = os.path.join("assets", "minecraft", "lang", lang + ".lang")
    OUTPUT_IC2 = os.path.join("assets", "ic2", "lang_ic2", lang + ".properties")
    OUTPUT_REPLACED = os.path.join("assets", "milifi", "ersatztexte", lang + ".lang")


use_language("de_de")

# Namensraeume, die nie in die Ausgabe gehoeren: milifi selbst und Forge.
SKIP_DOMAINS = {"milifi", "forge", "fml"}

# So macht das Spiel beim Laden einer normalen Sprachdatei aus %d, %.1f, %2$d ... ein %s
# (net.minecraft.client.resources.Locale.PATTERN).
LOCALE_PATTERN = re.compile(r"%(\d+\$)?[\d\.]*[df]")


# --------------------------------------------------------------------------
# Sprachdateien lesen - genau so wie Minecraft 1.12.2 und Forge
# --------------------------------------------------------------------------

def java_lines(text):
    """Zeilen wie BufferedReader.readLine: getrennt nur an \\r\\n, \\n und \\r."""
    return re.split(r"\r\n|\n|\r", text)


def java_trim(s):
    """String.trim(): schneidet vorn und hinten alles bis einschliesslich Leerzeichen ab."""
    a, b = 0, len(s)
    while a < b and ord(s[a]) <= 32:
        a += 1
    while b > a and ord(s[b - 1]) <= 32:
        b -= 1
    return s[a:b]


def decode_utf8(data):
    """Wie InputStreamReader mit UTF-8: kaputte Bytes werden zu U+FFFD, ein BOM bleibt stehen."""
    return data.decode("utf-8", "replace")


def is_escaped_file(text):
    """FMLCommonHandler.loadLanguage: eine Kommentarzeile "#PARSE_ESCAPES" schaltet die ganze
    Datei auf java.util.Properties um (mit \\n, \\uXXXX ...)."""
    for line in java_lines(text):
        if line and line[0] == "#" and java_trim(line[1:]) == "PARSE_ESCAPES":
            return True
    return False


def plain_runtime(raw):
    """Was aus einem Wert einer normalen Sprachdatei im Spiel wird."""
    return LOCALE_PATTERN.sub(lambda m: "%" + (m.group(1) or "") + "s", raw)


def plain_entries(text):
    """Locale.loadLocaleData: schluessel=wert je Zeile, nichts wird getrimmt, # ist Kommentar.
    Liefert (schluessel, roh, im_spiel)."""
    out = []
    for line in java_lines(text):
        if not line or line[0] == "#":
            continue
        parts = line.split("=", 1)
        if len(parts) == 2:
            out.append((parts[0], parts[1], plain_runtime(parts[1])))
    return out


def _properties_logical_lines(text):
    """java.util.Properties.LineReader: logische Zeilen, Fortsetzung mit \\ am Zeilenende."""
    lines = []
    buf = []
    skip_ws = True
    is_comment = False
    is_new = True
    appended = False
    backslash = False
    skip_lf = False
    for c in text:
        if skip_lf:
            skip_lf = False
            if c == "\n":
                continue
        if skip_ws:
            if c in " \t\f":
                continue
            if not appended and c in "\r\n":
                continue
            skip_ws = False
            appended = False
        if is_new:
            is_new = False
            if c in "#!":
                is_comment = True
                continue
        if c not in "\n\r":
            buf.append(c)
            backslash = (not backslash) if c == "\\" else False
            continue
        if is_comment or not buf:
            is_comment = False
            is_new = True
            skip_ws = True
            backslash = False
            buf = []
            continue
        if backslash:
            buf.pop()
            skip_ws = True
            appended = True
            backslash = False
            if c == "\r":
                skip_lf = True
            continue
        lines.append("".join(buf))
        buf = []
        is_new = True
        skip_ws = True
    if buf and not is_comment:
        if backslash:
            buf.pop()
        lines.append("".join(buf))
    return lines


def properties_unescape(s):
    """Properties.loadConvert: \\t \\n \\r \\f \\uXXXX, sonst wird aus \\x einfach x."""
    out = []
    i, n = 0, len(s)
    while i < n:
        c = s[i]
        i += 1
        if c != "\\" or i >= n:
            out.append(c)
            continue
        c = s[i]
        i += 1
        if c == "u":
            h = s[i:i + 4]
            if not re.match(r"^[0-9a-fA-F]{4}$", h):
                raise ValueError("kaputtes \\u-Escape")
            out.append(chr(int(h, 16)))
            i += 4
        else:
            out.append({"t": "\t", "r": "\r", "n": "\n", "f": "\f"}.get(c, c))
    return "".join(out)


def properties_entries(text):
    """java.util.Properties.load, wie Forge es bei #PARSE_ESCAPES aufruft.
    Liefert (schluessel, roh, im_spiel); roh ist der Wert, wie er in der Datei steht."""
    out = []
    for line in _properties_logical_lines(text):
        key_len, limit = 0, len(line)
        value_start = limit
        has_sep = False
        backslash = False
        while key_len < limit:
            c = line[key_len]
            if c in "=:" and not backslash:
                value_start = key_len + 1
                has_sep = True
                break
            if c in " \t\f" and not backslash:
                value_start = key_len + 1
                break
            backslash = (not backslash) if c == "\\" else False
            key_len += 1
        while value_start < limit:
            c = line[value_start]
            if c not in " \t\f":
                if not has_sep and c in "=:":
                    has_sep = True
                else:
                    break
            value_start += 1
        raw = line[value_start:]
        out.append((properties_unescape(line[:key_len]), raw, properties_unescape(raw)))
    return out


def read_lang(data):
    """Eine .lang-Datei: (tabelle, escapes); tabelle: schluessel -> (roh, im_spiel)."""
    text = decode_utf8(data)
    escaped = is_escaped_file(text)
    try:
        entries = properties_entries(text) if escaped else plain_entries(text)
    except ValueError:
        # Daran scheitert auch das Spiel: die Datei bleibt ganz weg.
        entries = []
    return dict((k, (raw, value)) for k, raw, value in entries), escaped


def read_properties(data):
    """Die .properties-Dateien von IC2 (Properties.load ueber einen UTF-8-Reader)."""
    try:
        entries = properties_entries(decode_utf8(data))
    except ValueError:
        entries = []
    return dict((k, (raw, value)) for k, raw, value in entries)


def runtime(raw, escaped):
    """Was im Spiel aus einem Wert wird, der so in einer Sprachdatei steht."""
    return properties_unescape(raw) if escaped else plain_runtime(raw)


# --------------------------------------------------------------------------
# Mods einlesen
# --------------------------------------------------------------------------

MOD_ANNOTATION = b"Lnet/minecraftforge/fml/common/Mod;"


class Pack(object):
    """Ein Mod-Jar, so wie Forge es als Ressourcenpaket einbindet."""

    def __init__(self, path):
        self.path = path
        self.name = os.path.basename(path)
        self.zip = zipfile.ZipFile(path)
        self.names = set(self.zip.namelist())
        self.pack_format = self._pack_format()
        # FMLClientHandler.addModAsResource: Format 2 - oder gar kein pack.mcmeta, dann setzt
        # Forge eines mit Format 2 ein - bekommt den LegacyV2Adapter. Der sucht lang/de_de.lang
        # als lang/de_DE.lang. Im Jar zaehlt die Schreibweise.
        self.legacy = self.pack_format == 2
        self.is_mod = self._is_mod()
        self.domains = []
        self.langs = {}        # (namensraum, sprache klein) -> Pfad im Jar
        seen = set()
        for n in sorted(self.names):
            m = re.match(r"^assets/([^/]+)/(?:(lang)/([^/]+)\.lang$)?", n)
            if not m:
                continue
            if m.group(1) not in seen:
                seen.add(m.group(1))
                self.domains.append(m.group(1))
            if m.group(2):
                self.langs[(m.group(1), m.group(3).lower())] = n

    def _pack_format(self):
        if "pack.mcmeta" not in self.names:
            return 2
        text = decode_utf8(self.zip.read("pack.mcmeta"))
        try:
            return int(json.loads(text.lstrip("\ufeff"))["pack"]["pack_format"])
        except Exception:
            m = re.search(r'"pack_format"\s*:\s*(\d+)', text)
            return int(m.group(1)) if m else None

    def _is_mod(self):
        """Nur Jars mit einem Mod darin bindet Forge als Ressourcenpaket ein."""
        manifest = "META-INF/MANIFEST.MF"
        if manifest in self.names and b"FMLCorePlugin" in self.zip.read(manifest):
            return True
        for n in self.names:
            if n.endswith(".class") and MOD_ANNOTATION in self.zip.read(n):
                return True
        return False

    def lang_path(self, domain, locale):
        """Der Pfad, unter dem das Spiel die Sprachdatei in diesem Jar sucht."""
        if self.legacy:
            locale = locale[:3] + locale[3:].upper()
        return "assets/%s/lang/%s.lang" % (domain, locale)


def find_jars(folders):
    jars = []
    for folder in folders:
        for sub in (folder, os.path.join(folder, "1.12.2")):
            if not os.path.isdir(sub):
                continue
            for n in os.listdir(sub):
                p = os.path.join(sub, n)
                if os.path.isfile(p) and n.lower().endswith((".jar", ".zip")):
                    jars.append(p)
    # Ungefaehr die Reihenfolge, in der Forge die Mods einbindet; fuer doppelte Schluessel reicht das.
    jars.sort(key=lambda p: (os.path.dirname(p).lower(), os.path.basename(p).lower()))
    return jars


class Entry(object):
    __slots__ = ("key", "raw", "value", "escaped", "domain", "pack")

    def __init__(self, key, raw, value, escaped, domain, pack):
        self.key = key
        self.raw = raw            # so wie es in der Datei steht
        self.value = value        # so wie es im Spiel ankommt
        self.escaped = escaped    # Datei mit #PARSE_ESCAPES (bzw. .properties)
        self.domain = domain
        self.pack = pack


class Scan(object):
    """Was das Spiel aus allen Mods zusammen liest: englische Texte und die der Zielsprache."""

    def __init__(self, folders):
        self.packs = []
        self.errors = []
        for path in find_jars(folders):
            try:
                pack = Pack(path)
            except Exception as e:
                self.errors.append("%s: %s" % (os.path.basename(path), e))
                continue
            if "milifi" not in pack.domains:
                # Milifi selbst nie: sonst zaehlte die eigene Ausgabe schon als vorhandenes Deutsch.
                self.packs.append(pack)
        self.english = {}      # schluessel -> Entry, wie es im Spiel ankommt (der letzte gewinnt)
        self.target = {}       # schluessel -> Entry aus einer Datei der Zielsprache, die das Spiel laedt
        self.unloaded = {}     # schluessel -> Entry aus einer Datei der Zielsprache, die das Spiel NICHT findet
        self.ic2_english = {}
        self.ic2_target = {}
        self._read()

    def _read(self):
        mods = [p for p in self.packs if p.is_mod]
        # Locale.loadLocaleDataFiles: erst alle en_us, dann alle der Zielsprache; je Sprache die Namensraeume
        # in der Reihenfolge ihres ersten Auftretens, darin die Pakete der Reihe nach.
        order = []
        seen = set()
        for pack in mods:
            for d in pack.domains:
                if d not in seen:
                    seen.add(d)
                    order.append(d)
        if "minecraft" in seen:
            # Minecraft selbst ist immer das erste Paket, also kommt "minecraft" zuerst.
            order.remove("minecraft")
            order.insert(0, "minecraft")
        for locale, target in (("en_us", self.english), (LANG, self.target)):
            for d in order:
                for pack in mods:
                    if (d, locale) not in pack.langs:
                        continue
                    path = pack.lang_path(d, locale)
                    found = path in pack.names
                    table, escaped = read_lang(pack.zip.read(path if found else pack.langs[(d, locale)]))
                    for key, (raw, value) in table.items():
                        entry = Entry(key, raw, value, escaped, d, pack)
                        if found:
                            target[key] = entry
                        elif locale == LANG:
                            # Falsch geschrieben (de_de statt de_DE oder umgekehrt): das Spiel findet
                            # die Datei nicht. Milifi kann ihre Texte selbst mitbringen.
                            self.unloaded.setdefault(key, entry)
                        elif key not in self.english:
                            # Englisch, das das Spiel nicht findet: nur als Vorlage merken.
                            self.english[key] = entry
        # Dieselbe Sprache unter einem Code, den 1.12 nicht kennt (nb_no fuer no_no): wie falsch geschrieben.
        for other in OTHER_CODES.get(LANG, ()):
            for d in order:
                for pack in mods:
                    if (d, other) not in pack.langs:
                        continue
                    table, escaped = read_lang(pack.zip.read(pack.langs[(d, other)]))
                    for key, (raw, value) in table.items():
                        self.unloaded.setdefault(key, Entry(key, raw, value, escaped, d, pack))
        for pack in mods:
            for locale, target in (("en_us", self.ic2_english), (LANG, self.ic2_target)):
                path = "assets/ic2/lang_ic2/%s.properties" % locale
                if path in pack.names:
                    for key, (raw, value) in read_properties(pack.zip.read(path)).items():
                        target[key] = Entry(key, raw, value, True, "ic2", pack)


# --------------------------------------------------------------------------
# Was fehlt
# --------------------------------------------------------------------------

def needs_translation(value):
    """Ein Text braucht eine Uebersetzung, wenn Woerter darin stehen - nicht nur Zahlen,
    Zeichen, Farbcodes oder Platzhalter."""
    s = re.sub("\u00a7.", "", value)
    s = re.sub(r"%(\d+\$)?[-#+ 0,(<]*\d*(\.\d+)?[a-zA-Z%]", "", s)
    return bool(re.search(r"[A-Za-z]{2,}", s))


def load_vanilla(path):
    keys = set()
    if path and os.path.isfile(path):
        with io.open(path, encoding="utf-8") as f:
            for line in f:
                line = line.rstrip("\r\n")
                if line and not line.startswith("#"):
                    keys.add(line)
    return keys


def missing(scan, vanilla):
    """Was ein Spieler in der Zielsprache auf Englisch sieht: schluessel -> Entry."""
    out = {}
    for key, entry in scan.english.items():
        if key in scan.target or key in vanilla or entry.domain in SKIP_DOMAINS:
            continue
        if needs_translation(entry.value):
            out[key] = entry
    return out


# Woran man erkennt, dass ein Text in der Datei der Zielsprache noch englisch ist: haeufige Woerter,
# die es nur in einer der beiden Sprachen gibt.
ENGLISH_WORDS = set((
    "the of and to is are you your with this that for from it be can will when has have not by as or an into "
    "which if at on its use used was were than then they their all any more must should would could what where "
    "how one also only each other these those there his her him she he we our my me about them been being does "
    "do did so up out off over per very just some such no yes make made get gets give gives let lets need needs "
    "new old see way own after before while through between without within because").split())
OWN_WORDS = {
    "de_de": set((
        "der die das und ist sind du dein deine mit dieser diese dieses von aus es im in den dem des ein eine "
        "einen einem einer eines zu zum zur auf bei nicht wird werden kann wenn als oder auch nur sich durch "
        "nach vor um an am hat haben ihr ihre sein seine wie was wo man mehr alle f\u00fcr k\u00f6nnen \u00fcber "
        "unter").split()),
    "no_no": set((
        "er og i en et som med til av det den de du din ditt kan skal vil har ikke hvis eller bare seg gjennom "
        "etter over under om ved deg dette disse alle mer p\u00e5 n\u00e5r ogs\u00e5").split()),
}

# "Titel (Englisch)": So kennzeichnet der Leitfaden von Blood Magic, was noch niemand uebersetzt hat.
ENGLISH_NOTE = re.compile(r"\((Englisch|English|Engelsk)\)", re.I)


def still_english(entry, own):
    """Steht in der Datei der Zielsprache noch ein englischer Text? Gleich dem englischen sind auch viele
    Namen - als Text gilt er erst, wenn englische Woerter darin stehen oder er laenger ist."""
    if not needs_translation(entry.value):
        return False
    if ENGLISH_NOTE.search(own.value):
        return True
    foreign = OWN_WORDS.get(LANG, set())
    found = re.findall("[A-Za-z\u00c0-\u024f']+", re.sub("\u00a7.", "", own.value).lower())
    english = sum(w in ENGLISH_WORDS and w not in foreign for w in found)
    target = sum(w in foreign and w not in ENGLISH_WORDS for w in found)
    if own.value == entry.value:
        return english > target or len(found) >= 4 and target == 0
    return english >= 2 and english > 2 * target


def leftovers(scan, vanilla):
    """Was in den eigenen Dateien der Mods noch englisch ist: schluessel -> (Entry englisch, Entry eigen)."""
    out = {}
    for key, own in scan.target.items():
        entry = scan.english.get(key)
        if entry is None or key in vanilla or entry.domain in SKIP_DOMAINS:
            continue
        if still_english(entry, own):
            out[key] = (entry, own)
    return out


def missing_ic2(scan):
    out = {}
    for key, entry in scan.ic2_english.items():
        if key not in scan.ic2_target and needs_translation(entry.value):
            out[key] = entry
    return out


def words(text):
    return len(re.findall("[A-Za-z\u00c0-\u024f]+", text))


# --------------------------------------------------------------------------
# Pruefen: passt die Uebersetzung zum englischen Text?
# --------------------------------------------------------------------------

# Ohne das Leerzeichen-Flag: "50% of" ist ein Prozentzeichen, kein Platzhalter.
FORMAT = re.compile(r"%(\d+\$)?([-#+0,(<]*)(\d+)?(\.\d+)?([a-zA-Z%])")


# Namen, die ein Mod selbst ersetzt, wie %SPECIES und %TYPE (Forestry): die Reihenfolge ist frei.
NAMED = re.compile(r"%[A-Z][A-Z0-9_]{2,}")


def format_args(text):
    """Die Platzhalter von String.format: welches Argument mit welcher Umwandlung."""
    refs = []
    literal = []
    seq = 0
    last = None
    for m in FORMAT.finditer(text):
        index, flags, conv = m.group(1), m.group(2) or "", m.group(5)
        if conv in "%n":
            literal.append("%" + conv)
            continue
        if index:
            n = int(index[:-1])
        elif "<" in flags:
            n = last
        else:
            seq += 1
            n = seq
        last = n
        refs.append((n, conv.lower()))
    # Einzelne %-Zeichen ohne Umwandlung (z.B. "50%" am Ende) zaehlen woertlich.
    rest = FORMAT.sub("", text)
    literal.extend("%" for _ in range(rest.count("%")))
    return sorted(set(refs)), sorted(literal)


def tokens(pattern, text):
    return sorted(re.findall(pattern, text))


def margins(english, german):
    """Leerzeichen und Zeilenumbrueche am Anfang und Ende wie im Englischen - die gehen beim
    Bearbeiten leicht verloren und gehoeren nicht zur Uebersetzung."""
    lead = re.match(r"^\s*", english).group(0)
    trail = re.search(r"\s*$", english).group(0)
    core = german.strip()
    return lead + core + trail if core else german


# Verweise im Handbuch von Immersive Engineering: <link;seite;text> oder <link;seite;text;stelle>.
LINK = re.compile(r"<link;([^;<>]*);([^;<>]*)((?:;[^;<>]*)?)>")


def links(text):
    """Die Verweise ohne ihren sichtbaren Text, der uebersetzt werden darf: Seite, Stelle und die
    Farbcodes, die darin vorkommen."""
    return sorted((m.group(1), m.group(3), "".join(sorted(set(re.findall("\u00a7.", m.group(2))))))
                  for m in LINK.finditer(text))


# In diesen Namensraeumen heben geschweifte Klammern Woerter hervor ({Dünger}) und sind keine Platzhalter;
# dort muss nur ihre Zahl stimmen.
HERVORHEBUNG = {"industrialforegoing"}

# JSON-Texte in Buechern ({"text":"...","color":"red"}, Lore:["..."]): Der Text darin darf uebersetzt werden.
JSON_TEXT = re.compile(r'(\\*"text\\*":\\*"|Lore:\[")(?:(?!\\*").)*', re.S)


def braces(text):
    return tokens(r"\{([^{},\s]*)(?:,\s*(\w+))?", JSON_TEXT.sub(r"\1", text))


def check(english, german, domain=""):
    """Leere Liste, wenn alles passt; sonst, was nicht stimmt. Beide Texte so, wie sie im Spiel
    ankommen."""
    problems = []
    if not german.strip():
        return ["leer"]
    if links(english) != links(german):
        problems.append("<link>-Verweise")
    # Vor dem Entfernen der Verweise: Ein Text darf mit einem Verweis anfangen, auch wenn der englische es nicht tut.
    margins_e = (re.match(r"^\s*", english).group(0), re.search(r"\s*$", english).group(0))
    margins_d = (re.match(r"^\s*", german).group(0), re.search(r"\s*$", german).group(0))
    english = LINK.sub("", english)
    german = LINK.sub("", german)
    if tokens(NAMED, english) != tokens(NAMED, german):
        problems.append("Platzhalter (%NAME)")
    (args_e, literal_e), (args_d, literal_d) = (format_args(NAMED.sub("", english)),
                                                format_args(NAMED.sub("", german)))
    # Ein blosses "%" darf in der Uebersetzung auch ganz fehlen ("vollstaendig" statt "100%").
    if args_e != args_d or (literal_e != literal_d and (literal_d or set(literal_e) != {"%"})):
        problems.append("Platzhalter (%s)")
    # {0}, {name}, {1,number,#.#}, {0,choice,1#item|1<items}: es zaehlen Argument und Art,
    # der Text in einer choice-Auswahl darf uebersetzt werden.
    if domain in HERVORHEBUNG:
        if (english.count("{"), english.count("}")) != (german.count("{"), german.count("}")):
            problems.append("Hervorhebungen ({...})")
    elif braces(english) != braces(german):
        problems.append("Platzhalter ({0})")
    if tokens("\u00a7[0-9a-fk-orA-FK-OR]", english) != tokens("\u00a7[0-9a-fk-orA-FK-OR]", german):
        problems.append("Farbcodes")
    if tokens(r"&[0-9a-fk-or]", english) != tokens(r"&[0-9a-fk-or]", german):
        problems.append("&-Codes")
    if english.count("\n") != german.count("\n") or english.count("\\n") != german.count("\\n"):
        problems.append("Zeilenumbrueche")
    # Marken wie <scale:1.75>, </scale>, <br>, <NL> - aber nicht "<Hold Shift>" oder "<Rain>" (Text in
    # Klammern).
    marks = r"<(?![A-Z][a-z]+>)[^<>\s]+>"
    if tokens(marks, english) != tokens(marks, german):
        problems.append("<...>-Marken")
    if tokens(r"\$\([^()]*\)", english) != tokens(r"\$\([^()]*\)", german):
        problems.append("$(...)-Marken")
    if margins_e != margins_d:
        problems.append("Leerzeichen am Rand")
    m = re.match(r"^\d+:", english)
    if m and not german.startswith(m.group(0)):
        problems.append("Vorsatz " + m.group(0))
    return problems


# --------------------------------------------------------------------------
# Die Uebersetzungen (python/uebersetzungen/*.lang)
# --------------------------------------------------------------------------

# Steht fuer den englischen Text einer Zeile, die mit "# neu:" eingeleitet ist: der Mod kennt den
# Schluessel, liefert aber selbst keinen Text dafuer.
NEW = "\0neu"


class Translation(object):
    __slots__ = ("key", "raw", "english", "instead", "file", "line")

    def __init__(self, key, raw, english, instead, file, line):
        self.key = key
        self.raw = raw            # uebersetzt, geschrieben wie in der Sprachdatei des Mods
        self.english = english    # der englische Text aus "# en:", oder None
        self.instead = instead    # der Text aus "# statt:", den der Mod selbst mitbringt, oder None
        self.file = file
        self.line = line


def read_memory_file(path):
    out = []
    with io.open(path, encoding="utf-8") as f:
        text = f.read()
    if text.startswith("\ufeff"):
        text = text[1:]
    english = instead = None
    for number, line in enumerate(java_lines(text), 1):
        if line.startswith("# en:"):
            english = line[5:]
            if english.startswith(" "):
                english = english[1:]
            continue
        if line.startswith("# neu:"):
            english = NEW
            continue
        if line.startswith("# statt:"):
            instead = line[8:]
            if instead.startswith(" "):
                instead = instead[1:]
            continue
        if not line.strip():
            english = instead = None
            continue
        if line.startswith("#"):
            continue
        if "=" not in line:
            continue
        key, raw = line.split("=", 1)
        out.append(Translation(key, raw, english, instead, path, number))
        english = instead = None
    return out


class Memory(object):
    def __init__(self, folder):
        self.lang = {}       # schluessel -> Translation (.lang-Dateien)
        self.ic2 = {}        # schluessel -> Translation (ic2.properties)
        self.duplicates = []
        if not os.path.isdir(folder):
            return
        for name in sorted(os.listdir(folder)):
            path = os.path.join(folder, name)
            if not os.path.isfile(path):
                continue
            if name == IC2_MEMORY:
                target = self.ic2
            elif name.endswith(".lang") and not name.startswith("_"):
                target = self.lang
            else:
                continue
            for t in read_memory_file(path):
                if t.key in target:
                    self.duplicates.append(t)
                target[t.key] = t


def write_memory_file(path, title, escaped, entries):
    """Schreibt eine Uebersetzungsdatei: entries = [(schluessel, englisch_roh, deutsch_roh, statt_roh)];
    statt_roh ist None, wenn der Mod den Text selbst nicht hat oder dort der englische steht."""
    lines = ["# " + title]
    if escaped:
        lines.append("# Werte in .properties-Schreibweise (die Datei des Mods hat #PARSE_ESCAPES oder ist eine"
                     " .properties): \\n ist ein Zeilenumbruch, \\uXXXX ein Zeichen.")
    lines.append("")
    for key, english, german, instead in entries:
        if english is not None:
            lines.append("# en: " + english)
        if instead is not None:
            lines.append("# statt: " + instead)
        lines.append(key + "=" + german)
        lines.append("")
    with io.open(path, "w", encoding="utf-8", newline="\r\n") as f:
        f.write("\n".join(lines))


# --------------------------------------------------------------------------
# Ausgabe
# --------------------------------------------------------------------------

def escape_key(key):
    out = []
    for c in key:
        if c == "\\":
            out.append("\\\\")
        elif c in " =:#!":
            out.append("\\" + c)
        elif c in "\t\n\r\f":
            out.append({"\t": "\\t", "\n": "\\n", "\r": "\\r", "\f": "\\f"}[c])
        else:
            out.append(c)
    return "".join(out)


def escape_value(value):
    out = []
    leading = True
    for c in value:
        if c == "\\":
            out.append("\\\\")
        elif c in "\t\n\r\f":
            out.append({"\t": "\\t", "\n": "\\n", "\r": "\\r", "\f": "\\f"}[c])
        elif c == " " and leading:
            out.append("\\ ")
        else:
            out.append(c)
        if c not in " \t\f":
            leading = False
    return "".join(out)


HEADER = [
    "#PARSE_ESCAPES",
    "# Deutsche Texte fuer andere Mods, die selbst keine haben. Erzeugt von python/uebersetzungen.py",
    "# aus python/uebersetzungen/ - dort aendern, nicht hier.",
    "# Diese Datei liegt im Namensraum minecraft und wird deshalb vor allen Mods geladen: was ein",
    "# Mod oder ein Ressourcenpaket selbst auf Deutsch mitbringt, gewinnt immer.",
]


def header():
    """Die Kopfzeilen der Ausgabe - fuer Deutsch unveraendert die von frueher."""
    if LANG == "de_de":
        return HEADER
    return [
        "#PARSE_ESCAPES",
        "# %s Texte (%s) fuer andere Mods, die selbst keine haben. Erzeugt von python/uebersetzungen.py"
        % (LANG_NAMES.get(LANG, ""), LANG),
        "# aus python/uebersetzungen/%s/ - dort aendern, nicht hier." % LANG,
        "# Diese Datei liegt im Namensraum minecraft und wird deshalb vor allen Mods geladen: was ein",
        "# Mod oder ein Ressourcenpaket selbst in dieser Sprache mitbringt, gewinnt immer.",
    ]


def java_hash(text):
    """String.hashCode() von Java, als acht Hexziffern."""
    h = 0
    data = text.encode("utf-16-be", "surrogatepass")
    for i in range(0, len(data), 2):
        h = (31 * h + (data[i] << 8 | data[i + 1])) & 0xFFFFFFFF
    return "%08x" % h


def header_replaced():
    return [
        "#PARSE_ESCAPES",
        "# %s Texte (%s) fuer andere Mods, die in ihrer eigenen Datei noch englische stehen haben. Erzeugt von"
        % (LANG_NAMES.get(LANG, ""), LANG),
        "# python/uebersetzungen.py - dort aendern, nicht hier. client/ReplacedTexts tauscht sie beim Laden aus, wenn",
        "# der Text des Mods noch der ist, dessen Hashwert (String.hashCode) vor dem Schluessel steht.",
    ]


def write_output(path, header, groups):
    """groups: [(ueberschrift, [(schluessel, wert_im_spiel)])]. Prueft danach, ob das Spiel genau
    diese Texte wieder herausliest."""
    lines = list(header)
    expected = {}
    for title, entries in groups:
        if not entries:
            continue
        lines.append("")
        lines.append("# " + title)
        for key, value in entries:
            lines.append(escape_key(key) + "=" + escape_value(value))
            expected[key] = value
    data = ("\r\n".join(lines) + "\r\n").encode("utf-8")
    if path.endswith(".lang"):
        table, escaped = read_lang(data)
        assert escaped, "PARSE_ESCAPES fehlt"
    else:
        table = read_properties(data)
    got = dict((k, v) for k, (raw, v) in table.items())
    if got != expected:
        bad = sorted(k for k in set(got) | set(expected) if got.get(k) != expected.get(k))
        raise SystemExit("Interner Fehler: %s liest sich anders zurueck: %s" % (path, bad[:5]))
    folder = os.path.dirname(path)
    if folder and not os.path.isdir(folder):
        os.makedirs(folder)
    with open(path, "wb") as f:
        f.write(data)
    return len(expected)


class Result(object):
    def __init__(self):
        self.used = []          # (domain, pack, key, value)
        self.repaired = []      # (domain, pack, key, value) aus Dateien der Zielsprache, die das Spiel nicht findet
        self.replaced = []      # (domain, pack, key, text des Mods, value) statt eigener englischer Texte des Mods
        self.same = 0           # bleibt englisch
        self.outdated = []      # Translation, Entry
        self.invalid = []       # Translation, Entry, Probleme
        self.taken = 0          # hat der Mod inzwischen selbst
        self.gone = []          # Schluessel gibt es in keinem Mod mehr
        self.open = {}          # schluessel -> Entry


def build(scan, vanilla, memory):
    res = Result()
    gaps = missing(scan, vanilla)
    for key, entry in gaps.items():
        t = memory.lang.get(key)
        if t is not None:
            if t.english is not None and t.english.rstrip() != entry.raw.rstrip():
                res.outdated.append((t, entry))
                continue
            try:
                value = margins(entry.value, runtime(t.raw, entry.escaped))
            except ValueError:
                res.invalid.append((t, entry, ["kaputtes \\u-Escape"]))
                continue
            if value == entry.value:
                res.same += 1
                continue
            problems = check(entry.value, value, entry.domain)
            if problems:
                res.invalid.append((t, entry, problems))
                continue
            res.used.append((entry.domain, entry.pack.name, key, value))
        elif key in scan.unloaded and scan.unloaded[key].value != entry.value \
                and not check(entry.value, scan.unloaded[key].value, entry.domain):
            u = scan.unloaded[key]
            res.repaired.append((u.domain, u.pack.name, key, u.value))
        else:
            res.open[key] = entry
    for key, t in memory.lang.items():
        if key in gaps:
            continue
        if key in scan.target and key not in vanilla and t.english is not NEW:
            replace(scan, key, t, res)
        elif key in scan.target or key in vanilla:
            res.taken += 1
        elif t.english is NEW:
            res.used.append((os.path.splitext(os.path.basename(t.file))[0], "zusaetzlich", key, runtime(t.raw, False)))
        elif key not in scan.english:
            res.gone.append(t)
    return res


def replace(scan, key, t, res):
    """Der Mod bringt den Text selbst mit. Ist es noch der englische (oder der aus "# statt:"), tauscht milifi ihn
    aus; sonst hat der Mod inzwischen eine eigene Uebersetzung."""
    own, entry = scan.target[key], scan.english.get(key)
    if t.instead is not None:
        known = own.raw.rstrip() == t.instead.rstrip()
    else:
        known = entry is not None and own.value == entry.value
    if not known or entry is None:
        res.taken += 1
        return
    if t.english is not None and t.english.rstrip() != entry.raw.rstrip():
        res.outdated.append((t, entry))
        return
    try:
        value = margins(entry.value, runtime(t.raw, entry.escaped))
    except ValueError:
        res.invalid.append((t, entry, ["kaputtes \\u-Escape"]))
        return
    if value == own.value:
        res.same += 1
        return
    problems = check(entry.value, value, entry.domain) if value != entry.value else []
    if problems:
        res.invalid.append((t, entry, problems))
        return
    res.replaced.append((own.domain, own.pack.name, key, own.value, value))


def build_ic2(scan, memory):
    used, invalid, outdated, open_ = [], [], [], {}
    gaps = missing_ic2(scan)
    for key, entry in gaps.items():
        t = memory.ic2.get(key)
        if t is None:
            open_[key] = entry
            continue
        if t.english is not None and t.english.rstrip() != entry.raw.rstrip():
            outdated.append((t, entry))
            continue
        try:
            value = margins(entry.value, properties_unescape(t.raw))
        except ValueError:
            invalid.append((t, entry, ["kaputtes \\u-Escape"]))
            continue
        if value == entry.value:
            continue
        problems = check(entry.value, value)
        if problems:
            invalid.append((t, entry, problems))
        else:
            used.append((key, value))
    return used, invalid, outdated, open_


def grouped(rows):
    groups = {}
    for domain, pack, key, value in rows:
        groups.setdefault((domain, pack), []).append((key, value))
    out = []
    for (domain, pack) in sorted(groups):
        out.append(("%s (%s)" % (domain, pack), sorted(groups[(domain, pack)])))
    return out


def run_build(scan, vanilla, memory, resources):
    res = build(scan, vanilla, memory)
    rows = res.used + res.repaired
    n = write_output(os.path.join(resources, OUTPUT), header(), grouped(rows))
    print("%s: %d Texte (%d aus Uebersetzungen, %d aus Sprachdateien, die das Spiel nicht findet)"
          % (OUTPUT.replace(os.sep, "/"), n, len(res.used), len(res.repaired)))
    path = os.path.join(resources, OUTPUT_REPLACED)
    if res.replaced:
        rows = [(d, p, java_hash(old) + "/" + k, v) for d, p, k, old, v in res.replaced]
        write_output(path, header_replaced(), grouped(rows))
        print("%s: %d Texte statt der englischen in den Dateien der Mods"
              % (OUTPUT_REPLACED.replace(os.sep, "/"), len(res.replaced)))
    elif os.path.isfile(path):
        print("Hinweis: %s wird nicht mehr gebraucht und kann geloescht werden." % OUTPUT_REPLACED.replace(os.sep, "/"))
    used, invalid, outdated, open_ = build_ic2(scan, memory)
    path = os.path.join(resources, OUTPUT_IC2)
    if used:
        if LANG == "de_de":
            lines = ["# Deutsche Texte, die IC2 selbst fehlen. Erzeugt von python/uebersetzungen.py",
                     "# aus python/uebersetzungen/ic2.properties - dort aendern, nicht hier."]
        else:
            lines = ["# %s Texte (%s), die IC2 selbst fehlen. Erzeugt von python/uebersetzungen.py"
                     % (LANG_NAMES.get(LANG, ""), LANG),
                     "# aus python/uebersetzungen/%s/ic2.properties - dort aendern, nicht hier." % LANG]
        write_output(path, lines, [("ic2 (lang_ic2)", sorted(used))])
        print("%s: %d Texte" % (OUTPUT_IC2.replace(os.sep, "/"), len(used)))
    elif os.path.isfile(path):
        print("Hinweis: %s wird nicht mehr gebraucht und kann geloescht werden." % OUTPUT_IC2.replace(os.sep, "/"))
    if res.same:
        print("Bleibt englisch (gleicher Text): %d" % res.same)
    if res.taken:
        print("Hat der Mod inzwischen selbst in dieser Sprache (wird nicht mehr gebraucht): %d" % res.taken)
    for t, entry in res.outdated + outdated:
        print("VERALTET  %s:%d  %s\n          en jetzt: %s" % (os.path.basename(t.file), t.line, t.key, entry.raw))
    for t, entry, problems in res.invalid + invalid:
        print("FEHLER    %s:%d  %s: %s" % (os.path.basename(t.file), t.line, t.key, ", ".join(problems)))
    for t in memory.duplicates:
        print("DOPPELT   %s:%d  %s" % (os.path.basename(t.file), t.line, t.key))
    if res.gone:
        print("In keinem Mod mehr vorhanden: %d (stehen noch in python/%s)"
              % (len(res.gone), os.path.relpath(MEMORY, HERE).replace(os.sep, "/")))
    print("Noch offen: %d (IC2: %d)" % (len(res.open), len(open_)))
    done = set(memory.lang)
    left = [k for k in leftovers(scan, vanilla) if k not in done]
    if left:
        print("Noch englisch in den eigenen Dateien der Mods: %d (--bericht zeigt, wo)" % len(left))
    for e in scan.errors:
        print("Kann nicht gelesen werden: " + e)
    return 1 if res.invalid or invalid else 0


def run_report(scan, vanilla, memory, short_words):
    res = build(scan, vanilla, memory)
    per = {}
    for entry in res.open.values():
        row = per.setdefault(entry.pack.name, [0, 0, 0, 0])
        w = words(entry.value)
        if w <= short_words:
            row[0] += 1
            row[1] += w
        else:
            row[2] += 1
            row[3] += w
    print("Noch offen (kurz = bis %d Woerter):" % short_words)
    print("%-58s %6s %7s %6s %7s" % ("Mod", "kurz", "Woerter", "lang", "Woerter"))
    total = [0, 0, 0, 0]
    for name, row in sorted(per.items(), key=lambda kv: -(kv[1][0] + kv[1][2])):
        print("%-58s %6d %7d %6d %7d" % (name[:58], row[0], row[1], row[2], row[3]))
        total = [a + b for a, b in zip(total, row)]
    print("%-58s %6d %7d %6d %7d" % ("SUMME", total[0], total[1], total[2], total[3]))
    print("Fertig: %d uebersetzt, %d bleiben englisch, %d aus Sprachdateien, die das Spiel nicht findet"
          % (len(res.used), res.same, len(res.repaired)))
    used, invalid, outdated, open_ = build_ic2(scan, memory)
    print("IC2 (lang_ic2): %d uebersetzt, %d offen" % (len(used), len(open_)))
    per = {}
    for key, (entry, own) in leftovers(scan, vanilla).items():
        row = per.setdefault(own.pack.name, [0, 0])
        row[0] += 1
        row[1] += key in memory.lang
    if per:
        print("\nEnglische Texte in der eigenen Datei des Mods:")
        print("%-58s %6s %7s" % ("Mod", "Texte", "fertig"))
        for name, row in sorted(per.items(), key=lambda kv: -kv[1][0]):
            print("%-58s %6d %7d" % (name[:58], row[0], row[1]))
    return 0


def run_todo(scan, vanilla, memory, short_words):
    """Schreibt je Namensraum die offenen Texte nach uebersetzungen/offen/<ns>.lang - fertig zum
    Uebersetzen und Verschieben nach uebersetzungen/<ns>.lang."""
    res = build(scan, vanilla, memory)
    per = {}
    for key, entry in res.open.items():
        per.setdefault(entry.domain, []).append(entry)
    # Englisches in der eigenen Datei des Mods; weicht es vom heutigen Englisch ab, kommt es nach "# statt:".
    instead = {}
    for key, (entry, own) in leftovers(scan, vanilla).items():
        if key not in memory.lang:
            per.setdefault(entry.domain, []).append(entry)
            instead[key] = own.raw if own.value != entry.value else None
    if not os.path.isdir(TODO):
        os.makedirs(TODO)
    for name in os.listdir(TODO):
        if name.endswith(".lang"):
            os.remove(os.path.join(TODO, name))
    for domain, entries in sorted(per.items()):
        entries.sort(key=lambda e: (words(e.value) > short_words, e.key))
        packs = sorted(set(e.pack.name for e in entries))
        rows = [(e.key, e.raw, e.raw, instead.get(e.key)) for e in entries]
        write_memory_file(os.path.join(TODO, domain + ".lang"),
                          "%s (%s) - noch nicht uebersetzt; der Wert ist erst einmal der englische Text"
                          % (domain, ", ".join(packs)),
                          any(e.escaped for e in entries), rows)
    print("%d offene Texte in %d Dateien unter %s" % (len(res.open) + len(instead), len(per), TODO))
    return 0


def main(argv=None):
    ap = argparse.ArgumentParser(description="Texte fuer andere Mods in weiteren Sprachen (milifi).")
    ap.add_argument("--mods", action="append", help="Mod-Ordner (mehrfach moeglich)")
    ap.add_argument("--bericht", action="store_true", help="zeigen, was noch fehlt")
    ap.add_argument("--offen", action="store_true", help="die fehlenden Texte nach uebersetzungen/offen schreiben")
    ap.add_argument("--kurz", type=int, default=8, help="bis zu so vielen Woertern gilt ein Text als kurz")
    ap.add_argument("--sprache", default="de_de", help="Zielsprache wie in Minecraft, z.B. no_no (Standard: de_de)")
    ap.add_argument("--ziel", default=RESOURCES, help=argparse.SUPPRESS)
    args = ap.parse_args(argv)
    lang = args.sprache.lower()
    if not re.match(r"^[a-z]{2,3}_[a-z]{2,3}$", lang) or lang == "en_us":
        raise SystemExit("Unbekannte Zielsprache: %s (z.B. de_de oder no_no)" % args.sprache)
    use_language(lang)
    folders = args.mods or MODS
    for folder in folders:
        if not os.path.isdir(folder):
            raise SystemExit("Mod-Ordner nicht gefunden: %s  (--mods <ordner>)" % folder)
    scan = Scan(folders)
    vanilla = load_vanilla(VANILLA)
    if not vanilla:
        raise SystemExit("Schluesselliste von Minecraft fehlt: %s" % VANILLA)
    memory = Memory(MEMORY)
    if args.bericht:
        return run_report(scan, vanilla, memory, args.kurz)
    if args.offen:
        return run_todo(scan, vanilla, memory, args.kurz)
    return run_build(scan, vanilla, memory, args.ziel)


if __name__ == "__main__":
    sys.exit(main())
