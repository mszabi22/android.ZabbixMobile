# Zabbix Mobile

Android alkalmazás, amely a Zabbix webes felület **egyszerűsített, mobilra szabott változata**: több Zabbix szerver problémáit mutatja egy helyen, értesít az új eseményekről, és a leggyakoribb műveleteket (nyugtázás, grafikon megtekintése, kolléga értesítése e-mailben) pár mozdulattal elérhetővé teszi.

Kotlin + Jetpack Compose (Material 3), `minSdk 26` (Android 8.0), `targetSdk 35`.

## Tartalom

- [Funkciók](#funkciók)
- [Képernyők és kezelés](#képernyők-és-kezelés)
- [Követelmények](#követelmények)
- [Fordítás és telepítés](#fordítás-és-telepítés)
- [Kiadás készítése (GitHub Actions)](#kiadás-készítése-github-actions)
- [Első használat](#első-használat)
- [E-mail értesítés küldése](#e-mail-értesítés-küldése)
- [Mely problémák látszanak?](#mely-problémák-látszanak)
- [Biztonság](#biztonság)
- [Hogyan működik?](#hogyan-működik)
- [Projektfelépítés](#projektfelépítés)
- [Ismert korlátok](#ismert-korlátok)
- [Hibaelhárítás](#hibaelhárítás)
- [Változásnapló](#változásnapló)
- [Licenc](#licenc)

## Funkciók

- **Több szerver** egyszerre. A szervert kézzel kell felvenni (hostnév vagy URL, felhasználónév, jelszó); az app felvétel előtt bejelentkezési tesztet futtat, és csak sikeres teszt után menti el.
- **Titkosított hitelesítő adatok.** A jelszavak AES-256-tal, Android Keystore-ban tárolt kulccsal titkosítva kerülnek az eszközre, így csak a szerver hozzáadásakor kell megadni őket.
- **Értesítések** új problémákról, háttérben futó szolgáltatással. Beállítható a minimum súlyosság, a lekérdezési időköz (15–600 mp), és hogy az értesítés **0–24** vagy **csak munkaidőben** (kezdő és záró időpont percre pontosan, pl. 7:30–16:00, opcionálisan csak hétköznap) érkezzen.
- **Nyugtázás** az appból és közvetlenül az értesítésből is, megjegyzéssel vagy anélkül.
- **Szerverek ki/be kapcsolása**: a Szerverek fülön minden szerver mellett csúszka van. Az inaktív szervert az app nem kérdezi le, nem értesít róla, és nem zavarja a listákat, a beállításai viszont megmaradnak.
- **HTTP VPN-en belül**: ha a szerver címe `http://`-vel kezdődik, az app csak akkor csatlakozik, ha a telefonon aktív a VPN, és a szerver címe a VPN útvonalai között szerepel. Ezt a Beállítások → *HTTP engedélyezése VPN-en belül* kapcsolóval lehet tiltani.
- **Beállítások exportja és importja** fájlba (JSON): a beállítások és a szerverlista (név, cím, felhasználónév, szín, aktív állapot) kerül bele, **jelszó nem**. Importáláskor az app minden új szerver jelszavát újra bekéri, és mentés előtt ki is próbálja a kapcsolatot (ellenőrzés nélkül is menthető, pl. ha éppen nincs VPN). A fájlban szereplő, már felvett szerverek kimaradnak.
- **Témaválasztás**: Rendszer, Világos vagy Sötét. A sötét téma alapszíne a `#2c3d57`.
- **Alkalmazás frissítése** a Beállításokban: a GitHub legfrissebb kiadását keresi, letölti és ellenőrzi az APK-t (`SHA256SUMS.txt`), majd az Android telepítője a telepített verziót cseréli le. Az app csak akkor csatlakozik a GitHubhoz, ha te indítod.
- **Névjegy** a Beállítások alján: verzió, licenc, link a GitHub-oldalra és a hibabejelentéshez.
- **Probléma lezárása** (kézi megoldottnak jelölés, megjegyzéssel vagy anélkül) azoknál a problémáknál, ahol a trigger ezt engedélyezi.
- **Elnémítás** 1, 4, 24 órára vagy 14 napra: a probléma a Zabbix saját elnyomását használja, ezért a szerveren is elnyomottá válik, majd a határidő után magától visszatér (és újra értesít).
- **„Szerver nem elérhető" értesítés**: ha egy szerver lekérdezése 3 egymást követő alkalommal sikertelen (időtúllépés, hibás jelszó, TLS-hiba stb.), az app értesít az okkal, majd az értesítés eltűnik, amint a szerver újra válaszol. Ha magának a telefonnak nincs hálózata, nem jelez.
- A problémák **korát** is mutatja a kártya („2 órája", „3 napja"), a pontos időpont mellett.
- **Problémák lista** az összes szerverről, súlyosság szerint színezve; a kártyák bal szélén **szerverenként eltérő színű csík** jelzi a forrást.
- **Grafikonok**: egy problémára vagy triggerre koppintva vonaldiagramok jelennek meg a trigger adatelemeiről (1 óra, 6 óra, 24 óra, 7 nap, 30 nap), a probléma kezdetének jelölésével.
- **Triggerek fül**: az összes engedélyezett trigger a hoszt színével jelölve, utolsó értékekkel; szűrhető (keresés, állapot, súlyosság, szerver) és csoportosítható (szerver, hoszt, súlyosság, állapot).
- **E-mail értesítés küldése** egy Zabbix felhasználónak a problémáról (jobbra húzással). Alapból a Zabbix szerver küldi a levelet egy globális szkripttel (pl. a helyi postfixszel), így a telefonnak nem kell elérnie a levelezőszervert.
- Adaptív alkalmazásikon (Android 13-tól egyszínű, témázott változattal).

## Képernyők és kezelés

| Fül | Mit tud |
|---|---|
| **Problémák** | Aktív, nyugtázatlan problémák. Koppintás: grafikon. Balra húzás: nyugtázás megjegyzés nélkül. Jobbra húzás: e-mail küldése. A kártyán külön gomb a megjegyzéses nyugtázáshoz, és ha a trigger engedi, a **Lezárás** gomb. |
| **Triggerek** | Az összes engedélyezett trigger, keresés, szűrők és csoportosítás. Koppintás: grafikon. |
| **Szerverek** | Szerverek hozzáadása és törlése. A színes körre koppintva a szerver színe váltható. |
| **Beállítások** | Értesítések be/ki, 0–24 vagy munkaidő (óra:perc pontossággal), minimum súlyosság, lekérdezési időköz, az e-mail küldés módja (alapból a Zabbix szerveren át). Megjelenés (téma), HTTP engedélyezése VPN-en belül, Névjegy. Beállítások exportja/importja. Alkalmazás frissítése. |

## Követelmények

**Az alkalmazáshoz**

- Android 8.0 (API 26) vagy újabb eszköz.
- A Zabbix szerver webes felülete (`api_jsonrpc.php`) HTTPS-en elérhető legyen a telefonról. Sima HTTP-t az app csak akkor használ, ha a telefonon aktív VPN van, és a szerver címe a VPN-en át érhető el (lásd *HTTP VPN-en belül*).
- A Zabbix felhasználónak joga legyen a megfigyelt hosztokat olvasni, a nyugtázáshoz pedig a problémát frissíteni. A lezáráshoz a szerepkörben engedélyezni kell a **Close problems**, az elnémításhoz a **Suppress problems** műveletet (az **Acknowledge problems** a nyugtázáshoz kell).

**Zabbix verziók**

| Funkció | Szükséges verzió |
|---|---|
| Bejelentkezés, problémák, triggerek, grafikon, nyugtázás | 5.0+ (az app a verzióhoz igazodik: 5.4-től `username`, 6.4-től Bearer token) |
| E-mail küldés a Zabbix szerveren át (alapértelmezett) | 7.0+ (`{MANUALINPUT}`), a szerveren működő `sendmail` (pl. postfix) |
| E-mail küldés az appból (SMTP, tartalék) | olyan szerver, amelyen van E-mail típusú médiatípus, és a felhasználó olvashatja (`mediatype.get`, `user.get`) |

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

## Kiadás készítése (GitHub Actions)

A `.github/workflows/build.yml` minden push és pull request után megépíti az APK-t (ellenőrzésképp), új GitHub-kiadás (Release) közzétételekor pedig csatolja is a kiadáshoz. A fájlnevek követik a `VERSION` fájlban lévő verziót:

- `ZabbixMobile-1.11.apk`
- `SHA256SUMS.txt` (ellenőrző összeg: `sha256sum -c SHA256SUMS.txt`)

**Menete**

1. Emeld a repó gyökerében lévő `VERSION` fájlt (pl. `1.11`), és a `CHANGELOG.md`-ben vezess új `## [1.11] - dátum` bejegyzést. Commitold és told fel.
2. GitHub → **Releases** → **Draft a new release**: új címke (tag) `v1.11` alakban, vagyis `v` + a `VERSION` tartalma, címmel és leírással (ez a leírás jelenik meg az app frissítés-ablakában is), majd **Publish release**.
3. Az **Actions** fülön lefut a *Build* munkafolyamat, és pár perc múlva az APK és a `SHA256SUMS.txt` ott van a kiadásnál. A munkafolyamat figyelmeztet, ha a címke nem egyezik a `VERSION` fájllal, vagy a `CHANGELOG.md`-ben nincs bejegyzés a verzióhoz; a fájlnevek mindig a `VERSION` szerint készülnek.

A verzió egyetlen forrása a `VERSION` fájl: ebből lesz a `versionName`, a fájlnevek és a Névjegy ablakban látható verzió. A `versionCode` a verzióból számolódik (1.11 → 11100, 1.11.2 → 11102), így az újabb verzió mindig újabbnak számít az Androidnak.

Az alkalmazás csak Androidra készül, ezért kiadásonként egyetlen APK keletkezik.

### Aláírás és önfrissítés

Az APK a tárolóban lévő, **nem titkos projekt-kulccsal** (`signing/zabbix.jks`, lásd `signing/README.md`) íródik alá. Emiatt minden build ugyanazzal a kulccsal készül, és az új verzió az alkalmazás **Beállítások → Alkalmazás frissítése** funkciójával a telepített verzió fölé települ, a szerverek és a beállítások megmaradnak.

Ha korábban más kulccsal (például saját gépen fordított APK-val) telepítettél, az Android egyszer nem engedi a felülre telepítést: ilyenkor az app tiszta telepítésre vezet végig, előtte érdemes exportálni a beállításokat.

## Első használat

1. Indítsd el az appot, és engedélyezd az értesítéseket.
2. **Szerverek** fül → `+` → add meg a nevet, a hostnevet vagy URL-t (pl. `zabbix.pelda.hu`), a felhasználónevet és a jelszót. Az app `https://`-t tesz elé, ha nem adtad meg. Sima HTTP-hez írd ki az URL elejét (`http://...`).
3. A **Problémák** fülön megjelennek az aktív problémák. Az értesítések a **Beállítások** fülön szabályozhatók.

Az első lekérdezéskor már meglévő problémák nem küldenek értesítést, csak az utána keletkezők. A munkaidőn kívül keletkezett, még nyugtázatlan problémákról a munkaidő kezdetén kapsz értesítést.

> **Android energiatakarékosság:** a gyártók gyakran leállítják a háttérszolgáltatásokat. Az értesítések megbízható működéséhez kapcsold ki az akkumulátor-optimalizálást az alkalmazásnál.

## E-mail értesítés küldése

Egy problémakártyát jobbra húzva megnyílik a Zabbix felhasználók listája az e-mail címeikkel (a felhasználók aktív médiáiból). Kiválasztod a címzettet, a **Küldés** gombra koppintasz, és a címzett levelet kap a problémáról (neve, hoszt, súlyosság, kezdési idő). Az app ezután megjegyzést fűz az eseményhez, de nem nyugtázza azt.

A Zabbix API-nak nincs olyan metódusa, amely egy tetszőleges címzettnek közvetlenül a médiatípusán keresztül küldene levelet, ezért két mód közül lehet választani (**Beállítások → E-mail küldés módja**).

### 1. mód: a Zabbix szerveren át (alapértelmezett, ajánlott, Zabbix 7.0+)

A levelet a Zabbix szerver küldi egy globális szkripttel, amelyet az app a `script.execute` hívással indít el, a címzett e-mail címét pedig a `{MANUALINPUT}` makróban adja át. Előnye, hogy a telefonnak nem kell elérnie a levelezőszervert, és a relay-jelszó sem kerül a telefonra. Ha a relay csak a Zabbix szerver IP-jéről fogad levelet, ez az egyetlen járható mód.

**1. A levelezés a Zabbix szerveren (postfix, továbbítás a relay felé)**

```bash
# Debian / Ubuntu
sudo apt install postfix        # a kérdésnél válaszd: "Satellite system" vagy "Internet with smarthost"
# Rocky / RHEL
sudo dnf install postfix

sudo postconf -e 'relayhost = [smtp.pelda.hu]:25'
sudo postconf -e 'inet_interfaces = loopback-only'   # csak helyi küldés, ne legyen nyitott relay
sudo systemctl enable --now postfix
```

A relayhez tartozó TLS és SASL beállítások a Postfix dokumentációjában vannak. Próbáld ki a szerveren, ugyanazzal a felhasználóval, amellyel a Zabbix a szkriptet futtatja:

```bash
printf 'To: te@pelda.hu\nFrom: zabbix@pelda.hu\nSubject: teszt\n\nteszt\n' | sudo -u zabbix /usr/sbin/sendmail -t -i -f zabbix@pelda.hu
```

Ha a levél nem érkezik meg, nézd meg: `mailq` és `journalctl -u postfix`. A postfix akkor is nullával tér vissza, ha a levél csak a sorba került, ezért egy későbbi kézbesítési hiba az appban nem látszik, a naplóban viszont igen.

**2. A Zabbix szerver beállítása**

A `zabbix_server.conf`-ban legyen `EnableGlobalScripts=1`, majd indítsd újra a `zabbix-server` szolgáltatást (új telepítésnél előfordulhat, hogy alapból `0`). Ha az eseményt proxy figyeli, a proxyn az `EnableRemoteCommands=1` beállítás kell.

**3. A globális szkript** (webes felület: **Alerts → Scripts → Create script**)

- Name: `ZbxMobile e-mail` (a Beállításokban átírható)
- Scope: **Manual event action**
- Type: **Script**, Execute on: **Zabbix server**
- **Enable user input** bekapcsolva; Input prompt: `Címzett e-mail`; Input type: String; Input validation rule (reguláris kifejezés): `^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$`
- Required host permissions: Read
- Commands:

```bash
cat <<'ZBXMAIL_EOF' | /usr/sbin/sendmail -t -i -f zabbix@pelda.hu
To: {MANUALINPUT}
From: zabbix@pelda.hu
Subject: [Zabbix] {EVENT.NAME}
MIME-Version: 1.0
Content-Type: text/plain; charset=UTF-8
Content-Transfer-Encoding: 8bit

Kérlek nézd meg ezt a problémát a Zabbixban.

Probléma: {EVENT.NAME}
Hoszt: {HOST.NAME}
Súlyosság: {EVENT.SEVERITY}
Kezdete: {EVENT.DATE} {EVENT.TIME}
ZBXMAIL_EOF
```

A `zabbix@pelda.hu` címet cseréld a saját feladó címedre. A szkript törzse idézőjeles heredoc (`'ZBXMAIL_EOF'`), így a makrók értéke nem kerül a shell értelmezőjébe.

**4. A Zabbix felhasználó jogosultsága**

Az appban használt Zabbix felhasználó szerepkörében (**Users → User roles**) engedélyezd az **Execute scripts** műveletet, és olvasási joga legyen az érintett hosztokra.

Ha a szkript más néven szerepel, a nevét a **Beállítások** fülön írd át.

### 2. mód: SMTP az appból (tartalék)

- Az app kiolvassa a szerver E-mail típusú médiatípusának beállításait (`mediatype.get`): SMTP szerver, port, titkosítás (nincs, STARTTLS, SSL/TLS), feladó cím, felhasználónév.
- A médiatípus jelszava az API-ból nem olvasható, ezért az első küldéskor egyszer meg kell adni. Az app szerverenként titkosítva tárolja.
- **Korlát:** a telefonnak el kell érnie az SMTP szervert. Ha a relay csak a Zabbix szerver IP-címéről fogad levelet, ez a mód nem működik. Az OAuth-os médiatípusokat sem támogatja.

## Mely problémák látszanak?

A lista és az értesítések ugyanazt a szűrést használják, szerverenként azonos módon:

- csak az **aktív** (meg nem oldott) problémák;
- a **nyugtázott** problémák nem jelennek meg (ha valaki a Zabbixban visszavonja a nyugtázást, az újra megjelenik);
- az **elnyomott** (suppressed, pl. karbantartás alatti) problémák rejtve vannak;
- a **letiltott** triggerhez vagy letiltott hoszthoz tartozó problémák rejtve vannak (a szűrés a `trigger.get` hívás `monitored` paraméterével történik).

## Biztonság

- A szerver adatai és jelszavai az `EncryptedSharedPreferences`-ben vannak (AES-256-GCM / AES-256-SIV, Android Keystore). A biztonsági mentés ki van kapcsolva (`allowBackup=false`).
- Az app alapból HTTPS-t használ. Sima HTTP csak aktív VPN-en belül működik: az app ellenőrzi, hogy van-e VPN, és hogy a szerver címe a VPN útvonalai közé esik-e (a bejelentkezési adatok így is az alagútban titkosítva utaznak). A HTTP és HTTPS közötti átirányítást az app nem követi. A funkció a Beállításokban kikapcsolható.
- A Zabbix szkriptmódban a címzett címét az app és a Zabbix reguláris kifejezése is ellenőrzi, hogy parancs ne kerülhessen a szerveren futó szkriptbe.
- Az *Alkalmazás frissítése* csak kézi indításra csatlakozik a github.com-hoz (HTTPS). A letöltött APK-t a kiadás `SHA256SUMS.txt` fájlával ellenőrzi, a telepítést az Android végzi, ami csak azonos kulccsal aláírt csomagot enged felülre. A projekt aláíró kulcsa nyilvános (`signing/README.md`), ezért csak olyan APK-t telepíts, ami a saját tárolódból, a Release oldalról származik, és az összeg stimmel.
- Ne commitolj a tárolóba hitelesítő adatot, `local.properties` fájlt vagy saját kulcstárat (a `.gitignore` ezeket kizárja; az egyetlen kivétel a nem titkos `signing/zabbix.jks` projekt-kulcs).
- Az app saját (self-signed) tanúsítványt nem fogad el, érvényes tanúsítvány kell.

## Hogyan működik?

- **API:** JSON-RPC a `/api_jsonrpc.php` végponton (OkHttp). Bejelentkezéskor az `apiinfo.version` alapján választ hitelesítési módot. Lejárt munkamenetnél automatikusan újra bejelentkezik.
- **Problémák:** `problem.get` + `trigger.get` + `event.get`, szűrés a fent leírt szabályokkal.
- **Triggerek:** `trigger.get` (`monitored`, `selectHosts`, `selectItems`).
- **Grafikon:** `history.get` (24 óránál rövidebb időtávra) vagy `trend.get` (hosszabbra); az app a vonaldiagramot saját maga rajzolja ki (Compose Canvas), legfeljebb kb. 300 pontra átlagolva.
- **Értesítések:** előtér-szolgáltatás (`specialUse` típus) kérdezi le a szervereket; bootkor magától elindul.
- **Nyugtázás:** `event.acknowledge` (nyugtázás: 2, nyugtázás megjegyzéssel: 6, csak megjegyzés: 4).
- **Lezárás:** `event.acknowledge` (lezárás: 1, lezárás megjegyzéssel: 5). Csak olyan triggernél működik, amelynél az **Allow manual close** be van kapcsolva; az app a `trigger.get` `manual_close` mezőjéből tudja, hogy melyik problémánál jelenjen meg a gomb.
- **E-mail:** lásd fent; az SMTP módban JavaMail (`android-mail`).

## Projektfelépítés

```
.
├── .github/workflows/
│   └── build.yml             # build push/PR után; Release-nél APK + SHA256SUMS.txt csatolása
├── app/
│   ├── build.gradle.kts      # verzió a VERSION fájlból, aláírás
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/hu/sleepy/zbxmobile/
│       │   ├── MainActivity.kt   # UI (Problémák, Szerverek, Beállítások), ViewModel
│       │   ├── Triggers.kt       # Triggerek fül: szűrés, csoportosítás
│       │   ├── Graph.kt          # vonaldiagram és grafikon ablak
│       │   ├── Mail.kt           # e-mail ablak, SMTP küldés
│       │   ├── ZabbixApi.kt      # Zabbix JSON-RPC kliens
│       │   ├── Models.kt         # adatosztályok, titkosított tárolók, beállítások
│       │   ├── Monitor.kt        # háttérszolgáltatás, értesítések, boot receiver
│       │   ├── Transfer.kt       # beállítások export/import (jelszó nélkül)
│       │   ├── Updater.kt        # önfrissítés a GitHub kiadásaiból
│       │   ├── UpdateUi.kt       # a frissítés párbeszédablakai
│       │   ├── Net.kt            # VPN-érzékelés a sima HTTP engedélyezéséhez
│       │   ├── Theme.kt          # világos/sötét téma (#2c3d57)
│       │   └── ZbxApp.kt         # Application osztály
│       └── res/                  # téma, adaptív ikon, FileProvider útvonal
├── CHANGELOG.md
├── signing/                  # nem titkos projekt-kulcs az egységes aláíráshoz
├── VERSION                   # az aktuális verzió egyetlen forrása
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
| `A Zabbix szerveren le van tiltva a globális szkriptek futtatása` | A szerveren az `EnableGlobalScripts=0`. Állítsd `1`-re a `zabbix_server.conf`-ban, majd indítsd újra a `zabbix-server`-t. |
| `sendmail: nincs ilyen fájl vagy könyvtár` / `not found` | Nincs `sendmail` a szerveren vagy más útvonalon van. Telepítsd a postfixet, vagy RHEL/Rocky alatt: `sudo alternatives --set mta /usr/sbin/sendmail.postfix`, esetleg írd át az útvonalat a szkriptben. Konténerben futó Zabbix szervernél a postfixet a konténerben kell telepíteni. |
| A szkript sikeres, de nem érkezik meg a levél | Nézd meg a `mailq`-t és a `journalctl -u postfix` kimenetét a Zabbix szerveren: a relay elutasíthatta a címzettet vagy a feladót. |
| Nincs **Lezárás** gomb egy problémánál | A trigger beállításainál (**Data collection → Hosts → Triggers**) kapcsold be az **Allow manual close** jelölőnégyzetet. Az app csak a frissítés után látja a változást. |
| `...engedélyezni kell a problémák lezárását` | A Zabbix felhasználó szerepkörében kapcsold be a **Close problems** műveletet. |
| `...engedélyezni kell a problémák elnyomását` | A Zabbix felhasználó szerepkörében kapcsold be a **Suppress problems** műveletet. |
| `Sima HTTP csak aktív VPN-kapcsolaton belül engedélyezett...` | `http://` címet adtál meg, de nincs aktív VPN, vagy a szerver címe nem a VPN-en át érhető el (pl. a WireGuard `AllowedIPs` nem tartalmazza). Csatlakozz a VPN-hez, vagy használj HTTPS-t. |
| `HTTP 301/302/308: átirányítás` | A szerver átirányít egy másik címre (gyakran HTTP-ről HTTPS-re). Add meg az app szerverbeállításában a végleges címet. |
| `A ... szkript hatóköre nem "Manual event action"` | A globális szkript Scope mezőjét állítsd **Manual event action**-re. |
| `...engedélyezni kell a szkriptek futtatását` | A Zabbix felhasználó szerepkörében kapcsold be az **Execute scripts** műveletet. |
| Nem található a `ZbxMobile e-mail` szkript | Hozd létre a szkriptet (lásd fent), vagy írd át a nevét a Beállításokban. |
| SMTP hitelesítés sikertelen | Add meg újra a jelszót az e-mail ablakban. |
| A lista üres, a hiba egy szerver neve után jelenik meg | Ellenőrizd a szerver elérhetőségét, a tanúsítványt és a felhasználó jogosultságait. |
| Nem érkeznek értesítések | Engedélyezd az értesítéseket, és kapcsold ki az akkumulátor-optimalizálást az appnál. |

## Változásnapló

A változások a [CHANGELOG.md](CHANGELOG.md) fájlban követhetők.

## Licenc

MIT, lásd a [LICENSE](LICENSE) fájlt. Publikálás előtt írd be a saját neved a licencfájlba.
