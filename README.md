# WardWatch

Offline-first Android app for municipal inspectors: find garbage collection points, inspect them on site, and mark illegal dump zones.

**Demo account:** `inspector@wardwatch.gov` / `John@123` (mock login, works only inside this app)

## Try it in five minutes

1. Sign in, then press **Sync now** (cloud icon). A seeded conflict appears: another inspector changed "Maninagar Dump site 1".
2. Open the **map**, allow location, and press **Add test point here**. This creates a collection point where you are standing, so check-in can be tested in any city.
3. Tap the point, press **Start inspection**, take both photos, save, and sync.
4. From the list, press **+** to draw a **dump zone**. Tap to add corners; hold and drag a corner to move it.

## Build

```bash
cp local.properties.example local.properties   # then add your key and sdk.dir
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The project builds without a Google Maps key, but the map background stays blank. The key is read from `local.properties`, which is git-ignored.

## Architecture

MVVM with one activity and Compose screens.

| Layer | Package | Job |
|---|---|---|
| UI | `ui/*` | Compose screens and one view model per feature |
| Rules | `utils` | Plain Kotlin geometry, check-in rule and conflict rule, all unit tested |
| Data | `data` | Room, DataStore session, location, sync, mock server |

Screens read only from Room, so everything works in airplane mode. Hilt connects the parts. `WardServer` is an interface, so the mock can be replaced by a real API in `AppModule`.

## Location and GIS

- **Distance and perimeter:** haversine. **Area:** spherical polygon formula, not flat x/y.
- **Ward detection:** ray casting on the device. A dump zone belongs to the ward that contains its area-weighted centre.
- **Check-in:** within 30 m and GPS accuracy of 20 m or better. The time and position are fixed when "Start inspection" is pressed, so later GPS drift does not close the form.
- Location updates run only while a screen that needs them is visible.

## Sync and conflicts

**Order.** Points, then inspections, then photo records, then dump zones. The DAO queries return only inspections whose point is on the server, and only photos whose inspection was accepted. The mock server also rejects a child without its parent.

**Failures.** A record is marked as synced only after the server accepts it. If a sync stops halfway, the next one continues from there.

**Conflicts.** Every point remembers the server version it is based on. If the server has a different version when the app sends a change, the server refuses it and returns its copy. The app shows both versions:

- *Keep mine* bases the change on the server version the user has just seen and sends it again.
- *Take server's* replaces the local copy.

Inspections are records of a visit, so they are sent even when the point's status is in conflict.

**Mock server.** `FakeWardServer` keeps its data in its own file, needs a network connection, adds a delay, and fails now and then on purpose.

## Limits and what I cut

- Seed data covers two wards each in Ahmedabad, Jaipur and Mumbai (6 wards, 36 points). The outlines are simplified rectangles and the points are sample locations inside them, not official data.
- Google Maps shows map tiles offline only where they are already cached. Wards, points and location still work.
- Photo records are synced, not the image files.
- Room uses destructive migration, which is only acceptable before a first release.
- No bonus features: walk mode, GeoJSON export, background sync, mock-GPS warning, offline tiles and dark mode are not included.

## AI use

- **Gemini:** boilerplate configuration, Room entities, the first versions of the screens and the camera preview helper.
- **Claude (Anthropic):** reviewed the app against the task brief and wrote much of the final code: sync, mock server and conflict handling; permission handling; the check-in flow; photo stamping; draggable corners; navigation; seed data; fixes to ward detection and the centre calculation; the unit tests; the restyled screens; and this README.

I read and tested every change and can explain and modify the code without AI.

## Libraries

Jetpack Compose, Room, DataStore, Navigation, Hilt, CameraX, Google Maps Compose, Play Services Location, JUnit.
