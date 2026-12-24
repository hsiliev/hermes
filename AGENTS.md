# Project setup

The project uses Spring Boot 4 with:
* Spring Security
* Thymeleaf
* file-based H2 database
* Gradle

## Features

### User management
Users can use this application to:
* register (providing user name, Personal Identification Number (ЕГН), email, one or more car registration numbers)
* login (with user name or email), logout
* reset forgotten password

### Polling for car status
Based on the registered car registration numbers the application polls the following services:
* valid ["Гражданска отговорност" insurance policy](https://www.guaranteefund.org/bg/%D0%B8%D0%BD%D1%84%D0%BE%D1%80%D0%BC%D0%B0%D1%86%D0%B8%D0%BE%D0%BD%D0%B5%D0%BD-%D1%86%D0%B5%D0%BD%D1%82%D1%8A%D1%80-%D0%B8-%D1%81%D0%BF%D1%80%D0%B0%D0%B2%D0%BA%D0%B8/%D1%83%D1%81%D0%BB%D1%83%D0%B3%D0%B8/%D0%BF%D1%80%D0%BE%D0%B2%D0%B5%D1%80%D0%BA%D0%B0-%D0%B7%D0%B0-%D0%B2%D0%B0%D0%BB%D0%B8%D0%B4%D0%BD%D0%B0-%D0%B7%D0%B0%D1%81%D1%82%D1%80%D0%B0%D1%85%D0%BE%D0%B2%D0%BA%D0%B0-%D0%B3%D1%80a%D0%B6%D0%B4a%D0%BD%D1%81%D0%BAa-%D0%BE%D1%82%D0%B3%D0%BE%D0%B2%D0%BE%D1%80%D0%BD%D0%BE%D1%81%D1%82-%D0%BD%D0%B0-%D0%B0%D0%B2%D1%82%D0%BE%D0%BC%D0%BE%D0%B1%D0%B8%D0%BB%D0%B8%D1%81%D1%82%D0%B8%D1%82%D0%B5)
* valid [technical inspection](https://rta.government.bg/services/check-inspection/index.html)
* valid [vignette](https://check.bgtoll.bg/#/)
* [obligations](https://e-uslugi.mvr.bg/services/obligations)
* [fines in Sofia](https://pay.sofiatraffic.bg/) (plate and the owner's ЕГН; no captcha) - part of the daily poll
* wheel clamp and towing from [Sofia Traffic](https://www.sofiatraffic.bg/bg/parking) (plate only) - checked every 2 hours at any hour
  (`hermes.polling.frequent-minutes`), separately from the daily poll but on the same `PollingQueue` worker. The owner is
  emailed at once when one is found (once, until it is gone). The "found" answers of clamp and towing were never seen
  (only the "nothing" ones): `SofiaTrafficParser` reads the clamp one from the site's script and treats any extra field in
  the towing answer as "towed". Check them against a real answer when one is available.

Each car has a collapsible "Проверки" row on the profile page with switches (`Car.isChecked(type)` is the one place that
knows them): vignette (on), Sofia fines/clamp/towing (on) and the electronic parking-zone sticker "Стикер за зона" (**off**
by default). A switched-off check is not polled, is hidden on the dashboard (the vignette shows "Не се проверява") and is
left out of the emails. The sticker is read from `/bg/parking/sticker/{plate}` by `vignetteStatusCode`
(PUBLISHED / EXPIRED / EXPECT_PAYMENT, no answer = no sticker), as the site's own script does; it is part of the daily poll
and expires like the vignette.

The polling is done every day between 8:00 and 18:00 with random delays (10 to 30 seconds) between each request to avoid rate limiting.
All polling (the daily schedule, the start-up poll and the poll after a user adds a car) goes through `PollingQueue`: one worker thread, a car is queued once, and a car checked in the last 30 minutes is skipped.  
The polling operations are logged.  
Stored times (`lastChecked`, `frequentChecked`, failure times) are UTC; the dashboard footer shows them in Sofia time (`CarView`).

The technical inspection site has a captcha (4 lower-case letters/digits, the site ignores case). `CaptchaSolver` reads it with a small
convolutional network in plain Java (no ImageMagick, no Tesseract, no native library): the weights are in
`src/main/resources/captcha/model.bin`. Without that file `CaptchaDependenciesHealth` reports the check as unavailable and it is skipped.
The network is trained in `tools/captcha/` (Python + PyTorch, not part of the Gradle build; see its README):
* `harvest.py` collects labelled captchas (a captcha counts as right when the site does not answer `"captchaValid":false`), at most one request per 3 seconds
* `captcha_data.npz` is the training data (about 2000 labelled images, kept in the repository); `pack.py` adds new images to it
* `train.py` trains `model.pt`; `export_java.py` writes `model.bin` and the sample images for `CaptchaSolverTest`
If the site changes its captcha, collect new images, retrain and export again.

The insurance site answers only for one moment, so it does not show a renewal that has not started yet. When the current
policy ends within `hermes.notification.days-before-expiry` days, a second request asks for the minute after its end. A
policy found there (no gap) is stored, the dashboard shows "Подновена" and the owner is told once instead of daily.

### Notifications
The notifications are sent to the user email, when
* expiry date is close for:
   * insurance policy
   * technical inspection
   * vignette
* obligation is present
   
## Production

The project uses systemd to run and containerize the application.

### Deploy

Push to `main`, then run the update script on the server (it runs on the server because it pulls the repo and rebuilds there):
```shell
ssh root@your-server 'cd /root/hermes && bash scripts/update.sh'
```
The script runs `git pull`, `gradlew clean`, then `install-ubuntu.sh`, which builds the jar into `/opt/hermes` and restarts `hermes.service`.
Check afterwards with `ssh root@your-server 'journalctl -u hermes.service -n 50 --no-pager'`.

### TLS for guaranteefund.org
The site does not send its intermediate certificate (Sectigo Public Server Authentication CA DV R36), so Java and curl cannot verify it. `scripts/install-guaranteefund-ca.sh`, run by `install-ubuntu.sh` on every deploy, downloads that public certificate, accepts it only if its SHA-256 matches the pinned value, installs it into the system trust store (Ubuntu copies it into Java's) and checks TLS with curl and Java. `InsurancePollingClient` verifies TLS normally; `InsurancePollingClientTlsTest` guards against trusting everything again. If Sectigo changes its intermediate the insurance check fails with "unable to find valid certification path": update the URL and fingerprint in the script.

### Database compaction
H2 never gives back the space of deleted rows. `DatabaseCompactor` (registered in `HermesApplication.main`) runs `SHUTDOWN COMPACT` on an existing file database through a plain JDBC connection before Hibernate/Flyway open it; the path comes from `spring.datasource.url`. A failure is logged and the start goes on. The file therefore shrinks at every restart (every deploy) and grows between them. Borrowed from the `ilios` project, which also restarts quarterly via a systemd timer for the same reason.
