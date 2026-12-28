# Changelog

## 0.3.9 — 2026-12-28

- Restore access to Toyota. Since 2026-12-16 its gateway refuses every vehicle request without `x-osname` or from an app version below 2.26.1. The watch now sends `Android` and 2.26.1, checked against the MyToyota 2.26.1 APK and the live gateway.
- Show Toyota's real error in the garage. A second read without a car replaced it with "No vehicles in this account".

## 0.3.8 — 2026-11-05

- Keep vehicle data and climate visible while an operation runs, with a small progress rim and status text. Preserve horizontal navigation and continue verification when moving between screens.
- Verify door commands using only fresh door status, including component timestamps and advancement from the previous reading. Do not wait for telemetry, location or climate to report the result.
- Bound API queue waits, GET retries, HTTP connections and reads. Disconnect at the request deadline, including slowly arriving headers; give optional refresh reads smaller budgets and keep failed or missing readings unknown.
- Show climate command acceptance immediately as progress. Confirm the fresh main running/stopped state without waiting for unreported extras, and keep the separate warning when Toyota cannot verify those settings.
- Bind commands to the vehicle shown when tapped, prevent switching vehicles during an operation and defer secondary reads while verification is running. Add deadline, polling, transport and pending-operation UI regressions.

## 0.3.7 — 2026-10-15

- Keep the red download rim in sync with the live percentage instead of capturing its initial value.
- Check for updates on each foreground entry, including reopening an existing app. Remove the 24-hour suppression and preserve an open offer or active installation.
- Add real throttled-download visual checks and startup/foreground regressions. The local HTTP fixture is debug-only; release downloads still use HTTPS.
- Align the optional phone APK version; no phone behavior changes.

## 0.3.6 — 2026-10-15

- Add 8 dp of space between the vehicle card and About button in the garage. Preserve photo/text sizes and keep the controls within the round screen.
- Verify the garage in six languages at 192 and 227 dp. Phone APK version aligned; no phone behavior changes.

## 0.3.5 — 2026-10-15

- Show update download progress above About/sign-in, with the actual byte percentage, estimated remaining time and separate Android installation stages. Unknown sizes stay indeterminate.
- Open Android's confirmation from the resumed Activity. Show download, storage and installer failures on every screen, and cancel the owned installation session when the user cancels.
- Stream directly into the install session, verify the reported size and SHA-256 when supplied, and reject ambiguous APK assets or unexpected release URLs.
- Clean interrupted self-update sessions and known installer filenames in this app's private storage; preserve credentials, vehicle data and public downloads. Report interrupted updates explicitly and ignore late callbacks from cancelled sessions.
- Add byte/ETA, integrity and cleanup regression tests, round-screen UI checks, and actual Android self-install/cancel/process-death checks on an emulator. OnePlus Watch 4 hardware validation remains pending.

## 0.3.4 — 2026-10-15

- Replace the climate command's single delayed read with a fresh-status request and bounded polling. Confirm observed running/stopped states, report intermediate states or verification failures explicitly, and distinguish unverified extras from the confirmed climate state. Commands are never resent by the verification loop.
- Show interior temperature and estimated remaining climate time when Toyota supplies the required readings. Keep confirmation messages visible for six seconds, with platform accessibility adjustments.
- Clear the old account's vehicle cache, images and saved credentials on a new link; discard late responses from the previous session and reload the garage.
- Renew once after a 401 and retry reads only. Keep token rotation within the same account and propagate authentication failures from optional reads.

- Compared the local MyToyota 2.25.2 APK with the implementation using REA/JADX; documented evidence, API coverage and remaining priorities in `docs/mytoyota-rea-review.md`.
- Use fresh S256 PKCE verifiers for login and validate the OAuth callback. Authentication and API requests reject redirects.
- Retry only GET requests; serialize API calls and admit only one vehicle operation at a time.
- Require fresh matching vehicle/component states to confirm door commands and fresh final states for climate commands. Unknown readings stay unknown; invalid measurements are omitted.
- Build climate commands only from supported choices, remove redundant saved state, and block starts after a settings failure. Preserve the existing cockpit and translations.
- Add regression, concurrency and emulator checks. Clarify that trip summaries may contain coordinates even without full routes; the app discards them.

## 0.3.3 — 2026-10-07

- Climate options for front/rear defogging, heated steering wheel and all four seat positions. Heating and ventilation appear only when supported by the vehicle capabilities or reported settings; explicit unsupported flags are respected.
- Compact icon controls, short labels and smaller mode text; the start/restart explanation appears beside Apply.
- Selections are staged locally. Apply and start sends one combined 10-minute climate start/restart; the screen explains this and does not present selections as live vehicle status. Toyota defaults are not overwritten.
- Normalize seat read levels (low/medium/high) to the V2 write mode `heater`, preserving other recognized options and omitting unknown values. Stop sends only its command.
- Verify reported option modes after sending. Missing option data, failed reads and missing stop status remain unconfirmed.
- Local parser/request checks and round-screen UI checks; operation of each extra on a real vehicle still depends on Toyota and has not been tested with live commands.

## 0.3.2 — 2026-10-07

- Red consumption chart for up to 12 recent dated trips, with accessible values, chronological order and gaps for missing fuel readings. Each point is a whole-trip average; zero fuel remains valid.
- Electric-distance bar in trip details when Toyota provides hybrid data. Both charts use existing trip reads and preserve the cockpit style.
- Fixed gesture competition between vehicle paging and swipe-to-dismiss. Swipe from the left edge to return to the garage; horizontal paging and upward trip navigation remain available.
- Documented Huawei Watch Fit 4 Pro port constraints and Toyota API features not yet shown on the watch.
- About app screen, available from the garage and before sign-in: version/build, manual update check with progress and connection feedback, and confirmed clearing of the watch session, saved password and vehicle data.
- Manual update checks bypass the daily automatic-check interval and reuse the existing signed-APK installation flow.
- Verified the distance-weighted fuel average with unequal trips: 10 km at 10 L/100 km and 90 km at 5 L/100 km produce 5.5 L/100 km. Zero fuel and missing readings retain their existing treatment.
- Included token model/listener source files previously hidden by an overly broad credential ignore rule, so fresh checkouts contain the required code.

## 0.3.1 — 2026-10-05

- Swipe up or tap the car photo to open recent trips; existing horizontal controls navigation remains available.
- On-demand Toyota trip read (last 30 days, first page up to 50 trips), without waking the car or downloading GPS routes.
- Weighted fuel average, sample coverage, trip list and detail: distance, duration, fuel, average speed, optional electric-distance share and Toyota score. Missing values stay unknown; zero fuel remains valid.
- Separate loading/error state for history. Monthly comparisons and per-kilometre consumption charts await sufficient data.
- Trip fields depend on the vehicle and Toyota account. Parsing and navigation have been tested; a live trip response for the development account has not yet been confirmed.
- The phone sign-in confirmation reads configuration-aware string resources.

## 0.3.0 — 2026-10-05

- Black and red cockpit interface, compact fuel/battery dial beside the full car photo, metallic buttons and a matching climate dial.
- Centered button icons and labels; complete garage photos and long vehicle names; controls and confirmation dialogs fit round screens in all six languages.
- Active remote subscriptions remain usable when Toyota omits `remoteDisplay`. Vehicle metadata refreshes at startup instead of remaining cached indefinitely. Explicit Toyota account blocks are still respected.
- Console installers for Windows and macOS in the repository, linked from both READMEs. They download ADB and the signed watch APK, verify SHA-256 and preserve existing app data. Every release includes an installation README.
- Added `design.md` and trip-consumption research for the next version. Trip history is not part of this release.

## 0.2.1 — 2026-10-03

- The car screen is now two dials. The status dial shows the lock state, fuel or battery with a gauge around the edge, range, mileage and the time of the last report; tap that time to wake the car. Swipe left for the controls dial: lock, unlock (confirmed), climate and the map.
- Opening a car shows a loading ring until Toyota answers. Old data is never shown. The last car is read in the background while the garage is showing, so it usually opens at once.
- The garage appears only when the car pictures are ready.
- Every text fits on one line in all six languages: icons instead of labels, and long words shrink to fit. Errors on the dials appear full screen.
- Small and large round screens keep the same layout, and animations respect the system's reduce-motion setting.
- Faster start: the tokens are decrypted at the first request instead of at launch, and the unused emoji support no longer starts.

## 0.2.0 — 2026-10-03

- "Save password" switch on the watch and phone sign-in, off by default. The password is encrypted with its own AES-256 Android Keystore key (StrongBox when available, usable only while the watch is unlocked when it has a screen lock). The watch reads it only to sign in again by itself when Toyota ends the session, and deletes it if Toyota rejects it.
- Self-update: at most once a day the watch checks GitHub Releases and offers the new version. The first time it opens the "Install unknown apps" switch for the app. It then downloads the APK and Android's installer asks for confirmation.
- Temporary Toyota sign-in errors (429/5xx) now read "service unavailable" instead of "check email and password", and never delete a saved password or the session.
- My Garage and the link screen show progress while something is running.

## 0.1.0 — 2026-10-02

First release.

- My Garage with one card per car and Toyota's picture of it.
- Vehicle screen: lock state, range, fuel or battery, mileage, data timestamp, last parked position.
- Lock / Unlock on one screen, unlock with confirmation, every command verified against the car's real state.
- Climate dial controlled with the crown or +/- (18–29 °C), start/stop for 10 minutes.
- Standalone: sign in on the watch, or send the tokens from the optional phone app.
- Full-screen success/failure confirmations with haptics.
- English, Spanish, German, French, Italian and Portuguese.
