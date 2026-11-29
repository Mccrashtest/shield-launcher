# Shield Launcher

A custom home screen for the NVIDIA Shield TV (Android TV 11), with:

- a sidebar: Home, Smart home, Movies & shows, Music, Games, Settings
- your favourite apps as their own TV banners, in a fixed order:
  Apple TV, HBO Max, YouTube, Twitch, Ziggo, Spotify, Prime Video, Disney+, Netflix, VLC
- a Smart home section that controls Home Assistant scenes and devices on your home network
- no ads and no sponsored rows

Every push to `main` builds a new APK with GitHub Actions and publishes it as a release.

## Install on the Shield

1. Install **Downloader** from the Play Store on the Shield, and allow it under
   Settings → Device Preferences → Security & restrictions → Unknown sources.
2. In Downloader, enter:
   `https://github.com/Mccrashtest/shield-launcher/releases/latest/download/shield-launcher.apk`
3. Install it. The same link always gives the newest build, and installing it updates the old one.

## Make it the Home screen

The stock launcher has to be switched off once, using adb (for example from Termux on the Shield):

```
adb shell pm disable-user --user 0 com.google.android.tvlauncher
```

Press Home and the Shield Launcher opens. To go back to the stock home screen:

```
adb shell pm enable com.google.android.tvlauncher
```

## Home Assistant

Open **Settings** in the launcher and enter your Home Assistant address (for example
`http://homeassistant.local:8123`) and a long-lived access token
(Home Assistant → Profile → Security → Long-lived access tokens).
The token is stored on the Shield only, never in this repository.

By default the Smart home section shows all scenes, scripts, lights, switches, fans, covers and
input booleans. To choose exactly what appears, list entity IDs in the third field,
for example `scene.movie_night, light.living_room`.
