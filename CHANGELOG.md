# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed
- **Charge details stopped syncing when a drive had no data** — a drive Teslamate keeps without any recorded positions failed to sync every time, and since charges only synced after every drive had, no charge detail came in after that. Charges added since then were shown as AC in trips, and road trips through DC chargers weren't detected. Such drives are now recorded as empty and the charge sync runs regardless, so the backlog catches up on the next sync. Until a charge is synced, the trip screens now guess AC or DC from its average power, the way the charges list already does.
- **A server error no longer looks like "no charges"** — when TeslamateAPI can't read even one charge (or drive) in the requested period, it fails the whole request, but it says so in a way the app took for an empty result. The charges list then showed zero sessions for Last year or All time, and worse, the background sync stored nothing and recorded the sync as successful, so Stats for Nerds lost whole years of charges and trips showed no charging stops. The app now treats that answer as the error it is. The charges and drives lists say that TeslaMateApi rejected the period, then narrow it down and name the days of the entries it can't read (up to five at once, so several hand-entered charges don't have to be found one fix at a time), along with the kinds of values that are usually missing, so you know exactly what to fix in TeslaMate (hand-entered charges with no range or temperature are a known cause). Opening a charge or drive that TeslaMateApi can't read now explains that too, instead of a bare "No charge detail returned". The sync stops and retries instead of saving an empty result. The entry itself still has to be repaired in TeslaMate ([#385](https://github.com/vide/matedroid/issues/385), [#368](https://github.com/vide/matedroid/issues/368)).

## [1.12.0] - 2026-10-08

Back up what only your phone knows and restore it anywhere, follow a drive to its destination from the notification shade and the dashboard map, and two screens rebuilt around one idea each: Battery Health as a battery cell and Stats for Nerds as a trophy room.

### Added
- **Backup and restore** — the trips you merged yourself, the sentry alerts and your settings exist nowhere but your phone; Teslamate keeps no record of them. **Settings → Backup** writes them to a file and hands it to the share sheet, so it goes wherever you send it — Drive, a chat, a cable — and MateDroid never keeps a copy. Tick which cars and which parts go in: sentry alerts and saved place names are included by default, trip maps and the full drive history are not. Your API token and server password never go into the file. Restoring shows you what is inside — which cars, by name and VIN, and how much of it belongs to each — before anything changes, and you choose whether to add it to what is already there or replace it. There is a **Restore a backup** button on the first setup screen too, for a phone fresh out of the box.
- **A notification follows the drive to a destination** — set a destination in the car and a notification appears with the name of the place, how long is left, the time you are due to arrive and the distance and battery level you will arrive with. Expand it for a map showing the car, the destination and the line between them. It updates itself as the car drives and clears when the route ends. It lives on its own **Navigation** notification channel, so it can be silenced from Android's settings without touching the charging, sentry or tyre-pressure notifications.
- **The dashboard map shows where the car is going** — when a destination is set in the car, a banner across the top of the location card names it and counts down the time left, with the minutes traffic is costing called out in amber next to it. The chips below swap from elevation and coordinates to the distance still to drive, the clock time you are due to arrive, and the battery level you will arrive with. The card goes back to showing only the current position as soon as the route ends.

### Changed
- **Battery Health is drawn as a battery cell** — one page, one picture: the outline is the pack when new, the fill is what is usable now with the health printed into it, and the hatched sliver on top is what was lost, with its percentage ("−12,0 %"), so the health figure and the loss read as one sum. Capacity and range hang off it on leader lines, each figure shown once; the slide-up detail view is gone. Below it, the Right now card shows the charge level, limit and plug state with the estimated, rated and ideal range. "Health" is now translated as health in every language: Salute, Salud, Salut, Batteriegesundheit, where some screens said "status" before.
- **The sync notification shows how far it has got** — a progress bar and real numbers ("Drives: 220 of 8,086") instead of one unchanging line, so a first sync that takes hours no longer looks stuck. MateDroid also asks for notification permission when it first opens, rather than waiting for the second launch.
- **The demo offer on the setup screen is quieter**, and steps aside once there is a server to connect to.
- **Stats for Nerds is now a trophy room** — three headline cards for your top speed, your biggest day on the road and your biggest charge, an engraved plaque with the driving and charging totals the dashboard doesn't already show (and the AC/DC split of your charging), then every other record on a shelf for its category, each with its real date and the route or place behind it, a tap away from the drive, charge or day. The separate temperature card is gone: the cabin extremes are now records on the Weather shelf.

### Fixed
- **The rated efficiency on Battery Health was shown ten times too small** (14.7 Wh/km instead of 147).

## [1.12.0-beta3] - 2026-10-05

### Changed
- **The Battery Health cell shows the share that was lost** — the hatched sliver on top now carries its percentage ("−12,0 %"), so the health figure and the loss read as one sum. Today's charge is no longer drawn inside the cell; it is in the Right now card below. "Health" is now translated as health in every language: Salute, Salud, Salut, Batteriegesundheit, where some screens said "status" before.

## [1.12.0-beta2] - 2026-10-05

### Fixed
- **The sync notification no longer gets stuck.** A sync that Android ran in the background without a foreground service still posted its progress, and nothing ever took it down again, so a "MateDroid Sync — Charges: 0 of 1" notification sat in the shade for good. It now only appears while a sync is really running, and the leftover one clears itself at the next sync.

## [1.12.0-beta1] - 2026-10-05

### Added
- **Backup and restore** — the trips you merged yourself, the sentry alerts and your settings exist nowhere but your phone; Teslamate keeps no record of them. **Settings → Backup** writes them to a file and hands it to the share sheet, so it goes wherever you send it — Drive, a chat, a cable — and MateDroid never keeps a copy. Tick which cars and which parts go in: sentry alerts and saved place names are included by default, trip maps and the full drive history are not. Your API token and server password never go into the file. Restoring shows you what is inside — which cars, by name and VIN, and how much of it belongs to each — before anything changes, and you choose whether to add it to what is already there or replace it. There is a **Restore a backup** button on the first setup screen too, for a phone fresh out of the box.
- **A notification follows the drive to a destination** — set a destination in the car and a notification appears with the name of the place, how long is left, the time you are due to arrive and the distance and battery level you will arrive with. Expand it for a map showing the car, the destination and the line between them. It updates itself as the car drives and clears when the route ends. It lives on its own **Navigation** notification channel, so it can be silenced from Android's settings without touching the charging, sentry or tyre-pressure notifications.
- **The dashboard map shows where the car is going** — when a destination is set in the car, a banner across the top of the location card names it and counts down the time left, with the minutes traffic is costing called out in amber next to it. The chips below swap from elevation and coordinates to the distance still to drive, the clock time you are due to arrive, and the battery level you will arrive with. The card goes back to showing only the current position as soon as the route ends.

### Changed
- **Battery Health is drawn as a battery cell** — one page, one picture: the outline is the pack when new, the fill is what is usable now with the health printed into it, the hatched sliver on top is what was lost, and a line inside the fill marks today's charge. Capacity and range hang off it on leader lines, each figure shown once; the slide-up detail view is gone. Below it, the charge level, limit and plug state with the estimated, rated and ideal range. The rated efficiency was also shown ten times too small (14.7 Wh/km instead of 147).
- **The sync notification shows how far it has got** — a progress bar and real numbers ("Drives: 220 of 8,086") instead of one unchanging line, so a first sync that takes hours no longer looks stuck. MateDroid also asks for notification permission when it first opens, rather than waiting for the second launch.
- **The demo offer on the setup screen is quieter**, and steps aside once there is a server to connect to.
- **Stats for Nerds is now a trophy room** — three headline cards for your top speed, your biggest day on the road and your biggest charge, an engraved plaque with the driving and charging totals the dashboard doesn't already show (and the AC/DC split of your charging), then every other record on a shelf for its category, each with its real date and the route or place behind it, a tap away from the drive, charge or day. The separate temperature card is gone: the cabin extremes are now records on the Weather shelf.

### Fixed
- **The trips list says when it is waiting for drives.** Trips are drawn from the drives they point at, so ones restored from a backup stay invisible until those have downloaded — the list said "no trips" instead of saying so.
- **Going back after restoring a backup no longer lands on an empty setup screen.**

## [1.11.3] - 2026-09-19

### Fixed
- **Tracking a charge uses much less battery** — three leaks, all hit by the most common way of following a charge: tapping the charging notification and pocketing the phone. The dashboard's 5-second status refresh kept running in the background for as long as the app stayed open, because opening the app straight onto the live charge screen skipped past the dashboard before its "stop when off screen" hook had anything to stop; it now polls only while the dashboard is actually on screen. The live charge screen itself also kept polling with the phone locked, downloading the whole session's data every 30 seconds for the entire charge on top of the notification's own updates; it now stops while off screen and resumes when you come back, and its fast 4-second "charge starting" poll gives up after two minutes instead of running indefinitely. Finally, the check for whether your TeslaMate has the live-charge endpoint was repeated on every poll whenever the server answered anything other than a clean yes or no (a proxy error or a timeout, for instance); a failed check is now remembered for five minutes, and any successful live-charge fetch counts as a yes.

### Changed
- **Background checks are lighter when nothing is happening** — the 30-second charging/sentry check now waits the idle five minutes while the charging notification's own monitor is running (it was firing every 30 seconds just to find it had nothing to do), backs off progressively to five minutes while the server can't be reached instead of retrying every 30 seconds for hours (a LAN-only server seen from mobile data, a VPN that is down), and is no longer reset to the 30-second cadence every time Android restarts the app process for a widget refresh or another background job. The launch data sync and the immediate notification check now happen only when you actually open the app, not on every process start; saving the connection settings also runs a check right away, so the charging notification no longer waits up to 15 minutes after first setup.

## [1.11.2] - 2026-09-09

### Changed
- **Re-released under a new version code, with no changes to the app itself.** The 1.11.1 build never reached Google Play — its upload was blocked before publication — so this is the version that carries demo mode to Play Store users. If you already have 1.11.1 from F-Droid or GitHub, there is nothing new here.

## [1.11.1] - 2026-08-30

### Added
- **Demo mode** — a **Try the demo** button on the first setup screen fills the app with a year of realistic sample data from a demonstration car, so you can see what MateDroid does before deciding whether to set up Teslamate. Drives, charges, a live charging session, statistics, battery health and three countries visited, all of it working exactly as it would against your own server. A **Demo** badge next to the car name means sample data is never mistaken for your own, and you can leave the demo at any time from Settings → Connection.

## [1.11.0] - 2026-08-24

### Added
- **Choose what "cost per kWh" means** (#257) (Settings → Display → Costs) — per-kWh figures were always the cost divided by the energy that ended up in the battery, which includes charging losses in the price and so reads higher than the tariff you actually pay. You can now base them on the energy drawn from the charger instead, matching TeslaMate's own numbers and your electricity bill. The default is unchanged (energy added — the effective price of the energy you drive on), every per-kWh label now says which basis it uses, and the charge detail screen simply shows both.
- **"Since last charge" on the dashboard** (#339) — the position card now swipes: the second page shows the energy consumed since the last charge that actually added something, with distance, average consumption and battery percentage used, mirroring the car's own trip meter. Handy for judging whether one night of home charging will be enough. Tapping it opens the Drives list; brief plug-ins that added no energy don't reset the count.
- **The connection timeout is now configurable** (#230) (Settings → Connection → Network) — the app gave a connection one second to be established, TLS handshake included, which is not enough when the server sits behind a slow HTTPS tunnel: a Tailscale Funnel handshake alone takes about two seconds, so the app silently failed to load anything. The default is now "Automatic": one second when you have a secondary server configured, so failover stays as quick as before, and five seconds when there is only one server to wait for. A fixed value of up to 15 seconds can be picked instead.
- **The charge warning levels are now configurable, and can be turned off** (#310) (Settings → Display) — the warning triangle next to the battery percentage used to appear above a fixed 90%, and the percentage turned red below a fixed 20%. Both are now yours to pick, or set to "Never": cars with an LFP battery (Standard Range Model 3/Y) are meant to be charged to 100%, so the high warning never applied to them, and how low is "low" depends on the car and how you drive it. The low level also applies to the widget (amber still covers the 20 points just above it). Tapping the high-charge warning now says where to change it.
- **The "short drives / charges" thresholds are now configurable** (Settings → Display) — pick the minimum drive duration, minimum drive distance and minimum charge energy that count as worth listing, instead of the previously fixed 1 min / 1 km / 0.1 kWh. Each can also be set to "no minimum". As before, hidden entries are still counted in every total, average and statistic, so changing a threshold only affects what the lists show — no resync needed.

### Changed
- **Settings are now split into sections** — instead of one long scrolling page, Settings opens a list of categories (Connection, Display, Notifications, Data & sync, About) that each open their own page. The new Notifications page links straight to Android's per-channel settings for charging, sentry and tire-pressure alerts, and the first-run setup now shows only the connection form. Connection settings still have an explicit Save; everything else applies as soon as you change it.
- **Connection settings are no longer hidden behind "Advanced network settings"** — the secondary server URL, API token, HTTP Basic Auth and certificate options are now laid out in plain view under Server, Authentication and Security headings. If you use MyTeslaMate, the Basic Auth fields you need are visible as soon as you open the page.
- **Drive elevation is clearer: "Gain"/"Loss" are now "Climb"/"Descent", plus a new "Net"** (#338) — the old "Gain" was the total climbing done over the drive, so it stayed positive even on a downhill drive and read like "you ended this much higher". The Elevation card now also shows Net, the plain difference between where the drive ended and where it started, so a downhill drive reads Climb +120 m / Net -107 m at a glance. The elevation tile at the top now shows both directions at once (↑120 ↓227 m) instead of the climb alone.
- **Drives with incomplete elevation now say so** (#338) — the car only records elevation while it's being polled, so a drive can lose it partway (bad reception, for instance) and end up with elevation for a fraction of the route. Those figures used to be shown as if they covered the whole drive; now a warning icon sits next to the elevation tile, the Elevation card and the profile chart, and tapping it explains what happened and how much of the drive was actually recorded.

### Fixed
- **Drive climb and descent are no longer inflated by GPS noise** (#338) — the car logs a position roughly three times a second with elevation rounded to the metre, and every metre of jitter was being counted as real climbing, overstating it by 20% or more on a long drive. Sustained changes of at least 5 m now count, smaller wobbles don't. Existing drives are recalculated on the next sync.
- **Elevation now respects the miles/imperial setting on the drive detail screen** — the elevation figures and the profile chart were always printed in metres, even for users on miles who see feet everywhere else.
- **The elevation profile chart is no longer stretched out of shape** (#338) — points where the car didn't record an elevation were dropped from the curve but still counted on the time axis, so the profile was squeezed and every point sat at the wrong time. It now lines up with the speed, power and battery charts.

## [1.10.1] - 2026-08-12

A maintenance release: the app is noticeably faster and lighter on battery, syncs incrementally instead of re-downloading everything, and a long list of unit-system bugs that gave miles/imperial users wrong numbers is fixed.

### Changed
- **Snappier throughout** — smoother list scrolling, lighter chart rendering, the Stats and Trips screens do their heavy work off the UI thread, and the dashboard stops polling for status while it's off screen (less background battery use). No change to how anything looks.
- **Smoother charts and screens (second pass)** — dragging the crosshair on charge/drive charts no longer recomputes the whole screen per frame, chart drawing stops allocating per frame, the dashboard car image and its charging glow render off the UI thread (no more hiccup when swiping between cars), detail screens fetch their data truly in parallel, and the Stats auto-refresh pauses while the app is in the background.
- **Chart labels now respect the system font size** — axis and tooltip text in the native charts was sized in raw pixels; it now scales with display density and the accessibility font setting.
- **Faster widget, Stats and "Where was I"** — the widget renders its background before drawing (and resizing it no longer hits the network), the deep statistics load in parallel instead of ~30 sequential queries, "Where was I" fetches one drive instead of every drive of the day, and weather along a route is fetched in parallel and cached (reopening a drive no longer refetches it).
- **Large cost totals now use a thousands separator** (e.g. "1,234.56") consistently across the stats, mileage and trip screens, matching how distances and energy are already shown.

### Changed (battery & background work)
- **Background polling now backs off when nothing is happening** — the 30-second charging/sentry check drops to every 5 minutes while the car is parked, unplugged, and not sentry-armed, and stops entirely when no server is configured. Driving, plugged-in, sentry-armed and charging cars keep the 30-second cadence, so a fast-charge stop mid-trip is still picked up promptly.
- **The widget updater stops itself when no widgets are on the launcher** instead of polling forever.
- **Location lookups back off when the geocoding service is unreachable** instead of retrying the whole queue at full speed on every sync.
- **Location identification (geocoding) is much lighter** — cached lookups are applied with indexed batch updates instead of one full-table scan per location cluster after every sync, the work queue is checked in one read instead of one query per location, and all OpenStreetMap requests (including the sentry-history and widget address lookups) now share the 1-request-per-second limit their usage policy requires.
- **The location-identification progress bar no longer goes backwards** — already-queued work was re-counted into the total on every sync, and with two cars the counters mixed both cars' totals.
- **Country boundaries and address lookups no longer accumulate unbounded memory** — in-memory caches are now size-capped.
- **A sync with failed drive/charge details now reports the failure and retries them** instead of pretending everything synced.
- **Syncs are now incremental** — instead of re-downloading the entire drive/charge history on every sync (a multi-MB download for long histories), only entries since the last sync are fetched, with a 7-day overlap and a weekly full refresh to pick up edits to older entries (e.g. charge costs added later).

### Fixed
- **Efficiency and speed figures are correct again for miles/imperial users** — the lifetime and yearly efficiency on the Mileage screen and the speed-profile chart on the drive detail screen were applying a km→miles conversion to values the API had already converted, so imperial users saw numbers around 40% too low. The values are now shown as returned.
- **Drive comparison curves are correct again for miles/imperial users** — the compare-drives overlay was applying a km→miles conversion to speeds the API had already converted (curves plotted ~40% low), and its energy estimate mixed km distances with mph speeds, skewing the consumption ranking.
- **Distances in the trip editing sheets now respect the unit setting** — the add-leg, create-trip and merge-trip sheets showed a hardcoded "km" label on values that are miles for imperial users.
- **"Where was I" shows the temperature in °F for imperial users** instead of always °C.
- **Charge charts now classify AC vs DC the same way as the list** — recent DC charges whose details hadn't synced yet were counted in the AC segment of the energy/cost/count charts while showing a DC badge in the list.
- **Trip detection and the short-drive filter now behave the same for miles/imperial users** — the "at least 300 km" road-trip rule and the "under 1 km" short-drive rule were being read as 300 mi / 1 mi; the thresholds are now scaled to the unit system.
- **With two cars, the charging notification no longer flickers** — the background check stopped the shared monitor whenever *any* car was idle, so the other car's charging notification was killed and recreated every 30 seconds.
- **Editing trips (merge, add or remove legs) is now crash-safe** — the database writes happen atomically, so an interruption mid-edit can no longer leave a merged trip coexisting with its originals.
- **A brief network hiccup no longer disables the live charging view for the rest of the session** — only a definitive "endpoint not available" answer from the server is remembered; transient errors are retried.
- **Configuring both HTTP basic auth and an API token no longer sends two Authorization headers** (which some reverse proxies reject) — the API token takes precedence.
- **A missed database migration can no longer silently wipe synced data in release builds** — that recovery path is now debug-only.
- **The widget no longer keeps a stale colour or car model** if the server stops reporting a field.
- **The regions map frames correctly in the Americas and the southern hemisphere** — the initial zoom stretched to the equator/Greenwich meridian for all-negative coordinates.
- **Viewing a chart fullscreen no longer locks the whole app to portrait afterwards** — the previous orientation setting is restored on exit.
- **The system back button now closes the year/month/day overlays on the Mileage screen and the Battery detail overlay** instead of leaving the screen entirely.
- **Maps no longer leak background tile-loader threads** — every embedded map now releases its resources when its screen closes.
- **The dashboard map now follows the car while driving** instead of staying centered on where the car was when the dashboard opened.
- **The dashboard map dot now marks the car's exact position** — the dot is drawn in the upper third of the card (clear of the place name) but the map was centered on the car at the middle, so the dot appeared a few tens of meters north of reality (typically just off the road). The map's rendered center now shifts to the dot's position.
- **Every remaining hardcoded English (and one Spanish) label is now translated** — settings validation and sync errors, the charges location-filter chip, the trip cost donut, the trip energy-flow labels, the merge-trip sheet, "N/A" placeholders on the Stats screen, and the "Where was I" speed/power labels are now proper string resources in all six languages.

## [1.10.0] - 2026-07-01

Compare drives and charges against your own history, a trip-detail screen that puts the map and its key numbers front and centre, and redesigned charge & drive detail screens.

### Added
- **Compare similar charges and drives** — the charge and drive detail screens now show a "Compare" card. For a DC charge it overlays the power-vs-SoC curves of other fast-charging sessions in the same area with a re-sortable leaderboard (peak / time / price); for a drive it overlays the speed-vs-distance curves of other runs of the same route, ranked by efficiency.
- **Percentage stats in the comparison screens** — a verdict line summarises how this run compares ("8% better than average", rank, and gap to your best), each leaderboard row shows a coloured +/- delta versus your run, and DC charge comparisons add a per-kWh cost line when every charge has a price set.
- **Trip vitals on the map** — the trip detail map is now a full-height hero showing the trip's distance, average consumption (Wh/km) and charging cost per 100 km in a bar across the bottom, so the figures you compare trips by are front and centre. Tap the expand button to view the map full screen; drag with two fingers to pan it.
- **Edit a charge's cost from its detail screen** — the Cost section now shows an external-link icon and the whole card opens TeslaMate's cost editor (previously possible only from the charges list). It appears even for free/uncosted charges so you can add a cost.
- **Tap a drive or charge in the trip timeline to open its detail** — selecting a segment now shows a chevron on its info row; tapping it jumps straight to that drive's or charge's detail screen.

### Changed
- **Redesigned the charge detail screen** — a compact hero (energy added and peak power in the car's accent colour) with quick stat tiles and the power curve up front, while the detailed stats and the battery, temperature and AC charts now live behind a "More details" toggle.
- **Redesigned the drive detail screen** to match — a compact hero (distance in the accent colour, an efficiency tile, and labelled avg-speed / battery / duration figures) with the speed profile up front, while the detailed stats and the power, battery and elevation charts move behind a "More details" toggle.
- **The Trips list now shows the year on each trip's date chip**, not just day and month.
- **"Short" drives are now those under 1 km** (was 0.1 km), so brief repositioning hops stop cluttering the lists and trip timelines when "Show short drives / charges" is off. Charges are unchanged (0.1 kWh or less).
- **The trip timeline gives brief legs an honest sliver** instead of a fixed minimum block, so a quick 1 km hop no longer looks nearly as wide as a long highway leg.
- **Time spent driving and charging now headline the trip timeline** as bold accent stat tiles, with the overall total as a quiet caption beneath.

### Fixed
- **The empty-Trips hint on the dashboard now describes road-trip detection accurately** — it no longer implies distance alone qualifies; a road-trip needs multiple drives linked by a DC fast-charge (#314).
- **Recent DC charges no longer show as AC in the charges list** — until a charge's details are synced, its type is now inferred from average power instead of defaulting to AC, so a fast charge isn't mislabeled while it waits to be processed (#313).
- **Drives and charges in a merged-and-renamed trip now show the trip's current name** on their detail screen, instead of the original auto-generated "city → city" name.
- **Short drives and charges now stay hidden on the Trips screens too** — when "Show short drives / charges" is off (the default), short legs no longer clutter the trip timeline strips, the trip detail timeline, or the leg list. The setting is now honoured everywhere drives and charges are listed.

## [1.10.0-beta2] - 2026-07-01

### Added
- **Trip vitals on the map** — the trip detail map is now a full-height hero showing the trip's distance, average consumption (Wh/km) and charging cost per 100 km in a bar across the bottom, so the figures you compare trips by are front and centre (previously they were only in the energy-flow and cost cards further down). Tap the expand button to view the map full screen; drag with two fingers to pan it.

## [1.10.0-beta1] - 2026-07-01

### Added
- **Percentage stats in the comparison screens** — a verdict line summarises how this run compares ("8% better than average", rank, and gap to your best), each leaderboard row shows a coloured +/- delta versus your run, and DC charge comparisons add a per-kWh cost line when every charge has a price set.
- **Compare similar charges and drives** — the charge and drive detail screens now show a "Compare" card. For a DC charge it overlays the power-vs-SoC curves of other fast-charging sessions in the same area with a re-sortable leaderboard (peak / time / price); for a drive it overlays the speed-vs-distance curves of other runs of the same route, ranked by efficiency.
- **Edit a charge's cost from its detail screen** — the Cost section now shows an external-link icon and the whole card opens TeslaMate's cost editor (previously possible only from the charges list). It appears even for free/uncosted charges so you can add a cost.
- **Tap a drive or charge in the trip timeline to open its detail** — selecting a segment now shows a chevron on its info row; tapping it jumps straight to that drive's or charge's detail screen.

### Changed
- **Redesigned the charge detail screen** — a compact hero (energy added and peak power in the car's accent colour) with quick stat tiles and the power curve up front, while the detailed stats and the battery, temperature and AC charts now live behind a "More details" toggle.
- **Redesigned the drive detail screen** to match — a compact hero (distance in the accent colour, an efficiency tile, and labelled avg-speed / battery / duration figures) with the speed profile up front, while the detailed stats and the power, battery and elevation charts move behind a "More details" toggle.
- **The Trips list now shows the year on each trip's date chip**, not just day and month.
- **"Short" drives are now those under 1 km** (was 0.1 km), so brief repositioning hops stop cluttering the lists and trip timelines when "Show short drives / charges" is off. Charges are unchanged (0.1 kWh or less).
- **The trip timeline gives brief legs an honest sliver** instead of a fixed minimum block, so a quick 1 km hop no longer looks nearly as wide as a long highway leg.
- **Time spent driving and charging now headline the trip timeline** as bold accent stat tiles, with the overall total as a quiet caption beneath.

### Fixed
- **The empty-Trips hint on the dashboard now describes road-trip detection accurately** — it no longer implies distance alone qualifies; a road-trip needs multiple drives linked by a DC fast-charge (#314).
- **Recent DC charges no longer show as AC in the charges list** — until a charge's details are synced, its type is now inferred from average power instead of defaulting to AC, so a fast charge isn't mislabeled while it waits to be processed (#313).
- **Drives and charges in a merged-and-renamed trip now show the trip's current name** on their detail screen, instead of the original auto-generated "city → city" name.
- **Short drives and charges now stay hidden on the Trips screens too** — when "Show short drives / charges" is off (the default), short legs no longer clutter the trip timeline strips, the trip detail timeline, or the leg list. The setting is now honoured everywhere drives and charges are listed.

## [1.9.0] - 2026-06-11

A reorganized dashboard with a new top-right menu, manual trip creation, an immersive Location map, plus live-charge reliability and security hardening.

### Added
- **Menu in the top-right**: the dashboard's lone Settings gear is now a menu with Stats for nerds, Battery health, Where was I?, Sentry events and Settings.
- **Create a trip by hand**: a + button on the Trips list lets you build a road-trip manually — pick the day, then choose the drives and charges that belong to it (handy when auto-detection misses one).

### Changed
- **Redesigned the bottom Activity card**: Trips now headlines the card as a tall tile with the trip count and a peek at your latest road-trip; Mileage and Charges sit alongside it, with Drives and Software below. "Where was I?" moved out of the Location card into the new menu.
- **Redesigned the Location card** into an immersive, full-bleed map (muted to match light/dark theme) with the place name and details over it; tap anywhere to open it in your maps app.
- **Tyre pressure moved into its own card** with a cleaner 2×2 grid — one tile per wheel with its pressure and an OK/low status dot.
- **The empty Trips screen now explains itself**: when no road-trips have been detected, it lists how one is auto-generated (2+ drives in a row, linked by a DC fast-charge stop, totalling 300 km or more).
- **The "Add leg" buttons on the trip detail and new-trip screens now say "Add leg or charge"** in every language — the old wording didn't make it obvious that charges can be added too. The button labels shrink automatically if the translation needs more room.
- **The home-screen widget re-renders its background image only when the car's appearance or charging state changes**, instead of on every update — less memory churn and battery use, especially while charging.

### Fixed
- **Scroll thumb no longer jumps to the end** on the Trips, Drives and Charges lists — it now tracks the real scroll position the whole way down (the old mapping capped it near 80% and snapped to the bottom), and on the Trips list it stays clear of the new + button.
- **Software updates list showed each version's "days installed" off by one** — a version displayed the duration that actually belonged to the previous one. Each version now shows how long it was installed before the next update.
- **Opening the live charge view right after plugging in no longer takes forever**: while TeslaMate hasn't published the new charge yet, the screen now shows a "charge starting" indicator and checks every few seconds instead of silently giving up — the live view appears as soon as the data exists.
- **A momentary connection problem no longer closes the live charge view** — it shows an error and keeps retrying instead of pretending the car stopped charging.
- **The voltage & current graph tooltip now shows the values again** — on charges longer than ~12 minutes it only showed the time (and near the start of the chart it could show values from the wrong moment).

### Security
- **Server credentials are no longer included in Android backups**: the API token and HTTP Basic Auth password are excluded from Google cloud backups and device-to-device transfers.
- **The debug endpoint-switching receiver no longer exists in release builds** — it was already inert there, but is now only declared in debug builds.
- **The Authorization header is redacted from debug HTTP logs.**

## [1.9.0-beta2] - 2026-06-10

### Changed
- **The "Add leg" buttons on the trip detail and new-trip screens now say "Add leg or charge"** in every language — the old wording didn't make it obvious that charges can be added too. The button labels shrink automatically if the translation needs more room.
- **The home-screen widget re-renders its background image only when the car's appearance or charging state changes**, instead of on every update — less memory churn and battery use, especially while charging.

### Security
- **Server credentials are no longer included in Android backups**: the API token and HTTP Basic Auth password are excluded from Google cloud backups and device-to-device transfers.
- **The debug endpoint-switching receiver no longer exists in release builds** — it was already inert there, but is now only declared in debug builds.
- **The Authorization header is redacted from debug HTTP logs.**

## [1.9.0-beta1] - 2026-06-09

### Added
- **Menu in the top-right**: the dashboard's lone Settings gear is now a menu with Stats for nerds, Battery health, Where was I?, Sentry events and Settings.
- **Create a trip by hand**: a + button on the Trips list lets you build a road-trip manually — pick the day, then choose the drives and charges that belong to it (handy when auto-detection misses one).

### Changed
- **Redesigned the bottom Activity card**: Trips now headlines the card as a tall tile with the trip count and a peek at your latest road-trip; Mileage and Charges sit alongside it, with Drives and Software below. "Where was I?" moved out of the Location card into the new menu.
- **Redesigned the Location card** into an immersive, full-bleed map (muted to match light/dark theme) with the place name and details over it; tap anywhere to open it in your maps app.
- **Tyre pressure moved into its own card** with a cleaner 2×2 grid — one tile per wheel with its pressure and an OK/low status dot.
- **The empty Trips screen now explains itself**: when no road-trips have been detected, it lists how one is auto-generated (2+ drives in a row, linked by a DC fast-charge stop, totalling 300 km or more).

### Fixed
- **Scroll thumb no longer jumps to the end** on the Trips, Drives and Charges lists — it now tracks the real scroll position the whole way down (the old mapping capped it near 80% and snapped to the bottom), and on the Trips list it stays clear of the new + button.
- **Software updates list showed each version's "days installed" off by one** — a version displayed the duration that actually belonged to the previous one. Each version now shows how long it was installed before the next update.

## [1.8.1] - 2026-06-07

### Fixed
- **Trip total duration no longer wraps onto multiple lines** under the timeline on the trip detail screen, regardless of screen size or the device's font-size setting.

## [1.8.0] - 2026-06-06

German language support, a redesigned "Where was I?" screen, and a round of localization and reliability fixes.

### Added
- **German translation (Deutsch)**: the app is now fully available in German.

### Changed
- **"Where was I?" redesign**: the Location and State cards are merged into a single "what + where" card with a state-aware headline ("Heading to Home" / "Charging at..." / "Parked at..."). The map is fully interactive (single-finger drag to pan, pinch to zoom) and a new "Open in Maps" button opens the spot in your maps app.

### Fixed
- **Locale-aware dates, times and durations**: these now follow your device language instead of fixed English/numeric patterns (e.g. durations read "10小时48分钟" in Chinese), and clock times honor your system's 12/24-hour setting.
- **"Drives" and "Trips" no longer share the same word** in Spanish, Catalan, Italian and Chinese, where both used to translate identically. Drives now use a distinct term (es "Trayectos", ca "Trajectes", it "Tragitti", zh "行程").
- **Maps stopped fighting the page scroll**: dragging the map on the trip, drive and charge detail screens now pans/zooms the map instead of scrolling the page.
- **Black Diamond Black cars showed as white**: the "DiamondBlack" paint wasn't recognized and fell back to white. It now renders correctly.
- **Stuck on a car that can't load**: if the selected car's data failed to load (e.g. a car removed from your account that TeslaMate still lists), the dashboard got stuck with no way out. The car selector now stays available so you can switch to a working car.
- **Trips list shows energy consumed, not energy charged.**
- **"Today" filter now respects your timezone** instead of using UTC, so it shows the right day's drives and charges.

## [1.8.0-beta3] - 2026-06-06

### Fixed
- **Long navigation labels no longer wrap on the dashboard**: localized words like the Spanish "Trayectos" or Catalan "Trajectes" overflowed the Drives/Charges/Trips buttons onto a second line. The label now shrinks slightly to stay on one line; labels that already fit are unchanged.

## [1.8.0-beta2] - 2026-06-06

### Added
- **German translation** — the app is now fully available in German (Deutsch). Thanks to @herrfrei for the contribution.

### Fixed
- **Stuck on a car whose data can't load**: if the selected car's status failed to load (e.g. a car removed from your Tesla account that TeslaMate still lists), the dashboard got stuck and the car selector disappeared, so you couldn't switch to a working car. The car selector now stays visible with an inline error + Retry, and switching cars clears the error (#272).
- **Black Juniper Model Y (and Highland Model 3) showed a white car**: the "Diamond Black" paint is reported by TeslaMate as `DiamondBlack`, which wasn't recognized, so the car image fell back to white. It now renders in black.
- **"Drives" and "Trips" no longer share the same word** in Spanish, Catalan, Italian, and Chinese, where both were translated identically (e.g. both "Viajes") — making the navigation and stats ambiguous now that Trips exist. Drives now use a distinct term (es "Trayectos", ca "Trajectes", it "Tragitti", zh "行程") while Trips keep the journey word.

## [1.8.0-beta1] - 2026-05-31

### Changed
- **"Where was I?" screen redesign**: the separate Location and State cards are merged into a single "what + where" card, with a state-aware sentence on top — "Heading to Home" / "Charging at Tesla SC" / "Parked at Home" — that makes the relationship between the activity and the named place unambiguous (no more bare "Home" appearing during a drive headed home). The map is now fully interactive — single-finger drag pans, pinch zooms — and a new "Open in Maps" button overlay on the map opens the location in your external maps app. The chevron that opens the related drive/charge moved to the top-right of the merged card, vertically aligned with the title.

### Fixed
- **Maps in scrollable screens no longer fight the page scroll**: dragging the map on the trip, drive, and charge detail screens panned the page instead of the map (vertical drags in particular got hijacked by the surrounding scroll). The map now claims the gesture as soon as your finger lands on it, so single-finger drag pans and pinch zooms behave the same as on the "Where was I?" map (#284).
- **Locale-aware date, time, and duration formatting**: dates, times, and durations across the app now follow your device's locale instead of fixed English/numeric patterns. Durations read as `10小时48分钟` in Chinese (and localized abbreviations in Italian, Spanish and Catalan) rather than `10h 48m`; chart axis labels, the charge/drive history datelines, and week labels (`第23周`) use locale-appropriate month/day order and names; and clock times now honor your system's 12-/24-hour setting. All formatting is consolidated in one utility so it stays consistent. Thanks to @HEXDude for the original contribution (#279, #280).
- **Trips list now shows energy consumed, not energy charged**: the per-trip `kWh` value in the trips list was the energy added at charging stops, shown without a label, which read as the trip's total consumption. It now shows the actual electricity consumed while driving — and appears even on trips with no charging stops (#281).
- **"Today" filter showed the wrong day's drives/charges outside UTC**: date filters were sent to the API as UTC midnight (`...T00:00:00Z`) regardless of your timezone, so the "today" window was shifted by your UTC offset — pulling in the previous day's activity for users behind UTC (e.g. the Americas) and dropping early-morning activity for users ahead of it (e.g. Europe). Filters now use your device's local timezone offset, computed per boundary so DST days are correct. Same fix applied to the "Where was I?" date window.

## [1.7.0] - 2026-04-30

Complete visual refresh of the **drives and charges lists**, plus a new fast-scroll bar and several smaller fixes.

### Changed
- **Drives & charges list redesign**: Both lists swap their 4-stat-card rows for a magazine-style editorial layout — a 4 dp accent edge (gold for drives, green for AC, orange for DC), an ALL-CAPS dateline above the route or location, supporting numbers reduced to small pills (duration, max speed, battery delta, cost), and the headline metric (km / kWh) set as a display-weight hero on the right. Rows are noticeably shorter so more fits on screen, and the visual language now matches the trips list. Free charges show a green "FREE" pill; when TeslaMate cost-editing is available, the cost pill becomes tappable and gains a small ↗ glyph. Drive durations now use the cascading-unit format (`47m`, `2h 14m`) instead of `0:47` / `2:14`.
- Mileage screen perf improvements.

### Added
- **Draggable month scrollbar**: drives, charges and trips lists now show a small thumb on the right edge whenever the list is long enough to need it (≥20 items and actually scrollable). Drag the thumb vertically for fast scroll; while dragging, a floating label pill peeks out to the left of your finger showing the date of the row under the thumb. Format auto-adapts to the list's date range — `25 APR` for short ranges (≤2 months), `APR '26` once it spans more. Thumb fades after a moment of inactivity. Locale-aware month names in all 5 supported languages.
- **Branded loading spinner**: the MD logotype, drawn dim with a brighter accent dot tracing its outline forward and back, replaces the generic spinner across long loads (initial loads on every screen, plus a dim-scrim overlay on the drives/charges lists when switching date filters). Debounced 200 ms so cached/snappy loads never flash a spinner.

### Fixed
- **Filters reset after backgrounding the app** — Date range, charge type, cost, and location selections on the charges list, and date range and distance-bucket on the drives list, are now persisted across process death. Coming back to either list restores the filters you had set.
- **"Where was I?" returned "Invalid date"** for any date with a non-UTC timezone offset — the timestamp was URL-decoded twice on the way to the screen, mangling the `+02:00` (or similar) part of the offset into a literal space and breaking parsing. Single-decode now.
- **Charges list hero unit was rendered as `KWH`** — SI symbols are case-sensitive, so the unit now correctly reads `kWh`.

## [1.7.0-beta1] - 2026-04-28

### Added
- **Draggable month scrollbar**: drives, charges and trips lists now show a small thumb on the right edge whenever the list is long enough to need it (≥20 items and actually scrollable). Drag the thumb vertically for fast scroll; while dragging, a floating label pill peeks out to the left of your finger showing the date of the row under the thumb. Format auto-adapts to the list's date range — `25 APR` for short ranges (≤2 months), `APR '26` once it spans more. Thumb fades after a moment of inactivity. Locale-aware month names in all 5 supported languages.
- **Branded loading spinner**: the MD logotype, drawn dim with a brighter accent dot tracing its outline forward and back, replaces the generic spinner across long loads (initial loads on every screen, plus a dim-scrim overlay on the drives/charges lists when switching date filters). Debounced 200 ms so cached/snappy loads never flash a spinner.

### Fixed
- **"Where was I?" returned "Invalid date"** for any date with a non-UTC timezone offset — the timestamp was URL-decoded twice on the way to the screen, mangling the `+02:00` (or similar) part of the offset into a literal space and breaking parsing. Single-decode now.
- **Charges list hero unit was rendered as `KWH`** — SI symbols are case-sensitive, so the unit now correctly reads `kWh`. Distance units on the drives list still render uppercase to keep the editorial all-caps look.

### Changed
- Mileage screen perf improvements.
- **Drives & charges list redesign**: Both lists swap their 4-stat-card rows for a magazine-style editorial layout — a 4 dp accent edge (gold for drives, green for AC, orange for DC), an ALL-CAPS dateline above the route or location, supporting numbers reduced to small pills (duration, max speed, battery delta, cost), and the headline metric (km / kWh) set as a display-weight hero on the right. Rows are noticeably shorter so more fits on screen, and the visual language now matches the trips list. Free charges show a green "FREE" pill; when TeslaMate cost-editing is available, the cost pill becomes tappable and gains a small ↗ glyph — replacing the old trailing open-in-new icon. Drive durations now use the cascading-unit format (`47m`, `2h 14m`) instead of `0:47` / `2:14`, matching the trips list.

## [1.6.0] - 2026-04-25

This release is a top-to-bottom rebuild of the **Trips experience**, plus a handful of refinements elsewhere.

### Added
- **Trips list redesign**: Trip rows are now about 60% of their previous height and carry a subtle 6dp timeline "fingerprint" strip beneath the route — a compressed version of the detail screen's timeline so different trips (multi-day with DC + AC overnight, daily commute with a parking gap, a single short drive) are visually distinguishable before you read any text. Date chip + route + distance up top, fingerprint middle, duration · stops · kWh meta below. Date chip includes a 2-digit year (`21 APR 26`); durations cascade units so long trips no longer show raw hours (`2d 3h`, `1w 2d`, `1mo 2w`).
- **Trip detail timeline**: Horizontal timeline bar on the trip detail screen, under the map, visualizing each drive, charge, and parking gap as a colored segment proportional to its duration. Drives use the car's accent color, charges use the established AC/DC palette (green/orange, harmonized with the car's theme), parking gaps use a muted neutral. Tap any segment to see its details; multi-day parking stretches are compressed with a sqrt curve so driving and charging stay readable. A small white icon appears on the first segment of each kind (steering wheel for drives, bolt for DC, plug for AC, P for parking) so the color legend is self-explanatory. Below the bar: driving / charging / total durations centered between the start and end clock times.
- **Edit trips**: Two new buttons below the trip legs — "Add leg" and "Merge trip". "Add leg" opens a bottom sheet listing drives and charges within ±2 days of the trip that aren't already in another saved trip. "Merge trip" opens a bottom sheet listing adjacent trips within ±14 days and, after confirmation, combines them into one trip — automatically rolling in all drives and charges (AC included) between them. Dashed line on the map connects legs that are geographically far apart (e.g., when the car was transported). Delete a trip via the top-bar overflow menu: the underlying auto-detected trips reappear automatically, which is the built-in way to undo a merge or edit.
- **Trip cost donut**: New breakdown of charging costs on the trip detail. Each charge stop becomes a donut segment sized by its share of the total, with DC and AC stops getting distinct lightness shades of their palette color so individual charges are visually distinguishable within their type. Total cost sits in the center; tap a segment to pop it outward and swap the center for that stop's city + AC/DC chip + cost + kWh + duration. Expand the card to reveal the avg-cost-per-100 km/mi and per-kWh pills plus a per-charge list tinted with matching segment shades.
- **Horizontal battery energy-flow card**: The old battery stats grid is replaced by a horizontal Sankey-style flow. A battery pictogram (body + tip) in the middle shows total kWh charged. Two inflow streams on the left — DC on top and AC below — start very thin at the source, stay flat for 80% of their run, then expand via cubic bezier to their proportional share of battery height over the last 20%. One outflow on the right has the inverse profile: full battery height, tapering to thin. Gradients fade out near the battery and in towards the outer ends, reinforcing the flow direction. Labels: per-inflow kWh + avg kW, per-outflow kWh + Wh/km (or Wh/mi).
- **Weather during the trip**: New temperature sparkline card — temperature over time with weather condition icons floating on the line at each sample. Samples are drawn from the trip's driving GPS points, ~1 per hour of drive time (clamped between 3 and 12), and fetched in parallel from Open-Meteo. Fahrenheit honored when the units setting is imperial. Card hides itself if the trip is too recent for Open-Meteo's archive (2–5 day delay).
- **Trip legs count in header**: The "Trip legs" card now shows the composition summary inline — `3 🚘 + 2 ⚡` — and is collapsible, mirroring the cost card UX. Drive and Charge leg cards also dropped their redundant "Drive N" / "Charge N" labels; icon + city + distance/kWh already conveys it.
- **Trip persistence**: Trips are now stored as first-class database entities. Auto-detected trips are silently persisted on first detection, unlocking the ability to edit and merge trips. Existing trip history is unaffected.
- **Trip map overlays**: Date range (top-left) and total distance (bottom-right) now render as translucent accent-color chips directly on the trip map.
- **Cost filter on the charges list**: a new `Cost` dropdown sits next to `Type` and `Location` (the filter row was reshuffled into three single-select dropdowns: ⚡ Type, 💰 Cost, 📍 Location). Pick `No cost` to isolate sessions where no price has been recorded — most useful for cleaning up DC charges where TeslaMate doesn't pull a cost automatically. From there, the existing "edit on TeslaMate" trailing icon gets you to the right place. For cars with Free Supercharging enabled in TeslaMate's car settings, picking `No cost` surfaces a one-line hint clarifying that Supercharger sessions are legitimately free, so the filter is most useful for non-Supercharger DC stops.

### Changed
- **Trip detail**: Add leg / Merge trip actions moved to sit directly under the trip legs card and above the weather card.
- **Trip detail performance**: On-resume revalidation is non-destructive — back-nav no longer blanks the screen to a spinner, so the map keeps its tiles and polyline, the donut doesn't re-animate, and the timeline doesn't rebuild. `@Immutable` annotations on hot-path models let Compose skip recomposition when values are structurally equal. Map overlay preparation runs on `Dispatchers.Default`. MapView mount is deferred a frame to keep scroll responsive after back-nav.
- **Charts for weeks and months**: "Last 90 days" and "Last year" filters on charges / drives / trips charts now render every week / every month in the range, including empty ones, so gaps of inactivity are visible in the trend line. Week labels include the year (`W52'25`, `W1'26`) to avoid duplicates across year boundaries.
- **Trips list summary card**: total distance and total energy charged lost their decimals; total driving time uses the new cascading-unit format too.
- Internal dependency bumps (AGP 9.1 / Kotlin 2.3 / Hilt 2.59 / WorkManager 2.10 / OkHttp 5 / Retrofit 3).

### Fixed
- **DatePicker timezone off-by-one**: "Where was I that day?" on the dashboard could pick the previous day in some time zones because `DatePicker.selectedDateMillis` (UTC midnight) was being reinterpreted via `ZoneId.systemDefault()`. The extraction is now UTC-anchored and the system zone is applied only at the final timestamp composition, so the picked date matches what the user tapped in every zone.
- **Charges / Drives list flashed on date-filter change when a secondary filter was active**: the 1.3.x spinner-flicker guard only kicked in if the currently-displayed list was non-empty, so toggling the date range while AC/DC or distance filters had zeroed out the visible list made the screen swap to a full-screen spinner during the refetch. The guard now checks the raw unfiltered load instead, so the spinner only appears on the true initial load and filter transitions stay smooth.

## [1.5.1] - 2026-04-19

### Fixed
- **DC unplug warning mis-firing on AC**: The warning to unplug after a DC session was also showing after AC sessions completed while plugged in. TeslaMate reports `charger_phases=null` after any session, so the old heuristic "null phases = DC" misclassified AC completions. The DC session type is now persisted while the session is active and reused after completion.
- **Sentry ES translation**: Fixed a typo in the Spanish localization of the Sentry alert strings.

## [1.5.0] - 2026-04-15

### Added
- **HTTP Basic Auth**: Support for HTTP Basic Authentication in the Advanced network settings, for servers behind a reverse proxy requiring credentials. Enables compatibility with MyTeslaMate and other setups using authenticated reverse proxies.
- **Custom date range filter**: Drives, charges, and trips pages now have a "Custom" filter chip that opens two date pickers (from/to). The chip label shows the selected range in locale-aware DD/MM or MM/DD format.
- **Charging elapsed timer in status bar**: Live chronometer displayed next to the notification icon in the Android status bar during active charging sessions (MM:SS, then H:MM:SS after 1 hour).
- **DC unplug warning**: When a DC charge completes but the cable remains plugged in, the notification icon switches to a warning variant with a chronometer counting time since completion. The live charge screen shows an orange warning banner prompting the user to unplug and free the DC spot. AC charges continue to dismiss the notification as before.

## [1.4.1] - 2026-04-07

### Fixed
- **Sentry alert addresses**: Fixed empty geofence string from the API causing blank address display instead of showing the reverse-geocoded location or "Alert detected" fallback.

## [1.4.0] - 2026-04-06

### Added
- **Trip grouping**: Automatically detects highway/road trips (drives connected by DC charging stops) and groups them into unified trips. Dedicated Trips screen with list and detail view including route map, country flags, summary stats, and per-leg breakdown.
- **Sentry alert history**: Persistent on-device log of sentry alert events with 6-day activity heatmap and location-aware alerts showing geofence name or address. Tap the red sentry dot on the dashboard or widget to view current session and past alerts.
- **Widget charging power**: Home screen widget now shows charging power in the status bar icons.
- **Mileage screen**: Added energy cost, total energy consumption, and average efficiency (Wh/km) to all levels (lifetime, year, month, day).
- **Charges screen**: "Select all / Deselect all" toggle in the location filter dropdown, respects the current search query.

### Changed
- **Trip detail map**: Map tiles now load in parallel with route data for faster display. Route points are simplified with Douglas-Peucker for smoother rendering.
- **Trip route caching**: GPS route data and country sequence are cached in Room for instant reload on subsequent views.
- **Chart Y-axis**: Labels now show meaningful, non-repeating values with automatic decimal precision. Battery charts auto-fit to actual data range instead of fixed 0-100%.
- **OSMDroid tile cache**: Centralized tile cache configuration across all map screens.

### Fixed
- **Temperature charts**: Removed double-conversion on charge detail temperature chart (values already pre-converted by API).
- **Weather Along the Way**: Fixed missing °C→°F conversion for Open-Meteo weather data when using imperial units.
- **Drives screen**: Removed hardcoded imperial unit conversions on max speed, distance chart, and top speed chart (values already pre-converted by API).
- **Spelling**: Minor spelling and translation corrections.

## [1.4.0-beta2] - 2026-04-04

### Added
- **Sentry event heatmap**: 6-day activity heatmap (12x6 grid, 2-hour blocks) at the top of the Sentry History screen. Color intensity from palette empty to red indicates event density (0–20+ events). Tapping a cell shows a tooltip with date, time range, and event count; tapping the tooltip scrolls to matching alerts. Future hours are transparent.
- **Sentry alert addresses**: Alert rows now show the TeslaMate geofence name or reverse-geocoded address instead of repeating "Alert detected". Coordinates are captured at detection time; addresses are resolved lazily from the geocode cache or Nominatim.

### Fixed
- **Sentry History theme**: Screen now follows the system light/dark theme instead of being always dark.

## [1.4.0-beta1] - 2026-04-02

### Added
- **Trip grouping**: Automatically detects highway/road trips (drives connected by DC charging stops) and groups them into unified trips. Dedicated Trips screen with list and detail view including route map, country flags, summary stats, and per-leg breakdown.
- **Sentry alert history**: Persistent on-device log of sentry alert events. Tap the red sentry dot on the dashboard or widget to view current session alerts and past alerts grouped by day. Sentry notifications also deep-link to the history screen.
- **Widget charging power**: Home screen widget now shows charging power in the status bar icons.
- **Mileage screen**: Added energy cost, total energy consumption, and average efficiency (Wh/km) to all levels (lifetime, year, month, day).
- **Charges screen**: "Select all / Deselect all" toggle in the location filter dropdown, respects the current search query.

### Changed
- **Trip detail map**: Map tiles now load in parallel with route data for faster display. Route points are simplified with Douglas-Peucker for smoother rendering.
- **Trip route caching**: GPS route data and country sequence are cached in Room for instant reload on subsequent views.
- **Chart Y-axis**: Labels now show meaningful, non-repeating values with automatic decimal precision. Battery charts auto-fit to actual data range instead of fixed 0-100%.
- **OSMDroid tile cache**: Centralized tile cache configuration across all map screens.

### Fixed
- **Temperature charts**: Removed double-conversion on charge detail temperature chart (values already pre-converted by API).
- **Weather Along the Way**: Fixed missing °C→°F conversion for Open-Meteo weather data when using imperial units.
- **Drives screen**: Removed hardcoded imperial unit conversions on max speed, distance chart, and top speed chart (values already pre-converted by API).
- **Spelling**: Minor spelling and translation corrections.

## [1.3.0] - 2026-03-30

### Added
- **Where was I that day?**: New feature on the dashboard to look up the car's position and activity at any past date and time. Shows map, location breadcrumb (country/region/city), car state (driving/charging/parked), state-specific details, and weather. Tapping a card navigates to the corresponding detail screen. When the car was parked/sleeping all day, it finds the last known location and shows how long the car has been parked with a "since" timestamp.
- **Line chart visual revamp**: Smooth cubic Bezier curves, gradient fills, dashed grid lines, vertical crosshair, glowing indicators, animated entrance, and theme-aware tooltips.
- **Battery heater overlay**: Grafana-style orange annotation bands on drive detail Power and Battery charts highlighting battery pre-heating periods.
- **Speed distribution histogram**: Drive details now include a speed histogram showing the percentage of time spent in each speed bucket (10 km/h or 5 mph).
- **Chinese language support**: Added Simplified Chinese (简体中文) as the 5th supported language.

### Changed
- **Map markers**: Replaced default OSMDroid markers with custom pin-needle markers (accent-colored circle head with thin needle) across all map screens (dashboard, Where was I?, charge details).
- **HTTP requests**: All HTTP requests now include a `MateDroid/<version>` User-Agent header.

## [1.2.3] - 2026-03-08

### Added
- **Notifications**: One-time permission dialog at startup explaining notification features (sentry events, tyre pressure, charging status) before requesting Android 13+ POST_NOTIFICATIONS permission

### Fixed
- **Home screen widget**: Fixed aspect-ratio distortion on Nova Launcher and other third-party launchers that report widget dimensions inconsistently. Status bar icons and temperatures are now rendered as Glance composables instead of being drawn into the background bitmap.

## [1.2.2] - 2026-03-07

### Fixed
- **Units system-wide**: All screens and the home screen widget now correctly respect the unit system configured in TeslamateAPI (metric vs imperial). Distances, speeds, efficiency, and temperatures are now consistently formatted across Drives, Stats, Mileage, Battery, Countries Visited, Regions Visited screens, and the widget range display (#176)
- **Home screen widget**: Location text (geofence name or address) no longer shifts upward when the car is charging. When idle, it stays right-aligned on the same line as the SoC percentage; when charging, it shares the bottom row with the charging details

## [1.2.1] - 2026-03-07

### Added
- **Home screen widget**: On 2×2 and 3×2 sizes, the widget now shows the car's current location (geofence name, or reverse-geocoded address, or raw coordinates as fallback) in the lower right corner. For privacy and security, this is intentionally shown only on the home screen — the lock screen widget retains its previous layout without location data.
- **Home screen widget**: Remaining range is now shown in the top center of 2×2 and 3×2 widgets, on the same line as the status icons, replacing the charge limit label (which is still visible as a zone on the battery bar).

## [1.2.0] - 2026-03-06

### Added
- **Sentry event detection**: Detects sentry mode alert events via polling when sentry mode is active. Fires a heads-up notification on a dedicated "Sentry Alerts" channel and shows a running event counter next to the sentry red dot on both the dashboard and the home screen widget. Counter resets when sentry mode turns off.
- **Home screen widget**: Battery info widget for the Android home screen. Shows battery level, range, state, temperature, and charging details (power, voltage, current, phases, energy added, time to full) for any configured car. Features a dimmed car image background with a static glow effect when charging. One widget per car can be configured; updates every 15 minutes via WorkManager.
- **Dashboard**: Swipe left/right on the car image to switch between vehicles when multiple cars are configured; dot indicators below the image show which car is selected

### Fixed
- **Home screen widget**: Tapping a widget now opens the app and selects the correct car instead of always showing the first car

## [1.2.0-beta1] - 2026-02-26

### Added
- **Sentry event detection**: Detects sentry mode alert events (center display state "6") via fast 10-second polling when sentry mode is active. Fires a heads-up notification on a dedicated "Sentry Alerts" channel and shows a running event counter next to the sentry red dot on both the dashboard and the home screen widget. Counter resets when sentry mode turns off.
- **Home screen widget**: Battery info widget for the Android home screen. Shows battery level, range, state, temperature, and charging details (power, voltage, current, phases, energy added, time to full) for any configured car. Features a dimmed car image background with a static glow effect when charging. One widget per car can be configured; updates every 15 minutes via WorkManager.
- **Dashboard**: Swipe left/right on the car image to switch between vehicles when multiple cars are configured; dot indicators below the image show which car is selected

## [1.1.0] - 2026-02-20

### Changed
- **Live Charge Screen**: Current SoC is now the most prominent element — displayed as a large hero number at the top of the header card, with a 3-column start/current/target row and progress bar below. Energy and power stats are compacted into a single row.

### Fixed
- **Notifications**: Live charge navigation and notification deep-link are now hidden when TeslaMate API < 1.24 (endpoint unavailable)
- **Notifications**: Charging notification now navigates to live charge screen when tapped (fixes regression in fallback path when foreground service cannot start from background)
- **Notifications**: Charging notification worker is now properly rescheduled after device reboot
- **Notifications**: Charging notification correctly navigates to main screen when live charge API is unavailable
- **Live Charge Screen**: Voltage and Current lines in the V/A chart now use distinct colors (amber and blue)
- **Live Charge Screen**: Screen now closes automatically when charging stops
- **Dashboard**: Chevron arrow on charging power gauge is now hidden when live charge screen is unavailable
- **Stats for Nerds**: Fixed missing values (avg cost/kWh, coldest temperatures, cabin temperatures) when filtering by year (contributed by [@MARMdeveloper](https://github.com/MARMdeveloper), fixes #150)

## [1.1.0-beta3] - 2026-02-12

### Fixed
- **Notifications**: Charging notification now navigates to live charge screen when tapped (fixes regression in fallback path when foreground service cannot start from background)
- **Notifications**: Charging notification worker is now properly rescheduled after device reboot

## [1.1.0-beta2] - 2026-02-11

### Fixed
- **Dashboard / Notifications**: Live charge navigation and notification deep-link are now hidden when TeslaMate API < 1.24 (endpoint unavailable) (#155)

## [1.1.0-beta1] - 2026-02-10

### Changed
- **Live Charge Screen**: Current SoC is now the most prominent element — displayed as a large hero number at the top of the header card, with a 3-column start/current/target row and progress bar below. Energy and power stats are compacted into a single row.

### Fixed
- **Notifications**: Charging notification now shows a 3-segment progress bar — charged (bright), charging-to-limit (dimmed), and beyond-limit (gray) — with bolt tracker at current SoC (#147)
- **Live Charge Screen**: Voltage and Current lines in the V/A chart now use distinct colors (amber and blue) instead of similar gray tones (#153)
- **Stats for Nerds**: Fixed missing values (avg cost/kWh, coldest temperatures, cabin temperatures) when filtering by year (contributed by [@MARMdeveloper](https://github.com/MARMdeveloper), fixes #150)

## [1.0.0] - 2026-02-08

### Added
- **Live Charge Screen**: Real-time charging session visualization accessible from the dashboard charge gauge or charging notification tap. Shows live elapsed time, instant power, voltage/current (AC), SoC progress bar, power/voltage/current charts, and battery level chart. Requires TeslaMate API 1.24+.
- **Charging Notifications**: Live update notifications during charging sessions (Android 16+) with visual battery progress bar showing current level and charge limit. Falls back to standard dismissable notifications on older Android versions.
- **Car Profile Picture**: Long-press the car image on the dashboard to choose a different angle
- **Google Play Store**: Now available on the Google Play Store alongside F-Droid

### Changed
- **Dashboard**: Car picker now filters by detected color, trim, and wheels for a cleaner selection
- **Settings**: Teslamate Base URL is now automatically retrieved from the API instead of requiring manual configuration
- **Charges**: Edit cost button now appears on all charges (previously only shown for charges without a cost set)
- **Stats for Nerds**: AC/DC ratio bar now shows percentage values inside with inverted colors
- **Stats for Nerds**: Replaced "Top Speed" with "Cost / 100 km" in Drives Overview - a more useful metric for tracking EV operating costs

### Fixed
- **Drives**: Show all days when filtered by last 7 or last 30 days (contributed by [@MARMdeveloper](https://github.com/MARMdeveloper), fixes #94)
- **Stats for Nerds**: Fixed AC/DC translation inconsistency - technical terms should not be translated (CA/CC → AC/DC)
- **Dashboard**: Loading and error messages now properly center each line when text wraps
- **Car Images**: Fixed wheel mappings and removed incomplete wheelless assets
- **Notifications**: Charging notification properly cancelled when service stops

## [0.12.4] - 2026-01-29

### Changed
- **Charges**: Cleaner summary totals with adaptive decimal places

### Fixed
- **Model X**: Wheels now display correctly in car images (fixes #119)
- **Drives/Charges**: Screen no longer flickers when changing time filters (fixes #117)
- **Charge Details**: Date/time now displays in proper locale format (fixes #103)
- **Battery Health**: Fixed duplicate % symbol in "Loss (%)" label for ES/IT/CA locales (fixes #120)

## [0.12.3] - 2026-01-27

### Changed
- **Dashboard**: Show elapsed time for all vehicle states (driving, online, charging), not just asleep/offline
- **Dashboard**: Use bolt/zap icon for charging state instead of generic power icon
- **Dashboard**: Align elevation icon and text with location icon and text in location card

### Fixed
- **Drives**: Y-axis labels in driving time histogram now display in HH:MM format instead of raw minutes

## [0.12.2] - 2026-01-25

### Changed
- **Duration Format**: Standardized duration display to "H:MM" format across drives and charges screens (fixes #104)
- **Distance Format**: Added locale-aware thousands separator to all distance displays (fixes #105)

### Fixed
- **Drive Details**: Date/time now displays in proper locale format instead of mixed languages (fixes #103)
- **Battery Health**: Fixed duplicate % symbol in "Loss (%)" label for ES/IT/CA locales (fixes #102)

## [0.12.1] - 2026-01-24

### Added
- **App Icon**: Monochrome/themed icon support for Android 13+ (contributed by [@MARMdeveloper](https://github.com/MARMdeveloper))
- **Notifications**: Dedicated notification icon for tire pressure alerts (contributed by [@MARMdeveloper](https://github.com/MARMdeveloper))

## [0.12.0] - 2026-01-24

### Added
- **Tire Pressure Notifications**: Background monitoring with alerts when any tire enters or exits a warning state
  - Uses Teslamate API's TPMS warning flags for detection
  - Notifications show which tires have low pressure (e.g., "Model 3: Low pressure on Front Left, Rear Right")
  - Notification when all tires return to normal
  - Checks every 15 minutes; persists across app restarts and device reboots
  - Notification channel can be enabled/disabled in Android Settings
- **Stats for Nerds**: New "Countries Visited" record showing unique countries visited with your Tesla
- **Countries Visited**: Detail screen with country flag, localized name, drive count, total distance, energy used, and charge count
- **Countries Visited**: Tap a country to drill down into **Regions Visited** showing stats per region/state
- **Countries Visited**: Sorting options by first visit, alphabetically, drive count, distance, energy, or charges
- **Countries Visited**: Interactive OSM map showing charge/drive locations with country boundary highlighting
  - Toggle between Charges and Drives view (steering wheel icon for drives)
  - AC charges shown in green, DC charges in yellow (matching app-wide color scheme)
  - Tappable legend to filter by AC or DC charge type
  - Year filter chips to view data from specific years
- **Geocoding**: Background location identification using OpenStreetMap Nominatim with rate limiting and caching
- **Drives/Charges**: "Today" filter option to quickly view today's activity
- **Model X**: Added SteelGrey color and Slipstream wheel support

### Changed
- **Stats Sync**: Faster detail sync with parallel batch processing (10 concurrent API calls)
- **Stats Sync**: Progress bar now accurately reflects reprocessing progress when app updates require data migration
- **Stats for Nerds**: Energy now displays in MWh when exceeding 999 kWh

### Fixed
- **Stats for Nerds**: Deep sync progress bar now properly disappears when sync completes
- **Dashboard**: AC charging now shows actual number of phases instead of always showing 3
- **Dashboard**: Show offline time duration when car has been offline
- Various translation fixes

## [0.11.3] - 2026-01-20

### Added
- **Dashboard**: Remember last selected car for users with multiple vehicles
- **Settings**: "Report an issue" link below version number opens GitHub issues page
- **Error Handling**: "Show details" button on API errors displays diagnostic information for troubleshooting

### Changed
- **Build**: Updated Hilt from 2.53.1 to 2.56

### Fixed
- **Tests**: Resolved memory consumption issues in unit tests

## [0.11.2] - 2026-01-19

### Fixed
- **CI/CD**: Google Play releases now include changelog in "What's New" section

## [0.11.1] - 2026-01-19

### Fixed
- **Dashboard**: Show green steering wheel icon when driving instead of grey power button

## [0.11.0] - 2026-01-19

### Added
- **Internationalization (i18n)**: Full multi-language support for English, Italian, Spanish, and Catalan
- **Internationalization (i18n)**: Per-app language selection on Android 13+ via system settings
- **Dashboard**: Sleep duration display with bedtime icon when car is asleep
- **Dashboard**: Improved status indicators with chip design and new icons

### Changed
- **Drives**: Now shows total battery consumed instead of average per drive
- **Charge Details & Drive Details**: Responsive column layout adapts to screen width (2-4 columns) (contributed by [@MARMdeveloper](https://github.com/MARMdeveloper))

### Fixed
- **Charge Details**: Hide charger voltage/current section and charts for DC charging sessions (contributed by [@MARMdeveloper](https://github.com/MARMdeveloper)) (fixes #65)
- **Dashboard**: Power icon now shows green when charging
- Various translation fixes

## [0.10.0] - 2026-01-17

### Changed
- **Drive Details**: Charts now use optimized rendering with data downsampling (LTTB algorithm) for smooth scrolling on long trips
- **Drive Details**: Charts now display time labels on X-axis (start, 1st quarter, half, 3rd quarter, end)
- **Drive Details**: Charts Y-axis now shows 4 labels at quarter intervals (25%, 50%, 75%, 100%)
- **Charge Details**: Charts now use optimized rendering with data downsampling (LTTB algorithm) for smooth scrolling on long charging sessions
- **Charge Details**: Charts X-axis now shows 5 time labels (start, 1st quarter, half, 3rd quarter, end)
- **Charge Details**: Charts Y-axis now shows 4 labels at quarter intervals (25%, 50%, 75%, 100%)

### Added
- **Drive Details & Charge Details**: Fullscreen mode for line charts
  - Small fullscreen icon in the lower-right corner of each chart
  - Tap to expand chart to fullscreen in landscape orientation
  - Back arrow button in top-left corner to exit fullscreen
  - Chart automatically scales to fill available screen space
- **Drive Details**: Weather Along the Way - shows historical weather conditions along your drive route
  - Uses Open-Meteo API to fetch historical weather data for points along the route
  - Displays time, distance from start, weather icon, and temperature in a table
  - Weather point frequency adapts to drive length:
    - Under 10 km: shows weather at destination only
    - Under 30 km: shows weather at start and end
    - Under 150 km: shows weather every 25 km
    - Over 150 km: shows weather every 35 km
  - Weather icons for: Clear, Partly Cloudy, Fog, Drizzle, Rain, Snow, Thunderstorm

### Fixed
- **Drives**: Date and distance filters now persist when navigating to drive details and back
- **Drives**: Scroll position is now preserved when returning from drive details

## [0.9.4] - 2026-01-14

### Fixed
- **Stats for Nerds**: "Driving Days" now shows correct count when filtering by year instead of "Null" (fixes #52)

## [0.9.3] - 2026-01-13

### Fixed
- **Settings**: Force Full Resync now properly deletes all cached data before resyncing, instead of only retrying missing items

## [0.9.2] - 2026-01-12

### Fixed
- **Dashboard**: Tire pressure now displays correctly when configured in PSI (fixes #46)

## [0.9.1] - 2026-01-12

### Fixed
- **Stats for Nerds**: Record cards now scale with system font size to prevent vertical text clipping (fixes #47)
- **Dashboard**: Elevation label no longer wraps "m" unit to next line with larger fonts

## [0.9.0] - 2026-01-11

### Added
- **Stats for Nerds**: New records organized into swipeable categories
  - Swipe left/right between Drives, Battery, Weather & Altitude, and Distances categories
  - Drives: Longest drive, Top speed, Most efficient, Longest driving streak, Most distance day, Busiest day
  - Battery: Biggest gain, Biggest drain, Biggest charge, Peak power, Most expensive, Priciest per kWh
  - Weather & Altitude: Highest point, Most climbing, Hottest/coldest drives and charges
  - Distances: Longest range (tap to see drives), Longest gap without charging/driving
- **Stats for Nerds**: New "Longest Range" record showing maximum distance traveled between charges (fixes #24)
  - Tap to see all drives that made up the record
- **Dashboard**: Breathing glow effect around car image when charging
  - Glow pulses smoothly in opacity with 2-second cycle
  - Color shifts from palette accent toward AC (green) or DC (orange) charging color
  - Glow follows the exact shape of the car
- **Charges**: Swipeable charts showing Energy, Cost, and Number of Charges
  - Swipe left/right on the chart to switch between metrics
  - Page indicator dots show current chart position
- **Drives**: Swipeable charts showing Number of Drives, Time Spent, Distance, and Top Speed
  - Swipe left/right on the chart to switch between metrics
  - Distance and speed respect metric/imperial unit setting
  - Page indicator dots show current chart position
- **Charges**: AC/DC filter to show only AC or DC charging sessions (fixes #22)
  - Tap AC or DC to filter, tap again to reset to show all
  - Filter chips match the AC (green) and DC (orange) badge colors
  - Filter applies to Summary card and charts as well as the list
- **Drives**: Distance filter (Commute/Day trip/Road trip) now applies to Summary card and charts
- **Dashboard**: Charging power gauge with AC/DC badge next to battery percentage while charging
  - Circular gauge shows charging rate relative to max capacity
  - AC (green): gauge fills based on current vs max requested amps
  - DC (yellow): gauge fills based on power vs max (250 kW NMC, 170 kW LFP)
- **Dashboard**: AC charging details below SoC bar showing Voltage, Current, and Phases
- **Domain**: Battery chemistry detection (LFP vs NMC) based on trim_badging

### Changed
- **Requirements**: Minimum Android version raised from 8.0 to 10 (released 2019)

## [0.8.3] - 2026-01-11

### Fixed
- **Stats for Nerds**: Currency now uses user's configured currency instead of hardcoded EUR (fixes #37)

## [0.8.2] - 2026-01-09

### Changed
- **Build**: Disable DependencyInfoBlock for F-Droid compatibility

## [0.8.1] - 2026-01-06

### Added
- **Stats Sync**: Pull-to-refresh in Stats screen now triggers a background sync
- **Stats Sync**: Automatic sync every 60 seconds while Stats screen is visible

### Changed
- **Dashboard**: Simplified stats button overlay on car image - now shows only arrow indicator

## [0.8.0] - 2026-01-05

### Added
- **Model Y Juniper Performance**: Support for P74D trim with 21" Überturbine wheels and red brake calipers
- **Model Y Juniper Premium**: Support for Premium (74/74D trim) with 19" Crossflow and 20" Helix 2.0 wheels in 6 colors (PPSW, PN01, PX02, PN00, PR01, PPSB)
- **Model Y Juniper Trim Detection**: Proper variant detection based on trim_badging (50=Standard, 74/74D=Premium, P74D=Performance)
- **Stats for Nerds**: Tap the car image on Dashboard to access advanced statistics
  - Quick Stats: Total drives/charges, distance, energy, efficiency, top speed
  - Records: Longest drive, fastest drive, most efficient drive, biggest charge, busiest day
  - Deep Stats (synced in background): Elevation extremes, temperature extremes, max charging power, AC/DC ratio
  - Year filter to view stats for specific years or all time
  - Background sync of drive/charge details for Deep Stats computation
- **Charges**: Tap the Cost card to edit the charge cost directly in Teslamate (requires Teslamate Base URL in Settings)
- **Settings**: New "Teslamate Settings" section with Base URL for direct Teslamate integration
- **Mileage**: Info icon next to "Avg/Year" explaining how the calculation works
- **CI/CD**: Debug APK now built alongside release APK

### Fixed
- **Mileage**: Fixed incorrect Avg/Year calculation that counted calendar years instead of actual elapsed time since first drive (fixes #10)

## [0.7.1] - 2025-12-25

### Fixed
- **Dashboard**: Use pre-computed drive/charge counts from API instead of fetching all records

## [0.7.0] - 2025-12-24

### Added
- **Software Versions**: Tap the external link icon next to any version to view release notes on NotATeslaApp
- **Drives**: Filter drives by distance - Commute (< 10 km), Day trip (10-100 km), Road trip (> 100 km). Labels adapt to metric/imperial units.

### Changed
- **Mileage**: Round all distance values to whole numbers for cleaner display (Total, Avg/Year, year cards, month cards)
- **Mileage**: Add arrow icon to year and month cards to indicate they are navigable

### Fixed
- **Dashboard**: Fix race condition where drive/charge counts could fail to display for users with large datasets
- **Software Versions**: Show all software updates instead of only the first 100

## [0.6.1] - 2025-12-22

### Fixed
- **CI/CD**: Fixed release signing configuration for GitHub Actions

## [0.6.0] - 2025-12-22

### Added
- **GitHub Release**: First public release on GitHub with automated APK builds

## [0.5.1] - 2025-12-22

### Added
- **Version Display**: Show app version at bottom of Settings screen

## [0.5.0] - 2025-12-22

### Added
- **App Icon**: New MateDroid logo
- **GitHub Actions CI**: Automatic APK build and release asset upload on new releases
- **Model Y Juniper Support**: Crossflow19 wheel detection and car images
- **Highland M3 Support**: Nova19/Helix19 wheel detection (visual fallback to Photon18)

### Fixed
- **Car Name Display**: Show "Model Y/3/S/X" when owner hasn't set a custom name

## [0.4.0] - 2025-12-22

### Added
- **Multi-Car Support**: Switch between vehicles via dropdown in the title bar
- **Interactive Bar Charts**: Tap any bar to see exact values in a tooltip
- **Dynamic Chart Granularity**: Charts adapt to date range (daily/weekly/monthly)
- **Show Short Drives/Charges Setting**: Hide trivial entries from lists (keeps them in totals)

### Changed
- **Tire Pressure Display**: Redesigned with compact Tesla outline and status dots
- **Settings Toggles**: Certificate and display options now use toggle switches

### Fixed
- **HTTP Connections**: Allow unsecure HTTP connections to the TeslamateApi server
- **Location Card**: Shows reverse-geocoded address when outside geofences
- **Dashboard Cards**: Consistent styling across all cards

## [0.3.0] - 2025-12-21

### Added
- **Dashboard**: Real-time vehicle status with dynamic Tesla 3D car images matching your vehicle's color, model, and wheels
- **Charges Screen**: Charging history with statistics, date filtering, and detailed graphs
- **Drives Screen**: Drive history with efficiency metrics, route maps, and detailed graphs
- **Mileage Screen**: Yearly/monthly/daily mileage breakdown with drill-down navigation
- **Software Versions Screen**: Update history with statistics and version timeline
- **Battery Health Screen**: Battery degradation tracking
- **Car Color Palettes**: UI theming adapts to your car's exterior color
- **Settings**: Server configuration with currency selection

## [0.2.0] - 2025-12-20

### Added
- Drives screen with drive history
- Charge detail screen with graphs
- Drive detail screen with route map
- Mileage tracking screen
- Software versions screen
- Battery health screen

## [0.1.0] - 2025-12-19

### Added
- Initial project setup
- Settings screen for server configuration
- Dashboard with basic vehicle status
- Charges screen with history list

[Unreleased]: https://github.com/vide/matedroid/compare/v1.12.0...HEAD
[1.12.0]: https://github.com/vide/matedroid/compare/v1.11.3...v1.12.0
[1.12.0-beta3]: https://github.com/vide/matedroid/compare/v1.12.0-beta2...v1.12.0-beta3
[1.12.0-beta2]: https://github.com/vide/matedroid/compare/v1.12.0-beta1...v1.12.0-beta2
[1.12.0-beta1]: https://github.com/vide/matedroid/compare/v1.11.3...v1.12.0-beta1
[1.11.3]: https://github.com/vide/matedroid/compare/v1.11.2...v1.11.3
[1.11.2]: https://github.com/vide/matedroid/compare/v1.11.1...v1.11.2
[1.11.1]: https://github.com/vide/matedroid/compare/v1.11.0...v1.11.1
[1.11.0]: https://github.com/vide/matedroid/compare/v1.10.1...v1.11.0
[1.10.1]: https://github.com/vide/matedroid/compare/v1.10.0...v1.10.1
[1.10.0]: https://github.com/vide/matedroid/compare/v1.9.0...v1.10.0
[1.10.0-beta2]: https://github.com/vide/matedroid/compare/v1.10.0-beta1...v1.10.0-beta2
[1.10.0-beta1]: https://github.com/vide/matedroid/compare/v1.9.0...v1.10.0-beta1
[1.9.0]: https://github.com/vide/matedroid/compare/v1.8.1...v1.9.0
[1.9.0-beta2]: https://github.com/vide/matedroid/compare/v1.9.0-beta1...v1.9.0-beta2
[1.9.0-beta1]: https://github.com/vide/matedroid/compare/v1.8.1...v1.9.0-beta1
[1.8.1]: https://github.com/vide/matedroid/compare/v1.8.0...v1.8.1
[1.8.0]: https://github.com/vide/matedroid/compare/v1.7.0...v1.8.0
[1.8.0-beta3]: https://github.com/vide/matedroid/compare/v1.8.0-beta2...v1.8.0-beta3
[1.8.0-beta2]: https://github.com/vide/matedroid/compare/v1.8.0-beta1...v1.8.0-beta2
[1.8.0-beta1]: https://github.com/vide/matedroid/compare/v1.7.0...v1.8.0-beta1
[1.7.0]: https://github.com/vide/matedroid/compare/v1.6.0...v1.7.0
[1.7.0-beta1]: https://github.com/vide/matedroid/compare/v1.6.0...v1.7.0-beta1
[1.6.0]: https://github.com/vide/matedroid/compare/v1.5.1...v1.6.0
[1.6.0-beta4]: https://github.com/vide/matedroid/compare/v1.6.0-beta3...v1.6.0-beta4
[1.6.0-beta3]: https://github.com/vide/matedroid/compare/v1.6.0-beta2...v1.6.0-beta3
[1.6.0-beta2]: https://github.com/vide/matedroid/compare/v1.6.0-beta1...v1.6.0-beta2
[1.6.0-beta1]: https://github.com/vide/matedroid/compare/v1.5.1...v1.6.0-beta1
[1.5.1]: https://github.com/vide/matedroid/compare/v1.5.0...v1.5.1
[1.5.0]: https://github.com/vide/matedroid/compare/v1.4.1...v1.5.0
[1.5.0-beta1]: https://github.com/vide/matedroid/compare/v1.4.1...v1.5.0-beta1
[1.4.1]: https://github.com/vide/matedroid/compare/v1.4.0...v1.4.1
[1.4.0]: https://github.com/vide/matedroid/compare/v1.3.0...v1.4.0
[1.4.0-beta2]: https://github.com/vide/matedroid/compare/v1.4.0-beta1...v1.4.0-beta2
[1.4.0-beta1]: https://github.com/vide/matedroid/compare/v1.3.0...v1.4.0-beta1
[1.3.0]: https://github.com/vide/matedroid/compare/v1.2.3...v1.3.0
[1.3.0-beta2]: https://github.com/vide/matedroid/compare/v1.3.0-beta1...v1.3.0-beta2
[1.3.0-beta1]: https://github.com/vide/matedroid/compare/v1.2.3...v1.3.0-beta1
[1.2.3]: https://github.com/vide/matedroid/compare/v1.2.2...v1.2.3
[1.2.2]: https://github.com/vide/matedroid/compare/v1.2.1...v1.2.2
[1.2.1]: https://github.com/vide/matedroid/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/vide/matedroid/compare/v1.1.0...v1.2.0
[1.2.0-beta1]: https://github.com/vide/matedroid/compare/v1.1.0...v1.2.0-beta1
[1.1.0]: https://github.com/vide/matedroid/compare/v1.0.0...v1.1.0
[1.1.0-beta3]: https://github.com/vide/matedroid/compare/v1.1.0-beta2...v1.1.0-beta3
[1.1.0-beta2]: https://github.com/vide/matedroid/compare/v1.1.0-beta1...v1.1.0-beta2
[1.1.0-beta1]: https://github.com/vide/matedroid/compare/v1.0.0...v1.1.0-beta1
[1.0.0]: https://github.com/vide/matedroid/compare/v0.12.4...v1.0.0
[0.12.4]: https://github.com/vide/matedroid/compare/v0.12.3...v0.12.4
[0.12.3]: https://github.com/vide/matedroid/compare/v0.12.2...v0.12.3
[0.12.2]: https://github.com/vide/matedroid/compare/v0.12.1...v0.12.2
[0.12.1]: https://github.com/vide/matedroid/compare/v0.12.0...v0.12.1
[0.12.0]: https://github.com/vide/matedroid/compare/v0.11.3...v0.12.0
[0.11.3]: https://github.com/vide/matedroid/compare/v0.11.2...v0.11.3
[0.11.2]: https://github.com/vide/matedroid/compare/v0.11.1...v0.11.2
[0.11.1]: https://github.com/vide/matedroid/compare/v0.11.0...v0.11.1
[0.11.0]: https://github.com/vide/matedroid/compare/v0.10.0...v0.11.0
[0.10.0]: https://github.com/vide/matedroid/compare/v0.9.4...v0.10.0
[0.9.4]: https://github.com/vide/matedroid/compare/v0.9.3...v0.9.4
[0.9.3]: https://github.com/vide/matedroid/compare/v0.9.2...v0.9.3
[0.9.2]: https://github.com/vide/matedroid/compare/v0.9.1...v0.9.2
[0.9.1]: https://github.com/vide/matedroid/compare/v0.9.0...v0.9.1
[0.9.0]: https://github.com/vide/matedroid/compare/v0.8.3...v0.9.0
[0.8.3]: https://github.com/vide/matedroid/compare/v0.8.2...v0.8.3
[0.8.2]: https://github.com/vide/matedroid/compare/v0.8.1...v0.8.2
[0.8.1]: https://github.com/vide/matedroid/compare/v0.8.0...v0.8.1
[0.8.0]: https://github.com/vide/matedroid/compare/v0.7.1...v0.8.0
[0.7.1]: https://github.com/vide/matedroid/compare/v0.7.0...v0.7.1
[0.7.0]: https://github.com/vide/matedroid/compare/v0.6.1...v0.7.0
[0.6.1]: https://github.com/vide/matedroid/compare/v0.6.0...v0.6.1
[0.6.0]: https://github.com/vide/matedroid/releases/tag/v0.6.0
[0.5.1]: https://github.com/vide/matedroid/compare/v0.5.0...v0.5.1
[0.5.0]: https://github.com/vide/matedroid/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/vide/matedroid/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/vide/matedroid/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/vide/matedroid/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/vide/matedroid/releases/tag/v0.1.0
