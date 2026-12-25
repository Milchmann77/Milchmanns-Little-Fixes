"""Etappen 2 und 3 der IV-Rezepte von milifi: Teile, Munition, Instrumente, Items, Deko, Strassen und Pfosten.

Etappe 2: das Pack IV-Vanity (ivv), REGELN hier und Vorlagen aus vorlagen_teile.py. Etappe 3: alle uebrigen Packs,
Regeln in teile3.py, Vorlagen aus vorlagen3.py. Jede Definition bekommt eine Art (Ordner und Systemname), daraus die
Vorlage und einen Faktor t (Zylinder, Kondensatoren, Masse, Durchmesser, Kaliber und Schuss, Stufe ...).
Bauteile des Originalrezepts (Motorblock, Kolben, Platine ...) bleiben im Rezept; sie bekommen selbst ein Rezept
von milifi. Was im Pack unerreichbar ist (Barriere, Grundgestein, Lore, Scherze mit 2^31 Fleisch), bleibt ohne
Rezept und ist damit gesperrt; ebenso der 3D-Drucker, den IV-Vanity als Werkbank per Vanilla-Rezept herstellt.
"""
import re, math, collections

from catalog import M, Zutat
from vorlagen_teile import T, PLATZHALTER, ALIAS, STAPEL
import teile3

PACKS = ('ivv',) + teile3.PACKS3
MAX_SCHUSS = 64  # Gurte aus einzelnen Patronen: hoechstens so viele (die Packs verlangen bis zu 500)
UNERREICHBAR = re.compile(r'^minecraft:(barrier|bedrock)$')


def _n(sys):
    return lambda d, z: float(re.search(r'(\d+)$', sys).group(1))


def stueck(z, reg):
    """Menge einer Zutat im Originalrezept (IV-Bauteile ohne meta: "mts:ivv.enginepiston")"""
    return sum(q for r, q in z if r == reg or r.rsplit(':', 1)[0] == reg)


def kolben(d, z):
    return max(0.5, min(4.0, stueck(z, 'mts:ivv.enginepiston') / 4.0))


def kondensatoren(d, z):
    return max(0.3, min(3.0, stueck(z, 'mts:ivv.capacitor') / 6.0))


def masse(bezug, lo=0.4, hi=3.0):
    def f(d, z):
        g = d.get('generic') if isinstance(d.get('generic'), dict) else {}
        return max(lo, min(hi, float(g.get('mass') or bezug) / bezug))
    return f


def eisen(d, z):
    """Handwaffen: Groesse nach dem Eisen im Originalrezept (Pistole 7, Sturmgewehr 14, Minigun 27)"""
    return max(0.5, min(3.0, stueck(z, 'oredict:ingotiron') / 10.0))


def schuss(d, z):
    b = d.get('bullet') if isinstance(d.get('bullet'), dict) else {}
    q, dia = float(b.get('quantity') or 1), float(b.get('diameter') or 7.62)
    return max(0.1, min(16.0, q * (dia / 7.62) ** 2 / 30.0))


def zeiger(d, z):
    return max(1.0, float(stueck(z, 'mts:ivv.gaugeneedle')))


def falcon(d, z):
    stufe = float(re.search(r'stage(\d)', str(d.get('_sys'))).group(1))
    return kolben(d, z) * (1 + 0.25 * (stufe - 1))


GROESSE = {'baby': 0.5, 'compact': 0.75, 'small': 0.8, 'standard': 1.0, 'xl': 1.5}


def groesse(d, z):
    for k, v in GROESSE.items():
        if k in str(d.get('_sys')):
            return v
    return 1.0


# (Muster auf "typ/pfad/system", Art, Faktor t: Zahl oder Funktion(d, zutaten)) - die erste passende Regel gilt.
# Art None: bleibt ohne Rezept (Grund im dritten Feld).
REGELN = [
    (r'/3_lore/1_unobtainables/', None, 'Lore, im Pack unerreichbar'),
    (r'^decors/0_electronics/1_appliances/3dprinter/', None, 'Werkbank - IV-Vanity stellt sie per Vanilla-Rezept her'),
    (r'/(npcyomama|tda)$', None, 'Scherz mit unerreichbarer Menge'),
    # Items
    (r'^items/0_craftingitems/.*/circuit$', 'Z_PLATINE', 1),
    (r'^items/0_craftingitems/.*/core$', 'Z_TEMPORALKERN', 1),
    (r'^items/0_craftingitems/.*/gaugebase$', 'Z_ZIFFERBLATT', 1),
    (r'^items/0_craftingitems/.*/gaugeneedle$', 'Z_ZEIGER', 1),
    (r'^items/0_craftingitems/.*/invisipaint$', 'Z_TARNLACK', 1),
    (r'^items/0_craftingitems/.*/plastic$', 'Z_ROHKUNSTSTOFF', 1),
    (r'^items/0_craftingitems/.*/rubber$', 'Z_GUMMIMISCHUNG', 1),
    (r'^items/0_craftingitems/.*/software$', 'Z_SOFTWARE', 1),
    (r'^items/0_craftingitems/.*/tcalloy$', 'Z_SUPERSTAHL', 1),
    (r'^items/1_repairitems/.*/oilcan$', 'OELKANNE', 1),
    (r'^items/1_repairitems/.*/oilcan_industrial$', 'OELKANNE_INDUSTRIE', 1),
    (r'^items/1_repairitems/.*/oilcan_race$', 'OELKANNE_RENN', 1),
    (r'^items/1_repairitems/.*/tape$', 'KLEBEBAND', 1),
    (r'^items/2_items/0_phones/.*/businessphone$', 'AUTOTELEFON', 1),
    (r'^items/2_items/0_phones/.*/cellphone', 'HANDY', 1),
    (r'^items/2_items/0_phones/.*/phone_', 'SMARTPHONE', 1),
    (r'^items/2_items/1_keys/.*/keyfob$', 'FUNKSCHLUESSEL', 1),
    (r'^items/2_items/1_keys/.*/tardiskey$', 'TARDISSCHLUESSEL', 1),
    (r'^items/2_items/1_keys/', 'SCHLUESSEL', 1),
    (r'/2_tools/.*/screwdriver$', 'SCHRAUBENDREHER', 1),
    (r'/2_tools/.*/wrench$', 'SCHRAUBENSCHLUESSEL', 1),
    (r'/2_tools/.*/neuralyzer$', 'BLITZDINGS', 1),
    (r'/2_tools/.*/sonicdevice$', 'SCHALLSONDE', 1),
    (r'/2_tools/.*/sonicwrench$', 'SCHALLSCHLUESSEL', 1),
    (r'/2_tools/.*/bonk$', 'SCHLAEGER', 1),
    (r'/2_tools/.*/hammer$', 'HAMMER', 1),
    (r'/2_books/.*/book_ownersmanual$', 'HANDBUCH', 1),
    (r'/4_dummies/.*/dummygun\d$', 'ATTRAPPE_WAFFE', 1),
    (r'/4_dummies/.*/dummyitem\d$', 'ATTRAPPE', 1),
    (r'^items/3_food/.*/pizza$', 'PIZZA', 1),
    (r'^items/3_food/.*/soda_pespi$', 'SODA_COLA', 1),
    (r'^items/3_food/.*/soda_smite$', 'SODA_ZITRONE', 1),
    (r'^items/3_food/.*/soda_generic$', 'SODA_FRUCHT', 1),
    (r'^items/3_food/.*/soda_water$', 'SODA_WASSER', 1),
    (r'^items/3_food/.*/yulelog$', 'BUCHE_DE_NOEL', 1),
    (r'^items/4_drugs/.*/rootbeer$', 'SODA_ROOTBEER', 1),
    (r'^items/4_drugs/.*/tater$', 'SCHERZ_NUR', 1),
    (r'^items/4_drugs/', 'SCHERZ', 1),
    (r'^items/5_miscconsumeables/.*/medkit$', 'VERBANDSKASTEN', 1),
    (r'^items/5_miscconsumeables/.*/pizzamilk$', 'SCHERZ_NUR', 1),
    (r'^items/5_miscconsumeables/', 'SCHERZ', 1),
    (r'^items/6_memes/stopsign/', 'STOPPSCHILD', 1),
    # Bauteile fuer Motoren und Fahrzeuge
    (r'/0_crafting/.*/gear$', 'Z_ZAHNRAD', 1),
    (r'/0_crafting/.*/gearboxmanual$', 'Z_GETRIEBE_MANUELL', 1),
    (r'/0_crafting/.*/gearboxauto$', 'Z_GETRIEBE_AUTO', 1),
    (r'/0_crafting/.*/gearboxcvt$', 'Z_GETRIEBE_CVT', 1),
    (r'/0_crafting/.*/capacitor$', 'Z_KONDENSATOR', 1),
    (r'/0_crafting/.*/motorbattery$', 'Z_AKKU', 1),
    (r'/0_crafting/.*/motorcase$', 'Z_MOTORGEHAEUSE', 1),
    (r'/0_crafting/.*/motorshaft$', 'Z_MOTORWELLE', 1),
    (r'/0_crafting/.*/engineblock$', 'Z_MOTORBLOCK', 1),
    (r'/0_crafting/.*/engineblockheavyduty$', 'Z_MOTORBLOCK_SCHWER', 1),
    (r'/0_crafting/.*/engineblockperformance$', 'Z_MOTORBLOCK_SPORT', 1),
    (r'/0_crafting/.*/enginejetblade$', 'Z_TURBINENSCHAUFELN', 1),
    (r'/0_crafting/.*/enginepiston$', 'Z_KOLBEN', 1),
    (r'/0_crafting/.*/enginerotor$', 'Z_LAEUFER', 1),
    (r'/0_crafting/.*/fuelcarb$', 'Z_VERGASER', 1),
    (r'/0_crafting/.*/fuelfi$', 'Z_EINSPRITZUNG', 1),
    (r'/0_crafting/.*/fuelfihyper$', 'Z_DIREKTEINSPRITZUNG', 1),
    (r'/0_crafting/.*/ecu$', 'Z_STEUERGERAET', 1),
    (r'/0_crafting/.*/transmodpro\w+$', 'Z_UEBERSETZUNG', 2),
    (r'/0_crafting/.*/transmod\w+$', 'Z_UEBERSETZUNG', 1),
    (r'/0_crafting/.*/enginemodlvl\d$', 'Z_FRM', 'stufe'),
    (r'/0_crafting/.*/topendmodlvl\d$', 'Z_VENTILTRIEB', 'stufe'),
    (r'/0_crafting/.*/turbo$', 'Z_TURBO', 1),
    (r'/0_crafting/.*/turbo_eco$', 'Z_TURBO_ECO', 1),
    (r'/0_crafting/.*/axle$', 'Z_ACHSE', 1),
    # Raeder
    (r'/0_tires/.*worn$', 'REIFEN_ALT', 1),
    (r'/0_tires/.*/blocktire$', 'REIFEN_KLOTZ', 1),
    (r'/0_tires/.*/tinypwtire$', 'REIFEN_SPIELZEUG', 1),
    (r'/0_tires/.*race$', 'REIFEN_RENN', masse(80)),
    (r'/0_tires/.*(rally|offroad)$', 'REIFEN_GELAENDE', masse(80)),
    (r'/0_tires/.*super$', 'REIFEN_SPIRAL', masse(80)),
    (r'/0_tires/', 'REIFEN', masse(80)),
    (r'/1_rims/.*/rim_wire$', 'FELGE_SPEICHEN', 1),
    (r'/1_rims/.*/rim_futuristic$', 'FELGE_CARBON', 1),
    (r'/1_rims/', 'FELGE', 1),
    (r'/2_wheelkits/0_lift/', 'HOEHERLEGUNG', groesse),
    (r'/2_wheelkits/1_hoverwheel/', 'SCHWEBERAD', groesse),
    (r'/2_wheelkits/2_hydraulics/0_compact/', 'HYDRAULIKSATZ', 0.7),
    (r'/2_wheelkits/2_hydraulics/', 'HYDRAULIKSATZ', 1),
    (r'/2_wheelkits/6_cs/', 'FELGENSATZ', groesse),
    # Motoren
    (r'/1_engines/0_magnitrox/0_soundboxes/', 'SOUNDBOX', 1),
    (r'/1_engines/0_magnitrox/', 'MOTOR_ELEKTRO', kondensatoren),
    (r'/1_engines/(1_insolvo|2_median)/', 'MOTOR_OTTO', kolben),
    (r'/1_engines/3_performante/', 'MOTOR_SPORT', kolben),
    (r'/1_engines/4_reuleauxid/', 'MOTOR_WANKEL', 1),
    (r'/1_engines/5_torqueline/', 'MOTOR_DIESEL', kolben),
    (r'/1_engines/6_racing/', 'MOTOR_WASSERSTOFF', falcon),
    (r'/0_boats/.*/v1e$', 'MOTOR_AUSSENBORDER_E', 0.5),
    (r'/0_boats/.*/v1g$', 'MOTOR_AUSSENBORDER', 0.5),
    (r'/0_boats/.*/v1prop$', 'BOOTSSCHRAUBE', 1),
    (r'/1_smallfry/', 'MOTOR_KLEIN', kolben),
    (r'/0_experimental_lore/.*/bluebox$', 'MOTOR_EXOTISCH', 1.5),
    (r'/0_experimental_lore/.*/microjet$', 'MOTOR_JET', 1),
    (r'/0_experimental_lore/.*/thruster$', 'MOTOR_SCHUBDUESE', 1),
    (r'/0_experimental_lore/.*/timerotor$', 'MOTOR_ZEITROTOR', 1.5),
    (r'/0_experimental_lore/.*/ultramotormkii$', 'MOTOR_ELEKTRO_SUPRA', kondensatoren),
    (r'/0_experimental_lore/.*/v8turbojet$', 'MOTOR_STRASSENJET', 1),
    (r'/0_experimental_lore/.*/vr6(manual)?$', 'MOTOR_OTTO', 1.5),
    (r'/1_memes/.*/v1heavy(manual)?$', 'MOTOR_URMOTOR', 0.5),
    (r'/1_memes/.*/v3vanilla$', 'MOTOR_OTTO', 0.75),
    (r'/5_misc/.*/bikephysmotor$', 'FAHRRADKETTE', 1),
    (r'/5_misc/.*/steamengine$', 'MOTOR_DAMPF', 1),
    (r'/8_meme/.*/rocket$', 'MOTOR_RAKETE', 1),
    (r'/8_meme/.*/v0$', 'MOTOR_OTTO', 0.5),
    (r'/8_meme/.*/v128$', 'MOTOR_DIESEL', 4),
    (r'/8_meme/.*/v6arcade$', 'MOTOR_SPORT', 1.5),
    (r'/8_meme/.*/v8invisible$', 'MOTOR_OTTO', 2),
    # Sitze, Hupen, Zubehoer
    (r'/2_seats/.*/carseat$', 'SITZ', 1),
    (r'/2_seats/.*/truckseat$', 'SITZ_LKW', 1),
    (r'/0_horns/.*/horn_(truck|airhorn)$', 'HUPE_LUFT', 1),
    (r'/0_horns/.*/horn_awooga$', 'HUPE_MOTOR', 1),
    (r'/0_horns/2_mod/', 'HUPE_MELODIE', 1),
    (r'/0_horns/', 'HUPE', 1),
    (r'/0_hitch/.*/hitchadapterheavy$', 'KUPPLUNG', 1.5),
    (r'/0_hitch/.*/hitchadapterxl$', 'KUPPLUNG', 2),
    (r'/0_hitch/.*/hitchadapter$', 'KUPPLUNG', 0.6),
    (r'/0_hitch/.*/hitchconnector$', 'KUPPLUNG', 0.8),
    (r'/0_hitch/', 'KUPPLUNG', 1),
    (r'/1_winch/.*/winchmount$', 'WINDENHALTER', 1),
    (r'/1_winch/', 'WINDE', 1),
    (r'/1_radios/.*/radardetector$', 'RADARWARNER', 1),
    (r'/1_radios/.*/radiocopscanner$', 'FUNKSCANNER', 1),
    (r'/1_radios/', 'FUNKGERAET', 1),
    (r'/2_crates/.*/box$', 'KARTON', 1),
    (r'/2_crates/.*/crate$', 'KISTE', 1),
    (r'/2_crates/.*/present$', 'GESCHENK', 1),
    (r'/2_crates/.*/container$', 'CONTAINER', 1),
    (r'/2_crates/.*/backpack$', 'RUCKSACK', 1),
    (r'/2_crates/.*/chest$', 'TRUHE', 1),
    (r'/3_roofstuff/.*/lidar$', 'LIDAR', 1),
    (r'/3_roofstuff/.*/lightbar_or$', 'LICHTLEISTE', 1),
    (r'/3_roofstuff/.*/lightbar_rb$', 'BLAULICHT', 1),
    (r'/3_roofstuff/.*/mrbeanseat$', 'DACHSESSEL', 1),
    (r'/4_platestuff/.*/drill$', 'BOHRER', 1),
    (r'/4_platestuff/.*/ram$', 'RAMME', 1),
    (r'/4_platestuff/.*/plate_', 'KENNZEICHEN', 1),
    (r'/5_tools/.*/boombox$', 'BOOMBOX', 1),
    (r'/5_tools/.*/flashlight$', 'TASCHENLAMPE', 1),
    (r'/5_tools/.*/jerrycan$', 'KANISTER', 1),
    (r'/5_invisiblecrap/.*/handbrake$', 'HANDBREMSE', 1),
    (r'/5_invisiblecrap/.*/(rockseat|standingsalute)$', 'UNSICHTBAR_SITZ', 1),
    (r'/5_invisiblecrap/.*/glovebox$', 'HANDSCHUHFACH', 1),
    (r'/5_invisiblecrap/.*/theinvisitire$', 'UNSICHTBAR_RAD', 1),
    # Karosserie und Zierteile
    (r'/0_bodyparts/.*/ivvbumper\d$', 'STOSSSTANGE', 1),
    (r'/0_bodyparts/.*/ivvspoiler\d$', 'SPOILER', lambda d, z: {'1': 1, '2': 1.5, '3': 2, '4': 2.5}[d['_sys'][-1]]),
    (r'/1_plates/', 'KENNZEICHEN', 1),
    (r'/2_npcs/.*/teddy$', 'TEDDY', 1),
    (r'/2_npcs/', 'PUPPE', 1),
    (r'/3_generic/.*/flag$', 'FAHNE', 1),
    (r'/3_generic/.*/skidplate$', 'UNTERFAHRSCHUTZ', 1),
    (r'/3_generic/.*/sticker$', 'AUFKLEBER', 1),
    (r'/3_generic/.*/trucknuts$', 'RADMUTTERN', 1),
    (r'/3_generic/.*/bow$', 'SCHLEIFE', 1),
    (r'/3_generic/.*/roof_sign$', 'TAXISCHILD', 1),
    (r'/3_generic/.*/speaker$', 'LAUTSPRECHER', 1),
    (r'/atlas/.*/rocklantern$', 'LATERNE', 1),
    (r'/atlas/.*/rocklight$', 'LEUCHTE_HALOGEN', 1),
    (r'/atlas/.*/rocklightbright$', 'LEUCHTE_XENON', 1),
    (r'/atlas/.*/rocklighttri$', 'LEUCHTE_LED', 1),
    (r'/atlas/.*/rocklight(brake|turnleft|turnright)$', 'LEUCHTE_SIGNAL', 1),
    (r'/atlas/.*/rockmetalguard$', 'LEUCHTENSCHUTZ', 1),
    (r'/atlas/.*/rockcanopy$', 'VERDECK', 1),
    (r'/atlas/.*/rockwheel$', 'REIFEN_STEIN', 1),
    (r'/atlas/.*/containerbed$', 'AUFBAU_CONTAINER', 1),
    (r'/atlas/.*/flatbed$', 'AUFBAU_PRITSCHE', 1),
    (r'/atlas/.*/fwbed$', 'AUFBAU_SATTEL', 1),
    (r'/atlas/.*/stakebed$', 'AUFBAU_RUNGEN', 1),
    (r'/atlas/.*/towbed$', 'AUFBAU_ABSCHLEPP', 1),
    (r'/craftspeed/.*/csmiatamemewing$', 'SPOILER', 1),
    (r'/trin/.*/devomcage$', 'UEBERROLLKAEFIG', 1),
    (r'/trin/.*/devomvinyl$', 'FOLIE', 1),
    (r'/4_benches/.*/benchengine$', 'WERKBANK_MOTOR', 1),
    (r'/4_benches/.*/benchgun$', 'WERKBANK_WAFFE', 1),
    # Waffen
    (r'/0_vehicleweapons/.*/uniguncmflare$', 'TAEUSCHKOERPER', 1),
    (r'/0_vehicleweapons/.*/unigunlaser$', 'LASER', 1),
    (r'/0_vehicleweapons/.*/unigunmg$', 'BORD_MG', 1),
    (r'/0_vehicleweapons/.*/unigunml$', 'BORD_RAKETEN', 1),
    (r'/0_vehicleweapons/.*/unigunrl$', 'BORD_LENKRAKETEN', 1),
    (r'/0_vehicleweapons/.*/wmg$', 'WAFFENHALTERUNG', 1),
    (r'/0_vehicleweapons/.*/gunmount$', 'DACHLAFETTE', 1),
    (r'/0_vehicleweapons/.*/lmg$', 'FLAK', 1),
    (r'/0_vehicleweapons/.*/ionray$', 'IONENSTRAHL', 1),
    (r'/1_handheld/.*/flaregun$', 'SIGNALPISTOLE', 1),
    (r'/1_handheld/.*/staser$', 'STASER', 1),
    (r'/1_handheld/.*/revolver$', 'REVOLVER', eisen),
    (r'/1_handheld/.*/assaultriflecustom$', 'VERGOLDET', 1),
    (r'/1_handheld/.*/minigun$', 'MINIGUN', 1),
    (r'/1_handheld/.*/railgun$', 'RAILGUN', 1),
    (r'/1_handheld/.*/homingrpg$', 'RAKETENWERFER_LENK', 1),
    (r'/1_handheld/.*/rpg$', 'RAKETENWERFER', 1),
    (r'/1_handheld/.*/watergun$', 'WASSERWERFER', 1),
    (r'/1_handheld/.*/antigravgun$', 'ANTIGRAV', 1),
    (r'/1_handheld/.*/gigapistol$', 'PISTOLE', 3),
    (r'/1_handheld/.*/loosecannon$', 'KANONE', 1),
    (r'/1_handheld/.*/pinacollider$', 'GRANATWERFER', 1),
    (r'/1_handheld/0_handguns/', 'PISTOLE', eisen),
    (r'/1_handheld/1_rifles/', 'GEWEHR', eisen),
    (r'/1_handheld/2_shotguns/', 'FLINTE', eisen),
    (r'/1_handheld/3_snipers/', 'SCHARFSCHUETZE', eisen),
    (r'/2_accessories/.*/grip$', 'GRIFF', 1),
    (r'/2_accessories/.*/scope$', 'ZIELFERNROHR', 1),
    (r'/2_accessories/.*/silencer$', 'SCHALLDAEMPFER', 1),
    # Munition
    (r'^bullets/.*/(revolverammoclip|shotgunammoclip)$', 'LADESTREIFEN', 1),
    (r'^bullets/.*/minigunammo(explosive)?$', 'TROMMEL', 1),
    (r'^bullets/.*/flaregunammo$', 'LEUCHTPATRONE', 1),
    (r'^bullets/.*/flaregunmortarammo$', 'LEUCHTPATRONE_SPRENG', 1),
    (r'^bullets/.*/railgunammo$', 'RAILGUN_GESCHOSS', 1),
    (r'^bullets/.*/railgunammohe$', 'RAILGUN_GESCHOSS_SPRENG', 1),
    (r'^bullets/.*/railgunammowood$', 'RAILGUN_GESCHOSS_HOLZ', 1),
    (r'^bullets/.*/staserammo$', 'ENERGIEZELLE', 1),
    (r'^bullets/.*/staserammood$', 'ENERGIEZELLE_UEBERLADEN', 1),
    (r'^bullets/.*/laserammo$', 'LASERZELLE', 1),
    (r'^bullets/.*/ioncharge$', 'IONENLADUNG', 1),
    (r'^bullets/.*/watergunammo$', 'SPRUEHKANISTER_WASSER', 1),
    (r'^bullets/.*/watergunammoglue$', 'SPRUEHKANISTER_KLEBER', 1),
    (r'^bullets/.*/watergunammooil$', 'SPRUEHKANISTER_OEL', 1),
    (r'^bullets/.*/antigravammo$', 'ANTIGRAV_MUNITION', 1),
    (r'^bullets/.*/loosecannonammo$', 'KANONENKUGEL', 1),
    (r'^bullets/.*/pineapple$', 'ANANASGRANATE', 1),
    (r'^bullets/.*/rocketdumbammo$', 'RAKETE', 1),
    (r'^bullets/.*/rocket(fast)?ammo$', 'RAKETE_LENK', 1),
    (r'^bullets/.*/rocketnuclearammo$', 'RAKETE_ATOM', 1),
    (r'^bullets/.*/shotgunammoslug$', 'SCHROT_FLINTENLAUFGESCHOSS', 1),
    (r'^bullets/.*/shotgunammoexplosive$', 'SCHROT_SPRENG', 1),
    (r'^bullets/.*/shotgunammo$', 'SCHROT', 1),
    (r'^bullets/', 'PATRONE*', schuss),
    # Instrumente
    (r'^instruments/.*/clock(_dark)?$', 'INSTRUMENT_UHR', 1),
    (r'^instruments/.*/compass(_dark)?$', 'INSTRUMENT_KOMPASS', 1),
    (r'^instruments/(0_modern|1_modern_dark)/', 'INSTRUMENT', zeiger),
    (r'^instruments/2_clusters/.*/screen(_dark)?$', 'BILDSCHIRM', 1),
    (r'^instruments/2_clusters/', 'KOMBIINSTRUMENT', 1),
    (r'^instruments/3_digital/', 'INSTRUMENT_DIGITAL', 1),
    (r'^instruments/4_classic/3_speed/', 'INSTRUMENT_KLASSISCH_TACHO', 1),
    (r'^instruments/4_classic/', 'INSTRUMENT_KLASSISCH', 1),
    (r'^instruments/.*/forzahud$', 'HUD', 1),
    (r'^instruments/.*/radar$', 'RADARSCHIRM', 1),
    # Deko
    (r'/0_compys/.*/computergaming$', 'COMPUTER_SPIELE', 1),
    (r'/0_compys/.*/computernew$', 'COMPUTER', 1),
    (r'/0_compys/.*/computerold(budget)?$', 'COMPUTER_ALT', 1),
    (r'/0_compys/.*/laptopold$', 'LAPTOP_ALT', 1),
    (r'/0_compys/.*/hackerlappy$', 'LAPTOP_HACKER', 1),
    (r'/0_compys/.*/lappy$', 'LAPTOP', 1),
    (r'/1_appliances/.*/bankerlamp$', 'SCHREIBTISCHLAMPE', 1),
    (r'/1_appliances/.*/clockdecor$', 'WANDUHR', 1),
    (r'/1_appliances/.*/printer$', 'DRUCKER', 1),
    (r'/1_appliances/.*/radio$', 'RADIO', 1),
    (r'/1_appliances/.*/server$', 'SERVER', 1),
    (r'/1_appliances/.*/television$', 'FERNSEHER', 1),
    (r'/2_misc/.*/anchor$', 'REALITAETSANKER', 1),
    (r'/2_misc/.*/softwarecrate$', 'HOLZKISTE', 1),
    (r'^decors/1_lore/', 'ANDENKEN', 1),
    (r'/2_dw/.*/handjar$', 'EINMACHGLAS', 1),
    (r'/2_dw/.*/policebox$', 'POLIZEIBOX', 1),
    (r'/2_dw/.*/ttcapsule$', 'TARDIS', 1),
    (r'/3_fuelpumps/.*/chargeralt$', 'LADESAEULE', 0.7),
    (r'/3_fuelpumps/.*/charger$', 'LADESAEULE', 1),
    (r'/3_fuelpumps/.*/fuelpump$', 'ZAPFSAEULE', 1),
    (r'/4_cutouts/', 'PAPPAUFSTELLER', 1),
    (r'/5_containers/.*/cratedecor$', 'HALTERUNG', 1),
    (r'/5_containers/.*/decor_container$', 'CONTAINER', 1),
    (r'/5_containers/.*/trashcan$', 'MUELLTONNE', 1),
    (r'/0_robots/.*/acivebox$', 'KI_BOX', 1),
    (r'/0_robots/.*/robotjunk$', 'ROBOTERTEIL', 1),
    (r'/0_robots/.*/robot$', 'ROBOTER', 1),
    (r'/1_nicknacks/.*/8ball$', 'ZAUBERKUGEL', 1),
    (r'/2_sirens/.*/siren_nuclear$', 'SIRENE_MOTOR', 1),
    (r'/2_sirens/', 'SIRENE', 1),
    (r'/7_junk/.*/bodypanel$', 'KAROSSERIEBLECH', 1),
    (r'/7_junk/.*/cardoor$', 'TUER', 1),
    (r'/7_junk/.*/demoncore$', 'DAEMONENKERN', 1),
    (r'/7_junk/.*/(engine\w+|jerrycandecor|wheeldecorsingle|wheeldecorstack)$', 'SCHROTTSTUECK', 1),
    (r'/7_junk/.*/frame$', 'FAHRZEUGRAHMEN', 1),
    (r'/7_junk/.*/hose$', 'SCHLAUCH', 1),
    (r'/7_junk/.*/jackdecor$', 'UNTERSTELLBOCK', 1),
    (r'/7_junk/.*/junkconsole$', 'KONSOLE', 1),
    (r'/7_junk/.*/paintcan$', 'FARBDOSE', 1),
    (r'/7_junk/.*/paperclip$', 'BUEROKLAMMER', 1),
    (r'/7_junk/.*/(paperclippile|paperclipblock|paperclipstack|tcblock)$', 'NUR_BAUTEILE', 1),
    (r'/7_junk/.*/powergen$', 'MASCHINE', 1),
    (r'/7_junk/.*/toiletpaper$', 'KLOPAPIER', 1),
    (r'/7_junk/.*/videogamepile$', 'STAPEL', 1),
    (r'/8_art/.*/billboard(_custom)?$', 'PLAKATWAND', 1),
    (r'/8_art/.*/painting$', 'BILD', 1),
    (r'/8_art/.*/poster$', 'POSTER', 1),
    (r'/9_memes/amog/', 'FIGUR', 1),
    (r'/9_memes/inside_jokes/.*/cc$', 'SCHERZ_NUR', 1),
    (r'/9_memes/inside_jokes/.*/mrbones$', 'SCHERZ', 1),
    (r'/9_memes/yes/.*/button$', 'KNOPF_GROSS', 1),
    (r'/9_memes/yes/.*/mariohat$', 'HUT', 1),
    (r'/9_memes/yes/.*/point$', 'KONTROLLPUNKT', 1),
    # Strassen und Pfosten
    (r'^roads/.*/rail$', 'GLEIS', 1),
    (r'^roads/.*/rainbowroad$', 'REGENBOGENSTRASSE', 1),
    (r'^roads/.*/hwtrackstraight$', 'SPIELZEUGBAHN', 1),
    (r'^poles/', 'VERKEHRSSCHILD', 1),
]
REGELN = [(re.compile(m), a, t) for m, a, t in REGELN]

T['VERGOLDET'] = dict(name='Vergoldete Ausfuehrung', zeilen=[('gold', 4, 0, 1), ('nickel', 1, 0, 2)],
                      behalten='mts', bauteile=[])

FARBEN = {'black': 'schwarz', 'blue': 'blau', 'green': 'gruen', 'pink': 'rosa', 'red': 'rot', 'white': 'weiss',
          'gray': 'grau', 'brown': 'braun', 'yellow': 'gelb', 'orange': 'orange', 'purple': 'lila'}


def zutat(s):
    """IV-Zutat -> (iv ohne Anzahl, klein geschrieben, meta -1 -> 0; Anzahl) oder None"""
    if not isinstance(s, str):
        return None
    p = s.strip().split(':')
    if len(p) < 3:
        return None
    dom = p[0].lower()
    try:
        q = int(p[-1])
    except ValueError:
        return None
    if dom == 'oredict':
        return 'oredict:' + p[1].lower(), q
    if len(p) != 4:
        return None
    meta = p[2] if p[2] not in ('-1', '32767') else '0'
    return '%s:%s:%s' % (dom, p[1].lower(), meta), q


class Teile:
    def __init__(self, ctx):
        self.c = ctx

    def klasse(self, typ, path, sys, d, z0):
        k = ('%s/%s/%s' % (typ, path, sys)).lower()
        for m, art, t in REGELN:
            if m.search(k):
                if art is None:
                    return None, t
                if t == 'stufe':
                    t = float(re.search(r'(\d)$', sys).group(1))
                elif callable(t):
                    t = t(dict(d, _sys=sys.lower()), z0)
                if art == 'PATRONE*':
                    b = d.get('bullet') if isinstance(d.get('bullet'), dict) else {}
                    typen = set(str(x).lower() for x in (b.get('types') or []))
                    spreng, ap = 'explosive' in typen, 'armor_piercing' in typen
                    gross = float(b.get('diameter') or 0) >= 20
                    art = ('PATRONE_AP_SPRENG' if spreng and ap else 'PATRONE_SPRENG' if spreng else
                           'PATRONE_SCHWER_AP' if ap and gross else 'PATRONE_AP' if ap else 'PATRONE')
                if art.startswith('MOTOR_OTTO'):
                    eng = d.get('engine') if isinstance(d.get('engine'), dict) else {}
                    if str(eng.get('fuelType')).lower() == 'diesel':
                        art = 'MOTOR_DIESEL'
                return art, float(t)
        return None, 'keine Regel'

    def orig_schluessel(self, iv):
        """Zutat aus dem Originalrezept (ausser IV-Bauteilen) -> Katalogschluessel oder None"""
        c = self.c
        if iv in PLATZHALTER:
            return None
        key = ALIAS.get(iv) or c.nach_iv.get(iv)
        if key:
            return key
        p = iv.split(':')
        if p[0] == 'oredict':
            ores = c.ore_lower.get(p[1])
            if not ores:
                return None
            name, iv_echt = ores
        else:
            name = c.have_lower.get((p[0] + ':' + p[1], p[2]))
            if name is None:
                return None
            iv_echt = iv
        key = 'orig:' + iv
        if key not in M:
            if '\ufffd' in name:  # Umlaut im TellMe-Export verloren
                name = iv_echt
            M[key] = Zutat(iv_echt, name, 'Pack-Rezept', STAPEL.get(iv, 64), 0)
            c.nach_iv[iv] = key
        return key

    def erzeuge(self, defs):
        """defs: Liste (pack, typ, pfad, system, d) der Definitionen im Spiel (ohne Fahrzeuge).
        Ergebnis: Liste der Rezepte (dict) und die Liste der gesperrten (pack, system, grund)."""
        c = self.c
        out, gesperrt = [], []
        for pack, typ, path, sys, d in defs:
            g = d.get('general') if isinstance(d.get('general'), dict) else {}
            lists = g.get('materialLists') or ([g['materials']] if g.get('materials') else [])
            erste = lists[0] if lists and isinstance(lists[0], list) else []
            z0 = [x for x in (zutat(s) for s in erste) if x]
            subs = [sd for sd in (d.get('definitions') or []) if isinstance(sd, dict)] or [{'subName': ''}]
            regs = ['mts:%s.%s%s' % (pack, sys, sd.get('subName', '') or '') for sd in subs]
            if any(UNERREICHBAR.match(':'.join(iv.split(':')[:2])) for iv, q in z0) or \
                    any(q >= 1000 for iv, q in z0):
                gesperrt.append((pack, sys, 'im Pack unerreichbar (Barriere/Grundgestein/Unmengen)'))
                continue
            if pack.lower() == 'ivv':
                art, t = self.klasse(typ, path, sys, d, z0)
                farbe, mehr = [], []
            else:
                art, t = teile3.klasse(pack.lower(), typ, path, sys, d, z0)
                farbe, mehr = teile3.zusatz(typ, path, sys, art) if art else ([], [])
            if art is None:
                gesperrt.append((pack, sys, t))
                continue
            v = T[art]
            rez = c.Rezept()

            def plaetze(key):
                """Inventarplaetze fuer ein Bauteil; nicht stapelbare (6 Zylinder eines Flugmotors) duerfen mehr"""
                return 9 if pack.lower() != 'ivv' and M[key].stapel == 1 else c.MAX_SLOTS_BAUTEIL
            # Zutaten der Varianten (extraMaterialLists): nicht doppelt ins allgemeine Rezept
            varianten = set()
            for sd in subs:
                for l in (sd.get('extraMaterialLists') or ([sd['extraMaterials']] if sd.get('extraMaterials') else [])):
                    for s in (l or []):
                        x = zutat(s)
                        if x:
                            varianten.add(ALIAS.get(x[0]) or c.nach_iv.get(x[0]) or x[0])
            # 1. Bauteile und (je nach Vorlage) uebrige Zutaten des Originalrezepts
            if v['behalten'] != 'nichts':
                for iv, q in z0:
                    alt = iv.split(':')
                    if len(alt) == 3 and 'mts:%s.%s' % (alt[0], alt[1]) in c.items:
                        iv = 'mts:%s.%s:0' % (alt[0], alt[1])  # alte Schreibweise "dwtmtspack:pt6housing"
                    if iv.startswith('mts:'):
                        reg = ':'.join(iv.split(':')[:2])
                        key = c.bauteil_iv(reg)
                        if key is None:
                            c.fehlende[reg] += 1
                            continue
                        if (c.items.get(reg) or {}).get('typ') == 'bullets':
                            q = min(q, MAX_SCHUSS)
                        rez.add(key, c.kappe(key, q, plaetze(key)), 1, 'pack', summe=False)
                    elif v['behalten'] == 'alle':
                        key = self.orig_schluessel(iv)
                        if key is not None:
                            rez.add(key, c.kappe(key, q), 2, 'pack', summe=False)
            for reg, q in v['bauteile']:
                key = c.bauteil_iv(reg)
                if key is None:
                    raise SystemExit('Bauteil der Vorlage %s fehlt: %s' % (art, reg))
                rez.add(key, c.kappe(key, q, c.MAX_SLOTS_BAUTEIL), 1, 'pack', summe=False)
            # 2. Vorlage
            for zeile in v['zeilen']:
                key, q, e, prio = zeile[:4]
                if len(zeile) > 4 and t < zeile[4]:
                    continue
                rez.add(key, c.kappe(key, c.menge(q, t, e)), prio, 'vorlage', summe=False)
            # ein Bauteil des Packs ersetzt das gleiche der Vorlage (teile3.STATT)
            if pack.lower() != 'ivv':
                for key in [k for k, e in rez.z.items() if e[2] == 'pack']:
                    for muster, gleich in teile3.STATT:
                        if muster.search(M[key].iv.lower()):
                            for k in gleich:
                                if k != key and k in rez.z and rez.z[k][2] == 'vorlage':
                                    del rez.z[k]
            # Farben und Zusaetze nach dem Namen (teile3.zusatz)
            if farbe:
                alt = rez.z.pop('farbstoff', None)
                for key in farbe:
                    q = int(math.ceil(alt[0] / float(len(farbe)))) if alt and M[key].iv.startswith('oredict:dye') else 1
                    rez.add(key, q, alt[1] if alt else 2, 'farbe', summe=False)
            for key, q, prio in mehr:
                rez.add(key, q, prio, 'zusatz', summe=False)
            # 3. Farbe und Gold nach dem Namen (Handys)
            if art in ('HANDY', 'SMARTPHONE'):
                f = sys.lower().rsplit('_', 1)[-1]
                if f == 'gold':
                    rez.add('gold', 4, 1, 'farbe')
                elif f in FARBEN:
                    rez.add('farbe_' + FARBEN[f], 1, 2, 'farbe')
            for key in list(rez.z):
                if key in varianten or M[key].iv.lower() in varianten:
                    del rez.z[key]
            if not rez.z:
                gesperrt.append((pack, sys, 'Rezept waere leer'))
                continue
            for key, e in rez.z.items():
                e[0] = c.kappe(key, e[0], plaetze(key) if e[2] == 'pack' and key.startswith('pack:') else None)
            # 4. Einpassen (Platz fuer die Variantenzutaten lassen)
            extra = 0
            for sd in subs:
                for l in (sd.get('extraMaterialLists') or ([sd['extraMaterials']] if sd.get('extraMaterials') else [])):
                    n = 0
                    for s in (l or []):
                        x = zutat(s)
                        if not x:
                            continue
                        st = 64
                        if x[0].startswith('mts:'):
                            it = c.items.get(':'.join(x[0].split(':')[:2]))
                            st = int(it['stack'] or 1) if it else 1
                        n += int(math.ceil(x[1] / float(st)))
                    extra = max(extra, n)
            schritte = []
            zeilen_var = max([c.variantenzeilen(sd.get('extraMaterialLists') or
                                                ([sd['extraMaterials']] if sd.get('extraMaterials') else []))
                              for sd in subs] or [0])
            c.begrenzen(rez, c.MAX_ZUTATEN - zeilen_var, schritte, c.rang_bauteil)
            c.einpassen(rez, c.PLAETZE - extra, schritte, '%s:%s' % (pack, sys))
            out.append(dict(pack=pack, sys=sys, typ=typ, path=path, art=art, t=t, rez=rez, extra=extra,
                            schritte=schritte, regs=regs, name=re.sub(r'\u00a7.', '', str(g.get('name') or sys)),
                            masse=(d.get('generic') or {}).get('mass') if isinstance(d.get('generic'), dict) else None))
        return out, gesperrt
