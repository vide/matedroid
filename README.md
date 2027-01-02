# MateDroid

<p>
<a href="https://f-droid.org/packages/com.matedroid/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80" align="left"></a>
<a href="https://play.google.com/store/apps/details?id=com.matedroid"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80" align="left"></a>
<a href="https://buymeacoffee.com/vide"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="60" align="right"></a>
</p>
<br clear="all">

A native Android application for viewing Tesla vehicle data from your self-hosted [Teslamate](https://github.com/adriankumpf/teslamate) instance via the [TeslamateApi](https://github.com/tobiasehlert/teslamateapi).

**DISCLAIMER**: This app has been *vibe-coded*

## Features

- **Dashboard** - Real-time vehicle status at a glance with 3D car image matching your vehicle's color and wheels. Long tap it to change the picture.
- **Notifications** - Sentry events notification, tyres pressure alert, live notification of the drive to a destination, and Live notification (Android 16+) of charging sessions.
- **Widget** - Home/lock screen widget for easy and safe read-only access to your car status. No more trunks opened due to a misstap!
- **Stats for Nerds** - Tap car image for advanced statistics: records, extremes, AC/DC ratio and much more!
- **Charging History** - View all charging sessions with statistics and charts
- **Charge Details** - Interactive map and detailed power/voltage/temperature charts
- **Drive History** - Track trips with efficiency metrics and route visualization
- **Battery Health** - Monitor battery degradation over time
- **Software Updates** - Track update history
- **Visited countries stats** - Show your friends all the places you visited with your car!
- **Car color based themes** - Light/dark themes with palette based on the car color
- **Multi-language** - Available in English, Italian, Spanish, Catalan, German, and Chinese (Simplified)
- **Demo mode** - Try the whole app on a year of sample data before setting up Teslamate
- **Backup & restore** - Save everything that only lives on your phone — the trips you merged yourself, the sentry alerts and your settings — into one file, and share it wherever you like. Put it back on any phone.

### Gallery

<!-- screenshots:start -->
<p>
<img src="docs/screenshots/main-dashboard.jpg" alt="Main dashboard" height="300">
<img src="docs/screenshots/battery-health.jpg" alt="Battery health" height="300">
<img src="docs/screenshots/mileage.jpg" alt="Mileage" height="300">
<img src="docs/screenshots/software-versions.jpg" alt="Software versions" height="300">
</p>
<p>
<img src="docs/screenshots/drives.jpg" alt="Drives" height="300">
<img src="docs/screenshots/drive-details.jpg" alt="Drive details" height="300">
<img src="docs/screenshots/charges.jpg" alt="Charges" height="300">
<img src="docs/screenshots/charge-details.jpg" alt="Charge details" height="300">
</p>
<p>
<img src="docs/screenshots/current-charge.jpg" alt="Current charge" height="300">
<img src="docs/screenshots/stats-for-nerds.jpg" alt="Stats for nerds" height="300">
<img src="docs/screenshots/visited-countries.jpg" alt="Visited countries" height="300">
</p>
<!-- screenshots:end -->
<p>
<img src="app/src/main/res/drawable-nodpi/widget_preview.png" alt="Home screen widget" height="200">
</p>

### Feature Guide

#### Dashboard

Your car at a glance: live status, battery level, location on a map (swipe it for the energy consumed since your last charge), tire pressures, and quick access to all the other sections. Set a destination in the car and the map tells you where it is heading, how long is left, and what the battery will be down to when it gets there. The 3D car image matches your actual color, trim, and wheels — tap it for stats, long-press to change the angle. When charging, the battery card comes alive with real-time power and ETA.

#### Charges & Drives

Both screens follow the same pattern: pick a time range, get a summary, swipe through interactive charts, and scroll the full history. Charges can be filtered by AC/DC and track cost. Drives can be filtered by distance category (commute, day trip, road trip), show efficiency metrics and are all drawn together on one map. Any drive, trip, filtered list, year or set of records can be shared as an image, with the format and the data you choose. Tap any chart bar for its exact value.

#### Mileage

Yearly distance overview that you can drill down into: year → month → day → individual drives. Each level shows its own chart and stats. Great for spotting trends or remembering that one road trip.

#### Stats for Nerds

A trophy room for your car. Three headline cards up top — top speed, most distance in a day, biggest charge — then an engraved plaque with the driving and charging totals the dashboard doesn't already show, including how much of your energy came from AC and how much from DC. Every other personal record sits on a shelf for Drives, Battery, Weather & Altitude or Misc, two trophies to a row, each one a tap away from the drive, charge or day behind it. Filter by year or go all-time.

#### Battery Health

How your battery is holding up, drawn as a battery cell: the outline is the pack when new, the fill is what is usable now with the estimated health printed into it, and the hatched sliver above is what was lost, with the lost percentage printed on it. The figures hang off the drawing on leader lines — capacity in kWh on one side, range at 100% on the other — with the rated efficiency below. A second card shows the readings right now: charge level and limit, whether the car is plugged in or charging, and the estimated, rated and ideal range.

#### Software Updates

Update history with installation dates, time between updates, and a chart of update frequency. The version that ran the longest gets a badge.

#### Visited Countries

Every country you've driven through, with flags, distance, energy, and charge count. Sort however you like and tap a country to see its regions.

#### Demo Mode

No Teslamate server yet? Tap **Try the demo** on the first setup screen and the app fills itself with a year of realistic sample data from a demonstration car — drives, charges, a live charging session, statistics, battery health and three countries visited. Everything works exactly as it would against a real server, because it runs the same code; a **Demo** badge sits next to the car name so sample data is never mistaken for your own. Leave it any time from Settings → Connection.

#### Theming & Notifications

The app themes itself based on your car's exterior color — every Tesla color has its own palette, in both light and dark mode. On Android 16+, you also get live charging notifications with real-time progress and tire pressure alerts in the background. Set a destination in the car and a notification follows the drive, with the time left, the arrival time and a map of where the car is and where it is going. Each kind of notification has its own Android channel, so you can silence one without losing the rest.

## Requirements

- Android 10 (API 29) or higher
- A running [Teslamate](https://github.com/adriankumpf/teslamate) instance
- [TeslamateApi](https://github.com/tobiasehlert/teslamateapi) deployed and accessible

**This projects needs Teslamate API to work**, it will not work just with plan Teslamate. Please follow the Teslamate API instructions and make sure it is working as expected before opening any issue, thanks!

## Installation

### From Release (Recommended)

Download the latest APK from the [Releases](https://github.com/vide/matedroid/releases) page and install it on your Android device.

### Build from Source

#### Prerequisites

- Java 17 or higher
- Android SDK (API 35)
- (Optional) Android Studio

#### Build Steps

```bash
# Clone the repository
git clone https://github.com/vide/matedroid.git
cd matedroid

# Build debug APK
./gradlew assembleDebug

# The APK will be at: app/build/outputs/apk/debug/app-debug.apk

# Or install directly to a connected device/emulator
./gradlew installDebug
```

## Development

Please see [DEVELOPMENT.md](docs/DEVELOPMENT.md) for more details on how this app was created and how to build and test it.

## License

This project is licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE) for details.

## Acknowledgments

- [Teslamate](https://github.com/adriankumpf/teslamate) - Self-hosted Tesla data logger
- [TeslamateApi](https://github.com/tobiasehlert/teslamateapi) - RESTful API for Teslamate
- [t-buddy](https://github.com/garanda21/t-buddy) - iOS app that triggered this development and was used as inspiration. Many kudos, it's a wonderful app and you should use it if you are on iOS!
