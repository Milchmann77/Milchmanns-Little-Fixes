# Milchmanns Little Fixes

![Minecraft](https://img.shields.io/badge/Minecraft-1.12.2-62B47A)
![Forge](https://img.shields.io/badge/Forge-14.23.5.2859-1E2D42)
![Java](https://img.shields.io/badge/Java-8-E76F00)
![Version](https://img.shields.io/badge/Version-26w43-blue)

Eine Sammelmod für Forge 1.12.2, gewachsen aus dem Alltag eines privaten Servers: Werkzeuge, Rüstungen und Bumerangs aus Materialien, die Minecraft selbst nicht anbietet – bis hinauf zu den zwölf Materien von ProjectEX –, alle chemischen Elemente, die einem Modpack noch fehlen, mit Erzen nach der Erdkruste, Nebenprodukten in Thermal Expansion und Strahlung wie bei IndustrialCraft², ein Blitzableiter als Kraftwerk, ein elektrischer Schneeschmelzer, über 800 Kryptowährungen mit echtem Kurs, ein paar Handgriffe gegen Ärgernisse im Serverbetrieb – und eine ausgebaute Notdurft mit Toiletten, Pfützen und Kothaufen.

Die Mod hat **keine** Pflichtabhängigkeiten. Alles, was mit anderen Mods zusammenspielt, prüft vorher selbst, ob es die Gegenseite überhaupt gibt, und hält sich sonst still. Eigene Rezepte bringt sie für die Materie-Ausrüstung und die Materie-Bumerangs mit, so wie ProjectE für seine eigene, dazu die Grundrezepte der Elemente, die sie hinzufügt, und Abfüllrezepte für die Canning Machine von IndustrialCraft²; alles andere kommt von außen, etwa über CraftTweaker.

---

## Inhalt

- [Überblick](#überblick)
- [Installation](#installation)
- [Features](#features)
  - [Notdurft: Blase und Darm](#notdurft-blase-und-darm)
  - [Blitzableiter](#blitzableiter)
  - [Schneeschmelzer](#schneeschmelzer)
  - [Schneeschichten und Winter Wonderland](#schneeschichten-und-winter-wonderland)
  - [Bilderrahmen über ComputerCraft steuern](#bilderrahmen-über-computercraft-steuern)
  - [Trankeffekte addieren statt überschreiben](#trankeffekte-addieren-statt-überschreiben)
  - [Werkzeuge und Rüstungen](#werkzeuge-und-rüstungen)
  - [Materie-Ausrüstung aus ProjectEX](#materie-ausrüstung-aus-projectex)
  - [Materie-Bumerangs](#materie-bumerangs)
  - [Chemische Elemente](#chemische-elemente)
  - [Uhr mit Wochentag](#uhr-mit-wochentag)
  - [Musik passend zum Biom](#musik-passend-zum-biom)
  - [Kryptowährungen](#kryptowährungen)
  - [Kothaufen](#kothaufen)
  - [Klarheitskapsel](#klarheitskapsel)
  - [Hundepfeife](#hundepfeife)
  - [Grundgesteintür](#grundgesteintür)
  - [Brennstoffe und Kohleblöcke](#brennstoffe-und-kohleblöcke)
  - [Konserven aus jedem Lebensmittel](#konserven-aus-jedem-lebensmittel)
  - [Commandblöcke im Überlebensmodus](#commandblöcke-im-überlebensmodus)
  - [Energie 1:1 in fremden Mods](#energie-11-in-fremden-mods)
  - [Items mit hohen Nummern im LAN](#items-mit-hohen-nummern-im-lan)
  - [Fortschritte](#fortschritte)
- [Referenz](#referenz)
  - [Items](#items)
  - [Blöcke](#blöcke)
  - [Flüssigkeiten](#flüssigkeiten)
  - [Entitys](#entitys)
  - [Sounds](#sounds)
  - [Befehl `/harndrang`](#befehl-harndrang)
  - [Lua-Schnittstelle der Bilderrahmen](#lua-schnittstelle-der-bilderrahmen)
  - [Schreibweise der Item- und Blocklisten](#schreibweise-der-item--und-blocklisten)
  - [Konfiguration](#konfiguration)
- [Zusammenspiel mit anderen Mods](#zusammenspiel-mit-anderen-mods)
- [Bauen](#bauen)
- [Mit GitHub abgleichen](#mit-github-abgleichen)
- [Credits](#credits)

---

## Überblick

| | |
|---|---|
| **Mod-ID** | `milifi` |
| **Version** | `26w43` |
| **Minecraft** | 1.12.2 (`[1.12]`) |
| **Forge** | 14.23.5.2859 |
| **Java** | 8 |
| **Mappings** | `snapshot 20171003-1.12` |
| **Configdatei** | `config/milchmannslittlefixes.cfg` |
| **Autoren** | Milchmann77, ViVBling |
| **Wiki** | [Milchmanns Little Fixes](https://github.com/Milchmann77/RevelationPlusPlus/wiki/Milchmanns-Little-Fixes) |

Die Versionsnummer ist kein Semver, sondern **Jahr + `w` + ISO-Kalenderwoche**: `26w43` ist die 43. Kalenderwoche 2026. Sie steht an drei Stellen und muss dort gleich sein: `Milchmann77Constants.java`, `mcmod.info` und `build.gradle`.

---

## Installation

1. Minecraft 1.12.2 mit Forge 14.23.5.2859 (oder neuer in der 1.12.2-Reihe).
2. `milifi-26w43.jar` in den Ordner `mods` legen.
3. Einmal starten. Dabei entsteht `config/milchmannslittlefixes.cfg` mit allen Vorgaben.

Die Mod läuft auf dem Server und auf dem Client. Auf einem Server gehört sie auf **beide** Seiten: die Anzeigen über der Hotbar und die Tooltips brauchen den Client, die Werte selbst leben auf dem Server. Im LAN und auf Servern brauchen alle dieselbe milifi-Jar (siehe [Items mit hohen Nummern im LAN](#items-mit-hohen-nummern-im-lan)), dieselben Mods und dieselben Einstellungen für die [chemischen Elemente](#chemische-elemente) – sonst unterscheiden sich Rezepte und Flüssigkeiten, und die Verbindung scheitert.

---

## Features

### Notdurft: Blase und Darm

Wer trinkt, muss irgendwann pinkeln; wer isst, muss irgendwann aufs Klo. Beides wird in Millibucket (mB) geführt, beides fasst standardmäßig 1000 mB.

**Verdauung.** Getrunkenes und Gegessenes landet nicht sofort im Konto, sondern in einem Vorrat, aus dem es nachsickert – für Blase und Darm getrennt, es sind ja zwei Organe. So drückt auch eine sehr große Mahlzeit den Darm nicht auf einen Schlag über die Grenze. Das Tempo hat zwei Teile: ein **Grundtempo** in mB pro Minute (Vorgabe 1) und einen **Anteil des Vorrats**, der zusätzlich pro Minute übergeht (Vorgabe 10 %). Wer mehrere Mahlzeiten hintereinander hat, verdaut deshalb schneller, und je leerer der Vorrat wird, desto ruhiger geht es zu. Beispiel mit 60 mB/min Grundtempo: eine Mahlzeit von 480 mB ist nach rund sechs Minuten drin, drei davon nach dreizehn statt nach vierundzwanzig. Mit 0 % gilt wieder ein festes Tempo, egal wie viel wartet.

**Was wie viel zählt.** In dieser Reihenfolge:

1. die eigenen Listen aus der Config (`Bladder drinks?`, `Bowel foods?`),
2. eine kleine eingebaute Liste für Dinge, die sich nicht selbst melden – derzeit die Flaschen von ToughAsNails (gereinigtes Wasser 500 mB, Wasser 250 mB, die zehn Fruchtsäfte je 250 mB) und die gefüllte Dose von IndustrialCraft (60 mB),
3. bei Getränken `config/toughasnails/drink_stats.json`, falls vorhanden: **50 mB je Durstpunkt**,
4. bei Essen die Hungerpunkte des Items: **60 mB je Punkt**.

Die JSON-Datei von ToughAsNails wird direkt gelesen, nicht über deren API – die Mod muss also nicht installiert sein. Auch Essen ohne Ess-Animation zählt, etwa die Dosen von IndustrialCraft, die schon beim Rechtsklick verschwinden; isst man dabei mehrere auf einmal, zählt jede einzelne.

**Wächter für Hunger und Durst.** Es gibt Wege, auf denen Essen und Trinken nie in einer Hand liegen: der Quantenhelm von IndustrialCraft² isst gefüllte Dosen aus dem Inventar, sobald der Hunger sinkt, und der *Thirst Quencher* aus Tough Expansion füllt den Durstbalken direkt aus seinem RF-Speicher. Für die Listen oben findet dabei nichts statt, im Bauch dagegen schon. Deshalb vergleicht die Mod einmal pro Sekunde Hunger- und Durstbalken mit dem letzten Blick und rechnet jede Zunahme, die sonst niemand gemeldet hat, mit denselben Faktoren um: 60 mB je Hungerpunkt, 50 mB je Durstpunkt.

Doppelt gezählt wird nichts – was über einen Gegenstand schon verbucht ist, hakt die Mod im selben Moment ab, und zwar getrennt für Hunger und Durst: ein Saft, der als Getränk in der Liste steht, bringt seine Hungerpunkte trotzdem noch in den Darm. Nach Tod, Anmeldung und Dimensionswechsel fängt der Vergleich von vorn an, sonst würde der wieder volle Hungerbalken als Mahlzeit gelten. Den Durst liest die Mod über die Capability der fremden Mod, ohne deren Klassen zu kennen; fehlt eine Durst-Mod, bleibt es bei Hunger. Abschaltbar über `Watch hunger and thirst bars?`.

**Warnungen.** Ab 75 % kommt einmal ein Hinweis in den Chat, ab 90 % wiederholt er sich alle drei Sekunden über der Hotbar. Was die Blase betrifft, steht in Gelb, was den Darm betrifft, in Gold – Braun kennt der Chat von Minecraft 1.12 nicht.

**Missgeschick.** Bei 100 %:

- Blase: An der Stelle des Spielers liegt eine **Pfütze**. Sie merkt sich, von wem sie ist. Von Hand geht sie nicht weg – der Block ist unzerstörbar. Weg bekommt man sie mit einem Blatt **Papier** (daraus wird *pissegetränktes Papier*, gedacht zur Weiterverarbeitung per CraftTweaker), durch fließendes Wasser, oder im Kreativmodus.
- Darm: Ein **Kothaufen** fällt zu Boden, als kleine Entity und nicht als Block – so muss er sich nicht an das Raster halten, mehrere passen nebeneinander und niemand baut versehentlich darauf. Rechtsklick nimmt ihn mit, ein Schlag zerstört ihn; beides gibt genau ein Kothaufen-Item. Auch er merkt sich seinen Verursacher.

Steht man dabei im **Wasser**, bleibt weder Pfütze noch Kothaufen: das Wasser an den Füßen – sonst auf Höhe des Körpers – wird zu Abwasser, also zu einer Quelle der eingestellten Flüssigkeit. Nur echtes Wasser, keine andere Flüssigkeit; abschaltbar.

**Toilette.** Welche Blöcke als Toilette gelten, steht in der Config. Vorgesehen sind die Toiletten von DecoCraft, die sich nur über ein Feld in den Blockdaten unterscheiden lassen – DecoCraft steckt jedes Möbel in den einen Block `props:blockprops` und führt die Toilette intern sogar als Stuhl. Eine Suche nach Wortstücken im Blocknamen gibt es bewusst nicht: Deko-Mods benennen frei, und `cocricot:toilet` ist eine Zierde ohne Becken.

Rechtsklick setzt einen auf die Schüssel. Dann läuft es mit **1 mB pro Tick** ab, erst die Blase, danach der Darm, nie gleichzeitig – eine volle Blase dauert also rund 50 Sekunden. Dabei plätschert beziehungsweise plumpst es, hörbar für alle in der Nähe; beide Geräusche lassen sich einzeln abschalten.

Sind Blase und Darm leer, darf man sitzen bleiben: Dann wird auch abgepumpt, was noch **unterwegs** ist, wieder mit 1 mB pro Tick und erst für die Blase, so lange, bis man aufsteht. Solange man sitzt, ruht die Verdauung – die Balken steigen im Sitzen also nicht wieder an. Hinsetzen geht auch dann, wenn nur noch etwas unterwegs ist. So lässt sich die Wartezeit ganz entspannt AFK auf dem Klo verbringen. Gespült wird beim Aufstehen; steht man auf, bevor Blase und Darm leer sind, bricht es ab.

Es gibt zwei Bauformen:

| | Sitzen | Blase | Darm |
|---|---|---|---|
| **Toilette** | ja, per Rechtsklick | ja | ja |
| **Urinal** | nein, man steht davor (bis 1,5 Blöcke) | ja | nein |

Am Urinal ist Schluss, sobald die Blase leer ist; dann spült es. Sitzenbleiben und Abpumpen gibt es dort nicht.

**Wohin es fließt.** Zuerst in die **Abwasser-Ziele** in der Nähe – in der Vorgabe der *Sewage Composter* von Industrial Foregoing. Er muss nicht unter der Toilette stehen, er darf irgendwo im Umkreis von 16 Blöcken versteckt sein, in der Wand oder im Keller. Der nächste wird zuerst gefüllt, was nicht mehr hineinpasst, geht zum nächsten. Erst danach kommt ein **Tank unter der Toilette** dran, bis zu zwei Blöcke tief. Alles, was Forge als Flüssigkeitsanschluss meldet, wird erkannt – OpenBlocks, BuildCraft, Thermal, Industrial Foregoing. Hinein läuft eine bereits vorhandene Flüssigkeit, in der Vorgabe **`sewage`** von Industrial Foregoing, damit das Ergebnis direkt in deren Kreislauf passt.

Gibt es weder ein Abwasser-Ziel in der Nähe noch einen Tank darunter, ist das Klo verstopft und man kann dort nichts verrichten. Nimmt während des Geschäfts nichts mehr etwas auf – weil alles voll ist oder schon eine andere Flüssigkeit hält –, bricht es ab. Gibt es die eingestellte Flüssigkeit gar nicht, etwa ohne Industrial Foregoing, wird trotzdem gespült; es landet dann nur nichts im Tank.

**Anzeige.** Über der Hotbar stehen zwei Balken, gelb für die Blase, braun für den Darm. Daneben steht der Stand in Prozent und in Klammern, was noch unterwegs ist: `Blase 17% (+127%)` heißt 170 mB in der Blase und 1270 mB auf dem Weg dorthin. Passt beides zusammen nicht mehr hinein, wird die Klammer rot – dann wird es Zeit für eine Toilette. Mit gedrückter Schleichtaste steht alles in Promille, `Blase 174‰ (+1274‰)`. Die Balken erscheinen nur, wenn sie gebraucht werden: mit Essen oder Trinken in der Hand, beim Blick auf eine Toilette, und solange ein Geschäft läuft. Schaut man eine Pfütze oder einen Kothaufen an, steht darüber, wer das hinterlassen hat.

Kreativ- und Zuschauermodus werden übersprungen, und beim Tod werden Blase und Darm geleert (abschaltbar). Die Werte hängen als Capability am Spieler und sind damit auch für andere Mods sauber zugänglich.

### Blitzableiter

Ein Kraftwerk für Gewitter. Der Blitzableiter muss auf einem **Metallblock** stehen – alles, was Minecraft als Material Eisen führt, etwa ein Eisen-, Gold- oder Diamantblock.

Zieht ein Gewitter auf, schlägt **einmal pro Gewitter** ein Blitz ein, und zwar in den höchsten Blitzableiter im Umkreis von 64 Blöcken, sofern dessen Speicher leer ist. Der Blitz ist echt: er kann ringsum Feuer legen und trifft, wer daneben steht. Der Einschlag bringt zufällig zwischen 0,5 und 5 Milliarden RF, der Speicher fasst 5 Milliarden. Ist er danach mindestens halb voll, verzieht sich das Gewitter und geht in Regen über; diese Wetteränderung kann danach für fünf Minuten nicht erneut ausgelöst werden.

Die Energie gibt er selbstständig an alle angrenzenden Forge-Energy-Empfänger ab, an allen sechs Seiten, begleitet von einem leisen Puls. Zusätzlich liefert er während jedes Gewitters ein volles Redstone-Signal. Weil Forge Energy mit `int` rechnet, meldet er anderen Mods höchstens rund 2,1 Milliarden RF, auch wenn mehr drinsteckt.

Schaut man ihn an, erscheint über der Erfahrungsleiste ein Füllbalken, der von Grün über Gelb nach Rot wechselt; mit gedrückter Schleichtaste steht die genaue Zahl darüber.

### Schneeschmelzer

Hält die Umgebung schneefrei, elektrisch. Er braucht **Forge Energy** (RF), speichert bis zu einer Million und verbraucht **1000 RF je Schneeschicht**.

Er nimmt immer den **nächsten Schnee**: eine Spalte ganz frei, dann die nächste, nach Entfernung geordnet, und neuer Schnee dicht bei ihm kommt vor altem weiter draußen. Wie groß der freie Kreis um ihn ist, hängt so nur an Schneefall und Energie – schmilzt er schneller, als es schneit, wächst der Kreis, schneit es schneller, schrumpft er wieder. Begrenzen lässt sich der Radius in der Config; in der Vorgabe reicht er so weit, wie die Welt um ihn herum geladen ist. Chunks lädt er dafür nie. Von neuem Schnee erfährt er über Blockänderungen und frisch geladene Chunks, und weil nicht jede Änderung gemeldet wird, sucht er, sobald ringsum alles frei ist, alle zehn Sekunden noch einmal von innen nach außen.

Je Takt – in der Vorgabe jeden Tick – trägt er eine Schicht ab. Ein Schneeblock zählt als acht Schichten: aus ihm wird eine Schneeschicht mit sieben. Die letzte Schicht wird zu etwas Schmelzwasser, das von selbst versiegt. Je Schicht entstehen zwei Schneebälle: sie gehen zuerst in ein angrenzendes Inventar, sonst als 500 mB Wasser in einen angrenzenden Tank, und fallen erst, wenn beides nicht geht, an Ort und Stelle heraus.

Solange er arbeitet, glüht er (Lichtstufe 13) und seine Heizspulen flimmern rot-orange; kurz nach dem letzten Schmelzen geht er wieder aus.

**Abbauen.** Mit dem **Rollgabelschlüssel** (Crescent Hammer) aus Thermal Foundation – schleichen und Rechtsklick – kommt er samt gespeicherter Energie ins Inventar; der Tooltip zeigt sie, und beim Aufstellen ist sie wieder drin. Jeder andere Abbau, etwa mit der Spitzhacke, verliert die Energie.

### Schneeschichten und Winter Wonderland

Liegt eine Schneeschicht achtfach, wird sie zu einem echten **Schneeblock** – sofort, wenn die achte Schicht dazukommt, ob durch Schneefall, Winter Wonderland oder einen Spieler. Was schon in der Welt liegt, kommt nach und nach dran: jeden Tick werden ein paar der geladenen Chunks durchgesehen, reihum. Damit ein frisch geladener, tief verschneiter Landstrich nicht ruckelt, werden je Tick nur wenige Blöcke umgewandelt, und am Rand des geladenen Gebiets gar keine – die Nachbar-Updates würden dort sonst Chunk um Chunk nachladen.

Winter Wonderland zählt nur Schneeschichten. Auf einem Schneeblock sieht es wieder null Schichten und häuft weiter an – der Schnee darf so beliebig hoch werden. Beim Tauen dagegen ließe es die Blöcke liegen. Deshalb taut, genau wenn und so oft Winter Wonderland taut, ein Schneeblock oben in der Spalte zu sieben Schichten, die Winter Wonderland dann selbst weiter abträgt – auch gebaute Schneeblöcke, sofern sie unter freiem Himmel liegen. Ohne Winter Wonderland taut hier nichts.

### Bilderrahmen über ComputerCraft steuern

Die NBT-Daten von Bilderrahmen – vor allem die Bildadresse – lassen sich aus Lua heraus lesen und setzen. Gedacht für LittlePictureFrames und CreativeFrames, über die Config aber auf jede Rahmen-Mod erweiterbar. Es gibt zwei Wege:

- ein **Peripheriegerät** vom Typ `picture_frame`, an das man den Rahmen mit Kabel und Modem anschließt,
- eine **globale Tabelle `frames`**, die auf jedem Computer, jeder Turtle und jedem Taschencomputer sofort da ist, ohne Kabel und ohne `os.loadAPI`.

Beides schreibt und liest ausschließlich auf dem Serverthread, so wie es sich für Änderungen an der Welt gehört. Details unter [Lua-Schnittstelle der Bilderrahmen](#lua-schnittstelle-der-bilderrahmen). CC:Tweaked ist optional – fehlt es, wird die Anbindung gar nicht erst geladen.

### Trankeffekte addieren statt überschreiben

Vanilla behält beim zweiten Trank schlicht die längere Dauer, und eine stärkere Stufe wirft die Restzeit der schwächeren weg. Hier nicht:

| Neuer Effekt | Was passiert |
|---|---|
| **gleiche Stufe** | Die Dauern addieren sich. |
| **höhere Stufe** | Sie läuft zuerst. Die Restzeit der schwächeren wird zurückgelegt und läuft weiter, sobald die starke Stufe vorbei ist. |
| **schwächere Stufe** | Sie wird aufgehoben und kommt nach der laufenden stärkeren dran. |

Die zurückgelegten Stufen ruhen in der Zwischenzeit, ihre Zeit läuft also nicht still mit ab. Sie überleben das Ausloggen, aber wie die Effekte selbst nicht den Tod.

Für einzelne Effekte addiert sich auf Wunsch auch die **Stufe**: bei Absorption geben zwei verzauberte goldene Äpfel dann Absorption VIII und 16 goldene Herzen statt zweimal dieselben 8.

Zwei Sonderfälle sind berücksichtigt:

- **Beacons** wenden ihren Effekt alle vier Sekunden neu an und würden sich sonst endlos aufstapeln. Ambient-Effekte bleiben deshalb in Ruhe.
- **Verweiltränke** wirken beim Schrumpfen der Wolke mehrfach – genau fünfmal bei einer senkrecht geworfenen Wolke, die bei Radius 3,0 anfängt und je Anwendung 0,5 verliert. Mit dem Addieren gäbe die Wolke dadurch ein Vielfaches ihrer eigentlichen Wirkung. Jede einzelne Anwendung wird deshalb durch 5 geteilt, damit sie insgesamt so viel gibt wie ohne Addition.

Obergrenzen für Dauer und Stufe sind einstellbar.

### Werkzeuge und Rüstungen

Fünf Werkzeugsätze mit Schaufel, Spitzhacke, Axt, Schwert und Hacke:

- **Grundgestein** – absurd schnell (Effizienz 6000) und sehr haltbar (16384 Anwendungen). Die Tooltips tragen eine Widmung; die Spitzhacke rechnet dazu vor, wie lange ein Block Grundgestein ohne Effizienz-Verzauberung dauern würde.
- **Iridium** – verschleißt nie und hat mit 40 den mit Abstand höchsten Schadenswert.
- **Ender** – ein Rechtsklick wirft eine Enderperle. Das kostet 10 Haltbarkeitspunkte und hat eine Abklingzeit von 60 Sekunden; Flugbahn, Kosten und Abklingzeit sind einstellbar, der Tooltip zeigt die aktuellen Werte.
- **Feuerstein** – die frühe, billige Stufe knapp über Stein.
- **Plastik (HDPE)** – schwach, hält aber 400 Anwendungen durch.

Dazu die **Schneeschaufel**, ein eigenes Werkzeug nur für Schnee und Schneeschichten.

Drei Rüstungssätze: **Holz** und **Stein** für den Anfang, **Grundgestein** mit doppelt so viel Schutz wie Diamant. Die Werte – Abbaustufe, Haltbarkeit, Effizienz, Schaden, Verzauberbarkeit und bei Rüstungen die Zähigkeit – stehen fest im Code; eine Übersicht steht in der [Item-Referenz](#items).

Mit ProjectE kommen die zwölf Stufen der [Materie-Ausrüstung](#materie-ausrüstung-aus-projectex) dazu.

### Materie-Ausrüstung aus ProjectEX

Nach der Roten Materie von ProjectE geht es mit den zwölf Materien von ProjectEX weiter, von Magenta bis Verblassend. Jede Stufe bringt alle neun Werkzeuge – Spitzhacke, Schaufel, Axt, Hacke, Schwert, Schere, Hammer, Katar und Morgenstern – und die vier Rüstungsteile, zusammen 156 Gegenstände in einem eigenen Kreativ-Reiter **Materie-Ausrüstung**. Es gibt sie nur, wenn ProjectE installiert ist; ohne ProjectE registriert die Mod sie gar nicht erst.

**Werkzeuge.** Sie erben von den Werkzeugen aus ProjectE und verhalten sich genau wie die aus Roter Materie: laden mit der Lade-Taste, Modi umschalten, Flächen abbauen, Erzadern folgen, Bäume fällen, Tiere scheren, beim Katar die Aura. Jede Stufe legt gegenüber Rot **eine Ladung**, **ein Achtel Abbautempo** und **einen Punkt Grundschaden** drauf. Wie bei ProjectE bedeutet eine Ladung mehr einen Block mehr in jede Richtung; die Flächen unten gelten bei voller Ladung. Der Tooltip zeigt die höchste Ladung.

| Stufe | Registry | Ladungen | Katar, Morgenstern | Abbautempo (× Rot) | Schaufel, Hacke | Hammer |
|---|---|---|---|---|---|---|
| *Rot (ProjectE)* | – | 3 | 4 | 1 | 7 × 7 | 7 × 7 × 4 |
| Magenta | `magenta` | 4 | 5 | 1,125 | 9 × 9 | 9 × 9 × 5 |
| Rosa | `pink` | 5 | 6 | 1,25 | 11 × 11 | 11 × 11 × 6 |
| Lila | `purple` | 6 | 7 | 1,375 | 13 × 13 | 13 × 13 × 7 |
| Violett | `violet` | 7 | 8 | 1,5 | 15 × 15 | 15 × 15 × 8 |
| Blau | `blue` | 8 | 9 | 1,625 | 17 × 17 | 17 × 17 × 9 |
| Türkis | `cyan` | 9 | 10 | 1,75 | 19 × 19 | 19 × 19 × 10 |
| Grün | `green` | 10 | 11 | 1,875 | 21 × 21 | 21 × 21 × 11 |
| Hellgrün | `lime` | 11 | 12 | 2 | 23 × 23 | 23 × 23 × 12 |
| Gelb | `yellow` | 12 | 13 | 2,125 | 25 × 25 | 25 × 25 × 13 |
| Orange | `orange` | 13 | 14 | 2,25 | 27 × 27 | 27 × 27 × 14 |
| Weiß | `white` | 14 | 15 | 2,375 | 29 × 29 | 29 × 29 × 15 |
| Verblassend | `fading` | 15 | 16 | 2,5 | 31 × 31 | 31 × 31 × 16 |

Die Axt durchsucht auf der höchsten Stufe einen Quader von 151 × 301 × 151 Blöcken nach Stämmen und Laub. Wird das dem Server zu viel, deckelt `Matter tools: highest charge?` die Ladung. Das Scheren von Tieren im Umkreis ist unabhängig davon auf 128 Blöcke begrenzt – ProjectE verdoppelt die Reichweite dabei mit jeder Ladung, bei Verblassend wären es sonst über hunderttausend.

**Rüstung.** Sie erbt von der Rüstung aus Roter Materie: sie nutzt sich nicht ab, Helm und Stiefel fangen je 20 %, Brustpanzer und Beinschutz je 30 % eines Treffers ab – jedes Teil aber nur bis zu seiner Obergrenze –, und der Helm fängt Stürze ab. Die Stufen heben nur diese Obergrenzen an, je Stufe um den Abstand von Dunkler zu Roter Materie. Der Tooltip zeigt sie an.

| Stufe | Helm, Stiefel | Brustpanzer, Beinschutz | Explosion | Sturz (nur Helm) |
|---|---|---|---|---|
| *Rot (ProjectE)* | 250 | 350 | 500 | 10 |
| Magenta | 400 | 550 | 650 | 15 |
| Rosa | 550 | 750 | 800 | 20 |
| Lila | 700 | 950 | 950 | 25 |
| Violett | 850 | 1150 | 1100 | 30 |
| Blau | 1000 | 1350 | 1250 | 35 |
| Türkis | 1150 | 1550 | 1400 | 40 |
| Grün | 1300 | 1750 | 1550 | 45 |
| Hellgrün | 1450 | 1950 | 1700 | 50 |
| Gelb | 1600 | 2150 | 1850 | 55 |
| Orange | 1750 | 2350 | 2000 | 60 |
| Weiß | 1900 | 2550 | 2150 | 65 |
| Verblassend | 2050 | 2750 | 2300 | 70 |

**Rezepte** bringt die Mod selbst mit, nach dem Muster von ProjectE: der Kopf aus der Materie der Stufe, der Griff aus der Materie davor, dazu das Werkzeug der Stufe davor – für Magenta das aus Roter Materie. Ein Rüstungsteil entsteht aus dem Teil der Stufe davor und der Materie der Stufe. Die Rezepte gelten nur, wenn ProjectE und ProjectEX beide da sind.

**Aussehen.** Die Texturen sind Graustufen-Vorlagen, die beim Zeichnen eingefärbt werden: der Kopf in der Farbe der Stufe, der Griff in der der Stufe davor – genau wie im Rezept. Die getragene Rüstung hat je Stufe ein eigenes Bild.

**EMC.** ProjectE errechnet den EMC aus den Rezepten. Mit den Standardwerten kostet etwa die Spitzhacke aus Magenta-Materie 6.791.168 EMC und der Verblassende Brustpanzer gut 3,1 Billionen. Hat ProjectE einem Teil keinen EMC gegeben – etwa weil `pregenerate` in `config/ProjectE/mapping.cfg` eine alte Datei ohne diese Teile lädt –, trägt die Mod ihn nach jeder Berechnung aus denselben Rezepten nach. Eine Zeile `EMC: …` im Log sagt, wie es steht, und nennt gegebenenfalls die Zutat, der selbst der EMC fehlt. Was in `custom_emc.json` auf 0 steht, bleibt ohne.

### Materie-Bumerangs

Die Bumerangs aus Reforged – Holz, Stein, Eisen, Gold, Diamant – gehen weiter über Dunkle und Rote Materie bis zu den zwölf Materien von ProjectEX: 14 Stufen im Kreativ-Reiter **Materie-Ausrüstung**. Es sind Reforgeds eigene Bumerangs mit stärkerem Werkstoff; Werfen, Zurückkommen, Treffen, Aufsammeln und die Verzauberung *Zielsucher* laufen über Reforged. Wie die Materie-Werkzeuge nutzen sie sich nicht ab.

**Schaden.** Ein Bumerang aus Reforged trifft beim Wurf mit dem Schaden seines Werkstoffs plus 5, der Diamantbumerang also mit 8. Jeder Materie-Bumerang ist um so viel stärker als der Diamantbumerang, wie das Schwert seiner Materie stärker ist als das Diamantschwert mit 7: Wurfschaden = 8 × Schwert ÷ 7. Den Nahkampfschaden leitet Reforged selbst aus dem Werkstoff ab.

| Stufe | Registry | Schwert | Wurfschaden |
|---|---|---|---|
| *Diamant (Reforged)* | – | 7 | 8 |
| Dunkle Materie | `dark_matter` | 13 | 14,9 |
| Rote Materie | `red_matter` | 17 | 19,4 |
| Magenta | `magenta` | 18 | 20,6 |
| Rosa | `pink` | 19 | 21,7 |
| Lila | `purple` | 20 | 22,9 |
| Violett | `violet` | 21 | 24,0 |
| Blau | `blue` | 22 | 25,1 |
| Türkis | `cyan` | 23 | 26,3 |
| Grün | `green` | 24 | 27,4 |
| Hellgrün | `lime` | 25 | 28,6 |
| Gelb | `yellow` | 26 | 29,7 |
| Orange | `orange` | 27 | 30,9 |
| Weiß | `white` | 28 | 32,0 |
| Verblassend | `fading` | 29 | 33,1 |

**Rezepte.** Geformt wie bei Reforged: in der Mitte der Bumerang der Stufe davor, an den beiden Enden die Materie der Stufe, dazwischen die Materie davor – bei Dunkler Materie Diamanten. *Zielsucher* bekommt er wie bei Reforged über ein Rezept mit sechs Goldbarren und zwei Diamanten. Den **EMC** rechnet ProjectE aus den Rezepten; fehlt er, trägt die Mod ihn nach wie bei der Materie-Ausrüstung.

Es gibt die Bumerangs nur mit Reforged und ProjectE – die Rezepte ab Magenta brauchen dazu ProjectEX – und nur, solange die Bumerangs in der Config von Reforged eingeschaltet sind. Die Bilder sind vorerst Platzhalter.

### Chemische Elemente

Was das Modpack an Elementen des Periodensystems noch nicht hat, fügt milifi hinzu – und nur das. Beim Start sieht die Mod nach, was es schon gibt, und legt den Rest an: Erz, Barren, Staub und Block, wo es sinnvoll ist, Gase und Flüssigkeiten nur als Flüssigkeit. Erze entstehen so häufig, wie das Element in der Erdkruste vorkommt; was es in echt nicht als eigenes Erz gibt, fällt als Nebenprodukt in Thermal Expansion an. Radioaktives strahlt im Inventar wie das Uran von IndustrialCraft², und unter allem, was ein Element ist, steht sein chemisches Symbol.

**Was es schon gibt.** milifi lädt nach allen anderen Mods und schaut dann ins Ore Dictionary: ein Element gilt als vorhanden, sobald irgendeine Mod etwas davon eingetragen hat – Barren, Staub, Erz, Block, Nugget, Kristall, Platte und so weiter (`ingotX`, `dustX`, `oreX`, `blockX`, `nuggetX`, `crystalX`, `plateX` …), auch unter anderen Schreibweisen wie Aluminium, Caesium, Wolfram, Sulphur oder Quicksilver. Gase und Flüssigkeiten zählen auch über eine Flüssigkeit ihres Namens (`hydrogen`, `liquidoxygen`, `helium3`, `liquid_chlorine`). Feste Elemente zählen nur mit Gegenständen – eine geschmolzene Flüssigkeit allein, wie sie Tinkers' Construct für viele Metalle anlegt, ist noch kein Barren. Eisen, Gold und Kohlenstoff gibt es immer.

Was gefunden und was hinzugefügt wurde, steht bei jedem Start im Log und in **`config/milifi-elemente.txt`** – samt Fundstelle (`ingotCopper (thermalfoundation)`), Erzmengen und Nebenprodukten. Liegt die Erkennung daneben, helfen `Elements always present?` und `Elements always added?` in der Config, je ein Symbol pro Zeile.

Gegenstände und Blöcke legt milifi immer für alle 118 Elemente an, aktiv sind aber nur die fehlenden: nur sie stehen im Kreativ-Reiter **Elemente** und in JEI, im Ore Dictionary, in Rezepten und in der Welt. So bleiben die Nummern der Gegenstände auf jedem Rechner gleich, egal was die anderen Mods mitbringen. Flüssigkeiten gibt es nur für die fehlenden.

**Formen.**

| Art | Elemente | Erz | Barren | Staub | Block |
|---|---|---|---|---|---|
| Metalle und Halbmetalle | die meisten | wenn es in echt eins gibt | ja | ja | aus 9 Barren |
| Nichtmetalle | P, S, Se, I, At, Ts | wenn es in echt eins gibt | – | ja | aus 9 Staub |
| Gase | H, He, N, O, F, Ne, Cl, Ar, Kr, Xe, Rn, Og | nie | – | – | – |
| Flüssigkeiten | Br, Hg, Cn | nie | – | – | – |

Gase und Flüssigkeiten gibt es nur als [Flüssigkeit](#flüssigkeiten) in Eimern und Tanks, nie als Block in der Welt. Alles Feste steht im Ore Dictionary unter `oreX`, `ingotX`, `dustX` und `blockX`, bei mehreren Schreibweisen unter allen (`ingotAluminum` und `ingotAluminium`). Neun Barren – bei Nichtmetallen neun Staub – ergeben einen Block und umgekehrt, beides über das Ore Dictionary, sodass auch Teile anderer Mods passen; Staub und Erz schmelzen im Ofen zum Barren, bei Nichtmetallen das Erz zum Staub.

**Erze** gibt es nur für die 33 Elemente, die in echt als eigenes Erz abgebaut werden, und davon nur für die fehlenden. Sie liegen gleichmäßig zwischen y = 1 und 255 – weil dort meist nur das untere Viertel Stein ist, gibt es viermal so viele Versuche, und die über dem Gestein gehen ins Leere –, in allen Dimensionen mit Stein außer Nether und End.

Wie oft, richtet sich **linear** nach der Häufigkeit in der Erdkruste (ppm nach dem *CRC Handbook of Chemistry and Physics*). Maßstab ist Eisen: Minecraft legt davon 20 Adern zu 9 je Chunk an, die im Mittel 6,8 Blöcke haben – rund 136 Eisenerz je Chunk für 56 300 ppm. Ein Element mit der Häufigkeit h bekommt 136 × h ÷ 56 300 Erzblöcke je Chunk. Gerechnet wird mit dem, was eine Ader wirklich legt – eine Ader der Größe 4 im Mittel nur zwei Blöcke –, und Bruchteile werden über Chunk-Chancen verteilt, etwa drei Adern in jedem zweiten Chunk statt zwei in jedem. Im Mittel stimmt das auf 15 %.

| Element | Symbol | ppm | Erzblöcke je Chunk |
|---|---|---|---|
| Aluminium | Al | 82.300 | 198 |
| Calcium | Ca | 41.500 | 100 |
| Natrium | Na | 23.600 | 57 |
| Magnesium | Mg | 23.300 | 56 |
| Kalium | K | 20.900 | 50 |
| Titan | Ti | 5.650 | 14 |
| Phosphor | P | 1.050 | 2,5 |
| Mangan | Mn | 950 | 2,3 |
| Barium | Ba | 425 | 1,0 |
| Strontium | Sr | 370 | 0,9 |
| Schwefel | S | 350 | 0,8 |
| Zirconium | Zr | 165 | 1 in 3 Chunks |
| Vanadium | V | 120 | 1 in 3 Chunks |
| Chrom | Cr | 102 | 1 in 4 Chunks |
| Nickel | Ni | 84 | 1 in 5 Chunks |
| Zink | Zn | 70 | 1 in 6 Chunks |
| Cer | Ce | 66,5 | 1 in 6 Chunks |
| Kupfer | Cu | 60 | 1 in 7 Chunks |
| Lithium | Li | 20 | 1 in 21 Chunks |
| Niob | Nb | 20 | 1 in 21 Chunks |
| Blei | Pb | 14 | 1 in 30 Chunks |
| Bor | B | 10 | 1 in 42 Chunks |
| Thorium | Th | 9,6 | 1 in 43 Chunks |
| Caesium | Cs | 3 | 1 in 138 Chunks |
| Beryllium | Be | 2,8 | 1 in 148 Chunks |
| Uran | U | 2,7 | 1 in 154 Chunks |
| Zinn | Sn | 2,3 | 1 in 181 Chunks |
| Tantal | Ta | 2 | 1 in 208 Chunks |
| Wolfram | W | 1,25 | 1 in 332 Chunks |
| Molybdän | Mo | 1,2 | 1 in 346 Chunks |
| Antimon | Sb | 0,2 | 1 in 2.076 Chunks |
| Silber | Ag | 0,075 | 1 in 5.536 Chunks |
| Platin | Pt | 0,005 | 1 in 83.038 Chunks |

Erzeugt werden die Erze über **CoFH World**, wenn es installiert ist: milifi schreibt bei jedem Start `config/cofh/world/milifi_elements.json` mit den gerade fehlenden Erzen. Wer die Datei selbst pflegen will, setzt darin `"milifi-auto"` auf `false` – dann bleibt sie, wie sie ist. Ohne CoFH World legt milifi die Erze selbst an, in denselben Mengen. Abgebaut werden sie mit der Steinspitzhacke, wenn das Erzmineral weich ist (Borax, Kalisalz, Calcit, Molybdänglanz, Antimonglanz …), sonst mit der eisernen. Ein Erz gibt sich selbst; Glück wirkt nicht.

**Nebenprodukte.** Was es in echt nicht als eigenes Erz gibt, entsteht wie die verwandten Metalle der Thermal-Erze bei deren Verarbeitung: im **Pulverizer** als Zweitausgabe (Staub), im **Induction Smelter** mit Zinnober als Zuschlag (Barren, bei Nichtmetallen Staub). Der *Tectonic Initiator* im Pulverizer und der *Pyro-Concentrator* im Induction Smelter erhöhen dabei wie bei den Thermal-Erzen Ausbeute und Chance. Wie oft das Nebenprodukt herausfällt, hängt an seiner eigenen Häufigkeit:

| Häufigkeit | Pulverizer | Induction Smelter + Zinnober |
|---|---|---|
| ab 10 ppm | 10 % | 100 % |
| 1 bis 10 ppm | 8 % | 75 % |
| 0,1 bis 1 ppm | 5 % | 50 % |
| 0,01 bis 0,1 ppm | 3 % | 25 % |
| darunter | 1 % | 10 % |

Jedes Erz hat zwei Plätze, einen je Maschine. Die Nebenprodukte bekommen sie nach Geologie – Seltene Erden aus Bastnäsit und Karbonatit, Platinmetalle aus Chromit, Rhenium aus Molybdänglanz –, der passendste Wirt zuerst; fehlt er oder ist sein Platz schon belegt, der nächste, zuletzt ein freier Platz an Beryllium-, Kalium-, Vanadium-, Caesium-, Mangan- oder Borerz. Die Wirte sind Ore-Dictionary-Namen: Cer heißt `oreCerium`, egal aus welcher Mod.

| Nebenprodukt | Symbol | Wirte, der passendste zuerst (P = Pulverizer, S = Induction Smelter) |
|---|---|---|
| Lanthan | La | Cer (P) |
| Neodym | Nd | Cer (S) |
| Praseodym | Pr | Barium (P), Thorium (P) |
| Samarium | Sm | Barium (S), Thorium (S) |
| Europium | Eu | Calcium (P), Barium (P) |
| Gadolinium | Gd | Calcium (S), Barium (S) |
| Terbium | Tb | Strontium (P), Calcium (P) |
| Dysprosium | Dy | Strontium (S), Calcium (S) |
| Yttrium | Y | Phosphor (P), Zirconium (S) |
| Holmium | Ho | Niob (P) |
| Erbium | Er | Niob (S) |
| Thulium | Tm | Tantal (P) |
| Ytterbium | Yb | Tantal (S) |
| Lutetium | Lu | Zirconium (S) |
| Hafnium | Hf | Zirconium (P) |
| Scandium | Sc | Vanadium (P), Beryllium (P) |
| Actinium | Ac | Thorium (P), Uran (P) |
| Protactinium | Pa | Thorium (S), Uran (S) |
| Radium | Ra | Uran (P), Thorium (P) |
| Polonium | Po | Uran (S), Thorium (S) |
| Rhenium | Re | Molybdän (P) |
| Tellur | Te | Molybdän (S), Schwefel (P) |
| Selen | Se | Schwefel (P), Molybdän (S) |
| Arsen | As | Antimon (P) |
| Bismut | Bi | Antimon (S), Blei (P) |
| Ruthenium | Ru | Chrom (P), Platin (P) |
| Rhodium | Rh | Chrom (S), Platin (S) |
| Palladium | Pd | Platin (P), Nickel (S), Chrom (P) |
| Osmium | Os | Platin (S), Chrom (S) |
| Iridium | Ir | Platin (S), Osmium (P) |
| Rubidium | Rb | Caesium (P), Kalium (P) |
| Iod | I | Salpeter (P), Kalium (P) |
| Cadmium | Cd | Zink (P) |
| Germanium | Ge | Zink (S) |
| Gallium | Ga | Bor (P), Aluminium (P), Zink (P) |
| Indium | In | Bor (S), Zink (S), Zinn (P) |
| Thallium | Tl | Mangan (P), Blei (S) |
| Cobalt | Co | Nickel (P), Mangan (S) |

Ein fremdes Erz bekommt ein Nebenprodukt nur, wenn sein Rezept noch keins hat – Kupfer → Gold und die übrigen Paare von Thermal bleiben. Für die Erze, Barren und Stäube der Elemente legt milifi die Rezepte selbst an, nach dem Muster der Thermal-Erze: im Pulverizer Erz → 2 Staub und Barren → Staub; im Induction Smelter Erz + Sand → 2 Barren (+ 5 % Reiche Schlacke), Erz + Reiche Schlacke → 3 Barren (+ 75 % Schlacke), Erz + Zinnober → 3 Barren + Nebenprodukt (ohne Nebenprodukt 75 % Reiche Schlacke) und Staub + Sand → Barren (+ 25 % Schlacke). Welche Zuordnung tatsächlich zustande kam, steht in `milifi-elemente.txt`. Ohne Thermal Expansion gibt es keine Nebenprodukte.

**Strahlung.** Wer ein radioaktives Element im Inventar hat – auch in der Rüstung oder der Zweithand, auch von einer anderen Mod, solange es im Ore Dictionary als Element steht, und auch Radon im Tank –, bekommt die **Strahlenkrankheit** von IndustrialCraft²: Schaden in kurzen Abständen, solange der Effekt läuft. Ein vollständiger **Hazmat-Anzug** von IC2 schützt. Wie stark, richtet sich nach der Halbwertszeit des langlebigsten Isotops, angelehnt an IC2:

| Stufe | Elemente | Dauer | Schaden je Treffer | als Block |
|---|---|---|---|---|
| schwach, wie Uran-238 bei IC2 | Th, U | 10 s | 0,5 | 4,5 |
| mittel, wie Uran bei IC2 | Tc, Pa, Np, Pu, Cm | 60 s | 1,5 | 13,5 |
| stark, wie Uran-235 und Plutonium bei IC2 | Pm, Po, Ra, Ac, Am, Bk, Cf, Es | 150 s | 1,5 | 13,5 |
| extrem, wie MOX bei IC2 | At, Rn, Fr und ab Fm alle | 300 s | 1,5 | 13,5 |

Ein **Block** ist neunmal so radioaktiv wie Barren und Staub – er macht neunmal so viel Schaden je Treffer. **Erze strahlen nie**: wer Uran abbaut, soll nicht gleich daran sterben. Es zählt das Stärkste im Inventar, nicht die Menge. Kreativ- und Zuschauermodus sind ausgenommen; ohne IC2 gibt es statt der Strahlenkrankheit Wither, und nichts schützt.

**Symbole.** Unter dem Namen von allem, was im Ore Dictionary als Element steht – auch bei Gegenständen und Blöcken anderer Mods –, und bei Eimern und Tanks mit einem Element steht gelb das chemische Symbol: `Cu` unter einem Kupferbarren, `Ag, Pb` unter etwas, das beides ist. Was strahlt, bekommt dazu ☢ – ein Uranbarren ja, ein Uranerz nicht. Auf den Bildern selbst ist kein Zeichen.

**Aussehen.** Alle Elemente teilen sich wenige graue Vorlagen – Barren, Staub, Metallblock, Pulverblock, Erzkörner und die Flüssigkeiten –, die beim Zeichnen in der Farbe des Elements eingefärbt werden (den Farben von Jmol). `python/elemente.py` erzeugt sie samt Modellen, Blockzuständen und Sprachzeilen neu aus `Element.java`, wo das Periodensystem steht; es braucht Pillow.

**Noch ohne Quelle.** Was weder Erz noch Nebenprodukt ist, legt milifi an, wenn es fehlt, es kommt im Spiel aber noch nirgends her: die Gase der Luft – Stickstoff, Sauerstoff, Argon und die Edelgase Neon, Krypton, Xenon und Radon, gedacht für einen späteren Luftzerleger –, dazu Wasserstoff, Helium, Fluor, Chlor, Brom, Silicium und Quecksilber, und die künstlichen Elemente Tc, Pm, At, Fr und ab Np alle, gedacht für einen späteren Fusionsreaktor.

### Uhr mit Wochentag

Wer eine Uhr in der Hand hält – egal in welcher –, sieht über der Erfahrungsleiste drei Zeilen: den **Wochentag**, den **Tag** seit Weltbeginn und die **Uhrzeit** mit Sekunden im 24-Stunden-Format. Mitternacht ist Tick 18000, die Woche beginnt mit Tag 1 an einem Montag. Die Höhe ist einstellbar.

Hängt eine Uhr in einem Rahmen, stehen dieselben drei Zeilen direkt auf dem Rahmen, lesbar für jeden im Umkreis von zehn Blöcken.

### Musik passend zum Biom

In der Oberwelt spielt Musik, die zur Umgebung passt: in Wüsten und Tafelbergen drei eigene Stücke (`milifi:music.desert`), für Wald, Taiga, Schnee, Berge, Ebene, Savanne, Dschungel, Sumpf, Meer und Strand, Pilzinseln und unheimliche Biome je eine Auswahl aus der Minecraft-Musik. Wo keine Regel greift, bleibt es bei der gewohnten Musik von Minecraft.

Welche Musik wo läuft, entscheiden Regeln aus Forge-Biomtypen (`SANDY,HOT=desert`, `!` davor heißt „darf nicht haben“, `*` passt immer); die erste passende Zeile gewinnt, `keep` lässt die laufende Musik weiterspielen (Flüsse). Wechselt das Biom, wartet die Mod einige Sekunden, blendet das alte Stück aus und das neue ein. Zwischen zwei Stücken derselben Musik liegt eine kurze Pause statt der 10 bis 20 Minuten von Minecraft. Dimensionen mit eigener Musik behalten sie.

Die Biommusik läuft nur auf dem Client – jeder hört die Musik seiner eigenen Umgebung, der Server braucht nichts. Eigene Stücke trägt man in die Einträge der `sounds.json` ein, in milifi oder per Ressourcenpaket.

### Kryptowährungen

818 Sammelitems, je eines für eine Kryptowährung – das komplette Angebot von Bitpanda, nach Marktwert sortiert und in einem eigenen Reiter **Kryptowährungen** im Kreativmenü. Der Name steht in der Farbe der Münze. Hält man im Tooltip **SHIFT**, steht dort der aktuelle Kurs in Euro in beide Richtungen – was eine Einheit kostet und wie viel man für einen Euro bekommt –, darunter die Quelle.

Die Kurse holt nur der Client, mit einem einzigen Hintergrund-Thread, und nur, solange jemand hinsieht: beim Spielstart einmal, danach erst wieder, wenn ein Tooltip einen Kurs zeigt, und dann noch fünf Minuten lang. Gefragt wird in dieser Reihenfolge:

1. **Binance, Euro-Paar** (z. B. `BTCEUR`) – nur die gerade angesehenen Münzen, in der Vorgabe alle drei Sekunden.
2. **Bitpanda** – ein Abruf für alle Münzen, höchstens alle 30 Sekunden.
3. **Binance, USDT-Paar** (z. B. `ABCUSDT`), über den Euro-Kurs von USDT umgerechnet – springt ein, wenn Bitpanda ausfällt.

Ein Binance-Paar zählt nur, wenn darauf in den letzten 24 Stunden mindestens 100-mal gehandelt wurde – eingestellte Paare meldet Binance sonst weiter, mit ihrem letzten, oft Monate alten Kurs. Hat keine Quelle einen aktuellen Kurs, zeigt der Tooltip den letzten bekannten samt Uhrzeit. Weicht Binance um mehr als die Hälfte von Bitpanda ab, meint Binance vermutlich eine andere Münze mit demselben Kürzel; für diese Münze gilt dann bis zum Neustart nur Bitpanda. Ohne Internet meldet jede Quelle das einmal im Log und versucht es in wachsenden Abständen bis höchstens fünf Minuten wieder, statt die Konsole zu fluten.

38 Münzen haben ein eigenes Bild, die übrigen einen Platzhalter: eine Münze in der Farbe der Währung mit dem Kürzel darauf. Ein echtes Bild legt man einfach unter demselben Namen nach `textures/items/crypto/<kürzel>.png`.

**Münze hinzufügen:** eine Zeile `KÜRZEL|Name|Farbcode` in `assets/milifi/coins.txt` (Farbcode wie bei Minecraft, `0`–`9` oder `a`–`f`), dann im Ordner `python` einmal `python platzhalter.py` (braucht Pillow). Das Skript legt für jede Münze ohne Bild eine Platzhaltermünze in ihrer Farbe an und das Item-Modell dazu; vorhandene Bilder und Modelle rührt es nicht an. Zeilen **nicht löschen**: eine gelöschte Münze verschwindet aus allen Welten.

### Kothaufen

Das Kothaufen-Item fällt bei der [Notdurft](#notdurft-blase-und-darm) an. Man kann es essen – es ist immer essbar –, bereut das aber: Hunger III für eine Minute, Übelkeit, eine kurze Vergiftung und Schwäche, dazu – sofern Matter Overdrive installiert ist – ein Würgegeräusch. Nützlicher ist es auf dem Feld: auf Pflanzen wirkt es wie Knochenmehl. Ungeschorene Schafe färbt es braun. Im Ore Dictionary steht es unter `itemScrap`, ebenso der Dünger von Industrial Foregoing. Rezepte, die `itemScrap` verlangen, nehmen deshalb beides – so lässt sich mit einem CraftTweaker-Rezept auch ein Schrottkasten von IndustrialCraft² daraus craften. Das eingebaute Rezept von IC2 nimmt dafür nur dessen eigenen Schrott.

### Klarheitskapsel

Baut die Sanity einer Sanity-Mod wieder auf – nicht auf einmal, sondern in Schritten: in der Vorgabe 100 Punkte insgesamt, je 1 Punkt pro Minute. Rechtsklick nimmt eine Kapsel, ohne Essanimation und auch mit vollem Hungerbalken. Eine zweite Kapsel verlängert die laufende Kur. Die Kur läuft über Ausloggen und Tod hinweg zu Ende.

Die Kapsel kennt keine bestimmte Sanity-Mod: sie sucht am Spieler nach einem Wert namens `sanity` und funktioniert mit jeder Mod, die ihn so ablegt. Findet sich keiner, sagt sie das und wird nicht verbraucht.

### Hundepfeife

Rechtsklick, und alle eigenen Hunde in Reichweite setzen sich hin – praktisch, wenn das halbe Rudel durch die Baustelle läuft. Die Reichweite liegt bei 64 Blöcken; `0` nimmt jeden geladenen Hund in der aktuellen Dimension. Die Meldung sagt, wie viele sich gesetzt haben, und auch, wenn schon alle saßen.

### Grundgesteintür

Eine Tür, die mit normalem Werkzeug praktisch nicht abzubauen ist (Härte 6000000, einstellbar) und sich **nicht von Hand öffnen** lässt, sondern nur per Redstone, wie eine Eisentür. Wer es trotzdem mit einem Rechtsklick versucht, klopft an – mit Klopfgeräusch und einer freundlichen Nachricht im Chat.

### Brennstoffe und Kohleblöcke

Zucker- und Kaktuskohle brennen im Ofen 400 Ticks und schmelzen damit zwei Gegenstände, Zucker- und Kaktuskoks doppelt so lange.

Dazu 24 Kohleblöcke, benannt nach dem griechischen Alphabet von Alpha bis Omega. Mit jeder Stufe steigt die Härte um das Neunfache, von 45 bei Alpha bis in Bereiche, in denen ein Abbau rechnerisch keinen Sinn mehr hat.

### Konserven aus jedem Lebensmittel

Jedes Lebensmittel lässt sich in der **Canning Machine** von IndustrialCraft² in Konservendosen abfüllen: je Hungerpunkt geht eine leere Dose hinein und kommt eine gefüllte heraus – ein Brot mit 5 Hungerpunkten füllt also 5 Dosen. Gesucht wird, wenn alle Mods ihre Items angelegt haben, in der ganzen Item-Liste, für jede Sorte eines Lebensmittels einzeln – roher Kabeljau und Kugelfisch sind dasselbe Item. Auch Schädliches lässt sich abfüllen; die Wirkung kommt nicht mit in die Dose.

Was schon ein Abfüllrezept hat, bleibt, wie es ist – IC2 bringt für 20 Vanilla-Lebensmittel eigene mit, teils mit anderen Mengen. Ausnahmen stehen in `Foods never put into tin cans?`. Ohne IC2 passiert nichts.

### Commandblöcke im Überlebensmodus

Vanilla lässt Command- und Strukturblöcke nur im Kreativmodus bedienen. Hier dürfen Operatoren das auch im Überlebensmodus: für den Handgriff an einem solchen Block – oder mit einem in der Hand – wird der Kreativ-Schalter gesetzt, den Minecraft dafür verlangt, und bei der nächsten anderen Interaktion wieder entfernt. Ob der Spieler die nötigen Rechte hat, prüft Minecraft weiterhin selbst.

Die drei Commandblöcke bekommen außerdem eine einstellbare Härte – in der Vorgabe **6000000**, mit normalem Werkzeug also praktisch nicht abzubauen – und stehen im Kreativ-Reiter *Redstone*. Baut man doch einen im Überlebensmodus ab, fällt er als Gegenstand heraus, und das Werkzeug verliert einen Haltbarkeitspunkt.

### Energie 1:1 in fremden Mods

In Revelation++ ist jede Energieeinheit so viel wert wie jede andere: 1 RF = 1 FE = 1 EU = 1 MJ = 1 J. Mekanism, Galacticraft, Industrial Wires und Energy Converters stellt das Pack per Config darauf ein. Ein paar Mods haben ihr Verhältnis aber fest im Code – meist 1 EU = 4 RF und 1 MJ = 10 RF. Zusammen mit den 1:1-Wandlern entstünde Energie aus dem Nichts, etwa Flux Point → Mekanism-Kabel (1 RF = 1 EU) → MFE → Flux Plug (1 EU = 4 RF) → und wieder von vorn.

Deshalb meldet milifi neben dem `ItemIdTransformer` einen zweiten Transformer an, den `EnergyUnitTransformer`. Er tauscht beim Laden genau diese festen Faktoren aus:

| Mod | Klasse | Änderung |
|---|---|---|
| **Flux Networks** | `TileIC2Energy`, `IC2EnergyHandler`, `FluxUtils` | Flux Plug und Flux Point rechnen 1 EU = 1 FE (vorher 4); die EU-Anzeige teilt nicht mehr durch 4. |
| **Forestry** | `TileEngineElectric` | Der Elektromotor gibt so viel RF ab, wie er EU verbraucht (vorher 20 RF für 5 EU, mit Schaltkreisen bis 1:5). |
| **QuarryPlus** | `APowerTile`, `MjReceiver` | 1 EU zählt 100 000 statt 400 000 Mikro-MJ, so viel wie 1 RF; von BuildCraft-MJ zählt ein Zehntel. Die interne Einheit (1 MJ = 10 RF) und damit alle Kosten in RF bleiben. |
| **Binnie** (Extra Bees, Extra Trees, Genetics) | `PowerSystem`, `MjHelper` | EU zählt so viel wie RF (vorher das Vierfache), BuildCraft-MJ ebenso (vorher das Zehnfache). |

Jede Klasse wird ganz oder gar nicht angepasst. Findet der Transformer nicht genau die erwarteten Stellen – etwa nach einem Update der Mod –, bleibt die Klasse unverändert, und im Log steht eine Warnung mit `Energie 1:1`. Fehlt eine der Mods, passiert nichts.

### Items mit hohen Nummern im LAN

Minecraft 1.12 schreibt die Nummer eines Items als `short` in jedes Netzwerkpaket – mehr als 32767 passt nicht hinein. *RoughlyEnoughIDs* (REID) hebt die Grenze bei der Vergabe auf, lässt das Netzformat aber, wie es ist. Ein Item mit höherer Nummer kommt beim Empfänger deshalb kaputt an, und die Verbindung bricht ab, etwa mit „found 4 bytes extra“ oder „fieldSize is too long“. Wer die Welt selbst öffnet, merkt davon nichts – erst wer per LAN oder auf einem Server mitspielt.

Der `ItemIdTransformer` setzt deshalb einen Abzweig an den Anfang von `PacketBuffer.writeItemStack` und `readItemStack`: Bis 32767 bleibt alles Byte für Byte wie bei Minecraft, größere Nummern gehen mit einem Merker und als VarInt über die Leitung. Gastgeber und Gäste brauchen dafür dieselbe milifi-Jar.

### Fortschritte

| Fortschritt | Aufgabe |
|---|---|
| **Holzkopf** | Trage eine komplette Holzrüstung. Zählt schon, sobald alle vier Teile im Inventar liegen. |
| **HDPE wie »Hält Doch Praktisch Ewig«** | Repariere ein Plastik-Werkzeug im Amboss. HDPE hat kein Reparaturmaterial, es geht also über zwei gleiche Werkzeuge; Umbenennen allein zählt nicht. |
| **Winterdienstmeister** | Stelle eine Schneeschaufel her und benutze sie bis zum bitteren Ende. Beides muss passieren, nicht unbedingt mit derselben Schaufel. |
| **???** | Versteckt – ein Osterei, das man selbst finden soll. Die Auflösung steht bei `Bladder sinks?` in der [Konfiguration](#konfiguration). |

Was kein Auslöser von Minecraft 1.12 erkennt – Reparieren im Amboss, Herstellen an der Werkbank, das Osterei –, vergibt die Mod selbst. In den JSON-Dateien unter `assets/milifi/advancements` stehen diese Kriterien als `minecraft:impossible`.

---

## Referenz

### Items

Werkzeuge – je Material Schaufel, Spitzhacke, Axt, Schwert und Hacke:

| Registry-Name | Anzeige | Abbaustufe | Haltbarkeit | Effizienz | Schadenswert | Verzauberbarkeit |
|---|---|---|---|---|---|---|
| `milifi:bedrock_*` | Grundgestein… | 4 | 16384 | 6000 | 20 | 3 |
| `milifi:iridium_*` | Iridium… | 4 | unbegrenzt | 10 | 40 | 1 |
| `milifi:ender_*` | Ender… | 2 | 1024 | 7 | 2,5 | 12 |
| `milifi:flint_*` | Feuerstein… | 1 | 164 | 5 | 1,25 | 6 |
| `milifi:plastic_*` | Plastik… (HDPE) | 0 | 400 | 2 | 0,5 | 6 |

`*` steht für `spade`, `pickaxe`, `axe`, `sword`, `hoe`. Der Schadenswert des Materials gilt für Schwert, Spitzhacke und Schaufel; Äxte haben unabhängig davon einen festen Schaden von 8, aus Feuerstein 5.

Rüstungen – je Material Helm, Brustpanzer, Hose und Schuhe:

| Registry-Name | Anzeige | Schutzwerte (Helm/Brust/Hose/Schuhe) | Haltbarkeitsfaktor | Zähigkeit | Verzauberbarkeit |
|---|---|---|---|---|---|
| `milifi:wood_*` | Holz… | 1 / 3 / 2 / 1 | 3 | 0 | 17 |
| `milifi:stone_*` | Stein… | 1 / 3 / 2 / 1 | 4 | 0 | 19 |
| `milifi:bedrock_*` | Grundgestein… | 6 / 16 / 12 / 6 | 16384 | 1024 | 5 |

`*` steht für `helmet`, `chestplate`, `leggings`, `boots`.

Materie-Ausrüstung – nur mit ProjectE, siehe [Materie-Ausrüstung aus ProjectEX](#materie-ausrüstung-aus-projectex):

| Registry-Name | Anzeige, zum Beispiel |
|---|---|
| `milifi:<stufe>_<werkzeug>` | Spitzhacke aus Magenta-Materie, Verblassender Katar |
| `milifi:<stufe>_<teil>` | Helm aus Violetter Materie, Stiefel aus Weißer Materie |

`<stufe>` ist `magenta`, `pink`, `purple`, `violet`, `blue`, `cyan`, `green`, `lime`, `yellow`, `orange`, `white` oder `fading`; `<werkzeug>` ist `pickaxe`, `shovel`, `axe`, `hoe`, `sword`, `shears`, `hammer`, `katar` oder `morning_star`; `<teil>` ist `helmet`, `chestplate`, `leggings` oder `boots`. Zusammen 156.

Materie-Bumerangs – nur mit Reforged und ProjectE, siehe [Materie-Bumerangs](#materie-bumerangs):

| Registry-Name | Anzeige, zum Beispiel |
|---|---|
| `milifi:<stufe>_boomerang` | Bumerang aus Dunkler Materie, Bumerang aus Magenta-Materie |

`<stufe>` ist `dark_matter`, `red_matter` oder eine der zwölf Stufen oben. Zusammen 14.

Chemische Elemente – siehe [Chemische Elemente](#chemische-elemente):

| Registry-Name | Inhalt |
|---|---|
| `milifi:element_ingot` | Barren aller Elemente; die Metadaten sind die Ordnungszahl, `milifi:element_ingot:21` ist Scandium |
| `milifi:element_dust` | Staub, ebenso |

Übrige Items:

| Registry-Name | Anzeige |
|---|---|
| `milifi:snow_shovel` | Schneeschaufel |
| `milifi:poop` | Kothaufen |
| `milifi:soaked_paper` | Pissegetränktes Papier |
| `milifi:dog_whistle` | Hundepfeife |
| `milifi:clarity_capsule` | Klarheitskapsel |
| `milifi:omelet` | Omelette (4 Hungerpunkte) |
| `milifi:item_bedrock_door` | Grundgesteintür |
| `milifi:sugar_charcoal` | Zuckerkohle |
| `milifi:sugar_coke` | Zuckerkoks |
| `milifi:cactus_charcoal` | Kaktuskohle |
| `milifi:cactus_coke` | Kaktuskoks |

Kryptowährungen, je `milifi:<kürzel>` in Kleinbuchstaben – etwa `milifi:btc`, `milifi:eth`, `milifi:1inch`. Alle 818 stehen in [`coins.txt`](src/main/resources/assets/milifi/coins.txt).

### Blöcke

| Registry-Name | Anzeige |
|---|---|
| `milifi:lightningrod` | Blitzableiter |
| `milifi:snowmelter` | Schneeschmelzer |
| `milifi:blockbedrockdoor` | Grundgesteintür |
| `milifi:puddle` | Pfütze |
| `milifi:blockalphacoal` … `milifi:blockomegacoal` | 24 Kohleblöcke |
| `milifi:element_block_0` … `milifi:element_block_7` | Blöcke der Elemente – `element_block_n` trägt die Ordnungszahlen 16 · n bis 16 · n + 15, die Metadaten sind die Ordnungszahl modulo 16 |
| `milifi:element_ore_0` … `milifi:element_ore_5` | Erze der Elemente, ebenso; das letzte mit einem Erz ist Uran (92) |

Die Pfütze bekommt absichtlich **keinen** ItemBlock – sonst könnte man sie im Kreativmodus setzen.

### Flüssigkeiten

| Name | Inhalt |
|---|---|
| `neon`, `fluorine`, `bromine`, `radon` … | die Gase und Flüssigkeiten der Elemente, die milifi hinzufügt – der englische Name in Kleinbuchstaben. Gase sind durchscheinend; die leichter als Luft sind (Wasserstoff, Helium, Neon), haben eine negative Dichte. Es gibt sie in Forges Universaleimer und in Tanks, nie als Block in der Welt. |

Die Notdurft legt keine eigene Flüssigkeit an, sondern nimmt eine vorhandene, in der Vorgabe `sewage` von Industrial Foregoing.

### Entitys

| Registry-Name | Anzeige | Zweck |
|---|---|---|
| `milifi:poop` | Kothaufen | liegt auf dem Boden, gibt beim Aufsammeln ein Item |
| `milifi:seat` | Sitz | unsichtbar, nur damit man auf der Toilette sitzen kann; wird nicht mitgespeichert |

### Sounds

| Sound-Event | Wofür |
|---|---|
| `milifi:dog_farting` | Missgeschick im Darm (7 Varianten) |
| `milifi:vomiting` | Kothaufen gegessen – der Klang stammt aus Matter Overdrive und bleibt ohne diese Mod stumm |
| `milifi:knocking` | Klopfen an der Grundgesteintür (2 Varianten) |
| `milifi:pulse` | Blitzableiter gibt Energie ab |
| `milifi:toilet_flush` | Spülung beim Aufstehen von der Toilette und am Urinal, sobald die Blase leer ist (5 Varianten) |
| `milifi:peeing` | Pinkeln an Toilette und Urinal – läuft in Schleife, solange es läuft (Datei `sounds/toilet/pee.ogg`) |
| `milifi:pooping` | Kacken auf der Toilette, ebenso in Schleife (Datei `sounds/toilet/poop.ogg`) |

Damit ein Klang mit dem Abstand leiser wird, muss die Datei **Mono** sein – eine Stereo-Datei spielt Minecraft ohne Richtung und überall gleich laut.

### Befehl `/harndrang`

Aliasse: `/notdurft`, `/needs`. Ohne Argument kommt die Übersicht.

| Unterbefehl | Rechte | Wirkung |
|---|---|---|
| `block` | alle | Untersucht den Block im Visier: Registry-Name, Metadata, TileEntity samt NBT, ob hier ein Tankanschluss sitzt, ob der Block als Toilette, Urinal oder Waschbecken erkannt wird und ob darunter ein Tank steht. **Das ist der Weg, um die Einträge für die Toilettenliste herauszufinden.** |
| `drink` / `food` | alle | Bewertet den Gegenstand in der Hand: Registry-Name, Metadata, NBT und wie viele mB er in Blase oder Darm bringt. |
| `stand [Spieler]` | fremder Spieler: OP | Zeigt Blase und Darm mit Prozentwert, den noch unverdauten Vorrat, das Verdauungstempo, den Hunger- und Durststand so wie der Wächter ihn sieht und, falls gerade eines läuft, das Geschäft samt Koordinaten – währenddessen ruht die Verdauung. |
| `set <urin\|kot> <mB> [Spieler]` | OP | Setzt einen Wert und leert dabei den Vorrat – sonst füllt sich der gesetzte Wert gleich wieder von selbst. |
| `reload` | OP | Baut die Listen neu auf, liest dabei `drink_stats.json` von ToughAsNails neu ein und berichtet, wie viele Einträge daraus geworden sind, ob der Wächter läuft und welche Durst-Capability er gefunden hat, und ob die eingestellte Flüssigkeit registriert ist. Die Config-Datei selbst liest Forge nur beim Start. |

### Lua-Schnittstelle der Bilderrahmen

**Als Peripheriegerät** (Typ `picture_frame`, an einem Modem):

| Aufruf | Ergebnis |
|---|---|
| `getUrl()` | Bildadresse des angeschlossenen Rahmens |
| `setUrl(url)` | setzt sie |
| `getNBT()` | alle Daten des Rahmens als Tabelle |
| `setTag(key, wert)` | setzt ein einzelnes Feld; `wert` ist eine Zeichenkette und wird als NBT-String geschrieben |
| `getPos()` | x, y, z des Rahmens |
| `getUrlAt(x, y, z)` | wie `getUrl`, aber für einen anderen Rahmen |
| `setUrlAt(x, y, z, url)` | wie `setUrl`, für einen anderen Rahmen |
| `getNBTAt(x, y, z)` | wie `getNBT`, für einen anderen Rahmen |
| `setTagAt(x, y, z, key, wert)` | wie `setTag`, für einen anderen Rahmen |
| `listFrames([radius])` | alle Rahmen in der Nähe als Liste aus `{x, y, z, url}` |

**Als globale Tabelle `frames`** – ohne Kabel, auf jedem Computer. Die Dimensions-ID ist überall freiwillig:

```lua
frames.getPos()                           -- x, y, z, dim des Computers
frames.getUrl(x, y, z [, dim])            -- url oder nil
frames.setUrl(x, y, z, url [, dim])       -- true  oder  false, grund
frames.getNBT(x, y, z [, dim])            -- tabelle  oder  false, grund
frames.setTag(x, y, z, key, wert [, dim]) -- true  oder  false, grund
frames.list([radius [, dim]])             -- liste aus {x, y, z, url}
```

Welche Welt gemeint ist, wird in dieser Reihenfolge entschieden: die mitgegebene Dimensions-ID, sonst die Welt, in der der Computer selbst steht, sonst die Oberwelt.

Beispiel – allen Rahmen im Umkreis von 16 Blöcken dasselbe Bild geben:

```lua
for _, f in ipairs(frames.list(16)) do
    local ok, err = frames.setUrl(f.x, f.y, f.z, "https://example.org/bild.png")
    if not ok then print(f.x, f.y, f.z, err) end
end
```

Welches NBT-Feld die Adresse hält, ist nicht bei allen Rahmen-Mods gleich. Die Config fragt mehrere Schlüssel der Reihe nach ab (`url`, `URL`, `Url`, `link`, `texture`); `getNBT()` zeigt, wie es die eigene Mod nennt.

### Schreibweise der Item- und Blocklisten

Die Listen für Getränke, Nahrung, Toiletten und das Wischwerkzeug benutzen alle dieselbe Schreibweise:

| Eintrag | Bedeutung |
|---|---|
| `modid:name` | jeder Zustand dieses Items oder Blocks |
| `modid:name:3` | nur mit dieser Metadata |
| `modid:name:*` | Metadata ausdrücklich beliebig |
| `modid:name{BlockType:320}` | zusätzlich diese Bedingung in den NBT-Daten |
| `modid:name:3#320` | Notnagel: irgendwo in den Daten steht die Zahl 320 |

Bei Getränken und Nahrung folgt `=` und die Menge in Millibucket, etwa `minecraft:milk_bucket=300`.

Die NBT-Bedingung ist eine **Teilmenge**: alles, was dort steht, muss vorkommen, das Gegenüber darf mehr haben – sonst fiele jedes angebrochene Getränk durch. Zahlen werden über Typgrenzen hinweg verglichen, eine `320` passt also auf ein Int ebenso wie auf ein Short mit demselben Wert.

Die `#`-Form ist für Deko-Mods gedacht, die hunderte Möbel in einen Block stecken und nur über eine Nummer unterscheiden, deren Feldnamen man nicht kennt. Sie ist die schlechtere Wahl: `x`, `y`, `z`, `id` und Arrays werden ausgelassen, aber jedes andere Zahlenfeld zählt mit. Wer den Feldnamen kennt, nimmt die geschweiften Klammern – `/harndrang block` zeigt ihn.

### Konfiguration

Alles steht in `config/milchmannslittlefixes.cfg`. Die Namen unten sind die, die auch im Mod-Options-Menü im Spiel erscheinen.

Änderungen im **Mod-Options-Menü** übernimmt die Mod sofort, auch die Listen der Notdurft. Ausgenommen sind die Härten von Commandblöcken und Grundgesteintür, das Abfrageintervall der Kurse, die Konserven und die Elemente bis auf Strahlung und Symbole – die werden nur beim Start gelesen. Wer die **Datei** von Hand ändert, etwa auf einem Dedicated Server, braucht einen Neustart: Forge liest sie selbst nur beim Start.

<details>
<summary><b>Allgemein</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Y-Position of time string?` | 60 | Höhe der Uhrzeit auf dem Bildschirm, wenn man eine Uhr in der Hand hält. |
| `How much milliseconds between cryptocurrency updates?` | 3000 | Abstand der Binance-Abfragen, solange jemand Kurse ansieht; mindestens 1000. Bitpanda wird höchstens alle 30 s gefragt. |
| `Hardness of all command blocks` | 6000000 | Härte der drei Commandblöcke. Zum Vergleich: Stein 1,5 · Diamanterz 3 · Obsidian 50. |
| `Hardness of the bedrock door` | 6000000 | Härte der Grundgesteintür. |

</details>

<details>
<summary><b>Schnee</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `How much ticks between snow removal attempts?` | 1 | Arbeitstakt des Schneeschmelzers in Ticks; je Takt eine Schicht. |
| `Snow melter maximum radius?` | 0 | Wie weit der Schneeschmelzer höchstens reicht, in Blöcken. `0` heißt ohne Grenze – so weit die Welt um ihn herum geladen ist. |
| `Turn 8 snow layers into a snow block?` | true | Acht Schneeschichten werden zu einem Schneeblock. |
| `Snow compaction chunks per tick?` | 2 | Wie viele geladene Chunks je Tick nach älteren achtfachen Schichten durchgesehen werden; `0` schaltet das ab, neu entstehende werden trotzdem sofort umgewandelt. |
| `Thaw snow blocks with Winter Wonderland?` | true | Schneeblöcke tauen mit, wenn Winter Wonderland taut. Ohne Winter Wonderland wirkungslos. |

</details>

<details>
<summary><b>Konserven</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Can any food in IC2 tin cans?` | true | Jedes Lebensmittel in der Canning Machine abfüllen, eine Dose je Hungerpunkt. Braucht IC2. |
| `Foods never put into tin cans?` | leer | Lebensmittel, die kein Abfüllrezept bekommen, geschrieben wie die Einträge beim Darm, etwa `milifi:poop` oder `minecraft:fish:3`. |

</details>

<details>
<summary><b>Hunde</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Wolf fart volume` | 0.5 | Lautstärke der Geräusche beim Missgeschick im Darm; `0` schaltet sie ab. |
| `Dog whistle range?` | 64 | Reichweite der Hundepfeife in Blöcken; `0` nimmt jeden geladenen Hund der Dimension. |

</details>

<details>
<summary><b>Bilderrahmen</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Picture frame blocks?` | leer | Blöcke, an die sich das Peripheriegerät hängt. Leer heißt: am Datenbestand erkennen, das deckt auch andere Rahmen-Mods ab. Ein Registry-Name je Zeile. |
| `Picture frame url keys?` | `url`, `URL`, `Url`, `link`, `texture` | NBT-Schlüssel, die die Bildadresse halten können, in dieser Reihenfolge probiert. |
| `Picture frame search radius?` | 32 | Größter Radius, den `listFrames()` durchsuchen darf. |

</details>

<details>
<summary><b>Notdurft – allgemein</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Needs fluid?` | `sewage` | Registrierte Flüssigkeit, die in den Tank läuft. Leer oder unbekannt: es wird trotzdem gespült, nur landet nichts im Tank. |
| `Show needs bar?` | true | Balken über der Hotbar. |
| `Needs bar height?` | 85 | Abstand vom unteren Bildschirmrand in Pixeln. Höher setzen, wenn eine andere Mod dort schon etwas zeichnet. |
| `Needs digest per minute?` | 1.0 | Wie viele mB pro Minute aus dem Vorrat nachrücken. |
| `Needs digest percent of store per minute?` | 10.0 | Zusätzlich dieser Anteil des Vorrats pro Minute. Mehrere Mahlzeiten hintereinander sickern damit schneller nach; 0 schaltet es ab. |
| `Watch hunger and thirst bars?` | true | Zählt auch, was ohne Gegenstand in der Hand in den Magen kommt: jede Zunahme von Hunger- und Durstbalken, die sonst niemand gemeldet hat, wird mit den beiden Faktoren unten umgerechnet. Der Durstbalken braucht dafür eine Mod, die einen führt – üblicherweise ToughAsNails. |

</details>

<details>
<summary><b>Notdurft – Blase</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Enable bladder?` | true | Hauptschalter. |
| `Bladder capacity in mB?` | 1000 | Fassungsvermögen. |
| `Bladder warning at percent?` | 75 | Ab hier ein Hinweis im Chat. |
| `Bladder urgent at percent?` | 90 | Ab hier wiederholt über der Hotbar. |
| `Use ToughAsNails drink stats?` | true | `config/toughasnails/drink_stats.json` mitlesen. Die Datei wird direkt gelesen, ToughAsNails muss nicht laufen. |
| `Millibuckets per thirst point?` | 50.0 | Umrechnung von Durstpunkten. Ein Eimer Milch ist 6 Durst, also 300 mB. |
| `Bladder drinks?` | Milch, Wassertrank | Eigene Getränke, `modid:item[:meta][{nbt}]=mB`. Stechen alles andere. |
| `Reset bladder on death?` | true | Blase beim Tod leeren. |
| `Bladder ignores creative?` | true | Kreativ- und Zuschauermodus überspringen; gilt auch für den Darm. |

</details>

<details>
<summary><b>Notdurft – Darm</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Enable bowel?` | true | Hauptschalter. |
| `Bowel capacity in mB?` | 1000 | Fassungsvermögen. |
| `Millibuckets per food point?` | 60.0 | Umrechnung von Hungerpunkten. Brot füllt 5 auf, also 300 mB; ein Steak (8) sind 480 mB. |
| `Bowel foods?` | leer | Eigene Einträge wie bei den Getränken. Nur nötig für Dinge, die kein normales Essen sind, oder um eines zu überschreiben. |
| `Bowel warning at percent?` | 75 | Ab hier ein Hinweis im Chat. |
| `Bowel urgent at percent?` | 90 | Ab hier wiederholt über der Hotbar. |
| `Reset bowel on death?` | true | Darm beim Tod leeren. |

</details>

<details>
<summary><b>Notdurft – Toilette und Pfütze</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Bladder toilets?` | die beiden DecoCraft-Toiletten | Was als vollwertige Toilette gilt. Jeder Eintrag muss den Block genau benennen. |
| `Bladder urinals?` | das DecoCraft-Standurinal | Dasselbe für Urinale. Steht ein Block in beiden Listen, gewinnt diese – ein Urinal ist die engere Aussage. |
| `Bladder sinks?` | das DecoCraft-Waschbecken | Das Osterei, hier die Auflösung: Waschbecken, in die man trotzdem pinkeln kann. Sie gehen wie ein Urinal, samt Tank darunter, und bringen den versteckten Fortschritt *Waschbeckenpisser*. Diese Liste sticht beide darüber aus. Beim bloßen Hinsehen erscheint keine Anzeige, damit sich das Osterei nicht verrät. |
| `Needs relieve per tick?` | 1 | mB pro Tick. 20 Ticks sind eine Sekunde, eine volle Blase dauert also rund 50 Sekunden. |
| `Needs drain in transit per tick?` | 1 | Sind Blase und Darm leer und man bleibt sitzen, wird mit diesem Tempo abgepumpt, was noch unterwegs ist – bis man aufsteht. |
| `Needs urinal range?` | 1.5 | Wie weit man vom Urinal wegtreten darf, bevor es abbricht. |
| `Needs seat height?` | 0.35 | Sitzhöhe über dem Block. Wird nur gebraucht, wenn die Deko-Mod nicht selbst hinsetzt. |
| `Bladder tank search depth?` | 2 | Wie viele Blöcke unter der Toilette nach einem Tank gesucht wird. Ohne Tank und ohne Abwasser-Ziel in der Nähe ist das Klo verstopft. |
| `Needs sewage targets?` | `industrialforegoing:sewage_composter_solidifier` | Blöcke, die das Abwasser zuerst bekommen, vor jedem Tank unter der Toilette. Sie dürfen irgendwo im Umkreis stehen; der nächste wird zuerst gefüllt. Mit einem davon in der Nähe geht es auch ohne Tank. Gesucht wird nur in geladenen Chunks. |
| `Needs sewage target radius?` | 16 | Wie weit diese Blöcke von Toilette, Urinal oder Waschbecken entfernt sein dürfen, in Blöcken. |
| `Needs pollute water?` | true | Ein Missgeschick im Wasser macht das Wasser dort zu Abwasser statt einer Pfütze oder eines Kothaufens. Nur echtes Wasser. |
| `Needs peeing sound?` | true | Das Plätschern beim Pinkeln. Auf dem Server abgeschaltet hört es niemand, auf einem Client nur dieser Spieler nicht. |
| `Needs pooping sound?` | true | Dasselbe für das Plumpsen auf der Toilette. |
| `Bladder wipe item?` | `minecraft:paper` | Womit man eine Pfütze aufwischt. Eines wird je Pfütze verbraucht. Leer heißt: Pfützen bleiben, bis Wasser sie wegspült. |
| `Bladder wipe result?` | `milifi:soaked_paper` | Was man dafür zurückbekommt, `modid:item[:meta][*anzahl]`. Leer heißt nichts. |

</details>

<details>
<summary><b>Trankeffekte</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Stack potion durations?` | true | Hauptschalter für alles in diesem Abschnitt: Addieren, Stufen-Warteschlange und Verweiltrank-Korrektur. |
| `Leave beacon effects alone?` | true | Ambient-Effekte unangetastet lassen. Beacons wenden alle vier Sekunden neu an. |
| `Maximum stacked duration in ticks?` | 0 | Obergrenze für die addierte Dauer; `0` heißt keine. |
| `Effects that add up their level?` | `minecraft:absorption` | Effekte, bei denen sich auch die Stufe addiert. Ein Registry-Name je Zeile. |
| `Maximum added-up amplifier?` | 0 | Obergrenze für die interne Stufe. Sie beginnt bei 0, `7` heißt also Stufe VIII. `0` nimmt das technische Maximum 127. |
| `Lingering potion divisor?` | 5 | Teiler für jede einzelne Anwendung einer Verweilwolke. `1` schaltet die Korrektur ab. |

</details>

<details>
<summary><b>Klarheitskapsel</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Sanity per capsule?` | 100 | Wie viel Sanity eine Kapsel insgesamt zurückgibt. |
| `Sanity per step?` | 1 | Wie viel ein einzelner Schritt gibt. |
| `Ticks between sanity steps?` | 1200 | Abstand zwischen zwei Schritten; 20 Ticks sind eine Sekunde. |

</details>

<details>
<summary><b>Enderperlen der Ender-Werkzeuge</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Ender pearl pitch Offset` | 0 | Neigung der geworfenen Perle. |
| `Ender pearl velocity` | 1.5 | Geschwindigkeit. |
| `Ender pearl inaccuracy` | 1 | Streuung. |
| `Tool damage per thrown ender pearl` | 10 | Wie viel Haltbarkeit ein Wurf kostet. |
| `Cooldown timer length` | 60 | Abklingzeit in Sekunden. |

</details>

<details>
<summary><b>Materie-Werkzeuge</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Matter tools: highest charge?` | 0 | Höchste Ladung der Materie-Werkzeuge; `0` heißt keine Grenze. Verblassend kommt sonst auf 15 – der Hammer räumt dann 31 × 31 × 16 Blöcke, die Axt durchsucht 151 × 301 × 151. Das Scheren von Tieren ist davon unabhängig immer auf 128 Blöcke begrenzt. |

</details>

<details>
<summary><b>Biommusik</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Biome music?` | true | Hauptschalter. Aus heißt: Minecraft spielt seine eigene Musik. Gilt nur für den Client, auf dem die Datei liegt. |
| `Biome music rules` | `RIVER=keep`, `MUSHROOM=mushroom`, `SPOOKY=spooky`, `SWAMP=swamp`, `JUNGLE=jungle`, `BEACH=ocean`, `OCEAN=ocean`, `SNOWY=snow`, `MESA=desert`, `SANDY,HOT=desert`, `SAVANNA=savanna`, `MOUNTAIN=mountain`, `CONIFEROUS=taiga`, `FOREST=forest`, `PLAINS=plains`, `*=default` | Eine Regel je Zeile: Biomtypen, `=`, Musik. Die erste passende gewinnt. Kurze Namen meinen `milifi:music.<name>`, volle Namen wie `minecraft:music.game` gehen auch. |
| `Biome music dimensions` | 0 | Dimensionen mit Biommusik. Dimensionen mit eigener Musik behalten sie immer. |
| `Biome music switch delay` | 5 | So viele Sekunden muss man in einem Biom bleiben, bis dessen Musik übernimmt. |
| `Biome music fade out` | 3 | Ausblenden beim Wechsel, in Sekunden. |
| `Biome music fade in` | 2 | Einblenden eines neuen Stücks, in Sekunden; `0` startet mit voller Lautstärke. |
| `Biome music pause min` | 60 | Kürzeste Pause zwischen zwei Stücken derselben Musik, in Sekunden. |
| `Biome music pause max` | 180 | Längste Pause, in Sekunden. |

</details>

<details>
<summary><b>Elemente</b></summary>

| Option | Vorgabe | Bedeutung |
|---|---|---|
| `Add missing chemical elements?` | true | Hauptschalter: die Elemente hinzufügen, die das Modpack nicht hat. |
| `Elements always present?` | leer | Symbole, die als vorhanden gelten, auch wenn nichts gefunden wurde – je eines pro Zeile, etwa `Na`. |
| `Elements always added?` | leer | Symbole, die milifi hinzufügt, obwohl eine andere Mod sie zu haben scheint. Eisen, Gold und Kohlenstoff lassen sich nicht hinzufügen. |
| `Element ore generation?` | `auto` | Wie die Erze in die Welt kommen: `auto` (über CoFH World, sonst milifi selbst), `cofhworld`, `milifi` oder `off`. |
| `Radioactive elements irradiate?` | true | Strahlung radioaktiver Elemente im Inventar. |
| `Show chemical symbols?` | true | Das chemische Symbol im Tooltip, mit ☢ bei allem, was strahlt. |

</details>

---

## Zusammenspiel mit anderen Mods

Keine davon ist Pflicht. Fehlt eine, entfällt still nur der jeweilige Teil.

| Mod | Wofür |
|---|---|
| **CC:Tweaked** | Bilderrahmen aus Lua steuern. |
| **ProjectE** | Die Materie-Ausrüstung erbt von dessen Werkzeugen und Rüstung; ohne ProjectE gibt es sie und die Materie-Bumerangs nicht. |
| **ProjectEX** | liefert die zwölf Materien für die Rezepte der Materie-Ausrüstung und der Bumerangs. |
| **Reforged** | Die Materie-Bumerangs sind dessen Bumerangs mit stärkerem Werkstoff; ohne Reforged gibt es sie nicht. |
| **Thermal Expansion** | Pulverizer und Induction Smelter verarbeiten die Erze der Elemente; dabei fallen die Nebenprodukte an. |
| **Thermal Foundation, CoFH Core** | Der Rollgabelschlüssel baut den Schneeschmelzer samt Energie ab; Zinnober und Schlacke für den Induction Smelter. |
| **CoFH World** | erzeugt die Erze der Elemente aus `config/cofh/world/milifi_elements.json`. |
| **DecoCraft** | liefert die Toiletten und das Urinal (Vorgaben der Listen). |
| **Industrial Foregoing** | liefert die Flüssigkeit `sewage`, in die die Toilette entleert, und den Sewage Composter, der sie bevorzugt bekommt; sein Dünger steht wie der Kothaufen unter `itemScrap`. |
| **Water Skin** | Dessen eigene Getränke-Auswertung meldet milifi ab: Sie zählte jedes Getränk ein zweites Mal, die Feldflasche sogar als ungefiltertes Wasser. Die Hydrationsanzeige von Water Skin bleibt. |
| **ToughAsNails** | `drink_stats.json` als Quelle für Trinkwerte; die Datei wird direkt gelesen. Der Durstbalken selbst wird über die Capability gelesen, damit auch Durst zählt, den kein Getränk gebracht hat. |
| **IndustrialCraft²** | Konserven aus jedem Lebensmittel in der Canning Machine; die Strahlenkrankheit radioaktiver Elemente und der Hazmat-Anzug, der davor schützt. |
| **IndustrialCraft², Tough Expansion** | Der Quantenhelm isst Dosen aus dem Inventar, der *Thirst Quencher* füllt den Durst aus RF – beides erwischt der Wächter über die Balken, ohne dass eine der Mods vorhanden sein muss. |
| **Winter Wonderland** | Schneeblöcke tauen mit, wenn es taut. |
| **RoughlyEnoughIDs** | Items mit Nummern über 32767 kommen im LAN und auf Servern heil an. |
| **Sanity-Mod** | Ziel der Klarheitskapsel. |
| **Matter Overdrive** | liefert den Klang beim Essen eines Kothaufens. |
| **Energie-Mods** | Blitzableiter und Schneeschmelzer sprechen Forge Energy (RF) und passen damit an Kabel und Speicher aller üblichen Technik-Mods. |
| **Flux Networks, Forestry, QuarryPlus, Binnie** | rechnen EU und BuildCraft-MJ 1:1 wie RF – siehe [Energie 1:1 in fremden Mods](#energie-11-in-fremden-mods). |
| **Tanks und Inventare aller Art** | Alles, was sich bei Forge als Flüssigkeits- oder Item-Anschluss meldet, wird unter der Toilette und neben dem Schneeschmelzer erkannt. |

Die Kurse der Kryptowährungen brauchen auf dem Client eine Internetverbindung zu `api.binance.com` oder `api.bitpanda.com` – eine der beiden genügt.

---

## Bauen

```bash
gradlew genEclipseRuns   # einmalig: Startkonfigurationen für Eclipse
gradlew eclipse          # Eclipse-Projektdateien (IntelliJ: gradlew genIntellijRuns)
gradlew build            # baut build/libs/milifi-<version>.jar
gradlew runClient        # Entwicklungs-Client
```

`build.gradle` legt Klassen und Ressourcen in denselben Ordner (`build/classes/java/main`). Forge sucht Texturen, Modelle und Klänge im Entwicklungs-Client nur neben den Klassen – mit den getrennten Ordnern, die Gradle sonst anlegt, fehlten sie dort alle.

Gebraucht werden Java 8 und ForgeGradle 3.+. CC:Tweaked liegt als `compileOnly` im Buildskript – bewusst **ohne** `fg.deobf`, denn umgeschrieben werden muss nur, wer durch eine fremde Mod hindurch Minecraft-Methoden aufruft. Das passiert hier nicht: alle benutzten Stellen tragen CC-eigene Namen, und Klassennamen sind in SRG und MCP gleich.

ProjectE liegt ebenfalls als `compileOnly` bei, als Jar unter `libs/ProjectE-1.12.2-PE1.4.1.jar` und ebenfalls ohne `fg.deobf`. Die Jar trägt SRG-Namen; den Übersetzer stört das nicht, und beim `reobfJar` sorgt sie dafür, dass die überschriebenen Methoden der Materie-Werkzeuge die richtigen Namen bekommen. Zur Laufzeit kommt ProjectE aus dem Modordner – im Entwicklungs-Client aus `run/mods`. Die beiden Thaumcraft-Schnittstellen unter `src/main/java/thaumcraft` braucht nur der Übersetzer, weil die Rote Rüstung von ProjectE sie trägt; `build.gradle` lässt sie aus dem Jar heraus, damit sie dem echten Thaumcraft nicht im Weg stehen.

Genauso liegen unter `libs/` Reforged (die Materie-Bumerangs erben von dessen Bumerang), CoFH Core (die Schnittstelle `IDismantleable` für den Schneeschmelzer) und Thermal Expansion (die Rezepte der Elemente). Fremde Jars gehören nicht ins Repository; wer selbst baut, legt sie aus dem eigenen Modordner nach `libs/`:

```
libs/ProjectE-1.12.2-PE1.4.1.jar
libs/Reforged-0.7.9-1.12+.jar
libs/CoFHCore-1.12.2-4.6.6.1-universal.jar
libs/ThermalExpansion-1.12.2-5.5.7.1-universal.jar
```

Im Ordner `python` liegen zwei Hilfsskripte, beide brauchen Pillow: `platzhalter.py` legt Platzhaltermünzen für die Kryptowährungen an, `elemente.py` Bilder, Modelle, Blockzustände und Sprachzeilen der Elemente.

Zwei Dinge sind beim Mitarbeiten zu beachten:

- **Die Versionsnummer** ist Jahr + `w` + Kalenderwoche und steht in `Milchmann77Constants.java`, `mcmod.info` und `build.gradle`. Alle drei müssen gleich sein.
- **Zeichenketten in Java-Quellen bleiben reines ASCII.** Das Projekt setzt keine Kodierung für den Compiler; unter Windows liest `javac` die Quellen dann als Windows-1252, und ein Umlaut in einem String käme verstümmelt im Spiel an. Umlaute stehen dort deshalb als `\uXXXX`. Die Sprachdateien unter `assets/milifi/lang` sind dagegen UTF-8 und dürfen Umlaute enthalten.

---

## Mit GitHub abgleichen

`git-sync.cmd` im Projektordner gleicht ihn mit GitHub ab. Vor dem Arbeiten per Doppelklick starten: es speichert, was vom letzten Mal noch offen ist, und holt den Stand von GitHub. Das Fenster bleibt offen; nach dem Arbeiten kurz eintippen, was sich geändert hat, und Enter drücken – dann wird alles gespeichert (Commit) und hochgeladen (Push). Wird das Fenster versehentlich geschlossen, geht alles beim nächsten Start mit hoch.

Beim allerersten Start richtet das Skript das Repository ein: es fragt nach der Adresse eines leeren GitHub-Repositorys sowie nach Name und E-Mail für die Commits, zeigt, welche Dateien hochgehen, und lädt erst nach einem „j“ hoch. Was nicht hochgehen soll – Build-Ausgaben, Entwicklungs-Client, Eclipse-Dateien, die fremden Jars in `libs/`, Sicherungen –, steht in `.gitignore`. Gebraucht wird Git for Windows; die eigentliche Arbeit macht `git-sync.ps1`.

---

## Credits

Milchmann77 und ViVBling.

Häufigkeiten der Elemente in der Erdkruste: *CRC Handbook of Chemistry and Physics*, 97. Auflage, nach der Wikipedia-Liste [Abundance of elements in Earth's crust](https://en.wikipedia.org/wiki/Abundance_of_elements_in_Earth%27s_crust). Farben der Elemente: Jmol.
