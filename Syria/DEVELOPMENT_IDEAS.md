# Development ideas

Next pieces of work for Syria Organic Maps, to pick up soon.

## Summary

| # | Item | Kind | Short description |
|---|---|---|---|
| 8 | Repository identity | Docs | The GitHub README and "About" present Syria Organic Maps, with credit to Organic Maps. |
| 23 | Database backups on Google Drive | Server | Daily encrypted database backups from the VPS to Google Drive, with retention, failure alerts and a tested restore. |
| 24 | Move to Sham VPS in Syria | Server | When the Sham VPS is ready, move the API, database, maps and website there from DigitalOcean, same domain, with a rehearsal and a way back. |
| 25 | Android Auto | App | Test the app in Android Auto (Desktop Head Unit, Arabic), fix what breaks, and bring road reports and the Syria driving features to the car. |
| 26 | Review on Google Play | App | A friendly card in About that invites users to rate and review the app on Google Play, within Play's rules. |

Ideas not numbered yet (see "Ideas" below): road report categories and icons, payments to drivers by kilometres
driven, and an iOS app.

## Next steps

- [ ] **8. Give the repository the identity of Syria Organic Maps.**

  Prompt:

  > The repository (`github.com/osm-syria/organicmaps`) still presents itself as Organic Maps: the README, its store
  > badges and screenshots, and the GitHub "About" section. Make it present Syria Organic Maps. Keep a clear
  > reference to Organic Maps, which it is built on.
  >
  > The README:
  >
  > - **Top:** the Syria Organic Maps logo (`Syria/brand/`), its name, and a short description in English and Arabic:
  >   offline maps of Syria built on OpenStreetMap, with its own features:
  >   - trip recording that keeps working in the background;
  >   - sign-in with a phone number;
  >   - lists kept on the server;
  >   - sending places to your devices;
  >   - live location;
  >   - updates from the website;
  >   - full Arabic, right to left.
  > - **Download:** the website `https://organicmaps.openstreetmap.sy`, with the APK links, and Google Play once
  >   published.
  > - **Screenshots:** our own store screenshots, in Arabic (`android/app/src/fdroid/play/listings/ar/`), instead
  >   of the Organic Maps ones.
  > - **Built on Organic Maps:**
  >   - a section that links to `github.com/organicmaps/organicmaps` and `organicmaps.app`;
  >   - what we keep from it (the offline engine, search, routing), and that the map data comes from Organic Maps'
  >     monthly releases;
  >   - the licence (Apache 2.0) and the original copyright notices, unchanged.
  > - **Organic Maps' own text:** move what only fits Organic Maps (its store badges, sponsors, community channels,
  >   donation links) out of the README, or under "Organic Maps" in that section, so nobody takes them for ours.
  > - **Where things are:** the backend repo (`syria-om-api`, if public), `Syria/` (release script, website, brand,
  >   screenshots, ideas), and `docs/INSTALL.md` for building.
  > - **Privacy and contact:** the privacy policy on the website, and `contact@omran.blog` for security reports
  >   (`.well-known/security.txt`).
  >
  > Other documents:
  >
  > - Add `Syria/README.md` on how a release is made and deployed (APKs, `version.json`, version history,
  >   website), from what exists today. Do not copy any secret: passwords and keys stay where they are.
  > - Check the `CONTRIBUTING.md`, the issue templates and `.github/` texts. Where they send people to Organic Maps'
  >   channels for problems with this app, point them here instead. Keep Organic Maps' own docs (code style,
  >   commit messages, translations) as they are: we follow them.
  > - Do not change files that come unchanged from Organic Maps where it would make merges from upstream harder,
  >   unless they speak for this app to users.
  >
  > The GitHub "About" section (`gh repo edit osm-syria/organicmaps`, after showing the user the exact text):
  >
  > - **Description:** a short English line such as "Syria Organic Maps: offline maps and navigation for Syria,
  >   built on Organic Maps and OpenStreetMap".
  > - **Website:** `https://organicmaps.openstreetmap.sy`.
  > - **Topics:** for example `syria`, `offline-maps`, `openstreetmap`, `organic-maps`, `android`, `navigation`,
  >   `arabic`.
  >
  > Show the user the new README rendered (or a preview) before committing. Changing the GitHub settings is public:
  > ask before running `gh repo edit`.
- [ ] **23. Server: a database backup plan, with the backups stored on Google Drive.**

  The VPS database (`syriaom`, PostgreSQL 16 + PostGIS) is 68 MB, about 8 MB as a compressed `pg_dump -Fc`. It
  holds accounts (phone numbers), trips with their GPS points, places, messages to the team with voice notes and
  photos, and road reports. Today the only backups are the manual dumps taken before migrations, in
  `/root/backups` on the same VPS: if the droplet is lost, everything is lost. There is no scheduled backup and
  nothing off the server. The VPS is small (1 vCPU, 458 MB RAM, about 3 GB free disk).

  Prompt:

  > Set up automatic backups of the production database on the VPS, stored encrypted on Google Drive, with a restore
  > that is tested.
  >
  > **Investigate first** and write the plan in `deploy/BACKUPS.md` (backend repo) before changing the server:
  > - **Google Drive access:** rclone (`drive` backend) is the likely tool. A service account can't store files in a
  >   personal "My Drive" (no storage quota); it needs a Shared Drive (Google Workspace). Otherwise use an OAuth token
  >   of the account with the smallest scope that works (`drive.file`), made on the computer with
  >   `rclone authorize` and copied to the VPS. Ask me which Google account and which folder or Shared Drive to use
  >   before setting it up. Never print or commit the token or any key.
  > - **Encryption:** the dumps hold personal data, so they are encrypted on the VPS before they leave it (rclone
  >   `crypt` remote, or `age` with a public key, so the VPS can't decrypt old backups). The decryption key or
  >   password is kept off the VPS, in my password manager; say exactly what I must store. Google only ever sees
  >   encrypted files.
  > - **What is backed up:** the database (`pg_dump -Fc`, plus `pg_dumpall --globals-only` for roles). Also, in the
  >   same encrypted archive, the server configuration needed to rebuild it: the API `.env` or environment,
  >   nginx site, systemd units. List them. The maps (`maps-pipeline/out`) and the website are not needed: they are
  >   rebuilt from the repositories and Organic Maps.
  > - **Schedule and retention:** a systemd timer (like `syria-maps-update.timer`, with `Persistent=true`), daily
  >   at a quiet hour (Syria time), not at the same time as the Friday map update. Keep 7 daily, 4 weekly and
  >   12 monthly on Drive, and the last 3 on the VPS; delete older ones automatically. Check the size this takes.
  > - **Load on the small VPS:** measure memory, CPU and time of a dump and the upload; use `nice`/`ionice`, and make
  >   sure it doesn't slow the API or fill the disk (stop with an alert if free space is too low).
  >
  > **Failures:** if a backup or an upload fails, or no successful backup in 26 hours, the admins get a Telegram
  > alert (reuse the API's `ADMIN_TELEGRAM_CHAT_IDS` alerts, like the map update), and the admin dashboard shows the
  > last backup (time, size, result), like the maps card.
  >
  > **Restore:** write the restore steps in `deploy/BACKUPS.md` (download, decrypt, `pg_restore` into a new
  > database, switch the API) and test them: restore the latest Drive backup into the local Docker database (:5433)
  > and check the row counts of the main tables match the VPS. Add a monthly restore check (automatic if it fits
  > the VPS, otherwise a reminder) that restores into a temporary database and reports the counts.
  >
  > **Privacy:** add to the privacy page (`Syria/website/privacy.html`, Arabic and English) that encrypted backups
  > are stored with Google Drive, and how long they are kept; deleting an account removes it from new backups,
  > and it is gone from old ones when they expire (at most 12 months).
  >
  > **Tests:** run the backup by hand on the VPS, check the file on Drive is encrypted (it can't be opened without
  > the key), restore it locally, let the timer run once, and make a failure on purpose (wrong remote) to see the
  > alert. Record everything in `deploy/BACKUPS.md`. Ask before every change on the VPS.

- [ ] **24. Server: move from the DigitalOcean VPS to Sham VPS, a server hosted in Syria, once it is ready.**

  Today everything runs on one DigitalOcean droplet in Singapore (`s-1vcpu-512mb-10gb`, ssh alias `syria-vps`):
  the API (Node 22, systemd `syria-om-api`), PostgreSQL 16 + PostGIS (`syriaom`, 68 MB, with the voice notes and
  photos of the feedback chat stored in it), the admin dashboard (`/admin/`), the website and the APKs
  (`/var/www/organicmaps-site`), the maps (`maps-pipeline/out`, 673 MB, updated every Friday by
  `syria-maps-update.timer`), nginx and Let's Encrypt. The app only knows the domain
  `organicmaps.openstreetmap.sy` (`SYRIA_API_URL`, `SYRIA_MAPS_URL`… in `android/app/build.gradle`, no certificate
  pinning), so the move is a DNS change: no app update is needed. Hosting in Syria is a goal of the project
  (`CONCEPT_NOTE.md`): a map that takes more than 30 minutes from abroad downloads in 3–4 minutes inside the
  national network, and the users' data stays in Syria.

  Prompt:

  > Move the production server from the DigitalOcean droplet (`syria-vps`) to the new Sham VPS in Syria, with the
  > same domain, no data lost, a short and announced API downtime, and a way back. Ask before every change on
  > either server, before the DNS change, and before deleting anything.
  >
  > **1. Is the Sham VPS ready? Check it and report before setting anything up:**
  > - **Size:** at least 2 vCPU, 2 GB RAM and 40 GB SSD (today's droplet is too small: 458 MB RAM, swap in use
  >   during builds; the maps alone are 673 MB and grow). Ubuntu 24.04 LTS, root access with my SSH key only
  >   (never read or print private keys).
  > - **Reachable from inside Syria and from abroad** (diaspora users, Google Play testers): a fixed public IPv4
  >   (and IPv6 if offered), ports 22, 80 and 443 open. Measure from outside with `curl` and ask me to test from a
  >   phone in Syria.
  > - **Bandwidth and quota:** national and international speed, monthly traffic included (the droplet sent about
  >   60 GB in 26 days, mostly maps and APKs).
  > - **Reliability:** power (generator, UPS), uptime promise, snapshots or backups offered by the provider,
  >   support contact, and how payment and renewal work. Write the answers in the report.
  > - **What the server must reach outside Syria, tested one by one with `curl` from the Sham VPS** (some services
  >   block Syrian addresses or the international link may be slow): `api.telegram.org` (the login codes and the
  >   admin alerts depend on it: critical), `cdn.organicmaps.app` and `raw.githubusercontent.com` (weekly map
  >   update, several GB), `github.com` (`git pull`), `registry.npmjs.org` and `deb.nodesource.com` (builds),
  >   the Ubuntu mirrors, Let's Encrypt (`acme-v02.api.letsencrypt.org`), and Google Drive (backups, item 23). For
  >   each one that fails, propose a workaround before going on (for example build the API and the admin
  >   dashboard on my computer and copy `dist`/`public/admin` with rsync; let the DigitalOcean droplet or my
  >   computer fetch the maps and rsync them; a proxy for Telegram; another backup target).
  >
  > **2. Set up the new server** from `deploy/DEPLOY.md` ("Setting it up again from scratch"): swap, Node 22,
  > `postgresql-16-postgis-3` (same major version), `python3-venv`, certbot, the user `syriaom`, the clone, builds,
  > systemd units (API and maps timer, the timer disabled until the switch), nginx site. Harden it: SSH keys only,
  > no root password login, `ufw` with only 22/80/443, PostgreSQL listening on localhost only (never public),
  > `fail2ban`, unattended security upgrades, journald size limit, timezone. Add an ssh alias (`syria-vps-sham`).
  >
  > **3. Secrets:** copy `/opt/syria-om-api/.env` and `/root/syria-om-credentials.txt` from the old server to the
  > new one without printing them (server to server, or through a temporary file on my computer deleted after).
  > `JWT_SECRET` must stay the same, otherwise every user is signed out; the database password can be new (update
  > both files). The Telegram bot uses long polling: only one API may run with the token at a time (two get
  > 409 errors), so the new API starts only after the old one stops.
  >
  > **4. Copy the data and rehearse:** rsync the maps (`maps-pipeline/out`, including the terrain tiles), the
  > website and `apps/` (APKs, `version.json`, `version_history.json`). Restore a fresh `pg_dump -Fc` of the
  > database into the new server and compare the row counts of every table. Test the new server before the DNS
  > change with `curl --resolve organicmaps.openstreetmap.sy:443:<new IP>` (health, `/api`, a map file, the
  > admin page) and with a debug build of the app pointed at it (`SyriaServer` development settings); check sign
  > in, sync, tracking, feedback with a voice note, road reports, the map download and the in-app update. For the
  > certificate before DNS points there, copy `/etc/letsencrypt` from the old server (valid until
  > 17 Feb 2027) and let certbot renew after the switch, or use a DNS challenge.
  >
  > **5. The switch (a quiet hour, Syria time, not on a Friday map update):**
  > - A day before: find who manages the DNS of `openstreetmap.sy` and lower the TTL of the record to 300 s.
  >   Announce the short downtime with an app message if it is more than a few minutes.
  > - Stop the API on the old server (the app keeps trips, places and messages on the phone and sends them later,
  >   so nothing is lost), take the final dump, restore it on the new server, check the counts, start the new
  >   API, switch the DNS A (and AAAA) record.
  > - During DNS propagation, the old nginx forwards `/api` to the new server (or answers 503), so no phone writes
  >   to the old database.
  > - Enable the maps timer on the new server and disable it on the old one. Check certbot renewal
  >   (`certbot renew --dry-run`), the logs, the admin dashboard, and a download of the Syria map from inside Syria
  >   (time it: compare with the 3–4 minutes in `CONCEPT_NOTE.md`) and from abroad.
  >
  > **6. Way back:** keep the old droplet for two weeks with its API stopped and a DigitalOcean snapshot. If the
  > new server fails, switch the DNS back, after copying back anything written on the new server since the
  > switch. Delete the droplet only when I say so, after a last backup is downloaded to my computer.
  >
  > **7. After:** update `deploy/DEPLOY.md` (new host, provider, what is blocked and the workarounds), the backup
  > plan (item 23) for the new server, the ssh alias `syria-vps` to point at the new server, the privacy page
  > (`Syria/website/privacy.html`, Arabic and English) to say the servers are in Syria, and an external uptime
  > check from abroad. Record the migration (steps, times, checks) in `deploy/MIGRATION.md`.

- [ ] **25. Check and test the app in Android Auto, and make the Syria features work there.**

  The app keeps Organic Maps' Android Auto support: `AndroidAutoService` (category `NAVIGATION`,
  `minCarApiLevel` 7, `androidx.car.app` 1.8.0-alpha02) and the car screens in `android/libs/car` (map, search,
  categories, place, free drive, navigation, bookmarks, map downloads, settings), with Arabic strings. It has never
  been tested in this fork, and none of the Syria features know about the car: the Syria map download, road reports
  and their spoken alerts, the narration and safety dialog before navigation (`NarrationDialog`), trip tracking, app
  messages, the update bar, the feedback chat. Only the picture-in-picture (`DrivingPip`) is turned off with Android
  Auto. In a real car, Android Auto runs a navigation app made with the car app library only when it is installed
  from Google Play (its "unknown sources" developer setting doesn't cover these apps), after the Android Auto form
  factor is added in Play Console (Advanced settings > Form factors). The internal testing track has no Android
  Auto review, closed testing a non-blocking one, open testing and production a blocking one
  (developer.android.com/training/cars/distribute).

  Prompt:

  > Check whether Syria Organic Maps works in Android Auto, fix what breaks, and make the Syria features that matter
  > while driving work in the car, within Google's rules for car apps.
  >
  > **1. Investigate and report before changing code:**
  > - **Play:** what Play Console needs to offer the app in Android Auto (the Android Auto form factor opt-in,
  >   review against the Car App Quality guidelines for navigation apps, screenshots of the car screens), whether
  >   the alpha version of `androidx.car.app` is accepted or a stable version is needed, and whether Android Auto
  >   is available in Syria (official country list) and what users there see. The Huawei and website APKs are not
  >   installed from Play, so they can't run in a real car's Android Auto: say so in the report.
  > - **Test setup on the computer:** install the Android Auto Desktop Head Unit (DHU) from the SDK Manager. It
  >   needs the Android Auto app on the phone side: check whether it runs on the Syria_Lite emulator (a Google Play
  >   image, `emulator-5554`), or if another emulator image is needed. Never use my own phone unless I say so.
  >   Android Automotive OS (cars with Android built in) is a different target (`app-automotive`): note what it
  >   would take, but don't build it now.
  >
  > **2. Test what exists, in Arabic (RTL) and in English, light and dark car themes,** with a mock location in
  > Damascus (`adb -s emulator-5554 emu geo fix`): connect, permissions screen, the first launch without maps (does
  > the car download the Syria map from our server like the phone?), the map, search in Arabic and by category,
  > a place, a route to it with voice guidance on the car speakers, lane and speed info, rerouting, arriving,
  > bookmarks and lists, settings, and switching between the phone and the car display while navigating.
  > Record the screens with the DHU screenshots in `Syria/screenshots/android-auto/` with a `TESTING.md`.
  >
  > **3. Make the Syria features fit the car** (propose the list to me first; driver-distraction rules allow only
  > short, simple actions in the car):
  > - **Road reports:** show the reports ahead on the car map and speak the alert through the car, as on the phone;
  >   reporting from the car with one tap (jam, accident, closed road) only if the templates and the guidelines
  >   allow it, and confirming a report as "still there / gone".
  > - **Before navigation:** the narration choice and the safety notice of `NarrationDialog` must not wait for an
  >   answer on the phone while the car drives: decide what the car shows instead.
  > - **Trip tracking and narration:** tracking, the trip notification and spoken prompts keep working when the
  >   navigation starts from the car; no dialog, tutorial or app message appears on the phone or the car while
  >   driving.
  > - **Branding:** the car shows «خرائط سوريا» with our icon, and Syria-specific strings are translated.
  >
  > **Tests:** unit tests for the new logic (Robolectric / `androidx.car.app:app-testing` for the screens), then the
  > whole flow again on the DHU, in Arabic. Don't upload to Play or opt in to Android Auto in Play Console without
  > asking me.

- [ ] **26. A button in About that invites users to review the app on Google Play.**

  About (`syria_about.xml`, included at the top of the upstream `about.xml`, bound by `SyriaAbout.kt`) shows the
  hero with the name and version, the update highlight, the story of the app, then links: places, website,
  community, source code, privacy policy, version history. The only way to review the app is the upstream "Rate
  the app" row (`R.id.rate`, `BuildConfig.REVIEW_URL`: `market://details?id=sy.openstreetmap.organicmaps` for
  Google, `appmarket://…` for Huawei, hidden in the other builds), far down in the Organic Maps part of the page,
  with the upstream wording. Reviews matter for a new app: they raise it in Play search and make people trust it.

  Prompt:

  > Add a clear, friendly button to About that invites users to rate and review Syria Organic Maps on Google Play,
  > in the Syria part of the page.
  >
  > - **Place:** after the links of the app (below "Version history"), before the Organic Maps part, as a small
  >   card that fits the page's style (brand teal, rounded like the update highlight, light and dark themes): five
  >   star icons, a short line and a button, e.g. «أعجبك خرائط سوريا؟ قيّمه على Google Play، فرأيك يساعد غيرك على
  >   إيجاده» and «قيّم التطبيق». Show me two or three wordings in Arabic and English and a screenshot before
  >   settling. Hide the upstream `R.id.rate` row so there is only one.
  > - **What the tap does:** opens the app's Play page (`market://details?id=…`, falling back to
  >   `https://play.google.com/store/apps/details?id=…` when the Play Store is missing; reuse
  >   `Utils.openAppInMarket`). Do **not** use the In-App Review API from a button: Google says it must not be
  >   triggered by a call-to-action, because its quota means the dialog may not show at all. If you think an
  >   in-app review prompt at a good moment (for example after arriving at a destination, a few weeks after
  >   install) is worth it, propose it to me separately.
  > - **Google Play rules:** no reward or incentive for a review, no asking for five stars, no asking "do you like
  >   the app?" first and sending only happy users to Play. The text just invites an honest review.
  > - **Which builds:** only the build installed from Google Play (`AppUpdates.installedFromPlay`). For the Huawei
  >   and website APKs, check whether the app is on AppGallery; if not, hide the card (or ask me whether to send
  >   them to Play anyway). While the app is only in closed testing, Play shows testers a private feedback form
  >   instead of public reviews: check what the button does then, and whether the card should wait for the
  >   production release (a build flag or a date).
  > - **Privacy:** the tap only opens Play and sends us nothing. Don't add an event for it; if you do, update the
  >   privacy policy (Arabic and English) in the same change.
  > - **Strings:** new strings in `values/strings_syria.xml` and `values-ar/strings_syria.xml`.
  >
  > **Tests:** a unit test for when the card shows (Play install or not, flavor); on the light emulator, in Arabic
  > then English, light and dark: the card, the tap opening the Play page (or the web fallback), and the card
  > hidden in the Huawei build. Screenshots and `TESTING.md` in `Syria/screenshots/about-review/`.

## Ideas

### Road reports from users

Users send short reports about the road from the app while they are online. Each report carries its category,
the location (the current position, or a point picked on the map), the time and an optional note. Reports go to
the backend and show in the admin panel on a map and in a list, where the team can review and close them. Later,
recent reports could also show on the map for other users.

Categories:

- Traffic jam
- Closed road
- Accident

Suggested categories, for review:

- Road works
- Hazard on the road (debris, animals, a broken-down vehicle)
- Bad road surface (potholes, an unpaved stretch)
- Flooding, snow or ice
- Checkpoint
- Traffic light not working (for example during power cuts)
- Fuel available or not at a fuel station
- Map error (a missing or wrong road or place, a wrong name)
- Wrong route or turn instruction
- App problem or suggestion

Suggested icons, in the style of road signs (SVG files in `brand/road-reports/`, drawn by
`brand/road_report_icons.py`):

<img src="brand/road-reports/report-button.svg" width="56" alt="Report button">

- **Report button on the map:** a yellow warning triangle with a thick charcoal border and rounded corners, and a
  black "!" inside, the "other danger" sign. A thin white edge keeps it visible on the dark map. The "!" is kept for
  this button only, so it stays recognisable. Its label: «أبلِغ» (Report).
- **Each category** uses the shape its sign has on the road, so the shape alone shows the kind of report:
  - a triangle with a red border is a warning;
  - a red circle, or a circle with a red ring, is a closure or restriction;
  - blue is information.
- Each icon also has its text label under it, and stays readable at small sizes, in the dark theme and for
  colour-blind users.

| Icon | Category | Arabic | Sign shape | Pictogram |
|---|---|---|---|---|
| <img src="brand/road-reports/traffic-jam.svg" width="56" alt="Traffic jam"> | Traffic jam | ازدحام مروري | Red-bordered triangle | Three cars seen from behind, queued one behind the other (the "traffic queues" sign) |
| <img src="brand/road-reports/closed-road.svg" width="56" alt="Closed road"> | Closed road | طريق مغلق | Red circle | A white bar (the "no entry" sign) |
| <img src="brand/road-reports/accident.svg" width="56" alt="Accident"> | Accident | حادث | Red-bordered triangle | Two cars colliding, with a burst between them |
| <img src="brand/road-reports/road-works.svg" width="56" alt="Road works"> | Road works | أعمال على الطريق | Red-bordered triangle | A worker digging, and a pile of earth (the "roadworks" sign) |
| <img src="brand/road-reports/hazard.svg" width="56" alt="Hazard on the road"> | Hazard on the road | خطر على الطريق | Red-bordered triangle | Rocks lying on the road |
| <img src="brand/road-reports/bad-surface.svg" width="56" alt="Bad road surface"> | Bad road surface | طريق متضرّر أو فيه حُفر | Red-bordered triangle | A road with two bumps (the "uneven road" sign) |
| <img src="brand/road-reports/weather.svg" width="56" alt="Flooding, snow or ice"> | Flooding, snow or ice | سيول أو ثلج أو جليد | Red-bordered triangle | A skidding car and its tracks (the "slippery road" sign) |
| <img src="brand/road-reports/checkpoint.svg" width="56" alt="Checkpoint"> | Checkpoint | حاجز | Red-ringed circle | A barrier arm lowered across the road |
| <img src="brand/road-reports/traffic-light.svg" width="56" alt="Traffic light not working"> | Traffic light not working | إشارة مرور معطّلة | Red-bordered triangle | A traffic light with all three lights off |
| <img src="brand/road-reports/fuel-available.svg" width="56" alt="Fuel at a fuel station: available"> | Fuel at a fuel station: available | يتوفّر وقود في المحطة | Blue square | A fuel pump with a green check |
| <img src="brand/road-reports/fuel-unavailable.svg" width="56" alt="Fuel at a fuel station: none"> | Fuel at a fuel station: none | لا يتوفّر وقود في المحطة | Blue square | A fuel pump with a red cross |
| <img src="brand/road-reports/map-error.svg" width="56" alt="Map error"> | Map error | خطأ في الخريطة | Blue square | A folded map and a pencil |
| <img src="brand/road-reports/wrong-route.svg" width="56" alt="Wrong route or turn instruction"> | Wrong route or turn instruction | مسار أو إرشاد انعطاف خاطئ | Blue circle (direction sign) | A turn arrow with a red cross |
| <img src="brand/road-reports/app-feedback.svg" width="56" alt="App problem or suggestion"> | App problem or suggestion | مشكلة في التطبيق أو اقتراح | Blue square | A speech bubble with "i" |

### Payments to drivers by kilometres driven (admin panel)

A payments section in the admin panel that pays drivers for the kilometres they record:

- Set the rate per kilometre, and the period (for example monthly).
- Count only recordings from accounts signed in with a phone number, not anonymous ones.
- Leave out suspicious kilometres: impossible speeds or jumps, mock locations, duplicated recordings.
- Per driver and period: kilometres, amount due, and status (pending, approved, paid), with the date and a note
  for each payment.
- Export a period to CSV for the transfers. The transfers themselves happen outside the app.
- Drivers see their kilometres and payments in the app.

### iOS app

The Syria features are Android only (Kotlin in `android/app/.../syria/`). On iOS, only what comes from the shared
C++ core and map data already applies:

- maps from our server (`private.h`);
- the map download fixes (`libs/storage`);
- the map styles, and the Syria `countries.json` and country names.

Everything else needs porting to Swift. It needs a Mac with Xcode and an Apple developer account, and the iOS CI
check has to be turned back on (it was switched off in "[ci] Run only the Syria Android check").

Order to port, most important first:

1. **Basics:**
   - Arabic as the default language, and the Syria map downloaded on the first launch.
   - The Syria branding: app icon, launch screen and the map menu button.
   - The About page and the privacy policy link.
2. **Account and consent:**
   - Sign-in with phone number and PIN, or with Telegram.
   - The consent screen before data collection.
   - "Delete account" in the app, which the App Store requires too.
3. **Trip recording:**
   - Recording, offline sync, and the sync and connection status on the map.
   - Recording in the background needs iOS background location, a clear explanation in the location permission
     text, and a justification for App Store review.
4. **Live location**, with the auto-stop after 10 minutes without movement.
5. **Logging** of searches and map downloads and updates.
6. **Driving extras:**
   - The trip progress as a Live Activity (lock screen and Dynamic Island).
   - The "Drive safely" notice and the "Are you driving?" reminder.
   - A check that an Arabic voice is available for navigation.
7. **Share links:**
   - Share places with our `/l/` links.
   - Open them in the app with Universal Links (an `apple-app-site-association` file on the website, next to
     `assetlinks.json`).
   - An App Store button on the landing page for iPhones.
8. **Version history** in About. App updates come from the App Store, so the "new version" notice is not needed.

Before starting, check that the App Store is available in Syria. If it is not, TestFlight or the App Store in
other countries are the only ways to install, since iOS does not allow installing apps from a website.
