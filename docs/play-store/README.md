# Publishing on Google Play

Everything the Play Console asks for, ready to paste or upload.

## 1. Make your upload key (once)

Play needs the app bundle signed with your own upload key. It is a password-protected file that
proves later updates come from you. Keep it, and its passwords, out of this repo and backed up.

```powershell
New-Item -ItemType Directory -Force $HOME\keys
keytool -genkeypair -v -keystore $HOME\keys\field-visits-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

`keytool` asks for a password and your name. Then create `keystore.properties` in the project
folder. It is listed in `.gitignore`, so it is never committed:

```properties
storeFile=C:/Users/<you>/keys/field-visits-upload.jks
storePassword=<the password you chose>
keyAlias=upload
keyPassword=<the password you chose>
```

## 2. Build the bundle

```powershell
.\gradlew.bat bundleRelease
```

Upload `app/build/outputs/bundle/release/app-release.aab`. With `keystore.properties` in place it
is signed with your upload key; without it the build uses the debug key, which Play rejects.
Turn on Play App Signing when the Console offers it.

The package name, `com.fieldvisits.app`, can't change after the first upload. Change
`applicationId` in `app/build.gradle.kts` first if you want a different one.

A phone that has the APK from the GitHub release must uninstall it before installing from Play,
because the two are signed with different keys.

## 3. Store listing

**App name** (25/30)

```
Field Visits: Offline Log
```

**Short description** (70/80)

```
Log shop visits with a camera photo and location, even with no signal.
```

**Full description**

```
Field Visits is a simple log for field sales agents who visit shops, often where there's no mobile signal.

After each shop, tap Log visit, enter the shop name, pick how it went and add a note. Take a photo of the shop front with the camera, and the location is saved with it. The visit is saved on your phone straight away, and syncs by itself when the network is back.

• Works without signal: every visit is saved on the phone first. Nothing is lost if you close the app or the phone restarts.
• A photo and location with every visit: the photo must come from the camera, not the gallery, and the place it was taken is saved with it.
• Blocks fake visits: visits can't be logged while a fake GPS app is on.
• Know what has been sent: each visit shows whether it has synced. Anything waiting retries on its own, and a visit the server refuses can be sent again.
• Your data stays on your phone: no account, no ads, no analytics.

About this version
The sync server in this version is a demo built into the app, so visits never leave your phone. In Settings you can simulate no signal, make uploads fail or have the server refuse one, and watch the app retry.
```

**Release notes**

```
First release: log shop visits with a camera photo and location, even with no signal.
```

**Category:** Business. **Contact email:** your own. **Website:**
`https://github.com/Sumant-Mourya/field-visits`

## 4. Graphics

| Play Console field | File |
| --- | --- |
| App icon (512 × 512) | [icon-512.png](icon-512.png) |
| Feature graphic (1024 × 500) | [feature-graphic.png](feature-graphic.png) |
| Phone screenshots (1080 × 1920) | [screenshots/](screenshots/) |

## 5. App content

| Question | Answer |
| --- | --- |
| Privacy policy | `https://github.com/Sumant-Mourya/field-visits/blob/main/PRIVACY.md` |
| Ads | No ads |
| App access | All functionality is available without special access (no login) |
| Content rating | Answer the questionnaire as a business/productivity app with none of the listed content. It comes out as Everyone/PEGI 3 |
| Target audience | 18 and over. Not designed for children |
| Data safety: does the app collect or share user data? | **No.** Visits, photos and locations are stored only on the phone. Nothing is sent off the phone: the sync server in this version runs inside the app |
| Data safety: is data encrypted in transit? | Nothing is transmitted |
| Data safety: can users ask for their data to be deleted? | Yes: uninstall the app or clear its storage |
| Government app / financial features / health | No |
| Location permission | Foreground only. No background location, so no extra declaration |
