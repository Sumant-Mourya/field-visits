# Field Visits

An Android app for teams that visit small shops all day. **Agents** log each visit on their phone:
the shop, how it went, a photo of the shop front taken with the camera, and where it was taken. It
works with no signal, and nothing is lost when the network drops. The **owner** sees the whole
team's visits on a list, a map and in reports.

Kotlin · Jetpack Compose (Material 3) · Room · WorkManager · Firebase (Authentication, Firestore) · Coil

**Agent**

<p>
  <img src="docs/screenshots/agent-today.png" width="190" alt="The agent's day: visits, orders and what has synced">
  <img src="docs/screenshots/log-visit.png" width="190" alt="Log a visit: camera photo, with the location saved automatically">
  <img src="docs/screenshots/fake-gps-blocked.png" width="190" alt="A fake GPS app is on: the form is blocked">
</p>

**Owner**

<p>
  <img src="docs/screenshots/owner-today.png" width="190" alt="The team's day, with a visit worth a look">
  <img src="docs/screenshots/map.png" width="190" alt="An agent's route through the day on a map">
  <img src="docs/screenshots/visit-detail.png" width="190" alt="A visit logged 1.9 km from the shop">
  <img src="docs/screenshots/reports.png" width="190" alt="Reports for the team and each agent">
</p>

[docs/demo.mp4](docs/demo.mp4) (5 min) shows logging, working offline and the fake-GPS block in
version 1.1, before accounts and the owner's side.

## What each side does

| Agent | Owner |
| --- | --- |
| Signs in with the email and password the owner gives them, then stays signed in, also offline | Creates the company, and an account for each agent |
| Logs a visit: photo, shop (picked from the team's list, nearest first), outcome, note | Sees today at a glance: visits, orders, who is out, what is worth a look |
| Sees today's visits and whether each has been sent | Looks through every visit, by date, agent, outcome or shop, with its photo |
| Looks back at everything they have sent | Follows each agent's route on a map |
| Never sees anyone else's visits | Reads reports per agent, and exports them to Excel |
| | Removes agents, corrects where a shop is, deletes visits |

Both can delete their account in the app.

## Run it

You need Android Studio (or JDK 17+ and the Android SDK with `ANDROID_HOME` set), Node.js, and an
emulator or phone on Android 8.0+ with a camera. The server runs on your computer too, with no
account to create:

```bash
cd firebase
npm install
npm install -g firebase-tools
npm run emulators             # leave it running; needs Java 21+, such as Android Studio's own

# in a second terminal, from the project folder, with an Android emulator started
./gradlew installDebug        # Windows: gradlew.bat installDebug
```

Open **Field Visits**, tap **Start a company** and create the owner's account. Tap **Add agent** and
choose an email and password for them. Then sign out, and sign in as the agent.

To use a real server, set up a Firebase project as in [firebase/README.md](firebase/README.md). Then:

```bash
./gradlew assembleRelease     # an APK of about 3.5 MB, in app/build/outputs/apk/release
./gradlew bundleRelease       # the bundle for Google Play, signed with your upload key
```

**Publishing on Google Play:** [docs/play-store](docs/play-store/README.md) has the steps, the
listing text, the graphics, and the answers for the App content and Data safety forms. See also the
[privacy policy](PRIVACY.md) and the [account deletion page](docs/delete-account.md).

## Try the offline part

1. As an agent, tap **Log visit** and allow location. Take the shop photo (the location is saved
   with it), fill in the rest, and save. The visit shows **Syncing**, then **Synced**. On an
   emulator, set its location in *Extended controls → Location*, or run
   `adb emu geo fix 77.2167 28.6315`.
2. Turn on aeroplane mode and log two or three visits. A banner says there's no signal, and each
   visit shows **Waiting to sync** or **Not sent, will retry**.
3. Swipe the app away and open it again. The visits are still there.
4. Turn the network back on. The visits sync by themselves, even with the app closed.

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
- **The owner sees what doesn't add up.** Visits logged more than 300 m from the shop, with a photo
  that was used before, or from a phone whose clock was ahead of the server's are listed under
  *Worth a look*. The agent is told about the distance too, before saving.
- **The server has its own clock, and a sent visit can't be changed.** Each visit is stamped with
  the time it arrived, which the phone can't choose. The rules refuse every edit after that.

## How it works

```
 Compose screens ──► ViewModels ──► VisitRepository ──► Room (visits table)   ◄── the agent's truth
                         │                │
                         │                └─► SyncScheduler ──► WorkManager ──► SyncWorker ──► SyncEngine
                         │                                                                        │
                         ├─► AccountRepository ──► Firebase Authentication                    VisitApi
                         └─► TeamRepository ─────► Firestore, behind firestore.rules  ◄───────────┘
```

**On the agent's phone**

- **The phone is the source of truth.** Saving a visit writes it to Room and nothing else; the
  network is never on the save path. The screens read from the database through `Flow`, so what the
  agent sees is what is stored. The list shows today's visits, plus any from earlier days that still
  haven't synced, so nothing waiting is ever out of sight.
- **Every visit carries its own sync status:** `PENDING → SYNCING → SYNCED`, or `FAILED` and retried
  until it gets through. If the server refuses a visit, retrying can't help, so it becomes
  `REJECTED`, with the reason and a **Send again** button.
- **The id is made on the phone (a UUID)**, and the server stores by that id. If the server saves a
  visit but the reply is lost, the retry doesn't add it twice.
- **WorkManager does the retrying.** One unique sync job waits until there's a network, retries with
  exponential back-off, and survives the app being killed or the phone restarting.
- **`SyncEngine` holds the sync rules, in plain Kotlin**, so they're unit-tested without Android. It
  sends visits one at a time, oldest first. A server error fails that visit and moves on; a lost
  connection stops the run, because the rest would fail the same way.
- **Visits belong to the account that logged them.** Signing out with unsent visits warns first. They
  stay on the phone, and go out when the same agent signs in again.
- **Photos** are written by the phone's camera app straight into app storage through a
  `FileProvider`, so no camera or storage permission is needed. Each is shrunk to 1280 px and turned
  upright, which makes a 3–5 MB photo 150 to 300 KB to send.
- **Location:** `LocationReader` asks the platform `LocationManager` for a fresh fix from GPS and
  from the network at the same time, and checks each against `LocationRules`. A good GPS fix is taken
  at once; a good network fix if GPS has nothing within 5 s of it. It doesn't need Google Play
  services.
- **A half-filled form survives** Android killing the app while the camera is open, photo and
  location included, because it lives in `SavedStateHandle`.

**On the server**

- **There is no server code.** The phones talk to Firestore, and
  [firestore.rules](firebase/firestore.rules) decide who can read and write what. An agent reads and
  adds only their own visits. An owner sees only their own company.
- **Only an owner can put an agent on the team.** Signing up makes someone the owner of a new company
  and nothing else. The owner chooses each agent's email and password, and the app creates that
  account in a second Firebase sign-in, so the owner stays signed in to theirs.
- **A visit, its photo and its shop arrive together or not at all**, in one transaction.
- **A shop is added by its first visit**, with the place that visit was logged from. After that only
  the owner can move it.
- **A removed agent is locked out at once**, on the server and in the app. Their visits stay.
- **What is far, copied or mistimed is worked out on the owner's phone** (`TeamVisit.kt`) from what
  the server stored, so correcting a shop's place clears its warnings straight away.
- **Updates are run from Firestore.** Each release has a document in `updates`, and changing one word
  in it from `optional` to `compulsory` makes older versions ask for the update before anything else.
  A phone where the app has crashed always has to take the next one. The app asks Google Play first,
  so nobody is made to install something Play doesn't have yet, and it never asks with no signal or
  in the middle of a visit. How to publish one is in [firebase/README.md](firebase/README.md#app-updates).
- **The map** draws OpenStreetMap's tiles itself (`VisitMap.kt`), so it needs no key and adds nothing
  to the app's size. The **Excel file** is written by the app too (`Xlsx.kt`).

## Project layout

```
app/src/main/java/com/ganakya/fieldvisits/
  account/  AccountRepository (sign-in, companies, agents' accounts, deletion), Member
  cloud/    Cloud (Firebase set-up and where each document is), CloudErrors
  data/     Visit (Room entity), VisitDao, AppDatabase, VisitRepository, PhotoStore, AppPreferences
  location/ LocationReader (GPS and network asked together), LocationRules (which fix counts)
  sync/     SyncEngine, SyncWorker, SyncScheduler, VisitApi, FirestoreVisitApi, ConnectivityObserver
  team/     TeamRepository, TeamVisit (what is worth a look), Shop, CloudPhotos, Report, Xlsx
  update/   UpdateRepository (which update to ask for), PlayStore (is it there yet), UpdateMemory, CrashWatch
  ui/       welcome/, account/, visits/ (the agent's day), log/ (the form), history/,
            owner/ (today, visits, map, reports, team), settings/, update/, common/, theme/
  AppContainer.kt   hand-written dependency wiring
app/src/test/        tests that run on the computer, some with Robolectric
app/src/sharedTest/  database tests that run on the computer and on a device
app/src/androidTest/ PhotoShrinkTest, which needs a device
firebase/            the rules, their tests, and how to set up the server
```

## Tests

```bash
cd firebase
npm test                          # the security rules, and the command that publishes updates
npm run test:app                  # the app's tests, with the Firebase emulators running for them

./gradlew test                    # the same app tests; those that need the server are skipped
./gradlew connectedAndroidTest    # the database and photo tests on an Android emulator or phone
```

| Test | What it checks |
|---|---|
| `rules.test.js` (19) | as an owner, an agent, a removed agent, another company and a stranger: who can read, add, change and delete what |
| `publish-update.test.js` (4) | the document it adds, and that it never overwrites one |
| `ScreensTest` (1, server) | the whole app, tapped through: an owner starts a company and creates an agent's account, the agent signs in with it and logs visits with the camera and GPS, the owner finds them on every tab. It also takes the screenshots above |
| `OwnerAndAgentTest` (4, server) | a visit reaches the owner once, with its photo untouched, even if sent twice; a removed agent is locked out until let back in; adding an agent twice is safe, and one can't be taken from another company; deleting the owner's account deletes the company |
| `UpdatesTest` (7, server) | the two update dialogs, tapped through: changing the word, a phone that crashed, one person treated differently; and that nobody is stopped before Play has the update, with no signal, or while filling in a visit |
| `AppUpdateTest` (5), `UpdateMemoryTest` (3), `GooglePlayTest` (2) | when an update is compulsory; what counts as a crash; what Google Play answers |
| `SyncEngineTest` (13) | upload and mark synced; retries; a lost reply doesn't duplicate; losing the connection stops the run; one bad visit doesn't block the rest; oldest first; a refused visit isn't retried until it's sent again |
| `UploadErrorTest` (3) | which Firestore errors are retried, which mean no connection, and which are final |
| `LocationRulesTest` (13) | which fixes count: fake GPS, a changed clock, old and vague fixes; and which of GPS and network is taken, and when |
| `VisitFormValidatorTest` (8) | what a visit needs before it can be saved, and what blocks saving |
| `ShopTest` (7) | matching shop names, distances, when a visit is too far, and which shops are suggested |
| `ReportTest` (4) | the numbers in a report, and the Excel file |
| `VisitMapTest` (4) | the map's projection, zoom and first view |
| `VisitDaoTest` (7) | real SQLite: visits survive reopening, the sync-status SQL, each agent sees only their own |
| `MigrationTest` (1) | a visit saved by version 1 of the app is kept through both database upgrades |
| `PhotoStoreTest` (4), `FakeVisitApiTest` (3) | photo sizes and clean-up; the stand-in server the sync tests use |
| `PhotoShrinkTest` (1, device only) | a sideways 12 MP camera JPEG becomes an upright, smaller one |

## What I'd do next

- **Send the photo separately from the visit.** On weak 2G even 200 KB can time out and hold back the
  small visit record with it.
- Catch rooted phones and modified copies of the app with Play Integrity. A rooted phone can fake GPS
  below the level Android's mock flag sees.
- Tell the owner about a visit worth a look with a notification.
- A web dashboard for owners who work at a desk.
- More than one owner in a company, and regions for larger teams.
- Move UI text into string resources so the app can be translated (e.g. Hindi).

## Known limits

- **The free Firebase plan holds roughly 5,000 visits**, because photos are stored in Firestore. See
  [firebase/README.md](firebase/README.md#free-plan-limits).
- **The map uses OpenStreetMap's own tile server**, which is meant for light use. A busy app needs a
  paid tile provider: change `TILE_SERVER` in `VisitMap.kt`.
- The photo check finds the very same file. A photo of a photo gets past it.
- "Today" is based on the phone's time zone.
- Fake-GPS detection relies on Android's mock flag on each fix. The clock check only works on GPS
  fixes, since a network fix carries the phone's own time.
- Indoors, the visit uses Wi-Fi/network location when GPS gets nothing. With neither good to 100 m,
  the agent can't save until they step outside. That is on purpose, since the photo is of the shop
  front.
- An owner can't type a new password for an agent who forgot theirs. They send a link to the agent's
  email address, which has to be a real one. Setting it directly takes server code (Cloud Functions),
  which needs Firebase's paid plan.
