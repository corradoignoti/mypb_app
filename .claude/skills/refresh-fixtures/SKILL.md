---
name: refresh-fixtures
description: Re-download the MyPBKit test fixtures from the production API, show how the response shape changed, and adapt the iOS and Android tests. Use after a backend change is deployed.
---
Fixtures (ios/Packages/MyPBKit/Tests/MyPBKitTests/Fixtures/, read by both iOS and Android tests) are real production responses. Base URL https://mypb-api.fizban.net/v1.

| File | Request |
|---|---|
| aroundme_alpha.json | /aroundme?lat=41.9028&lon=12.4964&radius=1&sort=alpha&limit=50 |
| aroundme_price.json | /aroundme?lat=41.9028&lon=12.4964&radius=1&sort=price&fuel=… (TO CONFIRM with the user) |
| aroundme_price_limited.json | /aroundme?lat=41.9028&lon=12.4964&radius=20&sort=price&limit=5&… (TO CONFIRM) |
| gestore.json | /gestore/54235 |
| status.json | /status |
| storico.json | /gestore/54235/storico?periodo=custom&dal=2026-09-01&al=2026-09-30 |
| storico_vuoto.json | /gestore/54235/storico?periodo=custom&dal=2026-10-01&al=2026-10-31 |
| storico_vecchio.json | never refresh: frozen response of the backend before dataPrezzo |

For a TO CONFIRM row, rebuild the request from the response (center, radiusKm, sort, order, count) and the tests that use it, and confirm it with the user before downloading; then write the confirmed request in this table.

Steps:
1. Tell the user which fixtures you will refresh and why; wait for the ok.
2. Download into the scratchpad (curl; urllib gets 403), never straight over the fixture.
3. Diff the shape against the current fixture (keys added/removed, type changes per field), not the values. Report it.
4. A shape change that old app versions in the stores would not survive → stop and tell the user (backend must stay backward compatible).
5. If a fixture's old shape is still worth testing (lenient decoding of older backends), propose keeping it as <name>_vecchio.json.
6. Replace the files, update the tests in MyPBKitTests and android/core/src/test (same assertions on both), then run the `verify` skill.
7. Update the fixture notes in CLAUDE.md. No commit without the user's ok.
