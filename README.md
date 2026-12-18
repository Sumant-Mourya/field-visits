# Field Visits — works without signal

An Android app for a field agent who visits small shops all day. They log each visit on their
phone (shop name, how it went, a note, and a photo of the shop front), see today's visits, and
can trust that nothing is lost when the network drops.

Kotlin · Jetpack Compose (Material 3) · Room · WorkManager · Coil

<p>
  <img src="docs/screenshots/offline.png" width="190" alt="No signal: new visits wait on the phone">
  <img src="docs/screenshots/visits.png" width="190" alt="Signal back: all visits synced">
  <img src="docs/screenshots/log-visit.png" width="190" alt="Log a visit, with a shop-front photo">
  <img src="docs/screenshots/detail.png" width="190" alt="Visit detail: upload attempts and sync time">
  <img src="docs/screenshots/test-panel.png" width="190" alt="Test panel for the fake server">
</p>

**Demo video (2 min):** [docs/demo.mp4](docs/demo.mp4). Recorded on an API 35 emulator:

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
./gradlew connectedAndroidTest    # the Room database on a real SQLite file; needs an emulator
```

## Try the offline part

1. Tap **Log visit**, fill it in, save. The visit shows **Syncing**, then **Synced**.
2. Turn on aeroplane mode, or open the test panel (the sliders icon at the top) and switch on
   **Simulate no signal**. Log two or three visits. A banner says there's no signal, and each
   visit shows **Waiting to sync** or **Not sent, will retry**.
3. Swipe the app away and open it again. The visits are still there.
4. Turn the network back on. The visits sync by themselves, even with the app closed.
5. In the test panel, raise the **server failure rate** to watch failed uploads retry with
   back-off. Tap a visit to see its attempts and last error, or pull down to retry now.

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
- **Photos:** the camera writes to app storage through a `FileProvider`, so no camera permission
  is needed. The gallery uses the system Photo Picker, so no storage permission either. The photo
  is copied into app storage, so it's still there offline.
- **A half-filled form survives** Android killing the app while the camera is open (common on
  low-end phones), because the form lives in `SavedStateHandle`.

## Project layout

```
app/src/main/java/com/fieldvisits/app/
  data/     Visit (Room entity), VisitDao, AppDatabase, VisitRepository, PhotoStore
  sync/     SyncEngine, SyncWorker, SyncScheduler, VisitApi, FakeVisitApi, ConnectivityObserver
  ui/       visits/ (today's list), log/ (the form), common/, theme/
  AppContainer.kt   hand-written dependency wiring
app/src/test/          SyncEngineTest, FakeVisitApiTest, VisitFormValidatorTest
app/src/androidTest/   VisitDaoTest (real SQLite: survives close/reopen, the sync-state SQL)
```

## Tests

| Test | What it checks |
|---|---|
| `SyncEngineTest` (10) | upload and mark synced; server error → failed + retry; a failed visit gets through later; a lost reply doesn't duplicate; losing the connection stops the run; one bad visit doesn't block the rest; oldest first; synced visits aren't re-sent; a visit stuck in SYNCING is re-sent; a visit logged mid-run goes out in that run |
| `FakeVisitApiTest` (3) | the stub de-duplicates by id, fails while offline, fails at a 100% failure rate |
| `VisitFormValidatorTest` (4) | the form rules |
| `VisitDaoTest` (3, on device) | a visit survives closing and reopening the database; the sync-status SQL; "today" filtering and order |

## What I'd do next

- **The one thing I'd change: upload the photo separately from the visit.** Today a visit and
  its photo go up together. On weak 2G signal a 3 MB photo can keep timing out and hold back
  the small visit record with it. I'd send the visit first and the photo as its own retryable
  job, compressed to about 1600 px first.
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
