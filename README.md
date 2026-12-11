<p align="center"><img src="docs/icon.png" width="128" alt="InkNote-Icon"></p>

<h1 align="center">InkNote</h1>

<p align="center">Notiz-App für Android-Tablets mit Stift – eine GoodNotes-Alternative, die komplett offline läuft.</p>

## Funktionen

- **Schreiben mit Stift:** Füller, Kugelschreiber, Textmarker, Radierer (ganzer Strich oder teilweise), Lasso
- **Durchkritzeln löscht**, Handballen-Schutz, Bewegungsvorhersage für flüssiges Schreiben
- **PDFs** importieren und beschriften, Seiten als PDF exportieren
- **Textfelder** direkt auf der Seite, auf Wunsch in der **eigenen Handschrift** (jeder Buchstabe 3× gezeichnet, zufällige Variante)
- **Bilder** einfügen, verschieben und skalieren
- **Bibliothek** mit Ordnern (Farben, Symbole, eigenes Bild), Suche, Sortierung
- **Karteikarten** mit Vokabel-Scan per Foto (Latein, Englisch …), Texterkennung auf dem Gerät
- Helles und dunkles **Glas-Design**

Läuft auf Android 10 oder neuer. Kein Konto, keine Werbung, keine Internetverbindung nötig – alle Daten bleiben auf dem Gerät.

---

## Anleitung

### 1. Installieren

1. Öffne auf dem Tablet die Seite **[Releases](../../releases/latest)** und tippe unter *Assets* auf **`InkNote-x.y.z.apk`**.
2. Öffne die heruntergeladene Datei (Benachrichtigung oder *Dateien → Downloads*).
3. Android fragt beim ersten Mal, ob der Browser bzw. die Dateien-App **Apps installieren darf** → *Einstellungen* → **Zulassen** → zurück → **Installieren**.
4. Falls *Play Protect* warnt („unbekannte App“): **Trotzdem installieren** bzw. *Weitere Details → Trotzdem installieren*.

**Update:** Neue APK genauso installieren – die alte Version wird ersetzt, deine Notizen bleiben erhalten.

### 2. Erste Schritte

- **Neues Notizbuch:** In der Bibliothek oben rechts auf **Neu** → Notizbuch, Schnelle Notiz, Ordner, PDF oder Bild importieren.
- **Ordner gestalten:** Ordner lange drücken → **Farbe & Symbol …** (auch ein eigenes Bild ist möglich).
- **Notizbuch-Menü:** Notizbuch lange drücken → Umbenennen, Cover ändern, Verschieben, Exportieren / Teilen …
- **Seiten:** Im Editor über das Menü oben rechts Seiten einfügen, duplizieren, drehen oder löschen.

### 3. Werkzeuge

| Werkzeug | So geht’s |
|---|---|
| Stift / Textmarker | Antippen zum Auswählen, **nochmal antippen** für Farbe, Dicke und Stil |
| Radierer | Ganze Striche oder nur Teile wegradieren (in den Werkzeug-Optionen umstellen) |
| Durchkritzeln | Mit dem Stift schnell **hin und her** über etwas kritzeln → es wird gelöscht |
| Lasso | Einkreisen → verschieben, an den Ecken größer/kleiner ziehen, kopieren, löschen |
| Text | Irgendwo auf die Seite tippen und direkt losschreiben. Die Leiste oben stellt Schrift, Größe, Farbe usw. ein. Textfelder lassen sich mit dem Finger verschieben |
| Einfügen | Auf eine leere Stelle **lange drücken** → Einfügen, Text hier schreiben, Bild einfügen |

- **Rückgängig / Wiederholen:** Pfeile oben rechts.
- **Zoomen und Scrollen:** mit zwei Fingern. Der Finger zeichnet nicht, solange ein Stift benutzt wird.
- **Handballen-Schutz:** Kurz nachdem der Stift das Display berührt, werden Fingerberührungen an den Leisten ignoriert (Anzeige „Finger gesperrt“).

### 4. Eigene Handschrift

1. **Einstellungen → Meine Handschrift**: Jeden Buchstaben **3-mal** auf die Heftlinien schreiben.
2. Größe, Abstand, Zeilenabstand und Strichdicke dort einstellen.
3. In einem Textfeld in der Textleiste **„Handschrift“** einschalten – der Text erscheint in deiner Schrift und bleibt trotzdem bearbeitbar. Mit dem Radierer lassen sich einzelne Buchstaben entfernen.

### 5. Karteikarten und Vokabel-Scan

1. In der Seitenleiste der Bibliothek **Lernen** öffnen → neuen Stapel anlegen.
2. Im Stapel **Vokabeln scannen** → Foto der Buchseite machen oder aus der Galerie wählen.
3. InkNote findet den Vokabelblock (z. B. „Lernwortschatz“), ordnet Wort und Bedeutung zu und fasst Formen wie *pāx, pācis f.* zusammen.
4. Liste prüfen, bei Bedarf **Seiten tauschen**, dann **Karten hinzufügen**.

### 6. Einstellungen

Unter **Einstellungen**: Darstellung (Wie System / Hell / Dunkel), Akzentfarbe, *Nur Stift zeichnet*, *Zwei-Finger-Tippen macht rückgängig*, *Durchkritzeln löscht*, *Handballen-Schutz* und *Meine Handschrift*.

---

## Selbst bauen

- In Android Studio öffnen und mit ▶ auf ein per USB-Debugging verbundenes Gerät installieren,
- oder unter Windows `InkNote-Build.bat` starten (richtet bei Bedarf das Android SDK ein, baut und installiert).

Technik: Kotlin, Jetpack Compose, Room, ML Kit (Handschrift- und Texterkennung, on-device).
