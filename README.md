# DXF Finder – Android tablet

Projekt pro Android Studio Koala nebo novější. Kotlin, XML layouts, Material Design 3, MVVM, Coroutines, RecyclerView, JCIFS-NG a Kabeja.

## Otevření
1. Rozbalte ZIP.
2. V Android Studiu zvolte **Open** a vyberte složku `DXFFinder`.
3. Nechte Gradle stáhnout závislosti a proveďte **Sync Project with Gradle Files**.
4. Spusťte aplikaci na tabletu nebo emulátoru s Androidem 8.0+.

## Síťové úložiště
Výchozí cesta `\\ctibor\DATA\PLAZMA\AKTUALNI` je rozložena na:
- server: `ctibor`
- SMB share: `DATA`
- podsložka: `PLAZMA/AKTUALNI`

V aplikaci otevřete **Nastavení připojení**. Zadejte uživatele a heslo. Pokud je účet doménový, vyplňte i doménu. Zařízení musí být ve firemní Wi-Fi/VPN a server musí povolovat SMB přes TCP port 445. U anonymního přístupu ponechte uživatele a heslo prázdné.

Heslo je ukládáno pomocí AndroidX EncryptedSharedPreferences. Připojení probíhá až při hledání nebo otevření historie; aplikace si nevyžaduje přístup k celému souborovému systému.

## Funkce
- rekurzivní vyhledávání názvu souboru bez ohledu na velikost písmen
- výsledky seřazené podle názvu
- DXF viewer: tmavé pozadí, bílé entity, zoom gestem, posun, přizpůsobení
- měření vzdálenosti dvěma klepnutími, výsledek v jednotkách výkresu
- informace o výkresu, rozsah geometrie, počet entit a úplná SMB cesta
- historie posledních 20 otevřených výkresů

## Poznámky k DXF
Projekt používá Kabeja jako parserovou závislost. Pro vykreslovací model je přiložen také samostatný čteč ASCII DXF group-code záznamů; zajišťuje stabilní podporu běžných entit LINE, CIRCLE, ARC, POINT, LWPOLYLINE a POLYLINE/VERTEX i tam, kde se rozhraní starší knihovny Kabeja liší. Kabeja se při načítání zkusí inicializovat reflexivně; vlastní vykreslení nepoužívá neověřené API Kabeja.
- Podporované běžné entity: LINE, CIRCLE, ARC, POINT, LWPOLYLINE, POLYLINE/VERTEX.
- Bloky/INSERT, texty, šrafy a některé pokročilé entity nejsou v této základní verzi geometricky rozbalovány.
- Binární DXF není podporován; soubor musí být ASCII DXF.
- `$INSUNITS` se mapuje na mm, cm, m, palce nebo stopy. Pokud proměnná chybí či je nulová, použijí se mm.

## Zabezpečení a provoz
SMB přihlašovací údaje jsou uloženy šifrovaně v úložišti aplikace. Pro produkční firemní nasazení doporučujeme ověřit kompatibilitu autentizace a SMB politik konkrétního serveru/NAS. Nepovolujte SMB1 na serveru jen kvůli aplikaci.


## Nastavení SMB připojení

V aplikaci otevřete **Nastavení** a zadejte celou cestu, například:

- `\\ctibor\DATA\PLAZMA\AKTUALNI`
- `smb://ctibor/DATA/PLAZMA/AKTUALNI`

Doplňte doménu (pokud ji firma používá), uživatelské jméno a heslo. Tlačítko
**Otestovat připojení** ověří existenci složky i oprávnění k výpisu jejího obsahu.
Heslo se ukládá pomocí `EncryptedSharedPreferences`. Tablet musí být ve firemní
síti nebo připojen přes VPN. Používá se SMB2/SMB3.
