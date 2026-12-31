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
- [ ] **16. Fix: a trip keeps "recording" after the car screen is turned off.**

  Seen on a car screen running the APK (an Android head unit, such as BYD's): the user records a trip, turns the
  car off (the screen loses power or goes to deep sleep), and the next day the light on the map is red, as if
  nothing records, but the recording screen shows the same trip as recording for "+20 hours". The user has to stop
  it and start again, and the trip now spans the night.

  Why: the trip stays open in `TrackingDb` when the process dies or the unit sleeps. The map light follows the
  running service (`ActivityTrackingService.state()`, idle after the process died), but the recording screen calls
  `ActivityTrackingService.resumeIfNeeded`, and `restoreSession()` brings the old trip back as ACTIVE whatever its
  age. The auto-stop after 10 minutes without movement (`StillWatch.STILL_MS`, `AutoStop`) needs location updates,
  and a car that is off sends none.

  Prompt:

  > Fix trips that stay open after the device was off. A trip must end when the car (or phone) is turned off, at
  > the time and place it was last recorded, and the map light, the recording screen and the notification must
  > always agree.
  >
  > - **Shutdown we are told about:** while recording, the service listens for `Intent.ACTION_SHUTDOWN` (registered
  >   by the running service; manifest receivers do not get it) and ends the trip with a new stop reason
  >   (`device_off`), its end time the last recorded point. Many head units do not shut down but sleep or lose power
  >   without warning, so this is not enough on its own.
  > - **A gap found later:** one rule, in a small pure function with unit tests: an ACTIVE trip whose last
  >   recorded point (or the segment start when it has none) is older than a limit is stale. Use `STILL_MS`
  >   (10 minutes), so it matches the auto-stop and its notification text. A stale trip is ended, not restored:
  >   close its open segment at the last point's time, end the session there with reason `device_off`, keep its
  >   distance and moving time as they were (no time or distance for the hours the car was off), and send it with
  >   the next sync like any stopped trip. Check it in every place that would restore a trip:
  >   `restoreSession()` (Android restarting the sticky service), `resumeIfNeeded` (the recording screen, the map
  >   line at start), and once when the map opens, so the light and the recording screen show the same thing.
  >   A recent open trip (the process was killed while driving) is still restored as today.
  > - **A gap while the service runs:** a head unit in deep sleep keeps the process; when it wakes, the next fix can
  >   come hours later and far away. In the location callback, when the previous fix is older than the limit,
  >   end the trip at that previous fix (same reason) instead of drawing a straight line across the gap and
  >   adding its distance. `SystemClock.elapsedRealtime()` keeps counting during sleep, `uptimeMillis()` does not:
  >   use them (or the fix times) to tell a sleep from a long stop at a red light, which the 10-minute limit
  >   already covers.
  > - **Paused trips** are left as they are (the user paused them on purpose), and live location follows the same
  >   rules (`LiveLocationService` must not stay "on" for a car that is off).
  > - **Tell the user once:** the notification of `AutoStop` (or a variant of its text): "Your trip ended when the
  >   car was turned off at 18:42. Record again when you drive." The trip shows in "My trips" with its real end
  >   time. When the car starts again, the "Are you driving?" reminder (`DrivingReminder`) already offers to record.
  > - Log a `tracking_stop` event with the reason and the gap length, so the dashboard can tell how often it
  >   happens. No new permission.
  >
  > Tests:
  >
  > - Unit tests for the rule: fresh trip restored; stale trip ended at the last point; trip without points
  >   ended at its segment start; paused trip untouched; the boundary at exactly 10 minutes.
  > - Light emulator, app in Arabic: (1) record, kill the emulator without a shutdown (`adb emu kill`, like a power
  >   cut), start it again after more than 10 minutes: the light is red, the recording screen shows no running
  >   trip, "My trips" shows the trip ended at its last point, and one notification says why. (2) Record and
  >   shut down cleanly (`adb shell reboot -p`): the trip ends with `device_off` right away. (3) Kill only the
  >   process while recording (`adb shell am kill`) and reopen within a minute: the trip is restored as today.
  >   (4) A long stop with GPS on (no gap): the auto-stop still ends it after 10 minutes as before.
  > - If waiting is too slow, a debug-only setting may shorten the limit; do not change the clock of the
  >   emulator image (it breaks TLS to our server).
  > - Record the tests and screenshots in `Syria/screenshots/trip-after-car-off/TESTING.md`, and add a version
  >   history line in English and Arabic.

- [ ] **17. Feature: messages to the team from the map (feedback chat).**

  A chat button at the bottom of the map lets users send feedback to the team: text, a voice note or a camera photo,
  each with the place where they are. The admins read and answer in the admin panel with text, a voice note or an
  image. It works like WhatsApp: sent and seen ticks, clickable links, a badge for unread replies.

  Prompt:

  > Add a feedback chat between users and the Syria Organic Maps team, in the app (Android), the API
  > (`syria-om-api`) and the admin panel.
  >
  > **The button and the panel (app)**
  > - A round chat button in the bottom row of the map (next to the menu, places and app buttons), in the app's
  >   style. A red badge with the number of unread replies; it goes away when every reply has been read.
  > - It stays visible during navigation too: in the navigation layout, beside the other buttons, without covering
  >   the turn, speed and lane panels. The navigation keeps running and speaking while the chat is open. Made for
  >   drivers while moving (above about 10 km/h):
  >   - the panel opens on a big "hold to talk" voice button;
  >   - typing and the camera are hidden until the car stops, or for a passenger after an "I'm not driving" tap;
  >   - a new reply during navigation shows only the badge and a short chime, not a notification over the map;
  >   - a reply can be played aloud with one tap.
  > - Tapping it opens the chat as a floating panel above the button, like chat heads: about 60% of the screen
  >   high, with rounded corners and the map still visible around it. It does not cover the whole map. A tap outside
  >   the panel, Back, or a swipe down closes it, and the draft is kept. Arabic (RTL) and English, light and dark,
  >   portrait and landscape (narrower panel), small car screens.
  > - Users who are not signed in, or are anonymous, still see the button. The panel explains that messages need a
  >   phone number and opens the existing sign-in (phone and PIN, or Telegram); after signing in they come back to
  >   the panel. The history belongs to the phone number account, so it is there again after a reinstall or on
  >   another device signed in with the same number.
  > - Message types:
  >   - text: links (web addresses, and phone numbers) are clickable and open outside the app;
  >   - voice note: hold the microphone to record, slide to cancel, at most 2 minutes, compressed (AAC or Opus,
  >     about 24 kbps), played back with a progress bar;
  >   - camera photo: through the camera app (FileProvider), shrunk to at most 1600 px (JPEG about 80%) with its
  >     EXIF data removed.
  >   The microphone permission is asked for only when the user first records. Add `RECORD_AUDIO` to the manifest
  >   and to the permission checker list. No storage permission.
  > - Every user message carries the current position (latitude, longitude, accuracy, time) when the app has one, as
  >   a small location chip that shows the point on the map. Without a position the message goes without one.
  > - Status like WhatsApp: a clock while waiting (offline, queued); one grey tick once the server has it; two blue
  >   ticks once an admin has seen it. Admin replies count as read when they are shown in the open panel.
  > - Offline first: messages wait in a local outbox, like the trips, and are sent when online, with retries. A
  >   failed message shows a retry button.
  > - New replies are fetched when the app opens and with the existing background check of app messages; every
  >   15 seconds while the panel is open. They are not pushed: there is no Firebase on Huawei and APK installs. A new
  >   reply shows a notification ("New reply from the Syria Organic Maps team") that opens the panel.
  >
  > **API**
  > - A migration with the messages: an id made by the app (so a resend is not stored twice), user, sender (user or
  >   admin, and which admin), type (text, voice, image), text, media file, type and length, latitude, longitude,
  >   accuracy, the app's time, the server's time, and when it was seen.
  > - App endpoints, with the existing sign-in token. Phone accounts only: anonymous accounts get 403.
  >   - Send a message; media as multipart, at most 2 MB for voice and 3 MB for images, with the type checked.
  >   - List the messages after a given one.
  >   - Mark the replies as read up to a given one.
  >   - Get a media file: only its owner or an admin.
  > - Admin endpoints: the conversations (unread first, last message, phone number); one conversation; reply with
  >   text, voice or image; seen is set when an admin opens the conversation.
  > - Media is stored outside the web root, served only through the API, and included in the backups.
  > - A limit of about 30 messages an hour per user. The existing Telegram bot tells the admins about new messages
  >   (optional, can be turned off).
  >
  > **Admin panel**
  > - A "Messages" page, with the unread count in the menu: the conversations on one side, the chat on the other,
  >   in the same bubble style, with ticks, times and RTL.
  > - Every user message shows its place on a small map (the existing map component), a voice player and an image
  >   viewer.
  > - The reply box sends text, a voice note recorded in the browser, or an uploaded image.
  > - Links are clickable (escaped, opened in a new tab).
  >
  > **Privacy**
  > - The consent screen, the privacy page in the app and the website's privacy.html list the feedback messages with
  >   their position, voice notes and photos.
  > - Deleting the account deletes the messages and their media (app and API).
  >
  > Tests:
  >
  > - API tests: sign-in required and 403 for anonymous accounts, the same id sent twice is stored once, seen
  >   status, size and type limits, media only for its owner or an admin, admin replies.
  > - App unit tests: link detection, the outbox and the ticks, the unread count.
  > - Light emulator, app in Arabic, local Docker API and admin panel:
  >   - an anonymous user opens the panel and is asked to sign in with a phone number;
  >   - send a text with a link, a voice note and a camera photo with a set GPS position;
  >   - in the admin panel, see the place on the map, play the voice note, open the photo, and reply with all three;
  >   - the badge and the notification appear, and go away once the replies are read;
  >   - the ticks turn blue when the admin opens the conversation;
  >   - the panel closes when tapping on the map outside it;
  >   - during navigation with GPS driven at speed: the button is there, the panel offers only the voice button,
  >     the directions keep speaking, and typing comes back once the car stops.
  > - Record the tests and screenshots in `Syria/screenshots/feedback-chat/TESTING.md`, and add a version history line
  >   in English and Arabic.

- [ ] **18. Feature: a Google Play update shown as a dot, installed from the version number in About; the website up to date.**

  When Google Play has a newer version, a small dot appears on the About (logo) button in the bottom row of the map.
  In About, the version number shows that an update is ready, and tapping it updates the app in place (Play's
  in-app update), without leaving for the Play Store. Today Play's update sheet pops up by itself when the app
  starts.

  Already there: `PlayInAppUpdate` (google flavour) asks Play at start and opens the flexible update sheet at once,
  or the full-screen one for priority 4 and 5. `UpdateStatus.onPlay` feeds the dot on the logo button
  (`SyriaMapButtons`, `UpdateRules.showDot`). About and "what's new" offer "Download and update"
  (`AppUpdates.install`).

  Prompt:

  > Make Google Play updates quiet and in the user's hands.
  >
  > - At start, Play installs only ask Play whether an update is available, and no longer open the update sheet. If
  >   it is, show the dot on the logo button in the bottom row (the same dot as for APK installs). The dot goes away
  >   once About or "what's new" has been opened for that version, and comes back for the next one.
  > - In About, the version line becomes "Version 2026.12.31-1 · Update available (2027.01.05-1)", highlighted in
  >   the app's colour with an update icon. Tapping it starts Play's flexible in-app update. The download runs in
  >   the background with its progress on that line. When it is done, a bar on the map says "Update ready" with a
  >   "Restart" button (`completeUpdate()`); the next app start also offers it.
  > - Required updates (Play Console priority 4 or 5, or `required` in our `version.json`) keep the full-screen
  >   update at start, as today.
  > - APK installs (website, Huawei) keep the same dot and line. Tapping the version line downloads the APK from our
  >   website, as "Download and update" does today. Play installs are never offered the APK.
  > - When Play cannot answer (no Play account, offline), nothing is shown and the app tries again at the next
  >   start; there is no error message.
  > - Strings in English and Arabic.
  >
  > **The website** (`Syria/website`, deployed to `/var/www/organicmaps-site` on the VPS)
  > - A clear "Trial version" notice near the top of every page, in Arabic and English: the app is being tested,
  >   things can change, and feedback is welcome (with the contact address and, once item 17 is done, the chat in
  >   the app).
  > - A "Get it on Google Play" badge (Google's official badge and wording) next to the APK download:
  >   - while the app is in internal or closed testing, it goes to the testers' join link and explains that the
  >     Play page only opens for testers;
  >   - once it is public, it goes to
  >     `https://play.google.com/store/apps/details?id=sy.openstreetmap.organicmaps`.
  >   Keep the APK download for phones and car screens without Google Play, and say that Huawei and APK installs
  >   update from the website, not from Play.
  > - The page's features match the app as it is now: offline maps of Syria and the optional neighbouring
  >   countries, the advanced search, directions and navigation with picture-in-picture, trip recording with the
  >   traffic light, live location, places sent between devices, and admin messages. Each has one short line and an
  >   icon or a screenshot from the emulator (in Arabic).
  > - A "What's new" section built from `apps/version_history.json`, which every release already publishes: the
  >   last 3 versions with their date, and a link to the full list. It is read by the page's script, so the website
  >   needs no edit at each release.
  > - Deploy as before: compare the git files with the VPS by md5, back up the changed ones in `/root/backups/`,
  >   copy, then check the live pages. Ask before deploying.
  >
  > Tests:
  >
  > - Unit tests for when the dot shows and hides (offered version, seen version, required update), using Play's
  >   `FakeAppUpdateManager` for the Play side: available, downloading, downloaded, failed, not available.
  > - Light emulator in Arabic with a debug-only switch to `FakeAppUpdateManager`: the dot on the logo, the
  >   highlighted version line in About, the progress, the restart bar.
  > - A real check through the internal testing track: install the previous version from Play, publish a newer
  >   one to internal testing, and see the dot, the line and the update.
  > - Website: open it in Arabic and English, on a phone-sized and a desktop window. Check the trial notice, both
  >   download buttons and their links, the features, and the "What's new" filled from the live
  >   `version_history.json`. Add screenshots.
  > - Record the tests and screenshots in `Syria/screenshots/play-update-dot/TESTING.md`, and add a version history
  >   line in English and Arabic.

- [ ] **19. Feature: road reports from users, confirmed by the drivers who pass.**

  A road reports button in the bottom row of the map, also shown during navigation. It opens a short list of report
  types (traffic jam, accident, road closed…). A report records its type, the user's position and their direction of
  travel. Other drivers coming the same way are asked, after they pass the place, whether it is still there, so
  reports are confirmed or removed by the people on the road.

  Prompt:

  > Add road reports (Android app, API in `syria-om-api`, admin panel).
  >
  > **Sending a report (app)**
  > - A round road reports button in the bottom row of the map. It stays visible in the navigation layout, where it
  >   is needed most, without covering the turn and speed panels. It has a light badge when there are active
  >   reports near the user.
  > - Tapping it opens a short panel over the bottom of the map (closed by a tap outside it or Back), made for
  >   drivers: big icons in two rows, one tap sends.
  >   - Types: traffic jam, accident, road closed, road works, damaged road or pothole, flooding or water, object on
  >     the road, broken-down vehicle, fuel queue.
  >   - An optional "other side of the road" switch.
  >   - An "Undo" bar for 5 seconds after sending.
  >   - No typing while moving: a note field shows only below about 10 km/h.
  > - Each report records:
  >   - the type, and the time;
  >   - the position, its accuracy and the speed;
  >   - the direction of travel: the bearing of the fix, or of the last points when the fix has none;
  >   - the route being navigated, if any.
  >   Without a usable fix the panel says it cannot report yet.
  > - Offline first: reports wait in the outbox, like trips. A report older than 30 minutes when it can finally be
  >   sent is sent as late and is not shown to others.
  > - Reports need an account (phone or anonymous, like trips), with a limit of about 10 reports an hour per user.
  >
  > **Showing reports**
  > - Active reports near the user appear on the map as small icons with the type and age ("Accident · 12 min ·
  >   confirmed by 3"). Use the map's user marks, as for places received from other devices.
  > - During navigation, a report ahead on the route and in the same direction is announced once, by voice too,
  >   about 500 m before it ("Accident reported ahead").
  > - The list in the panel shows the reports near the user, nearest first, with distance, direction, age and
  >   confirmations. A tap shows the report on the map.
  >
  > **Confirming or denying (the drivers who pass)**
  > - Ask a driver only when:
  >   - they are moving faster than about 15 km/h, while navigating or recording a trip;
  >   - the report is on their way: within about 300 m ahead, in the same direction (within 45°), not on the other
  >     side of a divided road;
  >   - they did not send it themselves.
  > - Just after they pass it, a small card at the bottom asks "Is the accident still here?" with two big buttons:
  >   Yes / No. The question is read aloud when voice is on. The card goes away by itself after 10 seconds (no
  >   answer counts as nothing).
  > - At most one question every 2 minutes, and never twice for the same report.
  > - The answers change each report's confidence:
  >   - confirmations keep it alive and reset its age;
  >   - two or three "No" answers in a row remove it;
  >   - otherwise it expires by itself. Defaults: jam 45 min, accident 2 h, broken-down vehicle 1 h, fuel queue
  >     3 h, road works 3 days, road closed 24 h, pothole 30 days, flooding 6 h. Each confirmation extends it.
  >
  > **API**
  > - Reports table: id from the app, user, type, position, accuracy, bearing, speed, other side, time, status
  >   (active, expired, removed), confidence, confirmations, denials, expiry.
  > - Answers table: report, user, yes or no, position, time; one answer per user and report.
  > - A new report merges into an active report of the same type within about 150 m and 45° of direction, instead
  >   of making a duplicate.
  > - Endpoints:
  >   - send a report;
  >   - list the active reports in a box (a box around the user or the route, cached for about 30 s);
  >   - answer a report.
  >   Reporters are never shown to other users.
  > - A job expires and removes reports. Removed reports are kept for statistics.
  >
  > **Admin panel**
  > - A "Road reports" page: map and list with filters (type, status, date), each report with its confirmations and
  >   denials, a delete button, and blocking a user who abuses it.
  > - Statistics per type and per day, and the users whose reports are often denied.
  >
  > **To decide before building:** whether checkpoints are a type. Reporting them can put users at risk, so leave
  > them out unless the team decides otherwise.
  >
  > **Privacy:** the consent screen and the privacy pages list road reports (type, position, direction). Deleting
  > the account deletes the user's reports and answers.
  >
  > Tests:
  >
  > - Unit tests:
  >   - "on my way and in my direction" (ahead, behind, other direction, the 45° and 300 m limits);
  >   - when to ask (speed, cooldown, own report, already answered);
  >   - merging, confidence, expiry.
  > - API tests: limits, merging, one answer per user, expiry, the box query.
  > - Light emulator in Arabic, with GPS driven along a road:
  >   - user A reports an accident;
  >   - user B drives the same way and gets the question after passing it, and answers yes;
  >   - user C drives the other way and is not asked;
  >   - two "No" answers remove the report;
  >   - the button is there during navigation, and the voice warning plays ahead of the report.
  > - Record the tests and screenshots in `Syria/screenshots/road-reports/TESTING.md`, and add a version history line
  >   in English and Arabic.

- [ ] **20. Feature: suggest the map of where the user is, from the official Organic Maps servers outside the region.**

  When the user is somewhere without a downloaded map (a trip abroad, a relative in Europe), the app suggests the map
  of that place and keeps it with the downloaded maps. Syria and the neighbouring maps (item 13) still come from the
  Syria Organic Maps server; every other map comes straight from the official Organic Maps servers.

  Today the app only knows Syria and the 6 neighbours: `data/countries.json` and the borders in
  `data/packed_polygons.bin` were cut down to them (item 13), and the downloader uses only our server.

  Prompt:

  > Let users download the map of the place where they are, anywhere in the world.
  >
  > **Investigate first** and write down the answers before coding:
  > - Can the app keep the full world list and borders (Organic Maps' `countries.json` and `packed_polygons.bin`
  >   for the pinned version) while the download screen still shows Syria and the neighbours first? What does it
  >   add to the APK size?
  > - Can the downloader pick the server per map (`libs/storage`: the map files downloader and the server list)?
  >   Our server for the ids in the pipeline's `COUNTRY_IDS` (Syria and neighbours), Organic Maps' own servers
  >   (their meta server list) for everything else, with the same version folder.
  > - Versions: our server pins Organic Maps versions (`maps-pipeline/pinned-versions.txt`). Organic Maps keeps
  >   only recent versions online. Check what happens when a foreign map is downloaded at a different version than
  >   the World map and the Syria maps: does it open, search and route, and across a border? Then choose: same
  >   version as ours while Organic Maps still has it, otherwise their newest, and say what the user loses.
  >
  > **The suggestion**
  > - When the app has a position (map open, not navigating) and no downloaded map covers it, a small card at the
  >   bottom of the map says "You are in Bavaria (Germany). Download its map (650 MB) to search and get directions
  >   here", with "Download" and "Not now". It shows the size, and warns on mobile data as the download screen does.
  > - "Not now" hides it for that region for 30 days. It never shows inside Syria or for a map already downloaded or
  >   downloading.
  > - A map downloaded this way stays with the downloaded maps like any other. "Update all" updates it from the
  >   Organic Maps servers. Deleting it works as usual, and it is not deleted by itself.
  > - The download screen gets a "Maps of other countries (from Organic Maps)" section under Syria and the
  >   neighbours, with the suggested map on top and search by name, so a map can also be downloaded before
  >   travelling.
  >
  > **Privacy and wording**
  > - These downloads go to the Organic Maps servers (not ours), so those servers see the phone's IP address, as for
  >   any Organic Maps user. Say so on the privacy page and once next to the "Maps of other countries" section.
  >   Nothing is sent to our server about it, except the usual map download count if we already log it.
  > - Strings in English and Arabic.
  >
  > Tests:
  >
  > - Unit tests:
  >   - which server serves which map id (Syria, each neighbour, a foreign map);
  >   - when the card shows (no map covers the place, dismissed for 30 days, inside Syria, already downloaded).
  > - Light emulator in Arabic, GPS set to Munich:
  >   - the card offers Bavaria with its size;
  >   - the download comes from an Organic Maps server, checked in the log;
  >   - the map opens, search and directions work in Munich;
  >   - it is still there after a restart;
  >   - "Update all" includes it.
  >   Then GPS in Damascus: no card, and Syria still downloads from our server.
  > - The version case found in the investigation (a foreign map at another version) is tested on the emulator.
  > - Record the tests and screenshots in `Syria/screenshots/map-for-my-location/TESTING.md`, and add a version
  >   history line in English and Arabic.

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
