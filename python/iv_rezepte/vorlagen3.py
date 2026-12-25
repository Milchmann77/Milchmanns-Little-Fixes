"""Rezeptvorlagen der Etappe 3 der IV-Rezepte: Teile, Munition, Instrumente, Items, Deko, Strassen und Pfosten aller
uebrigen Packs (Zuordnung in teile3.py). Was es schon in vorlagen_teile.py gibt, wird von dort genommen.

Kurzschrift je Zeile:  NAME | Titel | Kern | wichtig | Zugabe [| Optionen]
  Zutat[:Menge[^Exponent]]  Menge ohne Angabe 1; waechst mit t ** Exponent (ohne Exponent fest)
  Optionen: nichts (auch Bauteile des Packs fallen weg), alle (alle Zutaten des Packs bleiben)
"""

TEXT = '''
# ---------------------------------------------------------------- Motoren (t = Zylinder / 4)
M_OTTO | Ottomotor | alublock:2^.7 iav_kurbelwelle iav_kolben:4^1 iav_zuendkerzen:1^.5 stahlzahnrad:6^.4 iav_lichtmaschine radiator:1^.3 steuerschaltung | platin:1^.5 palladium:1^.3 rhodium stahlwelle:2^.3 nickel:2^.5 gummi:2^.5 kupferkabel:4^.5 siliziumchip:2 zirkon vanadium:1^.5 | cer:1^.5 waermeleiter:1^.3 bleiplatte:2^.5
M_TURBO | Turbomotor | alublock:2^.7 iav_kurbelwelle iav_kolben:4^1 iav_zuendkerzen:1^.5 stahlzahnrad:6^.4 turbinenschaufel:4^.5 turbinenscheibe:1^.5 steuerschaltung | niob:1^.4 platin:1^.5 palladium:1^.3 iav_lichtmaschine radiator:2^.3 nickel:4^.5 stahlwelle:2^.3 kobalt:1^.5 | gummi:2^.5 cer:1^.5 vanadium:1^.5
M_KOMPRESSOR | Kompressormotor | alublock:2^.7 iav_kurbelwelle iav_kolben:4^1 iav_zuendkerzen:1^.5 stahlzahnrad:8^.4 stahlwelle:4^.3 bronzeplatte:2^.5 steuerschaltung | molybdaen platin:1^.5 palladium:1^.3 iav_lichtmaschine radiator:2^.3 gummi:4^.5 nickel:2^.5 | vanadium:1^.5 cer:1^.5
M_RENN | Rennmotor | alublock:2^.7 titan:4^.5 iav_kurbelwelle iav_kolben:4^1 iav_zuendkerzen:1^.5 stahlzahnrad:8^.4 magnesiumplatte:2^.6 steuerschaltung | iridium niob:1^.4 beryllium turbinenschaufel:4^.5 radiator:2^.3 nickel:4^.5 carbonplatte:2^.5 iav_lichtmaschine | molybdaen vanadium:2^.5 silberplatte
M_WANKEL | Kreiskolbenmotor | alublock:2^.6 eisenblock:2^.6 stahlwelle:2^.3 iav_zuendkerzen:2 stahlzahnrad:6^.4 silizium:4^.5 iav_lichtmaschine steuerschaltung | platin molybdaen palladium radiator:2 chrom:2^.5 gummi:4 kupferkabel:4 bronzeplatte:2 | nickel:2 vanadium
M_OTTO_ALT | Ottomotor (Grauguss) | eisenblock:3^.8 iav_kurbelwelle iav_kolben:4^1 iav_zuendkerzen:1^.5 stahlzahnrad:6^.4 iav_lichtmaschine radiator:1^.3 messingplatte:2^.3 | zinn:1^.5 bronzeplatte:2^.5 bleiplatte:2^.5 kupferkabel:4^.5 gummi:2^.5 chrom:1^.5 mangan:1^.5 nickel:1^.5 | molybdaen vanadium leder
M_UNU | Motor aus UNU-Bauteilen | radiator:1^.3 stahlzahnrad:6^.4 messingplatte:2^.3 bronzeplatte:2^.5 | kupferkabel:4^.5 zinn:1^.5 chrom:1^.5 mangan:1^.5 nickel:1^.5 | vanadium leder
M_DIESEL | Dieselmotor | eisenblock:4^.8 iav_kurbelwelle_schwer iav_kolben_schwer:4^1 stahlzahnrad:8^.5 turbinenschaufel:4^.4 servo:2^.5 iav_lichtmaschine radiator:2^.4 steuerschaltung | platin:1^.5 palladium:1^.3 wolfram:1^.3 vanadium:2^.5 stahlwelle:2^.3 chrom:2^.5 nickel:2^.5 kupferkabel:4^.5 | gummi:4^.5 molybdaen cer:1^.5 bleiplatte:4^.5
M_DIESEL_ALT | Dieselmotor (alt) | eisenblock:5^.8 iav_kurbelwelle_schwer iav_kolben_schwer:4^1 stahlzahnrad:8^.5 iav_lichtmaschine radiator:2^.4 messingplatte:4^.4 stahlwelle:2^.3 | chrom:2^.5 nickel:4^.5 bronzeplatte:4^.5 bleiplatte:4^.5 zinn:2^.5 mangan:2^.5 kupferkabel:4^.4 | gummi:4^.5 molybdaen vanadium:2^.5
M_ELEKTRO | Elektroantrieb mit Akku | iav_elektromotor:1^.5 lithium:16^.8 neodym:4^.6 nickel:8^.6 graphit:8^.6 hv_spule:2^.4 siliziumchip:4^.4 | kobalt:4^.5 dysprosium:1^.5 gallium elektroblech:8^.5 kondensator:2^.4 kupferblock:1^.4 waermeleiter:2^.4 | terbium mangan:4^.5 alublock:1^.5
M_OBUS | Fahrmotor mit Stromabnehmer | iav_elektromotor:2^.4 hv_spule:4 graphitelektrode:2 hv_verbinder:2 kupferplatte:8 neodym:4 elektroblech:8 transformator | kobalt:4 dysprosium:2 gallium stahlseil kondensator:2 waermeleiter:2 isolierglas:2 | samarium silberplatte
M_FLUG | Flugmotor (Kolben) | alublock:3^.7 iav_kurbelwelle iav_kolben:4^1 iav_zuendkerzen:2^.5 iav_lichtmaschine stahlzahnrad:3^.4 magnesium:2^.6 | kobalt:1^.5 titan:1^.5 silberplatte:1^.5 nickel:2^.5 natrium:1^.5 vanadium:1^.5 kupferkabel:4^.3 bleiplatte | gummi:2 radiator beryllium
M_STERN | Sternmotor | alublock:4^.7 stahlblock:2^.5 iav_kurbelwelle_schwer iav_kolben:4^1 iav_zuendkerzen:2^.5 iav_lichtmaschine:2 stahlzahnrad:6^.4 messingplatte:4 | natrium:2^.4 magnesium:4^.5 kobalt:2^.4 silberplatte:2^.4 bronzeplatte:4^.4 nickel:4^.5 chrom:2^.4 bleiplatte:2 | vanadium:2^.4 kupferkabel:4
M_JET | Strahltriebwerk | turbinenschaufel:16^.5 turbinenscheibe:4^.5 titan:12^.6 nickel:16^.6 stahlwelle:2^.3 kontroll_elite | rhenium hafnium:1^.4 tantal:1^.4 kobalt:6^.5 chrom:4^.5 yttrium:2^.4 zirkon:2^.4 servo:2^.4 carbonplatte:4^.5 waermeleiter:2^.4 | ruthenium niob:2^.4 aluplatte:8^.5
M_WELLE | Wellenturbine | turbinenschaufel:12^.5 turbinenscheibe:3^.5 titan:8^.6 nickel:8^.6 stahlzahnrad:8^.5 stahlwelle:2^.3 kontroll_fortg iav_lichtmaschine | hafnium:1^.4 niob:1^.4 tantal kobalt:4^.5 chrom:2^.5 yttrium:1^.4 zirkon:1^.4 servo:1^.4 | rhenium magnesium:2^.4 waermeleiter:1^.4
M_AUSSENBORDER | Bootsmotor | alublock:1^.6 iav_kurbelwelle iav_kolben:4^1 iav_zuendkerzen bronzeplatte:2^.4 zink:2^.4 stahlwelle stahlzahnrad:3^.4 | konstantan:2^.4 nickel:1^.5 titan platin plastik:4^.4 gummi:2 kupferkabel:2 | messingplatte chrom
PADDEL | Paddel | holz:3 carbonfaser:2 aluplatte gummi | plastik bor
TUNING | Tuningsatz (Stufe = t) | steuerschaltung siliziumchip:2^.6 turbinenschaufel:2^.8 titan:1^.9 iav_kolben:4^.3 iav_zuendkerzen stahlwelle nickel:2^.8 | iridium:1^.5 molybdaen:1^.4 niob:1^.5 radiator:1^.4 carbonplatte:1^.7 chrom:1^.6 kupferkabel:4^.4 | vanadium:1^.5 silberplatte
GRILL_KOHLE | Holzkohle-Einsatz | stahlblech:4 stahlstab:4 kohlenstaub:8 ziegel:4 | chrom nickel eisenblock aluplatte | wolfram
GRILL_ELEKTRO | Heizwendel | stahlblech:4^.5 nickel:4^.7 chrom:2^.5 kupferkabel:4^.5 schaltkreis klimaregler | magnesium:1^.5 ziegel:2 isolierglas konstantan | molybdaen wolfram
GRILL_DAMPF | Dampfgarer-Einsatz | stahlblech:4^.5 kessel nickel:4^.7 chrom:2^.5 kupferplatte:2^.5 kupferkabel:4^.5 klimaregler | magnesium:1^.5 messingplatte schaltkreis isolierglas zinn | molybdaen
GRILL_ABGAS | Abzug | stahlblech:4 stahlplatte:2 chrom | nickel zink aluplatte | titan
# ---------------------------------------------------------------- Raeder (t = (Durchmesser / 0,7 m) hoch 1,5)
R_ALU | Rad mit Alufelge | gummi:4^.8 stahlkabel:2^.7 aluplatte:4^.8 gew_stoff:1^.5 zahnradbuchse stahlstab | magnesium strontium silizium schwefel:1^.4 zink:1^.4 kohlenstaub:2^.5 chrom | titan nickel
R_SPORT | Sportrad | gummi:4^.8 stahlkabel:2^.7 magnesiumplatte:3^.8 aluplatte:2^.8 carbonfaser:2^.5 zahnradbuchse | titan scandium silizium schwefel:1^.4 zink:1^.4 kohlenstaub:2^.5 stahlstab | nickel chrom
R_CARBON | Carbonrad | gummi:4^.8 stahlkabel:2^.7 carbonplatte:4^.8 carbonfaser:4^.8 titanplatte zahnradbuchse | scandium niob schwefel:1^.4 zink:1^.4 kohlenstaub:2^.5 aluplatte | nickel
R_STAHL | Rad mit Stahlfelge | gummi:4^.8 stahlkabel:2^.7 stahlplatte:4^.8 gew_stoff:1^.5 zahnradbuchse stahlstab | mangan schwefel:1^.4 zink:1^.4 kohlenstaub:2^.5 | chrom nickel
R_LKW | Lkw-Rad | gummi:6^.8 stahlkabel:4^.7 stahlplatte:4^.8 gew_stoff:2^.5 zahnradbuchse:2 stahlstab:2 | mangan:1^.5 vanadium schwefel:1^.5 zink:1^.5 kohlenstaub:3^.5 nickel | molybdaen chrom
R_TRAKTOR | Ackerrad | gummi:5^.9 stahlkabel:3^.7 stahlplatte:3^.9 gew_stoff:2^.6 zahnradbuchse stahlstab:2^.5 | mangan:1^.5 schwefel:1^.5 zink:1^.5 kohlenstaub:3^.6 bleiplatte:1^.5 | chrom barium
R_GELAENDE | Gelaenderad | gummi:6^.8 stahlkabel:3^.7 aluplatte:4^.8 gew_stoff:2^.5 zahnradbuchse stahlstab:2 | wolfram magnesium schwefel:1^.4 zink:1^.4 kohlenstaub:3^.5 mangan | titan nickel
R_MILITAER | Notlaufrad | gummi:8^.8 stahlkabel:4^.7 stahlplatte:4^.8 carbonfaser:2^.5 zahnradbuchse:2 hdpe:4 | titan bor mangan:1^.5 schwefel:1^.5 zink:1^.5 kohlenstaub:3^.5 nickel | molybdaen
R_SPEICHEN | Drahtspeichenrad | gummi:3^.8 stahlkabel:6^.6 stahlplatte:2^.8 messingplatte zahnradbuchse | chrom nickel kupferbarren schwefel zink kohlenstaub | leinen
R_HOLZ | Holzspeichenrad | holz:6^.8 eisenmechanik:2 stahlblech:2^.6 messingplatte zahnradbuchse | gummi leder kupferbarren zinn | hanffaser
R_ZWEIRAD | Motorradrad | gummi:3^.8 stahlkabel alustab:4^.6 aluplatte:2^.6 zahnradbuchse iav_scheibenbremse | magnesium schwefel zink kohlenstaub chrom | titan
R_FLUG | Flugzeugrad | gummi:4^.8 stahlkabel:3^.7 magnesiumplatte:3^.8 carbonplatte:3^.8 titan:2^.6 zahnradbuchse | beryllium niob gew_stoff:2^.5 schwefel zink silberplatte nickel iav_hydraulik | molybdaen chrom
R_FLUG_ALT | Flugzeugrad (alt) | gummi:4^.8 stahlkabel:3^.7 alublech:3^.8 stahlplatte:2^.6 zahnradbuchse iav_trommelbremse | magnesium gew_stoff:2^.5 schwefel zink bronzeplatte | nickel
R_VOLLGUMMI | Vollgummirad | gummi:6^.7 stahlplatte:2^.7 zahnradbuchse stahlstab | mangan schwefel zink kohlenstaub:2 | chrom
R_BAHN | Eisenbahnrad | stahlblock:2^.7 stahlplatte:2 stahlwelle zahnradbuchse:2 | mangan:2 vanadium molybdaen chrom nickel | bleiplatte
R_ESSIGGURKE | Rad aus Gurkenscheiben | salz:4 glasflasche:2 zucker gummi:2 zahnradbuchse | honig zitrone stahlstab | farbe_gruen
REIFEN3 | Reifen | gummi:4^.8 stahlkabel:2^.7 gew_stoff:1^.5 kohlenstaub:2^.5 | schwefel:1^.4 zink:1^.4 silizium kobalt | bor
FELGE3 | Alufelge | aluplatte:4^.8 silizium magnesium stahlstab | strontium titan bor nickel chrom | farbe_grau
FELGE3_CARBON | Leichtbaufelge | carbonplatte:3^.8 carbonfaser:3^.8 magnesiumplatte:2^.8 titan | scandium nickel aluplatte | niob
RADKAPPE | Radkappe | stahlblech:2 kupferbarren nickel chrom | plastik stahlkabel aluplatte | silber
KETTE | Gleiskette | stahlplatte:16^.8 stahlstab:8^.8 mangan:4^.6 gummi:6^.8 zahnradbuchse:4^.5 stahlblock:2^.8 | molybdaen bor:1^.4 vanadium:1^.4 chrom:2^.5 nickel:2^.5 | niob
SCHNEEKETTE | Schneeketten | stahlstab:4 stahlkabel:2 stahlplatte mangan | chrom molybdaen gummi | nickel
KUFE | Landekufe | alustab:6^.7 aluplatte:3^.7 stahlstab:2 titan:2^.5 | scandium gummi:2 stahlmechanik zink chrom | magnesium
SCHWIMMER | Schwimmer | aluplatte:12^.7 alustab:6^.7 bauschaum:6^.7 gummi:3 zink:3 | magnesiumplatte:2 titan stahlkabel:2 nickel hdpe:4 | scandium
UNTERLEGKEIL | Unterlegkeile | gummi:3 stahlplatte holz:2 | farbe_gelb stahlkabel
# ---------------------------------------------------------------- Sitze
S_PKW | Autositz | stahlstab:3 bauschaum:3 robuster_stoff:3 gew_stoff:2 stahlmechanik:2 plastik:3 ic2_motor | leder konstantan kupferkabel:2 natrium schaltkreis aluplatte | neodym mangan
S_LEDER | Ledersitz | leder:5 stahlstab:3 bauschaum:4 gew_stoff:2 stahlmechanik:2 ic2_motor:2 aluplatte:2 | konstantan magnesium carbonplatte kupferkabel:2 natrium leiterplatte chrom | neodym
S_SCHALE | Schalensitz | carbonplatte:3 carbonfaser:3 bauschaum:2 robuster_stoff:3 stahlstab:2 stahlmechanik aluplatte | titan scandium gew_stoff:3 leder plastik:2 thermalpolster | magnesium
S_BANK | Rueckbank | stahlstab:4 bauschaum:6 robuster_stoff:5 gew_stoff:4 stahlmechanik:2 plastik:4 | leder:2 konstantan stahlkabel:2 aluplatte:2 natrium | mangan
S_ALT | Sitz mit Federkern | stahlstab:3 iav_schraubenfeder:2 wolle:3 leder:3 holz:2 | hanffaser:2 stahlblech messingplatte gew_stoff | nickel
S_BUS | Bussitz | stahlstab:3 plastik:4 bauschaum:2 robuster_stoff:4 aluplatte:2 | gew_stoff:2 stahlmechanik gummi hdpe zink | magnesium
S_FLUG | Flugzeugsitz | alustab:4 aluplatte:3 bauschaum:3 iso_gewebe robuster_stoff:3 stahlmechanik | titan magnesium leder gew_stoff:2 plastik:2 kupferkabel | scandium
S_PILOT | Pilotensitz | alustab:4 aluplatte:3 bauschaum:3 iso_gewebe leder:2 stahlmechanik:2 servo | titan magnesium gew_stoff:3 carbonplatte:2 schaltkreis kupferkabel:2 | scandium
S_SCHLEUDER | Schleudersitz | titanplatte:4 schwarzpulver:8 salpeter:4 aluplatte:4 iso_gewebe:2 robuster_stoff:6 kontroll_fortg | scandium natrium hanffaser:2 gew_stoff:4 bauschaum:3 servo:2 carbonplatte:3 stahlmechanik:2 leder | magnesium
S_ZWEIRAD | Motorradsattel | stahlblech:2 bauschaum:2 leder:3 plastik:2 stahlstab | gummi gew_stoff stahlmechanik zink | chrom
S_PANZER | Panzersitz | stahlstab:4 stahlplatte:2 bauschaum:2 leder:2 iav_schraubenfeder | robuster_stoff:2 stahlmechanik gew_stoff mangan | iso_gewebe
S_KAEFIG | Tierkaefig | stahlstab:8 stahlblech:2 stahlmechanik heuballen | zink holz:2 chrom | farbstoff
HOCKER | Notsitz | holz:3 stahlstab:2 | leder bauschaum
LIEGE | Bett | stahlstab:4 bauschaum:4 wolle:3 gew_stoff:3 holz:4 | iav_schraubenfeder:2 leinen:2 stahlmechanik gummi:2 zink | farbe_weiss
WC | Toilette | quarzblock:3 bauschaum plastik:2 messingplatte stahlmechanik | gummi kupferbarren zink kessel | farbe_weiss
KOPFSTUETZE | Kopfstuetze | stahlstab bauschaum robuster_stoff leder | gew_stoff plastik
PFANNE | Bratpfanne als Sitz | eisenblock stahlstab holz:2 | butter salz leder | knochen
# ---------------------------------------------------------------- Karosserie: Serie, Sport, Carbon
K_STOSSFAENGER | Stossfaenger | plastik:6^.7 hdpe:4^.7 stahlstab:2 bauschaum:2 aluplatte:2 stahlmechanik | titan quarz gummi zink kupferkabel farbstoff | barium
K_STOSSFAENGER_SPORT | Sport-Stossfaenger | plastik:6 carbonplatte:2 carbonfaser:2 hdpe:3 aluplatte:2 stahlmechanik | titan scandium bauschaum stahlkabel gummi farbstoff alustab | nickel
K_STOSSFAENGER_CARBON | Carbon-Stossfaenger | carbonplatte:5 carbonfaser:5 plastik:2 alustab:2 stahlmechanik hdpe:2 | titan scandium bauschaum gummi stahlkabel | niob
K_HAUBE | Motorhaube | aluplatte:4 stahlblech:2 stahlmechanik:2 bauschaum servo | titan magnesium zink gummi:2 farbstoff mangan | isolierglas
K_HAUBE_SPORT | Sporthaube mit Luftschlitzen | aluplatte:4 plastik:2 carbonplatte:2 stahlmechanik:2 stahlkabel servo | titan scandium magnesium gummi:2 farbstoff alublech:2 | bauschaum
K_HAUBE_CARBON | Carbonhaube | carbonplatte:5 carbonfaser:5 stahlmechanik:2 alustab:2 plastik | titan scandium stahlkabel gummi:2 | niob
K_HECKKLAPPE | Heckklappe | stahlblech:4 aluplatte:2 glas:2 stahlmechanik:2 servo:2 gummi:2 | titan silberplatte kupferkabel:2 plastik:2 zink farbstoff schaltkreis | mangan
K_HECKKLAPPE_CARBON | Carbon-Heckklappe | carbonplatte:5 carbonfaser:4 glas:2 stahlmechanik:2 servo:2 gummi:2 | titan silberplatte kupferkabel:2 plastik:2 alustab | scandium
K_TUER | Autotuer | iav_paneel_stahl:2 stahlstab glas:2 stahlmechanik:2 ic2_motor gummi:2 plastik:4 | silberplatte bor kupferkabel:2 bauschaum gew_stoff neodym zink farbstoff | mangan
K_TUER_CARBON | Leichtbautuer | carbonplatte:4 carbonfaser:4 glas:2 stahlmechanik:2 aluplatte:2 gummi:2 plastik:2 | titan scandium kupferkabel alustab bauschaum | niob
K_SCHWELLER | Seitenschweller | plastik:5 hdpe:2 aluplatte gummi stahlmechanik | titan farbstoff alustab bauschaum | zink
K_SCHWELLER_CARBON | Carbonschweller | carbonplatte:4 carbonfaser:3 plastik stahlmechanik | titan scandium gummi alustab | niob
K_SPOILER | Heckspoiler | plastik:4^.7 aluplatte:2^.7 stahlstab gummi stahlmechanik | titan magnesium farbstoff bauschaum hdpe:2 | zink
K_SPOILER_CARBON | Carbon-Heckfluegel | carbonplatte:4^.8 carbonfaser:4^.8 alustab:2 stahlmechanik titan | scandium magnesium plastik gummi | niob
K_LIPPE | Frontlippe | plastik:3 carbonfaser gummi stahlmechanik | titan farbstoff aluplatte | hdpe
K_GRILL | Kuehlergrill | plastik:3 alustab:3 stahlblech stahlmechanik | chrom nickel kupferbarren farbstoff | titan
K_GRILL_CARBON | Carbongrill | carbonplatte:3 carbonfaser:2 alustab:2 stahlmechanik | titan plastik nickel | scandium
K_LICHT_VORN | Scheinwerferpaar | glas:2 plastik:3 silberplatte leiterplatte kupferkabel:2 aluplatte steuerschaltung | gallium indium yttrium cer servo gummi | europium
K_LICHT_ALT | Halogenscheinwerfer | glas:2 stahlblech:2 silberplatte kupferkabel:2 messingplatte | wolfram iod chrom nickel gummi kalium | quarz
K_LICHT_HINTEN | Rueckleuchtenpaar | plastik:4 leiterplatte kupferkabel:2 farbe_rot:2 aluplatte | gallium indium farbe_orange gummi siliziumchip silberplatte | phosphor
K_LICHT_ZUSATZ | Zusatzscheinwerfer | glas:2 aluplatte:2 silberplatte kupferkabel:2 stahlstab | gallium yttrium cer leiterplatte gummi | wolfram
K_AUSPUFF | Auspuffanlage | stahlplatte:4 stahlblech:2 chrom:2 nickel:2 stahlstab | platin palladium rhodium zirkon gummi cer | bauschaum
K_AUSPUFF_TITAN | Titan-Auspuffanlage | titanplatte:4 stahlblech nickel:3 chrom stahlstab carbonplatte | platin niob rhodium zirkon gummi cer | iridium
K_DACH | Hardtop | aluplatte:5 glas:2 stahlmechanik:2 gummi:3 bauschaum:2 | titan magnesium gew_stoff:3 plastik:3 farbstoff servo | scandium
K_DACH_CARBON | Carbondach | carbonplatte:6 carbonfaser:5 gummi:2 stahlmechanik | titan scandium gew_stoff:2 plastik | niob
K_STOFFDACH | Faltverdeck | segel:4 robuster_stoff:3 alustab:4 stahlmechanik:3 gummi:3 | titan glas servo:2 iav_hydraulik gew_stoff:2 magnesium | scandium
K_SCHIEBEDACH | Schiebedach | glas:3 aluplatte:2 ic2_motor stahlmechanik:2 gummi:2 | titan indium kupferkabel:2 stahlkabel plastik | neodym
K_DACHHUTZE | Dachhutze | plastik:3 carbonplatte stahlkabel gummi | titan farbstoff stahlmechanik | aluplatte
K_FENSTER | Heckscheibe | glas:4 silberplatte kupferkabel gummi:2 | indium titan zinn silizium plastik | bor
K_LAMELLEN | Heckscheiben-Lamellen | aluplatte:3 plastik:3 stahlmechanik | gummi titan farbe_schwarz | zink
K_KOTFLUEGEL | Kotfluegel | stahlblech:4 plastik:2 stahlmechanik | zink titan gummi farbstoff mangan | aluplatte
K_BODYKIT | Karosserie-Umbausatz | plastik:12 hdpe:8 carbonplatte:4 carbonfaser:4 aluplatte:4 stahlmechanik:4 | titan:3 scandium magnesium:2 bauschaum:4 gummi:3 stahlkabel:2 farbstoff:4 | nickel
K_LEICHTBAU | Gewichtsreduzierung | carbonplatte:8 carbonfaser:8 magnesiumplatte:4 titanplatte:4 plastik:8 glas:4 | scandium:2 lithium:4 alublech:8 gew_stoff:2 beryllium | niob
K_KAEFIG | Ueberrollkaefig | stahlstab:10 chrom:2 stahlplatte:2 stahlmechanik:2 | molybdaen titan robuster_stoff:3 bauschaum:3 mangan farbstoff | vanadium
K_KAEFIG_TITAN | Titankaefig | titan:8 stahlstab:4 titanplatte:2 stahlmechanik:2 | molybdaen vanadium robuster_stoff:3 bauschaum:3 aluplatte | scandium
K_STREBE | Domstrebe | alustab:3 stahlplatte:2 stahlmechanik:2 | titan chrom farbstoff gummi | molybdaen
K_STREBE_CARBON | Carbon-Domstrebe | carbonplatte:3 carbonfaser:2 stahlplatte stahlmechanik:2 | titan aluplatte | scandium
K_LENKRAD | Lenkrad | stahlstab magnesium leder:2 plastik:2 knopf:4 stahlmechanik golddraht | natrium schaltkreis kupferkabel aluplatte bauschaum | zirkon
K_LENKRAD_SPORT | Sportlenkrad | alustab:2 leder:3 stahlmechanik knopf golddraht | magnesium titan carbonplatte bauschaum schaltkreis | chrom
K_LENKRAD_HOLZ | Holzlenkrad | holz:3 alustab:2 stahlmechanik knopf golddraht | chrom nickel leder honig | silber
K_LENKRAD_BUS | Buslenkrad | stahlstab:3 plastik:3 leder:2 knopf:4 stahlmechanik:2 golddraht | magnesium schaltkreis kupferkabel gummi | chrom
K_INNENRAUM | Innenausstattung | plastik:12 leder:8 bauschaum:6 gew_stoff:6 aluplatte:4 stahlmechanik:4 leiterplatte | magnesium:2 neodym holz:4 kupferkabel:8 glasscheibe:2 indium schaltkreis:2 | natrium
K_KONSOLE | Armaturenbrett | plastik:6 bauschaum:2 leiterplatte:2 kupferkabel:4 knopf:8 glasscheibe:2 stahlstab:2 | natrium indium schaltkreis:2 siliziumchip:2 aluplatte magnesium | gallium
K_RAMMSCHUTZ | Rammschutz | stahlstab:6^.7 stahlplatte:3^.7 stahlmechanik:2 | chrom:2 nickel kupferbarren zink gummi mangan | molybdaen
K_SCHMUTZFAENGER | Schmutzfaenger | gummi:3 stahlstab hdpe:2 | farbstoff zink stahlmechanik
K_DACHTRAEGER | Dachtraeger | alustab:6 aluplatte stahlmechanik:2 gummi:2 | zink titan stahlkabel plastik | magnesium
K_PEDAL | Pedal aus dem Vollen | alublock stahlstab gummi stahlmechanik | magnesium titan chrom | scandium
K_SCHALTKNAUF | Schaltknauf | aluplatte stahlstab messingplatte leder | chrom nickel gummi | titan
K_SCHALTHEBEL | Schalthebel | stahlstab:2 stahlmechanik:2 leder gummi messingplatte | chrom stahlblech nickel | bronzeplatte
K_GURT | Sicherheitsgurt | robuster_stoff:3 gew_stoff:3 stahlmechanik:2 iav_schraubenfeder | chrom plastik natrium mangan | farbe_schwarz
K_TRITTBRETT | Trittbrett | stahlblech:3 gummi:2 stahlstab:2 | zink mangan farbstoff
K_WINDSCHUTZ | Windschutzscheibe | glas:6 gummi:3 plastik:2 stahlblech | silberplatte indium zinn silizium | bor
K_KUEHLER | Kuehler | radiator aluplatte:2 kupferplatte:2 messingplatte | zinn bleiplatte gummi:2 stahlblech ic2_motor | silizium
K_FAHRWERK | Achse mit Federung | stahlblock:2 iav_blattfeder:2 stahlwelle:2 stahlzahnrad:4 stahlstab:4 iav_trommelbremse:2 | gummi:4 mangan:2 chrom nickel molybdaen bronzeplatte vanadium | zink
K_FAHRWERK_ALLRAD | Antriebsachse mit Federung | stahlblock:3 iav_blattfeder:2 stahlwelle:3 stahlzahnrad:10 stahlstab:4 iav_trommelbremse:2 bronzeplatte:2 | gummi:4 mangan:2 molybdaen chrom:2 nickel:2 niob vanadium | zink
# ---------------------------------------------------------------- Aufbauten und Anbauteile
A_PRITSCHE | Pritsche | iav_rahmen_stahl:4^.7 stahlblech:6^.7 holz:8^.7 stahlstab:6^.7 stahlmechanik:4 | zink:3 mangan:2 gummi:2 kupferkabel:4 farbstoff:2 stahlblock:2 | chrom
A_KIPPER | Kippaufbau | iav_rahmen_stahl:6^.7 stahlplatte:12^.7 stahlblock:4^.7 iav_hydraulik:4^.7 stahlstab:6 stahlmechanik:4 | mangan:4 bor:1 chrom:2 molybdaen zink:3 gummi:3 nickel | vanadium
A_KOFFER | Kofferaufbau | iav_rahmen_alu:6^.7 aluplatte:12^.7 bauschaum:6 stahlmechanik:6 gummi:4 holz:6 | titan magnesium:2 zink:2 plastik:6 kupferkabel:4 farbstoff:3 stahlstab:4 | scandium
A_KRAN | Hubarbeitsbuehne | iav_rahmen_stahl:8 stahlblock:6 iav_hydraulik:8 stahlstab:12 stahlseil:2 stahlzahnrad:6 servo:4 | molybdaen chrom:4 mangan:4 titan:2 kupferkabel:8 schaltkreis:2 gummi:4 | vanadium
A_ABSCHLEPP | Abschleppaufbau | iav_rahmen_stahl:6 stahlblock:4 iav_hydraulik:4 stahlseil:2 stahlstab:8 ic2_motor:2 stahlmechanik:4 | molybdaen chrom:2 mangan:4 stahlzahnrad:4 zink:2 kupferkabel:4 gummi:4 | vanadium
A_WERKSTATT | Servicekoffer-Aufbau | iav_rahmen_stahl:4 stahlblech:12 stahlmechanik:8 stahlstab:4 gummi:3 truhe:4 | zink:4 magnesium mangan:2 aluplatte:4 kupferkabel:4 farbstoff:2 | chrom
A_TANK | Tankaufbau | stahlplatte:12^.7 iav_rahmen_stahl:3^.6 aluplatte:6^.6 stahlmechanik:3^.4 gummi:4^.4 messingplatte:2 | nickel:2^.5 chrom:3^.5 titan zink:2 ic2_motor kupferkabel:4 bauschaum:2 | niob
A_FEUERWEHR | Feuerwehraufbau | iav_rahmen_stahl:6 aluplatte:12 ic2_motor:3 gummi:8 messingplatte:6 stahlplatte:6 stahlmechanik:6 schaltkreis:2 | titan:2 nickel:3 chrom:3 kupferkabel:8 bronzeplatte:4 farbe_rot:4 | molybdaen
A_KABINE | Doppelkabine | iav_rahmen_stahl:6 iav_paneel_stahl:8 iav_tuer_stahl:2 glas:6 bauschaum:4 gummi:6 | leder:3 plastik:6 zink:3 mangan:2 kupferkabel:4 farbstoff:2 | titan
A_WAFFENBETT | Waffentraeger-Aufbau | iav_rahmen_stahl:6 stahlplatte:10 stahlblock:4 stahlstab:6 truhe:4 stahlmechanik:4 | bor mangan:3 nickel:2 titan:2 gummi:3 zink:2 kupferkabel:4 | molybdaen
A_VIEH | Viehtransport-Aufbau | iav_rahmen_alu:6 alustab:12 holz:12 heuballen:4 stahlmechanik:6 gummi:4 | zink:3 magnesium:2 aluplatte:8 titan stahlstab:4 | mangan
PLANE | Lkw-Plane | segel:6^.7 robuster_stoff:4^.7 stahlstab:4^.7 hanffaser:4 | gummi:2 messingplatte zink stahlkabel:2 farbstoff:2 | titan
HARTDACH | Feste Verkleidung | stahlblech:4 stahlstab:4 glas:2 gummi:3 stahlmechanik:2 | bauschaum:2 zink:2 mangan gew_stoff:2 farbstoff | titan
SATTELKUPPLUNG | Sattelkupplung | stahlblock:3 stahlplatte:4 stahlmechanik:4 stahlstab:4 gummi:2 | mangan:3 chrom molybdaen nickel:2 zahnradbuchse:2 iav_hydraulik | vanadium
SCHWANENHALS | Schwanenhals-Aufnahme | stahlblock:6 iav_rahmen_stahl:4 stahlplatte:6 iav_hydraulik:2 stahlstab:6 stahlmechanik:4 | mangan:4 chrom:2 molybdaen nickel:2 zink:3 zahnradbuchse:2 | vanadium
GELENK | Faltenbalg-Gelenk | gummi:12 stahlplatte:4 zahnradbuchse:4 stahlstab:6 gew_stoff:6 | iav_hydraulik:2 chrom mangan:2 stahlkabel:2 plastik:4 | molybdaen
HEBER | Wagenheber | stahlblock stahlstab:4 iav_hydraulik:2 stahlzahnrad:2 | mangan chrom gummi messingplatte | nickel
HAKEN | Lasthaken | stahlblock:2 stahlseil stahlstab:3 stahlmechanik:2 zahnradbuchse:2 | mangan:2 chrom nickel molybdaen | vanadium
GABEL | Staplergabel | stahlblock:4 iav_hydraulik:3 stahlstab:6 stahlmechanik:3 zahnradbuchse:2 | mangan:3 molybdaen chrom:2 gummi:2 nickel | vanadium
DREIPUNKT | Dreipunktaufnahme | stahlblock:3 iav_hydraulik:3 stahlstab:4 zahnradbuchse:2 stahlmechanik:2 | mangan:2 chrom molybdaen gummi:2 stahlwelle | nickel
AUFSTIEG | Fluggasttreppe | alustab:8 aluplatte:8 iav_hydraulik:2 gummi:4 stahlmechanik:3 | zink:2 magnesium:2 glasscheibe:2 kupferkabel:2 farbe_gelb | titan
# ---------------------------------------------------------------- Licht und Schall
L_BALKEN | Lichtbalken | plastik:4^.6 aluplatte:3^.6 leiterplatte:2^.5 kupferkabel:4^.5 steuerschaltung siliziumchip:2 | gallium indium yttrium gummi:2 stahlstab | europium cer
L_BLAULICHT | Drehleuchte | plastik:2 aluplatte ic2_motor silberplatte kupferkabel:2 glasscheibe | gallium indium gummi leiterplatte stahlstab | cer
L_LED | LED-Leuchte | aluplatte plastik:2 leiterplatte kupferkabel:2 | gallium indium yttrium cer waermeleiter gummi | europium
L_SUCH | Suchscheinwerfer | aluplatte:3 glas:2 silberplatte:2 kupferkabel:4 servo:2 stahlmechanik | wolfram gallium indium leiterplatte gummi:2 steuerschaltung chrom | iridium
L_IR | Infrarot-Stoersender | aluplatte:4 glas:2 wolfram:2 kupferkabel:4 ic2_motor kontroll_fortg | germanium caesium graphit:2 titan:2 waermeleiter:2 stahlblech:2 | tantal
L_DACHSCHILD | Dachschild | plastik:3 glasscheibe:2 aluplatte kupferkabel leiterplatte | gallium yttrium farbstoff:2 gummi neodym | cer
L_ZIEL | Zielanzeige | plastik:3 glasscheibe:3 leiterplatte:2 kupferkabel:4 aluplatte:2 schaltkreis | gallium indium siliziumchip:2 gummi:2 | arsen
SIRENE3 | Sirene | aluplatte:2 neodym kupferkabel:2 leiterplatte stahlblech lautsprecher_cc | samarium titan kobalt plastik siliziumchip | gallium
HUPE3 | Druckluft-Horn | messingplatte:3 stahlblech:2 ic2_motor kupferkabel gummi | chrom nickel zink stahlmechanik | bronzeplatte
RADIO3 | Radio | iav_radio lautsprecher_cc plastik:2 neodym | leiterplatte transistor:2 kupferkabel:2 | germanium
PLATTENSPIELER | Plattenspieler | pr_motor lautsprecher_cc plastik:2 vakuumroehre:2 holz:2 | rubin diamant neodym kupferkabel:2 gummi | selen
SCHALLPLATTE | Schallplatte | plastik:2 kohlenstaub papier | hdpe farbstoff | silber
SUBWOOFER | Subwoofer | lautsprecher_cc:2 neodym:2 holz:6 kupferspulenblock schaltkreis | samarium kobalt gummi:2 gew_stoff:2 kondensator1:2 aluplatte | silber
FUNK_CB | CB-Funk | iav_radio frequenzmodul funkschaltung kupferkabel:2 plastik | quarz leiterplatte germanium knopf:4 | neodym
ANTENNE | Funkantenne | stahlkabel:2 kupferkabel:2 stahlstab gummi | silberplatte nickel plastik funkschaltung | carbonfaser
MONITOR | Monitor | iav_bildschirm plastik:2 leiterplatte kupferkabel:2 | indium europium yttrium siliziumchip knopf:4 | bleiplatte
FLACHBILD | Flachbildschirm | glasscheibe:4 plastik:4 leiterplatte:2 mikrochip1 kupferkabel:4 | indium gallium europium yttrium neodym aluplatte:2 | cer
WARNTON | Geschwindigkeitswarner | leiterplatte pr_kupferspule kupferkabel plastik | quarz nickel knopf | barium
GPS | Navigationsgeraet | mikrochip2 leiterplatte glasscheibe:2 plastik:2 funkschaltung kl_energieeinheit | caesium indium rubidium gallium silberplatte quarz | tantal
MISCHPULT | Mischpult | leiterplatte:4 knopf:16 schaltkreis:4 plastik:4 kupferkabel:8 stahlblech:2 | gallium kondensator1:4 golddraht:2 siliziumchip:4 transistor:8 | silber
# ---------------------------------------------------------------- Kleinteile
KENNZEICHEN3 | Kennzeichen | aluplatte plastik stahlstab farbe_schwarz | glasscheibe titan farbe_weiss | zink
AUFKLEBER3 | Aufkleber | plastik papier farbstoff:2 | titan schleimball | silber
DUFTBAUM | Duftbaum | papier faden farbe_gruen | basilikum glasflasche zucker | honig
FAHNE3 | Fahne | gew_stoff:2 stahlstab | farbstoff:2 faden messingplatte | gold
SCHILDTAFEL | Magnetschild | aluplatte:2 plastik farbstoff:2 | neodym glasscheibe gummi | strontium
WERBETAFEL | Werbetafel | aluplatte:4 stahlstab:4 plastik:4 farbstoff:4 | glasscheibe:2 kupferkabel:4 gallium zink stahlblech:2 | yttrium
VORHANG | Fenstervorhaenge | gew_stoff:6 robuster_stoff:3 alustab:2 | iso_gewebe farbstoff:3 stahlmechanik faden:4 | leinen
KAPPE | Lampenabdeckung | stahlblech gummi stahlmechanik | farbstoff zink
FIGUR3 | Figur | plastik:4 hdpe:2 bauschaum:2 stahlstab | robuster_stoff:2 farbstoff:3 wolle leder stahlmechanik | knochen
SOLDAT | Soldatenpuppe | plastik:4 hdpe:2 bauschaum:2 stahlstab:2 stahlmechanik:2 | robuster_stoff:4 leder:2 stahlblech farbe_gruen:2 wolle:2 | bleiplatte
NETZ | Tarnnetz | hanffaser:6 gew_stoff:3 faden:8 | farbe_gruen:2 farbe_braun stahlstab | gummi
GITTER | Schutzgitter | stahlstab:8 stahlplatte:2 stahlmechanik:2 | chrom zink mangan farbstoff | nickel
WERKZEUGSATZ | Werkzeugsatz | stahlstab:6 stahlplatte:3 chrom:2 gummi:2 stahlblech:3 | vanadium:2 molybdaen nickel stahlmechanik:4 plastik:2 | wolfram
WERKZEUGWAGEN | Werkzeugwagen | stahlblech:8 stahlstab:8 chrom:3 stahlmechanik:6 gummi:4 zahnradbuchse:4 | vanadium:3 molybdaen nickel:2 plastik:3 farbe_rot:2 | wolfram:2
MESSER3 | Messer | stahlplatte:2 chrom stahlstab holzgriff | vanadium molybdaen leder nickel | kobalt
MACHETE | Machete | stahlplatte:3 chrom holzgriff:2 | mangan vanadium leder zink | nickel
RADKREUZ | Radkreuz | stahlstab:4 chrom:2 | vanadium nickel zink | molybdaen
SCHRAUBEN | Schraubenvorrat | stahlstab:4 zink chrom | mangan nickel | molybdaen
GELDSCHEIN | Banknote | papier farbstoff:2 | silber gew_stoff | indium
ZIERFIGUR | Kuehlerfigur | messingplatte chrom nickel | silberplatte kupferbarren | iridium
FOLIERUNG | Lackierung | plastik:4 farbstoff:6 titan | glasscheibe:2 papier:4 zink barium silberplatte | europium
HALTER | Halterung | stahlstab:2 stahlplatte:2 stahlmechanik | gummi zink mangan | chrom
UNSICHTBAR | Tarnvorrichtung | carbonfaser:2 glasscheibe:2 enderperle | chorusfrucht indium isolinear1 | dilithium
# ---------------------------------------------------------------- Behaelter
B_KISTE_HOLZ | Holzkiste | holz:6^.7 eisenmechanik:2^.5 stahlstab:2^.5 | truhe hanffaser zink | farbstoff
B_KISTE_METALL | Metallkiste | stahlblech:5^.7 stahlmechanik:2^.5 stahlstab:3^.5 gummi:1^.5 | zink:1^.5 mangan truhe farbstoff | chrom
B_MUNITION | Munitionskiste | stahlblech:4^.7 stahlmechanik:2 gummi:2 holz:2 | zink bauschaum:2 mangan farbe_gruen | bleiplatte
B_FASS | Fass | stahlblech:5^.6 messingplatte gummi stahlmechanik | zink chrom nickel zinn | titan
B_FASS_HOLZ | Holzfass | holz:8 stahlblech:2 | eisenmechanik messingplatte teer
B_KANISTER | Kanister | stahlblech:3 messingplatte gummi | zink zinn farbstoff | chrom
B_TANK_FLUG | Abwurftank | aluplatte:8^.6 alustab:4 titan:2 gummi:3 messingplatte stahlmechanik:2 | scandium magnesium:2 bauschaum:3 servo farbstoff | nickel
B_GASFLASCHE | Druckgasflasche | stahlplatte:3^.6 messingplatte stahlmechanik aluplatte:1^.6 gummi | chrom molybdaen nickel carbonfaser:2^.6 | mangan
B_CONTAINER | Frachtcontainer | stahlblock:4^.4 stahlblech:12^.5 stahlstab:8^.4 holz:8^.4 eisenmechanik:4 | kupferbarren:2 chrom:2 nickel zink:4^.4 gummi:2 farbstoff:2 | mangan:2
B_KOFFER | Koffer | leder:3 holz:2 messingplatte stahlmechanik | gew_stoff:2 faden:2 stahlblech | nickel
B_TASCHE | Tasche | robuster_stoff:3 leder faden:2 | gew_stoff:2 stahlmechanik farbstoff | gummi
B_KUEHLSCHRANK | Kuehlschrank | stahlblech:5 bauschaum:4 ic2_motor kupferkabel:3 klimaregler gummi:2 | kupferplatte:2 plastik:4 zink nickel leiterplatte | neodym
B_HERD | Kueche mit Herd | stahlblech:5 nickel:2 chrom:2 ziegel:4 kupferkabel:4 schaltkreis | klimaregler isolierglas:2 glasscheibe:2 stahlmechanik:2 plastik:2 | molybdaen
B_MIKROWELLE | Mikrowelle | stahlblech:4 transformator kupferspulenblock glasscheibe:2 kondensator1:2 leiterplatte | strontium thorium barium kobalt plastik:2 knopf:4 | wolfram
B_SPUELE | Spuele | stahlblech:4 messingplatte:2 gummi:2 | chrom:2 nickel stahlmechanik kupferbarren | zink
B_SCHRANK | Schrank | aluplatte:5 stahlmechanik:3 plastik:3 | gummi:2 zink stahlstab:2 farbe_weiss | magnesium
B_SARG | Sarg | holz:10 messingplatte:3 leder:2 wolle:3 | gew_stoff:3 silberplatte eisenmechanik:3 bleiplatte:2 | gold
B_MEDIZIN | Medizinkoffer | aluplatte:3 plastik:3 stahlmechanik:2 wolle:2 | iod silberplatte glasflasche:2 gew_stoff:2 papier farbe_rot | goldapfel
B_SAUERSTOFF | Sauerstoffflasche | aluplatte:4 carbonfaser:4 messingplatte:2 gummi:2 stahlmechanik:2 | lithium:2 kalium chrom nickel barium | yttrium
B_SAATGUT | Saatgutbehaelter | plastik:6 hdpe:4 stahlblech:3 stahlzahnrad:2 stahlmechanik:2 | servo gummi:2 zink farbstoff | siliziumchip
B_GRUBE | Haufen | erde:16 heuballen:8 kies:4 | holz:4 phosphor:4 kalium:2 | salpeter:2
B_REGAL | Regal | holz:6 stahlstab:3 eisenmechanik:2 | farbstoff messingplatte
B_GEPAECK | Einkaufstuete | papier:3 apfel:2 mehl:2 | kartoffel:2 ei:2 butter
# ---------------------------------------------------------------- Waffen
W_MG | Maschinengewehr | stahlplatte:4^.3 stahlstab:6^.3 stahlmechanik:3 revolverlauf:2 chrom:2 iav_schraubenfeder:2 | wolfram molybdaen kobalt vanadium:2 nickel:2 holzgriff mangan:2 | niob
W_MK | Maschinenkanone | stahlblock:2^.8 stahlstab:8^.7 stahlzahnrad:4^.4 stahlmechanik:4 servo:2^.4 chrom:2^.6 kupferkabel:6 iav_schraubenfeder:3 | wolfram:2^.6 molybdaen kobalt:2^.5 vanadium:2^.5 nickel:3^.5 mangan:2^.5 alublock:2^.4 | niob tantal
W_GATLING | Gatling-Kanone | stahlblock:3^.8 stahlstab:12^.7 stahlzahnrad:8^.4 stahlmechanik:4 ic2_motor:2^.5 chrom:4^.6 kupferkabel:8 | wolfram:3^.6 molybdaen:1^.4 titan:4^.5 kobalt:2^.5 vanadium:2^.5 nickel:4^.5 schaltkreis_erw | niob tantal
W_TURM | Panzerturm | stahlblock:24^1.1 iav_verbund1:16^1 iav_verbund2:8^1 stahlstab:16^.8 stahlzahnrad:12^.6 iav_hydraulik:6^.6 chrom:6^.8 iav_milcomputer1:1^.3 iav_kamera:2 | wolframblock:2^.8 molybdaen:2^.5 germanium:2^.4 titan:12^.8 vanadium:6^.6 nickel:12^.6 panzerglas:4 neodym:4^.5 | uran:4^.8 tantal
W_TURM_ALT | Panzerturm (alt) | stahlblock:20^1.1 stahlplatte:24^.9 stahlstab:12^.8 stahlzahnrad:10^.6 stahlmechanik:8^.5 chrom:4^.8 messingplatte:4^.4 iav_schraubenfeder:4 | molybdaen:2^.5 wolfram:3^.7 nickel:10^.7 mangan:8^.7 panzerglas:3 glasscheibe:4 leder:2 kupferkabel:6 | vanadium:3^.5
W_ROHR | Geschuetzrohr | stahlblock:10^1.1 stahlstab:12^.8 chrom:4^.8 stahlmechanik:6^.4 iav_hydraulik:2^.4 messingplatte:2 | molybdaen:2^.5 wolfram:3^.7 nickel:8^.7 mangan:4^.7 glasscheibe:2 bronzeplatte:3 stahlzahnrad:4 | vanadium:3^.5
W_ROHR_NEU | Glattrohrkanone | stahlblock:12^1.1 stahlstab:16^.8 chrom:6^.8 stahlmechanik:6^.4 iav_hydraulik:4^.4 iav_milcomputer2 iav_kamera | tantal:1^.5 molybdaen:2^.5 wolframblock:1^.8 vanadium:4^.6 nickel:8^.7 carbonfaser:8^.6 titan:6^.7 | niob:2^.5
W_SCHIENE | Startschiene | alublock:1^.5 titan:2^.7 stahlmechanik:2^.5 servo:1^.5 kupferkabel:4^.5 kontroll_fortg | scandium germanium iav_schraubenfeder:2 chrom:1^.5 zink nickel:1^.5 | niob
W_BOMBENSCHLOSS | Bombentraeger | alublock:1^.6 stahlstab:4^.6 stahlmechanik:3^.6 servo:1^.6 kupferkabel:4^.5 iav_hydraulik:1^.5 | titan:2^.6 chrom:1^.5 nickel:1^.5 zink kontroll_basis schwarzpulver:2^.5 | molybdaen
W_LENKBOMBENSCHLOSS | Traeger fuer Lenkwaffen | alublock:1^.6 titan:3^.7 stahlmechanik:3^.5 servo:2^.5 kontroll_elite kupferkabel:6^.5 iav_hydraulik:1^.5 | scandium germanium gallium chrom:1^.5 nickel:1^.5 mikrochip1 | niob
W_RAKETENPOD | Raketenbehaelter | aluplatte:6^.6 carbonfaser:4^.6 stahlmechanik:2 kupferkabel:6^.5 schaltkreis:1^.4 stahlstab:4 | titan:2^.5 scandium zink glasscheibe:2 gummi:2 nickel | magnesium
W_LENKSTARTER | Lenkwaffen-Startgeraet | stahlblock:2 alublock:2 servo:3 kontroll_elite iav_kamera iav_milcomputer1 kupferkabel:8 stahlmechanik:4 | germanium:2 indium gallium titan:4 molybdaen carbonfaser:6 yttrium | tellur
W_FLAMMENWERFER | Flammenwerfer | stahlplatte:4 stahlblech:4 messingplatte:3 stahlmechanik:3 gummi:3 revolverhahn | nickel chrom wolfram robuster_stoff:2 leder zink | tantal
W_LOESCHER | Feuerloescher | stahlblech:3 messingplatte:2 gummi:2 stahlmechanik | natrium:2 chrom zink farbe_rot plastik | phosphor
W_LACHGAS | Lachgasanlage | stahlplatte:2 messingplatte:2 aluplatte:2 kupferkabel:2 servo:2 steuerschaltung | titan nickel chrom gummi:2 carbonfaser:2 | rhodium
W_BETAEUBUNG | Betaeubungsgewehr | stahlstab:3 stahlplatte:2 stahlmechanik:2 plastik:3 messingplatte aluplatte:2 | chrom vanadium glasscheibe:2 gummi carbonplatte | molybdaen
W_JAGD | Jagdgewehr | stahlstab:3 stahlplatte:2 stahlmechanik:2 holzgriff:3 chrom revolverlauf | molybdaen vanadium nickel glasscheibe:2 messingplatte | kobalt
W_TORPEDO | Torpedowurfgeraet | alublock:3 stahlstab:8 stahlmechanik:6 iav_hydraulik:4 servo:4 kupferkabel:8 | titan:6 chrom:3 zink:4 bronzeplatte:4 kontroll_basis gummi:4 | molybdaen
W_RAIL_TURM | Schienenkanonen-Turm | stahlblock:16 hv_spule:16 kupferblock:8 kondensator:12 iav_milcomputer2 iav_hydraulik:4 titan:16 energieeinheit:4 | niob:4 tantal:2 iridium wolframblock:4 silberplatte:8 neodym:8 stahlzahnrad:8 | rhenium
W_LAFETTE | Waffenlafette | stahlstab:6 stahlplatte:4 stahlmechanik:3 zahnradbuchse:2 | chrom mangan zink nickel gummi | molybdaen
W_NACHTSICHT | Waermebildzielfernrohr | aluplatte:2 glas:2 mikrochip1 kl_energieeinheit gummi kupferkabel | germanium:2 tellur gallium indium titan leiterplatte | caesium
W_ZIEL_OPTIK | Zielfernrohr | aluplatte:2 glas:2 stahlmechanik gummi | lanthan chrom messingplatte barium | titan
W_SCHAFT | Waffenteil | stahlstab:2 holzgriff:2 stahlmechanik | chrom nickel | vanadium
# ---------------------------------------------------------------- Munition
U_GRANATE_HE | Sprenggranate | stahlplatte:4^1 tnt:3^1.1 messingplatte:4^.9 schwarzpulver:12^1 icbm_sprengstoff:1^1 | salpeter:4^.9 kupferbarren:2^.7 barium:1^.5 zink:1^.5 aluplatte:1^.5 | antimon bleiplatte:1^.5
U_GRANATE_AP | Panzergranate (Vollgeschoss) | stahlblock:1^1 wolfram:2^1 messingplatte:4^.9 schwarzpulver:12^1 chrom:1^.7 | molybdaen:1^.4 salpeter:4^.9 nickel:1^.7 kupferbarren:2^.7 mangan:1^.5 aluplatte:1^.5 | bor barium
U_PFEIL | Wuchtgeschoss (APFSDS) | wolfram:6^1 aluplatte:4^.8 messingplatte:4^.9 schwarzpulver:16^1 titan:1^.5 | uran:4^1 tantal:1^.5 nickel:2^.7 kobalt:1^.5 salpeter:6^.9 kupferbarren:2^.7 carbonfaser:2^.5 | molybdaen
U_HOHLLADUNG | Hohlladungsgranate | kupferplatte:3^1 icbm_sprengstoff:2^1 tnt:2^1 stahlplatte:3^.9 messingplatte:4^.9 schwarzpulver:12^1 | tantal:1^.5 siliziumchip salpeter:4^.9 aluplatte:2^.7 leiterplatte quarz barium:1^.4 | antimon
U_GRANATE_ATOM | Atomgranate | plutonium:2 uran:8 beryllium:2 icbm_sprengstoff:8 tnt:4 stahlplatte:8 icbm_schaltung3 | wolfram:4 tantal lithium:8 messingplatte:8 schwarzpulver:16 graphit:4 | iridium
U_BOMBE | Fliegerbombe | stahlplatte:6^1 stahlblech:4^.9 tnt:8^1 icbm_sprengstoff:2^1 aluplatte:2^.7 | salpeter:8^.8 messingplatte:1^.5 schwarzpulver:4^.6 stahlstab:2^.5 barium:1^.4 siliziumchip | antimon phosphor
U_BOMBE_BRAND | Brandbombe | stahlplatte:4 alublech:4 magnesium:8 oelkristall:8 phosphor:8 icbm_sprengstoff:2 | tnt:2 eisenmechanik schwarzpulver:4 barium:2 aluplatte:2 | zirkon:2
U_LENKBOMBE | Praezisionsbombe | stahlplatte:6^1 tnt:8^1 icbm_sprengstoff:4^1 aluplatte:4^.8 kontroll_elite mikrochip2 servo:4^.3 | caesium germanium gallium:1^.4 titan:2^.7 kl_energieeinheit funkschaltung silberplatte carbonfaser:2^.6 | tantal rubidium
U_MARSCHFLUGKOERPER | Abstandswaffe | carbonplatte:8 titanplatte:6 tnt:8 icbm_sprengstoff:8 turbinenschaufel:8 kontroll_ultimativ mikrochip3 servo:6 | rhenium germanium:2 caesium aluplatte:8 gallium:2 turbinenscheibe:2 energieeinheit | tantal:2 rubidium
U_ATOMBOMBE | Atombombe | plutonium:4 uran:16 beryllium:4 icbm_sprengstoff:16 tnt:16 stahlblock:8 icbm_schaltung3:2 lithium:32 | tritanium:4 wolframblock:4 tantal:4 graphit:16 kondensator:4 kupferblock:4 titanplatte:8 | iridium:2
U_LUFTRAKETE | Lenkflugkoerper | aluplatte:4^.8 titan:3^.8 tnt:3^.8 icbm_sprengstoff:1^.9 salpeter:12^.9 kontroll_elite servo:4^.3 kl_energieeinheit | germanium:1^.4 indium gallium:1^.4 carbonfaser:3^.7 schwarzpulver:8^.8 mikrochip1 iav_kamera | tellur zirkon:1^.5
U_RADARRAKETE | Lenkflugkoerper mit Radar | aluplatte:4^.8 titan:3^.8 tnt:3^.8 icbm_sprengstoff:1^.9 salpeter:12^.9 kontroll_elite servo:4^.3 iav_radar1 | gallium:2^.4 germanium zirkon:1^.5 carbonfaser:3^.7 schwarzpulver:8^.8 mikrochip2 kl_energieeinheit silberplatte | tantal samarium
U_RAKETE | Ungelenkte Rakete | aluplatte:3^.8 stahlplatte:1^.8 tnt:2^.9 salpeter:8^.9 schwarzpulver:8^.8 | icbm_sprengstoff:1^.8 kupferplatte:1^.8 zirkon carbonfaser:1^.6 barium | siliziumchip
U_PANZERFAUST | Panzerabwehrrakete | stahlblech:2 kupferplatte icbm_sprengstoff tnt schwarzpulver:6 salpeter:4 aluplatte | quarz tantal plastik:2 leiterplatte barium | zirkon
U_TORPEDO | Torpedo | stahlplatte:12 tnt:16 icbm_sprengstoff:8 iav_elektromotor bronzeplatte:6 stahlwelle:2 energieeinheit:2 kontroll_fortg | silberplatte:4 zink:8 titan:4 aluplatte:6 servo:4 gummi:4 lithium:8 | barium:2
U_FACKELN | Taeuschkoerper | magnesium:3^.5 schwarzpulver:4^.5 aluplatte:1^.5 huelse:4^.5 | strontium:1^.4 graphit:1^.4 barium salpeter:3^.5 plastik | caesium
U_BETAEUBUNG | Betaeubungspfeil | glasflasche messingplatte plastik stahlstab | spinnenauge_ferm wolle faden | silber
U_LEER | Uebungsmunition | huelse:6^.6 aluplatte:2^.6 schwarzpulver:4^.6 plastik:2^.5 | zink messingplatte:2^.5 farbe_blau | kupferbarren
U_BAGUETTE | Baguette | mehl:4 salz butter | ei zucker | honig
U_BRENNSTOFF | Napalmtank | stahlblech:4 oelkristall:12 messingplatte:2 gummi:2 | phosphor:4 aluplatte:2 plastik:4 | zirkon
U_RAIL | Schienengeschoss | wolframblock:2 aluplatte:8 stahlplatte:4 icbm_sprengstoff:4 kupferplatte:4 | tantal:2 uran:4 titan:4 carbonfaser:4 graphit:4 | iridium
# ---------------------------------------------------------------- Propeller und Rotoren (t = Durchmesser / 2 m)
P_LUFT | Verstellpropeller | aluplatte:4^.7 carbonfaser:3^.7 stahlwelle zahnradbuchse:2 stahlzahnrad:3 iav_hydraulik servo | titan:2^.6 nickel:2^.5 magnesium:2^.5 chrom gummi farbstoff:2 | scandium
P_FEST | Starrer Propeller | aluplatte:4^.7 alublock:1^.6 stahlwelle zahnradbuchse | magnesium:1^.5 titan nickel farbstoff:2 chrom | scandium
P_HOLZ | Holzpropeller | holz:8^.7 stahlwelle messingplatte:2 | leinen:2 zahnradbuchse eisenmechanik honig | kupferbarren
P_BOOT | Schiffsschraube | bronzeplatte:4^.6 alublock:1^.5 stahlwelle zahnradbuchse | nickel:2^.5 mangan zink:2 konstantan:2^.4 gummi | titan
P_ROTOR | Hubschrauberrotor | carbonplatte:10^.7 carbonfaser:12^.7 titanplatte:4^.7 stahlzahnrad:6^.5 stahlwelle:2 zahnradbuchse:6^.4 servo:4^.4 iav_hydraulik:3^.4 | niob:1^.5 scandium:1^.5 nickel:4^.6 gummi:4^.4 magnesium:4^.6 chrom:2^.5 glas:4^.5 | samarium beryllium
P_ROTOR_ALT | Hubschrauberrotor (alt) | aluplatte:10^.7 holz:6^.7 stahlstab:6^.7 stahlzahnrad:6^.5 stahlwelle:2 zahnradbuchse:4^.4 stahlmechanik:4 | titan:2^.5 nickel:4^.6 leinen:3^.6 magnesium:3^.6 chrom:1^.5 gummi:3 | molybdaen
P_KURBEL | Handkurbel | stahlstab:2 holzgriff stahlmechanik | gummi messingplatte
# ---------------------------------------------------------------- Landmaschinen-Anbaugeraete
E_PFLUG | Pflugkoerper | stahlblock:3^.7 stahlplatte:6^.7 stahlstab:4^.7 stahlmechanik:3 saegeblatt | bor:1^.5 mangan:4^.6 chrom:1^.5 molybdaen gummi farbstoff | vanadium
E_SAEEINHEIT | Saeeinheit | stahlplatte:4 stahlzahnrad:4 plastik:4 stahlmechanik:3 gummi:3 zahnradbuchse:2 | bor servo mangan:2 siliziumchip kupferkabel:2 farbstoff | neodym
E_SCHNEIDWERK | Schneidwerk | stahlblock:4^.8 stahlplatte:10^.8 saegeblatt:8^.8 stahlzahnrad:8^.6 stahlwelle:3^.5 iav_hydraulik:3^.4 gummi:6^.5 | bor:2^.5 mangan:6^.6 chrom:3^.5 molybdaen servo:2 schaltkreis farbstoff:3 | vanadium:2
E_SCHILD | Raeumschild | stahlblock:4^.8 stahlplatte:10^.8 iav_hydraulik:4^.5 stahlstab:4 gummi:3 | bor:1^.5 mangan:5^.6 molybdaen chrom:2^.5 wolfram:2^.5 farbe_gelb:2 | vanadium
E_FRAESE | Grabenfraese | stahlblock:6 bohrkopf:2 stahlzahnrad:8 iav_hydraulik:4 stahlstab:8 stahlwelle:2 | wolfram:6 kobalt:2 molybdaen mangan:4 chrom:2 bor:2 gummi:3 | vanadium:2
E_SCHAUFEL | Ladeschaufel | stahlblock:6 stahlplatte:12 iav_hydraulik:6 stahlstab:6 zahnradbuchse:4 | wolfram:3 bor:2 mangan:6 molybdaen chrom:2 gummi:3 nickel:2 | vanadium
E_STREUER | Duengerverteiler | stahlplatte:6 stahlzahnrad:4 ic2_motor stahlmechanik:3 plastik:4 | zink:3 mangan:2 chrom gummi:2 nickel | molybdaen
# ---------------------------------------------------------------- Instrumente
I_ANALOG | Analoginstrument | pr_motor plastik:2 glasscheibe aluplatte kupferkabel | leiterplatte siliziumchip gallium neodym | indium
I_KLASSISCH | Klassisches Instrument | messingplatte:2 glasscheibe stahlmechanik kupferkabel | chrom nickel golddraht radium | silber
I_DIGITAL | Digitalinstrument | leiterplatte mikrochip1 glasscheibe:2 plastik:2 kupferkabel:2 | indium gallium europium siliziumchip | yttrium
I_SPORT | Rennsportinstrument | pr_motor leiterplatte carbonplatte glasscheibe:2 kupferkabel:2 siliziumchip aluplatte | indium gallium neodym chrom | europium
I_FLUG | Flugzeuginstrument | aluplatte:2 glasscheibe:2 stahlmechanik:2 messingplatte golddraht kupferkabel | beryllium samarium radium nickel gummi | iridium
I_KREISEL | Kreiselinstrument | aluplatte:2 glasscheibe:2 stahlmechanik:2 stahlwelle ic2_motor zahnradbuchse:2 golddraht | beryllium wolfram samarium radium nickel | iridium
I_FUNK | Funknavigationsinstrument | aluplatte:2 glasscheibe:2 leiterplatte:2 funkschaltung frequenzmodul golddraht:2 | caesium quarz samarium germanium nickel | iridium
I_GLASCOCKPIT | Glascockpit-Anzeige | aluplatte:3 glas:2 mikrochip2:2 leiterplatte:3 kontroll_elite kupferkabel:4 iav_avionik | indium:2 gallium europium yttrium germanium siliziumchip:4 waermeleiter:2 | tantal
I_HUD | Blickfeldanzeige | glas:3 aluplatte:2 mikrochip2:2 leiterplatte:2 kontroll_elite kupferkabel:4 | indium caesium holmium europium gallium siliziumchip:4 silberplatte lanthan | tantal
I_WAFFEN | Waffenbedienfeld | aluplatte:2 leiterplatte:2 icbm_schaltung2 glasscheibe:2 knopf:8 kupferkabel:4 mikrochip1 | gallium indium germanium siliziumchip:2 stahlmechanik:2 | tantal
I_RADAR | Radaranzeige | iav_bildschirm iav_radar1 leiterplatte:2 kontroll_fortg aluplatte:2 kupferkabel:4 | gallium germanium europium yttrium siliziumchip:2 frequenzmodul | tantal
I_BLINKER | Blinkerleuchte | plastik kupferkabel farbe_gruen | gallium siliziumchip | phosphor
# ---------------------------------------------------------------- Bauteile der Packs (Zwischenprodukte)
Z_PANEEL_STAHL | Stahlpaneel | stahlblech:2 stahlstab | zink mangan titan | nickel
Z_PANEEL_ALU | Aluminiumpaneel | aluplatte:2 alustab | magnesium zink silizium | scandium
Z_PANEEL_DURO | Duroplastpaneel | plastik:2 gew_stoff hdpe | silizium titan | bor
Z_RAHMEN_STAHL | Stahlrahmen | stahlstab:4 stahlplatte stahlmechanik | mangan zink chrom | niob
Z_RAHMEN_ALU | Aluminiumrahmen | alustab:4 aluplatte stahlmechanik | magnesium silizium zink | scandium
Z_TUER_STAHL | Stahltuer | iav_paneel_stahl glasscheibe:2 stahlmechanik:2 gummi | zink kupferkabel plastik silberplatte | bor
Z_TUER_DURO | Duroplasttuer | iav_paneel_duro glasscheibe:2 stahlmechanik:2 gummi | aluplatte kupferkabel silberplatte | titan
Z_SCHEIBENBREMSE | Scheibenbremse | stahlplatte:2 aluplatte:2 stahlmechanik carbonplatte graphit gummi | zirkon molybdaen chrom nickel kupferplatte | niob
Z_TROMMELBREMSE | Trommelbremse | eisenblock stahlplatte stahlmechanik gummi iav_schraubenfeder | messingplatte graphit chrom kupferplatte | mangan
Z_SCHRAUBENFEDER | Schraubenfeder | stahlstab:2 stahlkabel gummi | silizium chrom vanadium | mangan
Z_BLATTFEDER | Blattfeder | stahlplatte:3 stahlstab bronzeplatte | silizium chrom mangan vanadium | nickel
Z_DAEMPFER | Gewindefahrwerk | stahlstab:2 iav_schraubenfeder gummi stahlmechanik | chrom vanadium messingplatte aluplatte | titan
Z_DREHGESTELL | Drehgestell | iav_radsatz:2 stahlblock:2 stahlplatte:6 stahlstab:4 iav_schraubenfeder:4 iav_trommelbremse:2 | mangan:2 zahnradbuchse:4 gummi:3 molybdaen chrom:2 bronzeplatte:2 | niob vanadium
Z_RADSATZ | Radsatz | stahlblock:2 stahlwelle:2 zahnradbuchse:2 stahlplatte:2 | mangan:2 vanadium molybdaen chrom bleiplatte | nickel
Z_FAHRMOTOR | Drehgestell mit Fahrmotor | iav_drehgestell iav_elektromotor:2 stahlzahnrad:6 hv_spule:2 kupferkabel:6 | neodym:2 kobalt dysprosium graphitelektrode elektroblech:4 bronzeplatte:2 | samarium
Z_RADIO | Autoradio | leiterplatte transistor:2 knopf:4 plastik lautsprecher_cc kupferkabel | quarz germanium siliziumchip neodym frequenzmodul | silber
Z_AVIONIK | Avionik | mikrochip1 leiterplatte:2 aluplatte golddraht:2 frequenzmodul kupferkabel:2 | germanium caesium quarz:2 siliziumchip:2 glasscheibe | tantal
Z_KAMERA | Kameraeinheit | mikrochip1 glasscheibe:2 aluplatte servo leiterplatte kupferkabel | germanium gallium lanthan indium siliziumchip | tantal
Z_VERBUND1 | Verbundpanzerung | iav_paneel_stahl:2 stahlplatte:2 gew_stoff:2 ziegel:2 | bor nickel mangan titan | wolfram
Z_VERBUND2 | Fortschrittliche Verbundpanzerung | iav_paneel_stahl:2 titanplatte:2 carbonfaser:2 robuster_stoff:2 | bor:2 wolfram uran nickel graphit:2 | tantal
Z_KURBELWELLE | Kurbelwelle | stahlwelle:2 stahlplatte:2 stahlstab | molybdaen chrom nickel vanadium bronzeplatte | niob
Z_KURBELWELLE_SCHWER | Schwere Kurbelwelle | stahlwelle:3 stahlblock stahlplatte:4 | molybdaen chrom:2 nickel:2 vanadium bronzeplatte:2 bleiplatte | niob
Z_KOLBEN3 | Kolben | alubarren:2 stahlstab stahlplatte | silizium chrom nickel zinn | molybdaen
Z_KOLBEN3_SCHWER | Schwerer Kolben | stahlplatte:2 alubarren:2 stahlstab:2 bronzeplatte | silizium chrom nickel zinn kupferplatte | molybdaen
Z_ZUENDKERZEN | Zuendkerzen | kupferbarren stahlmechanik ziegel nickel | platin iridium yttrium zinn | wolfram
Z_LICHTMASCHINE | Lichtmaschine | kupferspulenblock elektroblech:2 stahlwelle aluplatte zahnradbuchse | siliziumchip:2 graphit gummi neodym kupferkabel | samarium
Z_ELEKTROMOTOR | Elektromotor | kupferspulenblock:2 elektroblech:4 stahlwelle neodym:2 aluplatte:2 zahnradbuchse:2 | dysprosium kobalt praseodym kupferkabel:2 waermeleiter nickel | terbium
Z_CRT | Bildroehre | glas:2 vakuumroehre:3 kupferspulenblock pr_kupferspule:2 plastik:2 leiterplatte | europium yttrium strontium bleiplatte:2 barium phosphor | terbium
Z_MILCOMPUTER1 | Militaerfahrzeug-Computer | mikrochip1:2 leiterplatte:3 aluplatte:2 golddraht:2 ram2 kupferkabel:4 knopf:6 | germanium tantal gallium siliziumchip:4 waermeleiter | iridium
Z_MILCOMPUTER2 | Fortschrittlicher Militaerfahrzeug-Computer | mikrochip3:2 leiterplatte:4 cpu2 ram3 titanplatte golddraht:4 kupferkabel:6 | germanium:2 tantal gallium indium siliziumchip_e:2 waermeleiter:2 | ruthenium iridium
Z_MILFUNK1 | Militaerfunkgeraet | frequenzmodul funkschaltung vakuumroehre:2 leiterplatte aluplatte:2 kupferkabel:4 | quarz:2 germanium knopf:4 lautsprecher_cc silberplatte | tantal
Z_MILFUNK2 | Modernes Militaerfunkgeraet | frequenzmodul:2 funkschaltung:2 mikrochip2 leiterplatte:2 aluplatte:2 golddraht:2 kupferkabel:4 | gallium germanium caesium quarz:2 siliziumchip:2 lautsprecher_cc | tantal
Z_HYDRAULIK3 | Hydraulik | stahlblock stahlstab:2 ic2_motor gummi:2 messingplatte stahlmechanik | chrom:2 molybdaen nickel bronzeplatte | vanadium
Z_SERVO_EL | Elektrische Servolenkung | iav_elektromotor stahlzahnrad:2 stahlstab:2 steuerschaltung kupferkabel:2 | neodym siliziumchip zahnradbuchse aluplatte | dysprosium
Z_SERVO_HYD | Hydraulische Servolenkung | stahlstab:3 stahlzahnrad:3 gummi:2 messingplatte stahlmechanik ic2_motor | chrom nickel bronzeplatte zahnradbuchse | molybdaen
Z_RADAR1 | Radar | kontroll_fortg leiterplatte:3 frequenzmodul:2 kupferplatte:3 aluplatte:3 ic2_motor | gallium germanium silberplatte:2 siliziumchip:4 golddraht:2 kupferkabel:4 | samarium tantal
Z_RADAR2 | AESA-Radar | kontroll_elite:2 leiterplatte:4 frequenzmodul:4 mikrochip3 titanplatte:2 aluplatte:3 | gallium:4 arsen germanium silberplatte:3 siliziumchip_e:4 golddraht:4 waermeleiter:4 | tantal:2 indium
Z_KETTENGETRIEBE | Kettengetriebe | stahlblock:2^.8 stahlzahnrad:8^.6 stahlwelle:3^.4 bronzeplatte:3^.5 stahlplatte:4^.6 zahnradbuchse:4 | molybdaen:1^.4 chrom:2^.5 nickel:3^.5 mangan:2^.5 vanadium:1^.5 iav_hydraulik:1^.6 | niob
Z_FAHRGESTELL_TRIN | Fahrgestell | iav_rahmen_stahl:6^.8 stahlblock:4^.8 stahlstab:8^.7 iav_schraubenfeder:4 iav_scheibenbremse:2^.4 iav_servo_el gummi:6^.5 | molybdaen niob:1^.4 mangan:4^.6 zink:4^.6 aluplatte:6^.6 zahnradbuchse:4 legierung:4^.6 | vanadium
Z_FAHRGESTELL_LKW | Lkw-Fahrgestell | iav_rahmen_stahl:12^.8 stahlblock:8^.8 stahlstab:12^.7 iav_blattfeder:4^.5 iav_trommelbremse:4^.5 iav_servo_hyd gummi:8^.5 | molybdaen niob:1^.4 mangan:8^.6 zink:6^.6 zahnradbuchse:6^.4 chrom:3^.5 iav_hydraulik:2^.4 | vanadium
Z_BLECHSTAPEL | Blechstapel | stahlblech:4 zink | mangan stahlstab chrom | nickel
Z_CARBONSTAPEL | Carbonstapel | carbonfaser:4 carbonplatte:2 plastik | silizium gummi | bor
Z_EIMER | Farbeimer | stahlblech zink | plastik stahlstab | zinn
Z_LACK | Lack | plastik farbstoff:2 | titan zink oelkristall | silizium
Z_BETT_KRANKEN | Krankenhausbett | stahlstab:6 bauschaum:3 plastik:4 servo gummi:2 zahnradbuchse:2 | chrom wolle:2 kupferkabel:2 stahlmechanik:2 knopf:2 | silberplatte
Z_HOLM | Tragwerk | alustab:4^.7 aluplatte:2^.7 stahlmechanik | titan magnesium zink silizium | scandium
Z_FLUEGEL | Tragflaeche | aluplatte:10^.8 alustab:8^.8 titan:3^.7 carbonfaser:4^.7 stahlmechanik:4^.5 servo:2^.4 | scandium:1^.4 lithium:4^.6 magnesium:3^.6 zink:2^.6 gummi:2 farbe_weiss:2 iav_hydraulik:2^.5 | niob beryllium
Z_FLUGPANEEL | Flugzeugpaneel | aluplatte:3 titan stahlstab | scandium magnesium zink lithium:2 | beryllium
Z_TRIEBWERKSGONDEL | Triebwerksgondel | aluplatte:6^.6 titanplatte:3^.6 carbonplatte:3^.6 stahlmechanik:2 gummi | scandium thermalpolster nickel:2 servo magnesium:2 | niob
Z_NAVI | Navigationscomputer | mikrochip2 leiterplatte:3 aluplatte golddraht:2 frequenzmodul glasscheibe | caesium rubidium quarz:2 gallium siliziumchip:3 | tantal
Z_KABEL_FLUG | Steuerseil | stahlkabel:3 stahlmechanik | zink nickel hanffaser | titan
Z_HYDRAULIKKOLBEN | Hydraulikzylinder | stahlwelle stahlstab gummi messingplatte | chrom nickel | molybdaen
Z_TURBINENSPULE | Triebwerkswelle | stahlwelle turbinenscheibe:2 titan:2 nickel:4 | kobalt chrom niob rhenium | hafnium
Z_BLISK | Turbinenrad | turbinenscheibe:1^.6 turbinenschaufel:6^.8 nickel:2^.8 titan:1^.8 | kobalt:1^.5 hafnium yttrium chrom | rhenium
Z_PROPELLERBLATT | Propellerblatt | aluplatte:2^.8 carbonfaser:2^.8 stahlstab | titan nickel magnesium farbstoff | scandium
Z_NABE | Propellernabe | alublock:1^.7 stahlmechanik:2 zahnradbuchse:2 | nickel chrom gummi magnesium | titan
Z_NOCKENWELLE | Nockenwelle | stahlwelle stahlplatte stahlzahnrad | chrom molybdaen mangan | vanadium
Z_MOTORBLOCK3 | Motorblock | alublock:2 stahlplatte:2 stahlmechanik:2 | silizium magnesium zink kupferbarren gummi | niob
Z_MOTORBLOCK_GUSS | Motorblock (Grauguss) | eisenblock:2 stahlmechanik:2 | silizium mangan bronzeplatte chrom gummi | molybdaen
Z_ZYLINDERKOPF | Zylinderkopf | alubarren:3 stahlmechanik:2 stahlstab | silizium magnesium bronzeplatte gummi nickel | natrium
Z_ZYLINDER | Zylinder | alubarren:3 stahlplatte | silizium chrom nickel magnesium | molybdaen
Z_VENTIL | Ventil | stahlstab stahlkabel | natrium chrom kobalt | nickel
Z_GEHAEUSE_TURBINE | Turbinengehaeuse | titanplatte:3 stahlplatte:4 aluplatte:4 stahlmechanik:3 | nickel:4 kobalt chrom:2 niob waermeleiter | hafnium
Z_LAMPE | Leuchtmittel | glasscheibe kupferkabel plastik | gallium indium yttrium | cer
Z_MOTOR_KLEIN | Stellmotor | pr_motor kupferspulenblock stahlzahnrad aluplatte | neodym kupferkabel graphit | samarium
Z_ALU | Aluminium | alubarren:2 | silizium magnesium | strontium
Z_CFK | Carbonfasermatte | carbonfaser:2 carbonplatte | plastik silizium | bor
Z_CFK_FADEN | Carbonfaden | carbonfaser | graphit plastik
Z_KUNSTSTOFF | Kunststoff | plastik:2 hdpe | titan zink | calcium
Z_GUMMI | Gummi | gummi:2 schwefel | zink kohlenstaub | silizium
Z_AUSSTATTUNG_1 | Einfache Ausstattung | plastik:4 gew_stoff:4 bauschaum:3 stahlmechanik | kupferkabel:2 knopf:4 aluplatte | titan
Z_AUSSTATTUNG_2 | Gute Ausstattung | leder:4 bauschaum:3 holz:3 stahlmechanik:2 | kupferkabel:4 knopf:6 iav_radio aluplatte | chrom
Z_AUSSTATTUNG_3 | Premium-Ausstattung | leder:6 bauschaum:4 holz:4 ic2_motor:2 leiterplatte | konstantan:2 kupferkabel:6 indium neodym chrom lautsprecher_cc:2 | silber
Z_AUSSTATTUNG_4 | Luxusausstattung | leder:10 holz:6 gold ic2_motor:4 leiterplatte:2 lautsprecher_cc:4 | silberplatte:2 palladium indium neodym:2 mikrochip2 kupferkabel:8 konstantan:2 | platin
Z_AUSSTATTUNG_5 | Exklusivausstattung | diamant:4 leder:12 holz:8 gold:4 lautsprecher_cc:4 mikrochip3 | platin:2 palladium:2 rubin:2 smaragd:2 indium neodym:2 silberplatte:4 | iridium osmium
Z_AUSSTATTUNG_R | Rennausstattung | carbonplatte:4 carbonfaser:4 robuster_stoff:4 aluplatte:3 thermalpolster | titan:2 scandium magnesium:2 gew_stoff:4 knopf:4 | niob
Z_TEUFELSTICKET | Ticket des Teufels | netherstern gold:16 diamant:8 papier lohenstaub:8 | iridium:2 rubin:4 ghasttraene:2 | radium
Z_LACKPISTOLE | Lackierpistole | aluplatte:2 stahlmechanik messingplatte gummi | chrom nickel plastik glasflasche | titan
Z_GABEL_ZWEIRAD | Motorradgabel | alustab:2 stahlstab:2 gummi | chrom:2 magnesium messingplatte | titan
Z_BATTERIE | Starterbatterie | bleiplatte:4^.7 schwefel:3^.7 plastik:2 | zinn calcium antimon kupferkabel | silber
Z_RIEMEN | Keilriemen | gummi:2 gew_stoff stahlkabel | kohlenstaub schwefel | zink
Z_NABENSATZ | Radnaben | stahlplatte:2^.6 zahnradbuchse:2 stahlstab:2 | chrom molybdaen bronzeplatte leder | nickel
Z_KRUEMMER | Kruemmer | stahlplatte:2 eisenmechanik | nickel chrom silizium | molybdaen
Z_ANSAUGROHR | Ansaugkruemmer | alubarren:2 stahlmechanik | silizium gummi magnesium | zink
Z_WANNE | Oelwanne | stahlblech:2 stahlmechanik | gummi zink aluplatte | mangan
Z_DECKEL | Ventildeckel | stahlblech:2 gummi | chrom farbstoff zink | nickel
Z_WASSERPUMPE | Wasserpumpe | stahlplatte stahlwelle gummi messingplatte | chrom nickel zinn | silizium
Z_LUEFTER | Luefter | stahlblech:2 zahnradbuchse | aluplatte zink stahlstab
Z_LUFTFILTER | Luftfilter | stahlblech papier:2 gew_stoff | gummi zink oelkristall
Z_TRAEGER_LUFTSCHIFF | Luftschiff-Traeger | alustab:4 stahlkabel:2 aluplatte | kupferbarren zink magnesium | titan
Z_PANEEL_STOFF | Stoffbespannung | leinen:3 alustab:2 faden:4 | teer aluplatte farbe_grau | zink
Z_PANEEL_GFK | Fiberglaspaneel | glasscheibe:2 gew_stoff plastik:2 | bor silizium titan | kobalt
Z_LENKRAD_UNU | Lenkrad | stahlstab:2 plastik:2 messingplatte | chrom knopf leder | nickel
Z_GESCHOSSE | Geschosse | huelse:6 bleiplatte:2 schwarzpulver:4 | salpeter:2 kupferbarren antimon | zinn
Z_VERTEILER | Zuendverteiler | plastik messingplatte kupferkabel:2 stahlwelle | silberplatte graphit nickel | wolfram
Z_VERGASER3 | Vergaser | messingplatte:2^.8 aluplatte:1^.8 stahlmechanik:1^.5 | zink nickel gummi chrom | bronzeplatte
Z_KOMPRESSOR | Kompressor | alublock stahlzahnrad:4 stahlwelle:2 gummi:3 bronzeplatte | magnesium titan nickel:2 chrom | molybdaen
Z_STEUERDECKEL | Steuerdeckel | stahlblech:2 stahlmechanik gummi | zink aluplatte | chrom
Z_FLUGZEUGSTAHL | Flugzeugstahl | stahlplatte:2 chrom | nickel molybdaen vanadium | kobalt
Z_STAHLTRAEGER | Flugzeugtraeger | titan:3 stahlstab:3 aluplatte:2 | vanadium nickel scandium | niob
Z_NIETEN | Nieten | alustab titan | magnesium kupferbarren | scandium
Z_VERKABELUNG | Verkabelung | kupferkabel:4 golddraht gummi | silberplatte plastik nickel | tantal
Z_PLATINE3 | Leiterplatte | leiterplatte siliziumchip:2 golddraht | gallium tantal kondensator1 transistor:2 zinn | germanium
Z_GLAS_PANZER | Verstaerktes Glas | panzerglas glas:2 plastik | indium bor gold | cer
Z_ANZEIGE | Multifunktionsanzeige | leiterplatte:2 mikrochip2 glas:2 kupferkabel:2 aluplatte | indium gallium europium siliziumchip:2 | tantal
Z_TARNBESCHICHTUNG | Radarabsorber | carbonfaser:2 graphit:2 plastik | nickel kobalt neodym zink titan | samarium
Z_SUCHKOPF | Suchkopf | mikrochip2 glas:2 servo:2 kontroll_fortg | germanium indium antimon tellur gallium siliziumchip:2 | caesium
Z_RADAR_FLUG | Flugzeugradar | mikrochip3 kontroll_elite frequenzmodul:4 | gallium:4 arsen germanium samarium silberplatte:3 siliziumchip_e:3 waermeleiter:3 | tantal indium
# ---------------------------------------------------------------- Deko und Moebel
D_BILD | Gemaelde | leinen:2 holz:2 farbstoff:4 | gold papier zink | kobalt
D_PLAKAT | Plakat | papier:3 farbstoff:3 | schleimball holz | silber
D_LEUCHTREKLAME | Leuchtreklame | glas:3 aluplatte:3 kupferkabel:4 transformator farbstoff:2 | phosphor quecksilber isolierglas:2 plastik:2 stahlstab:2 | europium
D_BUCH | Buecher | buch:3^.6 leder papier:2 | gold faden
D_MOEBEL_HOLZ | Holzmoebel | holz:8^.7 eisenmechanik:2 holzgriff:2 | messingplatte honig stahlstab | nickel
D_MOEBEL_METALL | Metallmoebel | stahlblech:5^.7 stahlstab:4 stahlmechanik:3 | zink gummi:2 farbstoff | chrom
D_STUHL | Stuhl | holz:4 stahlstab:2 bauschaum | leder gew_stoff farbstoff | chrom
D_BUEROSTUHL | Buerostuhl | stahlstab:3 plastik:3 bauschaum:2 zahnradbuchse:4 gew_stoff:2 | iav_hydraulik aluplatte leder | chrom
D_SOFA | Sofa | holz:6 bauschaum:6 gew_stoff:6 iav_schraubenfeder:3 | leder:2 wolle:4 faden:4 farbstoff:2 | nickel
D_VENTILATOR | Deckenventilator | ic2_motor holz:4 stahlblech:2 kupferkabel:2 | neodym zahnradbuchse messingplatte glasscheibe | samarium
D_AUTOMAT | Getraenkeautomat | stahlblech:8 glasscheibe:4 ic2_motor:2 klimaregler schaltkreis:2 kupferkabel:4 | indium neodym plastik:6 stahlmechanik:4 leiterplatte zink:2 bauschaum:3 | gallium
D_WERKBANK | Werkbank | holz:8 stahlplatte:4 stahlstab:4 stahlmechanik:4 werkbank | chrom:2 gummi vanadium zink | wolfram
D_WERKZEUGKASTEN | Werkzeugkasten | stahlblech:3 stahlstab:3 stahlmechanik chrom | vanadium farbe_rot gummi | molybdaen
D_CAMCORDER | Filmkamera | mikrochip1 glasscheibe:3 plastik:4 pr_motor:2 leiterplatte:2 kl_energieeinheit | lanthan neodym chrom indium kupferkabel:2 | caesium
D_FOTOAPPARAT | Fotoapparat | glasscheibe:3 aluplatte:2 stahlmechanik:3 leder | silber:2 lanthan messingplatte chrom | barium
D_OSZILLOSKOP | Oszilloskop | iav_bildschirm vakuumroehre:4 leiterplatte:2 knopf:8 stahlblech:3 kupferkabel:4 | transformator yttrium kondensator1:4 germanium transistor:4 | tantal
D_GROSSRECHNER | Grossrechner | stahlblech:12 leiterplatte:12 transistor:32 kupferkabel:16 kondensator1:16 pr_motor:4 plattenteller:4 knopf:16 | tantal:2 germanium:4 gold:8 silberplatte:4 siliziumchip:16 iav_bildschirm transformator | ruthenium
D_TERMINAL | Terminal | iav_bildschirm tastenfeld tastengruppe leiterplatte:3 plastik:4 kupferkabel:4 transistor:8 | germanium yttrium stahlblech:2 kondensator1:4 pfeiltasten | tantal
D_BANDLAUFWERK | Bandlaufwerk | stahlblech:8 pr_motor:4 leiterplatte:4 glasscheibe:4 kupferkabel:8 plastik:6 transistor:8 | neodym chrom:2 kobalt:2 knopf:8 kondensator1:4 vakuumroehre:4 | tantal
D_PC98 | Heimcomputer | iav_bildschirm mikrochip1:2 diskette:2 tastenfeld tastengruppe leiterplatte:3 plastik:6 kupferkabel:3 | tantal yttrium ram2 stahlblech:2 siliziumchip:3 | europium
D_FERNSEHER | Roehrenfernseher | iav_bildschirm holz:4 vakuumroehre:3 leiterplatte lautsprecher_cc kupferkabel:3 | yttrium europium knopf:2 transformator glasscheibe | strontium
D_STEUERSCHRANK | Steuerschrank | stahlblech:6 schaltkreis_erw:2 leiterplatte:3 kupferkabel:8 transformator knopf:4 | silberplatte neodym siliziumchip:4 gummi:2 zink:2 kondensator1:2 | gallium
D_SCHALTTAFEL | Schalttafel | stahlblech:4 knopf:12 kupferkabel:8 schaltkreis:3 glasscheibe:2 | silberplatte leiterplatte:2 messingplatte:2 | gallium
D_ZAPFSAEULE | Zapfsaeule | stahlblech:6 ic2_motor:2 gummi:4 messingplatte:3 leiterplatte:2 stahlmechanik:3 glasscheibe:2 | indium zink:2 kupferkabel:6 aluplatte:2 siliziumchip:2 chrom | gallium
D_ZAPFSAEULE_ALT | Zapfsaeule (alt) | stahlblech:6 ic2_motor gummi:4 messingplatte:4 glas:2 stahlzahnrad:4 stahlmechanik:3 | chrom:2 kupferkabel:4 zink:2 bronzeplatte:2 farbe_rot:2 redstonelampe | nickel
D_LADESAEULE | Ladesaeule | aluplatte:6 siliziumchip_e:4 transformator kondensator:4 kupferblock:2 hv_spule:2 mikrochip1 | gallium indium silberplatte:2 waermeleiter:4 leiterplatte:2 gummi:4 glasscheibe:2 | tantal
D_PUMPE | Fluessigkeitspumpe | stahlplatte:6 ic2_motor:3 messingplatte:4 gummi:4 stahlmechanik:4 stahlzahnrad:3 | bronzeplatte:3 chrom:2 nickel:2 zink:2 kupferkabel:4 | molybdaen
D_LADER | Verladeanlage | stahlplatte:6 ic2_motor:3 gummi:6 stahlzahnrad:6 truhe:2 servo:2 stahlmechanik:4 | neodym mangan:2 kupferkabel:4 schaltkreis:2 zahnradbuchse:4 | dysprosium
D_LEITPLANKE | Leitplanke | stahlblech:4 stahlstab:3 stahlplatte | zink:3 mangan farbe_weiss | chrom
D_LEITKEGEL | Leitkegel | gummi:2 plastik:2 farbe_orange | glasscheibe kohlenstaub farbe_weiss | strontium
D_ABSPERRUNG | Absperrung | plastik:4 stahlstab:2 farbe_orange:2 | glasscheibe:2 zink gummi:2 | strontium
D_TELEFONZELLE | Telefonzelle | stahlblech:10 glas:8 iav_radio kupferkabel:4 leiterplatte:2 knopf:12 | silberplatte neodym graphit messingplatte:2 farbe_rot:2 stahlmechanik:2 | germanium
D_LEUCHTTURM_SPITZE | Leuchtfeuer | glas:4 silberplatte:3 ic2_motor stahlblech:4 kupferkabel:4 leiterplatte | gallium wolfram:2 yttrium indium messingplatte:2 | iridium
D_GITTERMAST | Gittermast | stahlgeruest:6 stahlstab:12 stahlplatte:4 | zink:4 kupferkabel:6 beton:4 farbe_rot:2 farbe_weiss:2 | mangan
D_GULLY | Kanaldeckel | eisenblock:2 beton stahlstab:2 | mangan silizium | molybdaen
D_HYDRANT | Hydrant | eisenblock:3 messingplatte:3 stahlmechanik:2 gummi:2 | mangan chrom farbe_rot:2 bronzeplatte | nickel
D_MUELL | Muellcontainer | stahlblech:8 stahlstab:4 stahlmechanik:3 plastik:4 zahnradbuchse:4 | zink:3 gummi:2 farbe_gruen:2 | mangan
D_MUELLSACK | Muellsack | hdpe:3 kohlenstaub papier:2 | faden verrottet | zinn
D_PAPIERE | Verstreute Papiere | papier:8 farbe_schwarz | faden buch
D_GRAS | Grasflaeche | erde:4 heuballen:2 farbe_gruen:2 | phosphor kalium | salpeter
D_FLICKEN | Asphaltflicken | teer:3 kies:3 | gummi schwefel | bruchstein
D_LATERNE3 | Laterne | messingplatte:2 glas:2 gummi | zink kupferbarren hanffaser | nickel
D_DREHBANK | Drehbank | stahlblock:6 ic2_motor:3 stahlzahnrad:10 stahlwelle:3 stahlmechanik:6 bronzeplatte:4 | wolfram:2 kobalt chrom:2 molybdaen kupferkabel:6 zahnradbuchse:4 gummi:3 | vanadium
D_STROMMAST | Strommast | holz:12 hv_verbinder:3 stahlstab:4 kupferkabel:8 | teer:4 zink:2 isolierglas:3 transformator | aluplatte
D_WRACK | Autowrack | iav_rahmen_stahl:4 stahlblech:12 glasscheibe:4 gummi:6 eisenmechanik:4 | bleiplatte:2 zink:2 kupferkabel:4 leder:2 stahlmechanik:4 farbstoff:2 | mangan
D_OLDTIMER | Ausstellungswagen | iav_rahmen_stahl:6 iav_paneel_stahl:10 glas:6 gummi:8 chrom:3 leder:4 | nickel:2 zink:3 kupferbarren:3 messingplatte:3 farbstoff:4 stahlblock:3 | silber
D_GRANATEN | Granatattrappen | stahlplatte:4^.6 messingplatte:3^.6 bleiplatte:1^.6 | kupferbarren zink farbe_gruen holz:2 | wolfram
D_GERAETEWAGEN | Waffenwagen | stahlstab:6 stahlblech:4 zahnradbuchse:4 gummi:4 iav_hydraulik:2 stahlmechanik:3 | mangan:2 zink:2 farbe_gelb:2 chrom | molybdaen
D_AGGREGAT | Bodenstromaggregat | generatorblock eisenblock:2 stahlblech:8 kupferspulenblock:2 radiator zahnradbuchse:4 gummi:4 | neodym kupferkabel:8 schaltkreis:2 kondensator1:4 zink:2 farbe_gelb:2 | samarium
D_SILO | Silo | stahlblech:16^.6 stahlstab:12^.6 stahlmechanik:6 stahlgeruest:4 | zink:8^.6 mangan:4 beton:6 gummi:3 | chrom
D_SCHUPPEN | Schuppen | holz:24 stahlblech:12 eisenmechanik:8 stahlstab:8 | zink:6 glasscheibe:4 beton:4 farbe_rot:3 | chrom
D_GRUBE | Schuettgrube | beton:16 stahlgeruest:4 stahlzahnrad:4 ic2_motor:2 gummi:4 | mangan:3 zink:3 stahlplatte:4 kupferkabel:3 | chrom
D_SODASPENDER | Sodamaschine | stahlblech:6 ic2_motor klimaregler gummi:3 messingplatte:3 schaltkreis glasscheibe:2 | chrom:2 nickel kupferkabel:4 plastik:4 kupferplatte:2 | neodym
D_GRILLSTATION | Burgerstation | stahlblech:6 nickel:2 chrom:2 kupferkabel:4 klimaregler schaltkreis ziegel:4 | isolierglas:2 stahlmechanik:3 aluplatte:2 molybdaen | wolfram
D_MARKENSCHILD | Markenschild | aluplatte:3 stahlstab:2 plastik:2 farbstoff:3 | glasscheibe gallium kupferkabel:2 zink | yttrium
D_SPIELZEUGMODELL | Modell | holz:2 papier:2 faden:2 leinen | aluplatte farbstoff schleimball | silber
D_REIFENMASCHINE | Reifenmontiermaschine | stahlblock:3 ic2_motor:2 stahlzahnrad:4 stahlplatte:4 gummi:3 iav_hydraulik:2 | chrom mangan:2 kupferkabel:3 messingplatte | molybdaen
D_MOTORSTAENDER | Motorstaender | stahlstab:6 stahlplatte:3 zahnradbuchse:4 stahlmechanik:2 | mangan chrom gummi:2 farbe_rot | nickel
D_ENCABULATOR | Turboencabulator | kupferspulenblock:4 messingzahnrad:6 vakuumroehre:6 graphitelektrode:2 transformator:2 stahlwelle:3 kupferkabel:12 konstantan:4 | iridium platin:2 quecksilber:2 samarium:2 bronzezahnrad:6 isolierglas:4 selen | dilithium osmium
D_WAFFENTRAEGER_AIM | Waffenwagen mit Uebungsrakete | stahlstab:6 aluplatte:6 zahnradbuchse:4 gummi:4 stahlmechanik:3 | titan mangan zink farbe_gelb:2 farbe_blau:2 plastik:3 | scandium
# ---------------------------------------------------------------- Pfosten, Schilder, Ampeln, Strassen
V_SCHILD | Verkehrszeichen | aluplatte:2^.8 stahlstab farbstoff:2^.6 | glasscheibe:1^.8 strontium zink titan | cer
V_TAFEL | Wegweisertafel | aluplatte:5^.8 stahlstab:3^.6 farbstoff:4^.7 stahlmechanik | glasscheibe:3^.8 strontium zink:2 titan beton | cer
V_BRUECKE | Schilderbruecke | stahlgeruest:4 stahlstab:8 stahlplatte:4 | zink:4 beton:4 mangan:2 stahlmechanik:3 | chrom
V_PFOSTEN | Pfosten | stahlstab:3 stahlblech beton | zink farbstoff | mangan
V_AMPEL | Ampel | aluplatte:3^.7 plastik:3^.6 leiterplatte:1^.6 kupferkabel:3 glasscheibe:3^.8 stahlstab:2 | gallium indium siliziumchip gummi:2 stahlmechanik | arsen
V_BAHNUEBERGANG | Bahnuebergangsleuchte | aluplatte:3 plastik:2 leiterplatte kupferkabel:4 glasscheibe:2 stahlstab:4 messingplatte | gallium indium neodym gummi:2 farbe_rot farbe_weiss | arsen
V_LATERNE | Strassenlaterne | stahlstab:5 stahlblech:2 glas:2 kupferkabel:6 aluplatte:2 | natrium gallium yttrium indium leiterplatte zink:2 beton:2 | cer
V_LATERNE_ALT | Gusseiserne Laterne | eisenblock:2 glas:4 messingplatte:3 kupferkabel:4 stahlstab:2 | wolfram thorium cer zink farbe_schwarz | yttrium
V_ARBEITSLICHT | Flutlichtmast | stahlgeruest:2 stahlstab:6 glas:4 aluplatte:4 kupferkabel:8 | wolfram:2 gallium yttrium:2 scandium quecksilber leiterplatte:2 zink:2 | natrium
V_SIGNALFLUEGEL | Fluegelsignal | stahlstab:4 stahlblech:3 ic2_motor glasscheibe:3 kupferkabel:4 | wolfram messingplatte:2 zink farbe_rot farbe_gruen | silber
W_SCHOTTERGLEIS | Schienenstrang | schiene:3 holzschwelle:3 kies:3 | stahlmechanik mangan | teer
W_BETONGLEIS | Schienenstrang mit Betonschwellen | schiene:3 beton:2 stahlstab kies:3 | stahlmechanik mangan gummi | chrom
W_RILLENGLEIS | Rillenschienen | schiene:4 beton:3 stahlplatte | mangan gummi stahlmechanik | chrom
W_SCHIENENSPUR | Fuehrungsschiene | stahlplatte:2 beton:2 stahlstab | kupferkabel gummi zink | mangan
W_BETONSTRASSE | Betonbruecke | beton:4 stahlstab:3 | kies:2 zink teer | mangan
W_HOLZSTRASSE | Holzbruecke | holz:6 stahlstab eisenmechanik | teer kies | zink
# ---------------------------------------------------------------- Essen und Getraenke
N_BURGER | Burger | mehl salz tomate kaese | basilikum butter ei | honig | alle
N_LIMO | Limonade | wasser zucker:2 | zitrone aluplatte | vanille | alle
N_SAFT | Saft | glasflasche zucker | zitrone | vanille | alle
N_COLA | Cola | wasser zucker:3 aluplatte | zimt vanille limette phosphor | ingwer | alle
N_ESSEN | Zutat | salz | butter | basilikum | alle
N_KARBONATOR | Karbonator | aluplatte:2 messingplatte gummi stahlmechanik | glasflasche:2 chrom nickel | zink
# ---------------------------------------------------------------- Ergaenzungen
M_ELEKTRO_ALT | Elektromotor mit Bleiakku | iav_elektromotor kupferspulenblock:2 bleiplatte:8 schwefel:6 kupferkabel:6 messingplatte:3 holz:4 | antimon calcium zinn:2 graphitelektrode:2 stahlwelle zahnradbuchse:2 | silberplatte
S_STEH | Stehplatz | stahlstab:4 gummi:2 stahlmechanik:2 | farbe_gelb zink nickel | chrom
K_SCHWELLER_SPORT | Sport-Seitenschweller | plastik:4 carbonfaser:2 hdpe:2 aluplatte stahlmechanik | titan scandium farbstoff gummi alustab | zink
K_SPOILER_SPORT | Sport-Heckspoiler | plastik:3^.7 carbonplatte:2^.7 alustab:2 stahlmechanik carbonfaser | titan scandium magnesium farbstoff gummi | nickel
K_AUSPUFF_SPORT | Sport-Auspuffanlage | stahlplatte:4 stahlblech:3 chrom:3 nickel:3 titanplatte | platin palladium rhodium zirkon gummi cer | stahlstab
K_ALT_STOSSSTANGE | Chromstossstange | stahlplatte:3 stahlstab:2 kupferbarren:2 nickel:2 chrom:2 stahlmechanik:2 | gummi zink mangan messingplatte | silber
K_ALT_HAUBE | Motorhaube aus Stahlblech | stahlblech:5 stahlstab:2 stahlmechanik:2 | farbstoff zink chrom mangan gummi | nickel
K_ALT_TUER | Autotuer aus Stahlblech | stahlblech:5 glas:2 stahlmechanik:2 gummi:2 leder | farbstoff chrom zink mangan silberplatte messingplatte | bor
K_ALT_ARMATUR | Armaturenbrett aus Blech | stahlblech:3 knopf:6 kupferkabel:3 glasscheibe:2 holz:2 | chrom messingplatte farbstoff radium leder | nickel
K_ALT_GRILL | Chromgrill | stahlstab:4 stahlblech:2 kupferbarren:2 nickel chrom:2 | zink stahlmechanik farbstoff | silber
K_ALT_KLAPPE | Heckklappe aus Stahlblech | stahlblech:4 stahlstab:2 stahlmechanik:2 | zink mangan farbstoff gummi chrom | nickel
K_GFK | Fiberglasteil | glasscheibe:3 gew_stoff:2 plastik:3 | bor silizium titan farbstoff kobalt | stahlmechanik
K_BLENDE | Blende | stahlblech:2 stahlmechanik farbstoff | gummi zink plastik | chrom
Z_GETRIEBE3_MAN | Schaltgetriebe | alublock stahlzahnrad:8^.5 stahlwelle:3 zahnradbuchse:4 stahlmechanik:2 | bronzeplatte:2 molybdaen chrom:2 nickel:2 mangan gummi:2 | niob
Z_GETRIEBE3_AUTO | Automatikgetriebe | alublock stahlzahnrad:10^.5 turbinenscheibe:2 iav_hydraulik:2 stahlwelle:2 zahnradbuchse:4 stahlmechanik:3 | bronzeplatte:2 molybdaen chrom:2 nickel:2 gummi:3 kupferkabel:2 | niob
HUBGESTELL | Hub- und Fahrgestell | stahlblock:3 iav_hydraulik:3 stahlstab:6 stahlplatte:4 zahnradbuchse:4 gummi:3 | mangan:2 chrom:2 molybdaen nickel zink:2 | vanadium
FENDER | Fender | gummi:6 stahlkabel:2 hanffaser:3 | kohlenstaub:2 zink farbe_weiss | messingplatte
FANGSTANGE | Fangstange | alustab:3 stahlseil stahlmechanik:2 robuster_stoff | gummi zink holzgriff:2 | titan
SENSOR3 | Sensor | leiterplatte siliziumchip:2 plastik:2 kupferkabel | germanium quarz gummi knopf gallium | indium
U_LACHGAS | Lachgasfuellung | salpeter:8 stahlplatte:2 messingplatte wasser | aluplatte gummi stahlmechanik chrom | nickel
U_LOESCHMITTEL | Loeschmittel | salz:4 natrium:2 kohlenstaub:2 plastik | phosphor messingplatte wasser | kalium
U_URAN | Uranmunition 30 mm | huelse:12 uran:6 aluplatte:4 schwarzpulver:12 titan:2 | wolfram:2 salpeter:6 barium antimon plastik:3 stahlplatte:4 | tantal
U_BRAND | Panzerbrechende Brandmunition 30 mm | huelse:12 wolfram:4 aluplatte:4 schwarzpulver:12 magnesium:4 | zirkon:2 salpeter:6 barium:2 antimon plastik:3 stahlplatte:4 | molybdaen
DEKORSTREIFEN | Dekorstreifen | plastik:2 farbstoff:2 papier | titan glasscheibe | barium
M_GASTURBINE | Gasturbine fuer Strassenfahrzeuge | turbinenschaufel:8 turbinenscheibe:2 titan:4 nickel:6 stahlzahnrad:6 steuerschaltung iav_lichtmaschine | niob kobalt:3 waermeleiter:2 stahlwelle:2 yttrium chrom:2 zirkon | rhenium
# ---------------------------------------------------------------- Nachtraege (Panzerung, Aufbauten, Einzelstuecke)
W_REAKTIV | Reaktivpanzerung | stahlplatte:6 icbm_sprengstoff:4 tnt:2 stahlmechanik:2 gummi:2 | bor:2 nickel:2 mangan:2 aluplatte:2 titan | wolfram
W_SCHUERZE | Panzerschuerzen | stahlplatte:10^.7 stahlstab:4 stahlmechanik:4 | mangan:3 nickel:2 chrom gummi:2 molybdaen | bor
W_KOMPOSIT | Verbundpanzer-Zusatz | iav_verbund1:4 iav_verbund2:2 stahlmechanik:4 stahlstab:4 | titan:3 bor:2 nickel:3 ziegel:4 gummi:2 | wolfram:2
W_KASEMATTE | Kasematte | stahlblock:12 stahlplatte:16 stahlstab:8 stahlmechanik:6 | molybdaen:2 nickel:6 mangan:6 chrom:3 glasscheibe:2 vanadium | wolfram
W_GEGENGEWICHT | Gegengewicht | stahlblock:4 bleiplatte:8 stahlmechanik:2 | mangan nickel zink stahlstab:2 | chrom
W_LADETROMMEL | Munitionstrommel | stahlplatte:4 stahlzahnrad:4 stahlwelle zahnradbuchse:2 stahlmechanik:2 | mangan chrom gummi:2 nickel servo | molybdaen
W_LADEAUTOMAT | Ladeautomat | stahlplatte:4 stahlzahnrad:6 servo:4 iav_hydraulik kontroll_fortg zahnradbuchse:4 | mangan:2 chrom:2 neodym kupferkabel:4 nickel:2 | molybdaen
A_RUNGEN | Rungenaufbau | iav_rahmen_stahl:4^.7 stahlstab:12^.7 stahlplatte:4^.7 holz:4 stahlmechanik:4 | zink:3 mangan:2 gummi:2 farbstoff stahlseil | chrom
A_PLANENAUFBAU | Curtainsider-Aufbau | segel:8 robuster_stoff:4 stahlseil:2 zahnradbuchse:4 aluplatte:6 stahlmechanik:4 | titan zink:2 farbstoff:3 gummi:3 holz:6 | magnesium
A_AUSSICHT | Aussichtsplattform | stahlgeruest:3 stahlstab:12 stahlplatte:4 holz:4 stahlmechanik:3 | messingplatte:3 zink:2 chrom:2 farbstoff nickel | titan
UMRUESTSATZ | Umruestsatz | steuerschaltung leiterplatte:2 kupferkabel:4 stahlmechanik:4 robuster_stoff:2 | chrom neodym indium siliziumchip:2 gummi:2 | titan
B_TANK_STAHL | Stahltank | stahlplatte:6 stahlblech:4 messingplatte:2 gummi:2 stahlmechanik:2 | nickel chrom zink mangan | molybdaen
S_KAEFIG_GROSS | Transportkaefig | stahlblock:4 stahlstab:16 stahlplatte:8 stahlmechanik:6 iav_rahmen_stahl:4 | chrom:3 mangan:3 zink:3 titan:2 gummi:3 molybdaen | vanadium:2
GRILL_ROST | Grillrost | stahlstab:6 stahlblech:4 stahlmechanik:2 | chrom:2 nickel holz:2 aluplatte | molybdaen
K_ACHSE | Antriebsachse | stahlwelle:3 stahlblock zahnradbuchse:4 stahlzahnrad:4 | molybdaen chrom:2 mangan:2 bronzeplatte nickel gummi | vanadium
V_BLECH | Schilderblech | aluplatte:2 glasscheibe farbstoff:2 | strontium titan zink | cer
Z_SCHUBDUESE | Schwenkduese | titanplatte:6 iav_hydraulik:2 servo:4 stahlwelle zahnradbuchse:4 waermeleiter:2 | niob:2 hafnium kobalt:3 chrom:2 nickel:4 zirkon | rhenium
D_FRUEHSTUECK | Fruehstuecksflocken | papier:2 mehl:2 zucker:2 | honig salz farbstoff | vanille
D_RADIO_ALT | Roehrenradio | holz:4 vakuumroehre:3 lautsprecher_cc kupferkabel:2 | germanium knopf:2 messingplatte gew_stoff quarz | silber
D_LACKMASCHINE | Lackmischmaschine | stahlblech:6 ic2_motor:2 stahlwelle messingplatte:3 farbstoff:6 leiterplatte | titan:2 zink:2 chrom gummi:2 kupferkabel:4 stahlmechanik:2 | siliziumchip
BETONSTEIN | Betonstein | beton:2 kies:2 stahlstab | zink silizium
K_GRILL_LICHT | Chromgrill mit Scheinwerfern | stahlstab:3 stahlblech:2 glas:2 silberplatte kupferkabel:2 chrom:2 nickel | wolfram iod kupferbarren zink gummi stahlmechanik farbstoff | kalium
M_LUFTGEKUEHLT | Luftgekuehlter Ottomotor | alublock:1^.7 iav_kurbelwelle iav_kolben:4^1 stahlzahnrad:4^.4 iav_lichtmaschine aluplatte:4^.5 messingplatte:2^.3 | magnesium:2^.5 silizium:2^.4 nickel:1^.5 kupferkabel:3^.4 gummi:2^.3 zinn | vanadium
WEIHNACHTSBAUM | Weihnachtsbaum fuers Dach | holz:2 farbe_gruen:4 papier:4 stahlstab:2 | glowstone:2 farbe_rot:2 glasscheibe:2 kupferkabel silberplatte faden:4 | gold
'''


def _zeilen(text, prio):
    out = []
    for w in text.split():
        key, _, rest = w.partition(':')
        q, _, e = rest.partition('^')
        out.append((key, float(q) if q else 1, float(e) if e else 0, prio))
    return out


T3 = {}
for _z in TEXT.strip().splitlines():
    if not _z.strip() or _z.startswith('#'):
        continue
    _p = [p.strip() for p in _z.split('|')]
    if _p[0] in T3:
        raise SystemExit('Vorlage doppelt: ' + _p[0])
    T3[_p[0]] = dict(name=_p[1], zeilen=_zeilen(_p[2], 1) + _zeilen(_p[3] if len(_p) > 3 else '', 2)
                     + _zeilen(_p[4] if len(_p) > 4 else '', 3),
                     behalten=(_p[5] if len(_p) > 5 and _p[5] else 'mts'), bauteile=[])
