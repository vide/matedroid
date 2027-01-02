# Development

## Notes on development methodology

**This project was completely vibe-coded**, 100%, with the help of Claude Code and Opus 4.5. There it is, I said it, the shame is now gone.

I am/was pretty skeptical on LLM-generated code and this was born as an experiment to learn how it actually was to *vibe-code* something from scratch.

Turns out it's pretty awesome and easy to follow the happy path for a stock, modern Android app which just displays data consumed from a JSON REST API.
I'm a DevOps guy and I have zero mobile development skills, so achieving this can be considered pretty awesome in my book. But I'm pretty sure in the eyes of a skilled Kotlin Android developer, this code might induce different feelings.

At the moment, I completely depend on CC to maintain the app, but I would like to take this opportunity as an excuse to learn more about the Android development ecosystem, beside learning how to tame an LLM agent.

### Project Structure

```
matedroid/
├── app/src/main/java/com/matedroid/
│   ├── data/           # Data layer (API, repository, local storage)
│   ├── domain/         # Domain layer (models, use cases)
│   ├── ui/             # UI layer (screens, components, theme)
│   └── di/             # Dependency injection modules
├── gradle/             # Gradle wrapper and version catalog
├── util/               # Utility scripts
├── ASSETS.md           # Tesla car image asset documentation
└── PLAN.md             # Detailed implementation plan
```

### Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose with Material Design 3
- **Architecture**: MVVM + Clean Architecture
- **DI**: Hilt
- **Networking**: Retrofit + OkHttp + Moshi
- **Local Storage**: DataStore
- **Charts**: Vico
- **Maps**: osmdroid (OpenStreetMap)

### Loading spinners

Always use `MateDroidLoadingPlaceholder` (in `ui/components/MateDroidPulseSpinner.kt`) for any user-facing loading state, instead of `androidx.compose.material3.CircularProgressIndicator`. The placeholder is the branded MD-logotype pulse spinner with a built-in 200 ms debounce (sub-threshold loads stay silent) and a 45 % black scrim that dims the body — never skip the scrim, it's how the white M+D outline reads against any theme's surface color.

```kotlin
if (uiState.isLoading) {
    MateDroidLoadingPlaceholder(color = palette.accent)
} else {
    Content(...)
}
```

If the screen has a car palette in scope pass `palette.accent`; otherwise leave the default (Material primary). Keep small inline progress (button spinners, sub-section card loaders, weather card) on `CircularProgressIndicator` — the MD spinner is too visually heavy at that scale.

### Embedded maps

Never instantiate an osmdroid `MapView` inside a raw `AndroidView` — use `RouteMapView` (in `ui/components/RouteMapView.kt`). It owns the shared boilerplate: MAPNIK tile source, gesture handling (`MapGestureMode.TWO_FINGER_PAN` for maps embedded in scrollable pages, `INERT` for tap-through mini-maps, `FULL` for fullscreen), the optional dim/desaturate tile filter (`dimTiles`), an optional 120 ms deferred mount (`deferMount`) so the first frame paints before osmdroid's synchronous constructor runs, and the mandatory `onDetach()` on release. Screen-specific content goes through `onMapReady` (one-time setup: markers, polylines, zoom/center) and `update` (change-driven passes — guard expensive overlay rebuilds against unchanged inputs, see `TripDetailScreen`/`RegionsVisitedScreen`). The same file exports `mapDimFilter(isDark)` and `boundingBoxOf(points)` for padded route viewports. Overlays shared between maps — the corner button and the accent label — are in `ui/components/MapOverlays.kt`.

The Drives screen draws every listed drive on one map (`DrivesMapCard`). TeslamateAPI only returns positions in the drive detail, so each route costs one request: `DrivesViewModel` asks for nothing until the card is composed, runs at most 4 requests at a time and stops at the 200 newest drives (`MAX_MAP_DRIVES`); the label over the map says so whenever some drives are missing from it. `DriveRouteRepository` keeps the simplified routes as files in `cacheDir/drive_routes/`, keyed by server, car, drive id and start date. They are deliberately not a Room table: they can be downloaded again, and bumping the schema makes existing backups lose their stats section.

### Share images

`ui/screens/share/` turns a drive, a trip, a year, all time, the Stats for Nerds records or the filtered drives list into a PNG. `Screen.ShareImage` carries only ids (or the year); `ShareImageViewModel` loads the summaries from Room, falling back to the API for drives not synced yet, and the routes through `DriveRouteRepository`. Unlike the Drives map there is no 200-drive limit, because a list with routes missing would be wrong: the first image downloads every route, 4 at a time, and the rest come from the cache.

- `ShareImageRenderer` paints straight onto a `Canvas`, so the preview is the shared file. It always uses the same dark look, whatever the theme or the car's palette.
- A year, all time and the records (`ShareKind.isSummary`) show the car instead of a map, the same image as the dashboard, with a chart of the distance per month or per year (`YEAR`, `ALL_TIME`) or the records (`STATS`). They load no routes. For a map of a whole year, filter the Drives list by that year and share it.
- Overviews use the country outlines bundled in `assets/country_borders.bin` (see [ASSETS.md](ASSETS.md)) and need no connection. Views narrower than 250 km use recoloured OpenStreetMap tiles, and their credit cannot be switched off.
- Each entry of `ShareItem` is a switch on the screen. `ShareContent.availableItems` decides which ones are offered: charging cost is not, for a single drive or a filtered list, since charges cannot be attributed to those drives.
- The records come from `buildRecordRows`, the same function the Stats screen uses. A new record there needs its own `ShareItem`. At most `ShareItem.MAX_FIGURES` figures fit in a picture.
- `ShareOptionsStore` remembers the switches for each `ShareKind` apart, and the format and the hidden ends for all of them together.
- `RoutePrivacy` cuts 500 m off both ends of every drive, on by default. City markers are placed on the cut route, never on the hidden end. Turning **Places** off also removes the street tiles, which have names printed on them.
- Images are staged in `cacheDir/share_images/` and exposed through the `FileProvider`.

`ShareImageRendererTest` paints real images and leaves them in `app/build/share-images/`: look at them after touching the renderer.

### Detail-screen building blocks

Charge Details and Drive Details share one layout: a hero sitting directly on the screen background (caption, dominant figure in `palette.accent`, a row of labelled figures, divider, footer), then a row of accent tiles, then `palette.surface` cards. The two repeated pieces live in `ui/components/DetailHero.kt` — `HeroStat(label, value)` for the labelled figures under the dominant number, and `AccentStatTile(label, value, accent)` for the tinted tiles. Use them instead of copying the styling; `DriveStatTile` stays private because it adds a warning icon and auto-sizing.

Battery Health no longer uses the hero/tile layout (its "Right now" card still uses `HeroStat`). Its centrepiece is a battery-cell pictogram (`ui/screens/battery/BatteryCell.kt`): a `Canvas` draws only the shapes — outline and cap for the pack when new, the accent fill for usable now, the hatched lost sliver and the leader lines — while every figure is a real `Text` placed with `offset`, so font scaling and TalkBack keep working. Both sides read their positions from the pure `layoutCell()` in `BatteryCellLayout.kt` (figure units, scaled down on narrow cards), which also decides where the health figure fits (low in the fill, or above it in `onSurface` when the fill is too short) and where the lost-share pill goes: centred in the hatched sliver, or clamped just under the inner top when the sliver is thinner than the pill, so it straddles the edge with the fill (its own `surface` background keeps it legible on both). There is no pill at 100 % health. `BatteryCellLayoutTest` covers those rules. Today's state of charge is deliberately not drawn in the cell; it lives in the "Right now" card.

Battery Health gotcha: `/battery-health`'s `rated_efficiency` is kWh per 100 distance units (the live API returns `13.7` for a 137 Wh/km car), so `computeBatteryStats` multiplies it by 10 before it is shown with `UnitFormatter.getEfficiencyUnit`. That is a scale fix inside one unit system, not a km↔mi conversion. The car-details fallback (`cars.efficiency`, kWh per km, e.g. `0.137`) is multiplied by 1000.

### Stats for Nerds

The screen (`ui/screens/stats/`) is a trophy room. Under the pinned year chips come three headline cards side by side (`TrophyCards.kt`: top speed, most distance in a day, biggest charge), then the engraved plaque (`StatsPlaque.kt`: the driving and charging totals the dashboard does not already show — drive and charge counts and total distance are left out on purpose — built from the shared `SummaryItem`, ending with the AC/DC energy bar once deep stats exist), then one shelf per record category. `StatsViewModel` is unaware of any of this — it only hands over `QuickStats`/`DeepStats`.

Records are built as plain data before anything is drawn (`RecordsSection.kt`), and `rememberRecordRows` is the only place that does it, for the headline cards and the shelves alike: it resolves every string resource up front and, inside a `remember` keyed on the stats, units, currency and year filter, turns each record into a `RecordRow` — its `RecordCategory` (`DRIVES`, `BATTERY`, `WEATHER`, `MISC`), an upper-case dateline, the title, the hero value and unit (split from the regular `UnitFormatter` output with `UnitFormatter.splitValueUnit`, so numbers and unit labels match the rest of the app), one optional detail (the route, the place, the battery from→to), an optional tap action, and a `HeadlineTrophy` marker for the three records promoted to the big cards. `shelves()` drops the headline rows and groups the rest per category in enum order; empty categories get no shelf, so there are no category chips and no selection state. Records with no date of their own (countries visited, cabin temperatures) carry the year-filter label instead ("ALL TIME" or the year) and are not tappable, which is why their tiles lose the accent tint and the chevron; the cabin temperature extremes are ordinary Weather records.

Each headline card draws its icon as the card's background: a 96 dp icon in the accent at 18 % behind the text, masked by a diagonal gradient so it dissolves towards its top-left and is fully there at its bottom-right. The mask is a `drawRect` with `BlendMode.DstIn` after `drawContent()`, inside a `graphicsLayer` with `CompositingStrategy.Offscreen` — without the offscreen layer DstIn would also cut through the card behind the icon.

### Settings screen architecture

Settings is a **category list → detail page** structure (the pattern Android and iOS system settings use), not a single scrolling form.

- `ui/screens/settings/SettingsScreen.kt` is the **hub**: one tappable card per section, each showing a live summary of its current value. Backed by `SettingsHubViewModel`, which reads the DataStore only — it deliberately does not depend on the repository or sync manager.
- `ui/screens/settings/SettingsSection.kt` is the **registry**: an enum of sections carrying the navigation id, title/summary string resources, icon, and a `debugOnly` flag. Order of the enum constants is the display order.
- `ui/screens/settings/sections/` holds one composable per detail page. They share `SettingsViewModel`, each instantiating its own copy via `hiltViewModel()`.
- `ui/screens/settings/SettingsComponents.kt` holds the shared building blocks: `SettingsSectionScaffold` (top bar + back arrow + snackbar + scrolling column), `SettingsCategoryCard`, `SettingsSwitchRow`, `SettingsLinkRow`, `SettingsGroupHeader`, `SettingsSpacer`.

**Save semantics**: only the Connection page has an explicit Save, because its URL and credentials need validating together. Every other preference writes through to the DataStore the moment it changes — do not add a save button to a new section.

**Navigation**: sections are real destinations (`Screen.SettingsSection(sectionId, onboarding)`), not local state, so the back stack, rotation and deep links work for free. `sectionId` is the stable `SettingsSection.id` string — renaming one breaks existing deep links.

**First run**: when no server is configured, `StartDestinationViewModel` starts directly on the Connection page with `onboarding = true`. That hides the back arrow, skips the hub entirely (the other sections are meaningless without a server), and makes Save continue to the dashboard instead of staying put. The one section still reachable from there is Backup, through a row on the form itself — see [Backup and restore](#backup-and-restore).

**Notifications** deep-link into the Android per-channel settings rather than duplicating toggles in-app, so sound/importance/DND stay owned by the OS. A channel only exists once its first notification has fired, so the intent falls back to the app-level notification page — the sentry and navigation channels sidestep that by being created in `MateDroidApp.onCreate`, so they are listed before the car has ever triggered one.

#### Notification channels

| Channel | Id | Owner | Importance |
|---------|----|-------|------------|
| Charging | `charging_session_channel` | `ChargingNotificationManager` | Default |
| Sentry Alerts | `sentry_alerts_channel` | `SentryNotificationManager` | High (sound + heads-up) |
| Navigation | `navigation_route_channel` | `NavigationNotificationManager` | Low (silent, refreshes every poll) |
| Tyre pressure | `tire_pressure_channel` | `TpmsPressureWorker` | Default |

Notification id bases are spaced a thousand apart and offset by car id: charging `3000 + carId`, sentry `4000 + carId`, navigation `5000 + carId`.

The navigation notification is driven from `ChargingCheckUseCase`, the check both the background worker and the foreground monitor service run, so it works the same whichever of the two happens to be polling. A null `CarStatus.activeRoute` cancels it, which is what clears it on arrival.

Its map is stitched from OpenStreetMap raster tiles by `StaticMapRenderer`, framed by the pure geometry in `SlippyMap` (unit-tested in `SlippyMapTest`). Two things keep that polite to the public tile server: the tile client has its own OkHttp disk cache (`NetworkModule.provideMapTileClient`), and the picture is only redrawn when the frame has actually shifted and at most once a minute, however often the status is polled.

#### Adding a new settings section

1. Add a constant to the `SettingsSection` enum with its id, title/summary string resources and icon.
2. Add the string resources to all six locale files (see [Adding a New String](#adding-a-new-string)).
3. Create the composable in `ui/screens/settings/sections/`, wrapping the content in `SettingsSectionScaffold`.
4. Add the branch to the `when` in `NavGraph.kt`'s `composable<Screen.SettingsSection>`.

#### State-of-charge warning levels

The warning triangle next to the battery percentage on the dashboard fires above a
**user-configurable level** (Settings → Display → "Warn above", default 90%, presets in
`domain/HighSocWarning.kt`). `HighSocWarning.DISABLED` (`0`) is the "Never" option and hides it
entirely — that is the LFP case (#310): those packs are meant to be charged to 100% regularly, so
the warning is wrong for them.

The chemistry is **not** auto-detected. `BatteryTypeHelper` infers LFP from `trim_badging == "50"`
for the DC power ceiling, but that badging is not reliable enough across markets and model years to
silence a battery-health warning on, so the level is a preference instead.

The predicate lives in `HighSocWarning.shouldWarn(batteryLevel, isCharging, threshold)` — a charging
car is never flagged, since it is on its way to the limit set in the car. The threshold reaches
`BatteryCard` through `DashboardUiState`, which `DashboardViewModel` keeps in sync with the DataStore
flow (not a one-shot read) so a change applies on the way back from Settings.

The low end is the mirror image: `domain/LowSocWarning.kt` (Settings → Display → "Warn below",
default 20%) decides when the battery percentage turns red, with an amber band covering the
`AMBER_MARGIN` (20) points just above — at the default that is red under 20% and amber under 40%,
exactly where both used to be hardcoded. `isLow()` / `isGettingLow()` are checked in that order, and
`DISABLED` leaves the percentage in the palette colour at any level.

Unlike the high warning, this one also drives the **widget**: it renders in its own process from
Glance state, so the threshold is read once per run by `CarWidgetUpdateWorker`, carried in
`CarWidgetDisplayData` and persisted to `CarWidget.LOW_SOC_THRESHOLD_KEY`. Both widget colour sites
(the percentage text and `buildProgressBarBitmap`) read it from there — the bar bitmap is cached, so
the threshold must stay in its `remember` keys or a changed setting won't repaint it.

### Backup and restore

Some of what the app holds can never be fetched again from Teslamate: the trips the user merged, renamed or edited by hand, the sentry alerts the app spotted itself by polling `center_display_state`, and the app's own settings. Settings → Backup writes all of that into one JSON file and hands it to the share sheet; the same page reads one back through the system file picker.

**The app never decides where a backup lives.** It stages the file in `cacheDir/backups/`, exposes it through the `FileProvider` in the manifest — `res/xml/file_paths.xml` opens that directory and the one for share images, nothing else — and fires `ACTION_SEND`. Whether it ends up in Drive, a chat or on a cable is the user's business. Restoring comes back through `ActivityResultContracts.OpenDocument`, which reaches all the same places; it accepts any MIME type on purpose, because storage providers label a `.json` anything from `application/json` to `application/octet-stream` and a greyed-out backup file is a dead end.

**What goes in.** `BackupSection` is the registry. `TRIPS` and `SETTINGS` are `alwaysIncluded`; the other four are checkboxes the export screen asks about on every export. `SENTRY` and `PLACES` start ticked because rebuilding them is impossible or slow — place names are re-geocoded at Nominatim's one lookup per second. `TRIP_MAPS` and `STATS` start unticked because Teslamate can supply them again and they are what makes a file large.

**Reachable while the app is still being set up.** A new or wiped install opens straight onto the Connection form with the hub skipped, which would put a restore out of reach at exactly the moment it is most wanted — a new phone. The onboarding form therefore carries its own *Restore a backup* row, opening the same page with `onboarding = true`: the export half is left out, since a phone being set up has nothing of its own to save yet, and when the restore finishes the app navigates to a **fresh** Connection destination with the graph cleared. The freshness is the point, not polish: `SettingsViewModel.loadSettings()` reads the store once, when the view model is created, so the form the restore came from is still holding the settings from before it — returning to it would show an empty server URL and write that emptiness back on the next save. Clearing the whole graph rather than `popUpTo`-ing the destination is deliberate too: both pages are the same `Screen.SettingsSection` destination, so a pop would only reach the nearer of the two and leave a stale entry behind.

**Which cars.** Both sides tick cars as well as sections. The export picker lists every car the app knows of: `SettingsDataStore.knownCars` — a small id → VIN/name map that `TeslamateRepository.getCars()` refreshes on every successful fetch — unioned with the ids actually present in the local tables, so a car the server has stopped listing does not quietly lose its trips. Persisting that identity is the point: it lets an export made away from a Teslamate that only answers on the home LAN still name its cars and record the VIN a restore matches on. The import dialog lists the cars the *file* holds, with their names and VINs, via `mergeBackupCars(header.cars, ids seen while scanning)` — the header alone is not enough, since it only knows what the exporting phone knew. Trips, sentry alerts and stats follow the ticked cars; place names and trip maps do not, because those caches are keyed by map grid and by trip rather than by car, which is also why Replace clears them whole.

**Credentials never leave.** The API token and the HTTP Basic Auth username and password are neither written into a backup nor overwritten by one, the same call `data_extraction_rules.xml` already makes for Android's own cloud backups. Server URLs *are* carried, so a restore leaves only the token to type back in. Demo mode is the exception: its sample-data URL sits in the same field a real server would, so it is left out rather than quietly disconnecting whoever restores the file.

**Streaming both ways.** `BackupFile` is the entire file format and depends on neither Android nor Room, so `BackupFileTest` round-trips it on the JVM. Writing pulls one section at a time from a `BackupSource`; reading hands a `BackupVisitor` batches of at most `BackupFile.BATCH_SIZE` rows. Neither side ever materialises the whole file, which is what makes the two heavyweight sections safe to offer. Unknown names are skipped on the way in and missing ones fall back to the data-class defaults, so a file from a newer release still gives up everything this one understands.

**Ids are not trusted blindly.** Teslamate numbers cars and drives per database, so the ids in a backup only mean something against the server that produced it. `BackupCarMap` re-matches cars by VIN, reading the local side from the same `knownCars` store rather than the network so it works offline, and falling back to id-for-id when either side has no VIN. Every trip leg carries its drive's or charge's `startDate` alongside the id. `BackupLegResolver` checks each leg against the local tables and returns a `LegResolution`: `Kept` when the id still starts at the same moment or there is nothing synced to check against, `Remapped` when the drive turns up under a new id, `Pending` when this phone has not synced it yet, and `Dropped` when that id now belongs to a *different* drive and the original is nowhere to be found. A trip is better off short than pointing at a stranger's drive.

**Two passes.** The picked file is copied into `cacheDir/imports/` first, so neither pass depends on a `content://` grant outliving the screen. The first counts what is inside and fills the preview dialog; the second applies whichever sections the user ticked, either merging — deduplicated by leg set for trips, by car and timestamp for sentry alerts — or replacing.

**The frozen fixture.** `app/src/test/resources/backup/v1-frozen.json` is a hand-written format-1 backup, and `FrozenBackupRestoreTest` restores it through the real `BackupImporter` against a real in-memory Room database and DataStore (Robolectric, so it runs in the ordinary `testDebugUnitTest` rather than needing a device). **It is never regenerated.** It is the promise that a file written today still restores several schema versions from now, so a failing assertion means the reader broke its own format — editing the fixture to make the test pass defeats the whole point of having it.

The local state it restores onto disagrees with the file deliberately: the same car under a different id (matched by VIN), a drive whose id moved, one not synced yet, one id that now belongs to a different drive, a duplicate trip and a duplicate sentry alert. That covers every `LegResolution` branch, both dedupe rules and both import modes in one pass. Its header declares an older `databaseVersion` on purpose, so it also pins the refusal path: drives and charges are left out while everything that cannot be downloaded again still lands. **The current-schema fixture.** `backup/current.json` is the other half: written by the real exporter against the current schema, so the drives and charges in it are actually accepted and the stats restore gets tested rather than only its refusal. `CurrentBackupRestoreTest` carries the staleness guard — it asserts the fixture's `header.databaseVersion` still equals `StatsDatabase.SCHEMA_VERSION`, and fails with the two commands that fix it. Bump the schema without regenerating and the build stops there, which is the point.

`BackupFixtureGeneratorTest` writes it on **every** test run, into `build/outputs/backup-fixture/` — the one directory `remote-gradle.sh` syncs back — so the generator cannot rot between bumps and the export half gets exercised end to end. Copying it into `src/test/resources` is a manual step on purpose: a test should not edit the source tree behind your back, and on the build pod it would be writing to a copy that never comes home. That run also asserts the exporter put no token, password or username in the file, which is the same guarantee as the import-side test, checked from the writing end.

**The one schema-coupled section.** `STATS` serialises the Room entities verbatim, which is why `DriveSummary` and friends carry `@JsonClass`, and why `proguard-rules.pro` keeps `data.backup` and `data.local.entity` by name: Moshi resolves each generated adapter from its class name at runtime. `BackupHeader.databaseVersion` records `StatsDatabase.SCHEMA_VERSION` and a restore skips the section outright when it does not match — those rows are re-downloadable, so refusing them beats pouring an old shape into tables that have moved on. Keep that constant in step with the `@Database` version.

The page owns a `BackupViewModel` instead of sharing `SettingsViewModel`, which the other section pages do: none of its state overlaps theirs.

### Background polling cadence

Charging and sentry state is polled by `ChargingNotificationWorker`, a self-rescheduling
WorkManager chain (unique work `charging_notification_work`, `REPLACE`d by the run that schedules
it) with a 15-minute `PeriodicWorkRequest` as the backstop that survives app death. How soon the
next check runs is decided in one place, `cadenceAfter()`, and unit-tested:

| situation | next check |
|---|---|
| `ChargingMonitorService` is running | 5 min — the service polls every 30 s itself (sentry included) and re-arms the chain at 30 s from its `onDestroy`; the chain is only a watchdog for a service that died with its process |
| a car is charging, plugged in, sentry-armed or driving | 30 s |
| the cars list or a status fetch failed | 30 s, then doubling per consecutive failure up to 5 min; the count travels in the request's input data (`KEY_CONSECUTIVE_FAILURES`) |
| nothing to watch | 5 min |
| no server configured | the chain is dropped; saving the connection settings runs a check right away, and the backstop (a local settings read) is the fallback |

Every path returns `Result.success()`: the chain is its own retry, and a `Result.retry()` would
make WorkManager retry the backstop and `runNow()` instances too, on top of the chain.

`Application.onCreate` runs on **every process start**, and WorkManager starts the process for each
background job (widget refresh, TPMS, sync, the backstop itself). It therefore only calls
`ChargingNotificationWorker.ensureScheduled()` (`KEEP`: a pending 5-minute check is left alone) and
the TPMS scheduler. Anything that means "the user opened the app" — the launch sync
(`DataSyncWorker.enqueueOnAppOpen()`) and the immediate charging check (`runNow()`) — lives in
`MainActivity.onCreate`, guarded by `savedInstanceState == null` so a rotation doesn't repeat it.

The same rule applies on screen: `DashboardViewModel` and `CurrentChargeViewModel` poll only while
their screen is showing (`LifecycleStartEffect` → `resume…()` / `pause…()`). The dashboard's poll is
additionally gated on that visibility flag inside the ViewModel, because its car-loading path
completes whether or not the dashboard is still on screen — opened from the charging notification,
the app has already moved on to the live charge screen by then.

### Localization (i18n)

The app supports multiple languages using Android's standard resource-based localization system. Currently supported languages:

- **English** (default) - `res/values/strings.xml`
- **Italian** - `res/values-it/strings.xml`
- **Spanish** - `res/values-es/strings.xml`
- **Catalan** - `res/values-ca/strings.xml`
- **German** - `res/values-de/strings.xml`
- **Chinese (Simplified)** - `res/values-zh/strings.xml`

#### Terminology: "drives" vs "trips"

These are two distinct concepts in the app and **must not collapse to the same word** in any
locale:

- **drive** — a single driving session (one A→B leg, the "Drives" list/screen).
- **trip** — a road trip: several drives joined by charge stops (the "Trips" list/screen).

In English they're naturally distinct. In Romance languages "trip" maps to the obvious cognate,
so "drive" needs a *different* word — otherwise both render identically (e.g. both as "Viajes")
and the navigation/stats become ambiguous. Established mapping:

| Concept | en | it | es | ca | de | zh |
|---------|-----|-----|-----|-----|-----|-----|
| drive | drive | tragitto | trayecto | trajecte | Fahrt | 行程 |
| trip | trip | viaggio | viaje | viatge | Trip | 旅程 |

When adding a new `drive_*`/`*_drive*` string, translate "drive" with the drive-column term, and
reserve the trip-column term for `trip_*`/`trips_*` strings — never let the two collapse to the
same word in a locale, or the Drives/Trips navigation and stats become ambiguous.

#### Hiding short drives / charges

The "Show short drives / charges" setting (`showShortDrivesCharges`, default off) hides trivial
entries — by default drives under 1 min or 1 km, and charges of 0.1 kWh or less — from **list-like
surfaces** while still counting them in totals, averages and statistics.

This filter is **purely presentational**. Short entries are always fetched, always stored, and
always counted; nothing in the data layer filters on these thresholds, so changing one is a
re-render and never needs a resync.

The rule lives in **one place**: `domain/ShortEntryFilter.kt`. It exposes the thresholds plus
`isSignificant()` helpers for every drive/charge model (`DriveData`, `ChargeData`, `DriveSummary`,
`ChargeSummary`). **Any screen that renders individual drives/charges must filter through these
helpers** — never re-implement the thresholds at a call site. This is what keeps the behaviour
consistent (it previously diverged: the trip timeline shipped without the filter and showed short
legs). Current call sites: `DrivesViewModel`, `ChargesViewModel`, `TripTimelineBuilder` and the
trip leg list / counts in `TripsScreen` + `TripDetailScreen`. Add a new model? Add its
`isSignificant()` helper in `ShortEntryFilter.kt`.

**The thresholds are user-configurable** (Settings → Display), chosen from presets defined in
`ShortEntryFilter.*_PRESETS`. Like `UnitSystem`, the object is a process-wide mirror of the stored
preference: restored at app start by `MateDroidApp` and written through by `SettingsViewModel` the
moment the user picks a value. That mirror is what lets the `isSignificant()` helpers stay
zero-argument — no call site has to thread thresholds through its own state. A threshold of `0`
means "no minimum" for that dimension.

The distance threshold is compared **in the user's display unit, not km**. TeslamateAPI
pre-converts every distance it returns and the presets are labelled in the active unit, so both
sides of the comparison already match — do not scale it through `UnitSystem.thresholdKmToUserUnits`
(that helper remains for genuinely km-defined constants such as the trip-detection minimum).

#### Adding/Modifying Translations

1. **All user-visible strings must be in string resources** - never hardcode text in Kotlin files
2. **String naming convention**: Use `snake_case` (e.g., `settings_title`, `drive_history`)
3. **Add context comments** for translators above each string:
   ```xml
   <!-- Dialog title when user has multiple vehicles -->
   <string name="select_vehicle">Select Vehicle</string>
   ```

#### Adding a New String

1. Add the English string to `res/values/strings.xml`:
   ```xml
   <!-- Description of what this string is for -->
   <string name="new_feature_label">Feature Name</string>
   ```

2. Add translations to all locale files:
   - `res/values-it/strings.xml`
   - `res/values-es/strings.xml`
   - `res/values-ca/strings.xml`

3. Use in Kotlin code:
   ```kotlin
   import androidx.compose.ui.res.stringResource
   import com.matedroid.R

   Text(text = stringResource(R.string.new_feature_label))
   ```

#### Format Strings

For strings with dynamic values, use placeholders:
```xml
<!-- %d is the percentage -->
<string name="charge_limit_format">Limit: %d%%</string>

<!-- %1$s is the date, %2$d is the number of days -->
<string name="avg_year_message">Since %1$s (%2$d days ago)</string>
```

Usage:
```kotlin
stringResource(R.string.charge_limit_format, chargeLimit)
stringResource(R.string.avg_year_message, formattedDate, dayCount)
```

#### Adding a New Language

1. Create a new folder: `res/values-{language_code}/`
2. Copy `res/values/strings.xml` to the new folder
3. Translate all strings, keeping the same `name` attributes
4. Android will automatically use the correct language based on device settings

#### Testing Translations

Change your device/emulator language in Settings > System > Languages to test different locales.

### Utility Scripts

#### `util/fetch_tesla_assets.py`

Python script to download Tesla car 3D renders from Tesla's compositor service. Requires [uv](https://github.com/astral-sh/uv) for dependency management.

```bash
# Download all car images (Model 3 & Y, various colors/wheels)
./util/fetch_tesla_assets.py

# Preview what would be downloaded
./util/fetch_tesla_assets.py --dry-run

# Custom output directory
./util/fetch_tesla_assets.py --output-dir /path/to/assets
```

See [ASSETS.md](ASSETS.md) for detailed documentation on Tesla compositor APIs, color/wheel code mappings, and troubleshooting.

### Mock Server

The `mockserver/` directory contains a proxy server that lets you test the app with different Tesla car configurations without owning multiple vehicles. It forwards requests to a real Teslamate API instance while injecting mock car information (model, color, trim, wheels).

#### Requirements

- Python 3.11+
- [uv](https://github.com/astral-sh/uv) (for automatic dependency management)

#### Usage

```bash
# List available car profiles
./mockserver/server.py --list-cars

# Start the mock server (proxies to upstream and injects car overrides)
./mockserver/server.py --upstream http://your-teslamate-api:4000 --car modely_juniper_grey_19

# With custom port
./mockserver/server.py -u http://localhost:4000 -c model3_highland_white_18 -p 5000
```

Then configure the app to connect to `http://localhost:4001` (or your chosen port) instead of the real Teslamate API.

#### Command-line Options

| Option | Description |
|--------|-------------|
| `-u, --upstream` | Upstream Teslamate API URL (required) |
| `-c, --car` | Car profile name from cars.json (required) |
| `-p, --port` | Port to run mock server on (default: 4001) |
| `--host` | Host to bind to (default: 127.0.0.1) |
| `--cars-file` | Path to cars config JSON (default: cars.json) |
| `--list-cars` | List available car profiles and exit |

The server can also simulate states the real car rarely happens to be in when you need them: `--charging` (with `--charging-dc`, `--charging-start-soc`, `--charging-limit-soc`, `--charging-power`) fakes an ongoing charge session on `/status`, and `--navigating DESTINATION` (with `--navigating-minutes`, `--navigating-distance`, `--navigating-energy`, `--navigating-traffic-delay`, `--navigating-location`) injects an active route so the location card's navigation banner shows up. See `mockserver/README.md` for the full list.

#### Car Profiles

Car profiles are defined in `mockserver/cars.json`. Each profile specifies overrides that get deep-merged into the API response for `/api/v1/cars/*` endpoints:

```json
{
  "profile_name": {
    "car_details": {
      "model": "Y",
      "trim_badging": "74"
    },
    "car_exterior": {
      "exterior_color": "StealthGrey",
      "spoiler_type": "None",
      "wheel_type": "Crossflow19"
    }
  }
}
```

The naming convention for profiles is: `{model}_{generation}_{color}_{wheels}`

Pre-configured profiles include:
- **Model 3 Legacy**: `model3_legacy_white_18`, `model3_legacy_black_18`, etc.
- **Model 3 Highland**: `model3_highland_white_18`, `model3_highland_grey`, `model3_highland_perf_red`, etc.
- **Model Y Legacy**: `modely_legacy_white_gemini`, `modely_legacy_blue_induction`, etc.
- **Model Y Juniper**: `modely_juniper_white_19`, `modely_juniper_grey_20`, `modely_juniper_perf_red`, etc.
- **Model S/X**: `models_plaid_white`, `modelx_plaid_blue`, `models_100d_silver`, etc.
- **Cybertruck**: `cybertruck_foundation`

#### Known Values Reference

**Models**: `3`, `Y`, `S`, `X`, `Cybertruck`

**Trim badging**:
- Model 3 Highland: `LRAWD`, `P` (Performance)
- Model 3 Legacy: `74D`, `P74D`
- Model Y Juniper: `50` (RWD), `74` (AWD), `P74D` (Performance)
- Model Y Legacy: `74D`, `P74D`
- Model S/X: `100D`, `Plaid`

**Exterior colors**: `PearlWhite`, `StealthGrey`, `DeepBlue`, `UltraRed`, `RedMulticoat`, `MidnightSilver`, `SolidBlack`, `Quicksilver`, `BlackDiamond`, `ObsidianBlack`, `StainlessSteel`

**Wheel types**:
- Model 3 Highland: `Glider18`, `Pinwheel18CapKit`, `Photon18`, `Performance20`
- Model 3 Legacy: `Pinwheel18`, `Sport19`, `Performance20`
- Model Y Juniper: `Photon18`, `Crossflow19`, `Helix20`, `Uberturbine21`
- Model Y Legacy: `Gemini19`, `Induction20`, `Uberturbine21`
- Model S: `Tempest19`
- Model X: `Turbine22`, `Cyberstream20`
- Cybertruck: `Cybertruck20`

#### How It Works

1. The server listens on the configured port (default 4001)
2. All incoming requests are proxied to the upstream Teslamate API
3. For `/api/v1/cars/*` endpoints, the response JSON is modified to include the overrides from the selected car profile (deep-merged into `car_details` and `car_exterior`)
4. Other endpoints are passed through unchanged

### Demo Mode

Demo mode runs the whole app against a self-contained sample dataset, with no server of any
kind. It exists for two audiences: someone deciding whether Teslamate is worth setting up,
and app-store reviewers, who have no server to point the connection form at and would
otherwise never get past onboarding — Google Play rejected a release for exactly that.

Entered from **Try the demo** on the first-run connection screen; left from
Settings → Connection. The offer is shown during onboarding only, so it can never trample a
configured server.

#### How it is wired

| File | Role |
|---|---|
| `data/demo/DemoMode.kt` | The `demo://matedroid` sentinel stored as the server URL, and the demo car id |
| `data/demo/DemoGeography.kt` | Route polylines through real places, and the charger sites |
| `data/demo/DemoDataSet.kt` | Generates the history and serves the live status |
| `data/demo/DemoTeslamateApi.kt` | A `TeslamateApi` implementation answering from the dataset |

Demo mode is a `TeslamateApi` implementation, injected at `TeslamateApiFactory.create()`,
which every caller already goes through. Nothing downstream knows the server is missing, so
every screen, worker, widget and notification path runs exactly the code it runs against a
real server — including query parameters, pagination, and the "no active charge" reply that
is a 200 with an `error` field rather than a failure.

`AppSettings.isDemoMode` derives from the server URL rather than being stored separately, so
the two can never disagree. Because the sentinel is a non-blank URL, every existing
"is the app configured?" gate treats demo mode as configured with no extra condition.

#### The dataset

Generated against the current date rather than shipped as a JSON fixture. A bundled dataset
would be visibly stale the first time someone opened the demo a year after the release that
contained it, and every "last 30 days" filter would come back empty. Generating it means the
newest drive is always yesterday's and the year filters always have two years to choose from.

It is a simulation, not a pile of independent random rows: one running state-of-charge and
one running odometer are carried through the whole year, drives spend energy and charges put
it back. That is what keeps the derived screens honest — battery levels line up end to end
between consecutive drives, the odometer only increases, and charge costs follow from the
energy actually delivered.

- **Car**: Model Y Juniper, Ultra Red, Crossflow 19" — a colour with a real entry in
  `CarColorPalettes`, so the palette theming is visible in the demo.
- **History**: a year of Girona-based driving — the Barcelona commute, the Costa Brava, and
  trips over the border to Perpignan and up to Andorra. The border runs are the point of
  those routes: Visited Countries has nothing to show from a dataset that never leaves one
  country.
- **Charging**: home AC (11 kW three-phase), Supercharger DC stops with a real taper curve,
  and a free hotel charger in Andorra.
- **Live session**: runs on a four-hour wall-clock cycle — charging for the first ~2h20m,
  then parked at its 80% limit. Both states have to be reachable, or which one you got would
  depend on when the release was built.
- **Determinism**: a fixed seed, so the same day produces the same history and drive ids stay
  stable while the process lives. The dataset is built once per process.

Everything is metric. TeslamateAPI converts server-side and the app never converts (see
`UnitFormatter`), so the demo does what a metric Teslamate would: it reports km / bar / °C and
says so in its `units` block. Making it follow the device locale would mean converting every
distance, speed, temperature, pressure and consumption figure at generation time, and one
missed field is a wrong number on screen.

Geocoding is *not* faked: the demo's coordinates are real places and go through Nominatim
like any other data, which is what fills in Visited Countries. Drive start points land on a
handful of fixed coordinates, so the grid-cell dedup in `GeocodingRepository` collapses them
to about a dozen lookups.

`DemoDataSetTest` covers the invariants the derived screens depend on: the odometer only
moves forward, each drive resumes where the last one stopped, nothing is dated in the future,
and the live session appears in exactly one of `/charges` and `/charges/current`.

#### What to declare in Play Console → Sign in details

Google rejected 1.11.0 for not providing "an active demo/guest account", having got stuck on
the connection screen with nothing to type into it. Demo mode is the answer.

**Where:** Play Console → the app → **Policy and programmes → App content → Sign in details**
(previously called "App access"). This is an app-level declaration, set once — it is *not*
part of the "Create new release" flow, and nothing prompts you for it while publishing.

**What to answer: No.**

The question is "Is any part of your app restricted?", and **Yes** is defined by an explicit
enumeration — account sign in details, payments, referral or QR codes, one-time PINs or
2-step verification, biometric authentication, actions carried out on another device.
MateDroid has none of them. **No** covers "no account sign in required in any country /
region", which is simply true: there is no login, no account and no backend of ours.

Do **not** answer Yes in the hope of reaching its free-text instructions box. Yes obliges you
to supply credentials that must be valid and reusable, and there are none to supply —
entering "n/a" or similar reads as invalid credentials, which is precisely what got 1.11.0
rejected.

Answering No means there is no field in which to tell a reviewer about the demo button, so
that has to travel in the reply to a rejection or appeal. Keep this text to hand for that:

> MateDroid has no login, user accounts or authentication of any kind, so there are no
> credentials to supply. It is a read-only viewer for Teslamate, an open-source vehicle-data
> logger that users install on their own hardware, and no data reaches us.
>
> To reach the app's full functionality without a server:
> 1. Launch the app. The first screen is titled "Connection".
> 2. Tap "Try the demo" in the card near the top of that screen.
>
> A full year of sample vehicle data loads and every feature becomes reachable. No
> credentials, no access to a private server and no configuration are required.

This is the reason the demo offer sits directly under the page description on the connection
screen, above the first field, rather than next to the buttons at the bottom: with no
reviewer-instructions field anywhere in the Console, being visible without scrolling is the
only thing that reliably gets a reviewer past onboarding.

The store listing is the other half of that. `full_description.txt` carries a "Try It First,
No Setup Needed" section immediately above **Requirements** — deliberately just above the
line that says you need a server of your own, so the answer arrives with the objection. It is
also the only durable channel to a reviewer, who always reads the listing, whereas a rejection
reply reaches one person once.

**The button label therefore appears in three places, and they have to agree**, or the
instruction sends someone hunting for a button that isn't there:

1. `settings_demo_action` in `res/values*/strings.xml` — the button itself, 6 locales
2. `fastlane/metadata/android/*/full_description.txt` — quoted in the listing, 6 locales
3. The reply text above, for a rejection or a support case

Renaming the button means updating all three, in every language.

### Debug API Endpoint Switching

In debug builds, the Teslamate API endpoint can be changed via ADB broadcast without opening the app. This is useful for switching between the real server and the mock server during testing.

```bash
# Switch to mock server
adb shell am broadcast -n com.matedroid/.receiver.DebugEndpointReceiver \
  -a com.matedroid.SET_ENDPOINT --es url "http://192.168.x.x:4001"

# Switch back to your real server (from .env)
adb shell am broadcast -n com.matedroid/.receiver.DebugEndpointReceiver \
  -a com.matedroid.SET_ENDPOINT --es url "$TESLAMATE_API_URL"  # from .env
```

The `-n` flag (explicit component) is required on Android 14+ since implicit broadcasts to manifest receivers are restricted. The change takes effect immediately for the next API call (no app restart needed). The receiver is guarded by `BuildConfig.DEBUG` and is silently ignored in release builds.

**Typical testing workflow:**

1. Start the mock server: `./mockserver/server.py -u http://your-api:4000 -c modely_juniper_grey_19`
2. Switch the app to mock: `adb shell am broadcast -n com.matedroid/.receiver.DebugEndpointReceiver -a com.matedroid.SET_ENDPOINT --es url "http://<your-ip>:4001"`
3. Test your changes
4. Switch back: `adb shell am broadcast -n com.matedroid/.receiver.DebugEndpointReceiver -a com.matedroid.SET_ENDPOINT --es url "$TESLAMATE_API_URL"`

### Running Tests

```bash
# Unit tests
./gradlew test

# Instrumented tests (requires emulator/device)
./gradlew connectedAndroidTest
```

### Screenshots

The README gallery is generated, not hand-taken. `ScreenshotsTest` (in
`app/src/androidTest/java/com/matedroid/screenshots/`) puts the app into demo mode by writing
the settings directly, launches each screen through the same `EXTRA_NAVIGATE_TO` intent extras
the notification and widget deep links use, waits for a marker that only exists once the data
is on screen, and saves a cropped, scaled JPEG. The crop uses the window's real system-bar
insets, so any device or emulator profile works. Demo data is fictional, so nothing needs
blurring.

```bash
# Everything: prepare the device, capture, copy to docs/screenshots/, rewrite the README gallery
make screenshots

# A subset (ids are in ScreenshotSpecs.kt); the README keeps the other images
make screenshots SCREENS=main-dashboard,charges

# Leave the device clock alone (see below)
SCREENSHOT_CLOCK=off ./scripts/screenshots.sh
```

`scripts/screenshots.sh` picks the device (`ANDROID_SERIAL` when several are connected), sets
light theme, 24h clock and animations off for the run and restores them afterwards, runs the
suite through `connectedDebugAndroidTest`, and copies whatever the suite produced. The images
land in AGP's additional-test-output directory and are pulled to the host automatically.

**Clock.** The demo dataset is anchored to the current day and its live charging session cycles
on wall-clock time, so the dashboard shows a different car depending on the hour. On a rootable
device (an emulator image without Play Store) the script pins the device clock *and* the demo
clock (`DemoMode.clock`, via the `screenshotClock` runner argument) to the same instant, by
default today at 09:00 UTC, which is inside a charging phase. Both have to move together: the
dashboard's "since" durations are computed against the device clock. On a device that cannot be
rooted the script warns and runs on the real clock; the Current Charge spec then skips itself
outside a charging phase rather than committing a "not charging" picture.

**Gallery.** The suite writes `manifest.tsv` (file, alt text, README row) from the full spec
list, and the script regenerates the block between `<!-- screenshots:start -->` and
`<!-- screenshots:end -->` in `README.md` from it. Adding a screen is one `ScreenshotSpec`
entry: pick the intent route, a palette colour, and a string resource that appears only once
the screen has loaded. List screens hand over to their detail screens with `tapFirst`, which
taps the first clickable row; Visited Countries uses `waitStable` because its rows arrive one
Nominatim answer at a time.

**CI.** The `Screenshots` workflow (`.github/workflows/screenshots.yml`, run by hand from the
Actions tab or with `gh workflow run screenshots.yml`) boots a headless API 35 `google_apis`
emulator on a hosted runner, runs the same script, and opens a pull request on
`chore/refresh-screenshots` with the changed images and README. That image is rootable, so both
clocks are pinned there and a same-day re-run is pixel-identical. Inputs: `screens` (subset),
`clock` (override the pinned instant), `dry_run` (artifacts only). Every run uploads the suite's
output directory as an artifact, which on failure contains a hierarchy dump and a raw frame per
failed screen. The PR is opened with the workflow token, so CI does not run on it, and the
repository setting *Allow GitHub Actions to create and approve pull requests* must stay on.

The canonical images come from that workflow; a local run against a phone is a preview, and
its content-area height differs by a few dozen pixels because of the phone's own bars.

### Remote builds on the homelab cluster

Gradle plus the Kotlin daemon peak at several gigabytes, and on a laptop that is also running
an emulator the kernel's OOM killer takes the build down. `scripts/remote-gradle.sh` moves the
heavy part to a long-lived pod on the Kubernetes cluster instead:

```bash
# One-off: create namespace, PVC and the build pod (pulls a few GB of SDK image the first time)
./scripts/remote-gradle.sh --setup

# Then use it like ./gradlew
./scripts/remote-gradle.sh lintDebug testDebugUnitTest
./scripts/remote-gradle.sh assembleDebug && adb install -r app/build/outputs/apk/debug/app-debug.apk

# Poke around in the pod's copy of the tree
./scripts/remote-gradle.sh --shell
```

Each run rsyncs the working tree into the pod (git-ignored files, `.git/` and build directories
excluded, so `local.properties` and `.env` never leave the machine), runs `./gradlew` there,
then syncs `app/build/outputs`, `app/build/reports` and `app/build/test-results` back. The
pod's Gradle user home and workspace sit on one PVC, so the second build is warm.

The manifests are in `util/k8s-build/matedroid-build.yaml`. This is developer tooling, not an
ArgoCD application: it is applied by hand and removed with `kubectl delete namespace
matedroid-build`. JVM sizes for the pod live in the `gradle.properties` the container writes
into its `GRADLE_USER_HOME`, which take precedence over the repository's; adjust them together
with the container's memory limit.

Tasks that talk to a device (`connected*AndroidTest`, `install*`, the screenshot suite) still
run locally, since adb and the emulator are here.

### Releasing

Releases are automated via GitHub Actions. When a release is published, the workflow builds the APK and attaches it to the release, and deploys to Google Play.

**Publishing to Play, and the one way it can go wrong.** The upload normally commits the edit
*and* sends it for review, so cutting a tag is the only manual step. But Google refuses to
auto-submit while the app has an unresolved review or policy issue — it answers "Changes
cannot be sent for review automatically", and because a failed commit discards the whole edit,
the upload goes with it. That is how v1.11.2's predecessor vanished: the job logged
"Successfully uploaded 1 artifacts" and left nothing behind.

The workflow therefore does three things rather than one:

1. Upload with `changesNotSentForReview: false` — auto-submit, no attention needed.
2. If that fails, re-upload with `changesNotSentForReview: true`. The bundle lands on the
   track and waits for **Publishing overview → Send for review** in the Console. Degrading to
   one click beats losing the release.
3. Ask the Play API what is actually on the track and fail if the version code isn't there —
   a green upload step is not by itself proof that anything persisted.

The job summary says which path ran, so "do I need to click anything?" is answered without
reading logs.

The recommended way to create releases is using the `/release` skill in Claude Code, which automates:
1. Version bumping in `app/build.gradle.kts` (versionCode and versionName)
2. Updating `CHANGELOG.md` with the release date
3. Creating Fastlane changelogs in all supported languages
4. Committing, tagging, and pushing
5. Creating the GitHub release

#### Fastlane Metadata

The Play Store listing is managed through Fastlane metadata in `fastlane/metadata/android/`:

```
fastlane/metadata/android/
├── en-US/           # English (default)
│   ├── title.txt
│   ├── short_description.txt
│   ├── full_description.txt
│   └── changelogs/
│       └── {versionCode}.txt
├── it-IT/           # Italian
├── es-ES/           # Spanish
├── ca-ES/           # Catalan
├── de-DE/           # German
└── zh-CN/           # Chinese (Simplified)
```

Each release requires a changelog file named `{versionCode}.txt` (e.g., `24.txt`) in all locale directories. The `/release` skill automatically creates translated changelogs for all supported languages.

#### Version Code

The `versionCode` is generated from Unix epoch / 10 via `scripts/bump-version-code.sh`. This produces a monotonically increasing integer with 10-second granularity, shared by both stable and nightly alpha releases. The scheme is safe until ~2650 (well within int32 range).

```bash
# Preview what the next versionCode would be
./scripts/bump-version-code.sh --dry-run

# Update build.gradle.kts with a new versionCode
./scripts/bump-version-code.sh
```

#### Nightly Alpha Builds

A GitHub Actions workflow runs daily at 04:00 UTC. If there are new commits on `main` since the last 24h, it builds and uploads an alpha AAB to the Google Play closed testing (alpha) track with version name `MAJOR.MINOR-alpha-YYYYMMDD`.

#### Manual Release

If releasing manually:

```bash
# 1. Bump versionCode
./scripts/bump-version-code.sh

# 2. Update versionName in app/build.gradle.kts
# 3. Update CHANGELOG.md with release notes
# 4. Create changelogs in fastlane/metadata/android/{locale}/changelogs/{versionCode}.txt
# 5. Commit and push

# 6. Create a release with GitHub CLI
gh release create v1.2.0 --generate-notes

# Or create a draft release to edit notes first
gh release create v1.2.0 --generate-notes --draft
```

#### Signing Configuration (Optional)

For release signing with a custom keystore, set these repository secrets:
- `KEYSTORE_BASE64`: Base64-encoded keystore file (`base64 -w0 your.keystore`)
- `KEYSTORE_PASSWORD`: Keystore password
- `KEY_ALIAS`: Key alias
- `KEY_PASSWORD`: Key password

Without secrets, the APK is signed with a debug keystore (fine for sideloading, not for Play Store).

### Development Workflow

1. Start your Android emulator or connect a device
2. Build and install: `make install`
3. View logs: `adb logcat | grep -i matedroid`

#### Makefile Targets

| Target         | Description                                     |
|----------------|-------------------------------------------------|
| `make build`   | Build debug APK                                 |
| `make install` | Build and install debug APK on connected device |
| `make run`     | Build, install, and launch the app              |
| `make clean`   | Clean build artifacts                           |
| `make test`    | Run unit tests                                  |

Or use Android Studio:
1. Open the project folder
2. Wait for Gradle sync
3. Click Run (green play button)

## Configuration

On first launch, you'll be prompted to configure your TeslamateApi connection:

1. **Server URL**: Your TeslamateApi instance URL (e.g., `https://teslamate-api.example.com`)
2. **API Token**: (Optional) If your instance requires authentication
