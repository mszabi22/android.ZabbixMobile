# Zabbix Mobile

[![Build](https://github.com/mszabi22/android.ZabbixMobile/actions/workflows/build.yml/badge.svg)](https://github.com/mszabi22/android.ZabbixMobile/actions/workflows/build.yml)
[![Licenc: GPL v3](https://img.shields.io/badge/licenc-GPL--3.0-blue.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)

Egyszerű, gyors **Android kliens Zabbixhoz**: egy helyen látod több Zabbix szerver aktív problémáit és triggereit, grafikont nézhetsz róluk, és a telefonról nyugtázhatod őket. Háttérben figyel, és értesít, ha új probléma keletkezik – Google-szolgáltatások, felhő vagy külső szerver nélkül, közvetlenül a saját Zabbixoddal beszélgetve.

> **Nem hivatalos projekt.** A Zabbix a Zabbix SIA védjegye; ez az alkalmazás nem áll kapcsolatban a Zabbix SIA-val.

## Funkciók

**Problémák**
- Több szerver egyszerre, szerverenként külön színnel jelölve
- Csak az aktív, nyugtázatlan, nem elnyomott problémák jelennek meg, engedélyezett triggerrel és engedélyezett hoszttal
- Súlyosság szerinti színezés, automatikus frissítés 30 másodpercenként
- **Balra húzás = nyugtázás**, vagy nyugtázás megjegyzéssel
- Koppintásra grafikon a problémához tartozó adatelemekről

**Triggerek**
- Az összes engedélyezett trigger (legfeljebb 1000 szerverenként) az utolsó értékekkel
- Keresés hosztra és triggernévre; szűrés állapot (Mind / Probléma / OK), minimum súlyosság és szerver szerint
- Csoportosítás: szerver, hoszt, súlyosság vagy állapot szerint
- Hosztonként állandó színcsík, szerverenként színes pont

**Grafikon**
- A trigger numerikus adatelemei (legfeljebb 4 elem), időtávok: 1 óra, 6 óra, 24 óra, 7 nap, 30 nap
- 24 órás és hosszabb időtávnál trend-adatokból rajzol, rövidebbnél nyers előzményekből
- Piros szaggatott vonal jelzi a probléma kezdetét; látszik az utolsó, a minimum és a maximum érték

**Értesítések**
- Háttérszolgáltatás, amely a beállított időközönként lekérdezi a szervereket (15–600 mp, alapértelmezés: 60 mp)
- Minimum súlyosság beállítható (alapértelmezés: Figyelmeztetés)
- Munkaidő mód: kezdő és záró óra, opcionálisan csak hétköznap. A munkaidőn kívül keletkezett, még nyugtázatlan problémákról a munkaidő kezdetekor kapsz értesítést
- Az értesítésből közvetlenül nyugtázhatsz
- Újraindítás és frissítés után magától elindul
- Egy szerver első lekérdezésekor a már meglévő problémákról nem érkezik értesítés, így nem kapsz hirtelen egy csomó riasztást

## Adatvédelem és biztonság

- A szerverek adatai (URL, felhasználónév, jelszó) **titkosítva** tárolódnak (`EncryptedSharedPreferences`, AES-256)
- Az alkalmazás **csak HTTPS-en** kommunikál (a sima HTTP tiltva van)
- Az automatikus Android-biztonsági mentés ki van kapcsolva (`allowBackup=false`)
- Nincs telemetria, nincs analitika, nincs reklám, nincs Firebase/FCM: az app kizárólag az általad megadott Zabbix szerverekkel kommunikál

## Követelmények

- Android 8.0 (API 26) vagy újabb
- Zabbix szerver elérhető **HTTPS**-en, bekapcsolt API-hozzáféréssel
- A bejelentkezést az app a szerver verziója szerint választja: Zabbix 5.4 előtt `user`, 5.4-től `username` mezővel, 6.4-től pedig Bearer tokennel

### Javasolt Zabbix-felhasználó

Hozz létre egy külön felhasználót az appnak (ne az admint használd):

- a szerepkörében legyen engedélyezve az **API-hozzáférés**
- olvasási jog a figyelni kívánt hosztcsoportokra
- ha az appból nyugtázni is akarsz, a szerepkörben engedélyezd a problémák nyugtázását

## Telepítés

### Kész APK

Ha a repóhoz tartoznak kiadások, az APK a [Releases](../../releases) oldalról tölthető le. Telepítés előtt engedélyezned kell az ismeretlen forrásból való telepítést a böngésződnek vagy fájlkezelődnek.

### Fordítás forráskódból

Szükséges: JDK 17 és az Android SDK (platform 35).

```bash
git clone https://github.com/mszabi22/android.ZabbixMobile.git
cd android.ZabbixMobile
./gradlew assembleDebug
```

Az APK itt keletkezik: `app/build/outputs/apk/debug/app-debug.apk`. Telefonra USB-n át közvetlenül is telepítheted:

```bash
./gradlew installDebug
```

Android Studióban a projekt mappáját megnyitva közvetlenül futtatható is.

### Aláírt release APK

A `release` build alapból aláíratlan. Saját kulccsal:

```bash
keytool -genkeypair -v -keystore zabbix-mobile.jks -alias zbx -keyalg RSA -keysize 4096 -validity 10000
./gradlew assembleRelease
zipalign -v -p 4 app/build/outputs/apk/release/app-release-unsigned.apk zbx-aligned.apk
apksigner sign --ks zabbix-mobile.jks --out zabbix-mobile.apk zbx-aligned.apk
```

A `.jks` fájl és a jelszavai soha ne kerüljenek a repóba (a `.gitignore` kizárja őket).

## Első lépések

1. Nyisd meg az appot, és engedélyezd az értesítéseket.
2. **Szerverek** fül, **+** gomb: add meg a nevet, a Zabbix webes felületének címét (elég a hostnév, pl. `zabbix.example.org`, a `https://` automatikusan kiegészül), a felhasználónevet és a jelszót.
3. Az app mentés előtt kipróbálja a kapcsolatot és a bejelentkezést.
4. A **Problémák** fülön megjelennek az aktív problémák. A **Beállítások** fülön állíthatod az értesítések idejét, súlyosságát és a lekérdezés gyakoriságát.

## Használat röviden

| Mit szeretnél | Hogyan |
|---|---|
| Grafikon megnyitása | Koppints a problémára vagy a triggerre |
| Gyors nyugtázás | Húzd balra a problémát |
| Nyugtázás megjegyzéssel | **Nyugtázás megjegyzéssel** gomb a kártyán |
| Nyugtázás értesítésből | **Nyugtáz** gomb az értesítésen |
| Szerver színének váltása | Koppints a színes körre a **Szerverek** fülön |

## Jogosultságok

| Jogosultság | Miért kell |
|---|---|
| `INTERNET` | A Zabbix API elérése |
| `POST_NOTIFICATIONS` | Riasztások megjelenítése (Android 13+) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | A háttérben futó lekérdező szolgáltatás |
| `RECEIVE_BOOT_COMPLETED` | A figyelés automatikus indítása újraindítás után |

A háttérfigyelés egy állandó, minimális prioritású értesítéssel fut (ezt az Android megköveteli). Ha nincs szükséged értesítésekre, a Beállítások fülön kikapcsolhatod, ekkor a szolgáltatás leáll.

## Hibaelhárítás

- **„Érvénytelen válasz (nem Zabbix API?)”**: az URL-nek a Zabbix webes felületének gyökerére kell mutatnia, az app ehhez fűzi hozzá az `api_jsonrpc.php`-t. Ha a Zabbix almappában fut, add meg azt is (pl. `zabbix.example.org/zabbix`).
- **Nem tud csatlakozni**: ellenőrizd, hogy a szerver HTTPS-en elérhető-e a telefonról, és hogy a tanúsítvány érvényes. Az app nem fogad el sima HTTP-t.
- **Nincs értesítés**: nézd meg az Android akkumulátor-optimalizálását, mert egyes gyártók leállítják a háttérszolgáltatásokat. Állítsd az appot „nincs korlátozás” módra. Ellenőrizd a Beállításokban a minimum súlyosságot és a munkaidő módot is.
- **Hiányzó probléma**: az app a nyugtázott, az elnyomott, valamint a letiltott triggerhez vagy hoszthoz tartozó problémákat nem mutatja.

## A projekt felépítése

| Fájl | Szerepe |
|---|---|
| `MainActivity.kt` | Jetpack Compose felület, `MainVm` nézetmodell, Problémák / Szerverek / Beállítások képernyők |
| `Triggers.kt` | Triggerek képernyő: keresés, szűrés, csoportosítás |
| `Graph.kt` | Grafikon-párbeszédablak és a saját rajzolású vonaldiagram |
| `ZabbixApi.kt` | Zabbix JSON-RPC kliens (bejelentkezés, problémák, triggerek, előzmények, nyugtázás) |
| `Models.kt` | Adatmodellek, titkosított szerver-tároló, beállítások |
| `Monitor.kt` | Háttérszolgáltatás, értesítések, nyugtázó és boot receiver |

Technológia: Kotlin, Jetpack Compose (Material 3), OkHttp, AndroidX Security Crypto, Kotlin Coroutines.

## Közreműködés

Hibabejelentést és javaslatot az Issues alatt várok. Pull requestnél kérlek, tartsd meg a meglévő kódstílust, és írd le, milyen Zabbix-verzión próbáltad ki.

## Licenc

Ez a projekt a **GNU General Public License v3.0** feltételei szerint szabadon használható, módosítható és terjeszthető. A teljes szöveg a [LICENSE](LICENSE) fájlban található.
