# pingtray for Android

**Where is your connection good, and where is it bad?** pingtray measures it all
day, in the background, and shows it on a graph and on a map of your trips.

<p>
<img src="store/screenshots/en/1-graph.png" alt="Graph of the last hour, with two bad moments and notes" width="260">
<img src="store/screenshots/en/2-map.png" alt="Map of a trip in Brussels, coloured by connection quality" width="260">
<img src="store/screenshots/en/3-settings.png" alt="Settings: measure in the background, save battery, destinations" width="260">
</p>

- **Graph**: pings and small web requests, with the spread, not just an average.
- **Map**: your route, coloured by connection quality.
- **Notification**: the current response time and the last 5 minutes.
- **Easy on the battery**: rarer measurements with the screen off, GPS off while
  you stay in one place.
- **Yours**: no account, no ads, no analytics; everything stays on the phone.
- **With your computer**: it can send your positions, encrypted, to
  [pingtray for Linux](https://github.com/Valuya/pingtray), and only there.

[**Download the APK**](https://github.com/Valuya/pingtray-android/releases/latest)
(Android 10 or later) · MIT licence

*The trip in these pictures is simulated.*

## Install

Install the APK of the [latest release](https://github.com/Valuya/pingtray-android/releases/latest),
then allow notifications and the precise location. One switch in the settings
stops everything.

## Graph

- Pings are real ICMP, through Android's unprivileged ping sockets. The web
  request is a HEAD on a fresh connection, timed per phase: DNS, connect, TLS,
  answer.
- Tap a curve to make it the reference: it gets the smoke, in the style of
  SmokePing, and the others become faint lines. Ping and HTTP have separate
  scales.
- Pinch to zoom, drag to scroll, tap for the details of a moment.

## Map

The track is coloured by connection quality, and dotted where the route between
two positions is unknown.

## Notes

What the graph cannot know: a crowded train, a tunnel, the Wi-Fi on board. Notes
show on the graph and in its details.

<img src="store/screenshots/en/4-notes.png" alt="Notes such as Wi-Fi on board, tunnel, crowded train" width="260">

## Send positions to your computer

1. On the computer, in pingtray, open *Settings… → Phone positions* and show the
   QR code.
2. Scan it with the phone's camera and open the link with pingtray. The app
   shows the address; tap *Send*.

Positions are always encrypted, and only that computer can receive them. This
needs pingtray 0.2 or later on the computer. After an update of the app from
0.2, scan the code once again.

While the computer is out of reach, positions wait on the phone and are sent
later.

## Battery

With "Save battery" (on by default), when the screen is off and the phone is
not charging: a ping every 10 s and an HTTP probe every minute, all at the
same moment so that the radio wakes once. After 5 minutes in one place the GPS
is switched off until the motion sensor reports a move; meanwhile the known
position is sent again about every 5 minutes, so that the computer knows it
still holds.

## Privacy

[What is recorded and where it goes](PRIVACY.md).

## Build

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

The `play` flavour is the one for Google Play: it cannot start by itself
after a restart of the phone, a notification asks to resume instead.

## Licence

[MIT](LICENSE)
