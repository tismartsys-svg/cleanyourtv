# Fork notes: on-TV theme picker and a few extras

A fork of [Gathin23/cleanyourtv](https://github.com/Gathin23/cleanyourtv) (from commit `4f35765`),
built and tested on a **Xiaomi MiTV-MOOR2 (65"), Android TV 11**. It follows the answer to
[issue #4770](https://github.com/Gathin23/cleanyourtv/issues/4770): the picker lives in a fork.

![Theme picker](docs/fork/theme-picker.jpg)

## What it adds, all in Launcher settings

- **Theme picker** with a preview of each theme. The themes are copied from `themes/` into the APK at
  build time, so there is nothing to push from a computer.
- **Screensaver picker** with previews: the theme clock, Mystify (drifting polygons), Lights (soft
  coloured glows with a clock) and Lights 3D, adapted from
  [voodoolights-revisited](https://github.com/jseaber/voodoolights-revisited) (MIT, licence in
  `launcher/app/src/main/assets/lights3d`).
- **Font picker** for the launcher's own text: Outfit, Saira, Titillium Web, Rajdhani, Barlow Semi
  Condensed, Exo 2, Montserrat, Nunito, Atkinson Hyperlegible and Roboto. The bundled fonts are under
  the SIL Open Font License, from [google/fonts](https://github.com/google/fonts).
- **Idle time before the screensaver** (1 to 30 minutes).
- **European Portuguese** strings (pre-1990 spelling). They replace the project's Portuguese ones.
- **Home repair:** right after the launcher is updated, this TV could treat Home as translucent and
  leave the previous app drawn over it. Home now declares itself opaque every time it resumes.

## Size, network and permissions

- The APK is much bigger than the original (about 30 MB), because it carries the themes and fonts.
- `INTERNET` is added **only for the optional weather** on the Lights screensaver. Weather is off by
  default and then nothing is requested. When you set a place, one request goes to
  [Open-Meteo](https://open-meteo.com) with those coordinates, at most every 30 minutes.
- `WRITE_SETTINGS` is added for the idle time. Grant it once:

      adb shell appops set com.gathin.tvhome WRITE_SETTINGS allow

- No accounts, no analytics, no data collection.

## Build

JDK 17 and the Android SDK, in `launcher/`:

    ./gradlew assembleRelease

To have weather, add this to `launcher/local.properties` (git-ignored) before building:

    weather.place=Lisbon
    weather.latitude=38.72
    weather.longitude=-9.14
