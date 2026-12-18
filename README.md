<p align="center">
  <img src="docs/bilder/symbol.svg" width="112" alt="">
</p>

<h1 align="center">LiLaunch</h1>

<p align="center">
  <b>Dein Startbildschirm, aufgeräumt wie am iPhone – mit Ordnern, Widgets und einem Dock aus Glas.</b><br>
  Android · ohne Internetberechtigung · Fork von Lawnchair · GPL-3.0<br>
  <a href="https://lisoftware.de/lilaunch/">lisoftware.de/lilaunch</a>
</p>

<p align="center">
  <a href="https://github.com/veritasX1/LiLaunch/releases/download/v0.2.249/LiLaunch-0.2.249.apk"><b>⬇ APK herunterladen</b></a> · Android · Version 0.2.249<br>
  <sub>SHA-256 03653604ce44448fbe3c267460ce654b80a4ca41c6cb109969ef402ac3e27a5e</sub><br>
  <sub><a href="https://github.com/veritasX1/LiLaunch/releases">alle Versionen</a> · auch auf <a href="https://lisoftware.de/lilaunch/">lisoftware.de/lilaunch</a></sub>
</p>

<p align="center">
  <img src="docs/bilder/01-hero.jpg" width="200" alt="LiLaunch: Einstellungen, gegliedert wie am iPhone">
  <img src="docs/bilder/02-home.jpg" width="200" alt="Home-Bildschirm">
  <img src="docs/bilder/03-gesten.jpg" width="200" alt="Gesten">
</p>

## Was LiLaunch kann

LiLaunch ordnet Apps und Widgets wie auf dem iPhone mit iOS 27. Langes Drücken startet den Wackelmodus,
Ziehen legt Ordner an, und das Dock schwebt als Glasfläche über dem Hintergrund. LiLaunch ist eine normale App,
kein Systemumbau.

- **Ordnen wie am iPhone:** Apps verschieben, Ordner anlegen, Seiten bearbeiten und ausblenden – alles im Wackelmodus.
- **Ordner** im 3×3-Raster, sie öffnen sich mit unscharfem Hintergrund.
- **Echtes Glas:** Lichtbrechung am Rand und echte Unschärfe, nach Messungen am iPhone (Bausteine aus [LiMaterial](https://github.com/veritasX1/LiMaterial)).
- **Widgets** in Hell, Dunkel, Klar und Getönt.
- **Dialoge und Menüs** wie in iOS, **Animationen** nach Apples Vorbild.
- **Alles einstellbar:** Raster, Suche, Ansicht „Heute“, Gesten frei belegen – ohne Konto, ohne Cloud.

## Datenschutz

Ein Startbildschirm sieht jede App, die du öffnest. LiLaunch hat deshalb **keine Internetberechtigung**.
Lawnchairs Netzfunktionen (Updater, Info-Meldungen, Fehlerbericht-Upload, Suchvorschläge, Google-Schriften) sind ausgebaut.
Keine Tracker, keine KI-Modelle.

## Grundsätze

Alle Li-Apps folgen demselben Kompass:

- **Privatsphäre:** Deine Daten bleiben auf deinem Gerät oder deinem eigenen Server.
- **Kontrolle:** Jede Funktion lässt sich abschalten, nichts geschieht ungefragt.
- **Einfachheit:** Bedienung nach Apples Human Interface Guidelines.
- **Kostenlos für immer:** keine Käufe, keine Abos, keine Werbung, keine Telemetrie.

## Laden

APK unter [Releases](https://github.com/veritasX1/LiLaunch/releases) oder auf [lisoftware.de/lilaunch](https://lisoftware.de/lilaunch/).
LiLaunch ist noch in Entwicklung: Die Testfassung installiert sich als eigene App „LiLaunch (Debug)“.

## Bauen

Braucht Java 25, das Unterprojekt und [LiMaterial](https://github.com/veritasX1/LiMaterial) als Nachbarordner (`../LiMaterial`).

```sh
git submodule update --init
JAVA_HOME=/pfad/zu/jdk-25 ./gradlew :assembleLawnWithQuickstepGithubDebug
```

## Herkunft und Lizenz

LiLaunch beruht auf **[Lawnchair](https://github.com/LawnchairLauncher/lawnchair)** – danke an alle, die daran mitgewirkt haben.
Die Beschreibung von Lawnchair steht in [README-Lawnchair.md](README-Lawnchair.md).

GNU General Public License, Version 3 oder später ([COPYING](COPYING)). Lawnchair- und AOSP-Code steht unter der
Apache License 2.0 ([LICENSE.txt](LICENSE.txt)), einzelne Lawnchair-Dateien unter der GPLv3. Einzelheiten in [NOTICE](NOTICE).

---

LiLaunch ist ein privates, nichtkommerzielles Projekt von LiSoftware und steht in keiner Verbindung zu Apple Inc. oder Google.
Genannte Namen gehören ihren Inhabern. Es werden keine Grafiken oder Schriften von Apple mitgeliefert.
Alle Bilder zeigen erfundene Beispieldaten.
