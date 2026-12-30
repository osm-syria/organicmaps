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
  > Results outside Syria:
  >
  > - **A red flag on every result outside Syria:** a red badge with a flag icon and «خارج سوريا» / "Outside Syria"
  >   on the result row, a red pin on the map, and the same badge on the place page it opens. Users must not think a
  >   town of the same name in Lebanon, Turkey or Iraq is the one in Syria.
  > - **Inside or outside:** check the point against the app's Syria border (`MapManager.nativeFindCountry`, which
  >   reads `data/packed_polygons.bin`, Syria only: it gives `Syria` inside and nothing outside). Do it once per
  >   result, off the main thread, and cache it, so typing stays smooth.
  > - **Where they come from:** only the World map covers other countries (cities, countries, seas), but also
  >   coordinates, shared links and the user's saved places can be outside. All of them get the flag.
  > - **Order:** results in Syria come first; results outside follow, under a small heading «خارج سوريا».
  > - **Near the border:** check places right on the border (the Lebanese and Turkish borders, Al-Tanf, the
  >   Golan) follow the app's map border, and show the user the border cases before deciding anything there.
  > - Light and dark theme: the red must stay readable on both, and the flag must not rely on colour alone (icon and
  >   text).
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
  >   - results outside Syria: a city name that exists in a neighbouring country too, a capital such as «بيروت»,
  >     coordinates and a shared link outside Syria, a saved place abroad, and places right on the border;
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
- [ ] **10. One clear "Directions" button on a selected place.**

  Prompt:

  > When a place is selected, its page shows "Route from" («الطريق من هنا») and "Route to" («الطريق إلى») side by
  > side with the bookmark button. Users on the ground do not see which one to tap: almost everyone wants to go *to*
  > the place, from where they are.
  >
  > Redesign the buttons of the place page on Android (`PlacePageController` builds the list,
  > `PlacePageButtons` / `PlacePageButtonFactory` draw it):
  >
  > - **Remove "Route from"** from the place page, for places, bookmarks and tracks.
  > - **Rename "Route to" to "Directions"** («الاتجاهات»), and make it the main button: first in reading order, filled
  >   with the app's colour, wider than the others, as in Google Maps. Use our own string in `strings_syria.xml`,
  >   not the Organic Maps one.
  > - **"Directions" starts from my location** and builds the route at once, as "Route to" does now. When the location
  >   is unknown or off, open the route planner with this place as the destination and the start empty, with a
  >   clear hint to choose a start («اختر نقطة الانطلاق»): that is where "Route from" lives now.
  > - **Choosing another start stays possible** in the route planner: tapping the start field lets the user pick a
  >   place on the map or from search. Check this works without the place page's "Route from".
  > - **While a route is being planned,** keep what the planner needs: "Add stop", and filling an empty start or end
  >   (`isWaitingStopPick`, `ROUTE_APPEND`, `ROUTE_REPLACE`). Only the plain "Route from" goes.
  > - **The other buttons** (save to my places, share, more) stay, smaller and after "Directions".
  > - **Android Auto** keeps its own screens: do not change them.
  > - Update the unit tests of `PlacePageButtons` (`isPrimary`, `addTrackButtons`) and add one for the new order.
  >
  > Tests on the emulator (`Syria_Lite`) in Arabic, then English, light and dark, portrait and landscape:
  > - a place from the map, a search result, a bookmark, a track;
  > - "Directions" with location on (route built from my location) and off (planner opens, asks for a start);
  > - changing the start in the planner;
  > - "Add stop" while a route is shown.
  >
  > Record them in `Syria/screenshots/directions-button/TESTING.md`, with before and after screenshots. Add a version
  > history line in English and Arabic.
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
  > - **Battery setting:** "Unrestricted" or not (links with item 7).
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
  > - Settings; the battery setting (item 7); the notifications setting.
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
