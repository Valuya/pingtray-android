# pingtray for Android

The phone side of [pingtray](https://github.com/Valuya/pingtray): network
latency measured where you are, and the phone's GPS for pingtray on the
laptop.

- Pings each destination (real ICMP, through Android's unprivileged ping
  sockets) and probes it over HTTP (a HEAD on a fresh connection, timed per
  phase: DNS, connect, TLS, answer), in a background service.
- Records the phone's GPS with the measurements, and sends the positions to
  pingtray on the laptop in OwnTracks' format, queued while the laptop is out
  of reach.
- A permanent notification shows the current latency and a SmokePing-style
  mini graph of the last 5 minutes.
- Graph: SmokePing-style smoke for the reference series (tap a curve to pick
  it), the others as faint step lines, ping and HTTP on separate scales,
  pinch to zoom, drag to scroll, tap for the details of a moment.
- Map: the track coloured by connection quality, dotted where the route
  between two positions is unknown.
- Notes: what the graph cannot know ("crowded train").

## Setup

Install the APK of the [latest release](https://github.com/Valuya/pingtray-android/releases/latest)
(Android 10 or later), allow location (precise) and notifications. To send positions to
pingtray on the laptop, scan the "set up pingtray for Android" QR code in
pingtray's settings (Phone positions) with the phone's camera. The app
shows the address and asks before it sends anything. Positions are always
encrypted, and only that computer can receive them; this needs pingtray 0.2 or
later on the laptop. After an update from 0.2, scan the code once again.

## Build

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

The `play` flavour is the one for Google Play: it cannot start by itself
after a restart of the phone, a notification asks to resume instead.

## Battery

With "Save battery" (on by default), when the screen is off and the phone is
not charging: a ping every 10 s and an HTTP probe every minute, all at the
same moment so that the radio wakes once. After 5 minutes in one place the GPS
is switched off until the motion sensor reports a move; meanwhile the known
position is sent again about every 5 minutes, so that the computer knows it
still holds.

## Privacy

[What is recorded and where it goes](PRIVACY.md).

## Licence

[MIT](LICENSE)
