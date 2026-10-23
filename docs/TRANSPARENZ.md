# LiLaunch – Transparenzbericht (Entwurf)

Stand 22.10.2026, LiLaunch 0.2.210, Grundlage Lawnchair 16-dev 6b426467a0.
Entwurf von Claude 🟠, von Michelle 🔵 gegen 0.2.52 geprüft (Kommentar auf 30b0d73b). Vor dem Öffentlichmachen
des Repos wird dieser Bericht fertiggestellt.

## Kurzfassung

- **LiLaunch geht nicht ins Internet.** Die App hat keine Internet-Berechtigung, Android
  lässt sie also keine Verbindung aufbauen.
- **Keine Tracker, keine Werbung, keine Analyse-Dienste.** KI-Modelle bringt LiLaunch nicht mit;
  nur eines, das du selbst lädst, läuft auf dem Gerät (Einstellungen › „KI-Modelle“, ab 0.2.93).
- Alles, was LiLaunch über deine Apps, Kontakte oder Dateien erfährt, bleibt auf dem Gerät.
- Zugriffe auf Kontakte, Benachrichtigungen, Nutzungsstatistik und Bedienungshilfen gibt es nur,
  wenn du sie ausdrücklich einschaltest. Auf Dateien greift LiLaunch nur in Ordnern zu, die du
  selbst freigibst.
- Jede APK wird vor der Übergabe mit `tools/apk-pruefen.py` geprüft: keine Internet-Berechtigung,
  kein Vordergrunddienst. Von außen erreichbare Teile mit einem Recht sind nur mit Rechten
  geschützt, die Android selbst oder LiLaunch mit Schutzstufe „signature“ anlegt. Teile ohne Recht
  sind die üblichen Einstiege einer Home-Bildschirm-App (siehe „Von außen erreichbar“).
- Jede APK lässt sich einem eingecheckten Stand zuordnen: Die Commits von LiLaunch, LiMaterial,
  LiModelle und LiUI stehen im APK (ab 0.2.97 bzw. 0.2.102).

## Was gegenüber Lawnchair ausgebaut ist

| Lawnchair-Funktion | Wohin sie Daten schickte | In LiLaunch |
|---|---|---|
| Fehlerbericht hochladen | katb.in (Text des Fehlerberichts) | entfernt; Bericht lässt sich nur teilen oder kopieren |
| Info-Meldungen | lawnchair.app (Abruf beim Öffnen der Einstellungen) | entfernt, ab Werk aus |
| Updater für Testfassungen, Mitwirkende | api.github.com, lädt APK-Dateien | entfernt |
| Suchvorschläge | Google, DuckDuckGo, Startpage, Kagi oder eigener Anbieter (jeder getippte Suchbegriff) | entfernt; ab Werk aus |
| Google-Schriften | Google-Play-Dienste (Schriftname) | entfernt; seit 0.2.140 auch die mitgelieferte Liste aller Google-Schriften (`google_fonts.json`), der Code zum Laden über die Play-Dienste und die Bibliothek `ui-text-google-fonts`. Die mitgelieferte Schrift Google Sans Flex ist seit 0.2.139 entfernt. Es gibt nur Systemschriften und selbst gewählte Schriftdateien |
| Bibliotheken retrofit, okhttp, coil | – | entfernt; im APK sind keine okhttp-, retrofit- oder coil-Klassen mehr |
| Root-Hilfe libsu (Ausschalten, Bildschirmfoto über Root) | – | entfernt |
| Dateisuche über alle Dateien, Fotos/Videos und Musik | – (lokal, aber Vollzugriff) | ersetzt: nur selbst freigegebene Ordner, siehe unten |
| Hintergrundbild in Sicherungen | – (lokal, braucht Vollzugriff) | entfernt; Sicherungen enthalten Layout und Einstellungen |
| Launcher-Statistik an das System (statsd: Belegung des Home-Bildschirms, Tipp-, Lade- und Anzeige-Ereignisse) | an Androids Statistikdienst auf dem Gerät; ob und wohin das System sie weitergibt, entscheidet der Gerätehersteller | entfernt (0.2.13): LiLaunch meldet sich nicht mehr an und schreibt keine Ereignisse; die lokale Weitergabe an die App-Vorschläge bleibt |

Weiter vorhanden, aber ohne Netz durch LiLaunch:

- **Websuche** (ab Werk aus): Wer sie einschaltet und eine Websuche startet, öffnet den
  Browser mit dem Suchbegriff. Dann sieht der Suchanbieter den Begriff, LiLaunch selbst sendet nichts.
- **Google-Feed links vom Home-Bildschirm** (ab Werk aus): funktioniert nur mit einer
  zusätzlich installierten Brücken-App. Wird in Phase 2 durch die Heute-Ansicht ersetzt.
- **„Im Store öffnen“** (Menü beim langen Drücken auf eine App): erscheint nur, wenn Android als
  Installationsquelle der App einen dieser Stores meldet: Google Play, Aurora Store, F-Droid,
  G-Droid oder Droid-ify. LiLaunch öffnet dann genau diesen Store auf dem Gerät mit der
  Paketkennung der App (`market://details?id=…`, bei F-Droid `https://f-droid.org/packages/…/`,
  bei Droid-ify `droidify://details?id=…`, jeweils fest an die Store-App gebunden, nie im Browser).
  Was der Store dann lädt, entscheidet der Store; LiLaunch selbst sendet nichts.

Nur in Testfassungen (Debug-Build, nie in der Release-Fassung): zwei Empfänger für Befehle
über `adb`. `DEBUG_BADGE` setzt Beispielzahlen an Symbolen. `DEBUG_FOLDER` schaltet Teile der
Ordner-Unschärfe ab (`mode`, `surfaces`), setzt mit `bottom` den ersten Ordner der sichtbaren
Seite in die unterste Reihe (verändert die Belegung des Home-Bildschirms), stellt mit `focusloss`
den Fokusverlust beim Ziehen nach und löst mit `a11yremove` die Bedienungshilfen-Aktion
„Entfernen“ aus (öffnet nur die Rückfrage, entfernt wird erst nach „Vom Home-Bildschirm entfernen“).
`shuffle` stellt Foto-Shuffle ohne Fotoauswahl ein (nur mit vorher per `adb` abgelegten Testbildern),
`sigma` rechnet die Unschärfe der Fassung mit anderem Radius neu, und `backdroplog` schreibt Zoom
und Maße der Unschärfe-Ausschnitte ins Protokoll. `glas` schaltet Liquid Glass ab und wieder an,
`glassigma` rechnet die Glas-Fassung mit anderem Radius neu, und `blatt` öffnet Prüfblätter ohne
Tippen (`anpassen`, `widgets`, `hinweis`, `aktionen`, `popover`, `eingabe`; deren Knöpfe tun nichts).
`schatten` schaltet den Schatten unter Hinweisbox und Popover ab und wieder an. `a11yaction`
löst eine Bedienungshilfen-Aktion mit dieser Beschriftung am genannten Symbol oder Widget der
sichtbaren Seite bzw. im Dock aus, so wie ein Bildschirmleser es täte, aber ohne TalkBack (z. B.
„Größe anpassen“ öffnet nur das Menü dazu; was die Aktion sonst tut, tut sie auch hier).
Seit 0.2.136 nehmen beide Empfänger Befehle nur von Absendern mit dem Recht
`android.permission.DUMP` an – das hat die `adb`-Shell, aber keine gewöhnliche App (Befund
6b933ebd: vorher konnte jede App auf dem Gerät sie auslösen). Dazu lässt die Datei `files/ohne-unseal` (per
`adb shell run-as … touch` angelegt) RestrictionBypass beim Start aus, um zu prüfen, ob LiLaunch
ohne auskommt. Alle lesen keine Mitteilungen und senden nichts.

## Von außen erreichbar

Was andere Apps bei LiLaunch aufrufen können, prüft `tools/apk-pruefen.py` bei jeder APK.

- **Belegung des Home-Bildschirms** (`LauncherProvider`): nur für LiLaunch selbst (seit 0.2.27,
  Karte e1d1bae5). Vorher war er nach außen offen und mit zwei Rechten geschützt, die in LiLaunch
  gar nicht angelegt waren. Eine fremde App hätte sie selbst anlegen und die Belegung lesen oder
  ändern können.
- **Raster-Vorschau für die Hintergrundbild-Auswahl** (`LauncherCustomizationProvider`): prüft
  im Code, dass der Aufrufer `BIND_WALLPAPER` (nur das System) oder das eigene Recht
  `GRID_CONTROL` (signature) hat.
- **Bild als Hintergrund übernehmen** (`SetWallpaperActivity`, seit 0.2.47): nimmt ein Bild
  (`image/*`) über „Teilen“ (`SEND`), „Verwenden als“ (`ATTACH_DATA`) und „Zuschneiden und als
  Hintergrund festlegen“ (`CROP_AND_SET_WALLPAPER`) an. LiLaunch liest nur dieses eine Bild, zeigt
  eine Vorschau und setzt erst nach „Hinzufügen“ und einer Auswahl im Aktionsblatt. Eine fremde
  App kann den Hintergrund also nicht ohne dein Tippen ändern, und es fließen keine Daten zurück.
- **Home-Bildschirm, Einstellungen, Widget hinzufügen, Symbolpaket anwenden**: normale
  Android-Einstiege, die jede Home-Bildschirm-App anbietet.
- **Ohne Recht erreichbar, aus Launcher3/Lawnchair übernommen:** `SessionCommitReceiver` (legt
  nach einer App-Installation das Symbol an), `AppWidgetsRestoredReceiver` (Widgets nach einer
  Wiederherstellung), `LawnchairShortcutActivity` (Kurzbefehl für Gesten anlegen),
  `GestureSandboxActivity` (Gesten-Übung). `SessionCommitReceiver` und
  `AppWidgetsRestoredReceiver` nehmen nur Nachrichten an, die Android selbst senden darf
  (geschützte Systemnachrichten; am Gerät geprüft: eine andere App oder `adb` bekommt „Permission
  Denial“). Von außen sind sie also nicht auslösbar. Sie werten nur die Angaben dieser
  Systemnachricht aus (welche App installiert bzw. welche Widgets wiederhergestellt wurden) und
  senden nichts (Michelle/Richard 20.10., Karte 30b0d73b).
- Nur in Debug-Fassungen: `PreviewActivity`, `ComponentActivity` (Compose-Vorschau) und LeakCanary.

Nicht mehr von außen erreichbar: die Gesten-Aktionen (`RunHandlerActivity`, seit 0.2.28 nur
noch für LiLaunch selbst).

## Berechtigungen

Android zeigt im App-Info-Bildschirm viele Einträge. Die meisten davon **bekommt LiLaunch
gar nicht**, weil Android sie nur Systemteilen gibt (Launcher3 bringt sie aus dem
Android-Quellcode mit). Sie stehen unten in einer eigenen Gruppe.

### Ohne Nachfrage (normale Berechtigungen)

| Berechtigung | Wofür |
|---|---|
| Alle Apps sehen (`QUERY_ALL_PACKAGES`) | Eine Home-Bildschirm-App muss alle Apps anzeigen und starten können |
| App-Verknüpfungen (`ACCESS_SHORTCUTS`) | Kurzbefehle beim langen Drücken auf ein Symbol |
| Hintergrundbild setzen (`SET_WALLPAPER`, `SET_WALLPAPER_HINTS`) | Hintergrund ändern: „Als Hintergrundbildpaar festlegen“ setzt dasselbe Bild für Home- und Sperrbildschirm, „Home-Bildschirm anpassen“ setzt das Original auf den Sperrbildschirm und Farbe, Foto oder weichgezeichnetes Bild auf den Home-Bildschirm (jeweils ohne Sicherung durch Android) |
| Vibrieren (`VIBRATE`) | Rückmeldung beim Ziehen, Wackelmodus |
| Taschenlampe (`FLASHLIGHT`) | Taschenlampen-Aktion im Smartspace (Lawnchair) |
| Statusleiste aufklappen (`EXPAND_STATUS_BAR`) | Geste „Nach unten wischen“ öffnet die Benachrichtigungen |
| Nach dem Start (`RECEIVE_BOOT_COMPLETED`) | aus Launcher3, ohne Wirkung: LiLaunch hat keinen Empfänger dafür (Kandidat zum Entfernen) |
| Apps deinstallieren anfragen (`REQUEST_DELETE_PACKAGES`) | „App entfernen“ – Android fragt jedes Mal nach |
| Google-Suchleiste (`com.google.android.apps.nexuslauncher.permission.QSB`) | Berechtigung der Google-App, nicht von Android: nur wenn die Google-App installiert ist, darf LiLaunch deren Suchleiste einbetten; ohne Google-App wirkungslos |
| Smartspacer (`com.kieronquinn.app.smartspacer.permission.ACCESS_SMARTSPACER`) | Berechtigung der App Smartspacer: nur wenn Smartspacer installiert ist, darf LiLaunch deren Karten anzeigen; ohne Smartspacer wirkungslos |

### Nur auf Nachfrage oder als Sonderzugriff (ab Werk aus)

| Berechtigung | Wofür | Wann gefragt |
|---|---|---|
| Kontakte (`READ_CONTACTS`) | Kontakte in der Suche (Spotlight), nur auf dem Gerät | ab 0.2.181 einmal beim ersten Öffnen von Spotlight; ablehnen ist folgenlos, die Suche zeigt dann keine Kontakte |
| Foto für das Hintergrundbild (System-Fotoauswahl oder von einer anderen App übergeben, keine Berechtigung) | Hintergrundbild wählen; LiLaunch sieht nur das eine gewählte bzw. übergebene Foto (bei „Home-Bildschirm anpassen“ › Foto auch dieses zweite) | nur wenn du „Hintergrundbild wählen“ antippst oder ein Bild an LiLaunch übergibst. LiLaunch legt vom Home-Bild eine auf 1/8 verkleinerte Fassung (scharf, ab 0.2.96, daraus wird die Unschärfe gerechnet) und eine unscharfe Fassung für Dock und Ordner im App-Speicher ab (nicht in Sicherungen). Beide ersetzen die vorigen und werden gelöscht, sobald ein anderes Hintergrundbild gesetzt wird. Aus ihr liest LiLaunch auch die Helligkeit oben und unten, um Status- und Navigationsleiste hell oder dunkel zu zeichnen. Ab 0.2.101 fragt LiLaunch außerdem die vom System berechneten Farbhinweise des Hintergrundbilds ab (`WallpaperManager.getWallpaperColors`, ohne Berechtigung), um die Abdunklung durch das System in den Ausschnitten nachzubilden |
| Ordner für die Dateisuche (Systemauswahl, keine Berechtigung) | Dateisuche nach Dateinamen | nur Ordner, die du unter Suche › Dateien selbst hinzufügst; „Entfernen“ gibt die Freigabe an Android zurück |
| Private Bereiche (`ACCESS_HIDDEN_PROFILES`) | privaten Bereich von Android 15 anzeigen | Android gibt sie nur, solange LiLaunch als Home-Bildschirm eingestellt ist |
| Benachrichtigungen anzeigen (`POST_NOTIFICATIONS`) | Hinweis nach einem Absturz mit Fehlerbericht | Android fragt beim ersten Mal |
| Nutzungsstatistik (`PACKAGE_USAGE_STATS`) | App-Vorschläge nach Häufigkeit | Sonderzugriff in den Android-Einstellungen |
| Benachrichtigungszugriff (Dienst `NotificationListener`) | Punkte bzw. Zahlen an Symbolen | Sonderzugriff in den Android-Einstellungen |
| Bedienungshilfe (`LawnchairAccessibilityService`) | Gesten wie „Doppeltippen zum Sperren“ | Sonderzugriff in den Android-Einstellungen |
| Geräteadministrator (`SleepDeviceAdmin`, Richtlinie nur „Bildschirm sperren“, `force-lock`) | Geste „Bildschirm sperren“ auf älteren Geräten ohne Bedienungshilfe | nur wenn du die Geste wählst und den Administrator in den Android-Einstellungen bestätigst; kein Löschen, kein Passwort |
| Widgets einbinden (`BIND_APPWIDGET`) | Widgets auf dem Home-Bildschirm | Android fragt beim ersten Widget |
| Lagesensor (Schwerkraft, keine Berechtigung nötig) | ab 0.2.209: Glanz und Symbole folgen dezent der Neigung des Geräts (Parallaxe wie iOS) | ab Werk aus; wenn eingeschaltet, nur solange der Home-Bildschirm sichtbar ist und nie bei „Animationen entfernen“. Die Werte verlassen das Gerät nicht (keine Internet-Berechtigung) |

### Bekommt LiLaunch als normale App nicht

Diese Einträge erbt LiLaunch aus Launcher3 und Lawnchair. Android gibt sie nur Apps, die mit
dem Schlüssel des Systems signiert sind, oder sie sind veraltet. LiLaunch kann sie also nicht nutzen:

`ACCESS_HIDDEN_PROFILES_FULL`, `ACCESS_RESTRICTED_SETTINGS`, `ALLOW_SLIPPERY_TOUCHES`,
`BROADCAST_CLOSE_SYSTEM_DIALOGS`, `CAPTURE_BLACKOUT_CONTENT`, `CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS`,
`FORCE_STOP_PACKAGES`, `INTERACT_ACROSS_USERS(_FULL)`, `INTERNAL_SYSTEM_WINDOW`, `MANAGE_ACCESSIBILITY`,
`MANAGE_ACTIVITY_TASKS`, `MANAGE_KEY_GESTURES`, `MANAGE_USERS`, `MONITOR_INPUT`, `READ_DEVICE_CONFIG`,
`READ_FRAME_BUFFER`, `REMOVE_TASKS`, `ROTATE_SURFACE_FLINGER`, `SET_ORIENTATION`, `START_TASKS_FROM_RECENTS`,
`STATUS_BAR`, `STATUS_BAR_SERVICE`, `STOP_APP_SWITCHES`, `SUSPEND_APPS`, `SYSTEM_APPLICATION_OVERLAY`,
`WAKEUP_SURFACE_FLINGER`, `WRITE_SECURE_SETTINGS` (nur per adb von Hand),
`READ/WRITE_HISTORY_BOOKMARKS` (seit Android 6 ohne Wirkung).

Ausdrücklich entfernt: `INTERNET`, `CALL_PHONE`, `FOREGROUND_SERVICE(_DATA_SYNC)`, `READ_MEDIA_*`,
`READ/WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`.

Offen: Berechtigungen, die LiLaunch nicht braucht, später aus dem Manifest nehmen, damit die
Liste im App-Info-Bildschirm kürzer und ehrlicher wird.

## Bibliotheken

Nur im Debug-Build (Testfassung für das Team), nicht im Release: LeakCanary (findet Speicherlecks,
`debugImplementation`). Der Suchtreffer „Flipper“ im Debug-APK ist kein Code, sondern ein Eintrag in
LeakCanarys Liste bekannter Lecks fremder Bibliotheken (Prüfung Michelle/Claude 22.10.).

Keine Tracker, Werbe- oder Analyse-Bibliotheken, keine Google-Play-Dienste. Eingebunden
sind AndroidX und Jetpack Compose (Google, Apache 2.0), Kotlin-Bibliotheken, Material Components,
Guava, Dagger/Hilt, Room, Lottie (Animationen), FuzzyWuzzy (unscharfe Suche), HokoBlur
(Unschärfe), Reorderable, Smartspacer-SDK (spricht nur mit der App Smartspacer, falls
installiert) und LeakCanary (nur in Debug-Fassungen, sucht Speicherlecks; dass es in der
Release-Fassung fehlt, prüft `tools/apk-pruefen.py <apk> release`). Außerdem im APK, ebenfalls
ohne Netz: Protocol Buffers, Accompanist, kotlinx.serialization, AndroidX DataStore und
AndroidX Graphics.

**RestrictionBypass** (ChickenHook, aus Lawnchair übernommen, native Bibliothek `libnrb.so`):
Beim Start hebt LiLaunch damit Androids Sperre für nicht öffentliche Systemschnittstellen
(„hidden API“) für die eigene App auf (`Unseal.unseal()` in `MainProcessInitializer`). Launcher3
braucht einige davon, z. B. für die Animationen beim Öffnen und Schließen von Apps. Die Bibliothek
baut keine Verbindungen auf und liest keine Daten. Sie erlaubt nur Aufrufe nicht öffentlicher
Methoden. Die Berechtigungsprüfungen der Systemdienste bleiben, Rechte, die Android nur dem System
oder signierten System-Apps gibt, bekommt LiLaunch dadurch nicht. Technisch ruft die Bibliothek
`VMRuntime.setHiddenApiExemptions` für alle Klassen auf. Das wirkt nur in LiLaunchs eigenem
Prozess, die Rechteprüfungen der Systemdienste laufen in einem anderen Prozess und bleiben
unverändert (Richard 20.10., Beleg auf Karte 30b0d73b).

**Native Bibliotheken im APK:** `libonnxruntime.so` und `libonnxruntime4j_jni.so` (ONNX Runtime,
nur arm64), `libnrb.so` (RestrictionBypass), `libhoko_blur.so` (HokoBlur, Unschärfe), `libdatastore_shared_counter.so` (AndroidX
DataStore), `libgraphics-core.so` und `libandroidx.graphics.path.so` (AndroidX Graphics). Vollständig
für 0.2.101, gegengeprüft per `unzip -l`.

### Übernommene Werte (LiMaterial)

LiMaterial, das Glas und Bewegung für alle Li-Apps liefert, übernimmt Messwerte und Formeln aus zwei
Projekten unter der MIT-Lizenz und Shader aus einem Projekt unter der Apache-Lizenz 2.0. Fremder Code
im APK sind nur eine Tabelle mit Messdaten (Liquidum) und zwei AGSL-Shader (Kyant):
- **Liquidum** (© 2026 Mohammed AL-Samarraie, github.com/mohamedalsamrai/liquidum): Messung der
  UIKit-Tableiste iOS 26.5. Daraus stammen Federn, Linse, Gel-Flex, Licht unter dem Finger, Hell/Dunkel
  nach Untergrund und die Messtabelle für getöntes Glas (`LiBewegung`, `LiLinse`, `LiGlasUntergrund`,
  `LiGlasToenung`, ab 23.10.2026).
- **liquid-glass-studio** (© 2024 Charles Yin, github.com/iyinchao/liquid-glass-studio):
  Glanzlicht, Randprofil nach Snellius, Farbumrechnung in `LiGlas`.
- **Kyant0/AndroidLiquidGlass „backdrop“ 2.0.1** (© 2025 Kyant, github.com/Kyant0/AndroidLiquidGlass,
  Apache 2.0): Shader für Brechung und Glanz sowie die Werte von Sättigung, Unschärfe, Linse, Glanz und
  Schatten in `LiGlasKyant`. In 0.2.247 war das die Glas-Optik ab Werk; seit 0.2.248 ist sie bis zu Olafs Abnahme
  nur per Messschalter an (Unschärfe nach iOS 27 statt Kyants Katalog). Die Bibliothek
  selbst ist nicht eingebunden, LiLaunch nutzt nur die übernommenen Shader in eigener Umsetzung.

Der Wortlaut der drei Lizenzen steht in `LiMaterial/NOTICE`. Keines der Projekte baut Verbindungen auf.

### ONNX Runtime (KI-Modelle, ab 0.2.93)

Für Einstellungen › „KI-Modelle“ ist ONNX Runtime 1.30.0 (Microsoft, MIT) eingebunden, nur für
arm64-Geräte. Modelle bringt LiLaunch nicht mit: Man lädt eine `.onnx`-Datei selbst von einer
Quelle seiner Wahl und wählt sie über die Dateiauswahl aus. Sie liegt dann in
`no_backup/limodelle/` und läuft nur auf dem Gerät.

ONNX Runtime enthält eine Telemetrie (1DS). LiLaunch sperrt sie vierfach (ab 0.2.96):

1. Vor dem ersten Start von ONNX Runtime setzt LiModelle `ORT_DISABLE_TELEMETRY=1`. Laut
   ORT 1.30.0 (`docs/Privacy.md`, `core/platform/telemetry_environment.h`) entstehen dann für die
   ganze Laufzeit weder Uploader noch Ereignisse noch eine dauerhafte Gerätekennung.
2. Der Start-Provider `ai.onnxruntime.TelemetryInitializer` ist aus dem Manifest entfernt, damit
   wird der Java-Teil zum Senden (`ai.onnxruntime.telemetry.HttpClient`) nie eingerichtet.
3. Jede ORT-Umgebung ruft zusätzlich `setTelemetry(false)` auf, in der Java-Schnittstelle der Name
   für `DisableTelemetryEvents`. Das greift erst nach dem Start der Umgebung, deshalb ist es nur
   die zweite Sperre hinter Punkt 1.
4. Die App hat weder `INTERNET` noch `ACCESS_NETWORK_STATE` (beide aus dem Manifest entfernt,
   `tools/apk-pruefen.py` prüft das).

In 0.2.93–0.2.95 fehlte Punkt 1. Dort stand im Logcat beim ersten Laden eines Modells
`telemetry.cc:453 … 1DS Java HttpClient was not initialized`, der native Teil hatte also zu
starten versucht. Gesendet wurde nichts (Punkte 2 und 4), eine 1DS-Datei entstand nicht
(Michelle 20.10.).

## Lizenz

GNU General Public License Version 3 oder später. Einzelheiten in `NOTICE`.
