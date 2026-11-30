# Shield Launcher

A custom home screen for the NVIDIA Shield TV (Android TV 11), with:

- a sidebar: Home, 3D House, HA Dashboard, Movies & shows, Music, Settings
- "Continue watching": the last two shows from Android TV's Play Next list, opening straight into the show
- the date and time in the top right
- your favourite apps as their own TV banners, in a fixed order:
  Apple TV, HBO Max, YouTube, Twitch, Ziggo, Spotify, Prime Video, Disney+, Netflix, VLC
- two Home Assistant dashboards shown inside the launcher
- wallpapers: built-in ones and your own pictures, optionally changing on a timer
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

## Continue watching

The two cards at the top of Home show the last two shows from Android TV's **Play Next** list, which
streaming apps fill in themselves (not every app does). Reading that list needs a one-time permission;
in Termux run:

```
adb -s localhost:5555 shell pm grant io.github.mccrashtest.shieldlauncher com.android.providers.tv.permission.READ_EPG_DATA
```

If the cards say why they can't show anything, that message is the result of the experiment.

## Home Assistant dashboards

**3D House** and **HA Dashboard** open these pages inside the launcher:

- `http://192.168.178.134/3d-house/0`
- `http://192.168.178.134/dashboard-huis`

Log in once with your Home Assistant account; the login is remembered. Press **Back** to close a
pop-up on the dashboard, or to return to the menu. The addresses can be changed in the launcher's
Settings.

## Wallpapers

In the launcher's Settings:

- pick one or more built-in wallpapers (Midnight, Forest, Dusk, Ember)
- add your own pictures by web address, separated by commas. Pictures in Home Assistant's
  `config/www` folder are served at `http://192.168.178.134/local/<file name>`
- choose how often the wallpaper changes (off, 5 min, 15 min, 1 hour)
- choose how much the wallpaper is darkened, so text stays readable
