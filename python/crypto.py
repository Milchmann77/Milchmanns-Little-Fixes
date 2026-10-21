import os
import json
import requests

# ===============================
# Ordnerstruktur
# ===============================
model_folder = "resources/assets/milifi/models/item/"
texture_folder = "resources/assets/milifi/textures/items/"
placeholder_texture = os.path.join(texture_folder, "placeholder.png")

os.makedirs(model_folder, exist_ok=True)
os.makedirs(texture_folder, exist_ok=True)

# ===============================
# Prüfen, ob Platzhalter existiert
# ===============================
if not os.path.exists(placeholder_texture):
    print(f"FEHLER: Bitte lade die Platzhalter-Textur herunter und speichere sie als {placeholder_texture}")
    exit(1)

# ===============================
# Binance-API abfragen
# ===============================
binance_url = "https://api.binance.com/api/v3/ticker/price"
response = requests.get(binance_url, timeout=5)
all_pairs = response.json()

# ===============================
# Nur EUR-Paare auswählen
# ===============================
eur_coins = [pair['symbol'][:-3] for pair in all_pairs if pair['symbol'].endswith("EUR")]
eur_coins = sorted(list(set(eur_coins)))

# ===============================
# JSON-Modelle und Texturen erstellen
# ===============================
for coin in eur_coins:
    coin_lower = coin.lower()
    
    # JSON-Model erstellen
    model_path = os.path.join(model_folder, f"{coin_lower}.json")
    model_data = {
        "parent": "item/generated",
        "textures": {
            "layer0": f"milifi:items/{coin_lower}"
        }
    }
    with open(model_path, "w") as f:
        json.dump(model_data, f, indent=4)
    
    # Textur herunterladen
    texture_path = os.path.join(texture_folder, f"{coin_lower}.png")
    github_url = f"https://raw.githubusercontent.com/atomiclabs/cryptocurrency-icons/master/128/color/{coin_lower}.png"
    
    try:
        r = requests.get(github_url, timeout=5)
        if r.status_code == 200:
            with open(texture_path, "wb") as f:
                f.write(r.content)
            print(f"{coin}: Textur heruntergeladen")
        else:
            # Platzhalter kopieren
            if not os.path.exists(texture_path):
                with open(texture_path, "wb") as f:
                    f.write(open(placeholder_texture, "rb").read())
            print(f"{coin}: GitHub-Textur nicht gefunden, Platzhalter genutzt")
    except Exception as e:
        if not os.path.exists(texture_path):
            with open(texture_path, "wb") as f:
                f.write(open(placeholder_texture, "rb").read())
        print(f"{coin}: Fehler beim Herunterladen, Platzhalter genutzt")

print("Alle Item-JSONs und Texturen für EUR-Coins wurden erstellt!")