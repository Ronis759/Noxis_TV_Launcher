# Noxis TV Launcher

[**English**](README.md) | [Русский](README.ru.md) | [Українська](README.ua.md)

A lightweight Android TV launcher in tvOS style: frosted glass, app tiles, weather, wallpapers, quick settings. No AndroidX, about 180 KB.

## Features
- App tiles: sorting, hiding, favorites, customizable grid (tile size, grid position, alignment, banner tiles or square icons, wrap-around scrolling)
- Wallpapers (photo, video, gradient) with adjustable blur, dim and saturation; wallhaven.cc online catalog; auto wallpaper rotation
- The Home button returns focus to the tile of the app you have just left
- Three levels of glass effect and tvOS-style animations (off by default)
- Weather (MET Norway, 7Timer, Bright Sky), units: metric / US / UK
- Network indicator with a crossed-out icon when there is no internet access
- Voice search via the app of your choice, VPN and DPI client shortcuts
- Parental control (PIN) and "Grandma mode"
- Launch an app or return home when waking from sleep, launch an app at device boot
- Font size (4 options), 12- and 24-hour clock
- Settings backup and restore
- Russian, English and Ukrainian languages (following the system language)

## Build
Requires JDK 17+ and the Android SDK (or Android Studio). The Gradle Wrapper is included.

```
gradlew assembleRelease
```

Without a `keystore.properties` file the apk is signed with the debug key. For your own signing create `keystore.properties` in the project root:

```
storeFile=path/to/key.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Origin
Based on [Simple TV Launcher](https://github.com/J0NGLES/Simple-TV-Launcher) (MIT, © 2026 J0NGLES), reworked under the Noxis brand. tvOS-style animations are based on code from [CleanYourTV](https://github.com/Gathin23/cleanyourtv) (MIT, © 2026 Gathin), license text: [licenses.txt](app/src/main/assets/licenses.txt).

## License
MIT, see [LICENSE](LICENSE).
