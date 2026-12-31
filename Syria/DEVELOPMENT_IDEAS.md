# Development ideas

Next pieces of work for Syria Organic Maps, to pick up soon.

## Next steps

- [ ] **1. Publish on Google Play.** Ready in the repo: account deletion, consent, and the store listing in Arabic
      (the default language) and English, with the icon, feature graphic and phone screenshots
      (`android/app/src/fdroid/play/listings/`, made by `python Syria/brand/play_graphics.py`). Still to do:
  - [x] Create the app in the Play Console (package name registered with a signed proof APK) and upload our
        signing key (`c218901b…`) to Play App Signing ("Provide a copy of your app signing key", with `pepk.jar`
        run by Android Studio's Java: Oracle's Java refuses its encryption library). Done 2026-12-31; internal
        testing release 2026.12.31-2 (code 26123102). Play's automatic protection stays off: it needs Android 7.0.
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
  - [ ] Release the same version on Play and on the website each time, so APK installs can move to Play. Huawei
        APK installs never get Play updates: their version codes are higher.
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
