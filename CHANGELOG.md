# Változásnapló

A formátum a [Keep a Changelog](https://keepachangelog.com/hu/1.1.0/) ajánlást követi, a verziózás a [SemVer](https://semver.org/lang/hu/) szerint történik.
Minden kiadásnál a `VERSION` fájlt, ezt a naplót és a Release címkéjét (`v<VERSION>`) együtt kell frissíteni.

## [1.11] - 2026-12-27

### Hozzáadva
- **Alkalmazás frissítése** a Beállításokban: a GitHub legfrissebb Release-ét keresi, megmutatja a kiadás leírását, letölti az APK-t, ellenőrzi a `SHA256SUMS.txt` összeggel, majd az Android telepítőjének adja át, ami a telepített verziót cseréli le (a szerverek és a beállítások megmaradnak). Az app csak akkor csatlakozik a GitHubhoz, ha te indítod. Ha az új APK aláírása eltér a telepítettétől, az app tiszta telepítésre vezet végig (az APK-t a Letöltések mappába menti). A telepítés után a figyelés magától újraindul.
- **Automatikus kiadás GitHub Actions-szel** (`build.yml`, a Kolibri-Radio működő mintáját követve): minden push és pull request után ellenőrző build, Release közzétételekor pedig az APK `ZabbixMobile-<verzió>.apk` néven és a `SHA256SUMS.txt` felkerül a kiadásra. A verzió a `VERSION` fájlból jön; a munkafolyamat figyelmeztet, ha a címke vagy a `CHANGELOG.md` nincs összhangban vele.
- **Stabil projekt-kulcs** (`signing/zabbix.jks`, nem titkos, lásd `signing/README.md`): minden build ugyanazzal a kulccsal íródik alá, így az új verzió felülre telepíthető a régire.
- `.gitignore` (build kimenetek, kulcstárak, IDE fájlok).
- **Beállítások exportja és importja** fájlba (JSON). Az export jelszót nem tartalmaz, az import minden új szerver jelszavát újra bekéri (kapcsolatteszttel, ami kihagyható).
- **Szerverek ki/be kapcsolása** csúszkával a Szerverek fülön. Az inaktív szervert az app nem kérdezi le, és nem értesít róla, visszakapcsoláskor az első lekérdezés csendes.
- **Sima HTTP VPN-en belül**: `http://` című szerverhez az app csak akkor csatlakozik, ha van aktív VPN, és a szerver címe a VPN útvonalai közé esik. Ki lehet kapcsolni a Beállításokban. A HTTP és HTTPS közötti átirányítást az app nem követi.
- **Témaválasztás** (Rendszer / Világos / Sötét); a sötét téma alapszíne `#2c3d57`.
- **Névjegy** a Beállításokban (verzió, licenc, GitHub és hibabejelentés linkje).
- **Probléma lezárása**: a kártyán megjelenik a **Lezárás** gomb (megjegyzéssel vagy anélkül, megerősítéssel), ha a trigger engedélyezi a kézi lezárást (*Allow manual close*). A Zabbix felhasználó szerepkörében a **Close problems** művelet kell hozzá.
- **Elnémítás** 1, 4, 24 órára vagy 14 napra a Zabbix saját elnyomásával (`suppress_until`, Zabbix 6.4+). A probléma a szerveren is elnyomott lesz, majd a határidő után magától visszatér. Szerepkör: **Suppress problems**.
- **„Szerver nem elérhető" értesítés**: 3 egymást követő sikertelen lekérdezés után az app jelzi az okot (időtúllépés, hostnév, TLS, hitelesítés), és az értesítés eltűnik, amint a szerver újra válaszol. Ha a telefonnak nincs hálózata, nem jelez. Új jogosultság: `ACCESS_NETWORK_STATE`.
- A problémakártyán és a Triggerek fülön **megjelenik az eltelt idő** („2 órája", „3 napja") a pontos időpont mellett.
- Ez a változásnapló.

### Módosítva
- A Gradle aláírási beállítása a Kolibri-Radio mintáját követi (`ZBX_KEYSTORE*` környezeti változókkal saját release kulcs is megadható).
- A verzió egyetlen forrása a `VERSION` fájl: ebből veszi a `versionName`-et a build, a kiadási APK fájlneve és a Névjegy ablak. A `versionCode` a verzióból számolódik (1.10 → 11000, 1.11 → 11100), korábban kézzel vezetett szám volt.
- A manifestben a `usesCleartextTraffic` értéke `true` lett, a sima HTTP-t az alkalmazás kódja korlátozza (csak VPN-en belül).
- Új, egységes színséma a világos témához is, a `#2c3d57` alapszínből származtatva.
- Az **e-mail küldés alapértelmezett módja** mostantól a Zabbix szerveren át történő küldés (globális szkript, pl. a szerver postfixével). Az SMTP az appból tartalék mód maradt. Az érthetőbb hibaüzenetek mellett az app ellenőrzi a szkript hatókörét is, a README lépésről lépésre leírja a szerveroldali beállítást.
- Az **alkalmazásazonosító** `hu.sleepy.zbxmobile` lett. Az Android ezt új alkalmazásnak tekinti: a régi azonosítójú változat mellett külön települ, a mentett szerverek nem kerülnek át, a régit kézzel kell törölni.
- A szerver felvételénél a hostnév mező példája `zabbix.pelda.hu`.

### Javítva
- Sötét témában a problémák és triggerek kártyáinak háttere olvashatatlan volt (világos háttér világos betűkkel). A háttér most a téma felületszínéből árnyalódik a súlyosság színével, a gombok és a feliratok kontrasztja jó.
- A grafikon rácsvonalai sötét témában is látszanak.

## [1.10] – 2026-12-10

Kiinduló állapot a repóban: több szerver kezelése, problémák és triggerek listája, grafikonok, nyugtázás (az értesítésből is), háttérfigyelés értesítésekkel, munkaidő mód, e-mail küldés a problémáról (SMTP az appból vagy Zabbix globális szkripttel), titkosított hitelesítő adatok.
