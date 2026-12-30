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
- [ ] **2. Fix: stop saving recorded trips as tracks on the map** (found while testing on the ground, December 2026).

  Prompt:

  > When a user records a trip, leaves the app, and comes back after the recording stopped (stopped by hand or by
  > the 10-minute auto stop), the route is saved as a track in the bookmark lists and stays on the map. Stop saving
  > it. The trip is already kept in the recordings page, and a saved track also goes up with the lists kept on the
  > server.
  >
  > - **Keep:** the line drawn on the map while recording (`ActivityTrackingService.mirrorMapLine`).
  > - **Every stop discards the line:** `ActivityTrackingService.saveMapLine` saves it with
  >   `TrackRecorder.saveAndStop()`. Replace it with `TrackRecorder.nativeDiscardTrackRecording()`.
  > - **Find the "leave and come back" path first, and reproduce it before fixing.** A likely cause:
  >   - When the map engine is not running at the stop, `saveMapLine` and `mirrorMapLine` return early. For example,
  >     Android restarted only the recording service.
  >   - The engine then restores its own recording at the next start.
  >   - `MwmActivity` (the check after the map is ready, "Activity tracking drives the recorder itself") then hands it
  >     to Organic Maps' own recorder (`startTrackRecording`), or saves it (`saveAndStopTrackRecording`).
  >
  >   Fix: when our recording is not active there, discard the engine's recording, and do not start or save it. When
  >   ours is active, keep the line.
  > - **Existing tracks:** leave tracks already saved in the users' lists alone. Users can delete them.
  >
  > Tests:
  >
  > - Unit-test whatever logic can be split out.
  > - Test on the user's phone over Wi-Fi debugging (`adb pair` / `adb connect`), not on the emulator, with the app in
  >   Arabic:
  >   - stop by hand inside the app;
  >   - stop from the notification while the app is in the background;
  >   - the auto stop while the app is in the background, then come back;
  >   - stop after the app's process was killed during the recording (`adb shell am kill`).
  >
  >   Each time: no new track in the bookmark lists or on the map, the trip in the recordings page and synced, and the
  >   line still drawn during the next recording.
  > - Record the steps and results in `Syria/screenshots/no-saved-tracks/TESTING.md`. Save Arabic screenshots next to
  >   it and send them as you go.
  > - Add a "Fixed" line to the version history in English and Arabic.
- [ ] **3. Show a recorded trip on a map, with direction and speed** (asked after testing on the ground, December
      2026).

  Prompt:

  > In the recordings page (`TrackingActivity`), tapping a recording only shows its figures in a text dialog. Show
  > the trip on a map in a popup instead, in the same style as the trip map of the admin panel (`syria-om-api`:
  > `admin/src/components/map/RouteMap.tsx` and `speed.ts`).
  >
  > - **Speed colours:** the line is drawn in the traffic colours of the speed bands: 0–10 km/h `#C1272D`, 10–30
  >   `#E07A2E`, 30–60 `#D4A72C`, 60+ `#1E9E5A`.
  >   - Each stretch takes the band of its average speed.
  >   - A point's speed is the phone's own speed, or distance over time from the previous point when it has none.
  >   - The line breaks at a pause (a new segment) and at a gap of more than 60 s.
  > - **Direction:** arrows every 70 screen pixels along the line, pointing the way the trip went, even at every zoom.
  > - **Start, end and legend:** start and end markers, and a speed legend in km/h.
  > - **Tapping the line** shows the speed at the nearest point. The admin shows it on hover.
  > - **The popup:**
  >   - nearly full screen;
  >   - the trip's date as its title;
  >   - its figures: distance, total and moving time, average speed, whether it was stopped automatically, and its
  >     sync state;
  >   - Close, and Delete for a finished trip (as today).
  >
  >   It opens zoomed to the whole trip, and pinch and pan work.
  > - **Data:** the points come from the phone (`TrackingDb`: segments and points with time and speed), so it also
  >   works offline and for trips not synced yet. A trip with fewer than 2 points shows its figures and a short note
  >   instead of the map.
  > - **Suggested way:**
  >   - Leaflet in a WebView, with Leaflet and the page bundled in the app's assets (no CDN), and the drawing code of
  >     `RouteMap.tsx` and `speed.ts` ported to plain JavaScript, so it looks the same as the admin.
  >   - The background is OpenStreetMap tiles when online, with their attribution and the app's name in requests.
  >   - Offline, the coloured line and arrows still show, on a plain background.
  >   - Organic Maps' own map would work offline, but it draws a track in one colour without arrows: drawing these
  >     would mean changing the shared C++ renderer.
  > - **Right to left:** Arabic text and the legend read right to left. The arrows follow the trip, not the language.
  > - **Look:** light and dark theme, portrait and landscape.
  >
  > Tests:
  >
  > - Unit-test the speed bands, the breaks, and the speed from distance and time.
  > - Test on the user's phone over Wi-Fi debugging, not on the emulator, with the app in Arabic:
  >   - a real trip recorded on that phone, with slow and fast stretches and a pause;
  >   - a trip not synced yet;
  >   - a trip with one point;
  >   - offline;
  >   - dark theme and landscape.
  > - Record the steps and results in `Syria/screenshots/trip-map/TESTING.md`. Save Arabic screenshots next to it
  >   and send them as you go.
  > - Add a line to the version history in English and Arabic, and a card with a screenshot on the website.
- [ ] **4. Syria search, in the style of Google Maps.**

  Prompt:

  > Build a new search for Syria Organic Maps in our own code (`syria/search/`), in the style of Google Maps.
  >
  > - **Engine:** run it on Organic Maps' search engine (`SearchEngine` in the SDK, the C++ engine in
  >   `libs/search`), so it keeps working offline and keeps the map data's names in every language. Copy only what
  >   is needed from Organic Maps' screen (`search/SearchFragment`, `SearchAdapter`, `CategoriesAdapter`), and leave
  >   that screen in the code: route point picking still needs it, and it keeps merges from Organic Maps simple.
  > - **Where search opens today:** `MwmActivity.showSearch` and the search button of the bottom menu. Organic Maps'
  >   screen should only show for route point picking.
  > - **Build it in steps, each one usable on its own:**
  >   1. the box, the categories and the new screen;
  >   2. understanding the query;
  >   3. regular expressions and the filters.
  >
  > The box on the map:
  >
  > - A wide, rounded search box across the top of the map, always shown on the map screen, with the hint «ابحث
  >   هنا» / "Search here", and a microphone and a clear button at its end.
  > - The microphone uses Android's speech recognition, Arabic first. Hide it when the phone has none (some Huawei
  >   phones). Say in the privacy policy that the phone's speech service, often Google's, may receive the voice.
  > - Tapping the box opens the search screen.
  > - The buttons now at the top (north button, connection light, recording light, `SyriaMapButtons`) move below the
  >   box and the categories.
  > - Hide the box during navigation and in picture-in-picture.
  >
  > Categories:
  >
  > - A row of chips under the box, scrolling sideways, with an icon and a name. The ones most used in Syria come
  >   first: fuel, bakery, pharmacy, hospital, restaurant, ATM and money exchange, mosque, hotel, car repair. Check
  >   each type exists in `data/categories.txt` and has its Arabic name.
  > - The last chip, «المزيد» / "More", opens the full grid of categories (`DisplayedCategories`).
  > - Tapping a chip searches that category around the map view at once: pins on the map and the list in the bottom
  >   sheet.
  > - The full grid also shows in the search screen while the box is empty.
  >
  > The search screen:
  >
  > - Full screen, with the box at the top and a back arrow.
  > - **While the box is empty:** recent searches (`SearchRecents`, each one removable), then the category grid.
  > - **While typing,** results come as you type, from three sources:
  >   - the map (the engine's results);
  >   - places in the user's lists (search in bookmarks);
  >   - recent searches.
  > - **Each result row:** its icon, name, type, address, distance and direction from the user, and "open now" when
  >   the map has opening hours.
  > - **The search key or "Show on map"** shows all the results on the map.
  >
  > Results on the map:
  >
  > - **Pins and bottom sheet:** pins for the results, and a bottom sheet with the list. It can be dragged down to a
  >   bar, to half the screen, or to full screen.
  > - **"Search this area":** a button that shows after the map is moved, and searches the new view.
  > - **Filter chips over the list:**
  >   - open now;
  >   - nearest first;
  >   - within 1, 5 or 20 km.
  > - **Tapping a result** opens the place page that exists today.
  >
  > Understanding the query:
  >
  > Use regular expressions in a small Kotlin parser that runs before the engine, as plain functions so it can be
  > unit-tested.
  >
  > - **Arabic spellings:** first check what the engine already folds (`libs/indexer/search_string_utils.cpp`,
  >   `libs/base/normalize_unicode.cpp`), then add only what is missing:
  >   - أ إ آ ٱ → ا;
  >   - ة and ه at the end of a word;
  >   - ى and ي;
  >   - ؤ and ئ;
  >   - harakat and tatweel (ـ);
  >   - Arabic-Indic digits → 0–9;
  >   - an optional ال.
  >
  >   What has to match inside the map index belongs in the C++ engine, with tests in `indexer_tests`, because it
  >   changes search in every language.
  > - **Common abbreviations:** a small table, for example «ش.» = شارع and «د.» = دكتور.
  > - **Coordinates and links** go straight to the point:
  >   - "33.51, 36.29", with Arabic digits and the Arabic comma «،»;
  >   - degrees, minutes and seconds with N/E or ش/ق;
  >   - plus codes;
  >   - `geo:` links, and links from Google Maps, OpenStreetMap and our own shared links.
  >
  >   The engine and the link parser already read some of these: reuse them and add the missing ones.
  > - **Near a place:** «صيدلية قرب ساحة الأمويين», «بالقرب من», «جنب» and "near": find the place first, then
  >   search the category around it.
  > - **In a city:** «مطاعم في حلب»: the category inside that city.
  > - **Open now and distance:** «مفتوح الآن» / "open now" and «ضمن 2 كم» / "within 2 km" become the filters above.
  > - **Phone numbers:** a number finds the places with that phone.
  > - **Regular expressions for advanced users:** a query between slashes, such as `/^مطعم.*(الشام|دمشق)$/`, is a
  >   real regular expression.
  >   - It filters the names of the places around the map view and of the user's saved places. The engine's index
  >     cannot be searched with a regular expression.
  >   - Limit its length and run time, off the main thread, so a bad pattern cannot freeze the app.
  >   - A pattern that does not compile shows a short error.
  > - **Debug commands:** keep `?dark`, `?debug-info` and the others (`HiddenCommand`) working.
  >
  > Keep:
  >
  > - The `SearchLogger` calls (query, number of results, chosen result), under the same consent rules.
  > - Searches opened from links of other apps (`showSearch(query, locale, isSearchOnMap)`).
  > - Route point picking: keep Organic Maps' screen there, and move it to the new search in a later step.
  >
  > Look and speed:
  >
  > - Arabic and right to left first: the chips start from the right, and the microphone sits on the left.
  > - Light and dark theme, portrait and landscape. In landscape the box is narrower and does not cover the side
  >   buttons.
  > - Material 3 and the app's colours.
  > - Typing stays smooth:
  >   - wait about 250 ms after the last key;
  >   - cancel the previous search (`cancelInteractiveSearch`);
  >   - keep the parser to a few milliseconds.
  >
  > Tests:
  >
  > - **Unit tests for the parser:** every rule, with Arabic and English examples, Arabic digits, a regular
  >   expression that does not compile, and a slow one.
  > - **On the user's phone over Wi-Fi debugging,** not on the emulator, with the app in Arabic:
  >   - real queries: names in different spellings, «صيدلية قرب …», coordinates in several formats, a shared link,
  >     a regular expression;
  >   - offline;
  >   - the chips and the bottom sheet;
  >   - picking a route point;
  >   - the microphone;
  >   - dark theme and landscape.
  >
  >   Run the same queries in the old search first. Note any that now give worse results.
  > - Record the steps and results in `Syria/screenshots/syria-search/TESTING.md`. Save Arabic screenshots next to
  >   it and send them as you go.
  > - Add a line to the version history in English and Arabic, and a card with a screenshot on the website.
- [ ] **5. Let users remove an old device from "Send to my devices".** A reinstalled or replaced phone signs in as a new
      device, and the old one stays in the list. Add `DELETE /me/devices/:id` and a remove action in the device
      picker, or hide devices not seen for some months.
- [ ] **6. Check the monthly map update on the server.** The published Syria map is still the one of 19 November
      2026, and users got no notice of a newer one.

  Prompt:

  > Find out why the Syria map on the server has not changed since 19 November 2026, fix it, and make sure users
  > see the next update. Look first, change nothing until the cause is clear, and ask before publishing a map.
  >
  > The pipeline: `maps-pipeline/` in `syria-om-api` (README, "Monthly update from Organic Maps").
  > - `update-maps.sh` → `update_from_om.py` takes the newest map version from Organic Maps' `data/countries.json`.
  > - It downloads `World.mwm`, `WorldCoasts.mwm` and `Syria.mwm` from `cdn.organicmaps.app`, and checks their size
  >   and hash.
  > - It publishes them in `out/maps/<v>/`, then bumps `out/countries.json` and `out/data_version.json`.
  > - It runs from the `syria-maps-update.timer` systemd timer: the first Friday of the month at 03:00 Damascus
  >   time, so 4 December 2026 was a run day.
  >
  > Checks on the VPS (`ssh syria-vps`; run the script as `sudo -u syriaom`):
  >
  > - **Timer:**
  >   - `systemctl list-timers syria-maps-update.timer` and `systemctl status syria-maps-update.service`: is it
  >     installed and enabled, and when did it last and next run?
  >   - The server's time zone (`timedatectl`).
  >   - Whether the deploy of 4 December, the same day, replaced the unit files or the repo.
  > - **Log:** `journalctl -u syria-maps-update.service --since 2026-11-15`. Look for the exit code. Exit code 3
  >   ("NOT PUBLISHED") means Organic Maps' `types.txt` no longer matches `app-types.txt`: then the map needs an app
  >   built from newer Organic Maps code first, as the README says.
  > - **Upstream:** what Organic Maps has released since (`--dry-run`), and what the server publishes:
  >   - `out/data_version.json` and `out/countries.json`;
  >   - the folders in `out/maps/`;
  >   - what `https://organicmaps.openstreetmap.sy/data_version.json` answers through nginx.
  > - **Files and disk:** ownership and permissions of `maps-pipeline/out` (user `syriaom`), and free disk space.
  >
  > If there is a new version and it is safe (the types match):
  > - publish it;
  > - add the version bundled in the APKs to `pinned-versions.txt` if it is missing;
  > - check a phone or the emulator downloads it.
  >
  > If the types differ, say what changed upstream, and what releasing an app on newer Organic Maps code involves.
  >
  > The app side: users did not get a notice.
  >
  > - **What the app does today:** it checks for new map data at start (`MapManager.nativeCheckForUpdates` in
  >   `MwmActivity`) and only shows a badge on the menu button (`MapButtonsController.updateMenuBadge`).
  > - **Make sure it works:** check, on the emulator with a server version newer than the downloaded map, that the
  >   badge appears and "Update all" downloads it.
  > - **Then add a clearer notice:**
  >   - a short message on the map when a newer Syria map is out, with its date and size and an "Update" button,
  >     shown once per version;
  >   - optionally an Android notification while the app is closed, from the periodic sync work.
  > - **The admin panel:** show the published map version and the date of the last update run, with a warning when
  >   a run failed or did not publish. Send a Telegram message to the admin when a run fails.
  >
  > Record the findings and the fix in `Syria/screenshots/map-update/TESTING.md`, with screenshots in Arabic from
  > the emulator. Add a version history line for the app part.
- [ ] **7. Show users that "Unrestricted" battery use is needed.**

  Prompt:

  > Android often stops or slows apps in the background. Trips then have gaps, live location stops, and the sync
  > waits. Show users clearly that the app needs battery use set to "Unrestricted", and help them set it.
  >
  > What exists:
  > - `BackgroundMode` (`syria/tracking/BackgroundMode.kt`) reads the setting (unrestricted, optimized, restricted)
  >   and opens the right settings screen (`openSettings`).
  > - The recordings page has a battery card coloured by the setting, with a "Fix" button.
  > - The setting goes to the server with every trip start and stop (`tracking_start`, `tracking_stop`).
  > - Organic Maps shows a one-time warning before its own recording (`Utils.showBatteryOptimizationWarningIfNeeded`).
  >
  > Add:
  >
  > - **When it matters:** before the first trip recording, live location or navigation while the setting is not
  >   unrestricted, show a short dialog in Arabic and English:
  >   - why: gaps in the trip, live location stopping;
  >   - a picture of the setting to choose;
  >   - "Open settings" and "Not now".
  >
  >   Ask again at most once a week, and never once it is unrestricted.
  > - **On the map:** a small amber mark on the recording button while the setting is not unrestricted. Tapping it
  >   opens the recordings page at the battery card.
  > - **Where to set it, by phone:** Samsung, Xiaomi, Huawei, Oppo and others have their own extra switches (auto
  >   start, sleeping apps, app launch).
  >   - Add short steps per maker, with a button to their screen when it can be opened.
  >   - Fall back to the app's info screen.
  >   - Use dontkillmyapp.com as the source, and test on what we can.
  > - **After coming back from the settings:** read the setting again and say "Done" when it changed.
  > - **The admin panel:** the share of users and trips by battery setting, and the trips' gaps next to it, so we see
  >   whether the notice helps.
  >
  > Tests:
  >
  > - Unit-test the rules: when to ask, how often, never once unrestricted.
  > - On the emulator in Arabic:
  >   - each setting;
  >   - the dialog before a recording;
  >   - the mark on the map;
  >   - coming back from the settings;
  >   - dark theme and landscape.
  > - Record the steps and results in `Syria/screenshots/battery-notice/TESTING.md`, with screenshots. Add a version
  >   history line in English and Arabic, and a sentence on the website.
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
- [ ] **9. Always show the download percentage on the first start.**

  Prompt:

  > On the first start after installing, the download screen (`DownloadResourcesLegacyActivity`,
  > `activity_download_resources.xml`) shows the welcome card, then the download texts and the percentage
  > (`download_percent`), all inside a scrolling area. The progress bar and the button stay pinned at the bottom.
  >
  > On smaller screens, and with the long Arabic welcome text, the percentage is below the fold: users do not see
  > that the download is moving.
  >
  > - **When the download starts,** by the button or by itself, scroll the page down smoothly so the percentage and
  >   the text above it are in view.
  > - **Keep it in view while the download runs.** If the user scrolls up to read the welcome text, do not pull the
  >   page back down at every percent: only scroll again when they have not touched the page for a few seconds, or
  >   not at all.
  > - **Also show the percentage next to the pinned progress bar** (for example "81%" at its end, or on the button,
  >   «توقيف مؤقت ٨١٪»), so it is always visible whatever the scroll.
  > - **Read the same way in Arabic and English,** right to left. Digits follow the app's language, as elsewhere on
  >   this screen.
  > - **Do not change** the download itself, nor the "Do you want to download Syria?" choice.
  >
  > Tests on the emulator (the light one, `Syria_Lite`, 720×1560) in Arabic and English, from a fresh install:
  > - the page scrolls to the percentage when the download starts;
  > - the percentage stays visible to the end;
  > - scrolling up during the download is respected;
  > - pause and resume;
  > - landscape;
  > - a tall screen where nothing needs scrolling.
  >
  > Record them in `Syria/screenshots/download-progress/TESTING.md`, with screenshots. Add a version history line in
  > English and Arabic.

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
