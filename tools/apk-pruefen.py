#!/usr/bin/env python3
"""LiLaunch: APK vor der Übergabe prüfen (Ausgabe = Prüfprotokoll für die Karte).

    tools/apk-pruefen.py <apk> [release]

1. Jeder Feldzugriff auf LiLaunch-/Launcher3-Klassen trifft ein vorhandenes Feld, auch über
   Oberklassen (fand am 18.10. den Absturz NoSuchFieldError $stable aus einem inkrementellen Build).
2. Keine INTERNET-Berechtigung, kein Vordergrunddienst.
3. Jede exportierte Komponente ist mit einem Recht geschützt, das Android selbst anlegt oder das
   APK mit Schutzstufe „signature“ anlegt; sonst könnte eine fremde App ein gleichnamiges Recht
   anlegen und sich selbst geben (Michelle 19.10., LauncherProvider, Karte e1d1bae5). Exportierte
   Komponenten ganz ohne Recht werden aufgelistet.
4. Mit „release“: keine LeakCanary-Klassen im APK.
"""
import glob
import hashlib
import os
import re
import subprocess
import sys
import tempfile
import zipfile

EIGENE = ("Lapp/lawnchair/", "Lcom/android/launcher3/", "Lcom/android/quickstep/")


def werkzeug(name):
    sdk = os.environ.get("ANDROID_HOME", os.path.expanduser("~/Android/Sdk"))
    return sorted(glob.glob(f"{sdk}/build-tools/*/{name}"))[-1]


def main():
    apk = sys.argv[1]
    release = len(sys.argv) > 2 and sys.argv[2] == "release"
    fehler = False
    print("APK:", apk)
    print("SHA-256:", hashlib.sha256(open(apk, "rb").read()).hexdigest())
    badging = subprocess.run([werkzeug("aapt2"), "dump", "badging", apk], capture_output=True, text=True).stdout
    print(re.sub(r" platformBuild.*", "", badging.splitlines()[0]))

    felder, oberklasse, zugriffe = set(), {}, set()
    klassen = set()
    zugriff_re = re.compile(r"[is](?:get|put)(?:-[a-z]+)? [^L]*(L[^;]+;)\.([\w$]+):")
    with tempfile.TemporaryDirectory() as tmp:
        with zipfile.ZipFile(apk) as z:
            dexe = [n for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
            z.extractall(tmp, dexe)
        for dex in dexe:
            dump = subprocess.run([werkzeug("dexdump"), "-d", os.path.join(tmp, dex)],
                                  capture_output=True, text=True, errors="replace").stdout
            klasse, in_feldern = None, False
            for zeile in dump.splitlines():
                if zeile.startswith("  Class descriptor  :"):
                    klasse = zeile.split("'")[1]
                    klassen.add(klasse)
                elif zeile.startswith("  Superclass        :"):
                    oberklasse[klasse] = zeile.split("'")[1]
                elif zeile.startswith(("  Static fields", "  Instance fields")):
                    in_feldern = True
                elif zeile.startswith(("  Direct methods", "  Virtual methods")):
                    in_feldern = False
                elif in_feldern and "name          :" in zeile:
                    felder.add((klasse, zeile.split("'")[1]))
                else:
                    m = zugriff_re.search(zeile)
                    if m and m.group(1).startswith(EIGENE):
                        zugriffe.add((m.group(1), m.group(2)))

    def vorhanden(klasse, name):
        while klasse:
            if (klasse, name) in felder:
                return True
            if klasse == "Ljava/lang/Object;":
                return False
            if klasse not in klassen:
                # Oberklasse aus Android selbst (View, RectF …): Felder dort kann das APK nicht zeigen
                return True
            klasse = oberklasse.get(klasse)
        return False

    # Zugriffe auf Klassen, die gar nicht im APK sind (z. B. Systemklassen zur Laufzeit), zählen nicht
    fehlend = sorted(f"{k}.{n}" for k, n in zugriffe if k in klassen and not vorhanden(k, n))
    print(f"Feldzugriffe geprüft: {len(zugriffe)}, Klassen: {len(klassen)}")
    if fehlend:
        fehler = True
        for f in fehlend:
            print("  ✘ FEHLT:", f)
    else:
        print("  ✔ alle Felder vorhanden")

    rechte = subprocess.run([werkzeug("aapt2"), "dump", "permissions", apk], capture_output=True, text=True).stdout
    for recht in ("android.permission.INTERNET", "android.permission.FOREGROUND_SERVICE"):
        if f"'{recht}'" in rechte:
            print(f"  ✘ {recht} vorhanden")
            fehler = True
        else:
            print(f"  ✔ kein {recht}")

    fehler |= pruefe_exportierte(apk)

    if release:
        if any(k.startswith("Lleakcanary/") for k in klassen):
            print("  ✘ LeakCanary im Release-APK")
            fehler = True
        else:
            print("  ✔ keine LeakCanary-Klassen")

    print("ERGEBNIS:", "NICHT bestanden" if fehler else "bestanden")
    sys.exit(1 if fehler else 0)


KOMPONENTEN = ("activity", "activity-alias", "service", "receiver", "provider")
ANDROID = "http://schemas.android.com/apk/res/android:"


def pruefe_exportierte(apk):
    baum = subprocess.run([werkzeug("aapt2"), "dump", "xmltree", "--file", "AndroidManifest.xml", apk],
                          capture_output=True, text=True).stdout
    elemente = []  # (Einrückung, Name, {Attribut: Wert})
    for zeile in baum.splitlines():
        e = re.match(r"(\s*)E: ([\w-]+)", zeile)
        if e:
            elemente.append((len(e.group(1)), e.group(2), {}))
            continue
        a = re.match(r"\s*A: " + re.escape(ANDROID) + r"(\w+)\([^)]*\)=(?:\"([^\"]*)\"|(\S+))", zeile)
        if a and elemente:
            elemente[-1][2][a.group(1)] = a.group(2) if a.group(2) is not None else a.group(3)

    eigene = {}
    for _, name, attr in elemente:
        if name == "permission" and "name" in attr:
            eigene[attr["name"]] = int(attr.get("protectionLevel", "0"), 0)

    fehler, offen, geprueft = False, [], 0
    for i, (tiefe, name, attr) in enumerate(elemente):
        if name not in KOMPONENTEN:
            continue
        exportiert = attr.get("exported")
        if exportiert is None:
            # ohne Angabe exportiert nur, wer einen intent-filter hat (vor Android 12 erlaubt)
            kinder = []
            for t, n, _ in elemente[i + 1:]:
                if t <= tiefe:
                    break
                kinder.append(n)
            exportiert = "true" if "intent-filter" in kinder else "false"
        if exportiert != "true":
            continue
        geprueft += 1
        rechte = [attr[k] for k in ("permission", "readPermission", "writePermission") if k in attr]
        if not rechte:
            offen.append(f"{name} {attr.get('name')}")
        for recht in rechte:
            if recht.startswith("android.permission."):
                continue
            stufe = eigene.get(recht)
            if stufe is None:
                print(f"  ✘ {name} {attr.get('name')}: Recht {recht} ist nirgends angelegt")
                fehler = True
            elif stufe & 0xF not in (2, 3):  # signature bzw. signatureOrSystem
                print(f"  ✘ {name} {attr.get('name')}: Recht {recht} nicht „signature“ (0x{stufe:x})")
                fehler = True
    print(f"Exportierte Komponenten geprüft: {geprueft}")
    if not fehler:
        print("  ✔ alle Schutzrechte angelegt und „signature“ oder von Android")
    for o in offen:
        print("  · ohne Recht exportiert:", o)
    return fehler


if __name__ == "__main__":
    main()
