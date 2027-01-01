## Unofficial OneUI Design Library (OneUI 9, 8, 7 & 6)

This design lib is consists of custom components intended to complement and integrate with both [SESL Android Jetpack Modules](https://github.com/tribalfs/sesl-androidx?tab=readme-ov-file#sesloneui-android-jetpack-unofficial)
and [SESL Material Components for Android](https://github.com/tribalfs/sesl-material-components-android?tab=readme-ov-file#sesloneui-material-components-for-android-unofficial).

## Usage
- Moving an app from One UI 8? See the [migration guide](MIGRATION.md).
- Declare the needed github maven and authentication for [SESL Android Jetpack Modules](https://github.com/tribalfs/sesl-androidx?tab=readme-ov-file#sesloneui-android-jetpack-unofficial)
  and [SESL Material Components for Android](https://github.com/tribalfs/sesl-material-components-android?tab=readme-ov-file#sesloneui-material-components-for-android-unofficial)
  dependencies to your project following their usage guide. Then add the following next:

```
repositories {
  //other remote repositories
  
   maven {
      url = uri("https://maven.pkg.github.com/tribalfs/oneui-design")
      credentials {
          username = "<gh_username>"
          password = "<gh_access_token>"
      }
   } 
}
```

```
dependencies {
  //sesl and other dependencies
  //For OneUI 9 - must use sesl9 dependencies
  implementation("io.github.tribalfs:oneui-design:0.10.2+oneui9")
  
  //For OneUI 8 - must use sesl8 dependencies
  implementation("io.github.tribalfs:oneui-design:0.9.20+oneui8")
  
  //For OneUI 7 - must use sesl7 dependencies
  implementation("io.github.tribalfs:oneui-design:0.7.12+oneui7")
    
  //For OneUI 6 - must use sesl6 dependencies
  implementation("io.github.tribalfs:oneui-design:0.6.3+oneui6")
}
```

- Add the the following to your app's AndroidManifest file:
```xml
<application
        ...
        android:theme="@style/OneUITheme">

        <!-- This enables your app to apply the OneUI device's color palette.
         Note: android:value corresponds to the filename of the xml file
         that needs to be added to the res/xml folder. Filename can be different.-->
        <meta-data
            android:name="theming-meta"
            android:value="theming_meta_my_app" />

</application>
```

- Create the theme metadata xml file (e.g. theming_meta_my_app.xml) with the following content and add it to the app's res/xml folder:

```xml
<?xml version="1.0" encoding="utf-8"?>
<ThemeMetaData FormatVersion="1.3" GuideVersion="1.4">
  <AppMetaData Name="<Any name>" TargetApi="21" TargetPackageName="<app.package.name>" VersionCode="1" VersionName="">
    <Include RefName="SESL" />

  </AppMetaData>
</ThemeMetaData>
```
  `TargetPackageName` must be the app's final application ID, including any `applicationIdSuffix`.

- Optional: to make another color follow the palette, add a `<Property>` for it below the `Include`:

```xml
<Property
  Comment="FAB background"
  DefaultValue="#fcfcff"
  DestAttribName="oui_des_fab_bg_tint_color"
  UID="myapp-1"
  ValueRef="13-5-5"
  ValueType="BgColor" />
```
  - `DestAttribName`: the name of the color resource.
  - `UID`: your own prefix plus a different number for each property (`myapp-1`, `myapp-2`, …). If another app uses the same prefix, One UI 9 ignores the whole file.
  - `ValueRef`: the palette color to use:

    | `ValueRef` | Palette color |
    |---|---|
    | `1-A` | Primary |
    | `24-E` | Dark primary |
    | `1-1-1` | Screen background |
    | `1-1-3` | App bar title |
    | `1-1-4` | Secondary text |
    | `1-7-1` | Button background |
    | `62-20-8` | Content box background |
    | `13-5-5` | FAB background |

- <a href="https://tribalfs.github.io/oneui-design/">API documentation (WIP)</a>

### Sample apps
- <a href="https://github.com/tribalfs/oneui-design/tree/main/sample-app"> OneUI9 Sample (widgets showcase)</a> | <a href="https://github.com/tribalfs/oneui-design/raw/main/sample-app/release/sample-app-release.apk">Download APK</a>
- <a href="https://github.com/tribalfs/oneui-design/tree/oneui8/sample-app"> OneUI8 Sample (widgets showcase)</a> | <a href="https://github.com/tribalfs/oneui-design/raw/oneui8/sample-app/release/sample-app-release.apk">Download APK</a>
- <a href="https://github.com/tribalfs/oneui-design/tree/oneui7/sample-app"> OneUI7 Sample (widgets showcase)</a> | <a href="https://github.com/tribalfs/oneui-design/raw/oneui7/sample-app/release/sample-app-release.apk">Download APK</a>
- <a href="https://github.com/tribalfs/oneui-design/tree/oneui6/sample-app"> OneUI6 Sample (widgets showcase)</a> | <a href="https://github.com/tribalfs/oneui-design/raw/oneui6/sample-app/release/sample-app-release.apk">Download APK</a> 

### Projects using this lib (Add yours too!)

- [<img src=".github/app_icons/accountant.png" width="24" height="24" align="top" alt="">&nbsp; Accountant: Personal finance, the double-entry way — made easy](https://play.google.com/store/apps/details?id=com.tribalfs.acct)
- [<img src=".github/app_icons/galaxy_maxhz.png" width="24" height="24" align="top" alt="">&nbsp; Galaxy MaxHz](https://github.com/tribalfs/GalaxyMaxHzPub)
- [<img src=".github/app_icons/pixels.png" width="24" height="24" align="top" alt="">&nbsp; Pixels: Resolution+DPI Changer](https://play.google.com/store/apps/details?id=com.tribalfs.pixels)
- [<img src=".github/app_icons/box_score.png" width="24" height="24" align="top" alt="">&nbsp; Box Score: Game Score Tracker](https://play.google.com/store/apps/details?id=com.tribalfs.scorer)
- [<img src=".github/app_icons/realtime_fps.png" width="24" height="24" align="top" alt="">&nbsp; Real-time FPS Monitor](https://play.google.com/store/apps/details?id=com.tribalfs.realtimefps)
- [<img src=".github/app_icons/ecoin_wallet.png" width="24" height="24" align="top" alt="">&nbsp; ECOIN Wallet: Crypto DeFi, BTC](https://play.google.com/store/apps/details?id=org.ecoinwallet)
- [<img src=".github/app_icons/oneurl.png" width="24" height="24" align="top" alt="">&nbsp; OneURL - URL Shortener (QR)](https://play.google.com/store/apps/details?id=de.lemke.oneurl)
- [<img src=".github/app_icons/get_icon.png" width="24" height="24" align="top" alt="">&nbsp; Get Icon](https://play.google.com/store/apps/details?id=de.lemke.geticon)
- [<img src=".github/app_icons/sudoku.png" width="24" height="24" align="top" alt="">&nbsp; Sudoku with OneUI-Design](https://play.google.com/store/apps/details?id=de.lemke.sudoku)
- [<img src=".github/app_icons/nak_buch.png" width="24" height="24" align="top" alt="">&nbsp; NAK Buch (Gesang,Chorbuch,...)](https://play.google.com/store/apps/details?id=de.lemke.nakbuch)

### Credits
- [Google](https://developer.android.com/jetpack) for their Jetpack and Material Components libraries.
- [Samsung](https://www.samsung.com/) for their awesome OneUI Design.
- [Yanndroid](https://github.com/Yanndroid) and [Salvo Giangreco](https://github.com/salvogiangri) who created the [OneUI4 Design library](https://github.com/OneUIProject/oneui-design) where this repository came from. 
