# The server

Field Visits uses Firebase: **Authentication** for sign-in (email and password) and **Cloud
Firestore** for everything else. There is no server code to run. `firestore.rules` decides who can
read and write what, and Google's servers check it on every request.

| File | What it is |
| --- | --- |
| `firestore.rules` | Who can see and change what |
| `firestore.indexes.json` | The index behind an agent's own history |
| `publish-update.js` | Tells phones about a new version of the app |
| `firebase.json` | What gets deployed, the database's location (Mumbai) and the local emulators |
| `test/rules.test.js` | Tests of the rules, as an owner, an agent, a removed agent, another company and a stranger |
| `test/publish-update.test.js` | Tests of `publish-update.js` |

## What is stored

```
updates/{version}                    versionCode, update (optional or compulsory), notes
users/{uid}                          name, email, role (owner or agent), companyId, active
companies/{companyId}                name, ownerId
  shops/{shopId}                     name, place. The id comes from the name, so two agents add one shop
  visits/{visitId}                   the visit. The id is made on the phone, so a retry can't add it twice
    photo/full, photo/thumb          the JPEG and a small copy, apart so that lists stay light
```

Someone who signs up can only become the owner of a new company. Agents' accounts are created by
their owner, in the app.

A visit, its photo and (the first time) its shop are written in one transaction: all of it arrives,
or none. After that nobody can change it, and only the owner can delete it. `receivedAt` is the
server's clock, which a phone can't set.

## App updates

Every release gets a document in `updates`. Raise `versionCode` and `versionName` in
`app/build.gradle.kts`, upload the bundle to Google Play, and then, in this folder:

```bash
node publish-update.js --notes "Faster map. Fixes the report totals."
```

It adds `updates/2.1.0` (the version's name) to the project in `firebase.properties`, with the
Firebase CLI's sign-in. Nothing else can write there: the rules refuse every phone.

| Field | Type | |
| --- | --- | --- |
| `update` | string | **`optional`**: the dialog has a *Later* button, and comes back a day later. **`compulsory`**: the app can't be used without the update |
| `versionCode` | number | The new version's. Phones with a lower one are asked |
| `notes` | string | What's new, shown in the dialog. Can be empty |
| `link` | string | Only if people don't get it from Google Play: an `https://` address |

**To make an update compulsory later**, open its document in the
[Firebase console](https://console.firebase.google.com) and change the word `optional` to
`compulsory`. Changing it back works too. Phones see it the next time the app is opened.

An update is compulsory for some phones whatever the word says:

- **Phones where the app has crashed** or frozen. The phone remembers it until the app is updated.
- **People you choose.** Add a string field `update` with the word `compulsory` to their document in
  `users`. It goes before everything else, so `optional` lets someone off. It counts for every
  update until you delete the field.

Nobody is asked for an update they can't get:

- **The phone asks Google Play first.** Until Play offers that phone a version at least as new, the
  app says nothing, also when the update is compulsory. So it doesn't matter if the document is
  there days before Play has approved the release. An app that wasn't installed from Play can't
  ask, and only hears of updates with a `link`. Phones don't check a link, so it has to work.
- **With no signal** the app never asks, so agents can always log visits.
- **A visit that is being filled in** is finished first.

## Work on it locally

The Firebase emulators run on this computer, with no account and no real data. They need Node.js
and Java 21 or later (Android Studio's own, in its `jbr` folder, will do).

```bash
npm install
npm install -g firebase-tools

npm test             # the rules, and publish-update.js
npm run test:app     # the app's tests, with a server for the end-to-end ones
npm run emulators    # leave the server running, for the app on an emulator or phone
```

They use ports 8180 and 9199, not the usual ones, so that they can run next to another project's.

Without a `firebase.properties` file, the app itself uses these emulators.

## Use a real project

```bash
firebase login
firebase projects:create <project-id> --display-name "Field Visits"
firebase deploy --only firestore,auth --project <project-id>
firebase apps:create ANDROID "Field Visits" --package-name com.ganakya.fieldvisits --project <project-id>
firebase apps:sdkconfig ANDROID --project <project-id>
```

`deploy` creates the database in the `location` that `firebase.json` names. **It can't be moved
later**, so change it first if your agents aren't in India. Then create `firebase.properties` in the
project folder, one up from here, with the values from the last command. It is in `.gitignore`:

```properties
projectId=<project_info.project_id>
appId=<client_info.mobilesdk_app_id>
apiKey=<api_key.current_key>
```

Build the app again and it uses that project. After changing `firestore.rules`, run the tests and
then `firebase deploy --only firestore:rules --project <project-id>`.

## Free plan limits

The free (Spark) plan has 1 GiB of storage, 50,000 reads and 20,000 writes a day. The photos live in
Firestore too, because Firebase's file storage needs the paid plan. At about 200 KB a photo, 1 GiB
holds **roughly 5,000 visits**. After that new visits stay on the agents' phones, unsent, until
older ones are deleted or the project moves to the paid (Blaze) plan.
