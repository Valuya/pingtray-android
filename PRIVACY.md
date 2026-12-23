# pingtray for Android: privacy policy

Last updated: 23 December 2026. Published by Valuya SRL, Belgium.

pingtray has no account, no advertising, no analytics and no server of ours.
We receive nothing from the app.

## What the app records

- **Location.** Precise and approximate positions, also while the app is
  closed or not in use, to show on a map where the connection was good or bad.
  A notification is shown the whole time. "Measure in the background" in the
  settings stops it, and so does removing the location permission.
- **Network measurements.** Response times of the destinations in the settings.
- **Notes** you type.

All of it is kept in the app's own storage on the phone for about 180 days.
Positions still waiting to reach your computer are kept until they do.
Uninstalling the app, or clearing its data in Android's
settings, deletes everything.

## What leaves the phone

- **Positions, to your own computer, only if you set it up** by scanning the
  code shown by pingtray on that computer and confirming. The address is yours.
  They are encrypted on the way, and the app accepts only the certificate of
  the computer whose code you scanned (or, for an address you typed with
  `https://`, a certificate valid on the web). They are never sent
  unencrypted. Versions before 0.3 did not encrypt them unless the address
  started with `https://`.
- **Pings and small web requests to the destinations in the settings** (at
  first Google and Cloudflare). They carry no personal data, but like any
  request they show your IP address to that service.
- **Map images** come from OpenStreetMap when you open the map: its servers
  see your IP address and the area shown.

Nothing is sold or shared with anyone else.

## Contact

apps@valuya.be, https://www.valuya.be
