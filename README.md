# InkNote

Eigene Notiz-App für Android-Tablets mit Stift – eine GoodNotes-Alternative, die komplett offline läuft.

## Funktionen

- Schreiben mit Stift: Füller, Kugelschreiber, Textmarker, Radierer (ganzer Strich oder teilweise), Lasso
- Durchkritzeln löscht, Handballen-Schutz, Bewegungsvorhersage für flüssiges Schreiben
- PDFs importieren und beschriften, Seiten als PDF exportieren
- Textfelder direkt auf der Seite, auf Wunsch in der **eigenen Handschrift** (jeder Buchstabe 3× gezeichnet, zufällige Variante)
- Bilder einfügen, verschieben und skalieren
- Bibliothek mit Ordnern (Farben, Symbole, eigenes Bild), Suche, Sortierung
- Karteikarten mit Vokabel-Scan per Foto (Latein, Englisch …), Texterkennung auf dem Gerät
- Helles und dunkles Glas-Design

## Voraussetzungen

- Android 10 oder neuer (minSdk 29), gedacht für Tablets
- Keine Internetverbindung und kein Konto nötig

## Bauen

- In Android Studio öffnen und mit ▶ auf ein per USB-Debugging verbundenes Gerät installieren
- oder unter Windows `InkNote-Build.bat` starten (richtet bei Bedarf das Android SDK ein, baut und installiert)

Technik: Kotlin, Jetpack Compose, Room, ML Kit (Handschrift- und Texterkennung, on-device).
