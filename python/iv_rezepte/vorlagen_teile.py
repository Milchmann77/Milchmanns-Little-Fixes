"""Rezeptvorlagen fuer Teile, Munition, Instrumente, Items, Deko, Strassen und Pfosten (Etappe 2 der IV-Rezepte).

Eine Vorlage: K(name, zeilen, behalten, bauteile)
  zeilen    (schluessel, menge, exponent, prioritaet[, ab_t]) wie bei den Fahrzeugen (vorlagen.py); ab_t: Zeile gilt
            erst ab diesem Faktor t (Stufen von Upgrades)
  behalten  was aus dem Originalrezept des Packs bleibt: 'mts' nur IV-Bauteile (Motorblock, Kolben, Platine ...),
            'alle' auch die uebrigen Zutaten ausser Platzhaltern (PLATZHALTER) - fuer Scherzartikel und Teile, deren
            Zutaten zum Thema gehoeren -, 'nichts' gar nichts
  bauteile  zusaetzliche IV-Bauteile (Registry-Name, Menge) - sie zaehlen wie die des Packs und fallen nie weg
Der Faktor t kommt aus teile.py (Zylinderzahl, Groesse, Kaliber und Schuss, Stufe ...).
"""


def K(name, zeilen, behalten='mts', bauteile=()):
    return dict(name=name, zeilen=zeilen, behalten=behalten, bauteile=list(bauteile))


# Zutaten der Packs, die nur fuer "irgendein Metall/Redstone" stehen - sie fallen immer weg
PLATZHALTER = {
    'oredict:ingotiron', 'oredict:nuggetiron', 'oredict:blockiron', 'minecraft:iron_ingot:0', 'minecraft:iron_block:0',
    'minecraft:iron_nugget:0', 'oredict:dustredstone', 'minecraft:redstone:0', 'oredict:blockredstone',
    'minecraft:redstone_block:0', 'oredict:ingotgold', 'oredict:nuggetgold', 'minecraft:gold_ingot:0',
    'minecraft:gold_nugget:0', 'minecraft:barrier:0', 'minecraft:bedrock:0', 'minecraft:comparator:0',
    'minecraft:repeater:0', 'oredict:stone', 'minecraft:stone:0', 'minecraft:heavy_weighted_pressure_plate:0',
    'minecraft:iron_pickaxe:0', 'minecraft:log:0', 'oredict:logwood',
}

# Zutaten der Packs -> Schluessel im Katalog (gleiche Sache, andere Schreibweise; sonst zaehlte IV sie doppelt)
ALIAS = {
    'minecraft:diamond:0': 'diamant', 'minecraft:emerald:0': 'smaragd', 'minecraft:ender_pearl:0': 'enderperle',
    'minecraft:paper:0': 'papier', 'minecraft:slime_ball:0': 'schleimball', 'minecraft:gunpowder:0': 'schwarzpulver',
    'oredict:gunpowder': 'schwarzpulver', 'minecraft:leather:0': 'leder', 'oredict:leather': 'leder',
    'minecraft:wool:0': 'wolle', 'minecraft:planks:0': 'bretter', 'minecraft:stick:0': 'stock',
    'minecraft:glass_pane:0': 'glasscheibe', 'oredict:paneglass': 'glasscheibe', 'minecraft:glowstone_dust:0': 'glowstone',
    'minecraft:string:0': 'faden', 'minecraft:sugar:0': 'zucker', 'minecraft:potato:0': 'kartoffel',
    'minecraft:apple:0': 'apfel', 'minecraft:dye:0': 'farbe_schwarz', 'minecraft:dye:1': 'farbe_rot',
    'minecraft:book:0': 'buch', 'minecraft:glass_bottle:0': 'glasflasche', 'oredict:gemdiamond': 'diamant',
    'minecraft:cake:0': 'kuchen', 'minecraft:water_bucket:0': 'wassereimer', 'minecraft:bone:0': 'knochen',
    'minecraft:rotten_flesh:0': 'verrottet', 'minecraft:torch:0': 'fackel', 'minecraft:crafting_table:0': 'werkbank',
    'minecraft:chest:0': 'truhe', 'minecraft:stone_button:0': 'knopf', 'minecraft:redstone_lamp:0': 'redstonelampe',
    'minecraft:clock:0': 'uhr', 'minecraft:nether_star:0': 'netherstern', 'minecraft:fire_charge:0': 'feuerkugel',
    'minecraft:cobblestone:0': 'bruchstein', 'minecraft:dirt:0': 'erde', 'minecraft:quartz_block:0': 'quarzblock',
    'minecraft:iron_door:0': 'eisentuer', 'minecraft:blaze_powder:0': 'lohenstaub',
    'minecraft:chorus_fruit:0': 'chorusfrucht', 'minecraft:fermented_spider_eye:0': 'spinnenauge_ferm',
    'minecraft:golden_apple:0': 'goldapfel', 'minecraft:ghast_tear:0': 'ghasttraene', 'minecraft:tnt:0': 'tnt',
    'minecraft:prismarine_crystals:0': 'prismarinkristalle', 'minecraft:cauldron:0': 'kessel',
}
# Stapelgroessen von Vanilla-Zutaten, die nicht 64 sind (fuer die Inventarplaetze)
STAPEL = {'minecraft:milk_bucket:0': 1, 'minecraft:water_bucket:0': 1, 'minecraft:bucket:0': 16,
          'minecraft:emerald_block:0': 64, 'minecraft:potion:0': 1, 'minecraft:cake:0': 1}

# --- Bauteile von IV-Vanity (Crafting-Ordner): Zwischenprodukte, die viele Teile brauchen ------------------------
T = {
    'Z_PLATINE': K('Platine', [  # bestueckte Leiterplatte mit Loetzinn und Tantal-Kondensatoren
        ('leiterplatte', 1, 0, 1), ('kupferkabel', 2, 0, 1), ('siliziumchip', 1, 0, 1), ('transistor', 2, 0, 1),
        ('kondensator1', 1, 0, 2), ('golddraht', 1, 0, 2), ('zinn', 1, 0, 2), ('tantal', 1, 0, 3)]),
    'Z_TEMPORALKERN': K('Temporalkern', [  # Atomuhren: Caesium, Rubidium, Strontium, Ytterbium, Quecksilber-Ionen
        ('caesium', 1, 0, 1), ('rubidium', 1, 0, 1), ('strontium', 2, 0, 1), ('ytterbium', 1, 0, 1),
        ('plasmakern', 1, 0, 1), ('dilithium', 1, 0, 2), ('isolinear2', 1, 0, 2), ('iridium', 1, 0, 2),
        ('quecksilber', 1, 0, 2), ('frequenzmodul', 1, 0, 2), ('kontroll_ultimativ', 1, 0, 2),
        ('energieeinheit', 1, 0, 3)], behalten='alle'),
    'Z_ZIFFERBLATT': K('Zifferblatt', [  # nachleuchtend: Strontiumaluminat mit Europium
        ('aluplatte', 1, 0, 1), ('glasscheibe', 1, 0, 1), ('plastik', 1, 0, 1), ('farbe_weiss', 1, 0, 2),
        ('strontium', 1, 0, 2), ('europium', 1, 0, 3)]),
    'Z_ZEIGER': K('Zeiger', [
        ('stahlstab', 1, 0, 1), ('plastik', 1, 0, 1), ('farbe_rot', 1, 0, 2), ('neodym', 1, 0, 2)]),
    'Z_TARNLACK': K('Tarnlack', [  # Spruehdose mit Metamaterial (Silber, Gold, Indiumzinnoxid)
        ('aluplatte', 1, 0, 1), ('silber', 1, 0, 1), ('gold', 1, 0, 2), ('indium', 1, 0, 2),
        ('prismarinkristalle', 2, 0, 2), ('enderperle', 1, 0, 2), ('drachenatem', 1, 0, 3)], behalten='alle'),
    'Z_ROHKUNSTSTOFF': K('Rohkunststoff', [('plastik', 2, 0, 1), ('hdpe', 1, 0, 1)], behalten='alle'),
    'Z_GUMMIMISCHUNG': K('Gummimischung', [  # Kautschuk, Russ, Schwefel (Vulkanisation), Zinkoxid
        ('gummi', 3, 0, 1), ('kohlenstaub', 1, 0, 1), ('schwefel', 1, 0, 1), ('zink', 1, 0, 2)]),
    'Z_SOFTWARE': K('Software', [('diskette', 1, 0, 1), ('papier', 1, 0, 2), ('plastik', 1, 0, 3)]),
    'Z_SUPERSTAHL': K('Superstahl', [  # Werkzeugstahl mit Wolfram, Titan, Chrom, Vanadium - und Tritanium
        ('stahlplatte', 2, 0, 1), ('wolfram', 1, 0, 1), ('titan', 1, 0, 1), ('chrom', 1, 0, 1), ('vanadium', 1, 0, 1),
        ('tritanium', 1, 0, 1), ('nickel', 1, 0, 2), ('kobalt', 1, 0, 2), ('diamant', 1, 0, 2),
        ('mek_legierung1', 1, 0, 2), ('kohlenstaub', 1, 0, 3)], behalten='nichts'),
    # Motorbauteile
    'Z_ZAHNRAD': K('Getriebezahnrad', [  # einsatzgehaerteter Mangan-Chrom-Stahl
        ('stahlzahnrad', 1, 0, 1), ('mangan', 1, 0, 1), ('chrom', 1, 0, 2)]),
    'Z_GETRIEBE_MANUELL': K('Schaltgetriebe', [  # Alu-Gehaeuse, Messing-Synchronringe, MoS2-Fett
        ('alubarren', 4, 0, 1), ('stahlwelle', 2, 0, 1), ('zahnradbuchse', 2, 0, 1), ('messingplatte', 1, 0, 1),
        ('stahlmechanik', 1, 0, 2), ('gummi', 1, 0, 2), ('molybdaen', 1, 0, 3)]),
    'Z_GETRIEBE_AUTO': K('Automatikgetriebe', [  # Wandler, Magnetventile, Getriebesteuerung
        ('alubarren', 4, 0, 1), ('stahlwelle', 2, 0, 1), ('zahnradbuchse', 2, 0, 1), ('iav_hydraulik', 1, 0, 1),
        ('servo', 2, 0, 1), ('kontroll_basis', 1, 0, 2), ('stahlplatte', 2, 0, 2), ('kupferkabel', 2, 0, 2),
        ('gummi', 1, 0, 2)]),
    'Z_GETRIEBE_CVT': K('Stufenloses Getriebe', [  # Schubgliederband aus Stahl
        ('alubarren', 4, 0, 1), ('stahlkabel', 4, 0, 1), ('stahlwelle', 2, 0, 1), ('iav_hydraulik', 1, 0, 1),
        ('kontroll_fortg', 1, 0, 1), ('servo', 2, 0, 2), ('zahnradbuchse', 2, 0, 2), ('chrom', 1, 0, 2),
        ('vanadium', 1, 0, 3)]),
    'Z_KONDENSATOR': K('Kondensator', [
        ('kondensator2', 1, 0, 1), ('aluplatte', 1, 0, 1), ('graphit', 1, 0, 1), ('tantal', 1, 0, 2)]),
    'Z_AKKU': K('Akkupack', [  # NMC-Zellen: Lithium, Nickel, Mangan, Kobalt, Graphit-Anode, Batteriemanagement
        ('lithium', 4, 0, 1), ('nickel', 2, 0, 1), ('kobalt', 1, 0, 1), ('mangan', 1, 0, 1), ('graphit', 2, 0, 1),
        ('aluplatte', 1, 0, 2), ('kupferplatte', 1, 0, 2), ('kontroll_basis', 1, 0, 2), ('energieeinheit', 1, 0, 2)]),
    'Z_MOTORGEHAEUSE': K('Motorgehaeuse', [  # Stator: Elektroblech und Kupferwicklung
        ('aluplatte', 4, 0, 1), ('elektroblech', 4, 0, 1), ('pr_kupferspule', 2, 0, 1), ('ic2_spule', 2, 0, 1),
        ('waermeleiter', 1, 0, 2), ('gummi', 1, 0, 3)]),
    'Z_MOTORWELLE': K('Motorwelle', [  # Laeufer mit Neodym-Eisen-Bor-Magneten
        ('stahlwelle', 1, 0, 1), ('neodym', 2, 0, 1), ('bor', 1, 0, 1), ('elektroblech', 2, 0, 1),
        ('dysprosium', 1, 0, 2), ('zahnradbuchse', 2, 0, 2)]),
    'Z_MOTORBLOCK': K('Motorblock', [  # Grauguss-Block, Alu-Kopf, Kurbelwelle, Nockenwelle, Steuerkette
        ('eisenblock', 1, 0, 1), ('alubarren', 4, 0, 1), ('iav_kurbelwelle', 1, 0, 1), ('stahlwelle', 1, 0, 1),
        ('stahlkabel', 2, 0, 2), ('stahlstab', 2, 0, 2), ('gummi', 1, 0, 2), ('iav_zuendkerzen', 1, 0, 2),
        ('nickel', 1, 0, 3)]),
    'Z_MOTORBLOCK_SCHWER': K('Schwerer Motorblock', [  # Vermiculargraphitguss wie bei Lkw-Dieseln
        ('eisenblock', 2, 0, 1), ('graphit', 1, 0, 1), ('iav_kurbelwelle_schwer', 1, 0, 1), ('stahlwelle', 2, 0, 1),
        ('stahlzahnrad', 2, 0, 1), ('stahlstab', 4, 0, 2), ('vanadium', 1, 0, 2), ('molybdaen', 1, 0, 2),
        ('gummi', 2, 0, 2), ('nickel', 1, 0, 3)]),
    'Z_MOTORBLOCK_SPORT': K('Sport-Motorblock', [  # Alu-Block, Titan-Pleuel, natriumgefuellte Ventile, DLC
        ('alublock', 1, 0, 1), ('iav_kurbelwelle', 1, 0, 1), ('stahlwelle', 2, 0, 1), ('titan', 2, 0, 1),
        ('natrium', 1, 0, 1), ('magnesium', 1, 0, 2), ('nickel', 1, 0, 2), ('scandium', 1, 0, 2),
        ('stahlkabel', 2, 0, 2), ('iav_zuendkerzen', 1, 0, 2), ('beryllium', 1, 0, 3)], behalten='alle'),
    'Z_TURBINENSCHAUFELN': K('Turbinenschaufeln', [  # einkristalline Nickel-Superlegierung, YSZ-Waermeschutz
        ('turbinenschaufel', 2, 0, 1), ('nickel', 2, 0, 1), ('kobalt', 1, 0, 1), ('chrom', 1, 0, 1),
        ('tantal', 1, 0, 2), ('rhenium', 1, 0, 2), ('yttrium', 1, 0, 2), ('zirkon', 1, 0, 2), ('hafnium', 1, 0, 3)]),
    'Z_KOLBEN': K('Kolben', [  # Alu-Silizium-Kolben, verchromte Ringe, Kolbenbolzen
        ('iav_kolben', 1, 0, 1), ('alubarren', 1, 0, 1), ('silizium', 1, 0, 1), ('chrom', 1, 0, 2),
        ('stahlstab', 1, 0, 2)]),
    'Z_LAEUFER': K('Kreiskolben', [  # Kohlenstoff-Dichtleisten, Nikasil-Laufbahn
        ('stahlplatte', 2, 0, 1), ('carbonplatte', 1, 0, 1), ('graphit', 1, 0, 1), ('nickel', 1, 0, 2),
        ('silizium', 1, 0, 2), ('zahnradbuchse', 1, 0, 2)]),
    'Z_VERGASER': K('Vergaser', [  # Zink-Druckguss, Messingduesen
        ('zink', 3, 0, 1), ('messingplatte', 1, 0, 1), ('stahlstab', 1, 0, 1), ('gummi', 1, 0, 2),
        ('eisenmechanik', 1, 0, 2)]),
    'Z_EINSPRITZUNG': K('Einspritzanlage', [
        ('stahlstab', 2, 0, 1), ('servo', 1, 0, 1), ('pr_kupferspule', 1, 0, 1), ('kontroll_basis', 1, 0, 1),
        ('kupferkabel', 2, 0, 2), ('nickel', 1, 0, 2), ('chrom', 1, 0, 2), ('gummi', 1, 0, 3)]),
    'Z_DIREKTEINSPRITZUNG': K('Direkteinspritzung', [  # Piezo-Injektoren aus Blei-Zirkonat-Titanat
        ('stahlstab', 2, 0, 1), ('bleiplatte', 1, 0, 1), ('zirkon', 1, 0, 1), ('titan', 1, 0, 1),
        ('kontroll_fortg', 1, 0, 1), ('servo', 1, 0, 1), ('golddraht', 1, 0, 2), ('kupferkabel', 2, 0, 2),
        ('nickel', 1, 0, 2), ('chrom', 1, 0, 2), ('molybdaen', 1, 0, 3)]),
    'Z_STEUERGERAET': K('Motorsteuergeraet', [
        ('kontroll_fortg', 1, 0, 1), ('mikrochip2', 1, 0, 1), ('siliziumchip', 2, 0, 1), ('aluplatte', 1, 0, 2),
        ('kupferkabel', 2, 0, 2), ('tantal', 1, 0, 3), ('gallium', 1, 0, 3)]),
    'Z_UEBERSETZUNG': K('Getriebeuebersetzung', [
        ('stahlwelle', 1, 0, 1), ('zahnradbuchse', 1, 0, 1), ('chrom', 1, 0, 2), ('molybdaen', 1, 0, 2, 2),
        ('vanadium', 1, 0, 2, 2)]),
    'Z_FRM': K('Zylinderlaufbuchsen FRM', [  # faserverstaerktes Metall: Alu mit Kohlenstoff-/Aluminiumoxidfasern
        ('alubarren', 2, 0.5, 1), ('carbonfaser', 1, 1, 1), ('graphit', 1, 0, 2), ('bor', 1, 0, 2, 2),
        ('titan', 1, 0.8, 2, 2), ('scandium', 1, 0, 2, 3), ('beryllium', 1, 0, 3, 3), ('hafnium', 1, 0, 3, 4)]),
    'Z_VENTILTRIEB': K('Ventiltrieb', [  # Chrom-Vanadium-Federn, Titanteller, Natriumventile, Kupfer-Beryllium-Sitze
        ('vanadium', 1, 0.5, 1), ('chrom', 1, 0, 1), ('stahlwelle', 1, 0, 1), ('nickel', 1, 0.5, 2),
        ('titan', 1, 0.8, 2, 2), ('natrium', 1, 0, 2, 2), ('beryllium', 1, 0, 3, 3), ('molybdaen', 1, 0, 3, 4)]),
    'Z_TURBO': K('Turbolader', [  # Turbinenrad aus Nickellegierung, Verdichter aus Aluminium
        ('turbinenscheibe', 1, 0, 1), ('nickel', 2, 0, 1), ('alubarren', 2, 0, 1), ('stahlwelle', 1, 0, 1),
        ('zahnradbuchse', 1, 0, 1), ('titan', 1, 0, 2), ('servo', 1, 0, 2), ('molybdaen', 1, 0, 3)]),
    'Z_TURBO_ECO': K('Turbolader mit variabler Geometrie', [
        ('turbinenscheibe', 1, 0, 1), ('nickel', 2, 0, 1), ('alubarren', 2, 0, 1), ('stahlwelle', 1, 0, 1),
        ('zahnradbuchse', 1, 0, 1), ('servo', 2, 0, 2), ('chrom', 1, 0, 2)]),
    'Z_ACHSE': K('Achse mit Differential', [
        ('stahlwelle', 2, 0, 1), ('zahnradbuchse', 2, 0, 1), ('stahlplatte', 2, 0, 1), ('mangan', 1, 0, 2),
        ('gummi', 1, 0, 3)]),
}

# --- Motoren ---------------------------------------------------------------------------------------------------
OTTO = [  # Kuehler, Lichtmaschine, Abgasanlage mit Katalysator (Platin, Palladium, Rhodium, Ceroxid), Starterbatterie
    ('radiator', 1, 0.3, 1), ('iav_lichtmaschine', 1, 0, 1), ('stahlplatte', 2, 0.5, 2), ('stahlzahnrad', 2, 0.5, 2),
    ('kupferkabel', 4, 0.5, 2), ('gummi', 2, 0.5, 2), ('platin', 1, 0.3, 2), ('palladium', 1, 0.3, 2),
    ('rhodium', 1, 0, 2), ('cer', 1, 0.3, 3), ('bleiplatte', 2, 0.5, 3), ('schwefel', 1, 0, 3), ('chrom', 1, 0.3, 3),
    ('waermeleiter', 1, 0.3, 3)]
DIESEL = [  # Einspritzpumpe, Partikelfilter (Cer), SCR-Katalysator (Vanadium)
    ('radiator', 2, 0.3, 1), ('iav_lichtmaschine', 1, 0, 1), ('stahlplatte', 4, 0.5, 2), ('stahlzahnrad', 4, 0.5, 2),
    ('stahlmechanik', 1, 0.3, 2), ('kupferkabel', 4, 0.5, 2), ('gummi', 2, 0.5, 2), ('platin', 1, 0.3, 2),
    ('palladium', 1, 0.3, 2), ('vanadium', 1, 0.3, 2), ('cer', 1, 0.3, 3), ('bleiplatte', 2, 0.5, 3),
    ('schwefel', 1, 0, 3), ('molybdaen', 1, 0, 3), ('waermeleiter', 1, 0.3, 3)]
SPORT = [  # Titan-Abgasanlage, Iridium-Zuendkerzen, Carbon
    ('titan', 2, 0.5, 1), ('carbonplatte', 1, 0.5, 2), ('natrium', 1, 0, 2), ('nickel', 1, 0.5, 2),
    ('magnesium', 1, 0.5, 3), ('iridium', 1, 0, 3), ('scandium', 1, 0, 3)]
WASSERSTOFF = [  # Typ-IV-Tank: Carbonfaser mit HDPE-Innenhaut
    ('carbonfaser', 4, 0, 1), ('hdpe', 2, 0, 1), ('titan', 2, 0, 1), ('iridium', 1, 0, 2), ('platin', 1, 0, 2),
    ('scandium', 1, 0, 2), ('niob', 1, 0, 3), ('beryllium', 1, 0, 3)]
ELEKTRO = [  # Wechselrichter mit Siliziumkarbid und Galliumnitrid
    ('kupferkabel', 6, 0.5, 1), ('hv_spule', 1, 0.3, 1), ('siliziumchip', 2, 0.5, 1), ('silizium', 1, 0.5, 2),
    ('kontroll_fortg', 1, 0, 2), ('waermeleiter', 1, 0.5, 2), ('neodym', 2, 0.5, 2), ('gallium', 1, 0, 3),
    ('kondensator', 1, 0, 3), ('dysprosium', 1, 0.3, 3), ('terbium', 1, 0, 3)]
JET = [  # Kleintriebwerk
    ('turbinenschaufel', 4, 0.5, 1), ('turbinenscheibe', 1, 0.3, 1), ('titan', 2, 0.5, 1), ('nickel', 4, 0.5, 1),
    ('kobalt', 1, 0.5, 2), ('rhenium', 1, 0, 2), ('yttrium', 1, 0, 2), ('zirkon', 1, 0, 2), ('servo', 1, 0, 2),
    ('kontroll_fortg', 1, 0, 2), ('hafnium', 1, 0, 3), ('waermeleiter', 1, 0, 3)]
EXOTISCH = [  # Versuchsmotoren der IVLabs
    ('plasmakern', 1, 0, 1), ('dilithium', 2, 0, 1), ('isolinear2', 1, 0, 1), ('caesium', 1, 0, 2),
    ('europium', 1, 0, 2), ('kontroll_ultimativ', 1, 0, 2), ('hv_spule', 2, 0, 2), ('niob', 1, 0, 3)]
SUPRALEITER = [  # Niob-Titan und Yttrium-Barium-Kupferoxid
    ('niob', 2, 0, 1), ('titan', 1, 0, 1), ('yttrium', 1, 0, 2), ('barium', 1, 0, 2), ('kupferplatte', 1, 0, 2),
    ('kontroll_elite', 1, 0, 2)]
BOOT = [  # Aussenborder: Bronze, Opferanoden aus Zink
    ('bronzeplatte', 2, 0, 1), ('zink', 2, 0, 1), ('stahlwelle', 1, 0, 1), ('konstantan', 1, 0, 2), ('gummi', 1, 0, 2)]

T.update({
    'MOTOR_OTTO': K('Ottomotor', OTTO),
    'MOTOR_KLEIN': K('Kleiner Ottomotor', [('alubarren', 6, 0.5, 1)] + OTTO),
    'MOTOR_SPORT': K('Sportmotor', OTTO + SPORT),
    'MOTOR_WANKEL': K('Wankelmotor', OTTO + [('stahlplatte', 2, 0, 1), ('carbonplatte', 1, 0, 2),
                                             ('zahnradbuchse', 2, 0, 2)]),
    'MOTOR_DIESEL': K('Dieselmotor', DIESEL),
    'MOTOR_WASSERSTOFF': K('Wasserstoff-Rennmotor', OTTO + SPORT + WASSERSTOFF),
    'MOTOR_ELEKTRO': K('Elektromotor', ELEKTRO),
    'MOTOR_ELEKTRO_SUPRA': K('Supraleitender Elektromotor', ELEKTRO + SUPRALEITER),
    'MOTOR_AUSSENBORDER': K('Aussenborder', OTTO + BOOT),
    'MOTOR_AUSSENBORDER_E': K('Elektro-Aussenborder', ELEKTRO + BOOT),
    'MOTOR_EXOTISCH': K('Versuchsmotor', OTTO + EXOTISCH, behalten='alle'),
    'MOTOR_ZEITROTOR': K('Zeitrotor-Motor', OTTO + SPORT + EXOTISCH,
                         bauteile=[('mts:ivv.engineblockperformance', 1), ('mts:ivv.enginepiston', 6)]),
    'MOTOR_JET': K('Kleintriebwerk', JET, bauteile=[('mts:ivv.enginejetblade', 2)]),
    'MOTOR_SCHUBDUESE': K('Schwenkduese', [
        ('servo', 2, 0, 1), ('titan', 2, 0, 1), ('niob', 1, 0, 2), ('hafnium', 1, 0, 2), ('kontroll_elite', 1, 0, 2),
        ('kupferplatte', 2, 0, 3)]),
    'MOTOR_STRASSENJET': K('V8 mit Strahltriebwerken', [
        ('titan', 4, 0, 1), ('rhenium', 1, 0, 2), ('kontroll_elite', 1, 0, 2), ('carbonplatte', 2, 0, 2)]),
    'MOTOR_RAKETE': K('Raketentriebwerk', [  # Duese aus Niob-Hafnium (C-103), regenerativ gekuehlte Kupferbrennkammer
        ('niob', 2, 0, 1), ('hafnium', 1, 0, 1), ('kupferplatte', 4, 0, 1), ('titan', 2, 0, 1), ('nickel', 4, 0, 1),
        ('chrom', 1, 0, 2), ('turbinenscheibe', 2, 0, 2), ('servo', 2, 0, 2), ('kontroll_elite', 1, 0, 2),
        ('graphit', 2, 0, 3), ('zirkon', 1, 0, 3)], behalten='alle'),
    'MOTOR_URMOTOR': K('Einzylinder aus Stein', [('eisenblock', 1, 0, 1)] + DIESEL, behalten='alle'),
    'MOTOR_DAMPF': K('Dampfmaschine', [  # Kessel aus Stahl, kupferne Feuerbuechse, Graugusszylinder, Schamotte
        ('stahlblock', 4, 0, 1), ('kupferplatte', 4, 0, 1), ('eisenblock', 2, 0, 1), ('messingplatte', 2, 0, 1),
        ('stahlwelle', 2, 0, 1), ('bronzeplatte', 2, 0, 2), ('stahlstab', 4, 0, 2), ('stahlzahnrad', 2, 0, 2),
        ('kessel', 1, 0, 2), ('ziegel', 8, 0, 2), ('radiator', 1, 0, 3)]),
    'FAHRRADKETTE': K('Fahrradantrieb', [
        ('stahlkabel', 2, 0, 1), ('stahlzahnrad', 2, 0, 1), ('zahnradbuchse', 2, 0, 1), ('alustab', 1, 0, 1),
        ('plastik', 1, 0, 2), ('chrom', 1, 0, 3)]),
    'SOUNDBOX': K('Klangmodul', [
        ('neodym', 1, 0, 1), ('kupferkabel', 2, 0, 1), ('plastik', 2, 0, 1), ('papier', 1, 0, 2),
        ('siliziumchip', 1, 0, 2), ('lautsprecher_cc', 1, 0, 3)]),
    'BOOTSSCHRAUBE': K('Bootsschraube', [  # Nickel-Aluminium-Bronze
        ('bronzeplatte', 2, 0, 1), ('nickel', 1, 0, 1), ('stahlwelle', 1, 0, 1), ('alubarren', 1, 0, 2),
        ('mangan', 1, 0, 3)]),
})

# --- Raeder und Fahrwerk ----------------------------------------------------------------------------------------
REIFEN = [  # Stahlguertel und Wulstkern, Textilkarkasse, Alufelge, Radlager, Ventil aus Messing, Wuchtgewicht aus Zink
    ('stahlkabel', 2, 0.7, 1), ('gew_stoff', 1, 0.5, 1), ('aluplatte', 2, 0.7, 1), ('zahnradbuchse', 1, 0, 2),
    ('messingplatte', 1, 0, 3), ('zink', 1, 0, 3)]
T.update({
    'REIFEN': K('Reifen', REIFEN),
    'REIFEN_RENN': K('Rennreifen', REIFEN + [('carbonfaser', 1, 0, 2), ('magnesium', 1, 0, 3)], behalten='alle'),
    'REIFEN_GELAENDE': K('Gelaendereifen', REIFEN + [('wolfram', 1, 0, 3)], behalten='alle'),
    'REIFEN_SPIRAL': K('Reifen mit Spiralprofil', REIFEN + [('titan', 1, 0, 2)], behalten='alle'),
    'REIFEN_ALT': K('Abgefahrener Reifen', [], behalten='alle'),
    'REIFEN_KLOTZ': K('Klotzrad', [('gummi', 1, 0, 1), ('bretter', 1, 0, 2)], behalten='alle'),
    'REIFEN_SPIELZEUG': K('Spielzeugrad', [('plastik', 3, 0, 1), ('hdpe', 1, 0, 1), ('stahlstab', 1, 0, 2)]),
    'REIFEN_STEIN': K('Steinrad', [('stein', 8, 0, 1), ('stahlwelle', 1, 0, 2), ('zahnradbuchse', 1, 0, 2)],
                      behalten='alle'),
    'UNSICHTBAR_RAD': K('Unsichtbares Rad', [('gummi', 2, 0, 1), ('stahlkabel', 1, 0, 2)],
                        bauteile=[('mts:ivv.invisipaint', 1)]),
    'FELGE': K('Felge', [  # geschmiedetes Aluminium, Magnesium, Chrom auf Nickel
        ('aluplatte', 4, 0, 1), ('magnesium', 1, 0, 2), ('nickel', 1, 0, 2), ('chrom', 1, 0, 2), ('stahlstab', 1, 0, 2),
        ('titan', 1, 0, 3)]),
    'FELGE_CARBON': K('Carbonfelge', [
        ('aluplatte', 2, 0, 1), ('carbonplatte', 2, 0, 1), ('carbonfaser', 1, 0, 2), ('titan', 1, 0, 2),
        ('chrom', 1, 0, 3)]),
    'FELGE_SPEICHEN': K('Speichenfelge', [  # Speichennippel aus Messing
        ('stahlkabel', 6, 0, 1), ('stahlplatte', 2, 0, 1), ('chrom', 2, 0, 1), ('nickel', 1, 0, 2),
        ('messingplatte', 1, 0, 3)]),
    'FELGENSATZ': K('Radsatz', [
        ('aluplatte', 4, 0.5, 1), ('gummi', 4, 0.5, 1), ('stahlkabel', 2, 0.5, 1), ('zahnradbuchse', 2, 0, 2),
        ('magnesium', 1, 0, 3)]),
    'HOEHERLEGUNG': K('Hoeherlegungssatz', [  # Chrom-Vanadium-Federn
        ('iav_schraubenfeder', 2, 0.5, 1), ('iav_hydraulik', 1, 0.5, 1), ('stahlstab', 2, 0.5, 1),
        ('vanadium', 1, 0, 2), ('chrom', 1, 0, 2), ('gummi', 1, 0, 3)]),
    'SCHWEBERAD': K('Schweberad', [  # Magnetschwebetechnik mit Supraleitern
        ('neodym', 2, 0.5, 1), ('niob', 1, 0.5, 1), ('kupferkabel', 4, 0.5, 1), ('yttrium', 1, 0, 2),
        ('barium', 1, 0, 2), ('energieeinheit', 1, 0.5, 2), ('kontroll_elite', 1, 0, 2), ('hv_spule', 1, 0, 2),
        ('gadolinium', 1, 0, 3)], behalten='alle'),
    'HYDRAULIKSATZ': K('Hydraulikfahrwerk', [  # Lowrider: Pumpe und Batteriebank im Kofferraum
        ('iav_hydraulik', 2, 0.5, 1), ('stahlstab', 2, 0.5, 1), ('chrom', 1, 0, 1), ('ic2_motor', 1, 0, 1),
        ('bleiplatte', 2, 0.5, 2), ('schwefel', 1, 0, 2), ('kupferkabel', 2, 0.5, 2), ('gummi', 1, 0, 2),
        ('steuerschaltung', 1, 0, 3)]),
})

# --- Sitze, Hupen, Zubehoer ---------------------------------------------------------------------------------------
HUPE = [  # Fanfare: Membran, Magnetspule, Trichter aus Messing, Silberkontakte
    ('stahlplatte', 1, 0, 1), ('pr_kupferspule', 1, 0, 1), ('messingplatte', 1, 0, 1), ('kupferkabel', 2, 0, 1),
    ('silber', 1, 0, 2), ('gummi', 1, 0, 3)]
LAUTSPRECHER = [
    ('neodym', 2, 0, 1), ('pr_kupferspule', 2, 0, 1), ('plastik', 3, 0, 1), ('leiterplatte', 1, 0, 1),
    ('papier', 2, 0, 2), ('siliziumchip', 1, 0, 2), ('lautsprecher_cc', 1, 0, 3)]
FUNK = [  # Quarzoszillator, Antenne
    ('leiterplatte', 1, 0, 1), ('frequenzmodul', 1, 0, 1), ('funkschaltung', 1, 0, 1), ('quarz', 1, 0, 1),
    ('kupferkabel', 2, 0, 1), ('siliziumchip', 1, 0, 2), ('plastik', 1, 0, 2), ('stahlkabel', 1, 0, 2),
    ('neodym', 1, 0, 3), ('germanium', 1, 0, 3)]
LED = [('gallium', 1, 0, 1), ('indium', 1, 0, 1), ('yttrium', 1, 0, 2), ('cer', 1, 0, 2)]  # InGaN mit YAG:Ce
T.update({
    'SITZ': K('Sitz', [  # Sitzheizung mit Konstantan-Heizdraht
        ('stahlstab', 2, 0, 1), ('bauschaum', 1, 0, 1), ('robuster_stoff', 1, 0, 1), ('gew_stoff', 1, 0, 2),
        ('stahlmechanik', 1, 0, 2), ('konstantan', 1, 0, 3), ('kupferkabel', 1, 0, 3)], behalten='alle'),
    'SITZ_LKW': K('Lkw-Sitz', [  # luftgefedert
        ('stahlstab', 2, 0, 1), ('bauschaum', 1, 0, 1), ('robuster_stoff', 1, 0, 1), ('gew_stoff', 1, 0, 2),
        ('stahlmechanik', 1, 0, 2), ('gummi', 1, 0, 2), ('servo', 1, 0, 3)], behalten='alle'),
    'UNSICHTBAR_SITZ': K('Unsichtbarer Sitz', [('stahlstab', 1, 0, 1), ('robuster_stoff', 1, 0, 2)],
                         bauteile=[('mts:ivv.invisipaint', 1)]),
    'HUPE': K('Hupe', HUPE),
    'HUPE_LUFT': K('Drucklufthorn', HUPE + [('servo', 1, 0, 2), ('messingplatte', 2, 0, 1)]),
    'HUPE_MOTOR': K('Klaxon', HUPE + [('pr_motor', 1, 0, 1)]),
    'HUPE_MELODIE': K('Melodiehupe', HUPE + [('leiterplatte', 1, 0, 2), ('siliziumchip', 1, 0, 2), ('neodym', 1, 0, 2),
                                             ('lautsprecher_cc', 1, 0, 3)]),
    'KUPPLUNG': K('Anhaengerkupplung', [  # geschmiedet, verchromte Kugel, verzinkt
        ('stahlstab', 2, 0.5, 1), ('stahlplatte', 2, 0.5, 1), ('mangan', 1, 0.5, 1), ('chrom', 1, 0, 2),
        ('zink', 1, 0.5, 2), ('stahlmechanik', 1, 0, 2)]),
    'WINDE': K('Seilwinde', [
        ('stahlseil', 1, 0, 1), ('ic2_motor', 1, 0, 1), ('stahlzahnrad', 2, 0, 1), ('stahlplatte', 2, 0, 1),
        ('zahnradbuchse', 1, 0, 2), ('kupferkabel', 2, 0, 2), ('stahlstab', 1, 0, 2), ('steuerschaltung', 1, 0, 3)]),
    'WINDENHALTER': K('Windenhalter', [
        ('stahlplatte', 3, 0, 1), ('stahlstab', 2, 0, 1), ('zink', 1, 0, 2), ('mangan', 1, 0, 3)]),
    'FUNKGERAET': K('Funkgeraet', FUNK),
    'FUNKSCANNER': K('Funkscanner', FUNK + [('empfaengerschaltung', 1, 0, 1)]),
    'RADARWARNER': K('Radarwarner', [  # Galliumarsenid- und Germanium-Dioden
        ('leiterplatte', 1, 0, 1), ('empfaengerschaltung', 1, 0, 1), ('gallium', 1, 0, 1), ('arsen', 1, 0, 2),
        ('germanium', 1, 0, 2), ('siliziumchip', 1, 0, 2), ('plastik', 1, 0, 2), ('kupferkabel', 1, 0, 2),
        ('frequenzmodul', 1, 0, 3)]),
    'KARTON': K('Karton', [('schleimball', 1, 0, 2)], behalten='alle'),
    'KISTE': K('Kiste', [('stahlstab', 1, 0, 2), ('eisenmechanik', 1, 0, 2)], behalten='alle'),
    'GESCHENK': K('Geschenk', [('faden', 2, 0, 2)], behalten='alle'),
    'CONTAINER': K('Frachtcontainer', [  # wetterfester Stahl (Kupfer, Chrom, Nickel), Boden aus Holz
        ('stahlblock', 4, 0, 1), ('kupferbarren', 1, 0, 1), ('chrom', 1, 0, 1), ('holz', 4, 0, 1),
        ('nickel', 1, 0, 2), ('zink', 2, 0, 2), ('stahlstab', 4, 0, 2), ('eisenmechanik', 2, 0, 2),
        ('gummi', 1, 0, 3)]),
    'RUCKSACK': K('Rucksack', [
        ('robuster_stoff', 2, 0, 1), ('gew_stoff', 1, 0, 1), ('alustab', 1, 0, 2), ('faden', 2, 0, 2),
        ('zink', 1, 0, 3)], behalten='alle'),
    'TRUHE': K('Truhe', [('stahlplatte', 1, 0, 2), ('eisenmechanik', 1, 0, 2)], behalten='alle'),
    'LIDAR': K('LIDAR', [  # Laserdioden aus Galliumarsenid, InGaAs-Empfaenger, Germanium-Optik, Erbium-Faserverstaerker
        ('iav_kamera', 1, 0, 1), ('gallium', 1, 0, 1), ('indium', 1, 0, 1), ('servo', 1, 0, 1),
        ('germanium', 1, 0, 2), ('glasscheibe', 1, 0, 2), ('kontroll_elite', 1, 0, 2), ('kalkprozessor', 1, 0, 2),
        ('aluplatte', 1, 0, 3), ('erbium', 1, 0, 3)]),
    'LICHTLEISTE': K('LED-Lichtleiste', LED + [
        ('alubarren', 2, 0, 1), ('plastik', 2, 0, 1), ('kupferkabel', 2, 0, 2), ('leiterplatte', 1, 0, 2),
        ('gummi', 1, 0, 3)]),
    'BLAULICHT': K('Blaulichtbalken', [
        ('gallium', 1, 0, 1), ('indium', 1, 0, 1), ('alubarren', 2, 0, 1), ('plastik', 2, 0, 1), ('arsen', 1, 0, 2),
        ('kupferkabel', 2, 0, 2), ('leiterplatte', 1, 0, 2), ('steuerschaltung', 1, 0, 2), ('farbe_blau', 1, 0, 3),
        ('farbe_rot', 1, 0, 3)]),
    'DACHSESSEL': K('Sessel', [
        ('holz', 2, 0, 1), ('leder', 1, 0, 1), ('wolle', 2, 0, 1), ('bauschaum', 1, 0, 2), ('stahlseil', 1, 0, 2),
        ('robuster_stoff', 1, 0, 2)]),
    'BOHRER': K('Bohrgeraet', [  # Hartmetall (Wolframkarbid mit Kobalt), Diamantbesatz
        ('bohrkopf', 2, 0, 1), ('stahlblock', 2, 0, 1), ('wolfram', 2, 0, 1), ('kobalt', 1, 0, 1),
        ('iav_hydraulik', 2, 0, 1), ('ic2_motor', 2, 0, 1), ('diamant', 2, 0, 2), ('stahlzahnrad', 4, 0, 2),
        ('stahlwelle', 1, 0, 2), ('kupferkabel', 4, 0, 3)]),
    'RAMME': K('Rammschutz', [  # Manganhartstahl
        ('stahlblock', 4, 0, 1), ('mangan', 2, 0, 1), ('stahlplatte', 4, 0, 1), ('gummi', 2, 0, 2),
        ('stahlstab', 2, 0, 2), ('iav_schraubenfeder', 1, 0, 3)]),
    'KENNZEICHEN': K('Kennzeichen', [
        ('aluplatte', 1, 0, 1), ('plastik', 1, 0, 2), ('farbe_schwarz', 1, 0, 2)], behalten='alle'),
    'LAUTSPRECHER': K('Lautsprecher', LAUTSPRECHER + [('alubarren', 2, 0, 2)]),
    'BOOMBOX': K('Kofferradio', LAUTSPRECHER + [('kl_energieeinheit', 1, 0, 2), ('stahlmechanik', 1, 0, 3),
                                               ('frequenzmodul', 1, 0, 2)]),
    'TASCHENLAMPE': K('Taschenlampe', LED + [
        ('alubarren', 1, 0, 1), ('glasscheibe', 1, 0, 1), ('kl_energieeinheit', 1, 0, 1), ('kupferkabel', 1, 0, 2),
        ('gummi', 1, 0, 2)]),
    'KANISTER': K('Kanister', [
        ('stahlplatte', 3, 0, 1), ('gummi', 1, 0, 1), ('stahlmechanik', 1, 0, 2), ('zinn', 1, 0, 2),
        ('farbe_gruen', 1, 0, 3)]),
    'HANDSCHUHFACH': K('Handschuhfach', [
        ('plastik', 2, 0, 1), ('hdpe', 1, 0, 1), ('eisenmechanik', 1, 0, 2), ('kupferkabel', 1, 0, 3)]),
    'HANDBREMSE': K('Handbremse', [
        ('stahlkabel', 2, 0, 1), ('stahlstab', 1, 0, 1), ('stahlmechanik', 1, 0, 1), ('plastik', 1, 0, 2),
        ('leder', 1, 0, 3)]),
    'WERKBANK_MOTOR': K('Motorwerkbank', [  # mit Leistungspruefstand
        ('stahlblock', 2, 0, 1), ('stahlplatte', 4, 0, 1), ('stahlmechanik', 2, 0, 1), ('iav_hydraulik', 1, 0, 1),
        ('iav_bildschirm', 1, 0, 2), ('kontroll_fortg', 1, 0, 2), ('generatorblock', 1, 0, 2),
        ('kupferkabel', 4, 0, 2), ('leiterplatte', 1, 0, 3)], behalten='alle'),
    'WERKBANK_WAFFE': K('Waffenwerkbank', [
        ('stahlblock', 2, 0, 1), ('stahlplatte', 4, 0, 1), ('stahlmechanik', 2, 0, 1), ('saegeblatt', 1, 0, 2),
        ('bohrkopf', 1, 0, 2), ('servo', 1, 0, 2), ('holz', 4, 0, 2), ('glasscheibe', 1, 0, 3)], behalten='alle'),
})

# --- Karosserie und Zierteile --------------------------------------------------------------------------------------
T.update({
    'STOSSSTANGE': K('Stossstange', [  # Kunststoff mit Pralldaempfer aus Schaum und Quertraeger aus Stahl
        ('plastik', 4, 0, 1), ('hdpe', 2, 0, 1), ('stahlstab', 2, 0, 1), ('bauschaum', 1, 0, 2), ('aluplatte', 1, 0, 2),
        ('farbe_schwarz', 1, 0, 3)]),
    'SPOILER': K('Heckfluegel', [
        ('carbonplatte', 2, 0.5, 1), ('carbonfaser', 2, 0.5, 1), ('aluplatte', 1, 0, 2), ('plastik', 1, 0, 2),
        ('titan', 1, 0, 3)], behalten='alle'),
    'FAHNE': K('Fahne', [('stahlstab', 1, 0, 1), ('gew_stoff', 2, 0, 1), ('farbstoff', 2, 0, 2)]),
    'TAXISCHILD': K('Taxischild', [
        ('plastik', 2, 0, 1), ('leiterplatte', 1, 0, 1), ('gallium', 1, 0, 2), ('kupferkabel', 1, 0, 2),
        ('farbe_gelb', 1, 0, 2), ('papier', 1, 0, 3)]),
    'UNTERFAHRSCHUTZ': K('Unterfahrschutz', [
        ('aluplatte', 4, 0, 1), ('stahlplatte', 2, 0, 1), ('stahlstab', 1, 0, 2), ('titan', 1, 0, 3)]),
    'AUFKLEBER': K('Aufkleber', [('plastik', 1, 0, 2), ('farbstoff', 1, 0, 2)], behalten='alle'),
    'RADMUTTERN': K('Radmuttern', [('stahlstab', 1, 0, 1), ('chrom', 1, 0, 2), ('zink', 1, 0, 2)]),
    'SCHLEIFE': K('Schleife', [('gew_stoff', 1, 0, 2), ('faden', 1, 0, 2)], behalten='alle'),
    'PUPPE': K('Puppe', [  # wie ein Crashtest-Dummy
        ('plastik', 4, 0, 1), ('hdpe', 2, 0, 1), ('bauschaum', 2, 0, 1), ('stahlstab', 2, 0, 1),
        ('stahlmechanik', 2, 0, 2), ('robuster_stoff', 2, 0, 2), ('wolle', 1, 0, 3), ('leder', 1, 0, 3)]),
    'TEDDY': K('Teddybaer', [
        ('wolle', 3, 0, 1), ('gew_stoff', 1, 0, 1), ('faden', 1, 0, 2), ('plastik', 1, 0, 2), ('farbe_braun', 1, 0, 3)]),
    'LEUCHTE_HALOGEN': K('Halogenscheinwerfer', [  # Wolframwendel, Iod, Reflektor aus Aluminium
        ('glasscheibe', 1, 0, 1), ('alubarren', 1, 0, 1), ('wolfram', 1, 0, 1), ('iod', 1, 0, 2),
        ('kupferkabel', 1, 0, 2), ('plastik', 1, 0, 2), ('gummi', 1, 0, 3)]),
    'LEUCHTE_XENON': K('Xenon-Scheinwerfer', [  # Metallhalogenid: Scandium- und Natriumiodid, Zuendgeraet
        ('glasscheibe', 1, 0, 1), ('alubarren', 1, 0, 1), ('scandium', 1, 0, 1), ('natrium', 1, 0, 1),
        ('iod', 1, 0, 2), ('hv_spule', 1, 0, 2), ('quecksilber', 1, 0, 3), ('kupferkabel', 1, 0, 2)]),
    'LEUCHTE_LED': K('LED-Scheinwerfer', LED + [
        ('leiterplatte', 1, 0, 1), ('alubarren', 2, 0, 1), ('glasscheibe', 1, 0, 1), ('siliziumchip', 1, 0, 2),
        ('kupferkabel', 2, 0, 2), ('plastik', 1, 0, 2)]),
    'LEUCHTE_SIGNAL': K('Signalleuchte', [
        ('gallium', 1, 0, 1), ('indium', 1, 0, 1), ('plastik', 1, 0, 1), ('leiterplatte', 1, 0, 2),
        ('kupferkabel', 1, 0, 2), ('arsen', 1, 0, 3)]),
    'LATERNE': K('Laterne', [('messingplatte', 1, 0, 1), ('glasscheibe', 1, 0, 1), ('hanffaser', 1, 0, 2)],
                 behalten='alle'),
    'LEUCHTENSCHUTZ': K('Leuchtenschutz', [('stahlstab', 2, 0, 1), ('stahlplatte', 1, 0, 1), ('zink', 1, 0, 3)]),
    'VERDECK': K('Verdeck', [('stahlstab', 2, 0, 1), ('leinen', 1, 0, 2)]),
    'AUFBAU_CONTAINER': K('Containeraufbau', [
        ('stahlblock', 4, 0, 1), ('iav_rahmen_stahl', 2, 0, 1), ('stahlplatte', 6, 0, 1), ('zink', 2, 0, 2),
        ('eisenmechanik', 2, 0, 2), ('holz', 2, 0, 3)]),
    'AUFBAU_PRITSCHE': K('Pritsche', [
        ('stahlblock', 2, 0, 1), ('iav_rahmen_stahl', 2, 0, 1), ('holz', 8, 0, 1), ('stahlstab', 4, 0, 2),
        ('zink', 2, 0, 2)]),
    'AUFBAU_SATTEL': K('Sattelkupplung', [  # mit Graphit-Gleitplatte
        ('stahlblock', 4, 0, 1), ('iav_rahmen_stahl', 2, 0, 1), ('stahlmechanik', 2, 0, 1), ('mangan', 1, 0, 1),
        ('graphit', 1, 0, 2), ('stahlplatte', 4, 0, 2), ('zink', 1, 0, 3)]),
    'AUFBAU_RUNGEN': K('Rungenpritsche', [
        ('stahlblock', 2, 0, 1), ('iav_rahmen_stahl', 2, 0, 1), ('holz', 12, 0, 1), ('stahlstab', 6, 0, 2),
        ('zink', 1, 0, 3)]),
    'AUFBAU_ABSCHLEPP': K('Abschleppaufbau', [
        ('stahlblock', 4, 0, 1), ('iav_rahmen_stahl', 2, 0, 1), ('stahlseil', 2, 0, 1), ('iav_hydraulik', 2, 0, 1),
        ('ic2_motor', 1, 0, 1), ('stahlzahnrad', 2, 0, 2), ('stahlplatte', 4, 0, 2), ('mangan', 1, 0, 3)]),
    'UEBERROLLKAEFIG': K('Ueberrollkaefig', [  # Chrom-Molybdaen-Rohre
        ('stahlstab', 8, 0, 1), ('chrom', 1, 0, 1), ('molybdaen', 1, 0, 2), ('stahlplatte', 2, 0, 2),
        ('bauschaum', 1, 0, 3), ('robuster_stoff', 1, 0, 3)]),
    'FOLIE': K('Folie', [('plastik', 2, 0, 1), ('farbstoff', 1, 0, 2), ('schleimball', 1, 0, 3)]),
})

# --- Waffen und Munition -------------------------------------------------------------------------------------------
HANDWAFFE = [  # Lauf aus Chrom-Molybdaen-Vanadium-Stahl, Verschluss, Abzug, Nickel-Bor-Beschichtung
    ('stahlstab', 2, 0.7, 1), ('stahlplatte', 2, 0.7, 1), ('stahlmechanik', 1, 0.5, 1), ('chrom', 1, 0.5, 1),
    ('revolverhahn', 1, 0, 2), ('revolverlauf', 1, 0.3, 2), ('molybdaen', 1, 0, 2), ('vanadium', 1, 0.5, 2),
    ('stahlkabel', 1, 0.5, 2), ('plastik', 1, 0.7, 2), ('nickel', 1, 0, 3)]
ENERGIEWAFFE = [
    ('kondensator', 2, 0, 1), ('energieeinheit', 1, 0, 1), ('hv_spule', 2, 0, 1), ('kontroll_elite', 1, 0, 2),
    ('niob', 1, 0, 2), ('stahlplatte', 2, 0, 2), ('kupferkabel', 4, 0, 2), ('waermeleiter', 1, 0, 3)]
RAKETENWERFER = [
    ('alubarren', 2, 0.5, 1), ('carbonfaser', 2, 0.5, 1), ('stahlmechanik', 1, 0, 1), ('glasscheibe', 1, 0, 2),
    ('plastik', 1, 0, 2)]
SUCHKOPF = [  # Infrarot-Suchkopf: Germanium-Optik, Indiumantimonid-Detektor
    ('iav_kamera', 1, 0, 1), ('germanium', 1, 0, 1), ('indium', 1, 0, 1), ('kontroll_fortg', 1, 0, 1),
    ('kl_energieeinheit', 1, 0, 2), ('antimon', 1, 0, 3)]
T.update({
    'PISTOLE': K('Pistole', HANDWAFFE),
    'REVOLVER': K('Revolver', HANDWAFFE + [('revolvertrommel', 1, 0, 1), ('holzgriff', 1, 0, 3)]),
    'GEWEHR': K('Gewehr', HANDWAFFE + [('alubarren', 2, 0.5, 1), ('zink', 1, 0, 2), ('carbonplatte', 1, 0, 3)]),
    'FLINTE': K('Flinte', HANDWAFFE + [('holz', 2, 0, 2), ('holzgriff', 1, 0, 3)]),
    'SCHARFSCHUETZE': K('Praezisionsgewehr', HANDWAFFE + [('carbonfaser', 1, 0, 2), ('holz', 2, 0, 3)]),
    'MINIGUN': K('Minigun', [
        ('stahlstab', 6, 0, 1), ('ic2_motor', 1, 0, 1), ('energieeinheit', 1, 0, 1), ('stahlmechanik', 3, 0, 1),
        ('stahlplatte', 4, 0, 1), ('chrom', 2, 0, 1), ('vanadium', 1, 0, 2), ('molybdaen', 1, 0, 2),
        ('kupferkabel', 2, 0, 2), ('alubarren', 2, 0, 2)]),
    'SIGNALPISTOLE': K('Signalpistole', [('plastik', 2, 0, 1), ('stahlstab', 1, 0, 1), ('stahlmechanik', 1, 0, 2)]),
    'STASER': K('Betaeubungsstrahler', ENERGIEWAFFE + [('gallium', 1, 0, 2)]),
    'RAILGUN': K('Railgun', ENERGIEWAFFE + [('kupferplatte', 4, 0, 1), ('wolfram', 2, 0, 1), ('graphit', 1, 0, 3)]),
    'ANTIGRAV': K('Antigravitationswerfer', ENERGIEWAFFE + [
        ('shulkerschale', 2, 0, 1), ('neodym', 2, 0, 1), ('europium', 1, 0, 3)]),
    'KANONE': K('Kanone', [('bronzeplatte', 4, 0, 1), ('eisenblock', 2, 0, 1), ('holz', 4, 0, 2), ('stahlseil', 1, 0, 3)]),
    'GRANATWERFER': K('Granatwerfer', [
        ('stahlstab', 2, 0, 1), ('alubarren', 2, 0, 1), ('stahlmechanik', 2, 0, 1), ('plastik', 1, 0, 2),
        ('ananas', 1, 0, 2), ('kokosnuss', 1, 0, 3)]),
    'WASSERWERFER': K('Spruehgeraet', [
        ('plastik', 3, 0, 1), ('hdpe', 2, 0, 1), ('ic2_motor', 1, 0, 1), ('gummi', 1, 0, 2),
        ('kl_energieeinheit', 1, 0, 2), ('iav_hydraulik', 1, 0, 3)]),
    'RAKETENWERFER': K('Raketenwerfer', RAKETENWERFER),
    'RAKETENWERFER_LENK': K('Lenkflugkoerperwerfer', RAKETENWERFER + SUCHKOPF),
    'BORD_MG': K('Bordmaschinengewehr', [
        ('stahlstab', 4, 0, 1), ('stahlmechanik', 2, 0, 1), ('chrom', 1, 0, 1), ('servo', 1, 0, 1),
        ('stahlplatte', 4, 0, 1), ('vanadium', 1, 0, 2), ('molybdaen', 1, 0, 2), ('kupferkabel', 2, 0, 2)]),
    'TAEUSCHKOERPER': K('Taeuschkoerperwerfer', [  # Magnesium-Teflon-Fackeln
        ('magnesium', 2, 0, 1), ('plastik', 2, 0, 1), ('stahlplatte', 2, 0, 1), ('strontium', 1, 0, 2),
        ('servo', 1, 0, 2)]),
    'LASER': K('Laserkanone', [  # Rubin- und Nd:YAG-Laser, Thulium-Faserlaser
        ('rubin', 2, 0, 1), ('neodym', 1, 0, 1), ('yttrium', 1, 0, 1), ('kondensator', 2, 0, 1),
        ('energieeinheit', 1, 0, 1), ('glasscheibe', 1, 0, 2), ('kontroll_elite', 1, 0, 2), ('kupferkabel', 4, 0, 2),
        ('waermeleiter', 1, 0, 2), ('thulium', 1, 0, 3)]),
    'BORD_RAKETEN': K('Raketenbehaelter', RAKETENWERFER + [('servo', 2, 0, 1), ('kontroll_fortg', 1, 0, 1),
                                                         ('kupferkabel', 4, 0, 2)]),
    'BORD_LENKRAKETEN': K('Lenkraketenbehaelter', RAKETENWERFER + SUCHKOPF + [
        ('servo', 2, 0, 1), ('iav_radar1', 1, 0, 2), ('kupferkabel', 4, 0, 2)]),
    'WAFFENHALTERUNG': K('Waffenhalterung', [
        ('servo', 2, 0, 1), ('stahlzahnrad', 2, 0, 1), ('zahnradbuchse', 2, 0, 1), ('stahlplatte', 2, 0, 1),
        ('kupferkabel', 2, 0, 2), ('steuerschaltung', 1, 0, 2)]),
    'DACHLAFETTE': K('Dachlafette', [
        ('stahlblock', 2, 0, 1), ('servo', 1, 0, 1), ('stahlzahnrad', 2, 0, 1), ('zahnradbuchse', 2, 0, 1),
        ('stahlplatte', 2, 0, 2)]),
    'FLAK': K('Nahbereichsabwehr', [  # Gatling mit Radar und Feuerleitrechner, Wolfram-Geschosse
        ('stahlblock', 4, 0, 1), ('stahlstab', 8, 0, 1), ('iav_radar2', 1, 0, 1), ('iav_milcomputer2', 1, 0, 1),
        ('servo', 4, 0, 1), ('ic2_motor', 2, 0, 1), ('wolfram', 2, 0, 2), ('chrom', 2, 0, 2), ('vanadium', 1, 0, 2),
        ('molybdaen', 1, 0, 2), ('kupferkabel', 8, 0, 2), ('kalkprozessor', 1, 0, 2), ('germanium', 1, 0, 3)]),
    'IONENSTRAHL': K('Ionenstrahler', [  # Caesium- und Quecksilber-Ionen
        ('kupferspulenblock', 1, 0, 1), ('hv_spule', 4, 0, 1), ('transformator', 1, 0, 1), ('caesium', 2, 0, 1),
        ('kondensator', 2, 0, 1), ('energieeinheit', 2, 0, 1), ('stahlblock', 2, 0, 1), ('quecksilber', 1, 0, 2),
        ('kontroll_ultimativ', 1, 0, 2), ('plasmakern', 1, 0, 2), ('wolfram', 2, 0, 2)]),
    'GRIFF': K('Griff', [('plastik', 1, 0, 1), ('gummi', 1, 0, 1), ('alubarren', 1, 0, 2)]),
    'ZIELFERNROHR': K('Zielfernrohr', [  # Lanthan-Kronglas, Strichplatte mit Wolframdraht
        ('alubarren', 1, 0, 1), ('glasscheibe', 2, 0, 1), ('lanthan', 1, 0, 2), ('stahlmechanik', 1, 0, 2),
        ('wolfram', 1, 0, 3)], behalten='alle'),
    'SCHALLDAEMPFER': K('Schalldaempfer', [('titan', 2, 0, 1), ('stahlstab', 1, 0, 1), ('nickel', 1, 0, 2)]),
})

# Munition: t = Schuss x (Kaliber/7,62 mm)^2 / 30 - ein Gewehrmagazin ist t = 1
PATRONE = [  # Huelse, Bleikern mit Mantel aus Tombak/Messing, Treibladung, Zuendsatz mit Antimon und Barium
    ('huelse', 4, 0.7, 1), ('bleiplatte', 2, 0.7, 1), ('messingplatte', 1, 0.7, 1), ('schwarzpulver', 4, 0.7, 1),
    ('salpeter', 2, 0.7, 2), ('antimon', 1, 0, 2), ('barium', 1, 0, 2), ('stahlplatte', 1, 0, 3)]
SCHROT = [
    ('patronenhuelse', 2, 0.7, 1), ('bleiplatte', 2, 0.7, 1), ('schwarzpulver', 2, 0.7, 1), ('plastik', 1, 0.5, 2),
    ('antimon', 1, 0, 2)]
SPRENG = [('tnt', 1, 0.5, 1), ('icbm_sprengstoff', 1, 0.3, 2)]
PANZERBRECHEND = [('wolfram', 1, 0.5, 1)]
RAKETE = [  # Feststoff: Aluminiumpulver, Oxidator, HTPB-Binder; Gefechtskopf
    ('alubarren', 4, 0, 1), ('carbonfaser', 1, 0, 1), ('salpeter', 4, 0, 1), ('schwarzpulver', 8, 0, 1),
    ('tnt', 2, 0, 1), ('aluplatte', 2, 0, 2), ('plastik', 2, 0, 2), ('stahlplatte', 1, 0, 3)]
T.update({
    'PATRONE': K('Patronen', PATRONE),
    'PATRONE_SPRENG': K('Sprengpatronen', PATRONE + SPRENG),
    'PATRONE_AP': K('Panzerbrechende Patronen', PATRONE + PANZERBRECHEND),
    'PATRONE_AP_SPRENG': K('Panzerbrechende Sprengpatronen', PATRONE + PANZERBRECHEND + SPRENG),
    'PATRONE_SCHWER_AP': K('Panzerbrechende Grosskaliber-Patronen', PATRONE + PANZERBRECHEND + [('uran', 1, 0.3, 3)]),
    'SCHROT': K('Schrotpatronen', SCHROT),
    'SCHROT_FLINTENLAUFGESCHOSS': K('Flintenlaufgeschosse', SCHROT + [('bleiplatte', 2, 0, 1)]),
    'SCHROT_SPRENG': K('Explosive Schrotpatronen', SCHROT + SPRENG),
    'LADESTREIFEN': K('Ladestreifen', [('stahlplatte', 1, 0, 1)]),
    'TROMMEL': K('Munitionstrommel', [('stahlplatte', 2, 0, 1), ('stahlmechanik', 1, 0, 2)]),
    'LEUCHTPATRONE': K('Leuchtpatrone', [  # Magnesium mit Strontium (rot) und Kaliumperchlorat
        ('patronenhuelse', 1, 0, 1), ('magnesium', 1, 0, 1), ('strontium', 1, 0, 1), ('kalium', 1, 0, 2),
        ('phosphor', 1, 0, 2), ('plastik', 1, 0, 2)], behalten='alle'),
    'LEUCHTPATRONE_SPRENG': K('Leuchtmoerser', [
        ('patronenhuelse', 1, 0, 1), ('magnesium', 1, 0, 1), ('strontium', 1, 0, 1), ('kalium', 1, 0, 2),
        ('plastik', 1, 0, 2)] + SPRENG, behalten='alle'),
    'RAILGUN_GESCHOSS': K('Railgun-Geschosse', [('wolfram', 2, 0, 1), ('kupferplatte', 1, 0, 1), ('aluplatte', 1, 0, 2)]),
    'RAILGUN_GESCHOSS_SPRENG': K('Explosive Railgun-Geschosse', [('wolfram', 2, 0, 1), ('kupferplatte', 1, 0, 1),
                                                                 ('aluplatte', 1, 0, 2)] + SPRENG),
    'RAILGUN_GESCHOSS_HOLZ': K('Railgun-Geschosse aus Holz', [('holz', 2, 0, 1)], behalten='alle'),
    'ENERGIEZELLE': K('Energiezelle', [
        ('energieeinheit', 1, 0, 1), ('lithium', 1, 0, 2), ('kondensator1', 1, 0, 2), ('gallium', 1, 0, 3)]),
    'ENERGIEZELLE_UEBERLADEN': K('Ueberladene Energiezelle', [
        ('energieeinheit', 1, 0, 1), ('kondensator2', 1, 0, 1), ('lithium', 1, 0, 1), ('gallium', 1, 0, 3)]),
    'LASERZELLE': K('Laserzelle', [
        ('energieeinheit', 1, 0, 1), ('lithium', 2, 0, 1), ('rubin', 1, 0, 2), ('neodym', 1, 0, 2),
        ('yttrium', 1, 0, 3)]),
    'IONENLADUNG': K('Ionenladung', [
        ('caesium', 1, 0, 1), ('quecksilber', 1, 0, 2), ('kondensator', 1, 0, 2), ('hdpe', 1, 0, 3)]),
    'SPRUEHKANISTER_WASSER': K('Spruehkanister (Wasser)', [('hdpe', 2, 0, 1), ('plastik', 1, 0, 1), ('wasser', 1, 0, 1)]),
    'SPRUEHKANISTER_KLEBER': K('Spruehkanister (Kleber)', [('hdpe', 2, 0, 1), ('plastik', 1, 0, 1),
                                                         ('schleimball', 4, 0, 1)]),
    'SPRUEHKANISTER_OEL': K('Spruehkanister (Oel)', [('hdpe', 2, 0, 1), ('plastik', 1, 0, 1), ('teer', 2, 0, 1)]),
    'ANTIGRAV_MUNITION': K('Antigravitationsmunition', [('shulkerschale', 1, 0, 1), ('kondensator1', 1, 0, 2)],
                           behalten='alle'),
    'KANONENKUGEL': K('Kanonenkugel', [  # Gusseisen, Pulver im Leinenbeutel
        ('eisenblock', 2, 0, 1), ('schwarzpulver', 16, 0, 1), ('leinen', 2, 0, 1), ('salpeter', 4, 0, 2)]),
    'ANANASGRANATE': K('Ananas', [
        ('ananas', 1, 0, 1), ('tnt', 2, 0, 1), ('stahlplatte', 1, 0, 1), ('stahlmechanik', 1, 0, 2)]),
    'RAKETE': K('Rakete', RAKETE),
    'RAKETE_LENK': K('Lenkrakete', RAKETE + [
        ('germanium', 1, 0, 1), ('indium', 1, 0, 1), ('kontroll_fortg', 1, 0, 1), ('servo', 1, 0, 2),
        ('kl_energieeinheit', 1, 0, 2)]),
    'RAKETE_ATOM': K('Atomrakete', RAKETE + [
        ('plutonium', 2, 0, 1), ('uran', 4, 0, 1), ('beryllium', 2, 0, 1), ('kontroll_elite', 1, 0, 2),
        ('icbm_sprengstoff', 2, 0, 2)], behalten='alle'),
})

# --- Instrumente -------------------------------------------------------------------------------------------------
T.update({
    'INSTRUMENT': K('Zeigerinstrument', [  # Schrittmotor je Zeiger, LED-Hinterleuchtung
        ('pr_motor', 1, 0.5, 1), ('kupferkabel', 1, 0, 2), ('siliziumchip', 1, 0, 2), ('plastik', 1, 0, 2),
        ('gallium', 1, 0, 3)]),
    'INSTRUMENT_UHR': K('Uhr', [('uhr', 1, 0, 1), ('quarz', 1, 0, 1), ('kupferkabel', 1, 0, 2), ('plastik', 1, 0, 2)]),
    'INSTRUMENT_KOMPASS': K('Kompass', [('kompass', 1, 0, 1), ('neodym', 1, 0, 2), ('plastik', 1, 0, 2)]),
    'INSTRUMENT_DIGITAL': K('Digitalanzeige', [  # LCD mit Indiumzinnoxid
        ('indium', 1, 0, 1), ('leiterplatte', 1, 0, 1), ('siliziumchip', 1, 0, 1), ('glasscheibe', 1, 0, 2),
        ('gallium', 1, 0, 2)]),
    'INSTRUMENT_KLASSISCH': K('Klassisches Instrument', [  # Messinglunette, Leuchtziffern mit Radium
        ('messingplatte', 1, 0, 1), ('glasscheibe', 1, 0, 1), ('chrom', 1, 0, 2), ('kupferkabel', 1, 0, 2),
        ('radium', 1, 0, 3)]),
    'INSTRUMENT_KLASSISCH_TACHO': K('Klassischer Tacho', [  # mit Tachowelle
        ('messingplatte', 1, 0, 1), ('glasscheibe', 1, 0, 1), ('stahlkabel', 1, 0, 1), ('chrom', 1, 0, 2),
        ('zahnradbuchse', 1, 0, 2), ('radium', 1, 0, 3)]),
    'BILDSCHIRM': K('Bildschirm', [
        ('indium', 1, 0, 1), ('gallium', 1, 0, 1), ('leiterplatte', 1, 0, 1), ('mikrochip2', 1, 0, 1),
        ('glasscheibe', 1, 0, 1), ('plastik', 1, 0, 2), ('kupferkabel', 2, 0, 2), ('yttrium', 1, 0, 3),
        ('europium', 1, 0, 3)]),
    'KOMBIINSTRUMENT': K('Kombiinstrument', [
        ('pr_motor', 2, 0, 1), ('leiterplatte', 1, 0, 1), ('siliziumchip', 1, 0, 1), ('glasscheibe', 1, 0, 1),
        ('plastik', 2, 0, 2), ('kupferkabel', 2, 0, 2), ('gallium', 1, 0, 3)]),
    'HUD': K('Head-up-Display', [
        ('glasscheibe', 1, 0, 1), ('gallium', 1, 0, 1), ('indium', 1, 0, 1), ('siliziumchip', 1, 0, 1),
        ('leiterplatte', 1, 0, 2), ('kupferkabel', 1, 0, 2)]),
    'RADARSCHIRM': K('Radarschirm', [
        ('iav_bildschirm', 1, 0, 1), ('frequenzmodul', 1, 0, 1), ('leiterplatte', 1, 0, 1), ('siliziumchip', 1, 0, 2),
        ('kupferkabel', 2, 0, 2), ('gallium', 1, 0, 3)]),
})

# --- Items -------------------------------------------------------------------------------------------------------
SMARTPHONE = [  # Aluminosilikatglas, ITO-Touchscreen, Lithium-Kobaltoxid-Akku, Tantal-Kondensatoren
    ('glasscheibe', 1, 0, 1), ('alubarren', 1, 0, 1), ('indium', 1, 0, 1), ('lithium', 1, 0, 1), ('kobalt', 1, 0, 1),
    ('mikrochip3', 1, 0, 1), ('gallium', 1, 0, 2), ('tantal', 1, 0, 2), ('neodym', 1, 0, 2), ('gold', 1, 0, 2),
    ('ram2', 1, 0, 2), ('frequenzmodul', 1, 0, 2), ('europium', 1, 0, 3), ('yttrium', 1, 0, 3), ('terbium', 1, 0, 3)]
HANDY = [  # Tasten, Nickel-Cadmium-Akku
    ('plastik', 2, 0, 1), ('glasscheibe', 1, 0, 1), ('tastenfeld', 1, 0, 1), ('nickel', 1, 0, 1), ('cadmium', 1, 0, 2),
    ('frequenzmodul', 1, 0, 2), ('neodym', 1, 0, 2), ('tantal', 1, 0, 3)]
SODA = [('aluplatte', 1, 0, 1), ('zucker', 2, 0, 1), ('wasser', 1, 0, 1)]
T.update({
    'OELKANNE': K('Oelkanne', [('zinn', 1, 0, 1), ('stahlplatte', 1, 0, 1), ('oelkristall', 1, 0, 1)]),
    'OELKANNE_INDUSTRIE': K('Industrieoel', [  # Verschleissschutz mit Zink (ZDDP)
        ('zinn', 1, 0, 1), ('stahlplatte', 1, 0, 1), ('oelkristall', 2, 0, 1), ('zink', 1, 0, 2)]),
    'OELKANNE_RENN': K('Rennoel', [  # Molybdaendisulfid
        ('zinn', 1, 0, 1), ('stahlplatte', 1, 0, 1), ('oelkristall', 2, 0, 1), ('molybdaen', 1, 0, 2),
        ('schwefel', 1, 0, 2), ('graphit', 1, 0, 3)]),
    'KLEBEBAND': K('Gewebeband', [('gew_stoff', 1, 0, 1), ('plastik', 1, 0, 1), ('gummi', 1, 0, 1)]),
    'SMARTPHONE': K('Smartphone', SMARTPHONE),
    'HANDY': K('Handy', HANDY),
    'AUTOTELEFON': K('Mobiltelefon (Knochen)', HANDY + [('stahlkabel', 1, 0, 2), ('leiterplatte', 1, 0, 2),
                                                         ('plastik', 3, 0, 1)]),
    'SCHLUESSEL': K('Schluessel', [('messingplatte', 1, 0, 1), ('nickel', 1, 0, 2)]),
    'FUNKSCHLUESSEL': K('Funkschluessel', [
        ('siliziumchip', 1, 0, 1), ('lithium', 1, 0, 1), ('frequenzmodul', 1, 0, 1), ('plastik', 1, 0, 2)]),
    'TARDISSCHLUESSEL': K('Schluessel (TARDIS)', [
        ('messingplatte', 1, 0, 1), ('silber', 1, 0, 1), ('enderperle', 1, 0, 2)]),
    'SCHRAUBENDREHER': K('Schraubendreher', [  # Chrom-Vanadium-Molybdaen
        ('stahlstab', 1, 0, 1), ('vanadium', 1, 0, 1), ('plastik', 1, 0, 1), ('chrom', 1, 0, 2),
        ('molybdaen', 1, 0, 3)]),
    'SCHRAUBENSCHLUESSEL': K('Schraubenschluessel', [
        ('stahlplatte', 2, 0, 1), ('chrom', 1, 0, 1), ('vanadium', 1, 0, 1), ('mangan', 1, 0, 2), ('nickel', 1, 0, 3)]),
    'BLITZDINGS': K('Blitzdings', [
        ('alubarren', 1, 0, 1), ('kondensator2', 1, 0, 1), ('kl_energieeinheit', 1, 0, 1), ('siliziumchip', 1, 0, 1),
        ('glasscheibe', 1, 0, 2), ('glowstone', 1, 0, 3)]),
    'SCHALLSONDE': K('Schallsonde', [
        ('silber', 1, 0, 1), ('messingplatte', 1, 0, 1), ('gallium', 1, 0, 2), ('neodym', 1, 0, 2),
        ('kl_energieeinheit', 1, 0, 2), ('quarz', 1, 0, 2)]),
    'SCHALLSCHLUESSEL': K('Schallschluessel', [('kupferkabel', 1, 0, 1)]),
    'SCHLAEGER': K('Baseballschlaeger', [('alubarren', 2, 0, 1), ('scandium', 1, 0, 2), ('gummi', 1, 0, 2),
                                         ('leder', 1, 0, 3)]),
    'HAMMER': K('Hammer', [('stahlstab', 1, 0, 1), ('holz', 2, 0, 1), ('mangan', 1, 0, 2), ('gummi', 1, 0, 3)]),
    'HANDBUCH': K('Handbuch', [('papier', 2, 0, 2), ('leder', 1, 0, 3)], behalten='alle'),
    'ATTRAPPE_WAFFE': K('Waffenattrappe', [  # orange Muendung wie bei Theaterwaffen
        ('plastik', 2, 0, 1), ('farbe_orange', 1, 0, 1), ('holz', 1, 0, 2), ('stahlstab', 1, 0, 3)]),
    'ATTRAPPE': K('Requisite', [('plastik', 2, 0, 1), ('hdpe', 1, 0, 2), ('farbstoff', 1, 0, 3)]),
    'PIZZA': K('Pizza', [
        ('teig', 1, 0, 1), ('kaese', 1, 0, 1), ('tomate', 1, 0, 1), ('peperoni', 1, 0, 2), ('basilikum', 1, 0, 3),
        ('salz', 1, 0, 3)]),
    'SODA_COLA': K('Cola', SODA + [('vanille', 1, 0, 2), ('zimt', 1, 0, 3), ('zitrone', 1, 0, 3)]),
    'SODA_ZITRONE': K('Zitronenlimonade', SODA + [('zitrone', 1, 0, 2), ('limette', 1, 0, 2)]),
    'SODA_FRUCHT': K('Fruchtlimonade', SODA + [('apfel', 1, 0, 2), ('ingwer', 1, 0, 3)]),
    'SODA_WASSER': K('Mineralwasser', [('aluplatte', 1, 0, 1), ('wasser', 1, 0, 1), ('salz', 1, 0, 3)]),
    'SODA_ROOTBEER': K('Root Beer', SODA + [('vanille', 1, 0, 2), ('zimt', 1, 0, 2), ('honig', 1, 0, 3)]),
    'BUCHE_DE_NOEL': K('Baumstammkuchen', [
        ('kuchen', 1, 0, 1), ('schokolade', 1, 0, 1), ('mehl', 1, 0, 2), ('ei', 1, 0, 2), ('butter', 1, 0, 3)]),
    'SCHERZ': K('Scherzartikel', [('plastik', 1, 0, 2)], behalten='alle'),
    'SCHERZ_NUR': K('Scherzartikel', [], behalten='alle'),
    'VERBANDSKASTEN': K('Verbandskasten', [  # Verbandsstoff, Silberauflage, Iod zum Desinfizieren
        ('gew_stoff', 2, 0, 1), ('plastik', 2, 0, 1), ('silber', 1, 0, 2), ('iod', 1, 0, 2), ('glitzermelone', 1, 0, 2),
        ('goldapfel', 1, 0, 2), ('ghasttraene', 1, 0, 3), ('papier', 1, 0, 3)]),
    'STOPPSCHILD': K('Stoppschild', [
        ('aluplatte', 2, 0, 1), ('stahlstab', 1, 0, 1), ('farbe_rot', 1, 0, 1), ('farbe_weiss', 1, 0, 1),
        ('glasscheibe', 1, 0, 3)]),
})

# --- Deko --------------------------------------------------------------------------------------------------------
FESTPLATTE = [('plattenteller', 1, 0, 2), ('kobalt', 1, 0, 3), ('platin', 1, 0, 3), ('ruthenium', 1, 0, 3)]
T.update({
    'COMPUTER_ALT': K('Computer (alt)', [  # Roehrenmonitor, Festplatte mit Kobalt-Platin und Ruthenium
        ('transistor', 4, 0, 1), ('mikrochip1', 2, 0, 1), ('rechenwerk', 1, 0, 1), ('steuerwerk', 1, 0, 1),
        ('iav_bildschirm', 1, 0, 1), ('plastik', 4, 0, 1), ('stahlplatte', 2, 0, 2), ('kupferkabel', 2, 0, 2),
        ('tastengruppe', 1, 0, 2)] + FESTPLATTE),
    'LAPTOP_ALT': K('Laptop (alt)', [
        ('transistor', 4, 0, 1), ('mikrochip1', 2, 0, 1), ('rechenwerk', 1, 0, 1), ('steuerwerk', 1, 0, 1),
        ('indium', 1, 0, 1), ('plastik', 3, 0, 1), ('nickel', 1, 0, 2), ('cadmium', 1, 0, 2), ('kupferkabel', 2, 0, 2),
        ('tastengruppe', 1, 0, 2)] + FESTPLATTE),
    'COMPUTER': K('Computer', [
        ('cpu3', 1, 0, 1), ('ram3', 2, 0, 1), ('mikrochip3', 2, 0, 1), ('kalkprozessor', 1, 0, 1), ('indium', 1, 0, 2),
        ('gallium', 1, 0, 2), ('glasscheibe', 1, 0, 2), ('alubarren', 2, 0, 2), ('kupferkabel', 2, 0, 2),
        ('tastengruppe', 1, 0, 2), ('pfeiltasten', 1, 0, 3)] + FESTPLATTE),
    'COMPUTER_SPIELE': K('Spielecomputer', [  # mit Grafikprozessor und Heatpipes aus Kupfer
        ('cpu3', 1, 0, 1), ('ram3', 4, 0, 1), ('mikrochip3', 2, 0, 1), ('kalkprozessor', 1, 0, 1),
        ('technikprozessor', 1, 0, 1), ('kupferplatte', 2, 0, 2), ('waermeleiter', 1, 0, 2), ('indium', 1, 0, 2),
        ('gallium', 1, 0, 2), ('glasscheibe', 1, 0, 2), ('alubarren', 2, 0, 2), ('kupferkabel', 2, 0, 2),
        ('tastengruppe', 1, 0, 2)] + FESTPLATTE),
    'LAPTOP': K('Laptop', [
        ('cpu3', 1, 0, 1), ('ram3', 2, 0, 1), ('mikrochip3', 1, 0, 1), ('indium', 1, 0, 1), ('lithium', 1, 0, 1),
        ('kobalt', 1, 0, 2), ('alubarren', 2, 0, 1), ('glasscheibe', 1, 0, 2), ('gallium', 1, 0, 2),
        ('tastengruppe', 1, 0, 2), ('kupferkabel', 1, 0, 2)]),
    'LAPTOP_HACKER': K('Laptop (Verkehrshacker)', [('funkschaltung', 1, 0, 2)]),
    'SCHREIBTISCHLAMPE': K('Bankerlampe', [  # Messing, gruenes Glas, Gluehwendel aus Wolfram
        ('messingplatte', 2, 0, 1), ('glasscheibe', 1, 0, 1), ('farbe_gruen', 1, 0, 1), ('wolfram', 1, 0, 1),
        ('kupferkabel', 1, 0, 2)]),
    'WANDUHR': K('Wanduhr', [('uhr', 1, 0, 1), ('quarz', 1, 0, 1), ('kl_energieeinheit', 1, 0, 2),
                             ('glasscheibe', 1, 0, 2)]),
    'DRUCKER': K('Drucker', [
        ('plastik', 4, 0, 1), ('pr_motor', 2, 0, 1), ('leiterplatte', 1, 0, 1), ('mikrochip1', 1, 0, 1),
        ('tintenpatrone', 2, 0, 1), ('stahlstab', 2, 0, 2), ('gummi', 1, 0, 2), ('kupferkabel', 1, 0, 2)]),
    'RADIO': K('Radio', [
        ('neodym', 1, 0, 1), ('pr_kupferspule', 1, 0, 1), ('frequenzmodul', 1, 0, 1), ('plastik', 2, 0, 1),
        ('quarz', 1, 0, 2), ('kupferkabel', 1, 0, 2), ('stahlkabel', 1, 0, 3)]),
    'SERVER': K('Server', [
        ('cpu3', 2, 0, 1), ('ram3', 4, 0, 1), ('kalkprozessor', 2, 0, 1), ('logikprozessor', 2, 0, 1),
        ('stahlplatte', 4, 0, 1), ('kupferkabel', 8, 0, 2), ('waermeleiter', 2, 0, 2), ('transformator', 1, 0, 2),
        ('kondensator', 2, 0, 2), ('gallium', 1, 0, 3)] + [('plattenteller', 4, 0, 2), ('kobalt', 1, 0, 3),
                                                            ('platin', 1, 0, 3), ('ruthenium', 1, 0, 3)]),
    'FERNSEHER': K('Fernseher', [  # Roehre: Leuchtstoffe mit Europium, Yttrium, Terbium; Bleiglas
        ('iav_bildschirm', 1, 0, 1), ('europium', 1, 0, 2), ('yttrium', 1, 0, 2), ('glasscheibe', 1, 0, 2),
        ('neodym', 1, 0, 2), ('frequenzmodul', 1, 0, 2), ('kupferkabel', 2, 0, 2), ('terbium', 1, 0, 3),
        ('bleiplatte', 1, 0, 3)]),
    'REALITAETSANKER': K('Realitaetsanker', [
        ('stahlblock', 2, 0, 1), ('kupferspulenblock', 1, 0, 1), ('hv_spule', 2, 0, 1), ('dilithium', 1, 0, 2),
        ('kontroll_elite', 1, 0, 2), ('energieeinheit', 1, 0, 2), ('europium', 1, 0, 3)], behalten='alle'),
    'HOLZKISTE': K('Holzkiste', [('holz', 2, 0, 1)]),
    'ANDENKEN': K('Andenken', [('messingplatte', 1, 0, 2)], behalten='alle'),
    'EINMACHGLAS': K('Einmachglas', [('glasscheibe', 2, 0, 1), ('zinn', 1, 0, 2)], behalten='alle'),
    'POLIZEIBOX': K('Polizei-Notrufsaeule', [
        ('holz', 4, 0, 1), ('glasscheibe', 2, 0, 1), ('farbe_blau', 2, 0, 1), ('kupferkabel', 2, 0, 2),
        ('messingplatte', 1, 0, 2), ('farbe_weiss', 1, 0, 3)], behalten='alle'),
    'TARDIS': K('TARDIS', EXOTISCH + [
        ('caesium', 1, 0, 2), ('rubidium', 1, 0, 2), ('holz', 8, 0, 2), ('farbe_blau', 2, 0, 2),
        ('redstonelampe', 1, 0, 3)], behalten='alle'),
    'LADESAEULE': K('Ladesaeule', [  # Leistungselektronik mit Siliziumkarbid und Galliumnitrid
        ('hv_spule', 2, 0.5, 1), ('transformator', 1, 0, 1), ('kupferplatte', 2, 0.5, 1), ('leiterplatte', 1, 0, 1),
        ('kontroll_fortg', 1, 0, 1), ('stahlplatte', 2, 0.5, 1), ('siliziumchip', 2, 0, 2), ('silizium', 1, 0, 2),
        ('gallium', 1, 0, 2), ('waermeleiter', 1, 0, 2), ('kupferkabel', 4, 0.5, 2)]),
    'ZAPFSAEULE': K('Zapfsaeule', [
        ('stahlplatte', 4, 0, 1), ('ic2_motor', 1, 0, 1), ('gummi', 2, 0, 1), ('messingplatte', 1, 0, 1),
        ('leiterplatte', 1, 0, 1), ('zink', 1, 0, 2), ('kupferkabel', 2, 0, 2), ('glasscheibe', 1, 0, 2),
        ('stahlmechanik', 1, 0, 2), ('siliziumchip', 1, 0, 3)]),
    'PAPPAUFSTELLER': K('Pappaufsteller', [('farbstoff', 2, 0, 1), ('schleimball', 1, 0, 3)], behalten='alle'),
    'HALTERUNG': K('Halterung', [('stahlstab', 1, 0, 1)]),
    'MUELLTONNE': K('Muelltonne', [
        ('stahlplatte', 3, 0, 1), ('zink', 1, 0, 1), ('stahlstab', 1, 0, 2), ('eisenmechanik', 1, 0, 3)]),
    'KI_BOX': K('KI-Einheit', [
        ('cpu3', 1, 0, 1), ('kalkprozessor', 1, 0, 1), ('isolinear2', 1, 0, 1), ('kontroll_ultimativ', 1, 0, 1),
        ('iav_kamera', 1, 0, 2), ('frequenzmodul', 1, 0, 2), ('neodym', 1, 0, 3)]),
    'ROBOTER': K('Roboter', [
        ('kontroll_ultimativ', 1, 0, 1), ('cpu3', 1, 0, 1), ('servo', 4, 0, 1), ('energieeinheit', 1, 0, 1),
        ('neodym', 2, 0, 2), ('iav_kamera', 2, 0, 2), ('lithium', 2, 0, 2)]),
    'ROBOTERTEIL': K('Roboterteil', [('servo', 1, 0, 1), ('stahlstab', 1, 0, 1), ('kupferkabel', 1, 0, 2)]),
    'ZAUBERKUGEL': K('Zauberkugel', [('farbe_schwarz', 1, 0, 1), ('farbe_blau', 1, 0, 2), ('wasser', 1, 0, 3)]),
    'SIRENE': K('Elektronische Sirene', [
        ('neodym', 1, 0, 1), ('pr_kupferspule', 1, 0, 1), ('leiterplatte', 1, 0, 1), ('siliziumchip', 1, 0, 1),
        ('stahlplatte', 1, 0, 2), ('kupferkabel', 2, 0, 2), ('alubarren', 1, 0, 2), ('lautsprecher_cc', 1, 0, 3)]),
    'SIRENE_MOTOR': K('Motorsirene', [
        ('ic2_motor', 1, 0, 1), ('stahlplatte', 3, 0, 1), ('stahlblock', 1, 0, 1), ('stahlzahnrad', 1, 0, 2),
        ('kupferkabel', 2, 0, 2), ('steuerschaltung', 1, 0, 2), ('zahnradbuchse', 2, 0, 2), ('alubarren', 2, 0, 3)]),
    'KAROSSERIEBLECH': K('Karosserieteil', [('farbstoff', 1, 0, 1), ('stahlstab', 1, 0, 2)]),
    'TUER': K('Autotuer', [
        ('glasscheibe', 1, 0, 1), ('stahlmechanik', 1, 0, 1), ('gummi', 1, 0, 2), ('plastik', 1, 0, 2),
        ('kupferkabel', 1, 0, 3)]),
    'DAEMONENKERN': K('Daemonenkern', [  # Plutonium-Gallium-Kugel in Beryllium-Halbschalen ... und ein Schraubendreher
        ('plutonium', 1, 0, 1), ('beryllium', 2, 0, 1), ('gallium', 1, 0, 1)], behalten='nichts',
        bauteile=[('mts:ivv.screwdriver', 1)]),
    'SCHROTTSTUECK': K('Ausstellungsstueck', [('stahlstab', 1, 0, 1)]),
    'FAHRZEUGRAHMEN': K('Fahrzeugrahmen', [
        ('iav_rahmen_stahl', 4, 0, 1), ('stahlstab', 4, 0, 1), ('stahlplatte', 2, 0, 1), ('mangan', 1, 0, 2),
        ('zink', 1, 0, 3)]),
    'SCHLAUCH': K('Schlauch', [('gummi', 2, 0, 1), ('messingplatte', 1, 0, 1), ('stahlkabel', 1, 0, 2)]),
    'UNTERSTELLBOCK': K('Unterstellbock', [
        ('stahlstab', 2, 0, 1), ('stahlplatte', 1, 0, 1), ('stahlmechanik', 1, 0, 2), ('iav_hydraulik', 1, 0, 3)]),
    'KONSOLE': K('Schrottkonsole', [
        ('stahlplatte', 3, 0, 1), ('leiterplatte', 1, 0, 1), ('iav_bildschirm', 1, 0, 1), ('kupferkabel', 2, 0, 2),
        ('tastengruppe', 1, 0, 2), ('vakuumroehre', 2, 0, 3)]),
    'FARBDOSE': K('Farbdose', [  # Titandioxid als Weisspigment, Acrylbinder
        ('zinn', 1, 0, 1), ('farbstoff', 2, 0, 1), ('titan', 1, 0, 2), ('plastik', 1, 0, 2)]),
    'BUEROKLAMMER': K('Bueroklammer', [('stahlkabel', 1, 0, 1)]),
    'MASCHINE': K('Maschine', [
        ('stahlplatte', 3, 0, 1), ('generatorblock', 1, 0, 1), ('kupferspulenblock', 1, 0, 2), ('kupferkabel', 2, 0, 2),
        ('stahlzahnrad', 1, 0, 3)]),
    'KLOPAPIER': K('Klopapier', [('plastik', 1, 0, 1)]),
    'STAPEL': K('Stapel', [('plastik', 2, 0, 1)]),
    'NUR_BAUTEILE': K('Aus Bauteilen', []),
    'PLAKATWAND': K('Plakatwand', [
        ('stahlgeruest', 2, 0, 1), ('stahlstab', 4, 0, 1), ('holz', 2, 0, 2), ('farbstoff', 2, 0, 2),
        ('kupferkabel', 2, 0, 3), ('gallium', 1, 0, 3)], behalten='alle'),
    'BILD': K('Gemaelde', [('gemaelde', 1, 0, 1), ('leinen', 1, 0, 1), ('farbstoff', 3, 0, 1), ('holz', 1, 0, 2)]),
    'POSTER': K('Poster', [('farbstoff', 1, 0, 1)], behalten='alle'),
    'FIGUR': K('Figur', [('plastik', 1, 0, 1), ('farbstoff', 1, 0, 2)], behalten='alle'),
    'KNOPF_GROSS': K('Riesenknopf', [
        ('plastik', 2, 0, 1), ('stahlmechanik', 1, 0, 1), ('iav_schraubenfeder', 1, 0, 2), ('farbe_rot', 1, 0, 2)],
        behalten='alle'),
    'HUT': K('Hut', [('wolle', 2, 0, 1)], behalten='alle'),
    'KONTROLLPUNKT': K('Kontrollpunkt', [
        ('stahlblock', 4, 0, 1), ('beton', 4, 0, 1), ('leiterplatte', 1, 0, 1), ('kupferkabel', 2, 0, 2),
        ('gallium', 1, 0, 2), ('farbe_rot', 1, 0, 3), ('farbe_blau', 1, 0, 3)]),
    'GLEIS': K('Gleis', [('schiene', 2, 0, 1), ('holzschwelle', 2, 0, 1), ('kies', 2, 0, 1)]),
    'REGENBOGENSTRASSE': K('Regenbogenstrasse', [
        ('farbe_rot', 1, 0, 1), ('farbe_orange', 1, 0, 1), ('farbe_gelb', 1, 0, 1), ('farbe_gruen', 1, 0, 1),
        ('farbe_blau', 1, 0, 1), ('farbe_lila', 1, 0, 1), ('glowstone', 2, 0, 2)], behalten='alle'),
    'SPIELZEUGBAHN': K('Spielzeugbahn', [('farbe_orange', 2, 0, 1)]),
    'VERKEHRSSCHILD': K('Verkehrsschild', [
        ('aluplatte', 2, 0, 1), ('stahlstab', 1, 0, 1), ('farbstoff', 2, 0, 1), ('glasscheibe', 1, 0, 3)]),
})
