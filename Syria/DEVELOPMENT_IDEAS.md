# Development ideas

Next pieces of work for Syria Organic Maps, to pick up soon.

## Summary

| # | Item | Kind | Short description |
|---|---|---|---|
| 5 | Remove an old device | App + API | Remove a replaced phone from "Send to my devices": it is signed out and its waiting places are deleted. |
| 8 | Repository identity | Docs | The GitHub README and "About" present Syria Organic Maps, with credit to Organic Maps. |
| 15 | Play releases from the computer | Release tooling | Upload bundles and the store listing to Google Play with the Gradle Play Publisher plugin. |
| 21 | Dashboard for all time | Admin panel + API | An "All" choice next to 7, 30 and 90 days on the dashboard, with weekly or monthly bars for long periods. |
| 22 | App update progress | Feature | Show the download and install progress of an app update on the map and in About, from Play and from the website APK. |
| 23 | Database backups on Google Drive | Server | Daily encrypted database backups from the VPS to Google Drive, with retention, failure alerts and a tested restore. |

Ideas not numbered yet (see "Ideas" below): road report categories and icons, payments to drivers by kilometres
driven, and an iOS app.

## Next steps

- [ ] **5. Let users remove an old device from "Send to my devices".**

  A reinstalled or replaced phone signs in as a new device, and the old one stays in the list, sometimes with the same
  model name. Today the list (`GET /me/devices`, `places.service.ts`) shows every device of the account that still
  has a valid refresh token. Devices with no activity for 30 days are only greyed out in the picker
  (`SendToDevices.kt`, `STALE_MS`). A device can be renamed (`PATCH /me/devices/:id`) but not removed.

  Prompt:

  > Let a phone account remove its old devices from "Send to my devices" (Android app and `syria-om-api`).
  >
  > **API**
  > - `DELETE /me/devices/:id`: phone accounts only, like the other `/me/devices` routes; only a device of the
  >   caller's own account (404 otherwise); not the device asking (400: "Sign out on this device instead"). It:
  >   - revokes the device's refresh tokens (`revoked_at = now()`). The device leaves the list, because the list
  >     only shows devices that are still signed in. If it is still in use, it is signed out at its next token
  >     refresh and simply signs in again.
  >   - deletes the places waiting for it (`shared_places.to_device_id`), so nothing is kept for a phone that is
  >     gone.
  >   - keeps the `devices` row: trips, events and sync batches point to it, and the dashboard counts it.
  >   - logs a `device_removed` event with the remover's device.
  > - Sending to a removed device returns 404, so an old list cannot send to it.
  > - Signed-in devices not seen for 6 months (`last_seen_at` and `last_sync_at`) leave the list by themselves:
  >   their tokens are revoked by the existing cleanup job. Check how long refresh tokens last today, and whether
  >   that already does it.
  >
  > **App**
  > - In the picker, each other device gets a remove action: a long press, or a "⋮" menu with "Remove from my
  >   devices". It asks for confirmation: "Remove «Galaxy A52»? It will be signed out and will no longer receive
  >   places. Places not opened on it yet are deleted." The row then disappears. If removing fails, the error shows
  >   in the dialog, as for sending.
  > - Greyed-out devices (not seen for 30 days) show a short hint "Not used for a while: long press to remove".
  > - The current device is never removable from here; it keeps its rename action.
  > - Strings in English and Arabic. The list keeps working offline as today: it shows an error and nothing is
  >   removed.
  >
  > Tests:
  >
  > - API tests:
  >   - remove another device of the account: it leaves the list, its tokens are revoked, the places waiting for
  >     it are deleted, its row and trips are kept;
  >   - another account's device: 404; the device asking: 400; an anonymous account: 403;
  >   - sending to a removed device: 404;
  >   - the removed device's next token refresh fails, and it can sign in again (it comes back as signed in).
  > - Light emulator in Arabic with the local Docker API: sign in on the emulator, add a second device to the same
  >   phone account (a second emulator, or a fake device through the API), send it a place, remove it from the
  >   picker, and check the list and the server. Screenshots of the menu, the confirmation and the list after.
  > - Record the tests in `Syria/screenshots/remove-device/TESTING.md`, and add a version history line in English
  >   and Arabic.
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
- [ ] **15. Publish Google Play releases and the store listing from the computer.**

  The build already has the Gradle Play Publisher plugin that Organic Maps uses (`com.github.triplet.play`, the
  `play { }` block in `android/app/build.gradle`), switched off (`enabled.set(false)`), with the login read from
  `android/app/google-play.json` (ignored by git). There is no Play Console MCP; this plugin, which calls the Google
  Play Developer API, is the way.

  Setup the user does first (it needs their Google accounts):

  1. Google Cloud Console: a project with the "Google Play Android Developer API" turned on.
  2. A service account in that project, and a JSON key for it.
  3. Play Console → Users and permissions: invite the service account's email, for this app only, with "Release to
     testing tracks" and "Manage store presence" ("Release to production" later, if wanted).
  4. The key saved as `android/app/google-play.json`. Never print, copy or commit it.

  Prompt:

  > Make Google Play releases and the store listing publishable from Gradle with the Play publisher plugin, for the
  > `google` flavour only.
  >
  > - Turn the plugin on for `googleRelease` only (for example with a Gradle property, so other builds and CI
  >   without the key are unchanged), with `track` `internal` and `releaseStatus` `COMPLETED` by default, and app
  >   bundles.
  > - Contact details: `android/app/src/google/play/contact-email.txt` is still `googleplay@organicmaps.app` and
  >   `contact-website.txt` links to `organicmaps.app`. Make them `contact@omran.blog` and
  >   `https://organicmaps.openstreetmap.sy/`.
  > - Store listing: check which `play/` folders the plugin merges for `googleRelease` (`src/main`, `src/google`,
  >   and links into `src/fdroid/play`). Only Arabic (default) and English are ours: the other ~93 languages in
  >   `src/fdroid/play/listings/` and `release-notes/` are Organic Maps' texts and must not be published as ours.
  >   Publish only `ar` and `en-US` (or move ours to `src/google/play`).
  > - Release notes: from the newest entry of `android/app/src/main/res/raw/syria_version_history.json`, as bullet
  >   lines, cut to Play's 500 characters per language (Play's `<ar>`/`<en-US>` text), written to the plugin's
  >   `release-notes/<lang>/<track>.txt` at build time or by a small script; not by hand each time.
  > - Document in `Syria/README.md` (or the release section there) the commands:
  >   `./gradlew publishGoogleReleaseBundle -Parm64 -Parm32` (upload to internal testing),
  >   `promoteGoogleReleaseArtifact --from-track internal --promote-track alpha` (to closed testing),
  >   `publishGoogleReleaseListing` (texts and images), and `bootstrapGoogleReleaseListing` to download what the
  >   console has before overwriting it.
  > - First run `bootstrap` into a scratch folder and compare with the repo, so a listing publish does not undo what
  >   the user typed in the console.
  > - Every upload, promotion or listing publish is visible to people: ask the user before each one. Release
  >   bundles are built from the pushed commit, with a version code higher than the last one on Play.
  >
  > What stays in the Play Console (no API): app signing, testers and their lists, countries, content rating,
  > target audience, app access, ads, the foreground service declarations and their videos, and the data safety
  > form (check whether the API's data safety upload can take it from a file). Give the user the answers to fill
  > in, matching the consent screen and the privacy policy.
  >
  > Test: `./gradlew tasks --all | grep -i publish` lists the tasks; a dry upload with
  > `publishGoogleReleaseBundle --dry-run` (or the plugin's validation) works without changing Play; then, with the
  > user's OK, one real upload to internal testing.
- [ ] **21. Admin panel: see the dashboard figures for all time, not only 7, 30 or 90 days.**

  The period picker on the Overview page (`admin/src/pages/Overview.tsx`) and on Road reports
  (`admin/src/pages/RoadReports.tsx`, statistics tab) offers only 7, 30 and 90 days. The API also limits the period
  to 365 days (`clamp(days, 30, 365)` in `admin.controller.ts` `GET /admin/stats` and in
  `admin-road-reports.controller.ts` `GET /admin/road-reports/stats`), so older data can't be seen at all.

  Prompt:

  > Add an "All" choice (Arabic «الكل») to the period picker of the admin dashboard, next to 7, 30 and 90 days, so the
  > admin can see the figures since the start of the service.
  >
  > **Where:** every admin page with a period picker: Overview (`Overview.tsx`) and the Road reports statistics
  > (`RoadReports.tsx`). Look for other pickers with days (feedback, notifications, sessions) and add "All" where it
  > makes sense; list what you changed and what you left out, and why.
  >
  > **API** (`syria-om-api`, LoopBack 4):
  > - Accept `days=all` (or no limit, e.g. `days=0`) on `GET /admin/stats` and `GET /admin/road-reports/stats`;
  >   keep the current default (30) and validation for the other values. Today `clamp(days, 30, 365)` caps every
  >   query at 365 days: with "All", the queries have no date limit.
  > - Every figure that is "over the period" follows the choice: trips and kilometres per day, the shared-link funnel,
  >   places sent, the battery setting at trip start, recording gaps, road reports per type and day, often-denied
  >   reporters. Figures that are fixed by design (such as "active users in the last 7 days") stay as they are.
  > - Return the first day with data (`since`), so the page can say "since 12 March 2026".
  > - Check the cost: run `EXPLAIN ANALYZE` on the all-time queries with the local Docker database and say whether an
  >   index is needed. `daily_user_stats` is already per day; the raw tables (`recording points`, `road_reports`) may
  >   need to be read per day or per week instead.
  >
  > **Admin page:**
  > - "All" in the picker, in Arabic and English (`i18n/strings.ts`), remembered like the current choice.
  > - The daily chart (`DailyChart.tsx`, `fillDays`) draws one bar per day for 7–90 days. For "All" it must stay
  >   readable: from the first day with data to today, with bars per week or per month when the period is long
  >   (e.g. weekly above 120 days, monthly above 2 years). Say which in the axis or the title ("per week").
  > - Totals and KPIs say the period they cover ("since 12 March 2026").
  > - Same look in light and dark themes, and in RTL.
  >
  > **Tests:**
  > - API: unit tests (`npm test`) for the period parsing (`all`, missing, 7, 30, 90, out of range) and for the
  >   all-time queries on test data older than 365 days.
  > - Admin: tests for the day/week/month grouping of the chart (like `roadReports/kinds.test.ts`); typecheck and
  >   build clean.
  > - Check the pages in a browser against the local Docker API (:3001) with data older than a year, in Arabic and
  >   English, and record it with screenshots in `Syria/screenshots/dashboard-all-time/TESTING.md`.
  > - Don't run `prettier --write` on the repository; only format the changed files.

- [ ] **22. Feature: show the progress while an app update downloads and installs.**

  Today a Google Play update (`PlayInAppUpdate.kt`, flexible update) shows its progress only as text on the version
  line in About ("Downloading 42 %"). Once About is closed, nothing on the map shows that a download is going on
  until the "Update ready" bar (`UpdateReadyBar.kt`) appears. Play's `INSTALLING` state falls into `Idle`, so the line
  offers the update again while it installs, and the app restarts without a word. An update from the website APK
  (`ServerUpdateCheck.kt`, Huawei build and APK installs) is handed to the browser, and the app shows nothing.

  Prompt:

  > Show the user the progress of an app update from the moment they tap "Update" until the new version opens.
  >
  > **Investigate first** and write down the answers before coding, in
  > `Syria/screenshots/update-progress/INVESTIGATION.md`:
  > - Which states Play reports for a flexible update (`PENDING`, `DOWNLOADING` with bytes, `DOWNLOADED`,
  >   `INSTALLING`, `INSTALLED`, `FAILED`, `CANCELED`) and when; how long `completeUpdate()` takes before the app is
  >   closed and opened again; whether an immediate update (high priority) needs anything, since Play shows its own
  >   screen.
  > - For the website APK: can the app download the APK itself (`DownloadManager` or our HTTP client into the app's
  >   files) with progress and then open the Android installer (`FileProvider` + `ACTION_VIEW`, or
  >   `PackageInstaller`), with the `REQUEST_INSTALL_PACKAGES` permission? This permission is not allowed in the
  >   Play build: keep it out of the `google` flavor. Check the APK against `version.json` (size, and a SHA-256 if
  >   we add one there) before installing.
  >
  > **What the user sees:**
  > - **On the map:** while an update downloads, a thin progress bar with "Downloading the update… 42 %" (and
  >   "x of y MB"), in the same place as the "Update ready" bar, which it turns into when the download is done. It
  >   does not cover the bottom row or the navigation panels, and is hidden during navigation (the dot on the logo
  >   button stays).
  > - **In About:** the version line shows a real progress bar under the text, not only the percentage.
  > - **Installing:** after "Restart", a short "Installing the update…" state on the bar (Play's `INSTALLING`), so
  >   the line never offers the update again while it installs. After the restart, a one-time message "Updated to
  >   <version>" with the "what's new" link.
  > - **Failure or cancel:** a short message ("The update could not be downloaded. Try again from About") and the
  >   line offers the update again; no endless spinner.
  > - **Website APK:** the same bar while the app downloads the APK, then Android's installer opens. If the user
  >   leaves the installer, the bar offers "Install" again without downloading twice.
  > - Arabic and English strings, RTL, light and dark themes.
  >
  > **Code:** extend `UpdateStatus.Install` (e.g. `Downloading(percent, bytes, total)`, `Installing`, `Failed`)
  > and map every Play state in `PlayInAppUpdate.install`; keep the pure parts testable like `UpdateRules`.
  >
  > **Tests:**
  > - Unit tests for every Play state and for the website APK download states, including progress without a total
  >   size, failure and cancel (extend the existing `PlayInAppUpdate` tests and `FakePlayUpdate`).
  > - On the light emulator in Arabic: Play's `FakeAppUpdateManager` (debug build) through download, progress,
  >   ready, installing and failure; and a website APK update from the local server (`version.json` with a higher
  >   code) up to the installer. Record it with screenshots in `Syria/screenshots/update-progress/TESTING.md`, and
  >   add a version history line in English and Arabic.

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
