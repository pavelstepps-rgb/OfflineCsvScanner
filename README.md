# Offline CSV Scanner 2.0

Android Studio project (Kotlin, Android 12+, CameraX, Google ML Kit bundled Latin OCR, Jetpack Compose Material 3). The app works offline after the initial Gradle dependency download.

## Main functions
- Import and export CSV using the original delimiter (comma, semicolon or tab).
- Automatically detects a code column (`kod`, `kód`, `code`), quantity column (`Počet kusů`, `Pocet kusu`, `Množství`, `Mnozstvi`, `Qty`), loaded quantity (`Načteno`, `Nacteno`) and `Stav`.
- If the quantity column is missing, it is added with default value `1`. If `Načteno` is missing, it is added with default value `0`. The `Stav` column is added if needed.
- Every successful scan or manual lookup increases `Načteno` by one, up to the required `Počet kusů`. `Stav` becomes `OK` only when the required quantity has been reached. Further scans of a completed code do not increase the count.
- The top counters show total required pieces, loaded pieces and remaining pieces.
- Live camera preview does not run OCR continuously. The user presses **SPUSTIT SKENOVÁNÍ** to capture one still image, checks or edits the recognized text, and presses **HLEDAT** to count one piece.
- Three OCR modes: **Barevně** (original image), **Černobíle** (grayscale with mild contrast enhancement), and **Automaticky** (color first, grayscale retry if no valid part-code pattern is found). Default: **Automaticky**.
- Supports markings such as `473-5845 P20` and `442-1245 P115`.

## CSV example
```csv
Kód;Popis;Počet kusů;Načteno;Stav
473-5845 P20;Součást A;5;0;
442-1245 P115;Součást B;2;0;
```

The app preserves existing `OK` rows on import. For legacy CSV files without `Načteno`, an existing `OK` status is migrated as fully loaded.

## Build in Android Studio
1. Open the `OfflineCsvScanner` folder in Android Studio Ladybug or newer.
2. Use JDK 17 and allow Gradle sync (Android Gradle Plugin 8.7.3, Kotlin 2.0.21).
3. Run on an Android 12+ device and grant camera permission.

## Build APK with GitHub Actions
1. Upload the contents of this project folder to the `main` branch of a GitHub repository.
2. Open **Actions** and run **Build Android APK** (it also starts after a push).
3. Download the `OfflineCsvScanner-debug-apk` artifact from the completed workflow and install `app-debug.apk` on the phone.

The GitHub workflow creates a debug APK for testing and direct installation; it is not a Play Store release-signed APK.

## Vylepšené rozpoznávání kódů

OCR používá Google ML Kit Text Recognition (Latin) přímo v zařízení. Po rozpoznání textu aplikace nejprve kontroluje jednotlivé řádky a následně celý text na vzor `123-4567 P20`. V číselných částech kódu opravuje běžné záměny OCR znaků (`O/Q/D` → `0`, `I/L/|/!` → `1`, `Z` → `2`, `S` → `5`, `G` → `6`, `B` → `8`). Opravy se aplikují pouze uvnitř očekávaných číselných pozic, nikoli na celý rozpoznaný text. Výsledek zůstává před vyhledáním editovatelný.

Poznámka: rozpoznávání je nutné ověřit na konkrétním telefonu a skutečných štítcích/dílech; odlesky, rozmazání a velmi malé značení mohou stále vyžadovat ruční opravu.


## Čtení textu z fotografie

Kromě skenování fotoaparátem lze tlačítkem **Vybrat fotografii z galerie** načíst existující snímek. OCR používá Google ML Kit přímo v zařízení. Režimy Barevně, Černobíle a Automaticky platí pro fotoaparát i vybranou fotografii; aplikace respektuje orientaci fotografie podle EXIF. Rozpoznaný text lze před vyhledáním v CSV ručně upravit.
