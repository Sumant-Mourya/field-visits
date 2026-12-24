# Field Visits — works without signal

An Android app for a field agent who visits small shops all day. They log each visit on their
phone (shop name, how it went, a note, a photo of the shop front taken with the camera, and the
GPS location where it was taken), see today's visits, and can trust that nothing is lost when
the network drops.

Kotlin · Jetpack Compose (Material 3) · Room · WorkManager · Coil

<p>
  <img src="docs/screenshots/welcome.png" width="190" alt="Welcome screen on the first launch">
  <img src="docs/screenshots/offline.png" width="190" alt="No signal: new visits wait on the phone">
  <img src="docs/screenshots/visits.png" width="190" alt="Signal back: all visits synced">
  <img src="docs/screenshots/log-visit.png" width="190" alt="Log a visit: camera photo, with the location saved automatically">
  <img src="docs/screenshots/detail.png" width="190" alt="Visit detail: sync attempts, last error and the location">
  <img src="docs/screenshots/settings.png" width="190" alt="Settings: sync now, and the controls for testing the sync">
  <img src="docs/screenshots/fake-gps-blocked.png" width="190" alt="A fake GPS app is on: the form is blocked">
</p>

**Try it on a phone:** [download field-visits.apk](https://github.com/Sumant-Mourya/field-visits/releases/latest/download/field-visits.apk) (Android 8.0+, needs a camera).
See [Run it](#run-it).

**Demo video (5 min):** [docs/demo.mp4](docs/demo.mp4). Recorded on an API 35 emulator with the
1.1.0 release APK. A caption at the top names each step:

1. Open the form and allow location. Saving an empty form shows what's required. Fill it in and
   take the photo with the camera. The location is saved with it. Save: *Synced*. The fake
   server fails 30% of uploads by default, so a retry may show first.
2. Aeroplane mode on. Another visit is logged with a camera photo, and the location still works
   with no signal. It waits on the phone (*Waiting to sync*).
3. The app is force-stopped and reopened. The visit is still there.
4. Aeroplane mode off. It syncs by itself.
5. In the test panel (under **Settings** since 1.2.0), the server is set to refuse the next
   upload. That visit shows *Rejected by server* and isn't retried. **Send again** in its detail
   sheet gets it through.
6. A fake GPS app is switched on (from adb, as the mock location app). The form shows *Visits
   are blocked on this phone* and the camera is locked. With it off, **Check again** unlocks it.

## Run it

**Quickest: install the APK.** On an Android 8.0+ phone with a camera, download
[field-visits.apk](https://github.com/Sumant-Mourya/field-visits/releases/latest/download/field-visits.apk) from the
[latest release](https://github.com/Sumant-Mourya/field-visits/releases/latest) and open it.
Android asks you to allow installs from your browser the first time. It's the release build,
shrunk with R8 to about 2 MB, and signed with the standard Android debug key rather than a store
key, so Play Protect may say it doesn't recognise the app. A newer APK installs over an older
one and keeps the visits. The server is a stub inside the app, so nothing you enter leaves the
phone.

**Or build it.** You need Android Studio (or JDK 17+ and the Android SDK with `ANDROID_HOME`
set) and an emulator or phone on Android 8.0+. Start an emulator, then from the project folder:

```bash
./gradlew installDebug        # Windows: gradlew.bat installDebug
./gradlew assembleRelease     # the small APK from the release page, in app/build/outputs/apk/release
./gradlew bundleRelease       # the bundle for Google Play, signed with your upload key
```

Open **Field Visits** on the emulator. Or open the folder in Android Studio and press Run.

**Publishing on Google Play:** [docs/play-store](docs/play-store/README.md) has the steps (your
upload key, kept out of git, and the bundle), the listing text, the icon, feature graphic and
screenshots, and the answers for the App content and Data safety forms. The privacy policy is
[PRIVACY.md](PRIVACY.md).

Tests:

```bash
./gradlew test                    # sync, retry, form, location and photo rules; JVM only
./gradlew connectedAndroidTest    # Room on real SQLite, the upgrade, photo shrinking; needs an emulator
```

## Try the offline part

1. On the first launch, tap **Get started**. Then tap **Log visit** and allow location. Take the
   shop photo (the location is saved with it), fill in the rest, and save. The visit shows **Syncing**, then **Synced**. On an emulator, set its
   location in *Extended controls → Location*, or run `adb emu geo fix 77.2167 28.6315`.
2. Turn on aeroplane mode, or open **Settings** (the gear at the top) and, under **Test the
   sync**, switch on **Simulate no signal**. Log two or three visits. A banner says there's no signal, and each
   visit shows **Waiting to sync** or **Not sent, will retry**.
3. Swipe the app away and open it again. The visits are still there.
4. Turn the network back on. The visits sync by themselves, even with the app closed.
5. In Settings, raise the **server failure rate** to watch failed uploads retry with
   back-off. Tap a visit to see its attempts and last error, or pull down to retry now.
6. In Settings, switch on **Reject the next upload** and log a visit. The server answers
   400, and the visit shows **Rejected by server**. It is not retried, because retrying a refused
   visit can't help. Tap it and press **Send again**: it syncs.

## Try the fake-GPS block

On an emulator, act as a fake-GPS app from the command line. Keep the last line running, since a
fake-GPS app keeps sending positions too:

```bash
adb shell appops set com.android.shell android:mock_location allow
adb shell cmd location providers add-test-provider gps
adb shell cmd location providers set-test-provider-enabled gps true
while true; do adb shell cmd location providers set-test-provider-location gps --location 28.7041,77.1025; sleep 1; done
```

Open **Log visit**. A red banner says visits are blocked, and the camera button is locked. Stop
the loop and run `adb shell cmd location providers remove-test-provider gps`, then tap **Check
again**: the form unlocks.

## Why the photo and location are required

A visit only counts if the agent was really at the shop, so the app makes a visit hard to fake:

- **A shop-front photo is required, and it can only come from the camera.** There is no gallery
  option on purpose. A gallery picture could be an old one, or one someone else sent, so it would
  prove nothing. The camera writes the photo straight into the app's private storage.
- **The location is recorded automatically when the photo is taken.** The app takes a fresh fix
  and saves the coordinates, the accuracy and the fix's own time with the visit. It asks GPS and
  Wi-Fi/network location at the same time. GPS needs no mobile signal, so this works offline
  too, and Wi-Fi location covers the agent indoors, where GPS often gets nothing. It never uses a
  "last known" location, which could be from somewhere else earlier in the day. Retaking the
  photo takes a new fix.
- **A visit can't be saved without both.** If location is off or not allowed, the form says so
  and offers a button to fix it.
- **A fake GPS app blocks the form.** When the form opens, the app takes a fix to check the
  phone. If the fix comes from a fake-GPS app (any app chosen as the mock location app in
  Developer options), or the phone's clock is more than 10 minutes off GPS time, a banner says
  visits are blocked. The camera button and Save stay locked until the problem is fixed and
  checked again. If faking shows up right after a photo, that photo is thrown away and has to be
  taken again.
- **The fix has to be good enough to prove something.** Precise location must be allowed
  ("approximate" is about 2 km out), and the fix must be within 100 m accuracy and at most
  2 minutes old. These rules are in `LocationRules`, which is unit-tested.
- The location is uploaded with the visit, so the server can check it against where the shop
  is. The visit's detail sheet shows it, with a link to open it on a map.

## How it works

```
 Compose screens ──► ViewModels ──► VisitRepository ──► Room (visits table)   ◄── the truth
                                          │
                                          └─► SyncScheduler ──► WorkManager ──► SyncWorker
                                                                                    │
                                                         SyncEngine ◄───────────────┘
                                                             │
                                                             └─► VisitApi  (FakeVisitApi stub)
```

- **The phone is the source of truth.** Saving a visit writes it to Room and nothing else; the
  network is never on the save path. The screens read from the database through `Flow`, so what
  the agent sees is what is stored. The list shows today's visits, plus any from earlier days
  that still haven't synced, under *From earlier days*, so nothing waiting is ever out of sight.
- **Every visit carries its own sync status:** `PENDING → SYNCING → SYNCED`, or `FAILED` and
  retried until it gets through. Upload attempts and the last error are kept too.
- **A visit the server refuses is not retried.** A 4xx reply (except 408 and 429) means retrying
  can't help, so the visit becomes `REJECTED`. It shows *Rejected by server* with the error and a
  **Send again** button, and it no longer keeps the sync job waking up the phone.
- **The id is made on the phone (a UUID)** and the server stores by that id. If the server saves
  a visit but the reply is lost, the retry does not create a duplicate. There's a test for this.
- **WorkManager does the retrying.** One unique sync job, which waits until there's a network,
  retries with exponential back-off (10 s, 20 s, 40 s … up to 5 h), and survives the app being
  killed or the phone restarting.
- **`SyncEngine` holds the sync rules, in plain Kotlin**, so they're unit-tested without Android.
  It sends visits one at a time, oldest first. A server error fails that visit and moves on to
  the next. A lost connection fails that visit and stops, because the rest would fail the same
  way. A visit left in `SYNCING` by a killed app is sent again.
- **The fake server** (`FakeVisitApi`) runs inside the app with a delay. From **Settings → Test
  the sync** you can switch on "no signal", set a failure rate, or make it reject the next upload. A failure is
  either a 503, or a lost reply after the server has already saved the visit.
- **Photos:** the phone's camera app writes into app storage through a `FileProvider`, so no
  camera or storage permission is needed, and the photo is there offline. Right after it's
  taken, the photo is shrunk to 1600 px on the long side and turned upright, so a 3–5 MB camera
  photo becomes a few hundred KB to send. Saving waits for this to finish. Photos from forms that
  were never saved are deleted a day later, when the app starts.
- **Location:** `LocationReader` asks the platform `LocationManager` for a fresh fix from GPS
  and from the network provider (Wi-Fi, mobile masts) at the same time, and checks each one
  against `LocationRules`. A good GPS fix is taken at once. A good network fix is taken if GPS
  has nothing within 5 s of it. Faking seen by either one blocks the visit. After 30 s the best
  fix so far is used, or the form says why there is none. It doesn't need Google Play services.
  Location permission is asked for when the form opens.
- **A half-filled form survives** Android killing the app while the camera is open (common on
  low-end phones), photo and location included, because the form lives in `SavedStateHandle`.
- **Launch and first run:** the launch screen uses the SplashScreen library, so phones before
  Android 12 get the same shop icon on green as newer ones. A welcome screen explains the app
  once, on the first launch. Settings holds Sync now, the test controls for the fake server, the
  privacy policy and the version.
- **Built for use outdoors, one-handed:** the home screen opens on the day in numbers (visits,
  orders, how many synced). The form puts the photo first, since it is taken at the shop and
  carries the location, and each step ticks green once it's done. The outcomes are large
  buttons, each in the colour it has on the visit cards. A Save with mistakes scrolls to the
  first one. Light and dark themes, large text and small screens are all handled, and every
  control is labelled for TalkBack.
- **The database is on version 2** (version 2 added the location). The upgrade is a Room
  auto-migration built from the schemas in `app/schemas`, and `MigrationTest` checks that visits
  saved by version 1 are kept.

## Project layout

```
app/src/main/java/com/fieldvisits/app/
  data/     Visit (Room entity), VisitDao, AppDatabase, VisitRepository, PhotoStore,
            AppPreferences
  sync/     SyncEngine, SyncWorker, SyncScheduler, VisitApi, FakeVisitApi, ConnectivityObserver
  location/ LocationReader (GPS and network asked together), LocationRules (which fix counts)
  ui/       welcome/ (first launch), visits/ (today's list), log/ (the form),
            settings/, common/, theme/
  AppContainer.kt   hand-written dependency wiring
app/src/test/          SyncEngineTest, FakeVisitApiTest, VisitFormValidatorTest,
                       LocationRulesTest, PhotoStoreTest
app/src/androidTest/   VisitDaoTest (real SQLite: survives close/reopen, the sync-state SQL,
                       earlier visits not synced yet),
                       MigrationTest (version 1 → 2 keeps existing visits),
                       PhotoShrinkTest (real JPEG decoding and rotation)
```

## Tests

| Test | What it checks |
|---|---|
| `SyncEngineTest` (13) | upload and mark synced; server error → failed + retry; a failed visit gets through later; a lost reply doesn't duplicate; losing the connection stops the run; one bad visit doesn't block the rest; oldest first; synced visits aren't re-sent; a visit stuck in SYNCING is re-sent; a visit logged mid-run goes out in that run; a refused visit (4xx) is rejected and not retried while the rest sync; 408 and 429 are still retried; a rejected visit sent again gets through |
| `FakeVisitApiTest` (3) | the stub de-duplicates by id, fails while offline, fails at a 100% failure rate |
| `VisitFormValidatorTest` (8) | the form rules: shop name, outcome, note length, the photo is required, a photo can't be saved before its location, a mock location is refused, a fake GPS app seen while the form is open blocks saving |
| `LocationRulesTest` (13) | a fresh, precise GPS fix passes; a fake-GPS fix is refused however good it looks; a phone clock far from GPS time is caught; network fixes skip the clock check; a vague fix and an old fix are refused; only fake GPS and a changed clock count as tampering. With GPS and Wi-Fi asked together (virtual time): indoors the Wi-Fi fix is used after giving GPS 5 s; a GPS fix in that time wins; a GPS fix is taken at once; if GPS gives up the Wi-Fi fix is used straight away; faking seen by either blocks the visit; with no good fix it says why |
| `PhotoStoreTest` (4) | a 12 MP photo is cut to 1600 px keeping its shape; small photos aren't enlarged; the decode sample size; only old photos no visit uses are deleted |
| `VisitDaoTest` (5, on device) | a visit survives closing and reopening the database, location included; the sync-status SQL; "today" filtering and order; a rejected visit isn't picked up again until it's sent again; visits from earlier days that haven't synced are still found |
| `PhotoShrinkTest` (1, on device) | a sideways 12 MP camera JPEG becomes an upright 1200 × 1600, smaller file, with no temp file left |
| `MigrationTest` (1, on device) | a visit saved by version 1 of the database is kept, with no location, after the upgrade to version 2 |

## What I'd do next

- **The one thing I'd change: upload the photo separately from the visit.** Today a visit and
  its photo go up together. The photo is already shrunk to a few hundred KB, but on weak 2G
  signal even that can keep timing out and hold back the small visit record with it. I'd send
  the visit first and the photo as its own retryable job.
- Check visits on the server too: flag a visit whose location is far from the shop's registered
  location (say more than 100 m), or whose GPS time is far from the time it was logged.
- Harden the anti-fake checks further: catch rooted phones and modified app builds with Play
  Integrity, since a rooted phone can fake GPS below the level Android's mock flag sees.
- Take the photo with an in-app camera (CameraX) rather than the phone's camera app, and stamp
  the time and location onto it, so the picture can't come from another app.
- Swap `FakeVisitApi` for a real Retrofit client. Only `AppContainer` changes; it implements the
  same `VisitApi` interface.
- Editing and deleting visits, older days, and sign-in for more than one agent.
- Move UI text into string resources so the app can be translated (e.g. Hindi).

## Known limits

- The fake server keeps what it received in memory, so its count starts from zero each time the
  app starts. The visits on the phone are what persist.
- "Today" is based on the phone's time zone and rolls over at midnight while the app is open.
- Fake-GPS detection relies on Android's mock flag on each fix. It catches fake-GPS apps, but not
  a rooted phone that fakes GPS at a lower level. The server-side checks above are what would
  catch that. The clock check only works on GPS fixes, since a network fix carries the phone's
  own time.
- Indoors, the visit uses Wi-Fi/network location when GPS gets nothing. With neither good to
  100 m (deep inside, or the phone's network location turned off), the agent can't save until
  they move near a window or step outside. That is on purpose, since the photo is of the shop
  front.
- The emulator has no network location, so the Wi-Fi path is covered by `LocationRulesTest`
  rather than on the emulator.
- Visits logged before version 2 have no photo requirement or location, and show
  *Location: Not recorded*.
