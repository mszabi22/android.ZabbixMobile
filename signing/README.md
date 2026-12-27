# Aláíró kulcs

A `zabbix.jks` egy **nem titkos projekt-kulcs** (jelszó: `zabbix`, alias: `zabbix`). Azért van a tárolóban, hogy a GitHub Actions
minden buildje ugyanazzal a kulccsal íródjon alá. Így az új verzió az **alkalmazás saját frissítésével is a régi fölé települ**
(ha a kulcs minden futásnál más lenne, az Android elutasítaná a frissítést).

* Személyes használatra ez elég. Aki hozzáfér a kulcshoz, az hozzá tud írni „frissítést" az apphoz, ezért a közzé tett
  kulccsal csak olyan APK-t szabad telepíteni, ami tőled származik (a Release `SHA256SUMS.txt` fájlával ellenőrizhető).
  Mivel az app Zabbix hitelesítő adatokat tárol, ezt érdemes komolyan venni: ne telepíts ismeretlen forrásból származó APK-t.
* Ha ennél erősebb védelmet szeretnél, a release buildet saját titkos kulccsal is aláírhatod: add meg a `ZBX_KEYSTORE`
  (a kulcstár elérési útja), `ZBX_KEYSTORE_PASSWORD`, `ZBX_KEY_ALIAS`, `ZBX_KEY_PASSWORD` környezeti változókat, és építs
  `gradle assembleRelease` paranccsal. Egy másik kulcsra váltáskor az Android egyszer nem engedi a felülre telepítést.
* Kulcs cseréjekor (vagy ha korábban más kulccsal, pl. saját gépen fordított debug APK-val telepítettél) az Android nem engedi
  a felülre telepítést: ilyenkor az app saját frissítése tiszta telepítésre (eltávolítás + telepítés) vezet végig. Előtte
  exportáld a beállításokat (Beállítások, Exportálás).
* A kulcs létrehozása: `keytool -genkeypair -keystore zabbix.jks -storetype PKCS12 -alias zabbix -keyalg RSA -keysize 2048 -validity 36500 -storepass zabbix -keypass zabbix -dname "CN=Zabbix Mobile"`
