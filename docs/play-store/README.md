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

The app needs to know its server: set up `firebase.properties` first, as in
[firebase/README.md](../../firebase/README.md). Without it the app only talks to the emulators on
your own computer.

```powershell
.\gradlew.bat bundleRelease
```

Upload `app/build/outputs/bundle/release/app-release.aab`. With `keystore.properties` in place it
is signed with your upload key; without it the build uses the debug key, which Play rejects.
Turn on Play App Signing when the Console offers it.

The package name, `com.ganakya.fieldvisits`, can't change after the first upload. Change
`applicationId` in `app/build.gradle.kts` first if you want a different one.

A phone that has the APK from the GitHub release must uninstall it before installing from Play,
because the two are signed with different keys.

## 3. Store listing

**App name** (28/30)

```
Field Visits: Team Visit Log
```

**Short description** (78/80)

```
Your field team logs shop visits with photo and location, even with no signal.
```

**Full description**

```
Field Visits is for teams that visit shops. Agents log each visit in a few taps, often where there's no mobile signal. The owner sees where the team went, what was ordered, and what needs a second look.

FOR FIELD AGENTS
• Works without signal: every visit is saved on the phone first, and sends itself when the network is back.
• Quick to fill in: take a photo of the shop front, pick the shop, tap how it went, and save.
• Know what has been sent: each visit shows whether it has reached your company.
• Look back at the visits you've sent.

FOR OWNERS
• Today at a glance: visits, orders, and which agents are out.
• Every visit with its photo, place and time. Filter by agent, outcome or date, or search by shop.
• A map of each agent's route through the day.
• Worth a look: visits logged far from the shop, or with a photo that was used before.
• Reports for each agent, exported to Excel.
• Create an account for each agent, and remove them when they leave.

HARD TO FAKE
The photo must come from the camera, not the gallery. The location is saved with it, and visits can't be logged while a fake GPS app is on.

PRIVATE
Only the owner of a company sees its visits. Location is read only while a visit is being logged, never in the background. No ads and no analytics.

To start, the owner creates a company and gives each agent an email and password to sign in with.
```

**Release notes**

```
Field Visits is now for the whole team: agents log visits, and the owner sees them on a list, a map and in reports.
```

**Category:** Business. **Contact email:** your own. **Website:**
`https://github.com/Sumant-Mourya/field-visits`

## 4. Graphics

| Play Console field | File |
| --- | --- |
| App icon (512 × 512) | [icon-512.png](icon-512.png) |
| Feature graphic (1024 × 500) | [feature-graphic.png](feature-graphic.png) |
| Phone screenshots (1080 × 1920) | [screenshots/](screenshots/) |

The screenshots are taken by `ScreensTest`, with a made-up company and drawn shop fronts, and left in
`app/build/screens`. Ones from a real phone, with real shop photos, would sell the app better.

## 5. App content

| Question | Answer |
| --- | --- |
| Privacy policy | `https://github.com/Sumant-Mourya/field-visits/blob/main/PRIVACY.md` |
| Ads | No ads |
| App access | **Some functionality is restricted.** Give the reviewers an owner account and an agent account in the same company, made for them in the app, with a few visits logged |
| Content rating | Answer the questionnaire as a business/productivity app with none of the listed content. Users don't talk to each other or share content publicly. It comes out as Everyone/PEGI 3 |
| Target audience | 18 and over. Not designed for children |
| Account deletion page | `https://github.com/Sumant-Mourya/field-visits/blob/main/docs/delete-account.md` |
| Government app / financial features / health | No |
| Location permission | Foreground only. No background location, so no extra declaration |

Both links have to work before you submit, so this version must be on the `main` branch by then.

## 6. Data safety

- Does the app collect or share any of the required user data types? **Yes**
- Is all of the data encrypted in transit? **Yes**
- Which ways to create an account? **Username and password**
- Can users ask for their data to be deleted? **Yes**, with the account deletion page above

| Data type | Collected | Shared | Required | Why |
| --- | --- | --- | --- | --- |
| Name | Yes | No | Yes | App functionality, account management |
| Email address | Yes | No | Yes | App functionality, account management |
| User IDs | Yes | No | Yes | App functionality, account management |
| Precise location | Yes | No | Yes | App functionality, fraud prevention |
| Photos | Yes | No | Yes | App functionality, fraud prevention |
| Other user-generated content (shop, outcome, note) | Yes | No | Yes | App functionality |

None of it is processed only for a moment ("ephemerally"): it is stored. *Shared* is **No** because
Google stores the data on the app's behalf, and an agent's visits go to their own company, which is
what the app says it does and what the agent logs them for. Everything else on the form is **No**.

The app also asks Google Play whether there is an update. For that, Google's library reads the
phone's model details and the app's version, encrypted and not passed on
([Google's page](https://developer.android.com/guide/playcore/in-app-updates), under *Data safety*).
Google leaves it to each developer how to answer the form for this, so read that page first.

## 7. Testing before production

A personal developer account made after November 2023 has to run a closed test first: at least 12
testers, opted in for 14 days in a row. After that the Console lets you apply for production.

## 8. Every new version

1. Raise `versionCode` by one and set `versionName` in `app/build.gradle.kts`.
2. Build the bundle (step 2) and upload it.
3. In the `firebase` folder, tell people's phones about it:

   ```powershell
   node publish-update.js --notes "Faster map. Fixes the report totals."
   ```

Phones ask for it as soon as Google Play has it for them, not before. To make it compulsory, change
the word `optional` to `compulsory` in the version's document in Firestore. More about both in
[firebase/README.md](../../firebase/README.md#app-updates).
