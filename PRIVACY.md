# Privacy policy: Field Visits

Effective 31 December 2026.

Field Visits (`com.ganakya.fieldvisits`) is an app for teams that visit shops, made by Sumant Mourya.
Field agents log their visits, and the owner of their company sees them. This policy explains what
the app collects, who sees it, and how to delete it.

## In short

- What an agent logs goes to their own company. Its owner sees it. Other agents and other
  companies don't.
- Your location is only read while you are logging a visit, never in the background.
- There are no ads and no analytics, and your data is never sold.
- You can delete your account in the app at any time.

## What the app collects

**Your account:** your name, email address and password, whether you are an owner or an agent, and
the company you belong to. Owners choose their own email and password. An agent's are chosen by the
owner of their company. The password is handled by Google's sign-in service. The app's developer
can't read it.

**Each visit an agent logs:**

- the shop's name, the outcome (for example *Order placed*) and the note;
- the shop-front photo taken with the camera, and a fingerprint of it (a code worked out from the
  file) that shows when the same photo is used twice;
- the location where the photo was taken: latitude, longitude, accuracy and time;
- when it was logged, and when it reached the server.

**Shops:** the name of each shop your team visits, and where it is, taken from the first visit.

**Updates:** the app asks the developer's server and Google Play whether there is a newer version. If
the app crashes, your phone remembers that it did, so that the next update is required there. That
isn't sent to anyone.

## Who sees it

- **The owner of your company** sees every visit, with the agent's name, photo, location and times,
  and each agent's name and email address.
- **Other agents** in your company see the list of shops, but not your visits.
- **The developer** runs the database, and only looks into it to fix a problem or to answer a
  request from you.

Your company decides why visits are logged and how long to keep them. For questions about that, ask
its owner.

## Where it is stored

A visit is first saved in the app's private storage on your phone, where other apps can't read it.
It is then sent, encrypted, to Google Firebase, which stores it for the app:

- visits, photos, shops and profiles are kept in Mumbai, India (Cloud Firestore);
- sign-in details are processed in the United States (Firebase Authentication). Google also keeps
  the IP addresses used to sign in for a few weeks, to protect accounts.

Google handles this data only to provide the service. See
[Privacy and Security in Firebase](https://firebase.google.com/support/privacy).

The owner's **map** loads its images from [OpenStreetMap](https://osmfoundation.org/wiki/Privacy_Policy).
Its servers see the phone's IP address and which area of the map is open, but not visits, names or
photos. An owner can also **export a report** as an Excel file and share it. Where that file goes is
up to them.

Apart from this, the app doesn't share data with anyone.

## Permissions

- **Location (precise).** Used only while you are logging a visit, to save where the shop photo was
  taken. The app also checks, on the phone, that the location doesn't come from a fake GPS app.
- **Camera.** The app opens your phone's camera app to take the shop photo. It does not read your
  gallery or any other photos.
- **Internet and network state.** Used to send visits, and to show when there is no signal.

## Keeping and deleting data

- **Delete your account** in the app under **Settings > Delete account**, or as described on
  [this page](docs/delete-account.md), which also works without the app.
- When an **agent** deletes their account, their sign-in and profile are deleted. Visits they
  already sent stay with the company, as its records, until its owner deletes them.
- When an **owner** deletes their account, the whole company is deleted: every visit, photo and
  shop, and every agent's place in it.
- An owner can delete any single visit, with its photo.
- Otherwise data is kept for as long as the company uses the app.
- Uninstalling the app deletes what is on the phone, including visits not sent yet. The app is not
  part of Android's backups. Photos from visits that were never saved are deleted after a day.
- Google removes deleted sign-in details from its backups within 180 days.

## Children

The app is made for adults who visit shops for work. It is not directed at children.

## Changes

If this policy changes, the new version will be published at this address, with a new date at the
top.

## Contact

Sumant Mourya, <sumantmourya.dev@gmail.com>
