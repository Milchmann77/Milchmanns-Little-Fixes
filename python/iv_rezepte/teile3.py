"""Etappe 3 der IV-Rezepte von milifi: Zuordnung der Teile, Munition, Instrumente, Items, Deko und Pfosten aller Packs
ausser IV-Vanity (teile.py) zu den Vorlagen aus vorlagen3.py und vorlagen_teile.py.

REGELN je Pack: "art | Muster | Vorlage | Faktor t"
  art     p Teile, b Munition, i Instrumente, t Items, d Deko, r Strassen, o Pfosten; mit Doppelpunkt nur diese
          Teileart (p:wheel, p:gun, p:interactable ... siehe feat.part_kind)
  Muster  regulaerer Ausdruck auf "pfad/systemname" (klein geschrieben); die erste passende Regel gilt
  t       Zahl oder: z6 (6 Zylinder), rad (Durchmesser), kal75 (Kaliber / 75 mm), fach (Fassungsvermoegen), prop
          (Durchmesser), breite (Arbeitsbreite), schuss (Schusszahl und Kaliber), eisen40 (Eisen im Originalrezept
          / 40); mit *1.5 dahinter ein Zuschlag
  Vorlage "-" sperrt (Grund im vierten Feld); "=name" ruft eine Funktion unten auf (Craftspeed, IV TPP ...)
Farben im Systemnamen (Felgen, Sitze, Leuchten, Schluessel ...) kommen als Farbstoff dazu (farben).
"""
import re

from feat import part_kind, dget
from vorlagen_teile import T
from vorlagen3 import T3

T.update(T3)

TEXT = r'''
[americantrafficlightspack]
o | streetlight | V_LATERNE | 1
o | signal_post | V_PFOSTEN | 1.5
o | 3panel | V_AMPEL | 1
o | 4panel | V_AMPEL | 1.4
o | 5panel | V_AMPEL | 1.8
[americansignspack_construction]
o | . | V_SCHILD | 1.5
[americansignspack_freeway]
o | . | V_BRUECKE | 1
[americansignspack_marker]
o | . | V_SCHILD | 1
[americansignspack_misc]
o | sign_pole | V_PFOSTEN | 1
o | . | V_SCHILD | 1
[americansignspack_names]
o | large | V_TAFEL | 0.7
o | . | V_SCHILD | 1.3
[americansignspack_regulatory]
o | . | V_SCHILD | 1
[americansignspack_warning]
o | . | V_SCHILD | 1.3
[auweschvebh]
p | turret_obj03_[13]$ | W_MG | 2.5
p | turret_obj04_3 | W_MK | 1.2
p | turret_ | W_TURM_ALT | kal75
p:tread | . | KETTE | 1.5
[auweschvebm]
d | soldier_nbc | SOLDAT | 1
d | . | SOLDAT | 1
p | era_cage | GITTER | 1.5
p | era_skirts | W_SCHUERZE | 1.5
p | era_composite | W_KOMPOSIT | 1.5
p | era_ | W_REAKTIV | 1
p | gromotuha_sam | W_LENKSTARTER | 1.3
p | turret_014mm | W_MG | 2.5
p | (turret_023mm|bt6_2|gromotuha) | W_MK | 1.3
p | gun_152mm | W_ROHR_NEU | 1.7
p | turret_115mm_3 | W_LENKSTARTER | 1.5
p | turret_(115|125)mm | W_TURM | kal110
p | turret_bt6_1 | W_TURM | 0.7
[auweschvebx]
p:generic | . | W_REAKTIV | 1.2
p | gun_obj570 | W_MK | 1.2
p | turret_obj570 | W_TURM | 1.3
[blockyrageaftermarket]
p | engine.*tuned|enginetuned | =blockyrage_motor | 1
p | brgps | GPS | 1
p | bodykit | K_BODYKIT | 1
p | littletrees | DUFTBAUM | 1
p | momo_california_wood | K_LENKRAD_HOLZ | 1
p | momo_(grand|mod) | K_LENKRAD_SPORT | 1
p | momo_retro | K_LENKRAD | 1
p | subwoofer | SUBWOOFER | 1
p | sumka | B_TASCHE | 1
p:wheel | designdollar | R_CARBON | rad
p:wheel | . | R_SPORT | rad
[blockyragecivil]
p | engine$ | =blockyrage_motor | 1
p | setka | K_GRILL | 1
p | hoodducktail|hoodspoiler | K_SPOILER_SPORT | 1.3
p | hood.*(carb|_carbon) | K_HAUBE_CARBON | 1
p | hood.*intake | K_HAUBE_SPORT | 1
p | hood | K_HAUBE | 1
p | door.*carb | K_TUER_CARBON | 1
p | door | K_TUER | 1
p | trunkinstruments | WERKZEUGSATZ | 1
p | trunk.*(big|large) | K_SPOILER_SPORT | 1.8
p | trunk.*(spoiler|ducktail) | K_SPOILER | 1.3
p | trunk.*carb | K_HECKKLAPPE_CARBON | 1
p | trunk | K_HECKKLAPPE | 1
p | steering.*wood | K_LENKRAD_HOLZ | 1
p | steering | K_LENKRAD | 1
p | invisibleseat | UNSICHTBAR | 1
p | (nissangtrr35|porsche911930)seat | S_SCHALE | 1
p | (bmwe24|mercedesw124|volvo).*seat | S_LEDER | 1
p | seat | S_PKW | 1
p:wheel | stamped | R_STAHL | rad
p:wheel | eleanor | R_ZWEIRAD | rad
p:wheel | (nissangtrr35|porsche) | R_SPORT | rad
p:wheel | . | R_ALU | rad
[blockyragecraft]
t | chassis | Z_FAHRGESTELL_LKW | 1
t | aluminium | Z_ALU | 1
t | carbonfiber | Z_CFK | 1
t | carbonstring | Z_CFK_FADEN | 1
t | plastic | Z_KUNSTSTOFF | 1
t | rubber | Z_GUMMI | 1
t | springcraft | Z_SCHRAUBENFEDER | 1
t | cheaptrim | Z_AUSSTATTUNG_1 | 1
t | commontrim | Z_AUSSTATTUNG_2 | 1
t | premiumtrim | Z_AUSSTATTUNG_3 | 1
t | richtrim | Z_AUSSTATTUNG_4 | 1
t | exclusivetrim | Z_AUSSTATTUNG_5 | 1
t | racingtrim | Z_AUSSTATTUNG_R | 1
t | paintgun | Z_LACKPISTOLE | 1
t | doorcraft | Z_TUER_STAHL | 1
t | hoodcraft | K_ALT_HAUBE | 1
t | trunkcraft | K_ALT_KLAPPE | 1
t | motofork | Z_GABEL_ZWEIRAD | 1
t | richticket | Z_TEUFELSTICKET | 1
[blockyrageheavy]
p | engine$ | M_DIESEL | z6*1.5
p | steering | K_LENKRAD_BUS | 1
p | curtains | VORHANG | 1
p:seat | . | S_BUS | 1
p:wheel | . | R_LKW | rad
[blueboyscaterpillarmtspack]
p | lawnmower | M_OTTO_ALT | z1
p | enginecatc4\.4 | M_DIESEL | z4
p | enginecatc7 | M_DIESEL | z6
p | enginecatc9 | M_DIESEL | z7
p | enginecatc11 | M_DIESEL | z8
p | enginecatc15 | M_DIESEL | z9
p | enginecatc18 | M_DIESEL | z10
p | enginecatc27 | M_DIESEL | z13
p | enginecatc32 | M_DIESEL | z15
p | small_tread | KETTE | 0.8
p:tread | . | KETTE | 1.8
p:wheel | . | R_LKW | 2
p:effector | . | E_SCHILD | 1.5
o | worklight | V_ARBEITSLICHT | 1
o | . | V_LATERNE | 1
[blussignpack]
o | misc/city | V_TAFEL | 0.8
o | rectangle/(chevron|directions|lanes|instructions) | V_SCHILD | 1.4
o | (signpost_name|crossbuck) | V_SCHILD | 1.3
o | misc/(additional|countdown|roadnum) | V_SCHILD | 0.7
o | yellow | V_SCHILD | 1
o | . | V_SCHILD | 1
[cactusdecor_advertising]
d | painting | D_BILD | 1
d | poster | D_PLAKAT | 1
d | newsmachine | D_AUTOMAT | 1
d | billboard | PLAKATWAND | 1
d | . | D_LEUCHTREKLAME | 1
[cactusdecor_electronics]
d | betacam | D_CAMCORDER | 1
d | /horn|^horn | SIRENE3 | 1
d | ibm_3178|terminal | D_TERMINAL | 1
d | ibm_729 | D_BANDLAUFWERK | 1
d | nikon | D_FOTOAPPARAT | 1
d | oscillograph | D_OSZILLOSKOP | 1
d | panel | D_SCHALTTAFEL | 1
d | pdp11|vax | D_GROSSRECHNER | 1
d | traffic_controller | D_STEUERSCHRANK | 1
d | /tv|^tv | D_FERNSEHER | 1
[cactusdecor_flags]
d | . | FAHNE3 | 1
[cactusdecor_furniture]
d | book_stack | D_BUCH | 3
d | book$ | D_BUCH | 1
d | office_chair | D_BUEROSTUHL | 1
d | chair | D_STUHL | 1
d | couch | D_SOFA | 1
d | ceiling_fan | D_VENTILATOR | 1
d | vendingmachine | D_AUTOMAT | 1
d | workbench | D_WERKBANK | 1
d | toolbox | D_WERKZEUGKASTEN | 1
d | cereal | D_FRUEHSTUECK | 1
d | filingcabinet|metalcabinet|storeshelf|tanker_desk | D_MOEBEL_METALL | 1.2
d | board | D_PLAKAT | 1
d | . | D_MOEBEL_HOLZ | 1
[cactusdecor_military]
d | 122mm_shell_single | D_GRANATEN | 0.7
d | 122mm_shell_stack | D_GRANATEN | 3
d | 155mm_shell_rack | D_GRANATEN | 4
d | 155mm_shell_single | D_GRANATEN | 1
d | am32a | D_AGGREGAT | 1
d | ammocans | B_MUNITION | 2
d | ammocan | B_MUNITION | 1
d | b1_stand | HUBGESTELL | 1
d | crate | B_KISTE_HOLZ | 1
d | ttu-228 | D_AGGREGAT | 1
d | aim9 | D_WAFFENTRAEGER_AIM | 1
d | weaponcart | D_GERAETEWAGEN | 1
d | chocks | UNTERLEGKEIL | 1
[cactusdecor_misc]
o | trafficsignal | V_AMPEL | 1
d | crab_crate | B_KISTE_HOLZ | 1
d | dumpster | D_MUELL | 1
d | extinguisher | W_LOESCHER | 1
d | grass | D_GRAS | 1
d | hydrant | D_HYDRANT | 1
d | jerrycan | B_KANISTER | 1
d | lantern | D_LATERNE3 | 1
d | lathe | D_DREHBANK | 1
d | papers | D_PAPIERE | 1
d | patch | D_FLICKEN | 1
d | trashbag | D_MUELLSACK | 1
d | streetlight | V_LATERNE | 1
d | utilitypole | D_STROMMAST | 1
[cactusdecor_wrecks]
d | wreck\d$ | D_WRACK | 1
d | . | D_OLDTIMER | 1
[cactusvehicles]
p | chrysler_v8 | M_OTTO_ALT | z8
p | cb_antenna | ANTENNE | 1
p | fifthwheel | SATTELKUPPLUNG | 1
p | fuelbed | A_TANK | 0.6
p | lightbar | L_BALKEN | 1
p | pickupbed.*short | A_PRITSCHE | 0.6
p | pickupbed | A_PRITSCHE | 0.75
p | stairtruckbed | AUFSTIEG | 1
p | tanker_us|woofie | SOLDAT | 1
p | taxisign | L_DACHSCHILD | 1
p | utilbed | A_WERKSTATT | 1
p:seat | . | UNSICHTBAR | 1
p:wheel | truck_ | R_LKW | rad
p:wheel | . | R_STAHL | rad
[craftspeed]
i | . | =cs_instrument | 1
p | . | =cs_teil | 1
[craftspeedengines]
p | . | =cs_teil | 1
[craftspeedplates]
p | . | KENNZEICHEN3 | 1
[craftspeedwheels]
p | . | =cs_felge | rad
[dkzpartspack]
p | 999 - restricted | - | nur mit dem Dienstausweis des Packs (unerreichbar)
t | admin|stopbutton | - | Werkzeug fuer Admins
b | hydros|lightning_rocket|r4m | U_RAKETE | kal76
b | grennadier_rocket | U_PANZERFAUST | 1
b | torpedo | U_TORPEDO | 1
b | firebomb | U_BOMBE_BRAND | 1
b | derecho | U_BOMBE | 2.6
b | hailstorm_bomb | U_BOMBE | 1
b | skyfire_flare | U_FACKELN | 1
b | birdshot|buckshot|flechette | SCHROT | 0.3
b | 16gauge_slug | SCHROT_FLINTENLAUFGESCHOSS | 0.3
b | apidu | U_URAN | 1
b | 30x173mm_api | U_BRAND | 1
b | 30x173mm_trainer | U_LEER | 1.5
b | 75mm_heantitank | U_GRANATE_HE | 1
b | 75mm_antitank | U_GRANATE_AP | 1
b | 50mmshell | U_GRANATE_AP | 1.5
b | . | PATRONE* | schuss
d | fuelpump | D_ZAPFSAEULE | 1
d | manhole | D_GULLY | 1
d | siren | SIRENE_MOTOR | 1
d | boullard | D_LEITKEGEL | 1
t | key | SCHLUESSEL | 1
t | lug_wrench | RADKREUZ | 1
t | screwdriver | SCHRAUBENDREHER | 1
t | tacknife | MESSER3 | 1
t | machette | MACHETE | 1
p | rodimus_roof | K_DACH | 1
p | rodimus_hood | K_ALT_HAUBE | 1
p | gyrophare | L_BLAULICHT | 1
p | lightbar | L_BALKEN | 1
p | valvecover | Z_DECKEL | 1
p | supercharger_airfilter | Z_LUFTFILTER | 1
p | broker_grille | K_ALT_GRILL | 1
p | cbradio | FUNK_CB | 1
p | bedcover|tarp | PLANE | 1
p | tankbed | A_TANK | 1
p | snowlion_bed_2 | A_WAFFENBETT | 1
p | snowlion_bed | A_PRITSCHE | 1
p | mountingbracket | HALTER | 1
p | tos-7v | W_ZIEL_OPTIK | 1
p | toz-63_(barrel|stock) | W_SCHAFT | 1
p | alq_144 | L_IR | 1
p | project863 | SCHALLPLATTE | 1
p | hydraunt | W_LOESCHER | 1
p | ak74u | GEWEHR | 1
p | (hive|phonograph) | W_MG | 1
p | toz-63 | FLINTE | 1
p | grennadier-7 | RAKETENWERFER | 1
p | sr96 | SCHARFSCHUETZE | 1.3
p | 308_swarm | W_MG | 1.5
p | mk108 | W_MK | 1
p | apollyon | W_MK | 2
p | firestorm | W_ROHR | 1
p | hailstorm_bombdrop | W_BOMBENSCHLOSS | 1
p | derecho_launcher | W_BOMBENSCHLOSS | 2.5
p | lightning_rocketrails | W_SCHIENE | 1.5
p | lowell_launcher | W_RAKETENPOD | 0.6
p | supercell_launcher | W_RAKETENPOD | 1.3
p | blitzstorm | W_SCHIENE | 1
p | torpedodrop | W_TORPEDO | 1
p | dkz_skyfire | TAEUSCHKOERPER | 1
p | bag_bike | B_TASCHE | 1
p | toolbox | D_WERKZEUGKASTEN | 1
p | dkz_tank$ | B_TANK_STAHL | 1
p:propeller | speedplane | P_FEST | prop
p:propeller | . | P_LUFT | prop
p | seat_bike | S_ZWEIRAD | 1
p | pilotseat | S_PILOT | 1
p:seat | . | S_FLUG | 1
p:tread | . | KETTE | 1.2
p | bristol_pegasus | M_STERN | z9
p | t700ge | M_WELLE | 1
p | 004_gemini | M_JET | 1
p | aquilla | M_FLUG | z12
p | motostrut_wheel | R_ZWEIRAD | rad
p | truck_tire | R_LKW | rad
p | tractor_wheel | R_TRAKTOR | rad
p | seagull|phoenixhawk | R_FLUG_ALT | rad
p | antitank_cannon_wheel | R_VOLLGUMMI | rad
p | tyrax_frame | KETTE | 1
p | thrust | R_SPORT | rad
o | vintagestreetlight | V_LATERNE_ALT | 1
o | vintagepole | V_PFOSTEN | 1.5
o | . | V_SCHILD | 1
[dwtmtspack]
p | dvcinline3 | M_OTTO | z3
p | dvcinline4 | M_OTTO | z4
p | dvcinline5 | M_OTTO | z5
p | dvcinline6|blockv6 | M_OTTO | z6
p | blockv8 | M_OTTO | z8
p | aeio540 | M_FLUG | z7
p | o540 | M_FLUG | z6
p | pt6 | M_WELLE | 1.5
i | . | =instrument | 1
t | beacon|lamp|positionlights | Z_LAMPE | 1
t | carbonfiberpanel | Z_CFK | 1
t | carbonfiberspar | Z_HOLM | 1
t | controlsurfacecable | Z_KABEL_FLUG | 1
t | flightcomputer | Z_NAVI | 1
t | hydraulicpiston | Z_HYDRAULIKKOLBEN | 1
t | jetenginespool | Z_TURBINENSPULE | 1
t | largepropblade | Z_PROPELLERBLATT | 2
t | smallpropblade | Z_PROPELLERBLATT | 1
t | largepropspinner | Z_NABE | 2
t | smallpropspinner | Z_NABE | 1
t | camshaft | Z_NOCKENWELLE | 1
t | crankshaft | Z_KURBELWELLE | 1
t | flatengineblock | Z_MOTORBLOCK3 | 1
t | mediumjetengineblisk | Z_BLISK | 1.5
t | smalljetengineblisk | Z_BLISK | 1
t | motor | Z_MOTOR_KLEIN | 1
t | pt6housing | Z_GEHAEUSE_TURBINE | 1
t | pushrodvalve | Z_VENTIL | 1
t | aircraftcylinder | Z_ZYLINDER | 1
t | aircraftpiston | Z_KOLBEN3 | 1
p:propeller | . | P_LUFT | prop
p | aerobaticseat | S_SCHALE | 1
p | dvcseat | S_PKW | 1
p | pilotseat|smallaircraftseat | S_PILOT | 1
p:seat | . | S_FLUG | 1
p | aircrafttiremedium | R_FLUG | 1.2
p | aircrafttiresmall | R_FLUG | 0.8
p | aircrafttiretiny | R_FLUG | 0.5
p | dvc10x3 | R_ALU | 0.8
p | dvc12x4 | R_ALU | 1
p | dvc13x4 | R_ALU | 1.1
p | dvc14x4 | R_ALU | 1.2
[general's_general_vehicles]
b | nitrous | U_LACHGAS | 1
d | pc9801 | D_PC98 | 1
d | . | FIGUR3 | 1
i | . | =instrument | 1
t | liverykit | FOLIERUNG | 1
t | tools | WERKZEUGSATZ | 1
p:engine | . | =general_motor | 1
p | hubcap | RADKAPPE | 1
p | speed_chime | WARNTON | 1
p | taxi_roofsign | L_DACHSCHILD | 1
p | license_plate | KENNZEICHEN3 | 1
p | cmaris|nesos | FIGUR3 | 1
p | rx7r1_spoiler | K_SPOILER_SPORT | 1
p | windshear | K_SPOILER_CARBON | 1.3
p | te37|proracer | FELGE3_CARBON | 1
p | rim | FELGE3 | 1
p | weightreduction | K_LEICHTBAU | 1
p | led_redflash | L_LED | 1
p | lightbar | L_BALKEN | 1
p | nitrous_oxide | W_LACHGAS | 1
p | nitrousbottle_pack | B_GASFLASCHE | 4
p | nitrousbottle | B_GASFLASCHE | 1
p | an26 | P_LUFT | prop
p | kingair|baron|3blade | P_LUFT | prop
p | helirotor | P_ROTOR_ALT | 0.5
p | jetski | P_BOOT | 0.4
p:propeller | . | P_FEST | prop
p | racing_seat | S_SCHALE | 1
p | coachseat | S_BUS | 1
p | seat_stand | S_STEH | 1
p | c152seat | S_FLUG | 1
p:seat | . | S_PKW | 1
p | benzmotorwagen | R_SPEICHEN | rad
p | flocken | R_HOLZ | rad
p | cranewheel | R_LKW | rad
p | nowheel | UNSICHTBAR | 1
p | musclewheel | R_ALU | rad
p:wheel | . | R_STAHL | rad
[general_aftermarket]
p | stage(\d)e | TUNING | stufe
p | kit1s | K_SCHWELLER_SPORT | 1
p | kit1[fb] | K_STOSSFAENGER_SPORT | 1
p | aerokit | K_BODYKIT | 1
[helicopterpack]
b | training | U_LEER | 1.5
b | bullet30he | PATRONE_SPRENG | 12
b | bullet30tracer | PATRONE_SCHWER_AP | 12
b | bulleth70he | U_RAKETE | 1.4
b | hellfire_he | U_LUFTRAKETE | 1.4
b | . | PATRONE* | schuss
p | uh1_gunmount | W_LAFETTE | 1
p | hydrapod | W_RAKETENPOD | 1.3
p | gunm230 | W_MK | 1
p | gunm60 | W_MG | 1.3
p | hellfire | W_LENKBOMBENSCHLOSS | 1.6
p | m134 | W_GATLING | 0.6
i | . | =heli_instrument | 1
p | external_tank | B_TANK_FLUG | 1
t | . | HANDBUCH | 1
p | rotor_r22 | P_ROTOR | 0.5
p | rotor_(ec145|uh1) | P_ROTOR | 1
p | rotor_ah64 | P_ROTOR | 1.4
p | rotor_ch47 | P_ROTOR | 1.7
p:seat | . | S_BANK | 1
p:skid | r22 | KUFE | 0.7
p:skid | . | KUFE | 1.3
p:wheel | . | R_FLUG | rad
p | get700 | M_WELLE | 1.2
p | lycomingo320 | M_FLUG | z4
p | lycomingt53 | M_WELLE | 1
p | lycomingt55 | M_WELLE | 2.2
p | turbomeca | M_WELLE | 0.6
[iav]
b | . | U_LOESCHMITTEL | 1
d | charger | D_LADESAEULE | 1
d | fuel_pump_modern | D_ZAPFSAEULE | 1
d | fuel_pump | D_ZAPFSAEULE_ALT | 1
d | aluminiumpanel | Z_PANEEL_ALU | 1
d | avionics | Z_AVIONIK | 1
d | z_bogiewheel | Z_RADSATZ | 1
d | z_bogie | Z_DREHGESTELL | 1
d | brake_disk | Z_SCHEIBENBREMSE | 1
d | brake_drum | Z_TROMMELBREMSE | 1
d | car_radio | Z_RADIO | 1
d | cctv | Z_KAMERA | 1
d | coil_spring | Z_SCHRAUBENFEDER | 1
d | composite2 | Z_VERBUND2 | 1
d | composite | Z_VERBUND1 | 1
d | crankshaft_heavy | Z_KURBELWELLE_SCHWER | 1
d | crankshaft | Z_KURBELWELLE | 1
d | z_crt | Z_CRT | 1
d | decor_reel | D_BANDLAUFWERK | 1
d | decor_terminal | D_TERMINAL | 1
d | door_duroplast | Z_TUER_DURO | 1
d | door_steel | Z_TUER_STAHL | 1
d | duroplastpanel | Z_PANEEL_DURO | 1
d | electricengine | Z_ELEKTROMOTOR | 1
d | framing_aluminium | Z_RAHMEN_ALU | 1
d | framing_steel | Z_RAHMEN_STAHL | 1
d | generator | Z_LICHTMASCHINE | 1
d | guncomputer_1 | Z_MILCOMPUTER1 | 1
d | guncomputer_2 | Z_MILCOMPUTER2 | 1
d | hydraulics | Z_HYDRAULIK3 | 1
d | leaf_springs | Z_BLATTFEDER | 1
d | military_radio_2 | Z_MILFUNK2 | 1
d | military_radio | Z_MILFUNK1 | 1
d | piston_heavy | Z_KOLBEN3_SCHWER | 1
d | piston | Z_KOLBEN3 | 1
d | powersteering_el | Z_SERVO_EL | 1
d | powersteering_hyd | Z_SERVO_HYD | 1
d | radar1 | Z_RADAR1 | 1
d | radar2 | Z_RADAR2 | 1
d | sparkplugs | Z_ZUENDKERZEN | 1
d | steelpanel | Z_PANEEL_STAHL | 1
d | tractionmotor | Z_FAHRMOTOR | 1
d | transmission_tank_1 | Z_KETTENGETRIEBE | 1
d | transmission_tank_2 | Z_KETTENGETRIEBE | 1.5
d | transmission_tank_3 | Z_KETTENGETRIEBE | 2.2
p | a_agi6 | M_FLUG | z6
p | a_at1 | M_FLUG | z6*1.2
p | a_aats2 | M_WELLE | 1.5
p | a_aj01 | M_JET | 0.6
p | a_aj1 | M_JET | 1.2
p | a_aj2 | M_JET | 2.2
p | a_ev_4 | M_ELEKTRO | 1
p | a_gi2 | M_OTTO | z2
p | a_gi4low | M_OTTO_ALT | z4
p | a_gi6low | M_OTTO_ALT | z6
p | a_gi4hi | M_OTTO | z4
p | a_gi6hi | M_TURBO | z6
p | a_gv8hi | M_TURBO | z8
p | a_di4 | M_DIESEL | z4
p | a_di6 | M_DIESEL | z6
p | a_di8 | M_DIESEL | z8
p | a_dv12 | M_DIESEL | z12
p | a_hdv12 | M_DIESEL | z16
p | a_trolleybus | M_OBUS | 1
p | a_outboard$ | M_AUSSENBORDER | z2
p | headrest | KOPFSTUETZE | 1
p | bespoke_double | S_LEDER | 1.6
p | seat_(bench|double) | S_BANK | 1
p | dumpbed | A_KIPPER | 1
p | flatbed | A_PRITSCHE | 1.4
p | curtainside | A_PLANENAUFBAU | 1
p | trailermount | SATTELKUPPLUNG | 1
p | plate_ | KENNZEICHEN3 | 1
p | lamp_cover | KAPPE | 1
p | emergencylamp | L_BLAULICHT | 1
p | flag_car | FAHNE3 | 1
p | roofrack | K_DACHTRAEGER | 1
p | taxi | L_DACHSCHILD | 1
p | sirenmodern | SIRENE3 | 1
p | sirenmount | HALTER | 1
p | snowchain | SCHNEEKETTE | 1
p | bullbar | K_RAMMSCHUTZ | 1
p | forks | GABEL | 1
p | threepoint | DREIPUNKT | 1
p | x_canvas | PLANE | 1
p | x_hard | HARTDACH | 1
p | upgradekit | UMRUESTSATZ | 1
p | otsh | W_LOESCHER | 1
i | . | =instrument | 1
p | groceries | B_GEPAECK | 1
p | crate_[23] | B_KISTE_HOLZ | 0.7
p | crate_[56] | B_KISTE_METALL | 1.5
p | truck_tank | A_TANK | 1
p | tank_grain | D_SILO | 0.6
p | tank_trailer | A_TANK | 1.6
p | a_outboard_prop | P_BOOT | 0.7
p | rotor_5 | P_ROTOR | 1.6
p:propeller | . | P_LUFT | prop
r | rail_concrete | W_BETONGLEIS | 1
r | rail_tram | W_RILLENGLEIS | 1
r | . | W_SCHOTTERGLEIS | 1
p | seat_none_stand | S_STEH | 1
p | seat_none | UNSICHTBAR | 1
p | seat_bus | S_BUS | 1
p | bespoke | S_LEDER | 1
p:seat | . | S_PKW | 1
p | a_tracklink | KETTE | 1.6
p:tread | . | KETTE | 1.3
p | biplane | R_FLUG_ALT | rad
p | wheel_aircraft | R_FLUG | rad
p | wheel_invisible | UNSICHTBAR | 1
p | military | R_MILITAER | rad
p | forklift | R_VOLLGUMMI | 0.5
p | wheel_tractor | R_TRAKTOR | rad
p | wheel_truck | R_LKW | rad
p | hubcap_z_wide | R_ALU | rad*1.2
p:wheel | . | R_STAHL | rad
[iavm]
b | flame$ | U_BRENNSTOFF | 1
b | 0a6[34]mm|0a73mm | U_PANZERFAUST | 1
b | 037mm_he|075mm_he | U_GRANATE_HE | kal75
b | apcbc | U_GRANATE_AP | kal75
b | apfsds | U_PFEIL | kal120
b | heatfs | U_HOHLLADUNG | kal110
b | heffs|152mm_he | U_GRANATE_HE | kal75
b | 152mm_n | U_GRANATE_ATOM | 1
b | bomb_0250 | U_BOMBE | 1
b | bomb_0500 | U_BOMBE | 2
b | missile_gr6 | U_LUFTRAKETE | 2.2
b | missile_r1 | U_LUFTRAKETE | 1
b | missile_r2 | U_RADARRAKETE | 1
b | missile_r3 | U_RADARRAKETE | 1.6
b | aa_rocket | U_RAKETE | 0.6
b | atgm_11 | U_LUFTRAKETE | 1.8
b | (atgm|sam) | U_LUFTRAKETE | 1
b | . | PATRONE* | schuss
d | . | D_ZAPFSAEULE | 1.5
p | tanker_ | SOLDAT | 1
p | flamethrower | W_FLAMMENWERFER | 1
p | kam55|psv63 | GEWEHR | 1
p | rpgm?$ | RAKETENWERFER | 1
p | gun_(23|30)mm | W_MK | kal25
p | pod_gun23 | W_MK | 1.3
p | pod_rocket | W_RAKETENPOD | 1.3
p | pylon_bomb_0250_4 | W_BOMBENSCHLOSS | 2
p | pylon_bomb | W_BOMBENSCHLOSS | 1.5
p | weapon_atgm | W_LENKSTARTER | 1
p | pylon_atgm_4 | W_LENKBOMBENSCHLOSS | 1.8
p | pylon_missile_gr6 | W_LENKBOMBENSCHLOSS | 1.5
p | missile_r\da$ | W_SCHIENE | 2
p | pylon_missile | W_SCHIENE | 1.2
i | . | =heli_instrument | 1
p | arack | W_LADETROMMEL | 1
p | loader | W_LADEAUTOMAT | 1
[ipg]
i | . | I_SPORT | 1
p:engine | . | =ipg_motor | 1
p | s65coupeseat | S_LEDER | 1.3
p:seat | . | S_SCHALE | 1.2
p:wheel | . | R_CARBON | rad*1.1
[iv_tcp_v3_parts]
p | boot | K_ALT_KLAPPE | 1
p | bumper | K_ALT_STOSSSTANGE | 1
p | door | K_ALT_TUER | 1
p | fender | K_KOTFLUEGEL | 1
p | hood | K_ALT_HAUBE | 1
p | cabrio_roof | K_STOFFDACH | 1
[iv_tpp_v4_tests]
p | console_main | K_KONSOLE | 1
p | console_bottom | K_KONSOLE | 0.7
p | . | AUFKLEBER3 | 1
[iv_tpp]
p:engine | . | =trin_motor | 1
d | carbon_fiber_pile | Z_CARBONSTAPEL | 1
d | chassis_(hd|cc4|lco|nce|md4_l9m) | Z_FAHRGESTELL_LKW | eisen55
d | chassis | Z_FAHRGESTELL_TRIN | eisen35
d | fire_extinguisher | W_LOESCHER | 1
d | hospital_bed | Z_BETT_KRANKEN | 1
d | metal_pile | Z_BLECHSTAPEL | 1
d | paint_empty_bucket | Z_EIMER | 1
d | paint | Z_LACK | 1
d | rim_txs_race | FELGE3_CARBON | 1.3
d | rim_2 | FELGE3 | 0.6
d | rim_3 | FELGE3 | 1
d | rim_4 | FELGE3 | 1.6
d | tire_txs_race | REIFEN3 | 1.3
d | tire_2 | REIFEN3 | 0.6
d | tire_3 | REIFEN3 | 1
d | tire_4 | REIFEN3 | 1.6
d | ornament | ZIERFIGUR | 1
d | wrap_roll | FOLIERUNG | 1
p | bbq_exhaust | GRILL_ABGAS | 1
p | bull_bar_s | K_RAMMSCHUTZ | 0.7
p | bull_bar | K_RAMMSCHUTZ | 1.2
p | roof_sign | L_DACHSCHILD | 1
p | plate_ | KENNZEICHEN3 | 1
p | roll_bar | K_KAEFIG | 0.6
p | xl_lightbar | L_BALKEN | 1.8
p | lightbar | L_BALKEN | 1
p | gyro_ | L_BLAULICHT | 1
p | headlight_powerful | L_SUCH | 1
p | led_ | L_LED | 1
p | bed_containerholder | AUFBAU_CONTAINER | 1
p | dumpster | A_KIPPER | 0.9
p | horsetransport | A_VIEH | 1
p | truck_bed | A_PRITSCHE | 1.2
p | destination_sign | L_ZIEL | 1
p | furniture_table | D_MOEBEL_HOLZ | 1
i | . | =instrument | 1
p | animal_crate | S_KAEFIG | 1
p | crate | B_KISTE_METALL | fach
p | bbq_storage | B_SCHRANK | 1
p | oven | B_HERD | 1
p | shelf | B_REGAL | 1
p | propeller_small | P_BOOT | 0.6
p | propeller | P_BOOT | 1.2
p | bike_seat | S_ZWEIRAD | 1
p | seat_bus | S_BUS | 1
p | frying_pan | PFANNE | 1
p | bbq_grill | GRILL_ROST | 1
p | chair | D_STUHL | 1
p | sofa | D_SOFA | 1
p:seat | . | S_PKW | 1
p | wheel_bike | R_ZWEIRAD | rad
p | bbq_wheel | R_VOLLGUMMI | 0.4
p | 30t10d | R_MILITAER | rad
p | wheel_(18|20)h | R_LKW | rad
p | offroad | R_GELAENDE | rad
p | txs_race | R_CARBON | rad
p | sport | R_SPORT | rad
p:wheel | . | R_STAHL | rad
[ivairlinerpack]
p | cf34 | M_JET | 1.5
p | cfm56 | M_JET | 2.5
p | pw150 | M_WELLE | 2.5
p:propeller | . | P_LUFT | prop
t | iron_plate | Z_FLUGPANEEL | 1
t | navi_comp | Z_NAVI | 1
t | rubber | Z_GUMMI | 1
t | engine_radial | Z_TRIEBWERKSGONDEL | 0.8
t | engine_ | Z_TRIEBWERKSGONDEL | 1.5
t | livery | FOLIERUNG | 1
t | wing_.*large | Z_FLUEGEL | 2.5
t | wing_.*medium | Z_FLUEGEL | 1.6
t | wing | Z_FLUEGEL | 1
[kadwinjpvehicles]
p | pagaie | PADDEL | 1
p | pw200 | M_WELLE | 0.7
b | dart | U_BETAEUBUNG | 1
b | 12_70gauge | SCHROT | 0.2
b | 20mm_he | PATRONE_AP_SPRENG | 2
d | . | B_KISTE_HOLZ | 1.3
p | (barge|lockwood)_cage | S_KAEFIG_GROSS | 1
p | boat_bumper | FENDER | 1
p | searchlight | L_SUCH | 1
p | lightbar | L_BALKEN | 1
p | hoop | K_KAEFIG | 0.7
p | (roll_cage) | K_KAEFIG | 1
p | _support | HALTER | 1
p | ctx_monitor|151fs_monitor | MONITOR | 1
p | audio_mixer | MISCHPULT | 1
p | bus_joint | GELENK | 1
p | light_pannel|accessory_light|foglight|series_light | K_LICHT_ZUSATZ | 1
p | _tv$ | FLACHBILD | 1
p | bull_bar|accessory_bumper | K_RAMMSCHUTZ | 1
p | lift_tray | GABEL | 1
p | _jack$ | HEBER | 1
p | medic_container$ | A_KOFFER | 1
p | vehicle_tag | SCHILDTAFEL | 1
p | license_plate | KENNZEICHEN3 | 1
p | soft_top | K_STOFFDACH | 1
p | canva | PLANE | 1
p | winchmount | WINDENHALTER | 1
p | whinch | WINDE | 1
p | jeep_net | NETZ | 1
p | siren | SIRENE3 | 1
p | catcher | FANGSTANGE | 1
p | window_guard | GITTER | 1
p | accessory_full_roof | HARTDACH | 1
p | accessory_dome | K_DACH | 1
p | track_sensor | SENSOR3 | 1
p | scope_ | W_NACHTSICHT | 1
p | spas12 | FLINTE | 1
p | tranquilizer_rifle | W_BETAEUBUNG | 1
p | einhorn | SCHARFSCHUETZE | 2.5
p | desk_49 | D_MOEBEL_HOLZ | 1.5
p | desk | D_MOEBEL_HOLZ | 1
p | first_aid|medical_case | B_MEDIZIN | 1
p | kitchen | B_HERD | 1
p | sink | B_SPUELE | 1
p | suitcase | B_KOFFER | 1
p | transmissions_panel | D_SCHALTTAFEL | 1
p | fridge | B_KUEHLSCHRANK | 1
p | jerrycan | B_KANISTER | 1
p | locker|drawer | B_SCHRANK | 1
p | oxygen | B_SAUERSTOFF | 1
p | cart | WERKZEUGWAGEN | 1
p | crate | B_KISTE_METALL | fach
p | main_rotor | P_ROTOR | 1.1
p | invisible_stand | S_STEH | 1
p | invisible | UNSICHTBAR | 1
r | . | W_SCHIENENSPUR | 1
p | seat_double|bench | S_BANK | 1
p | agusta_seat | S_FLUG | 1
p | field_service | HOCKER | 1
p:seat | . | S_PKW | 1
p | caviga | R_ZWEIRAD | rad
p | truck_budd | R_LKW | rad
p:wheel | . | R_GELAENDE | rad
[lechoir]
p | po12power | M_DIESEL | z12*1.5
b | . | PATRONE* | schuss
p:gun | . | W_JAGD | 1
p:tread | . | KETTE | 1.3
p:wheel | . | R_BAHN | rad*0.5
[mai]
p | . | KENNZEICHEN3 | 1
[mtsheavyindustrialbyadamrk]
p | caterpillarv12 | M_DIESEL | z14
b | speedloader | LADESTREIFEN | 1
b | . | PATRONE | 0.2
p | adamhorn | HUPE3 | 1
p | arkplate | KENNZEICHEN3 | 1
p | grillguard | K_RAMMSCHUTZ | 1.3
p | gyropharemount | HALTER | 1
p | trailer_neck | SCHWANENHALS | 1
p | oversized | PLANE | 0.4
p | wheel_shaft | K_ACHSE | 1
p | adamrevolver | REVOLVER | 1
p | ammobox | B_MUNITION | 1.5
p | container | B_CONTAINER | 1.5
p | microwave | B_MIKROWELLE | 1
p | crate | B_KISTE_HOLZ | 1
r | concrete | W_BETONSTRASSE | 1
r | . | W_HOLZSTRASSE | 1
p | bed$ | LIEGE | 1
p | toilet | WC | 1
p:seat | . | S_PKW | 1
p | handcar | R_BAHN | 0.7
p:wheel | . | R_LKW | rad
[mtsofficialpack]
b | 3700he | U_GRANATE_HE | 0.5
b | 3700solid | U_GRANATE_AP | 0.5
b | . | PATRONE* | schuss
d | beacon_top | D_LEUCHTTURM_SPITZE | 1
d | beacon_tower | D_GITTERMAST | 1
d | crashbarrier | D_LEITPLANKE | 1
d | fluid(un)?loader | D_PUMPE | 1
d | fuelpump | D_ZAPFSAEULE_ALT | 1
d | item(un)?loader | D_LADER | 1
d | signalcontroller | D_STEUERSCHRANK | 1
d | telephonebooth | D_TELEFONZELLE | 1
d | trafficcone | D_LEITKEGEL | 1
p | beddump | A_KIPPER | 1
p | bedflat | A_PRITSCHE | 1
p | bedlogs | A_RUNGEN | 1
p | bedstake | A_PRITSCHE | 1.1
p | bumpersticker | AUFKLEBER3 | 1
p | hardtop | K_DACH | 1
p | vinyltop | K_STOFFDACH | 1
p | ft17turret | W_TURM_ALT | 0.5
p | m1919 | W_MG | 1.2
i | . | =instrument | 1
p | barrel | B_FASS | fach
p | brigbedbox | A_KOFFER | 1
p | crate | B_KISTE_HOLZ | fach
t | nuts|rods | SCHRAUBEN | 1
o | crossingsignal | V_BAHNUEBERGANG | 1
o | flashingsignal | V_AMPEL | 0.6
o | streetlight | V_LATERNE | 1
o | trafficsignal | V_AMPEL | 1
o | pole_core | V_PFOSTEN | 1
o | . | V_SCHILD | 1
p:pontoon | . | SCHWIMMER | 1
p | propellerrotor | P_ROTOR_ALT | 1
p | 2blade | P_FEST | prop
p | 3blade | P_LUFT | prop
p:seat | . | S_ALT | 1
p:skid | . | KUFE | 1
p:tread | . | KETTE | 0.8
p | wheellarge | R_LKW | rad
p:wheel | . | R_STAHL | rad
p | bristolmercury | M_STERN | z9
p | lycomingo360 | M_FLUG | z4
p | detroitdiesel | M_DIESEL_ALT | z6*1.3
p | franklin | M_FLUG | z6
p | pw610f | M_JET | 0.5
p | amci4 | M_OTTO_ALT | z4
[osog_city_car_parts]
p | izhp2|vaz1111 | M_OTTO_ALT | z2
p | audi_old_v5 | M_OTTO | z5
p | jgc_engine | M_OTTO | z8
p | nissan_engine | M_TURBO | z6
p:engine | volkswagen_engine|old_toyota|engine_m10 | M_OTTO | z4
p:engine | . | M_OTTO_ALT | z4
p | akkum | Z_BATTERIE | 1
p | vihlop | K_AUSPUFF | 1
p | nomer | KENNZEICHEN3 | 1
p | air_filter | Z_LUFTFILTER | 1
p | carbyurator | Z_VERGASER3 | 2
p | big_kuler | K_KUEHLER | 1
p | kuler | K_KUEHLER | 0.6
p | kpp | Z_GETRIEBE3_MAN | 1
p | generater | Z_LICHTMASCHINE | 1
p | bagazhnik | K_DACHTRAEGER | 1
p | seat_b(ack)?$ | S_BANK | 1
p | (bmw|audi|jgc|nissan).*seat | S_LEDER | 1
p | (volkswagen|toyota).*seat | S_PKW | 1
p:seat | . | S_ALT | 1
p | (bmw|audi|jgc|nissan|vw).*wheel | R_ALU | rad
p:wheel | . | R_STAHL | rad
[potatpacc]
b | 20mm|30mm|22mm | PATRONE_SPRENG | 12
b | agm158 | U_MARSCHFLUGKOERPER | 1
b | aim9x | U_LUFTRAKETE | 1.2
b | aim9|k74 | U_LUFTRAKETE | 1
b | aim54 | U_RADARRAKETE | 2
b | (aim7|k77|amraam) | U_RADARRAKETE | 1.3
b | kh31 | U_RADARRAKETE | 2.4
b | baguette | U_BAGUETTE | 1
b | flares | U_FACKELN | 2
b | nuke | U_ATOMBOMBE | 1
b | jdam|gbubomb | U_LENKBOMBE | 1
b | gbubig | U_LENKBOMBE | 2
b | fab100 | U_BOMBE | 0.5
b | rocket | U_RAKETE | 1.5
b | zapsdfs | U_PFEIL | 1
b | zheatfs | U_HOHLLADUNG | 1.1
d | screen | Z_ANZEIGE | 1
d | stealthpaint | Z_TARNBESCHICHTUNG | 1
d | steelbeams | Z_STAHLTRAEGER | 1
d | steel | Z_FLUGZEUGSTAHL | 1
d | wires | Z_VERKABELUNG | 1
d | circuit | Z_PLATINE3 | 1
d | glass | Z_GLAS_PANZER | 1
d | metalpanel | Z_FLUGPANEEL | 1
d | plate | Z_PANEEL_STAHL | 1
d | rivets | Z_NIETEN | 1
d | rubber | Z_GUMMI | 1
d | seeker | Z_SUCHKOPF | 1
d | radar | Z_RADAR_FLUG | 1
p | turretl | W_TURM | 1.4
p | (gsh30|harriergun|leogun) | W_MK | kal25
p | (f104gun|f35gun) | W_GATLING | 1
p | bombrailfront | W_BOMBENSCHLOSS | 2.5
p | (fab100|jdam) | W_BOMBENSCHLOSS | 1.2
p | gbu | W_LENKBOMBENSCHLOSS | 1.5
p | rocketpod | W_RAKETENPOD | 1.5
p | agm158|kh31 | W_LENKBOMBENSCHLOSS | 1.5
p | f14aim54|f104tworail|amraamrail | W_SCHIENE | 2.2
p:gun | . | W_SCHIENE | 1.3
i | f35hud | I_HUD | 1
i | weaponsindicator|missiledirection|rwr | I_WAFFEN | 1
i | pfd | I_GLASCOCKPIT | 1
i | ^(fuel|heading|engine)$|/(fuel|heading|engine)$ | I_GLASCOCKPIT | 1
i | . | =instrument | 1
p:interactable | . | B_TANK_FLUG | fach
p:propeller | . | P_HOLZ | prop
p | f35seat | S_SCHLEUDER | 1
p | xcubseat | S_FLUG | 1
p:seat | . | S_PILOT | 1
p:tread | . | KETTE | 1.8
p | bleriotwheel | R_SPEICHEN | rad
p:wheel | . | R_FLUG | rad
p | o-360 | M_FLUG | z4
p | bleriotengine | M_STERN | z3
p | leoengine | M_DIESEL | z16
p | pegasus_nozzle | Z_SCHUBDUESE | 1
p | j79 | M_JET | 1.6
p | pw135 | M_JET | 2.6
p | pegasus | M_JET | 1.8
p | (gef110|al31) | M_JET | 2.1
[randallag]
d | bunkersilo|grainpit | D_GRUBE | 1
d | silo$ | D_SILO | 1
d | effectorbench | D_WERKBANK | 1
d | shed | D_SCHUPPEN | 1
p | chiselplow|moldboard | E_PFLUG | 1
p | header | E_SCHNEIDWERK | breite
p | manureblade | E_STREUER | 1
p | planterrow | E_SAEEINHEIT | 1
p | manurepile | B_GRUBE | 1
p | seedhopper | B_SAATGUT | 1
[sausesaigpfdpack]
i | . | I_GLASCOCKPIT | 1
[tesp]
t | . | V_BLECH | 1
o | highway|express|city|detour | V_TAFEL | 1
o | . | V_SCHILD | 1
[turbosfoods]
d | soda_fountain | D_SODASPENDER | 1
d | burger | D_GRILLSTATION | 1
t | knife | MESSER3 | 1
t | carbonator | N_KARBONATOR | 1
t | hamburger | N_BURGER | 1
t | bepis|conke | N_COLA | 1
t | juice | N_SAFT | 1
t | soda | N_LIMO | 1
t | bacon | N_ESSEN | 1
[turbosparts]
d | radio | D_RADIO_ALT | 1
d | workbench | D_WERKBANK | 1
d | brand_sign | D_MARKENSCHILD | 1
p | chevron_roof | K_SCHIEBEDACH | 1
p | flag | FAHNE3 | 1
p | decal | DEKORSTREIFEN | 1
p | ft_oven | B_HERD | 1
p | ft_sink | B_SPUELE | 1
p | ftsign | WERBETAFEL | 0.7
i | . | I_BLINKER | 1
p | foodcrate | B_KISTE_HOLZ | 1
t | . | FOLIERUNG | 1
p | picklewheel | R_ESSIGGURKE | 1
p | spider_wheel | R_ALU | rad
p:wheel | . | R_SPORT | rad
[unucivil]
b | . | SCHROT | 0.6
p | . | FLINTE | 1
t | . | HANDBUCH | 1
[unucustom]
p | pedal(brake|gas) | K_PEDAL | 1
p | shiftknob | K_SCHALTKNAUF | 1
p | steeringwheel | K_LENKRAD_SPORT | 1
p | aircleaner | Z_LUFTFILTER | 1.5
p | intakemanifold | Z_KOMPRESSOR | 1
p | door.*double | K_ALT_TUER | 1.6
p | door | K_ALT_TUER | 1
p | hood | K_ALT_HAUBE | 1
p | suspension.*(4wd|solidaxle) | K_FAHRWERK_ALLRAD | 1
p | suspension.*(tandem|dually) | K_FAHRWERK | 1.6
p | suspension | K_FAHRWERK | 1
p | towflatbed|bed.*_tow | A_ABSCHLEPP | 1
p | utility | A_WERKSTATT | 1
p | bucket | A_KRAN | 1
p | crewcab | A_KABINE | 1
p | truckbed_container | AUFBAU_CONTAINER | 1
p | firetruck | A_FEUERWEHR | 1
p | tanker | A_TANK | 1.4
p | flatbed | A_PRITSCHE | 1.2
p | stepside | A_PRITSCHE | 0.8
p | observationdeck | A_AUSSICHT | 1
p | heavy | K_RAMMSCHUTZ | 1.4
p | trencher | E_FRAESE | 1
p | loader | E_SCHAUFEL | 1
[unudecor]
d | machine | D_LACKMASCHINE | 1
d | modelairship | D_SPIELZEUGMODELL | 1
d | reelcomputer | D_BANDLAUFWERK | 1
d | refrigerator | B_KUEHLSCHRANK | 1
d | sofa | D_SOFA | 1
d | traffictube | D_LEITKEGEL | 1
d | . | D_ABSPERRUNG | 1
p | . | PLATTENSPIELER | 1
[unumilitary]
b | railgun | U_RAIL | 1
b | bomb | U_BOMBE | 1
b | . | PATRONE* | schuss
d | . | SOLDAT | 1
p | flag | FAHNE3 | 1
p | idplate|sign_ | SCHILDTAFEL | 1
p | cargohook | HAKEN | 1.5
p | locust | W_BOMBENSCHLOSS | 1.2
p | dualm50 | W_MG | 3
p | (m50cal|stinger) | W_MG | 1.5
p | mosquito | W_MK | 1
p | barrel_cicada | W_ROHR | 1.3
p | pantherx | W_RAIL_TURM | 1
p | rifle1 | GEWEHR | 1
p | crate | B_KISTE_METALL | fach
[unuparts]
b | . | U_LOESCHMITTEL | 1
d | cutout | PAPPAUFSTELLER | 1
d | fuelpump | D_ZAPFSAEULE_ALT | 1
d | signalcontroller | D_STEUERSCHRANK | 1
d | currency | GELDSCHEIN | 1
d | container | B_CONTAINER | 1
d | emblem | ZIERFIGUR | 1
d | sign_unu_neon|sign_pack | D_LEUCHTREKLAME | 1
d | aircleaner | Z_LUFTFILTER | 1
d | battery | Z_BATTERIE | 1
d | belt | Z_RIEMEN | 1
d | brakes_disk | Z_SCHEIBENBREMSE | 1
d | brakes_drum | Z_TROMMELBREMSE | 1
d | bullets | Z_GESCHOSSE | 1
d | cylinder | Z_ZYLINDERKOPF | 1
d | decor_unu_door | K_ALT_TUER | 0.8
d | engineblock | Z_MOTORBLOCK_GUSS | 1
d | exhaustmanifold | Z_KRUEMMER | 1
d | decor_unu_fan | Z_LUEFTER | 1
d | fender_fiberglass | K_GFK | 1
d | fender | K_KOTFLUEGEL | 0.8
d | generator | Z_LICHTMASCHINE | 1
d | girder_airship | Z_TRAEGER_LUFTSCHIFF | 1
d | girder_aluminum | Z_HOLM | 1
d | hubs | Z_NABENSATZ | 1
d | intakemanifold | Z_ANSAUGROHR | 1
d | oilpan | Z_WANNE | 1
d | paint | Z_LACK | 1
d | panel_aluminum | Z_PANEEL_ALU | 1
d | panel_cloth | Z_PANEEL_STOFF | 1
d | panel_fiberglass | Z_PANEEL_GFK | 1
d | panel_steel | Z_PANEEL_STAHL | 1
d | piston | Z_KOLBEN3 | 1
d | sparkplug | Z_ZUENDKERZEN | 1
d | springs_coilover | Z_DAEMPFER | 1
d | springs_leaf | Z_BLATTFEDER | 1
d | steeringwheel | Z_LENKRAD_UNU | 1
d | valvecover | Z_DECKEL | 1
d | waterpump | Z_WASSERPUMPE | 1
p:engine | . | =unu_motor | 1
p | frame_unu | Z_FAHRGESTELL_TRIN | 0.8
p | part_unu_tire_compact | REIFEN3 | 0.8
p | part_unu_tire_.*offroad | REIFEN3 | 1.4
p | part_unu_tire | REIFEN3 | 1
p | chains | SCHNEEKETTE | 1
p | hubcap | RADKAPPE | 1
p | transmission_manual | Z_GETRIEBE3_MAN | 1
p | transmission | Z_GETRIEBE3_AUTO | 1
p | (part_alex|part_steve|drprofluigi) | FIGUR3 | 1
p | canvastop | K_STOFFDACH | 1
p | accessory_door | K_ALT_TUER | 1
p | fenderskirt | K_KOTFLUEGEL | 0.5
p | floorshifter | K_SCHALTHEBEL | 1
p | hardtop | K_DACH | 1
p | accessory_radio | RADIO3 | 1
p | roofrack | K_DACHTRAEGER | 1
p | seatbelt | K_GURT | 1
p | stakeside | A_RUNGEN | 0.6
p | visor | K_BLENDE | 1
p | flagsmall | FAHNE3 | 1
p | bumpersticker | AUFKLEBER3 | 1
p | busadvert_poster | D_PLAKAT | 1
p | busadvert_sign | WERBETAFEL | 0.7
p | licenseplate | KENNZEICHEN3 | 1
p | pushbar | K_RAMMSCHUTZ | 0.7
p | radioaddon_cb | FUNK_CB | 1
p | recordplayer | PLATTENSPIELER | 1
p | gyrophare | L_BLAULICHT | 1
p | lightbar | L_BALKEN | 1
p | siren | SIRENE3 | 1
p | carburetor_1 | Z_VERGASER3 | 1
p | carburetor_2 | Z_VERGASER3 | 2
p | carburetor_4 | Z_VERGASER3 | 3.5
p | distributer | Z_VERTEILER | 1
p | part_unu_fan | Z_LUEFTER | 1
p | generator_12v | Z_LICHTMASCHINE | 1
p | aircleaner | Z_LUFTFILTER | 1
p | camshaft | Z_NOCKENWELLE | 1
p | crankshaft | Z_KURBELWELLE | 1
p | cylinderhead | Z_ZYLINDERKOPF | 1
p | exhaustmanifold | Z_KRUEMMER | 1
p | intakemanifold | Z_ANSAUGROHR | 1
p | oilpan | Z_WANNE | 1
p | enginepart_unu_piston | Z_KOLBEN3 | 1
p | sparkplug | Z_ZUENDKERZEN | 1
p | timingcover | Z_STEUERDECKEL | 1
p | valvecover | Z_DECKEL | 1
p | valvetrain | Z_VENTIL | 1
p | waterpump | Z_WASSERPUMPE | 1
p | bodypart_unu_bumper | K_ALT_STOSSSTANGE | 1
p | bodypart_unu_door | K_ALT_TUER | 1
p | fascia | K_ALT_ARMATUR | 1
p | fender_fiberglass | K_GFK | 1
p | fender_steel | K_KOTFLUEGEL | 1
p | grille | K_ALT_GRILL | 1
p | hood | K_ALT_HAUBE | 1
p | radiator | K_KUEHLER | 1
p | runningboard | K_TRITTBRETT | 1
p | suspension | K_FAHRWERK | 1
p | tailgate|trunklid | K_ALT_KLAPPE | 1
p | truckbed | A_PRITSCHE | 0.8
p | windshield | K_WINDSCHUTZ | 1
p | enginestand | D_MOTORSTAENDER | 1
p | tiremachine | D_REIFENMASCHINE | 1
p | cargohook | HAKEN | 1
p | toolchest | WERKZEUGWAGEN | 1
p | turboencabulator | D_ENCABULATOR | 1
p | record_ | SCHALLPLATTE | 1
p | connection_ | HUBGESTELL | 1
p:gun | . | W_LOESCHER | 1
i | . | =instrument | 1
p | jerrycan | B_KANISTER | 1
p | barrel_metal | B_FASS | 1
p | barrel_wooden | B_FASS_HOLZ | 1
p | part_unu_container | B_CONTAINER | 1
p | crate_ammo | B_MUNITION | 1
p | crate_metal | B_KISTE_METALL | 1
p | crate_wooden | B_KISTE_HOLZ | 1
p | luggage | B_KOFFER | 1
p | tanklarge | A_TANK | 1.4
p | accessory_tank | A_TANK | 1
p | casket | B_SARG | 1
t | assembly_vehicle|turboencabulator | HANDBUCH | 1
t | screwdriver | SCHRAUBENDREHER | 1
o | trafficsignal_unu_semaphore | V_SIGNALFLUEGEL | 1
o | trafficsignal | V_AMPEL | 1
o | pole_unu_slim | V_PFOSTEN | 0.7
o | . | V_PFOSTEN | 1
p | handcrank | P_KURBEL | 1
p | propeller_w | P_BOOT | 0.8
p | rotor | P_ROTOR | 1.3
p:propeller | . | P_LUFT | prop
p | seat_invisible | UNSICHTBAR | 1
p | seat_standing | S_STEH | 1
p | seat_bus | S_BUS | 1
p | seat_moped | S_ZWEIRAD | 1
p | seat_airliner | S_FLUG | 1
p | seat_pilot | S_PILOT | 1
p | seat_turret | S_PANZER | 1
p | seat_budget | HOCKER | 1
p:seat | . | S_ALT | 1
p | trailersupport | HEBER | 0.7
p:skid | . | KUFE | 0.7
p | tread_small | KETTE | 0.5
p:tread | . | KETTE | 1
p | wheel_vintage_wood | R_HOLZ | rad
p | wire | R_SPEICHEN | rad
p | wheel_truck | R_LKW | rad
p | wheel_tractor | R_TRAKTOR | rad
p | wheel_invisible | UNSICHTBAR | 1
p | wheel_scooter | R_ZWEIRAD | 0.5
p | wheel_aircraft | R_FLUG_ALT | rad
p | cinderblock | BETONSTEIN | 1
p | offroad | R_GELAENDE | rad
p:wheel | . | R_STAHL | rad
[w44]
p | duckbill | W_GEGENGEWICHT | 1
p | skirt | W_SCHUERZE | 1
p | casement | W_KASEMATTE | 1
p | su100_barrel | W_ROHR | 1.35
p | su85_barrel | W_ROHR | 1.15
p | barrel$ | W_ROHR | 1
p | /mg_[^/]*$ | W_MG | 1
p | turret[^/]*$ | W_TURM_ALT | kal75
p:interactable | . | W_LADETROMMEL | 1
p:seat | . | S_PANZER | 1
p | track_large | KETTE | 1.4
p:tread | . | KETTE | 1
p | khv_2 | M_DIESEL_ALT | z12
p | hl_120 | M_OTTO_ALT | z12
p | r_975 | M_STERN | z9
[warkpavement]
p | blade_plow | E_PFLUG | 1
p | header | E_SCHNEIDWERK | breite
p | snowplow | E_SCHILD | 1
p:wheel | . | R_TRAKTOR | rad
'''

# Bauteile der Packs (Muster am Registry-Namen) ersetzen das gleiche Bauteil der Vorlage (IAV): nicht zwei Sorten Kolben
STATT = [(re.compile(m), keys) for m, keys in [
    (r'piston|aircraftcylinder', ('iav_kolben', 'iav_kolben_schwer')), (r'sparkplug', ('iav_zuendkerzen',)),
    (r'crankshaft', ('iav_kurbelwelle', 'iav_kurbelwelle_schwer')), (r'unu_generator', ('iav_lichtmaschine',)),
    (r'brakes_|brake_d', ('iav_trommelbremse', 'iav_scheibenbremse')), (r'springs_leaf', ('iav_blattfeder',)),
    (r'springs_coilover', ('iav_schraubenfeder',)), (r'engineblock|cylinder', ('alublock', 'eisenblock'))]]

REGELN = {}
_pack = None
for _z in TEXT.strip().splitlines():
    if not _z.strip():
        continue
    if _z.startswith('['):
        _pack = REGELN.setdefault(_z.strip()[1:-1], [])
        continue
    _p = [p.strip() for p in _z.split(' | ')]
    if len(_p) != 4:
        raise SystemExit('Regel unvollstaendig: ' + _z)
    _pack.append((_p[0], re.compile(_p[1]), _p[2], _p[3]))
REGELN = {k: v for k, v in REGELN.items() if v}
PACKS3 = tuple(REGELN)

TYP = {'p': 'parts', 'b': 'bullets', 'i': 'instruments', 't': 'items', 'd': 'decors', 'r': 'roads', 'o': 'poles'}

# ------------------------------------------------------------------------------------------------------------- Faktor t


def _klemme(x, lo, hi):
    return max(lo, min(hi, x))


def durchmesser(d):
    gr = dget(d, 'ground')
    w = dget(d, 'wheel')
    try:
        return float(gr.get('height') or w.get('diameter') or 0.7)
    except (TypeError, ValueError):
        return 0.7


def eisen_im_rezept(z0):
    return sum(q for iv, q in z0 if 'iron' in iv or 'plate' in iv)


def faktor(s, d, z0, sys_):
    """Faktor t aus der Regel (siehe oben)"""
    mal = 1.0
    if '*' in s:
        s, m = s.split('*')
        mal = float(m)
    if re.match(r'^[\d.]+$', s):
        return float(s) * mal
    if s == 'rad':
        return _klemme((durchmesser(d) / 0.7) ** 1.5, 0.4, 5.0) * mal
    if s.startswith('z'):
        return _klemme(float(s[1:]) / 4.0, 0.25, 5.0) * mal
    if s.startswith('kal'):
        dia = dget(d, 'gun').get('diameter') or dget(d, 'bullet').get('diameter') or float(s[3:])
        return _klemme(float(dia) / float(s[3:]), 0.4, 2.5) * mal
    if s == 'fach':
        u = dget(d, 'interactable').get('inventoryUnits') or 3
        return _klemme((float(u) / 3.0) ** 0.7, 0.5, 6.0) * mal
    if s == 'prop':
        return _klemme(float(dget(d, 'propeller').get('diameter') or 80) / 79.0, 0.3, 3.0) * mal
    if s == 'breite':
        return _klemme(float(dget(d, 'effector').get('blocksWide') or 2) / 3.0, 0.5, 3.0) * mal
    if s == 'schuss':
        b = dget(d, 'bullet')
        q, dia = float(b.get('quantity') or 1), float(b.get('diameter') or 7.62)
        return _klemme(q * (dia / 7.62) ** 2 / 30.0, 0.1, 16.0) * mal
    if s.startswith('eisen'):
        return _klemme(eisen_im_rezept(z0) / float(s[5:]), 0.4, 2.0) * mal
    if s == 'stufe':
        return float(re.search(r'(\d)', sys_).group(1))
    raise SystemExit('unbekannter Faktor: ' + s)


# --------------------------------------------------------------------------------------------------------------- Farben
FARBWORT = [
    ('halfgolden|golden|gold', 'gold'), ('bronze', 'bronzeplatte'), ('chrome|polished', 'chrom'),
    ('lightblue|skyblue|sky', 'farbe_hellblau'), ('lightgray|lightgrey|silver', 'farbe_hellgrau'),
    ('gunmetal|gray|grey|graphite', 'farbe_grau'), ('black|dark|tinted|smoked', 'farbe_schwarz'),
    ('white|cream', 'farbe_weiss'), ('red', 'farbe_rot'), ('blue|sea', 'farbe_blau'), ('lime', 'farbe_hellgruen'),
    ('green', 'farbe_gruen'), ('yellow|amber', 'farbe_gelb'), ('orange', 'farbe_orange'),
    ('purple', 'farbe_lila'), ('pink', 'farbe_rosa'), ('magenta', 'farbe_magenta'), ('cyan', 'farbe_cyan'),
    ('brown|leather|beige', 'farbe_braun'),
]
# Kuerzel von Leuchten: ..._b, _r, _rb, _y, _w
KURZFARBE = {'b': ['farbe_blau'], 'r': ['farbe_rot'], 'rb': ['farbe_rot', 'farbe_blau'], 'y': ['farbe_gelb'],
             'w': ['farbe_weiss']}
FARBIG = re.compile(r'^(R_|S_|L_|K_LICHT|K_LENKRAD|K_SPOILER|K_HAUBE|K_GRILL|K_KAEFIG|K_SCHMUTZ|V_|FELGE3|RADKAPPE|'
                    r'SCHLUESSEL|MESSER3|B_TASCHE|VORHANG|DUFTBAUM|KAPPE|P_LUFT|E_|I_|K_AUSPUFF|K_STOSS|B_SAATGUT)')


def farben(sys_, art):
    if not FARBIG.match(art):
        return []
    s = sys_.lower()
    if art.startswith(('L_', 'K_LICHT')):
        m = re.search(r'_(rb|b|r|y|w)(_\d)?$', s)
        if m:
            return KURZFARBE[m.group(1)]
    out, rest = [], s
    for wort, key in FARBWORT:
        m = re.search('(?:%s)(?=$|[^a-z]|drift|grip|cf|gt|carbon|partial|light|half|black|white|red|blue|green|gold|'
                      'silver|chrome|gray|dirty|lip|s4|lm)' % wort, rest)
        if m and (m.start() == 0 or wort != 'red' or not re.search(r'(tuned|stacked|layered|cove|inge|requeste|lau)$',
                                                                   rest[:m.start()])):
            out.append(key)
            rest = rest[:m.start()] + '#' + rest[m.end():]
        if len(out) == 2:
            break
    return out


# ------------------------------------------------------------------------------------------------- Funktionen der Packs
CARBON = re.compile(r'carbon|cf$|cf(?=gt$|$)|cf_|carb$|carb[lr]$|carb(?=\d)|carbonair')
RENNEN = re.compile(r'race|racer|drag(?!on)|gt3|track|timeattack|hillclimb|competi|lightweight|extreme|performance|'
                    r'nascar|pikes|supertrofeo|supergt|dtm|hardcore|pandem|voltex|varis|downhill|quartermile|gt500|'
                    r'performante|zbii|gtsr|specv|chassismount|highangle')
SERIE = re.compile(r'stock|oem|base$|backdate|police|original')
KLASSIK = re.compile(r'^(1967fordmustang|1967gt500|charger|camaro|c110)')
SUPER = re.compile(r'^(f40|huracan|viper|amggt|r35|997|m4|supra|rz34)')

CS_MOTOR = [  # Muster, Vorlage, Zylinder
    ('^997carrera', 'M_OTTO', 6), ('amggt', 'M_TURBO', 8), ('bmw3liters55gtsstage1', 'M_RENN', 6),
    ('bmw3liters', 'M_TURBO', 6), ('c110', 'M_OTTO_ALT', 6), ('camarosmallblockv8stage1', 'M_RENN', 8),
    ('camaro', 'M_OTTO_ALT', 8), ('civicengineitb', 'M_RENN', 4), ('civicengineturbo', 'M_TURBO', 4),
    ('civic', 'M_OTTO', 4), ('corradoengine2', 'M_KOMPRESSOR', 6), ('corrado', 'M_OTTO', 6),
    ('deltaengines4', 'M_RENN', 5), ('delta', 'M_TURBO', 4),
    ('smallblock3024v(blower|supercharged)', 'M_KOMPRESSOR', 8),
    ('smallblock3024vitb', 'M_RENN', 8), ('smallblock3024v', 'M_OTTO_ALT', 8), ('shelby52', 'M_KOMPRESSOR', 9),
    ('evo7', 'M_TURBO', 4), ('f40enginestage2', 'M_RENN', 10), ('f40enginestage1', 'M_RENN', 9), ('f40', 'M_TURBO', 8),
    ('huracan', 'M_RENN', 10), ('imprezamk3', 'M_TURBO', 4), ('hellephant', 'M_KOMPRESSOR', 10),
    ('chargerenginetoretto', 'M_KOMPRESSOR', 9), ('bugcatcher', 'M_KOMPRESSOR', 8), ('magnum440', 'M_OTTO_ALT', 9),
    ('mx5', 'M_OTTO', 4), ('passatr36', 'M_OTTO', 6), ('r32', 'M_TURBO', 6), ('rx7', 'M_WANKEL', 4),
    ('s12', 'M_OTTO', 4), ('s13', 'M_TURBO', 4), ('vindicator', 'M_KOMPRESSOR', 8), ('sn95', 'M_OTTO', 8),
    ('supra', 'M_TURBO', 6), ('toyota4age', 'M_OTTO', 4), ('viperenginezbii', 'M_RENN', 12), ('viper', 'M_OTTO', 10),
    ('vr30|vr38', 'M_TURBO', 6)]


def name_von(d):
    """Anzeigename (ohne Formatzeichen); Teile mit Varianten tragen ihn in der ersten Variante"""
    subs = [sd for sd in (d.get('definitions') or []) if isinstance(sd, dict)]
    n = dget(d, 'general').get('name') or (subs[0].get('name') if subs else '') or ''
    return re.sub(r'\u00a7.', '', str(n))


def cs_teil(typ, sys_, d, z0):
    """Craftspeed: Karosserie, Licht, Sitze und Motoren nach dem Steckplatz (general.customType) und dem Namen"""
    s = sys_.lower()
    titel = name_von(d).lower()
    kind = part_kind(d)[0]
    if kind == 'engine':
        for m, art, zyl in CS_MOTOR:
            if re.search(m, s):
                return art, zyl / 4.0
        return None, 'keine Regel'
    if kind == 'wheel':
        art = 'R_CARBON' if SUPER.match(s) and re.search('f40|huracan|specv|gts$', s) else \
            'R_SPORT' if SUPER.match(s) or re.search(r'gts|m4|1967gt500|evo9mr|deltawheels4|r33', s) else \
            'R_STAHL' if KLASSIK.match(s) else 'R_ALU'
        return art, faktor('rad', d, z0, s)
    if kind == 'seat':
        if 'rearseat' in s or s.endswith('seatr'):
            return 'S_BANK', 1.0
        if 'bucket' in s or SUPER.match(s) or 'gts' in s or 'hellraiser' in s:
            return 'S_SCHALE', 1.0
        return ('S_ALT' if KLASSIK.match(s) else 'S_PKW'), 1.0
    ct = str(dget(d, 'general').get('customType') or '').lower()
    carbon = bool(CARBON.search(s) or re.search(r'carbon (side|deck)', titel))
    serie = bool(SERIE.search(s) or re.search(r'\bstock\b|\boem\b', titel))
    rennen = bool(RENNEN.search(s))
    alt = bool(KLASSIK.match(s))
    t = 1.3 if SUPER.match(s) else 1.0
    # ohne Zusatz am Namen: das Serienteil
    if not serie and not carbon and re.search(r'(bumper|hood|spoiler|sideskirts?|exhaust|grille?|lights?|seats?|roof|'
                                              r'door|tails|cover)$', s) and not rennen:
        serie = True
    k = ct + ' ' + s
    if ct == 'steeringwheel' or 'steeringwheel' in s:
        return ('K_LENKRAD_CARBON' if carbon else 'K_LENKRAD_HOLZ' if 'wood' in s else
                'K_LENKRAD' if serie or KLASSIK.match(s) else 'K_LENKRAD_SPORT'), 1.0
    if 'lightbar' in s:
        return 'L_BALKEN', 0.7 if 'small' in s else 1.0
    if 'christmastree' in s:
        return 'WEIHNACHTSBAUM', 1.0
    if 'interior' in s:
        return 'K_INNENRAUM', 1.0
    if 'oilcooler' in s:
        return 'K_KUEHLER', 0.8
    if 'mudflap' in s:
        return 'K_SCHMUTZFAENGER', 1.0
    if 'bodykit' in ct:
        return 'K_BODYKIT', 1.5
    if 'wheeliebar' in s:
        return 'K_KAEFIG', 0.6
    if 'strutbrace' in s:
        return ('K_STREBE_CARBON' if carbon else 'K_STREBE'), 1.0
    if 'foglights' in ct:
        return 'K_LICHT_ZUSATZ', 1.0
    if 'louvers' in s:
        return 'K_LAMELLEN', 1.0
    if 'cage' in s:
        gross = bool(re.search('8point|raceday|pro$|full', s))
        return ('K_KAEFIG_TITAN' if re.search('8point|raceday|pro$', s) else 'K_KAEFIG'), 1.3 if gross else 1.0
    if 'window' in s:
        return ('K_DACH_CARBON' if carbon else 'K_FENSTER'), 1.0
    if 'enginecover' in ct:
        return ('K_HECKKLAPPE' if 'stock' in s else 'K_SPOILER_SPORT'), 1.3
    if 'delete' in s or 'filler' in s:
        return 'K_BLENDE', 1.0
    if 'taxisign' in s:
        return 'L_DACHSCHILD', 1.0
    if 'roofrack' in s:
        return 'K_DACHTRAEGER', 1.0
    if re.search(r'(headlight|flight|frontlight|f40lights)', k):
        if 'cover' in s or 'lid' in s:
            return ('K_HAUBE_CARBON' if carbon else 'K_BLENDE'), 1.0
        return ('K_LICHT_ALT' if alt and 'led' not in s else 'K_LICHT_VORN'), t
    if re.search(r'rlights?r?$', ct) or re.search(r'rearlight|tails$|rearcluster|rearpanel', s):
        if 'rearpanel' in s:
            return ('K_GRILL_CARBON' if carbon else 'K_BLENDE'), 1.0
        return 'K_LICHT_HINTEN', t
    if re.search(r'bumper|frontlip', ct):
        art = ('K_STOSSFAENGER_CARBON' if carbon else 'K_ALT_STOSSSTANGE' if serie and alt else
               'K_STOSSFAENGER' if serie else 'K_STOSSFAENGER_CARBON' if rennen and SUPER.match(s) else
               'K_STOSSFAENGER_SPORT')
        if s.endswith('lip') or 'frontlip' in s:
            art = 'K_LIPPE'
        return art, t
    if re.search(r'roofscoop|scoop|roofvent|#vent', k) and 'hood' not in ct:
        return 'K_DACHHUTZE', 1.0
    if 'spoiler' in ct or 'wing' in ct:
        return ('K_SPOILER_CARBON' if carbon or rennen else 'K_SPOILER' if serie or 'plastic' in s or 'ducktail' in s
                else 'K_SPOILER_SPORT'), t
    if 'sideskirt' in ct:
        return ('K_SCHWELLER_CARBON' if carbon else 'K_SCHWELLER' if serie or 'rubber' in s else
                'K_SCHWELLER_SPORT'), t
    if 'exhaust' in ct:
        return ('K_AUSPUFF_TITAN' if carbon or 'titan' in s or 'hks' in s else 'K_AUSPUFF' if serie else
                'K_AUSPUFF_SPORT'), t
    if 'grill' in k and re.search('headlight', titel) and not carbon:
        return ('K_GRILL_LICHT' if alt else 'K_LICHT_VORN'), 1.0
    if 'grill' in k:
        return ('K_GRILL_CARBON' if carbon else 'K_ALT_GRILL' if alt else 'K_GRILL'), 1.0
    if 'convertibletop' in ct or 'softtop' in s:
        return 'K_STOFFDACH', 1.0
    if 'sunroof' in ct:
        return 'K_SCHIEBEDACH', 1.0
    if 'roof' in ct:
        if 'spoiler' in s:
            return ('K_SPOILER_CARBON' if carbon else 'K_SPOILER_SPORT'), 1.0
        return ('K_DACH_CARBON' if carbon or rennen else 'K_DACH'), 1.0
    if 'trunk' in ct:
        return ('K_HECKKLAPPE_CARBON' if carbon else 'K_HECKKLAPPE'), 1.0
    if 'hood' in ct:
        return ('K_HAUBE_CARBON' if carbon else 'K_ALT_HAUBE' if serie and alt else 'K_HAUBE' if serie else
                'K_HAUBE_SPORT'), t
    if 'door' in ct:
        return ('K_TUER_CARBON' if carbon or rennen else 'K_ALT_TUER' if alt else 'K_TUER'), 1.0
    if 'seat' in ct:
        return 'S_BANK', 1.0
    return None, 'keine Regel'


def cs_felge(typ, sys_, d, z0):
    s = sys_.lower()
    if 'steelie' in s:
        return 'R_STAHL', faktor('rad', d, z0, s)
    art = ('R_CARBON' if 'carbon' in s else 'R_SPORT' if re.search(
        r'te37|ce28|re30|lmgt4|superadvan|advanracing|genfn01|daytonatf|p1racing|forg|tarmac|rally|bbs|lmsilver|'
        r'superrs|gramlights|equip|540r|541r|ozracing|svolk|rays|enkei|gold|bronze', s) else 'R_ALU')
    return art, faktor('rad', d, z0, s) * (1.1 if 'drift' in s else 1.0)


def cs_instrument(typ, sys_, d, z0):
    s = sys_.lower()
    return ('I_KLASSISCH' if re.search('classic|retro|us_fuel', s) else 'I_DIGITAL' if 'modern' in s else
            'I_SPORT' if re.search('italian|20sjap', s) else 'I_ANALOG'), 1.0


def instrument(typ, sys_, d, z0):
    """Auto- und Flugzeuginstrumente nach dem Namen"""
    s = sys_.lower()
    if re.search(r'attitude|heading|turncoord|turnslip', s):
        return 'I_KREISEL', 1.0
    if re.search(r'_adf|_ils', s):
        return 'I_FUNK', 1.0
    if re.search(r'aircraft|gauge_a_|airspeed|altimeter|verticalspeed|liftreserve|flaps|fuelflow|_trim', s):
        return 'I_FLUG', 1.0
    if re.search(r'cyber|2000s|modern|blue|gear', s):
        return 'I_DIGITAL', 1.0
    if re.search(r'50s|unu|_blk|classic', s):
        return 'I_KLASSISCH', 1.0
    if 'boost' in s:
        return 'I_SPORT', 1.0
    return 'I_ANALOG', 1.0


def heli_instrument(typ, sys_, d, z0):
    s = sys_.lower()
    return ('I_HUD' if 'hud' in s else 'I_RADAR' if 'radar' in s else 'I_ANALOG' if 'park' in s else
            'I_GLASCOCKPIT' if re.search('pfd|enginefuel', s) else 'I_WAFFEN'), 1.0


BR_MOTOR = [('bmwe24', 'M_OTTO', 6), ('eleanor', 'M_OTTO', 2), ('kia', 'M_OTTO', 4), ('mercedesw124', 'M_OTTO', 6),
            ('gtrr35', 'M_TURBO', 6), ('911930', 'M_TURBO', 6), ('camry', 'M_OTTO', 4), ('volvo', 'M_TURBO', 4),
            ('golf', 'M_OTTO', 4), ('zaz', 'M_OTTO_ALT', 4)]


def blockyrage_motor(typ, sys_, d, z0):
    s = sys_.lower()
    for m, art, zyl in BR_MOTOR:
        if m in s:
            return ('M_RENN' if 'tuned' in s else art), zyl / 4.0
    return None, 'keine Regel'


GENERAL_MOTOR = [
    ('io-360|o-360|o235|lycoming', 'M_FLUG', 4), ('550|520', 'M_FLUG', 6), ('daloming', 'M_FLUG', 1),
    ('ai-24', 'M_WELLE', 7), ('ru19', 'M_JET', 2), ('jetski', 'M_AUSSENBORDER', 3),
    ('detroit|raba', 'M_DIESEL', 8), ('euro5|2l-te|2gd|4n15', 'M_DIESEL', 4), ('benzmotorwagen', 'MOTOR_URMOTOR', 2),
    ('a-831', 'M_GASTURBINE', 4), ('elektrowagen', 'M_ELEKTRO_ALT', 4), ('hr12', 'M_OTTO', 3),
    ('13b', 'M_WANKEL', 4), ('1gz', 'M_OTTO', 12), ('hemi|modular_v8|vortec', 'M_OTTO', 8),
    ('ecotec', 'M_KOMPRESSOR', 4), ('ma10et|4b11t|sr20det|ca18det|4g63t', 'M_TURBO', 4),
    ('rb25_det|rb26|vr30', 'M_TURBO', 6), ('prince|a10|a12', 'M_OTTO_ALT', 4), ('s20|l20|l28', 'M_OTTO_ALT', 6),
    ('1-jz|vq|l35|1-g-fe|s54|rb25|5m-ge|c30a', 'M_OTTO', 6), ('2l5', 'M_OTTO', 5), ('.', 'M_OTTO', 4)]


def general_motor(typ, sys_, d, z0):
    for m, art, zyl in GENERAL_MOTOR:
        if re.search(m, sys_.lower()):
            return art, zyl / 4.0


IPG_MOTOR = [('zonda|sian|one77|diablo', 'M_RENN', 12), ('288gto', 'M_TURBO', 8), ('s65', 'M_TURBO', 12),
             ('.', 'M_TURBO', 7)]


def ipg_motor(typ, sys_, d, z0):
    for m, art, zyl in IPG_MOTOR:
        if re.search(m, sys_.lower()):
            return art, zyl / 4.0


def trin_motor(typ, sys_, d, z0):
    s = sys_.lower()
    if 'bbq' in s:
        art = 'GRILL_KOHLE' if 'charcoal' in s else 'GRILL_ELEKTRO' if 'electric' in s else 'GRILL_DAMPF'
        return art, 1.6 if 'txs' in s else 1.0
    if 'biturbine' in s:
        return 'M_GASTURBINE', 1.0
    if 'boat' in s:
        return 'M_AUSSENBORDER', 2.0 if 'v8' in s else 1.0
    if 'electric' in s:
        return 'M_ELEKTRO', 0.4
    zyl = float(re.search(r'_[iv](\d+)', s).group(1))
    if 'diesel' in s:
        return 'M_DIESEL', zyl / 4.0 * 1.2
    return ('M_RENN' if 'trackprepared' in s else 'M_TURBO' if '_turbo' in s else 'M_OTTO'), zyl / 4.0


def unu_motor(typ, sys_, d, z0):
    s = sys_.lower().replace('unuparts_part_unu_engine_', '')
    if 'flathead_dkz' in s:
        return 'TUNING', 1.0
    if s.startswith('boat'):
        return 'M_AUSSENBORDER', 1.0
    if s == 'apu':
        return 'M_JET', 0.3
    m = re.match(r'j(\d+)t[jf]', s)
    if m:
        return 'M_JET', {'1018': 0.5, '2350': 1.0, '3283': 1.5, '34200': 2.6}[m.group(1)]
    if s == 'r09':
        return 'M_STERN', 9 / 4.0
    zyl = float(re.match(r'[hiv](\d+)', s).group(1))
    if 'diesel' in s or s == 'v08h':
        return 'M_DIESEL_ALT', zyl / 4.0
    if s.endswith('a'):
        return 'M_FLUG', zyl / 4.0
    if s.startswith(('h04', 'i02', 'i1m')) or 'aircooled' in s:
        return 'M_LUFTGEKUEHLT', zyl / 4.0
    return 'M_UNU', zyl / 4.0


def patrone(d):
    """Vorlage fuer Patronen nach Wirkung und Kaliber"""
    b = dget(d, 'bullet')
    typen = set(str(x).lower() for x in (b.get('types') or []))
    spreng, ap = 'explosive' in typen, 'armor_piercing' in typen
    gross = float(b.get('diameter') or 0) >= 20
    return ('PATRONE_AP_SPRENG' if spreng and ap else 'PATRONE_SPRENG' if spreng else
            'PATRONE_SCHWER_AP' if ap and gross else 'PATRONE_AP' if ap else 'PATRONE')


def klasse(pack, typ, path, sys_, d, z0):
    """-> (Vorlage, Faktor t) oder (None, Grund)"""
    k = '%s/%s' % ('/'.join(path.split('/')[:-1]), sys_)
    k = k.lower()
    kind = part_kind(d)[0] if typ == 'parts' else ''
    for wo, muster, art, t in REGELN.get(pack, ()):
        wo, _, nur = wo.partition(':')
        if TYP[wo] != typ or (nur and nur != kind) or not muster.search(k):
            continue
        if art == '-':
            return None, t
        if art.startswith('='):
            art, t = globals()[art[1:]](typ, sys_, d, z0)
            return (None, t) if art is None else (art, float(t))
        if art == 'PATRONE*':
            art = patrone(d)
        return art, faktor(t, d, z0, sys_)
    return None, 'keine Regel'


# ---------------------------------------------------------------------------------------------- Zusaetze nach dem Namen
def schildfarben(k):
    """Farben eines Verkehrszeichens nach Form, Ordner und Namen (k: pfad/systemname)"""
    if re.search(r'constr|detour|workzone', k):
        return ['farbe_orange', 'farbe_schwarz']
    if re.search(r'green|exit$|highway_(enter|exit)', k):
        return ['farbe_gruen', 'farbe_weiss']
    if re.search(r'stop(?!ping)|donotenter|do_not_enter|wrongway|no_entry|yield', k) and 'diamond' not in k:
        return ['farbe_rot', 'farbe_weiss']
    if re.search(r'diamond|warning|w\d+-\d', k):
        return ['farbe_gelb', 'farbe_schwarz']
    if 'yellow' in k:
        return ['farbe_rot', 'farbe_gelb'] if re.search('circle|triangle', k) else ['farbe_gelb', 'farbe_schwarz']
    if re.search(r'directions/blue|/blue|square|parking|bus_|only_|motorway|_blue|zone', k) and 'no_' not in k:
        return ['farbe_blau', 'farbe_weiss']
    if re.search(r'circle|triangle|crossbuck|noparking|no_', k):
        return ['farbe_rot', 'farbe_weiss']
    if re.search(r'city|route|express', k):
        return ['farbe_gelb', 'farbe_schwarz']
    if re.search(r'speed|regulatory|oneway|marker|rectangle|_black|white', k):
        return ['farbe_schwarz', 'farbe_weiss']
    return []


LACKIERUNG = {
    'adria': 'blau weiss', 'aerlingus': 'gruen weiss', 'alaska': 'blau gruen', 'ansett': 'blau weiss',
    'asiana': 'grau rot', 'austrian': 'rot weiss', 'azur': 'blau weiss', 'belavia': 'blau hellblau',
    'britishairways': 'blau rot', 'canada': 'rot schwarz', 'cea': 'rot blau', 'condor': 'gelb weiss',
    'continental': 'blau gelb', 'copa': 'blau weiss', 'delta': 'rot blau', 'flybe': 'lila weiss', 'iberia': 'rot gelb',
    'icelandair': 'blau gelb', 'janet': 'rot weiss', 'klm': 'hellblau weiss', 'lot': 'blau weiss',
    'lufthansa': 'blau gelb', 'northwest': 'rot grau', 'norwegian': 'rot weiss', 'qantas': 'rot weiss',
    'ryanair': 'blau gelb', 'southwest': 'blau orange', 'tui': 'hellblau rot', 'united': 'blau weiss',
    'miners': 'braun gelb', 'krunchies': 'orange weiss', 'gobblr': 'rot braun', 'sb': 'rosa gruen'}
# Hauslack je Auto: Muster am Systemnamen, Farbe, Pigment- oder Effektmetall - so braucht jede Marke eigene Metalle
AUTOLACK = [(re.compile(m), 'farbe_' + f, e) for m, f, e in [
    ('^1967', 'rot', 'zinn'), ('^charger', 'orange', 'uran'), ('^camaro', 'orange', 'cer'),
    ('^c110', 'weiss', 'zink'), ('^997|911', 'gelb', 'praseodym'), ('^ae86', 'schwarz', 'titan'),
    ('^amggt|s65', 'gelb', 'bismut'), ('^civic', 'weiss', 'antimon'), ('^huracan|sian|diablo', 'gruen', 'chrom'),
    ('^m4', 'hellblau', 'indium'), ('^mx5', 'rot', 'cadmium'), ('^r32', 'grau', 'osmium'), ('^r35', 'orange', 'erbium'),
    ('^rx7', 'gelb', 'vanadium'), ('^rz34|zproto', 'blau', 'neodym'), ('^supra|grsupra', 'gelb', 'nickel'),
    ('^viper', 'rot', 'selen'), ('^corrado', 'rot', 'europium'), ('^delta', 'weiss', 'barium'),
    ('^evo9', 'grau', 'ruthenium'), ('^evo7', 'rot', 'tellur'), ('^impreza', 'blau', 'kobalt'),
    ('^passat', 'blau', 'lanthan'), ('^s12', 'rot', 'samarium'), ('^s13', 'hellgruen', 'holmium'),
    ('^sn95', 'gelb', 'cadmium'), ('^f40|288gto', 'rot', 'gold'), ('bmwe24', 'grau', 'palladium'),
    ('kiasorento', 'weiss', 'strontium'), ('mercedesw124', 'grau', 'rhodium'), ('gtrr35', 'weiss', 'erbium'),
    ('camry|aurion', 'hellgrau', 'silber'), ('volvos60', 'blau', 'yttrium'), ('golf1', 'gruen', 'nickel'),
    ('zaz', 'orange', 'mangan'), ('pilocrap', 'braun', 'mangan'), ('unu_', 'rot', 'kupferbarren')]]
# Felgenhersteller: seltene Erden und andere Zusaetze der Leichtmetalllegierung (Magnesium mit Yttrium, Neodym ...
# wie bei WE43 oder Elektron 21)
FELGENLEGIERUNG = [(re.compile(m), e) for m, e in [
    ('5zigen', 'gadolinium'), ('adrm', 'zirkon'), ('ats(classic|dtm|emotion)', 'cer'), ('advantiracing', 'lanthan'),
    ('torqthrust|americanracing', 'kupferbarren'), ('bbs', 'yttrium'), ('bola', 'zinn'), ('borbet', 'mangan'),
    ('centerline', 'beryllium'), ('enkei', 'neodym'), ('fifteen52', 'wolfram'), ('grenade', 'bismut'),
    ('hre54', 'hafnium'), ('hayashi', 'praseodym'), ('impul', 'erbium'), ('iforged', 'vanadium'),
    ('japanracing', 'calcium'), ('lowenhart', 'silber'), ('momo', 'kobalt'), ('mazdaspeed', 'terbium'),
    ('mugen', 'holmium'), ('ozracing', 'lithium'), ('nismo', 'rhenium'), ('rays', 'dysprosium'),
    ('watanabe', 'thulium'), ('racinghart', 'antimon'), ('rota', 'strontium'), ('ssr', 'samarium'),
    ('spoon', 'tantal'), ('tsw', 'europium'), ('tws', 'lutetium'), ('work', 'niob'), ('yokohama', 'ytterbium'),
    ('zito', 'barium')]]
LACKTEIL = re.compile(r'^K_(STOSSFAENGER(_SPORT)?|HAUBE(_SPORT)?|HECKKLAPPE|TUER|SCHWELLER(_SPORT)?|SPOILER(_SPORT)?|'
                      r'KOTFLUEGEL|DACH|BODYKIT|LIPPE|ALT_(HAUBE|TUER|KLAPPE)|BLENDE|LAMELLEN|DACHHUTZE)$')
DUFT = {'vanilla': 'vanille', 'watermelon': 'glitzermelone', 'leather': 'leder', 'blackice': 'zitrone',
        'russia': 'honig', 'fresh': 'limette'}


def zusatz(typ, path, sys_, art):
    """-> (Farben, die die Zeile "farbstoff" ersetzen; weitere Zutaten (schluessel, menge, prio))"""
    s = sys_.lower()
    k = ('/'.join(path.split('/')[:-1]) + '/' + sys_).lower()
    farbe, mehr = [], []
    if art in ('V_SCHILD', 'V_TAFEL'):
        farbe = schildfarben(k)
    elif art == 'FOLIERUNG':
        for name, f in LACKIERUNG.items():
            if s.endswith(name):
                farbe = ['farbe_' + x for x in f.split()]
    else:
        farbe = farben(s, art)
    if art.startswith(('PATRONE', 'U_BRAND', 'U_URAN')):
        if 'tracer' in s or 'heit' in s:
            mehr += [('strontium', 1, 1), ('phosphor', 1, 2)]
        if re.search('inc[ei]ndiary|_hei', s):
            mehr += [('magnesium', 1, 1), ('phosphor', 2, 2)]
    if art.startswith('R_') and re.match('wheeld|customwheel', s):
        mehr += [(e, 1, 1) for m, e in FELGENLEGIERUNG if m.search(s)][:1]
    if LACKTEIL.match(art):
        name = re.sub(r'^br(?=[a-z])', '', s)
        for m, f, e in AUTOLACK:
            if m.search(name):
                farbe = farbe or [f]
                mehr.append((e, 1, 1))
                break
    if art == 'DUFTBAUM':
        mehr += [(z, 1, 1) for n, z in DUFT.items() if n in s][:1]
    if art == 'SOLDAT':
        mehr += [('gummi', 2, 1), ('kohlenstaub', 2, 1)] if 'nbc' in s else [('farbe_blau', 2, 1)] if 'police' in s \
            else [('gold', 1, 1)] if 'parade' in s else []
    if 'suppressed' in s:
        mehr += [('titan', 1, 1), ('stahlblech', 2, 1)]
    if art == 'S_BUS' and 'gbo' in s:
        farbe = ['farbe_gruen', 'farbe_braun']
    return farbe, mehr
