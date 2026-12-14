# Live TV

Live TV player for Android phones, tablets and TVs (Android TV, Google TV). It plays live channels from an Xtream Codes
account. Optional XMLTV data shows the current and next programme. It ships without channels or
subscriptions.

- **Source:** Xtream account (server, username and password). Only live channels are used;
  title rows some panels put at the top of a category (`##### NAME #####`) are left out.
  Editing the source, an empty password keeps the current one when the server and username stay
  the same.
- **Screen:** on phones, the category picker, search and settings at the top; under them the
  channel playing (picture, then its logo, number and name); then the channel list. Turning the
  phone sideways opens the full screen and turning it upright again returns to the list (when
  auto-rotate is on); the full-screen button turns the phone to landscape. Choosing the channel already playing also opens the
  full screen. Back closes the full screen, then the picture, then the app. On wide screens
  (tablets in landscape, unfolded foldables) the categories stay in a column, with the picture
  and the programme now and next above the channels; tablets turn freely and open the full screen
  with its button. The full screen is only for watching: channels are chosen on the main
  screen. Leaving the app while a channel plays keeps it in a
  picture-in-picture window (with a spinner while it reconnects, or a short notice when it
  fails); closing the window stops it.
- **TV:** on the TV home screen (banner), laid out like a tablet held sideways, never turned. With
  the remote: OK on the picture above the list opens the full screen; there, OK goes into the
  controls (back on the picture when they hide), Up/Down and CH+/CH− change to the next or
  previous channel of the list, or of the channel's own category when it came from the search
  (round at the ends), and show its name, Play/Pause pauses. Home stops the channel: no small
  window on TVs. A ring marks the channel row and category the
  remote is on, and every other button has a stronger focus shade; touch screens show neither.
  A favourite is the star at the end of the row (Right, then OK).
- **Player:** Media3 ExoPlayer 1.9 (MPEG-TS and HLS): the device's video decoders (software ones
  when hardware decoding is off), FFmpeg for the audio the device cannot decode, audio and
  subtitle tracks, Fit or Fill (kept between launches), stream information. One player and one video
  surface serve the picture above the list, the full screen and the small window: going from one
  to another only resizes the picture, without reconnecting or waiting for it.
  Pause closes the stream and "Go live" opens it again at the live point; a call, another app
  taking the sound or unplugged headphones pause too. A stream the provider ends is reopened at
  once (at most once a minute). Playback that stops advancing for 20 s (or does not start
  within 40 s) counts as a failure; a failed stream is tried again every 15 s, up to 4 times in a
  row (the count starts again once playback advances). The playback position is watched, not
  the video frames: a still picture over moving sound is not detected.
  The screen is never asked for the video's refresh rate by Media3 (on Android 14 TVs with QMS
  that switched it on every channel and froze the picture). On TVs, "Match the frame rate"
  (off by default) switches the display mode to one whose refresh rate is a whole multiple of the
  channel's frame rate (50 Hz for 25 fps), at the same resolution; MPEG-TS streams rarely state
  it, so it is measured from the frames' times.
  Leaving the app closes the stream; back on screen it opens again. The stream format (MPEG-TS
  by default, or HLS) is the one chosen in the settings. "Previous channel" switches between the
  last two channels chosen. The settings and the setup close the stream; back from the settings,
  the channel opens again at the live point (the sound as it was). The app opens on the channel
  watched last.
- **Programme information:** one choice of source: off (default), the provider's XMLTV feed
  (Xtream `xmltv.php`) or an XMLTV address of your own (gzip accepted). A download replaces the
  stored guide only once it is complete. Changing the source erases the previous guide at once.
  Channels are paired by guide id, then by name; a paired channel shows the guide's logo when the
  guide has one (`<icon>`), else the provider's. A refresh keeps each channel's pairing until the
  guide is downloaded again, right after it. After a failed automatic download the next one waits
  an hour (the sync button does not). The hours can be corrected in whole hours (−12 to +12),
  without a new download.
- **Library:** favourites (with a reorder mode), pinned categories, a channel search, and an automatic refresh of the channels
  every 12 hours while the app is on screen.
- **Interface:** Material 3 components, dark scheme built on the app's blue, Inter type.

The account is kept in the app's private storage (not encrypted, never backed up). Credentials
are sent to the provider with every request (Xtream puts them in the addresses) and travel in
clear text on http servers. The channel lists, the guide and the stream follow the provider's
redirects, http or https.

## Code

Under `app/src/main/java/io/github/pdjm/livetv/`:

- `data/`: the account and its channels (`ChannelRepository`, Xtream client and parser), the guide
  (`epg/`), settings (with the account), and `SyncCoordinator` (refresh and guide downloads, one at
  a time).
- `player/`: the Media3 engine (`LivePlayer`, with audio focus) and `PlaybackController`, the one
  place for what plays: channel chosen, previous channel, pause, the settings setting it
  aside, retries and the watchdog. It lives as long as the app.
- `ui/`: `AppViewModel` (screens, account setup, erase), `HomeViewModel` (categories, favourites,
  search, guide rows), `SettingsViewModel` (the settings screens), `AppRoot` (which screen),
  `WindowBehaviour` (orientation, screen on, picture-in-picture, TV), `RefreshRate` (display
  mode for the frame rate), `VideoLayer` (the one video
  surface, beneath the screens) and the screens.

## Build

Requirements: JDK 17 and the Android SDK (API 37). Then:

```sh
./gradlew testDebugUnitTest      # JVM tests
./gradlew assembleDebug          # app/build/outputs/apk/debug/
```

GitHub Actions runs the tests and a debug build. Pushes and manual runs on `main` build a
signed APK (ARM, 64 and 32 bits: many TV boxes run 32-bit apps) as the `live-tv-apk` artifact when the signing secrets
are configured; without them no APK is published.

UI names describe their role: `AppColors`, `AppIcons`, and `*Screen` destinations. Sizes are in dp and sp. The theme defines one font family; the app root paints the main background.
Keep resource names and both translations in sync.

Diagnostics: `adb logcat -s LiveTvDiag` (format, decoders, failures with the HTTP status; no
address). Media3's own log can include a stream address with the username and password (an HLS
playlist, for one): release builds turn it off; debug builds keep it.

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE). This app reuses code from
[Nyx Player](https://github.com/kunai974/nyx-player) (GPL-3.0), whose authors ask modified
versions to use their own name and logo.

Font: Inter, under the SIL Open Font License 1.1 (see [licenses](licenses)).

The video engine is [AndroidX Media3](https://github.com/androidx/media) (Apache 2.0), with the
FFmpeg audio decoder built by the Jellyfin project
([jellyfin-androidx-media](https://github.com/jellyfin/jellyfin-androidx-media),
`org.jellyfin.media3:media3-ffmpeg-decoder`, GPL-3.0).

## Signing

Release APKs are signed with one fixed key, so each new APK installs as an update of the
previous one. The key is not in the repository: it lives in two GitHub Actions secrets,
`LIVETV_KEYSTORE` (the PKCS12 keystore in base64, alias `livetv`) and `LIVETV_KEYSTORE_PASSWORD`.
Without them CI publishes no APK. Keep a copy of the key: Android refuses to
update the app with an APK signed by any other key. On CI the version code is the GitHub Actions
run number (renaming or moving the workflow starts it again); the version name ends with it.
