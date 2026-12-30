# Development ideas

Next pieces of work for Syria Organic Maps, to pick up soon.

## Next steps

- [ ] **1. Publish on Google Play.** Ready in the repo: account deletion, consent, and the store listing in Arabic
      (the default language) and English, with the icon, feature graphic and phone screenshots
      (`android/app/src/fdroid/play/listings/`, made by `python Syria/brand/play_graphics.py`). Still to do:
  - [ ] Create the app in the Play Console and upload our signing key (`c218901b…`) to Play App Signing, or add
        Play's certificate to `assetlinks.json` so shared links keep opening the app.
  - [ ] Fill in the data safety form so it matches the consent screen and the privacy policy, including the lists
        of places and tracks and the places sent between devices (phone accounts only).
  - [ ] Account deletion link: `https://organicmaps.openstreetmap.sy/privacy.html#delete-account`.
  - [ ] Developer contact email: `contact@omran.blog`, the same address as the privacy policy and the security
        contact (`.well-known/security.txt`). It is not shown in the app.
  - [ ] Declare the location and data sync foreground services, and explain to reviewers how to try recording
        (no account needed: "record without an account").
  - [ ] With a personal developer account: a closed test with at least 12 testers for 14 days.
  - [ ] Replace the French and Turkish store screenshots, which still show Organic Maps.
  - [ ] When Play cannot answer, `PlayInAppUpdate` falls back to our server and offers the APK. Play does not allow
        an app installed from Play to update itself any other way, so a Play install should then just wait.
  - [ ] Once installed from Play: the dot on the logo button and the highlight in About come from Play, and
        "Download and update" starts Play's update (`PlayInAppUpdate.startUpdate`). Not tried yet.
- [ ] **5. Let users remove an old device from "Send to my devices".** A reinstalled or replaced phone signs in as a new
      device, and the old one stays in the list. Add `DELETE /me/devices/:id` and a remove action in the device
      picker, or hide devices not seen for some months.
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
- [ ] **11. Notifications from the admin panel to all or chosen users.**

  Prompt:

  > Let admins write a notification in the admin panel (`syria-om-api/admin`) and send it to all users or to a
  > chosen group, with a button that opens a given page of the app.
  >
  > **Delivery.** The app has no push service (Firebase is only used for crash reports), and it should stay that
  > way for privacy and for the APK and Huawei builds. The app fetches its messages itself:
  >
  > - Every install asks `GET /notifications` when it opens and in the periodic work (`SyncWorker`, every 15
  >   minutes), with what it already received. Installs that never signed in ask anonymously, without an id.
  > - Filters on what the server knows (account, sign-in type, `devices`) are applied on the server.
  > - Filters on what only the phone knows (install date, battery setting, map version, notification permission)
  >   are sent with the message as rules and checked on the phone. Nothing about those installs reaches the
  >   server.
  > - The app shows it as an Android notification on its own channel («رسائل التطبيق», "App messages"), which users can
  >   turn off in Android settings and in the app settings. Each message is shown once per install.
  >
  > **Writing a notification** (a new "Notifications" page in the admin panel):
  >
  > - Title and text in Arabic and in English. The phone shows the one for the app's language; Arabic when the
  >   English text is empty. Show a live preview of an Android notification, right to left for Arabic.
  > - Up to two buttons, plus what a tap on the notification itself opens. For each, a label in both languages
  >   and a target chosen from a list (below). Some targets ask for a value: a search text, a place, a link.
  > - When: now, or a date and time (Damascus time). Until when it can still be shown, by default 7 days: a phone
  >   that was off for a week does not get an old message.
  > - Before sending: the number of matching users or devices the server can count (for rules checked on the
  >   phone: "up to N installs"), a "Send to my devices" test, then a confirmation with the count. Sending twice
  >   by mistake must not be possible.
  >
  > **Filters**, combined with AND, each with a short explanation in the panel:
  >
  > - **Everyone,** or **chosen users** picked from the users list (search by name, phone, Telegram).
  > - **Sign-in:** phone number, Telegram, PIN, anonymous recording account, not signed in at all.
  > - **Install date** (first start of the app): before, after, between; or "installed in the last N days" for
  >   a welcome or a tip after the first week.
  > - **Last opened:** not opened for N days, to bring back users who stopped.
  > - **Battery setting:** "Unrestricted" or not (the app already reports it for the battery notice).
  > - **App version:** older than a given version, for "please update" messages. **Build:** Play, APK from the
  >   website, Huawei.
  > - **Map on the phone:** older than the published map (links with the map update message).
  > - **Trips:** never recorded a trip, recorded at least N, recording right now (never interrupt a recording
  >   with a message that is not about it).
  > - **Devices:** Android version, car screens (Android Auto, or a model name such as BYD).
  > - **Language of the app:** Arabic, English.
  > - **Governorate** of recent trips, only for users who agreed to trip recording. Say in the panel where the
  >   governorate comes from.
  > - **Saved filters:** an admin can name a set of filters and reuse it.
  >
  > **Targets of a button** (a fixed list kept in the app and the API, so a target the app does not know is never
  > sent; the panel shows the list with a short description and the app version that first has it):
  >
  > - The map; the map at a place (coordinates and name); search with a given text; a search category.
  > - Download maps; update maps.
  > - Trip recording; my recorded trips.
  > - My places and lists; incoming locations; send to my devices.
  > - Settings; the battery setting (its card on the recording screen); the notifications setting.
  > - Sign in; my account.
  > - About; version history; download the new version.
  > - Privacy policy; a page of the website; any web link (opened in the browser, after a check that it is
  >   `https`).
  >
  > Use the app's existing deep links (`om://`) where they exist, and add `om://syria/<target>` for the others.
  > An older app that receives a target it does not know opens the map.
  >
  > **Afterwards:** a list of sent notifications with who sent it, when, the filters and, per notification, how
  > many installs received it, showed it, and opened each button (counts only, sent by the app with its next
  > sync). An admin can cancel a notification that has not reached everyone yet.
  >
  > **Limits:** at most one notification a day per install (the panel warns when a user already got one), none
  > between 22:00 and 08:00 Damascus time (they wait until the morning), and no notification to blocked users.
  >
  > Also:
  >
  > - Android 13 and newer: ask for the notification permission when it helps (it is already asked for incoming
  >   places), and do not count installs that refused it as "showed".
  > - A migration for notifications, their targets and the counts; API tests for the filters and limits; unit
  >   tests in the app for the rules checked on the phone and for each target.
  > - Update the privacy policy (website) and the Play data safety form if what is sent changes.
  >
  > Tests on the local Docker API and the emulator (`Syria_Lite`) in Arabic, then English: a notification to
  > everyone, to a chosen user, to "not signed in", and with a phone rule (install date, battery setting). Then
  > each target from the list, one sent at night (waits until 08:00), one expired, a phone with notifications off,
  > and the counts in the panel. Record them in `Syria/screenshots/admin-notifications/TESTING.md`, with screenshots
  > of the panel and the phone. Add a version history line in English and Arabic.
- [ ] **12. Devices with the app, and how many have the latest version, on the dashboard.**

  Prompt:

  > On the admin panel's overview page (`syria-om-api/admin/src/pages/Overview.tsx`), replace the "Devices" number
  > with a card that shows how many devices have the app and how many of them have the latest version.
  >
  > Start by checking what the server knows today, and say it in the card's hint:
  >
  > - `devices` has one row per install that signed in (phone, Telegram, PIN) or records anonymously. Its
  >   `app_version` is saved at sign-in; `sync_batches.app_version` has the version of every sync. Use the newer of
  >   the two, so a device that updated the app without signing in again is counted on its new version.
  > - Installs that never signed in are not known to the server at all. Show them as "not counted" rather than
  >   guessing. Optionally, propose (do not build without the user's yes) an anonymous daily "hello" from the
  >   app with only a random install id, the app version and the build (Play, APK, Huawei), so they can be
  >   counted too. It would need a line in the privacy policy and the Play data safety form.
  >
  > The card:
  >
  > - **Devices with the app:** devices seen in the last 30 days (`last_seen_at` or their last sync), with the
  >   total ever registered in small text. Do not count devices of deleted accounts.
  > - **On the latest version:** "N of M (P%)", with a progress bar. The latest version is the one in
  >   `apps/version.json` on the website (the same file the app reads), per build: Google and Huawei have
  >   different version codes. Compare version names (`2026.12.30-1`), not codes.
  > - **Versions in use:** the top versions with their device counts (for example "2026.12.30-1: 12,
  >   2026.12.04-2: 30, older: 5"), and a link to the devices list filtered by version.
  > - Arabic and English, light and dark, like the other cards. Numbers in the locale's digits.
  >
  > Also add a filter by app version to the devices list, so an admin can see who is still on an old version
  > (links with item 11, notifications to "app older than").
  >
  > API: one endpoint (`GET /admin/devices/versions` or added to `/admin/stats`), with tests for the counting
  > rules: 30 days, deleted accounts, the newer of the two versions, a device with no version.
  >
  > Tests on the local Docker API with seeded devices on several versions and builds, then on the VPS data
  > (read-only). Record them in `Syria/screenshots/admin-devices-versions/TESTING.md`, with screenshots of the card
  > in Arabic and English.
- [ ] **13. Optional maps of the neighbouring countries: Türkiye, Iraq, Jordan and Lebanon.**

  Prompt:

  > Today the app knows only World, WorldCoasts and Syria. People drive to and from Türkiye, Iraq, Jordan and
  > Lebanon, and the roads near the borders stop at the Syrian line. Let users download the maps of these four
  > countries if they want, from our server like Syria, and keep them up to date at the same pace.
  >
  > **Not by default:** Syria (with World and WorldCoasts) stays the only map downloaded on the first start. The
  > neighbours are a choice in the map downloader, nothing more.
  >
  > **The map files**, as Organic Maps splits them (`data/borders/`):
  > - Türkiye: 9 regions (`Turkey_Aegean Region`, `Turkey_Black Sea Region`, `Turkey_Central Anatolia Region_Ankara`,
  >   `…_Kayseri`, `Turkey_Eastern Anatolia Region`, `Turkey_Marmara Region_Bursa`, `…_Istanbul`,
  >   `Turkey_Mediterranean Region`, `Turkey_Southeastern Anatolia Region`), so users take only the part they need
  >   (Gaziantep and Hatay are in Southeastern Anatolia and Mediterranean);
  > - Iraq: `Iraq_North` and `Iraq_South`;
  > - Jordan and Lebanon: one file each.
  >
  > **Server (backend repo, `maps-pipeline/`):**
  > - `update_from_om.py` mirrors these files from the Organic Maps CDN with Syria, World and WorldCoasts, for the
  >   same version, and checks their sizes and hashes the same way. One version holds all of them: a new version is
  >   published only when every file downloaded.
  > - The served `countries.json` lists them under their countries (Türkiye and Iraq as groups of regions), with
  >   sizes, so the downloader shows them as Organic Maps does.
  > - Same schedule as Syria (weekly, Friday 03:00), same type gate, same Telegram alert to admins, the same
  >   `/admin/maps` page with the new files.
  > - **Disk:** the VPS has about 3.6 GB free and keeps the newest 4 versions. Türkiye alone is several hundred MB.
  >   Measure the sizes first, then keep fewer old versions of the neighbours (for example 2), or tell the user that
  >   the disk must grow, before publishing.
  >
  > **App:**
  > - `data/countries.json` (the copy in the APK) lists the new files, so they appear in the downloader before the
  >   first server check.
  > - `data/packed_polygons.bin` and `data/twm_grid.json` are Syria-only today; a map centred outside Syria, or a
  >   terrain tile shared with a neighbour, aborts the app (`MapManager.nativeGetAttributes`,
  >   `Storage::NotifyStatusChangedForHierarchy`). Rebuild them
  >   for the five countries (`generator_tool --generate_packed_borders`, `maps-pipeline/make_twm_grid.py`) and add
  >   the neighbours' terrain tiles to the mirror if contour lines are wanted there.
  > - Map updates already work through `data_version.json` and "Update all": a downloaded neighbour is updated with
  >   Syria, and a neighbour that was not downloaded is not.
  > - The "Outside Syria" badge of the search must keep working when these maps are present.
  > - Search, routing across the border (Damascus to Beirut, Aleppo to Gaziantep), and the map download screen in
  >   Arabic and English.
  >
  > **On the website:** one sentence that the neighbouring maps can be added from the app.
  >
  > Tests:
  > - Server: run the update on the local Docker setup, then a dry run on the VPS, and check the space used.
  > - Emulator (`Syria_Lite`) in Arabic: the downloader lists the four countries and the Türkiye and Iraq regions
  >   with sizes; download Lebanon and one Türkiye region; a route Damascus to Beirut; search a place in Beirut;
  >   publish a newer test version and check "Update all" updates Syria and the downloaded neighbours only; delete a
  >   neighbour; a fresh install still downloads only Syria.
  > - Record them in `Syria/screenshots/neighbour-maps/TESTING.md`, with screenshots. Add a version history line in
  >   English and Arabic.
- [ ] **14. Fix: a short sound when a shared link opens the app.**

  Prompt:

  > When someone who has the app opens a shared place link (`https://organicmaps.openstreetmap.sy/l/…`, or
  > `ge0.me`), a voice starts and stops at once, as if Google's text-to-speech began a sentence and was cut off.
  > Find the cause and remove it.
  >
  > Reproduce first, on the emulator (`Syria_Lite`, Arabic) and, if the user agrees, the phone:
  > - the app closed, then open a link (`adb shell am start -a android.intent.action.VIEW -d <link>`), and the app
  >   already open in the background, then the same;
  > - a link opened from Telegram or WhatsApp, as users do;
  > - record logcat (`TextToSpeech`, `TtsPlayer`, `WelcomeNarrator`, `NarrationDialog`, `VoicePrompt`, audio focus)
  >   and say which code speaks, with what text.
  >
  > Places to check:
  > - The start screen (`DownloadResourcesActivity`) is the launcher and also receives links: `WelcomeNarrator`
  >   creates a `TextToSpeech` there and may start the welcome text before the screen hands over to the map, then
  >   `release()` stops it.
  > - The spoken screen guides (`NarrationDialog`, auto on a first visit) and `VoicePrompt`.
  > - Organic Maps' `TtsPlayer` (navigation voice), which starts its engine at launch.
  >
  > The fix: no speech unless a screen is shown long enough to be read, or the user pressed Listen. A screen that is
  > only passed through on the way to the map (a link, a notification, a widget) must not create a speech engine or
  > speak. Do not change the welcome narration on a real first start, nor the spoken guides when their screen opens.
  >
  > Tests: the cases above, before and after, in Arabic and English, plus a real first start (the welcome still
  > speaks when Listen is pressed or plays by itself as today). Record them in
  > `Syria/screenshots/share-link-sound/TESTING.md`. Add a version history line in English and Arabic.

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
