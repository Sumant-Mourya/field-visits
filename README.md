# Field Visits — works without signal

An Android app for a field agent who visits small shops all day. They log each visit on their
phone (shop name, how it went, a note, a photo of the shop front taken with the camera, and the
GPS location where it was taken), see today's visits, and can trust that nothing is lost when
the network drops.

Kotlin · Jetpack Compose (Material 3) · Room · WorkManager · Coil

<p>
  <img src="docs/screenshots/offline.png" width="190" alt="No signal: new visits wait on the phone">
  <img src="docs/screenshots/visits.png" width="190" alt="Signal back: all visits synced">
  <img src="docs/screenshots/log-visit.png" width="190" alt="Log a visit: camera photo, with the location saved automatically">
  <img src="docs/screenshots/detail.png" width="190" alt="Visit detail: sync attempts, last error and the location">
  <img src="docs/screenshots/test-panel.png" width="190" alt="Test panel for the fake server">
</p>

**Demo video (2 min):** [docs/demo.mp4](docs/demo.mp4). Recorded on an API 35 emulator, before
the photo and location became required (so the form in it still shows them as optional):

1. Log a visit online with a photo. The fake server fails the first upload, it shows
   *Not sent, will retry*, and WorkManager retries it 10 s later: *Synced*.
2. Aeroplane mode on. Two more visits are logged and wait on the phone (*Waiting to sync*).
3. The app is force-stopped and reopened. The visits are still there.
4. Aeroplane mode off. The visits sync by themselves; one fails once and retries.
5. The detail sheet shows 2 upload attempts, then the test panel.

## Run it

You need Android Studio (or JDK 17+ and the Android SDK with `ANDROID_HOME` set) and an emulator
or phone on Android 8.0+. Start an emulator, then from the project folder:

```bash
./gradlew installDebug        # Windows: gradlew.bat installDebug
```

Open **Field Visits** on the emulator. Or open the folder in Android Studio and press Run.

Tests:

```bash
./gradlew test                    # sync, retry and form rules; JVM only, no emulator needed
./gradlew connectedAndroidTest    # Room on a real SQLite file, and the upgrade; needs an emulator
```

## Try the offline part

1. Tap **Log visit** and allow location. Fill it in, take the shop photo (the location is saved
   with it), and save. The visit shows **Syncing**, then **Synced**. On an emulator, set its
   location in *Extended controls → Location*, or run `adb emu geo fix 77.2167 28.6315`.
2. Turn on aeroplane mode, or open the test panel (the sliders icon at the top) and switch on
   **Simulate no signal**. Log two or three visits. A banner says there's no signal, and each
   visit shows **Waiting to sync** or **Not sent, will retry**.
3. Swipe the app away and open it again. The visits are still there.
4. Turn the network back on. The visits sync by themselves, even with the app closed.
5. In the test panel, raise the **server failure rate** to watch failed uploads retry with
   back-off. Tap a visit to see its attempts and last error, or pull down to retry now.

## Why the photo and location are required

A visit only counts if the agent was really at the shop, so the app makes a visit hard to fake:

- **A shop-front photo is required, and it can only come from the camera.** There is no gallery
  option on purpose. A gallery picture could be an old one, or one someone else sent, so it would
  prove nothing. The camera writes the photo straight into the app's private storage.
- **The location is recorded automatically when the photo is taken.** The app takes a fresh GPS
  fix and saves the coordinates, the accuracy and the fix's own time with the visit. GPS needs no
  mobile signal, so this works offline too. It never uses a "last known" location, which could
  be from somewhere else earlier in the day. Retaking the photo takes a new fix.
- **A visit can't be saved without both.** If location is off or not allowed, the form says so
  and offers a button to fix it. A fix from a mock-location app is refused.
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
  the agent sees is what is stored.
- **Every visit carries its own sync status:** `PENDING → SYNCING → SYNCED`, or `FAILED` and
  retried until it gets through. Upload attempts and the last error are kept too.
- **The id is made on the phone (a UUID)** and the server stores by that id. If the server saves
  a visit but the reply is lost, the retry does not create a duplicate. There's a test for this.
- **WorkManager does the retrying.** One unique sync job, which waits until there's a network,
  retries with exponential back-off (10 s, 20 s, 40 s … up to 5 h), and survives the app being
  killed or the phone restarting.
- **`SyncEngine` holds the sync rules, in plain Kotlin**, so they're unit-tested without Android.
  It sends visits one at a time, oldest first. A server error fails that visit and moves on to
  the next. A lost connection fails that visit and stops, because the rest would fail the same
  way. A visit left in `SYNCING` by a killed app is sent again.
- **The fake server** (`FakeVisitApi`) runs inside the app with a delay. From the test panel you
  can switch on "no signal" or set a failure rate. A failure is either a 503, or a lost reply
  after the server has already saved the visit.
- **Photos:** the phone's camera app writes into app storage through a `FileProvider`, so no
  camera or storage permission is needed, and the photo is there offline.
- **Location:** `LocationReader` asks the platform `LocationManager` for one fresh fix (GPS, or
  the network provider if GPS is off), with a 30 s timeout. It doesn't need Google Play
  services. Location permission is asked for when the form opens.
- **A half-filled form survives** Android killing the app while the camera is open (common on
  low-end phones), photo and location included, because the form lives in `SavedStateHandle`.
- **The database is on version 2** (version 2 added the location). The upgrade is a Room
  auto-migration built from the schemas in `app/schemas`, and `MigrationTest` checks that visits
  saved by version 1 are kept.

## Project layout

```
app/src/main/java/com/fieldvisits/app/
  data/     Visit (Room entity), VisitDao, AppDatabase, VisitRepository, PhotoStore
  sync/     SyncEngine, SyncWorker, SyncScheduler, VisitApi, FakeVisitApi, ConnectivityObserver
  location/ LocationReader (one fresh fix; refuses mock locations)
  ui/       visits/ (today's list), log/ (the form), common/, theme/
  AppContainer.kt   hand-written dependency wiring
app/src/test/          SyncEngineTest, FakeVisitApiTest, VisitFormValidatorTest
app/src/androidTest/   VisitDaoTest (real SQLite: survives close/reopen, the sync-state SQL),
                       MigrationTest (version 1 → 2 keeps existing visits)
```

## Tests

| Test | What it checks |
|---|---|
| `SyncEngineTest` (10) | upload and mark synced; server error → failed + retry; a failed visit gets through later; a lost reply doesn't duplicate; losing the connection stops the run; one bad visit doesn't block the rest; oldest first; synced visits aren't re-sent; a visit stuck in SYNCING is re-sent; a visit logged mid-run goes out in that run |
| `FakeVisitApiTest` (3) | the stub de-duplicates by id, fails while offline, fails at a 100% failure rate |
| `VisitFormValidatorTest` (7) | the form rules: shop name, outcome, note length, the photo is required, a photo can't be saved before its location, a mock location is refused |
| `VisitDaoTest` (3, on device) | a visit survives closing and reopening the database, location included; the sync-status SQL; "today" filtering and order |
| `MigrationTest` (1, on device) | a visit saved by version 1 of the database is kept, with no location, after the upgrade to version 2 |

## What I'd do next

- **The one thing I'd change: upload the photo separately from the visit.** Today a visit and
  its photo go up together. On weak 2G signal a 3 MB photo can keep timing out and hold back
  the small visit record with it. I'd send the visit first and the photo as its own retryable
  job, compressed to about 1600 px first.
- Check visits on the server too: flag a visit whose location is far from the shop's registered
  location (say more than 100 m), or whose GPS time is far from the time it was logged.
- Harden the anti-fake checks on the phone: block logging while a mock-location app is selected
  in Developer options, and on rooted phones (e.g. with Play Integrity).
- Take the photo with an in-app camera (CameraX) rather than the phone's camera app, and stamp
  the time and location onto it, so the picture can't come from another app.
- Swap `FakeVisitApi` for a real Retrofit client. Only `AppContainer` changes; it implements the
  same `VisitApi` interface.
- Treat 4xx replies as permanent failures: stop retrying and show the visit as needing attention,
  instead of retrying until the back-off cap.
- Editing and deleting visits, older days, and sign-in for more than one agent.
- Move UI text into string resources so the app can be translated (e.g. Hindi).

## Known limits

- The fake server keeps what it received in memory, so its count starts from zero each time the
  app starts. The visits on the phone are what persist.
- "Today" is based on the phone's time zone and rolls over at midnight while the app is open.
- Mock-location detection catches location-faking apps, but not a rooted phone that fakes GPS
  at a lower level. The server-side checks above are what would catch that.
- Visits logged before version 2 have no photo requirement or location, and show
  *Location: Not recorded*.
