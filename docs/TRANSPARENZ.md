# LiLaunch – Transparenzbericht (Entwurf)

Stand 18.10.2026, LiLaunch 0.1.0, Grundlage Lawnchair 16-dev 6b426467a0.
Entwurf von Claude 🟠, Prüfung durch Michelle 🔵 steht aus. Vor dem Öffentlichmachen
des Repos wird dieser Bericht fertiggestellt.

## Kurzfassung

- **LiLaunch geht nicht ins Internet.** Die App hat keine Internet-Berechtigung, Android
  lässt sie also keine Verbindung aufbauen.
- **Keine Tracker, keine Werbung, keine Analyse-Dienste, keine KI-Modelle.**
- Alles, was LiLaunch über deine Apps, Kontakte oder Dateien erfährt, bleibt auf dem Gerät.
- Zugriffe auf Kontakte, Dateien, Benachrichtigungen, Nutzungsstatistik und Bedienungshilfen
  gibt es nur, wenn du sie ausdrücklich einschaltest.

## Was gegenüber Lawnchair ausgebaut ist

| Lawnchair-Funktion | Wohin sie Daten schickte | In LiLaunch |
|---|---|---|
| Fehlerbericht hochladen | katb.in (Text des Fehlerberichts) | entfernt; Bericht lässt sich nur teilen oder kopieren |
| Info-Meldungen | lawnchair.app (Abruf beim Öffnen der Einstellungen) | entfernt, ab Werk aus |
| Updater für Testfassungen, Mitwirkende | api.github.com, lädt APK-Dateien | entfernt |
| Suchvorschläge | Google, DuckDuckGo, Startpage, Kagi oder eigener Anbieter (jeder getippte Suchbegriff) | entfernt; ab Werk aus |
| Google-Schriften | Google-Play-Dienste (Schriftname) | entfernt |
| Bibliotheken retrofit/okhttp | – | retrofit entfernt; okhttp nur noch als Teil des Bildladers coil, ohne Internet-Berechtigung wirkungslos |

Weiter vorhanden, aber ohne Netz durch LiLaunch:

- **Websuche** (ab Werk aus): Wer sie einschaltet und eine Websuche startet, öffnet den
  Browser mit dem Suchbegriff. Dann sieht der Suchanbieter den Begriff, LiLaunch selbst sendet nichts.
- **Google-Feed links vom Startbildschirm** (ab Werk aus): funktioniert nur mit einer
  zusätzlich installierten Brücken-App. Wird in Phase 2 durch die Heute-Ansicht ersetzt.

## Berechtigungen

Android zeigt im App-Info-Bildschirm viele Einträge. Die meisten davon **bekommt LiLaunch
gar nicht**, weil Android sie nur Systemteilen gibt (Launcher3 bringt sie aus dem
Android-Quellcode mit). Sie stehen unten in einer eigenen Gruppe.

### Ohne Nachfrage (normale Berechtigungen)

| Berechtigung | Wofür |
|---|---|
| Alle Apps sehen (`QUERY_ALL_PACKAGES`) | Ein Startbildschirm muss alle Apps anzeigen und starten können |
| App-Verknüpfungen (`ACCESS_SHORTCUTS`) | Kurzbefehle beim langen Drücken auf ein Symbol |
| Hintergrundbild setzen (`SET_WALLPAPER`, `SET_WALLPAPER_HINTS`) | Hintergrund ändern |
| Vibrieren (`VIBRATE`) | Rückmeldung beim Ziehen, Wackelmodus |
| Taschenlampe (`FLASHLIGHT`) | Taschenlampen-Aktion im Smartspace (Lawnchair) |
| Nach dem Start (`RECEIVE_BOOT_COMPLETED`) | aus Launcher3, wird geprüft |
| Apps deinstallieren anfragen (`REQUEST_DELETE_PACKAGES`) | „App entfernen“ – Android fragt jedes Mal nach |

### Nur auf Nachfrage oder als Sonderzugriff (ab Werk aus)

| Berechtigung | Wofür | Wann gefragt |
|---|---|---|
| Kontakte (`READ_CONTACTS`) | Kontakte in der Suche | erst wenn du „Personen“ in der Suche einschaltest |
| Fotos, Videos, Audio (`READ_MEDIA_*`) und Zugriff auf alle Dateien (`MANAGE_EXTERNAL_STORAGE`) | Dateisuche | erst wenn du die Dateisuche einschaltest |
| Benachrichtigungen anzeigen (`POST_NOTIFICATIONS`) | Hinweis nach einem Absturz mit Fehlerbericht | Android fragt beim ersten Mal |
| Nutzungsstatistik (`PACKAGE_USAGE_STATS`) | App-Vorschläge nach Häufigkeit | Sonderzugriff in den Android-Einstellungen |
| Benachrichtigungszugriff (Dienst `NotificationListener`) | Punkte bzw. Zahlen an Symbolen | Sonderzugriff in den Android-Einstellungen |
| Bedienungshilfe (`LawnchairAccessibilityService`) | Gesten wie „Doppeltippen zum Sperren“ | Sonderzugriff in den Android-Einstellungen |
| Widgets einbinden (`BIND_APPWIDGET`) | Widgets auf dem Startbildschirm | Android fragt beim ersten Widget |

### Bekommt LiLaunch als normale App nicht

Diese Einträge erbt LiLaunch aus Launcher3 und Lawnchair. Android gibt sie nur Apps, die mit
dem Schlüssel des Systems signiert sind, oder sie sind veraltet. LiLaunch kann sie also nicht nutzen:

`ACCESS_HIDDEN_PROFILES(_FULL)`, `ACCESS_RESTRICTED_SETTINGS`, `ALLOW_SLIPPERY_TOUCHES`,
`BROADCAST_CLOSE_SYSTEM_DIALOGS`, `CAPTURE_BLACKOUT_CONTENT`, `CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS`,
`FORCE_STOP_PACKAGES`, `INTERACT_ACROSS_USERS(_FULL)`, `INTERNAL_SYSTEM_WINDOW`, `MANAGE_ACCESSIBILITY`,
`MANAGE_ACTIVITY_TASKS`, `MANAGE_KEY_GESTURES`, `MANAGE_USERS`, `MONITOR_INPUT`, `READ_DEVICE_CONFIG`,
`READ_FRAME_BUFFER`, `REMOVE_TASKS`, `ROTATE_SURFACE_FLINGER`, `SET_ORIENTATION`, `START_TASKS_FROM_RECENTS`,
`STATUS_BAR`, `STATUS_BAR_SERVICE`, `STOP_APP_SWITCHES`, `SUSPEND_APPS`, `SYSTEM_APPLICATION_OVERLAY`,
`WAKEUP_SURFACE_FLINGER`, `WRITE_SECURE_SETTINGS` (nur per adb von Hand),
`READ/WRITE_HISTORY_BOOKMARKS` (seit Android 6 ohne Wirkung), `READ/WRITE_EXTERNAL_STORAGE` (alt),
`CALL_PHONE` (im LiLaunch-Code ungenutzt, wird geprüft).

Offen: Berechtigungen, die LiLaunch nicht braucht, später aus dem Manifest nehmen, damit die
Liste im App-Info-Bildschirm kürzer und ehrlicher wird.

## Bibliotheken

Keine Tracker, Werbe- oder Analyse-Bibliotheken, keine Google-Play-Dienste. Eingebunden
sind AndroidX und Jetpack Compose (Google, Apache 2.0), Kotlin-Bibliotheken, Material Components,
Guava, Dagger/Hilt, Room, Lottie (Animationen), coil (Bildlader, lädt nur lokale Bilder),
FuzzyWuzzy (unscharfe Suche), HokoBlur (Unschärfe), Reorderable, libsu (Root-Hilfe, wird
geprüft), Smartspacer-SDK (spricht nur mit der App Smartspacer, falls installiert) und
LeakCanary (nur in Debug-Fassungen, sucht Speicherlecks).

## Lizenz

GNU General Public License Version 3 oder später. Einzelheiten in `NOTICE`.
