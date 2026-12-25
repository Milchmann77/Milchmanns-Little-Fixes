"""Rezeptvorlagen fuer Fahrzeuge (Etappe 1 der IV-Rezepte von milifi).

Eine Vorlage ist eine Liste von Zeilen (schluessel, menge, exponent, prioritaet):
  menge      Menge fuer ein Fahrzeug der Bezugsgroesse (Faktor t = 1)
  exponent   wie stark die Menge mit t waechst (0 = fest, 1 = linear)
  prioritaet 1 Kern (bleibt), 2 wichtig, 3 Zugabe; passt ein Rezept nicht in das Inventar, fallen zuerst
             Zugaben weg, dann wichtige Zeilen
Die Faktoren t ergeben sich aus der Leermasse und der Bezugsmasse der Kategorie (KATEGORIEN).
"""

# Bezugsmasse in kg, kleinster und groesster Faktor t
KATEGORIEN = {
    'PKW': (1500, 0.6, 1.8),
    'ZWEIRAD': (250, 0.4, 1.6),
    'FAHRRAD': (15, 0.5, 3.0),
    'BUS': (10000, 0.5, 1.6),
    'LKW': (8000, 0.4, 3.0),
    'ANHAENGER': (5000, 0.15, 2.5),
    'SCHIENE': (30000, 0.3, 2.0),
    'BOOT': (1000, 0.15, 10.0),
    'FLUG': (2000, 0.25, 12.0),
    'FLUG_MIL': (8000, 0.4, 3.0),
    'HELI': (3000, 0.15, 4.0),
    'HELI_MIL': (5000, 0.3, 3.0),
    'LUFTSCHIFF': (10000, 0.5, 12.0),
    'PANZER': (37000, 0.2, 1.5),
    'MIL_RAD': (8000, 0.15, 3.0),
    'SCHWER': (15000, 0.4, 2.5),
    'AGRAR': (6000, 0.05, 2.0),
    'RAHMEN': (1000, 0.5, 5.0),
    'KLEIN': (200, 0.1, 5.0),
}

NAMEN = {
    'PKW': 'Personenwagen', 'ZWEIRAD': 'Zweirad/Schneemobil', 'FAHRRAD': 'Fahrrad', 'BUS': 'Bus',
    'LKW': 'Lastwagen/Nutzfahrzeug',
    'ANHAENGER': 'Anhaenger', 'SCHIENE': 'Schienenfahrzeug', 'BOOT': 'Boot', 'FLUG': 'Flugzeug',
    'FLUG_MIL': 'Militaerflugzeug', 'HELI': 'Hubschrauber', 'HELI_MIL': 'Militaerhubschrauber',
    'LUFTSCHIFF': 'Luftschiff', 'PANZER': 'Kettenfahrzeug (Militaer)', 'MIL_RAD': 'Radfahrzeug (Militaer)',
    'SCHWER': 'Bau-/Schwerfahrzeug', 'AGRAR': 'Landmaschine', 'RAHMEN': 'Fahrgestellrahmen (UNU)',
    'KLEIN': 'Kleingeraet',
}

# --- Karosserie, Fahrwerk, Innenraum je Kategorie ---------------------------------------------------------
BASIS = {
    'PKW': [
        ('iav_rahmen_stahl', 12, 0.8, 1), ('iav_paneel_stahl', 20, 0.8, 1), ('iav_tuer_stahl', 4, 0, 1),
        ('iav_scheibenbremse', 4, 0, 1), ('iav_schraubenfeder', 4, 0, 1), ('stahlblock', 12, 1, 1),
        ('aluplatte', 24, 0.8, 1), ('glas', 12, 0.5, 1), ('gummi', 16, 0.7, 1), ('plastik', 32, 0.5, 1),
        ('iav_servo_el', 1, 0, 2), ('legierung', 12, 0.8, 2), ('carbonplatte', 6, 0.5, 2), ('zink', 6, 0.8, 2),
        ('hdpe', 12, 0.5, 2), ('robuster_stoff', 12, 0.5, 2), ('chrom', 4, 0.5, 2), ('cer', 4, 0.5, 2),
        ('neodym', 6, 0.5, 2), ('bauschaum', 8, 0.5, 3), ('wolle', 8, 0.5, 3), ('mangan', 4, 0.5, 3),
    ],
    'ZWEIRAD': [
        ('stahlstab', 16, 0.8, 1), ('alustab', 8, 0.8, 1), ('iav_scheibenbremse', 2, 0, 1),
        ('iav_schraubenfeder', 2, 0, 1), ('stahlplatte', 8, 0.8, 1), ('chrom', 4, 0.5, 1), ('gummi', 8, 0.7, 1),
        ('aluplatte', 8, 0.8, 2), ('iav_hydraulik', 1, 0, 2), ('leder', 4, 0.5, 2), ('glas', 2, 0, 2),
        ('plastik', 8, 0.5, 2), ('magnesium', 2, 0.5, 2), ('titan', 2, 0.5, 2), ('carbonplatte', 2, 0.5, 2),
        ('nickel', 2, 0.5, 2), ('vanadium', 2, 0.5, 3), ('molybdaen', 1, 0, 3), ('zink', 2, 0.5, 3),
        ('kobalt', 1, 0, 3), ('neodym', 2, 0.5, 3),
    ],
    'FAHRRAD': [  # Rahmen aus Aluminium-Scandium oder Chrom-Molybdaen, Carbongabel, Keramiklager, Nabendynamo
        ('alustab', 8, 0.5, 1), ('stahlstab', 4, 0.5, 1), ('stahlkabel', 8, 0.5, 1), ('stahlzahnrad', 4, 0.5, 1),
        ('gummi', 4, 0.5, 1), ('leder', 2, 0.5, 1), ('zahnradbuchse', 2, 0.5, 1), ('aluplatte', 2, 0.5, 1),
        ('carbonplatte', 2, 0.5, 2), ('carbonfaser', 2, 0.5, 2), ('titan', 2, 0.5, 2), ('scandium', 1, 0, 2),
        ('chrom', 1, 0, 2), ('molybdaen', 1, 0, 2), ('messingplatte', 1, 0, 2), ('glas', 1, 0, 2),
        ('plastik', 2, 0.5, 2), ('pr_motor', 1, 0, 2), ('kupferkabel', 2, 0.5, 2), ('neodym', 1, 0, 2),
        ('gallium', 1, 0, 3), ('zirkon', 1, 0, 3), ('siliziumchip', 1, 0, 3), ('lithium', 1, 0, 3),
        ('robuster_stoff', 1, 0, 3), ('vanadium', 1, 0, 3), ('nickel', 1, 0, 3),
    ],
    'BUS': [
        ('iav_rahmen_stahl', 32, 0.8, 1), ('iav_paneel_alu', 48, 0.8, 1), ('iav_tuer_stahl', 6, 0.3, 1),
        ('stahlblock', 24, 1, 1), ('glas', 48, 0.7, 1), ('iav_scheibenbremse', 6, 0.3, 1),
        ('iav_hydraulik', 4, 0.5, 1), ('gummi', 48, 0.7, 1), ('plastik', 48, 0.5, 1),
        ('robuster_stoff', 32, 0.5, 1), ('iav_servo_hyd', 1, 0, 2), ('klimaregler', 2, 0.5, 2),
        ('alublock', 8, 1, 2), ('hdpe', 16, 0.5, 2), ('legierung', 16, 0.8, 2), ('zink', 8, 0.8, 2),
        ('stahlzahnrad', 16, 0.5, 2), ('stahlwelle', 2, 0.5, 2), ('bauschaum', 16, 0.5, 2), ('wolle', 16, 0.5, 3),
        ('servo', 4, 0.5, 3), ('chrom', 4, 0.5, 3), ('cer', 4, 0.5, 3), ('neodym', 4, 0.5, 3),
        ('antimon', 1, 0, 3),
    ],
    'LKW': [
        ('iav_rahmen_stahl', 32, 0.8, 1), ('iav_paneel_stahl', 24, 0.8, 1), ('stahlblock', 32, 1, 1),
        ('iav_blattfeder', 8, 0.5, 1), ('iav_trommelbremse', 6, 0.5, 1), ('iav_tuer_stahl', 2, 0, 1),
        ('glas', 8, 0.5, 1), ('gummi', 32, 0.7, 1), ('stahlzahnrad', 16, 0.5, 1), ('stahlwelle', 4, 0.5, 1),
        ('iav_servo_hyd', 1, 0, 2), ('iav_hydraulik', 4, 0.5, 2), ('stahlplatte', 32, 0.8, 2),
        ('legierung', 8, 0.8, 2), ('zink', 8, 0.8, 2), ('plastik', 16, 0.5, 2), ('robuster_stoff', 8, 0.5, 2),
        ('mangan', 8, 0.5, 2), ('vanadium', 4, 0.5, 3), ('chrom', 4, 0.5, 3), ('bauschaum', 4, 0.5, 3),
        ('nickel', 4, 0.5, 3), ('molybdaen', 1, 0, 3),
    ],
    'ANHAENGER': [
        ('iav_rahmen_stahl', 16, 0.8, 1), ('stahlblock', 8, 1, 1), ('iav_blattfeder', 4, 0.5, 1),
        ('iav_trommelbremse', 4, 0.5, 1), ('stahlplatte', 16, 0.8, 1), ('holz', 16, 0.7, 1), ('gummi', 16, 0.7, 1),
        ('stahlstab', 16, 0.8, 2), ('zink', 8, 0.8, 2), ('robuster_stoff', 16, 0.7, 2),
        ('iav_paneel_stahl', 8, 0.8, 2), ('stahlzahnrad', 4, 0.5, 2), ('mangan', 4, 0.5, 2),
        ('zahnradbuchse', 4, 0.5, 2), ('stahlmechanik', 2, 0.5, 2), ('chrom', 2, 0.5, 3), ('plastik', 8, 0.5, 3),
        ('stahlseil', 2, 0.5, 3), ('hdpe', 4, 0.5, 3), ('vanadium', 2, 0.5, 3), ('glas', 1, 0, 3),
        ('nickel', 2, 0.5, 3), ('iav_hydraulik', 1, 0, 3),
    ],
    'SCHIENE': [
        ('iav_drehgestell', 2, 0, 1), ('stahlblock', 64, 0.7, 1), ('schwerer_block', 8, 0.7, 1),
        ('iav_rahmen_stahl', 32, 0.7, 1), ('iav_paneel_stahl', 32, 0.7, 1), ('stahlplatte', 48, 0.7, 1),
        ('iav_scheibenbremse', 8, 0.3, 1), ('iav_schraubenfeder', 8, 0.3, 1), ('stahlstab', 32, 0.7, 1),
        ('iav_radsatz', 4, 0, 2), ('mangan', 16, 0.5, 2), ('zahnradbuchse', 4, 0.5, 2), ('gummi', 16, 0.5, 2),
        ('holz', 16, 0.5, 2), ('iav_hydraulik', 2, 0.5, 2), ('stahlzahnrad', 16, 0.5, 2),
        ('signalschaltung', 1, 0, 2), ('steuerschaltung', 1, 0, 2), ('vanadium', 8, 0.5, 3), ('chrom', 4, 0.5, 3),
        ('nickel', 4, 0.5, 3), ('niob', 2, 0.5, 3), ('zink', 8, 0.5, 3),
    ],
    'BOOT': [
        ('aluplatte', 32, 0.8, 1), ('alublock', 8, 1, 1), ('stahlstab', 8, 0.7, 1), ('bronzeplatte', 8, 0.5, 1),
        ('zink', 8, 0.7, 1), ('konstantan', 8, 0.5, 1), ('glas', 4, 0.5, 1), ('gummi', 8, 0.5, 1),
        ('robuster_stoff', 8, 0.5, 2), ('holz', 16, 0.7, 2), ('plastik', 16, 0.5, 2), ('hdpe', 8, 0.5, 2),
        ('carbonplatte', 4, 0.5, 2), ('servo', 2, 0.3, 2), ('stahlplatte', 16, 0.8, 2), ('titan', 2, 0.5, 3),
        ('nickel', 4, 0.5, 3), ('chrom', 2, 0.5, 3), ('wolle', 4, 0.5, 3), ('mangan', 4, 0.5, 3),
    ],
    'FLUG': [
        ('a2219', 32, 0.8, 1), ('alublock', 16, 1, 1), ('iav_rahmen_alu', 16, 0.8, 1), ('iav_paneel_alu', 32, 0.8, 1),
        ('titan', 8, 0.8, 1), ('stahlstab', 8, 0.5, 1), ('iav_hydraulik', 2, 0.5, 1), ('iav_avionik', 2, 0.5, 1),
        ('glas', 4, 0.5, 1), ('carbonplatte', 8, 0.7, 2), ('carbonfaser', 8, 0.7, 2), ('magnesium', 4, 0.5, 2),
        ('scandium', 2, 0.5, 2), ('legierung', 8, 0.7, 2), ('vanadium', 4, 0.5, 2), ('gummi', 8, 0.5, 2),
        ('plastik', 16, 0.5, 2), ('thermalpolster', 4, 0.5, 2), ('klimaregler', 1, 0.3, 2),
        ('navi_computer', 1, 0, 2), ('servo', 4, 0.5, 2), ('stahlseil', 4, 0.3, 2), ('beryllium', 1, 0.5, 3),
        ('robuster_stoff', 8, 0.5, 3), ('wolle', 8, 0.5, 3), ('nickel', 4, 0.5, 3), ('chrom', 2, 0.5, 3),
        ('cadmium', 1, 0, 3), ('antimon', 1, 0, 3),
    ],
    'FLUG_MIL': [
        ('a2219', 32, 0.8, 1), ('titan', 32, 0.8, 1), ('alublock', 16, 1, 1), ('iav_rahmen_alu', 16, 0.8, 1),
        ('iav_paneel_alu', 32, 0.8, 1), ('carbonplatte', 16, 0.7, 1), ('stahlstab', 8, 0.5, 1),
        ('iav_hydraulik', 4, 0.5, 1), ('iav_avionik', 4, 0.5, 1), ('panzerglas', 2, 0.3, 1),
        ('carbonfaser', 16, 0.7, 2), ('legierung', 16, 0.7, 2), ('magnesium', 4, 0.5, 2), ('scandium', 2, 0.5, 2),
        ('beryllium', 2, 0.5, 2), ('strontium', 8, 0.5, 2), ('barium', 8, 0.5, 2), ('vanadium', 4, 0.5, 2),
        ('thermalpolster', 4, 0.5, 2), ('navi_computer', 1, 0, 2), ('servo', 8, 0.5, 2), ('gummi', 4, 0.5, 3),
        ('iso_gewebe', 2, 0.5, 3), ('bor', 4, 0.5, 3), ('nickel', 8, 0.5, 3), ('chrom', 4, 0.5, 3),
        ('samarium', 2, 0.5, 3),
    ],
    'HELI': [
        ('a2219', 24, 0.8, 1), ('iav_rahmen_alu', 12, 0.8, 1), ('iav_paneel_alu', 24, 0.8, 1), ('titan', 12, 0.7, 1),
        ('carbonplatte', 16, 0.7, 1), ('stahlzahnrad', 16, 0.5, 1), ('stahlwelle', 4, 0.5, 1),
        ('iav_hydraulik', 4, 0.5, 1), ('iav_avionik', 2, 0.5, 1), ('glas', 6, 0.5, 1),
        ('carbonfaser', 16, 0.7, 2), ('magnesium', 8, 0.5, 2), ('servo', 6, 0.5, 2), ('stahlseil', 2, 0.3, 2),
        ('gummi', 8, 0.5, 2), ('plastik', 16, 0.5, 2), ('navi_computer', 1, 0, 2), ('thermalpolster', 4, 0.5, 2),
        ('klimaregler', 1, 0, 3), ('vanadium', 4, 0.5, 3), ('chrom', 4, 0.5, 3), ('nickel', 8, 0.5, 3),
        ('beryllium', 1, 0.5, 3), ('scandium', 2, 0.5, 3),
    ],
    'HELI_MIL': [
        ('a2219', 24, 0.8, 1), ('titan', 24, 0.8, 1), ('iav_rahmen_alu', 12, 0.8, 1), ('iav_paneel_alu', 24, 0.8, 1),
        ('carbonplatte', 16, 0.7, 1), ('stahlzahnrad', 16, 0.5, 1), ('stahlwelle', 4, 0.5, 1),
        ('iav_hydraulik', 6, 0.5, 1), ('iav_avionik', 4, 0.5, 1), ('panzerglas', 4, 0.5, 1),
        ('iav_verbund1', 8, 0.7, 2), ('bor', 4, 0.5, 2), ('carbonfaser', 16, 0.7, 2), ('magnesium', 8, 0.5, 2),
        ('servo', 8, 0.5, 2), ('navi_computer', 1, 0, 2), ('robuster_stoff', 8, 0.5, 2), ('gummi', 8, 0.5, 3),
        ('iso_gewebe', 2, 0.5, 3), ('vanadium', 4, 0.5, 3), ('nickel', 8, 0.5, 3), ('chrom', 4, 0.5, 3),
        ('samarium', 2, 0.5, 3),
    ],
    'LUFTSCHIFF': [
        ('segel', 64, 0.5, 1), ('gew_stoff', 64, 0.5, 1), ('leinen', 32, 0.5, 1), ('alustab', 64, 0.7, 1),
        ('iav_rahmen_alu', 32, 0.7, 1), ('stahlseil', 8, 0.5, 1), ('hdpe', 32, 0.5, 1), ('gummi', 16, 0.5, 1),
        ('iav_paneel_alu', 16, 0.7, 2), ('glas', 8, 0.5, 2), ('holz', 16, 0.5, 2), ('robuster_stoff', 32, 0.5, 2),
        ('aluplatte', 32, 0.7, 2), ('magnesium', 4, 0.5, 2), ('servo', 4, 0.5, 2), ('a2219', 16, 0.7, 3),
        ('wolle', 8, 0.5, 3), ('messingplatte', 8, 0.5, 3), ('navi_computer', 1, 0, 3),
    ],
    'PANZER': [
        ('stahlblock', 64, 1, 1), ('iav_paneel_stahl', 32, 0.8, 1), ('schwerer_block', 8, 0.8, 1),
        ('iav_hydraulik', 16, 0.5, 1), ('stahlstab', 64, 0.8, 1), ('stahlzahnrad', 16, 0.5, 1),
        ('wolframblock', 8, 0.8, 1), ('robuster_stoff', 32, 0.5, 1), ('iav_verbund1', 32, 0.8, 2),
        ('titan', 16, 0.8, 2), ('bor', 8, 0.5, 2), ('graphit', 8, 0.5, 2), ('nickel', 16, 0.5, 2),
        ('chrom', 8, 0.5, 2), ('vanadium', 8, 0.5, 2), ('molybdaen', 2, 0.5, 2), ('mangan', 16, 0.5, 2),
        ('robuste_platte', 16, 0.8, 2), ('panzerglas', 8, 0.5, 2), ('iso_gewebe', 4, 0.5, 2),
        ('bleiplatte', 8, 0.5, 3), ('radiator', 2, 0.5, 3), ('servo', 8, 0.5, 3), ('neodym', 8, 0.5, 3),
        ('dysprosium', 2, 0.5, 3), ('uran', 4, 0.5, 3),
    ],
    'MIL_RAD': [
        ('stahlblock', 32, 1, 1), ('iav_verbund1', 16, 1, 1), ('iav_paneel_stahl', 24, 0.8, 1),
        ('iav_rahmen_stahl', 24, 0.8, 1), ('panzerglas', 8, 0.5, 1), ('gummi', 32, 0.7, 1),
        ('iav_hydraulik', 4, 0.5, 1), ('iav_blattfeder', 8, 0.5, 1), ('iav_scheibenbremse', 6, 0.3, 1),
        ('robuster_stoff', 16, 0.5, 1), ('robuste_platte', 8, 0.8, 2), ('bor', 4, 0.5, 2), ('titan', 4, 0.5, 2),
        ('mangan', 8, 0.5, 2), ('vanadium', 4, 0.5, 2), ('chrom', 4, 0.5, 2), ('nickel', 8, 0.5, 2),
        ('stahlzahnrad', 16, 0.5, 2), ('stahlwelle', 6, 0.5, 2), ('iso_gewebe', 2, 0.5, 3),
        ('wolframblock', 2, 0.5, 3), ('molybdaen', 1, 0, 3), ('radiator', 2, 0.5, 3), ('bauschaum', 8, 0.5, 3),
    ],
    'SCHWER': [
        ('stahlblock', 48, 1, 1), ('schwerer_block', 6, 0.8, 1), ('iav_rahmen_stahl', 32, 0.8, 1),
        ('iav_paneel_stahl', 24, 0.8, 1), ('iav_hydraulik', 12, 0.7, 1), ('stahlzahnrad', 24, 0.5, 1),
        ('stahlstab', 32, 0.8, 1), ('gummi', 24, 0.5, 1), ('glas', 8, 0.5, 1), ('mangan', 16, 0.5, 2),
        ('stahlseil', 8, 0.5, 2), ('stahlwelle', 6, 0.5, 2), ('bronzezahnrad', 8, 0.5, 2),
        ('iav_servo_hyd', 1, 0, 2), ('chrom', 4, 0.5, 2), ('vanadium', 8, 0.5, 2), ('leichter_block', 4, 0.5, 2),
        ('legierung', 8, 0.5, 2), ('zink', 8, 0.5, 3), ('nickel', 4, 0.5, 3), ('molybdaen', 1, 0, 3),
        ('robuster_stoff', 4, 0.5, 3),
    ],
    'AGRAR': [
        ('stahlblock', 24, 1, 1), ('iav_rahmen_stahl', 16, 0.8, 1), ('stahlzahnrad', 24, 0.5, 1),
        ('iav_hydraulik', 6, 0.5, 1), ('stahlwelle', 4, 0.5, 1), ('gummi', 24, 0.5, 1), ('stahlplatte', 16, 0.8, 1),
        ('bronzezahnrad', 8, 0.5, 2), ('iav_paneel_stahl', 16, 0.8, 2), ('eisenblock', 8, 0.8, 2),
        ('mangan', 8, 0.5, 2), ('zink', 4, 0.5, 2), ('stahlstab', 16, 0.8, 2), ('zahnradbuchse', 4, 0.5, 2),
        ('stahlmechanik', 4, 0.5, 2), ('plastik', 8, 0.5, 3), ('chrom', 2, 0.5, 3), ('vanadium', 4, 0.5, 3),
        ('nickel', 2, 0.5, 3), ('holz', 8, 0.5, 3), ('eisenmechanik', 4, 0.5, 3), ('servo', 2, 0.5, 3),
    ],
    'RAHMEN': [
        ('iav_rahmen_stahl', 16, 0.8, 1), ('stahlblock', 8, 1, 1), ('stahlstab', 16, 0.8, 1),
        ('stahlplatte', 16, 0.8, 1), ('iav_schraubenfeder', 2, 0, 1), ('stahlwelle', 2, 0.5, 2),
        ('stahlzahnrad', 4, 0.5, 2), ('mangan', 4, 0.5, 2), ('vanadium', 2, 0.5, 2), ('chrom', 2, 0.5, 2),
        ('zink', 4, 0.5, 2), ('zahnradbuchse', 2, 0.5, 2), ('stahlmechanik', 2, 0.5, 2), ('nickel', 2, 0.5, 3),
        ('gummi', 4, 0.5, 3), ('legierung', 4, 0.5, 3), ('molybdaen', 1, 0, 3),
    ],
    'KLEIN': [
        ('stahlplatte', 8, 0.7, 1), ('stahlstab', 8, 0.7, 1), ('gummi', 4, 0.5, 1), ('stahlzahnrad', 2, 0.5, 2),
        ('zink', 2, 0.5, 2), ('chrom', 1, 0.5, 3),
    ],
}

# --- Elektrik und Elektronik nach Zeit und Stufe -----------------------------------------------------------
ELEKTRIK = {
    'alt': [  # bis etwa 1970: Roehren, Relais, Messing
        ('kupferkabel', 32, 0.5, 1), ('vakuumroehre', 4, 0.5, 2), ('lv_spule', 4, 0.5, 2),
        ('iav_radio', 1, 0, 2), ('kondensator1', 2, 0.3, 3), ('messingplatte', 4, 0.5, 3),
    ],
    'antik': [  # vor 1930
        ('kupferkabel', 8, 0.5, 1), ('messingplatte', 8, 0.5, 2), ('bronzeplatte', 4, 0.5, 2),
    ],
    1: [
        ('kupferkabel', 48, 0.5, 1), ('leiterplatte', 4, 0.3, 1), ('lv_spule', 6, 0.5, 2),
        ('iav_radio', 1, 0, 2), ('kontroll_basis', 2, 0.3, 2), ('siliziumchip', 4, 0.3, 2),
        ('schaltkreis', 2, 0.3, 2), ('mikrochip1', 2, 0.3, 3), ('kondensator1', 4, 0.3, 3),
        ('tantal', 1, 0, 3), ('gallium', 1, 0, 3),
    ],
    2: [
        ('kupferkabel', 64, 0.5, 1), ('leiterplatte', 6, 0.3, 1), ('lv_spule', 8, 0.5, 2),
        ('iav_radio', 1, 0, 2), ('kontroll_fortg', 2, 0.3, 2), ('schaltkreis_erw', 2, 0.3, 2),
        ('logikprozessor', 2, 0.3, 2), ('siliziumchip', 8, 0.3, 2), ('mikrochip2', 2, 0.3, 3),
        ('transistor', 8, 0.3, 3), ('indium', 2, 0.3, 3), ('gallium', 1, 0, 3), ('tantal', 2, 0.3, 3),
        ('europium', 1, 0, 3),
    ],
    3: [  # zivile Luftfahrt, moderne Schienenfahrzeuge
        ('kupferkabel', 64, 0.5, 1), ('golddraht', 16, 0.5, 1), ('leiterplatte', 8, 0.3, 1),
        ('kontroll_elite', 2, 0.3, 2), ('kalkprozessor', 2, 0.3, 2), ('wafer2', 4, 0.3, 2),
        ('cpu2', 1, 0, 2), ('frequenzmodul', 2, 0.3, 2), ('mv_spule', 4, 0.5, 2), ('ram2', 2, 0, 3),
        ('siliziumchip_e', 4, 0.3, 3), ('indium', 2, 0.3, 3), ('gallium', 2, 0.3, 3), ('tantal', 4, 0.3, 3),
        ('germanium', 1, 0, 3), ('yttrium', 2, 0.3, 3), ('europium', 1, 0, 3),
    ],
    'mil_alt': [
        ('kupferkabel', 48, 0.5, 1), ('iav_milfunk1', 1, 0, 1), ('iav_milcomputer1', 1, 0, 1),
        ('vakuumroehre', 8, 0.5, 2), ('lv_spule', 8, 0.5, 2), ('mv_spule', 4, 0.5, 2), ('leiterplatte', 4, 0.3, 2),
        ('kondensator1', 4, 0.3, 3), ('messingplatte', 8, 0.5, 3), ('iav_kamera', 1, 0, 3),
    ],
    'mil': [
        ('kupferkabel', 64, 0.5, 1), ('iav_milfunk2', 1, 0, 1), ('iav_milcomputer2', 1, 0, 1),
        ('iav_kamera', 2, 0.3, 1), ('kontroll_ultimativ', 2, 0.3, 2), ('kalkprozessor', 4, 0.3, 2),
        ('technikprozessor', 2, 0.3, 2), ('cpu3', 1, 0, 2), ('wafer2', 8, 0.3, 2), ('icbm_schaltung3', 2, 0.3, 2),
        ('mv_spule', 8, 0.5, 2), ('germanium', 4, 0.3, 2), ('tantal', 4, 0.3, 2), ('ram3', 2, 0, 3),
        ('titanwafer', 2, 0.3, 3), ('isolinear1', 2, 0.3, 3), ('caesium', 1, 0, 3), ('gallium', 2, 0.3, 3),
        ('indium', 2, 0.3, 3), ('terbium', 1, 0, 3), ('tellur', 1, 0, 3), ('cadmium', 1, 0, 3),
        ('quecksilber', 1, 0, 3), ('arsen', 1, 0, 3), ('samarium', 2, 0.3, 3),
    ],
}

# --- Antrieb aus Standardteilen (je Motor, Faktor Motoranzahl^0.8) -------------------------------------------
ANTRIEB = {
    'otto': [
        ('iav_kurbelwelle', 1, 0, 1), ('iav_kolben', 6, 0.5, 1), ('iav_zuendkerzen', 2, 0, 1),
        ('iav_lichtmaschine', 1, 0, 2), ('eisenblock', 4, 0.7, 2), ('stahlzahnrad', 8, 0.5, 2),
        ('stahlwelle', 2, 0.3, 2), ('radiator', 1, 0.3, 2), ('platin', 2, 0.5, 2), ('waermeleiter', 2, 0.3, 3),
        ('rhodium', 1, 0, 3), ('cer', 2, 0.5, 3), ('zirkon', 1, 0, 3), ('nickel', 2, 0.5, 3), ('kobalt', 1, 0, 3),
        ('vanadium', 2, 0.5, 3), ('iridium', 1, 0, 3), ('bleiplatte', 4, 0.5, 3), ('antimon', 1, 0, 3),
    ],
    'diesel': [
        ('iav_kurbelwelle_schwer', 1, 0, 1), ('iav_kolben_schwer', 6, 0.3, 1), ('iav_lichtmaschine', 1, 0, 2),
        ('eisenblock', 8, 0.7, 2), ('stahlzahnrad', 16, 0.5, 2), ('stahlwelle', 4, 0.3, 2), ('radiator', 2, 0.3, 2),
        ('turbinenschaufel', 4, 0.3, 2), ('platin', 2, 0.5, 2), ('vanadium', 4, 0.5, 2), ('chrom', 2, 0.5, 3),
        ('molybdaen', 1, 0, 3), ('nickel', 4, 0.5, 3), ('waermeleiter', 2, 0.3, 3), ('cer', 2, 0.5, 3),
        ('bleiplatte', 8, 0.5, 3), ('antimon', 1, 0, 3),
    ],
    'elektro': [
        ('iav_elektromotor', 2, 0.3, 1), ('lithium', 32, 0.7, 1), ('neodym', 12, 0.5, 1), ('ic2_motor', 2, 0.3, 2),
        ('dysprosium', 4, 0.5, 2), ('elektroblech', 16, 0.5, 2), ('kobalt', 8, 0.5, 2), ('nickel', 16, 0.5, 2),
        ('mangan', 8, 0.5, 2), ('graphit', 16, 0.5, 2), ('energieeinheit', 4, 0.5, 2), ('hv_spule', 4, 0.5, 2),
        ('kondensator', 4, 0.3, 2), ('siliziumchip', 8, 0.3, 2), ('terbium', 1, 0, 3),
        ('nickelelektrode', 4, 0.5, 3), ('gallium', 1, 0, 3), ('waermeleiter', 4, 0.3, 3),
    ],
    'obus': [
        ('iav_elektromotor', 4, 0.3, 1), ('ladungsmotor', 2, 0.3, 1), ('hv_spule', 8, 0.5, 1),
        ('graphitelektrode', 2, 0, 1), ('kupferplatte', 16, 0.5, 2), ('hv_verbinder', 4, 0, 2),
        ('transformator', 1, 0, 2), ('stahlseil', 2, 0, 2), ('neodym', 8, 0.5, 2), ('elektroblech', 16, 0.5, 2),
        ('kondensator', 4, 0.3, 3), ('energieeinheit', 2, 0.3, 3),
    ],
    'jet': [
        ('turbinenschaufel', 32, 0.5, 1), ('turbinenscheibe', 6, 0.5, 1), ('titan', 24, 0.5, 1),
        ('nickel', 32, 0.5, 1), ('kobalt', 12, 0.5, 2), ('chrom', 8, 0.5, 2), ('tantal', 2, 0.3, 2),
        ('hafnium', 2, 0.3, 2), ('niob', 4, 0.3, 2), ('rhenium', 2, 0, 2), ('ruthenium', 1, 0, 3),
        ('yttrium', 4, 0.3, 3), ('zirkon', 4, 0.3, 3),
        ('waermeleiter', 4, 0.3, 3), ('servo', 4, 0.3, 3), ('kontroll_elite', 1, 0, 3), ('carbonplatte', 8, 0.5, 3),
    ],
    'heli': [
        ('turbinenschaufel', 16, 0.5, 1), ('turbinenscheibe', 3, 0.5, 1), ('titan', 12, 0.5, 1),
        ('nickel', 16, 0.5, 1), ('stahlzahnrad', 16, 0.5, 2), ('kobalt', 6, 0.5, 2), ('chrom', 4, 0.5, 2),
        ('hafnium', 1, 0, 2), ('niob', 2, 0.3, 3), ('yttrium', 2, 0.3, 3), ('waermeleiter', 2, 0.3, 3),
    ],
    'aircraft': [  # Kolbenmotor fuer Flugzeuge
        ('iav_kurbelwelle', 1, 0, 1), ('iav_kolben', 6, 0.5, 1), ('iav_zuendkerzen', 4, 0, 1),
        ('magnesium', 8, 0.5, 2), ('alubarren', 16, 0.5, 2), ('iav_lichtmaschine', 1, 0, 2),
        ('stahlzahnrad', 4, 0.5, 2), ('nickel', 4, 0.5, 3), ('kobalt', 2, 0.5, 3), ('vanadium', 2, 0.5, 3),
        ('waermeleiter', 2, 0.3, 3),
    ],
    'boot': [
        ('iav_kurbelwelle', 1, 0, 1), ('iav_kolben', 4, 0.5, 1), ('iav_zuendkerzen', 2, 0, 1),
        ('bronzeplatte', 8, 0.5, 2), ('zink', 8, 0.5, 2), ('konstantan', 8, 0.5, 2), ('stahlwelle', 2, 0.3, 2),
        ('iav_lichtmaschine', 1, 0, 2), ('nickel', 2, 0.5, 3), ('waermeleiter', 2, 0.3, 3),
    ],
}

# --- Zuschlaege je Standardteil (Mengen je Stueck, werden addiert) ------------------------------------------
JE_RAD = [('gummi', 4, 2), ('stahlplatte', 2, 2)]
JE_RAD_LEICHT = [('gummi', 4, 2), ('aluplatte', 2, 2), ('magnesium', 1, 3)]
JE_KETTE = [('stahlplatte', 16, 1), ('mangan', 8, 2), ('stahlstab', 8, 2), ('gummi', 8, 3)]
JE_KUFE = [('aluplatte', 8, 2), ('alustab', 4, 2)]
JE_SITZ = [('leder', 1, 2), ('robuster_stoff', 1, 2), ('bauschaum', 0.5, 3), ('stahlstab', 0.5, 3)]
JE_WAFFE = [('stahlblock', 2, 2), ('stahlstab', 8, 2), ('chrom', 2, 2), ('wolfram', 2, 2), ('servo', 2, 3),
            ('iav_milcomputer1', 1, 3)]
JE_PROPELLER = [('carbonplatte', 4, 2), ('aluplatte', 4, 2), ('stahlwelle', 1, 3)]

# --- Sonderausstattung nach Einsatzzweck ----------------------------------------------------------------
SONDER = {
    'polizei': [('iav_milfunk1', 1, 0, 2), ('iav_kamera', 1, 0, 2), ('gallium', 1, 0, 2), ('golddraht', 4, 0, 3),
                ('kondensator1', 2, 0, 3)],
    'feuerwehr': [('iav_hydraulik', 2, 0.5, 2), ('robuster_stoff', 16, 0.5, 2), ('bronzezahnrad', 2, 0.3, 2),
                  ('messingplatte', 8, 0.5, 2), ('iav_milfunk1', 1, 0, 3), ('gallium', 1, 0, 3)],
    'rettung': [('hdpe', 8, 0.5, 2), ('kontroll_fortg', 1, 0, 2), ('silber', 2, 0.5, 2), ('iav_milfunk1', 1, 0, 3),
                ('gallium', 1, 0, 3)],
    'abschlepp': [('stahlseil', 4, 0.5, 2), ('iav_hydraulik', 2, 0.5, 2), ('stahlzahnrad', 8, 0.5, 2),
                  ('gallium', 1, 0, 3)],
    'luxus': [('leder', 16, 0.5, 2), ('holz', 8, 0.5, 2), ('carbonfaser', 8, 0.5, 2), ('klimaregler', 1, 0, 2),
              ('neodym', 4, 0.5, 3), ('indium', 1, 0, 3), ('palladium', 1, 0, 3), ('tellur', 1, 0, 3),
              ('bismut', 1, 0, 3)],
    'sport': [('carbonplatte', 16, 0.5, 2), ('carbonfaser', 16, 0.5, 2), ('titan', 8, 0.5, 2),
              ('magnesium', 8, 0.5, 2), ('leder', 8, 0.5, 3)],
    'kran': [('stahlseil', 16, 0.5, 1), ('stahlgeruest', 16, 0.5, 2), ('iav_hydraulik', 8, 0.5, 2)],
    'tank': [('stahlplatte', 32, 0.7, 2), ('zink', 8, 0.5, 2), ('konstantan', 4, 0.5, 3)],
    'ernte': [('saegeblatt', 8, 0.5, 1), ('holz', 8, 0.5, 3)],
    'pflug': [('mangan', 16, 0.5, 1), ('stahlplatte', 16, 0.7, 2)],
    'kuehl': [('klimaregler', 1, 0, 2), ('waermeleiter', 4, 0.5, 2), ('isolierglas', 4, 0.5, 3)],
    'schild': [('photovoltaik', 2, 0.5, 2), ('energieeinheit', 2, 0.5, 2), ('gallium', 2, 0, 2),
               ('leiterplatte', 4, 0.5, 2), ('siliziumchip', 8, 0.5, 2), ('kontroll_fortg', 1, 0, 3),
               ('europium', 1, 0, 3)],
    'hebebuehne': [('stahlblock', 16, 0.5, 1), ('iav_hydraulik', 4, 0, 1), ('stahlseil', 4, 0, 2),
                   ('ic2_motor', 2, 0, 2), ('steuerschaltung', 1, 0, 2), ('kupferkabel', 16, 0, 2)],
    'pruefstand': [('stahlblock', 8, 0.5, 1), ('generatorblock', 1, 0, 1), ('kupferspulenblock', 2, 0, 1),
                   ('ic2_motor', 2, 0, 2), ('iav_bildschirm', 1, 0, 2), ('leiterplatte', 4, 0, 2),
                   ('kontroll_basis', 2, 0, 2), ('siliziumchip', 4, 0, 2), ('stahlwelle', 2, 0, 2),
                   ('kupferkabel', 32, 0, 2)],
    'palette': [('holz', 16, 0.5, 1)],
    'grill': [('eisenblock', 2, 0.5, 1), ('kupferplatte', 2, 0.5, 2)],
    'elektro_klein': [('energieeinheit', 1, 0, 1), ('kupferkabel', 8, 0, 2)],
    'antik': [('holz', 16, 0.5, 1), ('leinen', 16, 0.5, 1), ('stahlseil', 4, 0.5, 2), ('leder', 4, 0.5, 2)],
    'satellit': [('photovoltaik', 8, 0, 1), ('arsen', 2, 0, 1), ('germanium', 2, 0, 1), ('iso_gewebe', 4, 0, 2),
                 ('gold', 4, 0, 2), ('frequenzmodul', 2, 0, 2), ('titanwafer', 2, 0, 2), ('caesium', 1, 0, 3)],
    'heu': [('heuballen', 16, 0, 1)],
    'stein': [('stein', 64, 0, 1)],
}

# --- Reihenfolge der Kernzeilen ---------------------------------------------------------------------------------
# generate.py begrenzt jedes Rezept auf MAX_ZUTATEN verschiedene Zutaten (eine Seite der Werkbank) und waehlt dabei
# reihum je Bereich die ersten Zeilen einer Prioritaet - das Wichtigste steht daher vorn.
WICHTIG_ZUERST = {
    'PKW': ['iav_rahmen_stahl', 'iav_paneel_stahl', 'stahlblock', 'glas', 'gummi', 'iav_scheibenbremse', 'aluplatte',
            'iav_tuer_stahl', 'iav_schraubenfeder', 'plastik'],
    'ZWEIRAD': ['stahlstab', 'iav_scheibenbremse', 'gummi', 'iav_schraubenfeder', 'alustab', 'stahlplatte', 'chrom'],
    'BUS': ['iav_rahmen_stahl', 'iav_paneel_alu', 'glas', 'stahlblock', 'iav_tuer_stahl', 'gummi',
            'iav_scheibenbremse', 'robuster_stoff', 'iav_hydraulik', 'plastik'],
    'LKW': ['iav_rahmen_stahl', 'stahlblock', 'iav_paneel_stahl', 'glas', 'iav_blattfeder', 'iav_trommelbremse',
            'gummi', 'stahlwelle', 'stahlzahnrad', 'iav_tuer_stahl'],
    'SCHIENE': ['iav_drehgestell', 'stahlblock', 'iav_rahmen_stahl', 'iav_paneel_stahl', 'schwerer_block',
                'iav_scheibenbremse', 'iav_schraubenfeder', 'stahlplatte', 'stahlstab'],
    'BOOT': ['aluplatte', 'alublock', 'bronzeplatte', 'zink', 'glas', 'stahlstab', 'konstantan', 'gummi'],
    'FLUG': ['a2219', 'iav_rahmen_alu', 'iav_paneel_alu', 'titan', 'iav_avionik', 'glas', 'iav_hydraulik', 'alublock',
             'stahlstab'],
    'FLUG_MIL': ['a2219', 'titan', 'iav_rahmen_alu', 'iav_paneel_alu', 'iav_avionik', 'carbonplatte', 'panzerglas',
                 'iav_hydraulik', 'alublock', 'stahlstab'],
    'HELI': ['a2219', 'iav_rahmen_alu', 'titan', 'stahlzahnrad', 'iav_paneel_alu', 'glas', 'iav_avionik',
             'carbonplatte', 'stahlwelle', 'iav_hydraulik'],
    'HELI_MIL': ['a2219', 'titan', 'iav_rahmen_alu', 'stahlzahnrad', 'iav_paneel_alu', 'panzerglas', 'iav_avionik',
                 'carbonplatte', 'stahlwelle', 'iav_hydraulik'],
    'PANZER': ['stahlblock', 'wolframblock', 'schwerer_block', 'iav_paneel_stahl', 'stahlzahnrad', 'iav_hydraulik',
               'stahlstab', 'robuster_stoff'],
    'MIL_RAD': ['stahlblock', 'iav_rahmen_stahl', 'iav_verbund1', 'panzerglas', 'iav_paneel_stahl', 'gummi',
                'iav_blattfeder', 'iav_scheibenbremse', 'iav_hydraulik', 'robuster_stoff'],
    'SCHWER': ['stahlblock', 'iav_rahmen_stahl', 'iav_hydraulik', 'schwerer_block', 'glas', 'iav_paneel_stahl',
               'stahlzahnrad', 'gummi', 'stahlstab'],
}
for _kat, _keys in WICHTIG_ZUERST.items():
    BASIS[_kat].sort(key=lambda z, _k=_keys: _k.index(z[0]) if z[0] in _k else len(_k))
