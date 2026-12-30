# The server

Field Visits uses Firebase: **Authentication** for sign-in (email and password) and **Cloud
Firestore** for everything else. There is no server code to run. `firestore.rules` decides who can
read and write what, and Google's servers check it on every request.

| File | What it is |
| --- | --- |
| `firestore.rules` | Who can see and change what |
| `firestore.indexes.json` | The index behind an agent's own history |
| `firebase.json` | What gets deployed, the database's location (Mumbai) and the local emulators |
| `test/rules.test.js` | Tests of the rules, as an owner, an agent, a removed agent, another company and a stranger |

## What is stored

```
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

## Work on it locally

The Firebase emulators run on this computer, with no account and no real data. They need Node.js
and Java 21 or later (Android Studio's own, in its `jbr` folder, will do).

```bash
npm install
npm install -g firebase-tools

npm test             # the rules
npm run test:app     # the app's tests, with a server for the end-to-end ones
npm run emulators    # leave the server running, for the app on an emulator or phone
```

Without a `firebase.properties` file, the app itself uses these emulators.

## Use a real project

```bash
firebase login
firebase projects:create <project-id> --display-name "Field Visits"
firebase deploy --only firestore,auth --project <project-id>
firebase apps:create ANDROID "Field Visits" --package-name com.fieldvisits.app --project <project-id>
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
