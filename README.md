# LiLaunch

Startbildschirm für Android im Stil von iOS 18 – eine normale App, kein Systemumbau.
Vorlage sind Apples Human Interface Guidelines und Design Resources (nur als Maßvorlage,
keine Grafiken von Apple).

LiLaunch beruht auf [Lawnchair](https://github.com/LawnchairLauncher/lawnchair)
(Beschreibung von Lawnchair: [README-Lawnchair.md](README-Lawnchair.md)).

## Grundsätze

- **Kein Internet.** Die App hat keine Internet-Berechtigung; Lawnchairs Netzfunktionen
  (Updater, Info-Meldungen, Fehlerbericht-Upload, Suchvorschläge, Google-Schriften) sind ausgebaut.
- **Keine Tracker, keine KI-Modelle.**
- Trebuchet bleibt installiert und ist der Rückfall.

## Bauen

    JAVA_HOME=/opt/android-studio/jbr ./gradlew :assembleLawnWithQuickstepGithubDebug

Braucht Java 21 oder neuer und das Unterprojekt (`git submodule update --init`).

## Lizenz

GNU General Public License Version 3 oder später, siehe [COPYING](COPYING).
Lawnchair- und AOSP-Code steht unter der Apache License 2.0 ([LICENSE.txt](LICENSE.txt)),
einzelne Lawnchair-Dateien unter der GPLv3. Einzelheiten in [NOTICE](NOTICE).
