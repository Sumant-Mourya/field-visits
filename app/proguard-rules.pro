# R8 rules for the release build.
#
# None are needed today: Room, WorkManager, Coil and Compose ship their own rules, and the
# default Android rules keep enum values() and valueOf(), which Room and SavedStateHandle use.
# Every flow was checked on the shrunk APK: the database, background sync, the camera, location,
# the fake-GPS block, and the form surviving Android killing the app.
