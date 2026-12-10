# Zabbix Mobile

Android alkalmazás, amely a Zabbix webes felület **egyszerűsített, mobilra szabott változata**: több Zabbix szerver problémáit mutatja egy helyen, értesít az új eseményekről, és a leggyakoribb műveleteket (nyugtázás, grafikon megtekintése, kolléga értesítése e-mailben) pár mozdulattal elérhetővé teszi.

Kotlin + Jetpack Compose (Material 3), `minSdk 26` (Android 8.0), `targetSdk 35`.

## Tartalom

- [Funkciók](#funkciók)
- [Képernyők és kezelés](#képernyők-és-kezelés)
- [Követelmények](#követelmények)
- [Fordítás és telepítés](#fordítás-és-telepítés)
- [Első használat](#első-használat)
- [E-mail értesítés küldése](#e-mail-értesítés-küldése)
- [Mely problémák látszanak?](#mely-problémák-látszanak)
- [Biztonság](#biztonság)
- [Hogyan működik?](#hogyan-működik)
- [Projektfelépítés](#projektfelépítés)
- [Ismert korlátok](#ismert-korlátok)
- [Hibaelhárítás](#hibaelhárítás)
- [Licenc](#licenc)

## Funkciók

- **Több szerver** egyszerre. A szervert kézzel kell felvenni (hostnév vagy URL, felhasználónév, jelszó); az app felvétel előtt bejelentkezési tesztet futtat, és csak sikeres teszt után menti el.
- **Titkosított hitelesítő adatok.** A jelszavak AES-256-tal, Android Keystore-ban tárolt kulccsal titkosítva kerülnek az eszközre, így csak a szerver hozzáadásakor kell megadni őket.
- **Értesítések** új problémákról, háttérben futó szolgáltatással. Beállítható a minimum súlyosság, a lekérdezési időköz (15–600 mp), és hogy az értesítés **0–24** vagy **csak munkaidőben** (kezdő/záró óra, opcionálisan csak hétköznap) érkezzen.
- **Nyugtázás** az appból és közvetlenül az értesítésből is, megjegyzéssel vagy anélkül.
- **Problémák lista** az összes szerverről, súlyosság szerint színezve; a kártyák bal szélén **szerverenként eltérő színű csík** jelzi a forrást.
- **Grafikonok**: egy problémára vagy triggerre koppintva vonaldiagramok jelennek meg a trigger adatelemeiről (1 óra, 6 óra, 24 óra, 7 nap, 30 nap), a probléma kezdetének jelölésével.
- **Triggerek fül**: az összes engedélyezett trigger a hoszt színével jelölve, utolsó értékekkel; szűrhető (keresés, állapot, súlyosság, szerver) és csoportosítható (szerver, hoszt, súlyosság, állapot).
- **E-mail értesítés küldése** egy Zabbix felhasználónak a problémáról (jobbra húzással).
- Adaptív alkalmazásikon (Android 13-tól egyszínű, témázott változattal).

## Képernyők és kezelés

| Fül | Mit tud |
|---|---|
| **Problémák** | Aktív, nyugtázatlan problémák. Koppintás: grafikon. Balra húzás: nyugtázás megjegyzés nélkül. Jobbra húzás: e-mail küldése. A kártyán külön gomb a megjegyzéses nyugtázáshoz. |
| **Triggerek** | Az összes engedélyezett trigger, keresés, szűrők és csoportosítás. Koppintás: grafikon. |
| **Szerverek** | Szerverek hozzáadása és törlése. A színes körre koppintva a szerver színe váltható. |
| **Beállítások** | Értesítések be/ki, 0–24 vagy munkaidő, minimum súlyosság, lekérdezési időköz, az e-mail küldés módja. |

## Követelmények

**Az alkalmazáshoz**

- Android 8.0 (API 26) vagy újabb eszköz.
- A Zabbix szerver webes felülete (`api_jsonrpc.php`) HTTPS-en elérhető legyen a telefonról. Sima HTTP-t az app nem enged (`usesCleartextTraffic=false`).
- A Zabbix felhasználónak joga legyen a megfigyelt hosztokat olvasni, a nyugtázáshoz pedig a problémát frissíteni.

**Zabbix verziók**

| Funkció | Szükséges verzió |
|---|---|
| Bejelentkezés, problémák, triggerek, grafikon, nyugtázás | 5.0+ (az app a verzióhoz igazodik: 5.4-től `username`, 6.4-től Bearer token) |
| E-mail küldés az appból (SMTP mód) | olyan szerver, amelyen van E-mail típusú médiatípus, és a felhasználó olvashatja (`mediatype.get`, `user.get`) |
| E-mail küldés Zabbix globális szkripttel | 7.0+ (`{MANUALINPUT}`) |

**Fordításhoz**

- JDK 17
- Android Studio (Ladybug vagy újabb), vagy parancssorból Android SDK 35 + Gradle 8.9

## Fordítás és telepítés

### Android Studióval

1. `File → Open`, és válaszd ki a projekt mappáját.
2. Várd meg a Gradle szinkront (az Android Studio letölti a szükséges Gradle verziót és függőségeket).
3. Csatlakoztass egy eszközt (vagy indíts emulátort), majd `Run ▶`.

### Parancssorból (Debian)

```bash
sudo apt install openjdk-17-jdk
# Android SDK: parancssori eszközök telepítése után
export ANDROID_HOME="$HOME/Android/Sdk"
echo "sdk.dir=$ANDROID_HOME" > local.properties

# A Gradle wrapper nincs a tárolóban, egyszer létre kell hozni
# (a Debian csomagjában lévő Gradle régi lehet, használj 8.9-et, pl. SDKMAN-nal):
gradle wrapper --gradle-version 8.9

./gradlew assembleDebug
# a kész APK: app/build/outputs/apk/debug/app-debug.apk
```

Telepítés eszközre: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Ha a `gradle wrapper` parancsot lefuttattad, érdemes a keletkezett `gradlew`, `gradlew.bat` és `gradle/wrapper/gradle-wrapper.jar` fájlokat is commitolni.

## Első használat

1. Indítsd el az appot, és engedélyezd az értesítéseket.
2. **Szerverek** fül → `+` → add meg a nevet, a hostnevet vagy URL-t (pl. `zabbix.pelda.hu`), a felhasználónevet és a jelszót. Az app `https://`-t tesz elé, ha nem adtad meg.
3. A **Problémák** fülön megjelennek az aktív problémák. Az értesítések a **Beállítások** fülön szabályozhatók.

Az első lekérdezéskor már meglévő problémák nem küldenek értesítést, csak az utána keletkezők. A munkaidőn kívül keletkezett, még nyugtázatlan problémákról a munkaidő kezdetén kapsz értesítést.

> **Android energiatakarékosság:** a gyártók gyakran leállítják a háttérszolgáltatásokat. Az értesítések megbízható működéséhez kapcsold ki az akkumulátor-optimalizálást az alkalmazásnál.

## E-mail értesítés küldése

Egy problémakártyát jobbra húzva megnyílik a Zabbix felhasználók listája az e-mail címeikkel (a felhasználók aktív médiáiból). Kiválasztod a címzettet, a **Küldés** gombra koppintasz, és a címzett levelet kap a problémáról (neve, hoszt, súlyosság, kezdési idő, link az esemény oldalára). Az app ezután megjegyzést fűz az eseményhez, de nem nyugtázza azt.

A Zabbix API-nak nincs olyan metódusa, amely közvetlenül a médiatípusán keresztül küldene levelet, ezért két mód közül lehet választani (**Beállítások → E-mail küldés módja**).

### 1. mód: SMTP az appból (alapértelmezett)

- Az app kiolvassa a szerver E-mail típusú médiatípusának beállításait (`mediatype.get`): SMTP szerver, port, titkosítás (nincs, STARTTLS, SSL/TLS), feladó cím, felhasználónév.
- A médiatípus jelszava az API-ból nem olvasható, ezért az első küldéskor egyszer meg kell adni. Az app szerverenként titkosítva tárolja.
- **Korlát:** a telefonnak el kell érnie az SMTP szervert. Ha a relay csak a Zabbix szerver IP-címéről fogad levelet, ez a mód nem működik.

### 2. mód: Zabbix globális szkript (Zabbix 7.0+)

A levelet a Zabbix szerver küldi egy globális szkripttel, amelyet az app a `script.execute` hívással indít el, a címzett e-mail címét pedig a `{MANUALINPUT}` makróban adja át. A megoldás a következőket igényli.

1. A `zabbix_server.conf`-ban legyen `EnableGlobalScripts=1`, majd indítsd újra a `zabbix-server` szolgáltatást (új telepítésnél előfordulhat, hogy alapból `0`). Ha az eseményt proxy figyeli, a proxyn az `EnableRemoteCommands=1` beállítás kell.
2. Hozz létre egy globális szkriptet a webes felületen (**Alerts → Scripts → Create script**):
   - Name: `ZbxMobile e-mail` (a Beállításokban átírható)
   - Scope: **Manual event action**
   - Type: **Script**, Execute on: **Zabbix server**
   - **Enable user input** bekapcsolva; prompt: `Címzett e-mail`; validáció (reguláris kifejezés): `^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$`
   - Jogosultság: azok a felhasználócsoportok, akik használják (az API-felhasználónak futtatnia kell tudnia).
3. Parancs (RHEL/Rocky + postfix; Debian alatt `/usr/sbin/sendmail -t`):

```bash
cat <<'ZBXMAIL_EOF' | /usr/sbin/sendmail.postfix -t
To: {MANUALINPUT}
From: zabbix@pelda.hu
Subject: [Zabbix] {EVENT.NAME}
Content-Type: text/plain; charset=UTF-8

Kérlek nézd meg ezt a problémát a Zabbixban.

Probléma: {EVENT.NAME}
Hoszt: {HOST.NAME}
Súlyosság: {EVENT.SEVERITY}
Kezdete: {EVENT.DATE} {EVENT.TIME}
ZBXMAIL_EOF
```

Ha nincs helyi MTA, a levelet `curl`-lel is elküldheted egy SMTP szervernek:

```bash
curl -sS --url 'smtp://smtp.pelda.hu:587' --ssl-reqd \
  --mail-from 'zabbix@pelda.hu' --mail-rcpt '{MANUALINPUT}' \
  --user 'smtpfelhasznalo:jelszo' -T - <<'ZBXMAIL_EOF'
From: zabbix@pelda.hu
To: {MANUALINPUT}
Subject: [Zabbix] {EVENT.NAME}
Content-Type: text/plain; charset=UTF-8

Kérlek nézd meg ezt a problémát a Zabbixban.
Probléma: {EVENT.NAME}
Hoszt: {HOST.NAME}
ZBXMAIL_EOF
```

SELinux (Rocky/RHEL) alatt a `curl` hálózati kapcsolatához kellhet: `sudo setsebool -P zabbix_can_network 1`.

## Mely problémák látszanak?

A lista és az értesítések ugyanazt a szűrést használják, szerverenként azonos módon:

- csak az **aktív** (meg nem oldott) problémák;
- a **nyugtázott** problémák nem jelennek meg (ha valaki a Zabbixban visszavonja a nyugtázást, az újra megjelenik);
- az **elnyomott** (suppressed, pl. karbantartás alatti) problémák rejtve vannak;
- a **letiltott** triggerhez vagy letiltott hoszthoz tartozó problémák rejtve vannak (a szűrés a `trigger.get` hívás `monitored` paraméterével történik).

## Biztonság

- A szerver adatai és jelszavai az `EncryptedSharedPreferences`-ben vannak (AES-256-GCM / AES-256-SIV, Android Keystore). A biztonsági mentés ki van kapcsolva (`allowBackup=false`).
- Az app csak HTTPS-t használ.
- A Zabbix szkriptmódban a címzett címét az app és a Zabbix reguláris kifejezése is ellenőrzi, hogy parancs ne kerülhessen a szerveren futó szkriptbe.
- Ne commitolj a tárolóba hitelesítő adatot, `local.properties` fájlt vagy kulcstárat (a `.gitignore` ezeket kizárja).
- Az app saját (self-signed) tanúsítványt nem fogad el, érvényes tanúsítvány kell.

## Hogyan működik?

- **API:** JSON-RPC a `/api_jsonrpc.php` végponton (OkHttp). Bejelentkezéskor az `apiinfo.version` alapján választ hitelesítési módot. Lejárt munkamenetnél automatikusan újra bejelentkezik.
- **Problémák:** `problem.get` + `trigger.get` + `event.get`, szűrés a fent leírt szabályokkal.
- **Triggerek:** `trigger.get` (`monitored`, `selectHosts`, `selectItems`).
- **Grafikon:** `history.get` (24 óránál rövidebb időtávra) vagy `trend.get` (hosszabbra); az app a vonaldiagramot saját maga rajzolja ki (Compose Canvas), legfeljebb kb. 300 pontra átlagolva.
- **Értesítések:** előtér-szolgáltatás (`specialUse` típus) kérdezi le a szervereket; bootkor magától elindul.
- **Nyugtázás:** `event.acknowledge` (nyugtázás: 2, nyugtázás megjegyzéssel: 6, csak megjegyzés: 4).
- **E-mail:** lásd fent; az SMTP módban JavaMail (`android-mail`).

## Projektfelépítés

```
.
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/hu/crnl/zbxmobile/
│       │   ├── MainActivity.kt   # UI (Problémák, Szerverek, Beállítások), ViewModel
│       │   ├── Triggers.kt       # Triggerek fül: szűrés, csoportosítás
│       │   ├── Graph.kt          # vonaldiagram és grafikon ablak
│       │   ├── Mail.kt           # e-mail ablak, SMTP küldés
│       │   ├── ZabbixApi.kt      # Zabbix JSON-RPC kliens
│       │   ├── Models.kt         # adatosztályok, titkosított tárolók, beállítások
│       │   └── Monitor.kt        # háttérszolgáltatás, értesítések, boot receiver
│       └── res/                  # téma, adaptív ikon
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── gradle/wrapper/gradle-wrapper.properties
```

## Ismert korlátok

- Az értesítés a lekérdezési időközzel késik, mert az app nem használ push szolgáltatást (FCM).
- A grafikon egyszerű vonaldiagram; a Zabbixban előre összeállított grafikonokat nem jeleníti meg, és csak számértékű (float, egész) adatelemekből készít diagramot.
- A Triggerek fül szerverenként legfeljebb 1000 triggert kér le.
- Hosztcsoport szerinti csoportosítás nincs.
- Az SMTP mód nem támogatja az OAuth-os (pl. Microsoft 365, Gmail OAuth) médiatípusokat.
- Az app felülete magyar nyelvű; többnyelvűsítés nincs.

## Hibaelhárítás

| Üzenet / jelenség | Ok és megoldás |
|---|---|
| `Global script execution on Zabbix server is disabled by server configuration.` | A szerveren az `EnableGlobalScripts=0`. Állítsd `1`-re a `zabbix_server.conf`-ban, majd indítsd újra a `zabbix-server`-t. |
| `sendmail: nincs ilyen fájl vagy könyvtár` | RHEL/Rocky alatt a postfix binárisa `/usr/sbin/sendmail.postfix`, vagy állítsd be: `sudo alternatives --set mta /usr/sbin/sendmail.postfix`. Konténerben vagy másik gépen futó Zabbix szervernél a `curl`-os SMTP változat használható. |
| Nem található a `ZbxMobile e-mail` szkript | Hozd létre a szkriptet (lásd fent), vagy írd át a nevét a Beállításokban. |
| SMTP hitelesítés sikertelen | Add meg újra a jelszót az e-mail ablakban. |
| A lista üres, a hiba egy szerver neve után jelenik meg | Ellenőrizd a szerver elérhetőségét, a tanúsítványt és a felhasználó jogosultságait. |
| Nem érkeznek értesítések | Engedélyezd az értesítéseket, és kapcsold ki az akkumulátor-optimalizálást az appnál. |

## Licenc

A projekt a **GNU General Public License v3.0 (GPL-3.0)** licenc feltételei szerint használható, módosítható és terjeszthető.

Részletek: [LICENSE](LICENSE).
